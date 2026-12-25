package com.chordlib.ui

import androidx.compose.foundation.background
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.unit.dp
import com.chordlib.audio.ChordAudioEngine
import com.chordlib.data.ChordLibrary
import com.chordlib.model.Instrument
import com.scriptura.metropulse.core.ScBackHandler

/* Entry point for every platform.
 *
 * Theme (user request): the chord library NO LONGER carries its own
 * Light/Dark toggle — it follows the App Theme selected in the Themes
 * section: [dark] comes from the app root (the same state the Settings
 * "Light/Dark" chips write, persisted in `sc_theme`), so light mode styles
 * the whole library AND the diagrams, and dark mode does the same.
 *
 * The bottom footer (Light · Sideways · Chords · Progressions) is REMOVED:
 * Progressions now lives in the top tab row after Piano (LibraryTabs) and
 * the diagram orientation (Sideways/Vertical) moved beside the ♯/♭ button
 * in the chords header. A ScBackHandler walks Progressions back to the
 * chords view via the system back gesture / iOS edge swipe, matching the
 * in-app back icon. */
@Composable
fun ChordLibraryApp(modifier: Modifier = Modifier, dark: Boolean) {
    val colors = (if (dark) ChordColors() else LightChordColors).withOtaAccent()
    var sideways by remember { mutableStateOf(true) }
    CompositionLocalProvider(LocalChordColors provides colors, LocalSideways provides sideways) {
        ChordLibraryContent(modifier, sideways) { sideways = !sideways }
    }
}

@Composable
private fun ChordLibraryContent(modifier: Modifier, sideways: Boolean, onToggleLayout: () -> Unit) {
    // Keyed on the OTA override payload: when an OTA bundle swaps the chord
    // library, this producer restarts and the open screen re-resolves the
    // library LIVE — no restart, no tab re-entry.
    val library by produceState<ChordLibrary?>(null, com.chordlib.data.ChordLibCache.otaOverrideJson) {
        value = com.chordlib.data.ChordLibCache.getActive()
    }
    val engine = remember { ChordAudioEngine() }
    DisposableEffect(engine) { onDispose { engine.release() } }

    var chordsView by remember { mutableStateOf(true) }
    var instrument by remember { mutableStateOf(Instrument.GUITAR) }
    var flat by remember { mutableStateOf(false) }
    var leftHanded by remember { mutableStateOf(false) }
    var showNumbers by remember { mutableStateOf(false) }

    // side back gesture / system back: Progressions → chords section, the
    // same walk the in-app back icon performs (registered DEEPER than the
    // host screen's handler, so it pops first)
    ScBackHandler(enabled = !chordsView) { chordsView = true }

    Box(
        modifier.fillMaxSize().background(LocalChordColors.current.background)
            .windowInsetsPadding(WindowInsets.safeDrawing),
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
                        sideways, onToggleLayout,
                        onOpenProgressions = { chordsView = false },
                    )
                } else {
                    ProgressionScreen(
                        loaded, engine, instrument, { instrument = it },
                        flat, leftHanded, showNumbers,
                        onBackToChords = { chordsView = true },
                    )
                }
            }
        }
    }
}
