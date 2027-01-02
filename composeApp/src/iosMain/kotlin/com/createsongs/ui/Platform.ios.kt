@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class, kotlinx.cinterop.BetaInteropApi::class)

package com.createsongs.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.createsongs.audio.AudioOut
import com.createsongs.audio.SAMPLE_RATE
import com.createsongs.data.FileStore
import com.createsongs.smart.OcrWord
import com.createsongs.smart.PdfGlyph
import com.createsongs.tab.Face
import com.createsongs.tab.Measure
import com.createsongs.tab.Page
import com.createsongs.tab.Shape
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.get
import kotlinx.cinterop.useContents
import kotlinx.cinterop.usePinned
import platform.AVFAudio.*
import platform.CoreAudioTypes.kAudioFormatMPEG4AAC
import platform.CoreGraphics.CGPointMake
import platform.CoreGraphics.CGRectMake
import platform.CoreGraphics.CGSizeMake
import platform.Foundation.*
import platform.PDFKit.*
import platform.PhotosUI.*
import platform.UIKit.*
import platform.Speech.*
import platform.UniformTypeIdentifiers.UTTypeAudio
import platform.UniformTypeIdentifiers.UTTypeItem
import platform.Vision.*
import platform.darwin.DISPATCH_TIME_NOW
import platform.darwin.NSObject
import platform.darwin.dispatch_after
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_global_queue
import platform.darwin.dispatch_get_main_queue
import platform.darwin.dispatch_time
import platform.posix.memcpy
import platform.posix.usleep
import kotlin.concurrent.Volatile
import kotlin.native.concurrent.Worker

/* Scriptura host of the CreateSongs platform on iOS — the standalone
 * MainViewController.kt's IosPlatform and every private helper it needs,
 * unchanged: documents-directory file store, AVAudioPlayer WAV playback,
 * UIGraphics PDF writing, PDFKit glyph-positions reading, Apple's on-device
 * Vision text recognition, UIDocumentPicker + PHPicker, AirPrint,
 * idle-timer control, AVAudioEngine microphone capture and AVAudioRecorder
 * AAC takes. The main entry itself stays Scriptura's own. */

private fun documentsDirectory() =
    NSSearchPathForDirectoriesInDomains(NSDocumentDirectory, NSUserDomainMask, true).first() as String

private class IosFiles : FileStore {
    private val directory = documentsDirectory()

    override fun read(name: String): String? {
        val path = "$directory/$name"
        if (!NSFileManager.defaultManager.fileExistsAtPath(path)) return null
        // Fail loudly: treating a read error as "no file" would overwrite the songs.
        return NSString.stringWithContentsOfFile(path, NSUTF8StringEncoding, null)
            ?: error("Couldn't read $name")
    }

    override fun write(name: String, text: String) {
        val ok = NSString.create(string = text).writeToFile("$directory/$name", true, NSUTF8StringEncoding, null)
        check(ok) { "Write failed" }
    }
}

private fun wav(samples: ShortArray): ByteArray {
    val data = samples.size * 2
    val out = ByteArray(44 + data)
    fun text(at: Int, value: String) = value.forEachIndexed { i, c -> out[at + i] = c.code.toByte() }
    fun number(at: Int, value: Int, bytes: Int) {
        for (i in 0 until bytes) out[at + i] = (value shr (8 * i)).toByte()
    }
    text(0, "RIFF"); number(4, 36 + data, 4); text(8, "WAVE")
    text(12, "fmt "); number(16, 16, 4); number(20, 1, 2); number(22, 1, 2)
    number(24, SAMPLE_RATE, 4); number(28, SAMPLE_RATE * 2, 4); number(32, 2, 2); number(34, 16, 2)
    text(36, "data"); number(40, data, 4)
    samples.forEachIndexed { i, s -> number(44 + i * 2, s.toInt(), 2) }
    return out
}

private class IosAudio : AudioOut {
    private var player: AVAudioPlayer? = null

    init {
        AVAudioSession.sharedInstance().setCategory(AVAudioSessionCategoryPlayback, error = null)
        AVAudioSession.sharedInstance().setActive(true, error = null)
    }

    override fun play(samples: ShortArray, loop: Boolean, volume: Float) {
        stop()
        val bytes = wav(samples)
        val data = bytes.usePinned { NSData.create(bytes = it.addressOf(0), length = bytes.size.toULong()) }
        player = AVAudioPlayer(data = data, error = null).apply {
            numberOfLoops = if (loop) -1 else 0
            this.volume = volume
            play()
        }
    }

    override fun stop() {
        player?.stop()
        player = null
    }
}

private fun topController(): UIViewController? {
    var top = UIApplication.sharedApplication.keyWindow?.rootViewController
    while (top?.presentedViewController != null) top = top.presentedViewController
    return top
}

private fun onMain(block: () -> Unit) = dispatch_async(dispatch_get_main_queue()) { block() }

private fun ByteArray.toData(): NSData =
    if (isEmpty()) NSData() else usePinned { NSData.create(bytes = it.addressOf(0), length = size.toULong()) }

private fun NSData.toBytes(): ByteArray {
    val out = ByteArray(length.toInt())
    if (out.isNotEmpty()) out.usePinned { memcpy(it.addressOf(0), bytes, length) }
    return out
}

private fun uiFont(size: Float, face: Face, bold: Boolean): UIFont {
    val name = when (face) {
        Face.Sans -> null
        Face.Mono -> if (bold) "Menlo-Bold" else "Menlo-Regular"
        Face.Serif -> if (bold) "Georgia-Bold" else "Georgia"
    }
    return name?.let { UIFont.fontWithName(it, size.toDouble()) }
        ?: if (bold) UIFont.boldSystemFontOfSize(size.toDouble()) else UIFont.systemFontOfSize(size.toDouble())
}

private fun uiColor(argb: Long) = UIColor(
    red = ((argb shr 16) and 0xFF) / 255.0,
    green = ((argb shr 8) and 0xFF) / 255.0,
    blue = (argb and 0xFF) / 255.0,
    alpha = ((argb shr 24) and 0xFF) / 255.0,
)

private fun textSize(text: String, font: UIFont): Pair<Double, Double> =
    NSString.create(string = text).sizeWithAttributes(mapOf<Any?, Any?>(NSFontAttributeName to font))
        .useContents { width to height }

private val iosMeasure = Measure { text, size, face, bold -> textSize(text, uiFont(size, face, bold)).first.toFloat() }

private fun draw(shape: Shape) {
    when (shape) {
        is Shape.Box -> {
            uiColor(shape.color).setFill()
            val rect = CGRectMake(shape.x.toDouble(), shape.y.toDouble(), shape.w.toDouble(), shape.h.toDouble())
            UIBezierPath.bezierPathWithRoundedRect(rect, cornerRadius = shape.radius.toDouble()).fill()
        }
        is Shape.Line -> {
            val path = UIBezierPath()
            path.moveToPoint(CGPointMake(shape.points[0].toDouble(), shape.points[1].toDouble()))
            for (i in 2 until shape.points.size step 2) {
                path.addLineToPoint(CGPointMake(shape.points[i].toDouble(), shape.points[i + 1].toDouble()))
            }
            path.lineWidth = shape.width.toDouble()
            uiColor(shape.color).setStroke()
            path.stroke()
        }
        is Shape.Label -> {
            val font = uiFont(shape.size, shape.face, shape.bold)
            val (width, height) = textSize(shape.text, font)
            val x = if (shape.centered) shape.x - width / 2 else shape.x.toDouble()
            NSString.create(string = shape.text).drawAtPoint(
                CGPointMake(x, shape.y - height / 2),
                withAttributes = mapOf<Any?, Any?>(NSFontAttributeName to font, NSForegroundColorAttributeName to uiColor(shape.color)),
            )
        }
    }
}

private fun pdfOf(pages: List<Page>): ByteArray {
    val data = NSMutableData()
    val first = pages.first()
    UIGraphicsBeginPDFContextToData(data, CGRectMake(0.0, 0.0, first.width.toDouble(), first.height.toDouble()), null)
    pages.forEach { page ->
        UIGraphicsBeginPDFPage()
        page.shapes.forEach(::draw)
    }
    UIGraphicsEndPDFContext()
    return data.toBytes()
}

/** Every character of a PDF with its position, so chords can be matched to syllables. */
private fun glyphsOf(content: ByteArray): List<PdfGlyph> {
    val document = PDFDocument(data = content.toData())
    val out = mutableListOf<PdfGlyph>()
    for (number in 0 until minOf(document.pageCount.toInt(), 30)) {
        val page = document.pageAtIndex(number.toULong()) ?: continue
        val text = page.string ?: continue
        val pageHeight = page.boundsForBox(kPDFDisplayBoxMediaBox).useContents { size.height }
        text.forEachIndexed { i, c ->
            if (c.isWhitespace()) return@forEachIndexed
            val selection = page.selectionForRange(NSMakeRange(i.toULong(), 1u)) ?: return@forEachIndexed
            selection.boundsForPage(page).useContents {
                out += PdfGlyph(
                    number,
                    origin.x.toFloat(),
                    (pageHeight - origin.y - size.height / 2).toFloat(),
                    size.width.toFloat(),
                    size.height.toFloat(),
                    c.toString(),
                )
            }
        }
    }
    return out
}

/** Apple's on-device text recognition for one picture of [width] by [height]. */
private fun wordsIn(handler: VNImageRequestHandler, width: Double, height: Double, page: Int): List<OcrWord> {
    val request = VNRecognizeTextRequest()
    request.recognitionLevel = VNRequestTextRecognitionLevelAccurate
    request.usesLanguageCorrection = false // it would "correct" chord names into words
    // Read Nepali too where this iOS version's recogniser offers Devanagari.
    val devanagari = request.supportedRecognitionLanguagesAndReturnError(null).orEmpty()
        .filterIsInstance<String>().filter { it.startsWith("ne") || it.startsWith("hi") }
    if (devanagari.isNotEmpty()) request.recognitionLanguages = devanagari + "en-US"
    if (!handler.performRequests(listOf(request), null)) return emptyList()
    val out = mutableListOf<OcrWord>()
    request.results?.forEach { result ->
        val observation = result as? VNRecognizedTextObservation ?: return@forEach
        val candidate = observation.topCandidates(1u).firstOrNull() as? VNRecognizedText ?: return@forEach
        val (leftX, leftY) = observation.topLeft.useContents { x to y }
        val (rightX, rightY) = observation.topRight.useContents { x to y }
        val run = (rightX - leftX) * width
        val slope = if (run == 0.0) 0f else ((leftY - rightY) * height / run).toFloat()
        Regex("\\S+").findAll(candidate.string).forEach { word ->
            val range = NSMakeRange(word.range.first.toULong(), word.value.length.toULong())
            candidate.boundingBoxForRange(range, null)?.boundingBox?.useContents {
                out += OcrWord(
                    page,
                    (origin.x * width).toFloat(),
                    ((1 - origin.y - size.height / 2) * height).toFloat(),
                    (size.width * width).toFloat(),
                    (size.height * height).toFloat(),
                    word.value,
                    slope,
                )
            }
        }
    }
    return out
}

private fun wordsInImages(files: List<ByteArray>): List<OcrWord> = files.flatMapIndexed { page, bytes ->
    val data = bytes.toData()
    val (width, height) = UIImage(data = data).size.useContents { width to height }
    // Built from data, the handler follows the photo's orientation.
    wordsIn(VNImageRequestHandler(data = data, options = mapOf<Any?, Any?>()), width, height, page)
}

private fun wordsInPdf(content: ByteArray): List<OcrWord> {
    val document = PDFDocument(data = content.toData())
    return (0 until minOf(document.pageCount.toInt(), 15)).flatMap { number ->
        val page = document.pageAtIndex(number.toULong()) ?: return@flatMap emptyList<OcrWord>()
        val (w, h) = page.boundsForBox(kPDFDisplayBoxMediaBox).useContents { size.width to size.height }
        val image = page.thumbnailOfSize(CGSizeMake(w * 2.5, h * 2.5), forBox = kPDFDisplayBoxMediaBox)
        val picture = image.CGImage ?: return@flatMap emptyList<OcrWord>()
        val (width, height) = image.size.useContents { width to height }
        wordsIn(VNImageRequestHandler(cGImage = picture, options = mapOf<Any?, Any?>()), width, height, number)
    }
}

private class PhotoDelegate(val onPicked: (List<ByteArray>) -> Unit) : NSObject(), PHPickerViewControllerDelegateProtocol {
    override fun picker(picker: PHPickerViewController, didFinishPicking: List<*>) {
        picker.dismissViewControllerAnimated(true, null)
        val providers = didFinishPicking.mapNotNull { (it as? PHPickerResult)?.itemProvider }
        if (providers.isEmpty()) return
        val found = arrayOfNulls<ByteArray>(providers.size)
        var left = providers.size
        providers.forEachIndexed { i, provider ->
            provider.loadDataRepresentationForTypeIdentifier("public.image") { data, _ ->
                val bytes = data?.toBytes()
                onMain {
                    found[i] = bytes
                    if (--left == 0) onPicked(found.filterNotNull())
                }
            }
        }
    }
}

/** Microphone capture for the tuner and recording for takes. */
private class Microphone(private val directory: String) {
    private var engine: AVAudioEngine? = null
    private var recorder: AVAudioRecorder? = null
    private var player: AVAudioPlayer? = null
    private var wanted = false

    private fun url(name: String) = NSURL.fileURLWithPath("$directory/$name")

    fun withPermission(granted: () -> Unit, refused: () -> Unit) {
        wanted = true
        AVAudioSession.sharedInstance().requestRecordPermission { allowed ->
            onMain { if (!allowed) refused() else if (wanted) granted() }
        }
    }

    private fun captureSession(on: Boolean) {
        val session = AVAudioSession.sharedInstance()
        if (on) {
            session.setCategory(AVAudioSessionCategoryPlayAndRecord, AVAudioSessionCategoryOptionDefaultToSpeaker, null)
        } else {
            session.setCategory(AVAudioSessionCategoryPlayback, error = null)
        }
        session.setActive(true, error = null)
    }

    fun listen(onSamples: (FloatArray, Int) -> Unit) {
        stopListening()
        wanted = true
        captureSession(true)
        val next = AVAudioEngine()
        val input = next.inputNode
        val format = input.outputFormatForBus(0u)
        if (format.sampleRate <= 0.0) return
        val rate = format.sampleRate.toInt()
        input.installTapOnBus(0u, 4096u, format) { buffer, _ ->
            val channel = buffer?.floatChannelData?.get(0)
            if (channel != null) {
                val count = minOf(buffer.frameLength.toInt(), 4096)
                onSamples(FloatArray(count) { channel[it] }, rate)
            }
        }
        next.prepare()
        next.startAndReturnError(null)
        engine = next
    }

    fun stopListening() {
        wanted = false
        val current = engine ?: return
        engine = null
        current.inputNode.removeTapOnBus(0u)
        current.stop()
        captureSession(false)
    }

    fun startRecording(name: String): Boolean {
        stopRecording()
        captureSession(true)
        val settings = mapOf<Any?, Any?>(
            AVFormatIDKey to NSNumber(unsignedInt = kAudioFormatMPEG4AAC),
            AVSampleRateKey to 44100.0,
            AVNumberOfChannelsKey to 1,
        )
        // A failed failable init surfaces as a Kotlin NPE — never let it crash.
        val next = try {
            AVAudioRecorder(uRL = url(name), settings = settings, error = null)
        } catch (_: Exception) {
            null
        } ?: return false
        if (!next.record()) return false
        recorder = next
        return true
    }

    fun stopRecording() {
        val current = recorder ?: return
        recorder = null
        current.stop()
        captureSession(false)
    }

    fun play(name: String) {
        stopPlayback()
        // A missing/undecodable file makes the failable init return nil —
        // keep that a silent no-op instead of a NullPointerException.
        player = try {
            AVAudioPlayer(contentsOfURL = url(name), error = null)?.also { it.play() }
        } catch (_: Exception) {
            null
        }
    }

    fun stopPlayback() {
        player?.stop()
        player = null
    }

    fun delete(name: String) {
        NSFileManager.defaultManager.removeItemAtPath("$directory/$name", null)
    }
}

private class PickerDelegate(val onPicked: (String, ByteArray) -> Unit) : NSObject(), UIDocumentPickerDelegateProtocol {
    override fun documentPicker(controller: UIDocumentPickerViewController, didPickDocumentsAtURLs: List<*>) {
        val url = didPickDocumentsAtURLs.firstOrNull() as? NSURL ?: return
        val data = NSData.dataWithContentsOfURL(url) ?: return
        // 32MB: imported songs and music tracks comfortably fit; anything
        // larger can't be speech anyway.
        if (data.length > 32u * 1024u * 1024u) return
        onPicked(url.lastPathComponent ?: "Imported song", data.toBytes())
    }
}

/** Apple's speech recognition, kept on the device, with the same audio used for pitches.
 *
 * v1.71.0 crash fix: `SFSpeechRecognizer(locale:)` is a failable Objective-C
 * initializer — for a locale without a speech model (Nepali!) it returns nil,
 * and Kotlin surfaces nil from a failable init as a NullPointerException.
 * That exception flew out of the authorization lambda chain and killed the
 * app the instant dictation started (video 16-12, `ThrowNullPointerException`
 * inside `Dictation.$start$lambda…`, dispatched from `Platform.ios.kt`'s
 * knbridge). The recognizer is now built defensively and any failure becomes
 * a spoken message instead of a crash. The class also transcribes imported
 * audio files (recorded takes, music) through the same on-device engine. */
private class Dictation {
    private var engine: AVAudioEngine? = null
    private var speech: SFSpeechRecognizer? = null
    private var request: SFSpeechAudioBufferRecognitionRequest? = null
    private var task: SFSpeechRecognitionTask? = null
    private var listener: DictationListener? = null
    private var errors = 0
    private var fileMode = false
    private var filePhrases = 0
    @Volatile private var feeding = false
    private var feeder: Worker? = null

    /** Builds a recognizer without ever letting a nil-backed init throw. */
    private fun recognizerFor(language: String): SFSpeechRecognizer? = try {
        SFSpeechRecognizer(locale = NSLocale(localeIdentifier = language))
    } catch (_: Exception) {
        null
    } ?: try {
        // Fall back to the device's own locale before giving up.
        SFSpeechRecognizer()
    } catch (_: Exception) {
        null
    }

    fun start(language: String, listener: DictationListener) {
        stop()
        this.listener = listener
        fileMode = false
        SFSpeechRecognizer.requestAuthorization { status ->
            onMain {
                if (this.listener !== listener) return@onMain
                if (status != SFSpeechRecognizerAuthorizationStatus.SFSpeechRecognizerAuthorizationStatusAuthorized) {
                    listener.failed("Speech recognition is off. Allow it in Settings.")
                    return@onMain
                }
                AVAudioSession.sharedInstance().requestRecordPermission { allowed ->
                    onMain {
                        if (this.listener !== listener) return@onMain
                        if (allowed) begin(language) else listener.failed("Microphone access is off. Allow it in Settings.")
                    }
                }
            }
        }
    }

    /** Transcribes an imported recording or music file, entirely on device.
     *  [name] keeps the picked file's extension: AVAudioFile opens by content,
     *  but a wrong extension (everything used to land as .aac) can make the
     *  open fail for wav/mp3/flac files on some iOS builds. */
    fun startFile(audio: ByteArray, name: String, language: String, listener: DictationListener) {
        stop()
        this.listener = listener
        fileMode = true
        filePhrases = 0
        SFSpeechRecognizer.requestAuthorization { status ->
            onMain {
                if (this.listener !== listener) return@onMain
                if (status != SFSpeechRecognizerAuthorizationStatus.SFSpeechRecognizerAuthorizationStatusAuthorized) {
                    listener.failed("Speech recognition is off. Allow it in Settings.")
                    return@onMain
                }
                beginFile(audio, name, language)
            }
        }
    }

    private fun begin(language: String) {
        // Every failure becomes a message, never a crash: the failable
        // ObjC initializers below throw Kotlin NullPointerException when
        // the platform answers nil.
        try {
            beginLive(language)
        } catch (e: Exception) {
            listener?.failed("Speech recognition couldn't start on this iPhone.")
        }
    }

    private fun beginLive(language: String) {
        val recognizer = recognizerFor(language)
        // A locale without a model (Nepali on most iPhones) falls back to the
        // device language: the sheet must say so instead of presenting wrong words.
        if (recognizer != null && recognizer.locale.localeIdentifier != language) {
            listener?.fallback(recognizer.locale.localeIdentifier)
        }
        if (recognizer == null || !recognizer.isAvailable()) {
            listener?.failed("Speech recognition is not available for this language.")
            return
        }
        if (!recognizer.supportsOnDeviceRecognition) {
            listener?.failed("This iPhone has no offline speech recognition for this language.")
            return
        }
        speech = recognizer
        val session = AVAudioSession.sharedInstance()
        session.setCategory(AVAudioSessionCategoryPlayAndRecord, AVAudioSessionCategoryOptionDefaultToSpeaker, null)
        session.setActive(true, error = null)
        val next = AVAudioEngine()
        val input = next.inputNode
        val format = input.outputFormatForBus(0u)
        if (format.sampleRate <= 0.0) {
            listener?.failed("No microphone is available.")
            return
        }
        listen()
        val rate = format.sampleRate.toInt()
        input.installTapOnBus(0u, 4096u, format) { buffer, _ ->
            if (buffer != null) {
                request?.appendAudioPCMBuffer(buffer)
                val channel = buffer.floatChannelData?.get(0)
                if (channel != null) {
                    val count = minOf(buffer.frameLength.toInt(), 4096)
                    val samples = FloatArray(count) { channel[it] }
                    onMain { listener?.samples(samples, rate) }
                }
            }
        }
        next.prepare()
        next.startAndReturnError(null)
        engine = next
    }

    private fun beginFile(audio: ByteArray, name: String, language: String) {
        try {
            beginFileUnsafe(audio, name, language)
        } catch (e: Exception) {
            listener?.failed("Speech recognition couldn't start on this iPhone.")
        }
    }

    private fun beginFileUnsafe(audio: ByteArray, name: String, language: String) {
        val recognizer = recognizerFor(language)
        if (recognizer != null && recognizer.locale.localeIdentifier != language) {
            listener?.fallback(recognizer.locale.localeIdentifier)
        }
        if (recognizer == null || !recognizer.isAvailable()) {
            listener?.failed("Speech recognition is not available for this language.")
            return
        }
        if (!recognizer.supportsOnDeviceRecognition) {
            listener?.failed("This iPhone has no offline speech recognition for this language.")
            return
        }
        speech = recognizer
        // The bytes arrive as a ByteArray; the speech engine reads a file URL.
        val stamp = (NSDate().timeIntervalSince1970 * 1000.0).toLong()
        // keep the picked file's real extension (mp3/m4a/wav/flac/…); a bare or
        // exotic one falls back to the raw name without a dot — Core Audio
        // sniffs the content either way
        val dot = name.lastIndexOf('.')
        val ext = if (dot > 0 && dot < name.length - 1 && name.length - dot <= 6 &&
            name.substring(dot + 1).all { it.isLetterOrDigit() }
        ) name.substring(dot) else ""
        val path = NSTemporaryDirectory() + "cs-import-$stamp$ext"
        if (!audio.toData().writeToFile(path, true)) {
            listener?.failed("Couldn't read this audio file.")
            return
        }
        val file = try {
            AVAudioFile(forReading = NSURL.fileURLWithPath(path), error = null)
        } catch (_: Exception) {
            null
        }
        if (file == null) {
            listener?.failed("This audio format can't be read on this iPhone.")
            return
        }
        listen()
        val rate = file.processingFormat.sampleRate.toInt()
        feeding = true
        // Background feed on a Kotlin/Native worker (the JVM-style `thread`
        // builder does not exist on iOS) — ≈4× realtime: the recogniser keeps
        // up, and the level bars and pitch tracker on the main thread stay
        // smooth.
        Worker.start().also { feeder = it }.executeAfter(0L) {
            val capacity = 8192u
            val buffer = try {
                AVAudioPCMBuffer(pCMFormat = file.processingFormat, frameCapacity = capacity)
            } catch (_: Exception) {
                null
            }
            if (buffer == null) {
                onMain { listener?.failed("This audio format can't be read on this iPhone.") }
                feeding = false
            } else {
                while (feeding) {
                    val read = try {
                        file.readIntoBuffer(buffer, error = null)
                    } catch (_: Exception) {
                        false
                    }
                    if (!read || buffer.frameLength == 0u) break
                    val current = request ?: break
                    current.appendAudioPCMBuffer(buffer)
                    val channel = buffer.floatChannelData?.get(0)
                    if (channel != null) {
                        val count = buffer.frameLength.toInt()
                        val samples = FloatArray(count) { channel[it] }
                        onMain { listener?.samples(samples, rate) }
                    }
                    usleep(45_000u)
                }
                if (feeding) request?.endAudio()
                feeding = false
            }
        }
    }

    private fun listen() {
        val recognizer = speech ?: return
        val next = SFSpeechAudioBufferRecognitionRequest()
        next.requiresOnDeviceRecognition = true
        next.shouldReportPartialResults = true
        request = next
        task = recognizer.recognitionTaskWithRequest(next) { result, error ->
            onMain {
                if (request !== next) return@onMain
                if (result != null) {
                    errors = 0
                    val text = result.bestTranscription.formattedString
                    if (result.isFinal()) {
                        listener?.phrase(text)
                        if (fileMode) {
                            filePhrases++
                            listener?.completed()
                        } else {
                            listen()
                        }
                    } else {
                        listener?.partial(text)
                    }
                } else if (error != null) {
                    if (fileMode) {
                        // A trailing error after the file ended is just how the
                        // session closes; only surface it when nothing was heard.
                        if (filePhrases == 0 && ++errors > 2) listener?.failed(error.localizedDescription)
                    } else {
                        // Silence ends a task with an error; give up only if it keeps failing.
                        if (++errors <= 3) listen() else listener?.failed(error.localizedDescription)
                    }
                }
            }
        }
    }

    fun finishPhrase() {
        request?.endAudio()
    }

    fun stop() {
        listener = null
        errors = 0
        fileMode = false
        feeding = false
        feeder = null // the worker's loop sees feeding=false and exits
        task?.cancel()
        task = null
        request = null
        val current = engine ?: return
        engine = null
        current.inputNode.removeTapOnBus(0u)
        current.stop()
        AVAudioSession.sharedInstance().setCategory(AVAudioSessionCategoryPlayback, error = null)
    }
}

private class IosPlatform : Platform {
    override val files: FileStore = IosFiles()
    override val audio: AudioOut = IosAudio()
    override val measure: Measure = iosMeasure
    private val microphone = Microphone(documentsDirectory())
    private val dictation = Dictation()

    /** UIKit holds delegates weakly, so keep a reference. */
    private var delegate: PickerDelegate? = null
    private var photoDelegate: PhotoDelegate? = null
    private val wordList by lazy {
        val path = NSBundle.mainBundle.pathForResource("words", ofType = "txt")
        path?.let { NSString.stringWithContentsOfFile(it, NSUTF8StringEncoding, null) }
            ?.split('\n')?.filter { it.isNotBlank() }.orEmpty()
    }

    private fun present(controller: UIViewController) {
        topController()?.presentViewController(controller, animated = true, completion = null)
    }

    override fun share(title: String, text: String) {
        val top = topController() ?: return
        val sheet = UIActivityViewController(activityItems = listOf(text), applicationActivities = null)
        sheet.popoverPresentationController?.sourceView = top.view // needed on iPad
        present(sheet)
    }

    override fun readClipboard(onText: (String?) -> Unit) {
        // UIPasteboard is main-thread only. iOS 16+ shows its "Allow Paste"
        // banner on the first cross-app read and hands the app's own (usually
        // empty) data until the user answers, so a short retry gives the tap
        // on Allow a chance to land before we report "no text".
        var tries = 0
        fun read() {
            onMain {
                val text = UIPasteboard.generalPasteboard.string
                if ((text == null || text.isBlank()) && tries < 3) {
                    tries++
                    dispatch_after(
                        dispatch_time(DISPATCH_TIME_NOW, 450_000_000L), // 450 ms
                        dispatch_get_main_queue(),
                    ) { read() }
                } else {
                    onText(text)
                }
            }
        }
        read()
    }

    override fun pickFile(onPicked: (name: String, content: ByteArray) -> Unit) {
        val picker = UIDocumentPickerViewController(forOpeningContentTypes = listOf(UTTypeItem), asCopy = true)
        delegate = PickerDelegate(onPicked)
        picker.delegate = delegate
        present(picker)
    }

    override fun saveFile(name: String, mime: String, content: ByteArray) {
        val path = NSTemporaryDirectory() + name
        if (!content.toData().writeToFile(path, true)) return
        present(UIDocumentPickerViewController(forExportingURLs = listOf(NSURL.fileURLWithPath(path)), asCopy = true))
    }

    override fun readPdf(content: ByteArray): List<PdfGlyph> = glyphsOf(content)

    override fun renderPdf(pages: List<Page>): ByteArray = pdfOf(pages)

    override fun printPdf(name: String, content: ByteArray) {
        val controller = UIPrintInteractionController.sharedPrintController()
        controller.printingItem = content.toData()
        controller.presentAnimated(true, completionHandler = null)
    }

    override fun keepScreenOn(on: Boolean) {
        UIApplication.sharedApplication.idleTimerDisabled = on
    }

    override fun listen(onSamples: (FloatArray, sampleRate: Int) -> Unit, onDenied: () -> Unit) =
        microphone.withPermission({ microphone.listen(onSamples) }, onDenied)

    override fun stopListening() = microphone.stopListening()

    override fun startRecording(file: String, onStarted: () -> Unit, onDenied: () -> Unit) =
        microphone.withPermission({ if (microphone.startRecording(file)) onStarted() else onDenied() }, onDenied)

    override fun stopRecording() = microphone.stopRecording()
    override fun playRecording(file: String) = microphone.play(file)
    override fun stopPlayback() = microphone.stopPlayback()
    override fun deleteRecording(file: String) = microphone.delete(file)

    override fun pickImages(onPicked: (List<ByteArray>) -> Unit) {
        val configuration = PHPickerConfiguration()
        configuration.selectionLimit = 10
        val picker = PHPickerViewController(configuration = configuration)
        photoDelegate = PhotoDelegate(onPicked)
        picker.delegate = photoDelegate
        present(picker)
    }

    override fun recognize(files: List<ByteArray>, isPdf: Boolean, onResult: (List<OcrWord>?) -> Unit) {
        dispatch_async(dispatch_get_global_queue(0, 0u)) {
            val words = try {
                if (isPdf) wordsInPdf(files.first()) else wordsInImages(files)
            } catch (e: Exception) {
                null
            }
            onMain { onResult(words) }
        }
    }

    override fun startDictation(language: String, listener: DictationListener) = dictation.start(language, listener)
    override fun startFileDictation(name: String, audio: ByteArray, language: String, listener: DictationListener) =
        dictation.startFile(audio, name, language, listener)
    override fun finishPhrase() = dictation.finishPhrase()
    override fun stopDictation() = dictation.stop()

    override fun pickAudioFile(onPicked: (name: String, bytes: ByteArray) -> Unit) {
        val picker = UIDocumentPickerViewController(forOpeningContentTypes = listOf(UTTypeAudio), asCopy = true)
        delegate = PickerDelegate(onPicked)
        picker.delegate = delegate
        present(picker)
    }

    override fun words(): List<String> = wordList
}

@Composable
actual fun rememberCreateSongsPlatform(): Platform = remember { IosPlatform() }
