package com.chordlib.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chordlib.audio.ChordAudioEngine
import com.chordlib.data.ChordLibrary
import com.chordlib.data.Progressions
import com.chordlib.model.Instrument
import com.chordlib.model.MusicTheory
import kotlinx.coroutines.delay

@Composable
fun ProgressionScreen(
    library: ChordLibrary,
    engine: ChordAudioEngine,
    instrument: Instrument,
    onInstrument: (Instrument) -> Unit,
    flat: Boolean,
    leftHanded: Boolean,
    showNumbers: Boolean,
    onBackToChords: () -> Unit,
) {
    val colors = LocalChordColors.current
    var keyPitchClass by remember { mutableIntStateOf(0) }
    var pattern by remember { mutableStateOf(Progressions.PATTERNS.first()) }
    var indices by remember(instrument, keyPitchClass, pattern) { mutableStateOf(emptyList<Int>()) }
    var open by remember(instrument, keyPitchClass, pattern) { mutableStateOf<Int?>(null) }
    var playing by remember { mutableStateOf(false) }
    var active by remember { mutableIntStateOf(-1) }
    val chords = Progressions.build(library, instrument, keyPitchClass, pattern, indices)
    val latest by rememberUpdatedState(chords)

    LaunchedEffect(playing, instrument) {
        active = -1
        if (!playing) return@LaunchedEffect
        var i = 0
        while (true) {
            val step = i % latest.size
            active = step
            engine.strum(instrument, latest[step].voicing.playOrder)
            i++
            delay(1500)
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
        // Header: back icon in the top-left corner returns to the chords
        // section (user request) — the same walk the side back gesture does
        // (ScBackHandler in ChordLibraryContent).
        Box(Modifier.fillMaxWidth().height(56.dp)) {
            GlyphButton(
                "‹", "Back to chords", 34.sp, colors.foreground, onBackToChords,
                Modifier.size(72.dp, 44.dp).padding(start = 22.dp), Alignment.CenterStart,
            )
            Label("Progressions", 20.sp, colors.foreground, Modifier.align(Alignment.Center), FontWeight.Medium)
        }
        // Top tab row: the four instruments ONLY — the Progressions tab is
        // NOT shown inside its own section (user request) — and the chip of
        // the CURRENT instrument is the selected one, so opening progressions
        // with the guitar picked highlights Guitar here too. An instrument
        // tap switches the progression's instrument. fitWidth = true (user
        // request + reference image): Guitar / Bass / Ukulele / Piano share
        // the full row width evenly — every tab in the same fixed slot,
        // nothing slides, nothing disappears off-screen. The CHORDS view
        // keeps its sliding strip.
        LibraryTabs(instrument, showProgressions = false, fitWidth = true) { i ->
            onInstrument(Instrument.entries[i])
        }
        val names = if (flat) MusicTheory.FLAT else MusicTheory.SHARP
        ChipRow(names.map(MusicTheory::prettyNote), keyPitchClass) { keyPitchClass = it }
        ChipRow(Progressions.PATTERNS.map { it.label }, Progressions.PATTERNS.indexOf(pattern)) {
            pattern = Progressions.PATTERNS[it]
        }
        Pill(
            if (playing) "Stop" else "Play Loop", colors.accent, colors.onAccent, { playing = !playing },
            Modifier.padding(top = 2.dp, bottom = 12.dp), FontWeight.SemiBold, horizontal = 28, height = 42,
        )
        /* Chord cards (user request): the progression's diagrams fit INSIDE
         * the screen width and stay centred — NO horizontal sliding. Each
         * card gets an equal share of the row (a 4-chord loop shrinks the
         * cards, a 3-chord loop widens them), so every chord is visible at
         * once on both phones and the 480 dp tablet cap. The diagrams draw
         * with an aspect-ratio canvas, so they scale down cleanly inside the
         * narrower cards. This is the PROGRESSIONS section only — the chord
         * library keeps its full-width interactive diagram. */
        Row(
            Modifier.fillMaxWidth().padding(start = 10.dp, end = 10.dp, top = 4.dp, bottom = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            chords.forEachIndexed { k, c ->
                Box(
                    Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(colors.card)
                        .border(2.dp, if (active == k) colors.accent else Color.Transparent, RoundedCornerShape(14.dp))
                        .clickable { open = if (open == k) null else k }
                ) {
                    Column(
                        Modifier.fillMaxWidth().padding(start = 6.dp, end = 6.dp, top = 6.dp, bottom = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        // The canvas owns its aspect ratio: give it the full card
                        // width (capped so 3-chord rows don't balloon) and it
                        // sizes its own height — always centred, never cropped.
                        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                            val size = if (instrument == Instrument.PIANO) {
                                Modifier.fillMaxWidth()
                            } else {
                                Modifier.fillMaxWidth().widthIn(max = 118.dp)
                            }
                            ChordDiagram(instrument, c.voicing, flat, leftHanded, false, size)
                        }
                        Label(c.chord.displayName, 15.sp, colors.foreground, Modifier.padding(top = 5.dp), FontWeight.SemiBold)
                    }
                    Box(
                        Modifier.align(Alignment.TopEnd).padding(4.dp).size(28.dp).clip(CircleShape)
                            .background(colors.cycleButton)
                            .clickable {
                                val next = MutableList(chords.size) { indices.getOrElse(it) { 0 } }
                                next[k] = (next[k] + 1) % c.chord.voicings.size
                                indices = next
                            }
                            .semantics { contentDescription = "Next voicing for ${c.chord.displayName}" },
                        contentAlignment = Alignment.Center,
                    ) { Label("⇄", 14.sp, colors.foreground) }
                }
            }
        }
        val shown = open?.let { chords.getOrNull(it) }
        if (shown != null) {
            Column(
                Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = 6.dp, bottom = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Label(
                    "${shown.chord.displayName} · ${shown.voicing.label}", 16.sp, colors.dim,
                    Modifier.padding(bottom = 6.dp), FontWeight.Medium,
                )
                val size = if (instrument == Instrument.PIANO) Modifier.fillMaxWidth() else Modifier.fillMaxWidth(0.8f).wrapContentWidth().widthIn(max = 320.dp)
                ChordDiagram(
                    instrument, shown.voicing, flat, leftHanded, showNumbers, size,
                    onStrum = { engine.strum(instrument, shown.voicing.playOrder) },
                    onPluck = { engine.pluck(instrument, it) },
                )
            }
        }
    }
}

@Composable
private fun ChipRow(items: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    val colors = LocalChordColors.current
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
            .padding(start = 14.dp, end = 14.dp, top = 4.dp, bottom = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items.forEachIndexed { i, text ->
            val on = i == selected
            Pill(text, if (on) colors.progressionChip else colors.pill, if (on) Color.White else colors.dim, { onSelect(i) })
        }
    }
}
