package com.createsongs.smart

import com.createsongs.theory.Chord
import com.createsongs.theory.isChordLine
import com.createsongs.theory.isDevanagari
import com.createsongs.theory.isMark
import com.createsongs.theory.plainChord

/*
 * Some documents, often PDFs copied as text, put each chord inside the word at
 * the syllable where it changes: "Morn" + G + "ing" reads "MornGing". This
 * pulls the chords out and writes them on a line above the words.
 */

private const val MARKS = "ₘᵐ⁰¹²³⁴⁵⁶⁷⁸⁹♭♯"

private fun chordPattern(subscriptMinor: Boolean): Regex {
    // Where minor is written "ₘ", a plain "m" or "b" after a chord belongs to the word.
    val minor = if (subscriptMinor) "(?:ₘ|ᵐ)?" else "(?:m(?!aj))?"
    val accidental = "(?:[#♯♭]|b(?![a-z]))?"
    return Regex(
        "[A-G]$accidental$minor(?:maj|sus|add|dim|aug)?[0-9⁰¹²³⁴⁵⁶⁷⁸⁹]*(?:(?:sus|add)[0-9⁰¹²³⁴⁵⁶⁷⁸⁹]+)?" +
            "(?:/[A-G]$accidental)?",
    )
}

/** Whether the match at [range] is a chord rather than part of a word. */
private fun isChordAt(line: String, range: IntRange): Boolean {
    val found = line.substring(range)
    if (Chord.parse(plainChord(found)) == null) return false
    val before = line.getOrNull(range.first - 1)
    val after = line.getOrNull(range.last + 1)

    // A word written all in capitals ("VERSE", "BRIDGE") holds no hidden chords.
    var from = range.first
    var to = range.last + 1
    while (from > 0 && line[from - 1].isLetter()) from--
    while (to < line.length && line[to].isLetter()) to++
    val word = line.substring(from, to)
    if (word.length > 2 && word.all { it.isUpperCase() }) return false

    if (before != null && !before.isWhitespace()) return true
    // A Latin capital stuck to Nepali text can only be a chord.
    if (after != null && isDevanagari(after)) return true
    if (found.any { it in MARKS || it == '/' || it == '#' || it.isDigit() }) return true
    // "A day" is a word; "D  I don't" is a chord standing before the line.
    if (found == "A" && after == ' ' && line.getOrNull(range.last + 2)?.isLowerCase() == true) return false
    return after == null || !after.isLetter()
}

private fun matches(line: String, pattern: Regex): List<IntRange> {
    val out = mutableListOf<IntRange>()
    var at = 0
    while (at < line.length) {
        val match = pattern.find(line, at) ?: break
        if (isChordAt(line, match.range)) {
            out += match.range
            at = match.range.last + 1
        } else {
            at = match.range.first + 1
        }
    }
    return out
}

private fun skip(line: String): Boolean =
    '[' in line || isTabLine(line) || isChordLine(line) || isHeading(line)

private fun isInsideWord(line: String, range: IntRange): Boolean =
    line.getOrNull(range.first - 1)?.let { it.isLetter() || isMark(it) } == true ||
        line.getOrNull(range.last + 1)?.let(::isDevanagari) == true

/** True when several chords are stuck inside words. */
fun hasEmbeddedChords(lines: List<String>): Boolean {
    val pattern = chordPattern(lines.any { 'ₘ' in it })
    var count = 0
    for (line in lines) {
        if (skip(line)) continue
        count += matches(line, pattern).count { isInsideWord(line, it) }
        if (count >= 3) return true
    }
    return false
}

/** Rewrites embedded chords as chord lines above their lyrics. Other lines are unchanged. */
fun separateEmbeddedChords(lines: List<String>): List<String> {
    if (!hasEmbeddedChords(lines)) return lines
    val pattern = chordPattern(lines.any { 'ₘ' in it })
    return lines.flatMap { line ->
        if (skip(line)) return@flatMap listOf(line)
        val found = matches(line, pattern)
        if (found.isEmpty()) return@flatMap listOf(line)
        val chords = StringBuilder()
        val lyric = StringBuilder()
        var last = 0
        for (range in found) {
            lyric.append(line.substring(last, range.first))
            if (chords.isNotEmpty() && chords.length >= lyric.length) chords.append(' ')
            while (chords.length < lyric.length) chords.append(' ')
            chords.append(plainChord(line.substring(range)))
            last = range.last + 1
        }
        lyric.append(line.substring(last))
        if (lyric.isBlank()) listOf(chords.toString()) else listOf(chords.toString(), lyric.toString().trimEnd())
    }
}
