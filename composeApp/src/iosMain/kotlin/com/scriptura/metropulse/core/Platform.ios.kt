package com.scriptura.metropulse.core

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.ObjCSignatureOverride
import platform.AVFAudio.AVSpeechSynthesisVoice
import platform.AVFAudio.AVSpeechSynthesizer
import platform.AVFAudio.AVSpeechUtterance
import platform.Foundation.NSBundle
import platform.Foundation.NSDate
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSOperationQueue
import platform.Foundation.NSString
import platform.Foundation.NSURL
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.create
import platform.Foundation.timeIntervalSince1970
import platform.UIKit.UIApplication
import platform.UIKit.UIApplicationDidEnterBackgroundNotification
import platform.UIKit.UIApplicationOpenSettingsURLString
import platform.UIKit.UIApplicationWillEnterForegroundNotification
import platform.darwin.NSObject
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
    var gen = 0
    fun stop() { runCatching { synth.stopSpeakingAtBoundary(platform.AVFAudio.AVSpeechBoundary.AVSpeechBoundaryImmediate) } }
}

private class IosTtsDelegate(private val gen: Int, private val onDone: (Int) -> Unit) :
    NSObject(), platform.AVFAudio.AVSpeechSynthesizerDelegateProtocol {

    /* the delegate's utterance callbacks share one Kotlin signature shape
     * (same types, labels don't distinguish overloads) — @ObjCSignatureOverride
     * is the compiler's own remedy for selector collisions like this pair */
    @ObjCSignatureOverride
    override fun speechSynthesizer(synthesizer: platform.AVFAudio.AVSpeechSynthesizer, didFinishSpeechUtterance: platform.AVFAudio.AVSpeechUtterance) {
        runCatching { onDone(gen) }
    }

    @ObjCSignatureOverride
    override fun speechSynthesizer(synthesizer: platform.AVFAudio.AVSpeechSynthesizer, didCancelSpeechUtterance: platform.AVFAudio.AVSpeechUtterance) {
        runCatching { onDone(gen) }
    }
}

@OptIn(ExperimentalForeignApi::class)
actual fun ttsSpeak(text: String, langTag: String, rate: Float, onDone: (() -> Unit)?) {
    try {
        IosTts.stop()
        val utterance = AVSpeechUtterance(string = text)
        val tag = langTag.ifBlank { "en-US" }
        var voice = AVSpeechSynthesisVoice.voiceWithLanguage(tag)
        if (voice == null && tag.startsWith("ne")) {
            // No Nepali voice installed — iOS otherwise drops every
            // Devanagari letter and speaks the punctuation names ("comma …
            // question mark") instead of the verse. A Devanagari voice (Hindi)
            // still READS the chapter, so fall back to it (the NNRV fix).
            voice = AVSpeechSynthesisVoice.voiceWithLanguage("hi-IN")
            if (voice == null) {
                runCatching {
                    // the device/simulator kbundles type the NSArray return
                    // differently (List<AVSpeechSynthesisVoice> vs List<*>) —
                    // filterIsInstance compiles under both typings
                    val all = AVSpeechSynthesisVoice.speechVoices()
                        .filterIsInstance<AVSpeechSynthesisVoice>()
                    voice = all.firstOrNull { it.language.startsWith("ne") }
                        ?: all.firstOrNull { it.language.startsWith("hi") }
                }
            }
        }
        utterance.voice = voice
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
