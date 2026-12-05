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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
    var transId by remember { mutableStateOf("BSB") }
    var trans2Id by remember { mutableStateOf("NNRV") }
    var sideBySide by remember { mutableStateOf(false) }
    var showBooks by remember { mutableStateOf(false) }
    var showTrans by remember { mutableStateOf(false) }
    var verses by remember { mutableStateOf<List<BibleVerse>>(emptyList()) }
    var verses2 by remember { mutableStateOf<List<BibleVerse>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var reloadKey by remember { mutableIntStateOf(0) }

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
    }

    val bk = book
    val tr = translation(transId)
    val tr2 = translation(trans2Id)
    val isNe = tr.nepali

    Column(Modifier.fillMaxSize().background(scColors().background)) {
        // ── top bar (web: sticky header) ──────────────────────────────────
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(scColors().muted.copy(alpha = 0.4f))
                    .clickable { showBooks = true }
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                ScBibleIcon(Modifier.size(14.dp), scColors().mutedFg)
                Text(
                    if (bk != null) "${bk.name} $chapter" else "Select book",
                    fontFamily = ScBody, fontSize = 13.sp, fontWeight = FontWeight.Medium,
                    color = scColors().foreground, maxLines = 1,
                )
                ScChevronDown(Modifier.size(12.dp), scColors().mutedFg)
            }
            Spacer(Modifier.weight(1f))
            // single / side-by-side toggle
            ScIconButton(
                { m2, c2 -> if (sideBySide) ScLyricsIcon(m2, c2) else ScBibleIcon(m2, c2) },
                {
                    sideBySide = !sideBySide
                    reloadKey++
                },
                tint = if (sideBySide) scColors().primary else scColors().mutedFg,
            )
            // translation button
            Row(
                Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .border(1.dp, scColors().border, RoundedCornerShape(10.dp))
                    .clickable { showTrans = true }
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                ScSearchIcon(Modifier.size(13.dp), scColors().mutedFg)
                Text(tr.name, fontFamily = ScBody, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = scColors().foreground)
            }
        }
        // breadcrumb (web: px-4 pb-2 text-xs muted)
        Text(
            if (bk != null) {
                val name = if (isNe) bk.nepali else bk.name
                "$name · ${if (isNe) "अध्याय $chapter" else "Chapter $chapter"} · ${tr.name}"
            } else "Select a book to begin",
            fontFamily = ScBody, fontSize = 12.sp, color = scColors().mutedFg,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
        )

        Box(Modifier.weight(1f)) {
            if (bk == null) {
                BibleHomeEmpty(store, onPick = { showBooks = true })
            } else {
                Column(
                    Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(bottom = 24.dp),
                ) {
                    // chapter header (web: text-center py-8)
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
                    // Audio Bible (BSB/KJV only, like the web hasAudio flag)
                    AudioBibleBar(bk.id, chapter, transId)
                    if (loading && verses.isEmpty()) {
                        Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            repeat(6) {
                                Box(Modifier.fillMaxWidth().height(16.dp).clip(RoundedCornerShape(6.dp)).background(scColors().muted))
                            }
                        }
                    } else if (verses.isEmpty()) {
                        ScEmptyState(
                            { m2, c2 -> ScBibleIcon(m2, c2) },
                            if (isNe) "अध्याय चयन गर्नुहोस्" else "Chapter unavailable",
                            if (isNe) "पढ्न सुरु गर्न एउटा पुस्तक र अध्याय छान्नुहोस्।" else "This chapter could not be loaded — check your connection, or try another translation.",
                        )
                    } else {
                        Column(Modifier.padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            verses.forEach { v ->
                                VerseRow(
                                    verse = v,
                                    book = bk,
                                    chapter = chapter,
                                    translation = transId,
                                    parallel = if (sideBySide) verses2.firstOrNull { it.verse == v.verse } else null,
                                    store = store,
                                    onNavigate = { bid, ch ->
                                        BIBLE_ALL_BOOKS.firstOrNull { it.id == bid }?.let {
                                            book = it; chapter = ch; reloadKey++
                                        }
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showBooks) {
        BooksSheet(book?.id, onSelect = { b, ch ->
            book = b; chapter = ch; showBooks = false; reloadKey++
        }, onDismiss = { showBooks = false })
    }
    if (showTrans) {
        TranslationsSheet(transId, onSelect = {
            transId = it; showTrans = false; reloadKey++
        }, onDismiss = { showTrans = false })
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
            }
        }
        Spacer(Modifier.height(20.dp))
        Text(
            "Select a book to begin reading",
            fontFamily = ScBody, fontSize = 12.sp, color = scColors().mutedFg,
        )
    }
}

/* ── Audio Bible bar (web c7) ──────────────────────────────────────────── */

private const val AUDIO_SPEEDS = "0.75,1,1.25,1.5,2"

@Composable
private fun AudioBibleBar(bookId: String, chapter: Int, transId: String) {
    val hasAudio = transId == "BSB" || transId == "KJV"
    if (!hasAudio) return
    val player = remember { createAudioStreamPlayer() }
    var playing by remember { mutableStateOf(false) }
    var pos by remember { mutableStateOf(0f) }
    var dur by remember { mutableStateOf(-1f) }
    var speed by remember { mutableStateOf(1f) }
    var url by remember { mutableStateOf<String?>(null) }
    var loadingAudio by remember { mutableStateOf(true) }

    val upper = com.scriptura.metropulse.core.BIBLE_BOOK_ID_UPPER[bookId] ?: return

    LaunchedEffect(bookId, chapter, transId) {
        url = when (transId) {
            "BSB" -> "https://audio.bible.helloao.org/api/BSB/$upper/$chapter/audio/david.mp3"
            else -> null // KJV audio resolved lazily on first play
        }
        loadingAudio = false
        player.stop()
        playing = false
        pos = 0f
        dur = -1f
    }
    DisposableEffect(Unit) { onDispose { player.stop() } }

    LaunchedEffect(playing) {
        while (playing) {
            val p = player.position()
            pos = p.first
            if (p.second > 0) dur = p.second
            kotlinx.coroutines.delay(500)
        }
    }

    val audioUrl = url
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
                                    if (playing) {
                                        player.pause(); playing = false
                                    } else {
                                        url = resolved
                                        player.play(resolved); playing = true
                                    }
                                }
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (playing) {
                            ScPauseIcon(Modifier.size(14.dp), scColors().primaryFg)
                        } else {
                            ScPlayIcon(Modifier.size(14.dp), scColors().primaryFg)
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(fmtTime(pos), fontFamily = ScBody, fontSize = 10.sp, color = scColors().mutedFg, textAlign = TextAlign.End, modifier = Modifier.width(34.dp))
                    // seekable progress bar
                    Box(
                        Modifier
                            .weight(1f)
                            .height(6.dp)
                            .clip(RoundedCornerShape(50))
                            .background(scColors().border),
                    ) {
                        val frac = if (dur > 0) (pos / dur).coerceIn(0f, 1f) else 0f
                        Box(Modifier.fillMaxWidth(frac).height(6.dp).clip(RoundedCornerShape(50)).background(scColors().accent))
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(fmtTime(if (dur > 0) dur else 0f), fontFamily = ScBody, fontSize = 10.sp, color = scColors().mutedFg, modifier = Modifier.width(34.dp))
                    Spacer(Modifier.width(6.dp))
                    AUDIO_SPEEDS.split(",").forEach { s ->
                        val rate = s.toFloat()
                        val active = speed == rate
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (active) scColors().primary else scColors().muted)
                                .clickable {
                                    speed = rate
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
    store: ScripturaStore,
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

    val refs = remember(key) { crossRefsFor(book.id, chapter, verse.verse) }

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
            Row(Modifier.fillMaxWidth()) {
                Row(Modifier.weight(1f)) {
                    Text("${verse.verse} ", fontFamily = ScBody, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = scColors().accent)
                    Text(
                        verse.text,
                        fontFamily = ScDisplay, fontSize = 16.sp, fontStyle = FontStyle.Italic, lineHeight = 27.sp,
                        color = scColors().foreground,
                    )
                }
                Box(Modifier.width(1.dp).height(24.dp).background(scColors().border))
                Text(
                    parallel.text,
                    fontFamily = ScBody, fontSize = 15.sp, lineHeight = 26.sp,
                    color = scColors().foreground.copy(alpha = 0.85f),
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
                    fontSize = 16.sp,
                    fontStyle = if (nep) FontStyle.Normal else FontStyle.Italic,
                    lineHeight = 27.sp,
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
            if (refs.isNotEmpty()) {
                ScVerseAction(
                    icon = { m, c -> ScCrossRefIcon(m, c) },
                    label = "Cross Refs",
                    tint = if (showRefs) scColors().primary else scColors().mutedFg,
                    bg = if (showRefs) scColors().primary.copy(alpha = 0.1f) else Color.Transparent,
                ) { showRefs = !showRefs }
            }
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
                NoteField(note) { store.setBookmarkNote(book.id, chapter, verse.verse, it) }
            }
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
private fun NoteField(initial: String, onSave: (String) -> Unit) {
    var text by remember { mutableStateOf(initial) }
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
            decorationBox = { inner ->
                Box {
                    if (text.isEmpty()) Text("Write your reflection or note here...", fontFamily = ScBody, fontSize = 13.sp, color = scColors().mutedFg)
                    inner()
                }
            },
        )
    }
}

/* ── books + chapters sheet (web S8) ───────────────────────────────────── */

@Composable
private fun BooksSheet(selectedId: String?, onSelect: (BibleBook, Int) -> Unit, onDismiss: () -> Unit) {
    var book by remember { mutableStateOf(selectedId) }
    var section by remember { mutableStateOf("ot") }
    ScSheet(open = true, onDismiss = onDismiss, title = "Bible") {
        Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ScChip("Old Testament", section == "ot") { section = "ot" }
            ScChip("New Testament", section == "nt") { section = "nt" }
        }
        Spacer(Modifier.height(10.dp))
        val list = if (section == "ot") BIBLE_OLD_TESTAMENT else BIBLE_NEW_TESTAMENT
        Column(Modifier.height(440.dp)) {
            LazyColumn {
                items(list, key = { it.id }) { b ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable {
                                book = b.id
                            }
                            .background(if (book == b.id) scColors().primary.copy(alpha = 0.08f) else Color.Transparent)
                            .padding(horizontal = 20.dp, vertical = 11.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(b.name, fontFamily = ScBody, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = scColors().foreground)
                            Spacer(Modifier.width(8.dp))
                            Text(b.nepali, fontFamily = ScBody, fontSize = 12.sp, color = scColors().mutedFg)
                        }
                        Text("${b.chapters}", fontFamily = ScBody, fontSize = 12.sp, color = scColors().mutedFg)
                    }
                    ScDivider(alpha = 0.3f)
                }
            }
            if (book != null) {
                val b = BIBLE_ALL_BOOKS.first { it.id == book }
                Row(
                    Modifier.fillMaxWidth().background(scColors().card).padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Text(
                        "${b.name} — select chapter",
                        fontFamily = ScBody, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = scColors().primary,
                    )
                }
                LazyVerticalGrid(columns = GridCells.Fixed(6), modifier = Modifier.height(180.dp)) {
                    items((1..b.chapters).toList()) { ch ->
                        Box(
                            Modifier
                                .padding(3.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(scColors().muted)
                                .clickable { onSelect(b, ch) }
                                .padding(vertical = 9.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("$ch", fontFamily = ScBody, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = scColors().foreground)
                        }
                    }
                }
            }
        }
    }
}

/* ── translations sheet (web M2 dropdown) ──────────────────────────────── */

@Composable
private fun TranslationsSheet(current: String, onSelect: (String) -> Unit, onDismiss: () -> Unit) {
    ScSheet(open = true, onDismiss = onDismiss, title = "Translation") {
        Column(Modifier.padding(horizontal = 16.dp).height(430.dp)) {
            LazyColumn {
                val en = BIBLE_TRANSLATIONS.filter { !it.nepali }
                val ne = BIBLE_TRANSLATIONS.filter { it.nepali }
                item {
                    Text("English", fontFamily = ScBody, fontSize = 12.sp, color = scColors().mutedFg, modifier = Modifier.padding(vertical = 6.dp))
                }
                items(en, key = { it.id }) { t ->
                    TranslationRow(t.id, t.name, t.fullName, t.id == "BSB" || t.id == "KJV", current == t.id) { onSelect(t.id) }
                    ScDivider(alpha = 0.3f)
                }
                item {
                    Text("नेपाली (Nepali)", fontFamily = ScBody, fontSize = 12.sp, color = scColors().mutedFg, modifier = Modifier.padding(top = 10.dp, bottom = 6.dp))
                }
                items(ne, key = { it.id }) { t ->
                    TranslationRow(t.id, t.name, t.fullName, false, current == t.id) { onSelect(t.id) }
                    ScDivider(alpha = 0.3f)
                }
            }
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
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(name, fontFamily = ScBody, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = scColors().foreground)
                if (audio) {
                    Spacer(Modifier.width(6.dp))
                    Box(Modifier.clip(RoundedCornerShape(50)).background(Color(0x1422C55E)).padding(horizontal = 6.dp, vertical = 1.dp)) {
                        Text("🔊", fontFamily = ScBody, fontSize = 9.sp, color = Color(0xFF16A34A))
                    }
                }
            }
            Text(fullName, fontFamily = ScBody, fontSize = 12.sp, color = scColors().mutedFg)
        }
        if (active) Text("✓", fontFamily = ScBody, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = scColors().primary)
    }
}
