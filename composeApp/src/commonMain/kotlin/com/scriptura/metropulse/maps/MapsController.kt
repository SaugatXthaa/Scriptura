package com.scriptura.metropulse.maps

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.scriptura.metropulse.update.httpGetString
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/* Region manager state: catalog fetch (GitHub "regions" release, bundled
 * fallback), installed regions, download orchestration with SHA-256 verify. */

class MapsController(private val scope: kotlinx.coroutines.CoroutineScope) {
    private val store = MapRegionStore()

    var entries by mutableStateOf<List<MapRegionEntry>>(emptyList()); private set
    var installed by mutableStateOf<Map<String, Set<String>>>(emptyMap()); private set
    var downloads by mutableStateOf<Map<String, DownloadUi>>(emptyMap()); private set
    var loadingCatalog by mutableStateOf(false); private set
    var catalogNote by mutableStateOf<String?>(null); private set

    enum class Phase { DOWNLOADING, VERIFYING, DONE, FAILED }
    data class DownloadUi(val phase: Phase, val progress: Float, val message: String)

    fun refreshCatalog() {
        scope.launch {
            loadingCatalog = true
            val fetched = runCatching {
                httpGetString(RegionCatalog.CATALOG_URL, 15000)?.let { RegionCatalog.parse(it) }
            }.getOrNull()
            entries = if (fetched.isNullOrEmpty()) RegionCatalog.bundled() else fetched
            catalogNote = if (fetched.isNullOrEmpty()) "Offline — bundled catalog" else null
            loadingCatalog = false
            refreshInstalled()
        }
    }

    fun refreshInstalled() {
        installed = store.installedRegions().associate { it.id to it.artifacts.toSet() }
    }

    fun pickDefaultRegion(): String? =
        entries.firstOrNull { installed[it.id]?.contains("map") == true }?.id
            ?: entries.firstOrNull()?.id

    fun entryFor(id: String?): MapRegionEntry? = entries.firstOrNull { it.id == id }
    fun regionName(id: String?): String? = entryFor(id)?.name
    fun isInstalled(id: String?): Boolean = id != null && installed[id]?.contains("map") == true

    fun delete(id: String) {
        store.deleteRegion(id)
        refreshInstalled()
    }

    fun download(entry: MapRegionEntry) {
        if (downloads[entry.id]?.phase == Phase.DOWNLOADING) return
        downloads = downloads + (entry.id to DownloadUi(Phase.DOWNLOADING, 0f, "Starting…"))
        scope.launch(Dispatchers.Default) {
            var failure: String? = null
            for (key in ARTIFACT_ORDER) {
                val file = entry.artifacts[key] ?: continue
                if (store.hasArtifact(entry.id, key)) continue
                val url = "${RegionCatalog.RELEASE_BASE}/$file"
                val resumed = store.partialBytes(entry.id, key)
                val ok = runCatching {
                    mapDownloadArtifact(store, entry.id, key, url, resumed) { received, total ->
                        val p = if (total > 0) (received.toDouble() / total).toFloat() else 0f
                        if (key == "map") {
                            downloads = downloads + (entry.id to DownloadUi(Phase.DOWNLOADING, p, "${(p * 100).toInt()}%"))
                        }
                    }
                }.getOrDefault(false)
                if (!ok) {
                    failure = if (resumed > 0) "$file — download interrupted, retry to resume" else "$file — download failed"
                    break
                }
                downloads = downloads + (entry.id to DownloadUi(Phase.VERIFYING, 1f, "Verifying $key…"))
                val expected = entry.sha256[key]
                if (!expected.isNullOrBlank()) {
                    val got = store.partialSha256(entry.id, key)
                    if (got != null && !got.equals(expected, ignoreCase = true)) {
                        store.discardPartial(entry.id, key)
                        failure = "$file failed the checksum — retry the download"
                        break
                    }
                }
                store.commitPartial(entry.id, key)
            }
            if (failure == null) {
                refreshInstalled()
                downloads = downloads + (entry.id to DownloadUi(Phase.DONE, 1f, "Ready — works offline"))
            } else {
                downloads = downloads + (entry.id to DownloadUi(Phase.FAILED, 0f, failure))
            }
        }
    }

    companion object {
        val ARTIFACT_ORDER = listOf("map", "search", "routing")
    }
}
