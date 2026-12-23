package com.scriptura.metropulse.chords

/* Chord access + progressions — line-faithful port of the chord library's
 * engine/chords.ts and engine/progressions.ts (the zip reference implementation). */

private val chordCache = mutableMapOf<String, ChordEntry>()

fun getChord(instrument: ChordInstrumentId, rootPc: Int, quality: String, cap: Int = 16): ChordEntry {
    val key = "${instrument}|$rootPc|$quality|$cap"
    chordCache[key]?.let { return it }
    val root = ROOT_NAMES[rootPc]
    val voicings: List<ChordVoicing> =
        if (instrument == ChordInstrumentId.PIANO) getPianoVoicings(rootPc, quality)
        else getFretVoicings(instrument, rootPc, quality, cap)
    val entry = ChordEntry(
        instrument = instrument, root = root, rootPitchClass = rootPc, quality = quality,
        displayName = displayName(root, quality), intervals = qualityOf(quality).names, voicings = voicings,
    )
    chordCache[key] = entry
    return entry
}

/* ── progressions ───────────────────────────────────────────────── */

class Pattern(val id: String, val label: String, val steps: List<Pair<Int, String>>) // (semitones above the key, quality)

private val I = 0 to "maj"; private val ii = 2 to "min"; private val IV = 5 to "maj"; private val V = 7 to "maj"; private val vi = 9 to "min"

val PATTERNS: List<Pattern> = listOf(
    Pattern("I-IV-V", "I–IV–V", listOf(I, IV, V)),
    Pattern("I-V-vi-IV", "I–V–vi–IV", listOf(I, V, vi, IV)),
    Pattern("ii-V-I", "ii–V–I", listOf(ii, V, I)),
    Pattern("I-vi-IV-V", "I–vi–IV–V", listOf(I, vi, IV, V)),
    Pattern("I-IV-vi-V", "I–IV–vi–V", listOf(I, IV, vi, V)),
    Pattern("ii-IV-I-V", "ii–IV–I–V", listOf(ii, IV, I, V)),
)

class ProgressionChord(
    val root: String, val rootPitchClass: Int, val quality: String, val displayName: String,
    val voicingIndex: Int, val voicingCount: Int, val voicing: ChordVoicing,
)

class ProgressionEntry(
    val instrument: ChordInstrumentId, val key: String, val keyPitchClass: Int,
    val pattern: String, val label: String, val chords: List<ProgressionChord>,
)

fun buildProgression(instrument: ChordInstrumentId, keyPc: Int, patternId: String, indices: List<Int> = emptyList()): ProgressionEntry {
    val pat = PATTERNS.first { p -> p.id == patternId }
    return ProgressionEntry(
        instrument = instrument, key = ROOT_NAMES[keyPc], keyPitchClass = keyPc, pattern = pat.id, label = pat.label,
        chords = pat.steps.mapIndexedNotNull { i, (semi, q) ->
            val rootPc = (keyPc + semi) % 12
            val c = getChord(instrument, rootPc, q)
            // a solver can legitimately return zero voicings (an exotic
            // chord no fingering fits); skipping it beats a % 0 crash
            if (c.voicings.isEmpty()) return@mapIndexedNotNull null
            val vi = (indices.getOrNull(i) ?: 0) % c.voicings.size
            ProgressionChord(c.root, rootPc, q, c.displayName, vi, c.voicings.size, c.voicings[vi])
        },
    )
}
