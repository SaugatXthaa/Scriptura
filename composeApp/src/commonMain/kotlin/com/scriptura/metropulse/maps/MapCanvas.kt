package com.scriptura.metropulse.maps

import kotlin.math.pow

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/* Platform map canvas hosting a REAL native map engine — no webview, no
 * HTML. v1.10.0: Android renders with MapLibre Native (the same engine the
 * Vela/Google-Maps-class apps use) and iOS renders with Apple MapKit
 * (MKMapView — the literal Apple Maps engine). Both canvases are chrome-less:
 * every visible control is native Compose (MapsScreen) and the two sides talk
 * through [MapBridge] — commands in as raw op JSON via bridge.nativeHandler,
 * events out via bridge.onEvent (map-ready / camera / click / style-mode /
 * places). Live styles/tiles stream from the network when reachable; with an
 * installed region the canvas falls back to the offline PMTiles style, and
 * offline search + offline routing run entirely on the phone (RegionPlaceIndex
 * + OfflineRouter). */

@Composable
expect fun PlatformMapCanvas(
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

/** Serializes a camera snapshot into the bridge camera event JSON — shared
 *  by both platform canvases so the native overlays read one shape. */
fun cameraEventJson(
    lng: Double,
    lat: Double,
    zoom: Double,
    bearing: Double,
    pitch: Double,
    metersPerPx: Double,
): String = buildString {
    append("{\"ev\":\"camera\"")
    append(",\"lng\":").append(camNum(lng))
    append(",\"lat\":").append(camNum(lat))
    append(",\"zoom\":").append(camNum(zoom))
    append(",\"bearing\":").append(camNum(bearing))
    append(",\"pitch\":").append(camNum(pitch))
    append(",\"metersPerPx\":").append(camNum(metersPerPx))
    append("}")
}

private fun camNum(v: Double): String {
    val scaled = (v * 1_000_000.0).toLong().toDouble() / 1_000_000.0
    return scaled.toString()
}

/** map-ready event — [live] true when streaming network tiles. */
fun mapReadyEventJson(live: Boolean, region: String, type: String): String =
    "{\"ev\":\"map-ready\",\"live\":" + live + ",\"region\":\"" + region + "\",\"type\":\"" + type + "\"}"

/** style-mode event — emitted when the canvas switches live ↔ offline. */
fun styleModeEventJson(live: Boolean): String =
    "{\"ev\":\"style-mode\",\"live\":" + live + "}"

/** places event — offline region search matches (same shape the web page
 *  answered through the bridge). */
fun placesEventJson(results: List<PlaceHit>): String = buildString {
    append("{\"ev\":\"places\",\"results\":[")
    results.forEachIndexed { i, p ->
        if (i > 0) append(",")
        append("{\"name\":\"").append(jsonEscape(p.name))
        append("\",\"kind\":\"").append(jsonEscape(p.kind))
        append("\",\"lat\":").append(p.lat)
        append(",\"lng\":").append(p.lng)
        append("}")
    }
    append("]}")
}

fun clickEventJson(lng: Double, lat: Double, name: String?, kind: String?): String = buildString {
    append("{\"ev\":\"click\",\"lng\":").append(camNum(lng)).append(",\"lat\":").append(camNum(lat))
    if (name != null) append(",\"name\":\"").append(jsonEscape(name)).append("\"")
    if (kind != null) append(",\"kind\":\"").append(jsonEscape(kind)).append("\"")
    append("}")
}

private fun jsonEscape(s: String): String = buildString {
    s.forEach { ch ->
        when (ch) {
            '"' -> append("\\\"")
            '\\' -> append("\\\\")
            '\n' -> append("\\n")
            '\r' -> append("\\r")
            '\t' -> append("\\t")
            else -> if (ch < ' ') append("\\u").append(ch.code.toString(16).padStart(4, '0')) else append(ch)
        }
    }
}

/** Meters-per-pixel at a latitude/zoom (Web-Mercator constant). */
fun metersPerPixel(lat: Double, zoom: Double): Double =
    156543.03392 * kotlin.math.cos(lat * kotlin.math.PI / 180.0) / 2.0.pow(zoom)

/** Camera zoom that fits a bounding box into a viewport (px) with padding,
 *  clamped to [maxZoom] — the fit-to-bounds behavior Google/Apple Maps use
 *  after a search or route. */
fun fitZoomForBounds(
    viewportWidthPx: Float,
    viewportHeightPx: Float,
    bounds: List<Double>,
    paddingPx: Float,
    maxZoom: Double,
): Double {
    if (bounds.size != 4 || viewportWidthPx <= 0 || viewportHeightPx <= 0) return 4.0
    val w = bounds[0]; val s = bounds[1]; val e = bounds[2]; val n = bounds[3]
    val centerLat = (s + n) / 2.0
    val spanLatDeg = (n - s).coerceAtLeast(1e-6)
    val spanLngDeg = (e - w).coerceAtLeast(1e-6)
    val metersPerDegLat = 110_574.0
    val metersPerDegLng = 111_320.0 * kotlin.math.cos(centerLat * kotlin.math.PI / 180.0).coerceAtLeast(0.01)
    val metersW = spanLngDeg * metersPerDegLng
    val metersH = spanLatDeg * metersPerDegLat
    val availW = (viewportWidthPx - paddingPx * 2).coerceAtLeast(50f)
    val availH = (viewportHeightPx - paddingPx * 2).coerceAtLeast(50f)
    // metersPerPixel(lat, z) = C*cos(lat)/2^z, so 2^z = metersSpan / availPx * 1/(Ccos)
    val c = 156543.03392 * kotlin.math.cos(centerLat * kotlin.math.PI / 180.0)
    val zFromW = kotlin.math.log2(metersW / availW * (1.0 / c))
    val zFromH = kotlin.math.log2(metersH / availH * (1.0 / c))
    val z = minOf(zFromW, zFromH)
    return z.coerceIn(1.0, maxZoom)
}

/** Center of a west,south,east,north bounds array. */
fun boundsCenter(bounds: List<Double>): Pair<Double, Double> {
    if (bounds.size != 4) return 20.0 to 15.0
    return ((bounds[0] + bounds[2]) / 2.0) to ((bounds[1] + bounds[3]) / 2.0)
}
