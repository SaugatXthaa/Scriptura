package com.scriptura.metropulse.maps

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL

/* Android artifact download: HttpURLConnection with Range resume, streamed
 * into the region store's partial file (64 KB chunks). */

actual suspend fun mapDownloadArtifact(
    store: MapRegionStore,
    regionId: String,
    artifact: String,
    url: String,
    rangeFrom: Long,
    onProgress: (receivedBytes: Long, totalBytes: Long) -> Unit,
): Boolean = withContext(Dispatchers.IO) {
    runCatching {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 15_000
        c.readTimeout = 120_000
        c.instanceFollowRedirects = true
        c.setRequestProperty("User-Agent", "MetroPulse-Maps/1.0")
        if (rangeFrom > 0) c.setRequestProperty("Range", "bytes=$rangeFrom-")
        val code = c.responseCode
        if (code !in 200..299) return@runCatching false
        val expectedBody = c.contentLengthLong // -1 when unknown; for 206 this is the remaining body
        val base = if (code == 206) rangeFrom else 0
        var received = base
        c.inputStream.use { input ->
            pump(input) { chunk ->
                store.appendPartial(regionId, artifact, chunk)
                received += chunk.size
                if (expectedBody > 0) onProgress(received, base + expectedBody)
            }
        }
        onProgress(received, base + (if (expectedBody > 0) expectedBody else 0))
        true
    }.getOrDefault(false)
}

private inline fun pump(input: InputStream, onChunk: (ByteArray) -> Unit) {
    val buf = ByteArray(64 * 1024)
    while (true) {
        val n = input.read(buf)
        if (n <= 0) break
        if (n == buf.size) onChunk(buf) else onChunk(buf.copyOf(n))
    }
}
