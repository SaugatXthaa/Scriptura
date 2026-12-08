package com.scriptura.metropulse.maps

import kotlin.concurrent.Volatile
import kotlin.math.abs

/* ── Offline region place search (Vela-class offline search) ────────────
 * Builds a searchable place index from the INSTALLED region's PMTiles
 * archive entirely on the phone: decodes the 'place' and 'mountain_peak'
 * label layers from the low/medium zoom tiles (OpenMapTiles schema) into
 * (name, kind, rank, lng, lat) rows and answers substring queries with no
 * network. Runs on both Android and iOS from this one common file.
 *
 * The index is process-wide and rebuilt when the region file changes. */

object RegionPlaceIndex {

    data class Row(
        val name: String,
        val nameLatin: String?,
        val kind: String,
        val rank: Int,
        val lat: Double,
        val lng: Double,
    ) {
        fun matches(queryLower: String): Boolean =
            name.lowercase().contains(queryLower) ||
                (nameLatin?.lowercase()?.contains(queryLower) == true)
    }

    /* Single-entry cache — one installed region is the real usage pattern.
     * A concurrent double-build is harmless (the second build wins). */
    @Volatile
    private var cacheEntry: Pair<String, Pair<Long, List<Row>>>? = null

    /** Loads (or reuses) the index for a region artifact file. */
    fun rowsFor(regionPath: String): List<Row> {
        val len = runCatching {
            PlatformRandomReader(regionPath).use { r -> r.length }
        }.getOrDefault(0L)
        val cached = cacheEntry
        if (cached != null && cached.first == regionPath && cached.second.first == len) {
            return cached.second.second
        }
        val rows = buildIndex(regionPath)
        cacheEntry = regionPath to (len to rows)
        return rows
    }

    private inline fun <T> PlatformRandomReader.use(block: (PlatformRandomReader) -> T): T {
        try {
            return block(this)
        } finally {
            runCatching { close() }
        }
    }

    /** Substring search ranked like a place finder: rank class first, then
     *  shorter names. Returns at most [limit] rows. */
    fun search(regionPath: String, query: String, limit: Int = 12): List<Row> {
        val q = query.trim().lowercase()
        if (q.length < 2) return emptyList()
        val rows = rowsFor(regionPath)
        if (rows.isEmpty()) return emptyList()
        return rows.filter { it.matches(q) }
            .sortedWith(compareBy({ it.rank }, { it.name.length }))
            .take(limit)
    }

    /* ── index build ────────────────────────────────────────────────────── */

    /** Zooms whose 'place' features carry the world/country/city/town set. */
    private val INDEX_ZOOMS = intArrayOf(3, 4, 5, 6, 7, 8, 9, 10, 11)

    private fun rankFor(cls: String): Int = when (cls) {
        "country" -> 0
        "state" -> 1
        "city" -> 2
        "town" -> 3
        "suburb" -> 4
        "village" -> 5
        "hamlet" -> 6
        "neighbourhood" -> 7
        else -> 8
    }

    private fun buildIndex(regionPath: String): List<Row> {
        val rows = mutableListOf<Row>()
        try {
            PmtilesArchive.open(regionPath).use { archive ->
                // restrict the scan to the region's own bounds (metadata JSON)
                val bounds = regionBounds(archive)
                val maxZ = archive.maxZoom.coerceIn(0, 14)
                for (z in INDEX_ZOOMS) {
                    if (z > maxZ) continue
                    val n = 1 shl z
                    // tile range covering the region bounds at this zoom
                    val tx0 = if (bounds != null) lngToTileX(z, bounds[0]) else 0
                    val tx1 = if (bounds != null) lngToTileX(z, bounds[2]) else n - 1
                    val ty0 = if (bounds != null) latToTileY(z, bounds[3]) else 0
                    val ty1 = if (bounds != null) latToTileY(z, bounds[1]) else n - 1
                    for (x in tx0..tx1) {
                        for (y in ty0..ty1) {
                            val tile = runCatching { archive.tileBytes(z, x, y) }.getOrNull() ?: continue
                            val layers = runCatching { Mvt.decode(tile, z, x, y) }.getOrNull() ?: continue
                            for (layer in layers) {
                                if (layer.name != "place" && layer.name != "mountain_peak") continue
                                for (f in layer.features) {
                                    if (f.type != 1 || f.lines.isEmpty() || f.lines[0].isEmpty()) continue
                                    val pt = f.lines[0][0]
                                    val name = f.tag("name") ?: continue
                                    val latin = f.tag("name:latin")
                                    val kind = when (layer.name) {
                                        "mountain_peak" -> "peak"
                                        else -> f.tag("class") ?: layer.name
                                    }
                                    rows.add(
                                        Row(
                                            name = name,
                                            nameLatin = latin,
                                            kind = kind,
                                            rank = rankFor(kind),
                                            lat = pt[1],
                                            lng = pt[0],
                                        ),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        } catch (_: Throwable) {
            // a broken archive must never crash the app — empty index
        }
        // de-dupe by name (the same place is labelled at several zooms) —
        // the sort puts the best-ranked copy first, so the first survives
        val seen = HashSet<String>(rows.size * 2)
        return rows.sortedWith(compareBy({ it.rank }, { it.name }))
            .filter { r ->
                val key = r.name.lowercase()
                seen.add(key)
            }
    }

    /* ── tile math helpers ──────────────────────────────────────────────── */

    /** Region bounds [w,s,e,n] from the PMTiles header (little-endian int32
     *  ×10⁷); null when absent (then the full world tile range is scanned
     *  at the low zooms). */
    private fun regionBounds(archive: PmtilesArchive): List<Double>? {
        val w = archive.boundsW; val e = archive.boundsE
        return if (w != 0.0 || e != 0.0) listOf(w, archive.boundsS, e, archive.boundsN) else null
    }

    private fun lngToTileX(z: Int, lng: Double): Int {
        val n = 1 shl z
        return ((lng + 180.0) / 360.0 * n).toInt().coerceIn(0, n - 1)
    }

    private fun latToTileY(z: Int, lat: Double): Int {
        val n = 1 shl z
        val rad = lat * kotlin.math.PI / 180.0
        val y = (1.0 - kotlin.math.ln(kotlin.math.tan(rad) + 1.0 / kotlin.math.cos(rad)) / kotlin.math.PI) / 2.0 * n
        return y.toInt().coerceIn(0, n - 1)
    }
}
