package com.scriptura.metropulse.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.scriptura.metropulse.core.MetroPalette
import com.scriptura.metropulse.update.BuildInfo
import com.scriptura.metropulse.update.UpdateCenter
import com.scriptura.metropulse.update.UpdateStatus
import kotlinx.coroutines.launch

/* APP UPDATES — the in-app OTA updater, living in the metronome settings
 * (gear sheet → APP UPDATES). Same sheet language as the other settings
 * sheets: fixed height, SheetTitle, scrollable rows, CONFIRM button. */

@Composable
fun UpdatesSheet(palette: MetroPalette, onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    val status = UpdateCenter.status
    Column(
        Modifier
            .fillMaxWidth()
            .height(430.dp)
            .background(palette.sheet)
            .navigationBarsPadding(),
    ) {
        SheetTitle("APP UPDATES", palette)
        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp),
        ) {
            UpdateRow("CURRENT VERSION", "${BuildInfo.VERSION_NAME} · ${BuildInfo.BUILD_ID}", palette)
            UpdateRow("STATUS", UpdateCenter.statusLine(), palette)
            Row(
                Modifier.fillMaxWidth().padding(vertical = 4.dp, horizontal = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "AUTOMATIC UPDATE CHECKS",
                    modifier = Modifier.weight(1f),
                    style = TextStyle(fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 2.5.sp, color = palette.dim),
                )
                ToggleSwitch(UpdateCenter.autoCheck, palette.acc, palette.faint) {
                    UpdateCenter.setAutoCheck(!UpdateCenter.autoCheck)
                }
            }
            Text(
                "Android downloads and installs the update directly. iOS opens the GitHub release page — download the IPA and sideload it (AltStore, Sideloadly or Xcode).",
                style = TextStyle(fontSize = 10.sp, letterSpacing = 0.5.sp, color = palette.faint),
                modifier = Modifier.padding(top = 10.dp, bottom = 4.dp),
            )
        }
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (status is UpdateStatus.Available || status is UpdateStatus.Downloading) {
                SheetActionButton(
                    text = if (status is UpdateStatus.Downloading) "DOWNLOADING…" else "INSTALL UPDATE",
                    palette = palette,
                    filled = true,
                ) {
                    if (status !is UpdateStatus.Downloading) {
                        scope.launch { UpdateCenter.install() }
                    }
                }
            }
            SheetActionButton(text = "CHECK NOW", palette = palette, filled = false) {
                scope.launch { UpdateCenter.check() }
            }
        }
        ConfirmButton("CLOSE", palette) { onClose() }
    }
}

@Composable
private fun UpdateRow(label: String, value: String, palette: MetroPalette) {
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Text(
            label,
            style = TextStyle(fontSize = 10.sp, letterSpacing = 3.sp, color = palette.faint),
        )
        Text(
            value,
            style = TextStyle(fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.sp, color = palette.ink),
            modifier = Modifier.padding(top = 3.dp),
        )
    }
}

@Composable
private fun SheetActionButton(
    text: String,
    palette: MetroPalette,
    filled: Boolean,
    onClick: () -> Unit,
) {
    Box(
        Modifier
            .fillMaxWidth()
            .height(50.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(if (filled) palette.acc else androidx.compose.ui.graphics.Color.Transparent)
            .border(1.5.dp, if (filled) palette.acc else palette.faint, RoundedCornerShape(14.dp))
            .clickable { onClick() },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            style = TextStyle(
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 2.5.sp,
                color = if (filled) palette.bg else palette.ink,
            ),
        )
    }
}
