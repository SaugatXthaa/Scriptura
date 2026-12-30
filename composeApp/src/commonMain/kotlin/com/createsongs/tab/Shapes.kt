package com.createsongs.tab

/*
 * A tiny drawing model. The same shapes are painted on screen by Compose and
 * into PDFs by Android and iOS, so both look the same.
 */

enum class Face { Sans, Mono, Serif }

sealed class Shape {
    /** [x] is the left edge, or the middle when [centered]; [y] is always the vertical middle. */
    data class Label(
        val x: Float,
        val y: Float,
        val text: String,
        val size: Float,
        val color: Long,
        val face: Face = Face.Sans,
        val bold: Boolean = false,
        val centered: Boolean = false,
    ) : Shape()

    /** A polyline; [points] is x0, y0, x1, y1, ... */
    data class Line(val points: List<Float>, val width: Float, val color: Long) : Shape()

    data class Box(
        val x: Float,
        val y: Float,
        val w: Float,
        val h: Float,
        val radius: Float,
        val color: Long,
    ) : Shape()
}

data class Page(val width: Float, val height: Float, val shapes: List<Shape>)

/** Width of a piece of text, provided by the platform that will draw it. */
fun interface Measure {
    fun width(text: String, size: Float, face: Face, bold: Boolean): Float
}

fun segment(x1: Float, y1: Float, x2: Float, y2: Float, width: Float, color: Long) =
    Shape.Line(listOf(x1, y1, x2, y2), width, color)

fun circle(x: Float, y: Float, r: Float, color: Long) = Shape.Box(x - r, y - r, r * 2, r * 2, r, color)
