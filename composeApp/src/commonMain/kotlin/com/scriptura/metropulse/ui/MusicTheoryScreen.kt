package com.scriptura.metropulse.ui

import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.Path
import androidx.compose.animation.core.Animatable
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import com.chordlib.data.FretSolver
import com.chordlib.data.PianoSolver
import com.chordlib.model.MusicTheory
import com.chordlib.model.Voicing
import com.chordlib.model.FretboardVoicing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chordlib.audio.ChordAudioEngine
import com.chordlib.model.Instrument
import com.scriptura.metropulse.core.ScBody
import com.scriptura.metropulse.core.ScDisplay
import com.scriptura.metropulse.theory.Articulation
import com.scriptura.metropulse.theory.COF_MAJORS
import com.scriptura.metropulse.theory.COF_MINORS
import com.scriptura.metropulse.theory.ChordQuality
import com.scriptura.metropulse.theory.ChordSel
import com.scriptura.metropulse.theory.CoFKey
import com.scriptura.metropulse.theory.DiatonicChord
import com.scriptura.metropulse.theory.DeckInstrument
import com.scriptura.metropulse.theory.FRET_WINDOWS
import com.scriptura.metropulse.theory.INTERVAL_ROWS
import com.scriptura.metropulse.theory.MAJOR_PILL_QUALITIES
import com.scriptura.metropulse.theory.SEVENTH_PILL_QUALITIES
import com.scriptura.metropulse.theory.ScaleMode
import com.scriptura.metropulse.theory.ScaleNotes
import com.scriptura.metropulse.theory.StringTuning
import com.scriptura.metropulse.theory.buildScale
import com.scriptura.metropulse.theory.diatonicChord
import com.scriptura.metropulse.theory.diatonicChords
import com.scriptura.metropulse.theory.fretMidi
import com.scriptura.metropulse.theory.keySignature
import com.scriptura.metropulse.theory.minorish
import com.scriptura.metropulse.theory.pitchNameDefault
import com.scriptura.metropulse.theory.relativeChord
import com.scriptura.metropulse.theory.relativeKeyReadout
import com.scriptura.metropulse.theory.tuningFor
import com.scriptura.metropulse.theory.voicingMidis
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/* MUSIC THEORY — "Harmonic Spatial Studio" (the Tools section's third
 * tool, next to the Chords Library and the metronome).
 *
 * Built 1:1 from the user's master design spec: 12-chromatic root strip,
 * holographic dual-ring Circle-of-Fifths orb with a constellation polygon,
 * 11 scale modes with dual-halo diatonic energy nodes (Triads/7ths), a
 * tactile 3D glass deck (Piano / Guitar / Bass / Uke) and the unified
 * chord-synthesis + interval-telemetry card with the 4-slot progression
 * looper. Two curated palettes — "Obsidian Spatial Studio" (dark) and
 * "Warm Alabaster & Champagne Parchment" (light) — switched by the
 * constellation button in the header, independent of the App Theme.
 *
 * AUDIO reuses the chord library's own native engine (com.chordlib
 * .ChordAudioEngine — AudioTrack on Android, AVAudioPlayerNode on iOS)
 * with the spec's articulation stagers (Block 0ms / Strum 42ms / Arp
 * 155ms) — zero new platform code, zero risk to the working engines.
 *
 * PERFORMANCE discipline: every derived list is remembered on its exact
 * inputs; the animated waveform is a single infinite transition read only
 * inside a Canvas draw block (no per-frame recomposition); the orb is one
 * Canvas + one gesture handler instead of 24 clickable overlays; the
 * gesture hit-tests polar coordinates directly. */

/* ── Palettes (spec §2, exact hex) ── */
private data class MTPalette(
    val bg: Color, val card: Color, val border: Color, val pill: Color,
    val fg: Color, val muted: Color,
    val gold: Color, val goldGlow: Color, val onGold: Color,
    val keyTop: Color, val keyBottom: Color,
    val accTop: Color, val accBottom: Color,
    val fretSurface: Color, val fretWire: Color,
    val perfect: Color, val consonant: Color, val dissonant: Color,
)

private val MT_DARK = MTPalette(
    bg = Color(0xFF0B101B), card = Color(0xFF131B2E), border = Color(0xFF232F4B), pill = Color(0xFF172036),
    fg = Color(0xFFF8FAFC), muted = Color(0xFF94A3B8),
    gold = Color(0xFFEAB308), goldGlow = Color(0xFFEAB308).copy(alpha = 0.30f), onGold = Color(0xFF0B101B),
    keyTop = Color(0xFF28334A), keyBottom = Color(0xFF192234),
    accTop = Color(0xFF1E273B), accBottom = Color(0xFF0E1422),
    fretSurface = Color(0xFF151E30), fretWire = Color(0xFF475569),
    perfect = Color(0xFFEAB308), consonant = Color(0xFF06B6D4), dissonant = Color(0xFFEF4444),
)

private val MT_LIGHT = MTPalette(
    bg = Color(0xFFF8F5EE), card = Color(0xFFFFFDF9), border = Color(0xFFE4DCCB), pill = Color(0xFFF1ECE1),
    fg = Color(0xFF18181B), muted = Color(0xFF64748B),
    gold = Color(0xFFD97706), goldGlow = Color(0xFFD97706).copy(alpha = 0.20f), onGold = Color(0xFFFFFFFF),
    keyTop = Color(0xFFFFFFFF), keyBottom = Color(0xFFEDE6D6),
    accTop = Color(0xFF475569), accBottom = Color(0xFF1E293B),
    fretSurface = Color(0xFFEFE8D8), fretWire = Color(0xFF94A3B8),
    perfect = Color(0xFFD97706), consonant = Color(0xFF0284C7), dissonant = Color(0xFFDC2626),
)

private val MAJOR_FAMILY = setOf(
    ChordQuality.MAJ, ChordQuality.MAJ7, ChordQuality.DOM7, ChordQuality.SIX,
    ChordQuality.AUG, ChordQuality.SUS4, ChordQuality.SUS2, ChordQuality.SUS4_7,
)

/* theory quality → chord library key (the library has no half-diminished) */
private fun libKeyOf(q: ChordQuality): String? = when (q) {
    ChordQuality.MAJ -> "maj"
    ChordQuality.MIN -> "min"
    ChordQuality.MIN7 -> "min7"
    ChordQuality.DOM7 -> "7"
    ChordQuality.MIN6 -> "min6"
    ChordQuality.MIN_MAJ7 -> "min(maj7)"
    ChordQuality.SUS4_7 -> "7sus4"
    ChordQuality.HALF_DIM, ChordQuality.AUG_MAJ7 -> null
    else -> q.suffix
}

private fun chordlibInstrument(i: DeckInstrument): Instrument = when (i) {
    DeckInstrument.PIANO -> Instrument.PIANO
    DeckInstrument.GUITAR -> Instrument.GUITAR
    DeckInstrument.BASS -> Instrument.BASS
    DeckInstrument.UKE -> Instrument.UKULELE
}

/* section header — uppercase tracked 10sp (spec §3) */
@Composable
private fun MtSectionLabel(text: String, p: MTPalette, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier = modifier,
        fontFamily = ScBody,
        fontSize = 10.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 1.05.sp,
        color = p.fg,
    )
}

@Composable
fun MusicTheoryScreen(onBack: () -> Unit, dark: Boolean) {
    var mtDark by remember { mutableStateOf(dark) }
    val p = if (mtDark) MT_DARK else MT_LIGHT

    var rootPc by remember { mutableStateOf(0) }
    var modeIdx by remember { mutableStateOf(0) }
    var sevenths by remember { mutableStateOf(false) }
    var active by remember { mutableStateOf(ChordSel(0, ChordQuality.MAJ)) }
    var instrument by remember { mutableStateOf(DeckInstrument.PIANO) }
    var artic by remember { mutableStateOf(Articulation.BLOCK) }
    var fretWinIdx by remember { mutableStateOf(0) }
    var slots by remember { mutableStateOf(listOf<Int?>(null, null, null, null)) }
    var selSlot by remember { mutableStateOf(0) }
    var looping by remember { mutableStateOf(false) }
    var loopIdx by remember { mutableStateOf(-1) }

    val audio = remember { ChordAudioEngine() }
    DisposableEffect(Unit) { onDispose { audio.release() } }

    val mode = ScaleMode.entries[modeIdx]
    val scale = remember(rootPc, modeIdx) { buildScale(rootPc, mode) }
    val dia = remember(scale, sevenths) { diatonicChords(scale, sevenths) }
    val hasRel = active.quality !in listOf(
        ChordQuality.DIM, ChordQuality.DIM7, ChordQuality.AUG, ChordQuality.AUG_MAJ7, ChordQuality.MIN_MAJ7,
    )
    val rel = if (hasRel) relativeChord(active.rootPc, active.quality) else ChordSel(-1, ChordQuality.MAJ)
    // spelled as the current key spells it (C#m in E major, not Dbm)
    val relName = if (!hasRel) "" else (scale.degreeOf(rel.rootPc)?.let { scale.names[it - 1] }
        ?: if (rel.quality == ChordQuality.MIN || rel.quality == ChordQuality.MIN7 || rel.quality == ChordQuality.HALF_DIM)
            listOf("C", "C#", "D", "Eb", "E", "F", "F#", "G", "G#", "A", "Bb", "B")[rel.rootPc]
        else pitchNameDefault(rel.rootPc)) + if (rel.quality == ChordQuality.MAJ) "maj" else rel.quality.suffix
    var hit by remember { mutableStateOf(0) }
    val intervals = active.quality.voicing.map { it % 12 }.distinct()
    val activePcs = intervals.map { (active.rootPc + it) % 12 }
    val scope = rememberCoroutineScope()
    val cache = remember { mutableMapOf<Triple<DeckInstrument, Int, String>, Voicing?>() }
    // solver runs off the UI thread so taps never drop frames
    suspend fun voicingFor(inst: DeckInstrument, root: Int, key: String): Voicing? {
        val id = Triple(inst, root, key)
        if (id !in cache) cache[id] = withContext(Dispatchers.Default) {
            if (inst == DeckInstrument.PIANO) PianoSolver.voicings(root, key).firstOrNull()
            else FretSolver.voicings(chordlibInstrument(inst), root, key).firstOrNull()
        }
        return cache[id]
    }
    var shape by remember { mutableStateOf<List<Int>?>(null) }
    LaunchedEffect(active, instrument) {
        shape = null
        val key = libKeyOf(active.quality) ?: return@LaunchedEffect
        val voicing = voicingFor(instrument, active.rootPc, key)
        voicing?.let { audio.prewarm(chordlibInstrument(instrument), it.playOrder) }
        shape = (voicing as? FretboardVoicing)?.frets
        val used = shape?.filter { it > 0 }.orEmpty()
        if (used.isNotEmpty()) {
            val whole = FRET_WINDOWS.indexOfFirst { used.min() in it.first && used.max() in it.first }
            fretWinIdx = if (whole >= 0) whole else FRET_WINDOWS.indexOfFirst { used.min() in it.first }
        }
    }
    var lastKey by remember { mutableStateOf(0 to 0) }
    LaunchedEffect(rootPc, modeIdx) {
        if (lastKey != rootPc to modeIdx) {
            lastKey = rootPc to modeIdx
            val tonic = diatonicChord(buildScale(rootPc, ScaleMode.entries[modeIdx]), 1, sevenths)
            if (!looping) active = ChordSel(tonic.rootPc, tonic.quality)
        }
    }
    val sig = remember(scale) { keySignature(scale.rootPc, scale.mode) }

    val playJob = remember { arrayOfNulls<kotlinx.coroutines.Job>(1) }
    fun playChord(root: Int, q: ChordQuality, key: String? = libKeyOf(q)) {
        val inst = instrument
        val gap = artic.staggerMs
        hit++
        playJob[0]?.cancel()
        playJob[0] = scope.launch {
            // the library's piano plays an octave below its numbering, so lift fallback chords
            val notes = key?.let { voicingFor(inst, root, it)?.playOrder }
                ?: voicingMidis(root, q, inst).map { if (inst == DeckInstrument.PIANO) it + 12 else it }
            audio.strumGapMs = gap
            audio.strum(chordlibInstrument(inst), notes)
        }
    }
    fun playActive() = playChord(active.rootPc, active.quality)
    fun pluck(midi: Int) {
        hit++
        audio.strumGapMs = 0
        audio.pluck(chordlibInstrument(instrument), midi)
    }

    // selects a key/mode/tier and makes its diatonic chord the active one
    fun focus(pc: Int, m: Int = modeIdx, sev: Boolean = sevenths, degree: Int = 0, play: Boolean = true) {
        val c = diatonicChord(buildScale(pc, ScaleMode.entries[m]), degree + 1, sev)
        rootPc = pc
        modeIdx = m
        sevenths = sev
        active = ChordSel(c.rootPc, c.quality)
        if (play) playChord(c.rootPc, c.quality)
    }

    // 4-slot looper — 680ms per chord, respecting the active articulation
    // reads current state on every beat, so edits apply without restarting
    LaunchedEffect(looping) {
        if (!looping) { loopIdx = -1; return@LaunchedEffect }
        var beat = 0
        while (true) {
            val seq = slots.mapIndexedNotNull { i, d -> d?.let { i to it } }.ifEmpty { listOf(-1 to 0) }
            val (slot, degree) = seq[beat % seq.size]
            val chords = diatonicChords(buildScale(rootPc, ScaleMode.entries[modeIdx]), sevenths)
            val c = chords[degree % chords.size]
            loopIdx = slot
            active = ChordSel(c.rootPc, c.quality)
            playChord(c.rootPc, c.quality)
            delay(maxOf(680L, artic.staggerMs * 4L + 300L))
            beat++
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(p.bg)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
    ) {
        // ── top navigation bar ──
        Row(
            Modifier.fillMaxWidth().padding(top = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier.size(34.dp).clip(CircleShape).clickable { onBack() },
                contentAlignment = Alignment.Center,
            ) { ScArrowLeft(Modifier.size(20.dp), p.gold) }
            Spacer(Modifier.width(10.dp))
            Column {
                Text("Music Theory", fontFamily = FontFamily.Default, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = p.fg)
                Text("Harmonic Spatial Studio", fontFamily = ScBody, fontSize = 11.sp, color = p.muted)
            }
            Spacer(Modifier.weight(1f))
            // theme toggle: 34dp glass square, gold border, 5-node constellation
            Box(
                Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .clickable { mtDark = !mtDark },
                contentAlignment = Alignment.Center,
            ) { ConstellationIcon(Modifier.size(24.dp), p.gold) }
        }

        Spacer(Modifier.height(14.dp))

        // ── ROOT KEY strip ──
        MtSectionLabel("ROOT KEY", p)
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            val chromatic = listOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")
            chromatic.forEachIndexed { pc, name ->
                val sel = pc == rootPc
                Box(
                    Modifier
                        .size(width = 30.dp, height = 28.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (sel) p.gold else p.pill)
                        .border(1.dp, if (sel) p.gold else p.border, RoundedCornerShape(8.dp))
                        .clickable { focus(pc) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        name,
                        fontSize = 10.sp, fontWeight = FontWeight.Bold,
                        color = if (sel) p.onGold else p.fg,
                    )
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        // ── holographic circle of fifths orb ──
        MtSectionLabel("HOLOGRAPHIC CIRCLE OF FIFTHS ORB", p)
        Spacer(Modifier.height(8.dp))
        TheoryOrb(
            p = p,
            scale = scale,
            pcs = activePcs,
            rel = rel,
            onPick = { pc, toMinor ->
                val m = if (toMinor) ScaleMode.NATURAL_MINOR else ScaleMode.MAJOR
                focus(pc, ScaleMode.entries.indexOf(m))
            },
        )
        Spacer(Modifier.height(6.dp))
        // NOTE(bugfix): renamed relType/relKeyName — the old `val (relType, relName)`
        // shadowed the spelled relative-chord relName from above, so the "Rel:" chip
        // below displayed the relative key instead of the relative chord.
        val (relType, relKeyName) = relativeKeyReadout(scale)
        Text(
            "${scale.rootName} ${scale.mode.label} • $relType: $relKeyName • ${sig.text}",
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center,
            fontFamily = ScBody, fontSize = 11.sp, color = p.muted, lineHeight = 15.sp,
        )

        Spacer(Modifier.height(14.dp))

        // ── scale modes & energy nodes ──
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            MtSectionLabel("SCALE MODES & ENERGY NODES", p, Modifier.weight(1f))
            Segmented(
                options = listOf("Triads", "7ths"),
                selectedIdx = if (sevenths) 1 else 0,
                p = p,
                onSelect = {
                    focus(rootPc, sev = it == 1, degree = (scale.degreeOf(active.rootPc) ?: 1) - 1)
                },
            )
        }
        Spacer(Modifier.height(8.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(ScaleMode.entries.size) { i ->
                val m = ScaleMode.entries[i]
                val sel = i == modeIdx
                Box(
                    Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(if (sel) p.gold else p.pill)
                        .border(1.dp, if (sel) p.gold else p.border, RoundedCornerShape(20.dp))
                        .clickable { focus(rootPc, i) }
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                ) {
                    Text(
                        m.label,
                        fontSize = 11.sp, fontWeight = if (sel) FontWeight.Bold else FontWeight.SemiBold,
                        color = if (sel) p.onGold else p.fg,
                    )
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(
            "PATTERN • ${scale.mode.spacing}",
            fontSize = 9.5.sp, color = p.muted, fontFamily = ScBody,
        )
        Spacer(Modifier.height(10.dp))
        // dual-halo energy nodes
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            repeat(dia.size) { i ->
                EnergyNode(
                    p = p,
                    chord = dia[i],
                    isActive = dia[i].rootPc == active.rootPc && dia[i].quality == active.quality,
                    onTap = {
                        active = ChordSel(dia[i].rootPc, dia[i].quality)
                        playChord(dia[i].rootPc, dia[i].quality)
                        slots = slots.toMutableList().also { it[selSlot] = i }
                    },
                )
            }
        }

        Spacer(Modifier.height(14.dp))

        // ── tactile 3D glass scale deck ──
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            MtSectionLabel("TACTILE 3D GLASS SCALE DECK", p)
            Spacer(Modifier.weight(1f))
            Segmented(
                options = DeckInstrument.entries.map { it.label },
                selectedIdx = DeckInstrument.entries.indexOf(instrument),
                p = p,
                onSelect = { idx ->
                    val ni = DeckInstrument.entries[idx]
                    if (ni != instrument) {
                        instrument = ni
                        // auto-default articulation (manual override stays available)
                        artic = if (ni == DeckInstrument.PIANO) Articulation.BLOCK else Articulation.STRUM
                        playActive()
                    }
                },
            )
        }
        Spacer(Modifier.height(8.dp))
        ScaleDeck(
            p = p,
            scale = scale,
            instrument = instrument,
            fretWinIdx = fretWinIdx,
            activePcs = activePcs,
            shape = shape,
            onPluck = { pluck(it) },
        )
        if (instrument != DeckInstrument.PIANO) {
            Row(Modifier.fillMaxWidth().clickable { fretWinIdx = (fretWinIdx + 1) % FRET_WINDOWS.size }
                .padding(start = 32.dp, end = 6.dp, top = 3.dp, bottom = 3.dp)) {
                FRET_WINDOWS[fretWinIdx].first.forEach {
                    Text("$it", Modifier.weight(1f), textAlign = TextAlign.Center, fontSize = 9.sp, color = p.muted)
                }
            }
        }

        Spacer(Modifier.height(14.dp))

        // ── synthesis + telemetry cards ──
        val cardMod = Modifier.shadow(6.dp, RoundedCornerShape(14.dp)).clip(RoundedCornerShape(14.dp))
            .background(p.card).border(1.dp, p.border, RoundedCornerShape(14.dp)).padding(9.dp)
        MtSectionLabel("CHORD SYNTHESIS & INTERVAL TELEMETRY", p)
        Spacer(Modifier.height(8.dp))
        Column {
            Row(Modifier.fillMaxWidth()) {
                // LEFT — chord synthesis
                Column(Modifier.weight(1.4f).then(cardMod)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        MtSectionLabel("CHORD SYNTHESIS", p, Modifier.weight(1f))
                        if (hasRel) Box(
                            Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(p.pill)
                                .border(1.dp, p.border, RoundedCornerShape(8.dp))
                                .clickable { playChord(rel.rootPc, rel.quality) }
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                        ) { Text("Rel: $relName", fontSize = 9.5.sp, fontWeight = FontWeight.SemiBold, color = p.gold, fontFamily = ScBody) }
                    }
                    Spacer(Modifier.height(7.dp))
                    HarmonicWaveform(p, intervals, hit, Modifier.fillMaxWidth().height(78.dp).clip(RoundedCornerShape(8.dp))
                        .background(p.gold.copy(alpha = 0.06f)).border(1.dp, p.gold.copy(alpha = 0.55f), RoundedCornerShape(8.dp)).clickable { playActive() })
                    Spacer(Modifier.height(9.dp))
                    ChordNotes(
                        p, scale.degreeOf(active.rootPc)?.let { scale.names[it - 1] } ?: pitchNameDefault(active.rootPc),
                        active, intervals, if (instrument == DeckInstrument.PIANO) null else shape,
                    ) {
                        pluck(it + when (instrument) {
                            DeckInstrument.BASS -> 36
                            DeckInstrument.GUITAR -> 48
                            else -> 60
                        })
                    }
                    Spacer(Modifier.height(8.dp))
                    // 2×2 chord voicing pills
                    val qualities = if (sevenths) SEVENTH_PILL_QUALITIES else MAJOR_PILL_QUALITIES
                    qualities.chunked(2).forEach { rowQ ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            rowQ.forEach { q ->
                                val sel = q == active.quality
                                Box(
                                    Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(9.dp))
                                        .background(if (sel) p.gold else p.pill)
                                        .border(1.dp, if (sel) p.gold else p.border, RoundedCornerShape(9.dp))
                                        .clickable {
                                            active = ChordSel(active.rootPc, q)
                                            playChord(active.rootPc, q)
                                        }
                                        .height(30.dp).padding(horizontal = 4.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        (scale.degreeOf(active.rootPc)?.let { scale.names[it - 1] } ?: pitchNameDefault(active.rootPc)) +
                                            (if (q == ChordQuality.MAJ) "maj" else q.suffix) + " • " + q.recipe,
                                        fontSize = 8.sp, maxLines = 1, fontWeight = FontWeight.Bold,
                                        color = if (sel) p.onGold else p.fg,
                                    )
                                }
                            }
                            if (rowQ.size == 1) Spacer(Modifier.weight(1f))
                        }
                        Spacer(Modifier.height(6.dp))
                    }
                    // progression builder
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        PresetChip(p, if (looping) "Stop ■" else "I–V–vi–IV ▶", Modifier.weight(1f)) {
                            looping = !looping
                            slots = listOf(0, 4, 5, 3).map { it % dia.size }
                        }
                        PresetChip(p, if (sevenths) "ii7–V7–Imaj7 ▶" else "ii–V–I ▶", Modifier.weight(1f)) {
                            looping = true; slots = listOf(1, 4 % dia.size, 0, null) }
                    }
                    Spacer(Modifier.height(7.dp))
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(9.dp)).background(p.pill)
                            .border(1.dp, p.border, RoundedCornerShape(9.dp)).padding(2.dp),
                    ) {
                        Articulation.entries.forEach { a ->
                            val on = a == artic
                            Box(
                                Modifier.weight(1f).clip(RoundedCornerShape(7.dp))
                                    .background(if (on) p.gold else Color.Transparent)
                                    .height(26.dp).clickable { artic = a; playActive() },
                                contentAlignment = Alignment.Center,
                            ) { Text(a.label, fontSize = 8.sp, fontWeight = FontWeight.Bold, color = if (on) p.onGold else p.muted) }
                        }
                    }
                    Spacer(Modifier.height(7.dp))
                    if (looping) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        slots.forEachIndexed { i, s ->
                            val sel = i == selSlot
                            val inLoop = looping && loopIdx == i
                            Box(
                                Modifier
                                    .weight(1f)
                                    .height(38.dp)
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(when {
                                        inLoop -> p.gold
                                        sel -> p.pill
                                        else -> p.bg
                                    })
                                    .border(
                                        1.5.dp,
                                        when { sel || inLoop -> p.gold; else -> p.border },
                                        RoundedCornerShape(9.dp),
                                    )
                                    .clickable { selSlot = i },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    s?.let { dia[it % dia.size].roman } ?: "–",
                                    fontSize = 11.sp, fontWeight = FontWeight.Bold,
                                    color = when { inLoop -> p.onGold; s != null -> p.fg; else -> p.muted },
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.width(8.dp))
                // RIGHT — interval telemetry
                Column(Modifier.weight(1f).then(cardMod)) {
                    MtSectionLabel("INTERVAL TELEMETRY", p)
                    Spacer(Modifier.height(7.dp))
                    INTERVAL_ROWS.filter { it.semitones <= 7 || it.semitones in intervals }.forEach { row ->
                        val isOn = row.semitones in intervals
                        Row(
                            Modifier.fillMaxWidth().padding(vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            val tint = when (row.quality) {
                                "Perfect" -> p.perfect
                                "Consonant" -> p.consonant
                                else -> p.dissonant
                            }
                            val fade = if (isOn) 1f else 0.45f
                            val weight = if (isOn) FontWeight.Bold else FontWeight.Normal
                            Box(
                                Modifier
                                    .size(width = 22.dp, height = 14.dp)
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(tint.copy(alpha = if (isOn) 0.28f else 0.12f)),
                                contentAlignment = Alignment.Center,
                            ) { Text(row.label, fontSize = 8.sp, lineHeight = 10.sp, fontWeight = FontWeight.Bold, color = tint.copy(alpha = if (isOn) 1f else 0.6f)) }
                            Spacer(Modifier.width(5.dp))
                            Text(row.quality, Modifier.weight(1f), fontSize = 9.sp, maxLines = 1, fontWeight = weight, color = p.fg.copy(alpha = fade))
                            Text("• ${row.semitones}st", fontSize = 8.5.sp, maxLines = 1, fontWeight = weight, color = p.muted.copy(alpha = fade))
                        }
                    }
                }
            }
        }

        // bottom tail: the content scrolls under the floating glass pill bar
        Spacer(Modifier.navigationBarsPadding().height(70.dp))
    }
}

/* ── the chord spelled out note by note; tap a note to hear it ── */
@Composable
private fun ChordNotes(p: MTPalette, root: String, chord: ChordSel, intervals: List<Int>, shape: List<Int>?, onPluck: (Int) -> Unit) {
    val ivs = intervals.sorted()
    Text("$root${if (chord.quality == ChordQuality.MAJ) "" else chord.quality.suffix} • ${ivs.zipWithNext { a, b -> b - a }.joinToString("+")} st",
        fontSize = 9.sp, fontWeight = FontWeight.SemiBold, color = p.muted)
    Spacer(Modifier.height(5.dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        ivs.forEach { iv ->
            val pc = (chord.rootPc + iv) % 12
            Column(
                Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).background(p.pill)
                    .border(1.dp, if (iv == 0) p.gold else p.border, RoundedCornerShape(8.dp))
                    .clickable { onPluck(chord.rootPc + iv) }.padding(vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(spellTone(root, pc, iv, chord.quality), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (iv == 0) p.gold else p.fg)
                Text(toneDegree(iv, chord.quality), fontSize = 8.sp, color = p.muted)
            }
        }
    }
    if (shape != null) {
        Spacer(Modifier.height(4.dp))
        // library fingering, lowest string first
        Text("Shape  " + shape.joinToString(" ") { if (it < 0) "x" else "$it" }, fontSize = 9.sp, color = p.muted)
    }
}

private fun toneDegree(iv: Int, q: ChordQuality): String =
    if (iv == 9 && q == ChordQuality.DIM7) "bb7"
    else listOf("R", "b2", "2", "b3", "3", "4", "b5", "5", "#5", "6", "b7", "7")[iv]

/* each chord degree takes its own letter: the b3 of C is Eb, never D# */
private fun spellTone(root: String, pc: Int, iv: Int, q: ChordQuality): String {
    val letters = "CDEFGAB"
    val natural = listOf(0, 2, 4, 5, 7, 9, 11)
    val steps = when (iv) {
        0 -> 0; 1, 2 -> 1; 3, 4 -> 2; 5 -> 3; 6, 7, 8 -> 4
        9 -> if (q == ChordQuality.DIM7) 6 else 5
        else -> 6
    }
    val i = (letters.indexOf(root.first()) + steps) % 7
    val diff = (pc - natural[i] + 18) % 12 - 6
    return letters[i] + if (diff >= 0) "#".repeat(diff) else "b".repeat(-diff)
}

/* ── segmented pill toggle (Triads|7ths / instruments) ── */
@Composable
private fun Segmented(options: List<String>, selectedIdx: Int, p: MTPalette, onSelect: (Int) -> Unit) {
    Row(
        Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(p.pill)
            .border(1.dp, p.border, RoundedCornerShape(8.dp)),
    ) {
        options.forEachIndexed { i, o ->
            val sel = i == selectedIdx
            if (i > 0) Box(Modifier.align(Alignment.CenterVertically).size(width = 1.dp, height = 11.dp).background(p.border))
            Box(
                Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (sel) p.gold else Color.Transparent)
                    .clickable { onSelect(i) }
                    .padding(horizontal = 9.dp, vertical = 5.dp),
            ) {
                Text(
                    o,
                    fontSize = 9.5.sp, fontWeight = if (sel) FontWeight.Bold else FontWeight.SemiBold,
                    color = if (sel) p.onGold else p.muted,
                )
            }
        }
    }
}

@Composable
private fun PresetChip(p: MTPalette, label: String, modifier: Modifier, onApply: () -> Unit) {
    val shape = RoundedCornerShape(9.dp)
    Box(
        modifier.height(30.dp).clip(shape).background(p.pill).border(1.dp, p.border, shape).clickable { onApply() },
        contentAlignment = Alignment.Center,
    ) {
        Text(label, fontSize = 8.sp, maxLines = 1, fontWeight = FontWeight.Bold, color = p.fg)
    }
}

/* ── 5-node golden constellation (theme toggle icon) ── */
@Composable
private fun ConstellationIcon(modifier: Modifier, color: Color) {
    androidx.compose.foundation.Canvas(modifier) {
        val w = size.width
        val mid = Offset(w * 0.5f, w * 0.5f)
        val ends = listOf(Offset(w * 0.18f, w * 0.12f), Offset(w * 0.88f, w * 0.22f), Offset(w * 0.12f, w * 0.86f), Offset(w * 0.8f, w * 0.9f))
        ends.forEach { drawLine(color, mid, it, strokeWidth = 1.6.dp.toPx()) }
        (ends + mid).forEach { drawCircle(color, radius = 2.6.dp.toPx(), center = it) }
    }
}

/* ── Holographic Circle-of-Fifths orb ── */
@Composable
private fun TheoryOrb(
    p: MTPalette,
    scale: ScaleNotes,
    pcs: List<Int>,
    rel: ChordSel,
    onPick: (pc: Int, toMinor: Boolean) -> Unit,
) {
    val tm = rememberTextMeasurer(cacheSize = 48)
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        androidx.compose.foundation.Canvas(
            Modifier
                .fillMaxWidth()
                .height(288.dp)
                .pointerInput(Unit) {
                    detectTapGestures { pos ->
                        val u = size.height / 232f
                        val dx = pos.x - size.width / 2f
                        val dy = pos.y - size.height / 2f
                        val r = kotlin.math.sqrt(dx * dx + dy * dy) / u
                        val deg = (atan2(dy, dx) * 180f / PI.toFloat() + 450f) % 360f
                        val idx = (deg / 30f).roundToInt() % 12
                        if (r in 72f..102f) onPick(COF_MAJORS[idx].pc, false)
                        else if (r in 42f..72f) onPick(COF_MINORS[idx].pc, true)
                    }
                },
        ) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            fun pt(angleDeg: Float, radius: Float) = Offset(
                cx + radius * cos(angleDeg * PI.toFloat() / 180f),
                cy + radius * sin(angleDeg * PI.toFloat() / 180f),
            )
            val u = size.height / 232f
            val c = Offset(cx, cy)
            drawCircle(Brush.radialGradient(listOf(p.goldGlow, Color.Transparent), c, 116f * u), 116f * u, c)
            fun arc(color: Color, r: Float, start: Float, sweep: Float, width: Float) = drawArc(
                color, start, sweep, false, Offset(cx - r * u, cy - r * u),
                androidx.compose.ui.geometry.Size(2 * r * u, 2 * r * u), style = Stroke(width * u),
            )
            listOf(0f, 180f).forEach { a ->
                drawLine(p.gold.copy(alpha = 0.3f), pt(a, 103f * u), pt(a, 140f * u), 0.7f * u)
                arc(p.gold.copy(alpha = 0.45f), 114f, a - 48f, 96f, 0.7f)
                arc(p.gold.copy(alpha = 0.22f), 130f, a - 36f, 72f, 0.7f)
                drawCircle(p.gold.copy(alpha = 0.25f), 6f * u, pt(a, 114f * u))
                drawCircle(p.gold, 2.8f * u, pt(a, 114f * u))
                listOf(-30f, 30f).forEach { d -> drawCircle(p.gold, 1.5f * u, pt(a + d, 114f * u)) }
            }
            // glass face and rim
            drawCircle(Brush.radialGradient(listOf(p.card, lerp(p.card, p.gold, 0.12f)), c, 102f * u), 102f * u, c)
            drawCircle(p.gold.copy(alpha = 0.45f), 102f * u, c, style = Stroke(1.2f * u))
            val major = scale.mode !in minorish
            val relMajor = rel.quality in MAJOR_FAMILY
            // one rounded key: fill + fat round-joined stroke of the same colour
            fun key(mid: Float, w: Float, at: Float, fill: Color, edge: Color) {
                val round = 3.5f
                val half = 14f - round / mid * 57.3f
                fun box(r: Float) = androidx.compose.ui.geometry.Rect(c, r * u)
                val path = Path().apply {
                    arcTo(box(mid + w / 2 - round), at - half, 2 * half, true)
                    arcTo(box(mid - w / 2 + round), at + half, -2 * half, false)
                    close()
                }
                drawPath(path, edge, style = Stroke((2 * round + 1.6f) * u, join = StrokeJoin.Round))
                val glass = Brush.radialGradient(listOf(fill, lerp(fill, Color.White, 0.16f)), c, (mid + w / 2) * u)
                drawPath(path, glass, style = Stroke((2 * round - 0.4f) * u, join = StrokeJoin.Round))
                drawPath(path, glass)
            }
            fun ring(keys: List<CoFKey>, outer: Boolean) = keys.forEachIndexed { i, k ->
                val mid = if (outer) 85f else 56f
                val at = -90f + i * 30f
                val on = outer == major && k.pc == scale.rootPc
                val related = !on && outer == relMajor && k.pc == rel.rootPc
                val spot = pt(at, mid * u)
                if (on && outer) {
                    arc(p.gold.copy(alpha = 0.18f), mid, at - 17f, 34f, 38f)
                    arc(p.gold.copy(alpha = 0.3f), mid, at - 15f, 30f, 32f)
                }
                val tint = if (p.bg.red > 0.5f) p.gold else Color(0xFF9DB4D8)
                val fill = when {
                    on && outer -> p.gold
                    related && outer -> lerp(p.pill, p.gold, 0.4f)
                    else -> lerp(p.card, tint, 0.17f)
                }
                key(mid, if (outer) 27f else 24f, at, fill, if (on || related) p.gold else lerp(p.card, tint, 0.45f))
                if (!outer && (on || related)) {
                    drawCircle(p.gold.copy(alpha = 0.3f), 16f * u, spot)
                    drawCircle(if (on) p.gold else lerp(p.pill, p.gold, 0.55f), 12f * u, spot)
                    drawCircle(p.gold, 12f * u, spot, style = Stroke(1.2f * u))
                }
                val layout = tm.measure(k.name.replace("b", "♭"), TextStyle(
                    fontSize = ((if (outer) 12f else 8.5f) * u).toDp().toSp(),
                    fontWeight = FontWeight.Bold, color = if (on) p.onGold else p.fg))
                drawText(layout, topLeft = Offset(spot.x - layout.size.width / 2f, spot.y - layout.size.height / 2f))
            }
            ring(COF_MAJORS, true)
            ring(COF_MINORS, false)
            val web = List(6) { pt(it * 60f - 90f, 42f * u) }
            web.forEachIndexed { i, a ->
                web.drop(i + 1).forEach { drawLine(p.gold.copy(alpha = 0.16f), a, it, 0.8f * u) }
                drawCircle(p.gold.copy(alpha = 0.6f), 1.6f * u, a)
            }
            // chord tones sit on the inner edge of the ring, so lines never cross a label
            val tones = pcs.sortedBy { it * 7 % 12 }
            val points = tones.map { pt(-90f + (it * 7 % 12) * 30f, 42f * u) }
            points.forEachIndexed { i, a ->
                val b = points[(i + 1) % points.size]
                drawLine(p.gold.copy(alpha = 0.22f), a, b, 4f * u, StrokeCap.Round)
                drawLine(p.gold, a, b, 1.2f * u, StrokeCap.Round)
            }
            points.forEachIndexed { i, a ->
                val isRoot = tones[i] == pcs.first()
                drawCircle(p.gold.copy(alpha = 0.3f), (if (isRoot) 6.5f else 4.5f) * u, a)
                drawCircle(p.gold, (if (isRoot) 3.6f else 2.4f) * u, a)
            }
        }
    }
}

/* ── dual-halo energy node ── */
@Composable
private fun EnergyNode(p: MTPalette, chord: DiatonicChord, isActive: Boolean, onTap: () -> Unit) {
    Box(
        Modifier
            .size(46.dp)
            .drawBehind {
                val r = size.minDimension / 2f
                if (isActive) drawCircle(Brush.radialGradient(listOf(p.gold.copy(alpha = 0.55f), Color.Transparent), radius = r * 1.35f), r * 1.35f)
                drawCircle(p.gold.copy(alpha = if (isActive) 0.9f else 0.3f), r - 0.5.dp.toPx(), style = Stroke(1.dp.toPx()))
            }
            .padding(3.dp)
            .clip(CircleShape)
            .background(Brush.verticalGradient(listOf(lerp(p.pill, p.fg, 0.1f), p.pill)))
            .border(1.2.dp, if (isActive) p.gold else lerp(p.border, p.fg, 0.2f), CircleShape)
            .clickable(onClick = onTap),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                chord.symbol, maxLines = 1, lineHeight = 11.sp, fontWeight = FontWeight.Bold,
                fontSize = if (chord.symbol.length >= 5) 7.sp else 10.sp,
                color = if (isActive) p.gold else p.fg,
            )
            Text("${chord.degree}•${chord.roman}", maxLines = 1, lineHeight = 8.sp, fontSize = 6.sp, color = p.muted)
        }
    }
}

/* ── tactile 3D glass scale deck ── */
@Composable
private fun ScaleDeck(
    p: MTPalette,
    scale: ScaleNotes,
    instrument: DeckInstrument,
    fretWinIdx: Int,
    activePcs: List<Int>,
    shape: List<Int>?,
    onPluck: (Int) -> Unit,
) {
    Box(
        Modifier
            .fillMaxWidth()
            .height(128.dp)
            .graphicsLayer { rotationX = 34f; cameraDistance = 8f * density },
    ) {
        if (instrument == DeckInstrument.PIANO) {
            val tray = RoundedCornerShape(12.dp)
            Box(Modifier.fillMaxSize().padding(top = 16.dp).shadow(10.dp, tray).clip(tray).background(lerp(p.keyBottom, p.fg, 0.2f)))
            Box(Modifier.fillMaxSize().padding(start = 5.dp, end = 5.dp, bottom = 6.dp)) {
                PianoDeck(p, scale, activePcs, onPluck)
            }
        } else {
            val slab = RoundedCornerShape(10.dp)
            // front edge of the neck, then the playing surface raised above it
            Box(Modifier.fillMaxSize().shadow(12.dp, slab).clip(slab).background(lerp(p.fretSurface, p.fretWire, 0.7f))) {
                Box(
                    Modifier.fillMaxSize().padding(bottom = 9.dp).clip(slab)
                        .background(Brush.verticalGradient(listOf(lerp(p.fretSurface, p.fg, 0.14f), p.fretSurface)))
                        .border(1.dp, p.fg.copy(alpha = 0.22f), slab),
                ) { FretDeck(p, scale, instrument, fretWinIdx, activePcs, shape, onPluck) }
            }
        }
    }
}

/* a key with thickness: darker front face under a glossy top face */
@Composable
private fun Key3D(p: MTPalette, modifier: Modifier, top: Color, bottom: Color, edge: Color, depth: Int, content: @Composable () -> Unit) {
    val shape = RoundedCornerShape(7.dp)
    Box(modifier.shadow(6.dp, shape).clip(shape).background(lerp(bottom, Color.Black, 0.35f))) {
        Box(
            Modifier.fillMaxSize().padding(bottom = depth.dp).clip(shape)
                .background(Brush.verticalGradient(listOf(top, bottom)))
                .border(1.dp, Brush.verticalGradient(listOf(edge.copy(alpha = 0.35f), edge)), shape),
            contentAlignment = Alignment.BottomCenter,
        ) { content() }
    }
}

/* piano: 2-tier 3D glass keyboard over a fixed C..B octave; scale/chord
 * tones light up by pitch class, the scale root glows solid gold */
@Composable
private fun PianoDeck(p: MTPalette, scale: ScaleNotes, activePcs: List<Int>, onPluck: (Int) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val w7 = maxWidth / 7f
        val gloss = p.fg.copy(alpha = 0.28f)
        Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(100.dp)) {
            listOf(0, 2, 4, 5, 7, 9, 11).forEachIndexed { i, pc ->
                val degree = scale.degreeOf(pc)
                val isRoot = pc == activePcs.first()
                val tone = pc in activePcs
                val top = if (isRoot) lerp(p.gold, Color.White, 0.3f) else lerp(p.keyTop, p.fg, 0.2f)
                val bottom = if (isRoot) p.gold else lerp(p.keyBottom, p.fg, 0.08f)
                Key3D(p, Modifier.weight(1f).fillMaxSize().padding(horizontal = 1.5.dp).clickable { onPluck(60 + pc) },
                    top, bottom, if (isRoot) p.gold else gloss, 9) {
                    Column(Modifier.padding(bottom = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        // small gold bead marks the other chord notes
                        Box(Modifier.size(6.dp).clip(CircleShape).background(if (tone && !isRoot) p.gold else Color.Transparent))
                        Spacer(Modifier.height(3.dp))
                        Text(
                            degree?.let { scale.names[it - 1] } ?: "CDEFGAB"[i].toString(),
                            fontSize = 12.sp, fontWeight = FontWeight.Bold,
                            color = if (isRoot) p.onGold else if (degree != null) p.fg else p.muted,
                        )
                        Text(degree?.toString() ?: " ", fontSize = 8.sp, color = if (isRoot) p.onGold else p.muted)
                    }
                }
            }
        }
        // raised 2+3 accidentals
        listOf(1, 3, 6, 8, 10).forEachIndexed { j, pc ->
            val k = listOf(1, 2, 4, 5, 6)[j]
            val isRoot = pc == activePcs.first()
            val degree = scale.degreeOf(pc)
            val tone = pc in activePcs
            val top = if (isRoot) lerp(p.gold, Color.White, 0.3f) else lerp(p.accTop, Color.White, 0.18f)
            Key3D(p, Modifier.offset(x = w7 * k - 12.dp).size(width = 24.dp, height = 60.dp).clickable { onPluck(60 + pc) },
                top, if (isRoot) p.gold else p.accBottom, if (isRoot || tone) p.gold else Color.White.copy(alpha = 0.3f), 9) {
                if (degree != null || tone) Text(
                    degree?.let { scale.names[it - 1] } ?: pitchNameDefault(pc),
                    Modifier.padding(bottom = 4.dp), fontSize = 8.sp, fontWeight = FontWeight.Bold,
                    color = if (isRoot) p.onGold else p.gold,
                )
            }
        }
    }
}

/* fretboard: open-string tuning column + metallic wires + position dots +
 * circular note badges (root solid gold / chord tones translucent /
 * scale tones frosted) — tap plucks the exact pitch */
@Composable
private fun FretDeck(
    p: MTPalette,
    scale: ScaleNotes,
    instrument: DeckInstrument,
    fretWinIdx: Int,
    activePcs: List<Int>,
    shape: List<Int>?,
    onPluck: (Int) -> Unit,
) {
    val standard = tuningFor(instrument) ?: return
    val lowOnTop = instrument == DeckInstrument.GUITAR
    val tuning = if (lowOnTop) StringTuning(standard.openMidis.reversed(), standard.labels.reversed()) else standard
    val window = FRET_WINDOWS[fretWinIdx].first
    val first = window.first
    val count = window.count()
    val tm = rememberTextMeasurer(cacheSize = 48)
    androidx.compose.foundation.Canvas(
        Modifier
            .fillMaxSize()
            .pointerInput(instrument, fretWinIdx) {
                detectTapGestures { pos ->
                    val w = size.width.toFloat()
                    val h = size.height.toFloat()
                    val left = 32.dp.toPx()
                    val colW = (w - left - 6.dp.toPx()) / count
                    val n = tuning.openMidis.size
                    val top = 12.dp.toPx()
                    val gap = (h - 24.dp.toPx()) / (n - 1)
                    if (pos.x < left) {
                        val s = ((pos.y - top) / gap).roundToInt().coerceIn(0, n - 1)
                        onPluck(tuning.openMidis[s])
                    } else {
                        val fret = first + ((pos.x - left) / colW).toInt().coerceIn(0, count - 1)
                        val s = ((pos.y - top) / gap).roundToInt().coerceIn(0, n - 1)
                        onPluck(fretMidi(tuning.openMidis[s], fret))
                    }
                }
            },
    ) {
        val n = tuning.openMidis.size
        val left = 32.dp.toPx()
        val right = size.width - 6.dp.toPx()
        val colW = (right - left) / count
        val top = 12.dp.toPx()
        val gap = (size.height - 24.dp.toPx()) / (n - 1)
        fun y(s: Int) = top + s * gap
        fun cellCenter(f: Int) = left + (f - first + 0.5f) * colW
        // open string labels (tappable column — tap plucks the open pitch)
        tuning.labels.forEachIndexed { s, label ->
            val layout = tm.measure(
                label.filter { !it.isDigit() },
                TextStyle(fontSize = 8.sp, fontWeight = FontWeight.SemiBold, color = p.muted),
            )
            drawText(layout, topLeft = Offset(4.dp.toPx(), y(s) - layout.size.height / 2f))
        }
        // nut + metallic fret wires at every cell boundary inside the window
        if (first == 1) drawLine(p.fg.copy(alpha = 0.45f), Offset(left, 6.dp.toPx()), Offset(left, size.height - 6.dp.toPx()), strokeWidth = 2.6.dp.toPx())
        for (b in 0..count) {
            val wireX = left + b * colW
            if (b == 0) continue
            drawLine(Color.Black.copy(alpha = 0.3f), Offset(wireX + 1.5.dp.toPx(), 6.dp.toPx()), Offset(wireX + 1.5.dp.toPx(), size.height - 6.dp.toPx()), strokeWidth = 1.8.dp.toPx())
            drawLine(p.fretWire, Offset(wireX, 6.dp.toPx()), Offset(wireX, size.height - 6.dp.toPx()), strokeWidth = 1.1.dp.toPx())
        }
        // strings (graduated thickness — bass 1.4→2.75dp per spec)
        tuning.openMidis.forEachIndexed { s, _ ->
            val th = when (instrument) {
                DeckInstrument.BASS -> 1.4f + s * 0.45f
                DeckInstrument.GUITAR -> 1.8f - s * 0.14f
                DeckInstrument.UKE -> 1.2f + s * 0.16f
                else -> 1.5f
            }
            drawLine(Color.Black.copy(alpha = 0.3f), Offset(left, y(s) + 2.dp.toPx()), Offset(right, y(s) + 2.dp.toPx()), strokeWidth = th.dp.toPx())
            drawLine(lerp(p.fretWire, p.gold, 0.35f), Offset(left, y(s)), Offset(right, y(s)), strokeWidth = th.dp.toPx(), cap = StrokeCap.Round)
        }
        // position dots 3,5,7,9 single / 12 double (drawn on the wood, mid-strings)
        val midY = (y(n / 2 - 1) + y(n / 2)) / 2f
        listOf(3, 5, 7, 9, 12).forEach { f ->
            if (f in window) {
                drawCircle(p.fretWire.copy(alpha = 0.6f), radius = 3.2.dp.toPx(), center = Offset(cellCenter(f), midY))
                if (f == 12) drawCircle(p.fretWire.copy(alpha = 0.6f), radius = 3.2.dp.toPx(), center = Offset(cellCenter(f), y(n / 2 - 1) - gap * 0.5f))
            }
        }
        // note badges — only scale tones get a badge
        tuning.openMidis.forEachIndexed { s, open ->
            for (f in window) {
                val midi = fretMidi(open, f)
                val pc = midi % 12
                val degree = scale.degreeOf(pc)
                if (degree == null && pc !in activePcs) continue
                val isRoot = pc == scale.rootPc
                val isChordTone = !isRoot && pc in activePcs
                val c = Offset(cellCenter(f), y(s))
                // ring = the chord library's fingering (its strings run low to high)
                if (shape?.getOrNull(if (lowOnTop) s else n - 1 - s) == f) drawCircle(p.gold.copy(alpha = 0.55f), 11.dp.toPx(), c)
                val r = if (n >= 6) 9.dp.toPx() else 10.5.dp.toPx()
                val bead = if (isRoot || isChordTone) p.gold else lerp(p.pill, p.fg, 0.38f)
                drawCircle(Color.Black.copy(alpha = 0.35f), r, c + Offset(0f, 2.5.dp.toPx()))
                if (isRoot || isChordTone) drawCircle(p.gold.copy(alpha = 0.3f), r * 1.35f, c)
                drawCircle(
                    Brush.radialGradient(listOf(lerp(bead, Color.White, 0.4f), bead), c - Offset(r * 0.3f, r * 0.4f), r * 1.3f),
                    radius = r,
                    center = c,
                )
                drawCircle(
                    when {
                        isRoot -> p.gold
                        isChordTone -> p.gold
                        else -> p.border
                    },
                    radius = r,
                    center = c,
                    style = Stroke(if (isChordTone) 1.4.dp.toPx() else 1.dp.toPx()),
                )
                val layout = tm.measure(
                    degree?.let { scale.names[it - 1] } ?: pitchNameDefault(pc),
                    TextStyle(
                        fontSize = 8.5.sp, fontWeight = FontWeight.Bold,
                        color = when {
                            isRoot -> p.onGold
                            isChordTone -> p.onGold
                            else -> p.fg
                        },
                    ),
                )
                drawText(layout, topLeft = Offset(c.x - layout.size.width / 2f, c.y - layout.size.height / 2f))
            }
        }
    }
}

/* ── live harmonic waveform: dual golden sines from the chord's frequency
 * ratios + 28 animated spectrum bars (one animation source, canvas-only) ── */
@Composable
private fun HarmonicWaveform(p: MTPalette, intervals: List<Int>, hit: Int, modifier: Modifier) {
    val energy = remember { Animatable(0.6f) }
    LaunchedEffect(hit) {
        if (hit > 0) { energy.snapTo(1f); energy.animateTo(0.6f, tween(1600)) }
    }
    val anim = rememberInfiniteTransition(label = "wave")
    val phase by anim.animateFloat(
        initialValue = 0f,
        targetValue = (2 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            tween(durationMillis = 3000, easing = LinearEasing),
        ),
        label = "phase",
    )
    val i1 = intervals.getOrElse(1) { 4 }
    val i2 = intervals.getOrElse(2) { 7 }
    androidx.compose.foundation.Canvas(modifier) {
        val w = size.width
        val h = size.height
        val mid = h * 0.42f
        val amp = h * 0.32f * energy.value
        val k1 = 1f + i1 * 0.25f
        val k2 = 1f + i2 * 0.25f
        // wave 1 (third ratio)
        val path1 = Path()
        val path2 = Path()
        val steps = 60
        for (s in 0..steps) {
            val x = w * s / steps.toFloat()
            val t = x / w
            val env = 0.35f + 0.65f * kotlin.math.abs(kotlin.math.sin(PI.toFloat() * 2.5f * t + phase * 0.5f))
            val y1 = mid - env * amp * kotlin.math.sin(2 * PI.toFloat() * k1 * t + phase)
            val y2 = mid + env * amp * 0.8f * kotlin.math.sin(2 * PI.toFloat() * k2 * t - phase * 0.8f)
            if (s == 0) {
                path1.moveTo(x, y1); path2.moveTo(x, y2)
            } else {
                path1.lineTo(x, y1); path2.lineTo(x, y2)
            }
        }
        val fill = Path().apply { addPath(path1); lineTo(w, h); lineTo(0f, h); close() }
        drawPath(fill, Brush.verticalGradient(listOf(p.gold.copy(alpha = 0.28f), Color.Transparent)))
        drawPath(path1, p.gold.copy(alpha = 0.95f), style = Stroke(1.8.dp.toPx(), cap = StrokeCap.Round))
        drawPath(path2, p.gold.copy(alpha = 0.45f), style = Stroke(1.4.dp.toPx(), cap = StrokeCap.Round))
        val echo = Path()
        for (n in 0..60) {
            val t = n / 60f
            val y = mid + amp * 0.45f * kotlin.math.sin(2 * PI.toFloat() * (k1 + k2) * t + phase * 1.3f)
            if (n == 0) echo.moveTo(0f, y) else echo.lineTo(w * t, y)
        }
        drawPath(echo, p.gold.copy(alpha = 0.25f), style = Stroke(0.8.dp.toPx()))
        // spectrum bars along the baseline
        val bars = 56
        val barW = w / bars
        val base = h - 3.dp.toPx()
        for (b in 0 until bars) {
            val v = kotlin.math.abs(kotlin.math.sin(phase * 1.7f + b * 0.55f) * kotlin.math.cos(phase * 0.6f + b * 0.13f))
            val tone = intervals[b % intervals.size]
            val bh = 2.dp.toPx() + kotlin.math.abs(kotlin.math.sin(phase * (3 + tone) + b * 0.7f)) * h * 0.34f * energy.value * (0.25f + 0.75f * kotlin.math.abs(kotlin.math.sin(b * 0.23f)))
            drawRoundRect(
                p.gold.copy(alpha = 0.25f + 0.55f * v),
                topLeft = Offset(b * barW + barW * 0.18f, base - bh),
                size = androidx.compose.ui.geometry.Size(barW * 0.64f, bh),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(1.5.dp.toPx()),
            )
        }
        drawLine(p.border, Offset(0f, base), Offset(w, base), strokeWidth = 1.dp.toPx())
    }
}
