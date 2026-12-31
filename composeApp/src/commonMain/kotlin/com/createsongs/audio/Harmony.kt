package com.createsongs.audio

import com.createsongs.theory.Key

/*
 * Suggests chords for a sung or played phrase from the pitches heard. A single
 * voice doesn't define a chord, so these are suggestions that fit the melody.
 */

/** Frames of pitched sound needed before suggesting anything. */
private const val ENOUGH = 4

private val MAJOR_PROFILE = floatArrayOf(6.35f, 2.23f, 3.48f, 2.33f, 4.38f, 4.09f, 2.52f, 5.19f, 2.39f, 3.66f, 2.29f, 2.88f)
private val MINOR_PROFILE = floatArrayOf(6.33f, 2.68f, 3.52f, 5.38f, 2.60f, 3.53f, 2.54f, 4.75f, 3.98f, 2.69f, 3.34f, 3.17f)

private fun histogram(pitches: List<Int>) = FloatArray(12).also { h -> pitches.forEach { h[it.mod(12)] += 1f } }

private fun chroma(key: Key) = com.createsongs.theory.Note.parse(key.tonic)!!.chroma

/** The key whose usual note mix is closest (Krumhansl profiles). */
fun estimateKey(pitches: List<Int>): Key? {
    if (pitches.size < ENOUGH * 2) return null
    val heard = histogram(pitches)
    fun fit(key: Key): Float {
        val profile = if (key.minor) MINOR_PROFILE else MAJOR_PROFILE
        val tonic = chroma(key)
        var sum = 0f
        for (i in 0 until 12) sum += heard[(tonic + i) % 12] * (profile[i] - 3.5f)
        return sum
    }
    return Key.all.maxByOrNull(::fit)
}

/** The triad of [key] that best covers these pitches; null when too little was heard. */
fun suggestChord(pitches: List<Int>, key: Key): String? {
    if (pitches.size < ENOUGH) return null
    val heard = histogram(pitches)
    return key.chords().filterNot { it.endsWith("dim") }.maxByOrNull { name ->
        val tones = com.createsongs.theory.Chord.parse(name)!!.pitches
        var score = 0f
        for (pc in 0 until 12) score += if (pc in tones) heard[pc] else -heard[pc] * .35f
        score + heard[tones.first()] * .5f
    }
}

/** One sung line with the chords suggested above it, as chord-sheet text. */
fun chordedLine(words: String, pitches: List<Int>, key: Key?): String {
    val text = words.trim()
    if (key == null) return text
    val half = pitches.size / 2
    val first = suggestChord(pitches.take(half), key) ?: suggestChord(pitches, key) ?: return text
    val second = suggestChord(pitches.drop(half), key)
    val chords = StringBuilder(first)
    if (second != null && second != first) {
        // Put the change on the word nearest the middle.
        val middle = text.indexOf(' ', text.length / 2).let { if (it < 0) text.lastIndexOf(' ') else it }
        if (middle >= 0) {
            val column = maxOf(middle + 1, first.length + 1)
            while (chords.length < column) chords.append(' ')
            chords.append(second)
        }
    }
    return "$chords\n$text"
}
