package com.scriptura.metropulse.tuner

import kotlin.math.pow
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/* TuningCatalogTest — spec verification set:
 *   · MIDI→Hz math including a NON-440 calibration
 *   · the STANDARD entries render EXACTLY the legacy string labels
 *     (the heads/labels/layout must be bit-for-bit unchanged)
 *   · global semitone transposition (−7…+7) applied dynamically
 *   · catalog integrity: string counts, category coverage, resolution
 *   · the dynamic-buffer tier mapping from the lowest target MIDI
 *   · CustomTuning JSON serialization round-trip */
class TuningCatalogTest {

    /* ── MIDI → Hz math (referenceA4 · 2^((midi−69)/12)) ── */

    @Test
    fun t01_midiToHz_a4_is440_byDefault() {
        assertEquals(440.0, NoteMath.midiToFreq(69), 1e-9)
    }

    @Test
    fun t02_midiToHz_knownPitches() {
        assertEquals(329.6276, NoteMath.midiToFreq(64), 0.001)   // E4
        assertEquals(82.4069, NoteMath.midiToFreq(40), 0.001)    // E2
        assertEquals(30.8677, NoteMath.midiToFreq(23), 0.001)    // B0
        assertEquals(27.5, NoteMath.midiToFreq(21), 1e-9)        // A0 (exactly 440/16)
        // A0 exact: 440·2^((21−69)/12)
        assertEquals(440.0 * 2.0.pow((21 - 69) / 12.0), NoteMath.midiToFreq(21), 1e-9)
    }

    @Test
    fun t03_midiToHz_non440_calibration_scalesEveryTarget() {
        // A4 = 435 → A4 is exactly 435, every other target scales by 435/440
        assertEquals(435.0, NoteMath.midiToFreq(69, 435.0), 1e-9)
        assertEquals(329.6276 * 435.0 / 440.0, NoteMath.midiToFreq(64, 435.0), 0.001)
        // octave relation is preserved under any calibration
        assertEquals(0.5, NoteMath.midiToFreq(57, 432.0) / NoteMath.midiToFreq(69, 432.0), 1e-9)
        // freq → exact midi round-trips for every catalog note
        TuningCatalog.ALL.forEach { t ->
            t.midi.forEach { m ->
                val f = NoteMath.midiToFreq(m)
                assertEquals(m.toDouble(), NoteMath.freqToMidi(f), 1e-6, "${t.id} midi $m")
            }
        }
    }

    /* ── STANDARD entries reproduce the legacy labels bit-for-bit ── */

    @Test
    fun t04_standardEntries_matchTheLegacyStrings_exactly() {
        fun labels(id: String) = TuningCatalog.byId(id)!!.midi.map { NoteMath.noteWithOctave(it) }
        assertEquals(listOf("E2", "A2", "D3", "G3", "B3", "E4"), labels("g6_std"))
        assertEquals(listOf("B1", "E2", "A2", "D3", "G3", "B3", "E4"), labels("g7_std"))
        assertEquals(
            listOf("E2", "E3", "A2", "A3", "D3", "D4", "G3", "G4", "B3", "B3", "E4", "E4"),
            labels("g12_std"),
        )
        assertEquals(listOf("E1", "A1", "D2", "G2"), labels("b4_std"))
        assertEquals(listOf("B0", "E1", "A1", "D2", "G2"), labels("b5_std"))
        // ukulele re-entrant High-G preserved (NOT ascending by pitch)
        assertEquals(listOf("G4", "C4", "E4", "A4"), labels("uke_std"))
    }

    @Test
    fun t05_standardFrequencies_matchTheLegacyMath() {
        // noteToFrequency("E2", 2) from the old table == midi 40 through NoteMath
        val legacyE2 = 440.0 * 2.0.pow((40 - 69) / 12.0)
        assertEquals(legacyE2, TuningCatalog.byId("g6_std")!!.midi.map { NoteMath.midiToFreq(it) }[0], 1e-9)
    }

    /* ── global semitone transposition ── */

    @Test
    fun t06_transposition_minusTwo_rendersWholeStepDown() {
        val std = TuningCatalog.byId("g6_std")!!
        val down2 = TuningCatalog.transposed(std.midi, -2)
        assertEquals(listOf(38, 43, 48, 53, 57, 62), down2)
        assertEquals(listOf("D2", "G2", "C3", "F3", "A3", "D4"), down2.map { NoteMath.noteWithOctave(it) })
    }

    @Test
    fun t07_transposition_plusSeven_clampsAtBounds() {
        assertEquals(7, TuningCatalog.clampTranspose(9))
        assertEquals(-7, TuningCatalog.clampTranspose(-9))
        assertEquals(0, TuningCatalog.clampTranspose(0))
        val std = TuningCatalog.byId("uke_std")!!
        assertEquals(std.midi.map { it + 7 }, TuningCatalog.transposed(std.midi, 7))
        // zero transposition returns the SAME list (no relabel churn)
        assertTrue(TuningCatalog.transposed(std.midi, 0) === std.midi)
    }

    @Test
    fun t08_transposition_appliesToAnyPreset_includingCustom() {
        val dropC = TuningCatalog.byId("g6_drop_c")!!
        assertEquals(dropC.midi.map { it + 3 }, TuningCatalog.transposed(dropC.midi, 3))
    }

    /* ── catalog integrity ── */

    @Test
    fun t09_everyTuning_hasTheInstrumentsStringCount() {
        TuningCatalog.ALL.forEach { t ->
            assertEquals(TuningCatalog.stringCount(t.inst), t.midi.size, "${t.id} string count")
            assertTrue(t.midi.all { it in 12..108 }, "${t.id} midi range")
        }
    }

    @Test
    fun t10_everyInstrument_hasAStandardFirst_andCategoryCoverage() {
        TuningCatalog.INSTRUMENT_KEYS.forEach { inst ->
            val list = TuningCatalog.forInstrument(inst)
            assertTrue(list.isNotEmpty(), "$inst has tunings")
            assertEquals(TuningCategory.STANDARD, list.first().category, "$inst opens on Standard")
        }
        val g6Cats = TuningCatalog.forInstrument("guitar6").map { it.category }.toSet()
        assertTrue(g6Cats.containsAll(setOf(
            TuningCategory.STANDARD, TuningCategory.LOWERED, TuningCategory.RAISED,
            TuningCategory.DROP, TuningCategory.OPEN, TuningCategory.MODAL, TuningCategory.SPECIAL,
        )), "guitar6 covers the spec categories")
        // drop ladder reaches at least Drop F# on guitar6 (spec: Drop D down to Drop E/F#)
        assertTrue(TuningCatalog.forInstrument("guitar6").any { it.category == TuningCategory.DROP && it.midi[0] <= 30 })
        // 12-string courses stay PAIRED in every entry
        TuningCatalog.forInstrument("guitar12").forEach { t ->
            for (k in 0 until 6) {
                assertTrue(t.midi[2 * k] <= t.midi[2 * k + 1], "${t.id} course ${k + 1} low/high order")
            }
        }
    }

    @Test
    fun t11_resolution_fallsBackToStandard_andResolvesCustom() {
        val customs = listOf(CustomTuning("abc", "guitar6", "Mine", listOf(36, 43, 48, 53, 57, 62)))
        // unknown id → the instrument's first (Standard) tuning
        val r1 = TuningCatalog.resolve("guitar6", "nope", customs)
        assertEquals("g6_std", r1.id)
        assertEquals(TuningCategory.STANDARD, r1.category)
        // null id → Standard
        assertEquals("g6_std", TuningCatalog.resolve("guitar6", null, emptyList()).id)
        // custom id → the saved tuning, category CUSTOM
        val r2 = TuningCatalog.resolve("guitar6", "custom:abc", customs)
        assertEquals("Mine", r2.name)
        assertEquals(TuningCategory.CUSTOM, r2.category)
        assertEquals(listOf(36, 43, 48, 53, 57, 62), r2.midi)
        // custom of ANOTHER instrument does not leak
        assertEquals("uke_std", TuningCatalog.resolve("uke", "custom:abc", customs).id)
    }

    @Test
    fun t12_12string_coursesArePaired() {
        assertTrue(TuningCatalog.coursePaired("guitar12"))
        assertTrue(!TuningCatalog.coursePaired("guitar6"))
        assertTrue(!TuningCatalog.coursePaired("uke"))
    }

    /* ── dynamic buffer tiers (spec: size from the lowest target MIDI) ── */

    @Test
    fun t13_windowTiers_fromLowestTargetMidi() {
        assertEquals(TuningCatalog.WINDOW_BASS_LOW, TuningCatalog.requiredWindow(21))  // A0 (full-step-down bass5)
        assertEquals(TuningCatalog.WINDOW_BASS_LOW, TuningCatalog.requiredWindow(23))  // B0 (bass5 standard)
        assertEquals(TuningCatalog.WINDOW_BASS, TuningCatalog.requiredWindow(24))      // C1 (drop C bass)
        assertEquals(TuningCatalog.WINDOW_BASS, TuningCatalog.requiredWindow(28))      // E1 (bass4)
        assertEquals(TuningCatalog.WINDOW_BASS, TuningCatalog.requiredWindow(35))      // B1 (7-string)
        assertEquals(TuningCatalog.WINDOW_BASS, TuningCatalog.requiredWindow(38))      // D2 (drop D guitar)
        assertEquals(TuningCatalog.WINDOW_BASS, TuningCatalog.requiredWindow(40))      // E2 — guitars keep the validated 4096
        assertEquals(TuningCatalog.WINDOW_STANDARD, TuningCatalog.requiredWindow(45))  // A2+ → the 2048 tier (ukulele)
        assertEquals(TuningCatalog.WINDOW_STANDARD, TuningCatalog.requiredWindow(60))  // C4 (uke)
    }

    @Test
    fun t14_windowTier_perActivePreset() {
        TuningCatalog.ALL.forEach { t ->
            val tier = TuningCatalog.requiredWindow(TuningCatalog.lowestMidi(t.midi))
            assertTrue(tier == 2048 || tier == 4096 || tier == 8192, "${t.id} → $tier")
        }
        // the instruments the spec names
        assertEquals(TuningCatalog.WINDOW_BASS_LOW, TuningCatalog.requiredWindow(TuningCatalog.lowestMidi(TuningCatalog.byId("b5_std")!!.midi)))
        assertEquals(TuningCatalog.WINDOW_BASS, TuningCatalog.requiredWindow(TuningCatalog.lowestMidi(TuningCatalog.byId("b4_std")!!.midi)))
        assertEquals(TuningCatalog.WINDOW_BASS, TuningCatalog.requiredWindow(TuningCatalog.lowestMidi(TuningCatalog.byId("g7_std")!!.midi)))
        assertEquals(TuningCatalog.WINDOW_STANDARD, TuningCatalog.requiredWindow(TuningCatalog.lowestMidi(TuningCatalog.byId("uke_std")!!.midi)))
    }

    /* ── custom tuning serialization ── */

    @Test
    fun t15_customCodec_roundTrip() {
        val list = listOf(
            CustomTuning("c1", "guitar6", "My Drop C", listOf(36, 43, 48, 53, 57, 62)),
            CustomTuning("c2", "bass5", "Sub A", listOf(21, 28, 33, 38, 43)),
            CustomTuning("c3", "uke", "Quote \"and\" slash \\ name", listOf(55, 60, 64, 69)),
        )
        val json = CustomTuningCodec.toJson(list)
        val back = CustomTuningCodec.fromJson(json)
        assertEquals(list, back)
    }

    @Test
    fun t16_customCodec_emptyAndMalformed() {
        assertEquals(emptyList<CustomTuning>(), CustomTuningCodec.fromJson(""))
        assertEquals(emptyList<CustomTuning>(), CustomTuningCodec.fromJson("not json"))
        assertEquals(emptyList<CustomTuning>(), CustomTuningCodec.fromJson("[]"))
        assertEquals(emptyList<CustomTuning>(), CustomTuningCodec.fromJson("""[{"id":"x"}]"""))   // missing fields
        assertEquals("[]", CustomTuningCodec.toJson(emptyList()))
    }

    @Test
    fun t17_customCodec_preservesUnicodeNames() {
        val list = listOf(CustomTuning("c9", "guitar7", "मेरो ट्यूनिङ ♯", listOf(28, 35, 40, 45, 50, 54, 59)))
        val back = CustomTuningCodec.fromJson(CustomTuningCodec.toJson(list))
        assertEquals(list, back)
    }

    /* ── octave guardrail scope ── */

    @Test
    fun t18_guardrailScope_coversLowDropInstruments_only() {
        // bass / 7-string / drop presets (lowest ≤ D2) are IN scope
        listOf("b4_std", "b5_std", "g7_std", "g6_drop_d", "g6_drop_fsharp", "g7_drop_e").forEach { id ->
            val t = TuningCatalog.byId(id)!!
            assertTrue(TuningCatalog.lowestMidi(t.midi) <= TuningCatalog.OCTAVE_GUARD_MAX_LOWEST_MIDI, "$id in scope")
        }
        // standard 6/12-string guitars and ukulele are OUT of scope
        listOf("g6_std", "g12_std", "uke_std", "uke_lowg").forEach { id ->
            val t = TuningCatalog.byId(id)!!
            assertTrue(TuningCatalog.lowestMidi(t.midi) > TuningCatalog.OCTAVE_GUARD_MAX_LOWEST_MIDI, "$id out of scope")
        }
        assertEquals(38, TuningCatalog.OCTAVE_GUARD_MAX_LOWEST_MIDI)
    }
}
