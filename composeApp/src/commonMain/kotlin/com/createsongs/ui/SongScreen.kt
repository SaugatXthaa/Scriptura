package com.createsongs.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import kotlin.math.roundToInt
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.createsongs.audio.SAMPLE_RATE
import com.createsongs.audio.chordSound
import com.createsongs.audio.progressionSound
import com.createsongs.data.Block
import com.createsongs.data.Instrument
import com.createsongs.data.Song
import com.createsongs.data.TextSize
import com.createsongs.data.exportChordPro
import com.createsongs.tab.TabColors
import com.createsongs.data.newId
import com.createsongs.theory.PlacedChord
import com.createsongs.theory.SheetLine
import com.createsongs.theory.sheetLines
import com.createsongs.theory.wrap
import com.createsongs.theory.Chord
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.time.TimeSource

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
    val barSamples = SAMPLE_RATE * 60 / song.bpm.coerceIn(30, 300) * song.beatsPerBar
    val barSeconds = barSamples.toFloat() / SAMPLE_RATE
    val total = barSeconds * sequence.size
    var position by remember(song) { mutableStateOf(0f) }
    var playing by remember(song) { mutableStateOf(false) }
    val current = if (position > 0f || playing) (position / barSeconds).toInt().coerceAtMost(sequence.lastIndex) else -1

    fun stop() {
        playing = false
        app.platform.audio.stop()
    }
    fun play() {
        if (sequence.isEmpty()) return
        if (position >= total) position = 0f
        playing = true
    }

    LaunchedEffect(playing) {
        if (!playing) return@LaunchedEffect
        val offset = position
        // Rendering a whole song takes a while, so keep it off the main thread.
        val sound = withContext(Dispatchers.Default) {
            val all = progressionSound(sequence, barSamples, song.capo)
            val from = (offset * SAMPLE_RATE).toInt().coerceIn(0, all.size - 1)
            all.copyOfRange(from, all.size)
        }
        app.platform.audio.play(sound, loop = false, volume = 1f)
        val started = TimeSource.Monotonic.markNow()
        while (position < total) {
            delay(50)
            position = offset + started.elapsedNow().inWholeMilliseconds / 1000f
        }
        position = 0f
        playing = false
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
    var viewportTop by remember { mutableStateOf(0f) }
    var viewportHeight by remember { mutableStateOf(0) }
    var currentY by remember { mutableStateOf<Float?>(null) }
    LaunchedEffect(current) {
        delay(80) // let the highlighted chip report its new position
        val y = currentY ?: return@LaunchedEffect
        if (playing && viewportHeight > 0) scroll.animateScrollBy(y - viewportTop - viewportHeight * .35f)
    }

    val textSize = when (display.textSize) {
        TextSize.Small -> 13.sp
        TextSize.Medium -> 15.sp
        TextSize.Large -> 18.sp
    }
    val style = TextStyle(fontFamily = FontFamily.Monospace, fontSize = textSize, color = Palette.ink)

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().background(Palette.teal).padding(horizontal = 6.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(Glyph.Back, Color.White) { app.screen = Screen.Library }
                T(song.title, Modifier.weight(1f), size = 18.sp, color = Color.White, weight = FontWeight.Bold, maxLines = 1)
                Box {
                    IconButton(Glyph.MoreVertical, Color.White) { menu = true }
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
                    Modifier.fillMaxWidth().background(Color(0xFFFFF3CD)).padding(start = 12.dp),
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

            Column(
                Modifier.weight(1f).fillMaxWidth()
                    .onGloballyPositioned { viewportTop = it.positionInRoot().y; viewportHeight = it.size.height }
                    .verticalScroll(scroll),
            ) {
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
                            ChordSheet(laidOut.getValue(block.id), style, current, { currentY = it }) { chordSheet = it }
                        }
                        is Block.Tab -> Column(
                            Modifier.padding(horizontal = 12.dp, vertical = 12.dp).clip(RoundedCornerShape(10.dp))
                                .background(Color(TabColors.Dark.stage)).padding(10.dp),
                        ) {
                            Btn("Play tab", glyph = Glyph.Play) { stop(); playingTab = block }
                            Spacer(Modifier.height(8.dp))
                            TabGrid(block, song.beatsPerBar, null, TabColors.Dark) { _, _ -> stop(); playingTab = block }
                        }
                    }
                }
                if (song.notes.isNotBlank()) {
                    T("NOTES", Modifier.padding(start = 24.dp, top = 22.dp), size = 13.sp, weight = FontWeight.Bold, spacing = 3.sp)
                    T(song.notes, Modifier.padding(horizontal = 24.dp, vertical = 10.dp), size = 14.sp)
                }
                Spacer(Modifier.height(60.dp))
            }

            PlayerBar(song, sequence, current, position, total, playing,
                onPlay = { if (playing) stop() else play() },
                onSeek = { fraction ->
                    stop()
                    position = fraction * total
                },
                onChord = { chordSheet = it })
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
        playingTab?.let { TabPlayer(app, song, it) { playingTab = null } }
    }
}

@Composable
internal fun ChordSheet(
    lines: List<SheetLine>,
    style: TextStyle,
    current: Int,
    onCurrentPosition: (Float) -> Unit,
    onChord: (Chord) -> Unit,
) {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val charWidth = with(density) { (measurer.measure("0000000000", style).size.width / 10f).toDp() }

    @Composable
    fun Chip(placed: PlacedChord, modifier: Modifier) {
        val on = placed.index == current
        Box(
            modifier.then(if (on) Modifier.onGloballyPositioned { onCurrentPosition(it.positionInRoot().y) } else Modifier)
                .clip(RoundedCornerShape(3.dp)).background(if (on) Palette.teal else Color(0xFFEAEAEA))
                .clickable { onChord(placed.chord) }.padding(horizontal = 2.dp, vertical = 1.dp),
        ) { T(pretty(placed.chord), size = style.fontSize * 0.85f, color = if (on) Color.White else Palette.ink) }
    }

    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 24.dp)) {
        val columns = (maxWidth / charWidth).toInt().coerceAtLeast(12)
        Column {
            lines.forEach { line ->
                when {
                    line.lyric.isBlank() && line.chords.isEmpty() -> Spacer(Modifier.height(16.dp))
                    line.lyric.isBlank() -> Row(
                        Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) { line.chords.forEach { Chip(it, Modifier) } }
                    else -> wrap(line, columns).forEach { part ->
                        Column(Modifier.padding(bottom = 10.dp)) {
                            if (part.chords.isNotEmpty()) {
                                ChordRow(part.chords.map { it.column }, charWidth) {
                                    part.chords.forEach { Chip(it, Modifier) }
                                }
                            }
                            T(part.lyric, size = style.fontSize, mono = true, color = style.color)
                        }
                    }
                }
            }
        }
    }
}

/** Places each chip over its character, pushing right only when two would overlap. */
@Composable
private fun ChordRow(columns: List<Int>, charWidth: Dp, content: @Composable () -> Unit) {
    Layout(content, Modifier.fillMaxWidth().padding(bottom = 2.dp)) { measurables, constraints ->
        val placeables = measurables.map { it.measure(Constraints()) }
        var right = 0
        val places = placeables.mapIndexed { i, chip ->
            val x = maxOf((charWidth.toPx() * columns[i]).roundToInt(), right)
            right = x + chip.width + 3.dp.roundToPx()
            x
        }
        layout(constraints.maxWidth, placeables.maxOfOrNull { it.height } ?: 0) {
            placeables.forEachIndexed { i, chip -> chip.place(places[i], 0) }
        }
    }
}

private fun clock(seconds: Float): String {
    val s = seconds.toInt()
    return "${(s / 60).toString().padStart(2, '0')}:${(s % 60).toString().padStart(2, '0')}"
}

@Composable
private fun PlayerBar(
    song: Song,
    sequence: List<Chord>,
    current: Int,
    position: Float,
    total: Float,
    playing: Boolean,
    onPlay: () -> Unit,
    onSeek: (Float) -> Unit,
    onChord: (Chord) -> Unit,
) {
    Column(Modifier.fillMaxWidth().background(Palette.dark).padding(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(54.dp).clip(RoundedCornerShape(4.dp)).background(Palette.teal), Alignment.Center) {
                Icon(Glyph.Note, Color.White, 24.dp)
            }
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                T(song.title, color = Color.White, size = 14.sp, weight = FontWeight.Bold, maxLines = 1)
                T(
                    song.artist.ifBlank { listOfNotNull(song.effectiveKey()?.label, "${song.bpm} BPM").joinToString(" · ") },
                    color = Color.White,
                    size = 13.sp,
                    maxLines = 1,
                )
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 5.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    sequence.distinctBy { it.symbol }.forEach { chord ->
                        val on = sequence.getOrNull(current)?.symbol == chord.symbol
                        Box(
                            Modifier.clip(CircleShape).background(if (on) Palette.teal else Color(0xFF555555))
                                .clickable { onChord(chord) }.padding(horizontal = 11.dp, vertical = 3.dp),
                        ) { T(pretty(chord), color = Color.White, size = 11.sp) }
                    }
                }
            }
            Box(Modifier.size(48.dp).clip(CircleShape).background(Color.White).clickable(onClick = onPlay), Alignment.Center) {
                Icon(if (playing) Glyph.Pause else Glyph.Play, Palette.dark, 20.dp)
            }
        }
        val fraction = if (total > 0f) (position / total).coerceIn(0f, 1f) else 0f
        BoxWithConstraints(
            Modifier.fillMaxWidth().height(24.dp).pointerInput(total) {
                detectTapGestures { onSeek((it.x / size.width).coerceIn(0f, 1f)) }
            },
            Alignment.CenterStart,
        ) {
            Box(Modifier.fillMaxWidth().height(3.dp).background(Color(0xFF666666)))
            Box(Modifier.offset(x = (maxWidth - 11.dp) * fraction).size(11.dp).clip(CircleShape).background(Color.White))
        }
        Row {
            T(clock(position), Modifier.weight(1f), color = Color.LightGray, size = 11.sp)
            T(clock(total), color = Color.LightGray, size = 11.sp)
        }
    }
}
