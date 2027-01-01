package com.createsongs.ui

import com.createsongs.audio.AudioOut
import com.createsongs.data.FileStore
import com.createsongs.smart.OcrWord
import com.createsongs.smart.PdfGlyph
import com.createsongs.tab.Measure
import com.createsongs.tab.Page

/** Everything the shared UI needs from Android or iOS. Callbacks may arrive on any thread. */
interface Platform {
    val files: FileStore
    val audio: AudioOut
    val measure: Measure

    fun share(title: String, text: String)

    /**
     * Reads the current clipboard text, for one-tap pasting into the tab
     * editor. Calls back on the main thread with null when the clipboard
     * holds no readable text (iOS may first show its "Allow Paste" prompt —
     * implementations retry briefly before giving up).
     */
    fun readClipboard(onText: (String?) -> Unit)

    /** Lets the user pick a file; calls back with its name and contents. */
    fun pickFile(onPicked: (name: String, content: ByteArray) -> Unit)

    /** "Download": the user chooses where the file goes. */
    fun saveFile(name: String, mime: String, content: ByteArray)

    /** The characters of a PDF and their positions; empty if it has no text. */
    fun readPdf(content: ByteArray): List<PdfGlyph>
    fun renderPdf(pages: List<Page>): ByteArray
    fun printPdf(name: String, content: ByteArray)

    fun keepScreenOn(on: Boolean)

    /** Streams microphone samples for the tuner until [stopListening]. */
    fun listen(onSamples: (FloatArray, sampleRate: Int) -> Unit, onDenied: () -> Unit)
    fun stopListening()

    fun startRecording(file: String, onStarted: () -> Unit, onDenied: () -> Unit)
    fun stopRecording()
    fun playRecording(file: String)
    fun stopPlayback()
    fun deleteRecording(file: String)

    /** Lets the user choose photos or screenshots of a song, in page order. */
    fun pickImages(onPicked: (List<ByteArray>) -> Unit)

    /**
     * On-device text recognition of pictures, or of the pages of a PDF. Runs in the
     * background and calls back on the main thread; null if it failed.
     */
    fun recognize(files: List<ByteArray>, isPdf: Boolean, onResult: (List<OcrWord>?) -> Unit)

    /** On-device speech recognition; stops with [stopDictation]. */
    fun startDictation(language: String, listener: DictationListener)

    /**
     * Transcribes an imported audio file — a recorded take or a music track —
     * into the same [DictationListener] flow as live dictation, entirely on
     * device. Stops with [stopDictation].
     */
    fun startFileDictation(name: String, audio: ByteArray, language: String, listener: DictationListener)

    /**
     * Lets the user import a recorded song or a music file (m4a/mp3/wav) —
     * app takes live in the app's Documents folder, music anywhere in Files.
     */
    fun pickAudioFile(onPicked: (name: String, bytes: ByteArray) -> Unit)

    /** Asks the recogniser to finish the current phrase now. */
    fun finishPhrase()
    fun stopDictation()

    /** The bundled English word list. */
    fun words(): List<String>
}
