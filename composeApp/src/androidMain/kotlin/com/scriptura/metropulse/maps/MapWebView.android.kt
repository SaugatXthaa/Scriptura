package com.scriptura.metropulse.maps

import android.annotation.SuppressLint
import android.graphics.Color
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import java.io.ByteArrayInputStream

/* Android map host: a WebView pointed at the private https origin
 * "appassets.metropulse.local". Every request for that host is intercepted
 * and served from bundled assets / region files (with HTTP Range support for
 * PMTiles); live map styles/tiles (https) stream from the network untouched.
 *
 * v1.9.9: the page renders ONLY the map canvas — all controls are native
 * Compose. The bridge: commands go out via evaluateJavascript (marshalled to
 * the UI thread — WebView requires it); events come in through the
 * "MpHost" JavascriptInterface. */

private const val MAP_HOST = "appassets.metropulse.local"
private const val SCHEME = "https"

@SuppressLint("SetJavaScriptEnabled")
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
    val context = LocalContext.current
    val store = remember { MapRegionStore() }
    val client = remember { MapInterceptorClient(store) }
    val pageUrl = mapPageUrl(regionId, mapType, darkTheme, bounds)
    val background = if (darkTheme) Color.rgb(11, 16, 32) else Color.rgb(247, 243, 236)

    AndroidView(
        factory = { ctx ->
            WebView(ctx).apply {
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.allowFileAccess = false
                settings.allowContentAccess = false
                settings.loadWithOverviewMode = true
                settings.useWideViewPort = true
                settings.setSupportZoom(false)
                settings.builtInZoomControls = false
                settings.displayZoomControls = false
                webViewClient = client
                setBackgroundColor(background)
                /* JS → Kotlin event channel. The proxy is captured into the
                 * bridge evaluator AFTER the WebView exists (see below). */
                addJavascriptInterface(MpAndroidHost(bridge), "MpHost")
            }
        },
        modifier = modifier,
        update = { webView ->
            /* install the evaluator once — marshalled to the UI thread via
             * WebView.post (evaluateJavascript must run on the main thread) */
            if (bridge.evaluator == null) {
                bridge.evaluator = { js -> webView.post { webView.evaluateJavascript(js, null) } }
            }
            val last = webView.tag as? String
            if (last != pageUrl) {
                webView.tag = pageUrl
                webView.loadUrl(pageUrl)
            }
        },
    )
}

/** JS event receiver — every canvas event lands here on the UI thread. */
internal class MpAndroidHost(private val bridge: MapBridge) {
    @JavascriptInterface
    fun onEvent(json: String) {
        runCatching { bridge.onEvent(json) }
    }
}

internal fun mapPageUrl(
    regionId: String,
    mapType: String,
    darkTheme: Boolean,
    bounds: List<Double>,
): String {
    val b = if (bounds.size == 4) bounds.joinToString(",") { "%.6f".format(it) } else ""
    val style = if (darkTheme) "dark" else "light"
    return "$SCHEME://$MAP_HOST/index.html" +
        "?region=${if (regionId.isBlank()) "none" else regionId}" +
        "&style=$style&type=$mapType&bounds=$b"
}

private class MapInterceptorClient(private val store: MapRegionStore) : WebViewClient() {

    override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
        val url = request.url
        if (url.host != MAP_HOST) return null
        val path = url.path?.trim('/') ?: return null
        return runCatching { serve(path, request) }.getOrNull()
    }

    private fun serve(path: String, request: WebResourceRequest): WebResourceResponse? {
        return if (path.startsWith("data/")) {
            serveRegionFile(path.removePrefix("data/"), request)
        } else {
            serveBundled(path)
        }
    }

    /* Web assets: index.html, app.js, vendor and glyphs files.
     * (Never write "vendor/+" style globs inside a Kotlin block comment —
     * Kotlin block comments nest and an inner star-slash swallows the file.) */
    private fun serveBundled(path: String): WebResourceResponse? {
        val assetPath = bundledAssetPathFor(path) ?: return null
        val bytes = store.bundledAssetBytes(assetPath) ?: return null
        return WebResourceResponse(
            contentTypeFor(assetPath),
            if (assetPath.endsWith(".js") || assetPath.endsWith(".css") || assetPath.endsWith(".html")) "utf-8" else null,
            ByteArrayInputStream(bytes),
        ).withNoCache()
    }

    /* Region artifacts: data/<region>/<artifact> with Range support. */
    private fun serveRegionFile(relative: String, request: WebResourceRequest): WebResourceResponse? {
        val parts = relative.split('/', limit = 2)
        if (parts.size != 2) return null
        if (parts[0].contains("..") || parts[0].contains('/') || parts[1].contains("..") || parts[1].contains('/')) return null
        val regionId = parts[0]
        val artifact = parts[1]
        val filePath = store.regionFilePath(regionId, artifact) ?: return null
        val size = java.io.File(filePath).length()
        val rangeHeader = request.requestHeaders?.get("Range")
        val rangeStart = rangeStartFromHeader(rangeHeader)

        return if (rangeStart in 0 until size) {
            val length = (size - rangeStart).coerceAtMost(16 * 1024 * 1024L)
            val stream = store.openRegionFile(filePath) ?: return null
            skipFully(stream, rangeStart)
            WebResourceResponse(
                "application/octet-stream",
                null,
                206,
                "Partial Content",
                mapOf(
                    "Accept-Ranges" to "bytes",
                    "Content-Range" to "bytes $rangeStart-${rangeStart + length - 1}/$size",
                    "Content-Length" to length.toString(),
                    "Access-Control-Allow-Origin" to "*",
                ),
                stream,
            )
        } else {
            WebResourceResponse(
                "application/octet-stream",
                null,
                200,
                "OK",
                mapOf(
                    "Accept-Ranges" to "bytes",
                    "Content-Length" to size.toString(),
                    "Access-Control-Allow-Origin" to "*",
                ),
                store.openRegionFile(filePath) ?: return null,
            )
        }
    }

    private fun skipFully(stream: java.io.InputStream, bytes: Long) {
        var remaining = bytes
        while (remaining > 0) {
            val skipped = stream.skip(remaining)
            if (skipped <= 0) {
                if (stream.read() == -1) return
                remaining -= 1
            } else {
                remaining -= skipped
            }
        }
    }

    private fun WebResourceResponse.withNoCache(): WebResourceResponse = apply {
        responseHeaders = mapOf("Cache-Control" to "no-store")
    }
}
