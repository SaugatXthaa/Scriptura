package com.createsongs.tab

import com.createsongs.data.Block
import com.createsongs.data.Harmonic
import com.createsongs.data.Link
import com.createsongs.data.SlideIn
import com.createsongs.data.TabColumn
import com.createsongs.data.TabNote

const val MAX_FRET = 24

/** Typing a digit: "1" then "2" gives fret 12; anything over 24 starts again. */
fun typeFret(note: TabNote?, digit: Int): TabNote {
    if (note == null || note.dead) return TabNote(digit)
    val joined = note.fret * 10 + digit
    return note.copy(fret = if (note.fret in 1..9 && joined <= MAX_FRET) joined else digit)
}

/** The nearest earlier note on the same string. */
fun previousNote(tab: Block.Tab, column: Int, string: Int): TabNote? =
    (column - 1 downTo 0).firstNotNullOfOrNull { tab.columns[it].cells.getOrNull(string) }

enum class Technique { HammerPull, Slide, SlideIn, Bend, Release, Push, Vibrato, PalmMute, Harmonic, Dead }

/** Applies or cycles a technique on [note]. [previous] decides hammer-on versus pull-off. */
fun apply(technique: Technique, note: TabNote, previous: TabNote?): TabNote = when (technique) {
    Technique.HammerPull -> {
        val link = when {
            note.link == Link.Hammer || note.link == Link.Pull -> Link.None
            previous != null && previous.fret > note.fret -> Link.Pull
            else -> Link.Hammer
        }
        note.copy(link = link)
    }
    Technique.Slide -> note.copy(link = if (note.link == Link.Slide) Link.None else Link.Slide)
    Technique.SlideIn -> note.copy(slideIn = SlideIn.entries[(note.slideIn.ordinal + 1) % 3])
    Technique.Bend -> {
        val next = when (note.bend) {
            0f -> 0.25f
            0.25f -> 0.5f
            0.5f -> 1f
            1f -> 1.5f
            else -> 0f
        }
        note.copy(bend = next, release = note.release && next > 0f, push = note.push && next > 0f)
    }
    Technique.Release -> note.copy(release = !note.release, bend = if (note.bend == 0f) 1f else note.bend)
    Technique.Push -> note.copy(push = !note.push, bend = if (note.bend == 0f) 1f else note.bend)
    Technique.Vibrato -> note.copy(vibrato = !note.vibrato)
    Technique.PalmMute -> note.copy(palmMute = !note.palmMute)
    Technique.Harmonic -> note.copy(harmonic = Harmonic.entries[(note.harmonic.ordinal + 1) % 3])
    Technique.Dead -> note.copy(dead = !note.dead)
}

fun setNote(tab: Block.Tab, column: Int, string: Int, note: TabNote?): Block.Tab = tab.copy(
    columns = tab.columns.mapIndexed { c, col ->
        if (c != column) col else col.copy(cells = col.cells.mapIndexed { s, old -> if (s == string) note else old })
    },
)

fun insertColumn(tab: Block.Tab, at: Int): Block.Tab =
    tab.copy(columns = tab.columns.take(at) + TabColumn.empty(tab.strings.size) + tab.columns.drop(at))

fun removeColumn(tab: Block.Tab, at: Int): Block.Tab =
    if (tab.columns.size <= 1) tab else tab.copy(columns = tab.columns.filterIndexed { i, _ -> i != at })

private fun bendName(steps: Float) = when (steps) {
    0.25f -> "Slight bend"
    0.5f -> "Half bend"
    1f -> "Full bend"
    else -> "Big bend, up 3 frets"
}

/** The plain-language hint shown while a column plays; null for ordinary notes. */
fun caption(tab: Block.Tab, column: Int): String? {
    val cells = tab.columns.getOrNull(column)?.cells ?: return null
    val played = cells.withIndex().filter { it.value != null }
    val notes = played.map { it.value!! }
    if (notes.isEmpty()) return null
    val bent = notes.filter { it.bend > 0f }
    if (bent.size > 1) return "Bend both strings together"
    val note = bent.firstOrNull()
        ?: notes.firstOrNull { it.link != Link.None || it.slideIn != SlideIn.None || it.vibrato || it.harmonic != Harmonic.None }
        ?: notes.first()
    val string = played.first { it.value == note }.index
    val from = previousNote(tab, column, string)
    return when {
        note.bend > 0f && note.release -> "${bendName(note.bend)}, then let it down"
        note.bend > 0f && note.push -> "${bendName(note.bend)}, then keep pushing"
        note.bend > 0f && note.vibrato -> "${bendName(note.bend)}, then add vibrato"
        note.bend > 0f -> bendName(note.bend)
        note.link == Link.Pull && note.vibrato -> "Pull off, then add vibrato"
        note.link == Link.Pull && from?.link == Link.Slide && from.fret < (previousFret(tab, column, string) ?: 0) ->
            "Slide down, then pull off"
        note.link == Link.Pull -> "Pull off, no pick"
        note.link == Link.Hammer -> "Hammer on, no pick"
        note.slideIn == SlideIn.Up -> "Slide up into the note"
        note.slideIn == SlideIn.Down -> "Slide down into the note"
        note.link == Link.Slide -> if (from != null && from.fret > note.fret) "Slide down" else "Slide up"
        note.harmonic == Harmonic.Artificial -> "Artificial harmonics (A.H.)"
        note.harmonic == Harmonic.Natural -> "Natural harmonic"
        note.dead -> "Muted hit"
        note.palmMute -> "Mute the low note with your palm"
        note.vibrato -> "Hold the note with vibrato"
        else -> null
    }
}

/** The fret two notes back on a string, used to tell which way a slide went. */
private fun previousFret(tab: Block.Tab, column: Int, string: Int): Int? {
    val earlier = (column - 1 downTo 0).filter { tab.columns[it].cells.getOrNull(string) != null }
    return earlier.getOrNull(1)?.let { tab.columns[it].cells[string]?.fret }
}

/** Columns after which a bar line falls: the marked ones, or every full bar. */
fun barColumns(tab: Block.Tab, beatsPerBar: Int): Set<Int> {
    val marked = tab.columns.indices.filter { tab.columns[it].bar }.toSet()
    if (marked.isNotEmpty()) return marked
    val steps = beatsPerBar * 2
    return tab.columns.indices.filter { it % steps == steps - 1 }.toSet()
}

/**
 * Adds a pasted tab at [at]: over an empty tab, or inserted before that column.
 * Null when the string counts differ and there are already notes.
 */
fun pasteTab(tab: Block.Tab, pasted: Block.Tab, at: Int): Block.Tab? {
    if (tab.columns.all { it.isEmpty }) return tab.copy(strings = pasted.strings, midi = pasted.midi, columns = pasted.columns)
    if (pasted.strings.size != tab.strings.size) return null
    val cut = at.coerceIn(0, tab.columns.size)
    return tab.copy(columns = tab.columns.take(cut) + pasted.columns + tab.columns.drop(cut))
}
