package com.scriptura.metropulse.ui

import androidx.compose.foundation.background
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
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

/* Songs tab — port of the web songbook (iH): Bhajan/Chorus/Baal Chorus chips,
 * Artists / All Songs / Other Songs modes via the menu sheet, search across
 * numbers + titles + artists, number-circle song rows and the full detail
 * sheet (Nepali / Romanized toggle, transpose, scale + beat badges,
 * lyrics with inline chord positions, YouTube + audio links). */

private val SONG_CATEGORIES = listOf(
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

    suspend fun load() {
        loading = true
        error = null
        try {
            val all = SongsRepo.songIndex()
            // the web app shows exactly the remote 1,987-song book; the 5
            // built-in seeds only back the offline start
            songs = if (all.size > 100) all.filter { !it.id.startsWith("s") || it.id.length != 2 } else all
        } catch (e: Exception) {
            error = e.message ?: "Could not load songs"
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
                val base = songs.filter { it.book == "songs" }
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
        songs.filter { it.book == "songs" }
            .flatMap { it.artists.ifEmpty { listOf("No artist listed") } }
            .groupingBy { it }.eachCount()
            .entries.sortedWith(compareBy({ it.key == "No artist listed" }, { it.key }))
            .map { it.key }
    }

    val title: String = when (mode) {
        "all" -> "All Songs"
        "artist" -> artist ?: "Artists"
        "other" -> "Other Songs"
        else -> SONG_CATEGORIES.firstOrNull { it.first == category }?.second ?: "Bhajan"
    }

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
                placeholder = "Search 1,987 songs...",
                leading = { m2, c2 -> ScSearchIcon(m2, c2) },
                modifier = Modifier.padding(horizontal = 12.dp),
            )
            // category chips
            if (mode == "category") {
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
                error != null && songs.isEmpty() -> ScEmptyState({ m2, c2 -> ScSongsIcon(m2, c2) }, "Could not load the song library", "$error — check your connection and retry.")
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
                                    "${songs.count { it.book == "songs" && (it.artists.contains(a) || (a == "No artist listed" && it.artists.isEmpty())) }} songs",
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
                    ScSheetRow({ m2, c2 -> ScSongsIcon(m2, c2) }, "Bhajan / Chorus", mode == "category") { mode = "category"; artist = null; query = ""; showMenu = false }
                    ScSheetRow({ m2, c2 -> ScFriendsIcon(m2, c2) }, "Artists", mode == "artist") { mode = "artist"; artist = null; query = ""; showMenu = false }
                    ScSheetRow({ m2, c2 -> ScSongsIcon(m2, c2) }, "All Songs", mode == "all") { mode = "all"; artist = null; query = ""; showMenu = false }
                    ScSheetRow({ m2, c2 -> ScLyricsIcon(m2, c2) }, "Other Songs", mode == "other") { mode = "other"; artist = null; query = ""; showMenu = false }
                    ScSheetRow({ m2, c2 -> ScRefreshIcon(m2, c2) }, "Reload library", false) {
                        showMenu = false; reloadKey++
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
    var transpose by remember { mutableIntStateOf(0) }
    var lyrics by remember { mutableStateOf<com.scriptura.metropulse.songs.SongLyrics?>(null) }
    var loading by remember { mutableStateOf(true) }

    LaunchedEffect(song.id) {
        lyrics = SongsRepo.lyrics(song)
        loading = false
    }

    val baseKey = song.key ?: song.chords.firstOrNull() ?: ""
    val scale = if (baseKey.isEmpty()) "" else transposeChord(baseKey, transpose)
    val bookLabel = when (song.book) {
        "bhajan" -> "Bhajan"; "chorus" -> "Chorus"; "kids" -> "Baal Chorus"; else -> "Others"
    }
    val lines: List<LyricLine> = when (lang) {
        "nepali" -> lyrics?.nepali ?: emptyList()
        else -> lyrics?.roman ?: emptyList()
    }

    Column(Modifier.fillMaxSize().background(scColors().background)) {
        // top bar: back / title / menu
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
            ScIconButton({ m2, c2 -> ScSettingsIcon(m2, c2) }, { transpose = 0 }, size = 36.dp)
        }
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 32.dp),
        ) {
            // badges row
            Row(
                Modifier.fillMaxWidth().padding(top = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ScChip(if (scale.isEmpty()) bookLabel else "$bookLabel · $scale", false) {}
                if (song.beat != null) ScChip("Beat ${song.beat}", false) {}
                if (song.number != null) ScChip("#${song.number}", false) {}
            }
            // language toggle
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
                    ScToggle("Romanized", lang == "roman", Modifier.weight(1f)) { lang = "roman" }
                }
            }
            // transpose control
            Row(
                Modifier.fillMaxWidth().padding(top = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Transpose", fontFamily = ScBody, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.2.sp, color = scColors().mutedFg)
                Box(Modifier.size(32.dp).clip(RoundedCornerShape(9.dp)).background(scColors().muted).clickable { transpose -= 1 }, contentAlignment = Alignment.Center) {
                    Text("−", fontFamily = ScBody, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = scColors().foreground)
                }
                Text(
                    if (transpose > 0) "+$transpose" else "$transpose",
                    fontFamily = ScBody, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = scColors().foreground,
                )
                Box(Modifier.size(32.dp).clip(RoundedCornerShape(9.dp)).background(scColors().muted).clickable { transpose += 1 }, contentAlignment = Alignment.Center) {
                    Text("+", fontFamily = ScBody, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = scColors().foreground)
                }
                Spacer(Modifier.weight(1f))
                if (song.youtube != null) {
                    ScChip("▶ YouTube", false) { com.scriptura.metropulse.update.openInBrowser(song.youtube) }
                }
            }
            // lyrics
            Spacer(Modifier.height(16.dp))
            when {
                loading -> Text("Loading lyrics…", fontFamily = ScBody, fontSize = 14.sp, color = scColors().mutedFg)
                lines.isEmpty() -> ScEmptyState({ m2, c2 -> ScLyricsIcon(m2, c2) }, "Lyrics not found for this song")
                else -> Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    lines.forEach { line ->
                        Text(
                            chordLine(line, transpose),
                            fontFamily = if (lang == "nepali") ScBody else ScDisplay,
                            fontSize = 18.sp, lineHeight = 30.sp,
                            color = scColors().foreground,
                        )
                    }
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

/** Builds the annotated lyric line with gold chords re-transposed inline. */
private fun chordLine(line: LyricLine, transpose: Int): androidx.compose.ui.text.AnnotatedString = buildAnnotatedString {
    val chords = line.chords.sortedBy { it.first }
    var consumed = 0
    for ((idx, chord) in chords) {
        val at = idx.coerceIn(0, line.text.length)
        if (at > consumed) append(line.text.substring(consumed, at))
        pushStyle(SpanStyle(fontWeight = FontWeight.Bold, fontSize = 13.sp))
        append(transposeChord(chord, transpose))
        append(" ")
        pop()
        consumed = at
    }
    if (consumed < line.text.length) append(line.text.substring(consumed))
}
