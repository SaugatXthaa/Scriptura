package com.createsongs.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.createsongs.audio.Tuned
import com.createsongs.audio.detectPitch
import com.createsongs.audio.nearestNote
import com.createsongs.audio.stringPitches
import com.createsongs.audio.toneSound
import com.createsongs.data.Comment
import com.createsongs.data.Instrument
import com.createsongs.data.Recording
import com.createsongs.data.Song
import com.createsongs.data.newId
import com.createsongs.data.now
import com.createsongs.theory.WordLookup
import com.createsongs.theory.lookUp
import kotlinx.coroutines.delay

enum class Tool(val title: String) {
    Tuner("Tuner"),
    Recordings("Recordings"),
    Comments("Comments"),
    Words("Words"),
    Exercises("Exercises"),
    Versions("Version history"),
    Collections("Add to collection"),
    Export("Print and download"),
}

fun timeAgo(time: Long): String {
    val minutes = (now() - time) / 60_000
    return when {
        minutes < 1 -> "Just now"
        minutes < 60 -> "$minutes min ago"
        minutes < 1440 -> "${minutes / 60} h ago"
        else -> "${minutes / 1440} d ago"
    }
}

/**
 * [onWord] and [onLine] are given by the editor to insert into the song; [onRestore]
 * receives an earlier version.
 */
@Composable
fun BoxScope.ToolSheet(
    app: AppState,
    tool: Tool,
    song: Song,
    onDismiss: () -> Unit,
    onWord: ((String) -> Unit)? = null,
    onLine: ((String) -> Unit)? = null,
    onRestore: (Song) -> Unit = {},
) {
    Sheet(tool.title, onDismiss) {
        Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
            when (tool) {
                Tool.Tuner -> Tuner(app, song)
                Tool.Recordings -> Recordings(app, song)
                Tool.Comments -> Comments(app, song)
                Tool.Words -> Words(app, onWord)
                Tool.Exercises -> Exercises(onLine)
                Tool.Versions -> Versions(app, song, onRestore)
                Tool.Collections -> Collections(app, song)
                Tool.Export -> {
                    Btn("Print", Modifier.fillMaxWidth(), filled = true) { onDismiss(); app.printSong(song) }
                    Spacer(Modifier.height(8.dp))
                    Btn("Download PDF", Modifier.fillMaxWidth()) { onDismiss(); app.downloadPdf(song) }
                    Spacer(Modifier.height(8.dp))
                    Btn("Download ChordPro (.cho)", Modifier.fillMaxWidth()) { onDismiss(); app.downloadChordPro(song) }
                    Spacer(Modifier.height(8.dp))
                    Btn("Download song file (.csong)", Modifier.fillMaxWidth()) { onDismiss(); app.downloadSongs(listOf(song)) }
                    T("All three files can be imported again with chords, lyrics and tabs intact.", Modifier.padding(top = 10.dp), size = 12.sp, color = Palette.muted)
                }
            }
        }
    }
}

@Composable
private fun Tuner(app: AppState, song: Song) {
    var heard by remember { mutableStateOf<Tuned?>(null) }
    var denied by remember { mutableStateOf(false) }
    DisposableEffect(Unit) {
        app.platform.listen(
            onSamples = { samples, rate -> detectPitch(samples, rate)?.let { heard = nearestNote(it) } },
            onDenied = { denied = true },
        )
        onDispose {
            app.platform.stopListening()
            app.platform.audio.stop()
        }
    }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        val cents = heard?.cents ?: 0
        val good = heard != null && kotlin.math.abs(cents) <= 5
        T(heard?.name ?: "—", size = 48.sp, weight = FontWeight.Bold, color = if (good) Color(0xFF2E7D32) else Palette.ink)
        T(
            when {
                denied -> "Microphone access is off. Allow it in Settings."
                heard == null -> "Play one string"
                good -> "In tune"
                cents < 0 -> "${-cents} cents flat"
                else -> "$cents cents sharp"
            },
            size = 13.sp,
            color = Palette.muted,
        )
        BoxWithConstraints(Modifier.fillMaxWidth().height(40.dp), Alignment.CenterStart) {
            Box(Modifier.fillMaxWidth().height(3.dp).background(Palette.line))
            Box(Modifier.offset(x = maxWidth / 2).size(2.dp, 24.dp).background(Palette.muted))
            Box(
                Modifier.offset(x = (maxWidth - 8.dp) * ((cents + 50) / 100f).coerceIn(0f, 1f)).size(8.dp, 32.dp)
                    .background(if (good) Color(0xFF2E7D32) else Palette.blue),
            )
        }
        T("Or tap a string to hear it", size = 12.sp, color = Palette.muted)
        val instrument = if (song.instrument == Instrument.Piano) Instrument.Guitar else song.instrument
        Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            stringPitches(instrument, song.tuning).forEach { midi ->
                Btn(Tuned(midi, 0).name) { app.platform.audio.play(toneSound(midi), loop = false, volume = 1f) }
            }
        }
    }
}

@Composable
private fun Recordings(app: AppState, song: Song) {
    val extras = app.repo.extras(song.id)
    var active by remember { mutableStateOf<String?>(null) }
    var seconds by remember { mutableStateOf(0) }
    var playing by remember { mutableStateOf<Recording?>(null) }
    var message by remember { mutableStateOf("") }
    var gone by remember { mutableStateOf(false) }

    fun finish() {
        val file = active ?: return
        active = null
        app.platform.stopRecording()
        val current = app.repo.extras(song.id)
        val take = Recording(newId(), file, "Take ${current.recordings.size + 1}", seconds, now())
        app.repo.setExtras(song.id, current.copy(recordings = current.recordings + take))
    }
    LaunchedEffect(active) {
        seconds = 0
        while (active != null) {
            delay(1000)
            seconds++
        }
    }
    LaunchedEffect(playing) {
        val now = playing ?: return@LaunchedEffect
        delay((now.seconds + 1) * 1000L)
        playing = null
    }
    DisposableEffect(Unit) {
        onDispose {
            gone = true
            finish()
            app.platform.stopPlayback()
        }
    }

    Btn(
        if (active == null) "● Record" else "■ Stop (${seconds}s)",
        Modifier.fillMaxWidth(),
        filled = true,
        color = Palette.red,
    ) {
        if (active != null) finish()
        else {
            val file = "rec-${newId()}.m4a"
            app.platform.stopPlayback()
            app.platform.startRecording(
                file,
                onStarted = {
                    if (gone) {
                        // The permission answer arrived after the sheet was closed.
                        app.platform.stopRecording()
                        app.platform.deleteRecording(file)
                    } else {
                        message = ""
                        active = file
                    }
                },
                onDenied = { message = "Couldn't record. Check microphone access in Settings." },
            )
        }
    }
    if (message.isNotEmpty()) T(message, size = 12.sp, color = Palette.red)
    extras.recordings.asReversed().forEach { take ->
        Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(if (playing == take) Glyph.Pause else Glyph.Play, Palette.blue) {
                if (playing == take) {
                    app.platform.stopPlayback()
                    playing = null
                } else {
                    app.platform.playRecording(take.file)
                    playing = take
                }
            }
            Column(Modifier.weight(1f)) {
                T(take.name, size = 14.sp)
                T("${take.seconds}s · ${timeAgo(take.createdAt)}", size = 12.sp, color = Palette.muted)
            }
            IconButton(Glyph.Close, Palette.muted) {
                app.platform.stopPlayback()
                app.platform.deleteRecording(take.file)
                app.repo.setExtras(song.id, extras.copy(recordings = extras.recordings - take))
            }
        }
    }
}

@Composable
private fun Comments(app: AppState, song: Song) {
    val extras = app.repo.extras(song.id)
    var text by remember { mutableStateOf("") }
    extras.comments.forEach { comment ->
        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                T(comment.text, size = 14.sp)
                T(timeAgo(comment.createdAt), size = 11.sp, color = Palette.muted)
            }
            IconButton(Glyph.Close, Palette.muted) {
                app.repo.setExtras(song.id, extras.copy(comments = extras.comments - comment))
            }
        }
    }
    Input(text, { text = it }, "Add a comment", singleLine = false)
    Spacer(Modifier.height(8.dp))
    Btn("Add comment", Modifier.fillMaxWidth(), filled = true) {
        if (text.isNotBlank()) {
            app.repo.setExtras(song.id, extras.copy(comments = extras.comments + Comment(newId(), text.trim(), now())))
            text = ""
        }
    }
}

private val LOOKUPS = listOf(
    "Rhymes" to WordLookup.Rhymes,
    "Near rhymes" to WordLookup.NearRhymes,
    "Synonyms" to WordLookup.Synonyms,
    "Starts with" to WordLookup.StartsWith,
)

@Composable
private fun Words(app: AppState, onWord: ((String) -> Unit)?) {
    var word by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<String>>(emptyList()) }
    var status by remember { mutableStateOf("Works offline.") }
    val words = remember { app.platform.words() }

    Input(word, { word = it }, "Type a word")
    Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        LOOKUPS.forEach { (label, kind) ->
            Btn(label) {
                results = lookUp(word, kind, words)
                status = when {
                    results.isEmpty() -> "No matches."
                    onWord != null -> "Tap a word to insert it."
                    else -> ""
                }
            }
        }
    }
    T(status, size = 12.sp, color = Palette.muted)
    results.chunked(3).forEach { row ->
        Row {
            row.forEach { result ->
                Box(Modifier.weight(1f).clip(RoundedCornerShape(6.dp)).clickable { onWord?.invoke(result) }.padding(8.dp)) {
                    T(result, size = 14.sp)
                }
            }
            repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

private val EXERCISES = listOf(
    Triple("Object writing", "Pick an object in the room and describe it for ten minutes using all five senses.", null),
    Triple("Four chords, new story", "Write a verse over this loop about something that happened today.", "C    G    Am    F"),
    Triple("Minor mood", "Write a chorus that answers a question asked in the first line.", "Am    F    C    G"),
    Triple("Title first", "Write five titles. Choose one and make it the last line of every chorus.", null),
    Triple("Rhyme chain", "Write eight lines where each one rhymes with the middle of the line before.", null),
    Triple("Twelve-bar blues", "Say a line, repeat it, then answer it.", "E7    A7    E7    B7    A7    E7"),
)

@Composable
private fun Exercises(onLine: ((String) -> Unit)?) {
    EXERCISES.forEach { (name, prompt, chords) ->
        Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
            T(name, weight = FontWeight.Bold, size = 14.sp)
            T(prompt, size = 13.sp, color = Palette.muted)
            if (chords != null) {
                T(chords, Modifier.padding(top = 4.dp), size = 13.sp, mono = true, color = Palette.blue)
                if (onLine != null) Btn("Use these chords", Modifier.padding(top = 4.dp)) { onLine(chords) }
            }
        }
    }
}

@Composable
private fun Versions(app: AppState, song: Song, onRestore: (Song) -> Unit) {
    val versions = app.repo.extras(song.id).versions
    if (versions.isEmpty()) T("A version is kept each time you save changes to a song.", size = 13.sp, color = Palette.muted)
    versions.forEach { version ->
        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                T("${version.song.title} · ${timeAgo(version.savedAt)}", size = 14.sp)
                val preview = version.song.sections.firstOrNull { it.text.isNotBlank() }?.text?.lineSequence()?.take(2)?.joinToString("\n")
                T(preview ?: "Empty", size = 12.sp, mono = true, color = Palette.muted, maxLines = 2)
            }
            Btn("Restore") { onRestore(version.song) }
        }
    }
}

@Composable
private fun Collections(app: AppState, song: Song) {
    val extras = app.repo.extras(song.id)
    var name by remember { mutableStateOf("") }
    app.repo.collections.forEach { collection ->
        Toggle(collection, collection in extras.collections) { on ->
            val next = if (on) extras.collections + collection else extras.collections - collection
            app.repo.setExtras(song.id, extras.copy(collections = next))
        }
    }
    Input(name, { name = it }, "New collection")
    Spacer(Modifier.height(8.dp))
    Btn("Create and add", Modifier.fillMaxWidth(), filled = true) {
        val clean = name.trim()
        if (clean.isNotEmpty()) {
            app.repo.addCollection(clean)
            app.repo.setExtras(song.id, extras.copy(collections = (extras.collections + clean).distinct()))
            name = ""
        }
    }
}
