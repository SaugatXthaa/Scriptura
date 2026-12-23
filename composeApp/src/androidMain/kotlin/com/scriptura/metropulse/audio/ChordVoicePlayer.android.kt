package com.scriptura.metropulse.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/* Android chord player — a fresh stereo AudioTrack per strum so taps overlap
 * naturally, released a moment after the buffer has played out.
 *
 * Crash hardening: AudioTrack.Builder().build() can return an
 * UNINITIALIZED track (audio device denied/dead), and play() on such a
 * track throws IllegalStateException straight out of scope.launch — which
 * kills the whole app. The track state is checked first and every native
 * touch stays guarded; the scope also carries a CoroutineExceptionHandler
 * so no strum can ever take the app down. */
actual class ChordVoicePlayer actual constructor() {

    private val crashGuard = CoroutineExceptionHandler { _, _ -> }
    private val scope = CoroutineScope(Dispatchers.Default + SupervisorJob() + crashGuard)
    private val tracks = mutableListOf<AudioTrack>()

    private fun toInterleaved(pcm: StereoPcm): ShortArray {
        val out = ShortArray(pcm.frames * 2)
        for (i in 0 until pcm.frames) {
            var l = pcm.left[i]; var r = pcm.right[i]
            if (l > 1f) l = 1f else if (l < -1f) l = -1f
            if (r > 1f) r = 1f else if (r < -1f) r = -1f
            out[i * 2] = (l * 32767f).toInt().toShort()
            out[i * 2 + 1] = (r * 32767f).toInt().toShort()
        }
        return out
    }

    actual fun play(pcm: StereoPcm) {
        scope.launch {
            try {
                val inter = toInterleaved(pcm)
                val minBuf = AudioTrack.getMinBufferSize(
                    pcm.sampleRate, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_16BIT,
                ).coerceAtLeast(8192)
                val track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setSampleRate(pcm.sampleRate)
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                            .build()
                    )
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .setBufferSizeInBytes(maxOf(minBuf * 2, inter.size * 2))
                    .build()
                if (track.state != AudioTrack.STATE_INITIALIZED) {
                    try { track.release() } catch (_: Exception) {}
                    return@launch
                }
                synchronized(tracks) { tracks.add(track) }
                track.play()
                scope.launch {
                    try { track.write(inter, 0, inter.size) } catch (_: Exception) {}
                }
                scope.launch {
                    delay((pcm.frames * 1000L / pcm.sampleRate).coerceAtLeast(0) + 600)
                    synchronized(tracks) { tracks.remove(track) }
                    try { track.release() } catch (_: Exception) {}
                }
            } catch (_: Exception) {
                // a dead audio route must never crash the app mid-strum
            }
        }
    }

    actual fun stop() {
        val snapshot = synchronized(tracks) { val s = tracks.toList(); tracks.clear(); s }
        snapshot.forEach { t -> try { t.pause(); t.flush(); t.release() } catch (_: Exception) {} }
    }
}
