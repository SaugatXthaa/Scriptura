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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.scriptura.metropulse.bible.BIBLE_TRANSLATIONS
import com.scriptura.metropulse.bible.BibleRepo
import com.scriptura.metropulse.bible.BibleVerse
import com.scriptura.metropulse.bible.translation
import com.scriptura.metropulse.core.BIBLE_ALL_BOOKS
import com.scriptura.metropulse.core.BIBLE_NEW_TESTAMENT
import com.scriptura.metropulse.core.BIBLE_OLD_TESTAMENT
import com.scriptura.metropulse.core.BibleBook
import com.scriptura.metropulse.core.DailyVerseEntry
import com.scriptura.metropulse.core.MetroPalette
import com.scriptura.metropulse.core.SettingsStore
import com.scriptura.metropulse.core.dailyVerseFor
import com.scriptura.metropulse.core.bibleBook
import com.scriptura.metropulse.core.dayOfYearUtc

/* Bible reader — books of the Old + New Testament, 6 translations (KJV / ASV /
 * DBY / BSB / WEB English + NNRV Nepali), verse bookmarks and a daily verse.
 * Design matches the app's dark sheet style (metroPalette). */

private val BookCardBg = Color(0x1AFFFFFF)

@Composable
fun BibleScreen(settings: SettingsStore, palette: MetroPalette) {
    var showReader by remember { mutableStateOf(false) }
    var bookId by remember { mutableStateOf(settings.getString("bible_book") ?: "gen") }
    var chapter by remember { mutableStateOf((settings.getString("bible_ch") ?: "1").toIntOrNull() ?: 1) }
    var transId by remember { mutableStateOf(settings.getString("bible_trans") ?: "KJV") }
    var transOpen by remember { mutableStateOf(false) }
    var bookmarks by remember { mutableStateOf(loadBookmarks(settings)) }

    Box(Modifier.fillMaxSize().background(palette.bg)) {
        if (!showReader) {
            BibleHome(
                palette = palette,
                settings = settings,
                transId = transId,
                bookId = bookId,
                chapter = chapter,
                bookmarks = bookmarks,
                onOpenBook = { id, ch ->
                    bookId = id
                    chapter = ch
                    settings.putString("bible_book", id)
                    settings.putString("bible_ch", ch.toString())
                    showReader = true
                },
                onOpenTranslation = { transOpen = true },
                onOpenBookmark = { b, c, v ->
                    bookId = b
                    chapter = c
                    settings.putString("bible_book", b)
                    settings.putString("bible_ch", c.toString())
                    showReader = true
                },
                onRemoveBookmark = { key ->
                    bookmarks = bookmarks - key
                    settings.putString("bible_marks", bookmarks.joinToString(","))
                },
            )
        } else {
            BibleReader(
                palette = palette,
                settings = settings,
                bookId = bookId,
                chapter = chapter,
                transId = transId,
                bookmarks = bookmarks,
                onBack = { showReader = false },
                onChapter = { ch ->
                    chapter = ch
                    settings.putString("bible_ch", ch.toString())
                },
                onToggleBookmark = { key ->
                    bookmarks = if (key in bookmarks) bookmarks - key else bookmarks + key
                    settings.putString("bible_marks", bookmarks.joinToString(","))
                },
            )
        }

        if (transOpen) {
            Box(
                Modifier.fillMaxSize().background(Color(0x88000000)).clickable { transOpen = false },
                contentAlignment = Alignment.BottomCenter,
            ) {
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(palette.sheet)
                        .clickable { } // consume taps so the sheet itself doesn't dismiss
                        .padding(18.dp),
                ) {
                    Text(
                        "TRANSLATION",
                        style = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 3.sp, color = palette.dim),
                    )
                    Spacer(Modifier.height(10.dp))
                    BIBLE_TRANSLATIONS.forEach { t ->
                        val cur = t.id == transId
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                                .background(if (cur) palette.acc.copy(alpha = 0.18f) else Color.Transparent)
                                .clickable {
                                    transId = t.id
                                    settings.putString("bible_trans", t.id)
                                    transOpen = false
                                }
                                .padding(horizontal = 12.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                t.name,
                                style = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Bold, color = if (cur) palette.acc else palette.ink),
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                t.fullName,
                                modifier = Modifier.weight(1f),
                                style = TextStyle(fontSize = 11.5.sp, color = palette.dim),
                                maxLines = 1,
                            )
                            if (t.nepali) {
                                Text("नेपाली", style = TextStyle(fontSize = 10.sp, color = palette.dim))
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun loadBookmarks(settings: SettingsStore): List<String> =
    settings.getString("bible_marks")?.split(',')?.filter { it.isNotBlank() } ?: emptyList()

@Composable
private fun BibleHome(
    palette: MetroPalette,
    settings: SettingsStore,
    transId: String,
    bookId: String,
    chapter: Int,
    bookmarks: List<String>,
    onOpenBook: (String, Int) -> Unit,
    onOpenTranslation: () -> Unit,
    onOpenBookmark: (String, Int, Int) -> Unit,
    onRemoveBookmark: (String) -> Unit,
) {
    Column(
        Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
    ) {
        Spacer(Modifier.height(14.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Bible",
                style = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = palette.ink),
            )
            Spacer(Modifier.weight(1f))
            Box(
                Modifier.clip(RoundedCornerShape(50)).border(1.dp, palette.faint, RoundedCornerShape(50))
                    .clickable { onOpenTranslation() }.padding(horizontal = 14.dp, vertical = 7.dp),
            ) {
                Text(
                    "${translation(transId).name} ▾",
                    style = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = palette.acc),
                )
            }
        }

        Spacer(Modifier.height(14.dp))

        // daily verse — rotates with the day of year (same list as the web app)
        val day = remember { dayOfYearUtc() }
        val dv = remember { dailyVerseFor(day) }
        DailyVerseCard(palette, dv, onOpen = { onOpenBook(dv.bookId, dv.chapter) })

        // continue reading
        Spacer(Modifier.height(14.dp))
        val contBook = bibleBook(bookId)
        if (contBook != null) {
            Box(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(palette.sheet)
                    .clickable { onOpenBook(bookId, chapter) }.padding(16.dp),
            ) {
                Column {
                    Text("CONTINUE READING", style = TextStyle(fontSize = 10.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 2.5.sp, color = palette.dim))
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "${contBook.name} $chapter",
                        style = TextStyle(fontSize = 17.sp, fontWeight = FontWeight.Bold, color = palette.ink),
                    )
                    Text(
                        contBook.nepali,
                        style = TextStyle(fontSize = 12.sp, color = palette.dim),
                    )
                }
            }
        }

        // bookmarks
        if (bookmarks.isNotEmpty()) {
            Spacer(Modifier.height(14.dp))
            Text("BOOKMARKS", style = TextStyle(fontSize = 10.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 2.5.sp, color = palette.dim))
            Spacer(Modifier.height(8.dp))
            bookmarks.take(8).forEach { key ->
                val parts = key.split(":")
                val b = bibleBook(parts.getOrNull(0) ?: "")
                val c = parts.getOrNull(1)?.toIntOrNull() ?: 0
                val v = parts.getOrNull(2)?.toIntOrNull() ?: 0
                if (b != null) {
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(BookCardBg)
                            .clickable { onOpenBookmark(b.id, c, v) }
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("${b.name} $c:$v", modifier = Modifier.weight(1f), style = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = palette.ink))
                        Text("×", modifier = Modifier.clickable { onRemoveBookmark(key) }.padding(6.dp), style = TextStyle(fontSize = 14.sp, color = palette.dim))
                    }
                    Spacer(Modifier.height(6.dp))
                }
            }
        }

        // books
        Spacer(Modifier.height(16.dp))
        BookGrid("OLD TESTAMENT", BIBLE_OLD_TESTAMENT, palette, onOpenBook)
        Spacer(Modifier.height(14.dp))
        BookGrid("NEW TESTAMENT", BIBLE_NEW_TESTAMENT, palette, onOpenBook)
        Spacer(Modifier.height(20.dp))
    }
}

@Composable
private fun DailyVerseCard(palette: MetroPalette, dv: DailyVerseEntry, onOpen: () -> Unit) {
    Box(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
            .background(palette.acc.copy(alpha = 0.14f))
            .clickable { onOpen() }
            .padding(16.dp),
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("VERSE OF THE DAY", style = TextStyle(fontSize = 10.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 2.5.sp, color = palette.acc))
                Spacer(Modifier.weight(1f))
                Text(dv.ref, style = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Bold, color = palette.acc))
            }
            Spacer(Modifier.height(8.dp))
            Text(dv.text, style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium, color = palette.ink, lineHeight = 20.sp))
            Spacer(Modifier.height(6.dp))
            Text(dv.textNe, style = TextStyle(fontSize = 13.sp, color = palette.dim, lineHeight = 19.sp))
        }
    }
}

@Composable
private fun BookGrid(label: String, books: List<BibleBook>, palette: MetroPalette, onOpen: (String, Int) -> Unit) {
    Text(label, style = TextStyle(fontSize = 10.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 2.5.sp, color = palette.dim))
    Spacer(Modifier.height(8.dp))
    books.chunked(3).forEach { row ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            row.forEach { b ->
                Box(
                    Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(BookCardBg)
                        .clickable { onOpen(b.id, 1) }
                        .padding(vertical = 10.dp, horizontal = 8.dp),
                ) {
                    Column {
                        Text(b.name, maxLines = 1, style = TextStyle(fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = palette.ink))
                        Text(
                            "${b.nepali} · ${b.chapters}",
                            maxLines = 1,
                            style = TextStyle(fontSize = 10.sp, color = palette.dim),
                        )
                    }
                }
            }
            repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun BibleReader(
    palette: MetroPalette,
    settings: SettingsStore,
    bookId: String,
    chapter: Int,
    transId: String,
    bookmarks: List<String>,
    onBack: () -> Unit,
    onChapter: (Int) -> Unit,
    onToggleBookmark: (String) -> Unit,
) {
    val book = bibleBook(bookId)
    var verses by remember(bookId, chapter, transId) { mutableStateOf<List<BibleVerse>?>(null) }
    var loading by remember(bookId, chapter, transId) { mutableStateOf(true) }
    var chapterPicker by remember { mutableStateOf(false) }

    LaunchedEffect(bookId, chapter, transId) {
        loading = true
        val v = BibleRepo.chapter(bookId, chapter, transId)
        verses = v
        loading = false
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            // top bar
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)).background(palette.sheet).clickable { onBack() }, contentAlignment = Alignment.Center) {
                    BackArrowIcon(Modifier.size(18.dp), palette.ink)
                }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        "${book?.name ?: bookId} $chapter",
                        style = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.Bold, color = palette.ink),
                    )
                    Text(
                        "${translation(transId).name} · ${book?.nepali ?: ""}",
                        style = TextStyle(fontSize = 11.sp, color = palette.dim),
                    )
                }
                Box(
                    Modifier.clip(RoundedCornerShape(50)).border(1.dp, palette.faint, RoundedCornerShape(50))
                        .clickable { chapterPicker = true }.padding(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    Text("CH", style = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Bold, color = palette.acc))
                }
            }

            // verses
            Column(
                Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp),
            ) {
                when {
                    loading -> Text(
                        "Loading…",
                        modifier = Modifier.fillMaxWidth().padding(top = 40.dp),
                        textAlign = TextAlign.Center,
                        style = TextStyle(fontSize = 13.sp, color = palette.dim),
                    )
                    verses != null && verses!!.isEmpty() -> Text(
                        "Couldn't load this chapter — check your connection and try again.",
                        modifier = Modifier.fillMaxWidth().padding(top = 40.dp),
                        textAlign = TextAlign.Center,
                        style = TextStyle(fontSize = 13.sp, color = palette.dim),
                    )
                    verses != null -> verses!!.forEach { v ->
                        val key = "$bookId:$chapter:${v.verse}"
                        val marked = key in bookmarks
                        Row(Modifier.padding(vertical = 7.dp)) {
                            Box(
                                Modifier.size(26.dp).clip(CircleShape)
                                    .background(if (marked) palette.acc else palette.sheet)
                                    .clickable { onToggleBookmark(key) },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    "${v.verse}",
                                    style = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Bold, color = if (marked) palette.bg else palette.dim),
                                )
                            }
                            Spacer(Modifier.width(10.dp))
                            Text(
                                v.text,
                                modifier = Modifier.weight(1f),
                                style = TextStyle(fontSize = 15.sp, color = palette.ink, lineHeight = 22.sp),
                            )
                        }
                    }
                }
                Spacer(Modifier.height(24.dp))
            }

            // prev / next chapter
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (chapter > 1) {
                    Box(
                        Modifier.weight(1f).height(44.dp).clip(RoundedCornerShape(12.dp))
                            .background(palette.sheet).clickable { onChapter(chapter - 1) },
                        contentAlignment = Alignment.Center,
                    ) { Text("← PREV", style = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 2.sp, color = palette.ink)) }
                } else {
                    Box(Modifier.weight(1f)) {}
                }
                if (book != null && chapter < book.chapters) {
                    Box(
                        Modifier.weight(1f).height(44.dp).clip(RoundedCornerShape(12.dp))
                            .background(palette.acc).clickable { onChapter(chapter + 1) },
                        contentAlignment = Alignment.Center,
                    ) { Text("NEXT →", style = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 2.sp, color = palette.bg)) }
                }
            }
        }

        // chapter picker
        if (chapterPicker && book != null) {
            Box(
                Modifier.fillMaxSize().background(Color(0x88000000)).clickable { chapterPicker = false },
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    Modifier.fillMaxWidth(0.86f).clip(RoundedCornerShape(18.dp)).background(palette.sheet)
                        .clickable { } // consume taps so the sheet itself doesn't dismiss
                        .padding(16.dp),
                ) {
                    Text("CHAPTERS", style = TextStyle(fontSize = 10.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 3.sp, color = palette.dim))
                    Spacer(Modifier.height(10.dp))
                    LazyVerticalGrid(columns = GridCells.Fixed(6), modifier = Modifier.height(220.dp)) {
                        items((1..book.chapters).toList()) { ch ->
                            val cur = ch == chapter
                            Box(
                                Modifier.padding(3.dp).clip(RoundedCornerShape(9.dp))
                                    .background(if (cur) palette.acc else BookCardBg)
                                    .clickable {
                                        onChapter(ch)
                                        chapterPicker = false
                                    }
                                    .padding(vertical = 9.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text("$ch", style = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Bold, color = if (cur) palette.bg else palette.ink))
                            }
                        }
                    }
                }
            }
        }
    }
}
