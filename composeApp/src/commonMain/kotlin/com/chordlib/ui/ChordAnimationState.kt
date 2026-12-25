package com.chordlib.ui

import androidx.compose.animation.Animatable
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.snap
import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

private const val SLOTS = 6

private fun <T> glide() = tween<T>(ChordThemeTuning.glideMs, easing = Motion.glide)
private fun <T> ease(ms: Int) = tween<T>(ms, easing = Motion.ease)

/** One of six persistent dot slots, so dots glide between chords. */
class DotAnimation(initial: FretDot?, colors: ChordColors) {
    val x = Animatable(initial?.x ?: 0f)
    val y = Animatable(initial?.y ?: 0f)
    val scale = Animatable(if (initial != null) 1f else 0.3f)
    val alpha = Animatable(if (initial != null) 1f else 0f)
    val color = Animatable(colors.finger(initial?.finger ?: 0))
}

/**
 * Animated values of one fretboard. Retargeting continues from the current value, like a CSS transition.
 * [reducedMotion] snaps dots and barre, matching the source's prefers-reduced-motion rule.
 */
class ChordAnimationState(initial: FretModel, private val colors: ChordColors) {
    val dots = List(SLOTS) { DotAnimation(initial.dots.getOrNull(it), colors) }
    val barreX = Animatable(initial.barre?.x ?: 0f)
    val barreY = Animatable(initial.barre?.y ?: 0f)
    val barreWidth = Animatable(initial.barre?.width ?: 0f)
    val barreAlpha = Animatable(if (initial.barre != null) 1f else 0f)
    val nutAlpha = Animatable(if (initial.nut) 1f else 0f)
    val stringAlpha = initial.strings.map { Animatable(if (it.muted) 0f else 1f) }
    val muteAlpha = initial.strings.map { Animatable(if (it.muted) 0.6f else 0f) }

    /** Fret numbers cross-fade from [previousPosition] to [position] when the window shifts. */
    var previousPosition = initial.position
        private set
    var position = initial.position
        private set
    val windowProgress = Animatable(1f)

    suspend fun animateTo(model: FretModel, reducedMotion: Boolean = false) = coroutineScope {
        fun CoroutineScope.move(a: Animatable<Float, *>, target: Float, spec: AnimationSpec<Float>) {
            launch { a.animateTo(target, spec) }
        }
        val glideSpec: AnimationSpec<Float> = if (reducedMotion) snap() else glide()

        dots.forEachIndexed { k, slot ->
            val dot = model.dots.getOrNull(k)
            val wasHidden = slot.alpha.value == 0f
            when {
                dot != null && wasHidden && !Motion.FLY_FROM_ORIGIN -> {
                    slot.x.snapTo(dot.x)
                    slot.y.snapTo(dot.y)
                }
                dot != null -> {
                    move(slot.x, dot.x, glideSpec)
                    move(slot.y, dot.y, glideSpec)
                }
                Motion.FLY_FROM_ORIGIN -> {
                    move(slot.x, 0f, glideSpec)
                    move(slot.y, 0f, glideSpec)
                }
            }
            move(slot.scale, if (dot != null) 1f else 0.3f, glideSpec)
            move(slot.alpha, if (dot != null) 1f else 0f, if (reducedMotion) snap() else ease(Motion.DOT_ALPHA_MS))
            val color: Color = colors.finger(dot?.finger ?: 0)
            launch { slot.color.animateTo(color, ease(Motion.FILL_MS)) }
        }

        val barre = model.barre
        val barreHidden = barreAlpha.value == 0f
        if (barre != null) {
            if (barreHidden && !Motion.FLY_FROM_ORIGIN) {
                barreX.snapTo(barre.x)
                barreY.snapTo(barre.y)
                barreWidth.snapTo(barre.width)
            } else {
                move(barreX, barre.x, glideSpec)
                move(barreY, barre.y, glideSpec)
                // Entering bars have their full width at once; visible bars stretch.
                if (barreHidden) barreWidth.snapTo(barre.width) else move(barreWidth, barre.width, glideSpec)
            }
        } else if (Motion.FLY_FROM_ORIGIN) {
            move(barreX, 0f, glideSpec)
            move(barreY, 0f, glideSpec)
        }
        move(barreAlpha, if (barre != null) 1f else 0f, if (reducedMotion) snap() else ease(Motion.DOT_ALPHA_MS))

        move(nutAlpha, if (model.nut) 1f else 0f, ease(Motion.FADE_MS))
        model.strings.forEachIndexed { i, s ->
            move(stringAlpha[i], if (s.muted) 0f else 1f, ease(Motion.FADE_MS))
            move(muteAlpha[i], if (s.muted) 0.6f else 0f, ease(Motion.FADE_MS))
        }

        if (model.position != position) {
            previousPosition = position
            position = model.position
            windowProgress.snapTo(0f)
        }
        move(windowProgress, 1f, glideSpec)
    }
}
