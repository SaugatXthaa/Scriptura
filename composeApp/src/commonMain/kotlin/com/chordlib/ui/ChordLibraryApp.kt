package com.chordlib.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chordlib.audio.ChordAudioEngine
import com.chordlib.data.ChordLibrary
import com.chordlib.model.Instrument

/** Entry point for every platform. */
@Composable
fun ChordLibraryApp(modifier: Modifier = Modifier) {
    val systemDark = isSystemInDarkTheme()
    var dark by remember { mutableStateOf(systemDark) }
    val colors = if (dark) ChordColors() else LightChordColors
    var sideways by remember { mutableStateOf(true) }
    CompositionLocalProvider(LocalChordColors provides colors, LocalSideways provides sideways) {
        ChordLibraryContent(modifier, dark, { dark = !dark }) { sideways = !sideways }
    }
}

@Composable
private fun ChordLibraryContent(modifier: Modifier, dark: Boolean, onToggleTheme: () -> Unit, onToggleLayout: () -> Unit) {
    val colors = LocalChordColors.current
    val library by produceState<ChordLibrary?>(null) { value = ChordLibrary.load() }
    val engine = remember { ChordAudioEngine() }
    DisposableEffect(engine) { onDispose { engine.release() } }

    var chordsView by remember { mutableStateOf(true) }
    var instrument by remember { mutableStateOf(Instrument.GUITAR) }
    var flat by remember { mutableStateOf(false) }
    var leftHanded by remember { mutableStateOf(false) }
    var showNumbers by remember { mutableStateOf(false) }

    Box(
        modifier.fillMaxSize().background(colors.background).windowInsetsPadding(WindowInsets.safeDrawing),
        contentAlignment = Alignment.TopCenter,
    ) {
        val loaded = library ?: return@Box
        Column(Modifier.widthIn(max = 480.dp).fillMaxWidth().fillMaxHeight()) {
            Box(Modifier.fillMaxWidth().weight(1f)) {
                if (chordsView) {
                    ChordPickerScreen(
                        loaded, engine, instrument, { instrument = it },
                        flat, { flat = !flat }, leftHanded, { leftHanded = !leftHanded },
                        showNumbers, { showNumbers = !showNumbers },
                    )
                } else {
                    ProgressionScreen(loaded, engine, instrument, { instrument = it }, flat, leftHanded, showNumbers)
                }
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(colors.line))
            Row(Modifier.fillMaxWidth().height(52.dp)) {
                Box(
                    Modifier.weight(1f).fillMaxHeight().clickable(onClick = onToggleTheme),
                    contentAlignment = Alignment.Center,
                ) { Label(if (dark) "☀ Light" else "☾ Dark", 16.sp, colors.dim) }
                if (instrument != Instrument.PIANO) {
                    Box(
                        Modifier.weight(1f).fillMaxHeight().clickable(onClick = onToggleLayout),
                        contentAlignment = Alignment.Center,
                    ) { Label(if (LocalSideways.current) "↕ Upright" else "↔ Sideways", 16.sp, colors.dim) }
                }
                listOf("Chords" to true, "Progressions" to false).forEach { (title, isChords) ->
                    val on = chordsView == isChords
                    Box(
                        Modifier.weight(1f).fillMaxHeight().clickable { chordsView = isChords },
                        contentAlignment = Alignment.Center,
                    ) {
                        Label(
                            title, 16.sp, if (on) colors.accent else colors.dim,
                            weight = if (on) FontWeight.SemiBold else FontWeight.Normal,
                        )
                    }
                }
            }
        }
    }
}
