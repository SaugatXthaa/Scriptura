package com.createsongs.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.shadow
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.createsongs.audio.metronomeBar
import com.createsongs.audio.stringPitches
import com.createsongs.audio.tuningsFor
import com.createsongs.data.Block
import com.createsongs.data.Instrument
import com.createsongs.data.Song
import com.createsongs.data.TabColumn
import com.createsongs.data.TextSize
import com.createsongs.data.exportChordPro
import com.createsongs.data.newId
import com.createsongs.data.songFrom
import com.createsongs.smart.parseSong
import com.createsongs.theory.Chord
import com.createsongs.theory.clusterStart
import com.createsongs.theory.isChordLine
import com.createsongs.theory.Key
import kotlinx.coroutines.delay

private sealed class EditorSheet {
    data object Instruments : EditorSheet()
    data object Chords : EditorSheet()
    data object Progressions : EditorSheet()
    data object Notes : EditorSheet()
    data object Rename : EditorSheet()
    data object Leave : EditorSheet()
    data object Delete : EditorSheet()
    data object More : EditorSheet()
    data object Voice : EditorSheet()
    data object Sections : EditorSheet()
    data class Use(val tool: Tool) : EditorSheet()
    data class BlockMenu(val id: String) : EditorSheet()
    data class Custom(val sectionId: String, val before: String, val after: String) : EditorSheet()
}

private enum class Popover { Key, Tempo, Scroll, Text, More }

private fun lineCount(song: Song) = song.sections.sumOf { s -> s.text.count { it == '\n' } + 1 }

private val NOTE_NAMES = listOf("C", "C#", "D", "Eb", "E", "F", "F#", "G", "Ab", "A", "Bb", "B")

private fun newTab(song: Song): Block.Tab {
    val instrument = if (song.instrument == Instrument.Piano) Instrument.Guitar else song.instrument
    val midi = stringPitches(instrument, song.tuning)
    return Block.Tab(
        strings = midi.map { NOTE_NAMES[it % 12] },
        midi = midi,
        columns = List(32) { TabColumn.empty(midi.size) },
    )
}

@Composable
fun EditorScreen(app: AppState, id: String, isNew: Boolean) {
    val repo = app.repo
    val initial = remember { repo.draft(id) ?: repo.song(id) }
    if (initial == null) {
        LaunchedEffect(Unit) { app.screen = Screen.Library }
        return
    }
    var song by remember { mutableStateOf(initial) }
    var closed by remember { mutableStateOf(false) }
    var sheet by remember { mutableStateOf<EditorSheet?>(null) }
    var popover by remember { mutableStateOf<Popover?>(null) }
    var tabId by remember { mutableStateOf<String?>(null) }

    var focusedId by remember { mutableStateOf(initial.sections.lastOrNull()?.id) }
    var cursor by remember { mutableStateOf(initial.sections.lastOrNull()?.text?.length ?: 0) }
    var focusTarget by remember {
        mutableStateOf(if (isNew) initial.sections.lastOrNull()?.let { FocusTarget(it.id, it.text.length, 0) } else null)
    }
    var serial by remember { mutableStateOf(0) }

    var ticking by remember { mutableStateOf(false) }
    var volume by remember { mutableStateOf(1f) }
    var scrolling by remember { mutableStateOf(false) }
    var speed by remember { mutableStateOf(2) }
    val scroll = rememberScrollState()
    val focusManager = LocalFocusManager.current
    var playingTab by remember { mutableStateOf(false) }
    /** The song as it was right after a paste, before it was re-formatted. */
    var unformatted by remember { mutableStateOf<Song?>(null) }
    var notice by remember { mutableStateOf<String?>(null) }

    fun persist() {
        if (closed) return
        if (isNew) repo.save(song) else repo.saveDraft(song)
    }
    fun update(next: Song) {
        val newLine = lineCount(next) != lineCount(song)
        song = next
        if (newLine) persist() // save as soon as a line is added or removed
    }
    fun focus(sectionId: String, at: Int) {
        serial++
        focusedId = sectionId
        cursor = at
        focusTarget = FocusTarget(sectionId, at, serial)
    }

    // Everything else is saved shortly after typing pauses.
    LaunchedEffect(song) {
        delay(500)
        persist()
    }
    DisposableEffect(Unit) {
        app.pauseHandler = { ticking = false; persist() }
        onDispose {
            persist()
            app.pauseHandler = null
            app.platform.audio.stop()
        }
    }
    LaunchedEffect(ticking, song.bpm, song.beatsPerBar, volume) {
        if (ticking) app.platform.audio.play(metronomeBar(song.bpm, song.beatsPerBar), loop = true, volume = volume)
        else app.platform.audio.stop()
    }
    AutoScroll(scroll, scrolling, speed.toFloat()) { scrolling = false }

    fun close(to: Screen) {
        closed = true
        app.screen = to
    }
    fun save() {
        repo.save(song, keepVersion = true) // overrides the saved song and clears its draft
        close(Screen.View(id))
    }
    fun back() {
        when {
            popover != null -> popover = null
            playingTab -> playingTab = false
            sheet != null -> sheet = null
            tabId != null -> tabId = null
            isNew -> { persist(); close(Screen.Library) }
            repo.song(id)?.sameContent(song) == true -> { repo.discardDraft(id); close(Screen.View(id)) }
            else -> { focusManager.clearFocus(); sheet = EditorSheet.Leave }
        }
    }
    OnBack(app) { back(); true }

    fun addBlock(sectionId: String, before: String, after: String, label: String?) {
        val section = song.sections.firstOrNull { it.id == sectionId } ?: return
        val kept = song.replace(section.copy(text = before))
        if (label != null) {
            val added = Block.Section(label = label, text = after)
            update(kept.insertAfter(sectionId, added))
            focus(added.id, 0)
        } else {
            val tab = newTab(song)
            val rest = Block.Section(label = "", text = after)
            update(kept.insertAfter(sectionId, tab).insertAfter(tab.id, rest))
            focusManager.clearFocus()
            tabId = tab.id
        }
    }

    fun paste(sectionId: String, before: String, pasted: String, after: String) {
        val section = song.sections.firstOrNull { it.id == sectionId } ?: return
        val raw = song.replace(section.copy(text = before + pasted + after))
        val parsed = parseSong(pasted)
        val single = parsed.blocks.singleOrNull() as? Block.Section
        if (!parsed.structured && single != null) {
            // Plain lines: tidy them and keep them where they were pasted.
            update(raw.replace(section.copy(text = before + single.text + after)))
            focus(sectionId, before.length + single.text.length)
        } else {
            var next = song.replace(section.copy(text = before.trimEnd('\n')))
            var last = sectionId
            parsed.blocks.forEach {
                next = next.insertAfter(last, it)
                last = it.id
            }
            val rest = after.trim('\n')
            if (rest.isNotEmpty() || parsed.blocks.last() is Block.Tab) {
                val tailBlock = Block.Section(label = "", text = rest)
                next = next.insertAfter(last, tailBlock)
                last = tailBlock.id
            }
            if (before.isBlank()) next = next.remove(sectionId)
            update(next)
            next.sections.firstOrNull { it.id == last }?.let { focus(it.id, it.text.length) }
        }
        // Details found in the text fill in settings that are still untouched.
        song = song.copy(
            artist = song.artist.ifBlank { parsed.artist.orEmpty() },
            key = song.key ?: parsed.key,
            capo = if (song.capo == 0) parsed.capo else song.capo,
            bpm = if (song.bpm == 100) parsed.bpm ?: 100 else song.bpm,
            notes = song.notes.ifBlank { parsed.notes },
        )
        unformatted = raw
        persist()
    }

    /** Adds converted pictures or files to the end of this song. */
    fun append(songs: List<Song>, fromPicture: Boolean, error: String?) {
        if (closed) return
        notice = error ?: if (fromPicture) "Added. Please check the chords and words." else "Added to the end of the song."
        val blocks = songs.flatMap { it.blocks }.map {
            // New ids, so blocks can never clash with ones already here.
            when (it) {
                is Block.Section -> it.copy(id = newId())
                is Block.Tab -> it.copy(id = newId())
            }
        }
        if (blocks.isNotEmpty()) {
            update(song.copy(blocks = song.blocks + blocks))
            persist()
        }
    }

    /** The focused section split after the cursor's line: id, text before, text after. */
    fun splitAtCursor(): Triple<String, String, String>? {
        val section = song.sections.firstOrNull { it.id == focusedId } ?: song.sections.lastOrNull() ?: return null
        val text = section.text
        val at = cursor.coerceIn(0, text.length)
        val end = text.indexOf('\n', at).let { if (it < 0) text.length else it }
        return Triple(section.id, text.substring(0, end).trimEnd('\n'), text.substring(end).trimStart('\n'))
    }

    /** Inserts a chord at the cursor, or a chord line at the cursor's line. */
    fun insert(value: String, wholeLine: Boolean) {
        val section = song.sections.firstOrNull { it.id == focusedId } ?: song.sections.lastOrNull() ?: return
        val text = section.text
        var at = cursor.coerceIn(0, text.length)
        if (!wholeLine) {
            val start = if (at == 0) 0 else text.lastIndexOf('\n', at - 1) + 1
            val end = text.indexOf('\n', at).let { if (it < 0) text.length else it }
            val line = text.substring(start, end)
            if (line.isNotBlank() && !isChordLine(line)) {
                val column = clusterStart(line, at - start)
                val aboveStart = if (start >= 2) text.lastIndexOf('\n', start - 2) + 1 else 0
                val above = if (start > 0) text.substring(aboveStart, start - 1) else ""
                val existing = if (start > 0 && isChordLine(above)) above else null
                var chords = (existing ?: "").padEnd(column)
                val tail = chords.drop(column + value.length).trimStart()
                chords = chords.take(column) + value + if (tail.isEmpty()) "" else " $tail"
                val head = if (existing != null) text.substring(0, aboveStart) else text.substring(0, start)
                update(song.replace(section.copy(text = head + chords + "\n" + text.substring(start))))
                focus(section.id, head.length + chords.length + 1 + (at - start))
                return
            }
        }
        val piece: String
        if (wholeLine) {
            val start = if (at == 0) 0 else text.lastIndexOf('\n', at - 1) + 1
            val end = text.indexOf('\n', at).let { if (it < 0) text.length else it }
            val blank = text.substring(start, end).isBlank()
            at = end
            piece = if (blank) value else "\n$value"
        } else {
            piece = (if (at > 0 && !text[at - 1].isWhitespace()) " " else "") + value +
                (if (at < text.length && !text[at].isWhitespace()) " " else "")
        }
        update(song.replace(section.copy(text = text.substring(0, at) + piece + text.substring(at))))
        focus(section.id, at + piece.length)
    }

    val songKey = song.effectiveKey()
    val keyLabel = buildString {
        append(songKey?.short ?: "None")
        if (song.transpose != 0) append(" · ${if (song.transpose > 0) "+" else ""}${song.transpose}")
        if (song.capo > 0) append(" · Capo ${song.capo}")
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            // Header
            Box(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 2.dp)) {
                Row(Modifier.align(Alignment.CenterStart).clickable { back() }.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    // v1.71.0: the chord-library "‹" back glyph (one back control)
                    T("‹", size = 26.sp, color = Palette.brown)
                    T("Songs", Modifier.padding(start = 4.dp), size = 15.sp, color = Palette.brown)
                }
                Column(Modifier.align(Alignment.Center).widthIn(max = if (isNew) 170.dp else 110.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    T(song.title, size = 15.sp, weight = FontWeight.Bold, maxLines = 1)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(7.dp).clip(CircleShape).background(Palette.green))
                        T(if (isNew) "Autosaved" else "Draft saved", Modifier.padding(start = 5.dp), size = 11.sp, color = Palette.muted)
                    }
                }
                Row(Modifier.align(Alignment.CenterEnd), verticalAlignment = Alignment.CenterVertically) {
                if (!isNew) Btn("Save", filled = true) { save() }
                IconButton(Glyph.Share) { app.platform.share(song.title, exportChordPro(song)) }
                Box {
                    IconButton(Glyph.More) { popover = Popover.More }
                    if (popover == Popover.More) Menu({ popover = null }, 220.dp) {
                        MenuItem("Rename…") { popover = null; sheet = EditorSheet.Rename }
                        MenuItem("Make a copy") {
                            popover = null
                            repo.save(song.copy(id = newId(), title = "${song.title} copy"))
                        }
                        MenuItem("Voice to lyrics") { popover = null; focusManager.clearFocus(); ticking = false; sheet = EditorSheet.Voice }
                        fun open(tool: Tool) { popover = null; focusManager.clearFocus(); sheet = EditorSheet.Use(tool) }
                        MenuItem("Add from photos") {
                            popover = null
                            app.platform.pickImages { images ->
                                if (images.isNotEmpty()) app.readPictures(images, isPdf = false, song.title, ::append)
                            }
                        }
                        MenuItem("Add from file") {
                            popover = null
                            app.platform.pickFile { name, content -> app.readFile(name, content, ::append) }
                        }
                        MenuItem("Add to collection…") { open(Tool.Collections) }
                        MenuItem("Version history") { open(Tool.Versions) }
                        MenuItem("Perform") {
                            popover = null
                            if (isNew) { persist(); close(Screen.Perform(listOf(id), 0)) }
                            else { save(); app.screen = Screen.Perform(listOf(id), 0) }
                        }
                        MenuItem("Print") { popover = null; app.printSong(song) }
                        MenuItem("Download PDF") { popover = null; app.downloadPdf(song) }
                        MenuItem("Download ChordPro") { popover = null; app.downloadChordPro(song) }
                        MenuItem("Download song file") { popover = null; app.downloadSongs(listOf(song)) }
                        MenuItem("Share ChordPro") { popover = null; app.platform.share(song.title, exportChordPro(song)) }
                        MenuItem("Delete song", Palette.red) { popover = null; sheet = EditorSheet.Delete }
                    }
                }
                }
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(Palette.line))

            // Toolbar
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box {
                    Segment({ popover = Popover.Key }) { T("Key: $keyLabel", size = 12.sp) }
                    if (popover == Popover.Key) Menu({ popover = null }, 220.dp, Alignment.TopStart) {
                        var query by remember { mutableStateOf("") }
                        Input(query, { query = it }, "Search keys")
                        val suggested = Key.suggest(song.chords()).ifEmpty { listOf("C", "G", "Am", "Em").mapNotNull(Key::fromShort) }
                        val list = if (query.isBlank()) suggested else Key.all.filter { it.label.startsWith(query.trim(), true) }.take(5)
                        list.forEach { option ->
                            MenuItem(option.label, if (option == songKey) Palette.blue else Palette.ink) { update(song.copy(key = option.short)) }
                        }
                        Stepper("Transpose", song.transpose, -11..11) { update(song.transposedBy(it - song.transpose)) }
                        Spacer(Modifier.height(8.dp))
                        Stepper("Capo", song.capo, 0..11) { update(song.copy(capo = it)) }
                    }
                }
                Box {
                    Segment({ popover = Popover.Tempo }) { T("${song.bpm} · ${song.signature}", size = 12.sp) }
                    if (popover == Popover.Tempo) Menu({ popover = null }, 240.dp, Alignment.TopStart) {
                        Stepper("BPM", song.bpm, 30..300) { update(song.copy(bpm = it)) }
                        Spacer(Modifier.height(10.dp))
                        T("Time signature", size = 12.sp, color = Palette.muted)
                        listOf("2/4", "3/4", "4/4", "5/4", "6/8", "7/8", "9/8", "12/8").chunked(4).forEach { row ->
                            Row {
                                row.forEach { sig ->
                                    Box(
                                        Modifier.weight(1f).clip(RoundedCornerShape(6.dp))
                                            .background(if (sig == song.signature) Palette.blueSoft else Palette.surface)
                                            .clickable { update(song.copy(signature = sig)) }.padding(vertical = 10.dp),
                                        Alignment.Center,
                                    ) { T(sig, size = 13.sp) }
                                }
                            }
                        }
                        var other by remember { mutableStateOf("") }
                        Input(other, {
                            other = it
                            if (it.matches(Regex("([1-9]|1[0-6])/(2|4|8|16)"))) update(song.copy(signature = it))
                        }, "Other, e.g. 11/8", keyboard = KeyboardOptions(keyboardType = KeyboardType.Ascii))
                        Spacer(Modifier.height(10.dp))
                        T("Volume", size = 12.sp, color = Palette.muted)
                        BoxWithConstraints(
                            Modifier.fillMaxWidth().height(28.dp).pointerInput(Unit) {
                                detectTapGestures { volume = (it.x / size.width).coerceIn(0f, 1f) }
                            },
                            Alignment.CenterStart,
                        ) {
                            Box(Modifier.fillMaxWidth().height(3.dp).background(Palette.line))
                            Box(Modifier.width(maxWidth * volume).height(3.dp).background(Palette.blue))
                        }
                    }
                }
                Segment({ scrolling = false; ticking = !ticking }, filled = true) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(if (ticking) Glyph.Pause else Glyph.Play, Color.White, 11.dp)
                        T(if (ticking) "Stop" else "Play", Modifier.padding(start = 6.dp), size = 12.sp, color = Color.White)
                    }
                }
                Segment({ focusManager.clearFocus(); sheet = EditorSheet.Instruments }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        T(song.instrument.name, Modifier.padding(end = 6.dp), size = 12.sp)
                        Icon(Glyph.Down, size = 10.dp)
                    }
                }
                if (song.instrument != Instrument.Piano) {
                    Segment({ focusManager.clearFocus(); ticking = false; sheet = EditorSheet.Use(Tool.Tuner) }) {
                        Icon(Glyph.Fork, size = 15.dp)
                    }
                }
                Box {
                    Segment({ popover = Popover.Scroll }) { Icon(Glyph.Scroll, if (scrolling) Palette.blue else Palette.ink, 15.dp) }
                    if (popover == Popover.Scroll) Menu({ popover = null }, 230.dp) {
                        Btn(if (scrolling) "Stop" else "Start", Modifier.fillMaxWidth(), filled = true) {
                            focusManager.clearFocus()
                            scrolling = !scrolling
                            popover = null
                        }
                        Spacer(Modifier.height(10.dp))
                        T("Speed", size = 12.sp, color = Palette.muted)
                        Segmented(listOf(1, 2, 3, 4, 5), speed, { "$it×" }) { speed = it }
                    }
                }
                Box {
                    Segment({ popover = Popover.Text }) { T("Aa", size = 12.sp, weight = FontWeight.SemiBold) }
                    if (popover == Popover.Text) Menu({ popover = null }, 230.dp) {
                        T("Text size", size = 12.sp, color = Palette.muted)
                        Segmented(TextSize.entries.toList(), repo.display.textSize, { it.name }) {
                            repo.setDisplay(repo.display.copy(textSize = it))
                        }
                        Toggle("Syllable counts", repo.display.syllableCounts) { repo.setDisplay(repo.display.copy(syllableCounts = it)) }
                        Toggle("Rhyme colors", repo.display.rhymeColors) { repo.setDisplay(repo.display.copy(rhymeColors = it)) }
                    }
                }
            }

            notice?.let {
                Row(Modifier.fillMaxWidth().background(Palette.notice).padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    T(it, Modifier.weight(1f).padding(vertical = 8.dp), size = 13.sp)
                    IconButton(Glyph.Close, Palette.muted) { notice = null }
                }
            }
            unformatted?.let { raw ->
                Row(Modifier.fillMaxWidth().background(Palette.blueSoft).padding(horizontal = 12.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    T("Pasted text was aligned.", Modifier.weight(1f), size = 13.sp)
                    Box(Modifier.clickable { update(raw); unformatted = null; focusManager.clearFocus() }.padding(10.dp)) {
                        T("Undo", size = 13.sp, color = Palette.blue, weight = FontWeight.Bold)
                    }
                    IconButton(Glyph.Close, Palette.muted) { unformatted = null }
                }
            }

            // Body
            Box(Modifier.weight(1f).fillMaxWidth()) {
            Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(end = 12.dp)) {
                if (repo.display.diagramsAbove) {
                    Row(Modifier.horizontalScroll(rememberScrollState()).padding(12.dp), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                        song.chords().distinctBy { it.symbol }.forEach { chord ->
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                T(chord.symbol, color = Palette.blue, weight = FontWeight.Bold, size = 13.sp)
                                ChordDiagram(chord, song.instrument, song.tuning, if (song.instrument == Instrument.Piano) 130.dp else 66.dp)
                            }
                        }
                    }
                }
                song.blocks.forEach { block ->
                    key(block.id) {
                        when (block) {
                            is Block.Section -> {
                                if (block.label.isNotEmpty()) {
                                    BlockHeader(song.heading(block)) { focusManager.clearFocus(); sheet = EditorSheet.BlockMenu(block.id) }
                                }
                                SectionEditor(
                                    app, song, block, focusTarget,
                                    onCursor = { focusedId = block.id; cursor = it },
                                    onText = { text -> update(song.replace(block.copy(text = text))) },
                                    onPaste = { before, pasted, after -> paste(block.id, before, pasted, after) },
                                )
                            }
                            is Block.Tab -> Column {
                                BlockHeader("Tab") { focusManager.clearFocus(); sheet = EditorSheet.BlockMenu(block.id) }
                                Box(Modifier.padding(start = 16.dp)) {
                                    TabGrid(block, song.beatsPerBar, null) { _, _ -> focusManager.clearFocus(); tabId = block.id }
                                }
                            }
                        }
                    }
                }
                val none = remember { MutableInteractionSource() }
                Spacer(
                    Modifier.fillMaxWidth().height(280.dp).clickable(none, null) {
                        song.sections.lastOrNull()?.let { focus(it.id, it.text.length) }
                    },
                )
            }

            Column(
                Modifier.align(Alignment.BottomEnd).padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalAlignment = Alignment.End,
            ) {
                Pill("Section") { sheet = EditorSheet.Sections }
                Pill("Tab block") {
                    splitAtCursor()?.let { (sectionId, before, after) -> addBlock(sectionId, before, after, null) }
                }
            }
            }

            // Bottom bar
            Box(Modifier.fillMaxWidth().height(1.dp).background(Palette.line))
            Row(Modifier.fillMaxWidth()) {
                listOf(
                    "Chords" to EditorSheet.Chords,
                    "Words" to EditorSheet.Use(Tool.Words),
                    "Recordings" to EditorSheet.Use(Tool.Recordings),
                    "More" to EditorSheet.More,
                ).forEach { (label, target) ->
                    // Chords is the resting tab, as in the design.
                    val active = if (sheet == null) target == EditorSheet.Chords else sheet == target
                    Column(
                        Modifier.weight(1f).clickable { focusManager.clearFocus(); sheet = target },
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Row(Modifier.padding(vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (label == "More") Box(Modifier.padding(end = 5.dp)) { Icon(Glyph.Wave, Palette.muted, 14.dp) }
                            T(label, size = 13.sp, color = if (active) Palette.accent else Palette.muted)
                        }
                        Box(Modifier.width(56.dp).height(2.dp).background(if (active) Palette.accent else Color.Transparent))
                    }
                }
            }
        }

        val tab = song.blocks.firstOrNull { it.id == tabId } as? Block.Tab
        if (tab != null) {
            TabEditor(
                tab,
                song.beatsPerBar,
                bpm = song.bpm,
                onBpm = { update(song.copy(bpm = it)) },
                onChange = { update(song.replace(it)) },
                onPlay = { ticking = false; playingTab = true },
                onDelete = { update(song.remove(tab.id)); tabId = null },
                onDone = { persist(); tabId = null },
                readClipboard = { onText -> app.platform.readClipboard(onText) },
            )
            if (playingTab) TabPlayer(app, song, tab, { update(song.copy(bpm = it)) }) { playingTab = false }
        }

        fun dismiss() { sheet = null }
        when (val open = sheet) {
            EditorSheet.Instruments -> Sheet("Instrument", ::dismiss) {
                Segmented(Instrument.entries.toList(), song.instrument, { it.name }) {
                    update(song.copy(instrument = it, tuning = "Standard"))
                }
                val tunings = tuningsFor(song.instrument).keys.toList()
                if (tunings.isNotEmpty()) {
                    Spacer(Modifier.height(14.dp))
                    T("Tuning", size = 13.sp)
                    var open by remember { mutableStateOf(false) }
                    Box(Modifier.padding(top = 6.dp)) {
                        Row(
                            Modifier.fillMaxWidth().border(1.dp, Palette.line, RoundedCornerShape(8.dp))
                                .clickable { open = true }.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            T(song.tuning, Modifier.weight(1f), size = 14.sp)
                            Icon(Glyph.Down, size = 12.dp)
                        }
                        if (open) Menu({ open = false }, alignment = Alignment.TopStart) {
                            tunings.forEach { MenuItem(it) { update(song.copy(tuning = it)); open = false } }
                        }
                    }
                }
                if (tunings.isNotEmpty()) {
                    var custom by remember { mutableStateOf(if (song.tuning in tunings) "" else song.tuning) }
                    Spacer(Modifier.height(8.dp))
                    Input(custom, {
                        custom = it
                        val notes = it.trim().split(Regex("\\s+"))
                        val count = stringPitches(song.instrument, "Standard").size
                        if (notes.size == count && notes.all { n -> n.matches(Regex("[A-Ga-g][#b]?")) }) {
                            update(song.copy(tuning = it.trim()))
                        }
                    }, "Custom tuning, lowest first, e.g. D G D G B D")
                }
                Spacer(Modifier.height(10.dp))
                Toggle("Show chord diagrams above the song", repo.display.diagramsAbove) {
                    repo.setDisplay(repo.display.copy(diagramsAbove = it))
                }
            }
            EditorSheet.Chords -> Sheet("Chords", ::dismiss) {
                val used = songKey ?: Key("C", false)
                T("In ${used.label}. Put the cursor on a word, then tap a chord.", size = 13.sp, color = Palette.muted)
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                    used.chords().mapNotNull(Chord::parse).forEach { chord ->
                        Column(
                            Modifier.clickable { dismiss(); insert(chord.symbol, wholeLine = false) },
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            T(chord.symbol, weight = FontWeight.Bold, color = Palette.blue)
                            ChordDiagram(chord, song.instrument, song.tuning, if (song.instrument == Instrument.Piano) 130.dp else 70.dp)
                        }
                    }
                }
            }
            EditorSheet.Progressions -> Sheet("Progressions", ::dismiss) {
                val used = songKey ?: Key("C", false)
                val chords = used.chords()
                val patterns = if (used.minor) listOf(
                    "i – VI – III – VII" to listOf(0, 5, 2, 6),
                    "i – iv – v" to listOf(0, 3, 4),
                    "i – VII – VI – VII" to listOf(0, 6, 5, 6),
                ) else listOf(
                    "I – V – vi – IV" to listOf(0, 4, 5, 3),
                    "I – IV – V" to listOf(0, 3, 4),
                    "ii – V – I" to listOf(1, 4, 0),
                    "vi – IV – I – V" to listOf(5, 3, 0, 4),
                )
                patterns.forEach { (name, degrees) ->
                    val line = degrees.joinToString("    ") { chords[it] }
                    MenuItem("$name     $line") { dismiss(); insert(line, wholeLine = true) }
                }
            }
            EditorSheet.Notes -> Sheet("Notes", ::dismiss) {
                Input(song.notes, { update(song.copy(notes = it)) }, "Ideas for this song", Modifier.height(160.dp), singleLine = false)
            }
            EditorSheet.Rename -> Sheet("Rename", ::dismiss) {
                NameForm(song.title, "Untitled song", "Rename", ::dismiss) {
                    update(song.copy(title = it.ifBlank { song.title }))
                    dismiss()
                }
            }
            EditorSheet.Leave -> Sheet("Save your changes?", ::dismiss) {
                Btn("Save", Modifier.fillMaxWidth(), filled = true) { save() }
                Spacer(Modifier.height(8.dp))
                Btn("Discard changes", Modifier.fillMaxWidth()) {
                    closed = true
                    repo.discardDraft(id)
                    app.screen = Screen.View(id)
                }
                Spacer(Modifier.height(8.dp))
                Btn("Keep editing", Modifier.fillMaxWidth(), onClick = ::dismiss)
            }
            EditorSheet.Delete -> Sheet("Delete “${song.title}”?", ::dismiss) {
                Btn("Delete song", Modifier.fillMaxWidth(), filled = true, color = Palette.red) {
                    closed = true
                    app.deleteSong(id)
                    app.screen = Screen.Library
                }
                Spacer(Modifier.height(8.dp))
                Btn("Cancel", Modifier.fillMaxWidth(), onClick = ::dismiss)
            }
            is EditorSheet.BlockMenu -> Sheet("Block", ::dismiss) {
                val block = song.blocks.firstOrNull { it.id == open.id }
                if (block is Block.Section) {
                    SECTION_TYPES.forEach { type ->
                        MenuItem(type, if (type == block.label) Palette.blue else Palette.ink) {
                            update(song.replace(block.copy(label = type)))
                            dismiss()
                        }
                    }
                }
                MenuItem("Delete block", Palette.red) { update(song.remove(open.id)); dismiss() }
            }
            is EditorSheet.Custom -> Sheet("Section name", ::dismiss) {
                NameForm("", "e.g. Solo", "Add section", ::dismiss) {
                    dismiss()
                    addBlock(open.sectionId, open.before, open.after, it.ifBlank { "Section" })
                }
            }
            EditorSheet.Sections -> Sheet("Add section", ::dismiss) {
                SECTION_TYPES.forEach { type ->
                    MenuItem(type) {
                        dismiss()
                        splitAtCursor()?.let { (sectionId, before, after) -> addBlock(sectionId, before, after, type) }
                    }
                }
                MenuItem("Custom…") {
                    splitAtCursor()?.let { (sectionId, before, after) -> sheet = EditorSheet.Custom(sectionId, before, after) }
                }
            }
            EditorSheet.Voice -> VoiceSheet(app, song.effectiveKey(), ::dismiss) { text ->
                dismiss()
                append(listOf(songFrom(parseSong(text), "Voice")), false, null)
            }
            EditorSheet.More -> Sheet("More", ::dismiss) {
                MenuItem("Progressions") { sheet = EditorSheet.Progressions }
                MenuItem("Notes") { sheet = EditorSheet.Notes }
                MenuItem("Comments") { sheet = EditorSheet.Use(Tool.Comments) }
                MenuItem("Exercises") { sheet = EditorSheet.Use(Tool.Exercises) }
            }
            is EditorSheet.Use -> ToolSheet(
                app, open.tool, song, ::dismiss,
                onWord = { dismiss(); insert(it, wholeLine = false) },
                onLine = { dismiss(); insert(it, wholeLine = true) },
                onRestore = { update(it.copy(id = id)); persist(); dismiss() },
            )
            null -> Unit
        }
    }
}

@Composable
private fun Segment(onClick: () -> Unit, filled: Boolean = false, content: @Composable () -> Unit) {
    val shape = RoundedCornerShape(10.dp)
    Box(
        Modifier.height(34.dp).clip(shape).background(if (filled) Palette.accent else Palette.chip)
            .clickable(onClick = onClick).padding(horizontal = 12.dp),
        Alignment.Center,
    ) { content() }
}

@Composable
private fun BlockHeader(title: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(start = 16.dp, top = 16.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Badge(title.uppercase(), strong = true)
        Box(Modifier.padding(start = 10.dp).weight(1f).height(1.dp).background(Palette.line))
    }
}

@Composable
private fun Pill(text: String, onClick: () -> Unit) {
    Row(
        Modifier.shadow(3.dp, CircleShape).clip(CircleShape).background(Palette.surface)
            .border(1.dp, Palette.line, CircleShape).clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Glyph.Plus, Palette.brown, 11.dp)
        T(text, Modifier.padding(start = 6.dp), size = 13.sp, color = Palette.brown)
    }
}
