package com.scriptura.metropulse.maps

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.usePinned
import kotlinx.cinterop.convert
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.memScoped
import platform.posix.SEEK_END
import platform.posix.SEEK_SET
import platform.posix.fclose
import platform.posix.fopen
import platform.posix.fread
import platform.posix.fseek
import platform.posix.ftell

/* iOS (Kotlin/Native) random-access reader for PMTiles archives — plain
 * C stdio (no Objective-C, works in the framework-free kt.ipa build), plus
 * gzip inflation through the system zlib (libSystem ships zlib on iOS). */

@OptIn(ExperimentalForeignApi::class)
actual class PlatformRandomReader actual constructor(path: String) {
    private val file: kotlinx.cinterop.CPointer<platform.posix.FILE>? = fopen(path, "rb")

    actual val length: Long
        get() {
            val f = file ?: return 0L
            return memScoped {
                fseek(f, 0, SEEK_END)
                val size = ftell(f)
                fseek(f, 0, SEEK_SET)
                size
            }
        }

    actual fun readAt(offset: Long, len: Int): ByteArray? {
        val f = file ?: return null
        if (len <= 0 || offset < 0) return null
        return memScoped {
            if (fseek(f, offset, SEEK_SET) != 0) return null
            val buf = ByteArray(len)
            var read = 0
            buf.usePinned { pinned ->
                while (read < len) {
                    val n = fread(pinned.addressOf(read), 1u, (len - read).convert(), f).toInt()
                    if (n <= 0) break
                    read += n
                }
            }
            if (read == len) buf else if (read > 0) buf.copyOf(read) else null
        }
    }

    actual fun close() {
        file?.let { runCatching { fclose(it) } }
    }
}

/* gzip inflation — pure-Kotlin inflate (Inflate.kt). The framework-free
 * single-binary kt.ipa links no extra zlib binding; this decode is
 * platform-free, fully portable, and fails gracefully on corrupt data. */

@OptIn(ExperimentalForeignApi::class)
actual fun gunzipBytes(data: ByteArray): ByteArray? = Inflate.gunzip(data)
