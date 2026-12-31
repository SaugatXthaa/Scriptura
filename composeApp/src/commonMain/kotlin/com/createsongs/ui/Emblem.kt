package com.createsongs.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.Dp

/** The guitar emblem, drawn from the shapes of the SVG artwork. */
@Composable
fun Emblem(width: Dp) {
    val paths = remember { EMBLEM.map { PathParser().parsePathString(it.path).toPath() } }
    Canvas(Modifier.size(width)) {
        val zoom = size.width / 512f
        EMBLEM.forEachIndexed { i, shape ->
            val m = shape.matrix
            val matrix = Matrix()
            matrix[0, 0] = m[0] * zoom
            matrix[0, 1] = m[1] * zoom
            matrix[1, 0] = m[2] * zoom
            matrix[1, 1] = m[3] * zoom
            matrix[3, 0] = m[4] * zoom
            matrix[3, 1] = m[5] * zoom
            withTransform({ transform(matrix) }) {
                val path = paths[i]
                if (shape.gradient >= 0) {
                    val g = EMBLEM_GRADIENTS[shape.gradient]
                    val brush = Brush.linearGradient(
                        *g.stops.map { it.first to Color(it.second) }.toTypedArray(),
                        start = Offset(g.points[0], g.points[1]),
                        end = Offset(g.points[2], g.points[3]),
                    )
                    drawPath(path, brush)
                } else if (shape.fill != 0L) {
                    drawPath(path, Color(shape.fill))
                }
                if (shape.stroke != 0L) {
                    drawPath(
                        path,
                        Color(shape.stroke),
                        style = Stroke(
                            shape.width,
                            cap = if (shape.round) StrokeCap.Round else StrokeCap.Butt,
                            join = StrokeJoin.Round,
                            pathEffect = shape.dash?.let { PathEffect.dashPathEffect(it) },
                        ),
                    )
                }
            }
        }
    }
}
