package com.scriptura.metropulse.theory

import kotlin.math.PI
import kotlin.math.pow

/* Pure music-theory engine for the Music Theory tool ("Harmonic Spatial
 * Studio"). 100% common Kotlin — no Compose, no platform code — so every
 * rule below is unit-tested in commonTest (TheoryEngineTest.kt).
 *
 * Spelling strategy: every mode is described by its PARENT MAJOR KEY (the
 * key whose letter names the mode borrows). Rotating the parent's letter
 * spelling to the mode tonic yields classically correct note names for all
 * 11 modes — e.g. C natural minor borrows Eb major's letters (C D Eb F G
 * Ab Bb), D dorian borrows C major's letters — instead of naive chromatic
 * sharpen/flatten naming. The 12 parent keys are the exact Circle-of-Fifths
 * outer ring (C G D A E B F# Db Ab Eb Bb F), so key signatures come out
 * right by construction. */

/* ── 11 scale modes — exact semitone sets and W/H spacing from the spec ── */
enum class ScaleMode(
    val label: String,
    val intervals: List<Int>,
    val spacing: String,
    /** semitone offset from the mode tonic UP to its parent major tonic. */
    val parentOffset: Int,
) {
    MAJOR("Major", listOf(0, 2, 4, 5, 7, 9, 11), "W • W • H • W • W • W • H", 0),
    NATURAL_MINOR("Natural Minor", listOf(0, 2, 3, 5, 7, 8, 10), "W • H • W • W • H • W • W", 9),
    HARMONIC_MINOR("Harmonic Minor", listOf(0, 2, 3, 5, 7, 8, 11), "W • H • W • W • H • A2 • H", 9),
    MELODIC_MINOR("Melodic Minor", listOf(0, 2, 3, 5, 7, 9, 11), "W • H • W • W • W • W • H", 9),
    DORIAN("Dorian", listOf(0, 2, 3, 5, 7, 9, 10), "W • H • W • W • W • H • W", 2),
    PHRYGIAN("Phrygian", listOf(0, 1, 3, 5, 7, 8, 10), "H • W • W • W • H • W • W", 4),
    LYDIAN("Lydian", listOf(0, 2, 4, 6, 7, 9, 11), "W • W • W • H • W • W • H", 5),
    MIXOLYDIAN("Mixolydian", listOf(0, 2, 4, 5, 7, 9, 10), "W • W • H • W • W • H • W", 7),
    MAJOR_PENTATONIC("Major Pentatonic", listOf(0, 2, 4, 7, 9), "W • W • m3 • W • m3", 0),
    MINOR_PENTATONIC("Minor Pentatonic", listOf(0, 3, 5, 7, 10), "m3 • W • W • m3 • W", 9),
    BLUES("Blues", listOf(0, 3, 5, 6, 7, 10), "m3 • W • H • H • m3 • W", 9),
}

/* ── Circle of Fifths rings (clockwise from 12 o'clock, per the spec) ── */
data class CoFKey(val name: String, val pc: Int)
val COF_MAJORS: List<CoFKey> = listOf(
    CoFKey("C", 0), CoFKey("G", 7), CoFKey("D", 2), CoFKey("A", 9),
    CoFKey("E", 4), CoFKey("B", 11), CoFKey("F#", 6), CoFKey("Db", 1),
    CoFKey("Ab", 8), CoFKey("Eb", 3), CoFKey("Bb", 10), CoFKey("F", 5),
)
val COF_MINORS: List<CoFKey> = listOf(
    CoFKey("Am", 9), CoFKey("Em", 4), CoFKey("Bm", 11), CoFKey("F#m", 6),
    CoFKey("C#m", 1), CoFKey("G#m", 8), CoFKey("D#m", 3), CoFKey("Bbm", 10),
    CoFKey("Fm", 5), CoFKey("Cm", 0), CoFKey("Gm", 7), CoFKey("Dm", 2),
)

/* ── Chord qualities ── */
enum class ChordQuality(
    val suffix: String,
    /** interval recipe from the root, used for voicings and audio. */
    val voicing: List<Int>,
    /** interval recipe as degree labels ("1-b3-5") for the voicing pills. */
    val recipe: String,
) {
    MAJ("", listOf(0, 4, 7), "1-3-5"),
    MIN("m", listOf(0, 3, 7), "1-b3-5"),
    DIM("dim", listOf(0, 3, 6), "1-b3-b5"),
    SUS4("sus4", listOf(0, 5, 7), "1-4-5"),
    SUS2("sus2", listOf(0, 2, 7), "1-2-5"),
    AUG("aug", listOf(0, 4, 8), "1-3-#5"),
    MAJ7("maj7", listOf(0, 4, 7, 11), "1-3-5-7"),
    MIN7("m7", listOf(0, 3, 7, 10), "1-b3-5-b7"),
    DOM7("7", listOf(0, 4, 7, 10), "1-3-5-b7"),
    HALF_DIM("m7b5", listOf(0, 3, 6, 10), "1-b3-b5-b7"),
    AUG_MAJ7("maj7#5", listOf(0, 4, 8, 11), "1-3-#5-7"),
    DIM7("dim7", listOf(0, 3, 6, 9), "1-b3-b5-bb7"),
    MIN_MAJ7("mMaj7", listOf(0, 3, 7, 11), "1-b3-5-7"),
    SIX("6", listOf(0, 4, 7, 9), "1-3-5-6"),
    MIN6("m6", listOf(0, 3, 7, 9), "1-b3-5-6"),
    SUS4_7("7sus4", listOf(0, 5, 7, 10), "1-4-5-b7"),
}

private fun triadQuality(i1: Int, i2: Int): ChordQuality = when (i1 to i2) {
    4 to 7 -> ChordQuality.MAJ
    3 to 7 -> ChordQuality.MIN
    3 to 6 -> ChordQuality.DIM
    5 to 7 -> ChordQuality.SUS4
    2 to 7 -> ChordQuality.SUS2
    4 to 8 -> ChordQuality.AUG
    5 to 10 -> ChordQuality.SUS4 // wrapped pentatonic stack (b7 included)
    4 to 6 -> ChordQuality.MAJ // (b5) — rare wrap, keep maj spelling
    3 to 8 -> ChordQuality.MIN // (#5) — rare wrap
    else -> if (i1 == 5) ChordQuality.SUS4 else if (i1 == 4) ChordQuality.MAJ else ChordQuality.MIN
}

private fun seventhQuality(i1: Int, i2: Int, i3: Int, triad: ChordQuality): ChordQuality = when {
    i1 == 4 && i2 == 7 && i3 == 11 -> ChordQuality.MAJ7
    i1 == 4 && i2 == 7 && i3 == 10 -> ChordQuality.DOM7
    i1 == 3 && i2 == 7 && i3 == 10 -> ChordQuality.MIN7
    i1 == 3 && i2 == 6 && i3 == 10 -> ChordQuality.HALF_DIM
    i1 == 3 && i2 == 6 && i3 == 9 -> ChordQuality.DIM7
    i1 == 3 && i2 == 7 && i3 == 11 -> ChordQuality.MIN_MAJ7
    i1 == 4 && i2 == 8 && i3 == 11 -> ChordQuality.AUG_MAJ7
    i1 == 4 && i2 == 8 && i3 == 10 -> ChordQuality.DOM7 // (#5)
    i1 == 4 && i2 == 7 && i3 == 9 -> ChordQuality.SIX
    i1 == 3 && i2 == 7 && i3 == 9 -> ChordQuality.MIN6
    i1 == 5 && i2 == 7 && i3 == 10 -> ChordQuality.SUS4_7
    i1 == 5 && i2 == 10 && i3 == 2 -> ChordQuality.SUS4_7 // wrapped pentatonic
    else -> when (triad) {
        ChordQuality.MIN, ChordQuality.DIM -> if (i3 == 11) ChordQuality.MIN_MAJ7 else ChordQuality.MIN7
        else -> if (i3 == 9) ChordQuality.SIX else if (i3 == 11) ChordQuality.MAJ7 else ChordQuality.DOM7
    }
}

/* ── Roman numerals ── */
private val ROMANS = listOf("I", "II", "III", "IV", "V", "VI", "VII")
private fun romanFor(degree: Int, q: ChordQuality, sevenths: Boolean): String {
    val base = ROMANS[(degree - 1) % 7]
    val lowercase = when (q) {
        ChordQuality.MIN, ChordQuality.MIN7, ChordQuality.DIM, ChordQuality.DIM7,
        ChordQuality.HALF_DIM, ChordQuality.MIN6, ChordQuality.MIN_MAJ7 -> true
        else -> false
    }
    val core = if (lowercase) base.lowercase() else base
    val mark = when (q) {
        ChordQuality.DIM -> "°"
        ChordQuality.DIM7 -> "°7"
        ChordQuality.HALF_DIM -> "ø7"
        ChordQuality.MAJ7 -> "maj7"
        ChordQuality.MIN7 -> "7"
        ChordQuality.MIN6, ChordQuality.SIX -> "6"
        ChordQuality.DOM7 -> "7"
        ChordQuality.SUS4, ChordQuality.SUS2 -> "sus"
        ChordQuality.SUS4_7 -> "7sus"
        ChordQuality.MIN_MAJ7 -> "maj7"
        ChordQuality.AUG -> "+"
        ChordQuality.AUG_MAJ7 -> "+maj7"
        else -> ""
    }
    return if (sevenths && mark.isEmpty() && q == ChordQuality.MAJ) core + "maj7" else core + mark
}

/* ── Parent major key spelling table (one entry per pitch class) ── */
private data class SpelledNote(val letter: Int /*0=C..6=B*/, val acc: Int /*-2..2*/) {
    val name: String
        get() = LETTERS[letter] + when (acc) {
            -2 -> "bb"; -1 -> "b"; 0 -> ""; 1 -> "#"; else -> "##"
        }
    val pc: Int get() = (LETTER_PC[letter] + acc + 120) % 12
}

private val LETTERS = listOf("C", "D", "E", "F", "G", "A", "B")
private val LETTER_PC = listOf(0, 2, 4, 5, 7, 9, 11)

/** parent major scale, letter-spelled, for each pitch class (CoF accidental
 *  side choice: pc1 → Db, pc3 → Eb, pc6 → F#, pc8 → Ab, pc10 → Bb). */
private fun parentMajorLetters(parentPc: Int): List<SpelledNote> {
    // tonic letter of the parent major key
    val tonicLetter = when (parentPc) {
        0, 1 -> 0 // C / Db
        2, 3 -> 1 // D / Eb
        4 -> 2 // E
        5, 6 -> 3 // F / F#
        7, 8 -> 4 // G / Ab
        9, 10 -> 5 // A / Bb
        else -> 6 // B
    }
    val sharpCount = when (parentPc) {
        0 -> 0; 7 -> 1; 2 -> 2; 9 -> 3; 4 -> 4; 11 -> 5; 6 -> 6
        else -> 0
    }
    val flatCount = when (parentPc) {
        5 -> 1; 10 -> 2; 3 -> 3; 8 -> 4; 1 -> 5
        else -> 0
    }
    val sharps = SHARP_ORDER.take(sharpCount).toSet()
    val flats = FLAT_ORDER.take(flatCount).toSet()
    return List(7) { k ->
        val letter = (tonicLetter + k) % 7
        val acc = when (letter) {
            in sharps -> 1
            in flats -> -1
            else -> 0
        }
        SpelledNote(letter, acc)
    }
}

private val SHARP_ORDER = listOf(3, 0, 4, 1, 5, 2, 6) // F C G D A E B (letter idx)
private val FLAT_ORDER = listOf(6, 2, 5, 1, 4, 0, 3) // B E A D G C F (letter idx)

/* ── Built scale ── */
data class ScaleNotes(
    val mode: ScaleMode,
    val rootPc: Int,
    val rootName: String,
    val names: List<String>,
    val pcs: List<Int>,
    val intervals: List<Int>,
    val parentMajor: String,
) {
    fun degreeOf(pc: Int): Int? = pcs.indexOf(pc).takeIf { it >= 0 }?.plus(1)
}

fun buildScale(rootPc: Int, mode: ScaleMode): ScaleNotes {
    val parentPc = (rootPc - mode.parentOffset + 120) % 12
    val parent = parentMajorLetters(parentPc)
    val start = parent.indexOfFirst { it.pc == rootPc }.let { if (it < 0) 0 else it }
    val rotated = List(7) { k -> parent[(start + k) % 7] }
    val names: List<SpelledNote> = when (mode) {
        ScaleMode.MAJOR_PENTATONIC -> listOf(rotated[0], rotated[1], rotated[2], rotated[4], rotated[5])
        ScaleMode.MINOR_PENTATONIC -> listOf(rotated[0], rotated[2], rotated[3], rotated[4], rotated[6])
        ScaleMode.BLUES -> {
            val base = listOf(rotated[0], rotated[2], rotated[3], rotated[4], rotated[6])
            // insert the b5 (dim-5 spelling) between the 4th and the 5th
            listOf(base[0], base[1], base[2], blueFlatFive(rotated[0], rootPc), base[3], base[4])
        }
        else -> rotated
    }
    return ScaleNotes(
        mode = mode,
        rootPc = rootPc,
        rootName = names[0].name,
        names = names.mapIndexed { i, n ->
            val pc = (rootPc + mode.intervals[i]) % 12
            SpelledNote(n.letter, (pc - LETTER_PC[n.letter] + 18) % 12 - 6).name
        },
        pcs = mode.intervals.map { (rootPc + it) % 12 },
        intervals = mode.intervals,
        parentMajor = COF_MAJORS.first { it.pc == parentPc }.name,
    )
}

/** spelled diminished 5th above [root] (letter +4, accidental to match pc,
 *  double accidentals resolved by shifting one letter). */
private fun blueFlatFive(root: SpelledNote, rootPc: Int): SpelledNote {
    val target = (rootPc + 6) % 12
    fun accFor(letter: Int) = ((target - LETTER_PC[letter] + 18) % 12) - 6
    var letter = (root.letter + 4) % 7
    var acc = accFor(letter)
    if (acc <= -2) { letter = (letter + 6) % 7; acc = accFor(letter) }
    if (acc >= 2) { letter = (letter + 1) % 7; acc = accFor(letter) }
    return SpelledNote(letter, acc)
}

/* ── Key signature ── */
data class KeySig(val sharps: Int, val flats: Int, val accidentals: List<String>) {
    val text: String
        get() = when {
            sharps == 0 && flats == 0 -> "0 sharps/flats"
            sharps > 0 -> "$sharps sharp${if (sharps > 1) "s" else ""} (${accidentals.joinToString(", ")})"
            else -> "$flats flat${if (flats > 1) "s" else ""} (${accidentals.joinToString(", ")})"
        }
}

private val SHARP_SIGS = listOf("F#", "C#", "G#", "D#", "A#", "E#", "B#")
private val FLAT_SIGS = listOf("Bb", "Eb", "Ab", "Db", "Gb", "Cb", "Fb")

fun keySignature(rootPc: Int, mode: ScaleMode): KeySig {
    val parentPc = (rootPc - mode.parentOffset + 120) % 12
    val idx = COF_MAJORS.indexOfFirst { it.pc == parentPc }
    val sharps = if (idx in 0..6) idx else 0
    val flats = if (idx in 7..11) 12 - idx else 0 // F=1, Bb=2, Eb=3, Ab=4, Db=5
    return KeySig(
        sharps = sharps,
        flats = flats,
        accidentals = if (sharps > 0) SHARP_SIGS.take(sharps) else FLAT_SIGS.take(flats),
    )
}

/* relative major / minor readout line */
fun relativeKeyReadout(scale: ScaleNotes): Pair<String, String> {
    val minorish = scale.mode in listOf(
        ScaleMode.NATURAL_MINOR, ScaleMode.HARMONIC_MINOR, ScaleMode.MELODIC_MINOR,
        ScaleMode.DORIAN, ScaleMode.PHRYGIAN, ScaleMode.MINOR_PENTATONIC, ScaleMode.BLUES,
    )
    val parentPc = (scale.rootPc - scale.mode.parentOffset + 120) % 12
    return if (minorish) {
        "Relative Major" to scale.parentMajor
    } else {
        // the relative minor sits a sixth above the ROOT (C Major → Am)
        "Relative Minor" to (COF_MINORS.first { it.pc == (scale.rootPc + 9) % 12 }.name)
    }
}

/* ── Diatonic chords ── */
data class DiatonicChord(
    val degree: Int, // 1-based
    val rootName: String,
    val rootPc: Int,
    val quality: ChordQuality,
    val symbol: String,
    val roman: String,
    val midiNotes: List<Int>, // ascending, positive
    val pcs: List<Int>,
)

/** Stacks scale thirds on [degree] (1-based). For 5/6-note scales indices
 *  wrap with a +12 octave bump so every chord keeps distinct pitches
 *  ("adapts automatically to 5, 6, or 7 scale degrees"). */
fun diatonicChord(scale: ScaleNotes, degree: Int, sevenths: Boolean): DiatonicChord {
    val n = scale.pcs.size
    val d0 = (degree - 1).mod(n)
    val rootPc = scale.pcs[d0]
    fun up(step: Int) = (scale.pcs[(d0 + step) % n] - rootPc + 12) % 12
    val quality = when {
        n != 7 -> gappedQuality(scale, rootPc, sevenths)
        sevenths -> seventhQuality(up(2), up(4), up(6), triadQuality(up(2), up(4)))
        else -> triadQuality(up(2), up(4))
    }
    // the sounding notes are always exactly the notes of the named chord
    val midis = quality.voicing.map { 60 + scale.rootPc + scale.intervals[d0] + it }
    val rootName = scale.names[d0]
    // numerals count letters from the tonic, so gapped scales read correctly (C pentatonic E = iii)
    val step = ("CDEFGAB".indexOf(rootName.first()) - "CDEFGAB".indexOf(scale.rootName.first()) + 7) % 7
    val flat = if (scale.mode == ScaleMode.BLUES && scale.intervals[d0] == 6) "b" else ""
    return DiatonicChord(
        degree = d0 + 1,
        rootName = rootName,
        rootPc = rootPc,
        quality = quality,
        symbol = rootName + quality.suffix,
        roman = flat + romanFor(step + 1, quality, sevenths),
        midiNotes = midis,
        pcs = midis.map { it % 12 },
    )
}

/* pentatonic / blues: stacking every other note does not give real chords, so
 * take a chord built only from scale notes, else the parent mode's chord */
private fun gappedQuality(scale: ScaleNotes, rootPc: Int, sevenths: Boolean): ChordQuality {
    // NOTE(bugfix): the source wrote `with(ChordQuality) { listOf(MAJ7, ...) }` —
    // enum entries are not members of the companion object, so every bare name
    // fails to resolve (35 errors at compile time). Qualify each entry instead.
    val wanted: List<ChordQuality> =
        if (sevenths) listOf(ChordQuality.MAJ7, ChordQuality.DOM7, ChordQuality.MIN7, ChordQuality.HALF_DIM,
            ChordQuality.DIM7, ChordQuality.MIN_MAJ7, ChordQuality.SIX, ChordQuality.MIN6, ChordQuality.SUS4_7)
        else listOf(ChordQuality.MAJ, ChordQuality.MIN, ChordQuality.SUS4, ChordQuality.SUS2, ChordQuality.DIM, ChordQuality.AUG)
    wanted.firstOrNull { q -> q.voicing.all { (rootPc + it) % 12 in scale.pcs } }?.let { return it }
    val parent = buildScale(
        scale.rootPc,
        if (scale.mode == ScaleMode.MAJOR_PENTATONIC) ScaleMode.MAJOR else ScaleMode.NATURAL_MINOR,
    )
    val at = parent.pcs.indexOf(rootPc)
    return if (at >= 0) diatonicChord(parent, at + 1, sevenths).quality
    else if (sevenths) ChordQuality.HALF_DIM else ChordQuality.DIM
}

fun diatonicChords(scale: ScaleNotes, sevenths: Boolean): List<DiatonicChord> =
    List(scale.pcs.size) { d -> diatonicChord(scale, d + 1, sevenths) }

/* ── Relative chord (Circle-of-Fifths true relative, per the spec) ── */
data class ChordSel(val rootPc: Int, val quality: ChordQuality) {
    // majors are shown with an explicit "maj" on the Rel chip (spec:
    // "Cm ↔ Rel: Ebmaj", "Cm7 ↔ Rel: Ebmaj7")
    val symbol: String
        get() = pitchNameDefault(rootPc) + if (quality == ChordQuality.MAJ) "maj" else quality.suffix
}

fun relativeChord(rootPc: Int, quality: ChordQuality): ChordSel = when (quality) {
    ChordQuality.MAJ -> ChordSel((rootPc + 9) % 12, ChordQuality.MIN)
    ChordQuality.MAJ7, ChordQuality.SUS4, ChordQuality.SUS2 -> ChordSel((rootPc + 9) % 12, ChordQuality.MIN7)
    ChordQuality.MIN -> ChordSel((rootPc + 3) % 12, ChordQuality.MAJ)
    ChordQuality.MIN7, ChordQuality.MIN6 -> ChordSel((rootPc + 3) % 12, ChordQuality.MAJ7)
    ChordQuality.DOM7, ChordQuality.SUS4_7 -> ChordSel((rootPc + 11) % 12, ChordQuality.HALF_DIM)
    ChordQuality.HALF_DIM -> ChordSel((rootPc + 8) % 12, ChordQuality.DOM7)
    else -> ChordSel((rootPc + 9) % 12, ChordQuality.MIN)
}

/** pitch-class → readable name (CoF accidental side). */
fun pitchNameDefault(pc: Int): String = when (pc) {
    0 -> "C"; 1 -> "Db"; 2 -> "D"; 3 -> "Eb"; 4 -> "E"; 5 -> "F"
    6 -> "F#"; 7 -> "G"; 8 -> "Ab"; 9 -> "A"; 10 -> "Bb"; else -> "B"
}

/* ── Voicing for audio (per instrument base octave) ── */
enum class DeckInstrument(val label: String) {
    PIANO("Piano"), GUITAR("Guitar"), BASS("Bass"), UKE("Uke");
}

/** Chord voicing midis for the active instrument: root lands in a fixed
 *  comfortable register (Piano C3–B3, Guitar E2–B2, Bass E1–B1 per the
 *  spec's MIDI 28–55, Uke G3–A#3) and the chord tones stack above. */
fun voicingMidis(rootPc: Int, quality: ChordQuality, instrument: DeckInstrument): List<Int> {
    val base = when (instrument) {
        DeckInstrument.PIANO -> 48
        DeckInstrument.GUITAR -> 40
        DeckInstrument.BASS -> 28
        DeckInstrument.UKE -> 55
    }
    val anchor = when (instrument) {
        DeckInstrument.PIANO -> 0
        DeckInstrument.GUITAR -> 4
        DeckInstrument.BASS -> 4
        DeckInstrument.UKE -> 7
    }
    val root = base + ((rootPc - anchor + 12) % 12)
    val v = quality.voicing
    val out = when (instrument) {
        // bass: tones fold into the spec's MIDI 28–55 window (7ths above
        // 55 drop one octave so the stack never muddies or exceeds range)
        DeckInstrument.BASS -> v.map { i ->
            val m = if (i == 0) root else root + i + 12
            if (m > 55) m - 12 else m
        }
        DeckInstrument.GUITAR, DeckInstrument.UKE ->
            if (v.size == 3) listOf(root, root + v[1], root + v[2], root + 12)
            else listOf(root, root + v[1], root + v[2], root + v[3], root + 12)
        DeckInstrument.PIANO -> v.map { root + it }
    }
    return out.sorted()
}

fun midiFreq(midi: Int): Double = 440.0 * 2.0.pow((midi - 69) / 12.0)

/* ── String instrument tunings (spec-exact) ── */
data class StringTuning(val openMidis: List<Int>, val labels: List<String>)
val TUNING_GUITAR = StringTuning(listOf(64, 59, 55, 50, 45, 40), listOf("E4", "B3", "G3", "D3", "A2", "E2"))
val TUNING_BASS = StringTuning(listOf(43, 38, 33, 28), listOf("G2", "D2", "A1", "E1"))
val TUNING_UKE = StringTuning(listOf(69, 64, 60, 67), listOf("A4", "E4", "C4", "G4"))

fun tuningFor(instrument: DeckInstrument): StringTuning? = when (instrument) {
    DeckInstrument.GUITAR -> TUNING_GUITAR
    DeckInstrument.BASS -> TUNING_BASS
    DeckInstrument.UKE -> TUNING_UKE
    DeckInstrument.PIANO -> null
}

fun fretMidi(open: Int, fret: Int): Int = open + fret

/* fret windows — labels from the spec: Frets 1–5 / 5–9 / 9–12 */
val FRET_WINDOWS: List<Pair<IntRange, String>> = listOf(
    (1..5) to "Frets 1–5",
    (5..9) to "Frets 5–9",
    (9..12) to "Frets 9–12",
)

/* ── Interval telemetry rows (spec: 8 rows) ── */
data class IntervalRow(val label: String, val semitones: Int, val quality: String)
val INTERVAL_ROWS: List<IntervalRow> = listOf(
    IntervalRow("P1", 0, "Perfect"),
    IntervalRow("m2", 1, "Dissonant"),
    IntervalRow("M2", 2, "Dissonant"),
    IntervalRow("m3", 3, "Consonant"),
    IntervalRow("M3", 4, "Consonant"),
    IntervalRow("P4", 5, "Perfect"),
    IntervalRow("P5", 7, "Perfect"),
    IntervalRow("TT", 6, "Dissonant"),
    IntervalRow("m6", 8, "Consonant"),
    IntervalRow("M6", 9, "Consonant"),
    IntervalRow("m7", 10, "Dissonant"),
    IntervalRow("M7", 11, "Dissonant"),
)

/* articulation stagger (spec: Block 0ms, Strum 42ms, Arp 155ms) */
enum class Articulation(val label: String, val staggerMs: Int) {
    BLOCK("Block", 0),
    STRUM("Strum", 42),
    ARP("Arp", 340),
}

/* modes that resolve to a minor key centre (drives the orb's gold node
 * and the "Relative Major/Minor" readout) */
val minorish: Set<ScaleMode> = setOf(
    ScaleMode.NATURAL_MINOR, ScaleMode.HARMONIC_MINOR, ScaleMode.MELODIC_MINOR,
    ScaleMode.DORIAN, ScaleMode.PHRYGIAN, ScaleMode.MINOR_PENTATONIC, ScaleMode.BLUES,
)

/* the 2×2 voicing pills per mode tier (spec §6) */
val MAJOR_PILL_QUALITIES = listOf(ChordQuality.MAJ, ChordQuality.MIN, ChordQuality.DIM, ChordQuality.SUS4)
val SEVENTH_PILL_QUALITIES = listOf(ChordQuality.MAJ7, ChordQuality.MIN7, ChordQuality.DOM7, ChordQuality.HALF_DIM)
