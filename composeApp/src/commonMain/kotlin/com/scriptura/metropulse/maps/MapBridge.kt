package com.scriptura.metropulse.maps

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.scriptura.metropulse.core.JsonNode
import com.scriptura.metropulse.core.get
import com.scriptura.metropulse.core.parseJson
import com.scriptura.metropulse.core.str
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow

/* ── MetroPulse Maps native bridge ───────────────────────────────────────
 * The map canvas is the MapLibre GL engine; EVERY visible control is native
 * Compose. The two sides talk through a JSON protocol:
 *
 *   common → JS:  MpMapCmd('<json>')   (platform evaluator, queued pre-init)
 *   JS → common:  bridge.onEvent(...)  (Android JavascriptInterface / iOS
 *                                      WKScriptMessageHandler)
 *
 * Commands mirror Google/Apple-Maps behavior: fly-to with animation, camera
 * fit, markers, route line, my-location dot, style switches, overlay layers,
 * 3D buildings, pitch. Events mirror back camera state (drives the native
 * compass + scale bar), map taps, offline-search results and style mode. */

data class MapCameraState(
    val lng: Double = 20.0,
    val lat: Double = 15.0,
    val zoom: Double = 1.6,
    val bearing: Double = 0.0,
    val pitch: Double = 0.0,
    val metersPerPx: Double = 0.0,
) {
    /** Human scale bar — meters for a ~96px bar, snapped to 1/2/5×10^n. */
    fun scaleBarMeters(): Double {
        if (metersPerPx <= 0.0) return 0.0
        val raw = metersPerPx * 96.0
        val pow = 10.0.pow(floor(log10(raw)))
        for (f in listOf(1.0, 2.0, 5.0, 10.0)) {
            if (pow * f >= raw) return pow * f
        }
        return pow * 10.0
    }
}

data class MapTapEvent(val lng: Double, val lat: Double, val name: String?, val kind: String?)

class MapBridge(private val scope: kotlinx.coroutines.CoroutineScope) {

    /* camera snapshot from the canvas — drives compass/scale/readouts */
    var camera by mutableStateOf(MapCameraState()); private set

    /* engine state */
    var mapReady by mutableStateOf(false); private set
    var liveMode by mutableStateOf(true); private set

    /* set by MapsScreen: map tapped (reverse geocode → place card) */
    var onMapTap: ((MapTapEvent) -> Unit)? = null

    /* ── platform plumbing (installed by the platform WebView host) ── */

    /** Platform sets this to evaluate JS on the map page. */
    var evaluator: ((js: String) -> Unit)? = null

    private val preReadyQueue = mutableListOf<String>()

    /* ── commands (common → JS) ─────────────────────────────────────── */

    private fun send(json: String) {
        if (!mapReady) {
            preReadyQueue += json
            return
        }
        val js = "MpMapCmd(" + jsLiteral(json) + ")"
        try { evaluator?.invoke(js) } catch (_: Throwable) { }
    }

    /** JSON-in-JS-single-quotes: escape backslash, quote and newlines. */
    private fun jsLiteral(s: String): String = "'" +
        s.replace("\\", "\\\\")
            .replace("'", "\\'")
            .replace("\n", "\\n")
            .replace("\r", "\\r") +
        "'"

    fun flushQueue() {
        mapReady = true
        val queued = preReadyQueue.toList()
        preReadyQueue.clear()
        queued.forEach { send(it) }
    }

    fun setStyle(type: String, theme: String) =
        send("""{"op":"setStyle","type":${jsStr(type)},"theme":${jsStr(theme)}}""")

    fun setOfflineRegion(regionId: String, bounds: List<Double>) {
        val b = if (bounds.size == 4) {
            ""","bounds":[${bounds.joinToString(",")}]"""
        } else ""
        send("""{"op":"setOfflineRegion","region":${jsStr(regionId)}$b}""")
    }

    fun fitBounds(w: Double, s: Double, e: Double, n: Double, padding: Int = 64, maxZoom: Double = 16.0) =
        send("""{"op":"fitBounds","w":$w,"s":$s,"e":$e,"n":$n,"padding":$padding,"maxZoom":$maxZoom}""")

    fun flyTo(lng: Double, lat: Double, zoom: Double = 15.0, duration: Int = 900) =
        send("""{"op":"flyTo","lng":$lng,"lat":$lat,"zoom":$zoom,"duration":$duration}""")

    fun flyToCam(lng: Double, lat: Double, zoom: Double, bearing: Double, pitch: Double, duration: Int = 800) =
        send("""{"op":"flyToCam","lng":$lng,"lat":$lat,"zoom":$zoom,"bearing":$bearing,"pitch":$pitch,"duration":$duration}""")

    fun jumpTo(lng: Double, lat: Double, zoom: Double = 15.0) =
        send("""{"op":"jumpTo","lng":$lng,"lat":$lat,"zoom":$zoom}""")

    fun zoomBy(delta: Int) = send("""{"op":"zoomBy","delta":$delta}""")

    fun resetNorth() = send("""{"op":"resetNorth"}""")

    fun setPitch(enabled: Boolean) = send("""{"op":"setPitch","enabled":$enabled}""")

    fun buildings3d(visible: Boolean) = send("""{"op":"buildings3d","visible":$visible}""")

    fun layer(id: String, visible: Boolean) =
        send("""{"op":"layer","id":${jsStr(id)},"visible":$visible}""")

    fun marker(lng: Double, lat: Double, label: String) =
        send("""{"op":"marker","lng":$lng,"lat":$lat,"label":${jsStr(label)}}""")

    fun markersClear() = send("""{"op":"markersClear"}""")

    /** Draws the route polyline. geojson = serialized GeoJSON Feature with a
     *  LineString geometry; bounds = west,south,east,north of the line. */
    fun route(geojson: String, bounds: List<Double>) {
        val b = if (bounds.size == 4) {
            ""","bounds":[${bounds.joinToString(",")}]"""
        } else ""
        send("""{"op":"route","geojson":${jsStr(geojson)}$b}""")
    }

    fun routeClear() = send("""{"op":"routeClear"}""")

    fun myLocation(lng: Double, lat: Double, follow: Boolean) =
        send("""{"op":"myLocation","lng":$lng,"lat":$lat,"follow":$follow}""")

    fun myLocationHide() = send("""{"op":"myLocationHide"}""")

    fun queryRegionPlaces(query: String) =
        send("""{"op":"queryRegionPlaces","query":${jsStr(query)}}""")

    private fun jsStr(s: String): String {
        val sb = StringBuilder("\"")
        s.forEach { ch ->
            when (ch) {
                '"' -> sb.append("\\\"")
                '\\' -> sb.append("\\\\")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                else -> {
                    if (ch < ' ') {
                        /* %04x escape without String.format (common code) */
                        val hex = ch.code.toString(16).padStart(4, '0')
                        sb.append("\\u").append(hex)
                    } else {
                        sb.append(ch)
                    }
                }
            }
        }
        sb.append("\"")
        return sb.toString()
    }

    /* ── events (JS → common) ───────────────────────────────────────── */

    /* Offline region search matches from the canvas (querySourceFeatures). */
    var offlinePlaces by mutableStateOf<List<PlaceHit>>(emptyList()); private set

    /** Called by the platform host when the page posts a bridge event. */
    fun onEvent(json: String) {
        val root = parseJson(json) ?: return
        when (root.str("ev")) {
            "map-ready" -> {
                liveMode = (root["live"] as? JsonNode.Bool)?.value ?: true
                flushQueue()
            }
            "camera" -> {
                camera = MapCameraState(
                    lng = num(root["lng"]) ?: 20.0,
                    lat = num(root["lat"]) ?: 15.0,
                    zoom = num(root["zoom"]) ?: 1.6,
                    bearing = num(root["bearing"]) ?: 0.0,
                    pitch = num(root["pitch"]) ?: 0.0,
                    metersPerPx = num(root["metersPerPx"]) ?: 0.0,
                )
            }
            "click" -> {
                val lng = num(root["lng"]) ?: return
                val lat = num(root["lat"]) ?: return
                onMapTap?.invoke(MapTapEvent(lng, lat, root.str("name"), root.str("kind")))
            }
            "style-mode" -> liveMode = (root["live"] as? JsonNode.Bool)?.value ?: liveMode
            "places" -> {
                val items = (root["results"] as? JsonNode.Arr)?.items.orEmpty()
                offlinePlaces = items.mapNotNull { f ->
                    val name = f.str("name") ?: return@mapNotNull null
                    val lng = num(f["lng"]) ?: return@mapNotNull null
                    val lat = num(f["lat"]) ?: return@mapNotNull null
                    PlaceHit(name, f.str("kind") ?: "place", lat, lng)
                }
            }
            else -> { }
        }
    }

    private fun num(node: JsonNode?): Double? = (node as? JsonNode.Num)?.value
}

/** A named point found by offline region search. */
data class PlaceHit(val name: String, val kind: String, val lat: Double, val lng: Double)
