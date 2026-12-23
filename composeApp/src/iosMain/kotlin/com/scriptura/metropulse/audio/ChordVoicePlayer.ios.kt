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
 * K/N constraint: kotlin.synchronized is JVM-only — the node list is guarded
 * by a kotlinx Mutex instead (this was the one file that failed the whole
 * iOS CI job: the framework build could not resolve `synchronized`).
 * scheduleBuffer's options is a ULong cinterop (NSUInteger), not UInt.
 *
 * Session routing FIXED: the player used to configure its OWN raw
 * AVAudioSession as PlayAndRecord — which (a) opened the microphone for
 * pure chord playback, (b) fought the shared IosAudioSession ref-counting
 * used by the tuner and metronome, and (c) churned the app-wide category
 * every time the tuner released the mic. It now activates through the SAME
 * shared audioPreparePlayback() helper the metronome and the audio-bible
 * streamer use — playback-only, Bluetooth-aware, dedupe-safe. */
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
    private var engineRunning = false
    private val nodes = mutableListOf<AVAudioPlayerNode>()

    private fun ensureEngine(): Boolean {
        audioPreparePlayback()
        /* Key off the ENGINE's real running state, not a cached flag: iOS stops
         * the engine behind our back on every route change (EarPods/BT plug or
         * unplug). A cached true silenced every strum until the app restarted. */
        if (!engine.running) {
            memScoped {
                val err = alloc<ObjCObjectVar<NSError?>>()
                engineRunning = try { engine.startAndReturnError(err.ptr) } catch (_: Exception) { false }
            }
        }
        return engineRunning
    }

    actual fun play(pcm: StereoPcm) {
        scope.launch {
            mutex.withLock {
                if (!ensureEngine()) return@withLock
                val buf = AVAudioPCMBuffer(format, pcm.frames.toUInt()) ?: return@withLock
                buf.frameLength = pcm.frames.toUInt()
                val channels = buf.floatChannelData ?: return@withLock
                val l = channels[0] ?: return@withLock
                val r = channels[1] ?: return@withLock
                for (i in 0 until pcm.frames) { l[i] = pcm.left[i]; r[i] = pcm.right[i] }
                val player = AVAudioPlayerNode()
                engine.attachNode(player)
                engine.connect(player, engine.mainMixerNode, format)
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
