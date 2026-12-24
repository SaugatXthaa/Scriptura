package com.scriptura.metropulse.audio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.log2
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/* Chord strum audio — native offline render of the chord library's
 * src/audio/strum.ts (the zip reference implementation): shaped plucked-string
 * physical model (Karplus-Strong with fractional-delay tuning) for guitar /
 * bass / ukulele, additive piano with stiff-string partials and a felt-hammer
 * thump, per-instrument body EQ, a small convolution room and the master
 * compressor. The whole chord is rendered to stereo PCM here and scheduled on
 * the platform players (AudioTrack / AVAudioPlayerNode) — fully native audio. */

class StereoPcm(val left: FloatArray, val right: FloatArray, val sampleRate: Int) {
    val frames: Int get() = left.size
}

// Per-instrument sound: shaped plucks, body EQ and a small room (strum.ts VOICE).
class ChordVoice(
    val soft: Double, val pick: Double, val t60: Double, val durMs: Int, val vel: Double, val send: Double,
    val sub: Double = 0.0,
    val eq: List<Quad>,
) {
    // (biquad kind, frequency, gain dB, Q) — kinds match SampleSynth.Biquad: 0 lowshelf, 1 peaking, 2 highshelf, 4 lowpass, 5 highpass
    class Quad(val type: Int, val freq: Double, val gain: Double = 0.0, val q: Double = 0.0)
}

val CHORD_VOICE: Map<String, ChordVoice> = mapOf(
    "guitar" to ChordVoice(
        soft = 0.5, pick = 0.14, t60 = 3.2, durMs = 2800, vel = 0.78, send = 0.16,
        eq = listOf(
            ChordVoice.Quad(5, 80.0), ChordVoice.Quad(1, 110.0, 3.5, 1.1), ChordVoice.Quad(1, 260.0, 2.0, 1.0),
            ChordVoice.Quad(1, 2400.0, 1.2, 1.0), ChordVoice.Quad(2, 3800.0, -5.0), ChordVoice.Quad(4, 7000.0),
        ),
    ),
    "bass" to ChordVoice(
        soft = 0.85, pick = 0.3, t60 = 4.5, durMs = 3200, vel = 0.82, send = 0.06, sub = 0.3,
        eq = listOf(
            ChordVoice.Quad(5, 35.0), ChordVoice.Quad(1, 90.0, 3.0, 1.0), ChordVoice.Quad(1, 700.0, -3.0, 1.0),
            ChordVoice.Quad(2, 1500.0, -6.0), ChordVoice.Quad(4, 2200.0),
        ),
    ),
    "ukulele" to ChordVoice(
        soft = 0.72, pick = 0.22, t60 = 1.5, durMs = 2000, vel = 0.8, send = 0.14,
        eq = listOf(
            ChordVoice.Quad(5, 200.0), ChordVoice.Quad(1, 480.0, 3.0, 1.2), ChordVoice.Quad(1, 1200.0, 1.0, 1.0),
            ChordVoice.Quad(2, 3000.0, -6.0), ChordVoice.Quad(4, 5200.0),
        ),
    ),
    "piano" to ChordVoice(
        soft = 0.0, pick = 0.0, t60 = 0.0, durMs = 2600, vel = 0.85, send = 0.14,
        eq = listOf(
            ChordVoice.Quad(5, 45.0), ChordVoice.Quad(0, 180.0, 2.5), ChordVoice.Quad(1, 320.0, -1.5, 1.0),
            ChordVoice.Quad(1, 2800.0, 1.2, 1.0), ChordVoice.Quad(2, 4500.0, -4.0), ChordVoice.Quad(4, 8500.0),
        ),
    ),
)

fun chordGapMs(instrument: String): Int = when (instrument) {
    "piano" -> 30; "bass" -> 50; "ukulele" -> 35; else -> 40
}

class StrumPlan(val starts: List<Int>, val totalMs: Int)

/** Start offsets (ms) of each note and the total length: (noteCount - 1) * gap + noteDuration. */
fun planStrum(count: Int, gap: Int, noteMs: Int): StrumPlan =
    StrumPlan(List(count) { k -> k * gap }, if (count > 0) (count - 1) * gap + noteMs else 0)

/* ── Web-Audio style parameter automation (setValueAtTime / linearRamp / setTargetAtTime) ── */

private class AutoParam(initialValue: Double) {
    private class Event(val time: Double, val type: Int /* 0 set, 1 linear, 2 target */, val value: Double, val tau: Double)
    private val events = mutableListOf(Event(Double.NEGATIVE_INFINITY, 0, initialValue, 0.0))
    private var startVals = doubleArrayOf(initialValue)

    fun setValueAtTime(v: Double, t: Double) { events.add(Event(t, 0, v, 0.0)) }
    fun linearRampToValueAtTime(v: Double, t: Double) { events.add(Event(t, 1, v, 0.0)) }
    fun setTargetAtTime(target: Double, start: Double, tau: Double) { events.add(Event(start, 2, target, tau)) }

    /** Precomputes the value at each event time (segments become exact recurrences). */
    fun freeze() {
        events.sortBy { it.time }
        startVals = DoubleArray(events.size)
        startVals[0] = events[0].value
        for (j in 1 until events.size) {
            val prevT = events[j - 1].time
            val prevV = startVals[j - 1]
            val e = events[j]
            startVals[j] = when (e.type) {
                0, 1 -> e.value
                else -> if (e.time <= prevT) e.value
                else e.value + (prevV - e.value) * exp(-(e.time - prevT) / e.tau)
            }
        }
    }

    fun valueAt(t: Double): Double {
        var k = 0
        for (j in 1 until events.size) { if (events[j].time <= t) k = j else break }
        if (k + 1 < events.size && events[k + 1].type == 1) { // linear ramp towards the next event's value
            val span = events[k + 1].time - events[k].time
            val prog = if (span <= 0.0) 1.0 else (t - events[k].time) / span
            return startVals[k] + (events[k + 1].value - startVals[k]) * prog
        }
        val seg = events[k]
        return when (seg.type) {
            2 -> seg.value + (startVals[k] - seg.value) * exp(-(t - seg.time) / seg.tau)
            else -> seg.value
        }
    }

    /** Fills dst[from until to) with the exact per-sample curve (recurrence within segments). */
    fun fill(dst: FloatArray, from: Int, to: Int, sr: Double) {
        if (from >= to || events.size < 2) return
        var idx = from
        var k = 0
        while (k + 1 < events.size && events[k + 1].time <= idx / sr) k++
        var v = valueAt(idx / sr)
        while (idx < to) {
            val nextT = if (k + 1 < events.size) events[k + 1].time else Double.POSITIVE_INFINITY
            val nextIdx = if (nextT == Double.POSITIVE_INFINITY) to else (nextT * sr).toInt().coerceIn(idx + 1, to)
            val nextIsLinear = k + 1 < events.size && events[k + 1].type == 1
            when {
                nextIsLinear -> { // ramp from here to the next event's value
                    val t0 = events[k].time
                    val slope = if (nextT > t0) (events[k + 1].value - startVals[k]) / (nextT - t0) else 0.0
                    val dt = 1.0 / sr
                    var vv = startVals[k] + slope * (idx / sr - t0)
                    while (idx < nextIdx) { dst[idx] = vv.toFloat(); vv += slope * dt; idx++ }
                    v = events[k + 1].value
                }
                events[k].type == 0 || events[k].type == 1 -> { // constant at the event value
                    val c = startVals[k].toFloat()
                    while (idx < nextIdx) { dst[idx] = c; idx++ }
                    v = startVals[k]
                }
                else -> { // exponential approach towards the target
                    val target = events[k].value
                    val kd = exp(-1.0 / (events[k].tau * sr))
                    var vv = v
                    while (idx < nextIdx) { dst[idx] = vv.toFloat(); vv = target + (vv - target) * kd; idx++ }
                    v = vv
                }
            }
            if (idx >= to) break
            val t = idx / sr
            while (k + 1 < events.size && events[k + 1].time <= t) k++
        }
    }
}

/* ── FFT (iterative radix-2) + partitioned overlap-add convolver ──────────── */

internal class Fft(private val n: Int) {
    private val cosTab = DoubleArray(n / 2)
    private val sinTab = DoubleArray(n / 2)
    private val rev = IntArray(n)

    init {
        for (i in 0 until n / 2) { cosTab[i] = cos(2.0 * PI * i / n); sinTab[i] = sin(2.0 * PI * i / n) }
        var bits = 0; var m = n
        while (m > 1) { m = m shr 1; bits++ }
        for (i in 0 until n) {
            var r = 0; var x = i
            repeat(bits) { r = (r shl 1) or (x and 1); x = x shr 1 }
            rev[i] = r
        }
    }

    /** In-place complex FFT. sign = -1 forward, +1 inverse (with 1/n normalisation). */
    fun transform(re: DoubleArray, im: DoubleArray, inverse: Boolean) {
        for (i in 0 until n) {
            val j = rev[i]
            if (j > i) {
                val tr = re[i]; re[i] = re[j]; re[j] = tr
                val ti = im[i]; im[i] = im[j]; im[j] = ti
            }
        }
        var size = 2
        while (size <= n) {
            val half = size / 2
            val step = n / size
            var i = 0
            while (i < n) {
                var j = 0
                while (j < half) {
                    val l = i + j + half
                    val wIdx = j * step
                    val wRe = cosTab[wIdx]
                    val wIm = if (inverse) sinTab[wIdx] else -sinTab[wIdx]
                    val tre = re[l] * wRe - im[l] * wIm
                    val tim = re[l] * wIm + im[l] * wRe
                    re[l] = re[i + j] - tre; im[l] = im[i + j] - tim
                    re[i + j] += tre; im[i + j] += tim
                    j++
                }
                i += size
            }
            size = size shl 1
        }
        if (inverse) {
            for (i in 0 until n) { re[i] /= n; im[i] /= n }
        }
    }
}

internal class FftConvolver(private val ir: FloatArray, private val fftSize: Int = 8192) {
    private val hop = fftSize / 2
    private val nIrBlocks = ((ir.size + hop - 1) / hop).coerceAtLeast(1)
    private val fft = Fft(fftSize)
    private val hRe = Array(nIrBlocks) { DoubleArray(fftSize) }
    private val hIm = Array(nIrBlocks) { DoubleArray(fftSize) }
    private val accRe = DoubleArray(fftSize)
    private val accIm = DoubleArray(fftSize)

    init {
        for (b in 0 until nIrBlocks) {
            val re = hRe[b]
            for (i in 0 until min(hop, ir.size - b * hop)) re[i] = ir[b * hop + i].toDouble()
            fft.transform(re, hIm[b], inverse = false)
        }
    }

    /** Linear convolution of [input] with the impulse response (overlap-add).
     *  Each input block's spectrum is computed ONCE and cached: every block
     *  overlaps nIrBlocks output blocks and the previous code FFT-ed it again
     *  for each of them — nOut x nIrBlocks forward 4096-pt FFTs per strum.
     *  Measured on the JVM bench: guitar 1131 -> 222 ms, piano 1432 -> 397 ms
     *  (phones were worse — strums audibly lagged behind taps). Identical
     *  arithmetic, identical audio.
     *
     *  v1.43.0 — THE RECORDINGS' AUDIO GLITCH, root-caused: the output
     *  blocks were ASSIGNED (out[i] = acc[i]), not overlap-ADDED. Input
     *  blocks advance by hop (4096) but each block's inverse FFT spans the
     *  full fftSize (8192) — its second half lands in the NEXT block's
     *  span, so the assignment OVERWROTE the previous block's tail with the
     *  next block's head: every 4096 samples (~10.8 Hz) the reverb signal
     *  lost the whole convolution history of the preceding input blocks and
     *  jumped. That periodic discontinuity rode under every strum of every
     *  instrument on BOTH platforms (commonMain) — the "static / crackle on
     *  every chord" of the recordings. The classic overlap-add += is the
     *  textbook fix; verified against a direct naive convolution to 1e-3
     *  (ChordAudioConvolverTest). */
    fun process(input: FloatArray): FloatArray {
        val outLen = input.size + ir.size
        val out = FloatArray(outLen)
        val nIn = ((input.size + hop - 1) / hop).coerceAtLeast(1)
        val nOut = nIn + nIrBlocks - 1
        val xReAll = Array(nIn) { DoubleArray(fftSize) }
        val xImAll = Array(nIn) { DoubleArray(fftSize) }
        for (b in 0 until nIn) {
            val re = xReAll[b]
            val bStart = b * hop
            val copyN = min(hop, input.size - bStart)
            for (i in 0 until copyN) re[i] = input[bStart + i].toDouble()
            fft.transform(re, xImAll[b], inverse = false)
        }
        for (o in 0 until nOut) {
            accRe.fill(0.0); accIm.fill(0.0)
            val oStart = o * hop
            for (j in 0 until nIrBlocks) {
                val b = o - j
                if (b < 0 || b >= nIn) continue
                val xre = xReAll[b]; val xim = xImAll[b]
                val hre = hRe[j]; val him = hIm[j]
                for (k in 0 until fftSize) {
                    val xr = xre[k]; val xi = xim[k]
                    accRe[k] += xr * hre[k] - xi * him[k]
                    accIm[k] += xr * him[k] + xi * hre[k]
                }
            }
            fft.transform(accRe, accIm, inverse = true)
            val copy = min(fftSize, outLen - oStart)
            // overlap-ADD: consecutive output spans overlap by fftSize-hop;
            // the previous block's second half must accumulate, never overwrite
            for (i in 0 until copy) out[oStart + i] += accRe[i].toFloat()
        }
        return out
    }
}

/* Master dynamics: the WebAudio DynamicsCompressor character — soft knee above
 * the threshold, fast attack on transients, slow release, stereo-linked detector. */
internal class Compressor(
    private val sr: Double = SAMPLE_RATE.toDouble(),
    private val threshold: Double = -16.0, private val knee: Double = 12.0, private val ratio: Double = 3.0,
    attackS: Double = 0.004, releaseS: Double = 0.25,
) {
    private val attackCoef = 1.0 - exp(-1.0 / (attackS * sr))
    private val releaseCoef = 1.0 - exp(-1.0 / (releaseS * sr))
    private var detector = 0.0
    private var gain = 1.0

    // Soft-knee curve: knee centred on the threshold (the classic WebAudio compressor formula).
    private fun compressCurve(db: Double): Double {
        val k2 = knee / 2
        return when {
            db < threshold - k2 -> db
            db > threshold + k2 -> threshold + (db - threshold) / ratio
            else -> db + (1.0 / ratio - 1.0) * (db - threshold + k2) * (db - threshold + k2) / (2.0 * knee)
        }
    }

    fun process(left: FloatArray, right: FloatArray) {
        for (i in left.indices) {
            val absValue = max(abs(left[i].toDouble()), abs(right[i].toDouble()))
            val coef = if (absValue > detector) attackCoef else releaseCoef
            detector += (absValue - detector) * coef
            val detDb = 20.0 * log10(max(detector, 1e-8))
            val targetGain = 10.0.pow((compressCurve(detDb) - detDb) / 20.0)
            val gCoef = if (targetGain < gain) attackCoef else releaseCoef
            gain += (targetGain - gain) * gCoef
            left[i] = (left[i] * gain).toFloat()
            right[i] = (right[i] * gain).toFloat()
        }
    }
}

/* ── the engine ────────────────────────────────────────────────────────── */

class ChordAudioEngine(private val sr: Int = SAMPLE_RATE) {
    private val noise: FloatArray = FloatArray((sr * 0.1).toInt()) { (Random.nextDouble() * 2 - 1).toFloat() }
    private val convL: FftConvolver
    private val convR: FftConvolver
    private val plucks = LinkedHashMap<String, FloatArray>() // LRU, 64 entries (strum.ts getPluck)

    init {
        // room(ac): two decorrelated decaying-noise channels, 1.6 s (strum.ts room())
        val len = (sr * 1.6).toInt()
        val irL = FloatArray(len); val irR = FloatArray(len)
        for (c in 0 until 2) {
            val d = if (c == 0) irL else irR
            var lp = 0.0
            for (i in 0 until len) {
                val t = i / sr.toDouble()
                lp += (Random.nextDouble() * 2 - 1 - lp) * 0.3
                d[i] = (lp * exp(-t * 3.6) * min(1.0, t * 120)).toFloat()
            }
        }
        convL = FftConvolver(irL)
        convR = FftConvolver(irR)
    }

    // Plucked string: shaped excitation, pick-position comb, pitch-dependent decay, fractional-delay tuning.
    fun pluckBuffer(f: Double, v: ChordVoice): FloatArray {
        val len = (sr * v.durMs) / 1000
        val D = sr / f - 0.5 - 0.1
        val N = max(4, D.toInt())
        val fr = D - N + 0.1
        val C = (1 - fr) / (1 + fr)
        val line = DoubleArray(N)
        var pv = 0.0; var mean = 0.0
        for (i in 0 until N) { pv = pv * v.soft + (Random.nextDouble() * 2 - 1) * (1 - v.soft); line[i] = pv; mean += pv }
        mean /= N
        for (i in 0 until N) line[i] -= mean
        val e = line.copyOf()
        val pk = max(2, (N * v.pick).roundToInt())
        for (i in 0 until N) line[i] = e[i] - e[(i - pk + N) % N]
        val g = 10.0.pow(-3.0 / (v.t60 * f))
        val o = FloatArray(len)
        var idx = 0; var p2 = 0.0; var ax = 0.0; var ay = 0.0; var peak = 0.0
        for (i in 0 until len) {
            val x = line[idx]; o[i] = x.toFloat()
            val lp = g * (0.5 * x + 0.5 * p2); p2 = x
            val y = C * lp + ax - C * ay; ax = lp; ay = y
            line[idx] = y; idx = (idx + 1) % N
            if (abs(x) > peak) peak = abs(x)
        }
        val fi = (sr * 0.004).toInt().coerceAtLeast(1)
        val fo = (sr * 0.12).toInt().coerceAtLeast(1)
        for (i in 0 until len) {
            val early = i / fi.toDouble()
            val late = (len - i) / fo.toDouble()
            o[i] = (o[i] / (if (peak == 0.0) 1.0 else peak) * 0.85 * min(1.0, min(early, late))).toFloat()
        }
        return o
    }

    // String buffers are cached (least-recently-used, 64 entries) so repeat taps are instant.
    private fun getPluck(instrument: String, midi: Int, v: ChordVoice): FloatArray {
        val id = "$instrument|$midi"
        plucks[id]?.let { hit -> plucks.remove(id); plucks[id] = hit; return hit }
        val b = pluckBuffer(440.0 * 2.0.pow((midi - 69) / 12.0), v)
        plucks[id] = b
        if (plucks.size > 64) plucks.remove(plucks.keys.first())
        return b
    }

    private fun renderPluck(bus: FloatArray, buf: FloatArray, startSample: Int, gain: Double) {
        val n = min(bus.size - startSample, buf.size)
        if (n <= 0) return
        for (i in 0 until n) bus[startSample + i] = (bus[startSample + i] + buf[i] * gain).toFloat()
    }

    private fun renderSub(bus: FloatArray, f: Double, tSec: Double, vel: Double, v: ChordVoice) {
        val gainParam = AutoParam(0.0)
        gainParam.setValueAtTime(0.0, tSec)
        gainParam.linearRampToValueAtTime(v.sub * vel * 0.34, tSec + 0.01)
        gainParam.setTargetAtTime(0.0, tSec + 0.02, 0.7)
        gainParam.freeze()
        val start = (tSec * sr).toInt()
        val end = min(bus.size, ((tSec + 3.0) * sr).toInt())
        if (start >= bus.size) return
        val env = FloatArray(end - start)
        gainParam.fill(env, 0, env.size, sr.toDouble())
        val phaseStep = 2.0 * PI * f / sr
        var phase = 0.0
        for (i in env.indices) {
            bus[start + i] = (bus[start + i] + sin(phase) * env[i]).toFloat()
            phase += phaseStep
        }
    }

    // Additive piano: every partial has its own decay (upper partials fade first), partials sit slightly
    // sharp (string stiffness), a quick "prompt sound" drop then a shorter after-ring, a felt-hammer
    // thump, and a note-level fade so nothing rings on or clicks. Sustain is deliberately short.
    private fun pianoNote(bus: FloatArray, f: Double, tSec: Double, vel: Double, v: ChordVoice) {
        val DUR = v.durMs / 1000.0
        val T60 = min(3.9, max(0.45, 3.8 - 0.5 * log2(f / 130.0)))
        val B = min(0.004, 0.0003 * (f / 261.6).pow(1.4) + 0.00005)
        val N = max(3, min(12, (sr / 2.4 / f).toInt()))
        val amps = DoubleArray(N)
        var energy = 0.0
        for (n in 1..N) {
            val a = abs(sin((PI * n) / 8.2)) / n.toDouble().pow(1.05) * (if (n == 1) 1.15 else 1.0)
            amps[n - 1] = a; energy += a * a
        }
        val norm = 0.17 * vel / sqrt(energy)

        val noteStart = (tSec * sr).toInt()
        val noteEnd = min(bus.size, ((tSec + DUR + 0.8) * sr).toInt())
        if (noteStart >= bus.size) return
        val span = noteEnd - noteStart
        if (span <= 0) return
        val noteMix = FloatArray(span)
        val noteGain = FloatArray(span)
        val noteParam = AutoParam(1.0)
        noteParam.setValueAtTime(1.0, tSec)
        noteParam.setTargetAtTime(0.0, tSec + DUR - 0.4, 0.08)
        noteParam.freeze()
        noteParam.fill(noteGain, 0, span, sr.toDouble())

        for (n in 1..N) {
            val A = amps[n - 1] * norm
            val tau = T60 / (1 + 0.5 * (n - 1)) / 6.9
            val gainParam = AutoParam(0.0)
            gainParam.setValueAtTime(0.0, tSec)
            gainParam.linearRampToValueAtTime(A, tSec + 0.002)
            gainParam.setTargetAtTime(A * 0.42, tSec + 0.002, 0.05 + 0.02 * n)
            gainParam.setTargetAtTime(0.0, tSec + 0.25, tau)
            gainParam.freeze()
            val gEnv = FloatArray(span)
            gainParam.fill(gEnv, 0, span, sr.toDouble())
            val oscFreq = f * n * sqrt(1.0 + B * n * n)
            val detunes = if (n <= 2) doubleArrayOf(-0.9, 0.9) else doubleArrayOf(0.0)
            val oscGain = if (n <= 2) 0.5 else 1.0
            for (dc in detunes) {
                val fq = oscFreq * 2.0.pow(dc / 1200.0)
                val oscStart = tSec + Random.nextDouble() * min(0.004, 1.0 / (f * n))
                val oscStartRel = (oscStart * sr).toInt() - noteStart
                val oscEndRel = min(span, ((tSec + DUR + 0.1) * sr).toInt() - noteStart)
                var i = maxOf(0, oscStartRel)
                if (i >= oscEndRel) continue
                val phaseStep = 2.0 * PI * fq / sr
                var phase = 2.0 * PI * fq * (i.toDouble() / sr - oscStart)
                while (i < oscEndRel) {
                    noteMix[i] = (noteMix[i] + sin(phase) * gEnv[i] * oscGain).toFloat()
                    phase += phaseStep
                    i++
                }
            }
        }

        // note gain + swept lowpass (frequency automated like the WebAudio biquad)
        val lpFreq = AutoParam(9500.0)
        lpFreq.setValueAtTime(min(9500.0, f * 14 * (0.6 + 0.6 * vel)), tSec)
        lpFreq.setTargetAtTime(min(3000.0, f * 4 + 400), tSec, 0.3)
        lpFreq.freeze()
        val freqCurve = FloatArray(span)
        lpFreq.fill(freqCurve, 0, span, sr.toDouble())
        val lp = Biquad(sr.toDouble(), 1000.0, 0.0, 0.4, 4)
        var lastRetune = -1
        for (i in 0 until span) {
            if (i / 32 != lastRetune) { lp.retune(freqCurve[i].toDouble()); lastRetune = i / 32 }
            bus[noteStart + i] += lp.tick(noteMix[i] * noteGain[i])
        }

        // felt-hammer thump: 0.1 s of filtered noise
        val nsFilter = Biquad(sr.toDouble(), 500.0 + f * 1.5, 0.0, 1.0, 4)
        val ngParam = AutoParam(0.0)
        ngParam.setValueAtTime(0.14 * vel, tSec)
        ngParam.setTargetAtTime(0.0, tSec, 0.01)
        ngParam.freeze()
        val nsLen = min(span, noise.size)
        for (i in 0 until nsLen) {
            val filtered = nsFilter.tick(noise[i])
            bus[noteStart + i] += filtered * ngParam.valueAt(tSec + i / sr.toDouble()).toFloat()
        }
    }

    /** Renders one chord strum (notes in strum order; low->high for piano) to stereo PCM. */
    fun render(instrument: String, notes: List<Int>, humanize: Boolean = true): StereoPcm {
        val v = CHORD_VOICE.getValue(instrument)
        val gap = chordGapMs(instrument)
        val plan = planStrum(notes.size, gap, v.durMs)
        val totalSamples = max(1, (((plan.totalMs + 1200) / 1000.0) * sr).toInt())
        val bus = FloatArray(totalSamples)
        val n = notes.size
        val bufs = if (instrument == "piano") null else notes.map { m -> getPluck(instrument, m, v) }
        notes.forEachIndexed { k, m ->
            val f = 440.0 * 2.0.pow((m - 69) / 12.0)
            val t = 0.05 + plan.starts[k] / 1000.0
            if (instrument == "piano") {
                val vel = v.vel + (if (humanize) (Random.nextDouble() - 0.5) * 0.08 else 0.0)
                pianoNote(bus, f, t, vel, v)
            } else {
                val jitter = if (humanize) (Random.nextDouble() - 0.5) * 0.004 else 0.0
                val vel = min(1.0, v.vel + (if (humanize) 0.2 * (1 - k.toDouble() / max(1, n - 1)) + (Random.nextDouble() - 0.5) * 0.1 else 0.0))
                renderPluck(bus, bufs!![k], ((t + jitter) * sr).toInt(), 0.34 * vel)
                if (v.sub > 0) renderSub(bus, f, t + jitter, vel, v)
            }
        }

        // per-instrument body EQ chain
        var node = bus
        for (quad in v.eq) {
            val b = Biquad(sr.toDouble(), quad.freq, quad.gain, if (quad.q == 0.0) 1.0 else quad.q, quad.type)
            node = b.process(node)
        }

        // small room: the EQ'd send feeds two decorrelated decaying-noise IRs
        val send = FloatArray(node.size) { i -> node[i] * v.send.toFloat() }
        val wetL = convL.process(send)
        val wetR = convR.process(send)

        val left = FloatArray(node.size)
        val right = FloatArray(node.size)
        for (i in node.indices) { left[i] = node[i] + wetL[i]; right[i] = node[i] + wetR[i] }
        Compressor().process(left, right)

        /* v1.43.0 glitch fixes, applied to the finished stereo mix:
         *
         * 1. PEAK GUARD — the summed strums (six plucks at 40 ms spacing +
         *    sub oscillators + the room send) reach |peak| > 1.0 on full
         *    chords. iOS Float32 buffers go to the DAC unguarded: samples
         *    beyond ±1.0 hard-clip on the device output and every chord
         *    attack is heard as crackle/distortion. Normalising the few
         *    chords that peak above 0.95 is inaudible as a loudness change
         *    but makes clipping impossible (Android's float→16-bit clamp
         *    stops flat-topping for the same reason).
         * 2. MASTER TAIL FADE — the render ends at bus length (last pluck +
         *    1200 ms), where the room tail is still a hair above zero; the
         *    buffer then ends (or is recycled by the player) and that last
         *    non-zero sample steps to silence. A 240 ms linear fade to an
         *    exact zero ends EVERY rendered strum on true silence, so every
         *    buffer boundary — natural end, voice recycle, stop() — is
         *    click-free by construction. */
        var peak = 0.0f
        for (i in left.indices) {
            val a = if (abs(left[i]) > abs(right[i])) abs(left[i]) else abs(right[i])
            if (a > peak) peak = a
        }
        if (peak > 0.95f) {
            val k = 0.95f / peak
            for (i in left.indices) { left[i] = (left[i] * k); right[i] = (right[i] * k) }
        }
        val tailN = min(left.size, (sr * 0.24).toInt())
        if (tailN > 1) {
            val s0 = left.size - tailN
            for (i in 0 until tailN) {
                // linear 1 → 0 INCLUSIVE: the very last sample is an exact 0,
                // so no buffer boundary can ever step from non-zero to silence
                val g = (tailN - 1 - i).toFloat() / (tailN - 1).toFloat()
                left[s0 + i] *= g; right[s0 + i] *= g
            }
        }
        return StereoPcm(left, right, sr)
    }
}
