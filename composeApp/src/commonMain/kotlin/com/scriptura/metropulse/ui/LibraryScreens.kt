package com.scriptura.metropulse.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.BaselineShift
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.scriptura.metropulse.core.Bookmark
import com.scriptura.metropulse.core.MyNote
import com.scriptura.metropulse.core.RichStyle
import com.scriptura.metropulse.core.ScripturaStore
import com.scriptura.metropulse.core.ScBody
import com.scriptura.metropulse.core.ScDisplay
import com.scriptura.metropulse.core.epochMillis
import com.scriptura.metropulse.core.noteDateDay
import com.scriptura.metropulse.core.noteDateDayShort
import com.scriptura.metropulse.core.noteDateTimeFull
import com.scriptura.metropulse.core.parseRichNote
import com.scriptura.metropulse.core.richNotePlain
import com.scriptura.metropulse.core.scripturaTheme
import com.scriptura.metropulse.core.toggleRichTag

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

/* ── Notes ───────────────────────────────────────────────────────────────
 * The reference app's Notes page (IMG_6264 / IMG_6265): a searchable list of
 * free-standing notes — title, body preview, date chip — a floating new-note
 * button, and a full editor (Title + note body + Cancel/Save). On top of the
 * reference we add what was asked: a note can hold ANOTHER NOTE inside it
 * (nested, any depth, "Add note inside"), and every note is stamped with its
 * date AND day ("Dec 9, 2026 · Tuesday"). The Bible reader's verse notes
 * stay listed underneath, read-only, exactly like the web NotesPage. */

/* ── rich-note rendering (the reference app's B I U S̶ x² x₂ toolbar) ────── */

/** The SpanStyle each rich-note tag renders with. Superscript/subscript also
 *  shrink (em units resolve against the surrounding text size). */
private fun RichStyle.noteSpanStyle(): SpanStyle = when (this) {
    RichStyle.BOLD -> SpanStyle(fontWeight = FontWeight.Bold)
    RichStyle.ITALIC -> SpanStyle(fontStyle = FontStyle.Italic)
    RichStyle.UNDERLINE -> SpanStyle(textDecoration = TextDecoration.Underline)
    RichStyle.STRIKE -> SpanStyle(textDecoration = TextDecoration.LineThrough)
    RichStyle.SUP -> SpanStyle(baselineShift = BaselineShift.Superscript, fontSize = 0.72.em)
    RichStyle.SUB -> SpanStyle(baselineShift = BaselineShift.Subscript, fontSize = 0.72.em)
}

/** Builds the styled AnnotatedString of a stored rich-note body. */
private fun richNoteAnnotated(raw: String): AnnotatedString {
    val p = parseRichNote(raw)
    val b = AnnotatedString.Builder()
    b.append(p.plain)
    p.spans.forEach { s -> b.addStyle(s.style.noteSpanStyle(), s.start, s.end) }
    return b.toAnnotatedString()
}

/** WYSIWYG note editor transformation: the tags never render — the enclosed
 *  text is styled instead — and the caret/selection offsets map through the
 *  tag-skipped positions so editing behaves exactly like plain typing. */
private val richNoteTransformation = VisualTransformation { text ->
    val p = parseRichNote(text.text)
    val annotated = richNoteAnnotated(text.text)
    TransformedText(annotated, RichOffsetMap(p.offsetMap))
}

/** [androidx.compose.ui.text.input.OffsetMapping] over the parser's
 *  monotonic original→visual offset table (one entry per kept character,
 *  plus the end sentinel). Both directions walk the table — note bodies are
 *  small, and the table is strictly monotonic, so the nearest-left entry is
 *  exact for every position the editor can hand us. */
private class RichOffsetMap(val table: List<Pair<Int, Int>>) : OffsetMapping {
    override fun originalToTransformed(offset: Int): Int {
        var acc = table.firstOrNull()?.second ?: 0
        for ((o, v) in table) {
            if (o <= offset) acc = v else break
        }
        return acc
    }

    override fun transformedToOriginal(offset: Int): Int {
        var acc = table.firstOrNull()?.first ?: 0
        for ((o, v) in table) {
            if (v <= offset) acc = o else break
        }
        return acc
    }
}

/* The reference notes editor's formatting bar — B · I · U · S̶ · x² · x₂, one
 * row of chips above the note body. Each chip wraps the editor's current
 * selection in its rich tag (toggleRichTag); the field renders the result
 * WYSIWYG so the styles appear as soon as the chip is tapped. */
@Composable
private fun RichFormatBar(active: Set<RichStyle>, onToggle: (RichStyle) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 8.dp),
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RichStyle.entries.forEachIndexed { idx, st ->
            // the reference toolbar separates the B I U S̶ group from the
            // x² x₂ script group with a thin divider
            if (idx == 4) {
                Box(
                    Modifier
                        .padding(horizontal = 5.dp)
                        .size(1.dp, 18.dp)
                        .background(scColors().border),
                )
            }
            val on = st in active
            Box(
                Modifier
                    .clip(RoundedCornerShape(9.dp))
                    .background(if (on) scColors().primary.copy(alpha = 0.14f) else Color.Transparent)
                    .clickable { onToggle(st) }
                    .padding(horizontal = 11.dp, vertical = 6.dp),
            ) {
                when (st) {
                    RichStyle.BOLD -> Text(
                        "B", fontFamily = ScBody, fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (on) scColors().primary else scColors().mutedFg,
                    )
                    RichStyle.ITALIC -> Text(
                        "I", fontFamily = ScBody, fontSize = 14.sp,
                        fontStyle = FontStyle.Italic,
                        color = if (on) scColors().primary else scColors().mutedFg,
                    )
                    RichStyle.UNDERLINE -> Text(
                        "U", fontFamily = ScBody, fontSize = 14.sp,
                        textDecoration = TextDecoration.Underline,
                        color = if (on) scColors().primary else scColors().mutedFg,
                    )
                    RichStyle.STRIKE -> Text(
                        "S", fontFamily = ScBody, fontSize = 14.sp,
                        textDecoration = TextDecoration.LineThrough,
                        color = if (on) scColors().primary else scColors().mutedFg,
                    )
                    RichStyle.SUP -> androidx.compose.foundation.layout.Row(verticalAlignment = Alignment.Bottom) {
                        Text("x", fontFamily = ScBody, fontSize = 12.sp, color = if (on) scColors().primary else scColors().mutedFg)
                        Text(
                            "2", fontFamily = ScBody, fontSize = 9.sp,
                            color = if (on) scColors().primary else scColors().mutedFg,
                            style = androidx.compose.ui.text.TextStyle(baselineShift = BaselineShift.Superscript),
                        )
                    }
                    RichStyle.SUB -> androidx.compose.foundation.layout.Row(verticalAlignment = Alignment.Top) {
                        Text("x", fontFamily = ScBody, fontSize = 12.sp, color = if (on) scColors().primary else scColors().mutedFg)
                        Text(
                            "2", fontFamily = ScBody, fontSize = 9.sp,
                            color = if (on) scColors().primary else scColors().mutedFg,
                            style = androidx.compose.ui.text.TextStyle(baselineShift = BaselineShift.Subscript),
                        )
                    }
                }
            }
        }
    }
}

/* Styles covering the editor's current selection — the toolbar highlights the
 * chips of the style the caret is typing in (the reference shows the B chip
 * lit while bold text is being typed). Selection is mapped raw→plain through
 * the parser's offset table so hidden tags never confuse the highlight. */
private fun richActiveStyles(raw: String, selStart: Int, selEnd: Int): Set<RichStyle> {
    val p = parseRichNote(raw)
    fun toVis(o: Int): Int {
        var acc = p.offsetMap.firstOrNull()?.second ?: 0
        for ((ro, vo) in p.offsetMap) {
            if (ro <= o) acc = vo else break
        }
        return acc
    }
    val a = minOf(toVis(selStart), toVis(selEnd))
    val b = maxOf(toVis(selStart), toVis(selEnd))
    return p.spans.filter { it.start < b && it.end > a }.map { it.style }.toSet()
}

/* Editor target: noteId == null → a NEW note (inside parentId when nesting);
 * otherwise the saved note being edited. readOnly = the note is OPEN (viewing
 * mode) — the exact same layout as the editor, fields not editable (user:
 * "make the same note layout for creating notes and saved note layout. And
 * when pressed open the note."). */
private data class NotesEditorTarget(val noteId: String?, val parentId: String?, val readOnly: Boolean = false)

@Composable
fun NotesScreen(store: ScripturaStore, dark: Boolean, onBack: () -> Unit, onReadChapter: (String, Int) -> Unit) {
    scripturaTheme(dark)
    var notes by remember { mutableStateOf(store.myNotes()) }
    var query by remember { mutableStateOf("") }
    // parents whose nested notes are visible
    var expanded by remember { mutableStateOf(setOf<String>()) }
    // editor stack — top entry is on screen; a child editor pops back to the
    // note that holds it
    val editorStack = remember { mutableStateListOf<NotesEditorTarget>() }
    var justSaved by remember { mutableStateOf(false) }
    // saved-note context menu (three-dot / long-press → Read · Edit · Delete)
    var menuNote by remember { mutableStateOf<MyNote?>(null) }

    fun refresh() { notes = store.myNotes() }

    /* ── editor view (stack top) ── */
    if (editorStack.isNotEmpty()) {
        val target = editorStack.last()
        NoteEditorView(
            store = store,
            target = target,
            children = notes.filter { it.parentId == target.noteId }.sortedByDescending { it.updatedAt },
            onClose = {
                editorStack.removeAt(editorStack.lastIndex)
                refresh()
            },
            onSaved = { id ->
                val last = editorStack.lastIndex
                if (editorStack[last].noteId == null) editorStack[last] = editorStack[last].copy(noteId = id)
                justSaved = true
                refresh()
            },
            onOpenNote = { id -> editorStack.add(NotesEditorTarget(id, null, readOnly = true)) },
            onCreateChild = { parentId -> editorStack.add(NotesEditorTarget(null, parentId)) },
            onEditRequest = {
                val i = editorStack.lastIndex
                editorStack[i] = editorStack[i].copy(readOnly = false)
            },
            onDelete = {
                store.deleteMyNote(target.noteId ?: return@NoteEditorView)
                editorStack.removeAt(editorStack.lastIndex)
                refresh()
            },
        )
        return
    }

    /* ── list view ── */
    val roots = notes
        .filter { it.parentId == null }
        .sortedByDescending { it.updatedAt }
    val q = query.trim().lowercase()
    val shown = if (q.isEmpty()) roots else roots.filter { r ->
        subtreeMatches(r, notes, q)
    }
    val verseNotes = remember(notes.size) { store.bookmarks().filter { it.note.isNotBlank() } }

    /* Box root so the floating + button and the toast can pin to the bottom
     * edges over the scrolling list (Column align only knows Horizontal). */
    Box(Modifier.fillMaxSize().background(scColors().background)) {
        Column(Modifier.fillMaxSize()) {
            OverlayHeader("Notes", onBack)
        if (notes.isNotEmpty()) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
                    .height(42.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(scColors().muted.copy(alpha = 0.4f))
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ScSearchIcon(Modifier.size(16.dp), scColors().mutedFg)
                Spacer(Modifier.width(8.dp))
                androidx.compose.foundation.text.BasicTextField(
                    value = query,
                    onValueChange = { query = it },
                    singleLine = true,
                    textStyle = androidx.compose.ui.text.TextStyle(
                        fontFamily = ScBody, fontSize = 14.sp, color = scColors().foreground,
                    ),
                    cursorBrush = androidx.compose.ui.graphics.SolidColor(scColors().accent),
                    modifier = Modifier.weight(1f),
                    decorationBox = { inner ->
                        Box {
                            if (query.isEmpty()) {
                                Text("Search", fontFamily = ScBody, fontSize = 14.sp, color = scColors().mutedFg)
                            }
                            inner()
                        }
                    },
                )
                if (query.isNotEmpty()) {
                    ScIconButton({ m2, c2 -> ScCloseIcon(m2, c2) }, { query = "" }, size = 24.dp)
                }
            }
        }
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp)
                .padding(bottom = 132.dp),
        ) {
            if (shown.isEmpty()) {
                ScEmptyState(
                    { m2, c2 -> ScNoteIcon(m2, c2) },
                    if (notes.isEmpty()) "No notes yet" else "No notes match your search",
                    if (notes.isEmpty())
                        "Tap + to write your first note. Notes are saved on your phone — they work offline."
                    else "Try another word, or create a note inside a note.",
                )
            } else {
                /* two-column GRID of note cards — the reference Notes screen
                 * lays the cards out side by side (search above, red + FAB
                 * bottom-right, ⋮ menu on every card). Expanded children of a
                 * nested note still render full-width beneath their parent
                 * card, so no note can ever be lost from view. */
                var i = 0
                while (i < shown.size) {
                    val root = shown[i]
                    if (root.id in expanded) {
                        // expanded parent renders full-width, with its children
                        NoteCardRow(
                            note = root,
                            depth = 0,
                            notes = notes,
                            expandedSet = expanded,
                            onToggle = { id ->
                                expanded = if (id in expanded) expanded - id else expanded + id
                            },
                            onOpen = { id -> editorStack.add(NotesEditorTarget(id, null, readOnly = true)) },
                            onMenu = { menuNote = it },
                        )
                        Spacer(Modifier.height(10.dp))
                        i++
                    } else {
                        val root2 = shown.getOrNull(i + 1)?.takeIf { it.id !in expanded }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Box(Modifier.weight(1f)) {
                                NoteCardRow(
                                    note = root,
                                    depth = 0,
                                    notes = notes,
                                    expandedSet = expanded,
                                    onToggle = { id ->
                                        expanded = if (id in expanded) expanded - id else expanded + id
                                    },
                                    onOpen = { id -> editorStack.add(NotesEditorTarget(id, null, readOnly = true)) },
                                    onMenu = { menuNote = it },
                                )
                            }
                            Box(Modifier.weight(1f)) {
                                if (root2 != null) {
                                    NoteCardRow(
                                        note = root2,
                                        depth = 0,
                                        notes = notes,
                                        expandedSet = expanded,
                                        onToggle = { id ->
                                            expanded = if (id in expanded) expanded - id else expanded + id
                                        },
                                        onOpen = { id -> editorStack.add(NotesEditorTarget(id, null, readOnly = true)) },
                                        onMenu = { menuNote = it },
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        i += if (root2 != null) 2 else 1
                    }
                }
            }

            /* Verse notes — read-only, written from the Bible reader (web NotesPage) */
            if (verseNotes.isNotEmpty()) {
                Spacer(Modifier.height(14.dp))
                ScGoldLabel("Verse notes")
                Spacer(Modifier.height(8.dp))
                verseNotes.forEach { b ->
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
                                maxLines = 3,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                            )
                        }
                        ScChevronRight(Modifier.size(15.dp), scColors().mutedFg.copy(alpha = 0.4f))
                    }
                    Spacer(Modifier.height(10.dp))
                }
            }
        }
        }

        /* floating new-note button (reference: red round + FAB) — Box scope,
         * pinned to the bottom-end over the list */
        Box(
            Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 20.dp, bottom = 96.dp)
                .size(56.dp)
                .shadow(8.dp, RoundedCornerShape(50))
                .clip(RoundedCornerShape(50))
                .background(scColors().primary)
                .clickable { editorStack.add(NotesEditorTarget(null, null)) },
            contentAlignment = Alignment.Center,
        ) {
            ScPlusIcon(Modifier.size(24.dp), scColors().primaryFg)
        }

        /* "Note saved." confirmation toast (reference IMG_6265) */
        var toastVisible by remember { mutableStateOf(false) }
        LaunchedEffect(justSaved) {
            if (justSaved) {
                toastVisible = true
                kotlinx.coroutines.delay(1600)
                toastVisible = false
                justSaved = false
            }
        }
        if (toastVisible) {
            Row(
                Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 88.dp)
                    .clip(RoundedCornerShape(50))
                    .background(scColors().card.copy(alpha = 0.96f))
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ScCheckIcon(Modifier.size(14.dp), Color(0xFFEF4444))
                Spacer(Modifier.width(8.dp))
                Text("Note saved.", fontFamily = ScBody, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = scColors().foreground)
            }
        }

        /* saved-note context menu — the reference IMG_6284 sheet: dim scrim,
         * then Read / Edit / Delete (delete in the warning red). Opens from
         * the card's three-dot button OR a long-press on the card. */
        if (menuNote != null) {
            val target = menuNote!!
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color(0x66000000))
                    .clickable(
                        interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                        indication = null,
                    ) { menuNote = null },
            ) {}
            Column(
                Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 14.dp)
                    .padding(bottom = 24.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(scColors().card)
                    .padding(vertical = 6.dp),
            ) {
                NoteMenuRow(
                    icon = { m2, c2 -> ScNoteIcon(m2, c2) },
                    label = "Read",
                    labelColor = scColors().foreground,
                ) {
                    menuNote = null
                    editorStack.add(NotesEditorTarget(target.id, null, readOnly = true))
                }
                NoteMenuRow(
                    icon = { m2, c2 -> ScEditIcon(m2, c2) },
                    label = "Edit",
                    labelColor = scColors().foreground,
                ) {
                    menuNote = null
                    editorStack.add(NotesEditorTarget(target.id, null, readOnly = false))
                }
                NoteMenuRow(
                    icon = { m2, c2 -> ScTrashIcon(m2, c2) },
                    label = "Delete",
                    labelColor = Color(0xFFEF4444),
                ) {
                    menuNote = null
                    store.deleteMyNote(target.id)
                    refresh()
                }
            }
        }
    }
}

/* one row of the note context menu sheet */
@Composable
private fun NoteMenuRow(
    icon: @Composable (Modifier, Color) -> Unit,
    label: String,
    labelColor: Color,
    onTap: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { onTap() }
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        icon(Modifier.size(17.dp), labelColor.copy(alpha = 0.85f))
        Spacer(Modifier.width(12.dp))
        Text(label, fontFamily = ScBody, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = labelColor)
    }
}

/* Does the note — or ANY note inside it — match the search? Rich-note tags
 * (<b> …) never count toward a match and never leak into it — search sees the
 * PLAIN text only. */
private fun subtreeMatches(note: MyNote, all: List<MyNote>, q: String): Boolean {
    fun hit(n: MyNote) = n.title.lowercase().contains(q) || richNotePlain(n.body).lowercase().contains(q)
    if (hit(note)) return true
    val kids = all.filter { it.parentId == note.id }
    return kids.any { subtreeMatches(it, all, q) }
}

/* One note row — nested rows indent and render their own children when the
 * parent is expanded ("N inside" chip). Tap opens the note (read mode);
 * long-press or the three-dot button opens the Read·Edit·Delete menu
 * (reference IMG_6284). */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun NoteCardRow(
    note: MyNote,
    depth: Int,
    notes: List<MyNote>,
    expandedSet: Set<String>,
    onToggle: (String) -> Unit,
    onOpen: (String) -> Unit,
    onMenu: (MyNote) -> Unit,
) {
    val kids = notes.filter { it.parentId == note.id }.sortedByDescending { it.updatedAt }
    Column(Modifier.fillMaxWidth()) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(start = (depth * 16).dp)
                .clip(RoundedCornerShape(16.dp))
                .background(scColors().card)
                .combinedClickable(
                    onClick = { onOpen(note.id) },
                    onLongClick = { onMenu(note) },
                )
                .padding(14.dp),
        ) {
            // title + ⋮ context menu (Read · Edit · Delete) — reference card
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    note.title.ifBlank { "Untitled note" },
                    fontFamily = ScBody, fontSize = 15.sp, fontWeight = FontWeight.SemiBold,
                    color = scColors().foreground,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                )
                Box(
                    Modifier
                        .size(28.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onMenu(note) },
                    contentAlignment = Alignment.Center,
                ) {
                    ScMoreIcon(Modifier.size(16.dp), scColors().mutedFg)
                }
            }
            if (note.body.isNotBlank()) {
                Text(
                    richNotePlain(note.body),
                    fontFamily = ScBody, fontSize = 13.sp, color = scColors().mutedFg,
                    lineHeight = 19.sp,
                    modifier = Modifier.padding(top = 4.dp),
                    maxLines = 2,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(8.dp))
            // date chip (day + date, user request) — the reference pill with
            // the clock icon; "N inside" joins it when the note has children
            Row(verticalAlignment = Alignment.CenterVertically) {
                Row(
                    Modifier
                        .clip(RoundedCornerShape(50))
                        .background(scColors().muted.copy(alpha = 0.55f))
                        .padding(horizontal = 9.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ScClockIcon(Modifier.size(11.dp), scColors().primary)
                    Spacer(Modifier.width(5.dp))
                    Text(
                        noteDateDayShort(note.updatedAt),
                        fontFamily = ScBody, fontSize = 10.5.sp,
                        color = scColors().primary,
                    )
                }
                if (kids.isNotEmpty()) {
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "${kids.size} inside",
                        fontFamily = ScBody, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold,
                        color = scColors().accent,
                    )
                    ScIconButton(
                        { m2, c2 -> if (note.id in expandedSet) ScChevronDown(m2, c2) else ScChevronRight(m2, c2) },
                        { onToggle(note.id) },
                        size = 22.dp,
                        tint = scColors().accent,
                    )
                }
            }
        }
        if (note.id in expandedSet) {
            Spacer(Modifier.height(8.dp))
            kids.forEach { kid ->
                NoteCardRow(kid, depth + 1, notes, expandedSet, onToggle, onOpen, onMenu)
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}

/* ── note editor — reference IMG_6264: back · "Add Notes" · Save ──────────
 * Title field ("Insert Your Note Title"), the note body ("Insert your note
 * here"), the date·day line, "Add note inside" (nested notes) and, for saved
 * notes, the delete footer (a delete takes every note inside it too). */
@Composable
private fun NoteEditorView(
    store: ScripturaStore,
    target: NotesEditorTarget,
    children: List<MyNote>,
    onClose: () -> Unit,
    onSaved: (String) -> Unit,
    onOpenNote: (String) -> Unit,
    onCreateChild: (String) -> Unit,
    onEditRequest: () -> Unit,
    onDelete: () -> Unit,
) {
    val focusManager = androidx.compose.ui.platform.LocalFocusManager.current
    val existing = remember(target) { target.noteId?.let { store.myNote(it) } }
    var title by remember(target) { mutableStateOf(existing?.title ?: "") }
    // TextFieldValue so the B I U S̶ x² x₂ bar can read/replace the SELECTION —
    // the text is the raw rich body (tags included); the field renders it
    // WYSIWYG through richNoteTransformation
    var bodyField by remember(target) { mutableStateOf(TextFieldValue(existing?.body ?: "")) }
    val bodyFocus = remember { androidx.compose.ui.focus.FocusRequester() }
    var savedId by remember(target) { mutableStateOf(target.noteId) }
    var createdTs by remember(target) { mutableStateOf(existing?.createdAt ?: 0L) }
    var flash by remember(target) { mutableStateOf(false) }
    var confirmDelete by remember(target) { mutableStateOf(false) }

    fun save(): String {
        val now = epochMillis()
        val id = savedId ?: "n$now"
        val created = if (createdTs == 0L) now else createdTs
        val parentId = existing?.parentId ?: target.parentId
        store.putMyNote(
            MyNote(
                id = id,
                title = title.trim().ifBlank { "Untitled note" },
                body = bodyField.text,
                createdAt = created,
                updatedAt = now,
                parentId = parentId,
            ),
        )
        createdTs = created
        savedId = id
        flash = true
        focusManager.clearFocus()
        onSaved(id)
        return id
    }

    LaunchedEffect(flash) {
        if (flash) {
            kotlinx.coroutines.delay(1400)
            flash = false
        }
    }

    /* TAG-SAFETY GUARD — the "notes text is not working properly" fix. The
     * body stores tiny rich tags (<b> <i> <u> <s> <sup> <sub>) hidden by the
     * WYSIWYG transformation. An edit landing INSIDE a tag (caret tapped on
     * a hidden region, backspace eating one tag half, typing through a tag)
     * used to corrupt the pair — the raw tag text then leaked into the note.
     * Every incoming edit is now validated: edits that would leave an
     * unbalanced/partial tag are rejected (previous text kept, caret snapped
     * to the nearest safe boundary), so the note text can never break. */
    fun protectedRanges(raw: String): List<IntRange> {
        val out = mutableListOf<IntRange>()
        var i = 0
        while (i < raw.length) {
            val close = raw.indexOf('>', i)
            if (raw[i] == '<' && close > i && close - i <= 6) {
                val inner = raw.substring(i + 1, close)
                val name = inner.removePrefix("/")
                val known = RichStyle.entries.any { it.tag == name }
                if (known) {
                    out += i..close
                    i = close + 1
                    continue
                }
            }
            i++
        }
        return out
    }

    fun tagsBalanced(raw: String): Boolean {
        val ranges = protectedRanges(raw)
        for (r in ranges) {
            val inner = raw.substring(r.first + 1, r.last)
            if (inner.startsWith("/")) {
                val name = inner.substring(1)
                val open = "<$name>"
                val closeTag = "</$name>"
                if (raw.substring(0, r.first).lastIndexOf(open) < 0) return false
                if (raw.substring(r.last + 1).indexOf(closeTag) < 0) return false
            }
        }
        return true
    }

    fun snapOutOfTags(raw: String, offset: Int): Int {
        val rs = protectedRanges(raw)
        var o = offset.coerceIn(0, raw.length)
        for (r in rs) {
            if (o in r) {
                o = if (o - r.first <= r.last - o + 1) r.first else r.last + 1
            }
        }
        return o
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(scColors().background)
            .imePadding(),
    ) {
        /* top bar — "< Add Notes / Edit Notes / Notes" (reference header:
         * back chevron + centered title; Save moved to the BOTTOM bar, the
         * read view keeps its Edit pill) */
        Row(
            Modifier
                .fillMaxWidth()
                .background(scColors().background.copy(alpha = 0.9f))
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(34.dp).clickable { onClose() }, contentAlignment = Alignment.Center) {
                ScArrowLeft(Modifier.size(19.dp), scColors().mutedFg)
            }
            Text(
                when {
                    savedId == null -> "Add Notes"
                    target.readOnly -> "Note"
                    else -> "Edit Notes"
                },
                fontFamily = ScDisplay, fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
                color = scColors().foreground,
                modifier = Modifier.weight(1f),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
            if (target.readOnly) {
                // viewing a saved note — same layout, fields locked, Edit pill
                Box(
                    Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(scColors().primary)
                        .clickable { onEditRequest() }
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ScEditIcon(Modifier.size(13.dp), scColors().primaryFg)
                        Spacer(Modifier.width(5.dp))
                        Text(
                            "Edit",
                            fontFamily = ScBody, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                            color = scColors().primaryFg,
                        )
                    }
                }
            } else {
                Spacer(Modifier.width(34.dp))
            }
        }

        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 12.dp),
        ) {
            /* "Title" label + the boxed title input — the reference editor */
            Text(
                "Title",
                fontFamily = ScBody, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                color = scColors().mutedFg,
                modifier = Modifier.padding(top = 4.dp, bottom = 6.dp),
            )
            androidx.compose.foundation.text.BasicTextField(
                value = title,
                onValueChange = { title = it },
                singleLine = true,
                readOnly = target.readOnly,
                textStyle = androidx.compose.ui.text.TextStyle(
                    fontFamily = ScBody, fontSize = 15.sp,
                    color = scColors().foreground,
                ),
                cursorBrush = androidx.compose.ui.graphics.SolidColor(scColors().accent),
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                    imeAction = androidx.compose.ui.text.input.ImeAction.Done,
                ),
                keyboardActions = androidx.compose.foundation.text.KeyboardActions(
                    onDone = { focusManager.clearFocus() },
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .border(1.dp, scColors().border.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
                    .background(scColors().card)
                    .padding(horizontal = 13.dp, vertical = 12.dp),
                decorationBox = { inner ->
                    Box {
                        if (title.isEmpty()) {
                            Text(
                                "Insert Your Note Title",
                                fontFamily = ScBody, fontSize = 15.sp,
                                color = scColors().mutedFg.copy(alpha = 0.5f),
                            )
                        }
                        inner()
                    }
                },
            )

            /* the note's date AND day (user: "include the day as well together
             * with date") — full clock time on the saved-note read view */
            Text(
                if (target.readOnly)
                    noteDateTimeFull(if (createdTs == 0L) epochMillis() else createdTs)
                else
                    noteDateDay(if (createdTs == 0L) epochMillis() else createdTs),
                fontFamily = ScBody, fontSize = 11.5.sp,
                color = scColors().mutedFg.copy(alpha = 0.7f),
                modifier = Modifier.padding(top = 6.dp, bottom = 4.dp),
            )

            Spacer(Modifier.height(8.dp))
            /* "Note" label + the big boxed note area — the reference editor's
             * B I U S̶ | x² x₂ toolbar sits INSIDE the box at the top, the
             * body text flows below it in the same box */
            Text(
                "Note",
                fontFamily = ScBody, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                color = scColors().mutedFg,
                modifier = Modifier.padding(bottom = 6.dp),
            )
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .border(1.dp, scColors().border.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
                    .background(scColors().card),
            ) {
                if (!target.readOnly) {
                    RichFormatBar(
                        active = richActiveStyles(bodyField.text, bodyField.selection.min, bodyField.selection.max),
                    ) { st ->
                        val selStart = snapOutOfTags(bodyField.text, bodyField.selection.min)
                        val selEnd = snapOutOfTags(bodyField.text, bodyField.selection.max)
                        val r = toggleRichTag(
                            bodyField.text,
                            minOf(selStart, selEnd),
                            maxOf(selStart, selEnd),
                            st,
                        )
                        bodyField = TextFieldValue(r.first, TextRange(r.second, r.third))
                        bodyFocus.requestFocus()
                    }
                }
                androidx.compose.foundation.text.BasicTextField(
                    value = bodyField,
                    onValueChange = { tf ->
                        val newText = tf.text
                        val oldText = bodyField.text
                        if (newText == oldText) {
                            // caret-only change: keep the caret OUT of tags
                            val s = snapOutOfTags(newText, tf.selection.min)
                            val e = snapOutOfTags(newText, tf.selection.max)
                            bodyField = if (s != tf.selection.min || e != tf.selection.max) {
                                TextFieldValue(newText, TextRange(minOf(s, e), maxOf(s, e)))
                            } else tf
                        } else if (tagsBalanced(newText)) {
                            // text edit — the caret lands at a safe boundary
                            val s = snapOutOfTags(newText, tf.selection.min)
                            val e = snapOutOfTags(newText, tf.selection.max)
                            bodyField = TextFieldValue(newText, TextRange(minOf(s, e), maxOf(s, e)))
                        } else {
                            // the edit would corrupt a tag — reject it
                            bodyField = TextFieldValue(oldText, bodyField.selection)
                        }
                    },
                    readOnly = target.readOnly,
                    visualTransformation = richNoteTransformation,
                    textStyle = androidx.compose.ui.text.TextStyle(
                        fontFamily = ScBody, fontSize = 15.5.sp,
                        lineHeight = 24.sp, color = scColors().foreground,
                    ),
                    cursorBrush = androidx.compose.ui.graphics.SolidColor(scColors().accent),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 220.dp)
                        .focusRequester(bodyFocus)
                        .padding(horizontal = 13.dp, vertical = 12.dp),
                    decorationBox = { inner ->
                        Box {
                            if (bodyField.text.isEmpty()) {
                                Text(
                                    "Insert your note here",
                                    fontFamily = ScBody, fontSize = 15.5.sp,
                                    color = scColors().mutedFg.copy(alpha = 0.5f),
                                )
                            }
                            inner()
                        }
                    },
                )
            }

            /* notes INSIDE this note — tap to open, or add a new one */
            Spacer(Modifier.height(18.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                ScGoldLabel("Notes inside")
                Spacer(Modifier.width(8.dp))
                if (children.isNotEmpty()) {
                    Text("(${children.size})", fontFamily = ScBody, fontSize = 11.sp, color = scColors().mutedFg)
                }
            }
            Spacer(Modifier.height(8.dp))
            children.forEach { kid ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(scColors().muted.copy(alpha = 0.4f))
                        .clickable { onOpenNote(kid.id) }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ScNoteIcon(Modifier.size(14.dp), scColors().accent)
                    Spacer(Modifier.width(8.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            kid.title.ifBlank { "Untitled note" },
                            fontFamily = ScBody, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold,
                            color = scColors().foreground,
                            maxLines = 1,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        )
                        Text(
                            noteDateDayShort(kid.updatedAt),
                            fontFamily = ScBody, fontSize = 10.5.sp,
                            color = scColors().mutedFg.copy(alpha = 0.7f),
                        )
                    }
                    ScChevronRight(Modifier.size(13.dp), scColors().mutedFg.copy(alpha = 0.4f))
                }
                Spacer(Modifier.height(6.dp))
            }
            if (!target.readOnly) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .border(1.dp, scColors().border.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                        .clickable { onCreateChild(save()) }
                        .padding(horizontal = 12.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ScPlusIcon(Modifier.size(14.dp), scColors().primary)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "Add a note inside this note",
                        fontFamily = ScBody, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                        color = scColors().primary,
                    )
                }
            }

            /* delete footer (existing notes, edit mode only) — deletes nested
             * notes too */
            if (savedId != null && !target.readOnly) {
                Spacer(Modifier.height(22.dp))
                if (confirmDelete) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "Delete this note" + if (children.isNotEmpty()) " and its ${children.size} inside?" else "?",
                            fontFamily = ScBody, fontSize = 13.sp, color = Color(0xFFEF4444),
                            modifier = Modifier.weight(1f),
                        )
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0x14EF4444))
                                .clickable { onDelete() }
                                .padding(horizontal = 12.dp, vertical = 7.dp),
                        ) {
                            Text("Delete", fontFamily = ScBody, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFFEF4444))
                        }
                        Spacer(Modifier.width(8.dp))
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(scColors().muted.copy(alpha = 0.5f))
                                .clickable { confirmDelete = false }
                                .padding(horizontal = 12.dp, vertical = 7.dp),
                        ) {
                            ScCloseIcon(Modifier.size(14.dp), scColors().mutedFg)
                        }
                    }
                } else {
                    Text(
                        "Delete note",
                        fontFamily = ScBody, fontSize = 13.sp, fontWeight = FontWeight.Medium,
                        color = scColors().mutedFg,
                        modifier = Modifier.clickable { confirmDelete = true },
                    )
                }
            }
        }

        /* bottom action bar — the reference editor's Cancel + Save buttons
         * (Cancel = outlined, Save = filled primary) pinned to the bottom
         * edge; rises above the keyboard with imePadding */
        if (!target.readOnly) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(scColors().background.copy(alpha = 0.95f))
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .border(1.dp, scColors().border.copy(alpha = 0.7f), RoundedCornerShape(12.dp))
                        .clickable { onClose() }
                        .padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        "Cancel",
                        fontFamily = ScBody, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                        color = scColors().foreground,
                    )
                }
                Box(
                    Modifier
                        .weight(1.6f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (flash) Color(0xFF16A34A) else scColors().primary)
                        .clickable { save() }
                        .padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ScCheckIcon(Modifier.size(14.dp), scColors().primaryFg)
                        Spacer(Modifier.width(6.dp))
                        Text(
                            if (flash) "Saved" else "Save",
                            fontFamily = ScBody, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                            color = scColors().primaryFg,
                        )
                    }
                }
            }
        }
    }
}
