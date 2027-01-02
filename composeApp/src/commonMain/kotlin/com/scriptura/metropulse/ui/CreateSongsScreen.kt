package com.scriptura.metropulse.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.createsongs.ui.AppState
import com.createsongs.ui.rememberCreateSongsPlatform
import com.scriptura.metropulse.core.ScBackHandler

/* CREATE SONGS — the Tools section's fourth tool, hosting the CreateSongs
 * songbook app (com.createsongs) byte-for-byte as it shipped: its own
 * library screen (New / Import options on top, every created + saved song
 * listed below), offline editor, tabs, imports (text / ChordPro / PDF with
 * positioned glyphs / pictures via on-device OCR), exports (PDF print,
 * share, save-to-file) and the tab player — everything is stored in the
 * app's private documents and runs fully offline.
 *
 * Hosting mirrors MusicTheoryScreen: the tool fills the whole tab (its own
 * white canvas paints under the floating glass pill bar), the back gesture
 * walks screen layers inside the tool first (sheet → editor → library),
 * then returns to the tile menu, and backgrounding the app autosaves the
 * open editor draft + stops the tool's audio (the standalone app's
 * onPause behaviour, applied through the lifecycle observer). */

@Composable
fun CreateSongsScreen(onBack: () -> Unit, dark: Boolean = true) {
    val platform = rememberCreateSongsPlatform()
    val app = remember(platform) { AppState(platform) }

    // leaving the tool: stop its audio; the library file is already
    // committed on every edit, drafts are flushed by pause()
    DisposableEffect(app) { onDispose { app.pause() } }
    val lifecycle = LocalLifecycleOwner.current
    DisposableEffect(app, lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE) app.pause()
        }
        lifecycle.lifecycle.addObserver(observer)
        onDispose { lifecycle.lifecycle.removeObserver(observer) }
    }

    // tool-internal back layers first (sheet / editor / song view), then
    // out of the tool — same walk the standalone app's system back did
    ScBackHandler(enabled = true) { if (!app.back()) onBack() }

    // its own safeDrawingPadding finishes the remaining insets (the root
    // already consumed the status bar); the nav + 68dp clearance keeps the
    // content above the floating glass pill bar, like the chords tool
    Box(
        Modifier
            .fillMaxSize()
            .navigationBarsPadding()
            .padding(bottom = 68.dp),
    ) {
        // v1.79.0 (user: "use same dark and white themes … and create songs
        // section"): CreateSongs follows the app's theme, not the phone's.
        com.createsongs.ui.App(app, dark = dark)
    }
}
