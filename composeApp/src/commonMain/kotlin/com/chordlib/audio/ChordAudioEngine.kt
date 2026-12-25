package com.chordlib.audio

import com.chordlib.model.Instrument
import com.chordlib.model.MusicTheory
import kotlin.math.pow
import kotlin.random.Random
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

/** Schedules strums and plucks. Strum timing is written into the buffer, so it is sample accurate. */
class ChordAudioEngine(private val player: PcmAudioPlayer = PcmAudioPlayer()) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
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
        player.prepare()
        prewarmJob?.cancel()
        scope.launch { play(instrument, notes, humanize) }
    }

    fun pluck(instrument: Instrument, midi: Int) {
        player.prepare()
        scope.launch { play(instrument, listOf(midi), false) }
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
        val gap = (strumGapMs ?: MusicTheory.strumGapMs(instrument)) * SAMPLE_RATE / 1000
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

    /** -20 dB at 0.8 s, -40 dB at 1.8 s, faded to silence at 1.85 s, for every instrument. */
    private fun applySustain(mix: FloatArray): FloatArray {
        val length = minOf(mix.size, (SAMPLE_RATE * 1.85).toInt())
        return FloatArray(length) { i ->
            val t = i.toDouble() / SAMPLE_RATE
            val gain = when {
                t < 0.8 -> 10.0.pow(-t / 0.8)
                t < 1.8 -> 10.0.pow(-1.0 - (t - 0.8))
                else -> 0.01 * ((1.85 - t) / 0.05).coerceAtLeast(0.0)
            }
            (mix[i] * gain).toFloat()
        }
    }

    private companion object {
        const val CACHE_SIZE = 48
    }
}
