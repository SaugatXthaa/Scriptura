package com.createsongs

import com.createsongs.audio.*
import kotlin.math.PI
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals

class AudioChordTest {
    @Test
    fun findsCMajor() {
        val pcm = FloatArray(32000) { n ->
            listOf(261.63, 329.63, 392.0).sumOf { 0.3 * sin(2 * PI * it * n / 16000) }.toFloat()
        }
        assertEquals("C", AudioChordDetector.detect(pcm).single().name)
    }

    @Test
    fun placesChordsOnWords() {
        val out = AudioToChordProMerger.merge(
            listOf(TimedLyricSegment(0f, 4f, "one two")),
            listOf(TimedChord(0f, "C"), TimedChord(2.5f, "G")),
        )
        assertEquals("[C]one [G]two", out)
        val late = AudioToChordProMerger.merge(listOf(TimedLyricSegment(0f, 1f, "one")), listOf(TimedChord(2f, "D")))
        assertEquals("one [D]", late)
    }
}
