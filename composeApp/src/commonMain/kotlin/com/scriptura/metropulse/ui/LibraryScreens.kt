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
import androidx.compose.foundation.Canvas
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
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
import com.scriptura.metropulse.core.clearRichTags
import com.scriptura.metropulse.core.epochMillis
import com.scriptura.metropulse.core.noteDateDay
import com.scriptura.metropulse.core.noteDateDayShort
import com.scriptura.metropulse.core.noteDateTimeFull
import com.scriptura.metropulse.core.parseRichNote
import com.scriptura.metropulse.core.richNotePlain
import com.scriptura.metropulse.core.scripturaTheme
import com.scriptura.metropulse.core.toggleRichTag

/* Home overlay routes — Saved Verses (bookmarks + notes),
 * matching the web app's favorites / notes pages (BB / uH):
 * "← Home" header, then the list. (Prayer Requests was removed at the
 * user's request.) */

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
 *  plus the end sentinel). A caret offset is a boundary BETWEEN characters,
 *  so the correct visual position of raw offset P is the number of kept
 *  characters strictly BEFORE P — i.e. the last table entry with o < P gives
 *  v, and the boundary AFTER that character is v + 1. The previous code
 *  returned v (the boundary BEFORE that character), which placed the caret
 *  one character short at every position adjacent to a hidden tag: after
 *  tapping a style chip the caret rendered mid-word, typed characters landed
 *  OUTSIDE the style pair (unstyled), and selections highlighted one char
 *  less — the "notes options are not working" bug. Note bodies are small,
 *  and the table is strictly monotonic, so the walk is exact for every
 *  position the editor can hand us. */
private class RichOffsetMap(val table: List<Pair<Int, Int>>) : OffsetMapping {
    override fun originalToTransformed(offset: Int): Int {
        var acc = 0
        for ((o, v) in table) {
            if (o < offset) acc = v + 1 else break
        }
        return acc
    }

    override fun transformedToOriginal(offset: Int): Int {
        var acc = 0
        for ((o, v) in table) {
            if (v < offset) acc = o + 1 else break
        }
        return acc
    }
}

/* The reference notes editor's formatting bar — B · 𝘐 · U · T̶ | ⌦ · X² · X₂,
 * one row of chips above the note body (same to same with the reference
 * recording: the first group is the four text styles, a thin divider, then
 * the momentary clear-format chip and the two script toggles). Style chips
 * wrap the editor's current selection in their rich tag (toggleRichTag);
 * the field renders the result WYSIWYG so the styles appear as soon as the
 * chip is tapped. The clear chip never latches — it strips every style
 * overlapping the selection and disarms typing mode (onClear). */
@Composable
private fun RichFormatBar(active: Set<RichStyle>, onToggle: (RichStyle) -> Unit, onClear: () -> Unit) {
    val inkOn = scColors().primary
    val inkOff = scColors().mutedFg
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 10.dp, vertical = 10.dp),
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // the four style chips: B · 𝘐 · U · T̶ (the reference's serif italic
        // and struck-T glyphs drawn exactly)
        listOf(RichStyle.BOLD, RichStyle.ITALIC, RichStyle.UNDERLINE, RichStyle.STRIKE).forEach { st ->
            val on = st in active
            Box(
                Modifier
                    .clip(RoundedCornerShape(11.dp))
                    .background(if (on) scColors().primary.copy(alpha = 0.18f) else Color.Transparent)
                    .clickable { onToggle(st) }
                    .padding(horizontal = 14.dp, vertical = 9.dp),
            ) {
                when (st) {
                    RichStyle.BOLD -> Text(
                        "B", fontFamily = ScBody, fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (on) inkOn else inkOff,
                    )
                    RichStyle.ITALIC -> Text(
                        "I", fontFamily = ScDisplay, fontSize = 19.sp,
                        fontStyle = FontStyle.Italic,
                        color = if (on) inkOn else inkOff,
                    )
                    RichStyle.UNDERLINE -> Text(
                        "U", fontFamily = ScBody, fontSize = 18.sp,
                        textDecoration = TextDecoration.Underline,
                        color = if (on) inkOn else inkOff,
                    )
                    // the reference's strikethrough glyph: a T crossed by a
                    // diagonal slash (drawn, so it cannot depend on a font's
                    // strikethrough metrics)
                    RichStyle.STRIKE -> Canvas(
                        Modifier
                            .size(width = 20.dp, height = 20.dp)
                            .padding(horizontal = 1.dp),
                    ) {
                        val w = size.width
                        val h = size.height
                        val ink = if (on) inkOn else inkOff
                        val stroke = 1.9.dp.toPx()
                        // T top bar
                        drawLine(ink, Offset(w * 0.12f, h * 0.20f), Offset(w * 0.88f, h * 0.20f), stroke)
                        // T stem
                        drawLine(ink, Offset(w * 0.50f, h * 0.20f), Offset(w * 0.50f, h * 0.88f), stroke)
                        // diagonal slash, corner to corner
                        drawLine(ink, Offset(w * 0.02f, h * 0.92f), Offset(w * 0.98f, h * 0.10f), stroke)
                    }
                    else -> {}
                }
            }
        }
        // the reference toolbar's thin divider between the style group and
        // the clear/script group
        Box(
            Modifier
                .padding(horizontal = 7.dp)
                .size(1.dp, 24.dp)
                .background(scColors().border),
        )
        // momentary clear-format chip (never latches — strips every style
        // around the selection; the reference flashes it on press only)
        Box(
            Modifier
                .clickable { onClear() }
                .padding(horizontal = 12.dp, vertical = 9.dp),
        ) {
            Canvas(Modifier.size(width = 21.dp, height = 21.dp)) {
                val w = size.width
                val h = size.height
                val ink = inkOff
                val stroke = 1.9.dp.toPx()
                // T top bar
                drawLine(ink, Offset(w * 0.22f, h * 0.12f), Offset(w * 0.78f, h * 0.12f), stroke)
                // stem running into the strike line
                drawLine(ink, Offset(w * 0.50f, h * 0.12f), Offset(w * 0.50f, h * 0.55f), stroke)
                // wide horizontal strike across the glyph
                drawLine(ink, Offset(w * 0.02f, h * 0.58f), Offset(w * 0.98f, h * 0.58f), stroke * 0.85f)
                // small square dot below the line
                drawRect(
                    ink,
                    topLeft = Offset(w * 0.43f, h * 0.74f),
                    size = androidx.compose.ui.geometry.Size(w * 0.14f, h * 0.14f),
                )
            }
        }
        // the two script toggles: X² then X₂ (reference order)
        listOf(RichStyle.SUP, RichStyle.SUB).forEach { st ->
            val on = st in active
            Box(
                Modifier
                    .clip(RoundedCornerShape(11.dp))
                    .background(if (on) scColors().primary.copy(alpha = 0.18f) else Color.Transparent)
                    .clickable { onToggle(st) }
                    .padding(horizontal = 12.dp, vertical = 9.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("X", fontFamily = ScBody, fontSize = 18.sp, color = if (on) inkOn else inkOff)
                    Text(
                        "2", fontFamily = ScBody, fontSize = 12.sp,
                        color = if (on) inkOn else inkOff,
                        style = androidx.compose.ui.text.TextStyle(
                            baselineShift = if (st == RichStyle.SUP) BaselineShift.Superscript else BaselineShift.Subscript,
                        ),
                    )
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
    // same kept-characters-strictly-before rule as RichOffsetMap — the old
    // nearest-left lookup was one character short at tag boundaries
    fun toVis(o: Int): Int {
        var acc = 0
        for ((ro, vo) in p.offsetMap) {
            if (ro < o) acc = vo + 1 else break
        }
        return acc
    }
    val a = minOf(toVis(selStart), toVis(selEnd))
    val b = maxOf(toVis(selStart), toVis(selEnd))
    return if (a == b) {
        // collapsed caret: light the chip when the caret sits INSIDE or right
        // at the END of a styled run (inside the pair, just before its close
        // tag — typing there CONTINUES the style). The strict-overlap test
        // used for real selections left the chip dark at exactly that spot,
        // so the user read the option as not working while creating.
        p.spans.filter { it.start < a && it.end >= a }.map { it.style }.toSet()
    } else {
        p.spans.filter { it.start < b && it.end > a }.map { it.style }.toSet()
    }
}

/* Geometry of a typed-mode pair inside the raw body: the joined open tags
 * ("<b><i>"), the styled characters between them, and the joined close tags
 * ("</i></b>"). */
private class ArmedRun(
    val openStart: Int,
    val contentStart: Int,
    val closeStart: Int,
    val closeEnd: Int,
)

/** Locates the typing-mode pair whose open sequence starts at [openAt].
 *  [opens]/[closes] are the exact joined tag strings the wrap wrote, so the
 *  geometry is exact for pairs this editor created; a stale index (the pair
 *  moved or was deleted) simply returns null and typing mode re-arms. */
private fun locateArmedRun(text: String, openAt: Int, opens: String, closes: String): ArmedRun? {
    if (openAt < 0 || openAt + opens.length > text.length) return null
    if (!text.startsWith(opens, openAt)) return null
    val closeAt = text.indexOf(closes, openAt + opens.length)
    if (closeAt < 0) return null
    return ArmedRun(openAt, openAt + opens.length, closeAt, closeAt + closes.length)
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
    // "Delete this note?" confirmation (user request: deleting a note asks
    // first — the delete lives ONLY in the list's Read·Edit·Delete menu now)
    var confirmDeleteNote by remember { mutableStateOf<MyNote?>(null) }

    fun refresh() { notes = store.myNotes() }

    /* ── editor view (stack top) ── */
    if (editorStack.isNotEmpty()) {
        val target = editorStack.last()
        NoteEditorView(
            store = store,
            target = target,
            onClose = {
                editorStack.removeAt(editorStack.lastIndex)
                refresh()
            },
            onSaved = { justSaved = true; refresh() },
            onEditRequest = {
                val i = editorStack.lastIndex
                editorStack[i] = editorStack[i].copy(readOnly = false)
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
                    // ask before destroying (user request) — a delete removes
                    // every note inside it too, so the dialog names the count
                    confirmDeleteNote = target
                }
            }
        }

        /* "Delete this note?" confirmation — scrim + centered card in the
         * app's own style (Cancel / Delete in the warning red). A delete
         * removes every note inside it too, so the message says so. */
        if (confirmDeleteNote != null) {
            val doomed = confirmDeleteNote!!
            val insideCount = notes.count { it.parentId == doomed.id }
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color(0x66000000))
                    .clickable(
                        interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                        indication = null,
                    ) { confirmDeleteNote = null },
            ) {}
            Column(
                Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 28.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(scColors().card)
                    .padding(20.dp),
            ) {
                Text(
                    "Delete this note?",
                    fontFamily = ScDisplay, fontSize = 17.sp, fontWeight = FontWeight.SemiBold,
                    color = scColors().foreground,
                )
                Text(
                    "“" + doomed.title.ifBlank { "Untitled note" } + "” will be permanently deleted" +
                        if (insideCount > 0) ", along with the $insideCount note${if (insideCount == 1) "" else "s"} inside it." else ".",
                    fontFamily = ScBody, fontSize = 13.5.sp, lineHeight = 19.sp,
                    color = scColors().mutedFg,
                    modifier = Modifier.padding(top = 8.dp),
                )
                Row(
                    Modifier.fillMaxWidth().padding(top = 18.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .border(1.dp, scColors().border.copy(alpha = 0.7f), RoundedCornerShape(12.dp))
                            .clickable { confirmDeleteNote = null }
                            .padding(vertical = 11.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("Cancel", fontFamily = ScBody, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = scColors().foreground)
                    }
                    Box(
                        Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color(0xFFEF4444))
                            .clickable {
                                store.deleteMyNote(doomed.id)
                                confirmDeleteNote = null
                                refresh()
                            }
                            .padding(vertical = 11.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("Delete", fontFamily = ScBody, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                    }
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
                    fontFamily = ScBody, fontSize = 17.sp, fontWeight = FontWeight.SemiBold,
                    color = scColors().foreground,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                )
                Box(
                    Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(9.dp))
                        .clickable { onMenu(note) },
                    contentAlignment = Alignment.Center,
                ) {
                    ScMoreIcon(Modifier.size(19.dp), scColors().mutedFg)
                }
            }
            if (note.body.isNotBlank()) {
                Text(
                    richNotePlain(note.body),
                    fontFamily = ScBody, fontSize = 14.5.sp, color = scColors().mutedFg,
                    lineHeight = 21.sp,
                    modifier = Modifier.padding(top = 5.dp),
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
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    ScClockIcon(Modifier.size(13.dp), scColors().primary)
                    Spacer(Modifier.width(6.dp))
                    Text(
                        noteDateDayShort(note.updatedAt),
                        fontFamily = ScBody, fontSize = 12.sp, fontWeight = FontWeight.Medium,
                        color = scColors().primary,
                    )
                }
                if (kids.isNotEmpty()) {
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "${kids.size} inside",
                        fontFamily = ScBody, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                        color = scColors().accent,
                    )
                    ScIconButton(
                        { m2, c2 -> if (note.id in expandedSet) ScChevronDown(m2, c2) else ScChevronRight(m2, c2) },
                        { onToggle(note.id) },
                        size = 24.dp,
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
 * here") and the date·day line. The "Notes inside" section and the "Delete
 * note" footer were removed at the user's request (create AND edit) —
 * deleting happens from the list's Read·Edit·Delete menu, behind a
 * confirmation. Save writes the note and exits immediately. */
@Composable
private fun NoteEditorView(
    store: ScripturaStore,
    target: NotesEditorTarget,
    onClose: () -> Unit,
    onSaved: () -> Unit,
    onEditRequest: () -> Unit,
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
    // typing-mode styles: a chip tapped while the caret has NO selection arms
    // the style for the NEXT typed characters (the reference editor lights the
    // chip while bold text is being typed). Without this, tapping a chip with
    // an empty caret inserted an empty <x></x> pair that the IME could never
    // type into (every keystroke landed OUTSIDE the pair) — "the notes
    // options are not working".
    var pendingStyles by remember(target) { mutableStateOf(emptySet<RichStyle>()) }
    // raw offset of the armed run's open tags ('<') inside bodyField.text, or
    // null while nothing typed since arming. The armed pair is written ONCE
    // around the first typed run and every later keystroke lands INSIDE it
    // through the OffsetMapping, so it simply extends the styled run instead
    // of stacking a fresh nested pair per character.
    var armedOpen by remember(target) { mutableStateOf<Int?>(null) }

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
        focusManager.clearFocus()
        onSaved()
        return id
    }

    /* WELL-FORMEDNESS GUARD — the "notes text is not working properly" fix.
     * The body stores tiny rich tags (<b> <i> <u> <s> <sup> <sub>) hidden by
     * the WYSIWYG transformation. An edit landing INSIDE a tag (caret tapped
     * on a hidden region, backspace eating one tag half, typing through a
     * tag) used to corrupt the pair — the raw tag text then leaked into the
     * note. Every incoming edit is now validated: edits that would leave an
     * unbalanced/partial tag are rejected (previous text kept, caret snapped
     * to the nearest safe boundary), so the note text can never break.
     *
     * The old guard was itself broken: after checking that a close tag has an
     * open tag somewhere before it, it demanded ANOTHER close tag AFTER it —
     * so any text ending in "</b>" (every normally styled note!) was judged
     * corrupt and the edit was rejected. With a styled run present, the very
     * next keystroke was swallowed and the field froze — "the notes options
     * are not working while creating notes". The stack check below is the
     * correct well-formedness rule: every open is closed in order, nothing
     * dangles. */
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
        // strict well-formedness: opens close in order, no dangling tag
        val stack = ArrayDeque<String>()
        for (r in ranges) {
            val inner = raw.substring(r.first + 1, r.last)
            if (inner.startsWith("/")) {
                val name = inner.substring(1)
                if (stack.isEmpty() || stack.last() != name) return false
                stack.removeLast()
            } else {
                stack.addLast(inner)
            }
        }
        return stack.isEmpty()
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

    /* Removes every EMPTY pair ("<b></b>") from the raw body — they render
     * nothing and carry no information, but the safe-backspace path can leave
     * them behind, and stale ones from older builds make the raw text drift.
     * [caret] rides along so the visual caret position never moves: raw
     * offsets after a removal shift left, offsets inside a removed pair snap
     * to the pair's start (same visual spot — the pair hid no characters). */
    fun stripEmptyPairs(raw: String, caret: Int): Pair<String, Int> {
        var t = raw
        var c = caret
        var changed = true
        while (changed) {
            changed = false
            for (r in protectedRanges(t)) {
                val inner = t.substring(r.first + 1, r.last)
                if (!inner.startsWith("/")) {
                    val closeTag = "</$inner>"
                    val end = r.last + 1 + closeTag.length
                    if (t.startsWith(closeTag, r.last + 1)) {
                        when {
                            c >= end -> c -= end - r.first
                            c > r.first -> c = r.first
                        }
                        t = t.removeRange(r.first, end)
                        changed = true
                        break
                    }
                }
            }
        }
        return t to c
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
                    fontFamily = ScBody, fontSize = 17.sp,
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
                                fontFamily = ScBody, fontSize = 17.sp,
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
                fontFamily = ScBody, fontSize = 12.5.sp,
                color = scColors().mutedFg.copy(alpha = 0.75f),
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
                        active = richActiveStyles(bodyField.text, bodyField.selection.min, bodyField.selection.max) + pendingStyles,
                        onClear = {
                            // the reference's momentary clear-format chip: strip
                            // EVERY rich tag around the selection and disarm
                            // typing mode (never latches)
                            pendingStyles = emptySet()
                            armedOpen = null
                            val raw = bodyField.text
                            val r = clearRichTags(
                                raw,
                                snapOutOfTags(raw, bodyField.selection.min),
                                snapOutOfTags(raw, bodyField.selection.max),
                            )
                            bodyField = TextFieldValue(r.first, TextRange(r.second, r.third))
                            bodyFocus.requestFocus()
                        },
                        onToggle = { st ->
                            val selStart = snapOutOfTags(bodyField.text, bodyField.selection.min)
                            val selEnd = snapOutOfTags(bodyField.text, bodyField.selection.max)
                        if (selStart != selEnd) {
                            // a real selection: wrap/unwrap it right away and
                            // end typing mode
                            pendingStyles = emptySet()
                            armedOpen = null
                            val r = toggleRichTag(
                                bodyField.text,
                                minOf(selStart, selEnd),
                                maxOf(selStart, selEnd),
                                st,
                            )
                            bodyField = TextFieldValue(r.first, TextRange(r.second, r.third))
                        } else {
                            // collapsed caret: arm/disarm the style for the
                            // characters typed NEXT (chip lights while the
                            // style is armed — reference behavior). Tapping a
                            // chip with an empty caret used to insert an empty
                            // <x></x> pair the IME could never type into.
                            pendingStyles = if (st in pendingStyles) pendingStyles - st else pendingStyles + st
                            // re-arm: the next typed run becomes the new armed pair
                            armedOpen = null
                        }
                        bodyFocus.requestFocus()
                    },
                )
                }
                androidx.compose.foundation.text.BasicTextField(
                    value = bodyField,
                    onValueChange = { tf ->
                        val newText = tf.text
                        val oldText = bodyField.text
                        val net = newText.length - oldText.length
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
                            var text = newText
                            var sel = TextRange(minOf(s, e), maxOf(s, e))

                            /* typing-mode styles (armed chips). The FIRST run
                             * typed after arming is wrapped once and the caret
                             * is left INSIDE the pair — every later keystroke
                             * then lands inside it through the OffsetMapping
                             * and simply extends the styled run. The previous
                             * version re-wrapped a fresh pair around the text
                             * on EVERY keystroke: the pairs piled up nested,
                             * the tag-safety guard rejected the third edit and
                             * the field froze after two characters ("the notes
                             * options don't work while creating notes"). */
                            if (pendingStyles.isNotEmpty()) {
                                val opens = pendingStyles.joinToString("") { "<${it.tag}>" }
                                val closes = pendingStyles.reversed().joinToString("") { "</${it.tag}>" }
                                val armed = armedOpen?.let { locateArmedRun(text, it, opens, closes) }
                                if (armed == null) armedOpen = null
                                // the region this edit produced, in NEW-text coords
                                val region = when {
                                    tf.selection.min != tf.selection.max ->
                                        tf.selection.min until tf.selection.max // replacement
                                    net > 0 -> {
                                        val end = tf.selection.min.coerceIn(0, text.length)
                                        (end - net).coerceAtLeast(0) until end // pure insertion
                                    }
                                    else -> null // deletion — nothing to wrap
                                }
                                val a = armed
                                if (region != null && !region.isEmpty()) {
                                    when {
                                        // the characters landed inside the armed
                                        // pair — they already carry the style
                                        a != null && region.first >= a.contentStart && region.last <= a.closeStart -> {
                                            armedOpen = a.openStart
                                        }
                                        // insertion glued to the pair's outside
                                        // edge — move it inside so the style
                                        // continues instead of leaving an
                                        // unstyled char beside a twin pair
                                        a != null && net > 0 && tf.selection.min == tf.selection.max &&
                                            (region.last == a.openStart || region.first == a.closeEnd) -> {
                                            val chunk = text.substring(region.first, region.last)
                                            val without = text.removeRange(region.first, region.last)
                                            val insertAt: Int
                                            if (region.last == a.openStart) {
                                                val openAt = a.openStart - chunk.length
                                                insertAt = openAt + opens.length
                                                armedOpen = openAt
                                            } else {
                                                insertAt = a.closeStart
                                                armedOpen = a.openStart
                                            }
                                            text = without.substring(0, insertAt) + chunk + without.substring(insertAt)
                                            val c = insertAt + chunk.length
                                            sel = TextRange(c, c)
                                        }
                                        // a brand-new location: wrap the run once,
                                        // caret INSIDE the pair (never across a
                                        // tag — that would split it)
                                        protectedRanges(text).none { r ->
                                            region.first <= r.last && r.first < region.last
                                        } -> {
                                            text = text.substring(0, region.first) + opens +
                                                text.substring(region.first, region.last) + closes +
                                                text.substring(region.last)
                                            armedOpen = region.first
                                            val c = region.first + opens.length + (region.last - region.first)
                                            sel = TextRange(c, c)
                                        }
                                        else -> armedOpen = null
                                    }
                                } else if (a != null) {
                                    if (a.contentStart == a.closeStart) {
                                        // the deletion emptied the armed run —
                                        // strip the empty pair so the next
                                        // insertion is wrapped fresh instead of
                                        // typing into a zero-width pair the
                                        // OffsetMapping cannot address
                                        text = text.removeRange(a.openStart, a.closeEnd)
                                        if (sel.min in a.openStart..a.closeEnd) {
                                            sel = TextRange(a.openStart, a.openStart)
                                        }
                                        armedOpen = null
                                    } else if (sel.min <= a.openStart) {
                                        // the deletion sat before the pair — shift it
                                        armedOpen = (a.openStart + net).coerceAtLeast(0)
                                    }
                                }
                            }
                            bodyField = TextFieldValue(text, sel)
                        } else if (net < 0 && tf.selection.min == tf.selection.max) {
                            /* The IME deletion mapped INTO a tag — a backspace
                             * that swallows the hidden <b>/</b> markers cannot
                             * be expressed through the OffsetMapping, the guard
                             * above rejects it and the field used to go STUCK.
                             * Simulate a safe backspace instead: remove the
                             * visually-previous KEPT characters (the plain-text
                             * length delta is the exact visual intent), hopping
                             * over tags so they are never eaten. */
                            var text = oldText
                            var caret = snapOutOfTags(oldText, bodyField.selection.min)
                            var n = (richNotePlain(oldText).length - richNotePlain(newText).length).coerceAtLeast(1)
                            while (n > 0 && caret > 0) {
                                var d = caret - 1
                                var hops = 0
                                while (hops++ < text.length) {
                                    val hit = protectedRanges(text).firstOrNull { d in it } ?: break
                                    d = hit.first - 1
                                }
                                if (d < 0) break
                                text = text.removeRange(d, d + 1)
                                caret = d
                                n--
                            }
                            // drop the pairs the deletion emptied — the caret
                            // rides along so its visual position never moves
                            val (stripped, c2) = stripEmptyPairs(text, caret)
                            bodyField = TextFieldValue(stripped, TextRange(c2, c2))
                        } else {
                            // the edit would corrupt a tag — reject it
                            bodyField = TextFieldValue(oldText, bodyField.selection)
                        }
                    },
                    readOnly = target.readOnly,
                    visualTransformation = richNoteTransformation,
                    textStyle = androidx.compose.ui.text.TextStyle(
                        fontFamily = ScBody, fontSize = 17.sp,
                        lineHeight = 26.sp, color = scColors().foreground,
                    ),
                    cursorBrush = androidx.compose.ui.graphics.SolidColor(scColors().accent),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 260.dp)
                        .focusRequester(bodyFocus)
                        .padding(horizontal = 13.dp, vertical = 12.dp),
                    decorationBox = { inner ->
                        Box {
                            if (bodyField.text.isEmpty()) {
                                Text(
                                    "Insert your note here",
                                    fontFamily = ScBody, fontSize = 17.sp,
                                    color = scColors().mutedFg.copy(alpha = 0.5f),
                                )
                            }
                            inner()
                        }
                    },
                )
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
                        .background(scColors().primary)
                        // save AND exit (user request) — the note is written,
                        // the editor closes, the list shows the "Note saved."
                        // toast
                        .clickable {
                            save()
                            onClose()
                        }
                        .padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ScCheckIcon(Modifier.size(14.dp), scColors().primaryFg)
                        Spacer(Modifier.width(6.dp))
                        Text(
                            "Save",
                            fontFamily = ScBody, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                            color = scColors().primaryFg,
                        )
                    }
                }
            }
        }
    }
}
