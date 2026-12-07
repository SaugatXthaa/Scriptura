package com.scriptura.metropulse.maps

import com.scriptura.metropulse.core.JsonNode
import com.scriptura.metropulse.core.asArrItems
import com.scriptura.metropulse.core.asNum
import com.scriptura.metropulse.core.asObjMap
import com.scriptura.metropulse.core.asStr
import com.scriptura.metropulse.core.parseJson

/* Region catalog. The live catalog is fetched from the GitHub "regions"
 * release; a bundled copy guarantees the region manager also works offline. */

data class MapRegionEntry(
    val id: String,
    val name: String,
    val country: String,
    /** west, south, east, north (degrees) — used to fit the map on open. */
    val bounds: List<Double>,
    val sizeMb: Int,
    /** artifact key ("map" / "search" / "routing") -> file name on the release. */
    val artifacts: Map<String, String>,
    /** artifact key -> expected SHA-256 (hex); empty when unknown. */
    val sha256: Map<String, String>,
    val bundled: Boolean,
) {
    val boundsValid: Boolean get() = bounds.size == 4 && bounds.all { it.isFinite() }
}

object RegionCatalog {
    const val RELEASE_BASE = "https://github.com/SaugatXthaa/Scriptura/releases/download/regions"
    const val CATALOG_URL = "$RELEASE_BASE/regions.json"

    fun parse(text: String): List<MapRegionEntry> {
        val root = parseJson(text) ?: return emptyList()
        val regions = root.asObjMap()?.get("regions")?.asArrItems() ?: return emptyList()
        return regions.mapNotNull { item -> parseRegion(item) }
    }

    private fun parseRegion(item: JsonNode?): MapRegionEntry? {
        val map = item?.asObjMap() ?: return null
        val id = map["id"].asStr() ?: return null
        val artifacts = mutableMapOf<String, String>()
        map["artifacts"]?.asObjMap()?.forEach { (k, v) -> v.asStr()?.let { artifacts[k] = it } }
        if (artifacts.isEmpty()) return null
        val hashes = mutableMapOf<String, String>()
        map["sha256"]?.asObjMap()?.forEach { (k, v) -> v.asStr()?.let { hashes[k] = it } }
        return MapRegionEntry(
            id = id,
            name = map["name"].asStr() ?: id,
            country = map["country"].asStr() ?: "",
            bounds = map["bounds"]?.asArrItems()?.mapNotNull { it.asNum() } ?: emptyList(),
            sizeMb = map["sizeMb"].asNum()?.toInt() ?: 0,
            artifacts = artifacts,
            sha256 = hashes,
            bundled = map["bundled"].asNum()?.toInt() == 1,
        )
    }

    /* Bundled fallback catalog — the demo region shipped inside the app.
     * Kept in sync with map-assets/data by the release pipeline. */
    fun bundled(): List<MapRegionEntry> = parse(BUNDLED_CATALOG_JSON)

    private const val BUNDLED_CATALOG_JSON = """{"schema":1,"regions":[
      {"id":"liechtenstein","name":"Liechtenstein (demo)","country":"Liechtenstein",
       "bounds":[9.4711,47.0477,9.6362,47.2713],"sizeMb":3,
       "artifacts":{"map":"liechtenstein-map.pmtiles"},
       "sha256":{"map":"7644ebdf336c7eb49fc08c02504e8c92f30f996bf2ed30e4f571fe2a2941d8cc"},"bundled":1}
    ]}"""
}
