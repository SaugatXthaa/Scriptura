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

/* iOS chord player — AVAudioEngine with a fresh AVAudioPlayerNode per strum
 * (fresh nodes overlap, so taps and loops layer exactly like the reference
 * audio graph); the node is detached after the buffer has played out.
 *
 * CRASH FIXED — the AVFAudio exception
 *   'required condition is false: inputNode != nullptr || outputNode != nullptr'
 * killed the app on the VERY FIRST strum of a session: pressing the sound
 * icon on a chord and pressing Play Loop on Progressions both funnel into
 * play() and both died the same way (reference screen recordings show the
 * app dropping straight to the home screen at that exact tap).
 *
 * ROOT CAUSE: the old ensureEngine() called -startAndReturnError BEFORE any
 * node was ever attached. A fresh AVAudioEngine has an EMPTY graph —
 * mainMixerNode and the output chain are only instantiated on first access —
 * and starting a graph with neither an input nor an output node raises that
 * ObjC NSException, which Kotlin try/catch CANNOT intercept (the process is
 * killed by the ObjC unwind; the crashGuard handler below never even sees
 * it). The old try { ... } catch (_: Exception) around startAndReturnError
 * therefore protected nothing.
 *
 * THE FIX — the graph is ALWAYS wired before ANY start, in the exact
 * attach → connect → start order the metronome engine (working on devices
 * since v1.32.0) uses:
 *  1. a persistent silent ANCHOR node is attached+connected on first use and
 *     stays for the engine's whole life — even after every strum node is
 *     detached (the 500 ms cleanup, stop(), or a failed start) the graph
 *     still holds mixer + output, so no later start can ever hit the
 *     empty-graph exception again;
 *  2. each strum's own node is attached+connected BEFORE the start;
 *  3. the engine is started only after wiring, and only when not already
 *     running (keyed off the ENGINE's real running state, not a cached flag —
 *     iOS stops the engine behind our back on every route change).
 * A route-change watcher restarts a stopped engine so a Play Loop keeps
 * strumming across EarPods/BT plug and unplug, mirroring the metronome's
 * restartForRouteChange.
 *
 * One player instance is shared by every instrument (guitar / bass /
 * ukulele / piano) — this single fix covers all four.
 *
 * K/N constraint: kotlin.synchronized is JVM-only — the node list is guarded
 * by a kotlinx Mutex instead. scheduleBuffer's options is a ULong cinterop
 * (NSUInteger), not UInt.
 *
 * Session routing FIXED (earlier round): the player used to configure its
 * OWN raw AVAudioSession as PlayAndRecord — which (a) opened the microphone
 * for pure chord playback, (b) fought the shared IosAudioSession
 * ref-counting used by the tuner and metronome, and (c) churned the
 * app-wide category every time the tuner released the mic. It now activates
 * through the SAME shared audioPreparePlayback() helper the metronome and
 * the audio-bible streamer use — playback-only, Bluetooth-aware,
 * dedupe-safe. */
@OptIn(ExperimentalForeignApi::class)
actual class ChordVoicePlayer actual constructor() {

    private val crashGuard = CoroutineExceptionHandler { _, _ -> }
    private val scope = CoroutineScope(Dispatchers.Default + SupervisorJob() + crashGuard)
    private val mutex = Mutex()
    private val nodesMutex = Mutex()
    private val engine = AVAudioEngine()
    private val format = AVAudioFormat(
        commonFormat = AVAudioPCMFormatFloat32,
        sampleRate = SAMPLE_RATE.toDouble(),
        channels = 2u,
        interleaved = false,
    )!!
    private val nodes = mutableListOf<AVAudioPlayerNode>()

    /* Silent anchor node: attached+connected once, never played, never
     * detached. Its only job is to keep the engine's graph non-empty for the
     * whole life of the player — see the crash note above. */
    private var anchor: AVAudioPlayerNode? = null

    private fun startEngine(): Boolean = memScoped {
        val err = alloc<ObjCObjectVar<NSError?>>()
        try { engine.startAndReturnError(err.ptr) } catch (_: Exception) { false }
    }

    /* Route changed (EarPods plugged/unplugged, BT connect/disconnect):
     * iOS stops the engine behind our back; restart it so an ongoing Play
     * Loop keeps strumming on the new route. Safe by construction: the
     * anchor keeps the graph non-empty, so this start cannot raise the
     * empty-graph exception. Runs on the main queue (IosAudioSession
     * dispatches watchers there), matching the metronome's restart path. */
    private val routeRestarter: () -> Unit = {
        try { if (!engine.running) startEngine() } catch (_: Throwable) {}
    }
    private var routeWatcherRegistered = false

    private fun registerRouteWatcher() {
        if (routeWatcherRegistered) return
        routeWatcherRegistered = IosAudioSession.onRouteChanged(routeRestarter)
    }

    actual fun play(pcm: StereoPcm) {
        scope.launch {
            mutex.withLock {
                audioPreparePlayback()
                val buf = AVAudioPCMBuffer(format, pcm.frames.toUInt()) ?: return@withLock
                buf.frameLength = pcm.frames.toUInt()
                val channels = buf.floatChannelData ?: return@withLock
                val l = channels[0] ?: return@withLock
                val r = channels[1] ?: return@withLock
                for (i in 0 until pcm.frames) { l[i] = pcm.left[i]; r[i] = pcm.right[i] }
                /* 1. anchor first — from here on the graph is never empty */
                if (anchor == null) {
                    val a = AVAudioPlayerNode()
                    engine.attachNode(a)
                    engine.connect(a, engine.mainMixerNode, format)
                    anchor = a
                }
                /* 2. this strum's own node — attached+connected BEFORE any start */
                val player = AVAudioPlayerNode()
                engine.attachNode(player)
                // touching mainMixerNode also materialises the mixer→output chain
                engine.connect(player, engine.mainMixerNode, format)
                /* 3. start only AFTER the graph is wired (never before) */
                if (!engine.running && !startEngine()) {
                    // roll the strum node back so failed starts leave no zombies;
                    // the anchor stays (it is the next attempt's safety net)
                    try { engine.detachNode(player) } catch (_: Exception) {}
                    return@withLock
                }
                registerRouteWatcher()
                player.play()
                try {
                    player.scheduleBuffer(buf, atTime = null, options = 0uL, completionHandler = null)
                } catch (_: Exception) {}
                nodesMutex.withLock { nodes.add(player) }
                scope.launch {
                    delay((pcm.frames * 1000L / pcm.sampleRate).coerceAtLeast(0) + 500)
                    nodesMutex.withLock { nodes.remove(player) }
                    try { player.stop(); engine.detachNode(player) } catch (_: Exception) {}
                }
            }
        }
    }

    actual fun stop() {
        scope.launch {
            mutex.withLock {
                val snapshot = nodesMutex.withLock { val s = nodes.toList(); nodes.clear(); s }
                snapshot.forEach { p -> try { p.stop(); engine.detachNode(p) } catch (_: Exception) {} }
            }
        }
    }
}
