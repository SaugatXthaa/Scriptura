package com.scriptura.metropulse.chords

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/* Parity regression suite — the core of the reference app's tests/chords.test.ts
 * ported 1:1 so the Kotlin engine can never drift from the zip's engine.
 * Every rule here was byte-verified against the TS engine by the full dump diff
 * (0 diffs across all 4 instruments × 12 roots × all qualities + progressions). */

class ChordEngineParityTest {

    // Independent theory table (interval names -> semitones), as in chords.test.ts
    private val semi = mapOf(
        "1" to 0, "b2" to 1, "2" to 2, "b3" to 3, "3" to 4, "4" to 5, "b5" to 6, "5" to 7, "#5" to 8,
        "6" to 9, "bb7" to 9, "b7" to 10, "7" to 11, "9" to 2, "b9" to 1, "#9" to 3, "11" to 5, "#11" to 6,
        "13" to 9, "b13" to 8,
    )
    private val spec = mapOf(
        "maj" to "1 3 5", "min" to "1 b3 5", "dim" to "1 b3 b5", "aug" to "1 3 #5", "sus2" to "1 2 5",
        "sus4" to "1 4 5", "5" to "1 5", "6" to "1 3 5 6", "min6" to "1 b3 5 6", "7" to "1 3 5 b7",
        "maj7" to "1 3 5 7", "min7" to "1 b3 5 b7", "dim7" to "1 b3 b5 bb7", "7b5" to "1 3 b5 b7",
        "7#5" to "1 3 #5 b7", "aug7" to "1 3 #5 b7", "min(maj7)" to "1 b3 5 7", "add9" to "1 3 5 9",
        "min(add9)" to "1 b3 5 9", "9" to "1 3 5 b7 9", "maj9" to "1 3 5 7 9", "min9" to "1 b3 5 b7 9",
        "7sus9" to "1 4 5 b7 9", "7b9" to "1 3 5 b7 b9", "7#9" to "1 3 5 b7 #9", "7alt" to "1 3 b5 b7 #9",
        "11" to "1 3 5 b7 9 11", "maj11" to "1 3 5 7 9 11", "min11" to "1 b3 5 b7 9 11", "13" to "1 3 5 b7 9 13",
        "maj13" to "1 3 5 7 9 13", "min13" to "1 b3 5 b7 9 13", "7#11" to "1 3 5 b7 #11", "7b13" to "1 3 5 b7 b13",
        "6/9" to "1 3 5 6 9", "9/6" to "1 3 5 6 9", "7sus2" to "1 2 5 b7", "7sus4" to "1 4 5 b7",
    )

    private val full = listOf("6", "min6", "6/9", "9/6", "add9", "min(add9)", "7sus9", "7sus4", "7sus2", "7#11", "7b13")

    @Test
    fun all38QualitiesMatchTheIndependentTheoryTable() {
        assertEquals(38, QUALITIES.size)
        val bad = QUALITIES.filter { q ->
            spec.getValue(q.key).split(" ").map { semi.getValue(it) } != q.intervals
        }.map { it.key }
        assertEquals(emptyList(), bad)
    }

    @Test
    fun instrumentQualityCounts() {
        assertEquals(listOf(38, 22, 30, 38), INSTRUMENTS.map { QUALITY_KEYS.getValue(it).size })
    }

    @Test
    fun coreChordsHaveAtLeast6DistinctVoicingsOnEveryInstrumentForAll12Roots() {
        val bad = mutableListOf<String>()
        for (inst in INSTRUMENTS) for (r in 0 until 12) for (q in listOf("maj", "min", "7", "maj7", "min7")) {
            val v = getChord(inst, r, q).voicings
            val unique = v.map { when (it) { is FretboardVoicing -> it.frets.joinToString(); is PianoVoicing -> it.midiNotes.joinToString(); else -> it.toString() } }.toSet()
            if (unique.size < 6) bad.add("$inst ${ROOT_NAMES[r]}$q: ${unique.size}")
        }
        assertEquals(emptyList(), bad)
    }

    @Test
    fun everyChordOnEveryInstrumentHasAtLeastOneVoicing() {
        val bad = mutableListOf<String>()
        for (inst in INSTRUMENTS) for (r in 0 until 12) for (q in QUALITY_KEYS.getValue(inst)) {
            if (getChord(inst, r, q).voicings.isEmpty()) bad.add("$inst $r $q")
        }
        assertEquals(emptyList(), bad)
    }

    /* chords.test.ts §2 — music theory and playability for guitar, bass, ukulele. */
    @Test
    fun everyFrettedVoicingIsPlayableAndTrueToItsName() {
        val bad = mutableListOf<String>()
        var checked = 0
        for (inst in INSTRUMENTS) {
            if (inst == ChordInstrumentId.PIANO) continue
            val cfg = FRET_CONFIG.getValue(inst)
            for (r in 0 until 12) for (q in QUALITY_KEYS.getValue(inst)) {
                val iv = qualityOf(q).intervals
                val set = iv.map { (r + it) % 12 }.toSet()
                val voicings = getChord(inst, r, q).voicings
                voicings.forEachIndexed { vi, raw ->
                    checked++
                    val v = raw as FretboardVoicing
                    val id = "$inst ${ROOT_NAMES[r]}$q v$vi [${v.frets}]"
                    val sounded = v.frets.mapIndexed { i, f -> if (f >= 0) cfg.tuning[i] + f else null }.filterNotNull()
                    if (v.frets.size != cfg.tuning.size) bad.add("STRINGS $id")
                    if (sounded.sorted() != v.midiNotes) bad.add("MIDI $id")
                    val pcs = sounded.map { it % 12 }.toSet()
                    if (!pcs.all { it in set }) bad.add("WRONG NOTE $id")
                    if (v.label != "No Root" && r !in pcs) bad.add("NO ROOT $id")
                    // bass 7#11 deliberately drops the 3rd (4 strings; keeping it would make the chord identical to 7b5)
                    if (iv.size > 1 && !(inst == ChordInstrumentId.BASS && q == "7#11") && (r + iv[1]) % 12 !in pcs) bad.add("NO 3RD/SUS $id")
                    if ((q == "7#11" || q == "7b13") && (r + 7) % 12 !in pcs) bad.add("NO 5TH (would read as 7b5 / 7#5) $id")
                    if (iv.size > 2 && iv[2] != 7 && (r + iv[2]) % 12 !in pcs) bad.add("NO ALTERED 5TH $id")
                    if (q in full && iv.size <= cfg.tuning.size && (r + 7) % 12 !in pcs) bad.add("NO 5TH $id")
                    val snd = v.frets.withIndex().filter { it.value >= 0 }.map { it.index }
                    for (i in snd.first()..snd.last()) if (v.frets[i] < 0) bad.add("INTERIOR MUTE $id")
                    val fd = v.frets.filter { it > 0 }
                    if (fd.isNotEmpty() && fd.max() - fd.min() > 3) bad.add("STRETCH>4 FRETS $id")
                    if (v.fingers.filter { it > 0 }.toSet().size > 4) bad.add("FINGERS>4 $id")
                    // reach check recomputed from the drawn fingers
                    val pts = v.frets.mapIndexed { i, x -> Triple(x, v.fingers[i], i) }.filter { it.first > 0 }
                        .sortedWith(compareBy({ it.first }, { it.second }))
                    var st = 0
                    for (k in 1 until pts.size) {
                        val a = pts[k - 1]; val b = pts[k]
                        if (b.second == a.second) { if (b.first != a.first) bad.add("ONE FINGER, TWO FRETS $id"); continue }
                        if (b.first > a.first && b.second < a.second) bad.add("CROSSED FINGERS $id")
                        st += maxOf(0, b.first - a.first - (b.second - a.second))
                    }
                    if (st != v.stretch || st > 1) bad.add("REACH $st $id")
                    if (inst != ChordInstrumentId.UKULELE && !v.inversion && sounded.min() % 12 != r) bad.add("ROOT NOT LOWEST $id")
                }
                // voicings[0]: root is the lowest note on guitar (bass may open with a labelled inversion; ukulele is re-entrant)
                val first = voicings.first() as FretboardVoicing
                if (inst == ChordInstrumentId.GUITAR && first.inversion) bad.add("GUITAR v0 IS INVERSION ${ROOT_NAMES[r]}$q")
                if (inst == ChordInstrumentId.BASS && first.inversion && (first.position > 2 || first.label != "Inversion")) bad.add("BASS v0 UNLABELLED INVERSION ${ROOT_NAMES[r]}$q")
            }
        }
        assertTrue(checked > 5000, "expected >5000 voicings checked, got $checked")
        assertEquals(emptyList(), bad)
    }

    /* chords.test.ts §3 — piano. */
    @Test
    fun pianoVoicingsAreCompleteOctaveSpannedAndFingered() {
        val bad = mutableListOf<String>()
        var checked = 0
        for (r in 0 until 12) for (q in QUALITY_KEYS.getValue(ChordInstrumentId.PIANO)) {
            val set = qualityOf(q).intervals.map { (r + it) % 12 }.toSet()
            getChord(ChordInstrumentId.PIANO, r, q).voicings.forEach { raw ->
                checked++
                val v = raw as PianoVoicing
                val id = "${ROOT_NAMES[r]}$q ${v.label} [${v.midiNotes}]"
                val pcs = v.midiNotes.map { it % 12 }.toSet()
                if (pcs != set) bad.add("TONES $id")
                val rh = if (v.leftHand) v.midiNotes.drop(1) else v.midiNotes
                if (rh.last() - rh.first() > 12) bad.add("SPAN $id")
                if (v.midiNotes.first() < 60 || v.midiNotes.last() > 119) bad.add("RANGE $id")
                if (v.fingers.size != v.midiNotes.size) bad.add("FINGER COUNT $id")
                if (v.leftHand && v.fingers.first() != PianoFinger.L) bad.add("NO LH ROOT $id")
                if (v.midiNotes.size == 1 && !v.leftHand) bad.add("SINGLE NOTE $id")
            }
        }
        assertTrue(checked > 1000, "expected >1000 piano voicings checked, got $checked")
        assertEquals(emptyList(), bad)
    }

    @Test
    fun textbookSpellingsOnC() {
        val onC = mapOf(
            "maj" to "C E G", "min" to "C Eb G", "dim" to "C Eb Gb", "aug" to "C E G#", "sus2" to "C D G",
            "sus4" to "C F G", "5" to "C G", "6" to "C E G A", "min6" to "C Eb G A", "7" to "C E G Bb",
            "maj7" to "C E G B", "min7" to "C Eb G Bb", "dim7" to "C Eb Gb A", "7b5" to "C E Gb Bb",
            "7#5" to "C E G# Bb", "aug7" to "C E G# Bb", "min(maj7)" to "C Eb G B", "add9" to "C E G D",
            "min(add9)" to "C Eb G D", "9" to "C E G Bb D", "maj9" to "C E G B D", "min9" to "C Eb G Bb D",
            "7sus9" to "C F G Bb D", "7b9" to "C E G Bb Db", "7#9" to "C E G Bb D#", "7alt" to "C E Gb Bb D#",
            "11" to "C E G Bb D F", "maj11" to "C E G B D F", "min11" to "C Eb G Bb D F", "13" to "C E G Bb D A",
            "maj13" to "C E G B D A", "min13" to "C Eb G Bb D A", "7#11" to "C E G Bb F#", "7b13" to "C E G Bb Ab",
            "6/9" to "C E G A D", "9/6" to "C E G A D", "7sus2" to "C D G Bb", "7sus4" to "C F G Bb",
        )
        val note = mapOf('C' to 0, 'D' to 2, 'E' to 4, 'F' to 5, 'G' to 7, 'A' to 9, 'B' to 11)
        fun pc(n: String) = when {
            n.length == 1 -> note.getValue(n[0])
            n.endsWith("b") -> (note.getValue(n[0]) + 11) % 12
            else -> (note.getValue(n[0]) + 1) % 12
        }
        assertEquals(38, onC.size)
        val bad = QUALITIES.filter { q ->
            onC.getValue(q.key).split(" ").map { pc(it) }.toSet().sorted() != q.intervals.map { it % 12 }.toSet().sorted()
        }.map { it.key }
        assertEquals(emptyList(), bad)
    }

    @Test
    fun progressionsResolveToTheirTextbookChords() {
        val expect = mapOf(
            "I-IV-V" to listOf("C", "F", "G"),
            "I-V-vi-IV" to listOf("C", "G", "Am", "F"),
            "ii-V-I" to listOf("Dm", "G", "C"),
            "I-vi-IV-V" to listOf("C", "Am", "F", "G"),
        )
        val bad = mutableListOf<String>()
        for (inst in INSTRUMENTS) for ((pat, roots) in expect) {
            val e = buildProgression(inst, 0, pat)
            if (e.chords.map { it.displayName } != roots) bad.add("$inst $pat: ${e.chords.map { it.displayName }}")
            e.chords.forEach { c -> if (c.voicingCount == 0 || c.voicingIndex >= c.voicingCount) bad.add("$inst $pat ${c.displayName}: voicing index") }
        }
        assertEquals(emptyList(), bad)
    }

    @Test
    fun fretboardModelGeometryStaysInsideTheView() {
        for (r in 0 until 12) for (q in listOf("maj", "min", "7", "maj7", "min7", "dim", "aug", "sus4")) {
            val c = getChord(ChordInstrumentId.GUITAR, r, q)
            c.voicings.forEach { raw ->
                val v = raw as FretboardVoicing
                val m = fretModel(v, FRET_CONFIG.getValue(ChordInstrumentId.GUITAR).strings, false)
                m.dots.forEach { d ->
                    assertTrue(d.x >= 0f && d.x <= FretGeo.VIEW_W, "$v.id dot x ${d.x} outside view")
                    assertTrue(d.y >= FretGeo.T && d.y <= FretGeo.T + FretGeo.H, "$v.id dot y ${d.y} outside board")
                }
                m.barre?.let { b ->
                    assertTrue(b.y >= FretGeo.T && b.y <= FretGeo.T + FretGeo.H, "$v.id barre y ${b.y} outside board")
                }
            }
        }
    }
}
