package com.scriptura.metropulse.ui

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
import com.scriptura.metropulse.theory.DiatonicChord
import com.scriptura.metropulse.theory.DeckInstrument
import com.scriptura.metropulse.theory.FRET_WINDOWS
import com.scriptura.metropulse.theory.INTERVAL_ROWS
import com.scriptura.metropulse.theory.MAJOR_PILL_QUALITIES
import com.scriptura.metropulse.theory.SEVENTH_PILL_QUALITIES
import com.scriptura.metropulse.theory.ScaleMode
import com.scriptura.metropulse.theory.ScaleNotes
import com.scriptura.metropulse.theory.buildScale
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
        color = p.muted,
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
    var slots by remember { mutableStateOf(listOf<DiatonicChord?>(null, null, null, null)) }
    var selSlot by remember { mutableStateOf(0) }
    var looping by remember { mutableStateOf(false) }
    var loopIdx by remember { mutableStateOf(-1) }

    val audio = remember { ChordAudioEngine() }
    DisposableEffect(Unit) { onDispose { audio.release() } }

    val mode = ScaleMode.entries[modeIdx]
    val scale = remember(rootPc, modeIdx) { buildScale(rootPc, mode) }
    val dia = remember(scale, sevenths) { diatonicChords(scale, sevenths) }
    val rel = remember(active) { relativeChord(active.rootPc, active.quality) }
    val activePcs = remember(active) { active.quality.voicing.map { (active.rootPc + it) % 12 }.distinct() }
    val sig = remember(scale) { keySignature(scale.rootPc, scale.mode) }

    fun playChord(root: Int, q: ChordQuality) {
        audio.strumGapMs = artic.staggerMs
        audio.strum(chordlibInstrument(instrument), voicingMidis(root, q, instrument))
    }
    fun pluck(midi: Int) {
        audio.strumGapMs = 0
        audio.pluck(chordlibInstrument(instrument), midi)
    }

    // 4-slot looper — 680ms per chord, respecting the active articulation
    LaunchedEffect(looping, slots, artic, instrument, rootPc, active) {
        if (!looping) { loopIdx = -1; return@LaunchedEffect }
        val seq = slots.filterNotNull().ifEmpty { listOf(dia[0]) }
        while (true) {
            for ((i, s) in seq.withIndex()) {
                loopIdx = i
                playChord(s.rootPc, s.quality)
                delay(680)
            }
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
                Modifier.size(34.dp).clip(CircleShape).background(p.pill).clickable { onBack() },
                contentAlignment = Alignment.Center,
            ) { ScArrowLeft(Modifier.size(17.dp), p.fg) }
            Spacer(Modifier.width(10.dp))
            Column {
                Text("Music Theory", fontFamily = ScDisplay, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = p.fg)
                Text("Harmonic Spatial Studio", fontFamily = ScBody, fontSize = 11.sp, color = p.muted)
            }
            Spacer(Modifier.weight(1f))
            // theme toggle: 34dp glass square, gold border, 5-node constellation
            Box(
                Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(p.card)
                    .border(1.dp, p.gold, RoundedCornerShape(10.dp))
                    .clickable { mtDark = !mtDark },
                contentAlignment = Alignment.Center,
            ) { ConstellationIcon(Modifier.size(18.dp), p.gold) }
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
                        .clickable {
                            rootPc = pc
                            active = ChordSel(pc, active.quality)
                            playChord(pc, active.quality)
                        },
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
            active = active,
            rel = rel,
            onPick = { pc, toMinor ->
                val m = if (toMinor) ScaleMode.NATURAL_MINOR else ScaleMode.MAJOR
                modeIdx = ScaleMode.entries.indexOf(m)
                rootPc = pc
                active = ChordSel(pc, active.quality)
                playChord(pc, active.quality)
            },
        )
        Spacer(Modifier.height(6.dp))
        val (relType, relName) = relativeKeyReadout(scale)
        Text(
            "${scale.rootName} ${scale.mode.label} • $relType: $relName • ${sig.text}",
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center,
            fontFamily = ScBody, fontSize = 11.sp, color = p.fg, lineHeight = 15.sp,
        )

        Spacer(Modifier.height(14.dp))

        // ── scale modes & energy nodes ──
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            MtSectionLabel("SCALE MODES & ENERGY NODES", p, Modifier.weight(1f))
            Segmented(
                options = listOf("Triads", "7ths"),
                selectedIdx = if (sevenths) 1 else 0,
                p = p,
                onSelect = { sevenths = it == 1 },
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
                        .clickable { modeIdx = i }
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
        Spacer(Modifier.height(4.dp))
        Text(
            "${scale.mode.spacing}  •  ${scale.names.joinToString(" ")}",
            fontSize = 9.5.sp, color = p.muted, fontFamily = ScBody,
        )
        Spacer(Modifier.height(10.dp))
        // dual-halo energy nodes
        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(dia.size) { i ->
                EnergyNode(
                    p = p,
                    chord = dia[i],
                    isActive = dia[i].rootPc == active.rootPc && dia[i].quality == active.quality,
                    onTap = {
                        active = ChordSel(dia[i].rootPc, dia[i].quality)
                        playChord(dia[i].rootPc, dia[i].quality)
                        slots = slots.toMutableList().also { it[selSlot] = dia[i] }
                    },
                )
            }
        }

        Spacer(Modifier.height(14.dp))

        // ── tactile 3D glass scale deck ──
        MtSectionLabel("TACTILE 3D GLASS SCALE DECK", p)
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            // tappable Fret Span Badge — only when a string instrument is
            // selected (spec §5); Piano plays the fixed C–B octave instead
            if (instrument != DeckInstrument.PIANO) {
                val win = FRET_WINDOWS[fretWinIdx]
                Box(
                    Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(p.pill)
                        .border(1.dp, p.border, RoundedCornerShape(8.dp))
                        .clickable { fretWinIdx = (fretWinIdx + 1) % FRET_WINDOWS.size }
                        .padding(horizontal = 9.dp, vertical = 4.dp),
                ) {
                    Text(win.second, fontSize = 9.5.sp, fontWeight = FontWeight.SemiBold, color = p.gold, fontFamily = ScBody)
                }
            }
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
            onPluck = { pluck(it) },
        )

        Spacer(Modifier.height(14.dp))

        // ── unified 2-column glass card: synthesis + telemetry ──
        Column(
            Modifier
                .fillMaxWidth()
                .shadow(8.dp, RoundedCornerShape(14.dp))
                .clip(RoundedCornerShape(14.dp))
                .background(p.card)
                .border(1.dp, p.border, RoundedCornerShape(14.dp))
                .padding(10.dp),
        ) {
            Row(Modifier.fillMaxWidth()) {
                // LEFT — chord synthesis
                Column(Modifier.weight(1.45f)) {
                    MtSectionLabel("CHORD SYNTHESIS", p)
                    Spacer(Modifier.height(7.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(p.pill)
                                .border(1.dp, p.border, RoundedCornerShape(8.dp))
                                .clickable {
                                    artic = Articulation.entries[(artic.ordinal + 1) % Articulation.entries.size]
                                    playChord(active.rootPc, active.quality)
                                }
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                        ) { Text(artic.label, fontSize = 9.5.sp, fontWeight = FontWeight.SemiBold, color = p.gold, fontFamily = ScBody) }
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(p.pill)
                                .border(1.dp, p.border, RoundedCornerShape(8.dp))
                                .clickable { playChord(rel.rootPc, rel.quality) }
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                        ) { Text("Rel: ${rel.symbol}", fontSize = 9.5.sp, fontWeight = FontWeight.SemiBold, color = p.gold, fontFamily = ScBody) }
                    }
                    Spacer(Modifier.height(7.dp))
                    HarmonicWaveform(p = p, active = active, modifier = Modifier.fillMaxWidth().height(52.dp))
                    Spacer(Modifier.height(9.dp))
                    // 2×2 chord voicing pills
                    val qualities = if (sevenths) SEVENTH_PILL_QUALITIES else MAJOR_PILL_QUALITIES
                    qualities.chunked(2).forEach { rowQ ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            rowQ.forEach { q ->
                                val sel = q == active.quality
                                Column(
                                    Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(9.dp))
                                        .background(if (sel) p.gold else p.pill)
                                        .border(1.dp, if (sel) p.gold else p.border, RoundedCornerShape(9.dp))
                                        .clickable {
                                            active = ChordSel(active.rootPc, q)
                                            playChord(active.rootPc, q)
                                        }
                                        .padding(vertical = 5.dp, horizontal = 4.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    Text(
                                        pitchNameDefault(active.rootPc) + q.suffix,
                                        fontSize = 11.sp, fontWeight = FontWeight.Bold,
                                        color = if (sel) p.onGold else p.fg,
                                    )
                                    Text(q.recipe, fontSize = 7.5.sp, color = if (sel) p.onGold.copy(alpha = 0.8f) else p.muted)
                                }
                            }
                            if (rowQ.size == 1) Spacer(Modifier.weight(1f))
                        }
                        Spacer(Modifier.height(6.dp))
                    }
                    // progression builder
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        PresetChip(p, "I–V–vi–IV") {
                            slots = listOf(dia[0], dia[4], dia[5], dia[3])
                        }
                        PresetChip(p, "ii–V–I") { slots = listOf(dia[1], dia[4], dia[0], null) }
                        Spacer(Modifier.weight(1f))
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (looping) p.dissonant.copy(alpha = 0.15f) else p.gold)
                                .border(1.dp, if (looping) p.dissonant else p.gold, RoundedCornerShape(8.dp))
                                .clickable { looping = !looping }
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                        ) {
                            Text(
                                if (looping) "Stop" else "Loop",
                                fontSize = 10.sp, fontWeight = FontWeight.Bold,
                                color = if (looping) p.dissonant else p.onGold,
                            )
                        }
                    }
                    Spacer(Modifier.height(7.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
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
                                    s?.roman ?: "–",
                                    fontSize = 11.sp, fontWeight = FontWeight.Bold,
                                    color = when { inLoop -> p.onGold; s != null -> p.fg; else -> p.muted },
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.width(10.dp))
                // RIGHT — interval telemetry
                Column(Modifier.weight(1f)) {
                    MtSectionLabel("INTERVAL TELEMETRY", p)
                    Spacer(Modifier.height(7.dp))
                    INTERVAL_ROWS.forEach { row ->
                        val isOn = row.semitones in active.quality.voicing.map { it % 12 }
                        Row(
                            Modifier.fillMaxWidth().padding(vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                Modifier
                                    .size(width = 22.dp, height = 14.dp)
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(
                                        when (row.quality) {
                                            "Perfect" -> p.perfect
                                            "Consonant" -> p.consonant
                                            else -> p.dissonant
                                        }
                                    ),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                row.label,
                                fontSize = 10.sp,
                                fontWeight = if (isOn) FontWeight.Bold else FontWeight.Normal,
                                color = p.fg.copy(alpha = if (isOn) 1f else 0.45f),
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                "• ${row.semitones}st",
                                fontSize = 9.sp,
                                fontWeight = if (isOn) FontWeight.SemiBold else FontWeight.Normal,
                                color = p.muted.copy(alpha = if (isOn) 1f else 0.5f),
                            )
                        }
                    }
                }
            }
        }

        // bottom tail: the content scrolls under the floating glass pill bar
        Spacer(Modifier.navigationBarsPadding().height(70.dp))
    }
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
private fun PresetChip(p: MTPalette, label: String, onApply: () -> Unit) {
    Box(
        Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(p.pill)
            .border(1.dp, p.border, RoundedCornerShape(8.dp))
            .clickable { onApply() }
            .padding(horizontal = 7.dp, vertical = 5.dp),
    ) {
        Text(label, fontSize = 9.sp, fontWeight = FontWeight.SemiBold, color = p.fg, fontFamily = ScBody)
    }
}

/* ── 5-node golden constellation (theme toggle icon) ── */
@Composable
private fun ConstellationIcon(modifier: Modifier, color: Color) {
    androidx.compose.foundation.Canvas(modifier) {
        val r = size.minDimension / 2f
        val c = Offset(size.width / 2f, size.height / 2f)
        val pts = List(5) { i ->
            val a = (-90 + i * 72) * PI.toFloat() / 180f
            Offset(c.x + r * 0.78f * cos(a), c.y + r * 0.78f * sin(a))
        }
        for (i in 0..4) {
            drawLine(color, pts[i], pts[(i + 1) % 5], strokeWidth = 1.1.dp.toPx(), alpha = 0.85f)
        }
        pts.forEach { drawCircle(color, radius = 1.4.dp.toPx(), center = it) }
        drawCircle(color, radius = 2.dp.toPx(), center = c, style = Stroke(0.9.dp.toPx()), alpha = 0.9f)
    }
}

/* ── Holographic Circle-of-Fifths orb ── */
@Composable
private fun TheoryOrb(
    p: MTPalette,
    scale: ScaleNotes,
    active: ChordSel,
    rel: ChordSel,
    onPick: (pc: Int, toMinor: Boolean) -> Unit,
) {
    val tm = rememberTextMeasurer(cacheSize = 48)
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        androidx.compose.foundation.Canvas(
            Modifier
                .size(216.dp)
                .pointerInput(Unit) {
                    detectTapGestures { pos ->
                        val c = Offset(size.width / 2f, size.height / 2f)
                        val dx = pos.x - c.x
                        val dy = pos.y - c.y
                        val r = kotlin.math.sqrt(dx * dx + dy * dy)
                        val deg = ((atan2(dy, dx) * 180f / PI.toFloat() + 90f) + 360f) % 360f // clockwise from 12 o'clock
                        val idx = ((deg / 30f).roundToInt() % 12 + 12) % 12
                        if (r in (70.dp.toPx()..100.dp.toPx())) {
                            onPick(COF_MAJORS[idx].pc, false)
                        } else if (r in (40.dp.toPx()..69.dp.toPx())) {
                            onPick(COF_MINORS[idx].pc, true)
                        }
                    }
                },
        ) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            fun pt(angleDeg: Float, radius: Float) = Offset(
                cx + radius * cos(angleDeg * PI.toFloat() / 180f),
                cy + radius * sin(angleDeg * PI.toFloat() / 180f),
            )
            // ambient golden glow
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(p.goldGlow, Color.Transparent),
                    center = Offset(cx, cy),
                    radius = 108.dp.toPx(),
                ),
                radius = 108.dp.toPx(),
                center = Offset(cx, cy),
            )
            // wedge dividers + rings
            val ringColor = p.border
            for (i in 0..11) {
                val a = -75f + i * 30f
                drawLine(ringColor, pt(a, 45.dp.toPx()), pt(a, 99.dp.toPx()), strokeWidth = 1.dp.toPx())
            }
            drawCircle(ringColor, radius = 99.dp.toPx(), center = Offset(cx, cy), style = Stroke(1.dp.toPx()))
            drawCircle(ringColor.copy(alpha = 0.7f), radius = 71.dp.toPx(), center = Offset(cx, cy), style = Stroke(1.dp.toPx()))
            drawCircle(ringColor.copy(alpha = 0.7f), radius = 45.dp.toPx(), center = Offset(cx, cy), style = Stroke(1.dp.toPx()))
            // constellation polygon — pitch classes of the active chord
            val polyR = 29.dp.toPx()
            val sorted = active.quality.voicing.map { (active.rootPc + it) % 12 }.distinct().sorted()
            val pts = sorted.map { pc -> pt(-90f + pc * 30f, polyR) }
            for (i in pts.indices) {
                drawLine(p.gold.copy(alpha = 0.85f), pts[i], pts[(i + 1) % pts.size], strokeWidth = 1.8.dp.toPx(), cap = StrokeCap.Round)
            }
            pts.forEach { drawCircle(p.gold, radius = 1.75f.dp.toPx(), center = it) }
            // node highlight decisions
            val majorMode = scale.mode !in minorish
            val goldOuterPc = if (majorMode) scale.rootPc else -1
            val goldInnerPc = if (majorMode) -1 else scale.rootPc
            val relOuterPc = if (rel.quality in MAJOR_FAMILY) rel.rootPc else -1
            val relInnerPc = if (rel.quality in MAJOR_FAMILY) -1 else rel.rootPc
            // outer ring nodes (12 major keys)
            COF_MAJORS.forEachIndexed { i, k ->
                val center = pt(-90f + i * 30f, 85.dp.toPx())
                val isGold = k.pc == goldOuterPc
                val isRel = k.pc == relOuterPc && !isGold
                drawCircle(
                    when {
                        isGold -> p.gold
                        isRel -> p.goldGlow
                        else -> p.pill
                    },
                    radius = 13.5.dp.toPx(),
                    center = center,
                )
                drawCircle(
                    when {
                        isGold -> p.gold
                        isRel -> p.gold
                        else -> p.border
                    },
                    radius = 13.5.dp.toPx(),
                    center = center,
                    style = Stroke(if (isRel) 2.dp.toPx() else 1.dp.toPx()),
                )
                val layout = tm.measure(
                    k.name,
                    TextStyle(fontSize = 9.sp, fontWeight = FontWeight.Bold, color = if (isGold) p.onGold else p.fg),
                )
                drawText(layout, topLeft = Offset(center.x - layout.size.width / 2f, center.y - layout.size.height / 2f))
            }
            // inner ring nodes (12 relative minors)
            COF_MINORS.forEachIndexed { i, k ->
                val center = pt(-90f + i * 30f, 55.dp.toPx())
                val isGold = k.pc == goldInnerPc
                val isRel = k.pc == relInnerPc && !isGold
                drawCircle(
                    when {
                        isGold -> p.gold
                        isRel -> p.goldGlow
                        else -> p.card
                    },
                    radius = 12.dp.toPx(),
                    center = center,
                )
                drawCircle(
                    when {
                        isGold -> p.gold
                        isRel -> p.gold
                        else -> p.border
                    },
                    radius = 12.dp.toPx(),
                    center = center,
                    style = Stroke(if (isRel) 2.dp.toPx() else 1.dp.toPx()),
                )
                val layout = tm.measure(
                    k.name,
                    TextStyle(fontSize = 8.sp, fontWeight = FontWeight.Bold, color = if (isGold) p.onGold else p.fg),
                )
                drawText(layout, topLeft = Offset(center.x - layout.size.width / 2f, center.y - layout.size.height / 2f))
            }
        }
    }
}

/* ── dual-halo energy node ── */
@Composable
private fun EnergyNode(p: MTPalette, chord: DiatonicChord, isActive: Boolean, onTap: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier
                .size(42.dp)
                .drawBehind {
                    drawCircle(p.gold.copy(alpha = 0.22f), radius = size.minDimension / 2f, style = Stroke(1.dp.toPx()))
                    drawCircle(p.gold.copy(alpha = 0.10f), radius = size.minDimension / 2f - 3.dp.toPx())
                }
                .clickable(onClick = onTap),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(if (isActive) p.gold else p.pill)
                    .border(1.dp, if (isActive) p.gold else p.border, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    chord.symbol,
                    fontSize = if (chord.symbol.length >= 5) 7.sp else 8.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (isActive) p.onGold else p.fg,
                    maxLines = 1,
                )
            }
        }
        Spacer(Modifier.height(3.dp))
        Text("${chord.degree}•${chord.roman}", fontSize = 7.5.sp, color = p.muted, fontWeight = FontWeight.SemiBold)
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
    onPluck: (Int) -> Unit,
) {
    Box(
        Modifier
            .fillMaxWidth()
            .height(98.dp)
            .shadow(8.dp, RoundedCornerShape(14.dp))
            .clip(RoundedCornerShape(14.dp))
            .background(p.fretSurface),
    ) {
        if (instrument == DeckInstrument.PIANO) {
            PianoDeck(p, scale, activePcs, onPluck)
        } else {
            FretDeck(p, scale, instrument, fretWinIdx, activePcs, onPluck)
        }
    }
}

/* piano: 2-tier 3D glass keyboard over a fixed C..B octave; scale/chord
 * tones light up by pitch class, the scale root glows solid gold */
@Composable
private fun PianoDeck(p: MTPalette, scale: ScaleNotes, activePcs: List<Int>, onPluck: (Int) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val w7 = maxWidth / 7f
        // bottom tier — 7 natural keys
        Row(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(70.dp)) {
            val whitePcs = listOf(0, 2, 4, 5, 7, 9, 11)
            whitePcs.forEachIndexed { i, pc ->
                val degree = scale.degreeOf(pc)
                val isRoot = pc == scale.rootPc
                val isChordTone = !isRoot && pc in activePcs
                val inScale = degree != null
                Column(
                    Modifier
                        .weight(1f)
                        .fillMaxSize()
                        .padding(1.dp)
                        .clip(RoundedCornerShape(bottomStart = 5.dp, bottomEnd = 5.dp))
                        .background(
                            when {
                                isRoot -> Brush.verticalGradient(listOf(p.gold, p.gold.copy(alpha = 0.82f)))
                                isChordTone -> Brush.verticalGradient(listOf(p.gold.copy(alpha = 0.32f), p.gold.copy(alpha = 0.18f)))
                                else -> Brush.verticalGradient(listOf(p.keyTop, p.keyBottom))
                            }
                        )
                        .clickable { onPluck(60 + pc) }
                        .padding(bottom = 5.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Bottom,
                ) {
                    if (inScale && !isRoot) {
                        Text(
                            scale.names[(degree ?: 1) - 1],
                            fontSize = 8.5.sp, fontWeight = FontWeight.Bold, color = p.fg,
                        )
                        Text("$degree", fontSize = 7.sp, color = if (isChordTone) p.gold else p.muted)
                    } else if (isRoot) {
                        Text(
                            scale.names[0],
                            fontSize = 8.5.sp, fontWeight = FontWeight.Bold, color = p.onGold,
                        )
                        Text("1", fontSize = 7.sp, color = p.onGold.copy(alpha = 0.8f))
                    } else {
                        Text(listOf("C", "D", "E", "F", "G", "A", "B")[i], fontSize = 8.5.sp, color = p.muted.copy(alpha = 0.45f))
                    }
                }
            }
        }
        // top tier — raised 2+3 accidental keys
        val blackPcs = listOf(1, 3, 6, 8, 10)
        blackPcs.forEachIndexed { j, pc ->
            val k = listOf(1, 2, 4, 5, 6)[j]
            val isRoot = pc == scale.rootPc
            val inScale = scale.degreeOf(pc) != null
            val isChordTone = !isRoot && pc in activePcs
            Box(
                Modifier
                    .offset(x = w7 * k - 14.dp, y = 2.dp)
                    .size(width = 28.dp, height = 32.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(
                        when {
                            isRoot -> Brush.verticalGradient(listOf(p.gold, p.gold.copy(alpha = 0.85f)))
                            isChordTone -> Brush.verticalGradient(listOf(p.gold.copy(alpha = 0.5f), p.accTop))
                            else -> Brush.verticalGradient(listOf(p.accTop, p.accBottom))
                        }
                    )
                    .border(
                        1.dp,
                        when {
                            isRoot || isChordTone -> p.gold
                            inScale -> p.gold.copy(alpha = 0.55f)
                            else -> p.border
                        },
                        RoundedCornerShape(6.dp),
                    )
                    .clickable { onPluck(60 + pc) },
                contentAlignment = Alignment.Center,
            ) {
                if (inScale) {
                    Text(
                        scale.names[(scale.degreeOf(pc) ?: 1) - 1],
                        fontSize = 7.sp, fontWeight = FontWeight.Bold,
                        color = if (isRoot) p.onGold else p.gold,
                    )
                }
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
    onPluck: (Int) -> Unit,
) {
    val tuning = tuningFor(instrument) ?: return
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
                label,
                TextStyle(fontSize = 8.sp, fontWeight = FontWeight.SemiBold, color = p.muted),
            )
            drawText(layout, topLeft = Offset(4.dp.toPx(), y(s) - layout.size.height / 2f))
        }
        // nut + metallic fret wires at every cell boundary inside the window
        drawLine(p.fg.copy(alpha = 0.45f), Offset(left, 6.dp.toPx()), Offset(left, size.height - 6.dp.toPx()), strokeWidth = 2.6.dp.toPx())
        for (b in 0..count) {
            val wireX = left + b * colW
            if (b == 0) continue
            drawLine(p.fretWire, Offset(wireX, 6.dp.toPx()), Offset(wireX, size.height - 6.dp.toPx()), strokeWidth = 1.1.dp.toPx())
        }
        // strings (graduated thickness — bass 1.4→2.75dp per spec)
        tuning.openMidis.forEachIndexed { s, _ ->
            val th = when (instrument) {
                DeckInstrument.BASS -> 1.4f + s * 0.45f
                DeckInstrument.GUITAR -> 1.1f + s * 0.14f
                DeckInstrument.UKE -> 1.2f + s * 0.16f
                else -> 1.5f
            }
            drawLine(p.fg.copy(alpha = 0.5f), Offset(left, y(s)), Offset(right, y(s)), strokeWidth = th.dp.toPx(), cap = StrokeCap.Round)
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
                val degree = scale.degreeOf(pc) ?: continue
                val isRoot = pc == scale.rootPc
                val isChordTone = !isRoot && pc in activePcs
                val c = Offset(cellCenter(f), y(s))
                val r = if (n >= 6) 7.dp.toPx() else 8.5.dp.toPx()
                drawCircle(
                    when {
                        isRoot -> p.gold
                        isChordTone -> p.gold.copy(alpha = 0.22f)
                        else -> p.pill.copy(alpha = 0.85f)
                    },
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
                    scale.names[degree - 1],
                    TextStyle(
                        fontSize = 7.sp, fontWeight = FontWeight.Bold,
                        color = when {
                            isRoot -> p.onGold
                            isChordTone -> p.gold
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
private fun HarmonicWaveform(p: MTPalette, active: ChordSel, modifier: Modifier) {
    val anim = rememberInfiniteTransition(label = "wave")
    val phase by anim.animateFloat(
        initialValue = 0f,
        targetValue = (2 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            tween(durationMillis = 3000, easing = LinearEasing),
        ),
        label = "phase",
    )
    val i1 = active.quality.voicing.getOrElse(1) { 4 }
    val i2 = active.quality.voicing.getOrElse(2) { 7 }
    androidx.compose.foundation.Canvas(modifier) {
        val w = size.width
        val h = size.height
        val mid = h * 0.42f
        val amp = h * 0.22f
        val k1 = 2f + i1 * 0.5f
        val k2 = 2f + i2 * 0.5f
        // wave 1 (third ratio)
        val path1 = androidx.compose.ui.graphics.Path()
        val path2 = androidx.compose.ui.graphics.Path()
        val steps = 60
        for (s in 0..steps) {
            val x = w * s / steps.toFloat()
            val t = x / w
            val y1 = mid - amp * kotlin.math.sin(2 * PI.toFloat() * k1 * t + phase)
            val y2 = mid + amp * 0.8f * kotlin.math.sin(2 * PI.toFloat() * k2 * t - phase * 0.8f)
            if (s == 0) {
                path1.moveTo(x, y1); path2.moveTo(x, y2)
            } else {
                path1.lineTo(x, y1); path2.lineTo(x, y2)
            }
        }
        drawPath(path1, p.gold.copy(alpha = 0.9f), style = Stroke(1.8.dp.toPx(), cap = StrokeCap.Round))
        drawPath(path2, p.gold.copy(alpha = 0.45f), style = Stroke(1.4.dp.toPx(), cap = StrokeCap.Round))
        // 28 spectrum bars along the baseline
        val bars = 28
        val barW = w / bars
        val base = h - 3.dp.toPx()
        for (b in 0 until bars) {
            val v = kotlin.math.abs(kotlin.math.sin(phase * 1.7f + b * 0.55f) * kotlin.math.cos(phase * 0.6f + b * 0.13f))
            val bh = 2.dp.toPx() + v * (h * 0.42f)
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
