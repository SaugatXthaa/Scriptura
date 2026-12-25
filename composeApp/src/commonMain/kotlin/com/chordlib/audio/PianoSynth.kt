package com.chordlib.audio

import kotlin.math.*
import kotlin.random.Random

/** Additive piano: stiff (slightly sharp) partials, per-partial two-stage decay, hammer thump, body EQ, small room. */
internal object PianoSynth {
    fun note(midi: Int): FloatArray {
        val f = 440.0 * 2.0.pow((midi - 69) / 12.0)
        val ring = (261.6 / f).pow(0.12).coerceIn(0.82, 1.15)
        val length = (1.85 * ring * SAMPLE_RATE).roundToInt()
        val out = FloatArray(length)
        val stiffness = min(0.004, 0.0003 * (f / 261.6).pow(1.4) + 0.00005)
        val count = floor(SAMPLE_RATE / 2.4 / f).toInt().coerceIn(3, 12)
        val amps = List(count) { abs(sin(PI * (it + 1) / 8.2)) / (it + 1.0).pow(1.05) * if (it == 0) 1.15 else 1.0 }
        val norm = 0.3 / sqrt(amps.sumOf { it * it })
        amps.forEachIndexed { i, amp ->
            val n = i + 1
            val hz = f * n * sqrt(1 + stiffness * n * n)
            val speed = 1 + 0.16 * i
            val quick = exp(-speed / (0.27 * ring * SAMPLE_RATE))
            val after = exp(-speed / (0.53 * ring * SAMPLE_RATE))
            val detunes = if (n <= 2) listOf(-0.9, 0.9) else listOf(0.0)
            for (cents in detunes) {
                val step = 2 * PI * hz * 2.0.pow(cents / 1200) / SAMPLE_RATE
                var a = 0.65 * amp * norm / detunes.size
                var b = 0.35 * amp * norm / detunes.size
                for (t in 0 until length) {
                    out[t] += ((a + b) * sin(step * t)).toFloat()
                    a *= quick
                    b *= after
                }
            }
        }
        val k = 1 - exp(-2 * PI * (500 + 1.5 * f) / SAMPLE_RATE)
        var low = 0.0
        for (t in 0 until SAMPLE_RATE * 8 / 100) {
            low += (Random.nextDouble() * 2 - 1 - low) * k
            out[t] += (0.07 * low * exp(-t / (0.01 * SAMPLE_RATE))).toFloat()
        }
        val attack = SAMPLE_RATE * 0.002
        val release = SAMPLE_RATE * 0.05
        for (t in 0 until length) out[t] *= minOf(1.0, t / attack, (length - 1 - t) / release).toFloat()
        bodyEq(out)
        room(out)
        return out
    }

    private enum class Type { HIGHPASS, LOWPASS, PEAK, LOWSHELF, HIGHSHELF }

    private fun bodyEq(data: FloatArray) {
        filter(data, Type.HIGHPASS, 45.0, 0.0)
        filter(data, Type.LOWSHELF, 180.0, 2.5)
        filter(data, Type.PEAK, 320.0, -1.5)
        filter(data, Type.PEAK, 2800.0, 1.2)
        filter(data, Type.HIGHSHELF, 4500.0, -4.0)
        filter(data, Type.LOWPASS, 8500.0, 0.0)
    }

    private fun filter(data: FloatArray, type: Type, hz: Double, db: Double) {
        val w = 2 * PI * hz / SAMPLE_RATE
        val c = cos(w)
        val a = 10.0.pow(db / 40)
        val alpha = sin(w) / 2 * if (type == Type.LOWSHELF || type == Type.HIGHSHELF) sqrt(2.0) else 1.0
        val s = 2 * sqrt(a) * alpha
        val k = when (type) {
            Type.HIGHPASS -> doubleArrayOf((1 + c) / 2, -(1 + c), (1 + c) / 2, 1 + alpha, -2 * c, 1 - alpha)
            Type.LOWPASS -> doubleArrayOf((1 - c) / 2, 1 - c, (1 - c) / 2, 1 + alpha, -2 * c, 1 - alpha)
            Type.PEAK -> doubleArrayOf(1 + alpha * a, -2 * c, 1 - alpha * a, 1 + alpha / a, -2 * c, 1 - alpha / a)
            Type.LOWSHELF -> doubleArrayOf(
                a * (a + 1 - (a - 1) * c + s), 2 * a * (a - 1 - (a + 1) * c), a * (a + 1 - (a - 1) * c - s),
                a + 1 + (a - 1) * c + s, -2 * (a - 1 + (a + 1) * c), a + 1 + (a - 1) * c - s,
            )
            Type.HIGHSHELF -> doubleArrayOf(
                a * (a + 1 + (a - 1) * c + s), -2 * a * (a - 1 + (a + 1) * c), a * (a + 1 + (a - 1) * c - s),
                a + 1 - (a - 1) * c + s, 2 * (a - 1 - (a + 1) * c), a + 1 - (a - 1) * c - s,
            )
        }
        var x1 = 0.0
        var x2 = 0.0
        var y1 = 0.0
        var y2 = 0.0
        for (i in data.indices) {
            val x = data[i].toDouble()
            val y = (k[0] * x + k[1] * x1 + k[2] * x2 - k[4] * y1 - k[5] * y2) / k[3]
            x2 = x1
            x1 = x
            y2 = y1
            y1 = y
            data[i] = y.toFloat()
        }
    }

    /** Four short damped feedback echoes: a small room. */
    private fun room(data: FloatArray) {
        val dry = data.copyOf()
        for (delay in intArrayOf(1117, 1361, 1559, 1801)) {
            val line = FloatArray(delay)
            var damped = 0f
            for (i in dry.indices) {
                val echo = line[i % delay]
                damped += (echo - damped) * 0.4f
                line[i % delay] = dry[i] + damped * 0.7f
                data[i] += echo * 0.03f
            }
        }
    }
}
