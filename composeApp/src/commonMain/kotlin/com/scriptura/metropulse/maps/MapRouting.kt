package com.scriptura.metropulse.maps

import com.scriptura.metropulse.core.JsonNode
import com.scriptura.metropulse.core.asArrItems
import com.scriptura.metropulse.core.asObjMap
import com.scriptura.metropulse.core.get
import com.scriptura.metropulse.core.parseJson
import com.scriptura.metropulse.update.httpGetString
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.floor

/* ── Maps directions — turn-by-turn routing ──────────────────────────────
 * DRIVE:  OSRM public demo server (router.project-osrm.org), car profile,
 *         full geometry + step maneuvers; BRouter car-fast as fallback.
 * WALK:   BRouter public API, trekking profile.
 * BIKE:   BRouter public API, fastbike profile.
 * Both are free public endpoints (no key). The route line is drawn by the
 * canvas; the native route panel shows distance / ETA / turn steps and the
 * voice guide announces upcoming maneuvers (VoiceGuidance). */

enum class RouteProfile(val id: String, val label: String) {
    DRIVE("drive", "Drive"),
    WALK("walk", "Walk"),
    BIKE("bike", "Cycle"),
}

data class RouteStep(
    val instruction: String,
    val distanceM: Double,
    val durationS: Double,
    val lng: Double,
    val lat: Double,
)

data class MapRoute(
    val profile: RouteProfile,
    val distanceM: Double,
    val durationS: Double,
    /** GeoJSON Feature document (LineString) handed to the canvas. */
    val geojson: String,
    /** west, south, east, north — camera fit for the whole line. */
    val bounds: List<Double>,
    val steps: List<RouteStep>,
    /** true when the route was computed ON THE PHONE (offline router). */
    val offline: Boolean = false,
)

object MapRouting {

    /** Fetches a route; null when every provider failed (offline / no data).
     *  When [regionId] names an installed offline region, the on-phone router
     *  (OfflineRouter — Vela-style offline routing) is the final fallback, so
     *  routes, distances, ETAs, steps and voice guidance keep working with
     *  no internet at all. */
    suspend fun route(
        profile: RouteProfile,
        fromLat: Double, fromLng: Double,
        toLat: Double, toLng: Double,
        regionId: String? = null,
    ): MapRoute? = withContext(Dispatchers.Default) {
        val online = when (profile) {
            RouteProfile.DRIVE ->
                osrm(fromLat, fromLng, toLat, toLng, profile)
                    ?: brouter(fromLat, fromLng, toLat, toLng, profile, "car-fast")
            RouteProfile.WALK ->
                brouter(fromLat, fromLng, toLat, toLng, profile, "trekking")
                    ?: osrm(fromLat, fromLng, toLat, toLng, profile)
            RouteProfile.BIKE ->
                brouter(fromLat, fromLng, toLat, toLng, profile, "fastbike")
                    ?: osrm(fromLat, fromLng, toLat, toLng, profile)
        }
        if (online != null) return@withContext online
        // offline fallback — route on the phone from the region's road graph
        val region = regionId?.takeUnless { it.isBlank() } ?: return@withContext null
        val path = MapRegionStore().regionFilePath(region, "map") ?: return@withContext null
        OfflineRouter.route(profile, path, fromLat, fromLng, toLat, toLng)
    }

    /* ── OSRM (driving) ─────────────────────────────────────────────── */

    private suspend fun osrm(
        fromLat: Double, fromLng: Double, toLat: Double, toLng: Double,
        profile: RouteProfile,
    ): MapRoute? {
        val url = "https://router.project-osrm.org/route/v1/driving/" +
            "$fromLng,$fromLat;$toLng,$toLat?overview=full&geometries=geojson&steps=true&annotations=false"
        val json = runCatching { httpGetString(url, 12_000) }.getOrNull() ?: return null
        return runCatching { parseOsrm(json, profile) }.getOrNull()
    }

    private fun parseOsrm(json: String, profile: RouteProfile): MapRoute? {
        val root = parseJson(json) ?: return null
        val route = root.asObjMap()?.get("routes")?.asArrItems()?.firstOrNull()
            ?.asObjMap() ?: return null
        val distance = (route["distance"] as? JsonNode.Num)?.value ?: return null
        val duration = (route["duration"] as? JsonNode.Num)?.value ?: 0.0
        val geometry = route["geometry"] ?: return null
        val geojson = geometry.toStringJson()
        val bounds = boundsOf(geometry)

        val steps = mutableListOf<RouteStep>()
        val legs = route["legs"]?.asArrItems().orEmpty()
        legs.forEach { leg ->
            val stepNodes = leg.asObjMap()?.get("steps")?.asArrItems().orEmpty()
            stepNodes.forEach { s ->
                val o = s.asObjMap() ?: return@forEach
                val d = (o["distance"] as? JsonNode.Num)?.value ?: 0.0
                val t = (o["duration"] as? JsonNode.Num)?.value ?: 0.0
                val loc = o["maneuver"]?.asObjMap()?.get("location")?.asArrItems()
                val lng = (loc?.getOrNull(0) as? JsonNode.Num)?.value ?: return@forEach
                val lat = (loc?.getOrNull(1) as? JsonNode.Num)?.value ?: return@forEach
                val maneuver = o["maneuver"]?.asObjMap()
                val type = str(maneuver, "type") ?: "continue"
                val modifier = str(maneuver, "modifier")
                val road = str(o, "name").orEmpty()
                steps += RouteStep(
                    instruction = osrmInstruction(type, modifier, road),
                    distanceM = d, durationS = t, lng = lng, lat = lat,
                )
            }
        }
        return MapRoute(profile, distance, duration, geojson, bounds, steps)
    }

    /** "turn left onto Butwal Road" style text from OSRM maneuver codes. */
    private fun osrmInstruction(type: String, modifier: String?, road: String): String {
        val onto = if (road.isNotBlank()) " onto $road" else ""
        val dir = when (modifier) {
            "left" -> "left"
            "right" -> "right"
            "sharp left" -> "sharp left"
            "sharp right" -> "sharp right"
            "slight left" -> "slight left"
            "slight right" -> "slight right"
            "straight" -> "straight"
            "uturn" -> "around"
            else -> ""
        }
        return when (type) {
            "depart" -> "Head$onto".replace("Head onto", "Head out")
            "arrive" -> "Arrive at your destination"
            "turn" -> if (dir.isEmpty()) "Turn$onto" else "Turn $dir$onto"
            "new name" -> "Continue$onto"
            "merge" -> if (dir.isEmpty()) "Merge$onto" else "Merge $dir$onto"
            "on ramp" -> if (dir.isEmpty()) "Take the ramp$onto" else "Take the ramp on the $dir$onto"
            "off ramp" -> if (dir.isEmpty()) "Take the exit$onto" else "Take the exit on the $dir$onto"
            "fork" -> if (dir.isEmpty()) "Keep$onto" else "Keep $dir at the fork$onto"
            "end of road" -> if (dir.isEmpty()) "At the end of the road, turn$onto" else "At the end of the road, turn $dir$onto"
            "continue" -> if (dir.isEmpty()) "Continue$onto" else "Continue $dir$onto"
            "roundabout" -> "Take the roundabout$onto"
            "rotary" -> "Take the roundabout$onto"
            "roundabout turn" -> if (dir.isEmpty()) "At the roundabout, turn$onto" else "At the roundabout, turn $dir$onto"
            "exit roundabout" -> "Exit the roundabout$onto"
            else -> if (dir.isEmpty()) "Continue$onto" else "Continue $dir$onto"
        }
    }

    /* ── BRouter (walking / cycling / fallback) ─────────────────────── */

    private suspend fun brouter(
        fromLat: Double, fromLng: Double, toLat: Double, toLng: Double,
        profile: RouteProfile, brouterProfile: String,
    ): MapRoute? {
        val url = "https://brouter.de/brouter?lonlats=" +
            "$fromLng,$fromLat|$toLng,$toLat&profile=$brouterProfile" +
            "&alternativeidx=0&format=geojson"
        val json = runCatching { httpGetString(url, 15_000) }.getOrNull() ?: return null
        return runCatching { parseBRouter(json, profile) }.getOrNull()
    }

    private fun parseBRouter(json: String, profile: RouteProfile): MapRoute? {
        val root = parseJson(json) ?: return null
        val feature = root.asObjMap()?.get("features")?.asArrItems()?.firstOrNull()
            ?.asObjMap() ?: return null
        val props = feature["properties"]?.asObjMap() ?: return null
        val distance = (props["distance"] as? JsonNode.Num)?.value ?: return null
        val duration = (props["time"] as? JsonNode.Num)?.value ?: 0.0
        val geometry = feature["geometry"] ?: return null
        val geojson = geometry.toStringJson()
        val bounds = boundsOf(geometry)

        /* BRouter messages: tab-separated "distance time … message" lines. */
        val steps = mutableListOf<RouteStep>()
        val messages = props["messages"]?.asArrItems().orEmpty()
        messages.forEach { m ->
            val line = (m as? JsonNode.Str)?.value ?: return@forEach
            val cols = line.split("\t")
            if (cols.size < 4) return@forEach
            val d = cols[0].toDoubleOrNull() ?: return@forEach
            val t = cols[1].toDoubleOrNull() ?: 0.0
            val text = cols.last().trim()
            if (text.isBlank()) return@forEach
            steps += RouteStep(text, d, t, 0.0, 0.0)
        }
        return MapRoute(profile, distance, duration, geojson, bounds, steps)
    }

    /* ── shared helpers ─────────────────────────────────────────────── */

    private fun str(map: Map<String, JsonNode>?, key: String): String? =
        (map?.get(key) as? JsonNode.Str)?.value

    private fun JsonNode.toStringJson(): String = when (this) {
        is JsonNode.Obj -> serialize(this)
        else -> "{}"
    }

    /** Minimal JSON re-serialization of the geometry node (org.json /
     *  NSJSONSerialization trees have no stable toString). */
    private fun serialize(node: JsonNode): String = when (node) {
        is JsonNode.Obj -> node.map.entries.joinToString(",", "{", "}") { (k, v) ->
            "\"" + k + "\":" + serialize(v)
        }
        is JsonNode.Arr -> node.items.joinToString(",", "[", "]") { serialize(it) }
        is JsonNode.Str -> "\"" + node.value
            .replace("\\", "\\\\").replace("\"", "\\\"")
            .replace("\n", "\\n").replace("\r", "\\r") + "\""
        is JsonNode.Num -> formatNum(node.value)
        is JsonNode.Bool -> node.value.toString()
        JsonNode.Null -> "null"
    }

    private fun formatNum(v: Double): String =
        if (v == floor(v) && !v.isInfinite() && kotlin.math.abs(v) < 1e15) {
            v.toLong().toString()
        } else {
            v.toString()
        }

    /** west, south, east, north over every coordinate pair in the geometry. */
    private fun boundsOf(geometry: JsonNode?): List<Double> {
        var w = Double.MAX_VALUE; var s = Double.MAX_VALUE
        var e = -Double.MAX_VALUE; var n = -Double.MAX_VALUE
        fun scan(node: JsonNode?) {
            when (node) {
                is JsonNode.Arr -> {
                    val pair = node.items
                    if (pair.size >= 2 && pair[0] is JsonNode.Num && pair[1] is JsonNode.Num) {
                        val lng = (pair[0] as JsonNode.Num).value
                        val lat = (pair[1] as JsonNode.Num).value
                        if (kotlin.math.abs(lng) <= 180 && kotlin.math.abs(lat) <= 90) {
                            w = minOf(w, lng); e = maxOf(e, lng)
                            s = minOf(s, lat); n = maxOf(n, lat)
                            return
                        }
                    }
                    node.items.forEach { scan(it) }
                }
                else -> { }
            }
        }
        scan(geometry)
        if (w == Double.MAX_VALUE) return emptyList()
        return listOf(w, s, e, n)
    }
}

/* ── formatting helpers shared with the UI ─────────────────────────────── */

fun formatDistance(m: Double): String = when {
    m >= 950 -> {
        val tenth = ((m / 100.0).toInt().coerceAtLeast(0)) / 10.0
        "${trimNum(tenth)} km"
    }
    else -> "${m.toInt().coerceAtLeast(0)} m"
}

fun formatDuration(seconds: Double): String {
    val total = seconds.toInt().coerceAtLeast(0)
    val h = total / 3600
    val min = (total % 3600) / 60
    return if (h > 0) "$h h $min min" else "$min min"
}

/** 1-decimal trim without String.format (common code must stay platform-free). */
fun trimNum(v: Double): String {
    val rounded = (v * 10).toInt() / 10.0
    return if (rounded == floor(rounded)) rounded.toLong().toString()
    else rounded.toString()
}
