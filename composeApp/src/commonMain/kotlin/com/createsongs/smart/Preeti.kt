package com.createsongs.smart

import com.createsongs.theory.fixVisualMatra
import com.createsongs.theory.isChordLine

/*
 * Many older Nepali documents use the Preeti font, which stores Nepali letters
 * as Latin characters. This converts the common characters to Unicode. Rare
 * conjuncts may need correcting by hand.
 */

private val WORDS = listOf(
    "cf]" to "ओ", "cf}" to "औ", "cf" to "आ", "c" to "अ", "O{" to "ई", "O" to "इ", "pm" to "ऊ", "p" to "उ",
    "P]" to "ऐ", "P" to "ए", "C" to "ऋ", "km" to "फ", "If" to "क्ष", "if" to "ष", "em" to "झ",
    "f]" to "ो", "f}" to "ौ",
)

private val LETTERS: Map<Char, String> = mapOf(
    's' to "क", 'v' to "ख", 'u' to "ग", '3' to "घ", 'r' to "च", '5' to "छ", 'h' to "ज", '`' to "ञ",
    '6' to "ट", '7' to "ठ", '8' to "ड", '9' to "ढ", '0' to "ण्", 't' to "त", 'y' to "थ", 'b' to "द",
    'w' to "ध", 'g' to "न", 'k' to "प", 'a' to "ब", 'e' to "भ", 'd' to "म", 'o' to "य", '/' to "र",
    'n' to "ल", 'j' to "व", 'z' to "श", ';' to "स", 'x' to "ह", 'q' to "त्र", '1' to "ज्ञ", '4' to "द्ध",
    'S' to "क्", 'V' to "ख्", 'U' to "ग्", 'R' to "च्", 'H' to "ज्", 'T' to "त्", 'Y' to "थ्", 'W' to "ध्",
    'G' to "न्", 'K' to "प्", 'A' to "ब्", 'E' to "भ्", 'D' to "म्", 'N' to "ल्", 'J' to "व्", 'Z' to "श्",
    'X' to "ह्", 'i' to "ष्", ':' to "स्", 'B' to "द्य", 'Q' to "त्त", '2' to "द्द", '>' to "श्र",
    'f' to "ा", 'l' to "ि", 'L' to "ी", '\'' to "ु", '"' to "ू", '[' to "ृ", ']' to "े", '}' to "ै",
    '+' to "ं", 'F' to "ँ", 'M' to "ः", '\\' to "्", '|' to "्र", '.' to "।", '=' to ".", '-' to "(",
    '_' to ")", '<' to "?", '?' to "रु",
    '!' to "१", '@' to "२", '#' to "३", '$' to "४", '%' to "५", '^' to "६", '&' to "७", '*' to "८",
    '(' to "९", ')' to "०",
)

private fun word(text: String): String {
    val out = StringBuilder()
    var i = 0
    while (i < text.length) {
        // "{" is the reph, written after the syllable it belongs in front of.
        if (text[i] == '{') {
            var at = out.length
            while (at > 0 && out[at - 1] in "ािीुूृेैोौंँ") at--
            if (at > 0) at--
            out.insert(at, "र्")
            i++
            continue
        }
        val pair = WORDS.firstOrNull { text.startsWith(it.first, i) }
        if (pair != null) {
            out.append(pair.second)
            i += pair.first.length
        } else {
            out.append(LETTERS[text[i]] ?: text[i].toString())
            i++
        }
    }
    // A half letter followed by the "aa" sign completes it; "ि" is typed first.
    return fixVisualMatra(out.toString().replace("्ा", ""))
}

/** Converts lyric lines; chord lines and section names in English are kept. */
fun preetiToUnicode(text: String): String = text.split('\n').joinToString("\n") { line ->
    val kept = isChordLine(line) || isHeading(line)
    if (kept) line else convertAround(line)
}

private val BRACKETED = Regex("\\[[A-G][#b]?[A-Za-z0-9/+#]*\\]")

/** Converts the words of a line, leaving chords written as [C] untouched. */
private fun convertAround(line: String): String {
    fun convert(part: String) = part.split(' ').joinToString(" ", transform = ::word)
    val out = StringBuilder()
    var last = 0
    for (chord in BRACKETED.findAll(line)) {
        out.append(convert(line.substring(last, chord.range.first))).append(chord.value)
        last = chord.range.last + 1
    }
    out.append(convert(line.substring(last)))
    return out.toString()
}
