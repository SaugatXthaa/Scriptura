package com.scriptura.metropulse.core

/* Simple on-disk cache for downloaded content (songbooks, bible chapters).
 * Android: filesDir/cache; iOS: NSCachesDirectory. Cache files may vanish at
 * any time — everything here must treat a missing file as a cache miss. */

expect fun cacheReadFile(name: String): String?

expect fun cacheWriteFile(name: String, content: String)

expect fun cacheDeleteFile(name: String)
