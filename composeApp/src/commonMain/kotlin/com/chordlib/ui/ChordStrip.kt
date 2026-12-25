package com.chordlib.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

private class StripMetrics(val width: Int, val centers: List<Float>, val widths: List<Int>) {
    fun offsetFor(index: Int) = width / 2f - centers[index]
}

/** Horizontal selector: the active item is centred; a drag only PANS the
 *  strip left/right (clamped to the item range, never selects — user
 *  request), a tap picks. */
@Composable
fun ChordStrip(
    items: List<String>,
    active: Int,
    onSelect: (Int) -> Unit,
    description: String,
    height: Int,
    modifier: Modifier = Modifier,
    item: @Composable (index: Int) -> Unit,
) {
    var metrics by remember(items) { mutableStateOf<StripMetrics?>(null) }
    val offset = remember(items) { Animatable(0f) }
    var placed by remember(items) { mutableStateOf(false) }
    var drag by remember { mutableFloatStateOf(0f) }
    val scope = rememberCoroutineScope()
    val currentActive by rememberUpdatedState(active)
    val select by rememberUpdatedState(onSelect)

    LaunchedEffect(metrics, active) {
        val m = metrics ?: return@LaunchedEffect
        if (active !in m.centers.indices) return@LaunchedEffect
        if (placed) offset.animateTo(m.offsetFor(active), tween(Motion.STRIP_MS, easing = Motion.ease))
        else {
            offset.snapTo(m.offsetFor(active))
            placed = true
        }
    }

    Layout(
        content = {
            items.forEachIndexed { i, label ->
                Box(
                    Modifier.height(height.dp).semantics(mergeDescendants = true) {
                        selected = i == active
                        contentDescription = label
                        onClick { onSelect(i); true }
                    },
                    contentAlignment = Alignment.Center,
                ) { item(i) }
            }
        },
        modifier = modifier.fillMaxWidth().height(height.dp).clipToBounds().pointerInput(items) {
            awaitEachGesture {
                val down = awaitFirstDown()
                var dx = 0f
                var moved = false
                while (true) {
                    val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                    // A parent took over (vertical scroll).
                    if (change.isConsumed) { drag = 0f; return@awaitEachGesture }
                    dx = change.position.x - down.position.x
                    if (abs(dx) > 6.dp.toPx()) moved = true
                    if (moved) { drag = dx; change.consume() }
                    if (!change.pressed) break
                }
                val m = metrics ?: return@awaitEachGesture
                if (!moved) {
                    val x = down.position.x - offset.value
                    val hit = m.centers.indices.firstOrNull { abs(m.centers[it] - x) <= m.widths[it] / 2f }
                    if (hit != null) {
                        select(hit)
                        // tapping the already-active item recentres it after a peek pan
                        if (hit == currentActive) {
                            scope.launch {
                                offset.animateTo(m.offsetFor(hit), tween(Motion.STRIP_MS, easing = Motion.ease))
                            }
                        }
                    }
                } else {
                    /* SLIDING IS SLIDING ONLY (user request: "when user slide
                     * these root notes and major/minors left and right don't
                     * select automatically, make it only slide left and
                     * right"): a drag pans the strip freely, clamped to the
                     * item range, and NEVER selects — the previous behaviour
                     * picked the item nearest the centre on release, so a mere
                     * slide switched the root note / chord type (retargeting
                     * the diagram and its animation) without a deliberate tap.
                     * Selection now comes ONLY from a tap. */
                    val released = (offset.value + dx)
                        .coerceIn(m.offsetFor(m.centers.lastIndex), m.offsetFor(0))
                    scope.launch {
                        offset.snapTo(released)
                        drag = 0f
                    }
                }
            }
        },
    ) { measurables, constraints ->
        val placeables = measurables.map { it.measure(Constraints(maxHeight = constraints.maxHeight)) }
        var x = 0
        val centers = placeables.map { p -> (x + p.width / 2f).also { x += p.width } }
        val widths = placeables.map { it.width }
        val old = metrics
        if (old == null || old.width != constraints.maxWidth || old.centers != centers) {
            metrics = StripMetrics(constraints.maxWidth, centers, widths)
        }
        layout(constraints.maxWidth, constraints.maxHeight) {
            val shift = if (placed) offset.value + drag else constraints.maxWidth / 2f - (centers.getOrNull(active) ?: 0f)
            var left = 0
            placeables.forEach { p ->
                p.place((left + shift).roundToInt(), 0)
                left += p.width
            }
        }
    }
}
