package com.scriptura.metropulse.ota

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.scriptura.metropulse.core.CrashBox
import com.scriptura.metropulse.core.ne
import com.scriptura.metropulse.update.BuildInfo
import com.scriptura.metropulse.update.UpdateCenter
import com.scriptura.metropulse.update.UpdateStatus
import com.scriptura.metropulse.update.updateDownloadProgress
import com.scriptura.metropulse.update.updateInstallHint
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/* MetroPulse In-App OTA — UI surface.
 *
 * OtaUpdateBanner  — top-of-screen, auto-animating banner: checks on launch
 *                    (deferred past the safe launch window), announces an
 *                    available CONTENT bundle, applies it on one tap, retries
 *                    on failure and quietly collapses when done.
 * OtaSettingsCard  — the ONE-STOP "App & Content Updates" card (v1.51.0):
 *                    a single Check for Updates button queries BOTH channels
 *                    in parallel —
 *                      · the APP BUILD updater (UpdateCenter / GitHub
 *                        releases): this is where NEW FEATURES and FIXES
 *                        live; when a newer build exists it shows "includes
 *                        new features and fixes" and installs it (Android
 *                        downloads the APK to the system installer, iOS
 *                        downloads the IPA in-app and hands it to the
 *                        sideload tool via the share sheet);
 *                      · the CONTENT channel (this manager): chords,
 *                        voicings, accent, animation + DSP parameters,
 *                        hot-applied with no install.
 *                    Previously the card checked content only, so users
 *                    pressed it expecting features and got a no-op.
 *
 * Both render exclusively from their managers' state, so they always mirror
 * the real update state and collapse the moment it changes. */

/* CRASH RULE FOR EVERY UPDATE TAP (v1.52.0): a manual check runs inside a
 * Compose rememberCoroutineScope().launch — on Kotlin/Native an exception
 * that escapes that coroutine aborts the WHOLE process (the "app crashes
 * when I press the check update" report). Every user-triggered update
 * action therefore goes through [launchGuarded]:
 *   1. Dispatchers.Default — no UI-thread work anywhere in the transaction;
 *   2. a CoroutineExceptionHandler — even a throw BEFORE the first
 *      suspension point cannot reach the process-level handler;
 *   3. try/catch(Throwable) around the body — cancellation rethrows, every
 *      other Throwable is swallowed (the managers surface their own Error
 *      states, which is what the UI renders);
 *   4. a CrashBox stage marker — if this process is EVER killed from
 *      outside, the next launch's forensic timeline names the exact step
 *      ("ui-app-check@+2.4s") instead of "died somewhere after launch". */
private fun launchGuarded(scope: CoroutineScope, stage: String, block: suspend () -> Unit) {
    val handler = CoroutineExceptionHandler { _, _ ->
        // an update tap must never abort the process, whatever throws
    }
    scope.launch(Dispatchers.Default + handler) {
        try {
            CrashBox.markStage(stage)
            block()
        } catch (ce: CancellationException) {
            throw ce // leaving the screen / scope cancelled — not a failure
        } catch (_: Throwable) {
            // the managers catch their own failures and surface OtaStatus /
            // UpdateStatus errors — nothing here may escape the coroutine
        }
    }
}

@Composable
fun OtaUpdateBanner(
    manager: OtaUpdateManager,
    checkOnLaunch: Boolean = true,
    modifier: Modifier = Modifier,
    /* MetroPulse launch policy (v1.26.2): a fresh session makes ZERO network
     * requests in the launch window — iOS validates a sideloaded profile
     * against Apple's servers while the device is online, and app traffic
     * inside that window dragged the app into the validation. The v1.48.0
     * forensics narrowed the online-validation kill to the first ~20 s after
     * a network reconnect, so the banner waits for the first frame AND 30 s
     * of idle — comfortably past every documented kill timestamp — before
     * touching the network. The user-tapped Update/Retry buttons are never
     * delayed. */
    launchCheckDelayMs: Long = 30_000L,
) {
    val status by manager.otaStatus.collectAsState()
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        if (checkOnLaunch) {
            androidx.compose.runtime.withFrameNanos { } // resume when the first frame is produced
            delay(launchCheckDelayMs)
            manager.checkForUpdates(silent = true)
        }
    }

    // Auto-dismiss the transient outcomes so the banner never lingers.
    LaunchedEffect(status) {
        when (status) {
            is OtaStatus.Applied, is OtaStatus.Error -> {
                delay(4500)
                manager.acknowledgeStatus()
            }
            else -> Unit
        }
    }

    val visible = when (status) {
        is OtaStatus.UpdateAvailable, OtaStatus.Downloading, is OtaStatus.Applied, is OtaStatus.Error -> true
        else -> false
    }

    val (title, message, accent) = when (val s = status) {
        is OtaStatus.UpdateAvailable -> Triple(
            ne("Update available", "अपडेट उपलब्ध छ") + " · v${s.manifest.version}",
            s.manifest.releaseNotes,
            Color(0xFF4F46E5),
        )
        OtaStatus.Downloading -> Triple(
            ne("Downloading update…", "अपडेट डाउनलोड हुँदैछ…"),
            ne("Applying the new content bundle live…", "नयाँ सामग्री बन्डल लागू हुँदैछ…"),
            Color(0xFF2563EB),
        )
        is OtaStatus.Applied -> Triple(
            ne("Content updated", "सामग्री अपडेट भयो") + " · v${s.version}",
            ne("Chords, audio and theme refreshed live.", "कर्ड, अडियो र थिम लाइभ अपडेट भए।"),
            Color(0xFF16A34A),
        )
        is OtaStatus.Error -> Triple(
            ne("Content update failed", "सामग्री अपडेट असफल"),
            s.message,
            Color(0xFFDC2626),
        )
        else -> Triple("", "", Color.Transparent)
    }

    AnimatedVisibility(
        visible = visible,
        modifier = modifier,
        enter = expandVertically() + fadeIn(),
        exit = shrinkVertically() + fadeOut(),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 4.dp),
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            tonalElevation = 2.dp,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        title,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = accent,
                        maxLines = 1,
                    )
                    if (message.isNotBlank()) {
                        Text(
                            message,
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                        )
                    }
                }
                when (val s = status) {
                    is OtaStatus.UpdateAvailable -> {
                        TextButton(onClick = {
                            launchGuarded(scope, "ui-ota-apply") { manager.downloadAndApplyUpdate(s.manifest) }
                        }) {
                            Text(ne("Update", "अपडेट"), fontSize = 13.sp)
                        }
                        TextButton(onClick = { manager.acknowledgeStatus() }) {
                            Text(ne("Later", "पछि"), fontSize = 13.sp)
                        }
                    }
                    is OtaStatus.Error -> {
                        TextButton(onClick = {
                            val retry = s.retryableManifest
                            launchGuarded(scope, "ui-ota-retry") {
                                if (retry != null) manager.downloadAndApplyUpdate(retry)
                                else manager.checkForUpdates(silent = false)
                            }
                        }) {
                            Text(ne("Retry", "फेरि प्रयास"), fontSize = 13.sp)
                        }
                    }
                    OtaStatus.Downloading -> CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                    )
                    else -> Unit
                }
            }
        }
    }
}

@Composable
fun OtaSettingsCard(manager: OtaUpdateManager, modifier: Modifier = Modifier) {
    val bundle by manager.activeBundle.collectAsState()
    val status by manager.otaStatus.collectAsState()
    val scope = rememberCoroutineScope()
    val chordCount = remember(bundle) { bundle.parseChords().size }

    // App-build state (features & fixes) lives in UpdateCenter's compose state.
    val appStatus = UpdateCenter.status
    val contentBusy = status is OtaStatus.Checking || status is OtaStatus.Downloading
    val appBusy = appStatus == UpdateStatus.Checking || appStatus == UpdateStatus.Downloading
    val busy = contentBusy || appBusy

    /* A manual "Check for Updates" that comes back CLEAN must SAY so —
     * before this card, an UpToDate result rendered nothing and the button
     * looked dead (the exact "pressing it does nothing" report). Every
     * terminal state now shows a line of text, and UpToDate settles back
     * to Idle a moment later, the same way Applied/Error auto-dismiss. */
    LaunchedEffect(status) {
        if (status == OtaStatus.UpToDate) {
            delay(4500)
            manager.acknowledgeStatus()
        }
    }

    Card(modifier = modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) {
        Column(
            Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // ── App build (NEW FEATURES & FIXES) ──
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        ne("App", "एप") + " v${BuildInfo.VERSION_NAME}",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                    )
                    Text(
                        ne("New features and fixes install from here", "नयाँ सुविधा र सुधार यहीँबाट इन्स्टल हुन्छन्"),
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                when (appStatus) {
                    UpdateStatus.Checking, UpdateStatus.Downloading ->
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    else -> Unit
                }
            }
            when (val st = appStatus) {
                UpdateStatus.Checking -> Text(
                    ne("Checking for newer app builds…", "नयाँ एप बिल्ड जाँच हुँदैछ…"),
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                UpdateStatus.UpToDate -> Text(
                    ne("You're on the latest app build", "तपाईं सबैभन्दा नयाँ एप बिल्डमा हुनुहुन्छ") +
                        " · v${BuildInfo.VERSION_NAME}",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.primary,
                )
                UpdateStatus.Downloading -> {
                    val p = updateDownloadProgress
                    Text(
                        ne("Downloading the update…", "अपडेट डाउनलोड हुँदैछ…") +
                            (p?.let { " " + ((it * 100).toInt().toString()) + "%" } ?: ""),
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                UpdateStatus.Available -> Column {
                    Text(
                        ne("New app build", "नयाँ एप बिल्ड") + " v${UpdateCenter.release?.version ?: "?"} — " +
                            ne("includes new features and fixes", "नयाँ सुविधा र सुधार समावेश छ"),
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold,
                    )
                    TextButton(
                        onClick = { launchGuarded(scope, "ui-app-install") { UpdateCenter.install() } },
                        enabled = appStatus != UpdateStatus.Downloading,
                        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                    ) {
                        Text(ne("Install update", "अपडेट इन्स्टल"), fontSize = 12.sp)
                    }
                    // what JUST happened after a successful install tap
                    // (Android: confirm the system dialog; iOS: pick the
                    // sideload tool in the share sheet)
                    updateInstallHint?.let { hint ->
                        Text(
                            hint,
                            fontSize = 11.sp,
                            lineHeight = 14.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                is UpdateStatus.Failed -> Text(
                    st.message,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.error,
                )
                else -> Unit
            }

            // ── Content bundle (chords, voicings, accent, DSP — hot, no install) ──
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        ne("Content", "सामग्री") + " v${bundle.version} · " +
                            if (bundle.version > manager.embeddedFallbackBundle.version) {
                                "OTA"
                            } else {
                                ne("Built-in", "बिल्ट-इन")
                            } +
                            if (chordCount > 0) " · $chordCount " + ne("chords", "कर्ड") else "",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                    )
                    Text(
                        ne("Chord library, sounds and tuning refresh live — no install", "कर्ड लाइब्रेरी, आवाज र ट्युनिङ लाइभ अपडेट हुन्छ — इन्स्टल बिना"),
                        fontSize = 11.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                when (status) {
                    OtaStatus.Checking, OtaStatus.Downloading ->
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    else -> Unit
                }
            }
            when (val s = status) {
                OtaStatus.Checking -> Text(
                    ne("Checking for content updates…", "सामग्री अपडेट जाँच हुँदैछ…"),
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OtaStatus.Downloading -> Text(
                    ne("Downloading the new content bundle…", "नयाँ सामग्री बन्डल डाउनलोड हुँदैछ…"),
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OtaStatus.UpToDate -> Text(
                    ne("You're on the latest content bundle", "तपाईं सबैभन्दा नयाँ सामग्री बन्डलमा हुनुहुन्छ") +
                        " · v${bundle.version}",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.primary,
                )
                is OtaStatus.UpdateAvailable -> Text(
                    "v${s.manifest.version}: " + s.manifest.releaseNotes.ifBlank {
                        ne("New content bundle available.", "नयाँ सामग्री बन्डल उपलब्ध छ।")
                    },
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.primary,
                )
                is OtaStatus.Error -> Text(s.message, fontSize = 11.sp, color = MaterialTheme.colorScheme.error)
                is OtaStatus.Applied -> Text(
                    ne("Applied", "लागू भयो") + " v${s.version}",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.primary,
                )
                else -> Unit
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    enabled = !busy,
                    onClick = {
                        // ONE press checks BOTH channels in parallel: the app
                        // build (features & fixes) and the content bundle.
                        // Both guarded — see [launchGuarded] above.
                        launchGuarded(scope, "ui-app-check") { UpdateCenter.check() }
                        launchGuarded(scope, "ui-content-check") { manager.checkForUpdates(silent = false) }
                    },
                ) {
                    Text(ne("Check for Updates", "अपडेट जाँच"), fontSize = 12.sp)
                }
                Spacer(Modifier.width(4.dp))
                OutlinedButton(
                    enabled = !contentBusy,
                    onClick = { launchGuarded(scope, "ui-ota-reset") { manager.resetToBuiltIn() } },
                ) {
                    Text(ne("Reset Content", "सामग्री रिसेट"), fontSize = 12.sp)
                }
            }
        }
    }
}
