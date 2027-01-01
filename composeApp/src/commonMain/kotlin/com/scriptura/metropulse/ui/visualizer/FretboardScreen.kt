package com.scriptura.metropulse.ui.visualizer

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.scriptura.metropulse.audio.MetronomeEngine
import com.scriptura.metropulse.core.ScBackHandler
import com.scriptura.metropulse.core.SettingsStore

/* ═══════════════════════════════════════════════════════════════════════
 * Fretboard screen — the Tools tab's entry point for the guitar
 * visualizer, RENAMED from the reference's "Guitar Visualizer".
 *
 * v1.74.0 layout, same to same with the reference screen (user: "remove
 * the fretboard text from top and also gaps and make it look like this
 * same to same ... fix the below options and fretboards are going fully
 * down make it same to same like this reference image"):
 *   • NO title row and no header gaps — the section's canvas starts at
 *     the very top, the TUNING STANDARD pill is the first thing on the
 *     left, exactly like the reference screen;
 *   • the chord-library ‹ back glyph (ScBackButton — the ONE app-wide
 *     back control) sits INSIDE the visualizer's top bar, directly
 *     BEFORE the TUNING STANDARD pill (user: "add back button icon
 *     before of the tuning standard option without breaking the
 *     fretboard");
 *   • the content box ends ABOVE the floating glass pill bar — the same
 *     clearance the reference shell gives every non-tuner screen (system
 *     nav bar + the bar's 58 dp + 4 dp margin + a 6 dp gap) — so the
 *     guided-tour bar, auto-player, quiz card and settings sheet land
 *     above the pill bar instead of sliding under it, while the page
 *     background itself stays edge-to-edge behind the glass bar.
 *
 * The only glue here:
 *   • the reference's AudioIO/Store contracts are realized with the app's
 *     audited bridges (the chords-library ChordAudioEngine for the
 *     guitar strings and chords — the SAME samples, strum gaps, sustain
 *     and compressor the Chords Library screen plays; the tuner's
 *     AudioCapture mic path with permission + Bluetooth handling; and
 *     SettingsStore persistence);
 *   • system back pops the screen;
 *   • [dark] picks the section's black & white chrome palette and
 *     [active] is the Tools keep-alive gate (mic + auto-player stop when
 *     the user parks this tab by switching sections).
 * The reference's own layers (drawer, analyzer, sheets, quiz) each carry
 * a visible Done / Close / Quit affordance, exactly like the standalone
 * app; system back always returns to the Tools tile menu.
 * ═══════════════════════════════════════════════════════════════════════ */

@Composable
internal fun FretboardScreen(
    engine: MetronomeEngine,
    settings: SettingsStore,
    dark: Boolean,
    active: Boolean,
    onClose: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val audio = remember { VizAudioIO(engine, scope) }
    val store = remember { VizStore(settings) }

    // leaving the screen (or the app) must never leave the mic open — and
    // the chords-library audio bridge is freed with it (its render scope and
    // the platform player behind the strums)
    DisposableEffect(audio) { onDispose { audio.stop(); audio.release() } }

    // system back / iOS edge swipe pops the screen — the drawer, analyzer,
    // settings sheet and quiz all have their own visible Done / Close /
    // Quit affordances, exactly like the standalone app
    ScBackHandler(enabled = true) { onClose() }

    val vz = if (dark) VizDark else VizLight
    Box(Modifier.fillMaxSize().background(vz.pageBg)) {
        // content ends above the floating glass pill bar (reference shell's
        // own clearance: navigationBarsPadding + 68 dp); the background
        // box above keeps the section colour edge-to-edge behind the glass
        Box(
            Modifier.fillMaxSize()
                .navigationBarsPadding()
                .padding(bottom = 68.dp),
        ) {
            App(audio, store, dark, active, onBack = onClose)
        }
    }
}
