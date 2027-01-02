package com.scriptura.metropulse.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.scriptura.metropulse.audio.AudioBible
import com.scriptura.metropulse.audio.MetronomeEngine
import com.scriptura.metropulse.core.ScBackHandler
import com.scriptura.metropulse.core.ScBody
import com.scriptura.metropulse.core.ScDisplay
import com.scriptura.metropulse.core.SettingsStore
import com.scriptura.metropulse.core.ne
import com.scriptura.metropulse.ui.visualizer.FretboardScreen

/* Tools tab — the NEW section that sits right AFTER the Tuner one in the
 * floating pill bar (user: "add tools sections after Tuner section"). The
 * Chords Library and the MetroPulse metronome moved here from Home's Quick
 * Access (user: "move the chords, metronome from quick access to tools
 * section"), rendered as the SAME 2-col tile grid the Home screen used so
 * nothing looks foreign. Picking a tile opens that tool in place (the
 * tuner-free tools own this tab); the back gesture walks tool → tile menu.
 *
 * v1.73.0: the reference guitar visualizer joined the Tools tab as the
 * "Fretboard" section (user: "implement guitar visualizer ... rename it to
 * fretboard") — hosted like the other full-tab tools, with the keep-alive
 * [active] gate passed through so its mic and auto-player stop the moment
 * the user leaves the tab.
 *
 * Hosting mirrors GuitarScreen's chords/metronome hosting exactly (same
 * `full` full-screen mode, same ScBackHandler order: full-screen first,
 * then tool → menu), so all tools behave byte-for-byte like before. */

@Composable
fun ToolsScreen(engine: MetronomeEngine, settings: SettingsStore, dark: Boolean, active: Boolean) {
    // NO scripturaTheme() call here — like the Tuner tab, the Tools tab
    // follows the App Theme selected in Settings through the root's
    // CompositionLocalProvider (palette included); scColors() reads it
    var view by remember { mutableStateOf("menu") } // menu | chords | metronome | fretboard | theory | createsongs
    // full-screen mode (like the tuner's full-page heads): content owns the
    // whole tab and scrolls under the floating glass bar
    var full by remember { mutableStateOf(false) }

    // opening a tool pauses the audio bible — the same rule the old Home
    // quick-access path applied whenever Chords/Metronome opened (the
    // metronome click / chord strums must not fight the chapter audio)
    LaunchedEffect(view) { if (view != "menu") AudioBible.pause() }

    /* v1.70.0 keep-alive gate: the Tools tab's composition is parked when the
     * user switches to another section (instant re-entry), so the metronome's
     * old onDispose stop no longer fires on tab leave — this replicates it:
     * the moment the tab goes inactive the click and any reference tone stop,
     * exactly like the dispose did. */
    LaunchedEffect(active) { if (!active) engine.stop() }

    /* BACK GESTURE — same walk as GuitarScreen's: full-screen mode first,
     * then the open tool back to the tile menu. The App root's handler then
     * takes the Tools tab back to Home. BOTH handlers are gated on [active]:
     * the tab is parked (still composed, never placed) while the user is on
     * another section, and a parked screen's handler must never consume the
     * visible screen's back gesture — that was the fretboard's "back lands
     * on Home / back does nothing" bug. */
    ScBackHandler(enabled = active && full) { full = false }
    ScBackHandler(enabled = active && !full && view != "menu") { view = "menu" }

    Box(Modifier.fillMaxSize().background(scColors().background)) {
        when (view) {
            // chords — the library's own page color paints this tab (drawn
            // BEFORE the nav padding, so the background continues below the
            // floating glass pill bar with no white band — user request);
            // its content still clears the bar: nav inset always, plus 68dp
            // in the normal layout, the library's internal 100dp tail in
            // full-screen
            "chords" -> Box(
                Modifier.fillMaxSize()
                    // the app theme's own canvas, so the strip below the floating
                    // pill bar and the library above it are one surface in both
                    // the dark and the white theme (user: "use same dark and white
                    // themes for chords … and create songs section")
                    .background(scColors().background)
                    .navigationBarsPadding()
                    .then(if (full) Modifier else Modifier.padding(bottom = 68.dp)),
            ) { ChordsScreen(engine = engine, full = full, onToggleFull = { full = !full }, dark = dark, onBack = { view = "menu" }) }
            // metronome — fills the whole tab edge-to-edge: its palette
            // background extends below the floating pill bar and its volume /
            // play / click row already carries the nav + 68dp clearance, so
            // the controls sit just ABOVE the glass bar (metronome-style)
            "metronome" -> MetronomeScreen(engine, settings, full = full, onToggleFull = { full = !full }, onBack = { view = "menu" })
            // music theory — the Harmonic Spatial Studio dashboard: fills the
            // whole tab edge-to-edge (its own palette paints under the floating
            // pill bar), scrolls above the bar, back arrow returns to the menu
            "theory" -> MusicTheoryScreen(onBack = { view = "menu" }, dark = dark)
            // create songs — the CreateSongs songbook app hosted 1:1 (library
            // with New / Import + every saved song below, offline editor, tabs,
            // imports, exports); its own back walk runs first, then the menu
            "createsongs" -> CreateSongsScreen(onBack = { view = "menu" }, dark = dark)
            // fretboard — the reference guitar visualizer (v1.73.0, user:
            // "implement guitar visualizer to our app same to same everything
            // ... rename it to fretboard"): fills the whole tab edge-to-edge
            // (its own black & white palette paints under the floating pill
            // bar), chord-library ‹ back glyph returns to the menu. [active]
            // parks the mic + auto-player when the tab is parked.
            "fretboard" -> FretboardScreen(
                engine, settings, dark = dark, active = active,
                onClose = { view = "menu" },
            )
            else -> ToolsMenu(onOpen = { view = it })
        }
    }
}

/* the tile menu — same section header + 2-col tile grid Home's Quick Access
 * used for these exact tools, so the move reads as a relocation, not a
 * redesign */
private data class ToolsTile(
    val id: String,
    val label: String,
    val color: Color,
    val icon: @Composable (Modifier, Color) -> Unit,
)

@Composable
private fun ToolsMenu(onOpen: (String) -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 20.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ScToolsIcon(Modifier.size(16.dp), scColors().foreground) // v1.67.0: black/white logos
            Spacer(Modifier.width(8.dp))
            Text(ne("Tools", "उपकरणहरू"), fontFamily = ScDisplay, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = scColors().foreground)
        }
        Spacer(Modifier.height(12.dp))
        val tiles = listOf(
            ToolsTile("chords", ne("Chords Library", "कोर्ड सङ्ग्रह"), Color(0xFFA855F7)) { m, c -> ScGuitarIcon(m, c) },
            ToolsTile("metronome", ne("Metronome", "मेट्रोनोम"), Color(0xFF6366F1)) { m, c -> ScClockIcon(m, c) },
            ToolsTile("theory", ne("Music Theory", "सङ्गीत सिद्धान्त"), Color(0xFFEAB308)) { m, c -> ScMusicNoteIcon(m, c) },
            ToolsTile("createsongs", ne("Create Songs", "गीत बनाउनुहोस्"), Color(0xFF10B981)) { m, c -> ScLyricsIcon(m, c) },
            // v1.73.0 — the guitar visualizer, renamed (user request)
            ToolsTile("fretboard", ne("Fretboard", "फ्रेटबोर्ड"), Color(0xFF27C8E8)) { m, c -> ScFretboardIcon(m, c) },
        )
        tiles.chunked(2).forEach { rowTiles ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                rowTiles.forEach { t ->
                    Row(
                        Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(16.dp))
                            .background(scColors().card)
                            .clickable { onOpen(t.id) }
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(t.color.copy(alpha = 0.1f)),
                            contentAlignment = Alignment.Center,
                        // v1.67.0: logos are black (light) / white (dark), not colored
                        ) { t.icon(Modifier.size(20.dp), scColors().foreground) }
                        Spacer(Modifier.width(12.dp))
                        Text(t.label, fontFamily = ScBody, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = scColors().foreground, maxLines = 1)
                    }
                }
                if (rowTiles.size == 1) Spacer(Modifier.weight(1f))
            }
            Spacer(Modifier.height(12.dp))
        }
        // edge-to-edge tail: the menu scrolls under the floating glass pill
        // bar now, so its last row carries its own nav + 70dp clearance
        Spacer(Modifier.navigationBarsPadding().height(70.dp))
    }
}
