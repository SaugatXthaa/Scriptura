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
internal fun repairChord(token: String): String? {
    // A stroke after the minor letter ("Bm1") is no chord extension; drop it first,
    // because "m1" otherwise reads as a strange but valid chord.
    if (token.length > 2 && token.endsWith("m1") && Chord.parse(token.dropLast(1)) != null) return token.dropLast(1)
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
 * Something recognition read on a row that is otherwise all chords: a stray pen
 * mark ("#", "*"), a chord-shaped scribble ("Fhm" for F#m) or a single letter of
 * Nepali read beside the chords. Only junk of this shape may be dropped.
 */
internal fun acceptableJunk(token: String): Boolean {
    if (token.none { it.isLetterOrDigit() }) return true
    if (token.first() in 'A'..'G' && token.drop(1).all { it.isLetterOrDigit() || it in "#b♯♭" } && token.length <= 5) return true
    if (token.any { it in '\u0900'..'\u097F' } && clusters(token).size == 1 && token.length <= 3) return true
    return false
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
    val words = tokens(line).filter { it.text !in listOf("|", "-", "x2", "x3", "x4", "(", ")", "/", "%") }
    val good = words.count { Chord.parse(it.text) != null }
    val mostly = good * 5 >= words.size * 3
    val fixes = words.map { it to (repairChord(it.text) ?: if (mostly) snapToKey(it.text, seen) else null) }
    val dropped = fixes.filter { it.second == null }.map { it.first }
    val lone = words.size == 1 && words[0].text.length <= 4 && words[0].text.any { it.isLetter() }
    val chordLine = words.isNotEmpty() &&
        (good >= 1 || lone) && (dropped.isEmpty() || (mostly && dropped.all { acceptableJunk(it.text) }))
    if (!chordLine) return@joinToString nepali.line(line.replace(Regex("(?<=^| )l(?= |$|')"), "I"))
    val out = StringBuilder()
    val fixed = fixes.toMap()
    for (token in tokens(line)) {
        if (token in dropped) {
            // Junk on a chord row: blanked out, but the columns of the rest stay put.
            while (out.length < token.end) out.append(' ')
            continue
        }
        val fix = fixed[token] ?: token.text
        while (out.length < token.start) out.append(' ')
        if (out.isNotEmpty() && out.last() != ' ') out.append(' ')
        out.append(fix)
    }
    out.toString().trimEnd()
    }
}

/**
 * Plain text from the words of one or more pictures, chords kept over their
 * syllables. A photographed page keeps the words the recogniser grouped
 * ([photo] = true); a rendered PDF still rebuilds its character grid, which is
 * what keeps tabs and columns in place.
 */
fun ocrText(words: List<OcrWord>, photo: Boolean = false): String =
    repairOcr(if (photo) photoText(words) else pdfText(ocrGlyphs(words)))
