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
            .setTransferMode(AudioTrack.MODE_STATIC)
            .setBufferSizeInBytes(pcm.size * 2)
            .build()
        if (track.write(pcm, 0, pcm.size) != pcm.size) {
            track.release()
            return
        }
        /* ONE-SHOT GUARANTEE (user: "make it play only once, it's playing in
         * loop"): a MODE_STATIC AudioTrack loops its buffer on some OS
         * versions / OEM builds when the head reaches the end while still
         * PLAYING, unless looping is explicitly disabled. loopCount = 0
         * pins the documented play-exactly-once semantics for every strum,
         * pluck and sound-icon press on every device, for all instruments. */
        runCatching { track.setLoopPoints(0, pcm.size, 0) }
        synchronized(lock) {
            while (active.size >= MAX_TRACKS) active.removeAt(0).release()
            active.add(track)
            track.play()
        }
        handler.postDelayed({
            synchronized(lock) {
                if (active.remove(track)) {
                    runCatching { track.stop() } // belt and braces: never leave a track playing
                    track.release()
                }
            }
        }, pcm.size * 1000L / sampleRate + 100)
    }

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
