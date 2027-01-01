package com.createsongs

import com.createsongs.data.Block
import com.createsongs.smart.OcrWord
import com.createsongs.smart.ocrText
import com.createsongs.smart.parseSong
import com.createsongs.smart.pdfText
import com.createsongs.smart.PdfGlyph
import com.createsongs.smart.repairOcr
import com.createsongs.theory.Chord
import com.createsongs.theory.isChordLine
import com.createsongs.theory.tokens
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * Conversions of hand-written sheets (English and Nepali), printed PDFs and
 * pasted text: chords over the right syllables, headings kept as written.
 * The words here are made up; the layouts are real ones.
 */
class ConversionTest {
    /** Words of one OCR row, each at its absolute left x, at the same height. */
    private fun row(y: Int, words: List<Pair<Int, String>>, h: Int = 30, page: Int = 0) =
        words.map { (x, t) -> OcrWord(page, x.toFloat(), y + h / 2f, t.length * (h * 0.52f), h.toFloat(), t) }

    private fun sheet(rows: List<List<OcrWord>>) = rows.flatten()

    private fun labels(text: String): List<String> =
        parseSong(text).blocks.filterIsInstance<Block.Section>().map { it.label }

    private fun section(text: String, label: String): String =
        parseSong(text).blocks.filterIsInstance<Block.Section>().firstOrNull { it.label == label }?.text ?: ""

    /** The lyric word under each chord of a chord-over-lyric pair. */
    private fun overLyric(chordLine: String, lyric: String): List<Pair<String, String>> {
        val words = Regex("\\S+").findAll(lyric).map { it.range.first to it.value }.toList()
        return tokens(chordLine).filter { Chord.parse(it.text) != null }.map { t ->
            val onSpace = t.start < lyric.length && lyric[t.start] == ' '
            val under = when {
                words.isEmpty() -> ""
                onSpace -> words.firstOrNull { it.first > t.start }?.second ?: words.last().second
                else -> words.lastOrNull { it.first <= t.start }?.second ?: words.first().second
            }
            t.text to under
        }
    }

    private fun pairs(text: String): List<List<Pair<String, String>>> {
        val lines = text.split('\n')
        val out = mutableListOf<List<Pair<String, String>>>()
        var i = 0
        while (i < lines.size) {
            if (isChordLine(lines[i]) && i + 1 < lines.size && !isChordLine(lines[i + 1]) && lines[i + 1].isNotBlank()) {
                out += overLyric(lines[i], lines[i + 1]); i += 2
            } else i++
        }
        return out
    }

    @Test
    fun englishSheetKeepsHeadingsRepeatsAndColumns() {
        // A hand-written sheet: chords above the words, headings underlined, x2 repeats.
        val words = listOf(
            row(60, listOf(300 to "Tumsa", 425 to "Kahi", 505 to "Nahi")),
            row(140, listOf(155 to "E", 345 to "F#m", 475 to "A", 575 to "B", 645 to "E")),
            row(185, listOf(95 to "(", 130 to "Tumsa", 255 to "Kahi", 345 to "Nahi,", 470 to "Tumsa", 580 to "Koi", 645 to "Nahi")),
            row(245, listOf(130 to "E", 395 to "F#m", 510 to "A", 610 to "B", 670 to "E")),
            row(290, listOf(130 to "Ab", 215 to "Hai", 285 to "Pura", 390 to "Yakeen", 505 to "Tumsa", 600 to "koi", 660 to "nahi", 745 to ")", 775 to "x2")),
            row(385, listOf(270 to "Chorus", 385 to "1")),
            row(450, listOf(205 to "C#m", 300 to "6#m", 490 to "A", 620 to "E")),
            row(495, listOf(165 to "Yeshu", 290 to "Masih", 430 to "Ho", 495 to "Mahima", 615 to "Teri")),
            row(545, listOf(215 to "C#m", 325 to "G#m", 528 to "A", 660 to "B", 700 to "E")),
            row(590, listOf(175 to "Gaye", 275 to "Aasama", 445 to "Gaye", 525 to "Ye", 570 to "Zameen")),
            row(695, listOf(300 to "Bridge")),
            row(790, listOf(180 to "C#m", 600 to "A", 790 to "F#", 830 to "#")),
            row(835, listOf(105 to "(", 150 to "Andheron", 310 to "Mein", 405 to "Tu", 480 to "Rasta", 585 to "Roshni", 705 to "Hai")),
            row(880, listOf(155 to "B", 580 to "E", 670 to "G#")),
            row(925, listOf(140 to "Tu", 205 to "Hi", 285 to "Manzil", 460 to "Tu", 545 to "Rasta", 655 to "Bhi", 725 to "Hai")),
            row(970, listOf(150 to "C#m", 530 to "A", 745 to "F#", 785 to "#")),
            row(1015, listOf(140 to "Tu", 205 to "Hai", 285 to "Jahan", 445 to "Na", 510 to "kuch", 600 to "kami", 680 to "Hai")),
            row(1060, listOf(165 to "B", 460 to "E", 540 to "G#")),
            row(1105, listOf(140 to "Tera", 225 to "Hi", 275 to "Naam", 385 to "Zindagi", 520 to "Hai", 600 to ")", 625 to "x2")),
            row(1225, listOf(300 to "Chorus", 415 to "2")),
            row(1280, listOf(290 to "C#m", 430 to "G#m")),
            row(1325, listOf(270 to "(", 300 to "Hallelujah")),
            row(1385, listOf(310 to "A", 425 to "B")),
            row(1430, listOf(280 to "Hallelujah", 470 to ")", 495 to "x4")),
        )
        val text = ocrText(sheet(words))
        assertEquals(listOf("Verse", "Chorus 1", "Bridge", "Chorus 2"), labels(text))
        val verse = section(text, "Verse")
        val firstPair = pairs(verse).first()
        assertEquals("Tumsa", firstPair.first { it.first == "E" }.second)
        assertEquals("Nahi,", firstPair.toMap()["F#m"])
        assertEquals("Koi", firstPair.toMap()["B"])
        assertEquals("Nahi", firstPair.last { it.first == "E" }.second)
        assertTrue("x2" in verse)
        assertTrue("x4" in section(text, "Chorus 2"))
        assertTrue("F# #" !in section(text, "Bridge")) // the stray sharp is gone
        val bridge = pairs(section(text, "Bridge"))
        assertEquals("Andheron", bridge[0].toMap()["C#m"])
        assertEquals("Roshni", bridge[0].toMap()["A"])
        assertEquals("Hai", bridge[0].toMap()["F#"])
        assertEquals("Rasta", bridge[1].first { it.first == "E" }.second)
        assertEquals("Bhi", bridge[1].toMap()["G#"])
    }

    @Test
    fun nepaliSheetSplitsTheGluedChordIntoTheRowAbove() {
        // The Devanagari model glued the chord letter into the first word: "Gतिमी".
        val words = listOf(
            row(140, listOf(150 to "G", 360 to "C", 555 to "D")),
            row(185, listOf(95 to "(", 125 to "Gतिमी", 235 to "भए", 320 to "पुग्छ,", 445 to "मेरो", 535 to "जीवनमा")),
            row(245, listOf(120 to "G", 330 to "C", 555 to "D")),
            row(290, listOf(120 to "तिमी", 235 to "भए", 320 to "पुग्छ,", 445 to "मुटुको", 555 to "गहिराइमा", 700 to ")", 730 to "x2")),
            row(390, listOf(270 to "Chorus", 385 to "1")),
            row(455, listOf(175 to "C", 500 to "D", 620 to "G")),
            row(500, listOf(160 to "येशू", 300 to "मसीह", 430 to "हो", 480 to "महिमा", 620 to "तिम्रो")),
        )
        val text = ocrText(sheet(words))
        assertEquals(listOf("Verse", "Chorus 1"), labels(text))
        val verse = section(text, "Verse")
        assertFalse("Gतिमी" in verse, "the chord letter must come out of the word")
        val first = pairs(verse).first().toMap()
        assertEquals("तिमी", first["G"])
        assertEquals("पुग्छ,", first["C"])
        assertEquals("जीवनमा", first["D"])
        assertTrue("x2" in verse)
        val chorus = pairs(section(text, "Chorus 1")).first().toMap()
        assertEquals("येशू", chorus["C"])
        assertEquals("महिमा", chorus["D"])
        assertEquals("तिम्रो", chorus["G"])
    }

    @Test
    fun junkOnAChordRowIsDroppedWithoutLosingTheRow() {
        // The Devanagari model read one chord letter as a Devanagari glyph.
        val words = listOf(
            row(140, listOf(130 to "G", 190 to "ज", 350 to "C", 460 to "D")),
            row(185, listOf(120 to "तिमी", 235 to "भए", 320 to "पुग्छ", 440 to "मेरो")),
        )
        val text = ocrText(sheet(words))
        val first = pairs(parseSong(text).blocks.filterIsInstance<Block.Section>().first().text).first().toMap()
        assertEquals("तिमी", first["G"])
        assertEquals("पुग्छ", first["C"])
        assertEquals("मेरो", first["D"])
        assertTrue(first.keys.none { it == "ज" })
    }

    @Test
    fun aLyricThatStartsWithAChordLetterStaysALyric() {
        val text = "Verse\nC            G\nA boy walks home\nA day with you"
        assertTrue("A boy walks home" in parseSong(text).blocks.filterIsInstance<Block.Section>().first().text)
    }

    @Test
    fun headingsKeepTheWrittenCountEvenWhenUnderlined() {
        assertEquals(listOf("Chorus 1", "Bridge"), labels("Chorus 1 -\n[C]sing\nthe song\n\nBridge _\n[G]shout\naloud"))
        assertEquals(listOf("कोरस 1"), labels("कोरस 1\n[C]हो [G]महिमा\nतेरो नाम"))
    }

    @Test
    fun pastedNepaliSpellingsAreStandardised() {
        val parsed = parseSong("[Verse]\n[G]तिमीको माया [C]ले भरिएको [D]छ मुटु\nजिवीत भर भरी नदिमा जसरी पानी बग्छ")
        val text = parsed.blocks.filterIsInstance<Block.Section>().first().text
        assertTrue("जीवित" in text, "जिवीत should read जीवित")
        assertTrue("नदीमा" in text, "नदिमा should read नदीमा")
    }

    @Test
    fun printedNepaliPdfKeepsClustersAndAlignsChords() {
        // Ten pixels per character; "ति" is stored the way some PDFs draw it.
        fun at(x: Float, y: Float, c: String) = PdfGlyph(0, x, y, 10f, 22f, c)
        val glyphs = buildList {
            add(at(40f, 100f, "G")); add(at(160f, 100f, "C"))
            listOf("त", "ि", "म", "ी").forEachIndexed { i, c -> add(at(40f + i * 10, 130f, c)) }
            listOf("भ", "ए").forEachIndexed { i, c -> add(at(110f + i * 10, 130f, c)) }
            listOf("प", "ु", "ग", "्", "छ").forEachIndexed { i, c -> add(at(160f + i * 10, 130f, c)) }
        }
        val text = pdfText(glyphs)
        assertTrue("तिमी" in text && "ित" !in text, "the visual-order vowel sign must be fixed")
        val first = pairs(parseSong(text).blocks.filterIsInstance<Block.Section>().first().text).first().toMap()
        assertEquals("तिमी", first["G"])
        assertEquals("पुग्छ", first["C"])
    }

    @Test
    fun printedPdfChordRowWithAStrayMarkStillAligns() {
        fun word(x: Float, y: Float, s: String) = PdfGlyph(0, x, y, 10f, 22f, s)
        val glyphs = buildList {
            listOf("C#m", "A", "F#", "#").forEachIndexed { i, s -> add(word(listOf(60f, 230f, 365f, 420f)[i], 80f, s)) }
            add(word(60f, 110f, "Andheron")); add(word(230f, 110f, "Tu")); add(word(365f, 110f, "Hai"))
        }
        val text = pdfText(glyphs)
        val first = pairs(text).first().toMap()
        assertEquals("Andheron", first["C#m"])
        assertEquals("Tu", first["A"])
        assertEquals("Hai", first["F#"])
    }

    @Test
    fun recognitionRepairsKeepTheirColumns() {
        assertEquals("G#m", repairOcr("6#m"))
        assertEquals("Gm", repairOcr("9m"))
        assertEquals("Bm", repairOcr("Bm1"))
        assertEquals("C#m   A    F#", repairOcr("C#m   A    F#   #"))
        assertEquals("E  F#m  A  B  E", repairOcr("E  Fhm  A  B  E"))
        assertEquals("( G  D ) x2", repairOcr("( G  D ) x2"))
    }
}
