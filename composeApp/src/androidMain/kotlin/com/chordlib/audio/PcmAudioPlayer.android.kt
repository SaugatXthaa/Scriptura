package com.chordlib.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Handler
import android.os.Looper

actual class PcmAudioPlayer actual constructor() {
    private val active = mutableListOf<AudioTrack>()
    private val handler = Handler(Looper.getMainLooper())
    private val lock = Any()

    actual fun prepare() = Unit

    actual fun play(pcm: ShortArray, sampleRate: Int) {
        if (pcm.isEmpty()) return
        /* Defensive wrap: AudioTrack methods throw IllegalStateException on
         * exotic OEM builds; a strum press must never take the app down. */
        runCatching {
            /* Buffer sized to HOLD THE WHOLE STRUM: the blocking write below
             * copies everything into the track's internal buffer without
             * ever waiting on playback. With the old min-size buffer every
             * strum pinned a Dispatchers.Default thread for the full buffer
             * duration (~1.85 s) — a handful of rapid strums saturated the
             * pool (4-8 threads on phones) and starved every other Default
             * coroutine (DSP renders, prewarm) behind blocked writes. */
            val minBytes = minBufferSize(sampleRate)
            val track = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                /* ONE-SHOT GUARANTEE, STRUCTURAL (user: "the strumming sound
                 * is looping for all instruments", recording 12-25 shows the
                 * strum repeating byte-identical every 1.85 s — exactly the
                 * buffer length): MODE_STATIC tracks replay their static
                 * buffer on several OS versions / OEM builds even with
                 * setLoopPoints(0, size, 0). MODE_STREAM cannot loop AT ALL:
                 * the PCM is written once and drains to silence — a replay is
                 * structurally impossible. KEPT EXACTLY AS v1.47.0 shipped it. */
                .setTransferMode(AudioTrack.MODE_STREAM)
                .setBufferSizeInBytes(maxOf(minBytes, pcm.size * 2 + minBytes))
                .build()
            if (track.state != AudioTrack.STATE_INITIALIZED) {
                track.release()
                return
            }
            track.play()
            val written = track.write(pcm, 0, pcm.size, AudioTrack.WRITE_BLOCKING)
            if (written != pcm.size) {
                runCatching { track.stop() }
                track.release()
                return
            }
            synchronized(lock) {
                while (active.size >= MAX_TRACKS) active.removeAt(0).release()
                active.add(track)
            }
            handler.postDelayed({
                synchronized(lock) {
                    if (active.remove(track)) {
                        runCatching { track.stop() } // belt and braces: never leave a track playing
                        track.release()
                    }
                }
            }, pcm.size * 1000L / sampleRate + 250)
        }
    }

    private fun minBufferSize(sampleRate: Int): Int = maxOf(
        4096,
        AudioTrack.getMinBufferSize(sampleRate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT),
    )

    actual fun stopAll() {
        synchronized(lock) {
            active.forEach { it.release() }
            active.clear()
        }
    }

    actual fun release() {
        handler.removeCallbacksAndMessages(null)
        stopAll()
    }

    private companion object {
        const val MAX_TRACKS = 8
    }
}
