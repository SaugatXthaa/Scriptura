package com.scriptura.metropulse.chords

/* Fretboard diagram geometry — line-faithful port of the chord library's
 * src/render/fretboardModel.ts (pure geometry, no drawing). */

import kotlin.math.abs
import kotlin.math.min

class FretString(val index: Int, val x: Float, val name: String, val muted: Boolean, val open: Boolean)
class FretDot(val x: Float, val y: Float, val finger: Int, val string: Int)
class FretBarrePos(val x: Float, val y: Float, val w: Float, val finger: Int)
class FretNumber(val y: Float, val text: Int)

class FretModel(
    val strings: List<FretString>,
    val nut: Boolean,
    val fretNumbers: List<FretNumber>,
    val barre: FretBarrePos?,
    val dots: List<FretDot>,
)

object FretGeo {
    const val L = 110f
    const val W = 460f
    const val T = 110f
    const val H = 645f
    const val VIEW_W = 600f
    const val VIEW_H = 780f
    const val DOT_R = 23f
}

val FRET_LINES = listOf(270f, 430f, 590f)

private fun rowY(r: Int): Float = 193f + r * 155f

fun fretModel(v: FretboardVoicing, names: List<String>, lh: Boolean): FretModel {
    val n = v.frets.size
    val xs = { i: Int -> FretGeo.L + 27f + ((if (lh) n - 1 - i else i) * (FretGeo.W - 54f)) / (n - 1) }
    val b = v.barre
    val strings = v.frets.mapIndexed { i, f ->
        FretString(i, xs(i), names.getOrElse(i) { "" }, f < 0, f == 0)
    }
    val dots = mutableListOf<FretDot>()
    v.frets.forEachIndexed { i, f ->
        if (f <= 0) return@forEachIndexed
        if (b != null && f == b.fret && i >= b.fromString && i <= b.toStr) return@forEachIndexed
        dots.add(FretDot(xs(i), rowY(f - v.position), v.fingers.getOrElse(i) { 0 }, i))
    }
    val barre = if (b != null) {
        val a = xs(b.fromString); val c = xs(b.toStr)
        FretBarrePos(min(a, c) - 24f, rowY(b.fret - v.position), abs(a - c) + 48f, b.finger)
    } else null
    return FretModel(
        strings = strings, nut = v.position == 1, dots = dots, barre = barre,
        fretNumbers = (0..3).map { r -> FretNumber(rowY(r) + 14f, v.position + r) },
    )
}