package com.scriptura.metropulse.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.scriptura.metropulse.chords.ChordInstrumentId
import com.scriptura.metropulse.chords.ChordSound
import com.scriptura.metropulse.chords.ChordVoicing
import com.scriptura.metropulse.chords.FRET_CONFIG
import com.scriptura.metropulse.chords.FretGeo
import com.scriptura.metropulse.chords.FretModel
import com.scriptura.metropulse.chords.FretboardVoicing
import com.scriptura.metropulse.chords.FRET_LINES
import com.scriptura.metropulse.chords.INSTRUMENTS
import com.scriptura.metropulse.chords.PianoFinger
import com.scriptura.metropulse.chords.PianoKeyModel
import com.scriptura.metropulse.chords.PK
import com.scriptura.metropulse.chords.PATTERNS
import com.scriptura.metropulse.chords.PianoModel
import com.scriptura.metropulse.chords.PianoVoicing
import com.scriptura.metropulse.chords.QUALITY_KEYS
import com.scriptura.metropulse.chords.ROOT_NAMES
import com.scriptura.metropulse.chords.SHARP
import com.scriptura.metropulse.chords.FLAT
import com.scriptura.metropulse.chords.buildProgression
import com.scriptura.metropulse.chords.fretModel
import com.scriptura.metropulse.chords.getChord
import com.scriptura.metropulse.chords.notesToPlay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import com.scriptura.metropulse.chords.pianoModel
import com.scriptura.metropulse.chords.qualityLabel
import com.scriptura.metropulse.core.ScBody
import com.scriptura.metropulse.core.ScDisplay
import kotlinx.coroutines.flow.first
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

/* Chord library — full native port of the chord library zip's UI (App.tsx,
 * ChordPicker.tsx, Strip.tsx, the four diagrams, ProgressionView.tsx and
 * styles.css): instrument tabs, draggable centred root/type strips, a voicing
 * carousel with gliding finger dots, LH/RH mirror mode, ♯/♭ toggle, finger
 * numbers, speaker playback, and the Progressions view (keys, patterns, Play
 * Loop, per-card voicing cycle buttons). No web views — everything is Compose. */

private val ChordBg = Color(0xFF1C1D1F)
private val ChordLine = Color(0xFF333436)
private val ChordDim = Color(0xFF7D7E80)
private val ChordFg = Color(0xFFFFFFFF)
private val ChordOn = Color(0xFF0FD88A)
private val ChordBtn = Color(0xFF4A4B4D)
private val ChordTabBg = Color(0xFF2A2B2D)
private val ChordOnFg = Color(0xFF06241A)
private val ChordDotIdle = Color(0xFF77787A)
private val ChordCardBg = Color(0xFF26272A)
private val ChordChipOn = Color(0xFFFF6B35)
private val ChordHandOn = Color(0xFF34353A)
private val ChordCycBg = Color(0xFF3A3B3E)

// finger colours follow the GuitarTuna-style reference screens (render/fretboardModel.ts)
val ChordFingerColors = listOf(Color(0xFFFFA733), Color(0xFFD94FDC), Color(0xFF21AEE6), Color(0xFFFF7043))

// styles.css easing curves
private val GlideEase = CubicBezierEasing(0.3f, 0.8f, 0.25f, 1f)
private val EaseCss = CubicBezierEasing(0.25f, 0.1f, 0.25f, 1f)

@Composable
fun ChordsScreen(engine: com.scriptura.metropulse.audio.MetronomeEngine, full: Boolean = false, onToggleFull: () -> Unit = {}) {
    var view by remember { mutableStateOf("chords") }
    var instrument by remember { mutableStateOf(ChordInstrumentId.GUITAR) }
    var flat by remember { mutableStateOf(false) }
    var lh by remember { mutableStateOf(false) }
    var nums by remember { mutableStateOf(false) }
    val sound = remember { ChordSound() }
    /* Leaving the library (tab switch, view change) must release the audio
     * deterministically — the player owns an AVAudioEngine / AudioTracks and
     * a GC-collected-but-still-running engine fights the new one for the
     * output route, which is heard as glitches on the next strums. */
    DisposableEffect(Unit) { onDispose { sound.stop() } }

    Column(
        Modifier.fillMaxSize().background(ChordBg)
            // in full-screen the content scrolls UNDER the floating glass tab
            // bar, so the layout carries its own clearance (as before)
            .then(if (full) Modifier.padding(bottom = 100.dp) else Modifier),
    ) {
        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (view == "chords") {
                ChordPicker(instrument, { instrument = it }, flat, { flat = !flat }, lh, { lh = !lh }, nums, { nums = !nums }, sound, full, onToggleFull)
            } else {
                ProgressionView(instrument, { instrument = it }, flat, lh, nums, sound)
            }
        }
        // nav.views — the Chords / Progressions switcher
        Row(Modifier.fillMaxWidth().height(52.dp).border(1.dp, ChordLine, RectangleShape)) {
            Box(Modifier.weight(1f).fillMaxHeight().clickable { view = "chords" }, contentAlignment = Alignment.Center) {
                Text(
                    "Chords",
                    fontFamily = ScBody,
                    fontSize = 15.sp,
                    fontWeight = if (view == "chords") FontWeight.SemiBold else FontWeight.Normal,
                    color = if (view == "chords") ChordOn else ChordDim,
                )
            }
            Box(Modifier.weight(1f).fillMaxHeight().clickable { view = "progressions" }, contentAlignment = Alignment.Center) {
                Text(
                    "Progressions",
                    fontFamily = ScBody,
                    fontSize = 15.sp,
                    fontWeight = if (view == "progressions") FontWeight.SemiBold else FontWeight.Normal,
                    color = if (view == "progressions") ChordOn else ChordDim,
                )
            }
        }
    }
}

/* ── ChordPicker.tsx ──────────────────────────────────────────────────────── */

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChordPicker(
    instrument: ChordInstrumentId,
    onInstrument: (ChordInstrumentId) -> Unit,
    flat: Boolean, onFlat: () -> Unit,
    lh: Boolean, onLh: () -> Unit,
    showNumbers: Boolean, onNumbers: () -> Unit,
    sound: ChordSound,
    full: Boolean, onToggleFull: () -> Unit,
) {
    var root by remember { mutableIntStateOf(0) }
    var qualityKey by remember { mutableStateOf("maj") }
    var vi by remember { mutableIntStateOf(0) }

    val qualities = QUALITY_KEYS.getValue(instrument)
    val q = if (qualityKey in qualities) qualityKey else "maj"
    val chord = getChord(instrument, root, q)
    val n = chord.voicings.size
    val idx = if (n > 0) min(vi, n - 1) else 0
    val v = chord.voicings.getOrNull(idx)

    LaunchedEffect(instrument, root, q, idx) {
        if (v != null) sound.preload(instrument.name.lowercase(), notesToPlay(instrument, v))
    }

    val go = { d: Int -> if (n > 0) vi = (idx + d + n) % n }
    val play = { vv: ChordVoicing? -> if (vv != null) sound.play(instrument.name.lowercase(), notesToPlay(instrument, vv)) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        // header.top — grid 72 | 1fr | 72, height 56
        // full-screen: back arrow on the left; embedded: the zip's LH/RH toggle
        Row(Modifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically) {
            if (full) {
                Box(Modifier.width(72.dp).fillMaxHeight().clickable(onClick = onToggleFull).padding(start = 22.dp), contentAlignment = Alignment.CenterStart) {
                    Text("‹", fontFamily = ScBody, fontSize = 24.sp, color = ChordDim)
                }
            } else {
                Box(
                    Modifier.width(72.dp).fillMaxHeight()
                        .clickable(enabled = instrument != ChordInstrumentId.PIANO, onClick = onLh)
                        .padding(start = 22.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (instrument != ChordInstrumentId.PIANO) {
                        Text(if (lh) "LH" else "RH", fontFamily = ScBody, fontSize = 17.sp, color = ChordDim)
                    }
                }
            }
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                Text("Chord library", fontFamily = ScDisplay, fontSize = 20.sp, fontWeight = FontWeight.Medium, color = ChordFg)
            }
            Box(
                Modifier.width(72.dp).fillMaxHeight().clickable(onClick = onFlat).padding(end = 22.dp),
                contentAlignment = Alignment.CenterEnd,
            ) {
                Text(if (flat) "♯" else "♭", fontFamily = ScBody, fontSize = 26.sp, color = ChordFg)
            }
        }
        // tabs
        Row(Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            INSTRUMENTS.forEach { i ->
                val on = i == instrument
                Box(
                    Modifier.weight(1f).height(34.dp).clip(RoundedCornerShape(17.dp))
                        .background(if (on) ChordOn else ChordTabBg)
                        .clickable { onInstrument(i); vi = 0 },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        instrumentLabel(i),
                        fontFamily = ScBody,
                        fontSize = 15.sp,
                        fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (on) ChordOnFg else ChordDim,
                    )
                }
            }
        }
        // root strip — the active item is centred; drag or swipe to slide, tap to pick
        val rootItems = (if (flat) FLAT else SHARP).map { r ->
            (if (r.endsWith("b")) r.dropLast(1) + "♭" else r).replace("#", "♯")
        }
        Strip(items = rootItems, active = root, root = true, label = "Root note", onSelect = { i -> root = i; vi = 0 })
        Strip(
            items = qualities.map { qualityLabel(it) },
            active = qualities.indexOf(q).coerceAtLeast(0), root = false, label = "Chord type",
            onSelect = { i -> qualityKey = qualities[i]; vi = 0 },
        )
        // stage — diagram + voicing arrows + caption
        BoxWithConstraints(Modifier.fillMaxWidth().height(430.dp)) {
            val stageW = maxWidth
            val stageH = maxHeight
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                if (v == null) {
                    Text(
                        "No playable shape for this chord.",
                        fontFamily = ScBody, fontSize = 18.sp, color = ChordDim,
                        modifier = Modifier.padding(horizontal = 40.dp, vertical = 60.dp),
                    )
                } else if (v is PianoVoicing) {
                    val m = pianoModel(v, flat)
                    val vw = m.width
                    val vh = m.height
                    var w = stageW - 24.dp
                    var h = w * vh / vw
                    if (h > stageH - 40.dp) { h = stageH - 40.dp; w = h * vw / vh }
                    Box(Modifier.width(w).height(h), contentAlignment = Alignment.Center) {
                        PianoDiagram(voicing = v, flat = flat, modifier = Modifier.fillMaxSize())
                    }
                } else {
                    var w = (stageW * 0.88f).coerceAtMost(360.dp)
                    var h = w * FretGeo.VIEW_H / FretGeo.VIEW_W
                    if (h > stageH - 44.dp) { h = stageH - 44.dp; w = h * FretGeo.VIEW_W / FretGeo.VIEW_H }
                    Box(Modifier.width(w).height(h), contentAlignment = Alignment.Center) {
                        ChordFretboardDiagram(
                            voicing = v as FretboardVoicing,
                            strings = FRET_CONFIG.getValue(instrument).strings,
                            strokePx = FRET_CONFIG.getValue(instrument).strokePx,
                            lh = lh, showNumbers = showNumbers,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            }
            if (n > 1) {
                Text(
                    "‹", fontFamily = ScBody, fontSize = 34.sp, color = ChordDim,
                    modifier = Modifier.align(Alignment.BottomStart).padding(bottom = 4.dp)
                        .width(60.dp).height(34.dp).wrapContentSize(Alignment.Center).clickable { go(-1) },
                )
                Text(
                    "›", fontFamily = ScBody, fontSize = 34.sp, color = ChordDim,
                    modifier = Modifier.align(Alignment.BottomEnd).padding(bottom = 4.dp)
                        .width(60.dp).height(34.dp).wrapContentSize(Alignment.Center).clickable { go(1) },
                )
            }
            Text(
                if (v != null) "${voicingLabel(v)} • ${idx + 1} of $n" else "",
                fontFamily = ScBody, fontSize = 15.sp, color = ChordDim,
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 6.dp),
            )
        }
        // bar — speaker | dots | hand
        Row(
            Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, top = 6.dp, bottom = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.width(76.dp)) {
                Box(
                    Modifier.size(56.dp).clip(RoundedCornerShape(16.dp)).background(ChordBtn)
                        .clickable { play(v) },
                    contentAlignment = Alignment.Center,
                ) { SpeakerIcon() }
            }
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    repeat(n) { i ->
                        Box(
                            Modifier.size(if (n > 9) 12.dp else 18.dp).clip(CircleShape)
                                .background(if (i == idx) ChordFg else ChordDotIdle)
                                .clickable { vi = i },
                        )
                    }
                }
            }
            Box(Modifier.width(76.dp), contentAlignment = Alignment.CenterEnd) {
                Box(
                    Modifier.size(62.dp).clip(RoundedCornerShape(18.dp))
                        .background(if (showNumbers) ChordHandOn else Color.Transparent)
                        .clickable(onClick = onNumbers),
                    contentAlignment = Alignment.Center,
                ) { HandIcon() }
            }
        }
    }
}

fun instrumentLabel(i: ChordInstrumentId): String =
    if (i == ChordInstrumentId.PIANO) "Piano" else FRET_CONFIG.getValue(i).label

private fun voicingLabel(v: ChordVoicing): String = when (v) {
    is FretboardVoicing -> v.label
    is PianoVoicing -> v.label
    else -> ""
}

/* ── Strip.tsx — horizontal selector: the active item is centred; drag or swipe
 * to slide, tap to pick. Built on a LazyRow so the slide IS the platform scroll
 * gesture (always responsive, no custom pointer math that can strand the track
 * mid-list) and the entry state is deterministic: the strip opens centred on
 * the active item — root C, type Major — exactly like the reference app. ── */

@Composable
private fun Strip(items: List<String>, active: Int, root: Boolean, label: String, onSelect: (Int) -> Unit) {
    val listState = rememberLazyListState()
    var placed by remember(items) { mutableStateOf(false) }
    val last = items.lastIndex.coerceAtLeast(0)
    val activeSafe = active.coerceIn(0, last)
    val activeRef = rememberUpdatedState(activeSafe)
    val selectRef = rememberUpdatedState(onSelect)
    val density = androidx.compose.ui.platform.LocalDensity.current

    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val itemW = if (root) (maxWidth * 0.2f).coerceAtMost(96.dp) else androidx.compose.ui.unit.Dp.Unspecified
        val viewportPx = with(density) { maxWidth.toPx() }

        // scroll offset that centres item [index] in the viewport
        suspend fun centerOffset(index: Int): Int {
            val info = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == index }
            val w = info?.size?.toFloat()
                ?: with(density) { (if (itemW == androidx.compose.ui.unit.Dp.Unspecified) 96.dp else itemW).toPx() }
            return ((viewportPx - w) / 2f).roundToInt()
        }

        var programmatic by remember { mutableStateOf(false) }

        // entry: jump (no animation) so the strip OPENS centred on the active item
        LaunchedEffect(items) {
            if (!placed) {
                snapshotFlow { listState.layoutInfo.visibleItemsInfo }.first { it.isNotEmpty() }
                listState.scrollToItem(activeSafe, centerOffset(activeSafe))
                placed = true
            }
        }
        // active item changed (tap or drag settle): glide it to the centre — .strip .track transition .25s ease
        LaunchedEffect(placed, activeSafe) {
            if (placed) {
                programmatic = true
                try {
                    listState.animateScrollToItem(activeSafe, centerOffset(activeSafe))
                    // the item may have entered the viewport with an estimated width — settle exactly
                    val info = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == activeSafe }
                    if (info != null) {
                        val delta = info.offset - ((viewportPx - info.size) / 2f).roundToInt()
                        if (abs(delta) > 1) listState.animateScrollBy(delta.toFloat(), tween(250, easing = EaseCss))
                    }
                } finally {
                    programmatic = false
                }
            }
        }
        // drag settle: pick the item nearest the centre ONLY when a real USER
        // drag ends — Strip.tsx pointerup handler, 1:1. LazyListState reports
        // DragInteraction for finger drags only; the entry jump and the
        // active-item glide are PROGRAMMATIC scrolls and emit nothing, so they
        // can never leak a phantom select and flip the chord on their own (the
        // "it changes chords by itself when I open the section" bug: the old
        // isScrollInProgress collector also fired after programmatic glides,
        // and with an estimated-width first jump it picked the NEIGHBOUR item
        // and switched the chord with no touch at all). A fling keeps moving
        // after the finger lifts, so the pick waits for the scroll to settle
        // before choosing the item nearest the centre — the same moment the
        // web reference commits its pointerup choice. Taps keep going through
        // the item onClick; nothing selects itself, ever.
        LaunchedEffect(items) {
            listState.interactionSource.interactions.collect { interaction ->
                if (interaction is DragInteraction.Stop) {
                    if (listState.isScrollInProgress) {
                        snapshotFlow { listState.isScrollInProgress }.first { !it }
                    }
                    if (placed && !programmatic) {
                        val mid = viewportPx / 2f
                        val best = listState.layoutInfo.visibleItemsInfo
                            .minByOrNull { abs((it.offset + it.size / 2f) - mid) }?.index
                        if (best != null && best != activeRef.value) selectRef.value(best)
                    }
                }
            }
        }

        LazyRow(
            state = listState,
            modifier = Modifier
                .fillMaxWidth()
                .height(if (root) 68.dp else 62.dp)
                .border(1.dp, ChordLine, RectangleShape),
        ) {
            items(items.size) { i ->
                val on = i == activeSafe
                Box(
                    Modifier
                        .height((if (root) 67 else 61).dp)
                        .then(if (root) Modifier.width(itemW) else Modifier.padding(horizontal = 22.dp))
                        .clickable { onSelect(i) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        items[i],
                        fontFamily = ScBody,
                        fontSize = (if (root) 24 else 18).sp,
                        fontWeight = when {
                            root && on -> FontWeight.Bold
                            root -> FontWeight.Medium
                            on -> FontWeight.Medium
                            else -> FontWeight.Normal
                        },
                        color = if (on) ChordFg else ChordDim,
                    )
                }
            }
        }
    }
}

/* ── FretboardDiagram.tsx + render/fretboardModel.ts ─────────────────────── */

@Composable
internal fun ChordFretboardDiagram(
    voicing: FretboardVoicing,
    strings: List<String>,
    strokePx: Int,
    lh: Boolean,
    showNumbers: Boolean,
    modifier: Modifier = Modifier,
) {
    val measurer = rememberTextMeasurer()
    val m = remember(voicing.id, lh, strings, voicing.frets, voicing.position) { fretModel(voicing, strings, lh) }
    /* Stateless motion — the CSS-transition model from styles.css rendered
     * deterministically. THE SETTLE GUARANTEE (the recordings' real bug):
     * the glide/fade animations await the UI frame clock; when the clock is
     * blocked or the effect is cancelled mid-flight, the old code left the
     * progress stuck near 0 and the NEW chord's dots stayed invisible
     * forever ('chords not showing' on every instrument). Two hard
     * guarantees close that hole:
     *   1. withTimeoutOrNull + snapTo(1f): a stalled frame clock can delay
     *      the tween forever, but delay()-based timers are independent of
     *      the clock, so after ≤700 ms the progress is forced to 1 and the
     *      model snaps to its final state (the finally also runs on
     *      cancellation — a superseded animation settles instantly).
     *   2. drawFretboard paints every dot that exists in the CURRENT model
     *      at alpha 1 — visibility is never a function of animation
     *      progress. Worst case the dots pop instead of gliding; they can
     *      never be invisible, misplaced-forever or half-painted. */
    val prev = remember { mutableStateOf<FretModel?>(null) }
    val glide = remember { Animatable(1f) }
    val fade = remember { Animatable(1f) }
    LaunchedEffect(m, lh) {
        val p = prev.value
        if (p == null || p === m) {
            glide.snapTo(1f); fade.snapTo(1f); prev.value = m
        } else {
            glide.snapTo(0f); fade.snapTo(0f)
            try {
                launch {
                    withTimeoutOrNull(500) { fade.animateTo(1f, tween(220)) }
                    fade.snapTo(1f)
                }
                withTimeoutOrNull(700) { glide.animateTo(1f, tween(340, easing = GlideEase)) }
            } finally {
                glide.snapTo(1f); fade.snapTo(1f); prev.value = m
            }
        }
    }
    Canvas(modifier) {
        val s = size.width / FretGeo.VIEW_W
        // SVG viewBox overflow is hidden — clip the same way
        clipRect(0f, 0f, size.width, size.height) {
            drawFretboard(m, prev.value, glide.value, fade.value, strokePx, showNumbers, s, measurer)
        }
    }
}

private fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t

private fun DrawScope.drawFretboard(
    m: FretModel,
    p: FretModel?,
    g: Float,
    f: Float,
    strokePx: Int,
    showNumbers: Boolean,
    s: Float,
    measurer: androidx.compose.ui.text.TextMeasurer,
) {
    // board
    drawRoundRect(
        Color(0xFF444444),
        topLeft = Offset(FretGeo.L * s, FretGeo.T * s),
        size = Size(FretGeo.W * s, FretGeo.H * s),
        cornerRadius = CornerRadius(24f * s, 24f * s),
    )
    // fret lines
    FRET_LINES.forEach { y ->
        drawLine(
            Color(0xFF6A6556),
            Offset((FretGeo.L + 2f) * s, y * s), Offset((FretGeo.L + FretGeo.W - 2f) * s, y * s),
            4f * s,
        )
    }
    // strings + muted markers + names + x/o — .st/.mu fade opacity .22s
    m.strings.forEach { st ->
        val old = p?.strings?.getOrNull(st.index)
        val newLine = if (st.muted) 0f else 1f
        val oldLine = if (old != null) (if (old.muted) 0f else 1f) else newLine
        val a = lerp(oldLine, newLine, f)
        if (a > 0.01f) {
            drawLine(
                Color(0xFFB5B5B5).copy(alpha = a),
                Offset(st.x * s, FretGeo.T * s), Offset(st.x * s, (FretGeo.T + FretGeo.H - 4f) * s),
                strokePx * s,
            )
        }
        val newMu = if (st.muted) 0.6f else 0f
        val oldMu = if (old != null) (if (old.muted) 0.6f else 0f) else newMu
        val ma = lerp(oldMu, newMu, f)
        if (ma > 0.01f) {
            drawRect(
                Color(0xFFA52A2A).copy(alpha = ma),
                topLeft = Offset((st.x - 8f) * s, FretGeo.T * s),
                size = Size(16f * s, (FretGeo.H - 4f) * s),
            )
        }
        drawTextC(measurer, st.name, st.x * s, 54f * s, 30f * s, FontWeight.Medium, Color(0xFF8F9093), center = true)
        val marker = if (st.muted) "x" else if (st.open) "o" else ""
        if (marker.isNotEmpty()) drawTextC(measurer, marker, st.x * s, 98f * s, 34f * s, FontWeight.Normal, ChordFg, center = true)
    }
    // nut — .nut fade opacity .22s
    val nutA = lerp(if (p?.nut == true) 1f else 0f, if (m.nut) 1f else 0f, f)
    if (nutA > 0.01f) {
        drawRoundRect(
            ChordFg.copy(alpha = nutA),
            topLeft = Offset((FretGeo.L + 14f) * s, FretGeo.T * s),
            size = Size((FretGeo.W - 28f) * s, 30f * s),
            cornerRadius = CornerRadius(8f * s, 8f * s),
        )
    }
    // barre pill — glides between chords like the dots; the CURRENT barre is
    // always painted at alpha 1 (visibility never depends on the animation)
    val b = m.barre
    val ob = p?.barre
    if (b != null || ob != null) {
        val from = ob ?: b
        val to = b ?: ob
        val x = lerp(from!!.x, to!!.x, g)
        val y = lerp(from.y, to.y, g)
        val w = lerp(from.w, to.w, g)
        val a = if (b != null) 1f else 1f - g
        if (a > 0.01f) {
            translate(x * s, y * s) {
                drawRoundRect(
                    /* FINGER_COLORS[1] — the zip keys colours by FINGER NUMBER,
                     * so finger 1 = #ffa733 orange; our list is finger-1-zero-
                     * based, hence [0] (using [1] painted the barre magenta) */
                    ChordFingerColors[0].copy(alpha = a),
                    topLeft = Offset(0f, -23f * s),
                    size = Size(w * s, 46f * s),
                    cornerRadius = CornerRadius(23f * s, 23f * s),
                )
                if (showNumbers && b != null) drawTextC(measurer, "1", (w / 2f) * s, 10f * s, 30f * s, FontWeight.Bold, Color(0xFF1C1D1F), center = true)
            }
        }
    }
    // six persistent dot slots — dots glide between chords like the reference's
    // CSS transform transition. Visibility is NOT animated: every dot of the
    // CURRENT model is painted at alpha 1 at all times (a mid-flight stall or
    // a cancelled animation can then only snap positions — never hide chords).
    // A dot that existed only in the previous model is drawn as a ghost that
    // fades out with the glide progress — purely cosmetic.
    for (k in 0..5) {
        val c = m.dots.getOrNull(k)
        val o = p?.dots?.getOrNull(k)
        if (c == null && o == null) continue
        val from = o ?: c
        val to = c ?: o
        val x = lerp(from!!.x, to!!.x, g)
        val y = lerp(from.y, to.y, g)
        val current = c != null
        val a = if (current) 1f else 1f - g
        if (a <= 0.01f) continue
        val sc = when {
            current && o == null -> 0.6f + 0.4f * g   // appearing: quick pop-in, never faint
            !current -> 1f - 0.7f * g                 // leaving: shrink as the ghost fades
            else -> 1f
        }
        val finger = to.finger
        val color = if (finger in 1..4) ChordFingerColors[finger - 1] else Color(0xFF888888)
        translate(x * s, y * s) {
            scale(sc, sc, pivot = Offset.Zero) {
                drawCircle(color.copy(alpha = a), FretGeo.DOT_R * s)
                if (showNumbers && c != null) {
                    drawTextC(measurer, c.finger.toString(), 0f, 10f * s, 30f * s, FontWeight.Bold, Color(0xFF1C1D1F), center = true)
                }
            }
        }
    }
    // fret numbers (centred on x=62, like the SVG's textAnchor=middle — instant, no transition)
    m.fretNumbers.forEach { fn ->
        drawTextC(measurer, fn.text.toString(), 62f * s, fn.y * s, 40f * s, FontWeight.Normal, Color(0xFF9A9A9A), center = true)
    }
}

/** SVG-style text: [x] is the horizontal centre (or left edge), [y] the alphabetic baseline. */
private fun DrawScope.drawTextC(
    measurer: androidx.compose.ui.text.TextMeasurer,
    text: String,
    x: Float,
    yBaseline: Float,
    fontSizePx: Float,
    weight: FontWeight,
    color: Color,
    center: Boolean,
) {
    val layout = measurer.measure(
        text,
        TextStyle(fontSize = fontSizePx.toSp(), fontWeight = weight, fontFamily = ScBody),
    )
    val left = if (center) x - layout.size.width / 2f else x
    drawText(layout, color, topLeft = Offset(left, yBaseline - layout.size.height * 0.8f))
}

/* ── PianoDiagram.tsx + render/pianoModel.ts ─────────────────────────────── */

@Composable
private fun PianoDiagram(voicing: PianoVoicing, flat: Boolean, modifier: Modifier = Modifier) {
    val measurer = rememberTextMeasurer()
    val m = remember(voicing.id, flat) { pianoModel(voicing, flat) }
    /* Stateless motion for the keyboard — styles.css svg.pk transitions:
     * rect/text fill+stroke glide over .25s ease and the .bd finger badge
     * fades over .22s on every chord PROP change (a user tap on the strips,
     * a voicing cycle, an instrument/key switch). The reference never moves
     * the keys on its own — and neither do we: only these user-driven model
     * changes animate. Same stateless model as the fretboard above: the
     * canvas always draws the CURRENT model and interpolates the colours
     * from the previous one, so a cancelled or missed animation can never
     * leave a key stuck in the wrong colour. */
    val prev = remember { mutableStateOf<PianoModel?>(null) }
    val tint = remember { Animatable(1f) }
    val badge = remember { Animatable(1f) }
    /* Same settle guarantee as the fretboard: a stalled or cancelled
     * animation can never leave the keyboard between two states — the
     * finally snaps the transition to its end and repaints. */
    LaunchedEffect(m) {
        val p0 = prev.value
        if (p0 == null || p0 === m) {
            tint.snapTo(1f); badge.snapTo(1f); prev.value = m
        } else {
            tint.snapTo(0f); badge.snapTo(0f)
            try {
                launch {
                    withTimeoutOrNull(500) { badge.animateTo(1f, tween(220, easing = EaseCss)) }
                    badge.snapTo(1f)
                }
                withTimeoutOrNull(600) { tint.animateTo(1f, tween(250, easing = EaseCss)) }
            } finally {
                tint.snapTo(1f); badge.snapTo(1f); prev.value = m
            }
        }
    }
    Canvas(modifier) {
        val s = min(size.width / m.width, size.height / m.height)
        val w = m.width * s
        val h = m.height * s
        val ox = (size.width - w) / 2f
        val oy = (size.height - h) / 2f
        translate(ox, oy) {
            clipRect(0f, 0f, w, h) {
                drawPiano(m, prev.value, tint.value, badge.value, s, measurer)
            }
        }
    }
}

/* The keyboard artwork, 1:1 from PianoDiagram.tsx (viewBox units × s). The
 * pressed-key colours and the .bd finger badge interpolate from the previous
 * model — p == null (first draw) means "no previous chord, draw final state
 * immediately", exactly like the web where the first mount has no transition. */
private fun DrawScope.drawPiano(
    m: PianoModel,
    p: PianoModel?,
    t: Float,
    b: Float,
    s: Float,
    measurer: androidx.compose.ui.text.TextMeasurer,
) {
    val blue = Color(0xFF3293DC)
    val blueStroke = Color(0xFF2B7FC0)
    val whiteStroke = Color(0xFFCFCFCF)
    val wasPressed = HashMap<Int, Boolean>()
    p?.keys?.forEach { k -> wasPressed[k.midi] = k.pressed }
    fun was(k: PianoKeyModel): Boolean = if (p == null) k.pressed else (wasPressed[k.midi] ?: false)
    fun fingerText(f: PianoFinger?, cx: Float, y: Float, sizePx: Float, color: Color) {
        val txt = when (f) {
            is PianoFinger.L -> "L"
            is PianoFinger.F -> f.n.toString()
            else -> return
        }
        drawTextC(measurer, txt, cx * s, y * s, sizePx * s, FontWeight.Bold, color, center = true)
    }
    m.keys.forEach { k ->
        if (k.white) {
            val fill = lerp(if (was(k)) blue else Color(0xFFFFFFFF), if (k.pressed) blue else Color(0xFFFFFFFF), t)
            val stroke = lerp(if (was(k)) blueStroke else whiteStroke, if (k.pressed) blueStroke else whiteStroke, t)
            drawRoundRect(
                fill,
                topLeft = Offset((k.x + 1.5f) * s, -14f * s),
                size = Size((PK.KW - 3f) * s, (PK.WH + 14f) * s),
                cornerRadius = CornerRadius(10f * s, 10f * s),
            )
            drawRoundRect(
                stroke,
                topLeft = Offset((k.x + 1.5f) * s, -14f * s),
                size = Size((PK.KW - 3f) * s, (PK.WH + 14f) * s),
                cornerRadius = CornerRadius(10f * s, 10f * s),
                style = Stroke(3f * s),
            )
            // .bd finger badge — opacity .22s
            val ba = lerp(if (was(k)) 1f else 0f, if (k.pressed) 1f else 0f, b)
            if (ba > 0.01f) {
                drawRoundRect(
                    Color(0xFF0E1A27).copy(alpha = ba),
                    topLeft = Offset((k.cx - 25f) * s, (PK.WH - 112f) * s),
                    size = Size(50f * s, 40f * s),
                    cornerRadius = CornerRadius(9f * s, 9f * s),
                )
                fingerText(k.finger, k.cx, PK.WH - 83f, 26f, ChordFg.copy(alpha = ba))
            }
            drawTextC(measurer, k.label, k.cx * s, (PK.WH - 26f) * s, 28f * s, FontWeight.Bold, lerp(if (was(k)) ChordFg else Color(0xFF333333), if (k.pressed) ChordFg else Color(0xFF333333), t), center = true)
        } else {
            drawRoundRect(
                lerp(if (was(k)) blue else Color(0xFF141414), if (k.pressed) blue else Color(0xFF141414), t),
                topLeft = Offset(k.x * s, -10f * s),
                size = Size(PK.BW * s, (PK.BH + 10f) * s),
                cornerRadius = CornerRadius(8f * s, 8f * s),
            )
            drawRoundRect(
                Color(0xFF000000),
                topLeft = Offset(k.x * s, -10f * s),
                size = Size(PK.BW * s, (PK.BH + 10f) * s),
                cornerRadius = CornerRadius(8f * s, 8f * s),
                style = Stroke(3f * s),
            )
            // .bd finger badge — opacity .22s
            val ba = lerp(if (was(k)) 1f else 0f, if (k.pressed) 1f else 0f, b)
            if (ba > 0.01f) {
                drawRoundRect(
                    Color(0xFFF1F3F5).copy(alpha = ba),
                    topLeft = Offset((k.cx - 22f) * s, (PK.BH - 104f) * s),
                    size = Size(44f * s, 36f * s),
                    cornerRadius = CornerRadius(8f * s, 8f * s),
                )
                fingerText(k.finger, k.cx, PK.BH - 77f, 24f, Color(0xFF111111).copy(alpha = ba))
            }
            drawTextC(measurer, k.label, k.cx * s, (PK.BH - 30f) * s, 22f * s, FontWeight.Bold, ChordFg, center = true)
        }
    }
}

/* ── ProgressionView.tsx ─────────────────────────────────────────────────── */

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProgressionView(
    instrument: ChordInstrumentId,
    onInstrument: (ChordInstrumentId) -> Unit,
    flat: Boolean, lh: Boolean, showNumbers: Boolean,
    sound: ChordSound,
) {
    var keyPc by remember { mutableIntStateOf(0) }
    var pattern by remember { mutableStateOf(PATTERNS[0].id) }
    var indices by remember { mutableStateOf<List<Int>>(emptyList()) }
    var open by remember { mutableStateOf<Int?>(null) }
    var playing by remember { mutableStateOf(false) }
    var active by remember { mutableIntStateOf(-1) }

    val prog = remember(instrument, keyPc, pattern, indices) { buildProgression(instrument, keyPc, pattern, indices) }
    val progState = rememberUpdatedState(prog)

    // fresh pattern / key clears the voicing cycle and the expanded card
    LaunchedEffect(instrument, keyPc, pattern) { indices = emptyList(); open = null }
    // preload every chord of the progression when the loop starts
    LaunchedEffect(playing, prog) {
        if (playing) prog.chords.forEach { sound.preload(instrument.name.lowercase(), notesToPlay(instrument, it.voicing)) }
    }
    // Play Loop: a chord every 1.5 s, highlight follows
    LaunchedEffect(playing, instrument) {
        if (!playing) { active = -1; return@LaunchedEffect }
        var i = 0
        try {
            while (true) {
                val chords = progState.value.chords
                val k = i % chords.size
                active = k
                sound.play(instrument.name.lowercase(), notesToPlay(instrument, chords[k].voicing))
                i++
                kotlinx.coroutines.delay(1500)
            }
        } finally {
            active = -1
        }
    }

    val cycle = { k: Int ->
        val next = indices.toMutableList()
        val chords = prog.chords
        while (next.size < chords.size) next.add(0)
        next[k] = (next[k] + 1) % chords[k].voicingCount
        indices = next
    }
    val names = if (flat) FLAT else SHARP
    val shown = open?.let { prog.chords.getOrNull(it) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        // header.top
        Row(Modifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(72.dp))
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                Text("Progressions", fontFamily = ScDisplay, fontSize = 20.sp, fontWeight = FontWeight.Medium, color = ChordFg)
            }
            Box(Modifier.width(72.dp))
        }
        // tabs
        Row(Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            INSTRUMENTS.forEach { i ->
                val on = i == instrument
                Box(
                    Modifier.weight(1f).height(34.dp).clip(RoundedCornerShape(17.dp))
                        .background(if (on) ChordOn else ChordTabBg).clickable { onInstrument(i) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        instrumentLabel(i),
                        fontFamily = ScBody, fontSize = 15.sp,
                        fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (on) ChordOnFg else ChordDim,
                    )
                }
            }
        }
        // key chips
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(start = 14.dp, end = 14.dp, top = 4.dp, bottom = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            names.forEachIndexed { i, nm ->
                val on = i == keyPc
                Box(
                    Modifier.clip(RoundedCornerShape(17.dp))
                        .background(if (on) ChordChipOn else ChordTabBg)
                        .clickable { keyPc = i }
                        .padding(horizontal = 14.dp, vertical = 7.dp),
                ) {
                    Text(
                        (if (nm.endsWith("b")) nm.dropLast(1) + "♭" else nm).replace("#", "♯"),
                        fontFamily = ScBody, fontSize = 15.sp,
                        color = if (on) ChordFg else ChordDim,
                    )
                }
            }
        }
        // pattern chips
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(start = 14.dp, end = 14.dp, bottom = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            PATTERNS.forEach { p ->
                val on = p.id == pattern
                Box(
                    Modifier.clip(RoundedCornerShape(17.dp))
                        .background(if (on) ChordChipOn else ChordTabBg)
                        .clickable { pattern = p.id }
                        .padding(horizontal = 14.dp, vertical = 7.dp),
                ) {
                    Text(p.label, fontFamily = ScBody, fontSize = 15.sp, color = if (on) ChordFg else ChordDim)
                }
            }
        }
        // Play Loop
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Box(
                Modifier.padding(top = 2.dp, bottom = 12.dp)
                    .clip(RoundedCornerShape(21.dp)).background(ChordOn)
                    .clickable { playing = !playing }
                    .padding(horizontal = 28.dp, vertical = 11.dp),
            ) {
                Text(
                    if (playing) "Stop" else "Play Loop",
                    fontFamily = ScBody, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = ChordOnFg,
                )
            }
        }
        // cards — strip of mini diagrams
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(start = 14.dp, end = 14.dp, top = 4.dp, bottom = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            prog.chords.forEachIndexed { k, c ->
                // web keys the cards by SLOT (key={k}) — a voicing cycle or a
                // key/pattern/instrument switch re-renders the card IN PLACE
                // so the mini diagram GLIDES to the new shape like the
                // reference; keying by chord+voicing remounts the card, which
                // kills the animation (dots snap instead of gliding)
                key(k) {
                Box(
                    Modifier.width(136.dp).clip(RoundedCornerShape(14.dp))
                        .background(ChordCardBg)
                        .then(
                            if (active == k) Modifier.border(2.dp, ChordOn, RoundedCornerShape(14.dp))
                            else Modifier.border(2.dp, Color.Transparent, RoundedCornerShape(14.dp))
                        )
                        .clickable { open = if (open == k) null else k }
                        .padding(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 10.dp),
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.width(120.dp).height(130.dp), contentAlignment = Alignment.Center) {
                            MiniDiagram(instrument, c.voicing, flat, lh)
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(c.displayName, fontFamily = ScBody, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = ChordFg)
                    }
                    // voicing cycle button
                    Box(
                        Modifier.align(Alignment.TopEnd).size(30.dp).clip(CircleShape)
                            .background(ChordCycBg).clickable { cycle(k) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("⇄", fontFamily = ScBody, fontSize = 16.sp, color = ChordFg)
                    }
                }
                }
            }
        }
        // expanded card
        if (shown != null) {
            Column(Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = 6.dp, bottom = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    "${shown.displayName} · ${voicingLabel(shown.voicing)}",
                    fontFamily = ScBody, fontSize = 16.sp, fontWeight = FontWeight.Medium, color = ChordDim,
                    modifier = Modifier.padding(bottom = 6.dp),
                )
                val voicing = shown.voicing
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    if (voicing is PianoVoicing) {
                        val m = pianoModel(voicing, flat)
                        val w = maxWidth - 24.dp
                        val h = w * m.height / m.width
                        Box(Modifier.width(w).height(h)) {
                            PianoDiagram(voicing = voicing, flat = flat, modifier = Modifier.fillMaxSize())
                        }
                    } else {
                        val w = (maxWidth * 0.8f).coerceAtMost(320.dp)
                        val h = w * FretGeo.VIEW_H / FretGeo.VIEW_W
                        Box(Modifier.width(w).height(h)) {
                            ChordFretboardDiagram(
                                voicing = voicing as FretboardVoicing,
                                strings = FRET_CONFIG.getValue(instrument).strings,
                                strokePx = FRET_CONFIG.getValue(instrument).strokePx,
                                lh = lh, showNumbers = showNumbers,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }
                }
            }
        }
    }
}

/** The mini diagram inside a progression card (fits its 120 x 130 box). */
@Composable
private fun MiniDiagram(instrument: ChordInstrumentId, voicing: ChordVoicing, flat: Boolean, lh: Boolean) {
    if (voicing is PianoVoicing) {
        val m = pianoModel(voicing, flat)
        val w = (130.dp * m.width / m.height).coerceAtMost(120.dp)
        val h = w * m.height / m.width
        Box(Modifier.width(w).height(h)) {
            PianoDiagram(voicing = voicing, flat = flat, modifier = Modifier.fillMaxSize())
        }
    } else {
        val w = (130.dp * FretGeo.VIEW_W / FretGeo.VIEW_H).coerceAtMost(120.dp)
        val h = w * FretGeo.VIEW_H / FretGeo.VIEW_W
        Box(Modifier.width(w).height(h)) {
            ChordFretboardDiagram(
                voicing = voicing as FretboardVoicing,
                strings = FRET_CONFIG.getValue(instrument).strings,
                strokePx = FRET_CONFIG.getValue(instrument).strokePx,
                lh = lh, showNumbers = false,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

/* ── icons.tsx ────────────────────────────────────────────────────────────── */

@Composable
private fun SpeakerIcon() {
    Canvas(Modifier.size(38.dp)) {
        val s = size.width / 24f
        val white = Color(0xFFFFFFFF)
        // horn
        val horn = Path().apply {
            moveTo(3f * s, 9f * s); lineTo(3f * s, 15f * s); lineTo(7f * s, 15f * s)
            lineTo(12f * s, 19f * s); lineTo(12f * s, 5f * s); lineTo(7f * s, 9f * s); close()
        }
        drawPath(horn, white)
        // two sound arcs (SVG arcs rendered exactly)
        val stroke = Stroke(width = 2f * s, cap = StrokeCap.Round)
        drawArc(white, startAngle = -44.4f, sweepAngle = 88.8f, useCenter = false,
            topLeft = Offset((11.93f - 5f) * s, (12f - 5f) * s), size = Size(10f * s, 10f * s), style = stroke)
        drawArc(white, startAngle = -44.9f, sweepAngle = 89.8f, useCenter = false,
            topLeft = Offset((11.98f - 8.5f) * s, (12f - 8.5f) * s), size = Size(17f * s, 17f * s), style = stroke)
    }
}

/** Hand with coloured fingertips (same colours as the finger dots). */
@Composable
private fun HandIcon() {
    Canvas(Modifier.size(58.dp)) {
        val s = size.width / 64f
        val white = Color(0xFFFFFFFF)
        val stroke = Stroke(width = 9f * s, cap = StrokeCap.Round)
        fun strokePath(block: Path.() -> Unit, color: Color) {
            drawPath(Path().apply(block), color, style = stroke)
        }
        // finger strokes: white base + coloured tip
        strokePath({ moveTo(19f * s, 38f * s); lineTo(17f * s, 15f * s) }, white)
        strokePath({ moveTo(17.7f * s, 24f * s); lineTo(17f * s, 15f * s) }, Color(0xFFFFA733))
        strokePath({ moveTo(29f * s, 36f * s); lineTo(29f * s, 8f * s) }, white)
        strokePath({ moveTo(29f * s, 22f * s); lineTo(29f * s, 8f * s) }, Color(0xFFD94FDC))
        strokePath({ moveTo(39f * s, 37f * s); lineTo(41f * s, 11f * s) }, white)
        strokePath({ moveTo(40.3f * s, 24f * s); lineTo(41f * s, 11f * s) }, Color(0xFF21AEE6))
        strokePath({ moveTo(49f * s, 40f * s); lineTo(55f * s, 22f * s) }, white)
        strokePath({ moveTo(52f * s, 31f * s); lineTo(55f * s, 22f * s) }, Color(0xFFFF7043))
        strokePath({ moveTo(14f * s, 47f * s); lineTo(8f * s, 35f * s) }, white)
        // palm
        val palm = Path().apply {
            moveTo(13f * s, 36f * s); lineTo(52f * s, 36f * s)
            cubicTo(55f * s, 48f * s, 48f * s, 60f * s, 33f * s, 61f * s)
            cubicTo(21f * s, 61f * s, 12f * s, 54f * s, 13f * s, 36f * s)
            close()
        }
        drawPath(palm, white)
        // smile
        val smile = Path().apply {
            moveTo(27f * s, 53f * s)
            quadraticBezierTo(33f * s, 57f * s, 39f * s, 53f * s)
        }
        drawPath(smile, Color(0xFF1C1D1F), style = Stroke(width = 2.2f * s, cap = StrokeCap.Round))
    }
}
