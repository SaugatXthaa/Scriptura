package com.createsongs

import com.createsongs.data.Block
import com.createsongs.data.FileStore
import com.createsongs.data.Repository
import com.createsongs.data.Song
import com.createsongs.data.exportChordPro
import com.createsongs.data.importSong
import com.createsongs.theory.isChordLine
import com.createsongs.theory.transposeText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

private class MemoryFiles : FileStore {
    val data = mutableMapOf<String, String>()
    override fun read(name: String) = data[name]
    override fun write(name: String, text: String) { data[name] = text }
}

private fun song(text: String) = Song(title = "Test", blocks = listOf(Block.Section(label = "Verse", text = text)))

class SongTest {
    @Test
    fun chordLines() {
        assertTrue(isChordLine("Am bm Gm"))
        assertTrue(isChordLine("  D     A/C#"))
        assertFalse(isChordLine("A man walks home"))
        assertFalse(isChordLine("hello"))
    }

    @Test
    fun transposeKeepsColumnsAndLyrics() {
        assertEquals("Dm      Cm\nhello there", transposeText("Am      Gm\nhello there", 5))
    }

    @Test
    fun draftDoesNotOverrideUntilSaved() {
        val files = MemoryFiles()
        val repo = Repository(files)
        val original = song("Am")
        repo.save(original)
        val edited = original.copy(blocks = listOf(Block.Section(label = "Verse", text = "Am G")))
        repo.saveDraft(edited)

        val reopened = Repository(files)
        assertEquals("Am", reopened.song(original.id)!!.sections[0].text)
        assertEquals("Am G", reopened.draft(original.id)!!.sections[0].text)

        reopened.save(edited)
        assertEquals("Am G", reopened.song(original.id)!!.sections[0].text)
        assertNull(reopened.draft(original.id))
        assertEquals(1, reopened.songs.size)
    }

    @Test
    fun unreadableLibraryIsKept() {
        val files = MemoryFiles()
        files.data["library.json"] = "not json"
        assertTrue(Repository(files).songs.isEmpty())
        assertTrue(files.data.any { it.key.startsWith("library-unreadable") && it.value == "not json" })
    }

    @Test
    fun chordProRoundTrip() {
        val imported = importSong("x.cho", "{title: Morning}\n{soc}\n[C]Light on the [G]window\n{eoc}")
        assertEquals("Morning", imported.title)
        assertEquals("Chorus", imported.sections[0].label)
        assertEquals("C            G\nLight on the window", imported.sections[0].text)
        assertTrue("[C]Light on the [G]window" in exportChordPro(imported))
    }
}
