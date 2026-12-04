package com.scriptura.metropulse.audio

import com.scriptura.metropulse.core.ClickType
import com.scriptura.metropulse.core.EqValues
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/* Common PCM synthesis — the same five MetroPulse click sounds and the same
 * 3-band EQ chain as the web app (lowshelf 320 → peaking 1200 → highshelf 4200),
 * rendered to Int16 PCM. Platform engines (AudioTrack / AVAudioPlayerNode)
 * schedule these buffers sample-accurately. */

const val SAMPLE_RATE = 44100

/* RBJ biquad; gain in dB */
internal class Biquad(fs: Double, f0: Double, gainDb: Double, q: Double, kind: Int /*0 shelfLow,1 peak,2 shelfHigh,3 bandpass*/) {
    private var b0 = 0.0; private var b1 = 0.0; private var b2 = 0.0
    private var a0 = 1.0; private var a1 = 0.0; private var a2 = 0.0
    private var x1 = 0.0; private var x2 = 0.0; private var y1 = 0.0; private var y2 = 0.0

    init {
        val w0 = 2.0 * PI * f0 / fs
        val cw = kotlin.math.cos(w0)
        val sw = sin(w0)
        val A = 10.0.pow(gainDb / 40.0)
        when (kind) {
            0 -> { // lowshelf, S = 1
                val alpha = sw / 2.0 * sqrt(2.0)
                val sq = 2.0 * sqrt(A) * alpha
                b0 = A * ((A + 1) + (A - 1) * cw + sq)
                b1 = -2.0 * A * ((A - 1) + (A + 1) * cw)
                b2 = A * ((A + 1) + (A - 1) * cw - sq)
                a0 = (A + 1) - (A - 1) * cw + sq
                a1 = 2.0 * ((A - 1) - (A + 1) * cw)
                a2 = (A + 1) - (A - 1) * cw - sq
            }
            1 -> { // peaking
                val alpha = sw / (2.0 * q)
                b0 = 1.0 + alpha * A
                b1 = -2.0 * cw
                b2 = 1.0 - alpha * A
                a0 = 1.0 + alpha / A
                a1 = -2.0 * cw
                a2 = 1.0 - alpha / A
            }
            2 -> { // highshelf, S = 1
                val alpha = sw / 2.0 * sqrt(2.0)
                val sq = 2.0 * sqrt(A) * alpha
                b0 = A * ((A + 1) - (A - 1) * cw + sq)
                b1 = 2.0 * A * ((A - 1) - (A + 1) * cw)
                b2 = A * ((A + 1) + (A - 1) * cw - sq)
                a0 = (A + 1) + (A - 1) * cw + sq
                a1 = -2.0 * ((A - 1) + (A + 1) * cw)
                a2 = (A + 1) + (A - 1) * cw - sq
            }
            else -> { // bandpass, constant 0 dB peak gain
                val alpha = sw / (2.0 * q)
                b0 = alpha
                b1 = 0.0
                b2 = -alpha
                a0 = 1.0 + alpha
                a1 = -2.0 * cw
                a2 = 1.0 - alpha
            }
        }
        b0 /= a0; b1 /= a0; b2 /= a0; a1 /= a0; a2 /= a0
    }

    fun process(input: FloatArray): FloatArray {
        val out = FloatArray(input.size)
        for (i in input.indices) {
            val x = input[i].toDouble()
            val y = b0 * x + b1 * x1 + b2 * x2 - a1 * y1 - a2 * y2
            x2 = x1; x1 = x; y2 = y1; y1 = y
            out[i] = y.toFloat()
        }
        return out
    }
}

private fun envelope(total: Int, attackS: Double, decayS: Double, peak: Double): FloatArray {
    val env = FloatArray(total)
    val attackN = (attackS * SAMPLE_RATE).toInt().coerceAtLeast(1)
    val decayN = (decayS * SAMPLE_RATE).toDouble()
    for (i in 0 until total) {
        val v = if (i < attackN) peak * i / attackN
        else peak * (0.0001 / peak).pow(min(1.0, (i - attackN) / decayN))
        env[i] = v.toFloat()
    }
    return env
}

/* One hit as floating PCM (pre-EQ). */
fun renderHitRaw(type: ClickType, accent: Boolean, pitchMul: Double, stickF: Double, masterVolume: Double): FloatArray {
    val s = type
    val accentF = if (s == ClickType.DRUM) 1.18 else 1.32
    val vol = masterVolume * (if (accent) 1.5 else 1.0) * s.g
    val dur = s.d + 0.08
    val total = (dur * SAMPLE_RATE).toInt()
    if (s == ClickType.STICK) {
        // band-passed noise burst, pitch set by the little stick slider
        val noise = FloatArray(total) { (Random.nextDouble() * 2 - 1).toFloat() }
        val bp = Biquad(SAMPLE_RATE.toDouble(), (stickF * pitchMul * (if (accent) 1.25 else 1.0)).coerceIn(400.0, 6000.0), 0.0, 1.4, 3)
        val filtered = bp.process(noise)
        val env = envelope(total, 0.001, 0.05, vol)
        for (i in 0 until total) filtered[i] *= env[i]
        return filtered
    }
    val out = FloatArray(total)
    val f0 = s.f * pitchMul * (if (accent) accentF else 1.0)
    var phase = 0.0
    val env = envelope(total, 0.002, s.d + 0.03, vol)
    for (i in 0 until total) {
        val t = i / SAMPLE_RATE.toDouble()
        val f = when (s) {
            ClickType.PING -> f0 * 1.18 * exp(-ln(1.18) * min(1.0, t / 0.09))
            ClickType.BLOCK -> f0 * 1.22 * exp(kotlin.math.ln(0.72 / 1.22) * min(1.0, t / 0.05))
            ClickType.DRUM -> f0 * exp(kotlin.math.ln(0.55) * min(1.0, t / 0.11))
            else -> f0
        }
        phase += 2.0 * PI * f / SAMPLE_RATE
        val v = if (s == ClickType.CLICK) {
            if ((phase % (2.0 * PI)) < PI) 1.0 else -1.0   // square
        } else sin(phase)
        out[i] = (v * env[i]).toFloat()
    }
    return out
}

/* Full render: hit → 3-band EQ chain → Int16 PCM. */
fun renderBeatPcm16(
    type: ClickType,
    accent: Boolean,
    volume: Double,
    eqOn: Boolean,
    eq: EqValues,
    stickF: Double,
): ShortArray {
    val pitchMul = if (eqOn) 2.0.pow(eq.pitch / 12.0) else 1.0
    var samples = renderHitRaw(type, accent, pitchMul, stickF, volume)
    if (eqOn) {
        samples = Biquad(SAMPLE_RATE.toDouble(), 320.0, eq.low, 1.0, 0).process(samples)
        samples = Biquad(SAMPLE_RATE.toDouble(), 1200.0, eq.mid, 1.0, 1).process(samples)
        samples = Biquad(SAMPLE_RATE.toDouble(), 4200.0, eq.high, 1.0, 2).process(samples)
    }
    val pcm = ShortArray(samples.size)
    for (i in samples.indices) {
        var v = samples[i]
        if (v > 1f) v = 1f else if (v < -1f) v = -1f
        pcm[i] = (v * 32767f).toInt().toShort()
    }
    return pcm
}
