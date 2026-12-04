package com.scriptura.metropulse.tuner

import kotlin.math.abs
import kotlin.math.log2
import kotlin.math.sqrt

/* Autocorrelation pitch detection with parabolic interpolation — the same
 * algorithm the web tuner uses (work/scriptura/pitchDetect.js). */

fun autoCorrelate(buf: FloatArray, sampleRate: Int): Double {
    val size = buf.size
    var rms = 0.0
    for (i in 0 until size) {
        val v = buf[i].toDouble()
        rms += v * v
    }
    rms = sqrt(rms / size)
    if (rms < 0.01) return -1.0

    var r1 = 0
    var r2 = size - 1
    val thres = 0.2
    for (i in 0 until size / 2) {
        if (abs(buf[i]) < thres) { r1 = i; break }
    }
    for (i in 1 until size / 2) {
        if (abs(buf[size - i]) < thres) { r2 = size - i; break }
    }
    val newSize = r2 - r1
    if (newSize < 2) return -1.0

    val trimmed = FloatArray(newSize)
    for (i in 0 until newSize) trimmed[i] = buf[r1 + i]

    val c = DoubleArray(newSize)
    for (i in 0 until newSize) {
        var sum = 0.0
        for (j in 0 until newSize - i) sum += trimmed[j].toDouble() * trimmed[j + i].toDouble()
        c[i] = sum
    }

    var d = 0
    while (d < newSize - 1 && c[d] > c[d + 1]) d++
    var maxval = -1.0
    var maxpos = -1
    for (i in d until newSize) {
        if (c[i] > maxval) { maxval = c[i]; maxpos = i }
    }
    var t0 = maxpos
    if (t0 <= 0) return -1.0

    val x1 = if (t0 > 0) c[t0 - 1] else 0.0
    val x2 = c[t0]
    val x3 = if (t0 + 1 < newSize) c[t0 + 1] else 0.0
    val a = (x1 + x3 - 2 * x2) / 2.0
    val b = (x3 - x1) / 2.0
    if (a != 0.0) t0 = (t0 - b / (2 * a)).toInt()

    return sampleRate / t0.toDouble()
}

fun centsBetween(freq: Double, target: Double): Double = 1200.0 * log2(freq / target)
