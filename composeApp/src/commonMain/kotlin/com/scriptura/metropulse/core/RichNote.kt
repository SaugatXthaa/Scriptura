package com.scriptura.metropulse.core

/* Rich-note text — the same B / I / U / S̶ / x² / x₂ formatting options the
 * reference notes app shows above the note field. The note body is stored as
 * plain text with six tiny tags (<b> <i> <u> <s> <sup> <sub>); the renderer
 * turns them into Compose SpanStyles and the editor displays them WYSIWYG
 * through a VisualTransformation that hides the tags (selection offsets map
 * 1:1 through the supplied OffsetMap). Only our own writer produces these
 * tags, so the tiny scanner below is always sufficient. */

data class RichNoteSpan(val start: Int, val end: Int, val style: RichStyle)

enum class RichStyle(val tag: String) {
    BOLD("b"), ITALIC("i"), UNDERLINE("u"), STRIKE("s"), SUP("sup"), SUB("sub");
    companion object {
        val byTag: Map<String, RichStyle> = entries.associateBy { it.tag }
        const val OPEN_PREFIX = "<"
    }
}

data class RichNoteParse(
    val plain: String,
    val spans: List<RichNoteSpan>,
    /** monotonic mapping original(raw) offset → visual(plain) offset */
    val offsetMap: List<Pair<Int, Int>>,
)

private val TAGS = RichStyle.entries
private const val TAG_MAX = 5 // len("<sup>")

private fun tagAt(raw: String, i: Int): Pair<RichStyle, Boolean>? {
    if (i >= raw.length || raw[i] != '<') return null
    val close = raw.indexOf('>', i)
    if (close < 0 || close - i > TAG_MAX + 1) return null
    val inner = raw.substring(i + 1, close)
    if (inner.startsWith("/")) {
        val st = RichStyle.byTag[inner.substring(1)] ?: return null
        return st to false
    }
    val st = RichStyle.byTag[inner] ?: return null
    return st to true
}

/** Parses a stored rich-note body. Never throws — malformed tags render as
 *  literal text. */
fun parseRichNote(raw: String): RichNoteParse {
    val plain = StringBuilder(raw.length)
    val offsets = ArrayList<Pair<Int, Int>>(raw.length + 1)
    val spans = ArrayList<RichNoteSpan>(4)
    val stack = ArrayDeque<RichStyle>()
    var runStart = 0

    fun currentStyles(): Set<RichStyle> = LinkedHashSet(stack.reversed())
    fun flushRun(upto: Int) {
        if (upto > runStart) {
            val styles = currentStyles()
            styles.forEach { st -> spans.add(RichNoteSpan(runStart, upto, st)) }
        }
        runStart = upto
    }

    var i = 0
    while (i < raw.length) {
        val tag = tagAt(raw, i)
        if (tag != null) {
            flushRun(plain.length)
            val (st, open) = tag
            if (open) {
                stack.addLast(st)
            } else {
                // kotlin ArrayDeque has no removeLastOccurrence — drop the
                // LAST matching entry (the innermost open tag) manually
                val idx = stack.lastIndexOf(st)
                if (idx >= 0) stack.removeAt(idx)
            }
            i += if (open) st.tag.length + 2 else st.tag.length + 3
        } else {
            plain.append(raw[i])
            offsets.add(i to plain.length - 1)
            i++
        }
    }
    flushRun(plain.length)
    offsets.add(raw.length to plain.length)

    // merge adjacent spans of the same style (runs split by inner tag flips)
    val merged = ArrayList<RichNoteSpan>(spans.size)
    val byStyle = RichStyle.entries.associateWith { mutableListOf<RichNoteSpan>() }
    spans.forEach { byStyle[it.style]?.add(it) }
    byStyle.forEach { (_, list) ->
        list.sortBy { it.start }
        var cur: RichNoteSpan? = null
        list.forEach { s ->
            val c = cur
            cur = if (c != null && s.start <= c.end) {
                RichNoteSpan(c.start, maxOf(c.end, s.end), c.style)
            } else {
                if (c != null) merged.add(c)
                s
            }
        }
        cur?.let { merged.add(it) }
    }
    return RichNoteParse(plain.toString(), merged, offsets)
}

/** The plain text of a rich-note body (card snippets, search). */
fun richNotePlain(raw: String): String = parseRichNote(raw).plain

/** Wraps (or unwraps) [raw]'s selection range with [style]'s tag, returning
 *  the new text and the new selection (covering the wrapped content). */
fun toggleRichTag(raw: String, selStart: Int, selEnd: Int, style: RichStyle): Triple<String, Int, Int> {
    val open = "<${style.tag}>"
    val close = "</${style.tag}>"
    val s = selStart.coerceIn(0, raw.length)
    val e = selEnd.coerceIn(s, raw.length)

    if (s == e) {
        // no selection: insert an empty pair and put the caret inside so the
        // next typed characters carry the style on render
        val text = raw.substring(0, s) + open + close + raw.substring(e)
        return Triple(text, s + open.length, s + open.length)
    }
    // unwrap when the selection is exactly a single open/close pair
    val isWrapped =
        raw.regionMatches(s - open.length, open, 0, open.length) &&
            raw.regionMatches(e, close, 0, close.length)
    return if (isWrapped) {
        val text = raw.substring(0, s - open.length) + raw.substring(s, e) + raw.substring(e + close.length)
        Triple(text, s - open.length, e - open.length)
    } else {
        val text = raw.substring(0, s) + open + raw.substring(s, e) + close + raw.substring(e)
        Triple(text, s + open.length, e + open.length)
    }
}

/** Strips EVERY rich tag overlapping the raw range [selStart, selEnd] — the
 *  "clear formatting" button (the reference editor's momentary T̶ chip). A
 *  pair overlaps when either of its markers sits within one longest-marker
 *  length of the selection (its open tag can start up to len("<sup>") before
 *  the caret and its close tag can end up to len("</sup>") after it). Caret
 *  positions are snapped OUT of markers already, so every doomed marker is
 *  either entirely before the selection (shift both edges), entirely after
 *  it (untouched), or its span covers an edge (pull that edge to the
 *  marker's start — the same visual position, since markers are hidden).
 *  Returns the cleaned text and the adjusted selection. */
fun clearRichTags(raw: String, selStart: Int, selEnd: Int): Triple<String, Int, Int> {
    val s = selStart.coerceIn(0, raw.length)
    val e = selEnd.coerceIn(s, raw.length)
    val ns0 = minOf(s, e)
    val ne0 = maxOf(s, e)

    // longest possible marker: "</sup>" = 6 chars
    val MAX_MARKER = 6
    val windowStart = (ns0 - MAX_MARKER).coerceAtLeast(0)
    val windowEnd = (ne0 + MAX_MARKER).coerceAtMost(raw.length)

    // collect marker spans, right→left so removals keep earlier indices valid
    data class Marker(val start: Int, val end: Int)
    val doomed = ArrayList<Marker>()
    var i = windowStart
    while (i < windowEnd && i < raw.length) {
        val t = tagAt(raw, i)
        if (t != null) {
            val (st, open) = t
            val len = if (open) st.tag.length + 2 else st.tag.length + 3
            val end = i + len
            if (end > windowStart) doomed.add(Marker(i, end))
            i = end
        } else {
            i++
        }
    }
    if (doomed.isEmpty()) return Triple(raw, ns0, ne0)

    var text = raw
    var ns = ns0
    var ne = ne0
    for (m in doomed.sortedByDescending { it.start }) {
        if (m.end > text.length) continue
        text = text.removeRange(m.start, m.end)
        val len = m.end - m.start
        if (m.end <= ns) {
            // marker entirely before the selection — shift both edges left
            ns -= len
            ne -= len
        } else if (m.start >= ne) {
            // marker entirely after the selection — edges untouched
        } else {
            // marker overlaps the range — pull any edge inside it to its start
            if (ns in m.start..m.end) ns = m.start
            if (ne in m.start..m.end) ne = m.start
            if (ns > ne) ns = ne
        }
    }
    ns = ns.coerceIn(0, text.length)
    ne = ne.coerceIn(ns, text.length)
    return Triple(text, ns, ne)
}

/* ── local day + date + time (reference: "Thursday, December 10, 2026 05:12 PM") ── */

private val NOTE_MONTHS_FULL = listOf(
    "January", "February", "March", "April", "May", "June",
    "July", "August", "September", "October", "November", "December",
)

private data class LocalStamp(
    val year: Int, val month: Int, val day: Int, val weekday: Int,
    val hour12: Int, val minute: Int, val pm: Boolean,
)

private fun localStamp(ts: Long): LocalStamp {
    val shifted = ts + tzOffsetMinutes(ts) * 60_000L
    val days = shifted.floorDiv(86_400_000L)
    val millis = shifted.mod(86_400_000L)
    val z = (days + 719_468L).toInt()
    val era = z / 146_097
    val doe = z - era * 146_097
    val yoe = (doe - doe / 1460 + doe / 36524 - doe / 146096) / 365
    val y = yoe + era * 400
    val doy = doe - (365 * yoe + yoe / 4 - yoe / 100)
    val mp = (5 * doy + 2) / 153
    val d = doy - (153 * mp + 2) / 5 + 1
    val m = if (mp < 10) mp + 3 else mp - 9
    val wdRaw = (days + 4).mod(7).toInt()
    val totalMinutes = millis / 60_000
    val hour24 = (totalMinutes / 60).toInt()
    return LocalStamp(
        year = if (m <= 2) y + 1 else y,
        month = m, day = d, weekday = wdRaw,
        hour12 = (if (hour24 % 12 == 0) 12 else hour24 % 12),
        minute = (totalMinutes % 60).toInt(),
        pm = hour24 >= 12,
    )
}

/** "Dec 10, 2026 · Thursday" — the note card / editor stamp, in the device's
 *  own timezone (day + date together, user request). */
fun noteDateDay(ts: Long): String {
    if (ts <= 0L) return ""
    val s = localStamp(ts)
    val months = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
    val days = listOf("Sunday", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday")
    return "${months[s.month - 1]} ${s.day}, ${s.year} · ${days[s.weekday]}"
}

/** "Thu, Dec 10, 2026" — compact day+date for the note CARD date chip (the
 *  reference card chip shows the short date; the user asked for the DAY to
 *  be included with the date, so the 3-letter weekday leads). */
fun noteDateDayShort(ts: Long): String {
    if (ts <= 0L) return ""
    val s = localStamp(ts)
    val months = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
    val days = listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat")
    return "${days[s.weekday]}, ${months[s.month - 1]} ${s.day}, ${s.year}"
}

/** "Thursday, December 10, 2026 05:12 PM" — the full day·date·time stamp the
 *  reference note detail shows under the title. */
fun noteDateTimeFull(ts: Long): String {
    if (ts <= 0L) return ""
    val s = localStamp(ts)
    val days = listOf("Sunday", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday")
    val hh = s.hour12.toString().padStart(2, '0')
    val mm = s.minute.toString().padStart(2, '0')
    return "${days[s.weekday]}, ${NOTE_MONTHS_FULL[s.month - 1]} ${s.day}, ${s.year} ${hh}:${mm} ${if (s.pm) "PM" else "AM"}"
}
