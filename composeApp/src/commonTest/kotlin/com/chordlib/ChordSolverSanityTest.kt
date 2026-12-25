package com.chordlib

import com.chordlib.data.FretSolver
import com.chordlib.data.PianoSolver
import com.chordlib.model.Instrument
import com.chordlib.model.MusicTheory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/* Sanity tests for the chord library integrated from the uploaded
 * chord-library-kmp zip. The bundled-JSON parity check (1,824 chords /
 * 10,860 voicings / solver equality) runs in the zip's own standalone
 * build (jvmTest SolverParityTest) where the resources are readable;
 * here the solvers themselves are exercised — they are the pure
 * compute behind the library and the Songs popup. */
class ChordSolverSanityTest {
    @Test
    fun guitarCMajorSpellsTheTriad() {
        val voicings = FretSolver.voicings(Instrument.GUITAR, 0, "maj")
        assertTrue(voicings.isNotEmpty(), "C major must produce guitar voicings")
        val first = voicings.first()
        val pitchClasses = first.midiNotes.map { it % 12 }.toSet()
        assertTrue(pitchClasses.containsAll(setOf(0, 4, 7)), "C major voicing must spell C E G, got $pitchClasses")
        assertEquals(6, first.frets.size, "guitar voicing has six strings")
    }

    @Test
    fun pianoEAugMatchesTheReferenceDiagram() {
        // the reference screenshot: E aug on piano spells E G# C ("1 3 5" badges)
        val voicings = PianoSolver.voicings(4, "aug")
        assertTrue(voicings.isNotEmpty(), "E aug must produce piano voicings")
        val pcs = voicings.first().midiNotes.map { it % 12 }.toSet()
        assertEquals(setOf(4, 8, 0), pcs, "E aug must spell E G# C, got $pcs")
    }

    @Test
    fun everyInstrumentSolvesEveryRootAndQuality() {
        for (instrument in listOf(Instrument.GUITAR, Instrument.BASS, Instrument.UKULELE)) {
            for (root in 0 until 12) {
                for (key in MusicTheory.qualityKeys(instrument)) {
                    val voicings = FretSolver.voicings(instrument, root, key)
                    assertTrue(voicings.isNotEmpty(), "$instrument root $root $key must have at least one voicing")
                }
            }
        }
    }

    @Test
    fun theoryTablesAreIntact() {
        assertEquals(38, MusicTheory.QUALITIES.size)
        assertEquals(12, MusicTheory.SHARP.size)
        assertEquals(12, MusicTheory.FLAT.size)
    }
}
