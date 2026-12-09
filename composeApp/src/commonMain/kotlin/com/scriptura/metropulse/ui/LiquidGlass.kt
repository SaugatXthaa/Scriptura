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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.toIntSize
import com.scriptura.metropulse.core.ScBody

/* ── Liquid Glass design system (Apple iOS 26 "Liquid Glass") ────────────
 * Calibrated against sdegenaar/liquid_glass_widgets (GlassTabBar.bottom and
 * LiquidGlassSettings.ios27) and the App Store reference screenshots. The
 * signature iOS material is now REAL: the app content is recorded into a
 * GraphicsLayer every frame (Compose 1.7 GraphicsLayer API, works on
 * Android + iOS), and every `backdrop = true` glass surface draws a blurred
 * copy of that layer behind a translucent fill — genuine backdrop frost,
 * plus the specular rim gradient, top sheen sweep and lifted-lens indicator
 * for the chrome details. Glass surfaces that live INSIDE the recorded
 * content (cards, sheets, pills) stay on the translucent fallback material
 * so they can never sample themselves. */

/* ── backdrop frost machinery ──────────────────────────────────────────── */

/* Holds the two offscreen layers: `contentLayer` mirrors the app content
 * (recorded in App's root) and `frostLayer` is its blurred twin, drawn by
 * glass surfaces that opt in. */
class GlassBackdrop internal constructor(
    val contentLayer: GraphicsLayer,
    val frostLayer: GraphicsLayer,
) {
    /* Top-left of the recording node in root coordinates — glass surfaces
     * translate the frost by (contentOrigin - ownOrigin) so the blur lines
     * up with what sits behind them. */
    var contentOrigin by mutableStateOf(Offset.Zero)
    internal var blurPx by mutableStateOf(0f)
}

val LocalGlassBackdrop = compositionLocalOf<GlassBackdrop?> { null }

/* Create the backdrop pair. Call once at the app root, provide it through
 * LocalGlassBackdrop, and put the returned recorder modifier on the content
 * node (see App.kt). */
@Composable
fun rememberGlassBackdrop(blur: Dp = 25.dp): Pair<GlassBackdrop, Modifier> {
    val contentLayer = rememberGraphicsLayer()
    val frostLayer = rememberGraphicsLayer()
    val holder = remember(contentLayer, frostLayer) {
        GlassBackdrop(contentLayer, frostLayer)
    }
    val blurPx = with(androidx.compose.ui.platform.LocalDensity.current) { blur.toPx() }
    LaunchedEffect(blurPx) {
        holder.blurPx = blurPx
        frostLayer.renderEffect = BlurEffect(blurPx, blurPx, TileMode.Decal)
    }
    val recorder = Modifier.drawWithContent {
        // mirror the content, then snapshot that mirror into the frost layer
        holder.contentLayer.record(
            density = this,
            layoutDirection = layoutDirection,
            size = size.toIntSize(),
        ) { this@drawWithContent.drawContent() }
        holder.frostLayer.record(
            density = this,
            layoutDirection = layoutDirection,
            size = size.toIntSize(),
        ) { drawLayer(holder.contentLayer) }
        drawLayer(holder.contentLayer)
    }
    return holder to recorder
}

/* ── material tokens ───────────────────────────────────────────────────── */

private class GlassTokens(
    val fill: Color,
    val sheen: Brush,
    val rim: Brush,
    val lensFill: Color,
    val lensRim: Brush,
    val shadow: Color,
    val elevation: Dp,
)

/* iOS 27 dark: white @ 12% platter over the frost, crisp specular rim
 * (rimLight 1.15) lit from the bottom, tight floating shadow. */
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
            0.0f to Color(0x8CFFFFFF),
            0.22f to Color(0x1FFFFFFF),
            0.55f to Color(0x0DFFFFFF),
            1.0f to Color(0x33FFFFFF),
        )
    ),
    lensFill = Color(0x2EFFFFFF),
    lensRim = Brush.verticalGradient(listOf(Color(0x80FFFFFF), Color(0x1FFFFFFF))),
    shadow = Color(0x52000000),
    elevation = 16.dp,
)

/* iOS 27 light: #F8F8F8 @ ~55% over the frost, bright white rim
 * (rimLight 1.0), soft shadow (black @ 4%). */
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
    shadow = Color(0x1F000000),
    elevation = 8.dp,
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

/* ── GlassSurface — the base liquid-glass container ──────────────────────
 * `backdrop = true` draws the blurred content layer behind the fill (real
 * iOS-style frost). Only opt in for chrome that lives OUTSIDE the recorded
 * content node (tab bar, root dialogs); inner surfaces would frost
 * themselves. */

@Composable
fun GlassSurface(
    modifier: Modifier = Modifier,
    dark: Boolean = scColors().isDark,
    shape: Shape = RoundedCornerShape(20.dp),
    elevation: Dp = 0.dp,
    fillAlpha: Float = 1f,
    sheen: Boolean = true,
    backdrop: Boolean = false,
    content: @Composable BoxScope.() -> Unit,
) {
    val t = glassTokens(dark)
    val holder = if (backdrop) LocalGlassBackdrop.current else null
    var origin by remember { mutableStateOf(Offset.Zero) }
    Box(
        modifier
            .onGloballyPositioned { origin = it.positionInRoot() }
            .shadow(t.elevation * elevation.value / 22f, shape, clip = false)
            .clip(shape)
            .then(
                if (holder != null) Modifier.drawBehind {
                    // blurred copy of what sits behind this surface, in sync
                    val d = holder.contentOrigin - origin
                    translate(d.x, d.y) { drawLayer(holder.frostLayer) }
                } else Modifier
            )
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
 * "lens" pill (iOS 26 indicator). The capsule frosts the live content that
 * scrolls underneath it. */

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
            backdrop = true,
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
                                .padding(vertical = 3.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            tab.icon(
                                Modifier.size(22.dp),
                                if (sel) theme.primary else theme.mutedFg,
                            )
                            Text(
                                tab.label,
                                maxLines = 1,
                                overflow = TextOverflow.Visible,
                                style = TextStyle(
                                    fontFamily = ScBody,
                                    fontSize = 10.sp,
                                    fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Medium,
                                    color = if (sel) theme.primary else theme.mutedFg,
                                ),
                                modifier = Modifier.padding(top = 2.dp),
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
