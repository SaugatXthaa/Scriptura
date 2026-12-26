package com.chordlib.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.sp
import com.chordlib.model.MusicTheory
import com.chordlib.model.PianoFinger
import com.chordlib.model.PianoVoicing

private const val KEY_W = 83f
private const val WHITE_H = 410f
private const val BLACK_H = 245f
private const val BLACK_W = 50f
private val WHITE_PCS = setOf(0, 2, 4, 5, 7, 9, 11)

private class PianoKey(
    val midi: Int, val white: Boolean, val x: Float, val cx: Float,
    val label: String, val finger: PianoFinger?,
)

private class PianoModel(val width: Float, val height: Float, val keys: List<PianoKey>)

private fun pianoModel(v: PianoVoicing, flat: Boolean): PianoModel {
    val lowest = v.midiNotes.first()
    val highest = v.midiNotes.last()
    fun whitesBetween(a: Int, b: Int) =
        (a..b).count { it % 12 in WHITE_PCS } + if (b % 12 in WHITE_PCS) 0 else 1
    var start = 60 + 12 * ((lowest - 60) / 12)
    var whiteCount = maxOf(12, whitesBetween(start, highest))
    if (whiteCount > 15) {
        start = lowest
        while (start % 12 !in WHITE_PCS) start--
        whiteCount = maxOf(12, whitesBetween(start, highest))
    }
    val names = if (flat) MusicTheory.FLAT else MusicTheory.SHARP
    val fingers = v.midiNotes.zip(v.fingers).toMap()
    val whites = mutableListOf<PianoKey>()
    val blacks = mutableListOf<PianoKey>()
    var index = 0
    var midi = start
    while (index < whiteCount) {
        val label = names[midi % 12]
        if (midi % 12 in WHITE_PCS) {
            whites.add(PianoKey(midi, true, index * KEY_W, index * KEY_W + KEY_W / 2, label, fingers[midi]))
            index++
        } else {
            blacks.add(PianoKey(midi, false, index * KEY_W - BLACK_W / 2, index * KEY_W, label, fingers[midi]))
        }
        midi++
    }
    return PianoModel(whiteCount * KEY_W, WHITE_H + 8, whites + blacks)
}

private class KeyPaint(
    val fill: State<Color>, val edge: State<Color>, val label: State<Color>, val badge: State<Float>,
)

/* v1.53.0 — the static text of every key, laid out ONCE per model in
 * composition instead of 26+ times per frame inside the draw phase. */
private class PianoTexts(
    val label: TextLayoutResult,
    val finger: TextLayoutResult?,
)

@Composable
fun PianoDiagram(
    voicing: PianoVoicing,
    flat: Boolean,
    modifier: Modifier = Modifier,
    onStrum: (() -> Unit)? = null,
    onPluck: ((midi: Int) -> Unit)? = null,
) {
    val colors = LocalChordColors.current
    val model = remember(voicing, flat) { pianoModel(voicing, flat) }
    val paints = model.keys.map { k ->
        key(k.midi) {
            val pressed = k.finger != null
            val spec = tween<Color>(Motion.FILL_MS, easing = Motion.ease)
            val fill = animateColorAsState(
                if (pressed) colors.pianoPressed else if (k.white) Color.White else Color(0xFF141414), spec,
            )
            val edge = animateColorAsState(if (pressed) colors.pianoPressedEdge else colors.pianoEdge, spec)
            val label = animateColorAsState(if (pressed || !k.white) Color.White else Color(0xFF333333), spec)
            val badge = animateFloatAsState(if (pressed) 1f else 0f, tween(Motion.FADE_MS, easing = Motion.ease))
            KeyPaint(fill, edge, label, badge)
        }
    }
    val measurer = rememberTextMeasurer(cacheSize = 48)

    /* v1.53.0 — BLACK-KEY NAME LABELS WERE INTERMITTENTLY MISSING on device:
     * unpressed black keys showed NO name at all while pressed ones did, and
     * which keys showed a name drifted between chords ("sometimes it shows,
     * sometimes it doesn't"). The old code measured EVERY label inside the
     * draw phase — 20-30 measurer.measure() calls per frame churning the
     * layout cache — and painted each name interleaved with the key shapes.
     * Both fragile paths are gone: every static text is measured ONCE per
     * model here (composition, single-line, unconstrained) and ALL names are
     * painted in a FINAL pass on top of the finished keyboard, so every
     * black key shows its label EVERY time, exactly like the reference
     * piano diagrams (C# D# F# G# A# always visible on both octaves). */
    val whiteLabel = TextStyle(fontSize = 28.sp, fontWeight = FontWeight.Bold)
    val blackLabel = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.Bold)
    val whiteFinger = TextStyle(fontSize = 26.sp, fontWeight = FontWeight.Bold)
    val blackFinger = TextStyle(fontSize = 24.sp, fontWeight = FontWeight.Bold)
    val texts = remember(model) {
        model.keys.map { k ->
            PianoTexts(
                label = measurer.measure(
                    k.label, if (k.white) whiteLabel else blackLabel,
                    softWrap = false, maxLines = 1,
                ),
                finger = k.finger?.let {
                    measurer.measure(
                        it.text, if (k.white) whiteFinger else blackFinger,
                        softWrap = false, maxLines = 1,
                    )
                },
            )
        }
    }

    val latest by rememberUpdatedState(model)
    val strum by rememberUpdatedState(onStrum)
    val pluck by rememberUpdatedState(onPluck)

    val input = if (onStrum == null && onPluck == null) Modifier else Modifier.pointerInput(Unit) {
        detectTapGestures { p ->
            val scale = size.width / latest.width
            val x = p.x / scale
            val y = p.y / scale
            // Black keys lie on top, so they are tested first.
            val hit = latest.keys.lastOrNull {
                val w = if (it.white) KEY_W else BLACK_W
                val h = if (it.white) WHITE_H else BLACK_H
                x >= it.x && x <= it.x + w && y <= h
            }
            val handler = pluck
            if (hit?.finger != null && handler != null) handler(hit.midi) else strum?.invoke()
        }
    }

    Canvas(
        modifier.aspectRatio(model.width / model.height)
            .clipToBounds()
            .semantics { contentDescription = voicing.label }
            .then(input)
    ) {
        val scale = size.width / model.width
        withTransform({ scale(scale, scale, Offset.Zero) }) {
            // Pass 1 — every key's body, edge and finger badge.
            model.keys.forEachIndexed { i, k ->
                val paint = paints[i]
                val badge = paint.badge.value
                if (k.white) {
                    val topLeft = Offset(k.x + 1.5f, -14f)
                    val keySize = Size(KEY_W - 3, WHITE_H + 14)
                    drawRoundRect(paint.fill.value, topLeft, keySize, CornerRadius(10f))
                    drawRoundRect(paint.edge.value, topLeft, keySize, CornerRadius(10f), style = Stroke(3f))
                    drawRoundRect(
                        Color(0xFF0E1A27).copy(alpha = badge),
                        Offset(k.cx - 25, WHITE_H - 112), Size(50f, 40f), CornerRadius(9f),
                    )
                } else {
                    val topLeft = Offset(k.x, -10f)
                    val keySize = Size(BLACK_W, BLACK_H + 10)
                    drawRoundRect(paint.fill.value, topLeft, keySize, CornerRadius(8f))
                    drawRoundRect(Color.Black, topLeft, keySize, CornerRadius(8f), style = Stroke(3f))
                    drawRoundRect(
                        Color(0xFFF1F3F5).copy(alpha = badge),
                        Offset(k.cx - 22, BLACK_H - 104), Size(44f, 36f), CornerRadius(8f),
                    )
                }
            }
            // Pass 2 — ALL text on top of the finished keyboard. A name can
            // never be painted over or skipped: pressed or not, every black
            // key carries its label (white bold, like the reference design).
            model.keys.forEachIndexed { i, k ->
                val paint = paints[i]
                val badge = paint.badge.value
                val t = texts[i]
                t.finger?.let {
                    val color = if (k.white) {
                        Color.White.copy(alpha = badge)
                    } else {
                        Color(0xFF111111).copy(alpha = badge)
                    }
                    drawCentered(it, k.cx, if (k.white) WHITE_H - 83 else BLACK_H - 77, color)
                }
                val labelColor = if (k.white) paint.label.value else Color.White
                drawCentered(t.label, k.cx, if (k.white) WHITE_H - 26 else BLACK_H - 30, labelColor)
            }
        }
    }
}

/** Draws a pre-laid-out [TextLayoutResult] horizontally centred on [x] with
 *  its baseline at [baseline], in view-box units. */
private fun DrawScope.drawCentered(layout: TextLayoutResult, x: Float, baseline: Float, color: Color) {
    drawText(layout, color, Offset(x - layout.size.width / 2f, baseline - layout.firstBaseline))
}
