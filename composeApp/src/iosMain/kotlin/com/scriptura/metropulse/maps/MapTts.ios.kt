package com.scriptura.metropulse.maps

import kotlinx.cinterop.ExperimentalForeignApi
import platform.AVFAudio.AVSpeechSynthesizer
import platform.AVFAudio.AVSpeechUtterance
import platform.AVFAudio.AVSpeechUtteranceDefaultSpeechRate
import platform.AVFAudio.AVSpeechSynthesisVoice
import platform.AVFAudio.AVSpeechBoundaryImmediate

/* iOS voice guidance: AVSpeechSynthesizer with an English voice; utterances
 * enqueue (iOS speaks them in order) exactly like the Android TextToSpeech
 * QUEUE_ADD behavior. */

@OptIn(ExperimentalForeignApi::class)
actual class MapTts actual constructor() {

    private val synth = AVSpeechSynthesizer()

    actual fun speak(text: String) {
        runCatching {
            val utterance = AVSpeechUtterance(string = text)
            utterance.voice = AVSpeechSynthesisVoice.voiceWithLanguage("en-US")
            utterance.rate = AVSpeechUtteranceDefaultSpeechRate
            synth.speakUtterance(utterance)
        }
    }

    actual fun stop() {
        runCatching { synth.stopSpeakingAtBoundary(AVSpeechBoundaryImmediate) }
    }

    actual fun shutdown() {
        stop()
    }
}
