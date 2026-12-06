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
import androidx.compose.foundation.layout.offset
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.scriptura.metropulse.core.ScripturaStore
import com.scriptura.metropulse.core.ScBody
import com.scriptura.metropulse.core.ScDisplay
import com.scriptura.metropulse.core.scripturaTheme
import com.scriptura.metropulse.songs.LyricLine
import com.scriptura.metropulse.songs.SongEntry
import com.scriptura.metropulse.songs.SongsRepo
import com.scriptura.metropulse.songs.transposeChord
import kotlinx.coroutines.launch

/* Songs tab — port of the web songbook (iH): Bhajan/Chorus/Baal Chorus chips,
 * English + Tagalog songbooks via the menu sheet, Artists / All Songs /
 * Other Songs modes, search across numbers + titles + artists, number-circle
 * song rows and the full detail sheet (Nepali / Romanized / Tagalog toggle,
 * transpose, scale + beat badges, measured chord-above-lyric rows, YouTube +
 * audio links). */

private val SONG_CATEGORIES = listOf(
    Triple("english", "English", "English Songs"),
    Triple("bhajan", "Bhajan", "भजन"),
    Triple("chorus", "Chorus", "कोरस"),
    Triple("kids", "Baal Chorus", "बाल कोरस"),
)

@Composable
fun SongsScreen(store: ScripturaStore, dark: Boolean) {
    scripturaTheme(dark)
    var mode by remember { mutableStateOf("category") } // category | artist | all | other
    var category by remember { mutableStateOf("bhajan") }
    var artist by remember { mutableStateOf<String?>(null) }
    var query by remember { mutableStateOf("") }
    var songs by remember { mutableStateOf<List<SongEntry>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var openSong by remember { mutableStateOf<SongEntry?>(null) }
    var reloadKey by remember { mutableIntStateOf(0) }
    var showMenu by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    suspend fun load() {
        loading = true
        error = null
        try {
            val all = SongsRepo.songIndex()
            // the web app shows exactly the remote songbook; the 5 built-in
            // seeds only back the offline start. When the songbook could not
            // be reached at all, show the error state instead of 5 orphan
            // rows that look like "all other songs disappeared".
            songs = if (SongsRepo.isRemoteAvailable) {
                all.filter { !it.id.startsWith("s") || it.id.length != 2 }
            } else {
                error = "The songbook could not be reached just now."
                emptyList()
            }
        } catch (e: Exception) {
            error = e.message ?: "Could not load songs"
            songs = emptyList()
        }
        loading = false
    }

    // "Reload library" bypasses the memo + disk cache and refetches everything
    suspend fun reload() {
        loading = true
        error = null
        try {
            SongsRepo.hardRefresh()
            val all = SongsRepo.songIndex()
            songs = if (SongsRepo.isRemoteAvailable) {
                all.filter { !it.id.startsWith("s") || it.id.length != 2 }
            } else {
                error = "The songbook could not be reached just now."
                emptyList()
            }
        } catch (e: Exception) {
            error = e.message ?: "Could not reload songs"
            songs = emptyList()
        }
        loading = false
    }

    LaunchedEffect(reloadKey) { load() }

    val q = query.trim().lowercase()
    val filtered = remember(songs, mode, category, artist, q) {
        val byMode: List<SongEntry> = when (mode) {
            "all" -> songs.sortedBy { (it.title ?: "").lowercase() }
            "other" -> songs.filter { it.book == "songs" }.sortedBy { (it.title ?: "").lowercase() }
            "artist" -> {
                val base = songs.filter { it.book == "songs" || it.book == "english" || it.book == "tagalog" }
                if (artist == null) base
                else if (artist == "No artist listed") base.filter { it.artists.isEmpty() }
                else base.filter { it.artists.contains(artist) }
            }
            else -> songs.filter { it.book == category }.sortedBy { it.number ?: Int.MAX_VALUE }
        }
        if (q.isEmpty()) byMode else byMode.filter { s ->
            s.number?.toString() == q || s.number?.toString()?.contains(q) ?: false ||
                (s.title ?: "").lowercase().contains(q) || s.artists.any { it.lowercase().contains(q) }
        }
    }
    val artists = remember(songs) {
        songs.filter { it.book == "songs" || it.book == "english" || it.book == "tagalog" }
            .flatMap { it.artists.ifEmpty { listOf("No artist listed") } }
            .groupingBy { it }.eachCount()
            .entries.sortedWith(compareBy({ it.key == "No artist listed" }, { it.key }))
            .map { it.key }
    }

    val title: String = when (mode) {
        "all" -> "All Songs"
        "artist" -> artist ?: "Artists"
        "other" -> "Other Songs"
        else -> SONG_CATEGORIES.firstOrNull { it.first == category }?.let {
            when (it.first) {
                "english" -> "English Songs"
                "tagalog" -> "Tagalog Songs"
                else -> it.second
            }
        } ?: "Bhajan"
    }
    val totalCount = songs.size

    Box(Modifier.fillMaxSize().background(scColors().background)) {
        Column(Modifier.fillMaxSize()) {
            // header
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(32.dp).clip(RoundedCornerShape(9.dp)).background(scColors().primary.copy(alpha = 0.15f)),
                        contentAlignment = Alignment.Center,
                    ) { ScSongsIcon(Modifier.size(16.dp), scColors().primary) }
                    Spacer(Modifier.width(10.dp))
                    Text(title, fontFamily = ScDisplay, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = scColors().foreground)
                }
                ScIconButton({ m2, c2 -> ScMenuIcon(m2, c2) }, { showMenu = true }, size = 36.dp)
            }
            // search
            ScTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = "Search $totalCount songs...",
                leading = { m2, c2 -> ScSearchIcon(m2, c2) },
                modifier = Modifier.padding(horizontal = 12.dp),
            )
            // category chips (hidden for Tagalog — it lives in the menu sheet)
            if (mode == "category" && category != "tagalog") {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(scColors().muted.copy(alpha = 0.3f))
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    SONG_CATEGORIES.forEach { (id, label, _) ->
                        val active = category == id
                        Box(
                            Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(9.dp))
                                .background(if (active) scColors().primary else androidx.compose.ui.graphics.Color.Transparent)
                                .clickable { category = id; artist = null }
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                label,
                                fontFamily = ScBody, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                                color = if (active) scColors().primaryFg else scColors().mutedFg,
                            )
                        }
                    }
                }
            }
            if (mode == "artist" && artist != null) {
                Row(
                    Modifier.clickable { artist = null }.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ScArrowLeft(Modifier.size(14.dp), scColors().primary)
                    Spacer(Modifier.width(6.dp))
                    Text("All Artists", fontFamily = ScBody, fontSize = 13.sp, color = scColors().primary)
                }
            }
            Text(
                if (mode == "artist" && artist == null) "${artists.size} artists" else "${filtered.size} songs",
                fontFamily = ScBody, fontSize = 11.sp, color = scColors().mutedFg.copy(alpha = 0.7f),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                textAlign = androidx.compose.ui.text.style.TextAlign.End,
            )

            when {
                loading -> Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    repeat(7) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(40.dp).clip(CircleShape).background(scColors().muted))
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Box(Modifier.size(160.dp, 14.dp).clip(RoundedCornerShape(6.dp)).background(scColors().muted))
                                Spacer(Modifier.height(6.dp))
                                Box(Modifier.size(110.dp, 11.dp).clip(RoundedCornerShape(6.dp)).background(scColors().muted.copy(alpha = 0.6f)))
                            }
                        }
                    }
                }
                error != null && songs.isEmpty() -> Column {
                    ScEmptyState({ m2, c2 -> ScSongsIcon(m2, c2) }, "Could not load the song library", "$error — check your connection and retry, or use the menu → Reload library.")
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        ScButton("Retry", onClick = { scope.launch { load() } }, filled = false)
                    }
                }
                mode == "artist" && artist == null -> LazyColumn(Modifier.fillMaxSize()) {
                    items(artists, key = { it }) { a ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable { artist = a; query = "" }
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                Modifier.size(44.dp).clip(CircleShape)
                                    .background(scColors().primary.copy(alpha = 0.1f))
                                    .padding(1.dp),
                                contentAlignment = Alignment.Center,
                            ) { ScFriendsIcon(Modifier.size(18.dp), scColors().primary) }
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(a, fontFamily = ScBody, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = scColors().foreground)
                                Text(
                                    "${songs.count { (it.book == "songs" || it.book == "english" || it.book == "tagalog") && (it.artists.contains(a) || (a == "No artist listed" && it.artists.isEmpty())) }} songs",
                                    fontFamily = ScBody, fontSize = 12.5.sp, color = scColors().mutedFg,
                                )
                            }
                            ScChevronRight(Modifier.size(16.dp), scColors().mutedFg.copy(alpha = 0.4f))
                        }
                    }
                }
                filtered.isEmpty() -> ScEmptyState({ m2, c2 -> ScSongsIcon(m2, c2) }, "No songs found")
                else -> LazyColumn(Modifier.fillMaxSize()) {
                    items(filtered, key = { it.id }) { s ->
                        SongRow(s) { openSong = s }
                    }
                    item { Spacer(Modifier.height(88.dp)) }
                }
            }
        }

        // menu sheet
        if (showMenu) {
            ScSheet(open = true, onDismiss = { showMenu = false }, title = "Songs") {
                Column(Modifier.padding(horizontal = 12.dp)) {
                    ScSheetRow({ m2, c2 -> ScSongsIcon(m2, c2) }, "English Songs", mode == "category" && category == "english") { mode = "category"; category = "english"; artist = null; query = ""; showMenu = false }
                    ScSheetRow({ m2, c2 -> ScSongsIcon(m2, c2) }, "Tagalog Songs", mode == "category" && category == "tagalog") { mode = "category"; category = "tagalog"; artist = null; query = ""; showMenu = false }
                    ScSheetRow({ m2, c2 -> ScSongsIcon(m2, c2) }, "Bhajan / Chorus", mode == "category" && category != "english" && category != "tagalog") { mode = "category"; if (category == "english" || category == "tagalog") category = "bhajan"; artist = null; query = ""; showMenu = false }
                    ScSheetRow({ m2, c2 -> ScFriendsIcon(m2, c2) }, "Artists", mode == "artist") { mode = "artist"; artist = null; query = ""; showMenu = false }
                    ScSheetRow({ m2, c2 -> ScSongsIcon(m2, c2) }, "All Songs", mode == "all") { mode = "all"; artist = null; query = ""; showMenu = false }
                    ScSheetRow({ m2, c2 -> ScLyricsIcon(m2, c2) }, "Other Songs", mode == "other") { mode = "other"; artist = null; query = ""; showMenu = false }
                    ScSheetRow({ m2, c2 -> ScRefreshIcon(m2, c2) }, "Reload library", false) {
                        showMenu = false
                        scope.launch { reload() }
                    }
                }
            }
        }
    }

    openSong?.let { song ->
        SongDetail(song, onClose = { openSong = null })
    }
}

@Composable
private fun ScSheetRow(icon: @Composable (Modifier, androidx.compose.ui.graphics.Color) -> Unit, label: String, active: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        icon(Modifier.size(18.dp), if (active) scColors().primary else scColors().mutedFg)
        Spacer(Modifier.width(14.dp))
        Text(
            label,
            fontFamily = ScBody, fontSize = 15.sp, fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
            color = if (active) scColors().primary else scColors().foreground,
        )
    }
}

@Composable
private fun SongRow(song: SongEntry, onOpen: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { onOpen() }
            .padding(horizontal = 10.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(40.dp).clip(CircleShape).background(scColors().primary),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                song.number?.toString() ?: "♪",
                fontFamily = ScDisplay, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                color = scColors().primaryFg,
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                song.title,
                fontFamily = ScBody, fontSize = 16.sp, fontWeight = FontWeight.Medium,
                color = scColors().foreground, maxLines = 1, lineHeight = 20.sp,
            )
            if (song.artists.isNotEmpty() || song.beat != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (song.artists.isNotEmpty()) {
                        Text(
                            song.artists.joinToString(", "),
                            fontFamily = ScBody, fontSize = 12.5.sp, color = scColors().mutedFg,
                            maxLines = 1,
                        )
                    }
                    if (song.beat != null) {
                        Text(
                            "· ${song.beat}",
                            fontFamily = ScBody, fontSize = 10.5.sp, color = scColors().mutedFg.copy(alpha = 0.6f),
                        )
                    }
                }
            }
        }
        Text(
            song.key ?: "",
            fontFamily = ScBody, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
            color = scColors().primary.copy(alpha = 0.8f),
            modifier = Modifier.width(34.dp),
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
        ScChevronRight(Modifier.size(15.dp), scColors().mutedFg.copy(alpha = 0.3f))
    }
}

/* ── song detail (web _z) ──────────────────────────────────────────────── */

@Composable
private fun SongDetail(song: SongEntry, onClose: () -> Unit) {
    var lang by remember { mutableStateOf(if (song.hasNepali) "nepali" else "roman") }
    // web tH sheet state: transpose, auto scroll speed, font size (12..32),
    // show chords toggle — defaults exactly like the web
    var transpose by remember { mutableIntStateOf(0) }
    var autoScroll by remember { mutableIntStateOf(0) }
    var fontSize by remember { mutableIntStateOf(18) }
    var showChords by remember { mutableStateOf(true) }
    var showSettings by remember { mutableStateOf(false) }
    var tappedChord by remember { mutableStateOf<String?>(null) }
    var lyrics by remember { mutableStateOf<com.scriptura.metropulse.songs.SongLyrics?>(null) }
    var loading by remember { mutableStateOf(true) }
    val scrollState = rememberScrollState()

    LaunchedEffect(song.id) {
        lyrics = SongsRepo.lyrics(song)
        loading = false
    }

    val baseKey = song.key ?: song.chords.firstOrNull() ?: ""
    val scale = if (baseKey.isEmpty()) "" else transposeChord(baseKey, transpose)
    val bookLabel = when (song.book) {
        "english" -> "English"; "tagalog" -> "Tagalog"; "bhajan" -> "Bhajan"; "chorus" -> "Chorus"; "kids" -> "Baal Chorus"; else -> "Others"
    }
    // web Xz: nepali shows ne||ro; romanized/english shows ro||ne (fallback chain)
    val lines: List<LyricLine> = when (lang) {
        "nepali" -> lyrics?.nepali?.takeIf { it.isNotEmpty() } ?: lyrics?.roman ?: emptyList()
        else -> lyrics?.roman?.takeIf { it.isNotEmpty() } ?: lyrics?.nepali ?: emptyList()
    }

    // web auto-scroll: scrollBy(top: min(speed,10)*0.6) every 40ms
    LaunchedEffect(autoScroll) {
        if (autoScroll > 0) {
            val step = minOf(autoScroll, 10) * 0.6f
            while (true) {
                scrollState.scrollTo(scrollState.value + step.toInt().coerceAtLeast(1))
                kotlinx.coroutines.delay(40)
            }
        }
    }

    Column(Modifier.fillMaxSize().background(scColors().background)) {
        // top bar: back / title / settings (web: X, title, slider button)
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ScIconButton({ m2, c2 -> ScArrowLeft(m2, c2) }, onClose, size = 36.dp)
            Text(
                song.title,
                fontFamily = ScBody, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                color = scColors().foreground, maxLines = 1,
                modifier = Modifier.weight(1f),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
            ScIconButton({ m2, c2 -> ScSettingsIcon(m2, c2) }, { showSettings = true }, size = 36.dp)
        }
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(scrollState)
                .padding(horizontal = 16.dp)
                .padding(bottom = 32.dp),
        ) {
            // badges row (web: Bhajan #N · Scale · Beat)
            Row(
                Modifier.fillMaxWidth().padding(top = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ScChip(if (scale.isEmpty()) bookLabel else "$bookLabel · $scale", false) {}
                if (song.beat != null) ScChip("Beat ${song.beat}", false) {}
                if (song.number != null) ScChip("#${song.number}", false) {}
            }
            // language toggle (web: नेपाली / English pills)
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(scColors().muted.copy(alpha = 0.3f))
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                if (song.hasNepali) {
                    ScToggle("नेपाली", lang == "nepali", Modifier.weight(1f)) { lang = "nepali" }
                }
                if (song.hasRoman) {
                    ScToggle(
                        when (song.book) {
                            "english" -> "English"
                            "tagalog" -> "Tagalog"
                            else -> "Romanized"
                        },
                        lang == "roman", Modifier.weight(1f),
                    ) { lang = "roman" }
                }
            }
            // YouTube / audio quick actions (web header icons)
            if (song.youtube != null || song.audioUrl != null) {
                Row(
                    Modifier.fillMaxWidth().padding(top = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (song.youtube != null) {
                        ScChip("▶ YouTube", false) { com.scriptura.metropulse.update.openInBrowser(song.youtube) }
                    }
                    if (song.audioUrl != null) {
                        ScChip("♪ Audio", false) { com.scriptura.metropulse.update.openInBrowser(song.audioUrl) }
                    }
                }
            }
            // lyrics — chords stacked ABOVE the text they precede (web Zz)
            Spacer(Modifier.height(16.dp))
            when {
                loading -> Text("Loading lyrics…", fontFamily = ScBody, fontSize = 14.sp, color = scColors().mutedFg)
                lines.isEmpty() -> ScEmptyState({ m2, c2 -> ScLyricsIcon(m2, c2) }, "Lyrics not found for this song")
                else -> Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    lines.forEach { line ->
                        ChordLyricRow(
                            line = line,
                            transpose = transpose,
                            fontSize = fontSize.sp,
                            showChords = showChords,
                            isNepaliScript = lang == "nepali",
                            onChordTap = { tappedChord = it },
                        )
                    }
                }
            }
        }
    }

    // web tH — song settings bottom sheet
    if (showSettings) {
        ScSheet(open = true, onDismiss = { showSettings = false }, title = "Settings") {
            Column(Modifier.padding(horizontal = 12.dp).padding(bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SongSettingStepper("Transpose", transpose) { transpose = it.coerceIn(-11, 11) }
                SongSettingStepper("Auto Scroll", autoScroll) { autoScroll = it.coerceIn(0, 10) }
                SongSettingStepper("Font Size", fontSize) { fontSize = it.coerceIn(12, 32) }
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(scColors().muted.copy(alpha = 0.3f)).padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Show Chords", fontFamily = ScBody, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = scColors().foreground, modifier = Modifier.weight(1f))
                    ToggleSwitch(showChords, scColors().primary, scColors().muted) { showChords = !showChords }
                }
            }
        }
    }

    // web chord diagram popup (260dp card with the fretboard)
    tappedChord?.let { chord ->
        androidx.compose.ui.window.Dialog(onDismissRequest = { tappedChord = null }) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(scColors().card)
                    .border(1.dp, scColors().border.copy(alpha = 0.3f), RoundedCornerShape(24.dp))
                    .padding(20.dp)
                    .width(260.dp),
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        chord,
                        fontFamily = ScBody, fontSize = 17.sp, fontWeight = FontWeight.Bold,
                        color = scColors().foreground,
                        modifier = Modifier.weight(1f),
                    )
                    ScIconButton({ m2, c2 -> ScCloseIcon(m2, c2) }, { tappedChord = null }, size = 32.dp)
                }
                Spacer(Modifier.height(10.dp))
                ChordDiagramPopup(chord)
            }
        }
    }
}

/* one setting row of the web tH sheet: label + [-] value [+] */
@Composable
private fun SongSettingStepper(label: String, value: Int, onValue: (Int) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(scColors().muted.copy(alpha = 0.3f))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, fontFamily = ScBody, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = scColors().foreground, modifier = Modifier.weight(1f))
        Box(Modifier.size(36.dp).clip(RoundedCornerShape(12.dp)).background(scColors().primary).clickable { onValue(value - 1) }, contentAlignment = Alignment.Center) {
            Text("−", fontFamily = ScBody, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = scColors().primaryFg)
        }
        Text(
            "$value",
            fontFamily = ScBody, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = scColors().foreground,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            modifier = Modifier.width(56.dp),
        )
        Box(Modifier.size(36.dp).clip(RoundedCornerShape(12.dp)).background(scColors().primary).clickable { onValue(value + 1) }, contentAlignment = Alignment.Center) {
            Text("+", fontFamily = ScBody, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = scColors().primaryFg)
        }
    }
}

/* chord diagram for the popup — reuses the ChordEngine + FretboardDiagram */
@Composable
private fun ChordDiagramPopup(chord: String) {
    val parsed = parseChordSymbol(chord)
    if (parsed == null) {
        Text(
            "No guitar diagram available for this chord",
            fontFamily = ScBody, fontSize = 13.sp, color = scColors().mutedFg,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
        )
        return
    }
    val (root, typeId) = parsed
    val voicings = com.scriptura.metropulse.chords.allVoicings("guitar", root, typeId)
    if (voicings.isEmpty()) {
        Text(
            "No guitar diagram available for this chord",
            fontFamily = ScBody, fontSize = 13.sp, color = scColors().mutedFg,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
        )
        return
    }
    var idx by remember(chord) { mutableIntStateOf(0) }
    val v = voicings[idx.coerceIn(0, voicings.size - 1)]
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
        v.posName?.let {
            Text(it, fontFamily = ScBody, fontSize = 12.sp, color = scColors().mutedFg)
            Spacer(Modifier.height(8.dp))
        }
        FretboardDiagramPublic(
            frets = v.frets,
            fingers = v.fingers,
            barre = v.barre,
            baseFret = v.baseFret,
        )
        if (voicings.size > 1) {
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.size(30.dp).clip(CircleShape).background(scColors().muted).clickable { idx = (idx - 1 + voicings.size) % voicings.size }, contentAlignment = Alignment.Center) {
                    Text("‹", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = scColors().foreground)
                }
                Text("Position ${idx + 1} / ${voicings.size}", fontFamily = ScBody, fontSize = 11.sp, color = scColors().mutedFg)
                Box(Modifier.size(30.dp).clip(CircleShape).background(scColors().muted).clickable { idx = (idx + 1) % voicings.size }, contentAlignment = Alignment.Center) {
                    Text("›", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = scColors().foreground)
                }
            }
        }
    }
}

@Composable
private fun FretboardDiagramPublic(frets: List<Int>, fingers: List<Int>, barre: Int?, baseFret: Int) {
    // same artwork as the Chord library fretboard
    Box(Modifier.size(210.dp, 250.dp)) {
        FretboardDiagram(frets = frets, fingers = fingers, barre = barre, stringCount = 6, openLabel = "Guitar")
    }
}

/** "Am7" → ("A","m7"); slash bass ignored for the diagram; null when unparseable. */
private fun parseChordSymbol(chord: String): Pair<String, String>? {
    val base = chord.trim().split("/").first()
    val m = Regex("^([A-G][#b]?)(.*)$").find(base) ?: return null
    val rootRaw = m.groupValues[1]
    val root = com.scriptura.metropulse.songs.transposeChord(rootRaw, 0).let { r ->
        when (r) {
            "Db" -> "C#"; "Eb" -> "D#"; "Gb" -> "F#"; "Ab" -> "G#"; "Bb" -> "A#"
            else -> r
        }
    }
    val suffix = m.groupValues[2].trim()
    val typeId = com.scriptura.metropulse.chords.CHORD_TYPES
        .firstOrNull { it.suffix == suffix }?.id ?: "major"
    return root to typeId
}

/* ── chord-above-lyric rendering ─────────────────────────────────────────
 * Deterministic measured layout — the same approach as the web renderer and
 * the flutter_chord reference (song_layout.dart): wrap the lyric line into
 * visual segments that fit the width, then paint every segment as a
 * fixed-height box with the chord names at their measured x above the
 * lyric baseline. Chords can never drop between lyric lines like the old
 * inline-flow attempt did. */

private data class PlacedChord(val x: Float, val label: String)

private data class LaidOutSegment(val text: String, val chords: List<PlacedChord>)

private data class WrapSeg(val text: String, val start: Int)

/** Devanagari combining marks + ZWJ/ZWNJ that must stay glued to their base
 *  consonant — the web uses Intl.Segmenter("ne", grapheme); this is the
 *  commonMain-safe equivalent for chord placement. */
private fun isCombiningMark(c: Char): Boolean = when (c.code) {
    in 0x0900..0x0903, in 0x093A..0x094F, in 0x0951..0x0957, in 0x0962..0x0963,
    0x200C, 0x200D, in 0x1CD0..0x1CF2 -> true
    else -> false
}

/** Moves a chord offset back to the start of its grapheme cluster so the
 *  chord sits above the full syllable, never above a floating vowel sign.
 *  Offsets past the line end stay past the end — the web's exact branch
 *  `g.off >= text.length ? [text.length, text.length] : graphemeSegmenter(...)`
 *  — and empty/negative offsets clamp to 0. Every input is crash-free. */
private fun snapToClusterStart(text: String, idx: Int): Int {
    if (text.isEmpty() || idx <= 0) return 0
    if (idx >= text.length) return text.length
    var i = idx
    while (i > 0 && isCombiningMark(text[i])) i--
    return i
}

private fun measureWidth(measurer: androidx.compose.ui.text.TextMeasurer, s: String, style: TextStyle): Float {
    if (s.isEmpty()) return 0f
    return measurer.measure(
        androidx.compose.ui.text.AnnotatedString(s),
        style,
        maxLines = 1,
        softWrap = false,
    ).size.width.toFloat()
}

/** flutter_chord wrapText: greedy whitespace wrapping; an over-long word is
 *  broken between grapheme clusters so Devanagari conjuncts stay whole.
 *  Char offsets map back exactly to [text]. */
private fun wrapSegments(
    measurer: androidx.compose.ui.text.TextMeasurer,
    text: String,
    style: TextStyle,
    maxWidthPx: Int,
): List<WrapSeg> {
    if (text.isEmpty()) return listOf(WrapSeg("", 0))
    if (measureWidth(measurer, text.trimEnd(), style) <= maxWidthPx) return listOf(WrapSeg(text, 0))

    val pieces = mutableListOf<WrapSeg>()
    val token = Regex("\\s+|\\S+\\s*")
    for (m in token.findAll(text)) {
        val range = m.range
        val value = m.value
        if (measureWidth(measurer, value.trimEnd(), style) <= maxWidthPx) {
            pieces.add(WrapSeg(value, range.first))
            continue
        }
        // break an over-long token into clusters that fit
        var run = StringBuilder()
        var runStart = range.first
        var i = range.first
        while (i <= range.last) {
            var end = i + 1
            while (end <= range.last && isCombiningMark(text[end])) end++
            val cluster = text.substring(i, end)
            if (run.isNotEmpty() && measureWidth(measurer, (run.toString() + cluster).trimEnd(), style) > maxWidthPx) {
                pieces.add(WrapSeg(run.toString(), runStart))
                run = StringBuilder()
                runStart = i
            }
            run.append(cluster)
            i = end
        }
        if (run.isNotEmpty()) pieces.add(WrapSeg(run.toString(), runStart))
    }

    val out = mutableListOf<WrapSeg>()
    var cur = StringBuilder()
    var curStart = 0
    for (piece in pieces) {
        val candidate = cur.toString() + piece.text
        if (cur.isNotEmpty() && measureWidth(measurer, candidate.trimEnd(), style) > maxWidthPx) {
            out.add(WrapSeg(cur.toString().trimEnd(), curStart))
            cur = StringBuilder(piece.text)
            curStart = piece.start
        } else {
            if (cur.isEmpty()) curStart = piece.start
            cur.append(piece.text)
        }
    }
    if (cur.isNotEmpty()) out.add(WrapSeg(cur.toString().trimEnd(), curStart))
    return out
}

/** flutter_chord layoutLine: chords land over their own character, but never
 *  overlap the chord before them. Chords past the line end follow it. */
private fun layoutChordLine(
    measurer: androidx.compose.ui.text.TextMeasurer,
    text: String,
    chords: List<Pair<Int, String>>,
    transpose: Int,
    lyricStyle: TextStyle,
    chordStyle: TextStyle,
    maxWidthPx: Int,
): List<LaidOutSegment> {
    // merge chords sharing an offset into one label ("G B"), snap to clusters
    val merged = mutableListOf<Pair<Int, String>>()
    chords.sortedBy { it.first }.forEach { (off, name) ->
        val idx = snapToClusterStart(text, off)
        val label = transposeChord(name, transpose)
        val last = merged.lastOrNull()
        if (last != null && last.first == idx) {
            merged[merged.size - 1] = idx to last.second + " " + label
        } else {
            merged.add(idx to label)
        }
    }
    val segments = wrapSegments(measurer, text, lyricStyle, maxWidthPx)
    val bySegment = List(segments.size) { mutableListOf<Pair<Int, String>>() }
    merged.forEach { (idx, label) ->
        var segIdx = 0
        for (i in segments.indices.reversed()) {
            if (idx >= segments[i].start) {
                segIdx = i
                break
            }
        }
        bySegment[segIdx].add(idx to label)
    }
    return segments.mapIndexed { i, seg ->
        val placed = mutableListOf<PlacedChord>()
        var prevEnd = 0f
        bySegment[i].forEach { (idx, label) ->
            val local = (idx - seg.start).coerceIn(0, seg.text.length)
            val target = measureWidth(measurer, seg.text.substring(0, local), lyricStyle)
            val w = measureWidth(measurer, label, chordStyle)
            val x = maxOf(target, prevEnd)
            placed.add(PlacedChord(x, label))
            prevEnd = x + w
        }
        LaidOutSegment(seg.text, placed)
    }
}

@Composable
private fun ChordLyricRow(
    line: LyricLine,
    transpose: Int,
    fontSize: androidx.compose.ui.unit.TextUnit,
    showChords: Boolean,
    isNepaliScript: Boolean,
    onChordTap: (String) -> Unit,
) {
    val text = line.text
    val hasChords = showChords && line.chords.isNotEmpty()
    // web: an empty row with no chords reserves fontSize*0.9 of space
    if (text.isBlank() && !hasChords) {
        Box(Modifier.fillMaxWidth().height((fontSize.value * 0.9f).dp))
        return
    }
    if (!hasChords) {
        Text(
            text,
            fontFamily = if (isNepaliScript) ScBody else ScDisplay,
            fontSize = fontSize, lineHeight = fontSize * 1.8f,
            color = scColors().foreground,
        )
        return
    }
    val lyricStyle = TextStyle(
        fontFamily = if (isNepaliScript) ScBody else ScDisplay,
        fontSize = fontSize,
        lineHeight = fontSize * 1.8f,
        color = scColors().foreground,
    )
    val chordSize = maxOf(fontSize.value - 4f, 11f).sp
    val chordStyle = TextStyle(
        fontFamily = ScBody,
        fontSize = chordSize,
        lineHeight = chordSize * 1.4f,
        fontWeight = FontWeight.SemiBold,
        color = scColors().accent,
    )
    val chordRowHeight = (chordSize.value * 1.4f).dp
    val lyricRowHeight = (fontSize.value * 1.8f).dp
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    val density = androidx.compose.ui.platform.LocalDensity.current

    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) {
        val maxWidthPx = constraints.maxWidth
        val segments = remember(text, line.chords, transpose, fontSize, maxWidthPx, isNepaliScript) {
            layoutChordLine(measurer, text, line.chords, transpose, lyricStyle, chordStyle, maxWidthPx)
        }
        Column {
            segments.forEach { seg ->
                Box(Modifier.fillMaxWidth().height(chordRowHeight + lyricRowHeight)) {
                    seg.chords.forEach { pc ->
                        val xDp = with(density) { pc.x.toDp() }
                        Text(
                            pc.label,
                            style = chordStyle,
                            maxLines = 1,
                            softWrap = false,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Visible,
                            modifier = Modifier
                                .offset(x = xDp, y = 0.dp)
                                .clickable { onChordTap(pc.label.substringBefore(' ')) },
                        )
                    }
                    Text(
                        seg.text,
                        style = lyricStyle,
                        maxLines = 1,
                        softWrap = false,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Visible,
                        modifier = Modifier.offset(y = chordRowHeight),
                    )
                }
            }
        }
    }
}

@Composable
private fun ScToggle(label: String, active: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier
            .clip(RoundedCornerShape(9.dp))
            .background(if (active) scColors().primary else androidx.compose.ui.graphics.Color.Transparent)
            .clickable { onClick() }
            .padding(vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            fontFamily = ScBody, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
            color = if (active) scColors().primaryFg else scColors().mutedFg,
        )
    }
}
