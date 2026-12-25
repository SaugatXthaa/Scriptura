package com.chordlib.audio

import com.chordlib.model.Instrument
import com.chordlib.model.MusicTheory
import kotlin.math.pow
import kotlin.random.Random
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.yield
import kotlin.concurrent.Volatile

/** OTA hot-reload hooks for the chord audio engine. The defaults reproduce
 *  the exact v1.48.0 sound; the In-App OTA system may retune them at runtime
 *  (com.scriptura.metropulse.ota.applyOtaBundleToChords). */
object ChordAudioTuning {
    /** Global strum-gap override in ms; null = the per-instrument MusicTheory
     *  gaps (guitar 40, bass 50, ukulele 35, piano 30). */
    @Volatile
    var strumGapMsOverride: Int? = null

    /** Sustain-curve exponent scale; 1.0 = the exact built-in curve
     *  (-20 dB at 0.8 s, -40 dB at 1.8 s, silent at 1.85 s). Smaller =
     *  longer sustain, larger = faster decay. */
    @Volatile
    var sustainDecayScale: Double = 1.0
}

/** Schedules strums and plucks. Strum timing is written into the buffer, so it is sample accurate.
 *
 * CRASH-SAFETY: every strum/pluck/prewarm runs inside this engine's own
 * coroutines — an unexpected failure (a platform audio error, a decode edge,
 * anything) must never escape into the process, because an uncaught coroutine
 * exception terminates the app on BOTH platforms. Two nets close that path:
 *  1. a CoroutineExceptionHandler on the scope swallows anything that escapes
 *     a launch (a no-op for the user — the next strum simply retries);
 *  2. the render body itself is wrapped in try/catch(Throwable). */
class ChordAudioEngine(private val player: PcmAudioPlayer = PcmAudioPlayer()) {
    private val crashGuard = CoroutineExceptionHandler { _, _ -> }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default + crashGuard)
    private val bank = SampleBank()
    private val cache = LinkedHashMap<Pair<Instrument, Int>, FloatArray>()
    private val cacheLock = Mutex()
    private var prewarmJob: Job? = null

    /** Overrides the per-instrument delay between strings (guitar 40, bass 50, ukulele 35, piano 30 ms). */
    var strumGapMs: Int? = null
    var humanize: Boolean = true

    /** Renders the notes of the visible chord ahead of time so that a tap sounds at once. */
    fun prewarm(instrument: Instrument, notes: List<Int>) {
        prewarmJob?.cancel()
        prewarmJob = scope.launch {
            for (midi in notes) {
                units(instrument, listOf(midi))
                yield()
            }
        }
    }

    /** [notes] in strum order (Voicing.playOrder). */
    fun strum(instrument: Instrument, notes: List<Int>) {
        if (notes.isEmpty()) return
        runCatching { player.prepare() }
        prewarmJob?.cancel()
        scope.launch {
            try {
                play(instrument, notes, humanize)
            } catch (_: Throwable) {
                // a failed strum must never take the process down — the next
                // press simply renders and plays again
            }
        }
    }

    fun pluck(instrument: Instrument, midi: Int) {
        runCatching { player.prepare() }
        scope.launch {
            try {
                play(instrument, listOf(midi), false)
            } catch (_: Throwable) {
                // same net as strum(): never fatal
            }
        }
    }

    fun stopAll() = player.stopAll()

    fun release() {
        scope.cancel()
        player.release()
    }

    private suspend fun units(instrument: Instrument, notes: List<Int>): List<FloatArray> = cacheLock.withLock {
        val missing = notes.distinct().filter { (instrument to it) !in cache }
        val rendered = coroutineScope {
            missing.map { midi -> async { midi to bank.note(instrument, midi) } }.awaitAll()
        }
        rendered.forEach { (midi, data) -> cache[instrument to midi] = data }
        val result = notes.map { midi ->
            val key = instrument to midi
            val data = cache.remove(key)!!
            cache[key] = data // most recently used goes last
            data
        }
        while (cache.size > CACHE_SIZE) cache.remove(cache.keys.first())
        result
    }

    private suspend fun play(instrument: Instrument, notes: List<Int>, human: Boolean) {
        val level = 0.9f / kotlin.math.sqrt(maxOf(2, notes.size).toFloat())
        val buffers = units(instrument, notes)
        val gap =
            (strumGapMs ?: ChordAudioTuning.strumGapMsOverride ?: MusicTheory.strumGapMs(instrument)) * SAMPLE_RATE / 1000
        val count = notes.size
        val starts = IntArray(count) { k ->
            val jitter = if (human && instrument != Instrument.PIANO) (Random.nextDouble() - 0.5) * 0.004 else 0.0
            maxOf(0, k * gap + (jitter * SAMPLE_RATE).toInt())
        }
        val mix = FloatArray((0 until count).maxOf { starts[it] + buffers[it].size })
        for (k in 0 until count) {
            val velocity = if (human) level * (0.9f + Random.nextFloat() * 0.2f) else level
            val source = buffers[k]
            val start = starts[k]
            for (i in source.indices) mix[start + i] += source[i] * velocity
        }
        player.play(Compressor.toPcm16(if (instrument == Instrument.PIANO) mix else applySustain(mix)), SAMPLE_RATE)
    }

    /** -20 dB at 0.8 s, -40 dB at 1.8 s, faded to silence at 1.85 s, for every
     *  instrument. The exponent scale (OTA-tunable) leaves the curve untouched
     *  at its identity value 1.0. */
    private fun applySustain(mix: FloatArray): FloatArray {
        val scale = ChordAudioTuning.sustainDecayScale
        val length = minOf(mix.size, (SAMPLE_RATE * 1.85).toInt())
        return FloatArray(length) { i ->
            val t = i.toDouble() / SAMPLE_RATE
            val gain = when {
                t < 0.8 -> 10.0.pow(-t / 0.8 * scale)
                t < 1.8 -> 10.0.pow((-1.0 - (t - 0.8)) * scale)
                else -> 0.01 * ((1.85 - t) / 0.05).coerceAtLeast(0.0)
            }
            (mix[i] * gain).toFloat()
        }
    }

    private companion object {
        const val CACHE_SIZE = 48
    }
}
