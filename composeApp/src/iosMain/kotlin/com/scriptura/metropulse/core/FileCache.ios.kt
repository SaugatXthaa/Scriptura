package com.scriptura.metropulse.core

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.NSCachesDirectory
import platform.Foundation.NSData
import platform.Foundation.NSFileManager
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.Foundation.NSString
import platform.Foundation.NSURL
import platform.Foundation.NSUserDomainMask
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.create
import platform.Foundation.dataUsingEncoding
import platform.Foundation.dataWithContentsOfURL
import platform.Foundation.fileExistsAtPath
import platform.Foundation.writeToFile

/* iOS file cache under NSCachesDirectory. */

private fun cachePath(name: String): String? = runCatching {
    val dir = NSSearchPathForDirectoriesInDomains(NSCachesDirectory, NSUserDomainMask, true)
        .firstOrNull() as? String ?: return null
    dir.trimEnd('/') + "/" + name
}.getOrNull()

actual fun cacheReadFile(name: String): String? = runCatching {
    val path = cachePath(name) ?: return null
    val data = NSData.create(contentsOfFile = path) ?: return null
    NSString.create(data = data, encoding = NSUTF8StringEncoding)?.toString()
}.getOrNull()

actual fun cacheWriteFile(name: String, content: String) {
    runCatching {
        val path = cachePath(name) ?: return
        NSString.create(string = content).dataUsingEncoding(NSUTF8StringEncoding)?.let {
            it.writeToFile(path, atomically = true)
        }
    }
}

@OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)
actual fun cacheDeleteFile(name: String) {
    runCatching {
        cachePath(name)?.let { platform.Foundation.NSFileManager.defaultManager.removeItemAtPath(it, null) }
    }
}

/* ── binary cache (Audio Bible recordings) ─────────────────────────────── */

actual fun cacheBinaryPath(name: String): String? = cachePath(name)

actual fun cacheFileExists(name: String): Boolean = runCatching {
    val path = cachePath(name) ?: return false
    NSFileManager.defaultManager.fileExistsAtPath(path) &&
        (NSData.create(contentsOfFile = path)?.length ?: 0uL) > 0uL
}.getOrNull() ?: false

@OptIn(ExperimentalForeignApi::class)
actual suspend fun httpDownloadToFile(
    url: String,
    name: String,
    onProgress: (Float) -> Unit,
): Boolean = withContext(Dispatchers.Default) {
    runCatching {
        val path = cachePath(name) ?: return@runCatching false
        val tmp = "$path.part"
        val nsUrl = NSURL.URLWithString(url) ?: return@runCatching false
        // blocking one-shot fetch on the default dispatcher — a chapter
        // recording (≤ ~10 MB) lands in memory, then streams to disk
        val data = NSData.dataWithContentsOfURL(nsUrl) ?: return@runCatching false
        if (data.length < 100_000uL) return@runCatching false
        if (!data.writeToFile(tmp, atomically = true)) return@runCatching false
        NSFileManager.defaultManager.removeItemAtPath(path, null)
        if (!NSFileManager.defaultManager.moveItemAtPath(tmp, toPath = path, error = null)) {
            return@runCatching false
        }
        onProgress(1f)
        true
    }.getOrNull() ?: false
}
