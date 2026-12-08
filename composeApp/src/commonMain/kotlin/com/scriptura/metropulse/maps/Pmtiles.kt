package com.scriptura.metropulse.maps

/* ── PMTiles v3 archive reader — pure common Kotlin ─────────────────────
 * Implements the PMTiles v3 spec exactly:
 *   • little-endian 127-byte header (root dir / metadata / leaf dirs /
 *     tile data offsets and lengths, compression, zooms, positions as
 *     int32 ×10⁷)
 *   • COLUMNAR directories: num_entries, then all tile_ids (delta
 *     encoded), then all run_lengths, then all lengths, then all offsets
 *     (offset varint is `offset+1`, or 0 when the blob is contiguous with
 *     the previous entry's offset+length)
 *   • tile offsets are relative to tile_data_offset; leaf directory
 *     offsets relative to leaf_directories_offset
 *   • gzip-compressed directories / metadata / tiles (detected by magic
 *     bytes, never trusted from the header), decoded by the pure-Kotlin
 *     Inflate — no platform gzip API needed on ANY platform.
 * Powers offline place search + the offline router on Android and iOS. */

data class PmtilesEntry(val tileId: Long, val offset: Long, val length: Long, val runLength: Long)

/** Closing use() shared by the offline engine (RegionPlaceIndex, OfflineRouter). */
internal inline fun <T> PmtilesArchive.use(block: (PmtilesArchive) -> T): T {
    try {
        return block(this)
    } finally {
        runCatching { close() }
    }
}

class PmtilesArchive(private val reader: PlatformRandomReader) {

    var minZoom: Int = 0; private set
    var maxZoom: Int = 14; private set
    var centerZoom: Int = 0; private set
    var centerLng: Double = 0.0; private set
    var centerLat: Double = 0.0; private set
    var boundsW: Double = 0.0; private set
    var boundsS: Double = 0.0; private set
    var boundsE: Double = 0.0; private set
    var boundsN: Double = 0.0; private set

    private var rootOffset = 0L
    private var rootBytes = 0L
    private var metaOffset = 0L
    private var metaBytes = 0L
    private var leafOffset = 0L
    private var tileDataOffset = 0L
    private var rootDir: List<PmtilesEntry>? = null
    private val leafCache = HashMap<Long, List<PmtilesEntry>>()

    init {
        val head = reader.readAt(0, 127) ?: error("PMTiles: cannot read header")
        val magic = String(head, 0, 7, Charsets.UTF_8)
        require(magic == "PMTiles") { "not a PMTiles archive" }
        val version = head[7].toInt() and 0xFF
        require(version == 3) { "unsupported PMTiles version $version" }
        rootOffset = leU64(head, 8)
        rootBytes = leU64(head, 16)
        metaOffset = leU64(head, 24)
        metaBytes = leU64(head, 32)
        leafOffset = leU64(head, 40)
        tileDataOffset = leU64(head, 56)
        minZoom = head[100].toInt() and 0xFF
        maxZoom = head[101].toInt() and 0xFF
        boundsW = i32E7(head, 102)
        boundsS = i32E7(head, 106)
        boundsE = i32E7(head, 110)
        boundsN = i32E7(head, 114)
        centerZoom = head[118].toInt() and 0xFF
        centerLng = i32E7(head, 119)
        centerLat = i32E7(head, 123)
    }

    fun close() = reader.close()

    private fun leU64(b: ByteArray, off: Int): Long {
        var v = 0L
        for (i in 7 downTo 0) v = (v shl 8) or (b[off + i].toLong() and 0xFF)
        return v
    }

    private fun i32E7(b: ByteArray, off: Int): Double {
        var v = 0
        for (i in 3 downTo 0) v = (v shl 8) or (b[off + i].toInt() and 0xFF)
        return v / 1e7
    }

    /** Full tile-data range lookup → (absOffset, length) or null. */
    fun tileRange(z: Int, x: Int, y: Int): Pair<Long, Long>? {
        val id = tileIdOf(z, x, y)
        val root = rootDir ?: decodeRoot()
        val entry = findEntry(root, id) ?: return null
        if (entry.runLength > 0) return (tileDataOffset + entry.offset) to entry.length
        // runLength == 0 → leaf directory pointer
        val leaf = leafCache.getOrPut(entry.offset) {
            decodeLeaf(leafOffset + entry.offset, entry.length)
        }
        val leafHit = findEntry(leaf, id) ?: return null
        if (leafHit.runLength <= 0) return null
        return (tileDataOffset + leafHit.offset) to leafHit.length
    }

    fun tileBytes(z: Int, x: Int, y: Int): ByteArray? {
        val range = tileRange(z, x, y) ?: return null
        val raw = reader.readAt(range.first, range.second.toInt()) ?: return null
        return if (raw.size > 2 && raw[0] == 0x1f.toByte() && raw[1] == 0x8b.toByte()) {
            gunzipBytes(raw)
        } else raw
    }

    fun metadataJson(): ByteArray? {
        if (metaBytes <= 0L) return null
        val raw = reader.readAt(metaOffset, metaBytes.toInt()) ?: return null
        return if (raw.size > 2 && raw[0] == 0x1f.toByte() && raw[1] == 0x8b.toByte()) gunzipBytes(raw) else raw
    }

    private fun decodeRoot(): List<PmtilesEntry> {
        val raw = reader.readAt(rootOffset, rootBytes.toInt()) ?: return emptyList()
        val dir = sniffGunzip(raw)
        val entries = decodeDirectory(dir)
        rootDir = entries
        return entries
    }

    private fun decodeLeaf(offset: Long, length: Long): List<PmtilesEntry> {
        if (length <= 0 || offset < 0) return emptyList()
        val raw = reader.readAt(offset, length.toInt()) ?: return emptyList()
        val dir = sniffGunzip(raw)
        return decodeDirectory(dir)
    }

    private fun sniffGunzip(raw: ByteArray): ByteArray =
        if (raw.size > 2 && raw[0] == 0x1f.toByte() && raw[1] == 0x8b.toByte()) {
            gunzipBytes(raw) ?: raw
        } else raw

    /** Binary search for the entry whose tile-id range covers [id]. Entries
     *  are sorted by tile_id; a hit entry covers [tileId, nextTileId). */
    private fun findEntry(entries: List<PmtilesEntry>, id: Long): PmtilesEntry? {
        var lo = 0
        var hi = entries.size - 1
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            val e = entries[mid]
            val end = if (mid + 1 < entries.size) entries[mid + 1].tileId else Long.MAX_VALUE
            when {
                id < e.tileId -> hi = mid - 1
                id >= end -> lo = mid + 1
                else -> return e
            }
        }
        return null
    }

    companion object {
        fun open(path: String): PmtilesArchive = PmtilesArchive(PlatformRandomReader(path))

        /** PMTiles tile id for (z,x,y): zoom levels are concatenated along the
         *  Hilbert curve, so zoom z occupies ids [(4^z − 1)/3, (4^(z+1) − 1)/3)
         *  and the id is the zoom base PLUS the position on that zoom's curve. */
        fun tileIdOf(z: Int, x: Int, y: Int): Long {
            val zoomBase = ((1L shl (2 * z)) - 1L) / 3L
            val n = 1L shl z
            var d: Long = 0
            var sx: Long = x.toLong()
            var sy: Long = y.toLong()
            var s = n / 2L
            while (s > 0) {
                val rx = if ((sx and s) != 0L) 1L else 0L
                val ry = if ((sy and s) != 0L) 1L else 0L
                d += s * s * (3L * rx xor ry)
                if (ry == 0L) {
                    if (rx == 1L) {
                        sx = s - 1L - sx
                        sy = s - 1L - sy
                    }
                    val tmp = sx
                    sx = sy
                    sy = tmp
                }
                s = s shr 1
            }
            return zoomBase + d
        }

        /** Columnar directory decode (spec §3.4):
         *  num_entries, tile_ids (delta), run_lengths, lengths, offsets
         *  (varint is offset+1, or 0 when contiguous with prev offset+length). */
        private fun decodeDirectory(buf: ByteArray): List<PmtilesEntry> {
            var i = 0
            fun varint(): Long {
                var shift = 0
                var v = 0L
                while (i < buf.size) {
                    val b = buf[i].toInt() and 0xFF
                    i++
                    v = v or ((b and 0x7F).toLong() shl shift)
                    if (b and 0x80 == 0) break
                    shift += 7
                    if (shift > 63) break
                }
                return v
            }
            val n = varint().toInt()
            if (n <= 0 || n > 50_000_000) return emptyList()
            val tids = LongArray(n)
            var lastId = 0L
            for (k in 0 until n) {
                val v = varint()
                lastId = if (k == 0) v else lastId + v
                tids[k] = lastId
            }
            val runs = LongArray(n)
            for (k in 0 until n) runs[k] = varint()
            val lens = LongArray(n)
            for (k in 0 until n) lens[k] = varint()
            val out = ArrayList<PmtilesEntry>(n)
            var prevOff = 0L
            var prevLen = 0L
            for (k in 0 until n) {
                val v = varint()
                val off = if (v == 0L) {
                    if (k == 0) 0L else prevOff + prevLen
                } else v - 1L
                out.add(PmtilesEntry(tids[k], off, lens[k], runs[k]))
                prevOff = off
                prevLen = lens[k]
            }
            return out
        }
    }
}
