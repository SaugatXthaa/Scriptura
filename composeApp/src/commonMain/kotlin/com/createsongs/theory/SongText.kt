package com.createsongs.theory

/** A whitespace-separated word on a line, with its column. */
data class Token(val start: Int, val text: String) {
    val end: Int get() = start + text.length
}

private val WORD = Regex("\\S+")
private val SEPARATORS = setOf("|", "-", "/", "%", "x2", "x3", "x4", "N.C.")

fun tokens(line: String): List<Token> = WORD.findAll(line).map { Token(it.range.first, it.value) }.toList()

/**
 * A chord line has at least one real chord, and nothing that could not be a chord.
 * So "Am bm Gm" is a chord line ("bm" stays uncoloured) while "A man" is a lyric.
 */
fun isChordLine(line: String): Boolean {
    val words = tokens(line).filter { it.text !in SEPARATORS }
    return words.any { Chord.parse(it.text) != null } &&
        words.all { Chord.parse(it.text.replaceFirstChar(Char::uppercaseChar)) != null }
}

/**
 * Stray pen marks and box-drawing symbols that recognition picked up beside the
 * chords ("C#m A F# #", "G | Am") stop a row from reading as a chord line. This
 * blanks such tokens — only when what remains is a full chord line — keeping
 * every other character where it was, so the chord columns do not move.
 * Returns null when the line is not a chord line in disguise.
 */
fun chordLineNoiseStripped(line: String): String? {
    if (isChordLine(line)) return null
    val marks = tokens(line).filter { it.text !in SEPARATORS && it.text.all { c -> !c.isLetterOrDigit() } }
    if (marks.isEmpty()) return null
    val chars = line.toCharArray()
    marks.forEach { m -> for (i in m.start until m.end.coerceAtMost(chars.size)) if (chars[i] != '\n') chars[i] = ' ' }
    val cleaned = chars.concatToString()
    return if (isChordLine(cleaned)) cleaned else null
}

/** Chords on one chord line, with their columns. */
fun chordTokens(line: String): List<Pair<Token, Chord>> =
    if (!isChordLine(line)) emptyList()
    else tokens(line).mapNotNull { t -> Chord.parse(t.text)?.let { t to it } }

fun chordsIn(text: String): List<Chord> = text.split('\n').flatMap { line -> chordTokens(line).map { it.second } }

/** Transposes chord lines only, keeping each chord as close to its column as possible. */
fun transposeText(text: String, semitones: Int, preferFlats: Boolean? = null): String =
    text.split('\n').joinToString("\n") { line ->
        if (!isChordLine(line)) return@joinToString line
        val out = StringBuilder()
        for (token in tokens(line)) {
            val word = Chord.parse(token.text)?.transpose(semitones, preferFlats)?.symbol ?: token.text
            val pad = maxOf(token.start - out.length, if (out.isEmpty()) 0 else 1)
            out.append(" ".repeat(pad)).append(word)
        }
        out.toString()
    }

private val VOWELS = Regex("[aeiouy]+")

fun syllables(line: String): Int = tokens(line.lowercase()).sumOf { token ->
    if (token.text.any(::isDevanagari)) return@sumOf devanagariSyllables(token.text)
    val word = token.text.filter { it.isLetter() }
    if (word.isEmpty()) return@sumOf 0
    var count = VOWELS.findAll(word).count()
    if (word.length > 2 && word.endsWith("e") && !word.endsWith("le") && word[word.length - 2] !in "aeiouy") count--
    maxOf(count, 1)
}

/** Rough spelling-based rhyme key: from the last vowel group of the last word. */
fun rhymeKey(line: String): String? {
    val last = tokens(line).lastOrNull()?.text?.filter { it.isLetter() || isMark(it) }
    if (last != null && last.any(::isDevanagari)) return clusters(last).takeLast(1).joinToString("")
    var word = tokens(line.lowercase()).lastOrNull()?.text?.filter { it.isLetter() } ?: return null
    if (word.length > 2 && word.endsWith("e")) word = word.dropLast(1)
    val vowel = VOWELS.findAll(word).lastOrNull() ?: return null
    return word.substring(vowel.range.first)
}

private val PREFIX = Regex("^[A-Ga-g](#|b)?(m|ma|maj|maj7|m7|mi|min|d|di|dim|a|au|aug|s|su|sus|sus2|sus4|ad|add|add9|7|6|9)?$")
private val COMMON_SUFFIXES = listOf("", "m", "7", "maj7", "m7", "sus4", "sus2", "dim", "6", "add9", "aug")

/** Autocomplete for the chord being typed at [cursor]; empty when this isn't a chord line. */
fun chordSuggestions(line: String, cursor: Int): Pair<Token, List<String>>? {
    val words = tokens(line)
    val current = words.firstOrNull { cursor > it.start && cursor == it.end } ?: return null
    if (!PREFIX.matches(current.text)) return null
    val others = words.filter { it != current && it.text !in SEPARATORS }
    if (others.any { Chord.parse(it.text.replaceFirstChar(Char::uppercaseChar)) == null }) return null
    val typed = current.text.replaceFirstChar(Char::uppercaseChar)
    val root = typed.take(if (typed.length > 1 && (typed[1] == '#' || typed[1] == 'b')) 2 else 1)
    val list = COMMON_SUFFIXES.map { root + it }.filter { it.startsWith(typed) }.take(5)
    return if (list.isEmpty()) null else current to list
}
