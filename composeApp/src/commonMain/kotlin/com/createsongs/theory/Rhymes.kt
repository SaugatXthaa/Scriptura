package com.createsongs.theory

/*
 * Offline rhymes. English spelling is mapped to an approximate sound of the last
 * syllable, so results are good suggestions but not a pronouncing dictionary.
 */

/** The vowel sound and what follows it. */
data class Rime(val vowel: String, val tail: String)

private val IRREGULAR: Map<String, Rime> = buildMap {
    fun add(words: String, vowel: String, tail: String) = words.split(' ').forEach { put(it, Rime(vowel, tail)) }
    add("love dove above glove of", "uh", "v")
    add("move prove groove", "oo", "v")
    add("one done none son sun fun won ton", "uh", "n")
    add("come some drum from", "uh", "m")
    add("heart start apart part art chart", "ar", "t")
    add("said bed head dead bread red spread instead", "e", "d")
    add("eyes lies skies ties dies cries tries flies", "eye", "z")
    add("you through true blue new knew do to two who too few", "oo", "")
    add("your more door floor for or four pour shore before", "or", "")
    add("there air care bear wear where their chair hair stare", "air", "")
    add("here fear clear near dear year tear appear", "ear", "")
    add("my by why sky fly cry die lie tie high sigh buy eye try shy", "eye", "")
    add("go so no though know show slow grow glow snow flow low toe", "oh", "")
    add("me we he she be see sea tree free key three knee", "ee", "")
    add("now how cow allow vow", "ow", "")
    add("day way say stay play may they grey weigh away today", "ay", "")
    add("were her sir fur blur stir", "er", "")
}

private val ENDINGS = listOf(
    "ight" to Rime("eye", "t"), "ite" to Rime("eye", "t"), "ought" to Rime("aw", "t"), "aught" to Rime("aw", "t"),
    "ound" to Rime("ow", "nd"), "own" to Rime("ow", "n"), "ould" to Rime("uu", "d"), "ood" to Rime("uu", "d"),
    "eight" to Rime("ay", "t"), "igh" to Rime("eye", ""), "ong" to Rime("aw", "ng"), "all" to Rime("aw", "l"),
    "alk" to Rime("aw", "k"), "old" to Rime("oh", "ld"), "ind" to Rime("eye", "nd"), "ild" to Rime("eye", "ld"),
)

private const val VOWELS = "aeiouy"

private fun sound(consonants: String): String = consonants.replace("tch", "ch").replace("dge", "j")
    .replace("ck", "k").replace("ph", "f").replace("gh", "").replace("c", "k")
    .fold("") { out, c -> if (out.lastOrNull() == c) out else out + c }

private fun vowelSound(spelling: String, magicE: Boolean): String = when (spelling) {
    "a" -> if (magicE) "ay" else "a"
    "e" -> if (magicE) "ee" else "e"
    "i", "y" -> if (magicE) "eye" else "i"
    "o" -> if (magicE) "oh" else "o"
    "u" -> if (magicE) "oo" else "uh"
    "ai", "ay", "ei", "ey" -> "ay"
    "ee", "ea", "ie" -> "ee"
    "oa", "oe" -> "oh"
    "oo", "ue", "ui", "ew" -> "oo"
    "ou", "ow" -> "ow"
    "oi", "oy" -> "oy"
    "au", "aw" -> "aw"
    else -> spelling
}

fun rime(word: String): Rime? {
    val w = word.lowercase().filter { it.isLetter() }
    if (w.isEmpty()) return null
    IRREGULAR[w]?.let { return it }
    ENDINGS.firstOrNull { w.endsWith(it.first) }?.let { return it.second }
    // Common unstressed endings keep the whole suffix.
    if (w.length > 4 && w.endsWith("ing")) return Rime(rime(w.dropLast(3))?.vowel ?: "i", "ing")
    if (w.length > 4 && (w.endsWith("tion") || w.endsWith("sion"))) return Rime("uh", "shn")
    if (w.length > 3 && w.endsWith("y") && w.count { it in VOWELS } > 1 && w[w.length - 2] !in VOWELS) return Rime("ee", "")

    val magicE = w.length > 2 && w.endsWith("e") && w[w.length - 2] !in VOWELS && w.dropLast(2).any { it in VOWELS }
    val stem = if (magicE) w.dropLast(1) else w
    val end = stem.indexOfLast { it in VOWELS }
    if (end < 0) return null
    var start = end
    while (start > 0 && stem[start - 1] in VOWELS && !(stem[start - 1] == 'u' && start > 1 && stem[start - 2] == 'q')) start--
    var vowels = stem.substring(start, end + 1)
    var tail = stem.substring(end + 1)
    if (tail.startsWith("w")) {
        vowels += "w"
        tail = tail.drop(1)
    }
    return Rime(vowelSound(vowels, magicE && tail.length <= 1), sound(tail))
}

private val SYNONYM_GROUPS = listOf(
    "love adore cherish treasure affection devotion", "heart soul core spirit", "sad blue lonely down sorrow grief",
    "happy glad joyful bright cheerful", "night dark evening midnight dusk", "day morning dawn daylight sunrise",
    "road street path way highway trail", "home house shelter place nest", "leave go depart part vanish",
    "stay remain linger wait", "cry weep sob tear", "smile grin laugh beam", "dream wish hope vision",
    "fire flame blaze burn spark", "rain storm shower downpour", "sky heaven blue above", "sea ocean tide wave water",
    "time hour moment season", "forever always eternal endless", "never nevermore not", "fall drop tumble sink",
    "rise climb soar lift", "run race chase flee", "hold keep embrace cling", "break shatter crack tear",
    "heal mend repair restore", "lost gone missing adrift", "found saved discovered", "alone lonely solo apart",
    "friend mate companion ally", "fear dread worry doubt", "brave bold fearless strong", "cold chill frozen ice",
    "warm heat glow tender", "light shine glow gleam", "shadow shade dark ghost", "song tune melody music",
    "voice call whisper shout", "remember recall keep", "forget lose erase", "free loose open wild",
    "young new fresh", "old worn faded ancient", "beautiful lovely pretty radiant", "quiet silent still calm",
).map { it.split(' ') }

enum class WordLookup { Rhymes, NearRhymes, Synonyms, StartsWith }

/** [words] is the bundled word list. */
fun lookUp(word: String, kind: WordLookup, words: List<String>, limit: Int = 45): List<String> {
    val query = word.trim().lowercase()
    if (query.isEmpty()) return emptyList()
    if (kind == WordLookup.Synonyms) {
        return SYNONYM_GROUPS.filter { query in it }.flatten().distinct().filter { it != query }.take(limit)
    }
    if (kind == WordLookup.StartsWith) return words.filter { it != query && it.startsWith(query) }.take(limit)
    val target = rime(query) ?: return emptyList()
    return words.filter { other ->
        if (other == query) return@filter false
        val found = rime(other) ?: return@filter false
        if (kind == WordLookup.Rhymes) found == target else found.vowel == target.vowel && found.tail != target.tail
    }.sortedWith(compareBy({ it.length }, { it })).take(limit)
}
