package com.scriptura.metropulse.maps

import java.io.RandomAccessFile

/* Android random-access reader for PMTiles archives (app storage). */

actual class PlatformRandomReader actual constructor(path: String) {
    private val raf = RandomAccessFile(path, "r")

    actual val length: Long
        get() = try { raf.length() } catch (_: Throwable) { 0L }

    actual fun readAt(offset: Long, len: Int): ByteArray? = try {
        if (len <= 0 || offset < 0 || offset >= raf.length()) null
        else {
            raf.seek(offset)
            val buf = ByteArray(len)
            var read = 0
            while (read < len) {
                val n = raf.read(buf, read, len - read)
                if (n < 0) break
                read += n
            }
            if (read == len) buf else buf.copyOf(read)
        }
    } catch (_: Throwable) {
        null
    }

    actual fun close() {
        runCatching { raf.close() }
    }
}

actual fun gunzipBytes(data: ByteArray): ByteArray? = try {
    val input = java.io.ByteArrayInputStream(data)
    val gz = java.util.zip.GZIPInputStream(input)
    val out = java.io.ByteArrayOutputStream(data.size * 4)
    val buf = ByteArray(16384)
    while (true) {
        val n = gz.read(buf)
        if (n < 0) break
        out.write(buf, 0, n)
    }
    gz.close()
    out.toByteArray()
} catch (_: Throwable) {
    null
}
