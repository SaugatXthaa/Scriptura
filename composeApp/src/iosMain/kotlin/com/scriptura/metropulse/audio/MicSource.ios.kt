package com.scriptura.metropulse.audio

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.ObjCObjectVar
import kotlinx.cinterop.alloc
import kotlinx.cinterop.get
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlin.concurrent.Volatile
import platform.AVFAudio.AVAudioEngine
import platform.AVFAudio.AVAudioSession
import platform.AVFAudio.AVAudioSessionCategoryOptionDefaultToSpeaker
import platform.AVFAudio.AVAudioSessionCategoryPlayAndRecord
import platform.AVFAudio.AVAudioSessionRecordPermissionDenied
import platform.AVFAudio.AVAudioSessionRecordPermissionGranted
import platform.AVFAudio.setActive
import platform.Foundation.NSError

/* iOS mic source — a dedicated AVAudioEngine tapping the input node.
 * Mic permission is requested on first start; when granted the session is
 * switched to play-and-record and frames stream at the hardware sample rate
 * to the tuner's pitch detector. The AVAudioEngine itself is lazy: the
 * constructor allocates nothing native, so app startup (which builds a
 * MicSource for the tuner UI) never touches the audio stack — inputNode is
 * only accessed inside setupAndRun(), i.e. after the user explicitly starts
 * the tuner. */
@OptIn(ExperimentalForeignApi::class)
actual class MicSource actual constructor() {

    actual var onFrame: ((FloatArray, Int) -> Unit)? = null

    private val engine: AVAudioEngine by lazy { AVAudioEngine() }
    @Volatile private var tapped = false
    @Volatile private var started = false

    actual val running: Boolean get() = started

    private fun setupAndRun(onError: (String) -> Unit) {
        val session = AVAudioSession.sharedInstance()
        try {
            memScoped {
                val err = alloc<ObjCObjectVar<NSError?>>()
                session.setCategory(
                    AVAudioSessionCategoryPlayAndRecord,
                    withOptions = AVAudioSessionCategoryOptionDefaultToSpeaker,
                    error = err.ptr,
                )
                session.setActive(true, error = err.ptr)
            }
        } catch (_: Exception) {
            // fall through — engine start will surface problems
        }
        try {
            val input = engine.inputNode
            val rate = input.outputFormatForBus(0uL).sampleRate.toInt().takeIf { it > 0 } ?: 44100
            if (!tapped) {
                tapped = true
                input.installTapOnBus(0uL, 4096u, null) { buf, _ ->
                    val b = buf ?: return@installTapOnBus
                    val frames = b.frameLength.toInt()
                    if (frames <= 0) return@installTapOnBus
                    val channels = b.floatChannelData ?: return@installTapOnBus
                    val ch = channels[0] ?: return@installTapOnBus
                    val out = FloatArray(frames)
                    for (i in 0 until frames) out[i] = ch[i]
                    try { onFrame?.invoke(out, rate) } catch (_: Exception) {}
                }
            }
            engine.prepare()
            val ok = memScoped {
                val err = alloc<ObjCObjectVar<NSError?>>()
                engine.startAndReturnError(err.ptr)
            }
            if (!ok) {
                started = false
                onError("Tap to enable the microphone")
                return
            }
            started = true
        } catch (_: Exception) {
            started = false
            onError("Tap to enable the microphone")
        }
    }

    actual fun start(onError: (String) -> Unit): Boolean {
        if (started) return true
        when (AVAudioSession.sharedInstance().recordPermission) {
            AVAudioSessionRecordPermissionGranted -> setupAndRun(onError)
            AVAudioSessionRecordPermissionDenied ->
                onError("Microphone blocked — allow it in system settings, then tap here")
            else -> {
                // undetermined: ask; setup continues from the callback
                AVAudioSession.sharedInstance().requestRecordPermission { granted ->
                    if (granted) {
                        setupAndRun(onError)
                    } else {
                        onError("Microphone blocked — allow it in system settings, then tap here")
                    }
                }
            }
        }
        return true
    }

    actual fun stop() {
        started = false
        /* only unwind the native graph when start() actually wired it up —
         * stop() before start() must not touch AVAudioEngine at all */
        if (tapped) {
            try { engine.inputNode.removeTapOnBus(0uL) } catch (_: Exception) {}
            tapped = false
            try { engine.stop() } catch (_: Exception) {}
            try {
                memScoped {
                    val err = alloc<ObjCObjectVar<NSError?>>()
                    AVAudioSession.sharedInstance().setActive(false, error = err.ptr)
                }
            } catch (_: Exception) {}
        }
    }
}
