package com.scriptura.metropulse.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.scriptura.metropulse.audio.MetronomeEngine
import com.scriptura.metropulse.core.SettingsStore
import com.scriptura.metropulse.core.ScBody
import com.scriptura.metropulse.core.scripturaTheme
import com.scriptura.metropulse.tuner.TunerController

/* Guitar tab — the web app's YH: one guitar tool at a time, default Tuner,
 * with Chord library and MetroPulse metronome as the other views. The tuner
 * and metronome tools themselves are untouched ports (hard constraint:
 * guitar-head artwork and side string names must stay exactly as they are). */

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
        // tool switcher — compact segmented control above the tool area
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            GuitarToolChip("Tuner", view == "tuner", Modifier.weight(1f)) { view = "tuner" }
            GuitarToolChip("Chords", view == "chords", Modifier.weight(1f)) { view = "chords" }
            GuitarToolChip("Metronome", view == "metronome", Modifier.weight(1f)) { view = "metronome" }
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when (view) {
                "chords" -> ChordsScreen()
                "metronome" -> MetronomeScreen(engine, settings)
                else -> TunerScreen(tunerController, engine)
            }
        }
    }
}

@Composable
private fun GuitarToolChip(label: String, active: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (active) scColors().primary else scColors().muted.copy(alpha = 0.4f))
            .clickable { onClick() }
            .padding(vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            fontFamily = ScBody,
            fontSize = 12.5.sp,
            fontWeight = if (active) androidx.compose.ui.text.font.FontWeight.SemiBold else androidx.compose.ui.text.font.FontWeight.Medium,
            color = if (active) scColors().primaryFg else scColors().mutedFg,
        )
    }
}
