package com.scriptura.metropulse.maps

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.NSFileManager
import platform.Foundation.NSURL
import platform.Foundation.NSURLSession
import platform.Foundation.NSURLSessionConfiguration

/* iOS artifact download: NSURLSession download task (streams to a temp file
 * on disk — no memory spike). iOS restarts interrupted downloads from
 * scratch (HTTP Range resume stays Android-only); the SHA-256 verify before
 * commit still guarantees integrity either way. Progress is polled from the
 * task's byte counters. */

@OptIn(ExperimentalForeignApi::class)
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
            val latch = CompletableDeferred<Boolean>()
            var completed = false
            val task = session.downloadTaskWithURL(nsUrl) { fileUrl, _, _ ->
                val ok = fileUrl != null
                if (ok) {
                    /* a fresh download replaces any stale partial entirely */
                    store.discardPartial(regionId, artifact)
                    ingestTempFile(fileUrl!!, store, regionId, artifact)
                }
                completed = true
                latch.complete(ok)
            }
            coroutineScope {
                val poll = launch {
                    while (!completed) {
                        val total = task.countOfBytesExpectedToReceive
                        if (total > 0) onProgress(task.countOfBytesReceived, total)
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

/* Moves the session temp file into the region dir as the new partial. */
@OptIn(ExperimentalForeignApi::class)
private fun ingestTempFile(temp: NSURL, store: MapRegionStore, regionId: String, artifact: String) {
    runCatching {
        val path = temp.path ?: return
        val target = store.partialPath(regionId, artifact) ?: return
        val fm = NSFileManager.defaultManager
        fm.createDirectoryAtPath(
            target.substringBeforeLast('/'),
            withIntermediateDirectories = true, attributes = null, error = null,
        )
        if (fm.fileExistsAtPath(target)) fm.removeItemAtPath(target, error = null)
        fm.moveItemAtPath(path, target, error = null)
    }
}
