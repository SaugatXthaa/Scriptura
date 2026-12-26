package com.chordlib.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import com.chordlib.model.FretboardVoicing
import com.chordlib.model.Instrument
import com.chordlib.model.MusicTheory

/** true = horizontal fretboards (nut at the left). DEFAULT = false: the
 *  vertical diagram is the app's default layout (user request) — the real
 *  persisted choice is supplied through ChordLibraryApp's provider. */
val LocalSideways = compositionLocalOf { false }

private const val VIEW_W = 810f
private const val BOARD_W = 700f
private val INK = Color(0xFF1C1D1F)

private class SideGeometry(val strings: Int, val leftHanded: Boolean) {
    val gap = if (strings == 6) 88f else 110f
    val height = 58f + (strings - 1) * gap
    val offset = if (leftHanded) 10f else 100f
    fun x(boardX: Float) = offset + if (leftHanded) BOARD_W - boardX else boardX
    fun y(string: Int) = 29f + (strings - 1 - string) * gap
    fun column(row: Int) = x(88f + row * 176f)
}

/** Reuses [FretModel] in horizontal coordinates: FretString.x is the string's y, FretBarre.width is its length. */
private fun sideModel(v: FretboardVoicing, g: SideGeometry): FretModel {
    val b = v.barre
    val strings = v.frets.mapIndexed { i, f -> FretString(g.y(i), "", f < 0, f == 0) }
    val dots = v.frets.mapIndexedNotNull { i, f ->
        val covered = b != null && f == b.fret && i >= b.fromString && i <= b.toString
        if (f <= 0 || covered) null else FretDot(g.column(f - v.position), g.y(i), v.fingers[i], i)
    }
    val barre = b?.let {
        FretBarre(g.column(it.fret - v.position), g.y(it.toString) - 24, g.y(it.fromString) - g.y(it.toString) + 48)
    }
    return FretModel(strings, v.position == 1, v.position, barre, dots)
}

@Composable
fun SidewaysDiagram(
    instrument: Instrument,
    voicing: FretboardVoicing,
    leftHanded: Boolean,
    showNumbers: Boolean,
    modifier: Modifier = Modifier,
    onStrum: (() -> Unit)? = null,
    onPluck: ((midi: Int) -> Unit)? = null,
) {
    val colors = LocalChordColors.current
    val geometry = remember(voicing.frets.size, leftHanded) { SideGeometry(voicing.frets.size, leftHanded) }
    val model = remember(voicing, geometry) { sideModel(voicing, geometry) }
    val state = remember(colors) { ChordAnimationState(model, colors) }
    LaunchedEffect(state, model) { state.animateTo(model) }
    val measurer = rememberTextMeasurer(cacheSize = 32)
    val viewHeight = geometry.height + 90

    val latestModel by rememberUpdatedState(model)
    val latestVoicing by rememberUpdatedState(voicing)
    val latestGeometry by rememberUpdatedState(geometry)
    val strum by rememberUpdatedState(onStrum)
    val pluck by rememberUpdatedState(onPluck)
    val input = if (onStrum == null && onPluck == null) Modifier else Modifier.pointerInput(Unit) {
        detectTapGestures { p ->
            val scale = size.width / VIEW_W
            val x = p.x / scale
            val y = p.y / scale
            val g = latestGeometry
            val onMarker = if (g.leftHanded) x > g.offset + BOARD_W else x < g.offset
            val string = if (onMarker) {
                latestModel.strings.indices.firstOrNull { kotlin.math.abs(latestModel.strings[it].x - y) <= g.gap / 2 }
            } else {
                latestModel.dots.firstOrNull { (Offset(it.x, it.y) - Offset(x, y)).getDistance() <= 40f }?.string
            }
            val handler = pluck
            if (string == null || handler == null) {
                strum?.invoke()
            } else if (latestVoicing.frets[string] >= 0) {
                handler(MusicTheory.fretConfig(instrument).tuning[string] + latestVoicing.frets[string])
            }
        }
    }

    Canvas(
        modifier.aspectRatio(VIEW_W / viewHeight)
            .semantics { contentDescription = voicing.label }
            .then(input)
    ) {
        val scale = size.width / VIEW_W
        val off = geometry.offset
        val height = geometry.height
        withTransform({ scale(scale, scale, Offset.Zero) }) {
            drawRoundRect(colors.board, Offset(off, 0f), Size(BOARD_W, height), CornerRadius(24f))
            listOf(175f, 350f, 525f).forEach {
                drawLine(colors.fretLine, Offset(geometry.x(it), 2f), Offset(geometry.x(it), height - 2), 7f)
            }
            drawRoundRect(
                colors.nut.copy(alpha = state.nutAlpha.value),
                Offset(if (leftHanded) geometry.x(31f) else off, 13f), Size(31f, height - 26), CornerRadius(8f),
            )
            val base = if (instrument == Instrument.BASS) 12f else 8f
            model.strings.forEachIndexed { i, s ->
                drawLine(
                    colors.string.copy(alpha = state.stringAlpha[i].value),
                    Offset(off, s.x), Offset(off + 694, s.x), base + (model.strings.size - 1 - i) * 2,
                )
                drawRect(colors.muted.copy(alpha = state.muteAlpha[i].value), Offset(off, s.x - 9), Size(694f, 18f))
                svgText(
                    measurer, if (s.muted) "x" else if (s.open) "o" else "",
                    if (leftHanded) 782f else 28f, s.x + 13, 42f, colors.foreground,
                )
            }
            val barreAlpha = state.barreAlpha.value
            if (barreAlpha > 0f) {
                val bx = state.barreX.value
                val by = state.barreY.value
                val length = state.barreWidth.value
                drawRoundRect(colors.finger1.copy(alpha = barreAlpha), Offset(bx - 25, by), Size(50f, length), CornerRadius(25f))
                if (showNumbers && model.barre != null) {
                    svgText(measurer, "1", bx, by + length / 2 + 11, 32f, INK.copy(alpha = barreAlpha), FontWeight.Bold)
                }
            }
            state.dots.forEachIndexed { k, slot ->
                val alpha = slot.alpha.value
                if (alpha > 0f) {
                    val center = Offset(slot.x.value, slot.y.value)
                    drawCircle(slot.color.value.copy(alpha = alpha), 26f * slot.scale.value, center)
                    val dot = model.dots.getOrNull(k)
                    if (showNumbers && dot != null) {
                        svgText(measurer, dot.finger.toString(), center.x, center.y + 11, 32f, INK.copy(alpha = alpha), FontWeight.Bold)
                    }
                }
            }
            for (row in 0..3) {
                svgText(measurer, (model.position + row).toString(), geometry.column(row), height + 68, 46f, colors.fretNumber)
            }
        }
    }
}
