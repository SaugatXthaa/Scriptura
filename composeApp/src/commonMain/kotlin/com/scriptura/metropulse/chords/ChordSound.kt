package com.scriptura.metropulse.chords

import com.scriptura.metropulse.audio.ChordAudioEngine
import com.scriptura.metropulse.audio.ChordVoicePlayer
import com.scriptura.metropulse.audio.StereoPcm
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/* Chord sound — the native audio front-end for the chord library. The whole
 * chord strum is rendered offline on a worker (body EQ, room, compressor) and
 * scheduled on the platform player. Renders are cached per (instrument, notes)
 * with a small LRU so repeat taps are instant, exactly like the reference
 * implementation's pluck-buffer cache. */

class ChordSound {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    /* Renders run on a SINGLE LANE of the Default pool. One offline strum is
     * heavy DSP (a few hundred ms of FFT convolution + synthesis on a phone);
     * letting every chord flip land its render on all worker cores starved
     * the UI frame clock — Compose animations (the diagram glide!) froze
     * mid-flight and strums audibly lagged and glitched. One lane keeps the
     * renders FIFO-ordered and serialised, and leaves every other core free
     * for the main thread, so the diagram always animates and audio always
     * plays back smoothly no matter how fast the user flips chords. */
    private val renderLane = @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class) Dispatchers.Default.limitedParallelism(1)
    private val audio = ChordAudioEngine()
    private val player = ChordVoicePlayer()
    private val mutex = Mutex()
    private val cache = LinkedHashMap<String, Deferred<StereoPcm>>()

    private fun key(instrument: String, notes: List<Int>) = "$instrument|${notes.joinToString(",")}"

    /** Starts rendering early (called when the user picks a voicing, not when they tap). */
    fun preload(instrument: String, notes: List<Int>) {
        val k = key(instrument, notes)
        scope.launch {
            mutex.withLock {
                if (cache.containsKey(k)) return@withLock
                cache[k] = scope.async(renderLane) { audio.render(instrument, notes) }
                while (cache.size > 8) { val first = cache.keys.first(); cache.remove(first) }
            }
        }
    }

    fun play(instrument: String, notes: List<Int>) {
        val k = key(instrument, notes)
        scope.launch {
            val pcm = mutex.withLock {
                cache[k]?.let { return@withLock it }
                val d = scope.async(renderLane) { audio.render(instrument, notes) }
                cache[k] = d
                while (cache.size > 8) { val first = cache.keys.first(); cache.remove(first) }
                d
            }.await()
            player.play(pcm)
        }
    }

    fun stop() = player.stop()
}

/** Notes to schedule: string order for fretted instruments (strumMidi), low -> high for piano. */
fun notesToPlay(instrument: ChordInstrumentId, v: ChordVoicing): List<Int> = when {
    instrument == ChordInstrumentId.PIANO -> (v as PianoVoicing).midiNotes
    else -> (v as FretboardVoicing).strumMidi
}
