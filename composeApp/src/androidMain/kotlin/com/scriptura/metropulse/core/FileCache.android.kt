package com.scriptura.metropulse.core

import com.scriptura.metropulse.AppContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/* Android PERSISTENT file store under filesDir.

 * v1.70.0 (user request: "save created and saved songs and lyrics stays in
 * local storage until user deletes ... all saved songs and lyrics and tabs
 * stays in used local storage"): this store used to live in cacheDir, which
 * the OS may PURGE AT ANY TIME — downloaded bible chapters, song packs and
 * audio recordings would silently vanish and offline reading broke.
 * Everything now persists in filesDir (the same persistent root the
 * CreateSongs store already uses): downloaded once, available offline
 * FOREVER until the user deletes it. The names are app-namespaced
 * (bible2_ / song_ / audio_ / crossref_ prefixes), so they cannot collide
 * with the song files. */

actual fun cacheReadFile(name: String): String? = runCatching {
    val f = File(AppContext.get().filesDir, name)
    if (f.exists()) f.readText() else null
}.getOrNull()

actual fun cacheWriteFile(name: String, content: String) {
    runCatching {
        File(AppContext.get().filesDir, name).writeText(content)
    }
}

actual fun cacheDeleteFile(name: String) {
    runCatching {
        File(AppContext.get().filesDir, name).delete()
    }
}

/* ── binary cache (Audio Bible recordings) ─────────────────────────────── */

actual fun cacheBinaryPath(name: String): String? = runCatching {
    File(AppContext.get().filesDir, name).absolutePath
}.getOrNull()

actual fun cacheFileExists(name: String): Boolean = runCatching {
    val f = File(AppContext.get().filesDir, name)
    f.exists() && f.length() > 0
}.getOrNull() ?: false

actual suspend fun httpDownloadToFile(
    url: String,
    name: String,
    onProgress: (Float) -> Unit,
): Boolean = withContext(Dispatchers.IO) {
    runCatching {
        val f = File(AppContext.get().filesDir, name)
        val tmp = File(AppContext.get().filesDir, "$name.part")
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 10_000
        c.readTimeout = 60_000
        c.instanceFollowRedirects = true
        c.setRequestProperty("User-Agent", "MetroPulse-AudioBible/1.0")
        val code = c.responseCode
        if (code !in 200..299) return@runCatching false
        val total = c.contentLengthLong // -1 when unknown
        c.inputStream.use { input ->
            tmp.outputStream().use { out ->
                val buf = ByteArray(64 * 1024)
                var read = 0L
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    out.write(buf, 0, n)
                    read += n
                    if (total > 0) onProgress((read.toDouble() / total).toFloat().coerceIn(0f, 1f))
                }
            }
        }
        // sanity: a chapter recording is always > 100 KB — a truncated
        // download must never be cached as a playable file
        if (tmp.length() < 100_000) {
            tmp.delete()
            return@runCatching false
        }
        if (!tmp.renameTo(f)) {
            f.outputStream().use { out -> tmp.inputStream().use { it.copyTo(out) } }
            tmp.delete()
        }
        onProgress(1f)
        true
    }.getOrNull() ?: false
}
