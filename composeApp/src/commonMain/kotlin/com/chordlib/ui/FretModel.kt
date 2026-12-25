package com.chordlib.ui

import com.chordlib.model.FretboardVoicing
import kotlin.math.abs

/** Geometry in the 600 x 780 view box of the source SVG. */
object Geo {
    const val LEFT = 110f
    const val WIDTH = 460f
    const val TOP = 110f
    const val HEIGHT = 645f
    const val VIEW_W = 600f
    const val VIEW_H = 780f
    const val DOT_R = 23f
    val FRET_LINES = listOf(270f, 430f, 590f)
    fun rowY(row: Int) = 193f + row * 155f
}

data class FretString(val x: Float, val name: String, val muted: Boolean, val open: Boolean)
data class FretDot(val x: Float, val y: Float, val finger: Int, val string: Int)
data class FretBarre(val x: Float, val y: Float, val width: Float)

data class FretModel(
    val strings: List<FretString>,
    val nut: Boolean,
    val position: Int,
    val barre: FretBarre?,
    val dots: List<FretDot>,
)

fun fretModel(v: FretboardVoicing, names: List<String>, leftHanded: Boolean): FretModel {
    val n = v.frets.size
    fun x(i: Int) = Geo.LEFT + 27 + ((if (leftHanded) n - 1 - i else i) * (Geo.WIDTH - 54)) / (n - 1)
    val b = v.barre
    val strings = v.frets.mapIndexed { i, f -> FretString(x(i), names.getOrElse(i) { "" }, f < 0, f == 0) }
    val dots = v.frets.mapIndexedNotNull { i, f ->
        val covered = b != null && f == b.fret && i >= b.fromString && i <= b.toString
        if (f <= 0 || covered) null else FretDot(x(i), Geo.rowY(f - v.position), v.fingers[i], i)
    }
    val barre = b?.let {
        val a = x(it.fromString)
        val c = x(it.toString)
        FretBarre(minOf(a, c) - 24, Geo.rowY(it.fret - v.position), abs(a - c) + 48)
    }
    return FretModel(strings, v.position == 1, v.position, barre, dots)
}
