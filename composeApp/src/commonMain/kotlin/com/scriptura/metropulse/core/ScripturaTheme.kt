package com.scriptura.metropulse.core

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

/* HSL(40 30% 97%) … exact hex conversions of the web tokens */
val SCRIPTURA_LIGHT = ScripturaColors(
    background = Color(0xFFFAF8F5),
    foreground = Color(0xFF0F1729),
    card = Color(0xFFFDFDFC),
    primary = Color(0xFF1F2B51),
    primaryFg = Color(0xFFFAF8F5),
    secondary = Color(0xFFF5EDE0),
    muted = Color(0xFFF3F1ED),
    mutedFg = Color(0xFF6A7181),
    accent = Color(0xFFD99726),
    border = Color(0xFFE7E2DA),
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

/* font-display: "Crimson Pro", Georgia, serif → system serif
 * font-body: "Inter", system-ui, sans-serif → system sans */
val ScDisplay: FontFamily = FontFamily.Serif
val ScBody: FontFamily = FontFamily.SansSerif

/** User-selectable app theme: "dark" | "light" | "system". */
fun scripturaTheme(dark: Boolean): ScripturaColors =
    if (dark) SCRIPTURA_DARK else SCRIPTURA_LIGHT
