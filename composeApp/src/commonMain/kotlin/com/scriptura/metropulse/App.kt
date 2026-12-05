package com.scriptura.metropulse

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.scriptura.metropulse.audio.MetronomeEngine
import com.scriptura.metropulse.audio.MicSource
import com.scriptura.metropulse.core.SettingsStore
import com.scriptura.metropulse.core.metroPalette
import com.scriptura.metropulse.tuner.TunerController
import com.scriptura.metropulse.ui.BibleScreen
import com.scriptura.metropulse.ui.ChordsScreen
import com.scriptura.metropulse.ui.MetronomeScreen
import com.scriptura.metropulse.ui.SongsScreen
import com.scriptura.metropulse.ui.TunerScreen
import com.scriptura.metropulse.update.BuildInfo
import com.scriptura.metropulse.update.UpdateCenter
import com.scriptura.metropulse.update.UpdateStatus
import kotlinx.coroutines.launch

/* Scriptura — the full app: Bible reader, worship songbook, chord library,
 * MetroPulse metronome + guitar tuner, native on Android & iOS (KMP/CMP).
 * Same design, same UI/UX as the web app; UI driven by Compose frames so it
 * runs at the display's native refresh rate (up to 144 Hz). */

private enum class AppTab(val label: String) {
    BIBLE("Bible"),
    SONGS("Songs"),
    CHORDS("Chords"),
    METRONOME("Metronome"),
    TUNER("Tuner"),
}

@Composable
fun App() {
    val engine = remember { MetronomeEngine() }
    val mic = remember { MicSource() }
    val tunerController = remember { TunerController(mic) }
    val settings = remember { SettingsStore() }
    var tab by remember { mutableStateOf(AppTab.BIBLE) }
    val scope = rememberCoroutineScope()

    /* In-app OTA updates: attach persistence and (when enabled) silently
     * check GitHub for a newer build once per launch, then offer to install. */
    LaunchedEffect(Unit) {
        UpdateCenter.attach(settings)
        if (UpdateCenter.autoCheck) {
            UpdateCenter.check()
            UpdateCenter.maybeShowPrompt()
        }
    }

    Column(Modifier.fillMaxSize().background(Color(0xFF171923))) {
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when (tab) {
                AppTab.BIBLE -> BibleScreen(settings, remember { metroPalette("cold", "dark") })
                AppTab.SONGS -> SongsScreen(settings, remember { metroPalette("cold", "dark") })
                AppTab.CHORDS -> ChordsScreen(remember { metroPalette("cold", "dark") })
                AppTab.METRONOME -> MetronomeScreen(engine, settings)
                AppTab.TUNER -> TunerScreen(tunerController, engine)
            }
        }
        // bottom tab bar (5 tabs — weight-based so they fit on narrow screens)
        Row(
            Modifier
                .fillMaxWidth()
                .background(Color(0xFF1F2230))
                .navigationBarsPadding()
                .padding(horizontal = 4.dp, vertical = 8.dp),
        ) {
            AppTab.entries.forEach { t ->
                val selected = t == tab
                Column(
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { tab = t }
                        .padding(vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        t.label,
                        maxLines = 1,
                        style = TextStyle(
                            fontSize = 10.5.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            letterSpacing = 0.6.sp,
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

    // OTA update prompt (styled to match the app's sheets, no Material theming)
    if (UpdateCenter.showPrompt) {
        val pal = remember { metroPalette("cold", "dark") }
        Dialog(onDismissRequest = { UpdateCenter.dismissPrompt() }) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(pal.sheet)
                    .padding(22.dp),
            ) {
                Text(
                    "UPDATE AVAILABLE",
                    style = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 3.sp, color = pal.acc),
                )
                Text(
                    "MetroPulse ${UpdateCenter.release?.buildId ?: ""} is ready to install (current: ${BuildInfo.BUILD_ID}).",
                    style = TextStyle(fontSize = 13.sp, color = pal.ink),
                    modifier = Modifier.padding(top = 10.dp),
                )
                Row(
                    Modifier.fillMaxWidth().padding(top = 18.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        Modifier
                            .weight(1f)
                            .height(44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .border(1.dp, pal.faint, RoundedCornerShape(12.dp))
                            .clickable { UpdateCenter.dismissPrompt() },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("LATER", style = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 2.sp, color = pal.dim))
                    }
                    Box(
                        Modifier
                            .weight(1f)
                            .height(44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(pal.acc)
                            .clickable {
                                UpdateCenter.dismissPrompt()
                                scope.launch { UpdateCenter.install() }
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("INSTALL", style = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 2.sp, color = pal.bg))
                    }
                }
            }
        }
    }
}
