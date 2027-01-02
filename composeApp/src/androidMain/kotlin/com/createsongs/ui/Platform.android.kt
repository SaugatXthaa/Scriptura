package com.createsongs.ui

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.ExifInterface
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.provider.OpenableColumns
import android.util.AtomicFile
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import com.createsongs.audio.AudioOut
import com.createsongs.audio.SAMPLE_RATE
import com.createsongs.data.FileStore
import com.createsongs.smart.OcrWord
import com.createsongs.smart.PdfGlyph
import com.createsongs.tab.Face
import com.createsongs.tab.Measure
import com.createsongs.tab.Page
import com.createsongs.tab.Shape
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.TextRecognizer
import com.google.mlkit.vision.text.devanagari.DevanagariTextRecognizerOptions
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.text.TextPosition
import android.annotation.SuppressLint
import android.speech.RecognitionListener
import android.speech.RecognitionSupport
import android.speech.RecognitionSupportCallback
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import kotlin.concurrent.Volatile
import kotlin.concurrent.thread
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.OutputStream
import java.util.Locale

/* Scriptura host of the CreateSongs platform — every class below is the
 * standalone app's MainActivity.kt implementation with byte-for-byte the
 * same behaviour: atomic private-file store, AudioTrack chord/tab playback,
 * Android PDF writing (PdfDocument) and reading with positioned glyphs
 * (pdfbox), the bundled on-device ML Kit text recogniser, SAF document
 * pickers, system print, keep-screen-on, microphone capture and AAC takes.
 * The only shape change: the Activity's registered result launchers moved
 * into compose (rememberLauncherForActivityResult), so Scriptura's own
 * MainActivity stays untouched. */

private class AndroidFiles(private val directory: File) : FileStore {
    override fun read(name: String): String? {
        val file = File(directory, name)
        // AtomicFile may hold the data in a backup file after an interrupted write.
        if (!file.exists() && !File(directory, "$name.bak").exists()) return null
        return AtomicFile(file).readFully().decodeToString()
    }

    override fun write(name: String, text: String) {
        val atomic = AtomicFile(File(directory, name))
        val stream = atomic.startWrite()
        try {
            stream.write(text.encodeToByteArray())
            atomic.finishWrite(stream)
        } catch (e: Exception) {
            atomic.failWrite(stream)
            throw e
        }
    }
}

private class AndroidAudio : AudioOut {
    private var track: AudioTrack? = null
    private var writer: Thread? = null
    @Volatile private var generation = 0

    override fun play(samples: ShortArray, loop: Boolean, volume: Float) {
        stop()
        if (samples.isEmpty()) return
        val minimum = AudioTrack.getMinBufferSize(SAMPLE_RATE, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val next = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build(),
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setSampleRate(SAMPLE_RATE)
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build(),
            )
            .setTransferMode(AudioTrack.MODE_STREAM)
            .setBufferSizeInBytes(maxOf(minimum, 8192))
            .build()
        next.setVolume(volume)
        next.play()
        track = next
        val mine = generation
        writer = Thread {
            var at = 0
            while (mine == generation) {
                val n = next.write(samples, at, minOf(2048, samples.size - at))
                if (n <= 0) break
                at += n
                if (at >= samples.size) {
                    if (!loop) break
                    at = 0
                }
            }
        }.also { it.start() }
    }

    override fun stop() {
        generation++
        // Pausing also releases a blocked write.
        track?.pause()
        track?.flush()
        writer?.join(500)
        writer = null
        track?.release()
        track = null
    }
}

private fun typeface(face: Face, bold: Boolean): Typeface = Typeface.create(
    when (face) {
        Face.Sans -> Typeface.SANS_SERIF
        Face.Mono -> Typeface.MONOSPACE
        Face.Serif -> Typeface.SERIF
    },
    if (bold) Typeface.BOLD else Typeface.NORMAL,
)

private val androidMeasure = Measure { text, size, face, bold ->
    Paint(Paint.ANTI_ALIAS_FLAG or Paint.LINEAR_TEXT_FLAG).apply {
        textSize = size
        typeface = typeface(face, bold)
    }.measureText(text)
}

private fun pdfOf(pages: List<Page>): ByteArray {
    val document = PdfDocument()
    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.LINEAR_TEXT_FLAG)
    pages.forEachIndexed { index, page ->
        val info = PdfDocument.PageInfo.Builder(page.width.toInt(), page.height.toInt(), index + 1).create()
        val target = document.startPage(info)
        val canvas = target.canvas
        for (shape in page.shapes) {
            when (shape) {
                is Shape.Box -> {
                    paint.style = Paint.Style.FILL
                    paint.color = shape.color.toInt()
                    canvas.drawRoundRect(shape.x, shape.y, shape.x + shape.w, shape.y + shape.h, shape.radius, shape.radius, paint)
                }
                is Shape.Line -> {
                    paint.style = Paint.Style.STROKE
                    paint.strokeCap = Paint.Cap.ROUND
                    paint.strokeWidth = shape.width
                    paint.color = shape.color.toInt()
                    for (i in 0 until shape.points.size - 3 step 2) {
                        canvas.drawLine(shape.points[i], shape.points[i + 1], shape.points[i + 2], shape.points[i + 3], paint)
                    }
                }
                is Shape.Label -> {
                    paint.style = Paint.Style.FILL
                    paint.color = shape.color.toInt()
                    paint.textSize = shape.size
                    paint.typeface = typeface(shape.face, shape.bold)
                    val x = if (shape.centered) shape.x - paint.measureText(shape.text) / 2 else shape.x
                    canvas.drawText(shape.text, x, shape.y - (paint.ascent() + paint.descent()) / 2, paint)
                }
            }
        }
        document.finishPage(target)
    }
    val out = ByteArrayOutputStream()
    document.writeTo(out)
    document.close()
    return out.toByteArray()
}

/** Every character of a PDF with its position, so chords can be matched to syllables. */
private fun glyphsOf(content: ByteArray): List<PdfGlyph> = PDDocument.load(content).use { document ->
    val out = mutableListOf<PdfGlyph>()
    val stripper = object : PDFTextStripper() {
        override fun writeString(text: String, textPositions: MutableList<TextPosition>) {
            textPositions.forEach {
                out += PdfGlyph(currentPageNo, it.xDirAdj, it.yDirAdj, it.widthDirAdj, it.fontSizeInPt, it.unicode)
            }
        }
    }
    stripper.sortByPosition = true
    stripper.endPage = 30
    stripper.getText(document)
    out
}

/** Decodes a picture upright, shrinking very large photos. */
private fun bitmapOf(bytes: ByteArray): Bitmap {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    var sample = 1
    while (bounds.outWidth.toLong() * bounds.outHeight / (sample * sample) > 12_000_000) sample *= 2
    val options = BitmapFactory.Options().apply { inSampleSize = sample }
    val bitmap = requireNotNull(BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)) { "Not a picture" }
    val degrees = when (ExifInterface(ByteArrayInputStream(bytes)).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1)) {
        ExifInterface.ORIENTATION_ROTATE_90 -> 90f
        ExifInterface.ORIENTATION_ROTATE_180 -> 180f
        ExifInterface.ORIENTATION_ROTATE_270 -> 270f
        else -> 0f
    }
    if (degrees == 0f) return bitmap
    return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, Matrix().apply { postRotate(degrees) }, true)
}

/** The on-device recognisers bundled with the app. */
private fun wordsIn(bitmap: Bitmap, page: Int): List<OcrWord> {
    // The Devanagari model reads Nepali and Latin alike; for pages that are
    // mostly English it garbles the words, so the Latin one is used there.
    val nepali = read(TextRecognition.getClient(DevanagariTextRecognizerOptions.Builder().build()), bitmap, page)
    val devanagari = nepali.sumOf { word -> word.text.count { it in '\u0900'..'\u097F' } }
    val latin = nepali.sumOf { word -> word.text.count { it.isLetter() && it !in '\u0900'..'\u097F' } }
    return if (devanagari > 3 && devanagari >= latin) nepali
    else read(TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS), bitmap, page)
}

private fun read(recognizer: TextRecognizer, bitmap: Bitmap, page: Int): List<OcrWord> {
    try {
        val result = Tasks.await(recognizer.process(InputImage.fromBitmap(bitmap, 0)))
        return result.textBlocks.flatMap { it.lines }.flatMap { line ->
            val corners = line.cornerPoints
            val slope = if (corners != null && corners[1].x != corners[0].x) {
                (corners[1].y - corners[0].y).toFloat() / (corners[1].x - corners[0].x)
            } else 0f
            line.elements.mapNotNull { element ->
                element.boundingBox?.let {
                    OcrWord(page, it.left.toFloat(), it.exactCenterY(), it.width().toFloat(), it.height().toFloat(), element.text, slope)
                }
            }
        }
    } finally {
        recognizer.close()
    }
}

private fun wordsInPdf(content: ByteArray, cache: File): List<OcrWord> {
    val file = File.createTempFile("scan", ".pdf", cache)
    try {
        file.writeBytes(content)
        PdfRenderer(ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)).use { renderer ->
            return (0 until minOf(renderer.pageCount, 15)).flatMap { number ->
                val bitmap = renderer.openPage(number).use { page ->
                    Bitmap.createBitmap(page.width * 5 / 2, page.height * 5 / 2, Bitmap.Config.ARGB_8888).also {
                        it.eraseColor(Color.WHITE)
                        page.render(it, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    }
                }
                wordsIn(bitmap, number).also { bitmap.recycle() }
            }
        }
    } finally {
        file.delete()
    }
}

private class PdfPrinter(private val name: String, private val content: ByteArray) : PrintDocumentAdapter() {
    override fun onLayout(
        oldAttributes: PrintAttributes?,
        newAttributes: PrintAttributes?,
        cancellationSignal: CancellationSignal?,
        callback: LayoutResultCallback,
        extras: Bundle?,
    ) {
        if (cancellationSignal?.isCanceled == true) return callback.onLayoutCancelled()
        val info = PrintDocumentInfo.Builder("$name.pdf").setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT).build()
        callback.onLayoutFinished(info, true)
    }

    override fun onWrite(
        pages: Array<out PageRange>?,
        destination: ParcelFileDescriptor,
        cancellationSignal: CancellationSignal?,
        callback: WriteResultCallback,
    ) {
        try {
            FileOutputStream(destination.fileDescriptor).use { it.write(content) }
            callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
        } catch (e: Exception) {
            callback.onWriteFailed(e.message)
        }
    }
}

/** Microphone capture for the tuner and recording for takes. */
private class Microphone(private val context: Context) {
    @Volatile private var listening = false
    private var capture: Thread? = null
    private var recorder: MediaRecorder? = null
    private var player: MediaPlayer? = null

    private fun file(name: String) = File(context.filesDir, name)

    fun listen(onSamples: (FloatArray, Int) -> Unit) {
        stopListening()
        val rate = 44100
        val minimum = AudioRecord.getMinBufferSize(rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        if (minimum <= 0) return
        val record = AudioRecord(
            MediaRecorder.AudioSource.MIC, rate, AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT, maxOf(minimum, 8192),
        )
        if (record.state != AudioRecord.STATE_INITIALIZED) return record.release()
        listening = true
        capture = Thread {
            val block = ShortArray(4096)
            record.startRecording()
            while (listening) {
                var filled = 0
                while (listening && filled < block.size) {
                    val n = record.read(block, filled, block.size - filled)
                    if (n <= 0) break
                    filled += n
                }
                if (filled == block.size) onSamples(FloatArray(filled) { block[it] / 32768f }, rate)
            }
            record.stop()
            record.release()
        }.also { it.start() }
    }

    fun stopListening() {
        listening = false
        capture?.join(500)
        capture = null
    }

    fun startRecording(name: String): Boolean {
        stopRecording()
        @Suppress("DEPRECATION")
        val next = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(context) else MediaRecorder()
        return try {
            next.setAudioSource(MediaRecorder.AudioSource.MIC)
            next.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            next.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            next.setAudioSamplingRate(44100)
            next.setAudioEncodingBitRate(128000)
            next.setOutputFile(file(name).absolutePath)
            next.prepare()
            next.start()
            recorder = next
            true
        } catch (e: Exception) {
            next.release()
            false
        }
    }

    fun stopRecording() {
        val current = recorder ?: return
        recorder = null
        try {
            current.stop()
        } catch (e: RuntimeException) {
            // Stopped before any audio arrived.
        }
        current.release()
    }

    fun play(name: String) {
        stopPlayback()
        if (!file(name).exists()) return
        player = MediaPlayer().apply {
            setDataSource(file(name).absolutePath)
            prepare()
            start()
        }
    }

    fun stopPlayback() {
        player?.release()
        player = null
    }

    fun delete(name: String) {
        file(name).delete()
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/**
 * On-device speech recognition. From Android 13 the app feeds the recogniser
 * itself, so it can also hear the pitches for chord suggestions.
 */
private class Dictation(private val context: Context) : RecognitionListener {
    private val main = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private var listener: DictationListener? = null
    private var language = "en-US"
    @Volatile private var feeding = false
    @Volatile private var sink: OutputStream? = null
    private var source: ParcelFileDescriptor? = null
    private var microphone: Thread? = null
    // v1.71.0: imported audio (a recorded take / music track) is decoded and
    // fed through the same audio-injection pipe — no microphone involved.
    @Volatile private var fileMode = false
    @Volatile private var heardAnything = false
    private var feeder: Thread? = null

    fun start(language: String, listener: DictationListener) {
        stop()
        if (Build.VERSION.SDK_INT < 31 || !SpeechRecognizer.isOnDeviceRecognitionAvailable(context)) {
            listener.failed("This phone has no offline speech recognition (Android 12 or later is needed).")
            return
        }
        this.listener = listener
        this.language = language
        recognizer = SpeechRecognizer.createOnDeviceSpeechRecognizer(context).also { it.setRecognitionListener(this) }
        if (Build.VERSION.SDK_INT >= 33) startMicrophone()
        reportModel(language)
        listen(RATE)
    }

    /**
     * v1.78.0: a phone without a speech model for the chosen language silently
     * answers in its own language. Android 13 can tell us beforehand, so the
     * sheet can say that the words are not Nepali. The check never blocks
     * dictation: a failure here changes nothing.
     */
    private fun reportModel(language: String) {
        if (Build.VERSION.SDK_INT < 33) return
        val current = recognizer ?: return
        try {
            val probe = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE, language)
                .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            current.checkRecognitionSupport(probe, context.mainExecutor, object : RecognitionSupportCallback {
                override fun onSupportResult(support: RecognitionSupport) {
                    // Nepali is on some phones only as a downloaded offline
                    // model, on others only while online. Either one is enough
                    // to dictate in Nepali; only a phone with neither is told.
                    val offline = support.installedOnDeviceLanguages + support.pendingOnDeviceLanguages
                    val online = support.onlineLanguages
                    val supported = (offline + online).any { it.equals(language, ignoreCase = true) }
                    if (!supported) listener?.fallback(Locale.getDefault().toLanguageTag())
                }

                override fun onError(error: Int) {}
            })
        } catch (_: Exception) {
            // An older or modified recogniser: carry on as before.
        }
    }

    /** v1.71.0 (user request): transcribe an imported recording or music file. */
    fun startFile(language: String, listener: DictationListener, audio: ByteArray) {
        stop()
        if (Build.VERSION.SDK_INT < 33 || !SpeechRecognizer.isOnDeviceRecognitionAvailable(context)) {
            listener.failed("This phone has no offline file transcription (Android 13 or later is needed).")
            return
        }
        this.listener = listener
        this.language = language
        fileMode = true
        heardAnything = false
        recognizer = SpeechRecognizer.createOnDeviceSpeechRecognizer(context).also { it.setRecognitionListener(this) }
        reportModel(language)
        listen(RATE)
        feeding = true
        feeder = thread(name = "cs-file-dictation") { feedFile(audio) }
    }

    private fun listen(rate: Int) {
        val current = recognizer ?: return
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, language)
            .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
        if (Build.VERSION.SDK_INT >= 33) {
            closePipe()
            val ends = ParcelFileDescriptor.createPipe()
            source = ends[0]
            sink = ParcelFileDescriptor.AutoCloseOutputStream(ends[1])
            intent.putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE, ends[0])
                .putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_CHANNEL_COUNT, 1)
                .putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_ENCODING, AudioFormat.ENCODING_PCM_16BIT)
                .putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_SAMPLING_RATE, rate)
        }
        current.startListening(intent)
    }

    @SuppressLint("MissingPermission") // only started after the permission is granted
    private fun startMicrophone() {
        val minimum = AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        if (minimum <= 0) return
        val record = AudioRecord(
            MediaRecorder.AudioSource.MIC, RATE, AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT, maxOf(minimum, 8192),
        )
        if (record.state != AudioRecord.STATE_INITIALIZED) return record.release()
        feeding = true
        microphone = Thread {
            val block = ShortArray(4096)
            record.startRecording()
            while (feeding) {
                val n = record.read(block, 0, block.size)
                if (n <= 0) continue
                val bytes = ByteArray(n * 2)
                for (i in 0 until n) {
                    bytes[i * 2] = block[i].toInt().toByte()
                    bytes[i * 2 + 1] = (block[i].toInt() shr 8).toByte()
                }
                try {
                    sink?.write(bytes)
                } catch (e: IOException) {
                    // The phrase ended and its pipe closed.
                }
                val samples = FloatArray(n) { block[it] / 32768f }
                main.post { listener?.samples(samples, RATE) }
            }
            record.stop()
            record.release()
        }.also { it.start() }
    }

    fun finishPhrase() {
        recognizer?.stopListening()
    }

    /** Decodes an imported audio file (mp3/m4a/wav) and feeds it to the recogniser pipe. */
    private fun feedFile(audio: ByteArray) {
        val stamp = System.currentTimeMillis()
        val temp = File(context.cacheDir, "cs-import-$stamp.bin")
        var extractor: MediaExtractor? = null
        var codec: MediaCodec? = null
        try {
            FileOutputStream(temp).use { it.write(audio) }
            val ex = MediaExtractor()
            extractor = ex
            ex.setDataSource(temp.absolutePath)
            var trackIndex = -1
            var format: MediaFormat? = null
            for (i in 0 until ex.trackCount) {
                val f = ex.getTrackFormat(i)
                val mime = f.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("audio/")) {
                    trackIndex = i
                    format = f
                    break
                }
            }
            val audioFormat = format ?: return deliverFailure("This audio format can't be read on this phone.")
            val inRate = if (audioFormat.containsKey(MediaFormat.KEY_SAMPLE_RATE)) audioFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE) else 44100
            val channels = if (audioFormat.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) audioFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT) else 1
            val mime = audioFormat.getString(MediaFormat.KEY_MIME) ?: return deliverFailure("This audio format can't be read on this phone.")
            ex.selectTrack(trackIndex)
            val decoder = MediaCodec.createDecoderByType(mime)
            codec = decoder
            decoder.configure(audioFormat, null, null, 0)
            decoder.start()

            // Streaming linear resampler to RATE/mono — the recogniser pipe is
            // declared 16 kHz, whatever the file's native shape is.
            var carry = ShortArray(0)
            var carryStart = 0 // consumed prefix of carry
            var frac = 0.0     // fractional position between carry samples
            val step = inRate.toDouble() / RATE

            val info = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            while (feeding && !outputDone) {
                if (!inputDone) {
                    val inIndex = decoder.dequeueInputBuffer(10_000)
                    if (inIndex >= 0) {
                        val buffer = decoder.getInputBuffer(inIndex)
                        if (buffer == null) {
                            decoder.queueInputBuffer(inIndex, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputDone = true
                        } else {
                            val sampleSize = ex.readSampleData(buffer, 0)
                            if (sampleSize < 0) {
                                decoder.queueInputBuffer(inIndex, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                                inputDone = true
                            } else {
                                decoder.queueInputBuffer(inIndex, 0, sampleSize, ex.sampleTime, 0)
                                ex.advance()
                            }
                        }
                    }
                }
                val outIndex = decoder.dequeueOutputBuffer(info, 10_000)
                if (outIndex >= 0) {
                    val out = decoder.getOutputBuffer(outIndex)
                    if (out != null && info.size > 0) {
                        out.position(info.offset)
                        out.limit(info.offset + info.size)
                        // PCM16 little-endian → ShortArray, stereo mixed to mono
                        val frames = info.size / 2 / channels
                        val incoming = ShortArray(frames)
                        for (i in 0 until frames) {
                            var sum = 0
                            for (c in 0 until channels) {
                                val lo = out.get().toInt() and 0xFF
                                val hi = out.get().toInt()
                                sum += (hi shl 8) or lo
                            }
                            incoming[i] = (sum / channels).toShort()
                        }
                        decoder.releaseOutputBuffer(outIndex, false)

                        // append to the carry buffer and emit resampled mono blocks
                        carry = if (carryStart > 0) {
                            val rest = carry.copyOfRange(carryStart, carry.size)
                            carryStart = 0
                            rest + incoming
                        } else {
                            carry + incoming
                        }
                        // number of whole-sample pairs available
                        val available = carry.size - carryStart
                        if (available > 2) {
                            val emit = ShortArray(2048)
                            var produced = 0
                            while (produced < emit.size) {
                                val position = frac
                                val index = position.toInt()
                                if (index + 1 >= carry.size - carryStart) break
                                val s0 = carry[carryStart + index].toFloat()
                                val s1 = carry[carryStart + index + 1].toFloat()
                                emit[produced] = (s0 + (s1 - s0) * (position - index).toFloat()).toInt().toShort()
                                produced++
                                frac = position + step
                            }
                            val consumed = frac.toInt()
                            carryStart += consumed
                            frac -= consumed
                            if (produced > 0) emitBlock(emit, produced)
                        }
                    } else {
                        decoder.releaseOutputBuffer(outIndex, false)
                    }
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) outputDone = true
                } else if (outIndex == MediaCodec.INFO_OUTPUT_BUFFERS_CHANGED || outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED || outIndex == MediaCodec.INFO_TRY_AGAIN_LATER) {
                    // keep draining — the EOS output buffer still has to come out
                }
            }
        } catch (e: Exception) {
            deliverFailure("Couldn't read this audio file (${e.javaClass.simpleName}).")
        } finally {
            try { codec?.stop() } catch (_: Exception) {}
            try { codec?.release() } catch (_: Exception) {}
            try { extractor?.release() } catch (_: Exception) {}
            temp.delete()
            if (feeding) closePipe() // end of stream → the recogniser finalises
            feeding = false
        }
    }

    /** Writes one resampled block into the pipe and reports it as samples. */
    private fun emitBlock(block: ShortArray, count: Int) {
        val current = listener ?: return
        val sinkNow = sink ?: return
        val bytes = ByteArray(count * 2)
        for (i in 0 until count) {
            val v = block[i].toInt()
            bytes[i * 2] = (v and 0xFF).toByte()
            bytes[i * 2 + 1] = (v shr 8).toByte()
        }
        try {
            sinkNow.write(bytes) // backpressure against the service's read speed
        } catch (e: IOException) {
            return
        }
        heardAnything = true
        val samples = FloatArray(count) { block[it] / 32768f }
        main.post { listener?.samples(samples, RATE) }
    }

    /** Reports an import failure and tears the recogniser down atomically:
     *  the listener is detached BEFORE the message is posted, so exactly one
     *  failure is ever delivered — the stale recogniser can neither leak nor
     *  fire a late completed()/onResults/onError AFTER it (it used to stay
     *  alive, fileMode still set, listening to a dead pipe). */
    private fun deliverFailure(message: String) {
        feeding = false
        fileMode = false
        val notify = listener
        listener = null
        closePipe()
        main.post {
            notify?.failed(message)
            recognizer?.destroy()
            recognizer = null
        }
    }

    fun stop() {
        listener = null
        feeding = false
        fileMode = false
        closePipe()
        microphone?.join(500)
        microphone = null
        feeder?.join(500)
        feeder = null
        recognizer?.destroy()
        recognizer = null
    }

    private fun text(results: Bundle?) = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()

    private fun closePipe() {
        try {
            sink?.close()
            source?.close()
        } catch (e: IOException) {
            // Already closed.
        }
        sink = null
        source = null
    }

    private fun again() {
        main.postDelayed({ if (listener != null && !fileMode) listen(RATE) }, 120)
    }

    override fun onResults(results: Bundle?) {
        listener?.phrase(text(results))
        if (fileMode) {
            listener?.completed()
        } else {
            again()
        }
    }

    override fun onPartialResults(partialResults: Bundle?) {
        val words = text(partialResults)
        if (words.isNotEmpty()) listener?.partial(words)
    }

    override fun onError(error: Int) {
        if (fileMode) {
            // End-of-stream with no recognisable speech lands here; if nothing
            // was heard at all say so, otherwise treat it as a normal finish.
            if (heardAnything) listener?.completed()
            else listener?.failed("No words were recognised in this audio.")
            return
        }
        when (error) {
            SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> again()
            // 12 and 13: the language isn't supported or not downloaded.
            12, 13 -> listener?.failed("Offline speech for this language isn't installed on this phone.")
            else -> listener?.failed("Speech recognition stopped (error $error).")
        }
    }

    override fun onRmsChanged(rmsdB: Float) {
        if (Build.VERSION.SDK_INT < 33) listener?.level(rmsdB / 10f)
    }

    override fun onReadyForSpeech(params: Bundle?) {}
    override fun onBeginningOfSpeech() {}
    override fun onBufferReceived(buffer: ByteArray?) {}
    override fun onEndOfSpeech() {}
    override fun onEvent(eventType: Int, params: Bundle?) {}

    private companion object {
        const val RATE = 16000
    }
}

@Composable
actual fun rememberCreateSongsPlatform(): Platform {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val main = remember { Handler(Looper.getMainLooper()) }
    val microphone = remember(context) { Microphone(context.applicationContext) }
    // v8: on-device speech recognition (Voice to Lyrics), same instance policy
    val dictation = remember(context) { Dictation(context.applicationContext) }
    val wordList = remember(context) {
        try {
            context.assets.open("words.txt").bufferedReader().use { it.readLines() }
        } catch (e: Exception) {
            emptyList()
        }
    }

    var fileCallback by remember { mutableStateOf<((String, ByteArray) -> Unit)?>(null) }
    var imagesCallback by remember { mutableStateOf<((List<ByteArray>) -> Unit)?>(null) }
    var audioFileCallback by remember { mutableStateOf<((String, ByteArray) -> Unit)?>(null) }
    var pendingSave by remember { mutableStateOf<ByteArray?>(null) }
    var onGranted by remember { mutableStateOf<(() -> Unit)?>(null) }
    var onRefused by remember { mutableStateOf<(() -> Unit)?>(null) }

    fun toast(text: String) = Toast.makeText(context, text, Toast.LENGTH_LONG).show()

    fun bytesOf(uri: Uri): ByteArray = context.contentResolver.openInputStream(uri)!!.use { input ->
        val limit = 25 * 1024 * 1024
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(64 * 1024)
        while (true) {
            val n = input.read(buffer)
            if (n < 0) break
            out.write(buffer, 0, n)
            require(out.size() <= limit) { "That file is too large" }
        }
        out.toByteArray()
    }

    fun read(uri: Uri) {
        try {
            val name = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
                if (it.moveToFirst()) it.getString(0) else null
            } ?: "Imported song"
            fileCallback?.invoke(name, bytesOf(uri))
        } catch (e: Exception) {
            toast("Couldn't import: ${e.message}")
        }
    }

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        try {
            imagesCallback?.invoke(uris.take(10).map(::bytesOf))
        } catch (e: Exception) {
            toast("Couldn't open the pictures: ${e.message}")
        }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) read(uri)
    }
    val audioPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            try {
                val name = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
                    if (it.moveToFirst()) it.getString(0) else null
                } ?: "Imported audio"
                audioFileCallback?.invoke(name, bytesOf(uri))
            } catch (e: Exception) {
                toast("Couldn't import: ${e.message}")
            }
        }
    }
    val saver = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val uri = result.data?.data
        val content = pendingSave
        pendingSave = null
        if (result.resultCode == Activity.RESULT_OK && uri != null && content != null) {
            try {
                context.contentResolver.openOutputStream(uri)!!.use { it.write(content) }
                toast("Saved")
            } catch (e: Exception) {
                toast("Couldn't save: ${e.message}")
            }
        }
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) onGranted?.invoke() else onRefused?.invoke()
        onGranted = null
        onRefused = null
    }

    fun withMicrophone(granted: () -> Unit, refused: () -> Unit) {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) granted()
        else {
            onGranted = granted
            onRefused = refused
            permission.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    return remember(context) {
        PDFBoxResourceLoader.init(context.applicationContext)
        object : Platform {
            override val files: FileStore = AndroidFiles(context.filesDir)
            override val audio: AudioOut = AndroidAudio()
            override val measure: Measure = androidMeasure

            override fun share(title: String, text: String) {
                val send = Intent(Intent.ACTION_SEND)
                    .setType("text/plain")
                    .putExtra(Intent.EXTRA_SUBJECT, title)
                    .putExtra(Intent.EXTRA_TEXT, text)
                activity?.startActivity(Intent.createChooser(send, title))
            }

            override fun readClipboard(onText: (String?) -> Unit) {
                val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
                // coerceToText also reads URI/intent clips, which is what web
                // copies often hold; the app is focused when this runs, so the
                // Android 10+ background-clip restriction does not apply.
                val text = manager?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()
                Handler(Looper.getMainLooper()).post { onText(text) }
            }

            override fun pickFile(onPicked: (name: String, content: ByteArray) -> Unit) {
                fileCallback = onPicked
                picker.launch(arrayOf("*/*"))
            }

            override fun saveFile(name: String, mime: String, content: ByteArray) {
                pendingSave = content
                saver.launch(
                    Intent(Intent.ACTION_CREATE_DOCUMENT)
                        .addCategory(Intent.CATEGORY_OPENABLE)
                        .setType(mime)
                        .putExtra(Intent.EXTRA_TITLE, name),
                )
            }

            override fun readPdf(content: ByteArray) = glyphsOf(content)
            override fun renderPdf(pages: List<Page>) = pdfOf(pages)

            override fun printPdf(name: String, content: ByteArray) {
                val manager = activity?.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return
                manager.print(name, PdfPrinter(name, content), null)
            }

            override fun keepScreenOn(on: Boolean) {
                val window = activity?.window ?: return
                if (on) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }

            override fun listen(onSamples: (FloatArray, sampleRate: Int) -> Unit, onDenied: () -> Unit) =
                withMicrophone({ microphone.listen(onSamples) }, onDenied)

            override fun stopListening() {
                onGranted = null
                microphone.stopListening()
            }

            override fun startRecording(file: String, onStarted: () -> Unit, onDenied: () -> Unit) =
                withMicrophone({ if (microphone.startRecording(file)) onStarted() else onDenied() }, onDenied)

            override fun stopRecording() = microphone.stopRecording()
            override fun playRecording(file: String) = microphone.play(file)
            override fun stopPlayback() = microphone.stopPlayback()
            override fun deleteRecording(file: String) = microphone.delete(file)

            override fun startDictation(language: String, listener: DictationListener) =
                withMicrophone(
                    { dictation.start(language, listener) },
                    { listener.failed("Microphone access is off. Allow it in Settings.") },
                )

            // v1.71.0: an imported file needs no microphone — decode and inject.
            override fun startFileDictation(name: String, audio: ByteArray, language: String, listener: DictationListener) =
                dictation.startFile(language, listener, audio)

            override fun finishPhrase() = dictation.finishPhrase()

            override fun stopDictation() {
                onGranted = null
                dictation.stop()
            }

            override fun pickImages(onPicked: (List<ByteArray>) -> Unit) {
                imagesCallback = onPicked
                imagePicker.launch(arrayOf("image/*"))
            }

            // v1.71.0 (user request): import recorded songs and music for
            // recording-to-lyrics — audio documents from Files / Drive.
            override fun pickAudioFile(onPicked: (name: String, bytes: ByteArray) -> Unit) {
                audioFileCallback = onPicked
                audioPicker.launch(arrayOf("audio/*"))
            }

            override fun recognize(files: List<ByteArray>, isPdf: Boolean, onResult: (List<OcrWord>?) -> Unit) {
                Thread {
                    val words = try {
                        if (isPdf) wordsInPdf(files.first(), context.cacheDir)
                        else files.flatMapIndexed { page, bytes ->
                            val bitmap = bitmapOf(bytes)
                            wordsIn(bitmap, page).also { bitmap.recycle() }
                        }
                    } catch (e: Exception) {
                        null
                    } catch (e: OutOfMemoryError) {
                        null
                    }
                    main.post { onResult(words) }
                }.start()
            }

            override fun words(): List<String> = wordList
        }
    }
}
