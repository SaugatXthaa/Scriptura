package com.createsongs.smart

import com.createsongs.theory.Chord
import com.createsongs.theory.clusterStart
import com.createsongs.theory.fixVisualMatra
import com.createsongs.theory.isDevanagari
import com.createsongs.theory.isMark

/*
 * Text of a photographed song. A photo has no reliable character grid, so the
 * words the recogniser already grouped are kept whole: rows are found by
 * vertical overlap (a Devanagari word's box sits on the headline and the next
 * one on the baseline, which used to cut one printed line into two), a word is
 * never split or re-spaced, and a chord written above a line lands over the
 * syllable it is written above.
 */

/** One printed line: its words and the band of the picture they occupy. */
private class PhotoRow(var top: Float, var bottom: Float) {
    val words = mutableListOf<OcrWord>()
    val middle: Float get() = (top + bottom) / 2
    val height: Float get() = bottom - top
}

private fun median(values: List<Float>): Float = values.sorted().getOrElse(values.size / 2) { 0f }

/** Groups words into lines by how much of their height overlaps. */
private fun rows(words: List<OcrWord>): List<PhotoRow> {
    val out = mutableListOf<PhotoRow>()
    for (word in words.sortedBy { it.y }) {
        val top = word.y - word.height / 2
        val bottom = word.y + word.height / 2
        var best = -1
        var bestShare = 0f
        for (i in out.indices.reversed()) {
            if (i < out.size - 5) break
            val row = out[i]
            val overlap = minOf(bottom, row.bottom) - maxOf(top, row.top)
            if (overlap <= 0) continue
            val share = overlap / minOf(word.height, row.height).coerceAtLeast(1f)
            if (share > bestShare) {
                bestShare = share
                best = i
            }
        }
        if (best >= 0 && bestShare >= .45f) {
            val row = out[best]
            row.words += word
            row.top = minOf(row.top, top)
            row.bottom = maxOf(row.bottom, bottom)
        } else {
            out += PhotoRow(top, bottom).also { it.words += word }
        }
    }
    return out
}

/**
 * The chords of a row with their readings repaired, or null when the row is not
 * a chord row. A stray pen mark or a single Nepali letter read beside the chords
 * is ignored, exactly as [repairOcr] does for a PDF.
 */
private fun chordsOf(row: PhotoRow): List<Pair<OcrWord, String>>? {
    val words = row.words.filter { it.text.isNotBlank() }
    if (words.isEmpty()) return null
    val out = mutableListOf<Pair<OcrWord, String>>()
    for (word in words) {
        val text = word.text.trim()
        if (text.none { it.isLetterOrDigit() }) continue
        val chord = repairChord(text)
        if (chord != null) {
            out += word to chord
        } else if (!acceptableJunk(text)) {
            return null
        }
    }
    return if (out.isEmpty()) null else out
}

/**
 * A page number, a dashed rule or a bullet that recognition read on the same
 * line as the words. Digits are kept when they are short ("50 ways"), so only
 * a dashed or a four-digit reading is treated as stray.
 */
private fun stray(word: OcrWord): Boolean {
    val text = word.text.trim()
    if (text.any { it.isLetter() }) return false
    return text.any { it == '-' || it == '\u2013' || it == '\u2014' || it == '.' } || text.count { it.isDigit() } >= 4
}

/** A line of lyric text with the column each word starts at. */
private class Lyric(val text: String, val starts: List<Int>, val spans: List<FloatArray>)

private fun lyric(words: List<OcrWord>): Lyric {
    val text = StringBuilder()
    val starts = mutableListOf<Int>()
    val spans = mutableListOf<FloatArray>()
    for ((i, word) in words.filterNot(::stray).withIndex()) {
        if (i > 0) text.append(' ')
        starts += text.length
        spans += floatArrayOf(word.x, word.x + word.width)
        text.append(word.text.trim())
    }
    return Lyric(text.toString(), starts, spans)
}

/**
 * The chord row rewritten over the line beneath it: each chord is placed at the
 * start of the word it is written above, so it stays with that word when the
 * song is transposed or wrapped.
 */
private fun place(chords: List<Pair<OcrWord, String>>, line: Lyric): String {
    val out = StringBuilder()
    for ((word, chord) in chords) {
        val centre = word.x + word.width / 2
        var column = -1
        for (i in line.spans.indices) {
            if (centre <= line.spans[i][1]) {
                column = line.starts[i]
                break
            }
        }
        if (column < 0) column = line.text.length
        column = clusterStart(line.text, column)
        if (out.isNotEmpty()) column = maxOf(column, out.length + 1)
        while (out.length < column) out.append(' ')
        out.append(chord)
    }
    return out.toString()
}

private val normalizer = NepaliNormalizer()

/**
 * Recognition sometimes puts a space inside a Devanagari word: before a vowel
 * sign ("गा उँछु") or after a virama ("हल् लेलुयाह"). Such a space is never
 * valid, so it is closed. Everything else is left as read.
 */
private fun closeDevanagari(text: String): String {
    if (!text.any(::isDevanagari)) return text
    val out = StringBuilder()
    var i = 0
    while (i < text.length) {
        val c = text[i]
        if (c == ' ' && i + 1 < text.length && out.isNotEmpty()) {
            val before = out.last()
            val after = text[i + 1]
            if (isMark(after) || before == '\u094D') {
                i++
                continue
            }
        }
        out.append(c)
        i++
    }
    return out.toString()
}

private fun nepali(text: String): String {
    val closed = closeDevanagari(text)
    return if (closed.any(::isDevanagari)) normalizer.line(closed) else closed
}

/** Plain text from the words of one or more photographs. */
fun photoText(words: List<OcrWord>): String {
    val out = StringBuilder()
    val pages = words.filter { it.text.isNotBlank() }.groupBy { it.page }.entries.sortedBy { it.key }
    for ((_, page) in pages) {
        val lines = rows(page)
        if (lines.isEmpty()) continue
        val heights = lines.map { it.height }.sorted()
        val gaps = lines.zipWithNext { a, b -> b.middle - a.middle }.filter { it > 0 }.sorted()
        val pitch = gaps.getOrElse(gaps.size / 2) { median(heights) * 1.8f }.coerceAtLeast(median(heights))
        var last: PhotoRow? = null
        var i = 0
        while (i < lines.size) {
            val row = lines[i]
            val next = lines.getOrNull(i + 1)
            val chords = chordsOf(row)
            val words = row.words.sortedBy { it.x }
            val text = words.filterNot(::stray).joinToString(" ") { it.text.trim() }
            // A mark, a page number or a dashed line on its own is not part of the song.
            if (chords == null && words.all { it.text.none(Char::isLetter) }) {
                i++
                continue
            }
            if (last != null && row.top - last.bottom > pitch * 1.7f) out.append('\n')
            // A heading always opens a section, and it also leaves the line above it
            // alone — which is how the title of a hymn sheet is told apart.
            if (chords == null && header(text) != null && out.isNotEmpty() && !out.endsWith("\n\n")) out.append('\n')
            if (chords != null && next != null && chordsOf(next) == null && next.top - row.bottom <= pitch &&
                next.words.any { it.text.isNotBlank() }
            ) {
                val line = lyric(next.words.sortedBy { it.x })
                out.append(place(chords, line)).append('\n').append(nepali(line.text)).append('\n')
                last = next
                i += 2
                continue
            }
            if (chords != null) {
                out.append(chords.joinToString(" ") { it.second }).append('\n')
                last = row
                i++
                continue
            }
            // A tab row keeps the spacing the picture shows.
            out.append(if (isTabLine(text)) text else nepali(text)).append('\n')
            last = row
            i++
        }
        out.append('\n')
    }
    return fixVisualMatra(out.toString().trim('\n'))
}
