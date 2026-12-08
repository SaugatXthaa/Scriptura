package com.scriptura.metropulse.maps

/* ── Mapbox Vector Tile (MVT) decoder — pure common Kotlin ──────────────
 * Minimal protobuf reader for the OpenMapTiles schema used by the offline
 * PMTiles regions: decodes layer names, keys/values, feature tags and the
 * MoveTo/LineTo/ClosePath geometry command streams into lng/lat polylines.
 * Powers offline place search (RegionPlaceIndex) and the offline router
 * (OfflineRouter) on both platforms. */

class MvtLayer(
    val name: String,
    val extent: Int,
    val features: List<MvtFeature>,
)

class MvtFeature(
    val id: Long?,
    val tags: Map<String, String>,
    /** polylines / rings as lng,lat pairs (already projected). */
    val lines: List<List<DoubleArray>>,
    /** 1 point, 2 line, 3 polygon. */
    val type: Int,
) {
    fun tag(key: String): String? = tags[key]
}

object Mvt {

    /** Decodes an MVT tile into layers, projecting geometries to lng/lat. */
    fun decode(tile: ByteArray, z: Int, x: Int, y: Int): List<MvtLayer> {
        val layers = mutableListOf<MvtLayer>()
        val p = Proto(tile)
        while (p.hasMore()) {
            val field = p.readTag()
            if (field.fieldNo == 3 && field.wireType == 2) {
                decodeLayer(p.readBytes(), z, x, y)?.let { layers.add(it) }
            } else {
                p.skipField(field.wireType)
            }
        }
        return layers
    }

    private fun decodeLayer(bytes: ByteArray, z: Int, x: Int, y: Int): MvtLayer? {
        val p = Proto(bytes)
        var name = ""
        var extent = 4096
        val featuresRaw = mutableListOf<ByteArray>()
        val keys = mutableListOf<String>()
        val values = mutableListOf<String>()
        while (p.hasMore()) {
            val field = p.readTag()
            when (field.fieldNo) {
                1 -> if (field.wireType == 2) name = p.readBytes().decodeToString()
                2 -> if (field.wireType == 2) featuresRaw.add(p.readBytes())
                3 -> if (field.wireType == 2) keys.add(p.readBytes().decodeToString())
                4 -> if (field.wireType == 2) values.add(decodeValue(p.readBytes()))
                5 -> if (field.wireType == 0) extent = p.readVarint().toInt()
                else -> p.skipField(field.wireType)
            }
        }
        if (name.isEmpty() || featuresRaw.isEmpty()) return null
        val features = featuresRaw.mapNotNull { decodeFeature(it, keys, values, extent, z, x, y) }
        return MvtLayer(name, extent, features)
    }

    /** Value message → printable string (string/number/bool). */
    private fun decodeValue(bytes: ByteArray): String {
        val p = Proto(bytes)
        while (p.hasMore()) {
            val field = p.readTag()
            when (field.fieldNo to field.wireType) {
                1 to 2 -> return p.readBytes().decodeToString()
                2 to 5 -> {
                    val bits = p.readFixed32()
                    return trimFloat(Float.fromBits(bits).toDouble())
                }
                3 to 1 -> {
                    val bits = p.readFixed64()
                    return trimFloat(Double.fromBits(bits))
                }
                4 to 0 -> return p.readVarint().toString()
                5 to 0 -> return p.readVarint().toString()
                6 to 0 -> return zigzag(p.readVarint()).toString()
                7 to 0 -> return (p.readVarint() != 0L).toString()
                else -> p.skipField(field.wireType)
            }
        }
        return ""
    }

    private fun trimFloat(v: Double): String {
        val rounded = (v * 1000).toLong() / 1000.0
        return if (rounded == rounded.toLong().toDouble()) rounded.toLong().toString() else rounded.toString()
    }

    private fun decodeFeature(
        bytes: ByteArray,
        keys: List<String>,
        values: List<String>,
        extent: Int,
        z: Int,
        x: Int,
        y: Int,
    ): MvtFeature? {
        val p = Proto(bytes)
        var id: Long? = null
        val rawTags = mutableListOf<Long>()
        var type = 0
        var geometry: ByteArray? = null
        while (p.hasMore()) {
            val field = p.readTag()
            when (field.fieldNo) {
                1 -> if (field.wireType == 0) id = p.readVarint()
                2 -> if (field.wireType == 2) {
                    // tags are a PACKED varint sequence — no inner tags, just
                    // raw varints until the buffer ends
                    val tp = Proto(p.readBytes())
                    while (tp.hasMore()) {
                        rawTags.add(tp.readVarint())
                    }
                }
                3 -> if (field.wireType == 0) type = p.readVarint().toInt()
                4 -> if (field.wireType == 2) geometry = p.readBytes()
                else -> p.skipField(field.wireType)
            }
        }
        val geo = geometry ?: return null
        val lines = decodeGeometry(geo, extent, z, x, y)
        if (lines.isEmpty()) return null
        val tags = HashMap<String, String>(rawTags.size / 2 + 1)
        if (rawTags.size % 2 == 0) {
            var i = 0
            while (i + 1 < rawTags.size) {
                val ki = rawTags[i].toInt()
                val vi = rawTags[i + 1].toInt()
                val k = keys.getOrNull(ki)
                val v = values.getOrNull(vi)
                if (k != null && v != null) tags[k] = v
                i += 2
            }
        }
        return MvtFeature(id, tags, lines, type)
    }

    private fun decodeGeometry(bytes: ByteArray, extent: Int, z: Int, x: Int, y: Int): List<List<DoubleArray>> {
        val p = Proto(bytes)
        var cx = 0L
        var cy = 0L
        val out = mutableListOf<List<DoubleArray>>()
        var cur = mutableListOf<DoubleArray>()
        while (p.hasMore()) {
            val cmd = p.readVarint().toInt()
            val op = cmd and 0x7
            val count = cmd shr 3
            when (op) {
                1 -> { // MoveTo — ends the current line, starts a new one
                    if (cur.isNotEmpty()) { out.add(cur); cur = mutableListOf() }
                    var i = 0
                    while (i < count) {
                        cx += zigzag(p.readVarint())
                        cy += zigzag(p.readVarint())
                        cur.add(tilePointToLngLat(cx.toDouble(), cy.toDouble(), extent, z, x, y))
                        i++
                    }
                }
                2 -> { // LineTo
                    var i = 0
                    while (i < count) {
                        cx += zigzag(p.readVarint())
                        cy += zigzag(p.readVarint())
                        cur.add(tilePointToLngLat(cx.toDouble(), cy.toDouble(), extent, z, x, y))
                        i++
                    }
                }
                7 -> { // ClosePath — repeat the ring's first point
                    if (cur.isNotEmpty()) cur.add(cur.first())
                }
                else -> return out // unknown command — keep what we decoded
            }
        }
        if (cur.isNotEmpty()) out.add(cur)
        return out
    }

    private fun zigzag(v: Long): Long = (v shr 1) xor -(v and 1)

    fun tilePointToLngLat(px: Double, py: Double, extent: Int, z: Int, x: Int, y: Int): DoubleArray {
        val n = 1 shl z
        val fx = (x + px / extent) / n
        val fy = (y + py / extent) / n
        val lng = fx * 360.0 - 180.0
        val latN = kotlin.math.PI - 2.0 * kotlin.math.PI * fy
        val lat = 180.0 / kotlin.math.PI * kotlin.math.atan(0.5 * (kotlin.math.exp(latN) - kotlin.math.exp(-latN)))
        return doubleArrayOf(lng, lat)
    }
}

/* ── minimal protobuf wire reader (common code, no deps) ──────────────── */

class Proto(private val buf: ByteArray) {
    var pos: Int = 0
        private set

    class Field(val fieldNo: Int, val wireType: Int)

    fun hasMore(): Boolean = pos < buf.size

    fun readVarint(): Long {
        var shift = 0
        var v = 0L
        while (true) {
            require(pos < buf.size) { "varint out of range" }
            val b = buf[pos].toInt() and 0xFF
            pos++
            v = v or ((b and 0x7F).toLong() shl shift)
            if (b and 0x80 == 0) break
            shift += 7
            if (shift > 63) break
        }
        return v
    }

    fun readTag(): Field {
        val t = readVarint()
        return Field((t ushr 3).toInt(), (t and 0x7).toInt())
    }

    fun readFixed32(): Int {
        require(pos + 4 <= buf.size) { "fixed32 out of range" }
        var v = 0
        for (i in 0 until 4) v = v or ((buf[pos + i].toInt() and 0xFF) shl (8 * i))
        pos += 4
        return v
    }

    fun readFixed64(): Long {
        require(pos + 8 <= buf.size) { "fixed64 out of range" }
        var v = 0L
        for (i in 0 until 8) v = v or ((buf[pos + i].toLong() and 0xFF) shl (8 * i))
        pos += 8
        return v
    }

    fun readBytes(): ByteArray {
        val len = readVarint().toInt()
        require(len >= 0 && pos + len <= buf.size) { "bytes out of range" }
        val out = buf.copyOfRange(pos, pos + len)
        pos += len
        return out
    }

    fun skipField(wireType: Int) {
        when (wireType) {
            0 -> readVarint()
            1 -> pos += 8
            2 -> {
                val len = readVarint().toInt()
                pos += len
            }
            5 -> pos += 4
            else -> error("cannot skip wire type $wireType")
        }
    }
}
