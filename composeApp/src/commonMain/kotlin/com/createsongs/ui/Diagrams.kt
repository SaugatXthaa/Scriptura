package com.createsongs.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.createsongs.audio.Voicing
import com.createsongs.audio.voicings
import com.createsongs.data.Block
import com.createsongs.data.Instrument
import com.createsongs.tab.Face
import com.createsongs.tab.Shape
import com.createsongs.tab.TabColors
import com.createsongs.tab.TabMetrics
import com.createsongs.tab.stringLabel
import com.createsongs.tab.tabShapes
import com.createsongs.theory.Chord

private fun DrawScope.centered(measurer: TextMeasurer, text: String, center: Offset, color: Color, px: Float) {
    val layout = measurer.measure(text, TextStyle(color = color, fontSize = px.toSp(), fontWeight = FontWeight.Medium))
    drawText(layout, topLeft = Offset(center.x - layout.size.width / 2f, center.y - layout.size.height / 2f))
}

@Composable
fun ChordDiagram(chord: Chord, instrument: Instrument, tuning: String, width: Dp, variant: Int = 0, numbers: Boolean = true) {
    if (instrument == Instrument.Piano) {
        Keyboard(chord, width)
        return
    }
    val list = voicings(chord, instrument, tuning)
    val voicing = list.getOrNull(variant)
    if (voicing == null) {
        T("No shape", size = 12.sp, color = Palette.muted)
    } else {
        Fretboard(voicing, width, numbers)
    }
}

@Composable
private fun Fretboard(voicing: Voicing, width: Dp, numbers: Boolean) {
    val measurer = rememberTextMeasurer()
    Canvas(Modifier.size(width, width * 1.15f)) {
        val strings = voicing.frets.size
        val left = size.width * .18f
        val boardWidth = size.width * .74f
        val top = size.height * .15f
        val boardHeight = size.height * .82f
        val gap = boardWidth / (strings - 1)
        val fretHeight = boardHeight / 5
        val fretted = voicing.frets.filter { it > 0 }
        val base = if ((fretted.maxOrNull() ?: 0) <= 5) 1 else fretted.minOrNull() ?: 1
        val hair = size.width / 110f
        fun x(string: Int) = left + gap * string
        fun y(fret: Int) = top + fretHeight * (fret - base + .5f)

        for (i in 0..5) {
            val fy = top + fretHeight * i
            drawLine(Palette.line, Offset(left, fy), Offset(left + boardWidth, fy), hair * 2)
        }
        for (s in 0 until strings) drawLine(Palette.ink, Offset(x(s), top), Offset(x(s), top + boardHeight), hair)
        if (base == 1) drawLine(Palette.ink, Offset(left, top), Offset(left + boardWidth, top), hair * 3)
        if (numbers) centered(measurer, "$base", Offset(left * .35f, top + fretHeight * .5f), Palette.ink, size.width * .1f)

        val radius = minOf(gap, fretHeight) * .43f
        voicing.frets.forEachIndexed { s, fret ->
            val above = Offset(x(s), top * .45f)
            if (fret == 0) drawCircle(Palette.ink, radius * .65f, above, style = Stroke(hair * 1.3f))
            if (fret < 0) {
                val r = radius * .65f
                drawLine(Palette.ink, above + Offset(-r, -r), above + Offset(r, r), hair * 1.3f)
                drawLine(Palette.ink, above + Offset(r, -r), above + Offset(-r, r), hair * 1.3f)
            }
        }
        // A finger used on several strings of one fret is a barre.
        val barred = voicing.frets.indices.filter { voicing.fingers[it] == 1 }
        if (barred.size > 1) {
            val fy = y(voicing.frets[barred.first()])
            drawRoundRect(
                Palette.ink,
                Offset(x(barred.first()) - radius, fy - radius),
                Size(x(barred.last()) - x(barred.first()) + radius * 2, radius * 2),
                CornerRadius(radius),
            )
        }
        voicing.frets.forEachIndexed { s, fret ->
            if (fret > 0) {
                drawCircle(Palette.ink, radius, Offset(x(s), y(fret)))
                val finger = voicing.fingers[s]
                if (numbers && finger > 0) centered(measurer, "$finger", Offset(x(s), y(fret)), Palette.bg, radius * 1.3f)
            }
        }
    }
}

/** Two octaves with the chord's notes highlighted. */
@Composable
private fun Keyboard(chord: Chord, width: Dp) {
    var last = -1
    val pressed = chord.pitches.map { pc ->
        var key = pc
        while (key <= last) key += 12
        last = key
        key
    }.map { it % 24 }.toSet()
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Canvas(Modifier.size(width, width * .45f)) {
            val whites = listOf(0, 2, 4, 5, 7, 9, 11)
            val w = size.width / 14
            for (i in 0 until 14) {
                val key = whites[i % 7] + 12 * (i / 7)
                if (key in pressed) drawRect(Palette.blueSoft, Offset(w * i, 0f), Size(w, size.height))
                drawRect(Palette.ink, Offset(w * i, 0f), Size(w, size.height), style = Stroke(1.dp.toPx()))
                if (key in pressed) drawCircle(Palette.blue, w * .28f, Offset(w * (i + .5f), size.height * .82f))
            }
            for (i in 0 until 14) {
                if (i % 7 == 2 || i % 7 == 6) continue
                val key = whites[i % 7] + 1 + 12 * (i / 7)
                val x = w * (i + .68f)
                drawRect(if (key in pressed) Palette.blue else Palette.ink, Offset(x, 0f), Size(w * .64f, size.height * .6f))
            }
        }
        T(chord.notes.joinToString("  ") { it.name }, size = 10.sp, color = Palette.muted)
    }
}

fun DrawScope.drawShapes(shapes: List<Shape>, measurer: TextMeasurer) {
    for (shape in shapes) {
        when (shape) {
            is Shape.Box -> drawRoundRect(
                Color(shape.color),
                Offset(shape.x, shape.y),
                Size(shape.w, shape.h),
                CornerRadius(shape.radius),
            )
            is Shape.Line -> {
                val path = Path()
                path.moveTo(shape.points[0], shape.points[1])
                for (i in 2 until shape.points.size step 2) path.lineTo(shape.points[i], shape.points[i + 1])
                drawPath(path, Color(shape.color), style = Stroke(shape.width, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
            is Shape.Label -> {
                val family = when (shape.face) {
                    Face.Sans -> FontFamily.Default
                    Face.Mono -> FontFamily.Monospace
                    Face.Serif -> FontFamily.Serif
                }
                val weight = if (shape.bold) FontWeight.Bold else FontWeight.Normal
                val layout = measurer.measure(
                    shape.text,
                    TextStyle(color = Color(shape.color), fontSize = shape.size.toSp(), fontFamily = family, fontWeight = weight),
                )
                val x = if (shape.centered) shape.x - layout.size.width / 2f else shape.x
                drawText(layout, topLeft = Offset(x, shape.y - layout.size.height / 2f))
            }
        }
    }
}

/** A scrollable tab staff. With a [cursor] (column, string) it is the editing grid. */
@Composable
fun TabGrid(
    tab: Block.Tab,
    beatsPerBar: Int,
    cursor: Pair<Int, Int>?,
    colors: TabColors = themedTabColors(),
    onTap: (column: Int, string: Int) -> Unit,
) {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val strings = tab.strings.size
    val label = 24.dp
    val column = if (cursor != null) 58.dp else 54.dp
    val row = if (cursor != null) 30.dp else 22.dp
    // Editing shows every column; reading stops shortly after the last note.
    val last = if (cursor != null) tab.columns.lastIndex
    else (tab.columns.indexOfLast { !it.isEmpty } + 3).coerceIn(0, tab.columns.lastIndex)
    val scroll = rememberScrollState()

    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val view = with(density) { maxWidth.toPx() }
        val at = cursor?.first
        LaunchedEffect(at) {
            if (at != null) {
                val x = with(density) { (label + column * at).toPx() }
                val width = with(density) { column.toPx() }
                if (x < scroll.value + width) scroll.animateScrollTo((x - width * 2).toInt().coerceAtLeast(0))
                if (x > scroll.value + view - width * 2) scroll.animateScrollTo((x - view + width * 3).toInt())
            }
        }
        Box(Modifier.horizontalScroll(scroll)) {
            Canvas(
                Modifier.size(label + column * (last + 1) + 40.dp, row * (strings + 3))
                    .pointerInput(tab, cursor != null) {
                        detectTapGestures { p ->
                            val c = ((p.x - label.toPx()) / column.toPx()).toInt().coerceIn(0, last)
                            val fromTop = (p.y / row.toPx() - 1.5f).toInt().coerceIn(0, strings - 1)
                            onTap(c, strings - 1 - fromTop)
                        }
                    },
            ) {
                val metrics = TabMetrics(label.toPx(), row.toPx() * 1.5f, column.toPx(), row.toPx())
                for (s in 0 until strings) {
                    drawShapes(
                        listOf(Shape.Label(2.dp.toPx(), metrics.y(s, strings), stringLabel(tab, s), 11.dp.toPx(), colors.text)),
                        measurer,
                    )
                }
                // v1.79.0: only the columns that are actually on screen are
                // drawn. A long pasted tab used to build every shape of every
                // column on every frame, which is what made the editor crawl
                // (and, on a whole pasted page, freeze) after an import.
                val first = ((scroll.value / column.toPx()).toInt() - 1).coerceAtLeast(0)
                val shown = (first + (view / column.toPx()).toInt() + 3).coerceAtMost(last)
                drawShapes(tabShapes(tab, metrics, colors, beatsPerBar, first..shown), measurer)
                if (cursor != null) {
                    drawRoundRect(
                        Palette.blue,
                        Offset(metrics.x(cursor.first) - 15.dp.toPx(), metrics.y(cursor.second, strings) - 14.dp.toPx()),
                        Size(30.dp.toPx(), 28.dp.toPx()),
                        CornerRadius(6.dp.toPx()),
                        style = Stroke(2.dp.toPx()),
                    )
                }
            }
        }
    }
}

/** The staff colours for the current theme. */
fun themedTabColors(): TabColors = if (Palette.isDark) {
    TabColors.Dark.copy(stage = 0xFF1F1A17, showBars = true, bar = 0xFF5A504A)
} else {
    TabColors.Light.copy(stage = 0xFFFCF9F6, active = 0xFFE8593B)
}
