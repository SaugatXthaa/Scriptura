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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.scriptura.metropulse.core.Bookmark
import com.scriptura.metropulse.core.ScripturaStore
import com.scriptura.metropulse.core.ScBody
import com.scriptura.metropulse.core.ScDisplay
import com.scriptura.metropulse.core.scripturaTheme

/* Home overlay routes — Prayer Requests, Saved Verses (bookmarks + notes),
 * matching the web app's prayer / favorites / notes pages (Fz / BB / uH):
 * "← Home" header, then the list. */

@Composable
private fun OverlayHeader(title: String, onBack: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(scColors().background.copy(alpha = 0.9f))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            Modifier.clickable { onBack() },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ScArrowLeft(Modifier.size(18.dp), scColors().mutedFg)
            Spacer(Modifier.width(6.dp))
            Text("Home", fontFamily = ScBody, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = scColors().mutedFg)
        }
        Text(
            title,
            fontFamily = ScDisplay, fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
            color = scColors().foreground,
            modifier = Modifier.weight(1f),
            textAlign = androidx.compose.ui.text.style.TextAlign.End,
        )
    }
}

/* ── Prayer Requests ───────────────────────────────────────────────────── */

@Composable
fun PrayerScreen(store: ScripturaStore, dark: Boolean, onBack: () -> Unit) {
    scripturaTheme(dark)
    var text by remember { mutableStateOf("") }
    var requests by remember { mutableStateOf(store.prayerRequests()) }

    Column(Modifier.fillMaxSize().background(scColors().background)) {
        OverlayHeader("Prayer Requests", onBack)
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp)
                .padding(bottom = 96.dp),
        ) {
            Text("Prayer Requests", fontFamily = ScDisplay, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, color = scColors().foreground)
            Text(
                "Keep your prayer list — add what you're lifting up today.",
                fontFamily = ScBody, fontSize = 13.sp, color = scColors().mutedFg, modifier = Modifier.padding(top = 4.dp),
            )
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) {
                    ScTextField(text, { text = it }, "New prayer request…")
                }
                ScIconButton({ m2, c2 -> ScPlusIcon(m2, c2) }, {
                    if (text.isNotBlank()) {
                        store.addPrayerRequest(text.trim())
                        requests = store.prayerRequests()
                        text = ""
                    }
                }, size = 42.dp, tint = scColors().primary)
            }
            Spacer(Modifier.height(16.dp))
            if (requests.isEmpty()) {
                ScEmptyState({ m2, c2 -> ScHeartIcon(m2, c2) }, "No prayers yet", "Write your first prayer request above.")
            } else {
                requests.forEach { r ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(scColors().card)
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ScHeartIcon(Modifier.size(15.dp), Color(0xFFEF4444))
                        Spacer(Modifier.width(10.dp))
                        Text(r, fontFamily = ScBody, fontSize = 14.sp, color = scColors().foreground, modifier = Modifier.weight(1f))
                        ScIconButton({ m2, c2 -> ScCloseIcon(m2, c2) }, {
                            store.removePrayerRequest(r)
                            requests = store.prayerRequests()
                        }, size = 28.dp)
                    }
                    Spacer(Modifier.height(8.dp))
                }
            }
        }
    }
}

/* ── Saved Verses (bookmarks with notes) ───────────────────────────────── */

@Composable
fun FavoritesScreen(store: ScripturaStore, dark: Boolean, onBack: () -> Unit, onReadChapter: (String, Int) -> Unit) {
    scripturaTheme(dark)
    var bookmarks by remember { mutableStateOf(store.bookmarks()) }
    var onlyNotes by remember { mutableStateOf(false) }

    val shown = if (onlyNotes) bookmarks.filter { it.note.isNotBlank() } else bookmarks

    Column(Modifier.fillMaxSize().background(scColors().background)) {
        OverlayHeader("Saved Verses", onBack)
        Row(
            Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ScChip("All (${bookmarks.size})", !onlyNotes) { onlyNotes = false }
            ScChip("With notes (${bookmarks.count { it.note.isNotBlank() }})", onlyNotes) { onlyNotes = true }
        }
        if (shown.isEmpty()) {
            ScEmptyState({ m2, c2 -> ScBookmarkIcon(m2, c2) }, "No saved verses yet", "Tap Bookmark on any verse to keep it here.")
        } else {
            LazyColumn(Modifier.fillMaxSize().padding(horizontal = 14.dp).padding(bottom = 96.dp)) {
                items(shown, key = { "${it.bookId}.${it.chapter}.${it.verse}" }) { b ->
                    BookmarkCard(b, store, onReadChapter = { onReadChapter(b.bookId, b.chapter) }, onChanged = { bookmarks = store.bookmarks() })
                    Spacer(Modifier.height(10.dp))
                }
            }
        }
    }
}

@Composable
private fun BookmarkCard(b: Bookmark, store: ScripturaStore, onReadChapter: () -> Unit, onChanged: () -> Unit) {
    val focusManager = androidx.compose.ui.platform.LocalFocusManager.current
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(scColors().card)
            .padding(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("${b.bookName} ${b.chapter}:${b.verse}", fontFamily = ScBody, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = scColors().primary)
            Spacer(Modifier.width(8.dp))
            Text(b.translation, fontFamily = ScBody, fontSize = 11.sp, color = scColors().mutedFg)
            Spacer(Modifier.weight(1f))
            ScIconButton({ m2, c2 -> ScBibleIcon(m2, c2) }, onReadChapter, size = 26.dp, tint = scColors().mutedFg)
            ScIconButton({ m2, c2 -> ScCloseIcon(m2, c2) }, {
                store.deleteBookmark(b.bookId, b.chapter, b.verse)
                onChanged()
            }, size = 26.dp)
        }
        Text(
            "\u201C${b.text}\u201D",
            fontFamily = ScDisplay, fontSize = 15.sp, fontStyle = FontStyle.Italic, lineHeight = 24.sp,
            color = scColors().foreground.copy(alpha = 0.9f),
            modifier = Modifier.padding(top = 6.dp),
        )
        if (b.note.isNotBlank()) {
            Text(
                "Personal Reflection / Note",
                fontFamily = ScBody, fontSize = 10.sp, fontWeight = FontWeight.Medium, color = scColors().mutedFg,
                modifier = Modifier.padding(top = 10.dp, bottom = 4.dp),
            )
            Box(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(scColors().muted.copy(alpha = 0.4f))
                    .padding(10.dp),
            ) {
                androidx.compose.foundation.text.BasicTextField(
                    value = b.note,
                    onValueChange = { store.setBookmarkNote(b.bookId, b.chapter, b.verse, it); onChanged() },
                    textStyle = androidx.compose.ui.text.TextStyle(
                        fontFamily = ScBody, fontSize = 13.5.sp,
                        color = scColors().foreground,
                    ),
                    cursorBrush = androidx.compose.ui.graphics.SolidColor(scColors().accent),
                    // Done on the keyboard closes the IME instead of a newline
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                        imeAction = androidx.compose.ui.text.input.ImeAction.Done,
                    ),
                    keyboardActions = androidx.compose.foundation.text.KeyboardActions(
                        onDone = { focusManager.clearFocus() },
                    ),
                )
            }
        }
    }
}

/* ── Notes ─────────────────────────────────────────────────────────────── */

@Composable
fun NotesScreen(store: ScripturaStore, dark: Boolean, onBack: () -> Unit, onReadChapter: (String, Int) -> Unit) {
    scripturaTheme(dark)
    val noted = remember { store.bookmarks().filter { it.note.isNotBlank() } }

    Column(Modifier.fillMaxSize().background(scColors().background)) {
        OverlayHeader("Notes", onBack)
        if (noted.isEmpty()) {
            ScEmptyState({ m2, c2 -> ScNoteIcon(m2, c2) }, "No notes yet", "Open a verse, tap Note, and your reflection appears here.")
        } else {
            LazyColumn(Modifier.fillMaxSize().padding(14.dp).padding(bottom = 96.dp)) {
                items(noted, key = { "${it.bookId}.${it.chapter}.${it.verse}" }) { b ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(scColors().card)
                            .clickable { onReadChapter(b.bookId, b.chapter) }
                            .padding(14.dp),
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("${b.bookName} ${b.chapter}:${b.verse}", fontFamily = ScBody, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = scColors().primary)
                            Text(
                                b.note,
                                fontFamily = ScBody, fontSize = 14.sp, color = scColors().foreground,
                                modifier = Modifier.padding(top = 4.dp), lineHeight = 21.sp,
                            )
                        }
                        ScChevronRight(Modifier.size(15.dp), scColors().mutedFg.copy(alpha = 0.4f))
                    }
                    Spacer(Modifier.height(10.dp))
                }
            }
        }
    }
}
