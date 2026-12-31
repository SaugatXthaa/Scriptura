package com.createsongs.theory

/** A lyric line with the chords above it; either part may be empty. */
data class SheetLine(val lyric: String, val chords: List<PlacedChord>)

/** [column] is the character the chord sits above. */
data class PlacedChord(val column: Int, val chord: Chord, val index: Int = 0)

/** Pairs each chord line with the lyric under it. Chords are numbered from [firstIndex]. */
fun sheetLines(text: String, firstIndex: Int = 0): List<SheetLine> {
    var index = firstIndex
    val lines = text.split('\n')
    val result = mutableListOf<SheetLine>()
    var i = 0
    while (i < lines.size) {
        val line = lines[i]
        if (isChordLine(line)) {
            val placed = chordTokens(line).map { pair -> PlacedChord(pair.first.start, pair.second, index++) }
            val next = lines.getOrNull(i + 1)
            val paired = next != null && next.isNotBlank() && !isChordLine(next)
            result += SheetLine(if (paired) lines[i + 1] else "", placed)
            i += if (paired) 2 else 1
        } else {
            result += SheetLine(line, emptyList())
            i++
        }
    }
    return result
}

/**
 * Wraps at word boundaries, keeping each chord above the same character.
 * Chords that trail past the end of the lyric continue onto further lines.
 */
fun wrap(line: SheetLine, width: Int): List<SheetLine> {
    val length = maxOf(line.lyric.length, line.chords.maxOfOrNull { it.column + it.chord.symbol.length } ?: 0)
    if (length <= width) return listOf(line)
    val text = line.lyric.padEnd(length)
    val result = mutableListOf<SheetLine>()
    var start = 0
    while (start < length) {
        var end = minOf(start + width, length)
        if (end < length) {
            val space = text.lastIndexOf(' ', end - 1)
            if (space > start) end = space + 1
        }
        val chords = line.chords
            .filter { it.column >= start && it.column < end }
            .map { it.copy(column = it.column - start) }
        result += SheetLine(text.substring(start, end).trimEnd(), chords)
        start = end
    }
    return result
}

/**
 * Like [wrap], but by measured width, so it is right for any script and font.
 * [widthOf] gives the drawn width of a piece of the lyric.
 */
fun wrapMeasured(line: SheetLine, maxWidth: Float, widthOf: (String) -> Float): List<SheetLine> {
    val length = maxOf(line.lyric.length, line.chords.maxOfOrNull { it.column + 1 } ?: 0)
    val text = line.lyric.padEnd(length)
    if (widthOf(text) <= maxWidth) return listOf(line)
    val result = mutableListOf<SheetLine>()
    var start = 0
    while (start < text.length) {
        var end = start
        var next = start
        while (next < text.length) {
            next++
            while (next < text.length && clusterStart(text, next) != next) next++
            if (end > start && widthOf(text.substring(start, next)) > maxWidth) break
            end = next
        }
        if (end < text.length) {
            val space = text.lastIndexOf(' ', end - 1)
            if (space > start) end = space + 1
        }
        val chords = line.chords
            .filter { it.column >= start && (it.column < end || end >= text.length) }
            .map { it.copy(column = it.column - start) }
        result += SheetLine(text.substring(start, end).trimEnd(), chords)
        start = end
    }
    return result
}
