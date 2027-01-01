package com.createsongs.smart

import com.createsongs.theory.Chord
import com.createsongs.theory.isChordLine
import com.createsongs.theory.isDevanagari
import com.createsongs.theory.isMark
import com.createsongs.theory.plainChord
import com.createsongs.theory.tokens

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

/**
 * True when chords are stuck inside words. One chord glued to Nepali text is
 * already certain ("Gतिमी" can only be the chord G over तिमी); Latin words that
 * merely contain chord-like pieces need several before anything is moved.
 */
fun hasEmbeddedChords(lines: List<String>): Boolean {
    val pattern = chordPattern(lines.any { 'ₘ' in it })
    var count = 0
    for (line in lines) {
        if (skip(line)) continue
        for (range in matches(line, pattern)) {
            if (!isInsideWord(line, range)) continue
            count++
            // A Latin capital stuck to Nepali text can only be a chord.
            if (line.getOrNull(range.last + 1)?.let(::isDevanagari) == true) return true
            if (count >= 3) return true
        }
    }
    return false
}

/** One chord of a rebuilt row: its column and text. */
private data class Placed(val column: Int, val chord: String)

private fun placeAll(placed: List<Placed>): String {
    var out = ""
    for (p in placed.sortedBy { it.column }) {
        val at = maxOf(p.column, if (out.isEmpty()) 0 else out.length + 1)
        while (out.length < at) out += ' '
        out += p.chord
    }
    return out
}

/**
 * Rewrites embedded chords as chord lines above their lyrics. When the line
 * above is already a chord row — the usual layout of a hand-written sheet — the
 * chords are slipped into that row, and the chords of that row move left by the
 * letters the split removed, so they stay over their syllables.
 */
fun separateEmbeddedChords(lines: List<String>): List<String> {
    if (!hasEmbeddedChords(lines)) return lines
    val pattern = chordPattern(lines.any { 'ₘ' in it })
    val out = mutableListOf<String>()
    for (line in lines) {
        out += line
        if (skip(line)) continue
        val found = matches(line, pattern)
        if (found.isEmpty()) continue
        out.removeAt(out.lastIndex)
        val lyric = StringBuilder()
        val placed = mutableListOf<Placed>()
        var last = 0
        for (range in found) {
            lyric.append(line.substring(last, range.first))
            placed += Placed(lyric.length, plainChord(line.substring(range)))
            last = range.last + 1
        }
        lyric.append(line.substring(last))
        if (lyric.isBlank()) {
            out += placeAll(placed)
        } else {
            val above = out.lastOrNull()
            if (above != null && isChordLine(above) && !isTabLine(above)) {
                // The row above was aligned with the line before the chords came
                // out of it; pull its chords left to where the words are now.
                val shifted = tokens(above).mapNotNull { token ->
                    val move = found.filter { it.last + 1 <= token.start }.sumOf { it.last - it.first + 1 }
                    Placed(token.start - move, token.text)
                }
                out[out.lastIndex] = placeAll(shifted + placed)
            } else {
                out += placeAll(placed)
            }
            out += lyric.toString().trimEnd()
        }
    }
    return out
}
