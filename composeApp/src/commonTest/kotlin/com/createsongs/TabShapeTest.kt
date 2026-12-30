package com.createsongs

import com.createsongs.data.Block
import com.createsongs.data.FileStore
import com.createsongs.data.Repository
import com.createsongs.data.Song
import com.createsongs.data.TabColumn
import com.createsongs.data.TabNote
import com.createsongs.data.exportChordPro
import com.createsongs.tab.Shape
import com.createsongs.tab.TabColors
import com.createsongs.tab.TabMetrics
import com.createsongs.tab.setNote
import com.createsongs.tab.tabShapes
import com.createsongs.tab.techniqueTag
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private val empty = Block.Tab(
    strings = listOf("E", "A", "D", "G", "B", "E"),
    midi = listOf(40, 45, 50, 55, 59, 64),
    columns = List(16) { TabColumn.empty(6) },
)

class TabShapeTest {
    @Test
    fun bendIsLabelledAndNamed() {
        val tab = setNote(empty, 1, 3, TabNote(9, bend = 1f))
        val shapes = tabShapes(tab, TabMetrics(0f, 20f, 40f, 30f), TabColors.Dark, 4)
        val labels = shapes.filterIsInstance<Shape.Label>().map { it.text }
        assertTrue("9" in labels && "full" in labels)
        assertEquals("BEND", techniqueTag(tab, 1))
    }

    @Test
    fun unreadableStorageIsNeverOverwritten() {
        var writes = 0
        val repo = Repository(object : FileStore {
            override fun read(name: String): String = error("disk error")
            override fun write(name: String, text: String) { writes++ }
        })
        repo.save(Song(title = "New"))
        assertEquals(0, writes)
        assertTrue(repo.error != null)
    }

    @Test
    fun chordOnlyLinesKeepOtherWordsOnExport() {
        val song = Song(title = "T", blocks = listOf(Block.Section(label = "Verse", text = "Am bm Gm")))
        assertTrue("[Am] bm [Gm]" in exportChordPro(song))
    }
}
