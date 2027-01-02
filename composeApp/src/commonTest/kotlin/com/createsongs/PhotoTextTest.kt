package com.createsongs

import com.createsongs.smart.OcrWord
import com.createsongs.smart.ocrText
import com.createsongs.smart.parseSong
import com.createsongs.theory.devanagariSyllables
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** A photographed Nepali hymn: words stay whole, chords stay over their syllable. */
class PhotoTextTest {
    private fun line(y: Float, height: Float, x0: Float, text: List<String>, page: Int = 0): List<OcrWord> {
        var x = x0
        return text.mapIndexed { i, word ->
            val width = word.length * height * .55f
            // A Devanagari box may sit on the headline or on the baseline.
            val dy = if (i % 2 == 1) height * .28f else 0f
            OcrWord(page, x, y + dy, width, height, word).also { x += width + height * .35f }
        }
    }

    private fun chords(y: Float, height: Float, at: List<Float>, names: List<String>): List<OcrWord> =
        names.mapIndexed { i, name -> OcrWord(0, at.getOrElse(i) { 0f }, y, name.length * height * .55f, height * .8f, name) }

    private fun hymn(): List<OcrWord> {
        val h = 40f
        val words = mutableListOf<OcrWord>()
        var y = 80f
        words += line(y, h * 1.2f, 380f, listOf("म", "गाउँछु", "हल्लेलुयाह"))
        val rows = listOf(
            listOf("Verse", "1") to emptyList(),
            listOf("म", "गाउँछु", "हल्लेलुयाह", "मेरो", "शब्दको", "सामुने") to listOf("C", "F"),
            listOf("म", "गाउँछु", "हल्लेलुयाह", "अविश्वासमन्दा", "चक्को", "स्वरले") to listOf("Am", "G"),
        )
        for ((text, names) in rows) {
            y += h * 3.0f
            val row = line(y, h, 200f, text)
            if (names.isNotEmpty()) words += chords(y - h * 1.1f, h, listOf(row[0].x, row[3].x), names)
            words += row
            words += OcrWord(0, 900f, y + 10f, 60f, h * .8f, "18–")
        }
        return words
    }

    @Test
    fun photographedWordsAreNotSplitOrIndented() {
        val text = ocrText(hymn(), photo = true).lines().filter { it.isNotBlank() }
        assertTrue(text.none { it.startsWith(" ") }, "a photo has no left margin to keep: $text")
        assertTrue(text.any { it == "म गाउँछु हल्लेलुयाह मेरो शब्दको सामुने" }, text.joinToString(" / "))
        assertTrue(text.none { "18" in it }, "a page number is not part of the song: $text")
    }

    @Test
    fun chordsSitOverTheSyllableTheyAreWrittenAbove() {
        val text = ocrText(hymn(), photo = true).lines().filter { it.isNotBlank() }
        val pair = text.zipWithNext().first { (above, below) -> below.startsWith("म गाउँछु") }
        assertEquals("C", pair.first.trim().substringBefore(" "), pair.first)
        assertTrue(pair.first.indexOf("F") > 1, "the second chord keeps its column: ${pair.first}")
    }

    @Test
    fun theTitleAboveTheFirstHeadingIsRead() {
        val song = parseSong(ocrText(hymn(), photo = true))
        assertEquals("म गाउँछु हल्लेलुयाह", song.title)
        assertTrue(song.blocks.isNotEmpty())
    }

    @Test
    fun aSyllableIsNotACodePoint() {
        assertEquals(3, devanagariSyllables("गाउँछु"))
        assertEquals(5, devanagariSyllables("हल्लेलुयाह"))
        assertEquals(3, devanagariSyllables("प्रशंसा"))
    }
}
