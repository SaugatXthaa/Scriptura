package com.createsongs.audio

import com.createsongs.theory.Chord
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin

const val SAMPLE_RATE = 22050

/** Platform playback of 16-bit mono samples at [SAMPLE_RATE]. */
interface AudioOut {
    fun play(samples: ShortArray, loop: Boolean, volume: Float)
    fun stop()
}

private fun frequency(midi: Int) = 440.0 * 2.0.pow((midi - 69) / 12.0)

/** MIDI notes: a low bass note, then the chord around middle C. [shift] is the capo. */
private fun midiNotes(chord: Chord, shift: Int): List<Int> {
    val bass = 36 + (chord.bass?.chroma ?: chord.root.chroma)
    var last = 47
    val upper = chord.pitches.map { pc ->
        var note = 48 + pc
        while (note <= last) note += 12
        last = note
        note
    }
    return (listOf(bass) + upper).map { it + shift }
}

private fun addChord(out: ShortArray, from: Int, length: Int, chord: Chord, shift: Int) {
    val notes = midiNotes(chord, shift)
    val level = 9000.0 / notes.size
    for (i in 0 until length) {
        if (from + i >= out.size) break
        val t = i.toDouble() / SAMPLE_RATE
        val envelope = minOf(1.0, i / 200.0) * minOf(1.0, (length - i) / 400.0) * exp(-1.6 * t)
        var value = 0.0
        for (note in notes) {
            val phase = 2 * PI * frequency(note) * t
            value += sin(phase) + 0.35 * sin(2 * phase) + 0.15 * sin(3 * phase)
        }
        out[from + i] = (value * level * envelope).toInt().coerceIn(-32767, 32767).toShort()
    }
}

fun chordSound(chord: Chord, shift: Int = 0): ShortArray =
    ShortArray(SAMPLE_RATE * 3 / 2).also { addChord(it, 0, it.size, chord, shift) }

/** Each chord lasts one bar. */
fun progressionSound(chords: List<Chord>, samplesPerBar: Int, shift: Int): ShortArray {
    val out = ShortArray(samplesPerBar * chords.size)
    chords.forEachIndexed { i, chord -> addChord(out, i * samplesPerBar, samplesPerBar, chord, shift) }
    return out
}

/** One bar of clicks with an accented first beat; loop it for a metronome. */
fun metronomeBar(bpm: Int, beats: Int): ShortArray {
    val beat = SAMPLE_RATE * 60 / bpm
    val out = ShortArray(beat * beats)
    for (b in 0 until beats) {
        val hz = if (b == 0) 1600.0 else 1000.0
        for (i in 0 until minOf(800, beat)) {
            out[b * beat + i] = (16000 * sin(2 * PI * hz * i / SAMPLE_RATE) * exp(-i / 150.0)).toInt().toShort()
        }
    }
    return out
}

/** A sustained reference pitch for tuning by ear. */
fun toneSound(midi: Int): ShortArray {
    val out = ShortArray(SAMPLE_RATE * 2)
    val hz = frequency(midi)
    for (i in out.indices) {
        val t = i.toDouble() / SAMPLE_RATE
        val envelope = minOf(1.0, i / 300.0) * minOf(1.0, (out.size - i) / 2000.0) * exp(-.8 * t)
        out[i] = ((sin(2 * PI * hz * t) + .4 * sin(4 * PI * hz * t)) * 11000 * envelope).toInt().toShort()
    }
    return out
}
