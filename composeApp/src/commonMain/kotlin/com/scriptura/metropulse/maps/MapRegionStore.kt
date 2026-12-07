package com.scriptura.metropulse.maps

/* ── MetroPulse Maps — 100% offline map feature ──────────────────────────
 * One installed region = a directory of plain artifact files:
 *   map.pmtiles   vector tiles (OpenMapTiles schema, PMTiles archive)
 *   search.db     SQLite FTS5 full-text search index (phase 2)
 *   routing.db    road graph for turn-by-turn (phase 2)
 * Partial downloads carry a ".part" suffix until verified and committed.
 * The platform map interceptors read region files and bundled web assets
 * directly from these paths; everything below is the common contract. */

class MapInstalledRegion(val id: String, val artifacts: List<String>)

expect class MapRegionStore() {
    /** Copies the bundled demo region (Liechtenstein) into app storage on
     * first use so Maps works offline right after install. Safe to call
     * repeatedly; skips when the demo already exists. */
    fun ensureBundledDemoRegion()

    fun installedRegions(): List<MapInstalledRegion>

    fun hasArtifact(regionId: String, artifact: String): Boolean

    /** Appends bytes to the region's "<artifact>.part" partial file. */
    fun appendPartial(regionId: String, artifact: String, bytes: ByteArray)

    /** Current size of the partial download, 0 when none exists. */
    fun partialBytes(regionId: String, artifact: String): Long

    /** Absolute path of the "<artifact>.part" partial file (platform
     * downloaders use it to move streamed temp files into place). */
    fun partialPath(regionId: String, artifact: String): String?

    /** Renames the partial to the final artifact name. */
    fun commitPartial(regionId: String, artifact: String)

    /** Deletes the partial (checksum failure / restart). */
    fun discardPartial(regionId: String, artifact: String)

    /** Removes every file of the region. */
    fun deleteRegion(regionId: String)

    /** SHA-256 of the partial file (hex, lowercase) — used to verify the
     * download before committing. */
    fun partialSha256(regionId: String, artifact: String): String?

    /** Absolute path of the artifact file, or null when not installed.
     * The platform map interceptors use this to serve tiles. */
    fun regionFilePath(regionId: String, artifact: String): String?

    /** Bytes of a bundled web asset ("web/index.html", "vendor/x.js",
     * "glyphs/<font>/<range>.pbf") or null when the asset does not exist. */
    fun bundledAssetBytes(assetPath: String): ByteArray?
}
