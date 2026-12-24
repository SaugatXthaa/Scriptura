package com.scriptura.metropulse.audio

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/* v1.43.0 glitch-hardening regression tests — the recordings' audio fixes,
 * locked in: every rendered strum
 *   1. stays under the 0.95 peak ceiling (the DAC can never hard-clip the
 *      chord attacks — the "crackle on every chord" complaint), and
 *   2. ends on EXACT zero (the buffer boundary — natural end, voice recycle,
 *      stop() — can never step from a non-zero sample to silence, i.e. can
 *      never click). */

class ChordAudioRenderTest {

    private val instrumentNotes = mapOf(
        "guitar" to listOf(40, 45, 50, 55, 59, 64),   // E A D G B E open voicing
        "bass" to listOf(28, 33, 38, 43),
        "ukulele" to listOf(67, 60, 64, 69),
        "piano" to listOf(48, 52, 55, 60, 64),
    )

    private fun peakOf(pcm: StereoPcm): Float {
        var p = 0f
        for (i in pcm.left.indices) {
            val a = maxOf(abs(pcm.left[i]), abs(pcm.right[i]))
            if (a > p) p = a
        }
        return p
    }

    @Test
    fun everyInstrumentStaysUnderThePeakCeiling() {
        for ((inst, notes) in instrumentNotes) {
            val pcm = ChordAudioEngine().render(inst, notes)
            val peak = peakOf(pcm)
            assertTrue(peak <= 0.951f, "$inst rendered at peak $peak — above the 0.95 DAC-safety ceiling")
        }
    }

    @Test
    fun everyRenderEndsOnExactSilence() {
        for ((inst, notes) in instrumentNotes) {
            val pcm = ChordAudioEngine().render(inst, notes)
            // the very last sample is an EXACT zero (±0.0) — no buffer
            // boundary can step from a non-zero sample to silence
            assertEquals(0f, abs(pcm.left[pcm.frames - 1]), "$inst must end on exact silence")
            assertEquals(0f, abs(pcm.right[pcm.frames - 1]), "$inst must end on exact silence")
            // the 64-sample lead-in to that zero is already inaudible
            for (i in (pcm.frames - 64) until pcm.frames) {
                assertTrue(abs(pcm.left[i]) < 1e-4f && abs(pcm.right[i]) < 1e-4f,
                    "$inst tail sample $i too loud: ${pcm.left[i]} / ${pcm.right[i]}")
            }
        }
    }

    @Test
    fun repeatedRenderIsDeterministicPerEngineButCacheSafe() {
        // the pluck cache is per-engine; a second render of the same chord
        // must still satisfy both invariants (it takes the cached path)
        val e = ChordAudioEngine()
        val a = e.render("guitar", instrumentNotes.getValue("guitar"))
        val b = e.render("guitar", instrumentNotes.getValue("guitar"))
        assertTrue(peakOf(b) <= 0.951f)
        assertEquals(0f, abs(b.left[b.frames - 1]))
        assertEquals(a.frames, b.frames)
    }
}
