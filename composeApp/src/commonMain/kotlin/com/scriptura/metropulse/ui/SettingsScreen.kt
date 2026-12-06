package com.scriptura.metropulse.ui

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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.scriptura.metropulse.bible.BIBLE_TRANSLATIONS
import com.scriptura.metropulse.bible.BibleRepo
import com.scriptura.metropulse.core.BIBLE_ALL_BOOKS
import com.scriptura.metropulse.core.ScripturaStore
import com.scriptura.metropulse.core.ScBody
import com.scriptura.metropulse.core.ScDisplay
import com.scriptura.metropulse.core.scripturaTheme
import com.scriptura.metropulse.core.setKeepScreenAwake
import com.scriptura.metropulse.update.UpdateCenter
import kotlinx.coroutines.launch

/* Settings — exact port of the web Settings screen (q6, opened from the
 * header gear via W6): Account, App Language, App Theme (the COLD BLUES /
 * METAL palettes + Light/Dark that drive the MetroPulse metronome), Font
 * Size (12..24 chips), Always On Display, Bible Translations (offline
 * download manager, web J6) and the collapsible My Notes list. */

private val FONT_SIZES = listOf(12, 14, 16, 18, 20, 24)

@Composable
fun SettingsScreen(
    store: ScripturaStore,
    dark: Boolean,
    onClose: () -> Unit,
    onSetDark: (Boolean) -> Unit,
    onOpenChapter: (String, Int) -> Unit,
) {
    scripturaTheme(dark)
    val scope = rememberCoroutineScope()

    var appLang by remember { mutableStateOf(store.getString("app_lang") ?: "en") }
    var metroPal by remember { mutableStateOf(store.getString("pal") ?: "cold") }
    var metroMode by remember { mutableStateOf(store.getString("theme") ?: "dark") }
    var fontSize by remember { mutableStateOf((store.getString("font_size")?.toIntOrNull() ?: 16)) }
    var alwaysOn by remember { mutableStateOf(store.getString("always_on")?.toBooleanStrictOrNull() ?: false) }
    var showTranslations by remember { mutableStateOf(false) }
    var showNotes by remember { mutableStateOf(false) }
    var notesVersion by remember { mutableStateOf(0) }
    var showUpdates by remember { mutableStateOf(false) }
    var updateTick by remember { mutableIntStateOf(0) }

    if (showTranslations) {
        TranslationsScreen(dark, onClose = { showTranslations = false })
        return
    }

    // keep the status line fresh while the updates sheet is open
    LaunchedEffect(showUpdates) {
        while (showUpdates) {
            updateTick++
            kotlinx.coroutines.delay(800)
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(scColors().background)
            .verticalScroll(rememberScrollState())
            .padding(bottom = 48.dp),
    ) {
        // header (web: X + "Settings")
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ScIconButton({ m2, c2 -> ScCloseIcon(m2, c2) }, onClose, size = 36.dp)
            Spacer(Modifier.width(8.dp))
            Text(
                "Settings",
                fontFamily = ScDisplay, fontSize = 18.sp, fontWeight = FontWeight.SemiBold,
                color = scColors().foreground,
            )
        }

        Column(Modifier.padding(horizontal = 16.dp)) {
            // ── Account (web KT; the offline build has no backend, so the
            //    rows keep the web layout and explain sign-in needs online) ──
            ScSectionHeader(title = "ACCOUNT")
            Text(
                "Sign in to send messages, voice notes, and make audio/video calls with other community members.",
                fontFamily = ScBody, fontSize = 11.sp, lineHeight = 16.sp,
                color = scColors().mutedFg,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
            )
            var authHint by remember { mutableStateOf(false) }
            listOf("Continue with Google", "Continue with Facebook", "Continue with Apple").forEach { p ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .border(1.dp, scColors().border)
                        .background(scColors().card)
                        .clickable { authHint = true }
                        .padding(horizontal = 12.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        p,
                        fontFamily = ScBody, fontSize = 14.sp, fontWeight = FontWeight.Medium,
                        color = scColors().mutedFg,
                    )
                }
                Spacer(Modifier.height(8.dp))
            }
            if (authHint) {
                Text(
                    "Account sign-in needs the Scriptura online service and is not available in this offline build.",
                    fontFamily = ScBody, fontSize = 11.sp, lineHeight = 15.sp,
                    color = scColors().mutedFg.copy(alpha = 0.8f),
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                )
            }

SettingsDivider()

            // ── App Language (web: English / नेपाली) ──
            ScSectionHeader(title = "App Language")
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("en" to ("English" to "English"), "ne" to ("नेपाली" to "Nepali")).forEach { (id, pair) ->
                    val sel = appLang == id
                    Column(
                        Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .border(1.dp, if (sel) scColors().primary else scColors().border, RoundedCornerShape(10.dp))
                            .background(if (sel) scColors().primary.copy(alpha = 0.1f) else Color.Transparent)
                            .clickable {
                                appLang = id
                                store.putString("app_lang", id)
                            }
                            .padding(vertical = 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(pair.first, fontFamily = ScBody, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = scColors().foreground)
                        Text(pair.second, fontFamily = ScBody, fontSize = 10.sp, color = scColors().mutedFg)
                    }
                }
            }

SettingsDivider()

            // ── App Theme (web: palettes + mode — the metronome palette keys) ──
            ScSectionHeader(title = "App Theme")
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("cold" to ("COLD BLUES" to Color(0xFF7B6FEA)), "metal" to ("METAL" to Color(0xFF8FE7F7))).forEach { (id, pair) ->
                    val sel = metroPal == id
                    Row(
                        Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .border(1.dp, if (sel) scColors().primary else scColors().border, RoundedCornerShape(10.dp))
                            .background(if (sel) scColors().primary.copy(alpha = 0.1f) else Color.Transparent)
                            .clickable {
                                metroPal = id
                                store.putString("pal", id)
                            }
                            .padding(vertical = 10.dp, horizontal = 6.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.size(12.dp).clip(CircleShape).background(pair.second))
                        Spacer(Modifier.width(8.dp))
                        Text(pair.first, fontFamily = ScBody, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.2.sp, color = scColors().foreground)
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("light" to "LIGHT", "dark" to "DARK").forEach { (id, label) ->
                    val sel = metroMode == id
                    Box(
                        Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .border(1.dp, if (sel) scColors().primary else scColors().border, RoundedCornerShape(10.dp))
                            .background(if (sel) scColors().primary.copy(alpha = 0.1f) else Color.Transparent)
                            .clickable {
                                metroMode = id
                                store.putString("theme", id)
                            }
                            .padding(vertical = 10.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(label, fontFamily = ScBody, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.5.sp, color = scColors().foreground)
                    }
                }
            }

SettingsDivider()

            // ── Font Size (web V6 chips; applies to the reader) ──
            ScSectionHeader(title = "Font Size")
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FONT_SIZES.forEach { s ->
                    val sel = fontSize == s
                    Box(
                        Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .border(1.dp, if (sel) scColors().primary else scColors().border, RoundedCornerShape(8.dp))
                            .background(if (sel) scColors().primary else scColors().muted)
                            .clickable {
                                fontSize = s
                                store.putString("font_size", s.toString())
                            }
                            .heightIn(min = 38.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("$s", fontFamily = ScBody, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = if (sel) scColors().primaryFg else scColors().foreground)
                    }
                }
            }

SettingsDivider()

            // ── Always On Display (web nk switch) ──
            Row(
                Modifier.fillMaxWidth().padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Always On Display", fontFamily = ScBody, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = scColors().foreground)
                    Text("Keep screen awake while reading", fontFamily = ScBody, fontSize = 11.sp, color = scColors().mutedFg)
                }
                ToggleSwitch(alwaysOn, scColors().primary, scColors().muted) {
                    alwaysOn = !alwaysOn
                    store.putString("always_on", if (alwaysOn) "true" else "false")
                    setKeepScreenAwake(alwaysOn)
                }
            }

SettingsDivider()

            // ── Bible Translations (web row → J6 download manager) ──
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(scColors().muted.copy(alpha = 0.4f))
                    .clickable { showTranslations = true }
                    .padding(horizontal = 12.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ScBibleIcon(Modifier.size(18.dp), scColors().primary)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("Bible Translations", fontFamily = ScBody, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = scColors().foreground)
                    Text("Download for offline reading", fontFamily = ScBody, fontSize = 11.sp, color = scColors().mutedFg)
                }
                ScChevronRight(Modifier.size(18.dp), scColors().mutedFg)
            }

SettingsDivider()

            // ── App Updates (in-app OTA updater; moved out of the metronome
            //    settings so every update control lives in the settings menu) ──
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(scColors().muted.copy(alpha = 0.4f))
                    .clickable { showUpdates = true }
                    .padding(horizontal = 12.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(18.dp), contentAlignment = Alignment.Center) {
                    if (UpdateCenter.status is com.scriptura.metropulse.update.UpdateStatus.Available) {
                        Box(Modifier.size(9.dp).clip(CircleShape).background(scColors().primary))
                    } else {
                        ScRefreshIcon(Modifier.size(16.dp), scColors().primary)
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("App Updates", fontFamily = ScBody, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = scColors().foreground)
                    Text(
                        if (UpdateCenter.status is com.scriptura.metropulse.update.UpdateStatus.Available) "New version available" else "Current version ${com.scriptura.metropulse.update.BuildInfo.VERSION_NAME}",
                        fontFamily = ScBody, fontSize = 11.sp, color = scColors().mutedFg,
                    )
                }
                ScChevronRight(Modifier.size(18.dp), scColors().mutedFg)
            }

SettingsDivider()

            // ── My Notes (collapsible, web) ──
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable { showNotes = !showNotes }
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ScNoteIcon(Modifier.size(16.dp), scColors().mutedFg)
                Spacer(Modifier.width(8.dp))
                Text("MY NOTES", fontFamily = ScBody, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.sp, color = scColors().mutedFg)
                val notes = remember(notesVersion) { store.bookmarks().filter { it.note.isNotBlank() } }
                if (notes.isNotEmpty()) {
                    Spacer(Modifier.width(8.dp))
                    Box(
                        Modifier.clip(RoundedCornerShape(50)).background(scColors().primary.copy(alpha = 0.15f)).padding(horizontal = 8.dp, vertical = 2.dp),
                    ) {
                        Text("${notes.size}", fontFamily = ScBody, fontSize = 10.sp, fontWeight = FontWeight.Medium, color = scColors().primary)
                    }
                }
                Spacer(Modifier.weight(1f))
                ScChevronDown(Modifier.size(14.dp), scColors().mutedFg)
            }
            if (showNotes) {
                val notes = store.bookmarks().filter { it.note.isNotBlank() }
                if (notes.isEmpty()) {
                    Text(
                        "No notes yet. Tap a verse to add notes.",
                        fontFamily = ScBody, fontSize = 12.sp, color = scColors().mutedFg,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
                    )
                } else {
                    notes.forEach { n ->
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .border(1.dp, scColors().border.copy(alpha = 0.4f))
                                .background(scColors().muted.copy(alpha = 0.4f))
                                .padding(12.dp),
                        ) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    "${n.bookId.uppercase()} ${n.chapter}:${n.verse}",
                                    fontFamily = ScBody, fontSize = 10.sp, fontWeight = FontWeight.SemiBold,
                                    letterSpacing = 0.8.sp, color = scColors().accent,
                                )
                                Spacer(Modifier.weight(1f))
                                ScIconButton({ m2, c2 -> ScCloseIcon(m2, c2) }, {
                                    store.setBookmarkNote(n.bookId, n.chapter, n.verse, "")
                                    notesVersion++
                                }, size = 24.dp)
                            }
                            Text(
                                n.note,
                                fontFamily = ScBody, fontSize = 12.sp, lineHeight = 17.sp,
                                color = scColors().foreground.copy(alpha = 0.85f),
                                maxLines = 3,
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                    }
                }
            }
        }
    }

    // App Updates sheet (scColors-styled port of the metronome APP UPDATES sheet)
    if (showUpdates) {
        val st = UpdateCenter.status
        ScSheet(open = true, onDismiss = { showUpdates = false }, title = "App Updates") {
            Column(Modifier.padding(horizontal = 14.dp)) {
                Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Current version",
                        fontFamily = ScBody, fontSize = 13.sp, color = scColors().mutedFg,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        "${com.scriptura.metropulse.update.BuildInfo.VERSION_NAME} · ${com.scriptura.metropulse.update.BuildInfo.BUILD_ID}",
                        fontFamily = ScBody, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = scColors().foreground,
                    )
                }
                Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Status",
                        fontFamily = ScBody, fontSize = 13.sp, color = scColors().mutedFg,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        UpdateCenter.statusLine(),
                        fontFamily = ScBody, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                        color = if (st is com.scriptura.metropulse.update.UpdateStatus.Available) scColors().primary else scColors().foreground,
                    )
                }
                Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Automatic update checks",
                        fontFamily = ScBody, fontSize = 13.sp, color = scColors().foreground,
                        modifier = Modifier.weight(1f),
                    )
                    ToggleSwitch(UpdateCenter.autoCheck, scColors().primary, scColors().muted) {
                        UpdateCenter.toggleAutoCheck()
                        updateTick++
                    }
                }
                Text(
                    "Android downloads and installs the update directly. iOS opens the GitHub release page — download the IPA and sideload it (AltStore, Sideloadly or Xcode).",
                    fontFamily = ScBody, fontSize = 11.sp, lineHeight = 15.sp,
                    color = scColors().mutedFg.copy(alpha = 0.8f),
                    modifier = Modifier.padding(vertical = 6.dp),
                )
                Spacer(Modifier.height(6.dp))
                if (st is com.scriptura.metropulse.update.UpdateStatus.Available || st is com.scriptura.metropulse.update.UpdateStatus.Downloading) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(scColors().primary)
                            .clickable {
                                if (st !is com.scriptura.metropulse.update.UpdateStatus.Downloading) {
                                    scope.launch { UpdateCenter.install(); updateTick++ }
                                }
                            }
                            .padding(vertical = 13.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            if (st is com.scriptura.metropulse.update.UpdateStatus.Downloading) "Downloading…" else "Install Update",
                            fontFamily = ScBody, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                            color = scColors().primaryFg,
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                }
                Box(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .border(1.dp, scColors().border)
                        .clickable { scope.launch { UpdateCenter.check(); updateTick++ } }
                        .padding(vertical = 13.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        "Check Now",
                        fontFamily = ScBody, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                        color = scColors().primary,
                    )
                }
                Spacer(Modifier.height(10.dp))
            }
        }
    }
}

@Composable
private fun SettingsDivider() {
    Spacer(Modifier.height(4.dp))
    Box(Modifier.fillMaxWidth().height(1.dp).background(scColors().border.copy(alpha = 0.4f)))
    Spacer(Modifier.height(14.dp))
}

/* ── Bible Translations offline download manager (web J6) ──────────────── */

@Composable
fun TranslationsScreen(dark: Boolean, onClose: () -> Unit) {
    scripturaTheme(dark)
    val scope = rememberCoroutineScope()

    // id → progress (chapters downloaded); null = not downloading
    var progress by remember { mutableStateOf<Map<String, Triple<Int, Int, Boolean>>>(emptyMap()) } // total/done/cancelled? (done,total,failed)
    var activeJobs by remember { mutableStateOf(setOf<String>()) }

    fun cancel(id: String) {
        activeJobs = activeJobs - id
        progress = progress.toMutableMap().apply { put(id, Triple((this[id]?.first ?: 0), this[id]?.second ?: 1, true)) }
    }

    fun download(id: String) {
        if (id in activeJobs) return
        activeJobs = activeJobs + id
        scope.launch {
            val totalChapters = BIBLE_ALL_BOOKS.sumOf { it.chapters }
            var done = 0
            var failed = false
            outer@ for (b in BIBLE_ALL_BOOKS) {
                for (c in 1..b.chapters) {
                    if (id !in activeJobs) { failed = true; break@outer } // cancelled
                    val verses = BibleRepo.chapter(b.id, c, id)
                    if (verses.isEmpty()) failed = true
                    done++
                    progress = progress.toMutableMap().apply { put(id, Triple(done, totalChapters, false)) }
                }
            }
            activeJobs = activeJobs - id
            progress = progress.toMutableMap().apply { put(id, Triple(done, totalChapters, failed && done < totalChapters)) }
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(scColors().background)
            .verticalScroll(rememberScrollState()),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ScIconButton({ m2, c2 -> ScCloseIcon(m2, c2) }, onClose, size = 36.dp)
            Spacer(Modifier.width(8.dp))
            Text("Bible Translations", fontFamily = ScDisplay, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = scColors().foreground)
        }
        Column(Modifier.padding(horizontal = 16.dp)) {
            Text(
                "Download Bible translations for offline reading.",
                fontFamily = ScBody, fontSize = 13.sp, color = scColors().mutedFg,
            )
            Spacer(Modifier.height(10.dp))
            val allBusy = activeJobs.isNotEmpty()
            Box(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(scColors().primary)
                    .clickable {
                        if (!allBusy) BIBLE_TRANSLATIONS.forEach { t -> download(t.id) }
                    }
                    .padding(vertical = 14.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    if (allBusy) "Downloading…" else "Download All",
                    fontFamily = ScBody, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                    color = scColors().primaryFg,
                )
            }
            Spacer(Modifier.height(16.dp))

            listOf("English" to BIBLE_TRANSLATIONS.filter { !it.nepali }, "नेपाली" to BIBLE_TRANSLATIONS.filter { it.nepali }).forEach { (label, list) ->
                Text(
                    label,
                    fontFamily = ScBody, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                    letterSpacing = 1.sp, color = scColors().foreground.copy(alpha = 0.6f),
                )
                Spacer(Modifier.height(8.dp))
                list.forEach { t ->
                    val p = progress[t.id]
                    val busy = t.id in activeJobs
                    val done = p?.first ?: 0
                    val total = p?.second ?: 1189
                    val pct = if (total > 0) done * 100 / total else 0
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(scColors().muted.copy(alpha = 0.4f))
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(t.name, fontFamily = ScBody, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = scColors().foreground)
                                Spacer(Modifier.width(6.dp))
                                Text(t.fullName, fontFamily = ScBody, fontSize = 11.sp, color = scColors().mutedFg, maxLines = 1)
                            }
                            if (busy) {
                                Spacer(Modifier.height(6.dp))
                                ScProgressBar(done.toFloat() / total.toFloat(), height = 4.dp)
                            }
                        }
                        Spacer(Modifier.width(10.dp))
                        when {
                            busy -> Box(
                                Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(scColors().primary.copy(alpha = 0.12f))
                                    .clickable { cancel(t.id) }
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                            ) { Text("Cancel · $pct%", fontFamily = ScBody, fontSize = 11.sp, fontWeight = FontWeight.Medium, color = scColors().primary) }
                            p != null && done >= total -> Text("✓", fontFamily = ScBody, fontSize = 16.sp, color = Color(0xFF16A34A), modifier = Modifier.padding(horizontal = 8.dp))
                            else -> Box(
                                Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(scColors().primary.copy(alpha = 0.12f))
                                    .clickable { download(t.id) }
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                            ) { Text("Download", fontFamily = ScBody, fontSize = 11.sp, fontWeight = FontWeight.Medium, color = scColors().primary) }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                }
                Spacer(Modifier.height(14.dp))
            }
        }
    }
}
