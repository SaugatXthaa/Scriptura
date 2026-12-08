package com.scriptura.metropulse.maps

/* Platform random-access file reader for the PMTiles archives — the only
 * platform-dependent piece of the offline map engine (PMTiles parsing,
 * MVT decoding, offline place search and offline routing are all common
 * code). Android → java.io.RandomAccessFile, iOS → POSIX stdio. */

expect class PlatformRandomReader(path: String) {
    val length: Long
    fun readAt(offset: Long, len: Int): ByteArray?
    fun close()
}

/** Decompress gzip bytes — metadata directories and (some) tiles inside a
 *  PMTiles archive are gzip-compressed. Android → java.util.zip; iOS →
 *  zlib via libSystem. */
expect fun gunzipBytes(data: ByteArray): ByteArray?
