package com.chordlib.audio

import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.pow

internal const val SAMPLE_RATE = 44100

/** Approximates DynamicsCompressorNode (threshold -16, knee 12, ratio 3, 4 ms / 250 ms) including its makeup gain. */
internal object Compressor {
    private const val THRESHOLD = -16.0
    private const val KNEE = 12.0
    private const val RATIO = 3.0

    private fun curve(db: Double): Double = when {
        db <= THRESHOLD -> db
        db <= THRESHOLD + KNEE -> db + (1 / RATIO - 1) * (db - THRESHOLD).pow(2) / (2 * KNEE)
        else -> THRESHOLD + KNEE + (1 / RATIO - 1) * KNEE / 2 + (db - THRESHOLD - KNEE) / RATIO
    }

    fun toPcm16(mix: FloatArray): ShortArray {
        val attack = exp(-1.0 / (0.004 * SAMPLE_RATE))
        val release = exp(-1.0 / (0.25 * SAMPLE_RATE))
        val makeup = -curve(0.0) * 0.6
        var reduction = 0.0 // dB, <= 0
        return ShortArray(mix.size) { i ->
            val x = mix[i].toDouble()
            val level = 20 * log10(maxOf(kotlin.math.abs(x), 1e-6))
            val target = curve(level) - level
            val coefficient = if (target < reduction) attack else release
            reduction = target + (reduction - target) * coefficient
            val y = x * 10.0.pow((reduction + makeup) / 20)
            (y.coerceIn(-1.0, 1.0) * 32767).toInt().toShort()
        }
    }
}
