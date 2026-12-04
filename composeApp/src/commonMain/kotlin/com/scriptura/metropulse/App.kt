package com.scriptura.metropulse

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.scriptura.metropulse.audio.MetronomeEngine
import com.scriptura.metropulse.audio.MicSource
import com.scriptura.metropulse.core.SettingsStore
import com.scriptura.metropulse.tuner.TunerController
import com.scriptura.metropulse.ui.MetronomeScreen
import com.scriptura.metropulse.ui.TunerScreen

/* Scriptura — MetroPulse + Tuner, native on Android & iOS (KMP/CMP).
 * Same design, same UI/UX as the web app; UI driven by Compose frames so it
 * runs at the display's native refresh rate (up to 144 Hz). */

private enum class AppTab(val label: String) {
    METRONOME("Metronome"),
    TUNER("Tuner"),
}

@Composable
fun App() {
    val engine = remember { MetronomeEngine() }
    val mic = remember { MicSource() }
    val tunerController = remember { TunerController(mic) }
    val settings = remember { SettingsStore() }
    var tab by remember { mutableStateOf(AppTab.METRONOME) }

    Column(Modifier.fillMaxSize().background(Color(0xFF171923))) {
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when (tab) {
                AppTab.METRONOME -> MetronomeScreen(engine, settings)
                AppTab.TUNER -> TunerScreen(tunerController, engine)
            }
        }
        // bottom tab bar
        Row(
            Modifier
                .fillMaxWidth()
                .background(Color(0xFF1F2230))
                .navigationBarsPadding()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            AppTab.entries.forEach { t ->
                val selected = t == tab
                Column(
                    Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { tab = t }
                        .padding(horizontal = 18.dp, vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        t.label,
                        style = TextStyle(
                            fontSize = 11.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            letterSpacing = 1.5.sp,
                            color = if (selected) Color(0xFF8FE7F7) else Color(0xFF8A90A5),
                        ),
                    )
                    Box(
                        Modifier
                            .padding(top = 4.dp)
                            .size(width = 26.dp, height = 3.dp)
                            .background(
                                if (selected) Color(0xFF8FE7F7) else Color.Transparent,
                                RoundedCornerShape(2.dp),
                            )
                    )
                }
            }
        }
    }
}
