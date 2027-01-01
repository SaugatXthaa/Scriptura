package com.createsongs.smart

private val POOLS = listOf(
    "C Dm Em F G Am", "G Am Bm C D Em", "D Em F#m G A Bm",
    "A Bm C#m D E F#m", "E F#m G#m A B C#m", "Em G Am Bm C D B7",
).map { it.split(" ") }

private val DIGITS = mapOf('6' to "G", '9' to "G", '(' to "C", '0' to "D", '8' to "B", '4' to "A")

/** A shape that handwriting recognition often mistakes for a chord letter or stroke. */
internal fun misread(token: String): String? {
    val first = token.firstOrNull() ?: return null
    val named = DIGITS[first]?.let { it + token.drop(1) } ?: token
    return named.trimEnd('1', '|').takeIf { it != token && it.isNotEmpty() }
}

private fun oneEdit(a: String, b: String): Boolean {
    if (a == b || kotlin.math.abs(a.length - b.length) > 1) return false
    var start = 0
    while (start < minOf(a.length, b.length) && a[start] == b[start]) start++
    var end = 0
    while (end < minOf(a.length, b.length) - start && a[a.lastIndex - end] == b[b.lastIndex - end]) end++
    return maxOf(a.length, b.length) - start - end <= 1
}

/** The one chord of the page's key that is a single edit from [token], if there is just one. */
internal fun snapToKey(token: String, seen: List<String>): String? {
    if (token.firstOrNull() !in 'A'..'G' || seen.size < 3) return null
    val pool = POOLS.maxByOrNull { p -> seen.count { it in p } } ?: return null
    return pool.filter { oneEdit(token, it) }.singleOrNull()
}
