package com.createsongs.smart

/** Standard spellings for Nepali words. [words] can be extended with a larger dictionary. */
class NepaliNormalizer(words: Collection<String> = SEED) {
    private val known = words.toHashSet()
    private val bySound = known.groupBy(::skeleton)

    fun word(text: String): String {
        if (text in known) return text
        for (suffix in listOf("") + SUFFIXES) {
            if (!text.endsWith(suffix) || text.length <= suffix.length) continue
            val root = text.dropLast(suffix.length)
            if (root in known) return text
            val fixed = FIXED[root] ?: bySound[skeleton(root)]?.singleOrNull()
            if (fixed != null) return fixed + suffix
        }
        return text
    }

    fun line(text: String): String = WORD.replace(text) { word(it.value) }

    private fun skeleton(word: String) = word.map { SAME[it] ?: it }.joinToString("")

    companion object {
        val SEED = listOf("जीवित", "नदी", "बायाँ", "तपाईं", "जागृति", "प्रशंसा", "पवित्र")
        private val FIXED = mapOf("वाँया" to "बायाँ", "तपाइ" to "तपाईं")
        private val SUFFIXES = listOf("लाई", "बाट", "सँग", "तिर", "हरू", "मा", "को", "का", "की", "ले")
        private val SAME = mapOf('ी' to 'ि', 'ू' to 'ु', 'श' to 'स', 'ष' to 'स', 'व' to 'ब', 'ण' to 'न')
        private val WORD = Regex("[\u0900-\u0963\u0971-\u097F\u200C\u200D]+")
    }
}
