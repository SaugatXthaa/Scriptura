package com.scriptura.metropulse.maps

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/* Platform WebView hosting the offline MapLibre GL JS map. The page and all
 * its assets are served by the platform interceptor (Android: WebViewClient
 * request interception on a private https origin; iOS: WKURLSchemeHandler on
 * the "metropulse://" scheme) — the map never touches the network. */

@Composable
expect fun PlatformMapWebView(
    regionId: String,
    initialStyle: String,
    bounds: List<Double>,
    reloadKey: Int,
    modifier: Modifier,
)

/** Maps an in-page request path to its bundled asset path. Shared by both
 * platforms so the served URL space is identical on Android and iOS. */
fun bundledAssetPathFor(requestPath: String): String? = when {
    requestPath == "index.html" || requestPath.isEmpty() -> "web/index.html"
    requestPath == "app.js" -> "web/app.js"
    requestPath.startsWith("vendor/") -> "web/$requestPath"
    requestPath.startsWith("glyphs/") -> requestPath
    else -> null
}

fun contentTypeFor(name: String): String = when {
    name.endsWith(".html") -> "text/html"
    name.endsWith(".js") -> "application/javascript"
    name.endsWith(".css") -> "text/css"
    name.endsWith(".pbf") -> "application/x-protobuf"
    name.endsWith(".json") -> "application/json"
    else -> "application/octet-stream"
}

/** Parses an HTTP Range header ("bytes=start-end" / "bytes=start-") into a
 * start offset, or -1 when the header is absent/unusable. */
fun rangeStartFromHeader(header: String?): Long {
    if (header == null) return -1
    val m = Regex("bytes=(\\d*)-(\\d*)").find(header.trim()) ?: return -1
    val start = m.groupValues[1].toLongOrNull() ?: return -1
    return if (start >= 0) start else -1
}
