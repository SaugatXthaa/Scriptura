package com.chordlib.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import com.chordlib.model.FretboardVoicing
import com.chordlib.model.Instrument
import com.chordlib.model.MusicTheory
import com.chordlib.model.PianoVoicing
import com.chordlib.model.Voicing

private val INK = Color(0xFF1C1D1F)

/** Picks the right diagram. Pass callbacks to make it tappable. */
@Composable
fun ChordDiagram(
    instrument: Instrument,
    voicing: Voicing,
    flat: Boolean,
    leftHanded: Boolean,
    showNumbers: Boolean,
    modifier: Modifier = Modifier,
    onStrum: (() -> Unit)? = null,
    onPluck: ((midi: Int) -> Unit)? = null,
) {
    // A new instrument is a new diagram: nothing animates across instruments.
    key(instrument) {
        when (voicing) {
            is PianoVoicing -> PianoDiagram(voicing, flat, modifier, onStrum, onPluck)
            is FretboardVoicing -> if (LocalSideways.current) {
                SidewaysDiagram(instrument, voicing, leftHanded, showNumbers, modifier, onStrum, onPluck)
            } else
                FretboardDiagram(instrument, voicing, leftHanded, showNumbers, modifier, onStrum, onPluck)
        }
    }
}

/** Draws [text] horizontally centred on [x] with its baseline at [baseline], in view-box units. */
internal fun DrawScope.svgText(
    measurer: TextMeasurer, text: String, x: Float, baseline: Float, size: Float,
    color: Color, weight: FontWeight = FontWeight.Normal,
) {
    if (text.isEmpty()) return
    val layout = measurer.measure(text, TextStyle(fontSize = size.toSp(), fontWeight = weight), softWrap = false)
    drawText(layout, color, Offset(x - layout.size.width / 2f, baseline - layout.firstBaseline))
}

@Composable
fun FretboardDiagram(
    instrument: Instrument,
    voicing: FretboardVoicing,
    leftHanded: Boolean,
    showNumbers: Boolean,
    modifier: Modifier = Modifier,
    onStrum: (() -> Unit)? = null,
    onPluck: ((midi: Int) -> Unit)? = null,
) {
    val config = MusicTheory.fretConfig(instrument)
    val colors = LocalChordColors.current
    val model = remember(voicing, leftHanded) { fretModel(voicing, config.strings, leftHanded) }
    val state = remember(colors) { ChordAnimationState(model, colors) }
    LaunchedEffect(state, model) { state.animateTo(model) }
    val measurer = rememberTextMeasurer(cacheSize = 48)

    val latestModel by rememberUpdatedState(model)
    val latestVoicing by rememberUpdatedState(voicing)
    val strum by rememberUpdatedState(onStrum)
    val pluck by rememberUpdatedState(onPluck)
    val tappable = onStrum != null || onPluck != null

    val input = if (!tappable) Modifier else Modifier.pointerInput(Unit) {
        detectTapGestures { p ->
            val scale = minOf(size.width / Geo.VIEW_W, size.height / Geo.VIEW_H)
            val x = (p.x - (size.width - Geo.VIEW_W * scale) / 2) / scale
            val y = (p.y - (size.height - Geo.VIEW_H * scale) / 2) / scale
            // A string name, x/o marker or finger dot plucks that string; anywhere else strums.
            val spacing = (Geo.WIDTH - 54) / (latestModel.strings.size - 1)
            var string = if (y < Geo.TOP) {
                latestModel.strings.indices.firstOrNull { kotlin.math.abs(latestModel.strings[it].x - x) <= spacing / 2 }
            } else {
                latestModel.dots.firstOrNull { (Offset(it.x, it.y) - Offset(x, y)).getDistance() <= Geo.DOT_R * 1.5f }?.string
            }
            if (string != null && pluck == null) string = null
            if (string == null) {
                strum?.invoke()
            } else {
                val fret = latestVoicing.frets[string]
                if (fret >= 0) pluck?.invoke(config.tuning[string] + fret)
            }
        }
    }

    Canvas(
        modifier.aspectRatio(Geo.VIEW_W / Geo.VIEW_H)
            .semantics { contentDescription = voicing.label }
            .then(input)
    ) {
        val scale = minOf(size.width / Geo.VIEW_W, size.height / Geo.VIEW_H)
        withTransform({
            translate((size.width - Geo.VIEW_W * scale) / 2, (size.height - Geo.VIEW_H * scale) / 2)
            scale(scale, scale, Offset.Zero)
        }) {
            drawRoundRect(colors.board, Offset(Geo.LEFT, Geo.TOP), Size(Geo.WIDTH, Geo.HEIGHT), CornerRadius(24f))
            Geo.FRET_LINES.forEach {
                drawLine(colors.fretLine, Offset(Geo.LEFT + 2, it), Offset(Geo.LEFT + Geo.WIDTH - 2, it), 4f)
            }
            model.strings.forEachIndexed { i, s ->
                drawLine(
                    colors.string.copy(alpha = state.stringAlpha[i].value),
                    Offset(s.x, Geo.TOP), Offset(s.x, Geo.TOP + Geo.HEIGHT - 4), config.strokeWidth,
                )
                drawRect(
                    colors.muted.copy(alpha = state.muteAlpha[i].value),
                    Offset(s.x - 8, Geo.TOP), Size(16f, Geo.HEIGHT - 4),
                )
                svgText(measurer, s.name, s.x, 54f, 30f, colors.stringName, FontWeight.Medium)
                svgText(measurer, if (s.muted) "x" else if (s.open) "o" else "", s.x, 98f, 34f, colors.foreground)
            }
            drawRoundRect(
                colors.nut.copy(alpha = state.nutAlpha.value),
                Offset(Geo.LEFT + 14, Geo.TOP), Size(Geo.WIDTH - 28, 30f), CornerRadius(8f),
            )

            val barreAlpha = state.barreAlpha.value
            if (barreAlpha > 0f) {
                val bx = state.barreX.value
                val by = state.barreY.value
                val width = state.barreWidth.value
                drawRoundRect(
                    colors.finger1.copy(alpha = barreAlpha), Offset(bx, by - 23), Size(width, 46f), CornerRadius(23f),
                )
                if (showNumbers && model.barre != null) {
                    svgText(measurer, "1", bx + width / 2, by + 10, 30f, INK.copy(alpha = barreAlpha), FontWeight.Bold)
                }
            }

            state.dots.forEachIndexed { k, slot ->
                val alpha = slot.alpha.value
                if (alpha > 0f) {
                    val center = Offset(slot.x.value, slot.y.value)
                    withTransform({ scale(slot.scale.value, slot.scale.value, center) }) {
                        drawCircle(slot.color.value.copy(alpha = alpha), Geo.DOT_R, center)
                        val dot = model.dots.getOrNull(k)
                        if (showNumbers && dot != null) {
                            svgText(
                                measurer, dot.finger.toString(), center.x, center.y + 10, 30f,
                                INK.copy(alpha = alpha), FontWeight.Bold,
                            )
                        }
                    }
                }
            }

            val progress = state.windowProgress.value
            for (row in 0..3) {
                val y = Geo.rowY(row) + 14
                if (progress < 1f) {
                    svgText(
                        measurer, (state.previousPosition + row).toString(), 62f, y, 40f,
                        colors.fretNumber.copy(alpha = 1f - progress),
                    )
                }
                svgText(
                    measurer, (state.position + row).toString(), 62f, y, 40f,
                    colors.fretNumber.copy(alpha = progress),
                )
            }
        }
    }
}
