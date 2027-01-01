package com.createsongs

import com.createsongs.data.Block
import com.createsongs.data.Link
import com.createsongs.smart.PdfGlyph
import com.createsongs.smart.parseSong
import com.createsongs.smart.pdfText
import com.createsongs.smart.readWebPage
import com.createsongs.theory.Chord
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/** All lyrics here are made up for the tests. */
class SmartImportTest {
    @Test
    fun headingsDetailsAndChords() {
        val parsed = parseSong("Capo 2\nKey: G\n\n[Intro]  G  C\n\nVerse 1:\nG\u00A0\u00A0\u00A0\u00A0\u00A0\u00A0C\nMorning on the hill\n\nCHORUS\n(D)    | Em\nCall me home")
        val sections = parsed.blocks.map { it as Block.Section }
        // The written count stays in the heading, the way the sheet shows it.
        assertEquals(listOf("Intro", "Verse 1", "Chorus"), sections.map { it.label })
        assertEquals("G      C\nMorning on the hill", sections[1].text)
        assertEquals(2, parsed.capo)
        assertEquals("G", parsed.key)
    }

    @Test
    fun repeatedStanzasBecomeChoruses() {
        val chorus = "F          C\nSing it over again"
        val text = "C\nThe first thing I saw\n\n$chorus\n\nG\nSomething else entirely\n\n$chorus"
        assertEquals(listOf("Verse", "Chorus", "Verse", "Chorus"), parseSong(text).blocks.map { (it as Block.Section).label })
    }

    @Test
    fun blankLinesBetweenChordAndLyricAreRemoved() {
        val parsed = parseSong("G\n\nOne line here\n\nC\n\nAnother line here")
        assertEquals("G\nOne line here", (parsed.blocks[0] as Block.Section).text.lineSequence().take(2).joinToString("\n"))
    }

    @Test
    fun pastedTabKeepsStringsAndTiming() {
        val tab = parseSong(
            "e|---------0-----|\n" +
                "B|-------1-----3-|\n" +
                "G|-----0---------|\n" +
                "D|---2-----------|\n" +
                "A|-3-------5h7---|\n" +
                "E|---------------|",
        ).blocks.filterIsInstance<Block.Tab>().single()
        assertEquals(listOf(40, 45, 50, 55, 59, 64), tab.midi)
        fun column(string: Int, fret: Int) = tab.columns.indexOfFirst { it.cells[string]?.fret == fret }
        assertEquals(1, column(2, 2) - column(1, 3))
        assertEquals(1, column(3, 0) - column(2, 2))
        assertEquals(Link.Hammer, tab.columns[column(1, 7)].cells[1]!!.link)
    }

    @Test
    fun webPageWithPreformattedChords() {
        val page = readWebPage(
            "<html><head><title>Quiet Road Chords | Site</title></head><body><nav>A</nav>" +
                "<pre>[Verse]\n<b>G</b>      <b>C</b>\nWalking the quiet road</pre></body></html>",
        )
        assertNotNull(page)
        assertEquals("Quiet Road", page.title)
        assertEquals("[Verse]\nG      C\nWalking the quiet road", page.text)
        assertNull(readWebPage("<html><body><div id=app></div></body></html>"))
    }

    @Test
    fun pdfChordsLandOnTheSyllableBelowThem() {
        // A proportional font: "i" is narrow and "W" is wide.
        fun line(text: String, y: Float): List<PdfGlyph> {
            var x = 40f
            return text.map { c ->
                val width = when (c) { 'i', ' ' -> 3f; 'W' -> 11f; else -> 6f }
                PdfGlyph(1, x, y, width, 10f, c.toString()).also { x += width }
            }
        }
        val lyric = "Wild and wide"
        val wide = line(lyric, 112f)[9].x
        val chords = listOf(PdfGlyph(1, 40f, 100f, 6f, 10f, "C"), PdfGlyph(1, wide, 100f, 6f, 10f, "G"))
        assertEquals("C        G\nWild and wide", pdfText(chords + line(lyric, 112f)))
    }

    @Test
    fun chordSpellingsFromWebsites() {
        listOf("C(add9)", "Em7add11", "G7sus4", "Am(maj7)", "Bbmaj7#11").forEach { assertNotNull(Chord.parse(it), it) }
        listOf("Dno", "Cab", "Bad").forEach { assertNull(Chord.parse(it), it) }
    }
}
