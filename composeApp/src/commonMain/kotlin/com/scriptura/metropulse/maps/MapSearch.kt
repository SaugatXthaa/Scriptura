package com.scriptura.metropulse.maps

import com.scriptura.metropulse.core.JsonNode
import com.scriptura.metropulse.core.asArrItems
import com.scriptura.metropulse.core.asObjMap
import com.scriptura.metropulse.core.parseJson
import com.scriptura.metropulse.update.httpGetString
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/* ── Maps search — the Google-Maps-class place finder ────────────────────
 * ONLINE: Photon geocoder (photon.komoot.io — the OSM-based geocoder, free,
 * no API key, CORS-friendly). World-wide place / street / POI search with
 * language-aware results, plus reverse geocoding for map taps.
 * OFFLINE: the canvas answers queryRegionPlaces from the installed region's
 * loaded place features (see app.js); MapsScreen merges both sources. */

data class MapSearchResult(
    val name: String,
    val detail: String,
    val lat: Double,
    val lng: Double,
    val kind: String,
    /** true when the hit came from the offline region (not Photon). */
    val offline: Boolean = false,
)

object MapSearch {

    private const val PHOTON = "https://photon.komoot.io"

    /** Full-text place search ("Kathmandu", "Eiffel Tower", "Palpa Bazaar"). */
    suspend fun geocode(query: String, lang: String = "en"): List<MapSearchResult> =
        withContext(Dispatchers.Default) {
            val q = query.trim()
            if (q.length < 2) return@withContext emptyList()
            val url = "$PHOTON/api/?q=${enc(q)}&limit=12&lang=${enc(lang)}"
            val json = runCatching { httpGetString(url, 9_000) }.getOrNull()
                ?: return@withContext emptyList()
            runCatching { parseFeatures(json, offline = false) }.getOrDefault(emptyList())
        }

    /** What place is at this tap? Powers the native place card. */
    suspend fun reverseGeocode(lat: Double, lng: Double): MapSearchResult? =
        withContext(Dispatchers.Default) {
            val url = "$PHOTON/reverse?lon=$lng&lat=$lat&limit=1&lang=en"
            val json = runCatching { httpGetString(url, 8_000) }.getOrNull()
                ?: return@withContext null
            runCatching { parseFeatures(json, offline = false).firstOrNull() }.getOrNull()
        }

    /* ── GeoJSON FeatureCollection parsing (Photon flavor) ─────────── */

    private fun parseFeatures(json: String, offline: Boolean): List<MapSearchResult> {
        val root = parseJson(json) ?: return emptyList()
        val features = root.asObjMap()?.get("features")?.asArrItems() ?: return emptyList()
        return features.mapNotNull { f ->
            val geom = f.asObjMap()?.get("geometry")?.asObjMap() ?: return@mapNotNull null
            val coords = geom["coordinates"]?.asArrItems() ?: return@mapNotNull null
            val lng = (coords.getOrNull(0) as? JsonNode.Num)?.value ?: return@mapNotNull null
            val lat = (coords.getOrNull(1) as? JsonNode.Num)?.value ?: return@mapNotNull null
            val p = f.asObjMap()?.get("properties")?.asObjMap()
            val name = p?.get("name")?.let { (it as? JsonNode.Str)?.value }.takeUnless { it.isNullOrBlank() }
                ?: return@mapNotNull null
            val detail = listOfNotNull(
                p?.let { str(it, "street") },
                p?.let { str(it, "city") },
                p?.let { str(it, "county") },
                p?.let { str(it, "state") },
                p?.let { str(it, "country") },
            ).distinct().take(3).joinToString(", ")
            val kind = str(p, "osm_key") ?: str(p, "osm_value") ?: "place"
            MapSearchResult(name, detail, lat, lng, kind, offline)
        }
    }

    private fun str(map: Map<String, JsonNode>?, key: String): String? {
        val v = map?.get(key) ?: return null
        return (v as? JsonNode.Str)?.value
    }

    /** Percent-encodes a query parameter: unreserved ASCII passes through,
     *  everything else (including Nepali/Devanagari) is UTF-8 percent-escaped
     *  — plain "%NN" of the raw codepoint would corrupt multi-byte scripts. */
    private fun enc(s: String): String = buildString {
        val safe = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_.~"
        s.encodeToByteArray().forEach { b ->
            val v = b.toInt() and 0xFF
            if (safe.contains(v.toChar())) append(v.toChar())
            else append('%').append(v.toString(16).padStart(2, '0').uppercase())
        }
    }
}
