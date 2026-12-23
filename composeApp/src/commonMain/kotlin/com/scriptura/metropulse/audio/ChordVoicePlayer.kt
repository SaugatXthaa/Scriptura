package com.scriptura.metropulse.audio

/* Native one-shot stereo player for chord strums. Each play schedules a fresh
 * buffer so repeated taps and progression loops overlap like the reference
 * implementation's audio graph. Android → AudioTrack (stereo PCM16),
 * iOS → AVAudioEngine + AVAudioPlayerNode (stereo float). */

expect class ChordVoicePlayer() {
    fun play(pcm: StereoPcm)
    fun stop()
}
