package com.createsongs

import com.createsongs.data.Block
import com.createsongs.smart.parseSong
import com.createsongs.smart.preetiToUnicode
import com.createsongs.theory.clusterStart
import com.createsongs.theory.clusters
import com.createsongs.theory.fixVisualMatra
import com.createsongs.theory.syllables
import kotlin.test.Test
import kotlin.test.assertEquals

/** The Nepali phrases here are made up for the tests. */
class NepaliTest {
    @Test
    fun chordsSitAtTheStartOfASyllable() {
        assertEquals(listOf("प्रि", "य"), clusters("प्रिय"))
        assertEquals(0, clusterStart("प्रिय", 2))
        assertEquals(4, syllables("मेरो घर"))
        assertEquals("कि", fixVisualMatra("िक"))
    }

    @Test
    fun nepaliHeadingsAndInlineChords() {
        val parsed = parseSong("कोरस\n[C]मेरो घर [G]राम्रो\n\nअन्तरा १\n[Am]नयाँ दिन")
        val sections = parsed.blocks.map { it as Block.Section }
        // The written count stays in the heading, the way the sheet shows it.
        assertEquals(listOf("कोरस", "अन्तरा १"), sections.map { it.label })
        assertEquals("C       G\nमेरो घर राम्रो", sections[0].text)
    }

    @Test
    fun preetiBecomesUnicode() {
        assertEquals("नेपाली", preetiToUnicode("g]kfnL"))
        assertEquals("मेरो", preetiToUnicode("d]/f]"))
        assertEquals("प्रिय", preetiToUnicode("lk|o"))
        assertEquals("[C]घर", preetiToUnicode("[C]3/"))
    }
}
