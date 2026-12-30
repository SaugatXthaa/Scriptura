package com.createsongs

import com.createsongs.audio.SAMPLE_RATE
import com.createsongs.audio.detectPitch
import com.createsongs.audio.tabSound
import com.createsongs.data.Block
import com.createsongs.data.FileStore
import com.createsongs.data.Link
import com.createsongs.data.Repository
import com.createsongs.data.Song
import com.createsongs.data.TabColumn
import com.createsongs.data.TabNote
import com.createsongs.data.exportChordPro
import com.createsongs.data.importSong
import com.createsongs.export.embedInPdf
import com.createsongs.export.importFile
import com.createsongs.export.layoutPdf
import com.createsongs.tab.Measure
import com.createsongs.tab.Shape
import com.createsongs.tab.Technique
import com.createsongs.tab.apply
import com.createsongs.tab.caption
import com.createsongs.tab.setNote
import com.createsongs.tab.typeFret
import com.createsongs.theory.sheetLines
import com.createsongs.theory.wrap
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

private val tab = Block.Tab(
    strings = listOf("E", "A", "D", "G", "B", "E"),
    midi = listOf(40, 45, 50, 55, 59, 64),
    columns = List(16) { TabColumn.empty(6) },
)

private val song = Song(
    title = "Everything",
    artist = "Me",
    blocks = listOf(
        Block.Section(label = "Verse", text = "C            G\nLight on the window"),
        setNote(tab, 2, 3, TabNote(7, bend = 1f, release = true)),
    ),
)

/** Every character is six points wide. */
private val measure = Measure { text, _, _, _ -> text.length * 6f }

class FeatureTest {
    @Test
    fun typingFretsAndTechniques() {
        assertEquals(12, typeFret(typeFret(null, 1), 2).fret)
        assertEquals(9, typeFret(TabNote(9), 9).fret)
        assertEquals(Link.Pull, apply(Technique.HammerPull, TabNote(5), TabNote(7)).link)
        assertEquals(Link.Hammer, apply(Technique.HammerPull, TabNote(7), TabNote(5)).link)
        assertEquals("Full bend, then let it down", caption(setNote(tab, 0, 3, TabNote(7, bend = 1f, release = true)), 0))
    }

    @Test
    fun chordsStayOverTheirWordsWhenWrapped() {
        val line = sheetLines("C            G\nLight on the window").single()
        val parts = wrap(line, 10)
        parts.flatMap { part -> part.chords.map { part to it } }.forEach { (part, placed) ->
            val word = part.lyric.padEnd(placed.column).substring(placed.column).trim().substringBefore(' ')
            assertEquals(if (placed.chord.symbol == "C") "Light" else "window", word)
        }
    }

    @Test
    fun pdfPutsTheChordAboveItsSyllable() {
        val shapes = layoutPdf(song, measure).flatMap { it.shapes }.filterIsInstance<Shape.Label>()
        val lyric = shapes.first { it.text == "Light on the window" }
        val g = shapes.last { it.text == "G" && it.y < lyric.y && lyric.y - it.y < 20f }
        assertEquals(lyric.x + 13 * 6f, g.x)
    }

    @Test
    fun everyDownloadImportsLosslessly() {
        val pdf = "%PDF-1.4\nxref\n0 1\n0000000000 65535 f \ntrailer\n<< /Size 1 /Root 1 0 R >>\nstartxref\n9\n%%EOF\n".encodeToByteArray()
        val fromPdf = importFile("a.pdf", embedInPdf(pdf, listOf(song))).single()
        assertEquals(song.blocks, fromPdf.blocks)
        assertNotEquals(song.id, fromPdf.id)
        val cho = exportChordPro(song)
        assertEquals(song.blocks, importSong("a.cho", cho).blocks)
        // Editing the text by hand must win over the stored copy.
        assertTrue("Dark" in importSong("a.cho", cho.replace("Light", "Dark")).sections[0].text)
    }

    @Test
    fun savingKeepsTheOldVersion() {
        val data = mutableMapOf<String, String>()
        val repo = Repository(object : FileStore {
            override fun read(name: String) = data[name]
            override fun write(name: String, text: String) { data[name] = text }
        })
        repo.save(song)
        repo.save(song.copy(title = "New name"), keepVersion = true)
        assertEquals("Everything", repo.extras(song.id).versions.single().song.title)
    }

    @Test
    fun tunerHearsConcertA() {
        val samples = FloatArray(4096) { (0.5 * sin(2 * PI * 440 * it / SAMPLE_RATE)).toFloat() }
        assertTrue(abs(detectPitch(samples, SAMPLE_RATE)!! - 440f) < 2f)
    }

    @Test
    fun tabsMakeSound() {
        assertTrue(tabSound(song.blocks[1] as Block.Tab, 100).any { it.toInt() != 0 })
    }
}
