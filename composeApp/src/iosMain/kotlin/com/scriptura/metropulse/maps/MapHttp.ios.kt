package com.scriptura.metropulse.maps

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import platform.Foundation.NSData
import platform.Foundation.NSFileManager
import platform.Foundation.NSMutableURLRequest
import platform.Foundation.NSRange
import platform.Foundation.NSURL
import platform.Foundation.NSURLSession
import platform.Foundation.NSURLSessionConfiguration
import platform.Foundation.requestWithURL
import platform.Foundation.setValue
import platform.Foundation.countOfBytesExpectedToReceive
import platform.Foundation.countOfBytesReceived
import platform.Foundation.downloadTaskWithRequest
import platform.Foundation.subdataWithRange
import platform.Foundation.dataWithContentsOfFile

/* iOS artifact download: NSURLSession download task (streams to a temp file
 * on disk — no memory spike), resume via HTTP Range, progress polled from
 * countOfBytesReceived. On completion the temp file is moved (fresh
 * download) or appended (resumed) into the region store's partial file. */

private val DOWNLOAD_CHUNK: ULong = 1uL shl 20

actual suspend fun mapDownloadArtifact(
    store: MapRegionStore,
    regionId: String,
    artifact: String,
    url: String,
    rangeFrom: Long,
    onProgress: (receivedBytes: Long, totalBytes: Long) -> Unit,
): Boolean = withContext(Dispatchers.Default) {
    runCatching {
        val nsUrl = NSURL.URLWithString(url) ?: return@runCatching false
        val config = NSURLSessionConfiguration.defaultSessionConfiguration()
        config.timeoutIntervalForRequest = 60.0
        config.timeoutIntervalForResource = 1800.0
        val session = NSURLSession.sessionWithConfiguration(config)
        try {
            val request = NSMutableURLRequest.requestWithURL(nsUrl)
            request.setValue("MetroPulse-Maps/1.0", forHTTPHeaderField = "User-Agent")
            if (rangeFrom > 0) request.setValue("bytes=$rangeFrom-", forHTTPHeaderField = "Range")

            val latch = CompletableDeferred<Boolean>()
            var completed = false
            val task = session.downloadTaskWithRequest(request) { fileUrl, _, _ ->
                val ok = fileUrl != null
                if (ok) ingestTempFile(fileUrl!!, store, regionId, artifact)
                completed = true
                latch.complete(ok)
            }
            coroutineScope {
                val poll = launch {
                    while (!completed) {
                        val received = rangeFrom + task.countOfBytesReceived
                        val total = rangeFrom + task.countOfBytesExpectedToReceive
                        if (total > 0) onProgress(received, total)
                        delay(250)
                    }
                }
                val ok = latch.await()
                completed = true
                poll.cancel()
                ok
            }
        } finally {
            session.finishTasksAndInvalidate()
        }
    }.getOrDefault(false)
}

/* Moves the session temp file into the region dir (fresh download) or
 * appends its bytes to the existing partial (resume). */
private fun ingestTempFile(temp: NSURL, store: MapRegionStore, regionId: String, artifact: String) {
    runCatching {
        val path = temp.path ?: return
        val fm = NSFileManager.defaultManager
        val existing = store.partialBytes(regionId, artifact)
        val target = store.partialPath(regionId, artifact) ?: return
        if (existing == 0L) {
            fm.createDirectoryAtPath(
                target.substringBeforeLast('/'),
                withIntermediateDirectories = true, attributes = null, error = null,
            )
            if (fm.fileExistsAtPath(target)) fm.removeItemAtPath(target, error = null)
            fm.moveItemAtPath(path, target, error = null)
        } else {
            val data = NSData.dataWithContentsOfFile(path) ?: return
            var offset = 0uL
            while (offset < data.length) {
                val take = if (data.length - offset < DOWNLOAD_CHUNK) data.length - offset else DOWNLOAD_CHUNK
                val sub = data.subdataWithRange(NSRange(offset, take))
                store.appendPartial(regionId, artifact, sub.toByteArray())
                offset += take
            }
        }
    }
}
