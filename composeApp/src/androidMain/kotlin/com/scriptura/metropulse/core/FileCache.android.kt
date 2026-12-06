package com.scriptura.metropulse.core

import com.scriptura.metropulse.AppContext
import java.io.File

/* Android file cache under filesDir/cache. */

actual fun cacheReadFile(name: String): String? = runCatching {
    val f = File(AppContext.get().cacheDir, name)
    if (f.exists()) f.readText() else null
}.getOrNull()

actual fun cacheWriteFile(name: String, content: String) {
    runCatching {
        File(AppContext.get().cacheDir, name).writeText(content)
    }
}

actual fun cacheDeleteFile(name: String) {
    runCatching {
        File(AppContext.get().cacheDir, name).delete()
    }
}
