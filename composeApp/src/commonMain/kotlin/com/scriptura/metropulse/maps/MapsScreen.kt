package com.scriptura.metropulse.maps

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.scriptura.metropulse.core.ScBody
import com.scriptura.metropulse.core.ScDisplay
import com.scriptura.metropulse.ui.ScCheckIcon
import com.scriptura.metropulse.ui.ScCloseIcon
import com.scriptura.metropulse.ui.ScIconButton
import com.scriptura.metropulse.ui.ScMapIcon
import com.scriptura.metropulse.ui.scColors
import kotlinx.coroutines.CoroutineScope

/* Maps — the Quick Access offline map. Hosts the platform WebView running
 * MapLibre GL JS over PMTiles; the region manager downloads map / search /
 * routing artifacts with resume + SHA-256 verification. */

@Composable
fun MapsScreen(dark: Boolean, onClose: () -> Unit) {
    val theme = scColors()
    val scope = rememberCoroutineScope()
    val controller = remember(scope) { MapsController(scope) }
    val store = remember { MapRegionStore() }

    var selectedId by remember { mutableStateOf<String?>(null) }
    var showRegions by remember { mutableStateOf(false) }
    var reloadKey by remember { mutableIntStateOf(0) }

    LaunchedEffect(Unit) {
        store.ensureBundledDemoRegion()
        controller.refreshCatalog()
        controller.refreshInstalled()
        if (selectedId == null) selectedId = controller.pickDefaultRegion()
    }

    val selectedEntry = controller.entryFor(selectedId)
    val selectedInstalled = controller.isInstalled(selectedId)

    Column(
        Modifier
            .fillMaxSize()
            .background(theme.background)
            .statusBarsPadding(),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ScIconButton({ m, c -> ScCloseIcon(m, c) }, onClose)
            Spacer(Modifier.width(10.dp))
            Text(
                "Maps",
                fontFamily = ScDisplay,
                fontSize = 20.sp,
                fontWeight = FontWeight.SemiBold,
                color = theme.foreground,
            )
            Spacer(Modifier.weight(1f))
            Row(
                Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(theme.card)
                    .border(0.5.dp, theme.border.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                    .clickable { showRegions = true }
                    .padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ScMapIcon(Modifier.size(14.dp), theme.accent)
                Spacer(Modifier.width(7.dp))
                Text(
                    selectedEntry?.name ?: "No map",
                    fontFamily = ScBody,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = theme.foreground,
                    maxLines = 1,
                )
            }
        }

        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (selectedEntry != null && selectedInstalled && selectedEntry.boundsValid) {
                PlatformMapWebView(
                    regionId = selectedEntry.id,
                    initialStyle = if (dark) "dark" else "light",
                    bounds = selectedEntry.bounds,
                    reloadKey = reloadKey,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                EmptyMapState(
                    hasRegions = controller.entries.isNotEmpty(),
                    onChoose = { showRegions = true },
                )
            }
        }
    }

    if (showRegions) {
        RegionManagerDialog(
            controller = controller,
            selectedId = selectedId,
            onSelect = { id ->
                selectedId = id
                reloadKey++
                showRegions = false
            },
            onDismiss = { showRegions = false },
        )
    }
}

@Composable
private fun EmptyMapState(hasRegions: Boolean, onChoose: () -> Unit) {
    val theme = scColors()
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        ScMapIcon(Modifier.size(48.dp), theme.mutedFg.copy(alpha = 0.4f))
        Spacer(Modifier.height(16.dp))
        Text(
            "Offline Maps",
            fontFamily = ScDisplay,
            fontSize = 18.sp,
            fontWeight = FontWeight.SemiBold,
            color = theme.foreground,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            if (hasRegions)
                "Pick a region to view the map. Everything renders on-device — no internet needed after the region is downloaded."
            else "Download a map region to get started — everything works fully offline afterwards.",
            fontFamily = ScBody,
            fontSize = 13.sp,
            color = theme.mutedFg,
            textAlign = TextAlign.Center,
            lineHeight = 19.sp,
        )
        Spacer(Modifier.height(20.dp))
        ScPrimaryButton(if (hasRegions) "CHOOSE REGION" else "OPEN REGION MANAGER", onChoose)
    }
}

@Composable
internal fun ScPrimaryButton(label: String, onClick: () -> Unit) {
    val theme = scColors()
    Box(
        Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(theme.primary)
            .clickable { onClick() }
            .padding(horizontal = 20.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            fontFamily = ScBody,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 1.5.sp,
            color = theme.primaryFg,
        )
    }
}

@Composable
private fun RegionManagerDialog(
    controller: MapsController,
    selectedId: String?,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val theme = scColors()
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(theme.card)
                .padding(20.dp)
                .height(420.dp)
                .verticalScroll(rememberScrollState()),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Map regions",
                    fontFamily = ScDisplay,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = theme.foreground,
                )
                Spacer(Modifier.weight(1f))
                ScIconButton({ m, c -> ScCloseIcon(m, c) }, onDismiss)
            }
            controller.catalogNote?.let {
                Text(
                    it,
                    fontFamily = ScBody,
                    fontSize = 11.sp,
                    color = theme.mutedFg,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            Spacer(Modifier.height(12.dp))

            if (controller.loadingCatalog && controller.entries.isEmpty()) {
                Text(
                    "Loading regions…",
                    fontFamily = ScBody,
                    fontSize = 13.sp,
                    color = theme.mutedFg,
                )
            }

            controller.entries.forEach { entry ->
                RegionRow(controller, entry, selectedId, onSelect)
                Spacer(Modifier.height(10.dp))
            }
        }
    }
}

@Composable
private fun RegionRow(
    controller: MapsController,
    entry: MapRegionEntry,
    selectedId: String?,
    onSelect: (String) -> Unit,
) {
    val theme = scColors()
    val state = controller.downloads[entry.id]
    val installedArtifacts = controller.installed[entry.id] ?: emptySet()
    val mapReady = installedArtifacts.contains("map")
    val isSelected = entry.id == selectedId

    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(if (isSelected) theme.accent.copy(alpha = 0.08f) else theme.background)
            .border(
                0.5.dp,
                (if (isSelected) theme.accent else theme.border).copy(alpha = 0.4f),
                RoundedCornerShape(14.dp),
            )
            .clickable(enabled = mapReady) { onSelect(entry.id) }
            .padding(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    entry.name,
                    fontFamily = ScDisplay,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = theme.foreground,
                )
                Text(
                    buildString {
                        append(entry.country)
                        if (entry.sizeMb > 0) append("  ·  ~${entry.sizeMb} MB")
                        if (entry.bundled) append("  ·  bundled")
                    },
                    fontFamily = ScBody,
                    fontSize = 11.sp,
                    color = theme.mutedFg,
                )
            }
            when {
                mapReady -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(RoundedCornerShape(9.dp))
                            .background(theme.accent.copy(alpha = 0.12f))
                            .clickable { onSelect(entry.id) }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                    ) {
                        ScCheckIcon(Modifier.size(13.dp), theme.accent)
                        Spacer(Modifier.width(5.dp))
                        Text(
                            if (isSelected) "Open" else "Installed",
                            fontFamily = ScBody,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = theme.accent,
                        )
                    }
                }
                state != null && state.phase == MapsController.Phase.DOWNLOADING -> {
                    Text(
                        "Downloading ${state.message}",
                        fontFamily = ScBody,
                        fontSize = 11.sp,
                        color = theme.mutedFg,
                    )
                }
                state != null && state.phase == MapsController.Phase.VERIFYING -> {
                    Text(
                        state.message,
                        fontFamily = ScBody,
                        fontSize = 11.sp,
                        color = theme.mutedFg,
                    )
                }
                else -> {
                    ScPrimaryButton(
                        if (state?.phase == MapsController.Phase.FAILED) "RETRY" else "DOWNLOAD",
                    ) { controller.download(entry) }
                }
            }
        }

        if (state != null && state.phase == MapsController.Phase.DOWNLOADING) {
            Spacer(Modifier.height(10.dp))
            DownloadProgress(state.progress)
        }
        if (state != null && state.phase == MapsController.Phase.FAILED) {
            Spacer(Modifier.height(8.dp))
            Text(
                state.message,
                fontFamily = ScBody,
                fontSize = 11.sp,
                color = Color(0xFFEF4444),
            )
        }
        if (mapReady) {
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    installedArtifacts.sorted().joinToString(" · "),
                    fontFamily = ScBody,
                    fontSize = 10.sp,
                    color = theme.mutedFg,
                )
                Spacer(Modifier.weight(1f))
                Text(
                    "Delete",
                    fontFamily = ScBody,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFFEF4444),
                    modifier = Modifier.clickable { controller.delete(entry.id) },
                )
            }
        }
    }
}

@Composable
private fun DownloadProgress(progress: Float) {
    val theme = scColors()
    val clamped = progress.coerceIn(0f, 1f)
    Box(
        Modifier
            .fillMaxWidth()
            .height(4.dp)
            .clip(RoundedCornerShape(2.dp))
            .background(theme.border.copy(alpha = 0.4f)),
    ) {
        Box(
            Modifier
                .fillMaxWidth(clamped)
                .height(4.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(theme.accent),
        )
    }
}
