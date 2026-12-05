package com.scriptura.metropulse.update

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.scriptura.metropulse.core.SettingsStore
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/* In-app OTA updates: the app polls its own GitHub releases for a newer build.
 * Android installs the downloaded APK via the system installer; iOS opens the
 * release page in Safari (unsigned dev IPAs must be sideloaded). */

sealed interface UpdateStatus {
    data object Idle : UpdateStatus
    data object Checking : UpdateStatus
    data object UpToDate : UpdateStatus
    data object Available : UpdateStatus
    data object Downloading : UpdateStatus
    data class Failed(val message: String) : UpdateStatus
}

data class AppRelease(
    val tag: String,
    val buildId: String?,
    val releaseUrl: String,
    val apkUrl: String?,
    val ipaUrl: String?,
)

object UpdateCenter {
    private const val REPO = "SaugatXthaa/Scriptura"
    private const val RELEASES_API = "https://api.github.com/repos/$REPO/releases"

    var autoCheck by mutableStateOf(true)
        private set
    var status by mutableStateOf<UpdateStatus>(UpdateStatus.Idle)
        private set
    var release by mutableStateOf<AppRelease?>(null)
        private set
    var showPrompt by mutableStateOf(false)
        private set

    private var settings: SettingsStore? = null
    private val mutex = Mutex()

    /** Call once at app start; loads the persisted automatic-check preference. */
    fun attach(settings: SettingsStore) {
        if (this.settings != null) return
        this.settings = settings
        autoCheck = settings.getString("updAuto")?.toBooleanStrictOrNull() ?: true
    }

    /** Toggles the persisted automatic-check preference. */
    fun toggleAutoCheck() {
        autoCheck = !autoCheck
        settings?.putString("updAuto", autoCheck.toString())
    }

    fun dismissPrompt() {
        showPrompt = false
    }

    fun maybeShowPrompt() {
        if (status is UpdateStatus.Available) showPrompt = true
    }

    /** Queries GitHub for the rolling dev-build release and compares fingerprints. */
    suspend fun check() = mutex.withLock {
        status = UpdateStatus.Checking
        val json = httpGetString(RELEASES_API)
        val rel = json?.let(::parseLatestDevBuild)
        if (rel == null) {
            status = UpdateStatus.Failed("Couldn't reach GitHub releases — check your connection.")
            return
        }
        release = rel
        status = if (rel.buildId != null && rel.buildId != BuildInfo.BUILD_ID) {
            UpdateStatus.Available
        } else {
            UpdateStatus.UpToDate
        }
    }

    /** Android: downloads the APK and hands it to the system installer.
     *  iOS: opens the GitHub release page in Safari. */
    suspend fun install() {
        val rel = release ?: return
        status = UpdateStatus.Downloading
        val error = performUpdateInstall(rel.releaseUrl, rel.apkUrl ?: rel.releaseUrl)
        status = if (error == null) UpdateStatus.Available else UpdateStatus.Failed(error)
    }

    fun openReleasePage() {
        release?.let { openInBrowser(it.releaseUrl) }
            ?: openInBrowser("https://github.com/$REPO/releases")
    }

    /** Human-readable status for the settings sheet. */
    fun statusLine(): String = when (val s = status) {
        UpdateStatus.Idle -> "Tap CHECK NOW to look for a newer build."
        UpdateStatus.Checking -> "Checking for updates…"
        UpdateStatus.UpToDate -> "You're on the latest build."
        UpdateStatus.Available -> "New build ready: ${release?.buildId ?: "unknown"}"
        UpdateStatus.Downloading -> "Downloading update…"
        is UpdateStatus.Failed -> s.message
    }

    /* ── release JSON parsing (kept dependency-free on purpose) ── */

    private fun parseLatestDevBuild(json: String): AppRelease? {
        val tagRe = Regex("\"tag_name\"\\s*:\\s*\"dev-build\"")
        val apkRe = Regex("\"browser_download_url\"\\s*:\\s*\"[^\"]+\\.apk\"")
        val objs = releaseObjects(json)
        val obj = objs.firstOrNull { tagRe.containsMatchIn(it) }
            ?: objs.firstOrNull { apkRe.containsMatchIn(it) } // fallback: first release with an APK
            ?: return null
        return parseReleaseObject(obj)
    }

    private fun parseReleaseObject(obj: String): AppRelease {
        val releaseUrl = jsonStringField(obj, "html_url") ?: "https://github.com/$REPO/releases"
        val body = jsonStringField(obj, "body")
        val buildId = body?.let { Regex("Build ID:\\s*([A-Za-z0-9._-]+)").find(it)?.groupValues?.get(1) }
        val apkUrls = Regex("\"browser_download_url\"\\s*:\\s*\"([^\"]+\\.apk)\"")
            .findAll(obj).map { it.groupValues[1] }.toList()
        val ipaUrl = Regex("\"browser_download_url\"\\s*:\\s*\"([^\"]+\\.ipa)\"")
            .find(obj)?.groupValues?.get(1)
        // Prefer the signed release APK for OTA (stable signature across builds).
        val apkUrl = apkUrls.firstOrNull { !it.contains("unsigned") && !it.contains("debug") }
            ?: apkUrls.firstOrNull()
        return AppRelease(
            tag = jsonStringField(obj, "tag_name") ?: "dev-build",
            buildId = buildId,
            releaseUrl = releaseUrl,
            apkUrl = apkUrl,
            ipaUrl = ipaUrl,
        )
    }

    private fun jsonStringField(json: String, key: String): String? {
        val m = Regex("\"$key\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"").find(json) ?: return null
        return m.groupValues[1]
            .replace("\\\"", "\"")
            .replace("\\\\", "\\")
            .replace("\\n", "\n")
    }

    /** Slices the top-level objects out of a JSON array. String-aware: GitHub
     *  embeds literal {/...} URL templates inside strings, so a naive backward
     *  brace scan would start mid-string and slice garbage. */
    private fun releaseObjects(json: String): List<String> {
        val out = mutableListOf<String>()
        var depth = 0
        var objStart = -1
        var inString = false
        var i = 0
        while (i < json.length) {
            val c = json[i]
            if (inString) {
                if (c == '\\') i++ else if (c == '"') inString = false
            } else when (c) {
                '"' -> inString = true
                '{' -> {
                    if (depth == 0) objStart = i
                    depth++
                }
                '}' -> {
                    depth--
                    if (depth == 0 && objStart >= 0) {
                        out.add(json.substring(objStart, i + 1))
                        objStart = -1
                    }
                }
            }
            i++
        }
        return out
    }
}
