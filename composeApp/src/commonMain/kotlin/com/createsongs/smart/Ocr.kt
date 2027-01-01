package com.createsongs.smart

import com.createsongs.theory.Chord
import com.createsongs.theory.clusters
import com.createsongs.theory.tokens

/**
 * A word read from a picture, in pixels. [y] is the vertical middle and [slope]
 * the tilt of its baseline.
 */
data class OcrWord(
    val page: Int,
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float,
    val text: String,
    val slope: Float = 0f,
)

private fun median(values: List<Float>): Float = values.sorted().getOrElse(values.size / 2) { 0f }

/** Straightens a tilted photo and turns words into evenly spaced characters. */
fun ocrGlyphs(words: List<OcrWord>): List<PdfGlyph> =
    words.filter { it.text.isNotBlank() }.groupBy { it.page }.flatMap { (_, page) ->
        // Short words give unreliable angles.
        val slope = median(page.filter { it.width > it.height * 2 }.map { it.slope })
        val height = median(page.map { it.height })
        page.flatMap { word ->
            // One slot per written unit, so Nepali vowel signs stay with their letter.
            val units = clusters(word.text)
            val step = word.width / units.size
            val y = word.y - slope * word.x
            units.mapIndexed { i, unit -> PdfGlyph(word.page, word.x + step * i, y, step, height, unit) }
        }
    }

private val SLASH = Regex("^([A-G][#b]?(?:m|7|m7)?)[Il1|\\\\]([A-G][#b]?)$")

/** Likely readings of a chord that recognition got wrong. */
private fun repaired(token: String): String? {
    if (Chord.parse(token) != null) return token
    val candidates = listOfNotNull(
        token.replaceFirstChar(Char::uppercaseChar),
        token.replace("rn", "m").replace("nn", "m"),
        token.replaceFirstChar(Char::uppercaseChar).replace("rn", "m"),
        token.replace('H', '#').replace('♯', '#').replace('♭', 'b'),
        token.replace('?', '7'),
        SLASH.matchEntire(token)?.let { "${it.groupValues[1]}/${it.groupValues[2]}" },
    )
    return (candidates + listOfNotNull(misread(token))).firstOrNull { it != token && Chord.parse(it) != null }
}

/**
 * Fixes common recognition mistakes, keeping columns: chords on lines that are
 * mostly chords, and a lone "l" that should be "I".
 */
fun repairOcr(text: String): String {
    val seen = text.split('\n').flatMap { tokens(it) }.map { it.text }.filter { Chord.parse(it) != null }
    val nepali = NepaliNormalizer()
    return text.split('\n').joinToString("\n") { line ->
    if (isTabLine(line)) return@joinToString line
    val words = tokens(line).filter { it.text !in listOf("|", "-", "x2", "x3", "x4", "(", ")") }
    val good = words.count { Chord.parse(it.text) != null }
    val mostly = good * 5 >= words.size * 3
    val fixes = words.map { it to (repaired(it.text) ?: if (mostly) snapToKey(it.text, seen) else null) }
    val chordLine = words.isNotEmpty() && fixes.all { it.second != null } &&
        (good >= 1 || (words.size == 1 && words[0].text.length <= 4 && words[0].text.any { it.isLetter() }))
    if (!chordLine) return@joinToString nepali.line(line.replace(Regex("(?<=^| )l(?= |$|')"), "I"))
    val out = StringBuilder()
    val fixed = fixes.toMap()
    for (token in tokens(line)) {
        val fix = fixed[token] ?: token.text
        while (out.length < token.start) out.append(' ')
        if (out.isNotEmpty() && out.last() != ' ') out.append(' ')
        out.append(fix)
    }
    out.toString()
    }
}

/** Plain text from the words of one or more pictures, chords kept over their syllables. */
fun ocrText(words: List<OcrWord>): String = repairOcr(pdfText(ocrGlyphs(words)))
