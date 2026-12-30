package com.createsongs.tab

import com.createsongs.data.Block
import com.createsongs.data.Harmonic
import com.createsongs.data.Link
import com.createsongs.data.SlideIn
import com.createsongs.data.TabNote
import kotlin.math.PI
import kotlin.math.sin

data class TabColors(
    val string: Long,
    val bar: Long,
    val text: Long,
    /** Numbers still to come, and the lines drawn from them. */
    val note: Long,
    val line: Long,
    val active: Long,
    val past: Long,
    /** The background, used to clear the string behind a number. */
    val stage: Long,
    val showBars: Boolean,
) {
    companion object {
        val Light = TabColors(0xFFD6D8DD, 0xFF9A9EA6, 0xFF6E737C, 0xFF1B1B1F, 0xFF555A63, 0xFFD98300, 0xFF8A8F98, 0xFFFFFFFF, true)
        val Dark = TabColors(0xFF2C2738, 0x00000000, 0xFFB3A6A0, 0xFFFFF4E0, 0xFFD9CFC4, 0xFFF5B942, 0xFFA8888A, 0xFF0E0A16, false)
    }
}

/** Where each column and string goes. [row] is the string spacing; all sizes scale from it. */
data class TabMetrics(val left: Float, val top: Float, val column: Float, val row: Float) {
    fun x(column: Int) = left + this.column * (column + .5f)

    /** String 0 is the lowest and is drawn at the bottom. */
    fun y(string: Int, strings: Int) = top + row * (strings - 1 - string + .5f)
    fun height(strings: Int) = row * strings
}

/** Labels from lowest to highest; a repeated top string is written in lower case ("e"). */
fun stringLabel(tab: Block.Tab, string: Int): String {
    val name = tab.strings[string]
    return if (string == tab.strings.lastIndex && name == tab.strings.first()) name.lowercase() else name
}

fun noteText(note: TabNote): String = when {
    note.dead -> "x"
    note.harmonic == Harmonic.Natural -> "<${note.fret}>"
    else -> "${note.fret}"
}

private fun noteWidth(note: TabNote, row: Float) = row * (.36f * noteText(note).length + .12f)

/** The short technique word shown under the player, such as "BEND". */
fun techniqueTag(tab: Block.Tab, column: Int): String? {
    val notes = tab.columns.getOrNull(column)?.cells?.filterNotNull().orEmpty()
    return when {
        notes.any { it.bend > 0f } -> "BEND"
        notes.any { it.vibrato } -> "VIBRATO"
        notes.any { it.link == Link.Slide || it.slideIn != SlideIn.None } -> "SLIDE"
        notes.any { it.link == Link.Hammer } -> "HAMMER-ON"
        notes.any { it.link == Link.Pull } -> "PULL-OFF"
        notes.any { it.palmMute } -> "PALM MUTE"
        notes.any { it.harmonic != Harmonic.None } -> "HARMONIC"
        notes.any { it.dead } -> "MUTE"
        else -> null
    }
}

/** A tight zigzag, the vibrato sign. */
private fun zigzag(from: Float, to: Float, y: Float, row: Float): List<Float> {
    val step = row * .14f
    val out = mutableListOf(from, y)
    var x = from + step
    var up = true
    while (x < to) {
        out += x
        out += if (up) y - row * .11f else y + row * .11f
        up = !up
        x += step
    }
    out += maxOf(to, x - step)
    out += y
    return out
}

private fun arc(from: Float, to: Float, y: Float, height: Float): List<Float> = buildList {
    for (i in 0..12) {
        val t = i / 12f
        add(from + (to - from) * t)
        add(y - height * sin(t * PI.toFloat()))
    }
}

/**
 * Draws columns [columns] of a tab. [active] is the column being played; earlier
 * ones are faded.
 */
fun tabShapes(
    tab: Block.Tab,
    m: TabMetrics,
    colors: TabColors,
    beatsPerBar: Int,
    columns: IntRange = tab.columns.indices,
    active: Int? = null,
): List<Shape> {
    val out = mutableListOf<Shape>()
    val strings = tab.strings.size
    val start = m.x(columns.first) - m.column / 2
    val end = m.x(columns.last) + m.column / 2
    val thin = m.row * .045f
    val stroke = m.row * .065f
    for (s in 0 until strings) out += segment(start, m.y(s, strings), end, m.y(s, strings), thin, colors.string)

    if (colors.showBars) {
        val bars = barColumns(tab, beatsPerBar)
        val top = m.y(strings - 1, strings)
        val bottom = m.y(0, strings)
        var number = 1 + bars.count { it < columns.first }
        for (c in columns) {
            if (c == columns.first || (c - 1) in bars) {
                out += Shape.Label(m.x(c), bottom + m.row * .9f, "$number", m.row * .5f, colors.text, centered = true)
            }
            if (c in bars) {
                out += segment(m.x(c) + m.column / 2, top, m.x(c) + m.column / 2, bottom, thin, colors.bar)
                number++
            }
        }
    }

    fun colour(column: Int, upcoming: Long): Long = when {
        active == null -> upcoming
        column == active -> colors.active
        column < active -> colors.past
        else -> upcoming
    }

    // Tails, bends, slides and waves first; the numbers go on top.
    for (s in 0 until strings) {
        val y = m.y(s, strings)
        for (c in columns) {
            val note = tab.columns[c].cells.getOrNull(s) ?: continue
            val color = colour(c, colors.line)
            val x = m.x(c)
            val half = noteWidth(note, m.row) / 2
            val gap = m.row * .14f
            val from = x + half + gap

            val previous = (c - 1 downTo columns.first).firstOrNull { tab.columns[it].cells.getOrNull(s) != null }
            val next = (c + 1..columns.last).firstOrNull { tab.columns[it].cells.getOrNull(s) != null }
            val nextNote = next?.let { tab.columns[it].cells[s] }
            val nextLeft = if (next != null && nextNote != null) m.x(next) - noteWidth(nextNote, m.row) / 2 - gap else null

            if (note.link != Link.None) {
                val before = previous?.let { tab.columns[it].cells[s] }
                val left = if (previous != null && before != null) {
                    m.x(previous) + noteWidth(before, m.row) / 2 + gap
                } else {
                    x - m.column
                }
                val right = x - half - gap
                if (note.link == Link.Slide) {
                    // A slanted line: rising for a slide up, falling for a slide down.
                    val lift = m.row * if (before == null || before.fret <= note.fret) .26f else -.26f
                    out += segment(left, y + lift, right, y - lift, stroke, color)
                } else {
                    // An arc above both numbers. After a bend there is no room for it,
                    // so only the letter is written.
                    val letter = if (note.link == Link.Hammer) "H" else "P"
                    var middle = x - half
                    if (before == null || before.bend == 0f) {
                        val begin = if (previous != null) m.x(previous) else left
                        out += Shape.Line(arc(begin, x, y - m.row * .38f, m.row * .2f), stroke, color)
                        middle = (begin + x) / 2
                        out += segment(left, y, right, y, stroke, color)
                    }
                    out += Shape.Label(middle, y - m.row * .8f, letter, m.row * .38f, color, bold = true, centered = true)
                }
            }
            if (note.slideIn != SlideIn.None) {
                val lift = m.row * if (note.slideIn == SlideIn.Up) .3f else -.3f
                out += segment(x - half - m.column * .55f, y + lift, x - half - gap, y, stroke, color)
            }

            // The tail leads towards the next note; a linked next note draws its own line.
            val linked = nextNote != null && nextNote.link != Link.None
            var to = when {
                note.hold > 0 -> minOf(x + m.column * (note.hold + .6f), nextLeft ?: Float.MAX_VALUE)
                linked -> from
                next != null && nextLeft != null && next - c <= 2 -> nextLeft
                else -> minOf(x + m.column * .95f, nextLeft ?: Float.MAX_VALUE)
            }

            var at = from
            var height = y
            if (note.bend > 0f) {
                val rise = m.row * when (note.bend) {
                    0.25f -> .22f
                    0.5f -> .32f
                    else -> .45f
                }
                val peak = from + m.column * .6f
                to = maxOf(to, peak + m.column * .5f)
                height = y - rise
                out += segment(from, y, peak, height, stroke, color)
                val label = when (note.bend) {
                    0.25f -> "¼"
                    0.5f -> "½"
                    1f -> "full"
                    else -> "1½"
                }
                out += Shape.Label((from + peak) / 2, y - rise - m.row * .3f, label, m.row * .38f, color, bold = true, centered = true)
                at = peak
                if (note.push) {
                    val pushed = peak + m.column * .4f
                    out += segment(at, height, pushed, height - m.row * .16f, stroke, color)
                    height -= m.row * .16f
                    at = pushed
                    to = maxOf(to, pushed + m.column * .3f)
                }
                if (note.release) {
                    val turn = maxOf(at, to - m.column * .6f)
                    out += segment(at, height, turn, height, stroke, color)
                    to = maxOf(to, turn + m.column * .5f)
                    out += segment(turn, height, to, y, stroke, color)
                    at = to
                    height = y
                }
            }
            if (note.vibrato) {
                to = maxOf(to, at + m.column * 1.4f)
                out += Shape.Line(zigzag(at, to, height, m.row), stroke, color)
            } else if (to > at) {
                out += segment(at, height, to, height, stroke, color)
            }

            val tags = listOfNotNull(
                if (note.palmMute) "P.M." else null,
                when (note.harmonic) {
                    Harmonic.Artificial -> "A.H."
                    Harmonic.Natural -> "N.H."
                    Harmonic.None -> null
                },
            )
            if (tags.isNotEmpty()) {
                out += Shape.Label(x, y - m.row * .62f, tags.joinToString(" "), m.row * .38f, color, bold = true, centered = true)
            }
        }
    }

    for (s in 0 until strings) {
        val y = m.y(s, strings)
        for (c in columns) {
            val note = tab.columns[c].cells.getOrNull(s) ?: continue
            val x = m.x(c)
            val w = noteWidth(note, m.row)
            out += Shape.Box(x - w / 2 - m.row * .06f, y - m.row * .36f, w + m.row * .12f, m.row * .72f, 0f, colors.stage)
            out += Shape.Label(x, y, noteText(note), m.row * .62f, colour(c, colors.note), bold = true, centered = true)
        }
    }
    return out
}

/** Highest string first, the way ASCII tabs are written. */
fun tabAsText(tab: Block.Tab, columns: IntRange = tab.columns.indices): List<String> =
    tab.strings.indices.reversed().map { s ->
        tab.strings[s].padEnd(2) + "|" + columns.joinToString("") { c ->
            val note = tab.columns[c].cells.getOrNull(s)
            val text = if (note == null) "" else buildString {
                if (note.link == Link.Hammer) append('h')
                if (note.link == Link.Pull) append('p')
                if (note.link == Link.Slide) append('s')
                if (note.slideIn == SlideIn.Up) append('/')
                if (note.slideIn == SlideIn.Down) append('\\')
                append(if (note.dead) "x" else note.fret.toString())
                if (note.bend > 0f) append('b')
                if (note.release) append('r')
                if (note.vibrato) append('~')
                if (note.palmMute) append('.')
                if (note.harmonic != Harmonic.None) append('*')
            }
            text.padEnd(5, '-') + if (tab.columns[c].bar) "|" else ""
        } + "|"
    }
