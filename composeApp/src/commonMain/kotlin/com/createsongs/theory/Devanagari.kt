package com.createsongs.theory

/*
 * Nepali (Devanagari) text. A syllable is made of several code points, so
 * chords must sit at the start of one and widths must be measured, not counted.
 */

private const val VIRAMA = '\u094D'
private const val JOINER = '\u200D'
private const val SHORT_I = '\u093F'

fun isDevanagari(c: Char): Boolean = c in '\u0900'..'\u097F'

/** Vowel signs and other marks drawn as part of the letter before them. */
fun isMark(c: Char): Boolean = c.category == CharCategory.NON_SPACING_MARK ||
    c.category == CharCategory.COMBINING_SPACING_MARK || c.category == CharCategory.ENCLOSING_MARK

private fun isConsonant(c: Char) = c in '\u0915'..'\u0939' || c in '\u0958'..'\u095F'

/** The start of the written unit that contains [index]. */
fun clusterStart(text: String, index: Int): Int {
    var i = index.coerceIn(0, text.length)
    while (i > 0 && i < text.length &&
        (isMark(text[i]) || text[i] == JOINER || text[i - 1] == VIRAMA || text[i - 1] == JOINER)
    ) i--
    return i
}

/** The written units of [text], in order. */
fun clusters(text: String): List<String> {
    val out = mutableListOf<String>()
    var start = 0
    for (i in 1..text.length) {
        if (i == text.length || clusterStart(text, i) == i) {
            out += text.substring(start, i)
            start = i
        }
    }
    return out
}

/**
 * Syllables of a Devanagari word: every written unit that carries a vowel.
 * A vowel sign belongs to the consonant it is written with, so "गाउँछु" is
 * three syllables (गा, उँ, छु), not one per code point.
 */
fun devanagariSyllables(word: String): Int = clusters(word).count { unit ->
    val first = unit.first()
    when {
        first in '\u0904'..'\u0914' -> true
        isConsonant(first) -> !unit.endsWith(VIRAMA)
        else -> false
    }
}

/**
 * Some PDFs store the short "i" sign before its consonant, as it is drawn.
 * A sign with no consonant in front of it is never valid, so move it after.
 */
fun fixVisualMatra(text: String): String {
    if (SHORT_I !in text) return text
    val out = StringBuilder()
    var i = 0
    while (i < text.length) {
        val c = text[i]
        val before = out.lastOrNull()
        val attached = before != null && (isConsonant(before) || before == '\u093C')
        if (c == SHORT_I && !attached && i + 1 < text.length && isConsonant(text[i + 1])) {
            var end = i + 1
            // Take the whole conjunct, e.g. स्त.
            while (end + 2 < text.length && text[end + 1] == VIRAMA && isConsonant(text[end + 2])) end += 2
            out.appendRange(text, i + 1, end + 1).append(SHORT_I)
            i = end + 1
        } else {
            out.append(c)
            i++
        }
    }
    return out.toString()
}
