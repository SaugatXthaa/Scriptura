package com.createsongs.export

import com.createsongs.audio.voicings
import com.createsongs.data.Block
import com.createsongs.data.Instrument
import com.createsongs.data.Song
import com.createsongs.tab.Face
import com.createsongs.tab.Measure
import com.createsongs.tab.Page
import com.createsongs.tab.Shape
import com.createsongs.tab.TabColors
import com.createsongs.tab.TabMetrics
import com.createsongs.tab.stringLabel
import com.createsongs.tab.circle
import com.createsongs.tab.segment
import com.createsongs.tab.tabShapes
import com.createsongs.theory.Chord
import com.createsongs.theory.sheetLines
import com.createsongs.theory.clusterStart
import com.createsongs.theory.wrapMeasured

private const val WIDTH = 595f
private const val HEIGHT = 842f
private const val MARGIN = 42f
private const val INK = 0xFF15161A
private const val GREY = 0xFF70747C
private const val CHORD = 0xFF0360AE

private class Pages {
    val pages = mutableListOf<MutableList<Shape>>(mutableListOf())
    var y = MARGIN
    val out: MutableList<Shape> get() = pages.last()

    /** Starts a new page unless [height] still fits on this one. */
    fun need(height: Float) {
        if (y + height > HEIGHT - MARGIN && y > MARGIN) {
            pages += mutableListOf<Shape>()
            y = MARGIN
        }
    }
}

/** A4 pages for a song: header, chord shapes, chords over lyrics, tabs and notes. */
fun layoutPdf(song: Song, measure: Measure): List<Page> {
    val p = Pages()
    val content = WIDTH - MARGIN * 2

    fun text(value: String, size: Float, color: Long = INK, face: Face = Face.Sans, bold: Boolean = false, gap: Float = 1.5f) {
        p.need(size * gap)
        p.out += Shape.Label(MARGIN, p.y + size * gap / 2, value, size, color, face, bold)
        p.y += size * gap
    }

    text(song.title, 22f, face = Face.Serif, bold = true)
    if (song.artist.isNotBlank()) text(song.artist, 12f, GREY)
    val meta = listOfNotNull(
        song.effectiveKey()?.let { "Key: ${it.label}" },
        if (song.capo > 0) "Capo ${song.capo}" else null,
        "${song.bpm} BPM",
        song.signature,
        "${song.instrument.name} (${song.tuning})",
    ).joinToString("  ·  ")
    text(meta, 10f, GREY)
    p.y += 8f

    val chords = song.chords().distinctBy { it.symbol }
    if (chords.isNotEmpty()) {
        chords.chunked(8).forEach { row ->
            p.need(82f)
            row.forEachIndexed { i, chord -> diagram(p.out, song, chord, MARGIN + i * 63f, p.y) }
            p.y += 82f
        }
    }

    val size = 11f

    for (block in song.blocks) {
        when (block) {
            is Block.Section -> {
                if (block.label.isNotEmpty()) {
                    p.y += 8f
                    p.need(56f) // keep a heading with its first line
                    text(song.heading(block).uppercase(), 10f, bold = true, gap = 2f)
                }
                sheetLines(block.text).flatMap { full ->
                    wrapMeasured(full, content) { measure.width(it, size, Face.Mono, false) }
                }.forEach { line ->
                    val chordHeight = if (line.chords.isEmpty()) 0f else 13f
                    val lyricHeight = if (line.lyric.isBlank() && line.chords.isNotEmpty()) 2f else 15f
                    p.need(chordHeight + lyricHeight)
                    var right = 0f
                    line.chords.forEach { placed ->
                        // Measure the text before the chord, so any script lines up.
                        val padded = line.lyric.padEnd(placed.column)
                        val before = padded.substring(0, clusterStart(padded, placed.column))
                        val x = maxOf(MARGIN + measure.width(before, size, Face.Mono, false), right)
                        val symbol = placed.chord.symbol
                        p.out += Shape.Label(x, p.y + 6.5f, symbol, size, CHORD, Face.Mono, bold = true)
                        right = x + measure.width("$symbol ", size, Face.Mono, true)
                    }
                    p.y += chordHeight
                    if (line.lyric.isNotBlank()) p.out += Shape.Label(MARGIN, p.y + 7.5f, line.lyric, size, INK, Face.Mono)
                    p.y += lyricHeight
                }
            }
            is Block.Tab -> {
                val last = block.columns.indexOfLast { !it.isEmpty }
                if (last < 0) continue
                val row = 10f
                val column = 30f
                val perRow = ((content - 24f) / column).toInt()
                val used = (last + 4).coerceAtMost(block.columns.size)
                (0 until used).chunked(perRow).forEach { chunk ->
                    val height = row * block.strings.size + row * 4
                    p.need(height)
                    val metrics = TabMetrics(MARGIN + 20f - chunk.first() * column, p.y + row * 1.8f, column, row)
                    block.strings.indices.forEach { s ->
                        p.out += Shape.Label(MARGIN + 4f, metrics.y(s, block.strings.size), stringLabel(block, s), 8f, GREY)
                    }
                    p.out.addAll(
                        tabShapes(block, metrics, TabColors.Light, song.beatsPerBar, chunk.first()..chunk.last()),
                    )
                    p.y += height
                }
            }
        }
    }

    if (song.notes.isNotBlank()) {
        p.y += 10f
        text("NOTES", 10f, bold = true, gap = 2f)
        song.notes.split('\n').forEach { note ->
            note.chunked(90).ifEmpty { listOf("") }.forEach { text(it, 10f) }
        }
    }

    return p.pages.mapIndexed { i, shapes ->
        shapes += Shape.Label(WIDTH / 2, HEIGHT - MARGIN / 2, "${i + 1} / ${p.pages.size}", 9f, GREY, centered = true)
        Page(WIDTH, HEIGHT, shapes)
    }
}

private fun diagram(out: MutableList<Shape>, song: Song, chord: Chord, x: Float, y: Float) {
    out += Shape.Label(x + 25f, y + 7f, chord.symbol, 10f, INK, bold = true, centered = true)
    val voicing = if (song.instrument == Instrument.Piano) null
    else voicings(chord, song.instrument, song.tuning).firstOrNull()
    if (voicing == null) {
        out += Shape.Label(x + 25f, y + 26f, chord.notes.joinToString(" ") { it.name }, 8f, GREY, centered = true)
        return
    }
    val strings = voicing.frets.size
    val gap = 40f / (strings - 1)
    val top = y + 24f
    val fretted = voicing.frets.filter { it > 0 }
    val base = if ((fretted.maxOrNull() ?: 0) <= 5) 1 else fretted.minOrNull() ?: 1
    for (f in 0..5) out += segment(x + 5f, top + f * 10f, x + 45f, top + f * 10f, if (f == 0 && base == 1) 2f else .5f, INK)
    for (s in 0 until strings) out += segment(x + 5f + s * gap, top, x + 5f + s * gap, top + 50f, .5f, INK)
    if (base > 1) out += Shape.Label(x - 4f, top + 5f, "$base", 7f, GREY)
    voicing.frets.forEachIndexed { s, fret ->
        val sx = x + 5f + s * gap
        if (fret < 0) out += Shape.Label(sx, top - 6f, "×", 8f, INK, centered = true)
        if (fret == 0) out += Shape.Label(sx, top - 6f, "○", 7f, INK, centered = true)
        if (fret > 0) out += circle(sx, top + (fret - base) * 10f + 5f, 3.2f, INK)
    }
}
