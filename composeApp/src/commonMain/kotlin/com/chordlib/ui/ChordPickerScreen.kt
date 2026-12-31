package com.chordlib.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chordlib.audio.ChordAudioEngine
import com.chordlib.data.ChordLibrary
import com.chordlib.model.Instrument
import com.chordlib.model.MusicTheory

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ChordPickerScreen(
    library: ChordLibrary,
    engine: ChordAudioEngine,
    instrument: Instrument,
    onInstrument: (Instrument) -> Unit,
    flat: Boolean,
    onFlat: () -> Unit,
    leftHanded: Boolean,
    onLeftHanded: () -> Unit,
    showNumbers: Boolean,
    onNumbers: () -> Unit,
    sideways: Boolean,
    onToggleSideways: () -> Unit,
    onOpenProgressions: () -> Unit,
    onBack: () -> Unit,
) {
    val colors = LocalChordColors.current
    var root by remember { mutableIntStateOf(0) }
    var qualityKey by remember { mutableStateOf("maj") }
    var voicingIndex by remember { mutableIntStateOf(0) }

    val qualities = remember(instrument) { MusicTheory.qualityKeys(instrument) }
    val quality = if (qualityKey in qualities) qualityKey else "maj"
    val voicings = library.chord(instrument, root, quality).voicings
    val count = voicings.size
    val index = voicingIndex.coerceAtMost(count - 1).coerceAtLeast(0)
    val voicing = voicings.getOrNull(index)

    val go by rememberUpdatedState { d: Int ->
        if (count > 0) {
            voicingIndex = (index + d + count) % count
        }
        Unit
    }
    val play = { if (voicing != null) engine.strum(instrument, voicing.playOrder) }

    LaunchedEffect(instrument, voicing) { if (voicing != null) engine.prewarm(instrument, voicing.playOrder) }

    BoxWithConstraints(Modifier.fillMaxWidth().fillMaxHeight()) {
        val contentHeight = maxOf(maxHeight, 592.dp)
        val rootWidth = minOf(maxWidth * 0.2f, 96.dp)
        Column(Modifier.verticalScroll(rememberScrollState()).height(contentHeight)) {
            /* Header (user request): the diagram-orientation chip sits BETWEEN
             * the "Chord library" title and the ♯/♭ switcher — the old
             * right-aligned 104+72 dp row could overlap the centred title on
             * phone widths (recording 12-25: "libra⟂Vertical" merged).
             * Layout slots, not absolute alignment, make an overlap
             * impossible. Handedness ("Left hand"/"Right hand") and the
             * orientation ("Vertical"/"Sideways") are clear, always-visible
             * chips instead of dim shorthand, and the orientation chip names
             * the layout you are LOOKING at (the old label showed the
             * opposite of the diagram on screen). */
            Row(
                Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // v1.68.0 (user request): a visible Back option, placed BEFORE
                // the Right hand/Left hand chip — it performs the same walk as
                // the system back gesture (Tools tab: back to the tool menu;
                // Tuner tab: out of the full-screen library)
                GlyphButton("‹", "Back", 30.sp, colors.foreground, onBack, Modifier.size(38.dp, 44.dp))
                if (instrument != Instrument.PIANO) {
                    HeaderChip(
                        if (leftHanded) "Left hand" else "Right hand", "Left or right handed",
                        width = 94.dp, onClick = onLeftHanded,
                    )
                }
                Label("Chord library", 19.sp, colors.foreground, Modifier.weight(1f), FontWeight.SemiBold)
                if (instrument != Instrument.PIANO) {
                    HeaderChip(
                        if (sideways) "Sideways" else "Vertical", "Vertical or sideways diagrams",
                        width = 92.dp, onClick = onToggleSideways,
                    )
                }
                GlyphButton(
                    if (flat) "♯" else "♭", "Switch sharps and flats", 24.sp, colors.foreground, onFlat,
                    Modifier.size(44.dp, 44.dp),
                )
            }
            // Top tab row: Guitar · Bass · Ukulele · Piano · Progressions — the
            // same sliding behaviour as the chord-note strips (LibraryTabs).
            LibraryTabs(instrument, showProgressions = true) { i ->
                if (i < 4) {
                    onInstrument(Instrument.entries[i])
                    voicingIndex = 0
                } else {
                    onOpenProgressions()
                }
            }

            val roots = (if (flat) MusicTheory.FLAT else MusicTheory.SHARP).map(MusicTheory::prettyNote)
            Box(Modifier.fillMaxWidth().height(1.dp).background(colors.line))
            ChordStrip(roots, root, { root = it; voicingIndex = 0 }, "Root note", 67) { i ->
                val on = i == root
                Label(
                    roots[i], 32.sp, if (on) colors.foreground else colors.dim, Modifier.width(rootWidth),
                    if (on) FontWeight.Bold else FontWeight.Medium,
                )
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(colors.line))
            val labels = remember(qualities) { qualities.map(MusicTheory::qualityLabel) }
            ChordStrip(labels, qualities.indexOf(quality), { qualityKey = qualities[it]; voicingIndex = 0 }, "Chord type", 61) { i ->
                val on = qualities[i] == quality
                Label(
                    labels[i], 24.sp, if (on) colors.foreground else colors.dim, Modifier.padding(horizontal = 22.dp),
                    if (on) FontWeight.Medium else FontWeight.Normal,
                )
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(colors.line))

            // Stage: swipe left or right to change voicing.
            Box(
                Modifier.fillMaxWidth().weight(1f).heightIn(min = 260.dp).pointerInput(Unit) {
                    var total = 0f
                    detectHorizontalDragGestures(
                        onDragStart = { total = 0f },
                        onDragEnd = { if (kotlin.math.abs(total) > 45.dp.toPx()) go(if (total < 0) 1 else -1) },
                    ) { change, amount ->
                        total += amount
                        change.consume()
                    }
                }
            ) {
                Column(Modifier.fillMaxWidth().fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                    // the diagram sits a little lower inside the stage (user request)
                    Box(Modifier.fillMaxWidth().weight(1f).padding(top = 24.dp), contentAlignment = Alignment.Center) {
                        if (voicing == null) {
                            Label("No playable shape for this chord.", 18.sp, colors.dim, Modifier.padding(40.dp))
                        } else {
                            val size = if (instrument == Instrument.PIANO) {
                                Modifier.fillMaxWidth().padding(horizontal = 12.dp)
                            } else {
                                Modifier.fillMaxWidth(0.88f).wrapContentWidth().widthIn(max = 360.dp)
                            }
                            ChordDiagram(
                                instrument, voicing, flat, leftHanded, showNumbers, size,
                                onStrum = play, onPluck = { engine.pluck(instrument, it) },
                            )
                        }
                    }
                    if (voicing != null) {
                        val names = if (flat) MusicTheory.FLAT else MusicTheory.SHARP
                        val chordQuality = MusicTheory.quality(quality)
                        val have = voicing.midiNotes.map { it % 12 }.toSet()
                        val gone = chordQuality.names.filterIndexed { i, _ -> (root + chordQuality.intervals[i]) % 12 !in have }
                        Label(
                            "Notes: " + voicing.playOrder.joinToString(" ") { names[it % 12] } +
                                if (gone.isEmpty()) "" else " · leaves out " + gone.joinToString(), 15.sp, colors.dim,
                        )
                    }
                    Label(
                        voicing?.let { "${it.label} • ${index + 1} of $count" }.orEmpty(), 15.sp, colors.dim,
                        Modifier.heightIn(min = 22.dp).padding(bottom = 6.dp), align = TextAlign.Center,
                    )
                }
                if (count > 1) {
                    GlyphButton("‹", "Previous voicing", 34.sp, colors.dim, { go(-1) }, Modifier.align(Alignment.BottomStart).size(60.dp, 34.dp))
                    GlyphButton("›", "Next voicing", 34.sp, colors.dim, { go(1) }, Modifier.align(Alignment.BottomEnd).size(60.dp, 34.dp))
                }
            }

            Row(
                // v1.69.0 (user: "move the sounds icon and dots and hand icon
                // little bit down and little above of floating pill bars"):
                // the row now sits ~26dp above the pill bar's top edge — the
                // double nav inset is gone (ChordLibraryApp) and this tail is
                // 14dp instead of 20dp
                Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, top = 6.dp, bottom = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.width(76.dp)) {
                    Box(
                        Modifier.size(56.dp).clip(RoundedCornerShape(16.dp)).background(colors.button)
                            .clickable(onClick = play).semantics { contentDescription = "Play chord" },
                        contentAlignment = Alignment.Center,
                    ) { SpeakerIcon() }
                }
                // v1.69.0 (user: "make the dots smaller its too big size"):
                // the voicing dots shrank ~35% — long lists now read as
                // subtle position markers instead of heavy buttons
                val dot = if (count > 9) 8.dp else 11.dp
                FlowRow(
                    Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    repeat(count) { i ->
                        Box(
                            Modifier.size(dot).clip(CircleShape)
                                .background(if (i == index) colors.foreground else colors.inactiveDot)
                                .clickable { voicingIndex = i }
                                .semantics { contentDescription = "Voicing ${i + 1}" }
                        )
                    }
                }
                Box(Modifier.width(76.dp), contentAlignment = Alignment.CenterEnd) {
                    Box(
                        Modifier.size(62.dp).clip(RoundedCornerShape(18.dp))
                            .background(if (showNumbers) colors.handOn else colors.background)
                            .clickable(onClick = onNumbers).semantics { contentDescription = "Show finger numbers" },
                        contentAlignment = Alignment.Center,
                    ) { HandIcon() }
                }
            }
        }
    }
}
