package com.createsongs.theory

private const val SUPERSCRIPT_DIGITS = "⁰¹²³⁴⁵⁶⁷⁸⁹"
private const val SUBSCRIPT_DIGITS = "₀₁₂₃₄₅₆₇₈₉"

/** "Cₘ⁶/E♭" -> "Cm6/Eb". One character in, one out, so columns do not move. */
fun plainChord(text: String): String = buildString {
    for (c in text) {
        val digit = maxOf(SUPERSCRIPT_DIGITS.indexOf(c), SUBSCRIPT_DIGITS.indexOf(c))
        append(
            when {
                digit >= 0 -> '0' + digit
                c == 'ₘ' || c == 'ᵐ' -> 'm'
                c == '♭' -> 'b'
                c == '♯' -> '#'
                else -> c
            },
        )
    }
}
