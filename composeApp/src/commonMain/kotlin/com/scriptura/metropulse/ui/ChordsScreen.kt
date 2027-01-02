package com.scriptura.metropulse.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.chordlib.ui.ChordColors
import com.chordlib.ui.ChordLibraryApp
import com.chordlib.ui.LightChordColors
import com.scriptura.metropulse.ui.scColors

/* The chords section IS the uploaded chord-library-kmp app (package
 * com.chordlib), hosted verbatim — same designs, layouts, UI/UX, chord
 * diagrams, sounds and audios (PCM strum samples for guitar / bass /
 * ukulele, additive-synth piano), and the same chord-change animations.
 *
 * Animation discipline (the bug that had to stay fixed): every animated
 * value in com.chordlib.ui targets a FretModel/voicing that only changes
 * from REAL user input — instrument tab taps, root/type strip taps and
 * drags, voicing dots, ‹ › arrows, and the stage's horizontal swipe. There
 * is no timer, no auto-advance and no self-driven animation anywhere: on
 * entry the diagram renders already settled, and dots glide only when the
 * user changes chord or voicing. A new instrument renders fresh with no
 * cross-instrument animation.
 *
 * Audio comes from the zip's own engine (com.chordlib.audio) through the
 * app's bundled-asset pipeline; the MetronomeEngine parameter remains part
 * of the section's signature for the tuner tab but no longer drives chord
 * audio. The old native chord implementation (metropulse.chords +
 * ChordAudio/ChordVoicePlayer + ChordsScreen) was removed completely. */
@Composable
fun ChordsScreen(
    engine: com.scriptura.metropulse.audio.MetronomeEngine,
    full: Boolean = false,
    onToggleFull: () -> Unit = {},
    dark: Boolean = true,
    // v1.68.0 (user request): the library header carries a visible Back
    // option (before the Right/Left-hand chip); the host decides where it
    // walks — Tools tab: tile menu, Tuner tab: out of full-screen
    onBack: () -> Unit = {},
) {
    // dark flows from the App root (the Themes section's state, persisted in
    // `sc_theme`) — the library no longer carries its own Light/Dark toggle.
    // v1.79.0 (user: "use same dark and white themes for chords … and create
    // songs section"): the library's canvas, cards, lines and text now take
    // the app theme's colours, so the section reads as part of the app; its
    // own accent, strings and fret colours stay untouched.
    val app = scColors()
    val base = if (dark) ChordColors() else LightChordColors
    val hostColors = base.copy(
        background = app.background,
        card = app.card,
        line = app.border,
        foreground = app.foreground,
        dim = app.mutedFg,
        pill = app.secondary,
    )
    ChordLibraryApp(
        dark = dark,
        colors = hostColors,
        onBack = onBack,
        modifier = Modifier.fillMaxSize()
            // v1.69.0: full-screen mode owns its own bottom clearance — nav
            // inset + 68dp, the same tail every screen uses (the library no
            // longer pads insets itself, so the old bare 100dp would have
            // let the play row slide UNDER the pill bar on tall insets)
            .then(if (full) Modifier.navigationBarsPadding().padding(bottom = 68.dp) else Modifier),
    )
}
