package com.createsongs.ui

import com.createsongs.data.Song
import com.createsongs.data.exportChordPro
import com.createsongs.data.songFrom
import com.createsongs.export.ScannedPdf
import com.createsongs.export.importFile
import com.createsongs.export.isImage
import com.createsongs.smart.ocrText
import com.createsongs.smart.parseSong
import com.createsongs.export.embedInPdf
import com.createsongs.export.encodeSongs
import com.createsongs.export.layoutPdf

private fun fileName(title: String) = title.replace(Regex("[\\\\/:*?\"<>|]"), "_").trim().ifEmpty { "song" }

private fun AppState.pdf(song: Song): ByteArray =
    embedInPdf(platform.renderPdf(layoutPdf(song, platform.measure)), listOf(song))

fun AppState.downloadPdf(song: Song) =
    platform.saveFile("${fileName(song.title)}.pdf", "application/pdf", pdf(song))

fun AppState.printSong(song: Song) = platform.printPdf(fileName(song.title), pdf(song))

fun AppState.downloadChordPro(song: Song) =
    platform.saveFile("${fileName(song.title)}.cho", "application/octet-stream", exportChordPro(song).encodeToByteArray())

fun AppState.downloadSongs(songs: List<Song>) {
    val name = songs.singleOrNull()?.let { fileName(it.title) } ?: "all-songs"
    platform.saveFile("$name.csong", "application/octet-stream", encodeSongs(songs).encodeToByteArray())
}

/** Removes a song and the audio files recorded for it. */
fun AppState.deleteSong(id: String) {
    repo.extras(id).recordings.forEach { platform.deleteRecording(it.file) }
    repo.delete(id)
}

/**
 * Turns a picked file into songs, using text recognition for pictures and scanned
 * PDFs. [onDone] gets the songs, whether they were read from a picture, or an error.
 */
fun AppState.readFile(
    name: String,
    content: ByteArray,
    onDone: (songs: List<Song>, fromPicture: Boolean, error: String?) -> Unit,
    convert: (String) -> String = { it },
) {
    if (isImage(content)) return readPictures(listOf(content), isPdf = false, name, onDone)
    try {
        onDone(importFile(name, content, platform::readPdf, convert), false, null)
    } catch (e: ScannedPdf) {
        readPictures(listOf(content), isPdf = true, name, onDone)
    } catch (e: Exception) {
        onDone(emptyList(), false, e.message ?: "Couldn't read that file.")
    }
}

fun AppState.readPictures(
    files: List<ByteArray>,
    isPdf: Boolean,
    name: String,
    onDone: (songs: List<Song>, fromPicture: Boolean, error: String?) -> Unit,
) {
    platform.recognize(files, isPdf) { words ->
        val text = words?.let { ocrText(it, photo = !isPdf) }.orEmpty()
        if (text.isBlank()) {
            onDone(emptyList(), true, "Couldn't find any text. Use a sharp, straight, well-lit picture.")
        } else {
            val fallback = name.substringBeforeLast('.').ifBlank { "Imported song" }
            try {
                onDone(listOf(songFrom(parseSong(text), fallback)), true, null)
            } catch (e: Exception) {
                onDone(emptyList(), true, "That picture couldn't be read as a song. Try a sharper, straighter photo.")
            }
        }
    }
}
