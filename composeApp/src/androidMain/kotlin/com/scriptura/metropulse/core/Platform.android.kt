package com.scriptura.metropulse.core

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.view.WindowManager
import com.scriptura.metropulse.AppContext

actual fun epochMillis(): Long = System.currentTimeMillis()

/** Settings → Always On Display: FLAG_KEEP_SCREEN_ON on the current activity
 *  window (the flag only keeps the screen on while the window is visible, so
 *  it is safe to leave set). */
actual fun setKeepScreenAwake(awake: Boolean) {
    try {
        val ctx = AppContext.get()
        val activity = when (ctx) {
            is android.app.Activity -> ctx
            else -> AppContext.activity()
        } ?: return
        if (awake) {
            activity.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            activity.window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    } catch (_: Exception) {
    }
}

/** Opens this app's page in the Android system settings, where the
 *  microphone toggle lives. */
actual fun openAppSettings() {
    val ctx = AppContext.get()
    try {
        ctx.startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                .setData(Uri.fromParts("package", ctx.packageName, null))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    } catch (_: Exception) {
        try {
            ctx.startActivity(
                Intent(Settings.ACTION_APPLICATION_SETTINGS)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        } catch (_: Exception) {
        }
    }
}

/* ── app lifecycle watcher (mic release on minimize) ───────────────────── */
/* onResume/onPause with a counter: MainActivity is the only activity, so
 * resumed==0 exactly when the app is minimized / another app is in front —
 * the same moment Android's mic privacy dot is allowed to go dark. */
private var lifecycleResumed = 0

actual fun watchAppLifecycle(onBackground: () -> Unit, onForeground: () -> Unit): () -> Unit {
    val app = AppContext.get() as? android.app.Application
        ?: return {} // never observed without an Application — tuner still works
    val cb = object : android.app.Application.ActivityLifecycleCallbacks {
        override fun onActivityResumed(activity: android.app.Activity) {
            lifecycleResumed++
            if (lifecycleResumed == 1) onForeground()
        }
        override fun onActivityPaused(activity: android.app.Activity) {
            lifecycleResumed = (lifecycleResumed - 1).coerceAtLeast(0)
            if (lifecycleResumed == 0) onBackground()
        }
        override fun onActivityCreated(activity: android.app.Activity, savedInstanceState: android.os.Bundle?) {}
        override fun onActivityStarted(activity: android.app.Activity) {}
        override fun onActivityStopped(activity: android.app.Activity) {}
        override fun onActivitySaveInstanceState(activity: android.app.Activity, outState: android.os.Bundle) {}
        override fun onActivityDestroyed(activity: android.app.Activity) {}
    }
    app.registerActivityLifecycleCallbacks(cb)
    return { app.unregisterActivityLifecycleCallbacks(cb) }
}

/* ── bundled text assets (offline bible packs) ─────────────────────────── */
actual fun bundledTextAsset(path: String): String? = try {
    AppContext.get().assets.open(path).bufferedReader().use { it.readText() }
} catch (_: Exception) {
    null
}

/* ── device text-to-speech (Nepali audio bible) ────────────────────────── */
private object AndroidTts {
    var engine: android.speech.tts.TextToSpeech? = null
    var ready = false
    var pending: Pending? = null
    var rate: Float = 1f
    var seq = 0
    val doneCallbacks = HashMap<String, () -> Unit>()

    class Pending(val text: String, val langTag: String, val onDone: (() -> Unit)?)

    fun ensure(ctx: android.content.Context, then: () -> Unit) {
        if (engine != null) { then(); return }
        engine = android.speech.tts.TextToSpeech(ctx) { status ->
            ready = status == android.speech.tts.TextToSpeech.SUCCESS
            val p = pending
            pending = null
            if (ready) {
                engine?.setOnUtteranceProgressListener(object : android.speech.tts.UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {}
                    override fun onDone(utteranceId: String?) {
                        val cb = utteranceId?.let { doneCallbacks.remove(it) }
                        cb?.invoke()
                    }
                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        val cb = utteranceId?.let { doneCallbacks.remove(it) }
                        cb?.invoke()
                    }
                    override fun onError(utteranceId: String?, errorCode: Int) {
                        val cb = utteranceId?.let { doneCallbacks.remove(it) }
                        cb?.invoke()
                    }
                })
                if (p != null) speakNow(p.text, p.langTag, p.onDone) else then()
            }
        }
    }

    fun speakNow(text: String, langTag: String, onDone: (() -> Unit)?) {
        val tts = engine ?: run { onDone?.invoke(); return }
        // engine constructed but the init callback has not landed yet —
        // queue the utterance instead of speaking into an unready engine
        // (which would strand the reader's completion callback)
        if (!ready) { pending = Pending(text, langTag, onDone); return }
        try {
            val locale = java.util.Locale.forLanguageTag(langTag.ifBlank { "en" })
            // Devanagari coverage: engines without a Nepali voice drop every
            // letter and ANNOUNCE punctuation names ("comma … question mark")
            // instead of reading the verse — or fail the utterance instantly,
            // so the chapter races by at ~2x speed with most verses skipped
            // (the NNRV audio bible bug). Walk the Devanagari-script family
            // from most to least specific; when the device has NONE of them,
            // speak the Romanized text so ANY installed voice reads every
            // word at its natural 1x rate.
            var speakText = text
            val chosen: java.util.Locale = if (langTag.startsWith("ne") ||
                text.any { it in '\u0900'..'\u097F' }) {
                val chain = listOf(
                    locale,
                    java.util.Locale("hi", "IN"),
                    java.util.Locale("mr", "IN"),
                    java.util.Locale("sa", "IN"),
                    java.util.Locale("mai", "IN"),
                    java.util.Locale("kok", "IN"),
                    java.util.Locale("doi", "IN"),
                    java.util.Locale("bho", "IN"),
                    java.util.Locale("brx", "IN"),
                )
                chain.firstOrNull { tts.isLanguageAvailable(it) >= android.speech.tts.TextToSpeech.LANG_AVAILABLE }
                    ?: run {
                        // no Devanagari voice at all — transliterate
                        speakText = devanagariToLatin(text)
                        java.util.Locale.getDefault()
                    }
            } else locale
            tts.language = chosen
            tts.setSpeechRate(rate)
            seq++
            val id = "scriptura-tts-$seq"
            if (onDone != null) doneCallbacks[id] = onDone
            val params = android.os.Bundle()
            tts.speak(speakText, android.speech.tts.TextToSpeech.QUEUE_FLUSH, params, id)
        } catch (_: Exception) {
            onDone?.invoke()
        }
    }
}

actual fun ttsSpeak(text: String, langTag: String, rate: Float, onDone: (() -> Unit)?) {
    AndroidTts.rate = rate
    AndroidTts.ensure(AppContext.get()) { AndroidTts.speakNow(text, langTag, onDone) }
}

actual fun ttsStop() {
    try { AndroidTts.engine?.stop() } catch (_: Exception) {}
}
