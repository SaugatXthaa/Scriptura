package com.scriptura.metropulse.maps

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/* Platform map canvas hosting the MapLibre GL engine. CHROME-LESS since
 * v1.9.9: the page renders ONLY the map (every control is a native Compose
 * overlay) and communicates through the [MapBridge] — commands in via the
 * platform JS evaluator, events out via the platform handler (Android:
 * JavascriptInterface, iOS: WKScriptMessageHandler). The page and all
 * bundled assets are served by the platform interceptor (Android:
 * WebViewClient request interception on a private https origin; iOS:
 * WKURLSchemeHandler on the "metropulse://" scheme). Live map styles/tiles
 * stream from the network when reachable; the page falls back to the
 * offline PMTiles region style. */

@Composable
expect fun PlatformMapWebView(
    /** Installed region id, or "" for live-only (no offline region). */
    regionId: String,
    /** "default" | "satellite" | "terrain". */
    mapType: String,
    darkTheme: Boolean,
    /** west, south, east, north — fit the map on open; empty → world view. */
    bounds: List<Double>,
    reloadKey: Int,
    bridge: MapBridge,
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
