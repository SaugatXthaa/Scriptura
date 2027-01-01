package com.createsongs.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import kotlin.math.roundToInt
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.createsongs.audio.chordSound
import com.createsongs.audio.metronomeBar
import com.createsongs.data.Block
import com.createsongs.data.Instrument
import com.createsongs.data.Song
import com.createsongs.data.exportChordPro
import com.createsongs.data.newId
import com.createsongs.theory.PlacedChord
import com.createsongs.theory.SheetLine
import com.createsongs.theory.sheetLines
import com.createsongs.theory.clusterStart
import com.createsongs.theory.wrapMeasured
import com.createsongs.theory.Chord

private fun pretty(chord: Chord) = chord.symbol.replace("b", "♭").replace("#", "♯")

@Composable
fun SongScreen(app: AppState, id: String) {
    val repo = app.repo
    val song = repo.song(id)
    if (song == null) {
        LaunchedEffect(Unit) { app.screen = Screen.Library }
        return
    }
    val display = repo.display
    var menu by remember { mutableStateOf(false) }
    var instrumentSheet by remember { mutableStateOf(false) }
    var chordSheet by remember { mutableStateOf<Chord?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }
    var tool by remember { mutableStateOf<Tool?>(null) }
    var playingTab by remember { mutableStateOf<Block.Tab?>(null) }

    val laidOut = remember(song) {
        var next = 0
        song.sections.associate { section ->
            val lines = sheetLines(section.text, next)
            next += lines.sumOf { it.chords.size }
            section.id to lines
        }
    }
    val sequence = remember(laidOut) {
        laidOut.values.flatten().flatMap { it.chords }.sortedBy { it.index }.map { it.chord }
    }
    var scrolling by remember { mutableStateOf(false) }
    var speed by remember { mutableStateOf(1f) }
    var clicking by remember { mutableStateOf(false) }

    fun stop() {
        scrolling = false
        clicking = false
        app.platform.audio.stop()
    }
    /** Saves a change made from this view, keeping any unsaved edits as well. */
    fun change(edit: (Song) -> Song) {
        val draft = repo.draft(id)
        repo.save(edit(song))
        draft?.let { repo.saveDraft(edit(it)) }
    }

    LaunchedEffect(clicking, song.bpm, song.beatsPerBar) {
        if (clicking) app.platform.audio.play(metronomeBar(song.bpm, song.beatsPerBar), loop = true, volume = 1f)
        else app.platform.audio.stop()
    }
    DisposableEffect(scrolling) {
        if (scrolling) app.platform.keepScreenOn(true)
        onDispose { if (scrolling) app.platform.keepScreenOn(false) }
    }
    DisposableEffect(Unit) { onDispose { app.platform.audio.stop() } }

    OnBack(app) {
        when {
            playingTab != null -> playingTab = null
            tool != null -> tool = null
            chordSheet != null -> chordSheet = null
            instrumentSheet -> instrumentSheet = false
            confirmDelete -> confirmDelete = false
            else -> app.screen = Screen.Library
        }
        true
    }

    val scroll = rememberScrollState()
    // A faster song scrolls faster.
    AutoScroll(scroll, scrolling, speed * song.bpm / 100f) { scrolling = false }

    val style = TextStyle(fontFamily = FontFamily.Monospace, fontSize = display.viewFont.sp, color = Palette.ink)

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().background(Palette.bg).padding(horizontal = 6.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                BackGlyphButton(Palette.brown) { app.screen = Screen.Library }
                T(song.title, Modifier.weight(1f), size = 18.sp, weight = FontWeight.Bold, maxLines = 1)
                Box {
                    IconButton(Glyph.MoreVertical, Palette.brown) { menu = true }
                    if (menu) Menu({ menu = false }, 220.dp) {
                        MenuItem("Edit") { menu = false; stop(); app.screen = Screen.Editor(id, isNew = false) }
                        fun open(next: Tool) { menu = false; stop(); tool = next }
                        MenuItem("Perform") {
                            menu = false
                            stop()
                            val ids = repo.songs.sortedBy { it.title.lowercase() }.map { it.id }
                            app.screen = Screen.Perform(ids, ids.indexOf(id))
                        }
                        MenuItem("Print / Download…") { open(Tool.Export) }
                        MenuItem("Share ChordPro") { menu = false; app.platform.share(song.title, exportChordPro(song)) }
                        MenuItem("Recordings") { open(Tool.Recordings) }
                        MenuItem("Comments") { open(Tool.Comments) }
                        MenuItem("Version history") { open(Tool.Versions) }
                        MenuItem("Add to collection…") { open(Tool.Collections) }
                        MenuItem("Make a copy") {
                            menu = false
                            val copy = song.copy(id = newId(), title = "${song.title} copy")
                            repo.save(copy)
                            app.screen = Screen.View(copy.id)
                        }
                        MenuItem("Delete song", Palette.red) { menu = false; confirmDelete = true }
                    }
                }
            }
            if (app.checkSong == id) {
                Row(
                    Modifier.fillMaxWidth().background(Palette.notice).padding(start = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    T("Read from a picture. Please check chords and words.", Modifier.weight(1f).padding(vertical = 8.dp), size = 13.sp)
                    Box(Modifier.clickable { app.checkSong = null; stop(); app.screen = Screen.Editor(id, isNew = false) }.padding(10.dp)) {
                        T("Edit", size = 13.sp, color = Palette.blue, weight = FontWeight.Bold)
                    }
                    IconButton(Glyph.Close, Palette.muted) { app.checkSong = null }
                }
            }
            if (repo.draft(id) != null) {
                Box(Modifier.fillMaxWidth().background(Palette.blueSoft).clickable { app.screen = Screen.Editor(id, isNew = false) }.padding(10.dp)) {
                    T("You have unsaved changes. Tap to continue editing.", size = 13.sp, color = Palette.blue)
                }
            }

            // Reading controls
            Column(Modifier.fillMaxWidth().background(Palette.soft).padding(horizontal = 8.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Control(Modifier.weight(1f)) {
                        IconButton(if (scrolling) Glyph.Pause else Glyph.Play, Palette.teal) { scrolling = !scrolling }
                        Tap("−") { speed = (speed - .25f).coerceAtLeast(.25f) }
                        Box(Modifier.weight(1f), Alignment.Center) { T("Scroll ${speed.toString().removeSuffix(".0")}×", size = 13.sp, maxLines = 1) }
                        Tap("+") { speed = (speed + .25f).coerceAtMost(5f) }
                    }
                    Control(Modifier.weight(1f)) {
                        Tap("−") { change { it.copy(bpm = (it.bpm - 1).coerceAtLeast(30)) } }
                        Box(Modifier.weight(1f).clickable { clicking = !clicking }, Alignment.Center) {
                            T("${song.bpm} BPM", size = 13.sp, color = if (clicking) Palette.teal else Palette.ink, weight = FontWeight.SemiBold, maxLines = 1)
                        }
                        Tap("+") { change { it.copy(bpm = (it.bpm + 1).coerceAtMost(300)) } }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Control(Modifier.weight(1f)) {
                        Tap("−") { change { it.transposedBy(-1) } }
                        Box(Modifier.weight(1f), Alignment.Center) {
                            val shift = if (song.transpose > 0) "+${song.transpose}" else "${song.transpose}"
                            T("Key ${song.effectiveKey()?.short ?: "–"}  $shift", size = 13.sp, maxLines = 1)
                        }
                        Tap("+") { change { it.transposedBy(1) } }
                    }
                    Control(Modifier.weight(1f)) {
                        Tap("A−") { repo.setDisplay(display.copy(viewFont = (display.viewFont - 1).coerceAtLeast(11))) }
                        Box(Modifier.weight(1f), Alignment.Center) { T("Text ${display.viewFont}", size = 13.sp, maxLines = 1) }
                        Tap("A+") { repo.setDisplay(display.copy(viewFont = (display.viewFont + 1).coerceAtMost(30))) }
                    }
                }
            }

            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll)) {
                Box(Modifier.fillMaxWidth().padding(vertical = 14.dp), Alignment.Center) {
                    Row(
                        Modifier.clip(CircleShape).background(Palette.soft).border(1.dp, Palette.line, CircleShape)
                            .clickable { instrumentSheet = true }.padding(horizontal = 16.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        T(song.instrument.name, size = 14.sp)
                        Spacer(Modifier.width(8.dp))
                        Icon(Glyph.Down, size = 12.dp)
                    }
                }
                val unique = sequence.distinctBy { it.symbol }
                unique.chunked(3).forEach { row ->
                    Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp)) {
                        row.forEach { chord ->
                            Column(Modifier.weight(1f).clickable { chordSheet = chord }, horizontalAlignment = Alignment.CenterHorizontally) {
                                ChordDiagram(chord, song.instrument, song.tuning, 92.dp)
                                Spacer(Modifier.height(6.dp))
                                T(pretty(chord), size = 18.sp)
                            }
                        }
                        repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Box(Modifier.fillMaxWidth().height(1.dp).background(Palette.line))

                song.blocks.forEach { block ->
                    when (block) {
                        is Block.Section -> {
                            if (block.label.isNotEmpty()) T(
                                song.heading(block).uppercase(),
                                Modifier.padding(start = 24.dp, top = 22.dp, bottom = 12.dp),
                                size = 13.sp,
                                weight = FontWeight.Bold,
                                spacing = 3.sp,
                            )
                            ChordSheet(laidOut.getValue(block.id), style) { chordSheet = it }
                        }
                        is Block.Tab -> Column(
                            Modifier.padding(horizontal = 12.dp, vertical = 12.dp).clip(RoundedCornerShape(10.dp))
                                .background(Palette.card).padding(10.dp),
                        ) {
                            Btn("Play tab", glyph = Glyph.Play) { stop(); playingTab = block }
                            Spacer(Modifier.height(8.dp))
                            TabGrid(block, song.beatsPerBar, null) { _, _ -> stop(); playingTab = block }
                        }
                    }
                }
                if (song.notes.isNotBlank()) {
                    T("NOTES", Modifier.padding(start = 24.dp, top = 22.dp), size = 13.sp, weight = FontWeight.Bold, spacing = 3.sp)
                    T(song.notes, Modifier.padding(horizontal = 24.dp, vertical = 10.dp), size = 14.sp)
                }
                Spacer(Modifier.height(60.dp))
            }
        }

        chordSheet?.let { chord ->
            Sheet(null, { chordSheet = null }) {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    ChordDiagram(chord, song.instrument, song.tuning, if (song.instrument == Instrument.Piano) 260.dp else 170.dp)
                    Spacer(Modifier.height(14.dp))
                    T("${pretty(chord)} chord", size = 19.sp)
                }
                Spacer(Modifier.height(20.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Btn("close", Modifier.weight(1f)) { chordSheet = null }
                    Btn("Listen", Modifier.weight(1f), filled = true, color = Palette.teal, glyph = Glyph.Note) {
                        stop()
                        app.platform.audio.play(chordSound(chord, song.capo), loop = false, volume = 1f)
                    }
                }
            }
        }
        if (instrumentSheet) {
            Sheet(null, { instrumentSheet = false }) {
                T("Choose your instrument", size = 17.sp, weight = FontWeight.Bold)
                T("See the right chord diagrams when playing.", size = 13.sp, color = Palette.muted)
                Spacer(Modifier.height(14.dp))
                Segmented(Instrument.entries.toList(), song.instrument, { it.name }, Palette.teal) {
                    stop()
                    repo.draft(id)?.let { d -> repo.saveDraft(d.copy(instrument = it, tuning = "Standard")) }
                    val draft = repo.draft(id)
                    repo.save(song.copy(instrument = it, tuning = "Standard"))
                    draft?.let(repo::saveDraft)
                }
                Spacer(Modifier.height(14.dp))
                Box(Modifier.fillMaxWidth().height(190.dp).clip(RoundedCornerShape(6.dp)).background(Palette.tealSoft), Alignment.Center) {
                    val sample = sequence.firstOrNull() ?: Chord.parse("C")!!
                    ChordDiagram(sample, song.instrument, song.tuning, if (song.instrument == Instrument.Piano) 250.dp else 110.dp)
                }
                Spacer(Modifier.height(14.dp))
                Btn("Close", Modifier.fillMaxWidth()) { instrumentSheet = false }
            }
        }
        if (confirmDelete) {
            Sheet("Delete “${song.title}”?", { confirmDelete = false }) {
                Btn("Delete song", Modifier.fillMaxWidth(), filled = true, color = Palette.red) {
                    stop()
                    app.deleteSong(id)
                    app.screen = Screen.Library
                }
                Spacer(Modifier.height(8.dp))
                Btn("Cancel", Modifier.fillMaxWidth()) { confirmDelete = false }
            }
        }
        tool?.let { open ->
            ToolSheet(app, open, song, { tool = null }, onRestore = {
                repo.discardDraft(id)
                repo.save(it, keepVersion = true)
                tool = null
            })
        }
        playingTab?.let { block -> TabPlayer(app, song, block, { bpm -> change { s -> s.copy(bpm = bpm) } }) { playingTab = null } }
    }
}

/** One group in the reading controls. */
@Composable
private fun Control(modifier: Modifier, content: @Composable RowScope.() -> Unit) {
    Row(
        modifier.height(40.dp).clip(RoundedCornerShape(10.dp)).background(Palette.chip)
            .border(1.dp, Palette.line, RoundedCornerShape(8.dp)),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

@Composable
private fun Tap(text: String, onClick: () -> Unit) {
    Box(Modifier.fillMaxHeight().clickable(onClick = onClick).padding(horizontal = 12.dp), Alignment.Center) {
        T(text, size = 15.sp, weight = FontWeight.SemiBold)
    }
}

/** Chords over lyrics. Positions are measured, so Nepali and other scripts line up.
 *  [accent] turns the chord chips into the stage teleprompter's amber marks
 *  (CreateSongs v12 PerformScreen — the spec's #FFD54F bold amber chords). */
@Composable
internal fun ChordSheet(lines: List<SheetLine>, style: TextStyle, accent: Color? = null, onChord: (Chord) -> Unit) {
    val measurer = rememberTextMeasurer()
    /** Width in pixels, counting trailing spaces. */
    fun widthOf(text: String): Float =
        (measurer.measure("$text|", style).size.width - measurer.measure("|", style).size.width).toFloat()

    @Composable
    fun Chip(placed: PlacedChord) {
        Box(
            Modifier.clip(RoundedCornerShape(5.dp)).background(Palette.chip)
                .clickable { onChord(placed.chord) }.padding(horizontal = 2.dp, vertical = 1.dp),
        ) {
            if (accent == null) T(pretty(placed.chord), size = style.fontSize * 0.85f)
            else T(pretty(placed.chord), size = style.fontSize * 0.9f, color = accent, weight = FontWeight.Bold)
        }
    }

    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 24.dp)) {
        val width = with(LocalDensity.current) { maxWidth.toPx() }
        Column {
            lines.forEach { line ->
                when {
                    line.lyric.isBlank() && line.chords.isEmpty() -> Spacer(Modifier.height(16.dp))
                    line.lyric.isBlank() -> Row(
                        Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) { line.chords.forEach { Chip(it) } }
                    else -> remember(line, style, width) { wrapMeasured(line, width, ::widthOf) }.forEach { part ->
                        Column(Modifier.padding(bottom = 10.dp)) {
                            if (part.chords.isNotEmpty()) {
                                val offsets = part.chords.map {
                                    val padded = part.lyric.padEnd(it.column)
                                    widthOf(padded.substring(0, clusterStart(padded, it.column)))
                                }
                                ChordRow(offsets) { part.chords.forEach { Chip(it) } }
                            }
                            BasicText(part.lyric, style = style)
                        }
                    }
                }
            }
        }
    }
}

/** Places each chip over its syllable, pushing right only when two would overlap. */
@Composable
private fun ChordRow(offsets: List<Float>, content: @Composable () -> Unit) {
    Layout(content, Modifier.fillMaxWidth().padding(bottom = 2.dp)) { measurables, constraints ->
        val placeables = measurables.map { it.measure(Constraints()) }
        var right = 0
        val places = placeables.mapIndexed { i, chip ->
            val x = maxOf(offsets[i].roundToInt(), right)
            right = x + chip.width + 3.dp.roundToPx()
            x
        }
        layout(constraints.maxWidth, placeables.maxOfOrNull { it.height } ?: 0) {
            placeables.forEachIndexed { i, chip -> chip.place(places[i], 0) }
        }
    }
}
