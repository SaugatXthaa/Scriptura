package com.scriptura.metropulse

import com.scriptura.metropulse.theory.Articulation
import com.scriptura.metropulse.theory.ChordQuality
import com.scriptura.metropulse.theory.ChordSel
import com.scriptura.metropulse.theory.COF_MAJORS
import com.scriptura.metropulse.theory.COF_MINORS
import com.scriptura.metropulse.theory.DeckInstrument
import com.scriptura.metropulse.theory.FRET_WINDOWS
import com.scriptura.metropulse.theory.INTERVAL_ROWS
import com.scriptura.metropulse.theory.ScaleMode
import com.scriptura.metropulse.theory.buildScale
import com.scriptura.metropulse.theory.diatonicChord
import com.scriptura.metropulse.theory.diatonicChords
import com.scriptura.metropulse.theory.fretMidi
import com.scriptura.metropulse.theory.keySignature
import com.scriptura.metropulse.theory.minorish
import com.scriptura.metropulse.theory.pitchNameDefault
import com.scriptura.metropulse.theory.relativeChord
import com.scriptura.metropulse.theory.relativeKeyReadout
import com.scriptura.metropulse.theory.voicingMidis
import com.scriptura.metropulse.theory.TUNING_BASS
import com.scriptura.metropulse.theory.TUNING_GUITAR
import com.scriptura.metropulse.theory.TUNING_UKE
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/* Theory engine contract tests — the 11 scales, the diatonic 7th chords of
 * C major, the Circle-of-Fifths relative chords, key signatures and the
 * fretboard MIDI pitches (spec §1 item 7). */
class TheoryEngineTest {

    /* ── 11 scales: exact semitone sets for every mode from C ── */
    @Test
    fun allElevenScalesHaveExactIntervals() {
        val expected = mapOf(
            ScaleMode.MAJOR to listOf(0, 2, 4, 5, 7, 9, 11),
            ScaleMode.NATURAL_MINOR to listOf(0, 2, 3, 5, 7, 8, 10),
            ScaleMode.HARMONIC_MINOR to listOf(0, 2, 3, 5, 7, 8, 11),
            ScaleMode.MELODIC_MINOR to listOf(0, 2, 3, 5, 7, 9, 11),
            ScaleMode.DORIAN to listOf(0, 2, 3, 5, 7, 9, 10),
            ScaleMode.PHRYGIAN to listOf(0, 1, 3, 5, 7, 8, 10),
            ScaleMode.LYDIAN to listOf(0, 2, 4, 6, 7, 9, 11),
            ScaleMode.MIXOLYDIAN to listOf(0, 2, 4, 5, 7, 9, 10),
            ScaleMode.MAJOR_PENTATONIC to listOf(0, 2, 4, 7, 9),
            ScaleMode.MINOR_PENTATONIC to listOf(0, 3, 5, 7, 10),
            ScaleMode.BLUES to listOf(0, 3, 5, 6, 7, 10),
        )
        assertEquals(11, expected.size)
        assertEquals(11, ScaleMode.entries.size)
        expected.forEach { (mode, intervals) ->
            assertEquals(intervals, buildScale(0, mode).intervals, mode.label)
        }
    }

    @Test
    fun cMajorScaleSpellsSevenNaturalLetters() {
        val s = buildScale(0, ScaleMode.MAJOR)
        assertEquals(listOf("C", "D", "E", "F", "G", "A", "B"), s.names)
    }

    @Test
    fun cNaturalMinorBorrowsEbMajorSpellings() {
        val s = buildScale(0, ScaleMode.NATURAL_MINOR)
        assertEquals(listOf("C", "D", "Eb", "F", "G", "Ab", "Bb"), s.names)
        assertEquals("Eb", s.parentMajor)
    }

    @Test
    fun dDorianSpellsFromCLetters() {
        val s = buildScale(2, ScaleMode.DORIAN)
        assertEquals(listOf("D", "E", "F", "G", "A", "B", "C"), s.names)
        assertEquals("C", s.parentMajor)
    }

    @Test
    fun fSharpMajorSpellsWithSixSharps() {
        val s = buildScale(6, ScaleMode.MAJOR)
        assertEquals(listOf("F#", "G#", "A#", "B", "C#", "D#", "E#"), s.names)
    }

    @Test
    fun cBluesInsertsFlatFiveBetweenFourthAndFifth() {
        val s = buildScale(0, ScaleMode.BLUES)
        assertEquals(listOf("C", "Eb", "F", "Gb", "G", "Bb"), s.names)
    }

    @Test
    fun pentatonicScalesAdaptToFiveDegrees() {
        assertEquals(5, buildScale(0, ScaleMode.MAJOR_PENTATONIC).names.size)
        assertEquals(5, buildScale(0, ScaleMode.MINOR_PENTATONIC).names.size)
        assertEquals(6, buildScale(0, ScaleMode.BLUES).names.size)
    }

    /* ── diatonic triads of C major: the exact seven ── */
    @Test
    fun cMajorTriadsAreCDmEmFGAmBdim() {
        val dia = diatonicChords(buildScale(0, ScaleMode.MAJOR), sevenths = false)
        assertEquals(
            listOf("C", "Dm", "Em", "F", "G", "Am", "Bdim"),
            dia.map { it.symbol },
        )
        assertEquals(
            listOf("I", "ii", "iii", "IV", "V", "vi", "vii°"),
            dia.map { it.roman },
        )
    }

    /* ── diatonic 7ths of C major: Cmaj7 Dm7 Em7 Fmaj7 G7 Am7 Bm7b5 ── */
    @Test
    fun cMajorSeventhsMatchTheSpec() {
        val dia = diatonicChords(buildScale(0, ScaleMode.MAJOR), sevenths = true)
        assertEquals(
            listOf("Cmaj7", "Dm7", "Em7", "Fmaj7", "G7", "Am7", "Bm7b5"),
            dia.map { it.symbol },
        )
        assertEquals(ChordQuality.MAJ7, dia[0].quality)
        assertEquals(ChordQuality.MIN7, dia[1].quality)
        assertEquals(ChordQuality.DOM7, dia[4].quality)
        assertEquals(ChordQuality.HALF_DIM, dia[6].quality)
    }

    @Test
    fun harmonicMinorSeventhsStackWithoutCrashAndStayDistinct() {
        val dia = diatonicChords(buildScale(0, ScaleMode.HARMONIC_MINOR), sevenths = true)
        assertEquals(7, dia.size)
        dia.forEach { assertEquals(it.midiNotes.size, it.midiNotes.distinct().size) }
    }

    @Test
    fun pentatonicEnergyNodesStayPlayable() {
        // 5-degree scale — the wrapped stacks still yield 3-4 distinct pitches
        val dia = diatonicChords(buildScale(0, ScaleMode.MAJOR_PENTATONIC), sevenths = true)
        assertEquals(5, dia.size)
        dia.forEach { c ->
            assertTrue(c.midiNotes.size in 3..4, c.symbol)
            assertEquals(c.midiNotes.size, c.midiNotes.distinct().size, c.symbol)
        }
    }

    /* ── Circle-of-Fifths relative chords (spec §6 table) ── */
    @Test
    fun relativeChordsMatchTheSpecTable() {
        assertEquals("Am", relativeChord(0, ChordQuality.MAJ).symbol) // Cmaj ↔ Am
        assertEquals("Am7", relativeChord(0, ChordQuality.MAJ7).symbol) // Cmaj7 ↔ Am7
        assertEquals("Ebmaj", relativeChord(0, ChordQuality.MIN).symbol) // Cm ↔ Ebmaj
        assertEquals("Ebmaj7", relativeChord(0, ChordQuality.MIN7).symbol) // Cm7 ↔ Ebmaj7
        assertEquals("Bm7b5", relativeChord(0, ChordQuality.DOM7).symbol) // C7 ↔ Bm7b5
        assertEquals("Am7", relativeChord(0, ChordQuality.SUS4).symbol) // Csus4 ↔ Am7
    }

    @Test
    fun relativeChordOfRelativeIsTheOriginal() {
        listOf(ChordQuality.MAJ, ChordQuality.MIN, ChordQuality.MAJ7, ChordQuality.MIN7)
            .forEach { q ->
                val r = relativeChord(5, q)
                val back = relativeChord(r.rootPc, r.quality)
                assertEquals(5, back.rootPc, q.suffix)
            }
    }

    /* ── Circle of Fifths rings ── */
    @Test
    fun circleOfFifthsRingsMatchTheSpecOrder() {
        assertEquals(
            listOf("C", "G", "D", "A", "E", "B", "F#", "Db", "Ab", "Eb", "Bb", "F"),
            COF_MAJORS.map { it.name },
        )
        assertEquals(
            listOf("Am", "Em", "Bm", "F#m", "C#m", "G#m", "D#m", "Bbm", "Fm", "Cm", "Gm", "Dm"),
            COF_MINORS.map { it.name },
        )
        // each outer major pairs with the inner minor of the same index
        COF_MAJORS.forEachIndexed { i, k ->
            val relMinorPc = (k.pc + 9) % 12
            assertEquals(relMinorPc, COF_MINORS[i].pc, k.name)
        }
    }

    /* ── key signatures ── */
    @Test
    fun keySignaturesMatchTheSpecExamples() {
        assertEquals("0 sharps/flats", keySignature(0, ScaleMode.MAJOR).text)
        assertEquals("1 sharp (F#)", keySignature(7, ScaleMode.MAJOR).text)
        assertEquals("3 flats (Bb, Eb, Ab)", keySignature(0, ScaleMode.NATURAL_MINOR).text)
    }

    @Test
    fun minorSignatureEqualsItsRelativeMajor() {
        // C natural minor ↔ Eb major: same 3 flats
        assertEquals(keySignature(3, ScaleMode.MAJOR).text, keySignature(0, ScaleMode.NATURAL_MINOR).text)
        // D dorian ↔ C major: 0
        assertEquals(keySignature(0, ScaleMode.MAJOR).text, keySignature(2, ScaleMode.DORIAN).text)
    }

    @Test
    fun relativeKeyReadoutSwitchesSides() {
        val (typeM, nameM) = relativeKeyReadout(buildScale(0, ScaleMode.MAJOR))
        assertEquals("Relative Minor", typeM)
        assertEquals("Am", nameM)
        val (typeN, nameN) = relativeKeyReadout(buildScale(0, ScaleMode.NATURAL_MINOR))
        assertEquals("Relative Major", typeN)
        assertEquals("Eb", nameN)
    }

    /* ── fretboard MIDI pitches ── */
    @Test
    fun guitarOpenStringsAreE4B3G3D3A2E2() {
        assertEquals(listOf(64, 59, 55, 50, 45, 40), TUNING_GUITAR.openMidis)
        assertEquals(listOf("E4", "B3", "G3", "D3", "A2", "E2"), TUNING_GUITAR.labels)
    }

    @Test
    fun bassOpenStringsAreG2D2A1E1() {
        assertEquals(listOf(43, 38, 33, 28), TUNING_BASS.openMidis)
        // spec: bass-octave MIDI 28–55
        assertTrue(TUNING_BASS.openMidis.all { it in 28..55 })
    }

    @Test
    fun ukuleleIsReentrantHighG() {
        assertEquals(listOf(69, 64, 60, 67), TUNING_UKE.openMidis) // A4 E4 C4 G4
        assertTrue(TUNING_UKE.openMidis[0] > TUNING_UKE.openMidis[3]) // re-entrant
    }

    @Test
    fun fretMidiAddsFretsExactly() {
        assertEquals(52, fretMidi(40, 12)) // E2 + 12 frets = E3
        assertEquals(65, fretMidi(64, 1)) // E4 + 1 = F4
    }

    @Test
    fun fretWindowsCoverAllTwelveFrets() {
        val covered = FRET_WINDOWS.flatMap { it.first.toList() }
        // windows share their edge fret, matching the badges 1–5 / 5–9 / 9–12
        assertEquals(listOf(1..5, 5..9, 9..12), FRET_WINDOWS.map { it.first })
        assertEquals((1..12).toList(), covered.distinct())
    }

    /* ── voicings land in the right registers per instrument ── */
    @Test
    fun bassVoicingsStayInTheSpecOctaveWindow() {
        for (pc in 0..11) {
            val m = voicingMidis(pc, ChordQuality.MIN7, DeckInstrument.BASS)
            assertTrue(m.first() in 28..39, "pc=$pc → ${m.first()}")
            assertTrue(m.all { it in 28..55 }, "pc=$pc → $m")
        }
    }

    @Test
    fun pianoVoicingsStackAboveTheRoot() {
        val m = voicingMidis(0, ChordQuality.MAJ7, DeckInstrument.PIANO)
        assertEquals(listOf(48, 52, 55, 59), m)
    }

    @Test
    fun guitarVoicingsIncludeOctaveRootForStrum() {
        val m = voicingMidis(4, ChordQuality.MAJ, DeckInstrument.GUITAR)
        assertEquals(listOf(40, 44, 47, 52), m)
    }

    /* ── misc spec constants ── */
    @Test
    fun articulationStaggerValuesMatchTheSpec() {
        assertEquals(0, Articulation.BLOCK.staggerMs)
        assertEquals(42, Articulation.STRUM.staggerMs)
        assertEquals(340, Articulation.ARP.staggerMs)
    }

    @Test
    fun intervalTelemetryHasTheSpecEightRows() {
        assertEquals(
            listOf("P1", "m2", "M2", "m3", "M3", "P4", "P5", "TT", "m6", "M6", "m7", "M7"),
            INTERVAL_ROWS.map { it.label },
        )
    }

    @Test
    fun pitchNamesUseTheCoFAccidentalSide() {
        assertEquals("Db", pitchNameDefault(1))
        assertEquals("F#", pitchNameDefault(6))
        assertEquals("Ab", pitchNameDefault(8))
        assertEquals("Bb", pitchNameDefault(10))
    }

    @Test
    fun chordSelSymbolUsesDefaultPitchNames() {
        assertEquals("Am", ChordSel(9, ChordQuality.MIN).symbol)
        assertEquals("Cmaj7", ChordSel(0, ChordQuality.MAJ7).symbol)
    }

    @Test
    fun minorishModesResolveToInnerRing() {
        assertTrue(ScaleMode.NATURAL_MINOR in minorish)
        assertTrue(ScaleMode.DORIAN in minorish)
        assertTrue(ScaleMode.BLUES in minorish)
        assertTrue(ScaleMode.MAJOR !in minorish)
        assertTrue(ScaleMode.LYDIAN !in minorish)
    }

    @Test
    fun flatKeysCountDownTheCircle() {
        val expected = mapOf(5 to 1, 10 to 2, 3 to 3, 8 to 4, 1 to 5)
        expected.forEach { (pc, flats) -> assertEquals(flats, keySignature(pc, ScaleMode.MAJOR).flats) }
    }

    @Test
    fun diatonicChordsFollowTheKey() {
        val a = buildScale(9, ScaleMode.MAJOR)
        assertEquals(listOf(9, 1, 4, 8), diatonicChord(a, 1, true).pcs)
        assertEquals(4, diatonicChord(a, 5, true).rootPc)
    }

    @Test
    fun everyChordInEveryKeyMatchesItsNotes() {
        for (mode in ScaleMode.entries) for (root in 0..11) for (sevenths in listOf(false, true)) {
            val scale = buildScale(root, mode)
            diatonicChords(scale, sevenths).forEach { c ->
                val label = "$root $mode ${c.symbol}"
                assertEquals(c.quality.voicing.map { (c.rootPc + it) % 12 }, c.pcs, label)
                if (scale.pcs.size == 7) {
                    assertTrue(c.pcs.all { it in scale.pcs }, label)
                    assertEquals(if (sevenths) 4 else 3, c.pcs.size, label)
                }
            }
        }
    }

    @Test
    fun raisedNotesAreSpelledCorrectly() {
        assertEquals(listOf("C", "D", "Eb", "F", "G", "Ab", "B"), buildScale(0, ScaleMode.HARMONIC_MINOR).names)
        assertEquals("Ebmaj7#5", diatonicChords(buildScale(0, ScaleMode.HARMONIC_MINOR), true)[2].symbol)
    }
}
