package com.createsongs.smart

import com.createsongs.theory.Chord
import com.createsongs.theory.isChordLine

/** The song text found on a web page. */
data class WebSong(val title: String?, val text: String)

private fun tag(name: String) = Regex("<$name\\b[^>]*>[\\s\\S]*?</$name\\s*>", RegexOption.IGNORE_CASE)

private val REMOVE = listOf("script", "style", "noscript", "svg", "nav", "header", "footer", "aside", "form", "select", "button")
private val PRE = Regex("<pre\\b[^>]*>([\\s\\S]*?)</pre\\s*>", RegexOption.IGNORE_CASE)
private val BREAK = Regex("<br\\s*/?>", RegexOption.IGNORE_CASE)
private val BLOCK_END = Regex("</(p|div|li|tr|h[1-6]|section|article|ul|ol|table)\\s*>", RegexOption.IGNORE_CASE)
private val ANY_TAG = Regex("</?[A-Za-z][^>]*>|<![^>]*>")
private val CHORD_ELEMENT = Regex(
    "<(span|a|b|i|em|strong|sup|div)\\b[^>]*class\\s*=\\s*[\"'][^\"']*chord[^\"']*[\"'][^>]*>\\s*([^<\\s]{1,12})\\s*</\\1\\s*>",
    RegexOption.IGNORE_CASE,
)
private val ENTITY = Regex("&(#x[0-9A-Fa-f]+|#\\d+|[a-z]+);")
private val NAMES = mapOf(
    "amp" to "&", "lt" to "<", "gt" to ">", "quot" to "\"", "apos" to "'", "nbsp" to "\u00A0",
    "rsquo" to "’", "lsquo" to "‘", "rdquo" to "”", "ldquo" to "“", "ndash" to "–", "mdash" to "—", "hellip" to "…",
    "eacute" to "é", "egrave" to "è", "agrave" to "à", "ccedil" to "ç", "ntilde" to "ñ", "aacute" to "á",
    "iacute" to "í", "oacute" to "ó", "uacute" to "ú", "uuml" to "ü", "ouml" to "ö", "auml" to "ä",
)

private fun decode(text: String): String = ENTITY.replace(text) { m ->
    val name = m.groupValues[1]
    val code = when {
        name.startsWith("#x") -> name.drop(2).toIntOrNull(16)
        name.startsWith("#") -> name.drop(1).toIntOrNull()
        else -> null
    }
    if (code != null && code in 1..0xFFFF) code.toChar().toString() else NAMES[name] ?: m.value
}

private fun plain(html: String) = decode(html.replace(BREAK, "\n").replace(BLOCK_END, "\n").replace(ANY_TAG, ""))

private fun musical(line: String) =
    isChordLine(line.replace('\u00A0', ' ')) || isTabLine(line) ||
        Regex("\\[([^\\]]{1,10})\\]").findAll(line).any { Chord.parse(it.groupValues[1]) != null }

private fun pageTitle(html: String): String? {
    val meta = Regex("<meta[^>]+property=[\"']og:title[\"'][^>]+content=\"([^\"]*)\"", RegexOption.IGNORE_CASE).find(html)
    val title = meta?.groupValues?.get(1)
        ?: Regex("<title[^>]*>([\\s\\S]*?)</title>", RegexOption.IGNORE_CASE).find(html)?.groupValues?.get(1)
    return title?.let(::decode)?.substringBefore('|')
        ?.replace(Regex("(?i)\\b(guitar |ukulele |piano )?(chords?|tabs?|lyrics)\\b.*"), "")
        ?.trim(' ', '-', '–', '\n')?.takeIf { it.isNotBlank() }
}

/**
 * Finds chords and lyrics in a page. Pages that draw them with JavaScript after
 * loading have nothing to find here. Returns null in that case.
 */
fun readWebPage(html: String): WebSong? {
    val title = pageTitle(html)
    var page = html.replace(Regex("<!--[\\s\\S]*?-->"), "")
    REMOVE.forEach { page = page.replace(tag(it), "") }

    // Preformatted blocks keep the original spacing, so they are best.
    val blocks = PRE.findAll(page).map { plain(it.groupValues[1]) }
        .filter { block -> block.split('\n').any(::musical) }.toList()
    if (blocks.isNotEmpty()) return WebSong(title, blocks.joinToString("\n\n") { it.trim('\n') })

    // Otherwise lay the page out as a browser would.
    var body = page.replace(Regex("[ \\t\\r\\n]+"), " ")
    body = CHORD_ELEMENT.replace(body) { m ->
        val chord = decode(m.groupValues[2])
        if (Chord.parse(chord) != null) "[$chord]" else m.value
    }
    val lines = plain(body).split('\n').map { it.trim(' ') }
    val hits = lines.indices.filter { musical(lines[it]) }
    if (hits.isEmpty()) return null
    // The song is the densest run of chord lines.
    val runs = mutableListOf(mutableListOf(hits.first()))
    for (hit in hits.drop(1)) {
        if (hit - runs.last().last() <= 10) runs.last() += hit else runs += mutableListOf(hit)
    }
    val best = runs.maxBy { it.size }
    val from = maxOf(0, best.first() - 2)
    val to = minOf(lines.size, best.last() + 3)
    return WebSong(title, lines.subList(from, to).joinToString("\n"))
}
