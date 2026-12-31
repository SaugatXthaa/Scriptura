package com.scriptura.metropulse.core

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily

/* Scriptura app-wide design system — ported 1:1 from the web app's Tailwind
 * theme (index.css :root / .dark HSL tokens). Warm parchment surfaces, deep
 * navy ink, gold accent; Crimson Pro serif display + Inter body. */

data class ScripturaColors(
    val background: Color,
    val foreground: Color,
    val card: Color,
    val primary: Color,
    val primaryFg: Color,
    val secondary: Color,
    val muted: Color,
    val mutedFg: Color,
    val accent: Color,
    val border: Color,
    val isDark: Boolean,
)

/* LIGHT — the Music Theory section's white theme ("Warm Alabaster &
 * Champagne Parchment", MusicTheoryScreen.MT_LIGHT exact hexes), now the
 * WHOLE app's light mode (user: "use same white themes from the music
 * theory section for our white themes for whole apps and whole section").
 * Warm alabaster surfaces, near-black ink, champagne-gold primary/accent —
 * identical tokens in every tab so light mode looks like one screen. */
val SCRIPTURA_LIGHT = ScripturaColors(
    background = Color(0xFFF8F5EE),
    foreground = Color(0xFF18181B),
    card = Color(0xFFFFFDF9),
    primary = Color(0xFFD97706),
    primaryFg = Color(0xFFFFFFFF),
    secondary = Color(0xFFF1ECE1),
    muted = Color(0xFFF1ECE1),
    mutedFg = Color(0xFF64748B),
    accent = Color(0xFFD97706),
    border = Color(0xFFE4DCCB),
    isDark = false,
)

/* .dark — the theme the reference screenshots use */
val SCRIPTURA_DARK = ScripturaColors(
    background = Color(0xFF0B111E),
    foreground = Color(0xFFF3F1ED),
    card = Color(0xFF111827),
    primary = Color(0xFFDDA23C),
    primaryFg = Color(0xFF0B111E),
    secondary = Color(0xFF20283C),
    muted = Color(0xFF1B2232),
    mutedFg = Color(0xFF8F96A3),
    accent = Color(0xFFD99726),
    border = Color(0xFF242D42),
    isDark = true,
)

val LocalScriptura = staticCompositionLocalOf { SCRIPTURA_DARK }

/* The selected App Theme PALETTE ("cold" | "metal") — Settings' COLD BLUES /
 * METAL chips (web THEMES). Provided once at the App root so every screen's
 * scripturaTheme() call — and the tuner palette — follows the palette the
 * user picked (user: "settings theme is not working for any tabs, only
 * working for metronome — fix it to work for all tabs and settings and
 * options"). Default "cold" = the original navy family, unchanged. */
val LocalMetroPal = staticCompositionLocalOf { "cold" }

/* font-display: "Crimson Pro", Georgia, serif → system serif
 * font-body: "Inter", system-ui, sans-serif → system sans */
val ScDisplay: FontFamily = FontFamily.Serif
val ScBody: FontFamily = FontFamily.SansSerif

/* METAL — the steel-surface variants of the same palettes (web METAL theme:
 * neutral steel-gray surfaces instead of the navy/parchment blue tint). Only
 * the surface colors shift; ink, brand gold primary/accent and isDark are
 * shared, so every screen keeps its exact structure and contrast. */
val SCRIPTURA_METAL_DARK = SCRIPTURA_DARK.copy(
    background = Color(0xFF10151B),
    card = Color(0xFF181F27),
    secondary = Color(0xFF232B34),
    muted = Color(0xFF1C232B),
    border = Color(0xFF2A333D),
)

/* METAL light — the user asked for the SAME white theme everywhere
 * ("use same white themes from the music theory section … whole apps and
 * whole section"), so the METAL palette's light mode is now the identical
 * Warm Alabaster surfaces; the palette families stay distinguishable in
 * DARK mode only (the metronome dial + tuner keep their distinct accents). */
val SCRIPTURA_METAL_LIGHT = SCRIPTURA_LIGHT

/** User-selectable app theme: "dark" | "light" mode × "cold" | "metal"
 * palette. [pal] defaults to the App-root-provided [LocalMetroPal], so every
 * existing scripturaTheme(dark) call site follows the Settings palette with
 * zero per-screen changes. */
@Composable
@ReadOnlyComposable
fun scripturaTheme(dark: Boolean, pal: String? = null): ScripturaColors {
    val p = pal ?: LocalMetroPal.current
    return if (p == "metal") (if (dark) SCRIPTURA_METAL_DARK else SCRIPTURA_METAL_LIGHT)
    else (if (dark) SCRIPTURA_DARK else SCRIPTURA_LIGHT)
}
