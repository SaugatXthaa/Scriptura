package com.chordlib.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

private fun path(data: String) = PathParser().parsePathString(data).toPath()

private fun DrawScope.viewBox(units: Float, block: DrawScope.() -> Unit) =
    scale(size.width / units, size.width / units, Offset.Zero, block)

/** Speaker with two sound waves — the Material volume-up silhouette, drawn
 *  at 24 dp with crisp 1.8-unit strokes so it reads as a refined, compact
 *  audio icon inside the 56 dp play chip (the old 38 dp version looked
 *  oversized and cheap). */
@Composable
fun SpeakerIcon() {
    val body = remember {
        path(
            "M4.7 9.8v4.4c0 .55.45 1 1 1h1.6l4.2 3.5c.65.55 1.6.1 1.6-.75V6.05c0-.85-.95-1.3-1.6-.75L7.3 8.8H5.7c-.55 0-1 .45-1 1z"
        )
    }
    val wave1 = remember { path("M14.4 9.7a3.3 3.3 0 010 4.6") }
    val wave2 = remember { path("M16.7 7.5a6.6 6.6 0 010 9") }
    Canvas(Modifier.size(24.dp)) {
        viewBox(24f) {
            drawPath(body, Color.White)
            drawPath(wave1, Color.White, style = Stroke(1.8f, cap = StrokeCap.Round))
            drawPath(wave2, Color.White, style = Stroke(1.8f, cap = StrokeCap.Round))
        }
    }
}

/** Hand with coloured fingertips; toggles finger numbers. */
@Composable
fun HandIcon() {
    val colors = LocalChordColors.current
    val strokes = remember(colors) {
        listOf(
            path("M19 38L17 15") to colors.handFill, path("M17.7 24L17 15") to colors.finger1,
            path("M29 36V8") to colors.handFill, path("M29 22V8") to colors.finger2,
            path("M39 37L41 11") to colors.handFill, path("M40.3 24L41 11") to colors.finger3,
            path("M49 40L55 22") to colors.handFill, path("M52 31L55 22") to colors.finger4,
            path("M14 47L8 35") to colors.handFill,
        )
    }
    val palm = remember { path("M13 36H52C55 48 48 60 33 61C21 61 12 54 13 36Z") }
    val smile = remember { path("M27 53q6 4 12 0") }
    Canvas(Modifier.size(58.dp)) {
        viewBox(64f) {
            strokes.forEach { (p, color) -> drawPath(p, color, style = Stroke(9f, cap = StrokeCap.Round)) }
            drawPath(palm, colors.handFill)
            drawPath(smile, colors.background, style = Stroke(2.2f, cap = StrokeCap.Round))
        }
    }
}
