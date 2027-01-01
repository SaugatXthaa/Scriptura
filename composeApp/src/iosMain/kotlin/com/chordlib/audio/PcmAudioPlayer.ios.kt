@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.chordlib.audio

import com.scriptura.metropulse.audio.audioPreparePlayback
import com.scriptura.metropulse.audio.IosAudioSession
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.ObjCObjectVar
import kotlinx.cinterop.alloc
import kotlinx.cinterop.get
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.set
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import platform.AVFAudio.AVAudioEngine
import platform.AVFAudio.AVAudioFormat
import platform.AVFAudio.AVAudioPCMBuffer
import platform.AVFAudio.AVAudioPCMFormatFloat32
import platform.AVFAudio.AVAudioPlayerNode
import platform.Foundation.NSError
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue
import kotlin.concurrent.Volatile
import kotlin.time.TimeSource

/* iOS actual of the chord player: AVAudioEngine + a persistent pool of eight
 * AVAudioPlayerNodes wired ONCE in init (attach → connect → mainMixerNode)
 * BEFORE the engine's first start — the graph is never empty and never
 * mutated afterwards, so no strum can hit the empty-graph ObjC exception and
 * no attach/detach churn can click (the same discipline as the metronome and
 * the old chord player).
 *
 * Every call shape here is byte-for-byte the shape the app's proven iOS audio
 * code uses (ChordVoicePlayer.ios.kt / AudioRouting.ios.kt — compiled and
 * device-verified in v1.41..v1.43): positional connect, commonFormat AVAudioFormat,
 * memScoped NSError handling for startAndReturnError / session activation through
 * the shared audioPreparePlayback() helper (Bluetooth-aware, never opens the mic),
 * stop → schedule → play ordering, options as a ULong cinterop.
 *
 * ONE-SHOT GUARANTEE (user: "the strumming sound is looping for all
 * instruments"; the 12-25 recording shows every strum repeating
 * byte-identical every 1.85 s — exactly the buffer length — with no UI
 * activity, and repeats of different strums stacking on top of each other).
 * The replay is killed STRUCTURALLY now, three independent nets:
 *  1. options = 0 (plain schedule-and-play-once; the node is stopped first,
 *     so its queue is empty and nothing can queue behind).
 *  2. the completion handler stops the node the moment its data has been
 *     played back — unscheduling everything, so nothing can restart it.
 *  3. a delayed stop (buffer length + 250 ms) as the final net.
 * The per-node generation counter keeps nets 2 and 3 from cutting a NEWER
 * strum that recycled the same voice. */
actual class PcmAudioPlayer actual constructor() {
    private val engine = AVAudioEngine()
    // the mixer wants float samples: 44100 Hz mono float32, non-interleaved
    private val format = AVAudioFormat(
        commonFormat = AVAudioPCMFormatFloat32,
        sampleRate = SAMPLE_RATE.toDouble(),
        channels = 1u,
        interleaved = false,
    )!!
    private val nodes = List(8) { AVAudioPlayerNode() }
    private val mutex = Mutex()
    /* strums are scheduled asynchronously on this scope (the exact shape of
     * the app's proven iOS chord player) — the non-suspend play() entry hands
     * the work to a coroutine where the suspending Mutex.withLock is legal */
    private val crashGuard = CoroutineExceptionHandler { _, _ -> }
    private val scope = CoroutineScope(Dispatchers.Default + SupervisorJob() + crashGuard)

    /* Anti-click voice selection (the app's proven chord-player discipline):
     * a RINGING voice is never stopped while a free voice exists — stop()
     * cuts the waveform mid-sample and that discontinuity is heard as a
     * click. Only when every voice rings do we recycle the one that finishes
     * first (already inside the mix's baked-in sustain tail). */
    private val bootMark = TimeSource.Monotonic.markNow()
    private val busyUntil = DoubleArray(nodes.size)
    private val generation = IntArray(nodes.size)
    private fun nowSec(): Double = bootMark.elapsedNow().inWholeMilliseconds / 1000.0

    /* the session-category generation this engine's graph was last built
     * under (-1 = never). prepare() compares it and rebuilds the engine
     * once when the category flipped underneath — the Fretboard mic
     * on/off bug (see the session manager's categoryGeneration). */
    @Volatile private var sessionGenSeen = -1
    /* prepare() runs both from the strum/pluck entry points AND under the
     * playInternal mutex — serialize the stop/start pair itself. Kotlin/Native
     * has no kotlin.synchronized; a tryLock Mutex keeps the entry point
     * non-suspending, and a CONTENDED prepare simply returns: the holder is
     * doing the same rebuild, and playInternal's own prepare() (always under
     * its mutex) re-checks everything right before scheduling. */
    private val prepareMutex = Mutex()

    private fun pickVoice(durationSec: Double): Int {
        for (i in nodes.indices) if (busyUntil[i] <= nowSec()) return i.also { busyUntil[it] = nowSec() + durationSec }
        var oldest = 0
        for (i in 1 until nodes.size) if (busyUntil[i] < busyUntil[oldest]) oldest = i
        busyUntil[oldest] = nowSec() + durationSec
        return oldest
    }

    init {
        for (node in nodes) {
            engine.attachNode(node)
            engine.connect(node, engine.mainMixerNode, format)
        }
    }

    private fun startEngine(): Boolean = memScoped {
        val err = alloc<ObjCObjectVar<NSError?>>()
        try { engine.startAndReturnError(err.ptr) } catch (_: Exception) { false }
    }

    actual fun prepare() {
        if (!prepareMutex.tryLock()) return // contended: the holder is rebuilding
        try {
            // the app's shared playback session activation (category + active,
            // route watchers) — the exact helper the metronome and audio-bible
            // streamer use; safe to call repeatedly. Guarded: a session failure
            // (headphone/DAC route churn, LiveContainer session quirk) must never
            // propagate out of prepare into the caller.
            runCatching { audioPreparePlayback() }
            // SESSION-CATEGORY GUARD (the "mic on, mic off, nothing plays
            // any more" bug): when the Fretboard's mic starts/stops (or any
            // record session in the app flips the category), iOS tears the
            // engine's I/O units down — and `engine.running` can STILL
            // report true for the dead unit, so every later strum was
            // scheduled into silence forever. One clean rebuild per
            // category generation guarantees the graph is fresh.
            val gen = IosAudioSession.categoryGeneration
            if (sessionGenSeen != gen) {
                if (sessionGenSeen != -1 && engine.running) {
                    try { engine.stop() } catch (_: Exception) {}
                }
                sessionGenSeen = gen
            }
            if (engine.running) return
            try {
                engine.prepare() // pre-build the render graph before start (the zip's proven init order)
                if (!startEngine()) {
                    // one hard-reset retry — a stale I/O unit after session
                    // churn can refuse the first start
                    try { engine.reset() } catch (_: Exception) {}
                    if (!startEngine()) engine.stop()
                }
            } catch (_: Exception) {}
        } finally {
            prepareMutex.unlock()
        }
    }

    actual fun play(pcm: ShortArray, sampleRate: Int) {
        if (pcm.isEmpty()) return
        scope.launch {
            try {
                playInternal(pcm)
            } catch (_: Throwable) {
                // final net: ANY failure inside the scheduling path (ObjC
                // state, buffer edge, cancellation race) can never take the
                // process down — the next strum starts fresh
            }
        }
    }

    private suspend fun playInternal(pcm: ShortArray) {
        var voice = -1
        var myGen = 0
        mutex.withLock {
            prepare()
            if (!engine.running) return@withLock
            // a zero-length buffer would raise an ObjC exception inside AVAudioPCMBuffer
            val buffer = AVAudioPCMBuffer(format, pcm.size.toUInt()) ?: return@withLock
            buffer.frameLength = pcm.size.toUInt()
            val samples = buffer.floatChannelData?.get(0) ?: return@withLock
            for (i in pcm.indices) samples[i] = pcm[i] / 32768f
            val idx = pickVoice(pcm.size / SAMPLE_RATE.toDouble())
            val node = nodes[idx]
            myGen = ++generation[idx]
            voice = idx
            try {
                /* stop → schedule → play: scheduleBuffer BEFORE play so the
                 * node's first rendered sample is the buffer's first sample */
                node.stop()
                node.scheduleBuffer(
                    buffer,
                    atTime = null,
                    options = 0uL, // plain one-shot schedule — no loop flag, nothing queued
                    completionHandler = {
                        // net 2: the instant this buffer's data has been
                        // played back, unschedule everything — nothing can
                        // replay. Skipped when a newer strum recycled the
                        // voice (its own nets are live).
                        //
                        // CRASH-SAFETY: this handler runs on AVFoundation's
                        // OWN callback queue — calling stop() on the node
                        // synchronously THERE is a documented crash pattern
                        // (the node is mid-teardown inside its callback; on
                        // several iOS versions it faults or aborts). The stop
                        // is dispatched onto the MAIN queue instead, still
                        // generation-guarded. Net 3 below covers it if the
                        // dispatch never runs.
                        if (generation[idx] == myGen) {
                            dispatch_async(dispatch_get_main_queue()) {
                                if (generation[idx] == myGen) {
                                    runCatching { node.stop() }
                                }
                            }
                        }
                    },
                )
                node.play()
            } catch (_: Exception) {}
        }
        if (voice >= 0) {
            // net 3: even if the completion handler never fires, kill the
            // voice shortly after its buffer has fully rendered
            val node = nodes[voice]
            val idx = voice
            delay(pcm.size * 1000L / SAMPLE_RATE + 250)
            if (generation[idx] == myGen) runCatching { node.stop() }
        }
    }

    actual fun stopAll() = nodes.forEach { try { it.stop() } catch (_: Exception) {} }

    actual fun release() {
        stopAll()
        try { engine.stop() } catch (_: Exception) {}
    }
}
