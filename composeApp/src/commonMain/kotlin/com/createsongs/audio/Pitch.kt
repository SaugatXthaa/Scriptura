package com.createsongs.audio

import kotlin.math.log2
import kotlin.math.roundToInt

/** YIN pitch detection for a single note, about 60 to 1200 Hz. Null when unsure or silent. */
fun detectPitch(samples: FloatArray, sampleRate: Int): Float? {
    val longest = sampleRate / 60
    val shortest = sampleRate / 1200
    val window = minOf(2048, samples.size - longest)
    if (window < 512) return null
    var energy = 0f
    for (i in 0 until window) energy += samples[i] * samples[i]
    if (energy / window < 0.00002f) return null

    val normalised = FloatArray(longest + 1) { 1f }
    var sum = 0f
    for (lag in 1..longest) {
        var difference = 0f
        for (i in 0 until window) {
            val d = samples[i] - samples[i + lag]
            difference += d * d
        }
        sum += difference
        normalised[lag] = if (sum == 0f) 1f else difference * lag / sum
    }
    var lag = shortest.coerceAtLeast(2)
    while (lag < longest && normalised[lag] >= 0.15f) lag++
    if (lag >= longest) return null
    while (lag + 1 < longest && normalised[lag + 1] < normalised[lag]) lag++
    // Fit a parabola for a fraction of a sample.
    val a = normalised[lag - 1]
    val b = normalised[lag]
    val c = normalised[lag + 1]
    val bend = a - 2 * b + c
    val exact = if (bend == 0f) lag.toFloat() else lag + (a - c) / (2 * bend)
    return sampleRate / exact
}

data class Tuned(val midi: Int, val cents: Int) {
    val name: String
        get() = listOf("C", "C#", "D", "Eb", "E", "F", "F#", "G", "Ab", "A", "Bb", "B")[midi % 12] + (midi / 12 - 1)
}

fun nearestNote(frequency: Float): Tuned {
    val exact = 69 + 12 * log2(frequency / 440f)
    val midi = exact.roundToInt()
    return Tuned(midi, ((exact - midi) * 100).roundToInt())
}
