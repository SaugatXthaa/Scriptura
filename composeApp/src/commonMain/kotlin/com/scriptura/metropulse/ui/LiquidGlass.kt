package com.scriptura.metropulse.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import kotlin.time.TimeMark
import kotlin.time.TimeSource
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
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
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.toIntSize
import kotlin.math.roundToInt
import com.scriptura.metropulse.core.ScBody

/* ── Liquid Glass design system ──────────────────────────────────────────
 * The material is calibrated SAME-TO-SAME against MeeTube's glass engine
 * (github.com/yashoncode/meetube, mobile/src/stmobile/java/com/newtube/
 * mobile/ui/common/GlassView.java + GlassDrawable.java), which itself
 * follows Kyant's iOS-26 backdrop recipe:
 *   • dark tint   #121212 @ 40% (0x66121212) over a live backdrop frost;
 *   • light tint  0xD9F2F2F4 — the milky LIGHT_TINT of their page pills;
 *   • fine grain  ~4% noise (96px tile, alpha 10) over every glass;
 *   • specular rim — 1dp, lit from the top-left along a 45° normal:
 *     0x66FFFFFF → 0x14FFFFFF → 0x0AFFFFFF → 0x2EFFFFFF (light from above,
 *     a faint bounce at the bottom — their pre-API-33 rim shader);
 *   • picked chip  solid pill (dark theme 0xF2FFFFFF + black ink, light
 *     0xF21C1C1E + white ink) and a press sheen 0x3DFFFFFF→0x14FFFFFF with
 *     a 0x47FFFFFF hairline, fading in 90ms / out 380ms.
 * The app content is recorded into a GraphicsLayer every frame (Compose 1.7,
 * Android + iOS) and every `backdrop = true` glass surface draws a blurred
 * copy of that layer behind the tint — genuine backdrop frost. Glass
 * surfaces INSIDE the recorded content (cards, sheets, pills) stay on the
 * tint-only material so they can never sample themselves. */

/* ── backdrop frost machinery ──────────────────────────────────────────── */

/* Holds the two offscreen layers: `contentLayer` mirrors the app content
 * (recorded in App's root) and `frostLayer` is its blurred twin, drawn by
 * glass surfaces that opt in. */
class GlassBackdrop internal constructor(
    val contentLayer: GraphicsLayer,
    val frostLayer: GraphicsLayer,
) {
    /* Top-left of the recording node in root coordinates — glass surfaces
     * translate the frost so the blur lines up with what sits behind them. */
    var contentOrigin by mutableStateOf(Offset.Zero)
    internal var blurPx by mutableStateOf(0f)

    /* Live backdrop consumers (GlassSurface backdrop=true). The frost mirror
     * is only recorded while at least one consumer is mounted — with none,
     * the per-frame frost blit disappears entirely. */
    var consumers: Int = 0

    /* last frost refresh timestamp — the frosted blur cannot resolve
     * per-frame motion anyway, so it refreshes on a cadence instead of
     * every single frame */
    internal var lastFrost: TimeMark? = null

    /* ── CROPPED FROST WINDOW (v1.69.0 perf) ──────────────────────────────
     * The old pipeline blurred the FULL SCREEN: frostLayer recorded every
     * pixel of the app and the 25dp BlurEffect render effect processed all
     * of it every refresh — the single biggest GPU cost in the app and the
     * root cause of the ~30fps feel. The only backdrop consumer in the app
     * is the 58dp floating pill bar, so now every backdrop surface
     * registers its window below; the recorder records the frost layer
     * ONLY over the union of those windows (+ blur spill), i.e. a thin
     * strip (~5% of the pixels), and the blur render effect therefore
     * processes only that strip. Consumers align the cropped layer with
     * [frostWindow] (root coordinates) when drawing. */
    internal class Slot { val bounds = mutableStateOf(Rect.Zero) }
    internal val slots = mutableListOf<Slot>()
    internal var slotsVersion by mutableStateOf(0)

    /* The area the current frostLayer covers, in ROOT coordinates. Zero =
     * no frost recorded yet (consumers skip the layer draw). */
    var frostWindow by mutableStateOf(Rect.Zero)
        internal set

    internal fun newSlot(): Slot {
        val s = Slot()
        slots += s
        slotsVersion += 1
        return s
    }

    internal fun dropSlot(s: Slot) {
        slots.remove(s)
        slotsVersion += 1
    }

    /** Union of the registered consumer windows (root coords) or null. */
    internal fun consumersRootRect(): Rect? {
        var r = Rect.Zero
        var first = true
        for (s in slots) {
            val b = s.bounds.value
            if (b == Rect.Zero) continue
            // manual bounding box (Rect.union is not in every Compose
            // version this app builds against)
            r = if (first) b else Rect(
                left = minOf(r.left, b.left),
                top = minOf(r.top, b.top),
                right = maxOf(r.right, b.right),
                bottom = maxOf(r.bottom, b.bottom),
            )
            first = false
        }
        return if (first) null else r
    }
}

val LocalGlassBackdrop = compositionLocalOf<GlassBackdrop?> { null }

/* Frost refresh cadence: a blurred, tinted frost cannot resolve per-frame
 * motion, so re-recording it every frame was pure waste. 120ms (~8Hz) is
 * still visually identical behind the 40% tint + 25dp blur, and costs 2.4×
 * less than the old 50ms — on top of the cropped window (≈20× less blur
 * area) and the gated content mirror (≈2× less per-frame CPU). */
private const val FROST_REFRESH_MS = 120L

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
        /* v1.69.0 GATED MIRROR (user: "our app is too slow like 30 fps"):
         * the old recorder re-recorded the WHOLE app into contentLayer on
         * EVERY invalidated frame — the app paid every frame twice (once
         * into the layer, once from it) even though the frost copy only
         * needs fresh pixels at the refresh cadence. Now:
         *   • frost-refresh frames (~8Hz, consumers mounted): record the
         *     content layer, refresh the CROPPED frost window over the
         *     consumers, draw the layer;
         *   • every other frame: drawContent() directly — ONE draw, zero
         *     offscreen work. Static frames never reach this lambda at all.
         * Identical pixels either way. */
        val holder2 = holder
        val due = holder2.consumers > 0 &&
            (holder2.lastFrost == null ||
                holder2.lastFrost!!.elapsedNow().inWholeMilliseconds >= FROST_REFRESH_MS)
        // touching the registry keeps the recorder subscribed to consumer
        // add/remove + window moves even on non-refresh frames
        holder2.slotsVersion
        if (due) {
            holder2.contentLayer.record(
                density = this,
                layoutDirection = layoutDirection,
                size = size.toIntSize(),
            ) { this@drawWithContent.drawContent() }

            // frost = the consumers' union (+ blur spill), clamped to the
            // recorded content — a thin strip instead of the full screen
            val pad = holder2.blurPx * 2f
            val rootRect = holder2.consumersRootRect()
            if (rootRect != null) {
                val o = holder2.contentOrigin
                var left = rootRect.left - o.x - pad
                var top = rootRect.top - o.y - pad
                var right = rootRect.right - o.x + pad
                var bottom = rootRect.bottom - o.y + pad
                left = left.coerceAtLeast(0f); top = top.coerceAtLeast(0f)
                right = right.coerceAtMost(size.width); bottom = bottom.coerceAtMost(size.height)
                val w = right - left
                val h = bottom - top
                if (w >= 1f && h >= 1f) {
                    // store the window in ROOT coordinates (the space the
                    // consumers' positionInRoot origins live in) — the
                    // recorded layer itself is recorder-local
                    holder2.frostWindow =
                        Rect(o.x + left, o.y + top, o.x + right, o.y + bottom)
                    holder2.frostLayer.record(
                        density = this,
                        layoutDirection = layoutDirection,
                        size = IntSize(w.roundToInt(), h.roundToInt()),
                    ) {
                        translate(-left, -top) { drawLayer(holder2.contentLayer) }
                    }
                }
            }
            holder2.lastFrost = TimeSource.Monotonic.markNow()
            drawLayer(holder2.contentLayer)
        } else {
            drawContent()
        }
    }
    return holder to recorder
}

/* ── material tokens (MEETUBE numbers) ─────────────────────────────────── */

private class GlassTokens(
    val fill: Color,        // the platter tint over the frost
    val rim: Brush,         // 1dp specular rim
    val pickedFill: Color,  // the selected chip's solid pill
    val pickedInk: Color,   // ink on the picked pill
    val shadow: Color,
    val elevation: Dp,
)

/* Dark: #121212 @ 40% over the frost, the 45° specular rim, solid white
 * picked pill with black ink (MeeTube pickedPill / pickedInk, dark). */
private val GLASS_DARK = GlassTokens(
    fill = Color(0x66121212),
    rim = Brush.linearGradient(
        // light from above, a faint bounce at the bottom (45° fallback rim)
        colorStops = arrayOf(
            0.0f to Color(0x66FFFFFF),
            0.35f to Color(0x14FFFFFF),
            0.7f to Color(0x0AFFFFFF),
            1.0f to Color(0x2EFFFFFF),
        )
    ),
    pickedFill = Color(0xF2FFFFFF),
    pickedInk = Color(0xFF000000),
    shadow = Color(0x52000000),
    elevation = 16.dp,
)

/* Light: the milky LIGHT_TINT (0xD9F2F2F4) over the frost, a dark hairline
 * rim (0x1A000000), solid near-black picked pill with white ink. */
private val GLASS_LIGHT = GlassTokens(
    fill = Color(0xD9F2F2F4),
    rim = Brush.verticalGradient(listOf(Color(0x1A000000), Color(0x1A000000))),
    pickedFill = Color(0xF21C1C1E),
    pickedInk = Color(0xFFFFFFFF),
    shadow = Color(0x1F000000),
    elevation = 8.dp,
)

@Composable
private fun glassTokens(dark: Boolean): GlassTokens = if (dark) GLASS_DARK else GLASS_LIGHT

@Composable
fun isGlassDark(): Boolean = scColors().isDark

/* Rim brush — reusable for full-width glass strips (header) and sheets that
 * GlassSurface doesn't wrap. Dark: the 45° specular. Light: the hairline. */
@Composable
fun glassRimBrush(dark: Boolean = scColors().isDark): Brush = glassTokens(dark).rim

/* Translucent tint for full-width strips and page pills (MeeTube's
 * PAGE_TINT dark / LIGHT_TINT light), kept as a Brush for call sites. */
fun glassFillBrush(dark: Boolean): Brush = Brush.verticalGradient(
    if (dark) listOf(Color(0x66000000), Color(0x66000000))
    else listOf(Color(0xD9F2F2F4), Color(0xD9F2F2F4))
)

/* ── the ~4% grain (MeeTube noise(): 96px tile, alpha 10, grayscale) ───── */

private const val GRAIN_TILE = 96
private const val GRAIN_ALPHA = 10f / 255f

private val glassGrain: ImageBitmap by lazy {
    val bmp = ImageBitmap(GRAIN_TILE, GRAIN_TILE)
    val canvas = Canvas(bmp)
    val random = kotlin.random.Random(7)
    val buckets = Array(16) { mutableListOf<Offset>() }
    for (y in 0 until GRAIN_TILE) {
        for (x in 0 until GRAIN_TILE) {
            buckets[random.nextInt(16)].add(Offset(x.toFloat() + 0.5f, y.toFloat() + 0.5f))
        }
    }
    val paint = Paint()
    buckets.forEachIndexed { i, pts ->
        if (pts.isEmpty()) return@forEachIndexed
        val v = i * 17
        val gray = (v shl 16) or (v shl 8) or v
        paint.color = Color(0xFF000000.toInt() or gray)
        canvas.drawPoints(PointMode.Points, pts, paint)
    }
    bmp
}

private fun DrawScope.drawGrainTiles() {
    var y = 0
    while (y < size.height.toInt()) {
        var x = 0
        while (x < size.width.toInt()) {
            drawImage(
                glassGrain,
                srcOffset = IntOffset.Zero,
                srcSize = IntSize(GRAIN_TILE, GRAIN_TILE),
                dstOffset = IntOffset(x, y),
                dstSize = IntSize(GRAIN_TILE, GRAIN_TILE),
                alpha = GRAIN_ALPHA,
                filterQuality = FilterQuality.None,
            )
            x += GRAIN_TILE
        }
        y += GRAIN_TILE
    }
}

/* ── press sheen (MeeTube GlassDrawable.press) ───────────────────────────
 * Glass under a finger: a white sheen from the top and a light rim, fading
 * in fast (90ms) and out slowly (380ms), in place of a ripple. The corners
 * are pill-rounded (minDimension/2) — a match for tabs and chips alike. */
@Composable
private fun Modifier.glassPressSheen(interaction: MutableInteractionSource): Modifier {
    val pressed by interaction.collectIsPressedAsState()
    val a by animateFloatAsState(
        targetValue = if (pressed) 1f else 0f,
        animationSpec = tween(if (pressed) 90 else 380, easing = LinearEasing),
        label = "glassPress",
    )
    return this.drawWithContent {
        drawContent()
        if (a > 0f) {
            val r = CornerRadius(size.minDimension / 2f, size.minDimension / 2f)
            drawRoundRect(
                brush = Brush.verticalGradient(listOf(Color(0x3DFFFFFF), Color(0x14FFFFFF))),
                cornerRadius = r,
                alpha = a,
            )
            drawRoundRect(
                color = Color(0x47FFFFFF),
                style = Stroke(1.dp.toPx()),
                cornerRadius = r,
                alpha = a,
            )
        }
    }
}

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
    sheen: Boolean = false,
    backdrop: Boolean = false,
    content: @Composable BoxScope.() -> Unit,
) {
    val t = glassTokens(dark)
    val holder = if (backdrop) LocalGlassBackdrop.current else null
    var origin by remember { mutableStateOf(Offset.Zero) }
    // CROPPED FROST (v1.69.0): backdrop consumers register their window so
    // the root recorder records the frost layer only over the glass that
    // actually samples it — the blur render effect then processes that thin
    // strip instead of every pixel of the screen. Plain (backdrop=false)
    // surfaces skip the position tracking entirely: nothing reads their
    // origin, so the old per-layout positionInRoot write on every card was
    // pure overhead.
    val slot = remember(holder) { holder?.newSlot() }
    // register/unregister as a frost consumer so the root recorder skips
    // the frost blit entirely when no frosted surface is on screen
    androidx.compose.runtime.DisposableEffect(holder) {
        if (holder != null) holder.consumers += 1
        onDispose {
            if (holder != null) {
                holder.consumers -= 1
                slot?.let { holder.dropSlot(it) }
            }
        }
    }
    androidx.compose.runtime.DisposableEffect(holder) {
        onDispose { slot?.let { it.bounds.value = Rect.Zero } }
    }
    Box(
        modifier
            .then(
                if (holder != null) Modifier.onGloballyPositioned { coords ->
                    val p = coords.positionInRoot()
                    origin = p
                    slot?.bounds?.value =
                        Rect(p.x, p.y, p.x + coords.size.width, p.y + coords.size.height)
                } else Modifier
            )
            .shadow(t.elevation * elevation.value / 22f, shape, clip = false)
            .clip(shape)
            .then(
                if (holder != null) Modifier.drawBehind {
                    // blurred copy of what sits behind this surface: the
                    // frost layer covers holder.frostWindow (root coords) —
                    // place its top-left at that root point in local space
                    val w = holder.frostWindow
                    if (w != Rect.Zero) {
                        translate(w.left - origin.x, w.top - origin.y) {
                            drawLayer(holder.frostLayer)
                        }
                    }
                } else Modifier
            )
            .background(t.fill.copy(alpha = t.fill.alpha * fillAlpha))
            .drawBehind { drawGrainTiles() }
            .border(1.dp, t.rim, shape)
    ) {
        if (sheen) Box(Modifier.matchParentSize().background(t.rim))
        content()
    }
}

/* ── GlassTabBar — floating MeeTube-style bottom navigation ──────────────
 * 29dp-radius glass capsule, 58dp tall, floating 10dp from the side edges
 * and 4dp above the system nav bar; the selected tab sits on the solid
 * picked pill (dark theme: white pill + black ink; light: near-black pill
 * + white ink), every tab carries the press sheen. The capsule frosts the
 * live content that scrolls underneath it.
 * User request (IMG_6376): the pill is a LITTLE SMALLER (58dp) and a
 * LITTLE LOWER (4dp margin) than before (was 64dp / 8dp). */

data class GlassTab(val label: String, val icon: @Composable (Modifier, Color) -> Unit)

@Composable
fun GlassTabBar(
    tabs: List<GlassTab>,
    // v1.69.0 SPEED: a provider read HERE (inside the bar's composition)
    // instead of an Int computed in the App root — moving the highlight now
    // recomposes ONLY this small bar, never the whole App composable
    // (user: "fix the floating pill bar changing any sections stuck some
    // times and freezes")
    selectedProvider: () -> Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val dark = scColors().isDark
    val theme = scColors()
    val t = glassTokens(dark)
    val selected = selectedProvider()
    Box(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp)
            .navigationBarsPadding()
            .padding(bottom = 4.dp),
    ) {
        GlassSurface(
            modifier = Modifier.fillMaxWidth().height(58.dp),
            shape = RoundedCornerShape(29.dp),
            elevation = if (dark) 22.dp else 10.dp,
            backdrop = true,
        ) {
            Row(
                Modifier
                    .fillMaxSize()
                    .padding(horizontal = 4.dp, vertical = 4.dp),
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
                                    .background(t.pickedFill)
                            )
                        }
                        val press = remember { MutableInteractionSource() }
                        Column(
                            Modifier
                                .fillMaxSize()
                                .clip(RoundedCornerShape(24.dp))
                                .glassPressSheen(press)
                                .clickable(interactionSource = press, indication = null) { onSelect(i) }
                                .padding(vertical = 3.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            tab.icon(
                                Modifier.size(20.dp),
                                if (sel) t.pickedInk else theme.mutedFg,
                            )
                            Text(
                                tab.label,
                                maxLines = 1,
                                overflow = TextOverflow.Visible,
                                style = TextStyle(
                                    fontFamily = ScBody,
                                    fontSize = 9.5.sp,
                                    fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Medium,
                                    color = if (sel) t.pickedInk else theme.mutedFg,
                                ),
                                modifier = Modifier.padding(top = 1.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

/* ── GlassSegmented — glass track + solid picked chip ────────────────────
 * Used by the Guitar tool switcher (Tuner/Chords/Metronome), the tuner's
 * Manual|Auto pill and Settings toggles. MeeTube chip track: the same glass
 * platter, the picked option a solid pill with inverted ink, press sheen on
 * every option. */

@Composable
fun GlassSegmented(
    options: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 40.dp,
    fontSize: TextUnit = 13.sp,
    dark: Boolean = scColors().isDark,
    trackFillAlpha: Float = 1f,
) {
    val t = glassTokens(dark)
    val idleInk = if (dark) scColors().mutedFg else Color(0xFF3F444B)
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
                val press = remember { MutableInteractionSource() }
                Box(
                    Modifier
                        .weight(1f)
                        .height(height - 6.dp)
                        .clip(RoundedCornerShape(50))
                        .then(
                            if (sel) Modifier.background(t.pickedFill) else Modifier
                        )
                        .glassPressSheen(press)
                        .clickable(interactionSource = press, indication = null) { onSelect(i) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        option,
                        style = TextStyle(
                            fontFamily = ScBody,
                            fontSize = fontSize,
                            fontWeight = FontWeight.SemiBold,
                            color = if (sel) t.pickedInk else idleInk,
                        ),
                        maxLines = 1,
                    )
                }
            }
        }
    }
}
