package com.scriptura.metropulse.tuner

import com.scriptura.metropulse.tuner.yin.YinConfig
import com.scriptura.metropulse.tuner.yin.YinDetector
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sqrt

/* TunerEngine — the platform-agnostic tuner brain (spec entry point).
 *
 * One instance per tuner session. process() receives a PCM16 analysis
 * window (the RingBuffer's newest 4096 samples) plus the actual device
 * sample rate and returns a TuningResult per frame:
 *
 *   1. RMS on the normalized window — silence (RMS < 0.002) returns a
 *      zeroed result (freq = 0) per the spec's edge case.
 *   2. YinDetector (spec Steps 1–7) — fundamental + confidence.
 *   3. Octave correction is inside the detector (30–500 Hz).
 *   4. Matching against the ACTIVE preset (see below).
 *   5. TuningResult assembled with note/midi of the DETECTED pitch and
 *      target/cents/stringIndex of the MATCHED string.
 *
 * MATCHING LOGIC (spec, exact):
 *   1. compute the DETECTED pitch as an exact fractional MIDI note
 *      (detectedExactMidi = 69 + 12·log2(freq/calibration)) and match it
 *      against EVERY string by minimum |detectedExactMidi − targetMidi|.
 *      The matching is UNORDERED — it never assumes the preset ascends by
 *      pitch: the ukulele's re-entrant High-G (G4 C4 E4 A4) and the
 *      12-string's octave/unison courses match exactly like any other
 *      string (for equal-temperament targets this is the same ranking as
 *      the previous min-|cents| rule: cents = 100·(detMidi − targetMidi)).
 *   2. pick the string with the minimum distance
 *   3. if min distance > 0.50 semitones (±50 cents) → no match
 *      (stringIndex = -1)
 *   4. octave-ambiguous ties (two strings equal distance): prefer the string
 *      the user last tapped (manual mode, [manualStringIndex]), else the
 *      lowest string (auto mode — presets list low→high so the lower index
 *      is the lower string)
 *
 * OCTAVE-ERROR GUARDRAIL (low/drop strings — bass, 7-string, Drop F#/E):
 *   a phone mic rolls off the fundamental of a very low string, and YIN
 *   then locks the strong 2nd harmonic: a plucked bass A1 reads as A2 and
 *   the gauge highlights the WRONG string. Guard: in AUTO mode, on presets
 *   whose lowest open string is D2 (MIDI 38) or lower, when the winning
 *   target is one octave ABOVE another target —
 *       abs((detectedExactMidi − 12) − targetMidi) < 0.35
 *   (spec formula) — AND the window's spectrum actually shows the
 *   hypothesized fundamental (energy at freq/2 ≥ [OCTAVE_HARMONIC_RATIO]
 *   of the energy at freq, Goertzel probe), the match re-points to the
 *   LOWER string and the reported pitch is the fundamental (freq/2), so
 *   the needle, the cents and the Hz deviation all read the physical
 *   string. The spectral probe is what keeps a deliberate pluck of the
 *   HIGHER string of an octave pair matched to itself: a real A2 pluck has
 *   no 55 Hz energy (leakage ≈ 0.001–0.006), while a YIN octave error on
 *   a weak-fundamental A1 pluck leaves 0.1–0.4 of it behind. Manual mode
 *   (user tapped a peg) bypasses the guardrail entirely, and presets whose
 *   lowest string is above D2 (standard 6/12-string guitars, ukulele)
 *   never trigger it — their matching is bit-for-bit the previous rule.
 *
 * PRESET SWITCHING: assigning [preset] mid-stream rebuilds the targets, so
 * the NEXT processed window already uses the new tuning's targets.
 *
 * The engine is pure Kotlin: it compiles for Android (JVM) and iOS (Kotlin/
 * Native) with zero external dependencies, and it holds no audio hardware —
 * capture is injected as an AudioChunkSource by the host (TunerController).
 */
class TunerEngine(
    preset: TuningPreset = TuningPresets.DEFAULT,
    /** concert-pitch calibration, A4 = 415–466 Hz (default 440) */
    val calibration: Double = 440.0,
    config: YinConfig = YinConfig.forSampleRate(44100),
) {

    private val detector = YinDetector(config)

    /** the active tuning — reassigning it switches targets mid-stream */
    var preset: TuningPreset = preset
        set(value) {
            field = value
            rebuildTargets()
        }

    /** 0-based index of the string the user last tapped (MANUAL mode) or
     *  null for AUTO — breaks octave-ambiguous matching ties per spec. */
    var manualStringIndex: Int? = null

    private var targetFreqs = DoubleArray(0)
    private var targetNotes: List<String> = emptyList()
    /** the preset's open strings as MIDI integers — the matching key */
    private var targetMidis = IntArray(0)

    init {
        rebuildTargets()
    }

    private fun rebuildTargets() {
        val strings = preset.strings
        targetMidis = IntArray(strings.size) { NoteMath.parseMidi(strings[it]) }
        targetFreqs = DoubleArray(strings.size) { i ->
            NoteMath.midiToFreq(targetMidis[i], calibration)
        }
        targetNotes = strings
    }

    /** the active preset's lowest open string as MIDI (guardrail scope) */
    internal fun lowestTargetMidi(): Int = targetMidis.minOrNull() ?: 69

    /** calibration-scaled target frequency of each preset string, low→high */
    fun targetFrequencies(): List<Double> = targetFreqs.toList()

    /**
     * Analyze one PCM16 window. `chunk` must hold at least the detector's
     * window (4096 samples); a larger array's first `window` samples are used.
     */
    fun process(chunk: ShortArray, sampleRate: Int): TuningResult {
        if (chunk.isEmpty() || sampleRate <= 0) return TuningResult.SILENT

        // normalized RMS (±1.0 scale) — spec edge case: RMS < 0.002 is silence
        var sum = 0.0
        for (i in chunk.indices) {
            val v = chunk[i] / 32768.0
            sum += v * v
        }
        val rms = sqrt(sum / chunk.size)
        if (rms < RMS_SILENCE) return TuningResult.SILENT.copy(rms = rms)

        val detection = detector.detect(chunk, sampleRate)
            ?: return TuningResult.SILENT.copy(rms = rms)
        val freq = detection.freq

        // detected pitch as note name / midi ("" and 0 when unmappable)
        val midi = NoteMath.nearestMidi(freq, calibration)
        val note = if (midi in 12..108) NoteMath.noteWithOctave(midi) else ""

        // MATCHING (spec): min |detectedExactMidi − targetMidi| across ALL
        // strings — unordered, never assuming the preset ascends (uke High-G
        // G4-C4-E4-A4 and 12-string octave/unison courses included)
        val detExactMidi = NoteMath.freqToMidi(freq, calibration)
        var bestIdx = -1
        var bestDiff = Double.MAX_VALUE
        for (i in targetMidis.indices) {
            val d = abs(detExactMidi - targetMidis[i])
            if (d < bestDiff - 1e-9) {
                bestDiff = d
                bestIdx = i
            } else if (abs(d - bestDiff) <= 1e-9) {
                // tie (octave ambiguity): prefer the user's tapped string,
                // else the lowest string (lower index = lower pitch)
                val manual = manualStringIndex
                if (bestIdx != manual && (manual == i || i < bestIdx)) {
                    bestDiff = d
                    bestIdx = i
                }
            }
        }
        if (bestIdx < 0 || bestDiff > MATCH_MIDI_DIFF) {
            // spec step 3: nearest string off by > 50 cents → no match
            return TuningResult(
                freq = freq, midi = midi, note = note, cents = 0,
                targetNote = "", targetFreq = 0.0, stringIndex = -1,
                confidence = detection.confidence, rms = rms,
            )
        }

        // OCTAVE-ERROR GUARDRAIL — see the file header. AUTO mode only, low/
        // drop presets only (lowest open string ≤ D2), and only when the
        // detected pitch sits an octave ABOVE another target within 0.35
        // semitones (spec formula) with the fundamental actually present in
        // the window's spectrum.
        var matchedFreq = freq
        if (manualStringIndex == null &&
            targetMidis.min() <= TuningCatalog.OCTAVE_GUARD_MAX_LOWEST_MIDI
        ) {
            var lowIdx = -1
            for (j in targetMidis.indices) {
                if (targetMidis[j] < targetMidis[bestIdx] &&
                    abs((detExactMidi - 12.0) - targetMidis[j]) < 0.35
                ) { lowIdx = j; break }
            }
            if (lowIdx >= 0 && octaveHarmonicConfirmed(chunk, sampleRate, freq)) {
                // the mic saw the 2nd harmonic of the low string — read the
                // FUNDAMENTAL so the needle/cents/Hz all describe that string
                matchedFreq = freq / 2.0
                bestIdx = lowIdx
            }
        }

        val matchedMidi = if (matchedFreq != freq) NoteMath.nearestMidi(matchedFreq, calibration) else midi
        val matchedNote = if (matchedFreq != freq && matchedMidi in 12..108) NoteMath.noteWithOctave(matchedMidi) else note
        val targetFreq = targetFreqs[bestIdx]
        val cents = NoteMath.centsBetween(matchedFreq, targetFreq).roundToInt().coerceIn(-50, 50)
        return TuningResult(
            freq = matchedFreq, midi = matchedMidi, note = matchedNote, cents = cents,
            targetNote = targetNotes[bestIdx], targetFreq = targetFreq,
            stringIndex = bestIdx, confidence = detection.confidence, rms = rms,
        )
    }

    /** SPECTRAL CONFIRMATION of the octave-error hypothesis: the hypothesized
     *  fundamental (freq/2) must carry real energy in this very window —
     *  a YIN octave error on a weak-fundamental low pluck leaves the
     *  fundamental at −3…−20 dB of the harmonic, while a deliberate pluck
     *  of the higher string has NONE (rectangular-window leakage into a
     *  5-bin-away probe is ≈ −30 dB). Goertzel probes over the raw window;
     *  pure common code, no platform dependency. */
    private fun octaveHarmonicConfirmed(chunk: ShortArray, sampleRate: Int, freq: Double): Boolean {
        val f2 = freq / 2.0
        if (f2 < 20.0 || f2 >= sampleRate / 2.0 || freq >= sampleRate / 2.0) return false
        val eFund = goertzelPower(chunk, sampleRate, freq)
        if (eFund <= 0.0) return false
        val eLow = goertzelPower(chunk, sampleRate, f2)
        return eLow >= OCTAVE_HARMONIC_RATIO * eFund
    }

    /** normalized power of `freq` in `chunk` (Goertzel single-bin DFT) */
    private fun goertzelPower(chunk: ShortArray, sampleRate: Int, freq: Double): Double {
        val n = chunk.size
        if (n == 0 || freq <= 0.0 || freq >= sampleRate / 2.0) return 0.0
        val coeff = 2.0 * cos(2.0 * PI * freq / sampleRate)
        var s1 = 0.0
        var s2 = 0.0
        for (i in 0 until n) {
            val s0 = chunk[i].toDouble() + coeff * s1 - s2
            s2 = s1
            s1 = s0
        }
        val power = s1 * s1 + s2 * s2 - coeff * s1 * s2
        return power / (n.toDouble() * n)
    }

    companion object {
        /** spec edge case: windows below this RMS are silence */
        const val RMS_SILENCE = 0.002

        /** spec step 3: no match when the nearest string is off by > 50 cents
         *  (= [MATCH_MIDI_DIFF] semitones on the exact-MIDI scale) */
        const val MATCH_CENTS = 50.0
        const val MATCH_MIDI_DIFF = 0.50

        /** the fundamental probe floor for the octave guardrail: the energy
         *  at freq/2 must reach this fraction of the energy at freq
         *  (≈ a −13 dB fundamental — inside the phone-mic roll-off band
         *  where YIN actually octave-errors, and far above the ≈ −30 dB
         *  leakage a pure higher-string pluck leaves in the probe bin) */
        const val OCTAVE_HARMONIC_RATIO = 0.05
    }
}
