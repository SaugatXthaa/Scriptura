package com.chordlib.model

import kotlin.math.pow

data class Quality(val key: String, val names: List<String>, val intervals: List<Int>)

data class ChordId(val root: Int, val quality: String)

data class FretConfig(
    val strings: List<String>,
    val tuning: List<Int>,
    val maxFret: Int,
    val gapMs: Int,
    val strokeWidth: Float,
)

object MusicTheory {
    val ROOT_NAMES = "C C# D Eb E F F# G Ab A Bb B".split(' ')
    val SHARP = "C C# D D# E F F# G G# A A# B".split(' ')
    val FLAT = "C Db D Eb E F Gb G Ab A Bb B".split(' ')

    private val SEMI = mapOf(
        "1" to 0, "b2" to 1, "2" to 2, "b3" to 3, "3" to 4, "4" to 5, "b5" to 6, "5" to 7, "#5" to 8, "6" to 9,
        "bb7" to 9, "b7" to 10, "7" to 11, "9" to 2, "b9" to 1, "#9" to 3, "11" to 5, "#11" to 6, "13" to 9, "b13" to 8,
    )

    private const val RAW =
        "maj|1 3 5;min|1 b3 5;dim|1 b3 b5;aug|1 3 #5;sus2|1 2 5;sus4|1 4 5;5|1 5;6|1 3 5 6;min6|1 b3 5 6;7|1 3 5 b7;" +
            "maj7|1 3 5 7;min7|1 b3 5 b7;dim7|1 b3 b5 bb7;7b5|1 3 b5 b7;7#5|1 3 #5 b7;aug7|1 3 #5 b7;min(maj7)|1 b3 5 7;" +
            "add9|1 3 5 9;min(add9)|1 b3 5 9;9|1 3 5 b7 9;maj9|1 3 5 7 9;min9|1 b3 5 b7 9;7sus9|1 4 5 b7 9;7b9|1 3 5 b7 b9;" +
            "7#9|1 3 5 b7 #9;7alt|1 3 b5 b7 #9;11|1 3 5 b7 9 11;maj11|1 3 5 7 9 11;min11|1 b3 5 b7 9 11;13|1 3 5 b7 9 13;" +
            "maj13|1 3 5 7 9 13;min13|1 b3 5 b7 9 13;7#11|1 3 5 b7 #11;7b13|1 3 5 b7 b13;6/9|1 3 5 6 9;9/6|1 3 5 6 9;" +
            "7sus2|1 2 5 b7;7sus4|1 4 5 b7"

    val QUALITIES: List<Quality> = RAW.split(';').map { entry ->
        val (key, spelled) = entry.split('|')
        val names = spelled.split(' ')
        Quality(key, names, names.map { SEMI.getValue(it) })
    }

    private val byKey = QUALITIES.associateBy { it.key }
    fun quality(key: String): Quality = byKey[key] ?: error("Unknown chord quality: $key")

    fun maskOf(pitchClasses: Iterable<Int>): Int = pitchClasses.fold(0) { m, p -> m or (1 shl p) }

    /** Which chords spell exactly a given pitch-class set. */
    val CHORDS_BY_MASK: Map<Int, List<ChordId>> = (0 until 12)
        .flatMap { r -> QUALITIES.map { q -> maskOf(q.intervals.map { (r + it) % 12 }) to ChordId(r, q.key) } }
        .groupBy({ it.first }, { it.second })

    fun qualityKeys(instrument: Instrument): List<String> = QUALITIES.map { it.key }

    fun fretConfig(instrument: Instrument): FretConfig = when (instrument) {
        Instrument.GUITAR -> FretConfig("E A D G B E".split(' '), listOf(40, 45, 50, 55, 59, 64), 12, 40, 12f)
        Instrument.BASS -> FretConfig("E A D G".split(' '), listOf(28, 33, 38, 43), 9, 50, 16f)
        Instrument.UKULELE -> FretConfig("G C E A".split(' '), listOf(67, 60, 64, 69), 9, 35, 9f)
        Instrument.PIANO -> error("Piano has no fretboard")
    }

    fun strumGapMs(instrument: Instrument): Int = if (instrument == Instrument.PIANO) 30 else fretConfig(instrument).gapMs

    fun midiToFrequency(midi: Int): Double = 440.0 * 2.0.pow((midi - 69) / 12.0)

    fun transposePitchClass(pitchClass: Int, semitones: Int): Int = ((pitchClass + semitones) % 12 + 12) % 12

    fun transposeName(pitchClass: Int, semitones: Int, flat: Boolean): String =
        (if (flat) FLAT else SHARP)[transposePitchClass(pitchClass, semitones)]

    fun displayName(root: String, quality: String): String = when (quality) {
        "maj" -> root
        "min" -> root + "m"
        else -> root + quality
    }

    fun qualityLabel(quality: String): String = when (quality) {
        "maj" -> "major"
        "min" -> "minor"
        else -> quality
    }

    /** "C#" -> "C♯", "Eb" -> "E♭" */
    fun prettyNote(name: String): String =
        name.replace("#", "♯").let { if (it.endsWith("b")) it.dropLast(1) + "♭" else it }

    fun ordinal(n: Int): String {
        val suffix = if (n % 100 in 11..13 || n % 10 > 3) "th" else listOf("th", "st", "nd", "rd")[n % 10]
        return "$n$suffix"
    }
}
