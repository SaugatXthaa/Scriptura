package com.scriptura.metropulse.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.scriptura.metropulse.audio.AudioStreamPlayer
import com.scriptura.metropulse.audio.createAudioStreamPlayer
import com.scriptura.metropulse.bible.BIBLE_TRANSLATIONS
import com.scriptura.metropulse.bible.BibleRepo
import com.scriptura.metropulse.bible.BibleVerse
import com.scriptura.metropulse.bible.translation
import com.scriptura.metropulse.core.BIBLE_ALL_BOOKS
import com.scriptura.metropulse.core.BIBLE_NEW_TESTAMENT
import com.scriptura.metropulse.core.BIBLE_OLD_TESTAMENT
import com.scriptura.metropulse.core.BibleBook
import com.scriptura.metropulse.core.Bookmark
import com.scriptura.metropulse.core.CrossRef
import com.scriptura.metropulse.core.CrossRefRepo
import com.scriptura.metropulse.core.ScripturaStore
import com.scriptura.metropulse.core.ScBody
import com.scriptura.metropulse.core.ScDisplay
import com.scriptura.metropulse.core.copyToClipboard
import com.scriptura.metropulse.core.shareText
import com.scriptura.metropulse.core.crossRefsFor
import com.scriptura.metropulse.core.scripturaTheme

/* Bible tab — port of the web reader (u7 + c7 audio player + WH picker):
 * top book/chapter pill, translation picker, single/side-by-side toggle,
 * chapter header, Audio Bible bar, verses with Bookmark/Copy/Share/
 * Cross Refs/Note/Highlight actions. */

private val HIGHLIGHTS = listOf(
    "yellow" to Color(0x59FDE047),
    "green" to Color(0x5986EF78),
    "blue" to Color(0x5991C8FA),
    "pink" to Color(0x59F8ADC8),
    "orange" to Color(0x59FDB277),
    "purple" to Color(0x59D0ABF5),
)

@Composable
fun BibleScreen(
    store: ScripturaStore,
    dark: Boolean,
    initialBook: BibleBook?,
    initialChapter: Int,
    initialTransId: String = "BSB",
    onTransIdChanged: (String) -> Unit = {},
) {
    scripturaTheme(dark)
    // fall back to the last position when opened without a target
    val fallbackBook = remember {
        initialBook
            ?: BIBLE_ALL_BOOKS.firstOrNull { it.id == store.getString("bible_book") }
    }
    val fallbackChapter = remember {
        if (initialBook != null) initialChapter
        else store.getString("bible_ch")?.toIntOrNull()?.coerceIn(1, 150) ?: 1
    }
    var book by remember { mutableStateOf(fallbackBook) }
    var chapter by remember { mutableIntStateOf(fallbackChapter) }
    // translation starts from the session state App holds (web: Home.jsx owns
    // the same state) and reports every change back, so the sidebar + Home
    // book lists switch to Nepali/English names together with the reader
    var transId by remember { mutableStateOf(initialTransId) }
    var trans2Id by remember { mutableStateOf("NNRV") }
    var sideBySide by remember { mutableStateOf(false) }
    // WH dropdown visibility (web: one open at a time)
    var showBooks by remember { mutableStateOf(false) }
    var showChapters by remember { mutableStateOf(false) }
    var showVerses by remember { mutableStateOf(false) }
    var showTrans by remember { mutableStateOf(false) }
    var showTrans2 by remember { mutableStateOf(false) }
    var focusVerse by remember { mutableIntStateOf(0) } // selected verse for the "v. N" button
    var verses by remember { mutableStateOf<List<BibleVerse>>(emptyList()) }
    var verses2 by remember { mutableStateOf<List<BibleVerse>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var reloadKey by remember { mutableIntStateOf(0) }
    // real cross references for the current chapter (OpenBible dataset, per-book JSON)
    var refsByVerse by remember { mutableStateOf<Map<Int, List<CrossRef>>>(emptyMap()) }
    // Settings → Font Size (web V6): the reader honours the user's choice
    val readerFontSize = store.getString("font_size")?.toIntOrNull() ?: 16
    // audio state lives at screen level so playback keeps going while the
    // LazyColumn virtualizes the Audio Bible bar away on long chapters
    val audio = remember { AudioState() }
    val audioPlayer = remember { createAudioStreamPlayer() }
    DisposableEffect(Unit) { onDispose { audioPlayer.stop() } }

    // external navigation (Home "Read Chapter") re-opens the sheet target
    LaunchedEffect(initialBook, initialChapter) {
        if (initialBook != null) {
            book = initialBook
            chapter = initialChapter
        }
    }

    // remember the last position (web keeps the sidebar selection)
    LaunchedEffect(book?.id, chapter) {
        book?.let { store.putString("bible_book", it.id) }
        store.putString("bible_ch", chapter.toString())
    }

    LaunchedEffect(book, chapter, transId, sideBySide, reloadKey) {
        val b = book ?: return@LaunchedEffect
        loading = true
        val t = transId
        val got = BibleRepo.chapter(b.id, chapter, t)
        verses = got
        if (got.isNotEmpty()) store.markChapterRead(b.id, chapter)
        if (sideBySide) verses2 = BibleRepo.chapter(b.id, chapter, trans2Id) else verses2 = emptyList()
        loading = false
        focusVerse = 0
    }

    val bk = book
    val tr = translation(transId)
    val tr2 = translation(trans2Id)
    val isNe = tr.nepali

    // cross references load independently of the chapter text — never block the reader
    LaunchedEffect(book?.id, chapter) {
        val b = book
        refsByVerse = if (b != null) CrossRefRepo.forChapter(b.id, chapter) else emptyMap()
    }

    Column(Modifier.fillMaxSize().background(scColors().background)) {
        // ── top bar (web: WH book/chapter/verse dropdowns + SBS + M2) ──────
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Book dropdown button (web WH: icon + name + chevron, bordered)
            // enlarged per user request for comfortable touch targets
            Box {
                Row(
                    Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .border(1.dp, if (showBooks) scColors().primary else scColors().border.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
                        .background(if (showBooks) scColors().primary.copy(alpha = 0.1f) else Color.Transparent)
                        .clickable {
                            showBooks = !showBooks
                            showChapters = false; showVerses = false; showTrans = false; showTrans2 = false
                        }
                        .padding(horizontal = 11.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    ScBibleIcon(Modifier.size(14.dp), scColors().mutedFg)
                    Text(
                        // web ChapterNav.jsx: current-book label follows the bible language
                        bk?.let { if (isNe) it.nepali else it.name } ?: "Book",
                        fontFamily = ScBody, fontSize = 13.5.sp, fontWeight = FontWeight.Medium,
                        color = scColors().foreground, maxLines = 1,
                        modifier = Modifier.widthIn(max = 112.dp),
                    )
                    ScChevronDown(Modifier.size(13.dp), scColors().mutedFg)
                }
                if (showBooks) {
                    DropdownPopup(onDismiss = { showBooks = false }) {
                        BooksDropdown(bk?.id, isNe) { b ->
                            showBooks = false
                            book = b
                            chapter = 1
                            // web WH: picking a book auto-opens the chapter grid
                            showChapters = b.chapters > 1
                            reloadKey++
                        }
                    }
                }
            }
            // Chapter dropdown (web: "Ch. N" — only once a book is picked)
            if (bk != null) {
                Box {
                    Row(
                        Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .border(1.dp, if (showChapters) scColors().primary else scColors().border.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
                            .background(if (showChapters) scColors().primary.copy(alpha = 0.1f) else Color.Transparent)
                            .clickable {
                                showChapters = !showChapters
                                showBooks = false; showVerses = false; showTrans = false; showTrans2 = false
                            }
                            .padding(horizontal = 11.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "Ch. $chapter",
                            fontFamily = ScBody, fontSize = 13.5.sp, fontWeight = FontWeight.Medium,
                            color = scColors().foreground,
                        )
                        ScChevronDown(Modifier.size(13.dp), scColors().mutedFg)
                    }
                    if (showChapters) {
                        DropdownPopup(onDismiss = { showChapters = false }) {
                            GridDropdown("Select Chapter", (1..bk.chapters).toList(), chapter) { c ->
                                showChapters = false
                                chapter = c
                                reloadKey++
                            }
                        }
                    }
                }
            }
            // Verse dropdown (web: "v. N" — once the chapter has verses)
            if (verses.isNotEmpty()) {
                Box {
                    Row(
                        Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .border(1.dp, if (showVerses) scColors().primary else scColors().border.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
                            .background(if (showVerses) scColors().primary.copy(alpha = 0.1f) else Color.Transparent)
                            .clickable {
                                showVerses = !showVerses
                                showBooks = false; showChapters = false; showTrans = false; showTrans2 = false
                            }
                            .padding(horizontal = 11.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            if (focusVerse > 0) "v. $focusVerse" else "Verse",
                            fontFamily = ScBody, fontSize = 13.5.sp, fontWeight = FontWeight.Medium,
                            color = scColors().foreground,
                        )
                        ScChevronDown(Modifier.size(13.dp), scColors().mutedFg)
                    }
                    if (showVerses) {
                        DropdownPopup(onDismiss = { showVerses = false }) {
                            GridDropdown("Select Verse", verses.map { it.verse }, focusVerse) { v ->
                                showVerses = false
                                focusVerse = v
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.weight(1f))
            // single / side-by-side toggle (web: ghost icon button)
            ScIconButton(
                { m2, c2 -> if (sideBySide) ScLyricsIcon(m2, c2) else ScBibleIcon(m2, c2) },
                {
                    sideBySide = !sideBySide
                    reloadKey++
                },
                tint = if (sideBySide) scColors().primary else scColors().mutedFg,
            )
            // translation dropdowns (web M2: search icon + name)
            Box {
                Row(
                    Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .border(1.dp, if (showTrans) scColors().primary else scColors().border, RoundedCornerShape(10.dp))
                        .clickable {
                            showTrans = !showTrans
                            showBooks = false; showChapters = false; showVerses = false; showTrans2 = false
                        }
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    ScSearchIcon(Modifier.size(13.dp), scColors().mutedFg)
                    Text(tr.name, fontFamily = ScBody, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = scColors().foreground)
                }
                if (showTrans) {
                    DropdownPopup(onDismiss = { showTrans = false }, endAligned = true) {
                        TranslationsDropdown(transId) {
                            transId = it
                            // keep App's session state in sync so the sidebar +
                            // Home book lists switch language with the reader
                            onTransIdChanged(it)
                            showTrans = false
                            reloadKey++
                        }
                    }
                }
            }
            if (sideBySide) {
                Box {
                    Row(
                        Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .border(1.dp, if (showTrans2) scColors().primary else scColors().border, RoundedCornerShape(10.dp))
                            .clickable {
                                showTrans2 = !showTrans2
                                showBooks = false; showChapters = false; showVerses = false; showTrans = false
                            }
                            .padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        ScSearchIcon(Modifier.size(13.dp), scColors().mutedFg)
                        Text(tr2.name, fontFamily = ScBody, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = scColors().foreground)
                    }
                    if (showTrans2) {
                        DropdownPopup(onDismiss = { showTrans2 = false }, endAligned = true) {
                            TranslationsDropdown(trans2Id) {
                                trans2Id = it
                                showTrans2 = false
                                reloadKey++
                            }
                        }
                    }
                }
            }
        }
        // breadcrumb (web: BookName bold · Chapter N · translation in accent)
        if (bk != null) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val name = if (isNe) bk.nepali else bk.name
                Text(name, fontFamily = ScBody, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = scColors().foreground)
                Text("·", fontFamily = ScBody, fontSize = 12.sp, color = scColors().mutedFg)
                Text(
                    if (isNe) "अध्याय $chapter" else "Chapter $chapter",
                    fontFamily = ScBody, fontSize = 12.sp, color = scColors().mutedFg,
                )
                Text("·", fontFamily = ScBody, fontSize = 12.sp, color = scColors().mutedFg)
                Text(tr.name, fontFamily = ScBody, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = scColors().accent)
            }
        } else {
            Text(
                "Select a book to begin",
                fontFamily = ScBody, fontSize = 12.sp, color = scColors().mutedFg,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
        }

        Box(Modifier.weight(1f)) {
            if (bk == null) {
                BibleHomeEmpty(store, onPick = { showBooks = true })
            } else {
                val listState = rememberLazyListState()
                // "v. N" jump — scroll the verse below the two header items
                LaunchedEffect(focusVerse) {
                    if (focusVerse > 0) {
                        val idx = verses.indexOfFirst { it.verse == focusVerse }
                        if (idx >= 0) listState.animateScrollToItem(idx + 2)
                    }
                }
                LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
                    // chapter header (web: text-center py-8)
                    item(key = "header") {
                        Column(
                            Modifier.fillMaxWidth().padding(vertical = 24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                (if (sideBySide) "${tr.name} · ${tr2.name}" else tr.name).uppercase(),
                                fontFamily = ScBody, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                                letterSpacing = 2.sp, color = scColors().accent,
                            )
                            Text(
                                if (isNe) bk.nepali else bk.name,
                                fontFamily = ScDisplay,
                                fontSize = 26.sp, fontWeight = FontWeight.SemiBold,
                                color = scColors().foreground,
                                modifier = Modifier.padding(top = 6.dp),
                            )
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp)) {
                                Box(Modifier.size(40.dp, 1.dp).background(scColors().border))
                                Text(
                                    if (isNe) "अध्याय $chapter" else "Chapter $chapter",
                                    fontFamily = ScDisplay, fontSize = 17.sp, color = scColors().mutedFg,
                                    modifier = Modifier.padding(horizontal = 12.dp),
                                )
                                Box(Modifier.size(40.dp, 1.dp).background(scColors().border))
                            }
                        }
                    }
                    // Audio Bible (BSB/KJV only, like the web hasAudio flag)
                    item(key = "audio") { AudioBibleBar(bk.id, chapter, transId, audio, audioPlayer) }
                    if (loading && verses.isEmpty()) {
                        item(key = "loading") {
                            Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                repeat(6) {
                                    Box(Modifier.fillMaxWidth().height(16.dp).clip(RoundedCornerShape(6.dp)).background(scColors().muted))
                                }
                            }
                        }
                    } else if (verses.isEmpty()) {
                        item(key = "empty") {
                            ScEmptyState(
                                { m2, c2 -> ScBibleIcon(m2, c2) },
                                if (isNe) "अध्याय चयन गर्नुहोस्" else "Chapter unavailable",
                                if (isNe) "पढ्न सुरु गर्न एउटा पुस्तक र अध्याय छान्नुहोस्।" else "This chapter could not be loaded — check your connection, or try another translation.",
                            )
                        }
                    } else {
                        items(verses, key = { "${transId}-${it.verse}" }) { v ->
                            VerseRow(
                                verse = v,
                                book = bk,
                                chapter = chapter,
                                translation = transId,
                                parallel = if (sideBySide) verses2.firstOrNull { it.verse == v.verse } else null,
                                parallelTransId = trans2Id,
                                remoteRefs = refsByVerse[v.verse] ?: emptyList(),
                                store = store,
                                readerFontSize = readerFontSize,
                                onNavigate = { bid, ch ->
                                    BIBLE_ALL_BOOKS.firstOrNull { it.id == bid }?.let {
                                        book = it; chapter = ch; reloadKey++
                                    }
                                },
                            )
                        }
                    }
                    item(key = "bottom") { Spacer(Modifier.height(24.dp)) }
                }
            }
        }
    }

}

/* ── empty state when no book selected (web zB) ────────────────────────── */

@Composable
private fun BibleHomeEmpty(store: ScripturaStore, onPick: () -> Unit) {
    val day = com.scriptura.metropulse.core.dayOfYearUtc()
    val v = com.scriptura.metropulse.core.DAILY_VERSES[day % com.scriptura.metropulse.core.DAILY_VERSES.size]
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(32.dp))
        Text("Holy Bible", fontFamily = ScDisplay, fontSize = 28.sp, fontWeight = FontWeight.SemiBold, color = scColors().foreground)
        Text(
            "Read the Bible in Nepali & English translations",
            fontFamily = ScBody, fontSize = 13.sp, color = scColors().mutedFg, modifier = Modifier.padding(top = 4.dp),
        )
        Spacer(Modifier.height(28.dp))
        ScCard {
            Column(Modifier.padding(20.dp)) {
                ScGoldLabel("Verse of the Day")
                Spacer(Modifier.height(10.dp))
                Text(
                    "\u201C${v.text}\u201D",
                    fontFamily = ScDisplay, fontSize = 16.sp, fontStyle = FontStyle.Italic, lineHeight = 26.sp,
                    color = scColors().foreground.copy(alpha = 0.9f),
                )
                Text("— ${v.ref} (KJV)", fontFamily = ScBody, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = scColors().mutedFg, modifier = Modifier.padding(top = 10.dp))
                Row(Modifier.fillMaxWidth().padding(vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f).height(1.dp).background(scColors().border.copy(alpha = 0.5f)))
                    Text("नेपाली", fontFamily = ScBody, fontSize = 12.sp, color = scColors().mutedFg, modifier = Modifier.padding(horizontal = 10.dp))
                    Box(Modifier.weight(1f).height(1.dp).background(scColors().border.copy(alpha = 0.5f)))
                }
                Text("\u201C${v.textNe}\u201D", fontFamily = ScBody, fontSize = 15.sp, lineHeight = 25.sp, color = scColors().foreground.copy(alpha = 0.85f))
                Text("— ${v.refNe}", fontFamily = ScBody, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = scColors().mutedFg, modifier = Modifier.padding(top = 8.dp))
            }
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(scColors().muted.copy(alpha = 0.2f))
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(Modifier.clickable { onPick() }, verticalAlignment = Alignment.CenterVertically) {
                    ScBibleIcon(Modifier.size(14.dp), scColors().mutedFg)
                    Spacer(Modifier.width(6.dp))
                    Text("Read Chapter", fontFamily = ScBody, fontSize = 12.sp, color = scColors().mutedFg)
                }
                var savedVod by remember { mutableStateOf(store.isBookmarked(v.bookId, v.chapter, v.verse)) }
                Row(
                    Modifier
                        .clickable {
                            savedVod = store.toggleBookmark(
                                com.scriptura.metropulse.core.Bookmark(v.bookId, v.chapter, v.verse, v.bookName, v.text, "BSB"),
                            )
                        }
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (savedVod) Color(0x14EF4444) else Color.Transparent)
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ScBookmarkIcon(
                        Modifier.size(14.dp),
                        if (savedVod) Color(0xFFEF4444) else scColors().mutedFg,
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(if (savedVod) "Saved" else "Save Verse", fontFamily = ScBody, fontSize = 12.sp, color = if (savedVod) Color(0xFFEF4444) else scColors().mutedFg)
                }
            }
        }
        Spacer(Modifier.height(20.dp))
        Text(
            "Select a book from the sidebar to begin reading",
            fontFamily = ScBody, fontSize = 12.sp, color = scColors().mutedFg,
        )
    }
}

/* ── Audio Bible bar (web c7) ──────────────────────────────────────────── */

private const val AUDIO_SPEEDS = "0.75,1,1.25,1.5,2"

/* Audio state hoisted to the screen so playback survives the LazyColumn
 * virtualizing the bar away on long chapters (Psalms 119 etc.). */
class AudioState {
    var url by mutableStateOf<String?>(null)
    var playing by mutableStateOf(false)
    var pos by mutableStateOf(0f)
    var dur by mutableStateOf(-1f)
    var speed by mutableStateOf(1f)
}

@Composable
private fun AudioBibleBar(bookId: String, chapter: Int, transId: String, audio: AudioState, player: AudioStreamPlayer) {
    val hasAudio = transId == "BSB" || transId == "KJV"
    if (!hasAudio) return

    val upper = com.scriptura.metropulse.core.BIBLE_BOOK_ID_UPPER[bookId] ?: return

    LaunchedEffect(bookId, chapter, transId) {
        audio.url = when (transId) {
            "BSB" -> "https://audio.bible.helloao.org/api/BSB/$upper/$chapter/audio/david.mp3"
            else -> null // KJV audio resolved lazily on first play
        }
        player.stop()
        audio.playing = false
        audio.pos = 0f
        audio.dur = -1f
    }

    LaunchedEffect(audio.playing) {
        while (audio.playing) {
            val p = player.position()
            audio.pos = p.first
            if (p.second > 0) audio.dur = p.second
            kotlinx.coroutines.delay(500)
        }
    }

    val audioUrl = audio.url
    Box(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(scColors().muted.copy(alpha = 0.3f))
            .border(1.dp, scColors().border.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
            .padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ScPlayIcon(Modifier.size(14.dp), scColors().accent)
                Spacer(Modifier.width(8.dp))
                Text("Audio Bible — ${translation(transId).name}", fontFamily = ScBody, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = scColors().foreground)
                Spacer(Modifier.weight(1f))
            }
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                    // play/pause round button
                    Box(
                        Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(scColors().primary)
                            .clickable {
                                val resolved = audioUrl
                                    ?: if (transId == "KJV") "https://audio.bible.helloao.org/api/eng_kjv/$upper/$chapter/audio/wordproject.mp3" else null
                                if (resolved != null) {
                                    if (audio.playing) {
                                        player.pause(); audio.playing = false
                                    } else {
                                        audio.url = resolved
                                        player.play(resolved); audio.playing = true
                                    }
                                }
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (audio.playing) {
                            ScPauseIcon(Modifier.size(14.dp), scColors().primaryFg)
                        } else {
                            ScPlayIcon(Modifier.size(14.dp), scColors().primaryFg)
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(fmtTime(audio.pos), fontFamily = ScBody, fontSize = 10.sp, color = scColors().mutedFg, textAlign = TextAlign.End, modifier = Modifier.width(34.dp))
                    // seekable progress bar
                    Box(
                        Modifier
                            .weight(1f)
                            .height(6.dp)
                            .clip(RoundedCornerShape(50))
                            .background(scColors().border),
                    ) {
                        val frac = if (audio.dur > 0) (audio.pos / audio.dur).coerceIn(0f, 1f) else 0f
                        Box(Modifier.fillMaxWidth(frac).height(6.dp).clip(RoundedCornerShape(50)).background(scColors().accent))
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(fmtTime(if (audio.dur > 0) audio.dur else 0f), fontFamily = ScBody, fontSize = 10.sp, color = scColors().mutedFg, modifier = Modifier.width(34.dp))
                    Spacer(Modifier.width(6.dp))
                    AUDIO_SPEEDS.split(",").forEach { s ->
                        val rate = s.toFloat()
                        val active = audio.speed == rate
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (active) scColors().primary else scColors().muted)
                                .clickable {
                                    audio.speed = rate
                                    player.setSpeed(rate)
                                }
                                .padding(horizontal = 6.dp, vertical = 3.dp),
                        ) {
                            Text(
                                if (s == "1") "1x" else "${s}x",
                                fontFamily = ScBody, fontSize = 10.sp, fontWeight = FontWeight.Medium,
                                color = if (active) scColors().primaryFg else scColors().mutedFg,
                            )
                        }
                    }
            }
        }
    }
}

private fun fmtTime(sec: Float): String {
    val s = sec.toInt().coerceAtLeast(0)
    return "${s / 60}:${(s % 60).toString().padStart(2, '0')}"
}

/* ── verse row with actions (web u7 verse loop) ────────────────────────── */

@Composable
private fun VerseRow(
    verse: BibleVerse,
    book: BibleBook,
    chapter: Int,
    translation: String,
    parallel: BibleVerse?,
    parallelTransId: String,
    remoteRefs: List<CrossRef>,
    store: ScripturaStore,
    readerFontSize: Int,
    onNavigate: (String, Int) -> Unit,
) {
    val key = "${book.id}.$chapter.${verse.verse}"
    var bookmarked by remember(key) { mutableStateOf(store.isBookmarked(book.id, chapter, verse.verse)) }
    var highlight by remember(key) { mutableStateOf(store.getHighlight(key)) }
    var showNote by remember { mutableStateOf(false) }
    var showHl by remember { mutableStateOf(false) }
    var showRefs by remember { mutableStateOf(false) }
    var copied by remember { mutableStateOf(false) }
    val note = store.bookmarkNote(book.id, chapter, verse.verse)
    val hlColor = HIGHLIGHTS.firstOrNull { it.first == highlight }?.second

    // full real dataset first (OpenBible, sorted by vote weight); the web's
    // hand-picked anchors stay as the offline fallback for verses the dataset misses
    val refs = if (remoteRefs.isNotEmpty()) remoteRefs else crossRefsFor(book.id, chapter, verse.verse)

    // reset the Copy confirmation after a beat
    LaunchedEffect(copied) {
        if (copied) {
            kotlinx.coroutines.delay(1500)
            copied = false
        }
    }

    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(
                when {
                    hlColor != null -> hlColor
                    bookmarked -> scColors().accent.copy(alpha = 0.1f)
                    else -> Color.Transparent
                },
            )
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        if (parallel != null) {
            // web: grid grid-cols-2 gap-2 — equal columns, BOTH at the reader's
            // font size (the second column must never look compact)
            Row(Modifier.fillMaxWidth()) {
                Row(Modifier.weight(1f)) {
                    Text("${verse.verse} ", fontFamily = ScBody, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = scColors().accent)
                    Text(
                        verse.text,
                        fontFamily = ScDisplay, fontSize = readerFontSize.sp, fontStyle = FontStyle.Italic, lineHeight = (readerFontSize * 27 / 16).sp,
                        color = scColors().foreground,
                    )
                }
                Box(Modifier.width(1.dp).height(30.dp).background(scColors().border.copy(alpha = 0.4f)))
                val nep2 = translation(parallelTransId).nepali
                Text(
                    parallel.text,
                    fontFamily = if (nep2) ScBody else ScDisplay,
                    fontSize = readerFontSize.sp,
                    fontStyle = if (nep2) FontStyle.Normal else FontStyle.Italic,
                    lineHeight = (readerFontSize * 27 / 16).sp,
                    color = scColors().foreground.copy(alpha = 0.92f),
                    modifier = Modifier.weight(1f).padding(start = 10.dp),
                )
            }
        } else {
            Row {
                Text("${verse.verse} ", fontFamily = ScBody, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = scColors().accent)
                val nep = translation(translation).nepali
                Text(
                    verse.text,
                    fontFamily = if (nep) ScBody else ScDisplay,
                    fontSize = readerFontSize.sp,
                    fontStyle = if (nep) FontStyle.Normal else FontStyle.Italic,
                    lineHeight = (readerFontSize * 27 / 16).sp,
                    color = scColors().foreground,
                )
            }
        }
        // action row — web: flex items-center gap-1 mt-2 flex-wrap
        Row(
            Modifier.fillMaxWidth().padding(top = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ScVerseAction(
                icon = { m, c -> ScBookmarkIcon(m, c) },
                label = if (bookmarked) "Saved" else "Bookmark",
                tint = if (bookmarked) Color(0xFFEF4444) else scColors().mutedFg,
                bg = if (bookmarked) Color(0x14EF4444) else Color.Transparent,
            ) {
                val savedNow = store.toggleBookmark(
                    Bookmark(book.id, chapter, verse.verse, book.name, verse.text, translation),
                )
                bookmarked = savedNow
            }
            ScVerseAction(
                icon = { m, c -> if (copied) ScCheckIcon(m, c) else ScCopyIcon(m, c) },
                label = "Copy",
                tint = if (copied) Color(0xFF22C55E) else scColors().mutedFg,
            ) {
                copyToClipboard("${book.name} $chapter:${verse.verse} (${translation(translation).name})\n\u201C${verse.text}\u201D")
                copied = true
            }
            ScVerseAction(
                icon = { m, c -> ScShareIcon(m, c) },
                label = "Share",
                tint = scColors().mutedFg,
            ) {
                shareText("${book.name} $chapter:${verse.verse} (${translation(translation).name})\n\u201C${verse.text}\u201D")
            }
            // web: the Cross Refs button shows on every verse (panel appears empty
            // when a verse has no refs — with the full dataset nearly all have them)
            ScVerseAction(
                icon = { m, c -> ScCrossRefIcon(m, c) },
                label = "Cross Refs",
                tint = if (showRefs) scColors().primary else scColors().mutedFg,
                bg = if (showRefs) scColors().primary.copy(alpha = 0.1f) else Color.Transparent,
            ) { showRefs = !showRefs }
            ScVerseAction(
                icon = { m, c -> ScNoteIcon(m, c) },
                label = if (note.isNotBlank()) "Note ✓" else "Note",
                tint = if (note.isNotBlank()) Color(0xFFEAB308) else scColors().mutedFg,
                bg = if (note.isNotBlank()) Color(0x14EAB308) else Color.Transparent,
            ) { showNote = !showNote }
            Box {
                ScVerseAction(
                    icon = { m, c -> ScHighlightIcon(m, c) },
                    label = "Highlight",
                    tint = if (highlight != null) scColors().primary else scColors().mutedFg,
                    bg = if (highlight != null) scColors().primary.copy(alpha = 0.1f) else Color.Transparent,
                ) { showHl = !showHl }
                if (highlight != null) {
                    val dot = HIGHLIGHTS.firstOrNull { it.first == highlight }?.second ?: scColors().primary
                    Box(Modifier.size(7.dp).clip(CircleShape).background(dot).padding(start = 2.dp))
                }
            }
        }
        if (showHl) {
            Row(
                Modifier.padding(top = 8.dp).clip(RoundedCornerShape(12.dp)).background(scColors().card).border(1.dp, scColors().border, RoundedCornerShape(12.dp)).padding(8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                HIGHLIGHTS.forEach { (id, color) ->
                    Box(
                        Modifier
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(color)
                            .border(
                                if (highlight == id) 2.dp else 1.dp,
                                if (highlight == id) scColors().primary else scColors().border,
                                CircleShape,
                            )
                            .clickable {
                                highlight = if (highlight == id) null else id
                                store.setHighlight(key, highlight)
                                showHl = false
                            },
                    )
                }
                ScIconButton({ m2, c2 -> ScCloseIcon(m2, c2) }, {
                    highlight = null
                    store.setHighlight(key, null)
                    showHl = false
                }, size = 24.dp)
            }
        }
        if (showNote) {
            Column(Modifier.padding(top = 8.dp)) {
                ScDivider()
                Text(
                    "Personal Reflection / Note",
                    fontFamily = ScBody, fontSize = 11.sp, fontWeight = FontWeight.Medium, color = scColors().mutedFg,
                    modifier = Modifier.padding(top = 8.dp, bottom = 6.dp),
                )
                NoteField(note, onDone = { showNote = false }) { store.setBookmarkNote(book.id, chapter, verse.verse, it) }
            }
        }
        if (showRefs && refs.isEmpty()) {
            Text(
                "No cross references for this verse.",
                fontFamily = ScBody, fontSize = 12.sp, color = scColors().mutedFg,
                modifier = Modifier.padding(top = 8.dp, start = 4.dp),
            )
        }
        if (showRefs && refs.isNotEmpty()) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(scColors().card)
                    .border(1.dp, scColors().border.copy(alpha = 0.4f), RoundedCornerShape(12.dp)),
            ) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .background(scColors().muted.copy(alpha = 0.4f))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ScCrossRefIcon(Modifier.size(13.dp), scColors().accent)
                    Spacer(Modifier.width(8.dp))
                    Text("Cross References (${refs.size})", fontFamily = ScBody, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = scColors().foreground)
                    Spacer(Modifier.weight(1f))
                    ScIconButton({ m2, c2 -> ScCloseIcon(m2, c2) }, { showRefs = false }, size = 22.dp)
                }
                var openRef by remember { mutableStateOf<String?>(null) }
                refs.forEach { r ->
                    val rk = "${r.bookId}.${r.chapter}.${r.verseStart}"
                    var refText by remember(rk) { mutableStateOf<String?>(null) }
                    Column(Modifier.fillMaxWidth().clickable {
                        openRef = if (openRef == rk) null else rk
                    }.padding(horizontal = 12.dp, vertical = 8.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(r.label, fontFamily = ScBody, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = scColors().primary)
                            ScChevronRight(Modifier.size(11.dp), scColors().mutedFg)
                        }
                        if (openRef == rk) {
                            LaunchedEffect(rk) {
                                refText = BibleRepo.chapter(r.bookId, r.chapter, translation)
                                    .firstOrNull { it.verse == r.verseStart }?.text
                            }
                            if (refText != null) {
                                Text(
                                    "\u201C${refText}\u201D",
                                    fontFamily = ScDisplay, fontSize = 14.sp, fontStyle = FontStyle.Italic, lineHeight = 22.sp,
                                    color = scColors().foreground.copy(alpha = 0.8f),
                                    modifier = Modifier.padding(top = 6.dp, start = 10.dp),
                                )
                            }
                        }
                    }
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        // web: "Read →" jumps to the referenced chapter
                        Text(
                            "Read →",
                            fontFamily = ScBody, fontSize = 10.sp, color = scColors().mutedFg,
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable { onNavigate(r.bookId, r.chapter) }
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                    ScDivider(alpha = 0.2f)
                }
            }
        }
    }
}

@Composable
private fun ScVerseAction(
    icon: @Composable (Modifier, Color) -> Unit,
    label: String,
    tint: Color,
    bg: Color = Color.Transparent,
    onClick: () -> Unit,
) {
    Row(
        Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(bg)
            .clickable { onClick() }
            .padding(horizontal = 8.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        icon(Modifier.size(13.dp), tint)
        Text(label, fontFamily = ScBody, fontSize = 11.sp, color = tint)
    }
}

@Composable
private fun NoteField(initial: String, onDone: () -> Unit, onSave: (String) -> Unit) {
    var text by remember { mutableStateOf(initial) }
    val focusManager = LocalFocusManager.current
    Column(Modifier.fillMaxWidth()) {
        Box(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(scColors().muted.copy(alpha = 0.4f))
                .padding(10.dp),
        ) {
            androidx.compose.foundation.text.BasicTextField(
                value = text,
                onValueChange = { text = it; onSave(it) },
                textStyle = TextStyle(fontFamily = ScBody, fontSize = 14.sp, color = scColors().foreground),
                cursorBrush = androidx.compose.ui.graphics.SolidColor(scColors().accent),
                // Done on the keyboard hides the IME instead of a newline
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = {
                    focusManager.clearFocus()
                    onDone()
                }),
                decorationBox = { inner ->
                    Box {
                        if (text.isEmpty()) Text("Write your reflection or note here...", fontFamily = ScBody, fontSize = 13.sp, color = scColors().mutedFg)
                        inner()
                    }
                },
            )
        }
        // web VerseDisplay: a ghost Done button closes the note panel
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.End) {
            Text(
                "Done",
                fontFamily = ScBody, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = scColors().mutedFg,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable {
                        focusManager.clearFocus()
                        onDone()
                    }
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            )
        }
    }
}

/* ── header dropdowns (web WH + M2) ────────────────────────────────────── */

/* Popup anchored below a header button (web: absolute top-full left-0 mt-1).
 * focusable=true makes an outside tap fire onDismissRequest. */
@Composable
private fun DropdownPopup(endAligned: Boolean = false, onDismiss: () -> Unit, content: @Composable () -> Unit) {
    Popup(
        alignment = if (endAligned) Alignment.BottomEnd else Alignment.BottomStart,
        offset = androidx.compose.ui.unit.IntOffset(0, 6),
        onDismissRequest = onDismiss,
        properties = PopupProperties(focusable = true),
    ) { content() }
}

/* Book picker (web WH): single scrollable list with OLD/NEW TESTAMENT
 * sections; rows show "Name (chapters)" and highlight the selection. */
@Composable
private fun BooksDropdown(selectedId: String?, nepaliNames: Boolean, onSelect: (BibleBook) -> Unit) {
    Column(
        Modifier
            .width(296.dp)
            .heightIn(max = 380.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(scColors().card)
            .border(1.dp, scColors().border.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
            .verticalScroll(rememberScrollState())
            .padding(vertical = 4.dp),
    ) {
        @Composable fun section(label: String, books: List<BibleBook>) {
            Text(
                // web BookSelector.jsx: section labels follow the bible language
                if (nepaliNames) label else label.uppercase(),
                fontFamily = ScBody, fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
                letterSpacing = 1.2.sp, color = scColors().mutedFg,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(scColors().muted.copy(alpha = 0.4f))
                    .padding(horizontal = 12.dp, vertical = 9.dp),
            )
            books.forEach { b ->
                val active = b.id == selectedId
                Text(
                    // web BookSelector.jsx: names follow the bible language
                    if (nepaliNames) "${b.nepali} (${b.chapters})" else "${b.name} (${b.chapters})",
                    fontFamily = ScBody,
                    fontSize = 13.5.sp,
                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                    color = if (active) scColors().primary else scColors().foreground,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (active) scColors().primary.copy(alpha = 0.1f) else Color.Transparent)
                        .clickable { onSelect(b) }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                )
            }
        }
        section(if (nepaliNames) "पुरानो नियम" else "Old Testament", BIBLE_OLD_TESTAMENT)
        section(if (nepaliNames) "नयाँ नियम" else "New Testament", BIBLE_NEW_TESTAMENT)
    }
}

/* Chapter / verse picker (web WH): 5-column grid, selected cell filled. */
@Composable
private fun GridDropdown(title: String, values: List<Int>, selected: Int, onSelect: (Int) -> Unit) {
    Column(
        Modifier
            .width(248.dp)
            .heightIn(max = 340.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(scColors().card)
            .border(1.dp, scColors().border.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
            .padding(10.dp),
    ) {
        Text(
            title.uppercase(),
            fontFamily = ScBody, fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
            letterSpacing = 1.2.sp, color = scColors().mutedFg,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
        )
        Column(Modifier.verticalScroll(rememberScrollState())) {
            values.chunked(5).forEach { rowVals ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    rowVals.forEach { v ->
                        val active = v == selected
                        Box(
                            Modifier
                                .weight(1f)
                                .height(44.dp)
                                .clip(RoundedCornerShape(9.dp))
                                .background(if (active) scColors().primary else scColors().muted.copy(alpha = 0.6f))
                                .clickable { onSelect(v) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                "$v",
                                fontFamily = ScBody, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                                color = if (active) scColors().primaryFg else scColors().foreground,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(5.dp))
            }
        }
    }
}

/* Translation picker (web M2): English group, then Nepali, with the
 * audio badge and a check on the active row. */
@Composable
private fun TranslationsDropdown(current: String, onSelect: (String) -> Unit) {
    Column(
        Modifier
            .width(256.dp)
            .heightIn(max = 360.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(scColors().card)
            .border(1.dp, scColors().border.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
            .verticalScroll(rememberScrollState())
            .padding(vertical = 4.dp),
    ) {
        val en = BIBLE_TRANSLATIONS.filter { !it.nepali }
        val ne = BIBLE_TRANSLATIONS.filter { it.nepali }
        Text(
            "English",
            fontFamily = ScBody, fontSize = 10.sp, fontWeight = FontWeight.SemiBold,
            letterSpacing = 1.2.sp, color = scColors().mutedFg,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
        )
        en.forEach { t ->
            TranslationRow(t.id, t.name, t.fullName, t.id == "BSB" || t.id == "KJV", current == t.id) { onSelect(t.id) }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(scColors().border.copy(alpha = 0.4f)).padding(vertical = 2.dp))
        Text(
            "नेपाली (Nepali)",
            fontFamily = ScBody, fontSize = 10.sp, fontWeight = FontWeight.SemiBold,
            letterSpacing = 1.2.sp, color = scColors().mutedFg,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
        )
        ne.forEach { t ->
            TranslationRow(t.id, t.name, t.fullName, false, current == t.id) { onSelect(t.id) }
        }
    }
}

@Composable
private fun TranslationRow(id: String, name: String, fullName: String, audio: Boolean, active: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { onClick() }
            .background(if (active) scColors().accent.copy(alpha = 0.15f) else Color.Transparent)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(name, fontFamily = ScBody, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = scColors().foreground)
                if (audio) {
                    Spacer(Modifier.width(6.dp))
                    Box(Modifier.clip(RoundedCornerShape(50)).background(Color(0x1422C55E)).padding(horizontal = 6.dp, vertical = 1.dp)) {
                        Text("🔊", fontFamily = ScBody, fontSize = 9.sp, color = Color(0xFF16A34A))
                    }
                }
            }
            Text(fullName, fontFamily = ScBody, fontSize = 11.sp, color = scColors().mutedFg)
        }
        if (active) Text("✓", fontFamily = ScBody, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = scColors().primary)
    }
}
