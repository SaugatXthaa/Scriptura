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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.scriptura.metropulse.core.BIBLE_ALL_BOOKS
import com.scriptura.metropulse.core.BibleBook
import com.scriptura.metropulse.core.DAILY_VERSES
import com.scriptura.metropulse.core.ScripturaStore
import com.scriptura.metropulse.core.ScBody
import com.scriptura.metropulse.core.ScDisplay
import com.scriptura.metropulse.core.dayOfYearUtc
import com.scriptura.metropulse.core.scripturaTheme
import com.scriptura.metropulse.core.weekdayIndexUtc

/* Home tab — exact port of the web app's DailyHome (YB): Reading Progress,
 * Verse of the Day, Quick Access grid, Prayer Reminders, Weekly Reading Plan. */

private const val PRAYER_TIME_CHIPS = "06:00,09:00,12:00,15:00,18:00,21:00"

@Composable
fun HomeScreen(
    store: ScripturaStore,
    dark: Boolean,
    onReadChapter: (String, Int) -> Unit,
    onOpenTab: (String) -> Unit,
    onOpenGuitarTool: (String) -> Unit,
) {
    scripturaTheme(dark)
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 96.dp),
    ) {
        Box(Modifier.padding(horizontal = 16.dp)) {
            Column {
                Spacer(Modifier.height(20.dp))
                ReadingProgressSection(store, onReadChapter)
                Spacer(Modifier.height(28.dp))
                VerseOfTheDaySection(store, onReadChapter)
                Spacer(Modifier.height(28.dp))
                QuickAccessSection(store, onOpenTab, onOpenGuitarTool)
                Spacer(Modifier.height(28.dp))
                PrayerRemindersSection(store)
                Spacer(Modifier.height(28.dp))
                WeeklyPlanSection()
            }
        }
    }
}

/* ── Reading Progress (web HB) ─────────────────────────────────────────── */

@Composable
private fun ReadingProgressSection(store: ScripturaStore, onReadChapter: (String, Int) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    // Recompute on each entry so marking chapters read reflects instantly.
    val total = BIBLE_ALL_BOOKS.sumOf { it.chapters }
    val read = BIBLE_ALL_BOOKS.sumOf { store.readCount(it.id) }
    val pct = if (total == 0) 0 else (read * 100 + total / 2) / total

    var nextBook: BibleBook? = null
    var nextChapter = 0
    for (b in BIBLE_ALL_BOOKS) {
        var found = false
        for (c in 1..b.chapters) {
            if (!store.isChapterRead(b.id, c)) { nextBook = b; nextChapter = c; found = true; break }
        }
        if (found) break
    }
    val inProgress = BIBLE_ALL_BOOKS.filter { val r = store.readCount(it.id); r > 0 && r < it.chapters }

    Column {
        Row(
            Modifier.fillMaxWidth().clickable { expanded = !expanded }.padding(vertical = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ScTrendingIcon(Modifier.size(16.dp), scColors().accent)
                Spacer(Modifier.width(8.dp))
                Text("Reading Progress", fontFamily = ScDisplay, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = scColors().foreground)
            }
            Text("$pct%", fontFamily = ScBody, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = scColors().accent)
        }
        Spacer(Modifier.height(12.dp))
        ScProgressBar(pct / 100f)
        Spacer(Modifier.height(12.dp))
        Text("$read of $total chapters read", fontFamily = ScBody, fontSize = 12.sp, color = scColors().mutedFg)

        if (nextBook != null) {
            Spacer(Modifier.height(12.dp))
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(scColors().primary.copy(alpha = 0.05f))
                    .clickable { onReadChapter(nextBook.id, nextChapter) }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("NEXT CHAPTER", fontFamily = ScBody, fontSize = 11.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.8.sp, color = scColors().mutedFg)
                    Text(
                        "${nextBook.name} Chapter $nextChapter",
                        fontFamily = ScBody, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = scColors().foreground,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
                ScChevronRight(Modifier.size(16.dp), scColors().primary)
            }
        }

        if (inProgress.isNotEmpty()) {
            Spacer(Modifier.height(16.dp))
            Text("IN PROGRESS", fontFamily = ScBody, fontSize = 11.sp, fontWeight = FontWeight.Medium, letterSpacing = 0.8.sp, color = scColors().mutedFg)
            Spacer(Modifier.height(8.dp))
            val shown = if (expanded) inProgress else inProgress.take(3)
            shown.forEach { b ->
                val r = store.readCount(b.id)
                val p = r * 100 / b.chapters
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(scColors().card)
                        .clickable {
                            for (c in 1..b.chapters) {
                                if (!store.isChapterRead(b.id, c)) { onReadChapter(b.id, c); break }
                            }
                        }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(b.name, fontFamily = ScBody, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = scColors().foreground, maxLines = 1)
                            Text("$r/${b.chapters}", fontFamily = ScBody, fontSize = 10.sp, color = scColors().mutedFg)
                        }
                        Spacer(Modifier.height(6.dp))
                        Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(50)).background(scColors().muted)) {
                            Box(Modifier.fillMaxWidth(p / 100f).height(6.dp).clip(RoundedCornerShape(50)).background(scColors().accent.copy(alpha = 0.7f)))
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    ScChevronRight(Modifier.size(14.dp), scColors().mutedFg.copy(alpha = 0.6f))
                }
                Spacer(Modifier.height(8.dp))
            }
            if (inProgress.size > 3) {
                Text(
                    if (expanded) "Show less" else "Show ${inProgress.size - 3} more",
                    fontFamily = ScBody, fontSize = 12.sp, color = scColors().primary,
                    modifier = Modifier.fillMaxWidth().clickable { expanded = !expanded }.padding(vertical = 6.dp),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
            }
        }

        if (read == 0) {
            Spacer(Modifier.height(8.dp))
            Text(
                "Start reading the Bible — your progress will appear here.",
                fontFamily = ScBody, fontSize = 12.sp, color = scColors().mutedFg,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
            )
        }
    }
}

/* ── Verse of the Day (web: Home section + zB card) ────────────────────── */

@Composable
private fun VerseOfTheDaySection(store: ScripturaStore, onReadChapter: (String, Int) -> Unit) {
    val day = remember { dayOfYearUtc() }
    val v = DAILY_VERSES[day % DAILY_VERSES.size]
    var saved by remember(v.bookId) { mutableStateOf(store.isBookmarked(v.bookId, v.chapter, v.verse)) }

    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ScBibleIcon(Modifier.size(16.dp), scColors().accent)
            Spacer(Modifier.width(8.dp))
            Text("Verse of the Day", fontFamily = ScDisplay, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = scColors().foreground)
        }
        Spacer(Modifier.height(12.dp))
        ScCard {
            Column(Modifier.padding(20.dp)) {
                ScGoldLabel("Verse of the Day")
                Spacer(Modifier.height(12.dp))
                Text(
                    "\u201C${v.text}\u201D",
                    fontFamily = ScDisplay, fontSize = 16.sp, fontStyle = FontStyle.Italic, lineHeight = 26.sp,
                    color = scColors().foreground.copy(alpha = 0.9f),
                )
                Text("— ${v.ref} (KJV)", fontFamily = ScBody, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = scColors().mutedFg, modifier = Modifier.padding(top = 10.dp))
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.weight(1f).height(1.dp).background(scColors().border.copy(alpha = 0.5f)))
                    Text("नेपाली", fontFamily = ScBody, fontSize = 12.sp, color = scColors().mutedFg, modifier = Modifier.padding(horizontal = 10.dp))
                    Box(Modifier.weight(1f).height(1.dp).background(scColors().border.copy(alpha = 0.5f)))
                }
                Text(
                    "\u201C${v.textNe}\u201D",
                    fontFamily = ScBody, fontSize = 15.sp, lineHeight = 25.sp,
                    color = scColors().foreground.copy(alpha = 0.85f),
                )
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
                Row(
                    Modifier.clickable { onReadChapter(v.bookId, v.chapter) },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ScBibleIcon(Modifier.size(14.dp), scColors().mutedFg)
                    Spacer(Modifier.width(6.dp))
                    Text("Read Chapter", fontFamily = ScBody, fontSize = 12.sp, color = scColors().mutedFg)
                }
                Row(
                    Modifier
                        .clickable {
                            saved = store.toggleBookmark(
                                com.scriptura.metropulse.core.Bookmark(v.bookId, v.chapter, v.verse, v.bookName, v.text, "BSB"),
                            )
                        }
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (saved) Color(0x14EF4444) else Color.Transparent)
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ScBookmarkIcon(
                        Modifier.size(14.dp),
                        if (saved) Color(0xFFEF4444) else scColors().mutedFg,
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(if (saved) "Saved" else "Save Verse", fontFamily = ScBody, fontSize = 12.sp, color = if (saved) Color(0xFFEF4444) else scColors().mutedFg)
                }
            }
        }
    }
}

/* ── Quick Access (web: 2-col grid, 5 tiles) ───────────────────────────── */

private data class QuickTile(
    val id: String,
    val label: String,
    val color: Color,
    val icon: @Composable (Modifier, Color) -> Unit,
)

@Composable
private fun QuickAccessSection(store: ScripturaStore, onOpenTab: (String) -> Unit, onOpenGuitarTool: (String) -> Unit) {
    val tiles = listOf(
        QuickTile("prayer", "Prayer", Color(0xFF3B82F6)) { m, c -> ScHeartIcon(m, c) },
        QuickTile("favorites", "Bookmarks", Color(0xFFEF4444)) { m, c -> ScBookmarkIcon(m, c) },
        QuickTile("notes", "Notes", Color(0xFFF59E0B)) { m, c -> ScNoteIcon(m, c) },
        QuickTile("chords", "Chords Library", Color(0xFFA855F7)) { m, c -> ScGuitarIcon(m, c) },
        QuickTile("metronome", "Metronome", Color(0xFF6366F1)) { m, c -> ScClockIcon(m, c) },
    )
    val bookmarkCount = store.bookmarks().size
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ScChartIcon(Modifier.size(16.dp), scColors().accent)
            Spacer(Modifier.width(8.dp))
            Text("Quick Access", fontFamily = ScDisplay, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = scColors().foreground)
        }
        Spacer(Modifier.height(12.dp))
        tiles.chunked(2).forEach { rowTiles ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                rowTiles.forEach { t ->
                    val badge = when (t.id) {
                        "favorites" -> bookmarkCount
                        "notes" -> store.bookmarks().count { it.note.isNotBlank() }
                        else -> 0
                    }
                    Row(
                        Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(16.dp))
                            .background(scColors().card)
                            .clickable {
                                when (t.id) {
                                    "prayer" -> onOpenTab("prayer")
                                    "favorites" -> onOpenTab("favorites")
                                    "notes" -> onOpenTab("notes")
                                    "chords" -> onOpenGuitarTool("chords")
                                    "metronome" -> onOpenGuitarTool("metronome")
                                }
                            }
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(t.color.copy(alpha = 0.1f)),
                            contentAlignment = Alignment.Center,
                        ) { t.icon(Modifier.size(20.dp), t.color) }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(t.label, fontFamily = ScBody, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = scColors().foreground, maxLines = 1)
                            if (badge > 0) {
                                Text("$badge items", fontFamily = ScBody, fontSize = 11.sp, color = scColors().mutedFg)
                            }
                        }
                    }
                }
                if (rowTiles.size == 1) Spacer(Modifier.weight(1f))
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

/* ── Prayer Reminders (web YB section 3) ───────────────────────────────── */

@Composable
private fun PrayerRemindersSection(store: ScripturaStore) {
    var reminders by remember { mutableStateOf(store.prayerReminders()) }
    var time by remember { mutableStateOf("07:00") }
    var label by remember { mutableStateOf("") }

    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ScBellIcon(Modifier.size(16.dp), scColors().accent)
            Spacer(Modifier.width(8.dp))
            Text("Prayer Reminders", fontFamily = ScDisplay, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = scColors().foreground)
        }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            // time field
            Box(
                Modifier
                    .width(104.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(scColors().muted.copy(alpha = 0.4f))
                    .padding(horizontal = 12.dp, vertical = 11.dp),
            ) {
                androidx.compose.foundation.text.BasicTextField(
                    value = time,
                    onValueChange = { time = it },
                    singleLine = true,
                    textStyle = TextStyle(fontFamily = ScBody, fontSize = 14.sp, color = scColors().foreground),
                )
            }
            Box(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(scColors().muted.copy(alpha = 0.4f))
                    .padding(horizontal = 12.dp, vertical = 11.dp),
            ) {
                androidx.compose.foundation.text.BasicTextField(
                    value = label,
                    onValueChange = { label = it },
                    singleLine = true,
                    textStyle = TextStyle(fontFamily = ScBody, fontSize = 14.sp, color = scColors().foreground),
                    cursorBrush = androidx.compose.ui.graphics.SolidColor(scColors().accent),
                    decorationBox = { inner ->
                        Box { if (label.isEmpty()) Text("Label (e.g. Morning Prayer)", fontFamily = ScBody, fontSize = 14.sp, color = scColors().mutedFg); inner() }
                    },
                )
            }
            Box(
                Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(scColors().primary)
                    .clickable {
                        val t = time.trim(); if (t.isNotBlank()) {
                            reminders = (reminders + com.scriptura.metropulse.core.PrayerReminder(
                                com.scriptura.metropulse.core.epochMillis(), t, label.ifBlank { "Prayer Time" }, true,
                            )).sortedBy { it.time }
                            store.savePrayerReminders(reminders); label = ""
                        }
                    },
                contentAlignment = Alignment.Center,
            ) { ScPlusIcon(Modifier.size(18.dp), scColors().primaryFg) }
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PRAYER_TIME_CHIPS.split(",").forEach { chip ->
                val active = time == chip
                Box(
                    Modifier
                        .clip(RoundedCornerShape(50))
                        .background(if (active) scColors().primary else Color.Transparent)
                        .clickable { time = chip }
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                ) {
                    Text(
                        chip,
                        fontFamily = ScBody, fontSize = 12.sp,
                        color = if (active) scColors().primaryFg else scColors().mutedFg,
                    )
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        if (reminders.isEmpty()) {
            Column(
                Modifier.fillMaxWidth().padding(vertical = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                ScBellIcon(Modifier.size(32.dp), scColors().mutedFg.copy(alpha = 0.3f))
                Text("No reminders set yet", fontFamily = ScBody, fontSize = 13.sp, color = scColors().mutedFg, modifier = Modifier.padding(top = 8.dp))
            }
        } else {
            reminders.forEach { r ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(scColors().card)
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(r.time, fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = scColors().foreground, modifier = Modifier.width(64.dp))
                    Text(r.label, fontFamily = ScBody, fontSize = 14.sp, color = scColors().foreground.copy(alpha = 0.8f), modifier = Modifier.weight(1f))
                    ScIconButton(
                        { m2, c2 -> if (r.enabled) ScBellIcon(m2, c2) else ScBellOffIcon(m2, c2) },
                        {
                            reminders = reminders.map { if (it.id == r.id) it.copy(enabled = !it.enabled) else it }
                            store.savePrayerReminders(reminders)
                        },
                        size = 32.dp,
                        tint = if (r.enabled) scColors().accent else scColors().mutedFg,
                    )
                    ScIconButton({ m2, c2 -> ScCloseIcon(m2, c2) }, {
                        reminders = reminders.filter { it.id != r.id }
                        store.savePrayerReminders(reminders)
                    }, size = 32.dp)
                }
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}

/* ── Weekly Reading Plan (web YB section 4) ────────────────────────────── */

@Composable
private fun WeeklyPlanSection() {
    val days = listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat")
    val today = remember { weekdayIndexUtc() }
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ScBookmarkIcon(Modifier.size(16.dp), scColors().accent)
            Spacer(Modifier.width(8.dp))
            Text("Weekly Reading Plan", fontFamily = ScDisplay, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = scColors().foreground)
        }
        Spacer(Modifier.height(12.dp))
        days.forEachIndexed { i, d ->
            val v = DAILY_VERSES[i % DAILY_VERSES.size]
            val isToday = i == today
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (isToday) scColors().primary.copy(alpha = 0.05f) else scColors().card.copy(alpha = 0.5f))
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(d, fontFamily = ScBody, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = if (isToday) scColors().primary else scColors().mutedFg, modifier = Modifier.width(32.dp))
                Text(
                    "\u201C${v.text.take(60)}\u2026\u201D",
                    fontFamily = ScBody, fontSize = 12.sp, color = scColors().foreground.copy(alpha = 0.7f),
                    maxLines = 1, modifier = Modifier.weight(1f),
                )
                Text(v.ref, fontFamily = ScBody, fontSize = 10.sp, color = scColors().mutedFg)
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}
