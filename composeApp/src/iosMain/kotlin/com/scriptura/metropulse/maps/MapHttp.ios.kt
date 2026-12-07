package com.scriptura.metropulse.maps

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import platform.Foundation.NSData
import platform.Foundation.NSURL
import platform.Foundation.create

/* iOS artifact download: NSData.create(contentsOfURL:) — the same proven
 * one-shot HTTPS fetch the OTA updater uses. iOS restarts interrupted
 * downloads from scratch (HTTP Range resume stays Android-only); the SHA-256
 * verify before commit guarantees integrity either way. Progress is reported
 * once at completion (the platform fetch offers no byte counters). */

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
        val data = NSData.create(contentsOfURL = nsUrl) ?: return@runCatching false
        /* a fresh download replaces any stale partial entirely */
        store.discardPartial(regionId, artifact)
        val bytes = data.toByteArray()
        store.appendPartial(regionId, artifact, bytes)
        onProgress(bytes.size.toLong(), bytes.size.toLong())
        true
    }.getOrDefault(false)
}
