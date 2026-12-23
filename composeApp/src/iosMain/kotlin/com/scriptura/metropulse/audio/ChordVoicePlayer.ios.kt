package com.scriptura.metropulse.audio

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.ObjCObjectVar
import kotlinx.cinterop.alloc
import kotlinx.cinterop.get
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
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
import platform.AVFAudio.AVAudioSession
import platform.AVFAudio.AVAudioSessionCategoryOptionDefaultToSpeaker
import platform.AVFAudio.AVAudioSessionCategoryPlayAndRecord
import platform.AVFAudio.setActive
import platform.Foundation.NSError

/* iOS chord player — AVAudioEngine with a fresh AVAudioPlayerNode per strum
 * (fresh nodes overlap, so taps and loops layer exactly like the reference
 * audio graph); the node is detached after the buffer has played out. */
@OptIn(ExperimentalForeignApi::class)
actual class ChordVoicePlayer actual constructor() {

    private val scope = CoroutineScope(Dispatchers.Default + SupervisorJob())
    private val mutex = Mutex()
    private val engine = AVAudioEngine()
    private val format = AVAudioFormat(
        commonFormat = AVAudioPCMFormatFloat32,
        sampleRate = SAMPLE_RATE.toDouble(),
        channels = 2u,
        interleaved = false,
    )!!
    private var sessionReady = false
    private var engineRunning = false
    private val nodes = mutableListOf<AVAudioPlayerNode>()

    private fun activateSession() {
        if (sessionReady) return
        try {
            memScoped {
                val err = alloc<ObjCObjectVar<NSError?>>()
                val session = AVAudioSession.sharedInstance()
                session.setCategory(
                    AVAudioSessionCategoryPlayAndRecord,
                    withOptions = AVAudioSessionCategoryOptionDefaultToSpeaker,
                    error = err.ptr,
                )
                session.setActive(true, error = err.ptr)
            }
            sessionReady = true
        } catch (_: Exception) {
        }
    }

    private fun ensureEngine(): Boolean {
        activateSession()
        memScoped {
            val err = alloc<ObjCObjectVar<NSError?>>()
            if (!engineRunning && engine.startAndReturnError(err.ptr)) engineRunning = true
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
                    player.scheduleBuffer(buf, atTime = null, options = 0u, completionHandler = null)
                } catch (_: Exception) {}
                synchronized(nodes) { nodes.add(player) }
                scope.launch {
                    delay((pcm.frames * 1000L / pcm.sampleRate).coerceAtLeast(0) + 500)
                    synchronized(nodes) { nodes.remove(player) }
                    try { player.stop(); engine.detachNode(player) } catch (_: Exception) {}
                }
            }
        }
    }

    actual fun stop() {
        scope.launch {
            mutex.withLock {
                val snapshot = synchronized(nodes) { val s = nodes.toList(); nodes.clear(); s }
                snapshot.forEach { p -> try { p.stop(); engine.detachNode(p) } catch (_: Exception) {} }
            }
        }
    }
}
