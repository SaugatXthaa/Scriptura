package com.createsongs.smart

import com.createsongs.data.Block
import com.createsongs.theory.Chord
import com.createsongs.theory.chordLineNoiseStripped
import com.createsongs.theory.isChordLine
import com.createsongs.theory.isMark
import com.createsongs.theory.plainChord
import com.createsongs.theory.tokens

/*
 * Turns text copied from a web page, a PDF or a ChordPro file into song blocks:
 * sections, chords over lyrics and tabs. It works by rules, so unusual layouts
 * can still be read wrongly.
 */

data class Parsed(
    val blocks: List<Block>,
    val title: String? = null,
    val artist: String? = null,
    val key: String? = null,
    val capo: Int = 0,
    val bpm: Int? = null,
    val signature: String? = null,
    /** False when there was nothing but a single run of text. */
    val structured: Boolean = false,
    /** Lines above the details that are neither the title nor part of the song. */
    val notes: String = "",
)

private val SPACES = Regex("[\\u00A0\\u2000-\\u200A\\u202F\\u205F\\u3000]")
private val INVISIBLE = Regex("[\\u200B-\\u200D\\u2060\\uFEFF]")
private val DIRECTIVE = Regex("^\\{\\s*([A-Za-z_]+)\\s*(?::\\s*(.*?))?\\s*\\}$")
private val MARKUP = Regex("\\[/?(?:ch|tab)\\]|^```.*$")
private val HEADER = Regex(
    "^[\\[({]?\\s*(intro|verse|pre[- ]?chorus|post[- ]?chorus|chorus|refrain|hook|bridge|solo|interlude|" +
        "instrumental|outro|ending|coda|break)(?![a-z])\\s*((?:\\d+|[ivxIVX]+(?![a-z]))?)\\s*(?:\\(?x\\s*\\d+\\)?|\\(\\d+x\\))?\\s*[\\])}]?\\s*[:\\-–]?\\s*(.*)$",
    RegexOption.IGNORE_CASE,
)
/** कोरस (chorus), अन्तरा and पद (verse), स्थायी (refrain); the Nepali word is kept as the heading. */
private val NEPALI_HEADER = Regex(
    "^[\\[({]?\\s*(कोरस|अन्तरा|अंतरा|स्थायी|पद|मुखडा|ब्रिज|इन्ट्रो|आउट्रो)\\s*([०-९0-9]*)\\s*[\\])}]?\\s*[:\\-–।]?\\s*(.*)$",
)
private val BRACKET = Regex("\\[([^\\[\\]]*)\\]")
private val PARENS = Regex("\\(([^()\\s]{1,10})\\)")
private val CAPO = Regex("^capo\\s*(?:on|:|-)?\\s*(?:fret\\s*)?(\\d{1,2})(?:st|nd|rd|th)?(?:\\s*fret)?$", RegexOption.IGNORE_CASE)
private val KEY = Regex(
    "^(?:key|scale|tonality)\\s*[:\\-]\\s*([A-G][#b♯♭]?)\\s*(m|min|minor|maj|major)?(?:\\s+scale)?$",
    RegexOption.IGNORE_CASE,
)
private val TEMPO = Regex("^(?:tempo|bpm)\\s*[:\\-]?\\s*(\\d{2,3})(?:\\s*bpm)?$", RegexOption.IGNORE_CASE)
private val TIME = Regex("^(?:time(?: signature)?|beat|meter)\\s*[:\\-]\\s*(\\d{1,2}/\\d{1,2})$", RegexOption.IGNORE_CASE)
private val NAMED = Regex("^(title|song|artist|by)\\s*:\\s*(.+)$", RegexOption.IGNORE_CASE)
private val IGNORED = Regex(
    "^(tuning\\s*[:\\-].*|advertisement|show more|show less|print|transpose|autoscroll|add to (favorites|playlist)|\\d+ of \\d+)$",
    RegexOption.IGNORE_CASE,
)

private fun expandTabs(line: String): String = buildString {
    for (c in line) {
        if (c == '\t') {
            do {
                append(' ')
            } while (length % 8 != 0)
        } else {
            append(c)
        }
    }
}

fun normalise(text: String): List<String> =
    text.replace("\r\n", "\n").replace('\r', '\n').replace(INVISIBLE, "").replace(SPACES, " ")
        .split('\n').map { expandTabs(it.replace(MARKUP, "")).trimEnd() }

private fun labelFor(word: String): String {
    val w = word.lowercase().replace(" ", "").replace("-", "")
    return when (w) {
        "prechorus" -> "Pre-chorus"
        "postchorus" -> "Post-chorus"
        "refrain", "hook" -> "Chorus"
        "ending", "coda" -> "Outro"
        else -> w.replaceFirstChar(Char::uppercaseChar)
    }
}

internal fun isHeading(line: String): Boolean = header(line) != null

private fun isDetail(line: String): Boolean =
    KEY.matches(line) || TIME.matches(line) || TEMPO.matches(line) || CAPO.matches(line)

/** (label, chords written on the same line) if the line is a section heading. */
/** An underline or stray dash left after a hand-written heading. */
private fun isDecoration(rest: String) = rest.all { it in " \t-_–—:.,|" }

/** The written number is kept in the label, so "Chorus 1" stays "Chorus 1". */
private fun numbered(label: String, count: String) = if (count.isEmpty()) label else "$label $count"

internal fun header(line: String): Pair<String, String>? {
    NEPALI_HEADER.matchEntire(line.trim())?.let { match ->
        val rest = match.groupValues[3].trim()
        if (rest.isNotEmpty() && !isChordLine(rest) && !isDecoration(rest)) return null
        return numbered(match.groupValues[1], match.groupValues[2]) to rest
    }
    val match = HEADER.matchEntire(line.trim()) ?: return null
    val rest = match.groupValues[3].trim()
    if (rest.isNotEmpty() && !isChordLine(rest) && !isDecoration(rest)) return null
    return numbered(labelFor(match.groupValues[1]), match.groupValues[2]) to rest
}

/** "[C]Light on the [G]window" becomes a chord line above a lyric line. */
private fun inline(raw: String): List<String> {
    val parens = PARENS.findAll(raw).toList()
    val line = if ('[' !in raw && !isChordLine(raw) && parens.isNotEmpty() &&
        parens.all { Chord.parse(it.groupValues[1]) != null }
    ) raw.replace(PARENS) { "[${it.groupValues[1]}]" } else raw
    val marks = BRACKET.findAll(line).toList()
    if (marks.isEmpty() || marks.any { Chord.parse(it.groupValues[1].trim()) == null }) return listOf(line)
    val chords = StringBuilder()
    val lyric = StringBuilder()
    var last = 0
    for (mark in marks) {
        lyric.append(line.substring(last, mark.range.first))
        if (chords.isNotEmpty() && chords.length >= lyric.length) chords.append(' ')
        while (chords.length < lyric.length) chords.append(' ')
        chords.append(mark.groupValues[1].trim())
        last = mark.range.last + 1
    }
    lyric.append(line.substring(last))
    return if (lyric.isBlank()) listOf(chords.toString()) else listOf(chords.toString(), lyric.toString().trimEnd())
}

/** Removes the blank lines that some pages put between every line. */
private fun closeUp(lines: List<String>): List<String> {
    val filled = lines.indices.filter { lines[it].isNotBlank() }
    if (filled.size < 4) return lines
    val spaced = filled.count { it + 1 < lines.size && lines[it + 1].isBlank() }
    val doubled = spaced >= filled.size * 0.8
    return lines.filterIndexed { i, line ->
        if (line.isNotBlank() || i == 0 || i == lines.lastIndex) return@filterIndexed true
        val before = lines[i - 1]
        val after = lines[i + 1]
        val single = before.isNotBlank() && after.isNotBlank()
        val splitsPair = single && isChordLine(before) && !isChordLine(after) && header(after) == null
        !(splitsPair || (doubled && single && header(after) == null))
    }
}

/** "| C | (G) | x2" is a chord line too: blank out the decoration, keeping the columns. */
private fun cleanChordLine(line: String): String {
    if (isChordLine(line) || isTabLine(line)) return line
    val cleaned = line.replace('|', ' ').replace('(', ' ').replace(')', ' ').replace('*', ' ')
        .replace(Regex("\\b[xX]\\d+\\b")) { " ".repeat(it.value.length) }.trimEnd()
    return chordLineNoiseStripped(cleaned) ?: if (isChordLine(cleaned)) cleaned else line
}

private class Part(var label: String?, val lines: MutableList<String> = mutableListOf())

private fun words(part: Part): Set<String> = part.lines.filterNot(::isChordLine)
    .map { line -> line.lowercase().filter { it.isLetter() || isMark(it) } }.filter { it.length > 3 }.toSet()

/** Without headings: stanzas that repeat are choruses, chord-only ones are intro or outro. */
private fun guessLabels(parts: List<Part>) {
    val lyrics = parts.map(::words)
    parts.forEachIndexed { i, part ->
        if (part.label != null) return@forEachIndexed
        part.label = when {
            part.lines.all { it.isBlank() || isChordLine(it) } -> when (i) {
                0 -> "Intro"
                parts.lastIndex -> "Outro"
                else -> "Instrumental"
            }
            lyrics.indices.any { j ->
                val shared = lyrics[i].intersect(lyrics[j]).size
                j != i && shared > 0 && shared >= 0.6f * maxOf(lyrics[i].size, lyrics[j].size)
            } -> "Chorus"
            else -> "Verse"
        }
    }
}

private fun sections(lines: List<String>): Pair<List<Block>, Boolean> {
    val expanded = closeUp(lines.map(::cleanChordLine)).flatMap { if (header(it) != null) listOf(it) else inline(it) }
    val hasHeaders = expanded.any { header(it) != null }
    val parts = mutableListOf<Part>()
    var current = Part(null)
    fun close() {
        while (current.lines.isNotEmpty() && current.lines.first().isBlank()) current.lines.removeAt(0)
        while (current.lines.isNotEmpty() && current.lines.last().isBlank()) current.lines.removeAt(current.lines.lastIndex)
        if (current.lines.isNotEmpty()) parts += current
    }
    for (line in expanded) {
        val head = header(line)
        when {
            head != null -> {
                close()
                current = Part(head.first)
                if (head.second.isNotEmpty()) current.lines += head.second
            }
            !hasHeaders && line.isBlank() -> {
                close()
                current = Part(null)
            }
            line.isBlank() && current.lines.lastOrNull()?.isBlank() == true -> Unit
            else -> current.lines += line
        }
    }
    close()
    val structured = hasHeaders || parts.size > 1
    if (!hasHeaders) guessLabels(parts)
    val blocks = parts.map { Block.Section(label = it.label ?: "Verse", text = it.lines.joinToString("\n")) }
    return blocks to structured
}

fun parseSong(text: String): Parsed {
    // Misspelled Nepali words are brought to a standard spelling before anything else reads them.
    var lines = normalise(text).map { NepaliNormalizer().line(it) }
    var title: String? = null
    var artist: String? = null
    var key: String? = null
    var capo = 0
    var bpm: Int? = null
    var signature: String? = null

    // ChordPro directives become headings and details.
    if (lines.any { DIRECTIVE.matches(it.trim()) }) {
        lines = lines.mapNotNull { line ->
            val directive = DIRECTIVE.matchEntire(line.trim())
                ?: return@mapNotNull if (line.startsWith("#")) null else line
            val value = directive.groupValues[2]
            when (directive.groupValues[1].lowercase()) {
                "title", "t" -> { title = value; null }
                "artist", "subtitle", "st" -> { artist = value; null }
                "tempo" -> { bpm = value.toIntOrNull(); null }
                "capo" -> { capo = value.toIntOrNull()?.coerceIn(0, 11) ?: 0; null }
                "time" -> { signature = value; null }
                "key" -> { key = Chord.parse(value)?.symbol; null }
                "start_of_chorus", "soc" -> "[Chorus]"
                "start_of_verse", "sov", "end_of_chorus", "eoc" -> "[Verse]"
                "start_of_bridge", "sob" -> "[Bridge]"
                "comment", "c" -> value
                else -> null
            }
        }
    }

    // "Scale: C | Beat: 4/4" holds two details on one line.
    lines = lines.flatMap { line ->
        val pieces = line.split('|').map { it.trim() }.filter { it.isNotEmpty() }
        if (pieces.size > 1 && pieces.all(::isDetail)) pieces else listOf(line)
    }

    // What stands above the details is the title, then anything else about the song.
    var notes = ""
    val detailAt = lines.indexOfFirst { isDetail(it.trim()) }
    if (title == null && detailAt > 0) {
        val above = lines.subList(0, detailAt).map { it.trim() }.filter { it.isNotEmpty() }
        val plain = above.none { isChordLine(it) || '[' in it || header(it) != null || isTabLine(it) || NAMED.matches(it) }
        if (above.size in 1..3 && plain) {
            title = above.first()
            notes = above.drop(1).joinToString("\n")
            lines = lines.drop(detailAt)
        }
    }

    // Details written as ordinary lines.
    lines = lines.filter { raw ->
        val line = raw.trim()
        val capoMatch = CAPO.matchEntire(line)
        val keyMatch = KEY.matchEntire(line)
        val tempoMatch = TEMPO.matchEntire(line)
        val timeMatch = TIME.matchEntire(line)
        val named = NAMED.matchEntire(line)
        when {
            capoMatch != null -> { capo = capoMatch.groupValues[1].toInt().coerceIn(0, 11); false }
            keyMatch != null -> {
                val minor = keyMatch.groupValues[2].lowercase() in listOf("m", "min", "minor")
                key = plainChord(keyMatch.groupValues[1]) + if (minor) "m" else ""
                false
            }
            tempoMatch != null -> { bpm = tempoMatch.groupValues[1].toInt(); false }
            timeMatch != null -> { signature = timeMatch.groupValues[1]; false }
            named != null -> {
                val value = named.groupValues[2].trim()
                if (named.groupValues[1].lowercase() in listOf("title", "song")) title = value else artist = value
                false
            }
            else -> !IGNORED.matches(line)
        }
    }

    // A first line such as "Song - Artist", followed by a gap.
    val first = lines.indexOfFirst { it.isNotBlank() }
    if (title == null && first >= 0) {
        val line = lines[first].trim()
        val gapAfter = lines.getOrNull(first + 1)?.isBlank() == true
        if (gapAfter && line.length <= 70 && " - " in line && !isChordLine(line) && !isTabLine(line)) {
            title = line.substringBefore(" - ").trim()
            artist = line.substringAfter(" - ").replace(Regex("(?i)\\s*(chords|tabs?|lyrics)\\b.*"), "").trim()
            lines = lines.drop(first + 1)
        }
    }

    // A hymn sheet writes the title alone, then a gap, then the first heading.
    if (title == null) {
        val first = lines.indexOfFirst { it.isNotBlank() }
        if (first >= 0) {
            val line = lines[first].trim()
            val next = lines.drop(first + 1).indexOfFirst { it.isNotBlank() }
            val alone = next > 0
            val heading = next >= 0 && header(lines[first + 1 + next].trim()) != null
            if (alone && heading && line.length <= 60 && tokens(line).size <= 8 && !isChordLine(line) &&
                !isTabLine(line) && line.last() !in ",."
            ) {
                title = line
                lines = lines.drop(first + 1)
            }
        }
    }

    // Chords hidden inside words go on their own lines.
    lines = separateEmbeddedChords(lines).map { if (isChordLine(it)) plainChord(it) else it }

    // Tabs are cut out first; the text between them becomes sections.
    lines = bridgeTabGaps(lines)
    val blocks = mutableListOf<Block>()
    var structured = false
    var from = 0
    for (found in findTabs(lines)) {
        // A tab's range can never start before the end of the previous one,
        // but a reader that ever returns one must not take the app down.
        val (before, known) = sections(lines.subList(from.coerceAtMost(found.first), found.first))
        blocks += before
        blocks += found.tab
        structured = structured || known
        from = found.end
    }
    val (rest, known) = sections(lines.subList(from, lines.size))
    blocks += rest
    structured = structured || known || blocks.any { it is Block.Tab }

    return Parsed(
        blocks = blocks.ifEmpty { listOf(Block.Section(label = "Verse")) },
        title = title?.takeIf { it.isNotBlank() },
        artist = artist?.takeIf { it.isNotBlank() },
        key = key,
        capo = capo,
        bpm = bpm?.coerceIn(30, 300),
        signature = signature?.takeIf { it.matches(Regex("\\d{1,2}/\\d{1,2}")) },
        structured = structured,
        notes = notes,
    )
}

/** Whether pasted text holds anything worth re-formatting. */
fun looksLikeSong(text: String): Boolean = hasEmbeddedChords(normalise(text)) || normalise(text).any {
    isChordLine(it) && tokens(it).size > 0 || isTabLine(it) || header(it) != null ||
        BRACKET.findAll(it).any { m -> Chord.parse(m.groupValues[1]) != null }
}

/**
 * Websites copy a tab with the string lines separated by blank lines — each
 * lone line is too short to read as a system, so the scan found nothing and
 * the paste reported "No tab found". Each maximal run of string lines that
 * are chained by short blank gaps is measured as a whole: when the total is
 * a size the tab scan can read (a multiple of 6 or 4, or 4–7 lines), the
 * gaps close so the scan sees one block; anything else keeps its blanks, so
 * unrelated runs (a guitar system above a ukulele one, dashed page rules)
 * stay exactly as written.
 */
private fun bridgeTabGaps(lines: List<String>): List<String> {
    if (lines.none { it.isBlank() }) return lines
    val out = mutableListOf<String>()
    var i = 0
    while (i < lines.size) {
        if (!isTabLine(lines[i])) { out += lines[i]; i++; continue }
        // the maximal run of string lines chained by gaps of at most 3 blanks
        val run = mutableListOf(lines[i])
        var j = i + 1
        while (j < lines.size) {
            if (isTabLine(lines[j])) { run += lines[j]; j++; continue }
            if (lines[j].isBlank()) {
                var k = j
                while (k < lines.size && lines[k].isBlank()) k++
                if (k < lines.size && isTabLine(lines[k]) && k - j <= 3) { j = k; continue }
            }
            break
        }
        val total = run.size
        if (total % 6 == 0 || total % 4 == 0 || total in 4..7) {
            out += run // one whole system, or a whole number of them: close the gaps
        } else {
            out += lines.subList(i, j) // not a system size — keep the text as written
        }
        i = j
    }
    return out
}
