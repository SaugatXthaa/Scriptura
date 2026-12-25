package com.chordlib.audio

import com.chordlib.model.Instrument
import com.scriptura.metropulse.core.bundledBinaryAsset
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin

/** Sampled notes every two semitones (16-bit mono PCM), pitch-shifted by at most one semitone.
 *
 * Integrated build note: the standalone zip read the PCM files through compose
 * resources (`Res.readBytes`); inside MetroPulse the same bytes ship through
 * the app's bundled-asset pipeline (`bundledBinaryAsset` — Android assets /
 * iOS app bundle), the exact mechanism the tuner note samples already use on
 * both platforms. Same files, same relative layout: chords/samples/<instrument>_<midi>.pcm.
 *
 * CRASH-SAFETY (the "playing a chord kills the app" class of report): [note]
 * is called inside the engine's render coroutines — it must NEVER throw. A
 * missing or unreadable sample (a truncated sideload, a LiveContainer guest
 * whose host bundle does not carry the app's resources, a storage failure)
 * falls back to a short synthesized tone at the target pitch instead of
 * raising — the strum still sounds, and the process cannot die on an asset. */
internal class SampleBank {
    private fun range(instrument: Instrument) = when (instrument) {
        Instrument.GUITAR -> 40..80 step 2
        Instrument.BASS -> 28..58 step 2
        Instrument.UKULELE -> 60..82 step 2
        Instrument.PIANO -> 48..76 step 2 // never reached: note() synthesizes piano first
    }

    suspend fun note(instrument: Instrument, midi: Int): FloatArray {
        // The piano is synthesized and sounds one octave below the diagram's numbering.
        if (instrument == Instrument.PIANO) return PianoSynth.note(midi - 12)
        val target = midi
        val root = range(instrument).minBy { abs(it - target) }
        val bytes = runCatching {
            bundledBinaryAsset("chords/samples/${instrument.name.lowercase()}_$root.pcm")
        }.getOrNull()
        // A null/empty/corrupt asset can never crash a strum: synthesize instead.
        val source = if (bytes == null || bytes.size < 2) {
            fallbackTone(target)
        } else {
            decodePcm(bytes) ?: fallbackTone(target)
        }
        val ratio = 2.0.pow((target - root) / 12.0)
        val outSize = ((source.size - 1) / ratio).toInt().coerceAtLeast(1)
        return FloatArray(outSize) {
            val position = it * ratio
            val i = position.toInt().coerceAtMost(source.size - 2)
            source[i] + (source[i + 1] - source[i]) * (position - i).toFloat()
        }
    }

    /** little-endian signed 16-bit → float; null when the payload is unusable. */
    private fun decodePcm(bytes: ByteArray): FloatArray? = runCatching {
        FloatArray(bytes.size / 2) {
            (((bytes[2 * it + 1].toInt() shl 8) or (bytes[2 * it].toInt() and 0xFF)) / 32768f)
        }.takeIf { it.isNotEmpty() }
    }.getOrNull()

    /** ~0.9 s sine at the target pitch with a natural exponential decay and
     *  click-free fade-in/out — the emergency stand-in when a sample is not
     *  readable on the device. */
    private fun fallbackTone(midi: Int): FloatArray {
        val freq = 440.0 * 2.0.pow((midi - 69) / 12.0)
        val size = (SAMPLE_RATE * 0.9).toInt()
        val w = 2.0 * PI * freq / SAMPLE_RATE
        return FloatArray(size) { i ->
            val t = i.toDouble() / SAMPLE_RATE
            val env = (1.0 - exp(-t * 30.0)) * exp(-t * 4.5)
            (0.5 * env * sin(w * t)).toFloat()
        }
    }
}
