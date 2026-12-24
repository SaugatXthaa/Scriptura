package com.scriptura.metropulse.audio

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
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import platform.AVFAudio.AVAudioEngine
import platform.AVFAudio.AVAudioFormat
import platform.AVFAudio.AVAudioPCMBuffer
import platform.AVFAudio.AVAudioPCMFormatFloat32
import platform.AVFAudio.AVAudioPlayerNode
import platform.Foundation.NSError
import kotlin.concurrent.Volatile
import kotlin.time.TimeSource

/* iOS chord player — AVAudioEngine + a PERSISTENT POOL of AVAudioPlayerNodes.
 * One player instance is shared by every instrument (guitar / bass / ukulele /
 * piano) — the pool covers all four.
 *
 * v1.42.0 — why the pool replaces the v1.41.0 anchor design:
 *
 * The crash (v1.40.0 and older) is fixed for good: the graph is ALWAYS fully
 * wired — every pool voice attach → connect → mainMixerNode — BEFORE the
 * engine's first -startAndReturnError, so the AVFAudio exception
 *   'required condition is false: inputNode != nullptr || outputNode != nullptr'
 * (a fresh, never-wired engine has neither an input nor an output node; the
 * ObjC NSException it raises cannot be intercepted from Kotlin and killed the
 * app on the very first strum of a session — Play Loop on Progressions AND
 * the sound icon on Chords both died that way) can never happen again, on
 * ANY start path (first strum, failed-start retry, route-change restart).
 *
 * The GLITCHING (v1.41.0 devices: clicks/pops on every strum) is fixed by
 * never mutating the engine graph after it is wired. The v1.41.0 design
 * attached+connected a FRESH AVAudioPlayerNode for every strum and detached
 * it again ~500 ms later — each attach/connect/detach on a RUNNING engine
 * reconfigures the mixer mid-render and that churn is heard as clicks, and
 * it also meant a session of strums grew and shrank the graph hundreds of
 * times. The pool does the opposite: sixteen voices are wired ONCE (they
 * double as the silent anchor that keeps the graph non-empty for the
 * engine's whole life).
 *
 * v1.43.0 — the recordings still glitched with the 6-voice pool because a
 * recycled voice was STOP()ed mid-ring: stop() truncates the waveform at
 * an arbitrary sample and that discontinuity IS a click. With only six
 * voices and 2.0-3.2 s strum buffers, any strumming faster than one chord
 * per ~2 seconds recycled a STILL-RINGING voice, so nearly every Play Loop
 * chord and every quick tap cut one voice hard. The fix mirrors the web
 * reference (strum.ts never stops a ringing source — each buffer simply
 * rings to its baked-in fade-out): a strum takes a FREE voice whenever one
 * exists (sixteen voices ≈ 50 s of layered strums — the reference's own
 * ceiling is far lower) and only when ALL voices are ringing does it
 * recycle the one that finishes FIRST (already inside its baked fade-out,
 * the cut is near-silent). The new buffer is also scheduled BEFORE play()
 * (stop → schedule → play), so the node never renders a silent gap between
 * play() and the first sample. Each strum's PCM additionally ends in an
 * exact-zero master fade (ChordAudio), so every buffer boundary — natural
 * end, recycle cut, route switch — lands on silence.
 *
 * Engine lifecycle mirrors the metronome engine (working on devices since
 * v1.32.0): the engine object, the format and the pool are created LAZILY on
 * first use — construction never touches iOS audio hardware — the engine is
 * started only after the graph is wired and only when it is not already
 * running (keyed off the engine's real running state, not a cached flag —
 * iOS stops the engine behind our back on every audio route change), and a
 * route-change watcher restarts a stopped engine so a Play Loop keeps
 * strumming across EarPods/BT plug and unplug.
 *
 * Session routing: playback-only activation through the SAME shared
 * audioPreparePlayback() helper the metronome and the audio-bible streamer
 * use — Bluetooth-aware, dedupe-safe, never opens the microphone.
 *
 * K/N constraint: kotlin.synchronized is JVM-only — state is guarded by a
 * kotlinx Mutex; scheduleBuffer's options is a ULong cinterop (NSUInteger). */
@OptIn(ExperimentalForeignApi::class)
actual class ChordVoicePlayer actual constructor() {

    private val crashGuard = CoroutineExceptionHandler { _, _ -> }
    private val scope = CoroutineScope(Dispatchers.Default + SupervisorJob() + crashGuard)
    private val mutex = Mutex()

    /* Construction must not touch iOS audio hardware (the same launch-crash
     * rule the metronome engine lives by) — everything below is lazy. */
    private val engine: AVAudioEngine by lazy { AVAudioEngine() }
    private val format: AVAudioFormat by lazy {
        AVAudioFormat(
            commonFormat = AVAudioPCMFormatFloat32,
            sampleRate = SAMPLE_RATE.toDouble(),
            channels = 2u,
            interleaved = false,
        )!!
    }

    /* Sixteen strum voices, wired once and reused for the player's whole
     * life. Wiring the pool BEFORE the first start keeps the engine graph
     * permanently non-empty — the voices are the crash anchor. Sixteen
     * ringing strums ≈ 50 s of layering before the oldest (fade-out tail)
     * voice is ever recycled. */
    private val voiceCount = 16
    private val voices: List<AVAudioPlayerNode> by lazy { List(voiceCount) { AVAudioPlayerNode() } }
    private val wired = BooleanArray(voiceCount)
    /* Monotonic deadline (seconds) at which each voice's scheduled buffer
     * finishes — a voice is FREE once now ≥ busyUntil[i]. */
    private val busyUntil = DoubleArray(voiceCount)
    private val bootMark = TimeSource.Monotonic.markNow()
    private fun nowSec(): Double = bootMark.elapsedNow().inWholeMilliseconds / 1000.0
    @Volatile private var graphReady = false

    /* attach → connect (→ mainMixerNode, which also materialises the
     * mixer→output chain) for every voice, one at a time, tracked so a
     * partially-failed wiring never double-attaches on a retry. */
    private fun ensureGraph(): Boolean {
        if (graphReady) return true
        return try {
            for (i in 0 until voiceCount) {
                if (wired[i]) continue
                engine.attachNode(voices[i])
                engine.connect(voices[i], engine.mainMixerNode, format)
                wired[i] = true
            }
            graphReady = true
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun startEngine(): Boolean = memScoped {
        val err = alloc<ObjCObjectVar<NSError?>>()
        try { engine.startAndReturnError(err.ptr) } catch (_: Exception) { false }
    }

    /* Route changed (EarPods plugged/unplugged, BT connect/disconnect):
     * iOS stops the engine behind our back; restart it so an ongoing Play
     * Loop keeps strumming on the new route. Safe by construction: the pool
     * keeps the graph non-empty, so this start cannot hit the empty-graph
     * exception. IosAudioSession dispatches the notification on the main
     * queue; the actual restart hops into the player's own scope and takes
     * the SAME mutex play()/stop() use, so no two engine starts can ever
     * race each other (AVAudioEngine start/stop from two threads at once
     * can raise an ObjC exception). */
    private val routeRestarter: () -> Unit = {
        scope.launch {
            mutex.withLock {
                try { if (graphReady && !engine.running) startEngine() } catch (_: Throwable) {}
            }
        }
    }
    private var routeWatcherRegistered = false

    private fun registerRouteWatcher() {
        if (routeWatcherRegistered) return
        routeWatcherRegistered = IosAudioSession.onRouteChanged(routeRestarter)
    }

    actual fun play(pcm: StereoPcm) {
        if (pcm.frames <= 0) return // a zero-length buffer would raise an ObjC exception inside AVAudioPCMBuffer
        scope.launch {
            mutex.withLock {
                audioPreparePlayback()
                if (!ensureGraph()) return@withLock
                /* start only AFTER the graph is wired (never before), and
                 * only when iOS has not left it running for us */
                if (!engine.running && !startEngine()) return@withLock
                registerRouteWatcher()
                val buf = AVAudioPCMBuffer(format, pcm.frames.toUInt()) ?: return@withLock
                buf.frameLength = pcm.frames.toUInt()
                val channels = buf.floatChannelData ?: return@withLock
                val l = channels[0] ?: return@withLock
                val r = channels[1] ?: return@withLock
                for (i in 0 until pcm.frames) { l[i] = pcm.left[i]; r[i] = pcm.right[i] }
                /* Voice selection — the anti-click rule: a RINGING voice is
                 * never stopped while a free voice exists (stop() cuts the
                 * waveform mid-sample and that discontinuity is heard as a
                 * click; the web reference never stops a ringing source
                 * either). Only when every voice is ringing do we recycle
                 * the one that finishes first — it is already inside its
                 * baked-in fade-out tail, so the cut lands on near-silence. */
                val now = nowSec()
                var pick = -1
                for (i in 0 until voiceCount) {
                    if (busyUntil[i] <= now) { pick = i; break }
                }
                if (pick < 0) {
                    var oldest = 0
                    for (i in 1 until voiceCount) if (busyUntil[i] < busyUntil[oldest]) oldest = i
                    pick = oldest
                }
                busyUntil[pick] = now + pcm.frames / SAMPLE_RATE.toDouble()
                val v = voices[pick]
                try {
                    /* stop → schedule → play: scheduleBuffer BEFORE play so
                     * the node's first rendered sample is the buffer's first
                     * sample (play-then-schedule left a short silent gap). */
                    v.stop()
                    v.scheduleBuffer(buf, atTime = null, options = 0uL, completionHandler = null)
                    v.play()
                } catch (_: Exception) {}
            }
        }
    }

    actual fun stop() {
        scope.launch {
            mutex.withLock {
                voices.forEachIndexed { i, v ->
                    try { v.stop() } catch (_: Exception) {}
                    busyUntil[i] = 0.0
                }
                if (graphReady) { try { engine.stop() } catch (_: Exception) {} }
            }
        }
    }
}
