package com.scriptura.metropulse.ui.visualizer

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.scriptura.metropulse.audio.MetronomeEngine
import com.scriptura.metropulse.core.ScBackHandler
import com.scriptura.metropulse.core.ScDisplay
import com.scriptura.metropulse.core.SettingsStore
import com.scriptura.metropulse.ui.ScBackButton

/* ═══════════════════════════════════════════════════════════════════════
 * Fretboard screen — the Tools tab's entry point for the guitar
 * visualizer, RENAMED from the reference's "Guitar Visualizer"
 * (user: "only add and integrate guitar visualizer in our tools app and
 * rename it to fretboard").
 *
 * The only glue here:
 *   • the reference's AudioIO/Store contracts are realized with the app's
 *     audited bridges (MetronomeEngine one-shot playback via
 *     playChordStrum, the tuner's AudioCapture mic path with permission +
 *     Bluetooth handling, and SettingsStore persistence);
 *   • system back pops the screen, and the top bar carries the ONE
 *     app-wide back control — the chord-library ‹ glyph (ScBackButton,
 *     user: "add same back button icon from our chords library");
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

    // leaving the screen (or the app) must never leave the mic open
    DisposableEffect(audio) { onDispose { audio.stop() } }

    // system back / iOS edge swipe pops the screen — the drawer, analyzer,
    // settings sheet and quiz all have their own visible Done / Close /
    // Quit affordances, exactly like the standalone app
    ScBackHandler(enabled = true) { onClose() }

    val vz = if (dark) VizDark else VizLight
    Column(Modifier.fillMaxSize().background(vz.pageBg)) {
        // top bar — the chord-library ‹ back glyph + the section title,
        // styled like every other tool screen's header
        Row(
            Modifier.fillMaxWidth().padding(start = 2.dp, top = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ScBackButton(onClick = onClose, color = vz.ink)
            Text(
                "Fretboard",
                fontFamily = ScDisplay,
                fontSize = 18.sp,
                fontWeight = FontWeight.SemiBold,
                color = vz.ink,
            )
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            App(audio, store, dark, active)
        }
    }
}
