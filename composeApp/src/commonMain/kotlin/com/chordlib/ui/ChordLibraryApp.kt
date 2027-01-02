package com.chordlib.ui

import androidx.compose.foundation.background
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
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
import com.scriptura.metropulse.core.SettingsStore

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
 * in-app back icon.
 *
 * Orientation persistence (user request): the Sideways/Vertical choice is
 * WRITTEN to persistent storage the moment it is toggled and READ back at
 * every composition — a sideways diagram stays sideways across app restarts
 * until the user switches it to vertical, and a vertical one stays vertical.
 * VERTICAL is the default layout for a fresh install (settings key
 * `sc_chord_layout`, shared SharedPreferences/NSUserDefaults store). */
private const val KEY_CHORD_LAYOUT = "sc_chord_layout"
private const val LAYOUT_SIDEWAYS = "sideways"

@Composable
fun ChordLibraryApp(
    modifier: Modifier = Modifier,
    dark: Boolean,
    onBack: () -> Unit = {},
    /** v1.79.0: the host's own dark/white theme, so the section matches the app. */
    colors: ChordColors? = null,
) {
    val palette = colors ?: if (dark) ChordColors() else LightChordColors
    val theme = palette.withOtaAccent()
    val settings = remember { SettingsStore() }
    // Read once per composition-tree creation; every toggle writes straight
    // through so the NEXT launch (or the next library re-entry) restores the
    // exact layout the user left behind. Absent key → Vertical (default).
    var sideways by remember {
        mutableStateOf(settings.getString(KEY_CHORD_LAYOUT) == LAYOUT_SIDEWAYS)
    }
    CompositionLocalProvider(LocalChordColors provides theme, LocalSideways provides sideways) {
        ChordLibraryContent(modifier, sideways, onBack) {
            sideways = !sideways
            settings.putString(KEY_CHORD_LAYOUT, if (sideways) LAYOUT_SIDEWAYS else "vertical")
        }
    }
}

@Composable
private fun ChordLibraryContent(modifier: Modifier, sideways: Boolean, onBack: () -> Unit, onToggleLayout: () -> Unit) {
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
        // v1.69.0 (user: "move the sounds icon and dots and hand icon little
        // bit down and little above of floating pill bars"): the safeDrawing
        // padding DOUBLE-INSETED the library — the App root already pads the
        // status bar and the host screen already pads the navigation bar, so
        // this second inset pushed the bottom play row (speaker · voicing
        // dots · hand) ~2 nav-insets too HIGH, far above the floating pill
        // bar. Insets now come only from the App root (top) and the host
        // (bottom), so the row lands just above the bar like the metronome's.
        modifier.fillMaxSize().background(LocalChordColors.current.background),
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
                        onBack = onBack,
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
