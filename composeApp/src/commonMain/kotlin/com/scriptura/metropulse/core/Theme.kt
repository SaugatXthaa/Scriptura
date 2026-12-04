package com.scriptura.metropulse.core

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/* MetroPulse palettes — ported from the web app THEMES + METAL overrides.
 * Two palettes (COLD BLUES / METAL) × two modes (dark / light). */

data class MetroPalette(
    val bg: Color,
    val sheet: Color,
    val ink: Color,
    val dim: Color,
    val faint: Color,
    val acc: Color,
    val knobHi: Color,
    val knobLo: Color,
    val tick: Color,
)

private val COLD_DARK = MetroPalette(
    bg = Color(0xFF59699A), sheet = Color(0xFF4B5A88), ink = Color(0xFFFFFFFF),
    dim = Color(0xB3FFFFFF), faint = Color(0x59FFFFFF),
    acc = Color(0xFF8FE7F7), knobHi = Color(0xFF6878A6), knobLo = Color(0xFF4C5B8D),
    tick = Color(0x66FFFFFF),
)

private val COLD_LIGHT = MetroPalette(
    bg = Color(0xFFF2F3F7), sheet = Color(0xFFFFFFFF), ink = Color(0xFF3B4262),
    dim = Color(0x9E3B4262), faint = Color(0x4D3B4262),
    acc = Color(0xFF7B6FEA), knobHi = Color(0xFFFFFFFF), knobLo = Color(0xFFE2E4EF),
    tick = Color(0x4D3B4262),
)

private val METAL_DARK = MetroPalette(
    bg = Color(0xFF54606F), sheet = Color(0xFF47525F), ink = Color(0xFFFFFFFF),
    dim = Color(0xB3FFFFFF), faint = Color(0x59FFFFFF),
    acc = Color(0xFF8FE7F7), knobHi = Color(0xFF67737F), knobLo = Color(0xFF4B5663),
    tick = Color(0x66FFFFFF),
)

private val METAL_LIGHT = MetroPalette(
    bg = Color(0xFFECEEF1), sheet = Color(0xFFFFFFFF), ink = Color(0xFF454F5E),
    dim = Color(0x9E454F5E), faint = Color(0x4D454F5E),
    acc = Color(0xFF8FE7F7), knobHi = Color(0xFF67737F), knobLo = Color(0xFFDCE0E6),
    tick = Color(0x4D454F5E),
)

fun metroPalette(pal: String, theme: String): MetroPalette =
    if (pal == "metal") (if (theme == "light") METAL_LIGHT else METAL_DARK)
    else (if (theme == "light") COLD_LIGHT else COLD_DARK)

val LocalMetroPalette = staticCompositionLocalOf { COLD_DARK }

/* Tuner page palette (light, like the reference) */
object TunerColors {
    val pageBg = Color(0xFFECEDEF)
    val ink = Color(0xFF1B1F24)
    val titleInk = Color(0xFF111827)
    val pillBg = Color(0xFFFFFFFF)
    val gaugeStroke1 = Color(0xFFFAFAFA)
    val gaugeStroke2 = Color(0xFFFCFDFD)
    val gaugeStroke3 = Color(0xFFFFFFFF)
    val labelBright = Color(0xFFEFF1F3)
    val labelDim = Color(0xFFC7CCD2)
    val statusIdle = Color(0xFFA8ADB5)
    val statusOff = Color(0xFFFF8A66)
    val statusGood = Color(0xFF7CEFC8)
    val glowGood = Color(0xFF7CEFC8)
    val glowOff = Color(0xFFFF5A3C)
    val stringLabel = Color(0xFF9AA1A9)
    val pegBg = Color(0xFFFFFFFF)
    val pegInk = Color(0xFF1B1F24)
    val pegOn = Color(0xFFF05A3C)
    val pillTrack = Color(0xFFAFB4BB)
    val pillChip = Color(0xFFF7F7F8)
    val pillIdleText = Color(0xFF3F444B)
    val sheetBg = Color(0xFF101013)
    val sheetCard = Color(0xFF1C1C21)
    val sheetText = Color(0xFFE4E4E7)
    val sheetSub = Color(0xFFA1A1AA)
    val sheetHead = Color(0xFF71717A)
    val mint = Color(0xFF4ECDA2)
}
