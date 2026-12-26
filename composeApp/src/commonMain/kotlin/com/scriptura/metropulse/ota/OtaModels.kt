package com.scriptura.metropulse.ota

import com.chordlib.model.ChordEntry
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json

/* MetroPulse In-App OTA — serializable wire models.
 *
 * The OTA channel lets new chord libraries, alternative voicings, theme
 * accents, animation timings and DSP synthesizer parameters ship to every
 * installed device WITHOUT an app-store update or a .ipa reinstall: the
 * app downloads a JSON bundle at runtime, validates it fully BEFORE it is
 * persisted, swaps it in through hot StateFlows, and falls back to the
 * embedded defaults the moment anything is off. */

/** Payload schema version this build understands. An OTA manifest whose
 *  [OtaManifest.minSupportedAppVersion] exceeds this value is refused —
 *  that bundle needs a newer app binary. */
const val OTA_APP_SCHEMA_VERSION: Int = 1

/** The one lenient JSON codec every OTA document (manifest + bundle) is
 *  parsed with. Lenient + unknown-keys-tolerant so a provider may add
 *  fields without breaking older apps. */
val OTA_JSON: Json = Json {
    ignoreUnknownKeys = true
    isLenient = true
    coerceInputValues = true
    encodeDefaults = true
}

/** The manifest document served next to the bundle (e.g. ota/manifest.json
 *  on GitHub Raw). It announces the newest bundle version, where to fetch
 *  it, and the minimum app build allowed to install it. */
@Serializable
data class OtaManifest(
    val version: Int,
    val minSupportedAppVersion: Int = 1,
    val releaseNotes: String = "",
    val bundleUrl: String = "",
)

/** One hot-swappable content bundle.
 *
 *  The defaults below are MetroPulse's IDENTITY values — an untouched
 *  payload renders, animates and plays EXACTLY like v1.48.0:
 *   - [strumDelayMs] = 0        → per-instrument strum gaps kept
 *                                 (guitar 40, bass 50, ukulele 35, piano 30 ms);
 *                                 any value > 0 overrides them globally.
 *   - [animationDurationMs] = 340 → the built-in chord-change glide
 *                                 (Motion.GLIDE_MS).
 *   - [stringDecay] = 0.996     → the exact built-in sustain curve of the
 *                                 chord engine (-20 dB @ 0.8 s, silent @ 1.85 s).
 *   - [primaryAccentHex] = #0FD88A → the built-in chord-library accent.
 *   - [chordsJson] = ""         → the bundled chords_*.json library stays active. */
@Serializable
data class AppConfigBundle(
    val version: Int = 1,
    val strumDelayMs: Long = 0L,
    val animationDurationMs: Int = 340,
    val stringDecay: Double = 0.996,
    val primaryAccentHex: String = "#0FD88A",
    val chordsJson: String = "",
) {
    /** Decodes the remote chord payload: a JSON object keyed by instrument
     *  name lowercase (`{"guitar":[…],"bass":[…],"ukulele":[…],"piano":[…]}`)
     *  whose lists carry the exact same chord entries as the bundled
     *  chords_*.json files. Blank payload → empty map. A malformed payload
     *  can never throw out — it decodes to an empty map instead. */
    fun parseChordLibrary(): Map<String, List<ChordDefinition>> =
        if (chordsJson.isBlank()) {
            emptyMap()
        } else {
            runCatching {
                OTA_JSON.decodeFromString<Map<String, List<ChordDefinition>>>(chordsJson)
            }.getOrDefault(emptyMap())
        }

    /** Flat view of [parseChordLibrary] — every remote chord entry of every instrument. */
    fun parseChords(): List<ChordDefinition> = parseChordLibrary().values.flatten()

    /** Normalizes a freshly decoded payload into values the DSP and the UI
     *  can never choke on. Called before anything is persisted or applied,
     *  so a bad value can only fall back to its identity default. */
    fun sanitized(): AppConfigBundle = copy(
        strumDelayMs = strumDelayMs.coerceIn(0L, 250L),
        animationDurationMs = animationDurationMs.coerceIn(80, 900),
        stringDecay = if (stringDecay in 0.90..0.9999) stringDecay else 0.996,
        primaryAccentHex = primaryAccentHex.takeIf { HEX_COLOR.matches(it.trim()) } ?: "#0FD88A",
    )

    companion object {
        val HEX_COLOR = Regex("^#[0-9A-Fa-f]{6}$")

        /** The embedded fallback bundle — byte-for-byte the current app behavior.
         *
         *  VERSION PARITY RULE (v1.51.0): the embedded version must always
         *  match the version of the checked-in ota/ channel (manifest.json).
         *  If the app ships embedded v1 while the channel serves v3, every
         *  fresh install announces "Update available" for content that
         *  changes nothing — an update that updates nothing, which read as a
         *  bug (v1.50.0 report). Bump BOTH together: the channel only moves
         *  when there is real new content, and the next app build carries
         *  that same version embedded so fresh installs sit at parity. */
        val DEFAULT = AppConfigBundle(version = 3)
    }
}

/** Remote chord entry. This is the app's REAL chord model
 *  (com.chordlib.model.ChordEntry — the exact structure the bundled
 *  chords_*.json files carry), aliased so the OTA surface keeps a stable
 *  name. Because the wire type is identical, an OTA payload authored from
 *  chords_guitar.json drops in with zero conversion. */
typealias ChordDefinition = ChordEntry

/** Observable lifecycle of the OTA channel. [OtaUpdateManager.otaStatus]
 *  exposes this as a StateFlow; the banner and the settings card render it. */
sealed interface OtaStatus {
    data object Idle : OtaStatus

    data object Checking : OtaStatus

    data object UpToDate : OtaStatus

    data class UpdateAvailable(val manifest: OtaManifest) : OtaStatus

    data object Downloading : OtaStatus

    data class Applied(val version: Int) : OtaStatus

    /** [retryableManifest] is set when the failure happened while applying a
     *  specific bundle — the UI offers a one-tap Retry of that exact bundle. */
    data class Error(val message: String, val retryableManifest: OtaManifest? = null) : OtaStatus
}
