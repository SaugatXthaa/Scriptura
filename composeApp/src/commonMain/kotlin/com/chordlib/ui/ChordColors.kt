package com.chordlib.ui

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import kotlin.concurrent.Volatile

/** Design tokens of the source stylesheet. Defaults are the source's dark theme; [LightChordColors] is new. */
data class ChordColors(
    val background: Color = Color(0xFF1C1D1F),
    val line: Color = Color(0xFF333436),
    val dim: Color = Color(0xFF7D7E80),
    val foreground: Color = Color.White,
    val accent: Color = Color(0xFF0FD88A),
    val onAccent: Color = Color(0xFF06241A),
    val button: Color = Color(0xFF4A4B4D),
    val pill: Color = Color(0xFF2A2B2D),
    val progressionChip: Color = Color(0xFFFF6B35),
    val card: Color = Color(0xFF26272A),
    val cycleButton: Color = Color(0xFF3A3B3E),
    val inactiveDot: Color = Color(0xFF77787A),
    val handOn: Color = Color(0xFF34353A),
    val board: Color = Color(0xFF444444),
    val fretLine: Color = Color(0xFF6A6556),
    val string: Color = Color(0xFFB5B5B5),
    val muted: Color = Color(0xFFA52A2A),
    val stringName: Color = Color(0xFF8F9093),
    val fretNumber: Color = Color(0xFF9A9A9A),
    val dotHidden: Color = Color(0xFF888888),
    val finger1: Color = Color(0xFFFFA733),
    val finger2: Color = Color(0xFFD94FDC),
    val finger3: Color = Color(0xFF21AEE6),
    val finger4: Color = Color(0xFFFF7043),
    val pianoPressed: Color = Color(0xFF3293DC),
    val pianoPressedEdge: Color = Color(0xFF2B7FC0),
    val nut: Color = Color.White,
    val pianoEdge: Color = Color(0xFFCFCFCF),
    val handFill: Color = Color.White,
) {
    fun finger(finger: Int): Color = when (finger) {
        1 -> finger1
        2 -> finger2
        3 -> finger3
        4 -> finger4
        else -> dotHidden
    }
}

/* LIGHT (user: "use same white themes from the music theory section for our
 * white themes for whole apps and whole section"): the library's light mode
 * now sits on the app-wide "Warm Alabaster" surfaces — bg #F8F5EE, card
 * #FFFDF9, lines/pills/hand chip from the MT_LIGHT border/pill/fret tints,
 * ink #18181B and dim ink #64748B. Accents, finger colors and the dark play
 * button stay the library's own. */
val LightChordColors = ChordColors(
    background = Color(0xFFF8F5EE),
    line = Color(0xFFE4DCCB),
    dim = Color(0xFF64748B),
    foreground = Color(0xFF18181B),
    accent = Color(0xFF0A7D51),
    onAccent = Color(0xFFFFFFFF),
    button = Color(0xFF3A3C40),
    pill = Color(0xFFF1ECE1),
    progressionChip = Color(0xFFC2460F),
    card = Color(0xFFFFFDF9),
    cycleButton = Color(0xFFF1ECE1),
    inactiveDot = Color(0xFFC9C2B2),
    handOn = Color(0xFFEFE8D8),
    board = Color(0xFFF1E7D0),
    fretLine = Color(0xFFB3A683),
    string = Color(0xFF6F7073),
    muted = Color(0xFFA52A2A),
    stringName = Color(0xFF64748B),
    fretNumber = Color(0xFF64748B),
    nut = Color(0xFF2A2B2E),
    pianoEdge = Color(0xFF9B9C98),
    handFill = Color(0xFF3A3C40),
)

val LocalChordColors = staticCompositionLocalOf { ChordColors() }

/** OTA hot-reload hooks for the chord library's look & motion. Defaults are
 *  the exact v1.48.0 values; the In-App OTA system may retune them at runtime
 *  (com.scriptura.metropulse.ota.applyOtaBundleToChords). */
object ChordThemeTuning {
    /** Master chord-change glide duration in ms (the built-in value is [Motion.GLIDE_MS] = 340). */
    @Volatile
    var glideMs: Int = 340

    /** Accent override applied to BOTH dark & light diagrams; null = the built-in accents. */
    var accentOverride by mutableStateOf<Color?>(null)
}

/** Replaces the built-in accent with the active OTA bundle's accent when one
 *  is set; otherwise returns the palette untouched. */
fun ChordColors.withOtaAccent(): ChordColors =
    ChordThemeTuning.accentOverride?.let { copy(accent = it) } ?: this

/** CSS transitions of the source. */
object Motion {
    val glide = CubicBezierEasing(0.3f, 0.8f, 0.25f, 1f)
    val ease = CubicBezierEasing(0.25f, 0.1f, 0.25f, 1f)
    const val GLIDE_MS = 340
    const val DOT_ALPHA_MS = 240
    const val FILL_MS = 250
    const val FADE_MS = 220
    const val STRIP_MS = 250

    /** true = as the web app: entering and leaving shapes travel from/to the top-left corner. false = fade in place. */
    const val FLY_FROM_ORIGIN = true
}
