package com.scriptura.metropulse.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.scriptura.metropulse.core.ScBody

/* ── Liquid Glass design system ──────────────────────────────────────────
 * Port of the iOS 26/27 "Liquid Glass" language calibrated by
 * sdegenaar/liquid_glass_widgets (GlassTabBar.bottom: 62dp bar / 32dp radius /
 * 24dp icons; LiquidGlassSettings.ios27: dark glass = white @ 12% with a
 * bright specular rim lit from the bottom, light glass = #F8F8F8 @ ~55% with
 * a white rim and a soft 10/7 shadow). Compose has no backdrop-refraction
 * shader in stable CMP, so this is the same "standard quality" fallback that
 * the library itself uses off-Impeller: translucent tinted fill + specular
 * rim gradient + top sheen sweep + lifted-lens indicator. Applied app-wide:
 * tab bar, cards, sheets, header, dialogs, segmented controls, pills. */

private class GlassTokens(
    val fill: Color,
    val sheen: Brush,
    val rim: Brush,
    val lensFill: Color,
    val lensRim: Brush,
    val shadow: Color,
    val elevation: Dp,
)

/* iOS 27 dark: white @ 12% platter, crisp specular rim (rimLight 1.15),
 * lit from the bottom; floating chrome carries a deep soft shadow. */
private val GLASS_DARK = GlassTokens(
    fill = Color(0x1FFFFFFF),
    sheen = Brush.verticalGradient(
        colorStops = arrayOf(
            0.0f to Color(0x1AFFFFFF),
            0.45f to Color(0x05FFFFFF),
            1.0f to Color(0x00FFFFFF),
        )
    ),
    rim = Brush.verticalGradient(
        colorStops = arrayOf(
            0.0f to Color(0x99FFFFFF),
            0.22f to Color(0x1FFFFFFF),
            0.55f to Color(0x0DFFFFFF),
            1.0f to Color(0x2EFFFFFF),
        )
    ),
    lensFill = Color(0x29FFFFFF),
    lensRim = Brush.verticalGradient(listOf(Color(0x80FFFFFF), Color(0x1FFFFFFF))),
    shadow = Color(0x73000000),
    elevation = 22.dp,
)

/* iOS 27 light: #F8F8F8 @ ~55%, bright white rim (rimLight 1.0), soft
 * 10/7 shadow (black @ 4%). */
private val GLASS_LIGHT = GlassTokens(
    fill = Color(0x8DF8F8F8),
    sheen = Brush.verticalGradient(
        colorStops = arrayOf(
            0.0f to Color(0x59FFFFFF),
            0.50f to Color(0x0FFFFFFF),
            1.0f to Color(0x00FFFFFF),
        )
    ),
    rim = Brush.verticalGradient(
        colorStops = arrayOf(
            0.0f to Color(0xFFFFFFFF),
            0.25f to Color(0x59FFFFFF),
            0.60f to Color(0x08000000),
            1.0f to Color(0x12000000),
        )
    ),
    lensFill = Color(0xB8FFFFFF),
    lensRim = Brush.verticalGradient(listOf(Color(0xFFFFFFFF), Color(0x66FFFFFF))),
    shadow = Color(0x1A000000),
    elevation = 10.dp,
)

@Composable
private fun glassTokens(dark: Boolean): GlassTokens = if (dark) GLASS_DARK else GLASS_LIGHT

@Composable
fun isGlassDark(): Boolean = scColors().isDark

/* Rim-light gradient (bright specular top edge → soft bottom) — reusable for
 * full-width glass strips (header) and sheets that GlassSurface doesn't wrap. */
@Composable
fun glassRimBrush(dark: Boolean = scColors().isDark): Brush = glassTokens(dark).rim

/* Translucent glass fill gradient for full-width surfaces. */
fun glassFillBrush(dark: Boolean): Brush = Brush.verticalGradient(
    if (dark) listOf(Color(0x26FFFFFF), Color(0x0FFFFFFF))
    else listOf(Color(0x9CF8F8F8), Color(0x8CF8F8F8))
)

/* ── GlassSurface — the base liquid-glass container ────────────────────── */

@Composable
fun GlassSurface(
    modifier: Modifier = Modifier,
    dark: Boolean = scColors().isDark,
    shape: Shape = RoundedCornerShape(20.dp),
    elevation: Dp = 0.dp,
    fillAlpha: Float = 1f,
    sheen: Boolean = true,
    content: @Composable BoxScope.() -> Unit,
) {
    val t = glassTokens(dark)
    Box(
        modifier
            .shadow(t.elevation * elevation.value / 22f, shape, clip = false)
            .clip(shape)
            .background(t.fill.copy(alpha = t.fill.alpha * fillAlpha))
            .border(1.dp, t.rim, shape)
    ) {
        if (sheen) Box(Modifier.matchParentSize().background(t.sheen))
        content()
    }
}

/* ── GlassTabBar — floating App-Store-style bottom navigation ────────────
 * 32dp-radius glass capsule, 64dp tall, floating 10dp from the side edges
 * and 8dp above the system nav bar; the selected tab sits on a lifted
 * "lens" pill (iOS 26 indicator). Content scrolls underneath the glass. */

data class GlassTab(val label: String, val icon: @Composable (Modifier, Color) -> Unit)

@Composable
fun GlassTabBar(
    tabs: List<GlassTab>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val dark = scColors().isDark
    val theme = scColors()
    val t = glassTokens(dark)
    Box(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp)
            .navigationBarsPadding()
            .padding(bottom = 8.dp),
    ) {
        GlassSurface(
            modifier = Modifier.fillMaxWidth().height(64.dp),
            shape = RoundedCornerShape(32.dp),
            elevation = if (dark) 22.dp else 10.dp,
        ) {
            Row(
                Modifier
                    .fillMaxSize()
                    .padding(horizontal = 5.dp, vertical = 5.dp),
            ) {
                tabs.forEachIndexed { i, tab ->
                    val sel = i == selected
                    Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                        if (sel) {
                            Box(
                                Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 2.dp)
                                    .clip(RoundedCornerShape(24.dp))
                                    .background(t.lensFill)
                                    .border(1.dp, t.lensRim, RoundedCornerShape(24.dp))
                            )
                        }
                        Column(
                            Modifier
                                .fillMaxSize()
                                .clip(RoundedCornerShape(24.dp))
                                .clickable { onSelect(i) }
                                .padding(vertical = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            tab.icon(
                                Modifier.size(21.dp),
                                if (sel) theme.primary else theme.mutedFg,
                            )
                            Text(
                                tab.label,
                                maxLines = 1,
                                overflow = TextOverflow.Visible,
                                style = TextStyle(
                                    fontFamily = ScBody,
                                    fontSize = 9.sp,
                                    fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Medium,
                                    color = if (sel) theme.primary else theme.mutedFg,
                                ),
                                modifier = Modifier.padding(top = 3.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

/* ── GlassSegmented — glass track + lifted lens chip ─────────────────────
 * Used by the Guitar tool switcher (Tuner/Chords/Metronome), the tuner's
 * Manual|Auto pill and Settings toggles. */

@Composable
fun GlassSegmented(
    options: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 40.dp,
    fontSize: TextUnit = 13.sp,
    dark: Boolean = scColors().isDark,
    activeColor: Color = if (dark) scColors().primary else Color(0xFF111118),
    idleColor: Color = if (dark) scColors().mutedFg else Color(0xFF3F444B),
    trackFillAlpha: Float = 1f,
) {
    val t = glassTokens(dark)
    GlassSurface(
        modifier = modifier,
        dark = dark,
        shape = RoundedCornerShape(50),
        fillAlpha = trackFillAlpha,
    ) {
        Row(
            Modifier.padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            options.forEachIndexed { i, option ->
                val sel = i == selected
                Box(
                    Modifier
                        .weight(1f)
                        .height(height - 6.dp)
                        .clip(RoundedCornerShape(50))
                        .then(
                            if (sel) Modifier
                                .background(t.lensFill)
                                .border(1.dp, t.lensRim, RoundedCornerShape(50))
                            else Modifier
                        )
                        .clickable { onSelect(i) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        option,
                        style = TextStyle(
                            fontFamily = ScBody,
                            fontSize = fontSize,
                            fontWeight = FontWeight.SemiBold,
                            color = if (sel) activeColor else idleColor,
                        ),
                        maxLines = 1,
                    )
                }
            }
        }
    }
}
