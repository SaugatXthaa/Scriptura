package com.createsongs.audio

import com.createsongs.data.Block
import com.createsongs.data.Harmonic
import com.createsongs.data.Link
import com.createsongs.data.SlideIn
import com.createsongs.data.TabNote
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

/** Samples per column (an eighth note). */
fun samplesPerStep(bpm: Int, speed: Float = 1f): Int = (SAMPLE_RATE * 30f / (bpm.coerceIn(30, 300) * speed)).toInt()

private fun ramp(x: Float) = x.coerceIn(0f, 1f)

/** Renders the whole tab, including bends, slides, vibrato, hammer-ons and palm mutes. */
fun tabSound(tab: Block.Tab, bpm: Int, speed: Float = 1f): ShortArray {
    val step = samplesPerStep(bpm, speed)
    val mix = FloatArray(step * tab.columns.size + SAMPLE_RATE)
    val random = Random(7)
    for (string in tab.strings.indices) {
        var previousFret: Int? = null
        for (column in tab.columns.indices) {
            val note = tab.columns[column].cells.getOrNull(string) ?: continue
            // Ring until the next note on this string, but not for ever.
            val next = (column + 1 until tab.columns.size).firstOrNull { tab.columns[it].cells.getOrNull(string) != null }
            val long = note.bend > 0f || note.vibrato
            val ring = maxOf(note.hold + 1, if (long) 4 else 2)
            val steps = minOf(ring, (next ?: (column + ring)) - column)
            addNote(mix, column * step, steps * step, tab.midi[string], note, previousFret, random)
            previousFret = note.fret
        }
    }
    return ShortArray(mix.size) { mix[it].toInt().coerceIn(-32767, 32767).toShort() }
}

private fun addNote(mix: FloatArray, from: Int, length: Int, open: Int, note: TabNote, previous: Int?, random: Random) {
    val octave = if (note.harmonic == Harmonic.None) 0 else 12
    val pitch = (open + note.fret + octave).toFloat()
    val seconds = length.toFloat() / SAMPLE_RATE
    val slur = note.link != Link.None
    val decay = if (note.palmMute) 14f else 2.2f
    var phase = 0.0
    for (i in 0 until length) {
        if (from + i >= mix.size) return
        val t = i.toFloat() / SAMPLE_RATE
        var semitones = pitch
        if (note.link == Link.Slide && previous != null) semitones += (previous - note.fret) * (1f - ramp(t / .12f))
        if (note.slideIn != SlideIn.None) {
            semitones += (if (note.slideIn == SlideIn.Up) -3f else 3f) * (1f - ramp(t / .1f))
        }
        if (note.bend > 0f) {
            var bent = note.bend * 2f * ramp(t / (seconds * .35f))
            if (note.push) bent += ramp((t - seconds * .55f) / (seconds * .2f))
            if (note.release) bent *= 1f - ramp((t - seconds * .55f) / (seconds * .3f))
            semitones += bent
        }
        if (note.vibrato && t > seconds * .3f) semitones += .35f * sin(2f * PI.toFloat() * 5.5f * t)
        phase += 2 * PI * 440.0 * 2.0.pow((semitones - 69.0) / 12.0) / SAMPLE_RATE
        val attack = ramp(i / if (slur) 500f else 60f)
        val envelope = attack * ramp((length - i) / 300f) * exp(-decay * t) * (if (slur) .7f else 1f)
        val wave = if (note.dead) {
            (random.nextFloat() * 2f - 1f) * exp(-60f * t)
        } else {
            (sin(phase) + .5 * sin(2 * phase) * exp(-3.0 * t) + .3 * sin(3 * phase) * exp(-6.0 * t)).toFloat()
        }
        mix[from + i] += wave * envelope * 5500f
    }
}
