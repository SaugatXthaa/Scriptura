@file:OptIn(ExperimentalEncodingApi::class)

package com.createsongs.export

import com.createsongs.data.Song
import com.createsongs.data.importSong
import com.createsongs.data.newId
import com.createsongs.data.now
import com.createsongs.data.songFrom
import com.createsongs.smart.parseSong
import com.createsongs.smart.readWebPage
import com.createsongs.smart.PdfGlyph
import com.createsongs.smart.pdfText
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

@Serializable
private data class SongFile(val format: String, val version: Int, val songs: List<Song>)

private const val FORMAT = "createsongs"
private const val START = "%CSONG1:"
private const val END = ":CSONG"
private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

/** The app's own lossless format (.csong): chords, lyrics, tabs and settings. */
fun encodeSongs(songs: List<Song>): String = json.encodeToString(SongFile.serializer(), SongFile(FORMAT, 1, songs))

fun decodeSongs(text: String): List<Song> {
    val file = json.decodeFromString(SongFile.serializer(), text)
    require(file.format == FORMAT) { "Not a Create Songs file" }
    return file.songs
}

private fun latin1(bytes: ByteArray): String = CharArray(bytes.size) { (bytes[it].toInt() and 0xFF).toChar() }.concatToString()

/**
 * Stores the songs inside a PDF as a standard incremental update, so importing
 * the PDF later restores them exactly.
 */
fun embedInPdf(pdf: ByteArray, songs: List<Song>): ByteArray {
    val payload = START + Base64.encode(encodeSongs(songs).encodeToByteArray()) + END
    val text = latin1(pdf)
    val previous = text.substringAfterLast("startxref", "").trim().takeWhile { it.isDigit() }.toIntOrNull()
    val trailer = if (previous != null && text.startsWith("xref", previous)) text.substring(previous).substringAfter("trailer", "") else ""
    val size = Regex("/Size\\s+(\\d+)").find(trailer)?.groupValues?.get(1)?.toInt()
    val root = Regex("/Root\\s+(\\d+\\s+\\d+\\s+R)").find(trailer)?.groupValues?.get(1)
    if (size == null || root == null) return pdf + "\n$payload\n%%EOF\n".encodeToByteArray()

    val obj = "$size 0 obj\n<< /Length ${payload.length} >>\nstream\n$payload\nendstream\nendobj\n"
    val objectAt = pdf.size + 1
    val xrefAt = objectAt + obj.length
    val xref = "xref\n0 1\n0000000000 65535 f \n$size 1\n${objectAt.toString().padStart(10, '0')} 00000 n \n" +
        "trailer\n<< /Size ${size + 1} /Root $root /Prev $previous >>\nstartxref\n$xrefAt\n%%EOF\n"
    return pdf + "\n$obj$xref".encodeToByteArray()
}

fun songsInPdf(pdf: ByteArray): List<Song>? {
    val text = latin1(pdf)
    val start = text.lastIndexOf(START)
    if (start < 0) return null
    val end = text.indexOf(END, start)
    if (end < 0) return null
    return decodeSongs(Base64.decode(text.substring(start + START.length, end)).decodeToString())
}

/** Text saved as UTF-16 with a byte order mark; null for anything else. */
private fun utf16(bytes: ByteArray): String? {
    if (bytes.size < 2) return null
    val first = bytes[0].toInt() and 0xFF
    val second = bytes[1].toInt() and 0xFF
    val little = first == 0xFF && second == 0xFE
    if (!little && !(first == 0xFE && second == 0xFF)) return null
    return CharArray((bytes.size - 2) / 2) { i ->
        val a = bytes[2 + i * 2].toInt() and 0xFF
        val b = bytes[3 + i * 2].toInt() and 0xFF
        (if (little) a or (b shl 8) else (a shl 8) or b).toChar()
    }.concatToString()
}

/** A PDF holding only pictures of pages; it needs text recognition. */
class ScannedPdf : Exception("This PDF is scanned")

/** JPEG, PNG, GIF, WebP and HEIC. */
fun isImage(bytes: ByteArray): Boolean {
    val head = latin1(bytes.copyOf(minOf(12, bytes.size)))
    return head.startsWith("\u00FF\u00D8") || head.startsWith("\u0089PNG") || head.startsWith("GIF8") ||
        (head.startsWith("RIFF") && head.endsWith("WEBP")) ||
        (head.drop(4).startsWith("ftyp") && head.drop(8) in listOf("heic", "heix", "mif1", "heif", "msf1"))
}

/**
 * Reads any supported file: a PDF made by this app, a .csong file, ChordPro or
 * chords-over-lyrics text. Imported songs never replace existing ones.
 */
fun importFile(
    name: String,
    bytes: ByteArray,
    readPdf: (ByteArray) -> List<PdfGlyph> = { emptyList() },
    /** Applied to text taken from a PDF or text file, e.g. the Preeti font conversion. */
    convert: (String) -> String = { it },
): List<Song> {
    val songs = if (latin1(bytes.copyOf(minOf(5, bytes.size))).startsWith("%PDF")) {
        songsInPdf(bytes) ?: run {
            val text = pdfText(readPdf(bytes))
            if (text.isBlank()) throw ScannedPdf()
            listOf(importSong(name, convert(text)))
        }
    } else {
        val text = utf16(bytes) ?: run {
            require(bytes.none { it == 0.toByte() }) { "That isn't a text file." }
            bytes.decodeToString().removePrefix("\uFEFF")
        }
        val start = text.trimStart().take(20).lowercase()
        when {
            start.startsWith("{") && "\"$FORMAT\"" in text -> decodeSongs(text)
            start.startsWith("<!doctype") || start.startsWith("<html") -> {
                val page = requireNotNull(readWebPage(text)) { "No chords found in that saved page." }
                listOf(songFrom(parseSong(page.text), page.title ?: name.substringBeforeLast('.')))
            }
            else -> listOf(importSong(name, convert(text)))
        }
    }
    return songs.map { it.copy(id = newId(), updatedAt = now()) }
}
