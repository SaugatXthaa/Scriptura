package com.chordlib.audio

/** Plays independent mono 16-bit buffers; overlapping calls ring together. */
expect class PcmAudioPlayer() {
    /** Call from a user gesture: unlocks or starts the platform audio device. */
    fun prepare()
    fun play(pcm: ShortArray, sampleRate: Int)
    fun stopAll()
    fun release()
}
