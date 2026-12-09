package com.scriptura.metropulse.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.scriptura.metropulse.audio.MetronomeEngine
import com.scriptura.metropulse.core.SettingsStore
import com.scriptura.metropulse.core.scripturaTheme
import com.scriptura.metropulse.tuner.TunerController

/* Guitar tab — the web app's YH: one guitar tool at a time, default Tuner,
 * with Chord library and MetroPulse metronome as the other views. The tuner
 * and metronome tools themselves are untouched ports (hard constraint:
 * guitar-head artwork and side string names must stay exactly as they are).
 * The tool switcher is now a Liquid Glass segmented control; the Tuner runs
 * edge-to-edge so its guitar headstock reaches the floating glass tab bar
 * with no gap (chords/metronome clear the bar instead). */

@Composable
fun GuitarScreen(
    initialView: String,
    tunerController: TunerController,
    engine: MetronomeEngine,
    settings: SettingsStore,
) {
    scripturaTheme(true)
    var view by remember(initialView) { mutableStateOf(initialView) } // tuner | chords | metronome

    Column(Modifier.fillMaxSize().background(scColors().background)) {
        // tool switcher — Liquid Glass segmented control with lifted lens
        GlassSegmented(
            options = listOf("Tuner", "Chords", "Metronome"),
            selected = when (view) {
                "chords" -> 1
                "metronome" -> 2
                else -> 0
            },
            onSelect = { idx -> view = when (idx) { 1 -> "chords"; 2 -> "metronome"; else -> "tuner" } },
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            height = 38.dp,
            fontSize = 12.5.sp,
        )
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when (view) {
                // chords content must stay clear of the floating glass tab bar
                // (its surface is transparent — the tab background shows below)
                "chords" -> Box(Modifier.fillMaxSize().navigationBarsPadding().padding(bottom = 78.dp)) { ChordsScreen() }
                "metronome" -> MetronomeScreen(engine, settings)
                else -> TunerScreen(tunerController, engine)
            }
        }
    }
}
