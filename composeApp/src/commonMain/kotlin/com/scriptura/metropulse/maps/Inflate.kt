package com.scriptura.metropulse.maps

/* ── Pure-Kotlin GZIP/DEFLATE decoder ────────────────────────────────────
 * Portable inflate used where the platform gzip API is unavailable (the
 * Kotlin/Native iOS build reads PMTiles metadata/directories inside the
 * framework-free single-binary IPA — no zlib binding, no NSData API).
 * Implements RFC 1950/1951/1952 with the classic puff-style canonical
 * Huffman walk. Correctness proven against the real region archives in the
 * JVM test harness; a corrupt stream fails gracefully (null), never throws
 * to the caller. */

object Inflate {

    private class BitReader(val data: ByteArray) {
        var pos = 0
        var bitBuf = 0
        var bitCnt = 0

        fun bits(need: Int): Int {
            var value = bitBuf
            while (bitCnt < need) {
                if (pos >= data.size) throw IndexOutOfBoundsException("deflate stream truncated")
                value = value or ((data[pos++].toInt() and 0xFF) shl bitCnt)
                bitCnt += 8
            }
            bitBuf = value ushr need
            bitCnt -= need
            return value and ((1 shl need) - 1)
        }

        fun alignByte() {
            bitBuf = 0
            bitCnt = 0
        }
    }

    private class Huffman(val counts: IntArray, val symbols: IntArray) {
        companion object {
            /** Canonical Huffman construction from code lengths (puff.c). */
            fun build(lengths: IntArray): Huffman {
                val counts = IntArray(16)
                for (len in lengths) {
                    if (len in 1..15) counts[len]++
                }
                val offs = IntArray(16)
                var total = 0
                for (i in 1 until 16) {
                    offs[i] = total
                    total += counts[i]
                }
                val symbols = IntArray(total)
                for (sym in lengths.indices) {
                    val len = lengths[sym]
                    if (len in 1..15) {
                        symbols[offs[len]++] = sym
                    }
                }
                return Huffman(counts, symbols)
            }
        }

        fun decode(br: BitReader): Int {
            var code = 0
            var first = 0
            var index = 0
            for (len in 1 until 16) {
                code = code or br.bits(1)
                val count = counts[len]
                if (code - first < count) return symbols[index + (code - first)]
                index += count
                first += count
                first = first shl 1
                code = code shl 1
            }
            throw IllegalStateException("invalid huffman code")
        }
    }

    private val LEN_BASE = intArrayOf(
        3, 4, 5, 6, 7, 8, 9, 10, 11, 13, 15, 17, 19, 23, 27, 31,
        35, 43, 51, 59, 67, 83, 99, 115, 131, 163, 195, 227, 258,
    )
    private val LEN_EXTRA = intArrayOf(
        0, 0, 0, 0, 0, 0, 0, 0, 1, 1, 1, 1, 2, 2, 2, 2,
        3, 3, 3, 3, 4, 4, 4, 4, 5, 5, 5, 5, 0,
    )
    private val DIST_BASE = intArrayOf(
        1, 2, 3, 4, 5, 7, 9, 13, 17, 25, 33, 49, 65, 97, 129, 193,
        257, 385, 513, 769, 1025, 1537, 2049, 3073, 4097, 6145,
        8193, 12289, 16385, 24577,
    )
    private val DIST_EXTRA = intArrayOf(
        0, 0, 0, 0, 1, 1, 2, 2, 3, 3, 4, 4, 5, 5, 6, 6,
        7, 7, 8, 8, 9, 9, 10, 10, 11, 11, 12, 12, 13, 13,
    )
    private val CLEN_ORDER = intArrayOf(16, 17, 18, 0, 8, 7, 9, 6, 10, 5, 11, 4, 12, 3, 13, 2, 14, 1, 15)

    private fun fixedLitHuffman(): Huffman {
        val lengths = IntArray(288)
        for (i in 0 until 144) lengths[i] = 8
        for (i in 144 until 256) lengths[i] = 9
        for (i in 256 until 280) lengths[i] = 7
        for (i in 280 until 288) lengths[i] = 8
        return Huffman.build(lengths)
    }

    private fun fixedDistHuffman(): Huffman = Huffman.build(IntArray(30) { 5 })

    private fun dynamicHuffman(br: BitReader): Pair<Huffman, Huffman> {
        val hlit = br.bits(5) + 257
        val hdist = br.bits(5) + 1
        val hclen = br.bits(4) + 4
        val clenLengths = IntArray(19)
        for (i in 0 until hclen) clenLengths[CLEN_ORDER[i]] = br.bits(3)
        val clenHuff = Huffman.build(clenLengths)

        val lengths = IntArray(hlit + hdist)
        var i = 0
        while (i < hlit + hdist) {
            var sym = clenHuff.decode(br)
            when {
                sym < 16 -> lengths[i++] = sym
                sym == 16 -> {
                    if (i == 0) throw IllegalStateException("no prev length")
                    sym = lengths[i - 1]
                    val rep = 3 + br.bits(2)
                    for (r in 0 until rep) if (i < lengths.size) lengths[i++] = sym
                }
                sym == 17 -> {
                    val rep = 3 + br.bits(3)
                    for (r in 0 until rep) if (i < lengths.size) lengths[i++] = 0
                }
                else -> {
                    val rep = 11 + br.bits(7)
                    for (r in 0 until rep) if (i < lengths.size) lengths[i++] = 0
                }
            }
        }
        val lit = Huffman.build(lengths.copyOf(hlit))
        val dist = Huffman.build(lengths.copyOfRange(hlit, hlit + hdist))
        return lit to dist
    }

    private fun inflateRaw(br: BitReader): ByteArray {
        val buf = GrowBuf()
        val fixedLit by lazy { fixedLitHuffman() }
        val fixedDist by lazy { fixedDistHuffman() }
        while (true) {
            val final = br.bits(1) == 1
            val type = br.bits(2)
            when (type) {
                0 -> { // stored
                    br.alignByte()
                    val len = br.bits(16)
                    val nlen = br.bits(16)
                    if ((len xor 0xFFFF) != nlen) throw IllegalStateException("stored block length mismatch")
                    for (i in 0 until len) buf.add(br.bits(8))
                }
                1 -> inflateBlock(br, buf, fixedLit, fixedDist)
                2 -> {
                    val (lit, dist) = dynamicHuffman(br)
                    inflateBlock(br, buf, lit, dist)
                }
                else -> throw IllegalStateException("invalid deflate block type")
            }
            if (final) break
        }
        return buf.toArray()
    }

    private fun inflateBlock(br: BitReader, buf: GrowBuf, lit: Huffman, dist: Huffman) {
        while (true) {
            val sym = lit.decode(br)
            when {
                sym < 256 -> buf.add(sym)
                sym == 256 -> return
                else -> {
                    val idx = sym - 257
                    if (idx >= LEN_BASE.size) throw IllegalStateException("invalid length symbol")
                    val len = LEN_BASE[idx] + if (LEN_EXTRA[idx] > 0) br.bits(LEN_EXTRA[idx]) else 0
                    val dsym = dist.decode(br)
                    if (dsym >= DIST_BASE.size) throw IllegalStateException("invalid distance symbol")
                    val d = DIST_BASE[dsym] + if (DIST_EXTRA[dsym] > 0) br.bits(DIST_EXTRA[dsym]) else 0
                    if (d > buf.size) throw IllegalStateException("distance too far back")
                    val start = buf.size - d
                    for (k in 0 until len) {
                        buf.add(buf.at(start + k).toInt() and 0xFF)
                    }
                }
            }
        }
    }

    private class GrowBuf {
        var buf = ByteArray(4096)
            private set
        var size = 0
            private set

        fun at(i: Int): Byte = buf[i]

        fun add(b: Int) {
            if (size == buf.size) {
                val bigger = ByteArray(buf.size * 2)
                buf.copyInto(bigger, 0, 0, size)
                buf = bigger
            }
            buf[size++] = b.toByte()
        }

        fun addByte(b: Byte) {
            if (size == buf.size) {
                val bigger = ByteArray(buf.size * 2)
                buf.copyInto(bigger, 0, 0, size)
                buf = bigger
            }
            buf[size++] = b
        }

        fun toArray(): ByteArray = buf.copyOf(size)
    }

    /** gunzip — RFC 1952 header/trailer + inflate; null on any corruption. */
    fun gunzip(data: ByteArray): ByteArray? {
        return try {
            if (data.size < 18) return null
            if (data[0] != 0x1f.toByte() || data[1] != 0x8b.toByte()) return null
            if ((data[2].toInt() and 0xFF) != 8) return null
            val flags = data[3].toInt() and 0xFF
            var pos = 10
            if (flags and 0x04 != 0) { // FEXTRA
                val xlen = (data[pos].toInt() and 0xFF) or ((data[pos + 1].toInt() and 0xFF) shl 8)
                pos += 2 + xlen
            }
            if (flags and 0x08 != 0) { // FNAME
                while (pos < data.size && data[pos] != 0.toByte()) pos++
                pos++
            }
            if (flags and 0x10 != 0) { // FCOMMENT
                while (pos < data.size && data[pos] != 0.toByte()) pos++
                pos++
            }
            if (flags and 0x02 != 0) pos += 2 // FHCRC
            if (pos >= data.size) return null
            val payload = data.copyOfRange(pos, data.size - 8)
            val br = BitReader(payload)
            inflateRaw(br)
        } catch (_: Throwable) {
            null
        }
    }
}
