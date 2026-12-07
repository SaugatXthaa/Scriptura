package com.scriptura.metropulse.maps

/* Platform HTTP download for region artifacts. Streams the response body
 * into the region store's partial file with resume (HTTP Range) support. */

expect suspend fun mapDownloadArtifact(
    store: MapRegionStore,
    regionId: String,
    artifact: String,
    url: String,
    rangeFrom: Long,
    onProgress: (receivedBytes: Long, totalBytes: Long) -> Unit,
): Boolean
