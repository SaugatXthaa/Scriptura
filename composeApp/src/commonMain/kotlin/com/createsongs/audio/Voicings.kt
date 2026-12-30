package com.createsongs.audio

import com.createsongs.data.Instrument
import com.createsongs.theory.Chord
import com.createsongs.theory.Note

/** Frets per string, lowest string first: -1 muted, 0 open. Fingers 0 = none. */
data class Voicing(val frets: List<Int>, val fingers: List<Int>)

fun tuningsFor(instrument: Instrument): Map<String, List<Int>> = when (instrument) {
    Instrument.Guitar -> mapOf(
        "Standard" to listOf(40, 45, 50, 55, 59, 64),
        "Drop D" to listOf(38, 45, 50, 55, 59, 64),
        "Half step down" to listOf(39, 44, 49, 54, 58, 63),
        "DADGAD" to listOf(38, 45, 50, 55, 57, 62),
    )
    Instrument.Ukulele -> mapOf("Standard" to listOf(67, 60, 64, 69), "Low G" to listOf(55, 60, 64, 69))
    Instrument.Mandolin -> mapOf("Standard" to listOf(55, 62, 69, 76))
    Instrument.Piano -> emptyMap()
}

/** String pitches for a named tuning, or custom note letters such as "D A D G A D". */
fun stringPitches(instrument: Instrument, tuning: String): List<Int> {
    val tunings = tuningsFor(instrument).ifEmpty { tuningsFor(Instrument.Guitar) }
    val standard = tunings.getValue("Standard")
    tunings[tuning]?.let { return it }
    val notes = tuning.trim().split(Regex("\\s+")).mapNotNull { Note.parse(it.replaceFirstChar(Char::uppercaseChar)) }
    if (notes.size != standard.size) return standard
    // Put each letter in the octave closest to that string's usual pitch.
    return notes.mapIndexed { i, note -> standard[i] + (note.chroma - standard[i] % 12 + 18) % 12 - 6 }
}

private fun shapes(data: String): Map<String, Voicing> = data.trim().split(';').associate { entry ->
    val (name, frets, fingers) = entry.trim().split(' ')
    name to Voicing(frets.map { if (it == 'x') -1 else it.digitToInt() }, fingers.map { it.digitToInt() })
}

private val GUITAR = shapes(
    "C x32010 032010; D xx0232 000132; E 022100 023100; F 133211 134211; G 320003 210003; A x02220 002340;" +
        "B x24442 012341; Am x02210 002310; Bm x24432 013421; Cm x35543 013421; Dm xx0231 000231;" +
        "Em 022000 023000; Fm 133111 134111; Gm 355333 134111; A7 x02020 002030; B7 x21202 021304;" +
        "C7 x32310 032410; D7 xx0212 000213; E7 020100 020100; G7 320001 320001; Am7 x02010 002010;" +
        "Em7 022030 023040; Dm7 xx0211 000211; Cmaj7 x32000 032000; Fmaj7 xx3210 003210;" +
        "Gmaj7 320002 310002; Dmaj7 xx0222 000111; Amaj7 x02120 002130; Dsus4 xx0233 000134;" +
        "Asus4 x02230 002340; Esus4 022200 023400; Dsus2 xx0230 000130; Asus2 x02200 002300",
)
private val UKULELE = shapes(
    "C 0003 0003; D 2220 1230; E 4442 2341; F 2010 2010; G 0232 0132; A 2100 2100; Am 2000 2000;" +
        "Bm 4222 3111; Dm 2210 2310; Em 0432 0321; A7 0100 0100; C7 0001 0001; D7 2223 1112;" +
        "E7 1202 1203; G7 0212 0213; Em7 0202 0102",
)
private val MANDOLIN = shapes(
    "D 2002 1002; Bm 4022 4012; Em7 0020 0010; A 2200 1200; G 0023 0013; C 0230 0230; Em 0220 0120",
)

private val cache = mutableMapOf<String, List<Voicing>>()

fun voicings(chord: Chord, instrument: Instrument, tuning: String): List<Voicing> {
    if (instrument == Instrument.Piano) return emptyList()
    val strings = stringPitches(instrument, tuning)
    return cache.getOrPut("$instrument/$tuning/${chord.symbol}") {
        val table = when (instrument) {
            Instrument.Guitar -> GUITAR
            Instrument.Ukulele -> UKULELE
            else -> MANDOLIN
        }
        val common = if (tuning == "Standard") table[chord.symbol] else null
        (listOfNotNull(common) + generate(chord, strings)).distinctBy { it.frets }.take(20)
    }
}

/** Search every four-fret window for playable shapes. */
private fun generate(chord: Chord, strings: List<Int>): List<Voicing> {
    val tones = chord.pitches
    val bass = chord.bass?.chroma ?: chord.root.chroma
    val wanted = (tones + bass).toSet()
    // The fifth may be left out of big chords.
    val fifth = (chord.root.chroma + 7) % 12
    val required = if (tones.size > 3) wanted - fifth else wanted
    val guitar = strings.size == 6
    val found = mutableMapOf<List<Int>, Int>()

    for (base in 1..9) {
        val choices = strings.map { open ->
            buildList {
                if (guitar) add(-1)
                if (open % 12 in wanted) add(0)
                for (f in base..base + 3) if ((open + f) % 12 in wanted) add(f)
            }
        }
        val frets = IntArray(strings.size)
        fun search(s: Int) {
            if (s == strings.size) {
                val first = frets.indexOfFirst { it >= 0 }
                if (first < 0) return
                if ((first until frets.size).any { frets[it] < 0 }) return
                if (frets.size - first < minOf(4, strings.size)) return
                val sounding = (first until frets.size).map { (strings[it] + frets[it]) % 12 }
                if (!sounding.containsAll(required)) return
                if (guitar && sounding.first() != bass) return
                val fingers = fingering(frets.toList()) ?: return
                val fretted = frets.filter { it > 0 }
                val position = fretted.minOrNull() ?: 0
                val span = (fretted.maxOrNull() ?: 0) - position
                found[frets.toList()] = position * 10 + first * 4 + span * 3 + fingers.max() * 2
                return
            }
            for (f in choices[s]) {
                frets[s] = f
                search(s + 1)
            }
        }
        search(0)
    }
    return found.entries.sortedBy { it.value }.take(20).map { Voicing(it.key, fingering(it.key)!!) }
}

private fun fingering(frets: List<Int>): List<Int>? {
    val fingers = MutableList(frets.size) { 0 }
    val fretted = frets.indices.filter { frets[it] > 0 }.sortedWith(compareBy({ frets[it] }, { it }))
    if (fretted.isEmpty()) return fingers
    val low = frets[fretted.first()]
    val atLow = fretted.filter { frets[it] == low }
    val barre = fretted.size > 4 ||
        (atLow.size > 1 && fretted.size > 3 && (atLow.first() until frets.size).none { frets[it] == 0 })
    var next = 1
    if (barre) {
        if ((atLow.first() until frets.size).any { frets[it] in 0 until low }) return null
        atLow.forEach { fingers[it] = 1 }
        next = 2
    }
    for (s in fretted) {
        if (fingers[s] != 0) continue
        if (next > 4) return null
        fingers[s] = next++
    }
    return fingers
}
