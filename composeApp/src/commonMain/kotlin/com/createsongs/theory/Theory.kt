package com.createsongs.theory

/*
 * Kotlin port of the parts of tonaljs this app needs (note, interval transposition,
 * chord symbol parsing, key suggestions). tonaljs is MIT licensed, (c) 2015 danigb.
 */

private const val LETTERS = "CDEFGAB"
private val LETTER_SEMIS = intArrayOf(0, 2, 4, 5, 7, 9, 11)
private val SHARPS = listOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")
private val FLATS = listOf("C", "Db", "D", "Eb", "E", "F", "Gb", "G", "Ab", "A", "Bb", "B")

data class Note(val step: Int, val alt: Int) {
    val chroma: Int get() = (LETTER_SEMIS[step] + alt).mod(12)
    val name: String get() = LETTERS[step] + if (alt >= 0) "#".repeat(alt) else "b".repeat(-alt)

    /** Move [letterSteps] letters and [semitones] semitones, keeping correct spelling. */
    fun transpose(letterSteps: Int, semitones: Int): Note {
        val newStep = (step + letterSteps).mod(7)
        var newAlt = (chroma + semitones - LETTER_SEMIS[newStep]).mod(12)
        if (newAlt > 6) newAlt -= 12
        return Note(newStep, newAlt)
    }

    /** Same rule as tonal Note.simplify: keeps the sharp/flat direction. */
    fun simplify(): Note = parse(if (alt > 0) SHARPS[chroma] else FLATS[chroma])!!

    companion object {
        fun parse(text: String): Note? {
            if (text.isEmpty()) return null
            val step = LETTERS.indexOf(text[0])
            if (step < 0) return null
            val acc = text.substring(1)
            return when {
                acc.all { it == '#' || it == '♯' } -> Note(step, acc.length)
                acc.all { it == 'b' || it == '♭' } -> Note(step, -acc.length)
                else -> null
            }
        }
    }
}

/** "5P" -> (letter steps, semitones). */
private fun interval(name: String): Pair<Int, Int> {
    val number = name.takeWhile { it.isDigit() }.toInt()
    val quality = name.dropWhile { it.isDigit() }
    val step = (number - 1) % 7
    val perfect = step == 0 || step == 3 || step == 4
    val offset = when (quality) {
        "P", "M" -> 0
        "m" -> -1
        "A" -> 1
        "AA" -> 2
        "d" -> if (perfect) -1 else -2
        else -> 0
    }
    return step to LETTER_SEMIS[step] + offset
}

/** Interval.fromSemitones in tonal: 1P 2m 2M 3m 3M 4P 5d 5P 6m 6M 7m 7M */
private val SEMITONE_STEPS = intArrayOf(0, 1, 1, 2, 2, 3, 4, 4, 5, 5, 6, 6)

private val ALIASES: Map<String, ChordType> = buildMap {
    CHORD_TYPES.forEach { type -> type.aliases.forEach { putIfAbsentCompat(it, type) } }
    CHORD_TYPES.first { it.name == "major" }.let { put("", it) }
}

private fun MutableMap<String, ChordType>.putIfAbsentCompat(key: String, value: ChordType) {
    if (key !in this) put(key, value)
}

/** Spellings that chord sites use beyond tonal's list, e.g. "7sus4add9" or "m(maj7)". */
private val LOOSE = Regex("^(m(?!aj)|min|maj|dim|aug)?(\\d{1,2})?((add|no|maj|sus|[#b+])\\d{1,2}|sus)*$")

private fun looseType(suffix: String): ChordType? {
    val plain = suffix.replace("(", "").replace(")", "").replace("Δ", "maj7").replace("ø", "m7b5").replace("°", "dim")
    ALIASES[plain]?.let { return it }
    val match = LOOSE.matchEntire(plain) ?: return null
    val quality = match.groupValues[1]
    val number = match.groupValues[2].toIntOrNull() ?: 0
    val base = when {
        (quality == "m" || quality == "min") && "maj" in plain -> "mM7"
        quality == "m" || quality == "min" -> if (number >= 7) "m7" else "m"
        quality == "dim" -> "dim"
        quality == "aug" -> "aug"
        "sus" in plain -> if (number >= 7) "7sus4" else "sus4"
        quality == "maj" && number >= 7 -> "maj7"
        number >= 7 -> "7"
        else -> ""
    }
    return ALIASES[base]
}

private val SYMBOL = Regex("^([A-G])(#{1,2}|b{1,2}|♯|♭)?([^/\\s]*(?:/9)?)(?:/([A-G](?:#|b|♯|♭)?))?$")

data class Chord(val root: Note, val suffix: String, val bass: Note?, val intervals: List<String>) {
    val symbol: String get() = root.name + suffix + (bass?.let { "/" + it.name } ?: "")
    val notes: List<Note> get() = intervals.map { val (l, s) = interval(it); root.transpose(l, s) }

    /** Pitch classes, root first. */
    val pitches: List<Int> get() = notes.map { it.chroma }.distinct()
    val isMinor: Boolean get() = "3m" in intervals && "5P" in intervals
    val isDiminished: Boolean get() = "3m" in intervals && "5d" in intervals

    fun transpose(semitones: Int, preferFlats: Boolean? = null): Chord {
        val n = semitones.mod(12)
        if (n == 0) return this
        fun move(note: Note): Note {
            var result = note.transpose(SEMITONE_STEPS[n], n)
            // Avoid E#, B#, Cb, Fb and double accidentals in song charts.
            val awkward = result.alt !in -1..1 || result.name in listOf("E#", "B#", "Cb", "Fb")
            if (awkward) result = result.simplify()
            if (preferFlats != null && result.alt != 0) {
                result = Note.parse((if (preferFlats) FLATS else SHARPS)[result.chroma])!!
            }
            return result
        }
        return copy(root = move(root), bass = bass?.let(::move))
    }

    companion object {
        fun parse(symbol: String): Chord? {
            val match = SYMBOL.matchEntire(plainChord(symbol)) ?: return null
            val (letter, acc, suffix, bass) = match.destructured
            val type = ALIASES[suffix] ?: looseType(suffix) ?: return null
            val root = Note.parse(letter + acc) ?: return null
            return Chord(root, suffix, Note.parse(bass), type.intervals)
        }
    }
}

data class Key(val tonic: String, val minor: Boolean) {
    val label: String get() = "$tonic ${if (minor) "minor" else "major"}"
    val short: String get() = if (minor) "${tonic}m" else tonic
    private val chroma: Int get() = Note.parse(tonic)!!.chroma
    val preferFlats: Boolean
        get() = 'b' in tonic || (minor && tonic in listOf("C", "D", "F", "G")) || (!minor && tonic == "F")

    /** The diatonic triads, spelled for this key. */
    fun chords(): List<String> {
        val root = Note.parse(tonic)!!
        val semis = if (minor) intArrayOf(0, 2, 3, 5, 7, 8, 10) else intArrayOf(0, 2, 4, 5, 7, 9, 11)
        val quality = if (minor) listOf("m", "dim", "", "m", "m", "", "") else listOf("", "m", "m", "", "", "m", "dim")
        return (0..6).map { root.transpose(it, semis[it]).name + quality[it] }
    }

    fun transpose(semitones: Int): Key {
        val pc = (chroma + semitones).mod(12)
        return all.first { it.minor == minor && it.chroma == pc }
    }

    companion object {
        val all: List<Key> =
            listOf("C", "Db", "D", "Eb", "E", "F", "F#", "G", "Ab", "A", "Bb", "B").map { Key(it, false) } +
                listOf("C", "C#", "D", "Eb", "E", "F", "F#", "G", "G#", "A", "Bb", "B").map { Key(it, true) }

        fun fromShort(text: String?): Key? = all.firstOrNull { it.short == text }

        /** Keys ranked by how well the song's chords fit them. */
        fun suggest(chords: List<Chord>, limit: Int = 4): List<Key> {
            if (chords.isEmpty()) return emptyList()
            fun signature(c: Chord) = c.root.chroma to when {
                c.isDiminished -> 2
                c.isMinor -> 1
                else -> 0
            }
            return all.map { key ->
                val diatonic = key.chords().mapNotNull(Chord::parse).map(::signature).toSet()
                val tonic = key.chroma to if (key.minor) 1 else 0
                var score = chords.count { signature(it) in diatonic } * 10
                if (signature(chords.first()) == tonic) score += 8
                if (signature(chords.last()) == tonic) score += 5
                score += chords.count { signature(it) == tonic } * 2
                key to score
            }.sortedByDescending { it.second }.take(limit).map { it.first }
        }
    }
}
