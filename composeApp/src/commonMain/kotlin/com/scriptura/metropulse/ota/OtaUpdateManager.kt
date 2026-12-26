package com.scriptura.metropulse.ota

import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.statement.bodyAsText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.decodeFromString
import kotlin.random.Random

/* MetroPulse In-App OTA — the update manager.
 *
 * Zero-restart hot reload: everything the app needs to react to a new
 * bundle is exposed as StateFlows ([activeBundle], [otaStatus]). Compose
 * collects them, so the moment a bundle is applied the fretboard diagrams,
 * animations, theme accent, chord library and DSP synthesizer parameters
 * refresh live — no restart, no re-launch. */

/** Where the app looks for its OTA manifest: the `ota/` folder of this very
 *  repository, served by GitHub Raw (publicly reachable, cache-busted on
 *  every request). Any public URL works — the manager takes it as a
 *  parameter, so the channel can move to a CDN without an app update. */
const val DEFAULT_OTA_MANIFEST_URL =
    "https://raw.githubusercontent.com/SaugatXthaa/Scriptura/main/ota/manifest.json"

/** Platform HTTP engine: OkHttp on Android, Darwin (NSURLSession) on iOS.
 *  Actualized in OtaStorage.android.kt / OtaStorage.ios.kt. */
internal expect fun otaHttpClientEngine(): HttpClientEngine

/** The OTA engine. One instance per app process (the App root creates it).
 *
 *  Crash & data safety rules enforced here:
 *   1. every network/disk hop runs on [Dispatchers.Default];
 *   2. an incoming payload is parsed AND [AppConfigBundle.sanitized] BEFORE
 *      any byte touches the disk — a malformed bundle is never persisted;
 *   3. the disk write itself is atomic ([OtaStorage.writeCachedBundleAtomic]);
 *      only a confirmed write publishes the bundle to [activeBundle], so an
 *      interrupted download can never corrupt the active content;
 *   4. ANY read error at startup falls back to [embeddedFallbackBundle];
 *   5. a failed check/apply lands in [OtaStatus.Error] with a retryable
 *      manifest — it never throws into the UI. */
class OtaUpdateManager(
    private val manifestUrl: String = DEFAULT_OTA_MANIFEST_URL,
    val embeddedFallbackBundle: AppConfigBundle = AppConfigBundle.DEFAULT,
) {
    /* HTTP client: OkHttp (Android) / Darwin (iOS), 15 s total / 10 s connect
     * timeouts.
     *
     * CRASH RULE 1 (iOS): NO ContentNegotiation — GitHub Raw serves
     * githubusercontent.com payloads as `Content-Type: text/plain`, and with
     * the plugin installed Ktor's response pipeline can throw an uncaught
     * NoTransformationFoundException (SIGABRT on Kotlin/Native). Every fetch
     * below reads the raw body with bodyAsText() and decodes with the lenient
     * OTA_JSON codec manually — the exception class cannot exist here.
     *
     * CRASH RULE 2: the client is created LAZILY and GUARDED. The manager is
     * constructed inside Compose `remember {}` on the main thread; a failing
     * engine constructor (exotic device, OOM edge) must never throw into
     * composition — if creation fails, every check simply lands in
     * OtaStatus.Error instead. */
    private val client: HttpClient? by lazy {
        runCatching {
            HttpClient(otaHttpClientEngine()) {
                expectSuccess = true
                install(HttpTimeout) {
                    requestTimeoutMillis = 15_000L
                    connectTimeoutMillis = 10_000L
                }
            }
        }.getOrNull()
    }

    /** Serializes check/apply/init so two overlapping operations can never
     *  interleave their state transitions. */
    private val mutex = Mutex()

    /** Background scope for the async warm-load of the cached bundle. */
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val _otaStatus = MutableStateFlow<OtaStatus>(OtaStatus.Idle)
    val otaStatus: StateFlow<OtaStatus> = _otaStatus.asStateFlow()

    private val _activeBundle = MutableStateFlow(embeddedFallbackBundle)
    val activeBundle: StateFlow<AppConfigBundle> = _activeBundle.asStateFlow()

    init {
        // Warm-load the persisted bundle in the background: the UI renders
        // the embedded defaults immediately, then flips to the cached bundle
        // once disk confirms it. A corrupted OR STALE cache is wiped and
        // replaced by the embedded defaults (crash-safe fallback).
        ioScope.launch {
            mutex.withLock {
                runCatching {
                    val cached = withContext(Dispatchers.Default) { OtaStorage.readCachedBundle() }
                    if (cached.isNullOrBlank()) return@withLock
                    val parsed = runCatching {
                        OTA_JSON.decodeFromString<AppConfigBundle>(cached)
                    }.getOrNull()
                    if (parsed == null || parsed.version < embeddedFallbackBundle.version) {
                        // STALE-CACHE RULE (v1.54.0): a cache OLDER than the
                        // app's own built-in content is dead weight — wipe it.
                        // Without this, a device that had cached bundle v2/v3
                        // (the identity bundles: old 340 ms glide, fast
                        // decay) kept running those OLD values forever after
                        // an app update shipped newer defaults (v4+): with
                        // installedVersion() already ≥ manifest.version the
                        // check always answered UpToDate, so the stale cache
                        // silently shadowed the app's improvements and the
                        // user had no way to reach the new content short of
                        // tapping "Reset Content". Corrupt (null) keeps the
                        // same wipe path it always had.
                        withContext(Dispatchers.Default) { OtaStorage.clearCache() }
                    } else {
                        _activeBundle.value = parsed.sanitized()
                    }
                }
            }
        }
    }

    /** The highest content version this process can already serve. */
    private suspend fun installedVersion(): Int = maxOf(
        embeddedFallbackBundle.version,
        _activeBundle.value.version,
        withContext(Dispatchers.Default) { OtaStorage.readSavedVersion() },
    )

    /** TRUE when the bundle payload's actual CONTENT (strum/animation/decay/
     *  accent/chord library — version number excluded) is identical to the
     *  bundle this process is already running. This is the anti-noise guard:
     *  a re-published identity bundle (a channel refresh that exercises the
     *  pipeline but ships no new content) must NEVER be advertised to the
     *  user as "Update available" — an update that updates nothing is what
     *  made the whole channel look broken. */
    private fun bundleContentEqualsInstalled(incoming: AppConfigBundle): Boolean {
        val active = _activeBundle.value
        return incoming.strumDelayMs == active.strumDelayMs &&
            incoming.animationDurationMs == active.animationDurationMs &&
            incoming.stringDecay == active.stringDecay &&
            incoming.primaryAccentHex.equals(active.primaryAccentHex, ignoreCase = true) &&
            incoming.chordsJson == active.chordsJson
    }

    /** Checks the manifest for a newer bundle.
     *
     *  @param silent when true (launch-time checks) a failure restores the
     *  previous status instead of surfacing an error — the user asked for
     *  nothing and must never be nagged; when false (manual "Check for
     *  Updates") failures show in [otaStatus]. */
    suspend fun checkForUpdates(silent: Boolean = true) {
        val previous = _otaStatus.value
        /* CRASH RULE 6 (v1.52.0): the guard wraps the WHOLE transaction —
         * including mutex acquisition itself, not just the body. A manual
         * check runs inside a Compose rememberCoroutineScope().launch; on
         * Kotlin/Native ANY exception that escapes that launch aborts the
         * whole process (the "crashes when I press Check for Updates"
         * class). Nothing below can escape: cancellation rethrows cleanly,
         * every other Throwable lands in [OtaStatus.Error]. */
        try {
            mutex.withLock {
                try {
                    _otaStatus.value = OtaStatus.Checking
                    val manifest = fetchManifest()
                    if (manifest.minSupportedAppVersion > OTA_APP_SCHEMA_VERSION) {
                        _otaStatus.value = OtaStatus.Error(
                            "Bundle v${manifest.version} needs app schema ≥ ${manifest.minSupportedAppVersion}",
                            retryableManifest = null,
                        )
                    } else if (manifest.version > installedVersion()) {
                        // Version is newer — but is the CONTENT actually new?
                        // Fetch the payload and compare it against the running
                        // bundle before promising anything to the user.
                        val raw = withContext(Dispatchers.Default) {
                            fetchBundleText(manifest.bundleUrl)
                        }
                        val incoming = runCatching {
                            OTA_JSON.decodeFromString<AppConfigBundle>(raw)
                        }.getOrNull()
                        _otaStatus.value = when {
                            incoming != null && bundleContentEqualsInstalled(incoming.sanitized()) ->
                                // Same content, higher version number (channel
                                // refresh / re-publish): nothing to install.
                                OtaStatus.UpToDate
                            else -> OtaStatus.UpdateAvailable(manifest)
                        }
                    } else {
                        _otaStatus.value = OtaStatus.UpToDate
                    }
                } catch (ce: CancellationException) {
                    throw ce // never swallow cancellation — it is not a failure
                } catch (t: Throwable) {
                    _otaStatus.value =
                        if (silent) previous
                        else OtaStatus.Error(t.message ?: "Update check failed", retryableManifest = null)
                }
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
            // mutex acquisition itself failed (process shutting down) —
            // restore the pre-check status; a crash here would abort the app
            if (!silent) _otaStatus.value = previous
        }
    }

    /** Downloads, validates, persists (atomically) and hot-applies a bundle.
     *  Order is strict: decode → sanitize → persist → publish. The disk is
     *  never touched with an unvalidated payload, and the UI never sees a
     *  bundle that failed to persist. */
    suspend fun downloadAndApplyUpdate(manifest: OtaManifest) {
        /* Same CRASH RULE 6 shape as [checkForUpdates]: the guard covers the
         * whole transaction including lock acquisition. The apply path is a
         * user tap (banner Update / card Retry) — an escaping exception would
         * abort the process; here it can only land in [OtaStatus.Error]. */
        try {
            mutex.withLock {
                try {
                    _otaStatus.value = OtaStatus.Downloading
                    val raw = withContext(Dispatchers.Default) { fetchBundleText(manifest.bundleUrl) }
                    val incoming = runCatching {
                        OTA_JSON.decodeFromString<AppConfigBundle>(raw)
                    }.getOrNull()
                        ?: throw SerializationException("Bundle payload is not a valid AppConfigBundle")
                    if (incoming.version < manifest.version) {
                        throw SerializationException(
                            "Bundle version ${incoming.version} does not match manifest version ${manifest.version}"
                        )
                    }
                    val sanitized = incoming.sanitized()
                    val persisted = withContext(Dispatchers.Default) {
                        OtaStorage.writeCachedBundleAtomic(raw)
                    }
                    if (!persisted) throw IllegalStateException("Atomic write of the OTA bundle failed")
                    withContext(Dispatchers.Default) { OtaStorage.writeSavedVersion(sanitized.version) }
                    _activeBundle.value = sanitized
                    _otaStatus.value = OtaStatus.Applied(sanitized.version)
                } catch (ce: CancellationException) {
                    throw ce
                } catch (t: Throwable) {
                    _otaStatus.value = OtaStatus.Error(t.message ?: "Download failed", manifest)
                }
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
            _otaStatus.value = OtaStatus.Error("Download failed — try again", manifest)
        }
    }

    /** Clears the persisted OTA state and immediately restores
     *  [embeddedFallbackBundle] — the UI follows through [activeBundle]
     *  without any restart. */
    fun resetToBuiltIn() {
        _activeBundle.value = embeddedFallbackBundle
        _otaStatus.value = OtaStatus.Idle
        ioScope.launch {
            runCatching { withContext(Dispatchers.Default) { OtaStorage.clearCache() } }
        }
    }

    /** Collapses transient statuses (Applied / Error / UpToDate) back to
     *  Idle — used by the banner's auto-dismiss so a finished transaction
     *  stops occupying the state. In-flight states are never clobbered. */
    fun acknowledgeStatus() {
        when (_otaStatus.value) {
            is OtaStatus.Applied, is OtaStatus.Error, OtaStatus.UpToDate -> _otaStatus.value = OtaStatus.Idle
            else -> Unit
        }
    }

    /** Manifest fetch with hard cache-busting: GitHub Raw / CDN hosts must
     *  always serve the NEWEST manifest, so every request carries
     *  `Cache-Control: no-cache` headers plus a random `?t=` query param.
     *  Raw bodyAsText() + manual OTA_JSON decode — never a typed .body<T>()
     *  through a negotiation plugin (see CRASH RULE 1 above). */
    private suspend fun fetchManifest(): OtaManifest = withContext(Dispatchers.Default) {
        val http = requireClient()
        val text = http.get(manifestUrl) {
            header("Cache-Control", "no-cache, no-store, must-revalidate")
            header("Pragma", "no-cache")
            header("User-Agent", "MetroPulse-OTA")
            parameter("t", Random.nextLong())
        }.bodyAsText()
        OTA_JSON.decodeFromString<OtaManifest>(text)
    }

    private suspend fun fetchBundleText(url: String): String = withContext(Dispatchers.Default) {
        val http = requireClient()
        http.get(url) {
            header("Cache-Control", "no-cache, no-store, must-revalidate")
            header("Pragma", "no-cache")
            header("User-Agent", "MetroPulse-OTA")
            parameter("t", Random.nextLong())
        }.bodyAsText()
    }

    /** The guarded client or a descriptive failure — both check paths catch
     *  Throwable and surface this as OtaStatus.Error, never as a crash. */
    private fun requireClient(): HttpClient =
        client ?: error("OTA HTTP client is unavailable on this device")
}
