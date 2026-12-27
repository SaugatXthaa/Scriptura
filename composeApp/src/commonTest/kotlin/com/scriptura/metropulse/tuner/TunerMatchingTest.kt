package com.scriptura.metropulse.tuner

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/* TunerMatchingTest — spec verification set for the matching stage:
 *   · UNORDERED closest-string matching: min |detectedExactMidi − targetMidi|
 *     across ALL strings, never assuming ascending order — the ukulele's
 *     re-entrant High-G (G4 C4 E4 A4) and the 12-string's octave/unison
 *     courses must match their OWN string;
 *   · the octave-error guardrail on low/drop presets: a YIN octave lock on
 *     the 2nd harmonic of a weak-fundamental low string is re-pointed to the
 *     LOWER string and the fundamental (freq/2) is reported;
 *   · the guardrail must NOT hijack a deliberate pluck of the higher string
 *     of an octave pair (no fundamental energy → no redirect);
 *   · the guardrail is out of scope for standard-tuned guitars/ukulele
 *     (their matching is unchanged, bit for bit);
 *   · dynamic window tiers produce engines that actually detect at the
 *     tier's window size (2048 uke / 4096 bass / 8192 sub-B0). */
class TunerMatchingTest {

    private fun sine(freqHz: Double, sampleRate: Int = 44100, samples: Int = 4096, amp: Double = 0.8): ShortArray {
        val out = ShortArray(samples)
        for (i in 0 until samples) {
            out[i] = (amp * sin(2.0 * PI * freqHz * i / sampleRate) * 32767.0).toInt().toShort()
        }
        return out
    }

    /** two-component tone: a strong pitch at `fStrong` plus a weaker one at
     *  `fWeak` (the mic's attenuated fundamental) */
    private fun twoTone(fStrong: Double, fWeak: Double, weakAmp: Double, sampleRate: Int = 44100, samples: Int = 4096): ShortArray {
        val out = ShortArray(samples)
        for (i in 0 until samples) {
            val v = 0.8 * sin(2.0 * PI * fStrong * i / sampleRate) +
                weakAmp * sin(2.0 * PI * fWeak * i / sampleRate)
            out[i] = (v * 32767.0).toInt().toShort()
        }
        return out
    }

    private fun dropA7(): TuningPreset = TuningPreset(
        "dropa7", "Drop A", Instrument.GUITAR_7,
        listOf("A1", "E2", "A2", "D3", "G3", "B3", "E4"),
    )

    private fun g12(): TuningPreset = TuningPreset(
        "g12t", "Standard", Instrument.GUITAR_12,
        listOf("E2", "E3", "A2", "A3", "D3", "D4", "G3", "G4", "B3", "B3", "E4", "E4"),
    )

    /** a catalog entry as a DSP preset (MIDI → note names, same rendering) */
    private fun catalogPreset(id: String): TuningPreset {
        val t = TuningCatalog.byId(id)!!
        val inst = when (t.inst) {
            "guitar6" -> Instrument.GUITAR_6
            "guitar7" -> Instrument.GUITAR_7
            "guitar12" -> Instrument.GUITAR_12
            "bass4" -> Instrument.BASS_4
            "bass5" -> Instrument.BASS_5
            else -> Instrument.UKULELE
        }
        return TuningPreset(t.id, t.name, inst, t.midi.map { NoteMath.noteWithOctave(it) })
    }

    /* ── unordered matching ── */

    @Test
    fun t01_ukulele_highG_reentrant_matchesItsOwnString() {
        val engine = TunerEngine(TuningPresets.UKE_STD) // G4 C4 E4 A4 — NOT ascending
        // C4 (261.63) — a naive ascending-order matcher would call this
        // "below the first target"; the unordered rule matches string 1
        val r = engine.process(sine(261.63), 44100)
        assertEquals(1, r.stringIndex, "C4 is the 2nd physical string of G4 C4 E4 A4")
        assertEquals("C4", r.targetNote)
        assertEquals(0, r.cents)
        // G4 (392) — the re-entrant HIGH first string, index 0
        val g = engine.process(sine(392.0), 44100)
        assertEquals(0, g.stringIndex)
        assertEquals("G4", g.targetNote)
    }

    @Test
    fun t02_ukulele_lowG_matchesAcrossTheReentrantGap() {
        val engine = TunerEngine(TuningPresets.UKE_LOW_G) // G3 C4 E4 A4
        val r = engine.process(sine(196.0), 44100)
        assertEquals(0, r.stringIndex, "G3 (196 Hz) is the low string")
        val c = engine.process(sine(261.63), 44100)
        assertEquals(1, c.stringIndex, "C4 — directly above G3")
    }

    @Test
    fun t03_12string_octaveCourses_matchTheRightCourseString() {
        val engine = TunerEngine(g12())
        val low = engine.process(sine(82.41), 44100)
        assertEquals(0, low.stringIndex, "E2 course string (index 0)")
        assertEquals("E2", low.targetNote)
        val high = engine.process(sine(164.81), 44100)
        assertEquals(1, high.stringIndex, "E3 octave partner (index 1) — NOT merged into E2")
        assertEquals("E3", high.targetNote)
        // unison B3 course: both entries at B3 (59) — a pluck matches one of
        // the two strings of the pair (first-index tie-break)
        val b = engine.process(sine(246.94), 44100)
        assertEquals("B3", b.targetNote)
        assertTrue(b.stringIndex == 8 || b.stringIndex == 9, "B3 unison pair indices 8/9, got ${b.stringIndex}")
    }

    @Test
    fun t04_transposedTargets_matchByMidiNotByListPosition() {
        // guitar6 standard + 2 semitones: F#2 B2 E3 A3 C#4 F#4
        val engine = TunerEngine(
            TuningPreset("t", "t", Instrument.GUITAR_6,
                TuningCatalog.transposed(TuningCatalog.byId("g6_std")!!.midi, 2).map { NoteMath.noteWithOctave(it) }),
        )
        val r = engine.process(sine(92.50), 44100)   // F#2 = 92.499…? F#2 is midi 37 → 92.50 Hz
        assertEquals("F#2", r.targetNote, "transposed target matched at its own index")
        assertEquals(0, r.stringIndex)
        assertTrue(abs(r.cents) <= 1)
    }

    /* v1.57 — the FULL UI path the tunings page runs when the transpose
     * stepper is used: resolve(inst, presetId, customs) → transposed(midi, t)
     * → noteWithOctave LABELS (what the headstock pegs + the engine's preset
     * strings both receive) → the engine parses the labels back to MIDI.
     * Every catalog tuning of every instrument at EVERY legal transpose
     * (−7…+7) must round-trip exactly — one bad label (e.g. a negative or
     * double-digit octave) would silently retarget the whole tuner. */
    @Test
    fun t04b_transposedLabels_roundTrip_forEveryCatalogAndTranspose() {
        for (t in TuningCatalog.ALL) {
            for (tr in TuningCatalog.TRANSPOSE_MIN..TuningCatalog.TRANSPOSE_MAX) {
                val shifted = TuningCatalog.transposed(t.midi, tr)
                shifted.forEachIndexed { i, m ->
                    val label = NoteMath.noteWithOctave(m)
                    assertEquals(m, NoteMath.parseMidi(label),
                        "$t.id transpose $tr string $i: label \"$label\" must parse back to midi $m")
                }
            }
        }
    }

    /* v1.57 — NEGATIVE transposition and CUSTOM tunings follow the transpose
     * too (the +2 catalog case is pinned above; these are the other two
     * paths the UI stepper can reach): the tuner must match the TRANSPOSED
     * target and cents must read against it. */
    @Test
    fun t04c_transposedBass_andCustomTuning_matchTheirShiftedTargets() {
        // bass4 standard (E1 A1 D2 G2) − 7 → A0 D1 G1 C2 — the A0 27.5 Hz low string
        val bass = TunerEngine(
            TuningPreset("b", "b", Instrument.BASS_4,
                TuningCatalog.transposed(TuningCatalog.byId("b4_std")!!.midi, -7).map { NoteMath.noteWithOctave(it) }),
            config = com.scriptura.metropulse.tuner.yin.YinConfig.forSampleRate(44100, TuningCatalog.WINDOW_BASS_LOW),
        )
        val rb = bass.process(sine(27.5, samples = TuningCatalog.WINDOW_BASS_LOW), 44100)
        assertEquals("A0", rb.targetNote, "bass4 standard −7: the low string is A0 (27.5 Hz)")
        assertEquals(0, rb.stringIndex)

        // a saved custom tuning + transpose +2 — same path TunerScreen runs
        // for user tunings (resolve → transposed → labels)
        val customMidi = TuningCatalog.byId("uke_std")!!.midi          // G4 C4 E4 A4
        val cust = TunerEngine(
            TuningPreset("c", "c", Instrument.UKULELE,
                TuningCatalog.transposed(customMidi, 2).map { NoteMath.noteWithOctave(it) }),
            config = com.scriptura.metropulse.tuner.yin.YinConfig.forSampleRate(44100, TuningCatalog.WINDOW_STANDARD),
        )
        val rc = cust.process(sine(NoteMath.midiToFreq(69 + 2), samples = TuningCatalog.WINDOW_STANDARD), 44100) // A4+2 = B4
        assertEquals("B4", rc.targetNote, "custom uke tuning +2: A4 shifted to B4")
        assertEquals(3, rc.stringIndex)
        assertTrue(abs(rc.cents) <= 1)
    }

    /* ── octave-error guardrail (low/drop presets) ── */

    @Test
    fun t05_harmonicLockedLowString_isRepointedToTheFundamental() {
        val engine = TunerEngine(dropA7()) // A1 E2 A2 D3 G3 B3 E4
        // low A1 pluck whose 55 Hz fundamental the phone mic ate: the 2nd
        // harmonic (110) dominates, YIN octave-locks it, and BOTH
        // interpretations are periodic at 55 Hz — the guardrail must resolve
        // to the physical LOW string and report the fundamental either way
        val r = engine.process(twoTone(fStrong = 110.0, fWeak = 55.0, weakAmp = 0.35), 44100)
        assertEquals(0, r.stringIndex, "weak-fundamental A1 pluck → the A1 string")
        assertEquals("A1", r.targetNote)
        assertTrue(r.freq < 70.0, "the reported pitch is the fundamental, not the harmonic (got ${r.freq})")
        assertTrue(abs(r.cents) <= 12, "needle reads the A1 string (got ${r.cents} cents)")
    }

    @Test
    fun t06_deliberateHighStringPluck_isNotHijacked() {
        val engine = TunerEngine(dropA7())
        // a real A2 (110 Hz) pluck: NO 55 Hz energy — the probe must fail and
        // the direct match must stand
        val r = engine.process(sine(110.0), 44100)
        assertEquals(2, r.stringIndex, "pure A2 pluck stays on the A2 string")
        assertEquals("A2", r.targetNote)
        assertEquals(0, r.cents)
        assertTrue(r.freq > 100.0, "no octave halving happened (got ${r.freq})")
    }

    @Test
    fun t07_manualLock_bypassesTheGuardrail() {
        val engine = TunerEngine(dropA7())
        engine.manualStringIndex = 0   // user tapped the A1 peg
        val r = engine.process(twoTone(fStrong = 110.0, fWeak = 55.0, weakAmp = 0.35), 44100)
        assertEquals(0, r.stringIndex, "manual lock pins the tapped string")
        assertEquals("A1", r.targetNote)
    }

    @Test
    fun t08_bass_harmonicLock_onDropLowString_resolvesToTheLowString() {
        // bass drop D: D1 A1 D2 G2 — the low D1 (36.7 Hz) octave-locks to D2 (73.4)
        val engine = TunerEngine(TuningPreset("bd", "Drop D", Instrument.BASS_4, listOf("D1", "A1", "D2", "G2")))
        val r = engine.process(twoTone(fStrong = 73.42, fWeak = 36.71, weakAmp = 0.35), 44100)
        assertEquals(0, r.stringIndex, "D1 string, not its D2 octave partner")
        assertEquals("D1", r.targetNote)
        assertTrue(r.freq < 45.0, "fundamental reported (got ${r.freq})")
    }

    /* ── guardrail is OUT of scope for standard guitars / ukulele ── */

    @Test
    fun t09_standardGuitar_harmonicAmbiguity_isLeftAlone() {
        val engine = TunerEngine(TuningPresets.G6_STD) // lowest target E2 (40) > 38 → guardrail off
        // weak-fundamental G3 pluck whose harmonic G4 (392) dominates: G4 is
        // not a target and the guardrail must NOT rescue it (the spec scopes
        // the guardrail to bass / 7-string / drop presets) — the result stays
        // the historical unmatched/behaviour, never a synthesized G3 match
        val r = engine.process(twoTone(fStrong = 392.0, fWeak = 196.0, weakAmp = 0.35), 44100)
        assertTrue(r.stringIndex == -1 || r.stringIndex == 3, "either no match or the real G3 string (got ${r.stringIndex})")
        if (r.stringIndex == 3) {
            assertEquals("G3", r.targetNote)
            assertTrue(r.freq > 150.0, "no synthesized halving on an out-of-scope instrument (got ${r.freq})")
        }
    }

    /* ── dynamic window tiers actually detect at their window size ── */

    @Test
    fun t10_ukulele_detectsAtThe2048Window() {
        val engine = TunerEngine(
            TuningPresets.UKE_STD,
            config = com.scriptura.metropulse.tuner.yin.YinConfig.forSampleRate(44100, TuningCatalog.WINDOW_STANDARD),
        )
        val r = engine.process(sine(261.63, samples = TuningCatalog.WINDOW_STANDARD), 44100)
        assertEquals("C4", r.targetNote)
        assertEquals(1, r.stringIndex)
        assertTrue(r.confidence >= 0.85, "clean pluck confidence holds at 2048")
    }

    @Test
    fun t11_bass_detectsE1AtThe4096Window() {
        val engine = TunerEngine(
            TuningPresets.B4_STD,
            config = com.scriptura.metropulse.tuner.yin.YinConfig.forSampleRate(44100, TuningCatalog.WINDOW_BASS),
        )
        val r = engine.process(sine(41.20, samples = TuningCatalog.WINDOW_BASS), 44100)
        assertEquals("E1", r.targetNote)
        assertEquals(0, r.stringIndex)
    }

    @Test
    fun t12_bass5_detectsB0AtThe8192Window() {
        val engine = TunerEngine(
            catalogPreset("b5_std"),
            config = com.scriptura.metropulse.tuner.yin.YinConfig.forSampleRate(44100, TuningCatalog.WINDOW_BASS_LOW),
        )
        val r = engine.process(sine(30.87, samples = TuningCatalog.WINDOW_BASS_LOW), 44100)
        assertEquals("B0", r.targetNote)
        assertEquals(0, r.stringIndex)
    }

    @Test
    fun t13_bass5_detectsA0_subB0_floor() {
        // full-step-down bass5's A0 = 27.5 Hz — below the OLD 30 Hz floor,
        // inside the widened 25 Hz floor (the reason for the 8192 tier)
        val engine = TunerEngine(
            catalogPreset("b5_d"),
            config = com.scriptura.metropulse.tuner.yin.YinConfig.forSampleRate(44100, TuningCatalog.WINDOW_BASS_LOW),
        )
        val r = engine.process(sine(27.5, samples = TuningCatalog.WINDOW_BASS_LOW), 44100)
        assertEquals("A0", r.targetNote)
        assertEquals(0, r.stringIndex)
    }
}
