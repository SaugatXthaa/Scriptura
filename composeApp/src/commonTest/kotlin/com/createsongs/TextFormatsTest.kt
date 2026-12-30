package com.createsongs

import com.createsongs.data.Block
import com.createsongs.smart.parseSong
import kotlin.test.Test
import kotlin.test.assertEquals

/** All lyrics here are made up for the tests. */
class TextFormatsTest {
    private fun texts(input: String) = parseSong(input).blocks.map { (it as Block.Section).text }

    @Test
    fun chordsHiddenInsideWords() {
        val input = "VERSE\nI dGon't walk the road.\nTG/Bhere is a light.\nSCₘ⁶/E♭omewhere over there\n  B⁷  All the lamps are lEₘit."
        assertEquals(
            "   G\nI don't walk the road.\n G/B\nThere is a light.\n Cm6/Eb\nSomewhere over there\n  B7                   Em\n    All the lamps are lit.",
            texts(input).single(),
        )
    }

    @Test
    fun capitalLettersThatStartWordsAreNotChords() {
        val input = "Dawn comes GenEtly here\nCCₘake it brDight\nA day goes bBy"
        val lyrics = texts(input).single().lines().filterIndexed { i, _ -> i % 2 == 1 }
        assertEquals(listOf("Dawn comes Gently here", "Cake it bright", "A day goes by"), lyrics)
    }

    @Test
    fun headerBlockWithScaleAndBeat() {
        val parsed = parseSong("Morning Song\nEnglish #2\nScale: C | Beat: 4/4\n\nWake with the [C]light of [G]day\nfor[Gsus]ever[G]more")
        assertEquals("Morning Song", parsed.title)
        assertEquals("English #2", parsed.notes)
        assertEquals("C", parsed.key)
        assertEquals("4/4", parsed.signature)
        assertEquals("              C        G\nWake with the light of day\n   Gsus G\nforevermore", texts("Scale: C | Beat: 4/4\nWake with the [C]light of [G]day\nfor[Gsus]ever[G]more").single())
    }
}
