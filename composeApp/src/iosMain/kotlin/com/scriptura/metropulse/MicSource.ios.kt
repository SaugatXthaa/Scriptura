package com.scriptura.metropulse

import com.scriptura.metropulse.audio.MicSource
import kotlin.concurrent.Volatile
import platform.AVFAudio.AVAudioEngine
import platform.AVFAudio.AVAudioSession
import platform.AVFAudio.AVAudioSessionCategoryPlayAndRecord
import platform.AVFAudio.AVAudioSessionModeMeasurement
import platform.AVFAudio.AVAudioSessionRecordPermission

/* iOS mic source — a dedicated AVAudioEngine tapping the input node.
 * Mic permission is requested on first start; when granted the session is
 * switched to play-and-record/measurement and frames stream at the hardware
 * sample rate to the tuner's pitch detector. */
actual class MicSource actual constructor() {

    override var onFrame: ((FloatArray, Int) -> Unit)? = null

    private val engine = AVAudioEngine()
    @Volatile private var tapped = false
    @Volatile private var started = false

    actual val running: Boolean get() = started

    private fun micPermission(): AVAudioSessionRecordPermission =
        AVAudioSession.sharedInstance().recordPermission

    private fun setupAndRun(onError: (String) -> Unit) {
        val session = AVAudioSession.sharedInstance()
        try {
            session.setCategory(AVAudioSessionCategoryPlayAndRecord, null)
            session.setMode(AVAudioSessionModeMeasurement, null)
            session.setActive(true, null)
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
                    val ch = b.floatChannelData?.get(0)?.value ?: return@installTapOnBus
                    val out = FloatArray(frames)
                    for (i in 0 until frames) out[i] = ch[i]
                    try { onFrame?.invoke(out, rate) } catch (_: Exception) {}
                }
            }
            engine.prepare()
            engine.start()
            started = true
        } catch (_: Exception) {
            started = false
            onError("Tap to enable the microphone")
        }
    }

    actual fun start(onError: (String) -> Unit): Boolean {
        if (started) return true
        when (micPermission()) {
            AVAudioSessionRecordPermission.AVAudioSessionRecordPermissionGranted -> {
                setupAndRun(onError)
            }
            AVAudioSessionRecordPermission.AVAudioSessionRecordPermissionDenied -> {
                onError("Microphone blocked — allow it in system settings, then tap here")
            }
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
        try { engine.inputNode.removeTapOnBus(0uL) } catch (_: Exception) {}
        tapped = false
        try { engine.stop() } catch (_: Exception) {}
        try { AVAudioSession.sharedInstance().setActive(false, null) } catch (_: Exception) {}
    }
}
