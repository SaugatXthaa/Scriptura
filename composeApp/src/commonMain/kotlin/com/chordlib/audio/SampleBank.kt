package com.chordlib.audio

import com.chordlib.model.Instrument
import com.scriptura.metropulse.core.bundledBinaryAsset
import kotlin.math.abs
import kotlin.math.pow

/** Sampled notes every two semitones (16-bit mono PCM), pitch-shifted by at most one semitone.
 *
 * Integrated build note: the standalone zip read the PCM files through compose
 * resources (`Res.readBytes`); inside MetroPulse the same bytes ship through
 * the app's bundled-asset pipeline (`bundledBinaryAsset` — Android assets /
 * iOS app bundle), the exact mechanism the tuner note samples already use on
 * both platforms. Same files, same relative layout: chords/samples/<instrument>_<midi>.pcm. */
internal class SampleBank {
    private fun range(instrument: Instrument) = when (instrument) {
        Instrument.GUITAR -> 40..80 step 2
        Instrument.BASS -> 28..58 step 2
        Instrument.UKULELE -> 60..82 step 2
        Instrument.PIANO -> error("Piano is synthesized")
    }

    suspend fun note(instrument: Instrument, midi: Int): FloatArray {
        // The piano is synthesized and sounds one octave below the diagram's numbering.
        if (instrument == Instrument.PIANO) return PianoSynth.note(midi - 12)
        val target = midi
        val root = range(instrument).minBy { abs(it - target) }
        val bytes = bundledBinaryAsset("chords/samples/${instrument.name.lowercase()}_$root.pcm")
            ?: error("Missing bundled chord sample chords/samples/${instrument.name.lowercase()}_$root.pcm")
        val source = FloatArray(bytes.size / 2) {
            (((bytes[2 * it + 1].toInt() shl 8) or (bytes[2 * it].toInt() and 0xFF)) / 32768f)
        }
        val ratio = 2.0.pow((target - root) / 12.0)
        return FloatArray(((source.size - 1) / ratio).toInt()) {
            val position = it * ratio
            val i = position.toInt()
            source[i] + (source[i + 1] - source[i]) * (position - i).toFloat()
        }
    }
}
