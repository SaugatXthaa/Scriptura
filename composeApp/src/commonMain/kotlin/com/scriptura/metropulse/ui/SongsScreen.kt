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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.scriptura.metropulse.core.MetroPalette
import com.scriptura.metropulse.core.SettingsStore
import com.scriptura.metropulse.songs.LyricLine
import com.scriptura.metropulse.songs.SongEntry
import com.scriptura.metropulse.songs.SongsRepo
import com.scriptura.metropulse.songs.transposeChord
import com.scriptura.metropulse.update.openInBrowser

/* Songs — the full 1,987-song Nepali worship songbook (seed bhajans always
 * available offline, the complete book streams in from the repo and is
 * cached). Lyrics render with inline chord tokens + transposition, like the
 * web app's SongLyricsView. */

private val CardBg = Color(0x1AFFFFFF)
private val ChordInk = Color(0xFF8FE7F7)

private val BOOK_LABELS = mapOf("bhajan" to "Bhajan", "songs" to "Songs", "chorus" to "Chorus", "kids" to "Kids")

@Composable
fun SongsScreen(settings: SettingsStore, palette: MetroPalette) {
    var songs by remember { mutableStateOf<List<SongEntry>?>(null) }
    var query by remember { mutableStateOf("") }
    var bookFilter by remember { mutableStateOf<String?>(null) }
    var openSong by remember { mutableStateOf<SongEntry?>(null) }

    LaunchedEffect(Unit) {
        if (songs == null) songs = SongsRepo.songIndex()
    }

    val all = songs ?: emptyList()
    val q = query.trim()
    val filtered = all
        .filter { s -> bookFilter == null || s.book == bookFilter }
        .filter { s ->
            q.isEmpty() ||
                s.title.contains(q, ignoreCase = true) ||
                s.artists.any { a -> a.contains(q, ignoreCase = true) } ||
                (s.key ?: "").contains(q, ignoreCase = true)
        }

    Box(Modifier.fillMaxSize().background(palette.bg)) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            // header
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text("Songs", style = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = palette.ink))
                    Text(
                        if (songs == null) "Loading songbook…" else "${all.size} songs",
                        style = TextStyle(fontSize = 11.sp, color = palette.dim),
                    )
                }
            }

            if (openSong == null) {
                // search field
                Box(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp).clip(RoundedCornerShape(12.dp))
                        .background(palette.sheet).padding(horizontal = 14.dp, vertical = 10.dp),
                ) {
                    androidx.compose.foundation.text.BasicTextField(
                        value = query,
                        onValueChange = { query = it },
                        singleLine = true,
                        textStyle = TextStyle(fontSize = 14.sp, color = palette.ink),
                        cursorBrush = androidx.compose.ui.graphics.SolidColor(palette.acc),
                        decorationBox = { inner ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (query.isEmpty()) Text("Search songs, artists, keys…", style = TextStyle(fontSize = 13.5.sp, color = palette.dim))
                                inner()
                            }
                        },
                    )
                }

                // book filter chips
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilterChip("All", bookFilter == null, palette) { bookFilter = null }
                    SongsRepo.BOOKS.forEach { b ->
                        FilterChip(BOOK_LABELS[b] ?: b, bookFilter == b, palette) { bookFilter = b }
                    }
                }

                LazyColumn(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 16.dp)) {
                    items(filtered, key = { it.id }) { song ->
                        SongRow(song, palette) { openSong = song }
                        Spacer(Modifier.height(8.dp))
                    }
                    if (filtered.isEmpty() && songs != null) {
                        item {
                            Text(
                                "No songs match “${query}”.",
                                modifier = Modifier.fillMaxWidth().padding(top = 40.dp),
                                textAlign = TextAlign.Center,
                                style = TextStyle(fontSize = 13.sp, color = palette.dim),
                            )
                        }
                    }
                }
            } else {
                SongDetail(
                    song = openSong!!,
                    palette = palette,
                    onBack = { openSong = null },
                )
            }
        }
    }
}

@Composable
private fun FilterChip(text: String, active: Boolean, palette: MetroPalette, onClick: () -> Unit) {
    Box(
        Modifier.clip(RoundedCornerShape(50))
            .background(if (active) palette.acc else palette.sheet)
            .clickable { onClick() }
            .padding(horizontal = 14.dp, vertical = 7.dp),
    ) {
        Text(
            text,
            style = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = if (active) palette.bg else palette.ink),
        )
    }
}

@Composable
private fun SongRow(song: SongEntry, palette: MetroPalette, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(CardBg)
            .clickable { onClick() }
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(42.dp).clip(RoundedCornerShape(11.dp)).background(palette.sheet),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                song.number?.toString() ?: "♪",
                style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Bold, color = palette.acc),
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(song.title, maxLines = 1, style = TextStyle(fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold, color = palette.ink))
            val meta = buildList {
                (BOOK_LABELS[song.book] ?: song.book).let { add(it) }
                song.key?.let { add(it) }
                song.beat?.let { add(it) }
                song.artists.firstOrNull()?.let { add(it) }
            }
            Text(
                meta.joinToString(" · "),
                maxLines = 1,
                style = TextStyle(fontSize = 11.5.sp, color = palette.dim),
            )
        }
    }
}

@Composable
private fun SongDetail(song: SongEntry, palette: MetroPalette, onBack: () -> Unit) {
    var lyrics by remember(song.id) { mutableStateOf<com.scriptura.metropulse.songs.SongLyrics?>(null) }
    var failed by remember(song.id) { mutableStateOf(false) }
    var showNepali by remember(song.id) { mutableStateOf(true) }
    var transpose by remember(song.id) { mutableStateOf(0) }

    LaunchedEffect(song.id) {
        val l = SongsRepo.lyrics(song)
        lyrics = l
        failed = l == null
    }

    Column(Modifier.fillMaxSize()) {
        // header
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)).background(palette.sheet).clickable { onBack() }, contentAlignment = Alignment.Center) {
                BackArrowIcon(Modifier.size(18.dp), palette.ink)
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(song.title, maxLines = 1, style = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.Bold, color = palette.ink))
                val meta = buildList {
                    song.key?.let { add("Key ${transposeChord(it, transpose)}") }
                    song.beat?.let { add(it) }
                    song.artists.firstOrNull()?.let { add(it) }
                }
                Text(meta.joinToString(" · "), maxLines = 1, style = TextStyle(fontSize = 11.sp, color = palette.dim))
            }
            song.youtube?.let { url ->
                Box(
                    Modifier.clip(RoundedCornerShape(50)).background(Color(0x26FF0000))
                        .clickable { openInBrowser(url) }.padding(horizontal = 12.dp, vertical = 7.dp),
                ) {
                    Text("▶", style = TextStyle(fontSize = 13.sp, color = Color(0xFFFF6B6B)))
                }
            }
        }

        // chords + transpose row
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            song.chords.take(6).forEach { c ->
                Box(
                    Modifier.clip(RoundedCornerShape(8.dp)).background(palette.sheet)
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                ) {
                    Text(transposeChord(c, transpose), style = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Bold, color = ChordInk))
                }
            }
            Spacer(Modifier.weight(1f))
            // transpose controls
            Box(Modifier.size(30.dp).clip(RoundedCornerShape(8.dp)).background(palette.sheet).clickable { transpose -= 1 }, contentAlignment = Alignment.Center) {
                Text("−", style = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.Bold, color = palette.ink))
            }
            Text(
                if (transpose == 0) "KEY" else "${if (transpose > 0) "+" else ""}$transpose",
                style = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Bold, color = palette.dim),
                modifier = Modifier.padding(horizontal = 4.dp),
            )
            Box(Modifier.size(30.dp).clip(RoundedCornerShape(8.dp)).background(palette.sheet).clickable { transpose += 1 }, contentAlignment = Alignment.Center) {
                Text("+", style = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.Bold, color = palette.ink))
            }
        }

        // NE / RO toggle
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (lyrics?.nepali?.isNotEmpty() == true) {
                FilterChip("नेपाली", showNepali, palette) { showNepali = true }
            }
            if (lyrics?.roman?.isNotEmpty() == true) {
                FilterChip("Romanized", !showNepali, palette) { showNepali = false }
            }
        }

        // lyrics
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
        ) {
            when {
                failed -> Text(
                    "Lyrics couldn't be downloaded — check your connection. Seed bhajans work offline.",
                    modifier = Modifier.fillMaxWidth().padding(top = 40.dp),
                    textAlign = TextAlign.Center,
                    style = TextStyle(fontSize = 13.sp, color = palette.dim),
                )
                lyrics == null -> Text(
                    "Loading lyrics…",
                    modifier = Modifier.fillMaxWidth().padding(top = 40.dp),
                    textAlign = TextAlign.Center,
                    style = TextStyle(fontSize = 13.sp, color = palette.dim),
                )
                else -> {
                    val lines = if (showNepali) lyrics!!.nepali else lyrics!!.roman
                    lines.forEach { line ->
                        Text(
                            renderLine(line, transpose),
                            style = TextStyle(fontSize = 14.5.sp, color = palette.ink, lineHeight = 24.sp),
                        )
                        Spacer(Modifier.height(4.dp))
                    }
                }
            }
            Spacer(Modifier.height(30.dp))
        }
    }
}

/** One lyric line as an [AnnotatedString]: text with chord tokens inline. */
private fun renderLine(line: LyricLine, transpose: Int): AnnotatedString = buildAnnotatedString {
    val sorted = line.chords.sortedBy { it.first }
    var idx = 0
    sorted.forEach { (pos, chord) ->
        if (pos > idx && pos <= line.text.length) {
            append(line.text.substring(idx, pos))
            idx = pos
        } else if (pos <= idx) {
            return@forEach
        }
        pushStyle(SpanStyle(color = ChordInk, fontWeight = FontWeight.Bold, fontSize = 13.sp))
        append("[${transposeChord(chord, transpose)}] ")
        pop()
    }
    if (idx < line.text.length) append(line.text.substring(idx))
}
