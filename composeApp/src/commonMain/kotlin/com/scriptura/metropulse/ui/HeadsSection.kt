package com.scriptura.metropulse.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.scriptura.metropulse.ui.scColors
import com.scriptura.metropulse.core.tunerColors
import com.scriptura.metropulse.core.instrument
import com.scriptura.metropulse.core.pegLayout
import com.scriptura.metropulse.core.prettyNote
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/* The tuner gauge panel + the guitar-heads section (no box outline) — the
 * exact same design as TunerView.jsx / IMG_5907. The heads section doubles as
 * its own full page (nothing re-mounts, nothing can flicker when switching). */

/* Per-instrument headstock height caps (dp) — the calibrated "earlier" size
 * from the IMG_6254 reference: on a 393×852 phone the 6-string headstock
 * measures ~434pt tall and its string pegs ~50pt, which the 435 cap + the
 * 11.5% peg formula reproduce exactly. The 7-string, 12-string and ukulele
 * artworks get a LITTLE MORE LENGTH only (+35dp), never more width. */
private fun headCap(instKey: String): Double =
    if (instKey == "guitar7" || instKey == "guitar12" || instKey == "uke") 470.0 else 435.0

private const val GCX = 180.0
private const val GCY = 405.6

private fun gPol(a: Double, r: Double): Pair<Double, Double> {
    val rad = a * PI / 180.0
    return GCX + r * sin(rad) to GCY - r * cos(rad)
}

private fun gArcPath(a0: Double, a1: Double, r: Double, u: Float): Path {
    val steps = 24
    val p = Path()
    for (i in 0..steps) {
        val a = a0 + (a1 - a0) * i / steps
        val (x, y) = gPol(a, r)
        if (i == 0) p.moveTo(x.toFloat() * u, y.toFloat() * u) else p.lineTo(x.toFloat() * u, y.toFloat() * u)
    }
    return p
}

@Composable
fun TunerGauge(
    cents: Int?,
    inTune: Boolean,
    off: Boolean,
    freqText: String,
    statusText: String,
    statusFill: Color,
    stringLabel: String,
) {
    val textMeasurer = rememberTextMeasurer()
    // the gauge is a black instrument display in BOTH themes (reference) —
    // its internal palette never changes, so the light table is pinned here
    val gc = tunerColors(false)
    val needleDeg = if (cents == null) 0f else (cents.coerceIn(-50, 50) / 50.0 * 28.5).toFloat()
    val glowCol = if (inTune) gc.glowGood else gc.glowOff
    val domeTop = if (inTune) Color(0xFFC9F9E2) else Color(0xFFFFB49B)
    val domeBottom = if (inTune) Color(0xFF55D9A8) else Color(0xFFFF5A3C)

    Canvas(
        Modifier
            .fillMaxWidth()
            .height(174.dp)
    ) {
        val u = size.width / 360f

        // panel background + off/perfect tints
        drawRoundRect(
            Brush.radialGradient(
                colors = listOf(Color(0xFF2A2E2C), Color(0xFF171A18), Color(0xFF0B0D0C)),
                center = Offset(size.width / 2, size.height * 0.18f),
                radius = size.width,
            ),
            cornerRadius = CornerRadius(11f * u),
        )
        drawRoundRect(
            Brush.radialGradient(
                colors = listOf(Color(0xFF5C2A1C), Color(0xFF34190F), Color(0xFF120806)),
                center = Offset(size.width / 2, size.height * 0.18f),
                radius = size.width,
            ),
            cornerRadius = CornerRadius(11f * u),
            alpha = if (off) 1f else 0f,
        )
        drawRoundRect(
            Brush.radialGradient(
                colors = listOf(Color(0xFF3A6B4F), Color(0xFF224A31), Color(0xFF0D1B12)),
                center = Offset(size.width / 2, size.height * 0.18f),
                radius = size.width,
            ),
            cornerRadius = CornerRadius(11f * u),
            alpha = if (inTune) 1f else 0f,
        )
        drawRoundRect(
            Color(0xFF0A0A0A),
            topLeft = Offset(1.7f * u, 1.7f * u),
            size = Size(size.width - 3.4f * u, size.height - 3.4f * u),
            cornerRadius = CornerRadius(11f * u),
            style = Stroke(3.4f * u),
        )

        // -50..+50 labels riding above the arc
        for (c in listOf(-50, -25, 0, 25, 50)) {
            val (x, y) = gPol((c / 50.0) * 22.0, 379.0)
            val txt = if (c > 0) "+$c" else "$c"
            val style = TextStyle(
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (c == 0) gc.labelBright else gc.labelDim,
            )
            val layout = textMeasurer.measure(txt, style)
            drawText(layout, topLeft = Offset(x.toFloat() * u - layout.size.width / 2f, (y.toFloat() + 4f) * u - layout.size.height / 2f))
        }

        // tapered white arc (no ticks, no needle — reference design)
        drawPath(gArcPath(-28.5, 28.5, 340.0, u), gc.gaugeStroke1, style = Stroke(1.3f * u, cap = StrokeCap.Round))
        drawPath(gArcPath(-22.0, 22.0, 340.0, u), gc.gaugeStroke1, style = Stroke(2.2f * u, cap = StrokeCap.Round))
        drawPath(gArcPath(-15.0, 15.0, 340.0, u), gc.gaugeStroke2, style = Stroke(3.2f * u, cap = StrokeCap.Round))
        drawPath(gArcPath(-9.0, 9.0, 340.0, u), gc.gaugeStroke3, style = Stroke(4.2f * u, cap = StrokeCap.Round))

        // needle dome group, rotated around the far-below arc centre
        rotate(needleDeg, Offset(GCX.toFloat() * u, GCY.toFloat() * u)) {
            val vis = if (cents == null) 0f else 1f
            drawPath(gArcPath(-7.5, 7.5, 340.0, u), glowCol, style = Stroke(5f * u, cap = StrokeCap.Round), alpha = 0.4f * vis)
            drawPath(gArcPath(-7.5, 7.5, 340.0, u), glowCol, style = Stroke(3f * u, cap = StrokeCap.Round), alpha = 0.9f * vis)
            drawCircle(
                Brush.radialGradient(
                    listOf(glowCol.copy(alpha = 0.6f), glowCol.copy(alpha = 0f)),
                    center = Offset(180f * u, 64f * u),
                    radius = 11f * u,
                ),
                11f * u, Offset(180f * u, 64f * u), alpha = vis,
            )
            drawPath(
                Path().apply {
                    moveTo(170.5f * u, 66f * u)
                    cubicTo(170.5f * u, 58f * u, 174f * u, 52.5f * u, 180f * u, 52.5f * u)
                    cubicTo(186f * u, 52.5f * u, 189.5f * u, 58f * u, 189.5f * u, 66f * u)
                    close()
                },
                Brush.verticalGradient(listOf(domeTop, domeBottom), startY = 52.5f * u, endY = 66f * u),
                alpha = vis,
            )
        }

        // readouts
        val fL = textMeasurer.measure(freqText, TextStyle(fontSize = 20.5.sp, fontWeight = FontWeight.Bold, color = Color.White))
        drawText(fL, topLeft = Offset(size.width / 2 - fL.size.width / 2f, 98f * u - fL.size.height / 2f))
        val sL = textMeasurer.measure(statusText, TextStyle(fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.6.sp, color = statusFill))
        drawText(sL, topLeft = Offset(size.width / 2 - sL.size.width / 2f, 123f * u - sL.size.height / 2f))
        val stL = textMeasurer.measure(stringLabel, TextStyle(fontSize = 12.5.sp, letterSpacing = 2.sp, fontWeight = FontWeight.SemiBold, color = gc.stringLabel))
        drawText(stL, topLeft = Offset(size.width / 2 - stL.size.width / 2f, 143f * u - stL.size.height / 2f))

        val fb = textMeasurer.measure("♭", TextStyle(fontSize = 21.sp, color = Color(0xCCD8ECF0)))
        drawText(fb, topLeft = Offset(28f * u - fb.size.width / 2f, 141f * u - fb.size.height / 2f))
        val sh = textMeasurer.measure("♯", TextStyle(fontSize = 24.sp, color = Color(0xCCD8ECF0)))
        drawText(sh, topLeft = Offset(332f * u - sh.size.width / 2f, 142f * u - sh.size.height / 2f))
    }
}

private fun noteLetter(n: String): String =
    Regex("^[A-G][#b]?").find(n)?.value ?: n

fun headArtKey(instKey: String): String? = when (instKey) {
    "guitar6" -> "gibson_guitar_base"
    "bass4" -> "gibson_bass_base"
    else -> "head_" + instrument(instKey).head
}

/* ── guitar heads section: artwork + side string pegs, NO box outline ───── */

@Composable
fun HeadsSection(
    instKey: String,
    targets: List<String>,
    showIdx: Int?,
    onPegTap: (Int) -> Unit,
    fullPage: Boolean,
    onOpenFull: () -> Unit,
    onBackFromFull: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val artBaseKey = headArtKey(instKey)
    val aspect = if (artBaseKey != null) HeadImages.aspect(artBaseKey) else 0.55

    // theme-aware: heads section background / pegs follow the App Theme
    val dark = scColors().isDark
    val tc = tunerColors(dark)

    BoxWithConstraints(
        modifier.then(
            // status bar is padded at the App root — no extra inset here
            if (fullPage) Modifier.fillMaxSize().background(tc.pageBg)
            else Modifier.fillMaxWidth()
        ),
        // TOP-aligned right under the gauge with the SAME small gap as the
        // IMG_6254 reference: shrinking the artwork while bottom-pinning it
        // would open a hole between the gauge and the headstock. The neck
        // ends at the artwork bottom (cap height), just over the Manual/Auto
        // pill — the earlier calibrated layout. The expanded full page keeps
        // it centered in the whole stage.
        contentAlignment = if (fullPage) Alignment.Center else Alignment.TopCenter,
    ) {
        if (!fullPage) {
            // expand affordance — this very section becomes the full heads page
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 2.dp, end = 4.dp)
                    .size(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (dark) tc.pegBg.copy(alpha = 0.92f) else Color.White.copy(alpha = 0.78f))
                    .noRippleClickable { onOpenFull() },
                contentAlignment = Alignment.Center,
            ) { ExpandIcon(Modifier.size(17.dp), if (dark) tc.pegInk else Color(0xFF4B5563)) }
        } else {
            Box(
                Modifier
                    .align(Alignment.TopStart)
                    .padding(top = 8.dp, start = 10.dp)
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (dark) tc.pegBg.copy(alpha = 0.92f) else Color.White.copy(alpha = 0.92f))
                    .noRippleClickable { onBackFromFull() },
                contentAlignment = Alignment.Center,
            ) { BackArrowIcon(Modifier.size(20.dp), tc.titleInk) }
        }

        // fit artwork + pegs into the stage (same two-pass fitting as the web)
        val stageH = maxHeight.value.toDouble()
        val stageW = maxWidth.value.toDouble()
        val layout = pegLayout(instKey, targets.size)
        fun pegSzFor(hh: Double): Double {
            var ss = (hh * 0.115).coerceIn(30.0, 58.0)
            val all = layout.topsLeft + layout.topsRight
            for (j in 1 until all.size) {
                val gap = abs(all[j] - all[j - 1]) / 100.0 * hh
                if (gap > 10) ss = minOf(ss, (gap * 0.9).coerceAtLeast(22.0))
            }
            return ss
        }
        var s = pegSzFor(stageH)
        var h = stageH
        repeat(2) {
            // per-instrument cap = the calibrated "earlier" tuner-head size
            // (IMG_6254): 435dp for the 6-string/bass/uke look, +35dp of extra
            // LENGTH ONLY for the 7-string, 12-string and ukulele heads.
            // v1.13.0 dropped the cap and the artwork zoomed to fill the whole
            // stage (too big); v1.14 restored 540 which was STILL bigger than
            // the reference. Bottom-pinning is gone too — the artwork now sits
            // directly under the gauge at the reference distance.
            val maxH = ((stageW - 2 * (s + 9) - 8) / aspect).coerceAtLeast(120.0)
            h = minOf(stageH, headCap(instKey), maxH)
            s = pegSzFor(h)
        }
        val effArtH = h
        val effPeg = s
        val artW = effArtH * aspect

        Box(Modifier.height(effArtH.dp), contentAlignment = Alignment.Center) {
            val bmp = artBaseKey?.let { HeadImages.bitmap(it) }
            if (bmp != null) {
                Box(Modifier.height(effArtH.dp).width(artW.dp)) {
                    Image(bmp, null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                    if (instKey == "guitar6" || instKey == "bass4") {
                        val prefix = if (instKey == "guitar6") "gibson_guitar_" else "gibson_bass_"
                        targets.indices.forEach { i ->
                            val ov = HeadImages.bitmap(prefix + i)
                            if (ov != null) {
                                Image(
                                    ov, null,
                                    Modifier.fillMaxSize().alpha(if (showIdx == i) 1f else 0f),
                                    contentScale = ContentScale.Fit,
                                )
                            }
                        }
                    }
                }
            } else {
                DrawnHeadFallback(Modifier.height(effArtH.dp).width(artW.dp))
            }

            // side string pegs — white rounded squares, orange when active
            @Composable fun pegButton(idx: Int, isLeft: Boolean) {
                val note = targets.getOrNull(idx) ?: return
                val col = if (isLeft) layout.left else layout.right
                val j = col.indexOf(idx)
                if (j < 0) return
                val topPct = if (isLeft) layout.topsLeft.getOrNull(j) ?: 30.0 else layout.topsRight.getOrNull(j) ?: 30.0
                val on = showIdx == idx
                Box(
                    Modifier
                        .align(Alignment.TopStart)
                        .offset(
                            x = (if (isLeft) -(effPeg + 9) else artW + 9).dp,
                            y = (effArtH * topPct / 100.0 - effPeg / 2).dp,
                        )
                        .size(effPeg.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (on) tc.pegOn else tc.pegBg)
                        .noRippleClickable { onPegTap(idx) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        prettyNote(noteLetter(note)),
                        style = TextStyle(
                            fontSize = (effPeg * 0.35).sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (on) Color.White else tc.pegInk,
                        ),
                    )
                }
            }
            layout.left.forEach { pegButton(it, true) }
            layout.right.forEach { pegButton(it, false) }
        }
    }
}

/* drawn fallback headstock when generated artwork is missing */
@Composable
fun DrawnHeadFallback(modifier: Modifier) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val bodyW = w * 0.62f
        drawRoundRect(
            Color(0xFF101013),
            topLeft = Offset(w / 2 - bodyW / 2, 0f),
            size = Size(bodyW, h * 0.82f),
            cornerRadius = CornerRadius(bodyW * 0.3f),
        )
        for (side in 0..1) {
            for (i in 0..2) {
                val cx = w / 2 + (if (side == 0) -bodyW * 0.55f else bodyW * 0.55f)
                val cy = h * (0.22f + 0.18f * i)
                drawCircle(Color(0xFF3F3F46), w * 0.055f, Offset(cx, cy), style = Stroke(w * 0.012f))
            }
        }
    }
}
