package com.createsongs

import com.createsongs.audio.chordedLine
import com.createsongs.audio.suggestChord
import com.createsongs.theory.Key
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class VoiceTest {
    private val cMajor = Key("C", false)

    @Test
    fun suggestsTheTriadThatFits() {
        assertEquals("C", suggestChord(listOf(0, 0, 4, 7, 0, 4), cMajor))
        assertEquals("G", suggestChord(listOf(7, 7, 11, 2, 7), cMajor))
        assertNull(suggestChord(listOf(0), cMajor))
    }

    @Test
    fun aPhraseGetsAChordChange() {
        val pitches = listOf(0, 0, 4, 7, 0, 0, 7, 7, 11, 2, 7, 7)
        assertEquals("C            G\nsing it over now", chordedLine("sing it over now", pitches, cMajor))
        assertEquals("plain words", chordedLine("plain words", emptyList(), cMajor))
    }
}
