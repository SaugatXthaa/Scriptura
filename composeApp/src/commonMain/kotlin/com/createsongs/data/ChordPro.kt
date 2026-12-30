package com.createsongs.data

import com.createsongs.export.decodeSongs
import com.createsongs.export.encodeSongs
import com.createsongs.smart.Parsed
import com.createsongs.smart.parseSong
import com.createsongs.tab.tabAsText
import com.createsongs.theory.Chord
import com.createsongs.theory.isChordLine
import com.createsongs.theory.tokens
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

private const val DATA = "# createsongs-data "

/** A checksum that is the same on every platform. */
private fun checksum(text: String): Int = text.trim().fold(-2128831035) { h, c -> (h xor c.code) * 16777619 }

/** The exact song stored in our own export, unless the text was edited since. */
@OptIn(ExperimentalEncodingApi::class)
private fun embedded(content: String): Song? {
    val at = content.lastIndexOf("\n" + DATA)
    if (at < 0) return null
    val parts = content.substring(at + 1 + DATA.length).trim().split(' ')
    if (parts.size != 2 || parts[0].toIntOrNull() != checksum(content.substring(0, at))) return null
    return try {
        decodeSongs(Base64.decode(parts[1]).decodeToString()).firstOrNull()
    } catch (e: IllegalArgumentException) {
        null
    }
}

/** Builds a song from parsed text, using [fallback] when it names no title. */
fun songFrom(parsed: Parsed, fallback: String): Song = Song(
    title = parsed.title ?: fallback,
    artist = parsed.artist.orEmpty(),
    key = parsed.key,
    capo = parsed.capo,
    bpm = parsed.bpm ?: 100,
    signature = parsed.signature ?: "4/4",
    blocks = parsed.blocks,
    notes = parsed.notes,
)

/** Reads ChordPro, or any text with chords above the lyrics and tabs. */
fun importSong(fileName: String, content: String): Song {
    val source = content.removePrefix("\uFEFF").replace("\r\n", "\n").replace('\r', '\n')
    return embedded(source) ?: songFrom(parseSong(source), fileName.substringBeforeLast('.').ifBlank { "Imported song" })
}

@OptIn(ExperimentalEncodingApi::class)
fun exportChordPro(song: Song): String {
    val body = chordProBody(song)
    val data = Base64.encode(encodeSongs(listOf(song)).encodeToByteArray())
    return body + "\n" + DATA + checksum(body) + " " + data + "\n"
}

private fun chordProBody(song: Song): String = buildString {
    appendLine("{title: ${song.title}}")
    if (song.artist.isNotBlank()) appendLine("{artist: ${song.artist}}")
    song.effectiveKey()?.let { appendLine("{key: ${it.short}}") }
    appendLine("{tempo: ${song.bpm}}")
    appendLine("{time: ${song.signature}}")
    if (song.capo > 0) appendLine("{capo: ${song.capo}}")
    for (block in song.blocks) {
        appendLine()
        when (block) {
            is Block.Section -> {
                if (block.label.isNotEmpty()) appendLine("{comment: ${song.heading(block)}}")
                val lines = block.text.split('\n')
                var i = 0
                while (i < lines.size) {
                    val line = lines[i]
                    if (!isChordLine(line)) {
                        appendLine(line)
                        i++
                        continue
                    }
                    val next = lines.getOrNull(i + 1)
                    val paired = next != null && next.isNotBlank() && !isChordLine(next)
                    if (!paired) {
                        // Bracket the chords where they are and keep everything else.
                        var only = line
                        for (token in tokens(line).asReversed()) {
                            if (Chord.parse(token.text) == null) continue
                            only = only.substring(0, token.start) + "[${token.text}]" + only.substring(token.end)
                        }
                        appendLine(only)
                        i++
                        continue
                    }
                    var lyric = next!!
                    // Insert from the right so earlier columns stay valid.
                    for (token in tokens(line).asReversed()) {
                        if (Chord.parse(token.text) == null) continue
                        lyric = lyric.padEnd(token.start)
                        lyric = lyric.substring(0, token.start) + "[${token.text}]" + lyric.substring(token.start)
                    }
                    appendLine(lyric)
                    i += 2
                }
            }
            is Block.Tab -> {
                appendLine("{start_of_tab}")
                tabAsText(block).forEach { appendLine(it) }
                appendLine("{end_of_tab}")
            }
        }
    }
}
