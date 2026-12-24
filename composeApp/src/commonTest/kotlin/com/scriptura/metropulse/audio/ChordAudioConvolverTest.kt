package com.scriptura.metropulse.audio

import kotlin.math.abs
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertTrue

/* The recordings' audio glitch was inside FftConvolver: output blocks were
 * assigned instead of overlap-ADDED, discarding the previous block's tail at
 * every hop boundary (~10.8 Hz periodic discontinuity in the reverb send —
 * the crackle under every chord). This suite locks the convolver to the
 * mathematical definition of linear convolution (a direct naive reference),
 * across several block/IR geometries including the production 8192/4096. */
class ChordAudioConvolverTest {

    private fun naiveConvolution(input: FloatArray, ir: FloatArray): FloatArray {
        val out = FloatArray(input.size + ir.size)
        for (b in input.indices) {
            val x = input[b]
            if (x == 0f) continue
            for (j in ir.indices) out[b + j] += x * ir[j]
        }
        return out
    }

    private fun assertMatchesNaive(input: FloatArray, ir: FloatArray, fftSize: Int, tol: Float) {
        val got = FftConvolver(ir, fftSize).process(input)
        val want = naiveConvolution(input, ir)
        assertTrue(got.size == want.size, "output length ${got.size} != ${want.size}")
        var maxDiff = 0f
        for (i in want.indices) {
            val d = abs(got[i] - want[i])
            if (d > maxDiff) maxDiff = d
        }
        assertTrue(maxDiff <= tol, "max abs diff $maxDiff exceeds $tol (fftSize=$fftSize, in=${input.size}, ir=${ir.size})")
    }

    @Test
    fun matchesNaiveConvolutionAcrossBlockGeometries() {
        val r = kotlin.random.Random(42)
        // multi-input-block, multi-IR-block, non-multiples of the hop
        val x1 = FloatArray(1000) { sin(it * 0.031f) * (r.nextFloat() - 0.5f) }
        val h1 = FloatArray(300) { (r.nextFloat() - 0.5f) * 0.2f }
        assertMatchesNaive(x1, h1, 256, 1e-4f)
        // exactly one input block
        val x2 = FloatArray(128) { r.nextFloat() - 0.5f }
        val h2 = FloatArray(128) { r.nextFloat() - 0.5f }
        assertMatchesNaive(x2, h2, 256, 1e-4f)
        // single sample IR tail beyond the last full block
        val x3 = FloatArray(1025) { r.nextFloat() - 0.5f }
        val h3 = FloatArray(129) { (r.nextFloat() - 0.5f) * 0.2f }
        assertMatchesNaive(x3, h3, 512, 1e-3f)
    }

    @Test
    fun matchesNaiveConvolutionAtProductionBlockSize() {
        val r = kotlin.random.Random(7)
        val input = FloatArray(12000) { sin(it * 0.011f) + (r.nextFloat() - 0.5f) }
        val ir = FloatArray(5000) { (r.nextFloat() - 0.5f) * kotlin.math.exp(-it / 1200f) }
        assertMatchesNaive(input, ir, 8192, 2e-3f)
    }
}
