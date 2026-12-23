package com.scriptura.metropulse.chords

/* Chord theory — line-faithful port of the chord library's engine/theory.ts
 * (the zip reference implementation): qualities, interval spelling, the
 * chord-identity mask table and per-instrument quality lists. */

enum class ChordInstrumentId { GUITAR, BASS, UKULELE, PIANO }

val INSTRUMENTS: List<ChordInstrumentId> =
    listOf(ChordInstrumentId.GUITAR, ChordInstrumentId.BASS, ChordInstrumentId.UKULELE, ChordInstrumentId.PIANO)

val ROOT_NAMES = listOf("C", "C#", "D", "Eb", "E", "F", "F#", "G", "Ab", "A", "Bb", "B")
val SHARP = listOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")
val FLAT = listOf("C", "Db", "D", "Eb", "E", "F", "Gb", "G", "Ab", "A", "Bb", "B")

private val SEMI: Map<String, Int> = mapOf(
    "1" to 0, "b2" to 1, "2" to 2, "b3" to 3, "3" to 4, "4" to 5, "b5" to 6, "5" to 7, "#5" to 8,
    "6" to 9, "bb7" to 9, "b7" to 10, "7" to 11,
    "9" to 2, "b9" to 1, "#9" to 3, "11" to 5, "#11" to 6, "13" to 9, "b13" to 8,
)

class Quality(val key: String, val names: List<String>, val intervals: List<Int>)

// Interval spelling per quality: the single source of truth for every chord formula.
private const val RAW =
    "maj|1 3 5;min|1 b3 5;dim|1 b3 b5;aug|1 3 #5;sus2|1 2 5;sus4|1 4 5;5|1 5;6|1 3 5 6;min6|1 b3 5 6;7|1 3 5 b7;" +
        "maj7|1 3 5 7;min7|1 b3 5 b7;dim7|1 b3 b5 bb7;7b5|1 3 b5 b7;7#5|1 3 #5 b7;aug7|1 3 #5 b7;min(maj7)|1 b3 5 7;" +
        "add9|1 3 5 9;min(add9)|1 b3 5 9;9|1 3 5 b7 9;maj9|1 3 5 7 9;min9|1 b3 5 b7 9;7sus9|1 4 5 b7 9;7b9|1 3 5 b7 b9;" +
        "7#9|1 3 5 b7 #9;7alt|1 3 b5 b7 #9;11|1 3 5 b7 9 11;maj11|1 3 5 7 9 11;min11|1 b3 5 b7 9 11;13|1 3 5 b7 9 13;" +
        "maj13|1 3 5 7 9 13;min13|1 b3 5 b7 9 13;7#11|1 3 5 b7 #11;7b13|1 3 5 b7 b13;6/9|1 3 5 6 9;9/6|1 3 5 6 9;" +
        "7sus2|1 2 5 b7;7sus4|1 4 5 b7"

val QUALITIES: List<Quality> = RAW.split(";").map { s ->
    val (key, n) = s.split("|").let { it[0] to it[1] }
    val names = n.split(" ")
    Quality(key, names, names.map { SEMI.getValue(it) })
}

fun maskOf(pcs: Iterable<Int>): Int { var m = 0; for (p in pcs) m = m or (1 shl p); return m }

fun qualityOf(key: String): Quality = QUALITIES.first { x -> x.key == key }

class RootQuality(val root: Int, val key: String)

// Which (root, quality) pairs spell exactly this set of pitch classes. Used to reject voicings that read as another chord.
val CHORD_BY_MASK: Map<Int, List<RootQuality>> = buildMap {
    for (r in 0 until 12) for (q in QUALITIES) {
        val m = maskOf(q.intervals.map { i -> (r + i) % 12 })
        val list = getOrElse(m) { emptyList() }
        put(m, list + RootQuality(r, q.key))
    }
}

private fun splitList(s: String) = s.split(" ")

val QUALITY_KEYS: Map<ChordInstrumentId, List<String>> = mapOf(
    ChordInstrumentId.GUITAR to QUALITIES.map { q -> q.key },
    ChordInstrumentId.PIANO to QUALITIES.map { q -> q.key },
    ChordInstrumentId.BASS to splitList("maj min 7 maj7 min7 dim dim7 7b5 sus2 sus4 5 6 min6 add9 9 maj9 min9 7sus4 7b9 7#9 13 7#11"),
    ChordInstrumentId.UKULELE to splitList("maj min dim aug sus2 sus4 5 6 min6 7 maj7 min7 dim7 7b5 7#5 aug7 min(maj7) add9 min(add9) 9 maj9 min9 7sus9 7b9 7#9 11 maj11 min11 13 min13"),
)

fun displayName(root: String, key: String): String =
    if (key == "maj") root else if (key == "min") root + "m" else root + key

fun qualityLabel(key: String): String = if (key == "maj") "major" else if (key == "min") "minor" else key

fun ordinal(n: Int): String {
    val suffix = if (n % 100 > 10 && n % 100 < 14) "th"
    else when (n % 10) { 1 -> "st"; 2 -> "nd"; 3 -> "rd"; else -> "th" }
    return n.toString() + suffix
}
