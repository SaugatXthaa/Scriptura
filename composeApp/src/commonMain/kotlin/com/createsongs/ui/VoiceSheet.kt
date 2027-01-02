package com.createsongs.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.createsongs.audio.chordedLine
import com.createsongs.audio.detectPitch
import com.createsongs.audio.estimateKey
import com.createsongs.audio.nearestNote
import com.createsongs.theory.Key
import com.createsongs.theory.sheetLines
import kotlinx.coroutines.delay
import kotlin.math.sqrt

/** What the platform reports while it listens; calls arrive on the main thread. */
interface DictationListener {
    /** Loudness from 0 to 1. */
    fun level(value: Float)
    /** Raw microphone samples, where the platform can share them. */
    fun samples(samples: FloatArray, sampleRate: Int)
    /** The words of the phrase so far. */
    fun partial(text: String)
    /** A finished phrase. */
    fun phrase(text: String)
    fun failed(message: String)
    /** An imported file has been fully transcribed (file dictation only). */
    fun completed() {}
    /** The device has no speech model for the chosen language; it is using [language]. */
    fun fallback(language: String) {}
}

private const val BARS = 42

private fun clockText(seconds: Int) = "${(seconds / 60).toString().padStart(2, '0')}:${(seconds % 60).toString().padStart(2, '0')}"

/**
 * Speech to lyrics on the device. [onInsert] receives chord-sheet text: a line
 * per phrase, with suggested chords where pitches were heard.
 */
@Composable
fun BoxScope.VoiceSheet(
    app: AppState,
    key: Key?,
    onDismiss: () -> Unit,
    initialAudio: Pair<String, ByteArray>? = null,
    onInsert: (String) -> Unit,
) {
    var language by remember { mutableStateOf("en-US") }
    var listening by remember { mutableStateOf(true) }
    var seconds by remember { mutableStateOf(0) }
    var partial by remember { mutableStateOf("") }
    var problem by remember { mutableStateOf<String?>(null) }
    var take by remember { mutableStateOf(0) }
    // v1.71.0 (user request): "for recording to lyrics also add option for
    // import recorded songs and music" — the source is either the live
    // microphone (null) or an imported audio file (a recorded take or a
    // music track, picked from Files).
    var importName by remember { mutableStateOf(initialAudio?.first) }
    var importAudio by remember { mutableStateOf(initialAudio?.second) }
    var modelNote by remember { mutableStateOf<String?>(null) }
    val levels = remember { mutableStateListOf<Float>() }
    val lines = remember { mutableStateListOf<String>() }
    // Pitches of the phrase being sung, and of the whole take.
    val phrasePitches = remember { mutableListOf<Int>() }
    val allPitches = remember { mutableListOf<Int>() }

    fun addLine(text: String) {
        if (text.isNotBlank()) {
            lines += chordedLine(text, phrasePitches.toList(), key ?: estimateKey(allPitches))
        }
        phrasePitches.clear()
        partial = ""
    }

    fun clearTake() {
        lines.clear()
        levels.clear()
        phrasePitches.clear()
        allPitches.clear()
        partial = ""
        seconds = 0
    }

    DisposableEffect(listening, language, take) {
        if (listening) {
            problem = null
            val listener = object : DictationListener {
                override fun level(value: Float) {
                    levels += value.coerceIn(0f, 1f)
                    while (levels.size > BARS) levels.removeAt(0)
                }

                override fun samples(samples: FloatArray, sampleRate: Int) {
                    var energy = 0f
                    for (v in samples) energy += v * v
                    level(sqrt(energy / maxOf(1, samples.size)) * 6f)
                    detectPitch(samples, sampleRate)?.let {
                        val pitch = nearestNote(it).midi % 12
                        phrasePitches += pitch
                        allPitches += pitch
                    }
                }

                override fun partial(text: String) {
                    partial = text
                }

                override fun phrase(text: String) = addLine(text)

                override fun failed(message: String) {
                    problem = message
                    listening = false
                }

                override fun completed() {
                    listening = false
                }

                override fun fallback(language: String) {
                    modelNote = "This device has no Nepali speech model, so it is using " +
                        (if (language.startsWith("ne")) "Nepali" else language) + "."
                }
            }
            val audio = importAudio
            if (audio != null) {
                // a resumed/switched-language import re-transcribes the file
                // from the top — restart the clock with it
                seconds = 0
                app.platform.startFileDictation(importName ?: "imported audio", audio, language, listener)
            } else {
                app.platform.startDictation(language, listener)
            }
        }
        onDispose { app.platform.stopDictation() }
    }
    LaunchedEffect(listening, take) {
        while (listening) {
            delay(1000)
            seconds++
        }
    }
    // A pause in speech ends the line.
    LaunchedEffect(partial) {
        if (partial.isNotBlank()) {
            delay(1600)
            app.platform.finishPhrase()
        }
    }

    Sheet(null, onDismiss) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            T("Voice to Lyrics", size = 20.sp, weight = FontWeight.Bold)
            Box(Modifier.padding(start = 10.dp).clip(RoundedCornerShape(8.dp)).background(Palette.accentSoft).padding(horizontal = 8.dp, vertical = 3.dp)) {
                T(clockText(seconds), size = 12.sp, color = Palette.accent)
            }
            Spacer(Modifier.weight(1f))
            Box(Modifier.clip(CircleShape).background(Palette.chip)) { IconButton(Glyph.Close, onClick = onDismiss) }
        }
        Spacer(Modifier.height(10.dp))
        Segmented(listOf("en-US", "ne-NP"), language, { if (it == "en-US") "English" else "नेपाली" }) {
            language = it
            modelNote = null
        }
        if (modelNote != null || language == "ne-NP") {
            T(
                modelNote ?: "Nepali needs a Nepali speech model on this device (offline or online). " +
                    "Without one the phone answers in its own language — check the words before inserting.",
                Modifier.padding(top = 6.dp),
                size = 11.sp,
                color = if (modelNote != null) Palette.red else Palette.muted,
            )
        }
        Spacer(Modifier.height(10.dp))

        // v1.71.0: import a recorded take or a music file and turn it into
        // lyrics — the transcription itself stays fully on device.
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            if (importName != null) {
                Box(
                    Modifier.weight(1f).clip(RoundedCornerShape(9.dp)).background(Palette.chip)
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(7.dp).clip(CircleShape).background(Palette.blue))
                        T(
                            importName ?: "", Modifier.padding(start = 7.dp),
                            size = 12.sp, color = Palette.ink, maxLines = 1,
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
            }
            Btn(
                if (importName == null) "Import recording or music" else "Use microphone",
                filled = importName == null,
            ) {
                if (importName == null) {
                    app.platform.pickAudioFile { name, bytes ->
                        clearTake()
                        importName = name
                        importAudio = bytes
                        take++
                        listening = true
                    }
                } else {
                    clearTake()
                    importName = null
                    importAudio = null
                    take++
                    listening = true
                }
            }
        }
        Spacer(Modifier.height(10.dp))

        val card = RoundedCornerShape(14.dp)
        Column(
            Modifier.fillMaxWidth().clip(card).background(Palette.card).border(1.dp, Palette.line, card).padding(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Canvas(Modifier.fillMaxWidth().height(64.dp)) {
                val step = size.width / BARS
                for (i in 0 until BARS) {
                    val level = levels.getOrNull(levels.size - BARS + i) ?: 0f
                    val half = maxOf(2.dp.toPx(), level * size.height / 2)
                    val x = step * (i + .5f)
                    drawLine(Palette.accent, Offset(x, size.height / 2 - half), Offset(x, size.height / 2 + half), 3.dp.toPx(), StrokeCap.Round)
                }
            }
            Row(Modifier.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(if (listening) Palette.accent else Palette.muted))
                T(
                    problem
                        ?: when {
                            !listening && importName != null -> "Finished"
                            !listening -> "Paused"
                            importName != null -> "Transcribing \"$importName\" on device..."
                            else -> "Listening & formatting verses..."
                        },
                    Modifier.padding(start = 7.dp),
                    size = 12.sp,
                )
            }
            Column(
                Modifier.size(64.dp).clip(CircleShape).background(Palette.accent).clickable { listening = !listening },
                Arrangement.Center,
                Alignment.CenterHorizontally,
            ) {
                Icon(if (listening) Glyph.Pause else Glyph.Play, Color.White, 20.dp)
                T(clockText(seconds), size = 10.sp, color = Color.White)
            }
        }
        Spacer(Modifier.height(12.dp))

        Column(
            Modifier.fillMaxWidth().heightIn(min = 110.dp, max = 190.dp).clip(card).background(Palette.card)
                .border(1.dp, Palette.line, card).verticalScroll(rememberScrollState()).padding(14.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Badge("VERSE 1", strong = true)
                if (listening) Badge(if (importName == null) "● Live" else "● On-device", strong = false)
            }
            Spacer(Modifier.height(6.dp))
            val style = TextStyle(fontSize = 15.sp, color = Palette.ink)
            sheetLines(lines.joinToString("\n")).let { ChordSheet(it, style) {} }
            if (partial.isNotBlank()) T(partial, Modifier.padding(horizontal = 24.dp), color = Palette.muted)
            T("Auto-detecting chord progression...", Modifier.padding(top = 4.dp), size = 12.sp, color = Palette.muted)
        }
        Spacer(Modifier.height(14.dp))
        Btn("Insert into Song", Modifier.fillMaxWidth(), filled = true) {
            addLine(partial)
            if (lines.isNotEmpty()) onInsert(lines.joinToString("\n"))
        }
        Spacer(Modifier.height(8.dp))
        Btn(if (importName == null) "Re-record" else "Transcribe again", Modifier.fillMaxWidth()) {
            clearTake()
            listening = true
            take++
        }
    }
}

@Composable
fun Badge(text: String, strong: Boolean) {
    Box(
        Modifier.clip(RoundedCornerShape(50)).background(if (strong) Palette.badge else Palette.accentSoft)
            .padding(horizontal = 10.dp, vertical = 4.dp),
    ) { T(text, size = 11.sp, weight = FontWeight.Bold, color = if (strong) Palette.badgeText else Palette.ink) }
}
