package com.createsongs.smart

import com.createsongs.theory.chordLineNoiseStripped
import com.createsongs.theory.clusterStart
import com.createsongs.theory.fixVisualMatra
import com.createsongs.theory.isChordLine
import com.createsongs.theory.isMark
import com.createsongs.theory.tokens
import kotlin.math.roundToInt

/** One character on a PDF page; [y] grows downwards. */
data class PdfGlyph(val page: Int, val x: Float, val y: Float, val width: Float, val height: Float, val text: String)

/** A rebuilt line: its text and where each character starts and ends on the page. */
private class Row(val y: Float, val text: String, val left: List<Float>, val right: List<Float>)

private fun median(values: List<Float>): Float = values.sorted().getOrElse(values.size / 2) { 0f }

/** Splits a two-column page at a clear vertical gap near the middle. */
private fun columns(glyphs: List<PdfGlyph>, cell: Float): List<List<PdfGlyph>> {
    if (glyphs.size < 80) return listOf(glyphs)
    val from = glyphs.minOf { it.x }
    val to = glyphs.maxOf { it.x + it.width }
    var x = from + (to - from) * .35f
    while (x < from + (to - from) * .65f) {
        val crossing = glyphs.count { it.x < x + cell * 2 && it.x + it.width > x }
        val left = glyphs.count { it.x + it.width <= x }
        val right = glyphs.count { it.x >= x + cell * 2 }
        if (crossing == 0 && left > glyphs.size / 3 && right > glyphs.size / 3) {
            return listOf(glyphs.filter { it.x + it.width / 2 < x }, glyphs.filter { it.x + it.width / 2 >= x })
        }
        x += cell
    }
    return listOf(glyphs)
}

private fun rows(glyphs: List<PdfGlyph>, cell: Float): List<Row> {
    val groups = mutableListOf<MutableList<PdfGlyph>>()
    for (glyph in glyphs.sortedBy { it.y }) {
        val group = groups.lastOrNull()
        if (group != null && glyph.y - group.first().y <= glyph.height * .5f) group += glyph
        else groups += mutableListOf(glyph)
    }
    val margin = glyphs.minOf { it.x }
    return groups.map { group ->
        val text = StringBuilder()
        val left = mutableListOf<Float>()
        val right = mutableListOf<Float>()
        var end = margin
        for (glyph in group.sortedBy { it.x }) {
            val gap = glyph.x - end
            // Never split a Nepali syllable with a space.
            if (gap > cell * .3f && !isMark(glyph.text.first())) {
                val count = maxOf(1, (gap / cell).roundToInt())
                repeat(count) { i ->
                    text.append(' ')
                    left += end + gap * i / count
                    right += end + gap * (i + 1) / count
                }
            }
            glyph.text.forEachIndexed { i, c ->
                text.append(c)
                left += glyph.x + glyph.width * i / glyph.text.length
                right += glyph.x + glyph.width * (i + 1) / glyph.text.length
            }
            end = glyph.x + glyph.width
        }
        Row(group.first().y, asTab(text.toString()), left, right)
    }
}

private val TAB_START = Regex("^\\s*[A-Ga-g][#b]?\\s*[|]")

/** In a tab line, wide gaps are dashes that were not picked up as characters. */
private fun asTab(text: String): String {
    val start = TAB_START.find(text)?.value ?: return text
    // Chord charts such as "D | G | A" have no dashes and are left alone.
    if (text.count { it == '-' } < 3) return text
    return start + text.substring(start.length).replace(' ', '-')
}

/** Puts each chord over the lyric character that is beneath it on the page, whatever the font. */
private fun align(chords: Row, lyric: Row, cell: Float): String {
    val out = StringBuilder()
    for (token in tokens(chords.text)) {
        val x = chords.left[token.start]
        var column = lyric.right.indexOfFirst { it > x + cell * .25f }
        if (column > 0) column = clusterStart(lyric.text, column)
        if (column < 0) column = lyric.text.length + maxOf(0, ((x - (lyric.right.lastOrNull() ?: x)) / cell).roundToInt())
        if (out.isNotEmpty()) column = maxOf(column, out.length + 1)
        while (out.length < column) out.append(' ')
        out.append(token.text)
    }
    return out.toString()
}

/** Rebuilds plain text from a PDF, keeping chords above their syllables. */
fun pdfText(glyphs: List<PdfGlyph>): String {
    val output = StringBuilder()
    for ((_, page) in glyphs.filter { it.text.isNotBlank() }.groupBy { it.page }.entries.sortedBy { it.key }) {
        val cell = median(page.map { it.width / it.text.length }).coerceAtLeast(1f)
        for (part in columns(page, cell)) {
            val rows = rows(part, cell)
            val pitch = median(rows.zipWithNext { a, b -> b.y - a.y })
            var i = 0
            var lastY: Float? = null
            while (i < rows.size) {
                val row = rows[i]
                if (lastY != null && row.y - lastY > pitch * 1.6f) output.append('\n')
                val next = rows.getOrNull(i + 1)
                // Stray marks beside the chords are blanked before the row is judged.
                val chords = chordLineNoiseStripped(row.text) ?: row.text
                if (isChordLine(chords) && next != null && !isChordLine(next.text) && !isTabLine(next.text) &&
                    next.y - row.y <= pitch * 1.6f
                ) {
                    output.append(align(Row(row.y, chords, row.left, row.right), next, cell)).append('\n').append(next.text).append('\n')
                    lastY = next.y
                    i += 2
                } else {
                    output.append(row.text).append('\n')
                    lastY = row.y
                    i++
                }
            }
            output.append('\n')
        }
    }
    return fixVisualMatra(output.toString().trim('\n'))
}
