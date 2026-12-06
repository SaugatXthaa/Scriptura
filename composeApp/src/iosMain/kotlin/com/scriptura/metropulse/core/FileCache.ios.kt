package com.scriptura.metropulse.core

import platform.Foundation.NSCachesDirectory
import platform.Foundation.NSData
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.Foundation.NSString
import platform.Foundation.NSUserDomainMask
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.create
import platform.Foundation.dataUsingEncoding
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
