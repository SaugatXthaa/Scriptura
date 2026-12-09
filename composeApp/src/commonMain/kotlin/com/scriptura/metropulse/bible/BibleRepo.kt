package com.scriptura.metropulse.bible

import com.scriptura.metropulse.core.BIBLE_API_BOOK_NAMES
import com.scriptura.metropulse.core.BIBLE_BOOK_ID_UPPER
import com.scriptura.metropulse.core.JsonNode
import com.scriptura.metropulse.core.bibleBook
import com.scriptura.metropulse.core.arr
import com.scriptura.metropulse.core.asArrItems
import com.scriptura.metropulse.core.asObjMap
import com.scriptura.metropulse.core.asStr
import com.scriptura.metropulse.core.cacheReadFile
import com.scriptura.metropulse.core.cacheWriteFile
import com.scriptura.metropulse.core.get
import com.scriptura.metropulse.core.int
import com.scriptura.metropulse.core.parseJson
import com.scriptura.metropulse.core.str
import com.scriptura.metropulse.update.httpGetString
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/* Chapter text provider for the Bible reader — same sources as the web app:
 *  1. bible-api.com  — KJV / ASV / DBY (free, no key)
 *  2. bible.helloao.org — BSB / WEB (+ free chapter content API)
 *  3. NNRV Nepali — per-book JSON files committed to this very repo
 *     (work/scriptura/public/nnrv/<book>.json), served via raw.githubusercontent.
 * Chapters are cached on disk + in memory so flipping back and forth is instant
 * and previously-read chapters stay available offline. */

data class BibleVerse(val verse: Int, val label: String, val text: String)

data class TranslationDef(
    val id: String,
    val name: String,
    val fullName: String,
    val nepali: Boolean,
    val source: String, // "bibleapi" | "helloao" | "nnrv"
)

val BIBLE_TRANSLATIONS = listOf(
    // ── English (sorted A→Z by id, same set + order as the web TRANSLATIONS) ──
    TranslationDef("ASV", "ASV", "American Standard Version (1901)", false, "bibleapi"),
    TranslationDef("BBE", "BBE", "Bible in Basic English", false, "helloao"),
    TranslationDef("BSB", "BSB", "Berean Standard Bible", false, "helloao"),
    TranslationDef("DBY", "DBY", "Darby Translation (1890)", false, "bibleapi"),
    TranslationDef("DRA", "DRA", "Douay-Rheims Bible (1899 American Ed.)", false, "helloao"),
    TranslationDef("GNV", "GNV", "Geneva Bible (1599)", false, "helloao"),
    TranslationDef("KJV", "KJV", "King James Version", false, "bibleapi"),
    TranslationDef("LEB", "LEB", "Lexham English Bible", false, "helloao"),
    TranslationDef("LSV", "LSV", "Literal Standard Version", false, "helloao"),
    TranslationDef("NET", "NET", "NET Bible", false, "helloao"),
    TranslationDef("RV", "RV", "Revised Version (1881–1885)", false, "helloao"),
    TranslationDef("WEB", "WEB", "World English Bible", false, "helloao"),
    TranslationDef("YLT", "YLT", "Young's Literal Translation (1898)", false, "helloao"),
    // ── Nepali ──
    TranslationDef("NNRV", "NNRV", "नेपाली नयाँ संशोधित संस्करण", true, "nnrv"),
    TranslationDef("NPNCB", "NCB", "Biblica® नेपाली समकालीन सर्वसुलभ संस्करण (Nepali Contemporary Bible)", true, "helloao"),
    TranslationDef("NPIULB", "NPB", "पवित्र बाइबल (Nepali Bible / ULB)", true, "helloao"),
)

fun translation(id: String): TranslationDef =
    BIBLE_TRANSLATIONS.firstOrNull { it.id == id } ?: BIBLE_TRANSLATIONS.first { it.id == "KJV" }

object BibleRepo {
    private const val HELLOAO_BASE = "https://bible.helloao.org/api"
    private const val BIBLE_API_BASE = "https://bible-api.com"
    private const val NNRV_BASE =
        "https://raw.githubusercontent.com/SaugatXthaa/Scriptura/main/work/scriptura/public/nnrv"

    private val HELLOAO_API_IDS = mapOf(
        "BSB" to "BSB",
        "WEB" to "ENGWEBP",
        "BBE" to "eng_bbe",
        "NET" to "eng_net",
        "DRA" to "eng_dra",
        "GNV" to "eng_gnv",
        "LEB" to "eng_leb",
        "LSV" to "eng_lsv",
        "RV" to "eng_rv5",
        "YLT" to "eng_ylt",
        "NPNCB" to "npi_ncb",
        "NPIULB" to "npi_ulb",
    )
    private val BIBLE_API_SLUGS = mapOf("KJV" to "kjv", "ASV" to "asv", "DBY" to "darby")

    private val memo = mutableMapOf<String, List<BibleVerse>>()
    private val mutex = Mutex()

    /** Chapter verses for a book/translation; empty list when unavailable. */
    suspend fun chapter(bookId: String, chapter: Int, transId: String): List<BibleVerse> {
        val key = "$transId/$bookId/$chapter"
        mutex.withLock { memo[key]?.let { return it } }
        val cached = cacheReadFile("bible_${transId}_${bookId}_$chapter.json")
        if (cached != null) {
            parseJson(cached)?.let { node ->
                val verses = versesFromCache(node)
                if (verses.isNotEmpty()) {
                    mutex.withLock { memo[key] = verses }
                    return verses
                }
            }
        }
        val verses = fetch(bookId, chapter, transId)
        if (verses.isNotEmpty()) {
            cacheWriteFile("bible_${transId}_${bookId}_$chapter.json", versesToJson(verses))
            mutex.withLock { memo[key] = verses }
        }
        return verses
    }

    private fun versesToJson(verses: List<BibleVerse>): String =
        verses.joinToString(",", "[", "]") { v ->
            """{"n":${v.verse},"l":${jsonStr(v.label)},"t":${jsonStr(v.text)}}"""
        }

    private fun jsonStr(s: String): String {
        val sb = StringBuilder("\"")
        for (c in s) when (c) {
            '"' -> sb.append("\\\"")
            '\\' -> sb.append("\\\\")
            '\n' -> sb.append("\\n")
            '\r' -> sb.append("\\r")
            '\t' -> sb.append("\\t")
            else -> if (c.code < 32) sb.append("\\u").append(c.code.toString(16).padStart(4, '0')) else sb.append(c)
        }
        return sb.append('"').toString()
    }

    private fun versesFromCache(node: JsonNode): List<BibleVerse> =
        node.asArrItems()?.mapNotNull { it ->
            val n = it.int("n") ?: return@mapNotNull null
            val t = it.str("t") ?: return@mapNotNull null
            BibleVerse(n, it.str("l") ?: n.toString(), t)
        } ?: emptyList()

    private suspend fun fetch(bookId: String, chapter: Int, transId: String): List<BibleVerse> {
        val t = translation(transId)
        return when (t.source) {
            "bibleapi" -> fetchBibleApi(bookId, chapter, transId)
            "helloao" -> fetchHelloao(bookId, chapter, transId)
            "nnrv" -> fetchNnrv(bookId, chapter)
            else -> emptyList()
        }
    }

    /* bible-api.com — {"verses":[{"book_name","chapter","verse","text"},...]} */
    private suspend fun fetchBibleApi(bookId: String, chapter: Int, transId: String): List<BibleVerse> {
        val slug = BIBLE_API_SLUGS[transId] ?: return emptyList()
        val bookName = BIBLE_API_BOOK_NAMES[bookId] ?: return emptyList()
        val json = httpGetString("$BIBLE_API_BASE/$bookName+$chapter?translation=$slug", 15_000) ?: return emptyList()
        val node = parseJson(json) ?: return emptyList()
        return (node.arr("verses") ?: emptyList())
            .mapNotNull { v ->
                val num = v.int("verse") ?: return@mapNotNull null
                val text = v.str("text")?.trim()?.replace(Regex("\\s+"), " ") ?: return@mapNotNull null
                if (text.isEmpty()) null else BibleVerse(num, num.toString(), text)
            }
            .sortedBy { it.verse }
    }

    /* helloao — {"chapter":{"content":[{"type":"verse","number":"1","content":["..."]},...]}} */
    private suspend fun fetchHelloao(bookId: String, chapter: Int, transId: String): List<BibleVerse> {
        val apiTrans = HELLOAO_API_IDS[transId] ?: return emptyList()
        val apiBook = BIBLE_BOOK_ID_UPPER[bookId] ?: return emptyList()
        val json = httpGetString("$HELLOAO_BASE/$apiTrans/$apiBook/$chapter.json", 15_000) ?: return emptyList()
        val node = parseJson(json) ?: return emptyList()
        val content = node["chapter"]?.arr("content") ?: return emptyList()
        val out = mutableListOf<BibleVerse>()
        var seq = 0
        content.forEach { item ->
            if (item.str("type") == "verse") {
                val text = (item.arr("content") ?: emptyList())
                    .mapNotNull { it.asStr() }
                    .joinToString(" ")
                    .replace(Regex("\\s+"), " ")
                    .trim()
                if (text.isNotEmpty()) {
                    seq++
                    val number = item.str("number")?.trim().takeUnless { it.isNullOrEmpty() } ?: seq.toString()
                    val num = number.toIntOrNull() ?: seq
                    out.add(BibleVerse(num, number, text))
                }
            }
        }
        return out
    }

    /* NNRV Nepali — {"id":"jhn","Chapter":[{"Verse":[{"Verseid":"…","Verse":"…"}]}]} */
    private suspend fun fetchNnrv(bookId: String, chapter: Int): List<BibleVerse> {
        if (bibleBook(bookId) == null) return emptyList()
        val name = "nnrv_$bookId.json"
        var json = cacheReadFile(name)
        if (json == null) {
            json = httpGetString("$NNRV_BASE/$bookId.json", 60_000)
            if (json != null) cacheWriteFile(name, json)
        }
        if (json == null) return emptyList()
        val node = parseJson(json) ?: return emptyList()
        val chapters = node.arr("Chapter") ?: return emptyList()
        val chapterData = chapters.getOrNull(chapter - 1) ?: return emptyList()
        val verseArr = chapterData.arr("Verse") ?: return emptyList()
        val out = mutableListOf<BibleVerse>()
        var seq = 0
        verseArr.forEach { v ->
            val text = v.str("Verse")?.trim() ?: ""
            if (text.isNotEmpty()) {
                seq++
                out.add(BibleVerse(seq, seq.toString(), text))
            }
        }
        return out
    }
}
