package com.createsongs.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.createsongs.data.Repository

sealed class Screen {
    data object Library : Screen()
    data class View(val id: String) : Screen()
    /** [isNew] songs autosave straight to the song; saved songs autosave to a draft until Save. */
    data class Editor(val id: String, val isNew: Boolean) : Screen()
    /** Stage view of [ids], starting at [index]. */
    data class Perform(val ids: List<String>, val index: Int) : Screen()
}

class AppState(
    val platform: Platform,
    /** Leaves this feature for the screen that opened it; null when there is none. */
    val onExit: (() -> Unit)? = null,
) {
    val repo = Repository(platform.files)
    var screen by mutableStateOf<Screen>(Screen.Library)

    /** Id of a song just read from a picture, so the view can ask the user to check it. */
    var checkSong by mutableStateOf<String?>(null)

    /** Set by the visible screen. Returns true if it consumed the back press. */
    var backHandler: (() -> Boolean)? = null

    /** Set by the editor, to save when the app goes to the background. */
    var pauseHandler: (() -> Unit)? = null

    fun back(): Boolean = backHandler?.invoke() ?: false

    fun pause() {
        pauseHandler?.invoke()
        platform.audio.stop()
    }
}

/** Keeps [AppState.backHandler] pointed at the current screen's logic. */
@Composable
fun OnBack(app: AppState, handler: () -> Boolean) {
    val current by rememberUpdatedState(handler)
    DisposableEffect(app) {
        val mine: () -> Boolean = { current() }
        app.backHandler = mine
        onDispose { if (app.backHandler === mine) app.backHandler = null }
    }
}

@Composable
fun App(app: AppState, dark: Boolean = isSystemInDarkTheme()) {
    // The host app's dark/white theme (v1.79.0). The system setting is only the
    // default for the standalone app.
    Palette.isDark = dark
    // systemBarsPadding, NOT safeDrawingPadding: safeDrawing includes the
    // keyboard inset, and on iOS the keyboard inset can keep reporting the
    // keyboard's height after the keyboard is gone — the whole CreateSongs
    // root then stays crushed to the top two thirds ("paste tab is stuck"),
    // with the sheet floating mid-screen over a dead background band. The
    // keyboard clears per surface: every bottom Sheet carries imePadding,
    // so text stays visible while typing and a stuck inset can only lift
    // the open sheet, never crush the screens.
    Box(Modifier.fillMaxSize().background(Palette.bg).systemBarsPadding()) {
        when (val screen = app.screen) {
            Screen.Library -> LibraryScreen(app)
            is Screen.View -> key(screen.id) { SongScreen(app, screen.id) }
            is Screen.Editor -> key(screen.id) { EditorScreen(app, screen.id, screen.isNew) }
            is Screen.Perform -> PerformScreen(app, screen.ids, screen.index)
        }
        app.repo.error?.let {
            T(it, Modifier.fillMaxWidth().background(Palette.red).padding(10.dp), color = Color.White)
        }
    }
}
