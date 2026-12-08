package com.scriptura.metropulse.maps

import android.content.Context
import android.speech.tts.TextToSpeech
import com.scriptura.metropulse.AppContext
import java.util.Locale

/* Android voice guidance: system TextToSpeech, English voice, queue-add so
 * successive maneuvers play in order. */

actual class MapTts actual constructor() {

    private var engine: TextToSpeech? = null
    private var ready = false

    init {
        runCatching {
            engine = TextToSpeech(AppContext.get()) { status ->
                ready = status == TextToSpeech.SUCCESS
                if (ready) {
                    /* setLanguage returns a status int — no Kotlin property */
                    runCatching { engine?.setLanguage(Locale.US) }
                }
            }
        }
    }

    actual fun speak(text: String) {
        val e = engine ?: return
        if (!ready) return
        runCatching {
            e.speak(text, TextToSpeech.QUEUE_ADD, null, "mp-${System.nanoTime()}")
        }
    }

    actual fun stop() {
        runCatching { engine?.stop() }
    }

    actual fun shutdown() {
        runCatching { engine?.shutdown() }
        engine = null
        ready = false
    }
}
