package com.scriptura.metropulse.core

import kotlinx.cinterop.ExperimentalForeignApi
import platform.AVFAudio.AVSpeechSynthesisVoice
import platform.AVFAudio.AVSpeechSynthesizer
import platform.AVFAudio.AVSpeechUtterance
import platform.Foundation.NSBundle
import platform.Foundation.NSDate
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSString
import platform.Foundation.NSURL
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.create
import platform.Foundation.timeIntervalSince1970
import platform.UIKit.UIApplication
import platform.UIKit.UIApplicationDidEnterBackgroundNotification
import platform.UIKit.UIApplicationOpenSettingsURLString
import platform.UIKit.UIApplicationWillEnterForegroundNotification
import platform.darwin.NSOperationQueue
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue

actual fun epochMillis(): Long = (NSDate().timeIntervalSince1970 * 1000.0).toLong()

/** Settings → Always On Display: disable the iOS idle timer while reading. */
actual fun setKeepScreenAwake(awake: Boolean) {
    runCatching {
        dispatch_async(dispatch_get_main_queue()) {
            UIApplication.sharedApplication.idleTimerDisabled = awake
        }
    }
}

/** Opens this app's page in the iOS Settings app (the microphone toggle lives
 *  there once it has been denied at least once). Same main-thread dispatch
 *  pattern as the release-page browser hand-off. */
actual fun openAppSettings() {
    runCatching {
        val url = NSURL.URLWithString(UIApplicationOpenSettingsURLString) ?: return
        dispatch_async(dispatch_get_main_queue()) {
            UIApplication.sharedApplication.openURL(
                url,
                options = emptyMap<Any?, Any?>(),
                completionHandler = null,
            )
        }
    }
}

/* ── app lifecycle watcher (mic release on minimize) ───────────────────── */
actual fun watchAppLifecycle(onBackground: () -> Unit, onForeground: () -> Unit): () -> Unit {
    val center = NSNotificationCenter.defaultCenter
    val queue = NSOperationQueue.mainQueue
    val bg = center.addObserverForName(
        UIApplicationDidEnterBackgroundNotification, null, queue,
    ) { _ -> runCatching { onBackground() } }
    val fg = center.addObserverForName(
        UIApplicationWillEnterForegroundNotification, null, queue,
    ) { _ -> runCatching { onForeground() } }
    return {
        runCatching { center.removeObserver(bg) }
        runCatching { center.removeObserver(fg) }
    }
}

/* ── bundled text assets (offline bible packs) ─────────────────────────── */
/* NSData→NSString — the same proven read pattern as FileCache.ios.kt */
@OptIn(ExperimentalForeignApi::class)
actual fun bundledTextAsset(path: String): String? = runCatching {
    val dir = path.substringBeforeLast('/', "")
    val file = path.substringAfterLast('/')
    val name = file.substringBeforeLast('.')
    val ext = file.substringAfterLast('.', "")
    val found = if (dir.isEmpty()) {
        NSBundle.mainBundle.pathForResource(name, ext)
    } else {
        NSBundle.mainBundle.pathForResource(name, ext, dir)
    } ?: return null
    val data = platform.Foundation.NSData.create(contentsOfFile = found) ?: return null
    NSString.create(data = data, encoding = NSUTF8StringEncoding)?.toString()
}.getOrNull()

/* ── device text-to-speech (Nepali audio bible) ────────────────────────── */
private object IosTts {
    val synth = AVSpeechSynthesizer()
    fun stop() { runCatching { synth.stopSpeakingAtBoundary(platform.AVFAudio.AVSpeechBoundaryImmediate) } }
}

/* fires onDone when the utterance finished OR was cancelled (pause) — the
 * reader's verse loop advances on either, then re-checks its playing flag.
 * A generation counter drops callbacks from utterances a newer speak()
 * already replaced, so only the CURRENT read can advance the verse loop. */
private object IosTts {
    val synth = AVSpeechSynthesizer()
    var gen = 0
    fun stop() { runCatching { synth.stopSpeakingAtBoundary(platform.AVFAudio.AVSpeechBoundaryImmediate) } }
}

private class IosTtsDelegate(private val gen: Int, private val onDone: (Int) -> Unit) :
    platform.Foundation.NSObject(), platform.AVFAudio.AVSpeechSynthesizerDelegateProtocol {

    override fun speechSynthesizer(synthesizer: platform.AVFAudio.AVSpeechSynthesizer, didFinishUtterance: platform.AVFAudio.AVSpeechUtterance) {
        runCatching { onDone(gen) }
    }

    override fun speechSynthesizer(synthesizer: platform.AVFAudio.AVSpeechSynthesizer, didCancelUtterance: platform.AVFAudio.AVSpeechUtterance) {
        runCatching { onDone(gen) }
    }
}

@OptIn(ExperimentalForeignApi::class)
actual fun ttsSpeak(text: String, langTag: String, rate: Float, onDone: (() -> Unit)?) {
    try {
        IosTts.stop()
        val utterance = AVSpeechUtterance(string = text)
        utterance.voice = AVSpeechSynthesisVoice.voiceWithLanguage(langTag.ifBlank { "en-US" })
        // documented AVSpeech constants: default 0.5, min 0.0, max 1.0
        utterance.rate = (0.5f * rate).coerceIn(0.0f, 1.0f)
        IosTts.gen++
        val myGen = IosTts.gen
        IosTts.synth.delegate = IosTtsDelegate(myGen) { g -> if (g == IosTts.gen) onDone?.invoke() }
        IosTts.synth.speakUtterance(utterance)
    } catch (_: Exception) {
        onDone?.invoke()
    }
}

actual fun ttsStop() {
    IosTts.stop()
}
