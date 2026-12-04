package com.scriptura.metropulse

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import androidx.core.content.ContextCompat
import com.scriptura.metropulse.audio.MicSource
import kotlin.concurrent.thread

/* Android mic source — AudioRecord streaming mono PCM, delivered as float
 * frames on a background thread (drives the tuner's pitch detector). */
actual class MicSource actual constructor() {

    override var onFrame: ((FloatArray, Int) -> Unit)? = null

    @Volatile private var record: AudioRecord? = null
    @Volatile private var worker: Thread? = null
    @Volatile private var stopped = true

    actual val running: Boolean get() = !stopped && record != null

    @SuppressLint("MissingPermission")
    actual fun start(onError: (String) -> Unit): Boolean {
        if (running) return true
        val granted = ContextCompat.checkSelfPermission(
            AppContext.get(), android.Manifest.permission.RECORD_AUDIO,
        ) == android.content.pm.PackageManager.PERMISSION_GRANTED
        if (!granted) {
            onError("Microphone blocked — allow it in system settings, then tap here")
            return false
        }
        val minBuf = AudioRecord.getMinBufferSize(
            SAMPLE_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT,
        ).coerceAtLeast(4096)
        val rec = try {
            AudioRecord(
                MediaRecorder.AudioSource.MIC, SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT,
                minBuf * 2,
            )
        } catch (e: Exception) {
            onError("Tap to enable the microphone")
            return false
        }
        if (rec.state != AudioRecord.STATE_INITIALIZED) {
            rec.release()
            onError("Tap to enable the microphone")
            return false
        }
        record = rec
        stopped = false
        try { rec.startRecording() } catch (e: Exception) {
            rec.release(); record = null; stopped = true
            onError("Tap to enable the microphone")
            return false
        }

        worker = thread(name = "mic-reader") {
            val chunk = 1024
            val pcm = ShortArray(chunk)
            val floats = FloatArray(chunk)
            val cb = onFrame
            while (!stopped) {
                val n = try { rec.read(pcm, 0, chunk) } catch (_: Exception) { break }
                if (n <= 0) { continue }
                for (i in 0 until n) floats[i] = pcm[i] / 32768f
                try { cb?.invoke(floats.copyOf(n), SAMPLE_RATE) } catch (_: Exception) {}
            }
        }.also { worker = it }
        return true
    }

    actual fun stop() {
        stopped = true
        worker?.let { try { it.join(150) } catch (_: InterruptedException) {} }
        worker = null
        record?.let { try { it.stop(); it.release() } catch (_: Exception) {} }
        record = null
    }

    private companion object {
        const val SAMPLE_RATE = 44100
    }
}
