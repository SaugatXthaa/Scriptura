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

/** v1.68.0 (user request): the chord library's play chip draws the user's
 *  "new sound icon" (sound-on-svgrepo-com.svg from the app's icon set) in
 *  white — replacing the old Material volume-up silhouette. The chip size
 *  and hit target are unchanged. */
@Composable
fun SpeakerIcon() {
    com.scriptura.metropulse.ui.SvSoundOnIcon(Modifier.size(24.dp), Color.White)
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
