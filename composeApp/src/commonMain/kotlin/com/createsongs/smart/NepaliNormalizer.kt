package com.createsongs.smart

/*
 * Spelling repair for Nepali words read from a photo. Recognition confuses
 * letters that look alike (श/ष/स, व/ब, ण/न, ी/ि, ू/ु, ं/ँ), so a word is changed
 * only when exactly one known word has the same skeleton — never to the
 * nearest word, and never when the reading is itself a known word.
 */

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
        /*
         * Words of Nepali hymns and everyday speech. Only spellings that are
         * certainly right belong here: a wrong entry would be offered as the
         * "correction" of a word that was read correctly.
         */
        val SEED = listOf(
            // Praise and worship
            "प्रभु", "परमेश्वर", "येशू", "ख्रीष्ट", "प्रेम", "आत्मा", "स्वर्ग", "जीवन", "मृत्यु",
            "उद्धार", "कृपा", "विश्वास", "आशा", "शान्ति", "आनन्द", "हल्लेलुयाह", "प्रशंसा", "स्तुति",
            "भजन", "गीत", "संगीत", "माया", "सेवा", "अर्चना", "उपासना", "याचना", "बिन्ती", "पवित्र",
            "राजा", "राज्य", "दया", "करुणा", "सत्य", "पाप", "उज्यालो", "अन्धकार", "ज्योति",
            // Singing
            "गाउँछु", "गाउँछौं", "गाउँछन्", "गाउँथ्यौं", "गाएको", "बोल्छु", "भन्छु", "आउँछु",
            "जान्छु", "हेर्छु", "सुन्छु", "देख्छु", "पाउँछु",
            // People and places
            "मान्छे", "संसार", "जगत", "देश", "नेपाल", "नेपाली", "घर", "आकाश", "बादल", "चन्द्रमा",
            "सूर्य", "तारा", "बिहान", "दिउँसो", "साँझ", "रात", "बाटो", "मार्ग",
            // The body and the heart
            "मन", "हृदय", "आँखा", "हात", "खुट्टा", "शब्द", "सामुने", "अगाडि", "पछाडि", "माथि", "तल",
            // Nature
            "पानी", "आगो", "हावा", "माटो", "रूख", "फूल", "चरा", "बत्ती", "डाली", "पात",
            // Everyday words
            "हामी", "तिमी", "उहाँ", "हाम्रो", "तिम्रो", "मेरो", "आफ्नो", "सबै", "केही", "ठूलो",
            "सानो", "नयाँ", "पुरानो", "राम्रो", "मीठो", "सधैं", "फेरि", "आज", "भोलि", "हिजो",
            "तर", "अनि", "पनि", "यहाँ", "त्यहाँ", "कहाँ", "किन", "कहिले", "जहाँ", "जब", "तब",
            // The first words of the list, kept so earlier repairs still work
            "जीवित", "नदी", "बायाँ", "तपाईं", "जागृति",
        )
        private val FIXED = mapOf("वाँया" to "बायाँ", "तपाइ" to "तपाईं")
        private val SUFFIXES = listOf("लाई", "बाट", "सँग", "तिर", "हरू", "मा", "को", "का", "की", "ले")
        private val SAME = mapOf(
            'ी' to 'ि', 'ू' to 'ु', 'श' to 'स', 'ष' to 'स', 'व' to 'ब', 'ण' to 'न', 'ं' to 'ँ',
        )
        private val WORD = Regex("[\u0900-\u0963\u0971-\u097F\u200C\u200D]+")
    }
}
