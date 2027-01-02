package com.createsongs.smart

import com.createsongs.data.Block
import com.createsongs.data.Harmonic
import com.createsongs.data.Link
import com.createsongs.data.SlideIn
import com.createsongs.data.TabColumn
import com.createsongs.data.TabNote
import kotlin.math.ceil

/** A tab found in [first] until [end] (exclusive) of the lines. */
class FoundTab(val first: Int, val end: Int, val tab: Block.Tab)

private val TAB_LINE = Regex("^\\s*(?:[A-Ga-g][#b]?)?\\s*[|:\\[]?[-–—0-9hpbrsxXtv/\\\\~^().*<>=+|: \\]]+$")
private val LABEL = Regex("^\\s*([A-Ga-g][#b]?)?\\s*[|:\\[]?")
private val NOTE = Regex("([hps/\\\\^]*)(<\\d{1,2}>|\\d{1,2}|[xX])((?:b\\d{0,2}|r\\d{0,2}|[~v.*=^])*)")
private val PALM = Regex("\\bP\\.?M\\b\\.?[-.]*\\|?", RegexOption.IGNORE_CASE)

private val TRAILING = Regex("(?<=\\|)\\s+[A-Za-z*][^|]*$")

/** Drops notes written after the last bar and blanks the bend strokes. Positions do not move. */
private fun tidy(line: String) = line.replace(TRAILING, "").replace('\'', '-').replace('`', '-')

fun isTabLine(raw: String): Boolean {
    val line = tidy(raw).replace('%', '-')
    return line.count { it == '-' || it == '–' || it == '—' } >= 4 && TAB_LINE.matches(line)
}

/** A "%" bar repeats the bar before it, on every string. */
private fun expandRepeats(lines: List<String>): List<String> {
    val rows = lines.map { tidy(it).split('|').toMutableList() }
    for (i in 1 until rows.maxOf { it.size }) {
        if (rows.none { it.getOrNull(i)?.contains('%') == true }) continue
        for (row in rows) {
            // Part 0 is the string name when the line starts with "e|".
            if (i < row.size && !(i == 1 && row[0].length <= 2)) row[i] = row[i - 1]
        }
    }
    return rows.map { it.joinToString("|").replace('%', '-') }
}

fun findTabs(lines: List<String>): List<FoundTab> {
    val systems = mutableListOf<FoundTab>()
    // v1.79.0 crash fix: a palm-mute row written between two systems used to be
    // claimed twice — as the "below" row of the first system and as the
    // "above" row of the next — so the two ranges overlapped and the caller
    // walked from the first tab's end into the second tab's start
    // (`fromIndex(402) > toIndex(401)`, which killed the app while a pasted
    // tab was being read). A row is now used at most once.
    var consumed = 0
    var i = 0
    while (i < lines.size) {
        if (!isTabLine(lines[i])) {
            i++
            continue
        }
        var end = i
        while (end < lines.size && isTabLine(lines[end])) end++
        val count = end - i
        val size = when {
            count % 6 == 0 -> 6
            count % 4 == 0 -> 4
            count in 4..7 -> count
            else -> 0
        }
        if (size > 0) {
            for (start in i until end step size) {
                val above = lines.getOrNull(start - 1)?.takeIf {
                    start - 1 >= consumed && PALM.containsMatchIn(it) && !isTabLine(it)
                }
                // Palm muting may be marked above or below the strings.
                val below = lines.getOrNull(start + size)?.takeIf {
                    above == null && start + size >= consumed && PALM.containsMatchIn(it) && !isTabLine(it)
                }
                val first = (if (above != null) start - 1 else start).coerceAtLeast(consumed)
                val last = maxOf(start + size + if (below != null) 1 else 0, first)
                systems += FoundTab(
                    first,
                    last,
                    readSystem(expandRepeats(lines.subList(start, start + size)), above ?: below),
                )
                consumed = last
            }
        }
        i = end
    }

    // Lines of one piece, separated only by gaps, join into one tab.
    val joined = mutableListOf<FoundTab>()
    for (next in systems) {
        val last = joined.lastOrNull()
        if (last != null && last.tab.midi == next.tab.midi && lines.subList(last.end, maxOf(last.end, next.first)).all { it.isBlank() }) {
            val columns = last.tab.columns.toMutableList()
            if (columns.isNotEmpty()) columns[columns.lastIndex] = columns.last().copy(bar = true)
            joined[joined.lastIndex] = FoundTab(last.first, next.end, last.tab.copy(columns = columns + next.tab.columns))
        } else {
            joined += next
        }
    }
    return joined
}

private class Hit(val position: Int, val string: Int, val prefix: String, val fret: String, val suffix: String)

private fun tuning(labels: List<String>, count: Int): List<Int> {
    val named = labels.map { it.uppercase() }
    val standard = when {
        count == 4 && named == listOf("E", "A", "D", "G") -> listOf(28, 33, 38, 43) // bass
        count == 4 -> listOf(67, 60, 64, 69) // ukulele
        count == 7 -> listOf(35, 40, 45, 50, 55, 59, 64)
        count == 5 -> listOf(23, 28, 33, 38, 43)
        else -> listOf(40, 45, 50, 55, 59, 64).take(count)
    }
    val semis = mapOf("C" to 0, "D" to 2, "E" to 4, "F" to 5, "G" to 7, "A" to 9, "B" to 11)
    return standard.mapIndexed { i, usual ->
        val name = labels.getOrElse(i) { "" }
        val base = semis[name.take(1).uppercase()] ?: return@mapIndexed usual
        val pitch = base + when (name.drop(1)) { "#" -> 1; "b" -> -1; else -> 0 }
        usual + (pitch - usual % 12 + 18).mod(12) - 6
    }
}

private fun readSystem(lines: List<String>, palmLine: String?): Block.Tab {
    var labels = lines.map { LABEL.find(it)?.groupValues?.get(1).orEmpty() }
    var starts = lines.map { LABEL.find(it)?.value?.length ?: 0 }
    var bodies = lines.mapIndexed { i, line -> line.substring(starts[i]).replace('–', '-').replace('—', '-') }
    // Usually the highest string is written first; "E ... e" means the other way round.
    if (!(labels.first() == "E" && labels.last() == "e")) {
        labels = labels.reversed()
        bodies = bodies.reversed()
        starts = starts.reversed()
    }

    // Bar lines sit at the same place on most strings; take them out of the positions.
    val width = bodies.maxOf { it.length }
    val bars = (0 until width).filter { x -> bodies.count { it.getOrNull(x) == '|' } * 2 > bodies.size }
    val clean = bodies.map { body -> body.filterIndexed { x, _ -> x !in bars } }
    fun shifted(x: Int) = x - bars.count { it < x }
    val barsAt = bars.map(::shifted)

    val hits = clean.flatMapIndexed { string, body ->
        NOTE.findAll(body).flatMap { m ->
            val (prefix, fret, suffix) = m.destructured
            val at = m.range.first + prefix.length
            val number = fret.trim('<', '>').toIntOrNull()
            // "57" without a dash is two notes.
            if (number != null && number > 24) {
                listOf(
                    Hit(at, string, prefix, fret.take(1), ""),
                    Hit(at + 1, string, "", fret.drop(1), suffix),
                ).asSequence()
            } else {
                sequenceOf(Hit(at, string, prefix, fret, suffix))
            }
        }.toList()
    }.sortedBy { it.position }

    // Group notes that are played together, then space the groups by the smallest step.
    val groups = mutableListOf<MutableList<Hit>>()
    for (hit in hits) {
        val group = groups.lastOrNull()
        if (group != null && hit.position - group.first().position <= 1 && group.none { it.string == hit.string }) group += hit
        else groups += mutableListOf(hit)
    }
    val places = groups.map { it.first().position }
    val unit = (places.zipWithNext { a, b -> b - a }.minOrNull() ?: 3).coerceIn(2, 5)
    var column = if (places.isEmpty()) 0 else places.first() / unit
    val columnOf = places.mapIndexed { i, place ->
        if (i > 0) column += maxOf(1, ceil((place - places[i - 1]) / unit.toFloat() - 0.5f).toInt())
        column
    }

    val muted = palmLine?.let { line -> PALM.findAll(line).map { it.range }.toList() }.orEmpty()
    val strings = lines.size
    val cells = MutableList((columnOf.lastOrNull() ?: 0) + 1) { MutableList<TabNote?>(strings) { null } }
    val previous = arrayOfNulls<Pair<Int, Int>>(strings) // column, fret
    groups.forEachIndexed { g, group ->
        val at = columnOf[g]
        for (hit in group) {
            val dead = hit.fret.equals("x", ignoreCase = true)
            val fret = if (dead) 0 else hit.fret.trim('<', '>').toInt()
            val last = previous[hit.string]
            val near = last != null && at - last.first <= 4
            val slide = hit.prefix.any { it == '/' || it == '\\' || it == 's' }
            val bendTo = Regex("b(\\d{1,2})").find(hit.suffix)?.groupValues?.get(1)?.toIntOrNull()
            val bend = when {
                'b' !in hit.suffix && '^' !in hit.suffix -> 0f
                bendTo == null || bendTo <= fret -> 1f
                bendTo - fret == 1 -> 0.5f
                bendTo - fret == 2 -> 1f
                else -> 1.5f
            }
            val rawPosition = hit.position + bars.count { it <= hit.position } + starts[hit.string]
            cells[at][hit.string] = TabNote(
                fret = fret,
                link = when {
                    'h' in hit.prefix -> Link.Hammer
                    'p' in hit.prefix -> Link.Pull
                    slide && near -> Link.Slide
                    else -> Link.None
                },
                slideIn = when {
                    !slide || near -> SlideIn.None
                    '\\' in hit.prefix -> SlideIn.Down
                    else -> SlideIn.Up
                },
                bend = bend,
                release = 'r' in hit.suffix,
                vibrato = '~' in hit.suffix || 'v' in hit.suffix,
                palmMute = '.' in hit.suffix || muted.any { rawPosition in it },
                harmonic = when {
                    hit.fret.startsWith("<") -> Harmonic.Natural
                    '*' in hit.suffix -> Harmonic.Artificial
                    else -> Harmonic.None
                },
                dead = dead,
                hold = hit.suffix.count { it == '=' },
            )
            previous[hit.string] = at to fret
        }
    }

    val marked = barsAt.mapNotNull { bar -> places.indices.lastOrNull { places[it] < bar }?.let { columnOf[it] } }.toSet()
    val midi = tuning(labels, strings)
    val names = listOf("C", "C#", "D", "Eb", "E", "F", "F#", "G", "Ab", "A", "Bb", "B")
    return Block.Tab(
        strings = midi.map { names[it % 12] },
        midi = midi,
        columns = cells.mapIndexed { i, notes -> TabColumn(notes, bar = i in marked) },
    )
}
