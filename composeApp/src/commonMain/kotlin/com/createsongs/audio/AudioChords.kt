package com.createsongs.audio

import kotlin.math.*

data class TimedChord(val startSec: Float, val name: String)
data class TimedLyricSegment(val startSec: Float, val endSec: Float, val text: String)

/** Finds major, minor and seventh chords in mono PCM. */
object AudioChordDetector {
    private const val WINDOW = 4096
    private val NAMES = listOf("C", "C#", "D", "Eb", "E", "F", "F#", "G", "Ab", "A", "Bb", "B")
    private val SHAPES = listOf("" to listOf(0, 4, 7), "m" to listOf(0, 3, 7), "7" to listOf(0, 4, 7, 10))

    fun detect(pcm: FloatArray, rate: Int = 16000): List<TimedChord> {
        val hop = rate / 2
        val hann = FloatArray(WINDOW) { (0.5 - 0.5 * cos(2 * PI * it / (WINDOW - 1))).toFloat() }
        val frames = (0..pcm.size - WINDOW step hop).map { at -> match(chroma(pcm, at, rate, hann)) }
        // Three frames vote, so one odd frame does not show as a chord change.
        val smooth = frames.indices.map { i ->
            val near = frames.subList(maxOf(0, i - 1), minOf(frames.size, i + 2))
            near.groupingBy { it }.eachCount().entries.firstOrNull { it.value >= 2 }?.key ?: frames[i]
        }
        val out = mutableListOf<TimedChord>()
        smooth.forEachIndexed { i, name ->
            if (name != null && name != out.lastOrNull()?.name) out += TimedChord(i * 0.5f, name)
        }
        return out
    }

    private fun chroma(pcm: FloatArray, at: Int, rate: Int, hann: FloatArray): FloatArray {
        val bins = FloatArray(12)
        for (midi in 40..84) {
            val w = 2 * PI * 440.0 * 2.0.pow((midi - 69) / 12.0) / rate
            val k = 2 * cos(w)
            var a = 0.0
            var b = 0.0
            for (n in 0 until WINDOW) {
                val next = pcm[at + n] * hann[n] + k * a - b
                b = a
                a = next
            }
            bins[midi % 12] += sqrt(maxOf(0.0, a * a + b * b - k * a * b)).toFloat()
        }
        return bins
    }

    /** The chord shape closest to [bins] by cosine similarity, or null for silence or noise. */
    private fun match(bins: FloatArray): String? {
        val length = sqrt(bins.fold(0f) { sum, v -> sum + v * v })
        if (length < 1f) return null
        var best: String? = null
        var score = 0.6f
        for (root in 0 until 12) for ((suffix, steps) in SHAPES) {
            val s = steps.fold(0f) { sum, i -> sum + bins[(root + i) % 12] } / (length * sqrt(steps.size.toFloat()))
            if (s > score) {
                score = s
                best = NAMES[root] + suffix
            }
        }
        return best
    }
}

/** Puts each chord change before the word being sung at that time. Words are never split. */
object AudioToChordProMerger {
    fun merge(lyrics: List<TimedLyricSegment>, chords: List<TimedChord>): String {
        var next = 0
        val sheet = lyrics.joinToString("\n") { segment ->
            val words = segment.text.trim().split(Regex("\\s+"))
            val total = words.sumOf { it.length + 1 }
            var before = 0
            words.joinToString(" ") { word ->
                val end = segment.startSec + (segment.endSec - segment.startSec) * (before + word.length + 1) / total
                before += word.length + 1
                var tags = ""
                while (next < chords.size && chords[next].startSec < end) tags += "[${chords[next++].name}]"
                tags + word
            }
        }
        return sheet + chords.drop(next).joinToString("") { " [${it.name}]" }
    }
}
