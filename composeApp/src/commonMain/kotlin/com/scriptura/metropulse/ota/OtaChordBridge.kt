package com.scriptura.metropulse.ota

import androidx.compose.ui.graphics.Color
import com.chordlib.audio.ChordAudioTuning
import com.chordlib.data.ChordLibCache
import com.chordlib.ui.ChordThemeTuning
import kotlin.math.ln

/* MetroPulse In-App OTA — the hot-reload bridge into the chords stack.
 *
 * [applyOtaBundleToChords] is the single entry point the App root calls on
 * EVERY emission of [OtaUpdateManager.activeBundle]: it pushes the bundle's
 * live values into the chord audio engine (strum timing + sustain curve),
 * the diagram motion (glide duration), the diagram theme (accent) and the
 * chord library itself (remote chord/voicing payloads). No restart — the
 * very next strum/diagram frame uses the new values.
 *
 * Identity guarantee: the embedded default bundle reproduces the exact
 * v1.48.0 behavior, so an untouched payload changes NOTHING. And every
 * step is defensive — an odd value can only fall back to its default,
 * never break playback or drawing. */

/** Pushes a live bundle into the running chord stack (hot reload). */
fun applyOtaBundleToChords(bundle: AppConfigBundle) {
    // 1) DSP: strum timing + sustain/decay curve.
    runCatching {
        // 0 ms keeps the per-instrument gaps (guitar 40, bass 50, ukulele 35, piano 30);
        // any OTA value > 0 becomes the global strum gap for every instrument.
        ChordAudioTuning.strumGapMsOverride =
            if (bundle.strumDelayMs > 0L) bundle.strumDelayMs.coerceAtMost(250L).toInt() else null

        // Sustain scale relative to the identity decay 0.996: ratio == 1.0
        // renders the EXACT built-in curve, smaller ratios sustain longer,
        // larger ratios decay faster. Clamped so audio can never go silent
        // or run away.
        ChordAudioTuning.sustainDecayScale =
            if (bundle.stringDecay in 0.90..0.9999) {
                (ln(bundle.stringDecay) / ln(0.996)).coerceIn(0.4, 3.0)
            } else {
                1.0
            }
    }.onFailure { resetChordTuningsToDefaults() }

    // 2) UI: glide duration + diagram accent.
    runCatching {
        ChordThemeTuning.glideMs = bundle.animationDurationMs
        ChordThemeTuning.accentOverride = parseOtaHexColor(bundle.primaryAccentHex)
    }

    // 3) The chord library itself: a non-blank chordsJson swaps the library
    //    (per instrument, bundled data fills any gap); blank = bundled only.
    runCatching {
        ChordLibCache.otaOverrideJson = bundle.chordsJson.takeIf { it.isNotBlank() }
    }
}

/** Reverts every audio/UI tuning to the embedded identity defaults. */
fun resetChordTuningsToDefaults() {
    applyOtaBundleToChords(AppConfigBundle.DEFAULT)
}

/** Parses `#RRGGBB` into a Compose color; anything else → null (built-in accent kept). */
fun parseOtaHexColor(hex: String): Color? = runCatching {
    val h = hex.trim().removePrefix("#")
    if (h.length != 6) null else Color(0xFF000000L or h.toLong(16))
}.getOrNull()
