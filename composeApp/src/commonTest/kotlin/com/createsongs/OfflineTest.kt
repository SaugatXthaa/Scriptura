package com.createsongs

import com.createsongs.export.importFile
import com.createsongs.export.isImage
import com.createsongs.smart.OcrWord
import com.createsongs.smart.ocrText
import com.createsongs.smart.repairOcr
import com.createsongs.theory.WordLookup
import com.createsongs.theory.lookUp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** All lyrics here are made up for the tests. */
class OfflineTest {
    @Test
    fun photoWordsBecomeChordsOverLyrics() {
        // Ten pixels per character, photographed slightly tilted.
        fun word(column: Int, y: Float, text: String) =
            OcrWord(0, column * 10f, y + column * 10f * 0.05f, text.length * 10f, 20f, text, 0.05f)
        val words = listOf(
            word(0, 100f, "C"), word(11, 100f, "G"),
            word(0, 125f, "Morning"), word(8, 125f, "on"), word(11, 125f, "the"), word(15, 125f, "hill"),
        )
        assertEquals("C          G\nMorning on the hill", ocrText(words))
    }

    @Test
    fun recognitionMistakesInChordsAreFixed() {
        assertEquals("Am   F    C    G/B", repairOcr("Arn  F    c    GIB"))
        assertEquals("Darn the rain I said", repairOcr("Darn the rain l said"))
    }

    @Test
    fun offlineRhymes() {
        val words = listOf("bright", "kite", "train", "lane", "moon", "tune", "cat")
        assertEquals(listOf("kite", "bright"), lookUp("night", WordLookup.Rhymes, words))
        assertEquals(listOf("lane", "train"), lookUp("rain", WordLookup.Rhymes, words))
        assertTrue("glad" in lookUp("happy", WordLookup.Synonyms, words))
    }

    @Test
    fun picturesAreRecognisedByTheirContent() {
        assertTrue(isImage(byteArrayOf(-1, -40, -1, -32)))
        assertTrue(!isImage("C G\nwords".encodeToByteArray()))
    }

    @Test
    fun savedWebPageImportsWithoutInternet() {
        val html = "<!DOCTYPE html><html><body><pre>G      C\nWalking the quiet road</pre></body></html>"
        val song = importFile("page.html", html.encodeToByteArray()).single()
        assertEquals("G      C\nWalking the quiet road", song.sections[0].text)
    }
}
