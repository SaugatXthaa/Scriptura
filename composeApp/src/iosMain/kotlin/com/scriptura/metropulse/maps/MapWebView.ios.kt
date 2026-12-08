package com.scriptura.metropulse.maps

import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.UIKitView
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.ObjCSignatureOverride
import platform.CoreGraphics.CGRectMake
import platform.Foundation.NSData
import platform.Foundation.NSFileManager
import platform.Foundation.NSHTTPURLResponse
import platform.Foundation.NSNumber
import platform.Foundation.NSString
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.NSURL
import platform.Foundation.NSURLRequest
import platform.Foundation.allHTTPHeaderFields
import platform.Foundation.create
import platform.Foundation.stringByReplacingPercentEscapesUsingEncoding
import platform.WebKit.WKScriptMessageHandlerProtocol
import platform.WebKit.WKURLSchemeHandlerProtocol
import platform.WebKit.WKURLSchemeTaskProtocol
import platform.WebKit.WKUserContentController
import platform.WebKit.WKWebView
import platform.WebKit.WKWebViewConfiguration
import platform.darwin.NSObject
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue

/* iOS map host: a WKWebView loading the "metropulse://app" origin. Every
 * request under the scheme is served by [MpSchemeHandler] from bundled
 * assets / region files (HTTP Range supported for PMTiles) — live map
 * styles/tiles (https) stream straight from the network without touching
 * the scheme handler. Capacitor-style custom-scheme serving, no extra
 * native framework linked (keeps the IPA shape signing-safe).
 *
 * v1.9.9: the page renders ONLY the canvas — controls are native Compose.
 * Bridge: commands via evaluateJavaScript (dispatched to the main thread —
 * WKWebView requires it); events via the "mp" WKScriptMessageHandler. */

/* plain 6-decimal rounding — String.format is JVM-only, keep this file
 * pure-Kotlin/Native */
private fun d6(v: Double): String {
    val scaled = (v * 1_000_000.0).toLong().toDouble() / 1_000_000.0
    return scaled.toString()
}

internal fun mapPageUrl(
    regionId: String,
    mapType: String,
    darkTheme: Boolean,
    bounds: List<Double>,
): String {
    val b = if (bounds.size == 4) bounds.joinToString(",") { d6(it) } else ""
    val style = if (darkTheme) "dark" else "light"
    return "metropulse://app/index.html" +
        "?region=${if (regionId.isBlank()) "none" else regionId}" +
        "&style=$style&type=$mapType&bounds=$b"
}

@OptIn(ExperimentalForeignApi::class)
@Composable
actual fun PlatformMapWebView(
    regionId: String,
    mapType: String,
    darkTheme: Boolean,
    bounds: List<Double>,
    reloadKey: Int,
    bridge: MapBridge,
    modifier: Modifier,
) {
    val store = remember { MapRegionStore() }
    val handler = remember { MpSchemeHandler(store) }
    val messageHandler = remember { MpIosMessageHost(bridge) }
    val pageUrl = mapPageUrl(regionId, mapType, darkTheme, bounds)
    val loaded = remember { mutableStateMapOf<String, Boolean>() }

    UIKitView(
        factory = {
            val config = WKWebViewConfiguration()
            config.setURLSchemeHandler(handler, "metropulse")
            val content = WKUserContentController()
            content.addScriptMessageHandler(messageHandler, "mp")
            config.userContentController = content
            WKWebView(CGRectMake(0.0, 0.0, 300.0, 300.0), configuration = config).apply {
                /* evaluateJavaScript must run on the main thread */
                bridge.evaluator = { js ->
                    dispatch_async(dispatch_get_main_queue()) {
                        this@apply.evaluateJavaScript(js, completionHandler = null)
                    }
                }
            }
        },
        modifier = modifier,
        update = { webView ->
            val key = "$reloadKey|$pageUrl"
            if (loaded[key] != true) {
                loaded.clear()
                loaded[key] = true
                NSURL.URLWithString(pageUrl)?.let { url ->
                    webView.loadRequest(NSURLRequest.requestWithURL(url))
                }
            }
        },
    )
}

/** JS event receiver: window.webkit.messageHandlers.mp.postMessage(json). */
@OptIn(ExperimentalForeignApi::class)
internal class MpIosMessageHost(private val bridge: MapBridge) : NSObject(),
    WKScriptMessageHandlerProtocol {

    override fun userContentController(
        userContentController: WKUserContentController,
        didReceiveScriptMessage: platform.WebKit.WKScriptMessage,
    ) {
        runCatching {
            (didReceiveScriptMessage.body as? NSString)?.let { body ->
                bridge.onEvent(body.toString())
            }
        }
    }
}

@OptIn(ExperimentalForeignApi::class)
internal class MpSchemeHandler(private val store: MapRegionStore) : NSObject(), WKURLSchemeHandlerProtocol {

    private val stopped = mutableSetOf<String>()

    @ObjCSignatureOverride
    override fun webView(webView: WKWebView, startURLSchemeTask: WKURLSchemeTaskProtocol) {
        runCatching { serve(startURLSchemeTask) }
    }

    @ObjCSignatureOverride
    override fun webView(webView: WKWebView, stopURLSchemeTask: WKURLSchemeTaskProtocol) {
        runCatching {
            taskKey(stopURLSchemeTask)?.let { stopped.add(it) }
        }
    }

    private fun taskKey(task: WKURLSchemeTaskProtocol): String? = task.request.URL?.absoluteString

    private fun isStopped(task: WKURLSchemeTaskProtocol): Boolean = taskKey(task)?.let { stopped.contains(it) } == true

    private fun serve(task: WKURLSchemeTaskProtocol) {
        val url = task.request.URL ?: return
        var path = url.path ?: ""
        if (path.startsWith("/")) path = path.substring(1)
        val requestPath = runCatching {
            NSString.create(string = path).stringByReplacingPercentEscapesUsingEncoding(NSUTF8StringEncoding)
        }.getOrNull() ?: path
        if (requestPath == null) return

        if (requestPath.startsWith("data/")) serveRegionFile(task, url, requestPath)
        else serveBundled(task, url, requestPath)
    }

    private fun respond(
        task: WKURLSchemeTaskProtocol,
        url: NSURL,
        statusCode: Int,
        contentType: String,
        headers: Map<String, String>,
        body: ByteArray,
    ) {
        if (isStopped(task)) return
        /* Map's key type is INVARIANT — the cinterop constructor wants
         * Map<Any?, *>, so the string-keyed headers must be rebuilt */
        val headerFields: Map<Any?, Any?> = buildMap {
            headers.forEach { (k, v) -> put(k, v) }
            put("Content-Type", contentType)
            put("Access-Control-Allow-Origin", "*")
        }
        task.didReceiveResponse(
            NSHTTPURLResponse(
                uRL = task.request.URL ?: NSURL.URLWithString("about:blank")!!,
                statusCode = statusCode.toLong(),
                HTTPVersion = "HTTP/1.1",
                headerFields = headerFields,
            )
        )
        if (body.isNotEmpty()) task.didReceiveData(body.toNSData())
        task.didFinish()
    }

    private fun respond404(task: WKURLSchemeTaskProtocol, url: NSURL) {
        respond(task, url, 404, "text/plain", emptyMap(), "not found".encodeToByteArray())
    }

    private fun serveBundled(task: WKURLSchemeTaskProtocol, url: NSURL, requestPath: String) {
        val assetPath = bundledAssetPathFor(requestPath) ?: return respond404(task, url)
        val bytes = store.bundledAssetBytes(assetPath) ?: return respond404(task, url)
        respond(
            task, url, 200, contentTypeFor(assetPath),
            mapOf("Content-Length" to bytes.size.toString()), bytes,
        )
    }

    private fun serveRegionFile(task: WKURLSchemeTaskProtocol, url: NSURL, requestPath: String) {
        val parts = requestPath.removePrefix("data/").split('/', limit = 2)
        if (parts.size != 2) return respond404(task, url)
        val regionId = parts[0]
        val artifact = parts[1]
        if (regionId.contains("..") || artifact.contains("..") || artifact.contains('/')) return respond404(task, url)
        val filePath = store.regionFilePath(regionId, artifact) ?: return respond404(task, url)
        val attrs = NSFileManager.defaultManager.attributesOfItemAtPath(filePath, error = null)
        val size = (attrs?.get("NSFileSize") as? NSNumber)?.longLongValue ?: 0
        val rangeHeader = task.request.allHTTPHeaderFields?.toMap()?.get("Range") as? String
        val rangeStart = rangeStartFromHeader(rangeHeader)

        if (rangeStart in 0 until size) {
            val length = (size - rangeStart).coerceAtMost(16 * 1024 * 1024L)
            val body = store.readRegionRange(filePath, rangeStart, length) ?: return respond404(task, url)
            respond(
                task, url, 206, "application/octet-stream",
                mapOf(
                    "Accept-Ranges" to "bytes",
                    "Content-Range" to "bytes $rangeStart-${rangeStart + length - 1}/$size",
                    "Content-Length" to length.toString(),
                ),
                body,
            )
        } else {
            val body = store.readRegionRange(filePath, 0, size) ?: return respond404(task, url)
            respond(
                task, url, 200, "application/octet-stream",
                mapOf("Accept-Ranges" to "bytes", "Content-Length" to size.toString()),
                body,
            )
        }
    }
}
