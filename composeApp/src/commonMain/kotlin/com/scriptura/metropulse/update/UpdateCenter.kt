package com.scriptura.metropulse.update

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.scriptura.metropulse.core.CrashBox
import com.scriptura.metropulse.core.SettingsStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/* In-app OTA updates: the app polls its own GitHub releases for a newer build.
 * Android downloads the APK and installs it through the system installer; iOS
 * downloads the IPA in-app and hands it to the sideload tool via the share
 * sheet (unsigned dev IPAs must be sideloaded). */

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
    val version: String?,
    val buildId: String?,
    val releaseUrl: String,
    val apkUrl: String?,
    val ipaUrl: String?,
)

object UpdateCenter {
    private const val REPO = "SaugatXthaa/Scriptura"
    private const val RELEASES_API = "https://api.github.com/repos/$REPO/releases"

    /* Auto-check defaults OFF (v1.26.2): the launch OTA check was the app's
     * ONLY network request in the first 12 seconds — and the with-internet
     * kill reports line up with that window ("crashes when there is internet
     * connection"). iOS validates a sideloaded profile against Apple's
     * servers when the device is online, and an app network request inside
     * that window dragged the app into the validation (v1.9.x on-device
     * evidence: the killed run's LAST request was the OTA check; the same
     * app ran flawlessly in Airplane Mode). Zero launch-time traffic is the
     * only app-side lever that removes that window entirely: updates are
     * checked when the user opens Settings → Check now, or flips
     * "Automatic" there. */
    var autoCheck by mutableStateOf(false)
        private set
    var status by mutableStateOf<UpdateStatus>(UpdateStatus.Idle)
        private set
    var release by mutableStateOf<AppRelease?>(null)
        private set
    var showPrompt by mutableStateOf(false)
        private set

    private var settings: SettingsStore? = null
    private val mutex = Mutex()

    /** Call once at app start; loads the persisted automatic-check preference.
     *  The persisted default stays OFF — a fresh install must make zero
     *  network requests at launch (with-internet kill window). */
    fun attach(settings: SettingsStore) {
        if (this.settings != null) return
        this.settings = settings
        autoCheck = settings.getString("updAuto")?.toBooleanStrictOrNull() ?: false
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

    /** Queries GitHub and compares VERSION NUMBERS.
     *  The prompt must only fire when the newest published version is
     *  strictly greater than the installed one — same-version builds
     *  (dev-build refreshes) never nag.
     *
     *  v1.9.9 hardening (network-triggered kill window): the whole check
     *  runs on Dispatchers.Default — never the UI thread — and the fetch
     *  uses /releases/latest (a few KB) instead of the ~100 KB 30-release
     *  array, shrinking the online parse window by orders of magnitude. */
    suspend fun check() = withContext(Dispatchers.Default) {
        mutex.withLock {
            status = UpdateStatus.Checking
            // never let a failed check abort the app: this runs inside a root
            // LaunchedEffect on every launch — an uncaught exception there
            // crashes the whole process instead of just skipping the update.
            // Throwable (not Exception): a Kotlin/Native Error subclass must
            // never escape a startup coroutine either.
            try {
                // a fresh check invalidates any "what happened after the last
                // Install tap" hint from a previous release
                reportUpdateInstallHint(null)
                // forensic marker: the exact instant the first network request
                // of the session goes out (Android actual of markStage is a
                // no-op)
                CrashBox.markStage("ota-net")
                val json = httpGetString("$RELEASES_API/latest", 15_000)
                CrashBox.markStage("ota-recv")
                val rels = if (json.isNullOrBlank()) {
                    emptyList()
                } else {
                    // bracket the parse with markers on BOTH sides: a report
                    // whose last stage is ota-recv proves the process died in
                    // the microsecond window before parsing even started (an
                    // external kill), while a death at ota-parse would point
                    // inside the parser (it can't throw — runCatching below —
                    // so only a hard native fault could land there).
                    CrashBox.markStage("ota-parse")
                    runCatching { parseAllReleases(json) }.getOrDefault(emptyList())
                }
                CrashBox.markStage("ota-parsed")
                if (rels.isEmpty()) {
                    status = UpdateStatus.Failed("Couldn't reach GitHub releases — check your connection.")
                    return@withLock
                }
                // pick the release carrying the highest version number
                val best = rels.maxByOrNull { parseVersion(it.version) ?: -1 }
                release = best
                val latest = best?.version?.let(::parseVersion)
                val current = parseVersion(BuildInfo.VERSION_NAME)
                status = if (latest != null && current != null && latest > current) {
                    UpdateStatus.Available
                } else {
                    release = null // nothing actionable — hide the INSTALL affordances too
                    UpdateStatus.UpToDate
                }
            } catch (t: Throwable) {
                status = UpdateStatus.Failed("Couldn't reach GitHub releases — check your connection.")
            }
            // forensic marker: the OTA check survived its network window.
            // Without this the last stage stays "ota-net" and every later
            // silent kill reads as if it happened during the network call.
            CrashBox.markStage("ota-done")
        }
    }

    /** Numeric encoding of "major.minor.patch" for ordering; null when
     *  unparseable. Encoded as major*1e6 + minor*1e3 + patch. */
    private fun parseVersion(raw: String?): Int? {
        if (raw.isNullOrBlank()) return null
        val clean = raw.trim().removePrefix("v").removePrefix("V")
        val parts = clean.split(".")
        if (parts.isEmpty() || parts.any { it.toIntOrNull() == null }) return null
        fun p(i: Int) = parts.getOrNull(i)?.toIntOrNull() ?: 0
        return p(0) * 1_000_000 + p(1) * 1_000 + p(2)
    }

    /** Android: downloads the APK and hands it to the system installer.
     *  iOS: downloads the IPA in-app and hands it to the sideload tool via
     *  the share sheet (AltStore / SideStore / Save to Files). */
    suspend fun install() {
        val rel = release ?: return
        reportUpdateInstallHint(null)
        status = UpdateStatus.Downloading
        reportUpdateDownloadProgress(0.0)
        val error = performUpdateInstall(rel.releaseUrl, rel.apkUrl, rel.ipaUrl)
        reportUpdateDownloadProgress(null)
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
        UpdateStatus.UpToDate -> "You're on the latest build (v${BuildInfo.VERSION_NAME})."
        UpdateStatus.Available -> updateInstallHint
            ?: "Version ${release?.version ?: "unknown"} is ready to install"
        UpdateStatus.Downloading -> "Downloading update…"
        is UpdateStatus.Failed -> s.message
    }

    /* ── release JSON parsing (kept dependency-free on purpose) ──
     *
     * v1.53.0 — CRASH FIX, the real root cause of the "Check for Updates
     * kills the app" report. The release BODY field used to be extracted
     * with the regex `"(?:[^"\\]|\\.)*"` over the FULL release notes — on
     * this repo that is ~15 KB of text. Kotlin/Native's regex engine
     * (stdlib native-wasm `GroupQuantifierSet`, shipped in every KMP app)
     * matches a quantified non-capturing group RECURSIVELY: >=4 native
     * frames per body character with no depth cap, so a 15 KB body needs
     * ~60 K frames (~9 MB) and exhausts the worker thread stack — a silent
     * SIGSEGV that `runCatching` cannot catch, no handler runs, memory is
     * healthy — which every forensic report misread as an "external
     * code-signing kill". Airplane Mode "confirmed" it wrongly: offline the
     * fetch throws BEFORE the parse, so the killer never ran. The manual
     * app-build check only reached this parser from v1.51.0 (the one-tap
     * dual check), which is exactly when the crash started.
     *
     * Every JSON read below is now a linear character scan: zero regex,
     * zero recursion, O(n), safe on any payload size. The remaining regexes
     * in this file run on short bounded values (version tags, digit runs)
     * and cannot recurse deep. */

    internal fun parseAllReleases(json: String): List<AppRelease> =
        releaseObjects(json).mapNotNull(::releaseFromObject)

    internal fun releaseFromObject(obj: String): AppRelease? {
        val tag = jsonStringField(obj, "tag_name") ?: return null
        if (jsonStringField(obj, "draft") == "true") return null
        val body = jsonStringField(obj, "body")
        val releaseUrl = jsonStringField(obj, "html_url") ?: "https://github.com/$REPO/releases"
        // tagged releases (v1.2.1) carry the version in the tag itself;
        // the rolling dev-build prerelease carries it in the notes body.
        val version = if (tag.matches(Regex("v?[0-9]+(\\.[0-9]+)+"))) {
            tag.removePrefix("v").removePrefix("V")
        } else {
            body?.let { Regex("Version:\\s*v?([0-9]+(\\.[0-9]+)+)").find(it)?.groupValues?.get(1) }
        }
        val buildId = body?.let { Regex("Build ID:\\s*([A-Za-z0-9._-]+)").find(it)?.groupValues?.get(1) }
        val apkUrls = downloadUrls(obj, ".apk")
        val ipaUrls = downloadUrls(obj, ".ipa")
        // Prefer the matching signed release APK for OTA (stable signature across
        // builds; the dev-build can carry stale assets from older versions).
        fun pick(urls: List<String>, signedHint: String?) =
            urls.firstOrNull { u ->
                version != null && u.contains(version) &&
                    !u.contains("unsigned") && !u.contains("debug") &&
                    (signedHint == null || (u.contains(signedHint) && !u.contains("unsigned")))
            }
            ?: urls.firstOrNull { u -> version != null && u.contains(version) && !u.contains("debug") }
            ?: urls.firstOrNull { !it.contains("unsigned") && !it.contains("debug") }
            ?: urls.firstOrNull()
        val apkUrl = pick(apkUrls, null)
        // Prefer the fully signed IPA when present; then the framework-free
        // single-binary build (-kt.ipa — no embedded framework, the variant
        // the release notes themselves recommend for re-signing tools, and
        // the one handed to AltStore/SideStore by the in-app share sheet);
        // then the first version-matched signed-looking asset.
        val ipaUrl = ipaUrls.firstOrNull { u ->
            version != null && u.contains(version) && u.contains("signed") && !u.contains("unsigned")
        } ?: ipaUrls.firstOrNull { u ->
            version != null && u.contains(version) && u.contains("-kt.ipa")
        } ?: pick(ipaUrls, null)
        return AppRelease(
            tag = tag,
            version = version,
            buildId = buildId,
            releaseUrl = releaseUrl,
            apkUrl = apkUrl,
            ipaUrl = ipaUrl,
        )
    }

    /** LINEAR scanner for the STRING value of the first `"key":"…"` in [obj].
     *  Skips occurrences whose value is not a string (e.g. `"draft": false`)
     *  exactly like the old regex did. Never recurses, never backtracks. */
    internal fun jsonStringField(obj: String, key: String): String? {
        val needle = "\"$key\""
        var at = obj.indexOf(needle)
        while (at >= 0) {
            val range = stringValueRange(obj, at + needle.length)
            if (range != null) return decodeJsonString(obj, range.first, range.second)
            at = obj.indexOf(needle, at + needle.length)
        }
        return null
    }

    /** All `"browser_download_url"` string values ending in [ext] — linear scan. */
    internal fun downloadUrls(obj: String, ext: String): List<String> {
        val needle = "\"browser_download_url\""
        val out = mutableListOf<String>()
        var at = obj.indexOf(needle)
        while (at >= 0) {
            val range = stringValueRange(obj, at + needle.length)
            if (range != null) {
                val url = decodeJsonString(obj, range.first, range.second)
                if (url.endsWith(ext)) out.add(url)
                at = obj.indexOf(needle, range.second)
            } else {
                at = obj.indexOf(needle, at + needle.length)
            }
        }
        return out
    }

    /** From [i] (just past a key name), skips `:`/whitespace to a string value
     *  and returns (first content char, closing quote index), or null when
     *  this occurrence is not a string value. */
    internal fun stringValueRange(obj: String, i: Int): Pair<Int, Int>? {
        var j = i
        while (j < obj.length && (obj[j] == ':' || obj[j].isWhitespace())) j++
        if (j >= obj.length || obj[j] != '"') return null
        val start = j + 1
        j++
        while (j < obj.length) {
            val c = obj[j]
            if (c == '\\') j += 2 // skip the escaped char — it cannot close the string
            else if (c == '"') return start to j
            else j++
        }
        return null
    }

    /** Decodes the JSON string content between [start] and [end] (closing
     *  quote). Handles \n \t \r \" \\ \/ \b \f and \uXXXX — everything GitHub
     *  emits in release notes — without touching the regex engine. */
    internal fun decodeJsonString(obj: String, start: Int, end: Int): String {
        val sb = StringBuilder(end - start)
        var j = start
        while (j < end) {
            val c = obj[j]
            if (c == '\\' && j + 1 < end) {
                when (val e = obj[j + 1]) {
                    'n' -> sb.append('\n')
                    't' -> sb.append('\t')
                    'r' -> sb.append('\r')
                    'b' -> sb.append('\b')
                    '"' -> sb.append('"')
                    '\\' -> sb.append('\\')
                    '/' -> sb.append('/')
                    'f' -> sb.append('\u000C')
                    'u' -> {
                        val hex = obj.substring(j + 2, minOf(j + 6, end))
                        val code = if (hex.length == 4) hex.toIntOrNull(16) else null
                        if (code != null) {
                            sb.append(code.toChar())
                            j += 6
                        } else {
                            sb.append(e)
                            j += 2
                        }
                        continue
                    }
                    else -> sb.append(e)
                }
                j += 2
            } else {
                sb.append(c)
                j++
            }
        }
        return sb.toString()
    }

    /** Slices the top-level objects out of a JSON array. String-aware: GitHub
     *  embeds literal {/...} URL templates inside strings, so a naive backward
     *  brace scan would start mid-string and slice garbage. */
    internal fun releaseObjects(json: String): List<String> {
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
