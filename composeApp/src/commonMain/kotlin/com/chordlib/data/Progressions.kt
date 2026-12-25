package com.chordlib.data

import com.chordlib.model.ChordEntry
import com.chordlib.model.Instrument
import com.chordlib.model.Voicing

data class Step(val semitones: Int, val quality: String)

data class Pattern(val id: String, val label: String, val steps: List<Step>)

data class ProgressionChord(val chord: ChordEntry, val voicingIndex: Int) {
    val voicing: Voicing get() = chord.voicings[voicingIndex]
}

object Progressions {
    private val I = Step(0, "maj")
    private val ii = Step(2, "min")
    private val IV = Step(5, "maj")
    private val V = Step(7, "maj")
    private val vi = Step(9, "min")

    val PATTERNS = listOf(
        Pattern("I-IV-V", "I–IV–V", listOf(I, IV, V)),
        Pattern("I-V-vi-IV", "I–V–vi–IV", listOf(I, V, vi, IV)),
        Pattern("ii-V-I", "ii–V–I", listOf(ii, V, I)),
        Pattern("I-vi-IV-V", "I–vi–IV–V", listOf(I, vi, IV, V)),
        Pattern("I-IV-vi-V", "I–IV–vi–V", listOf(I, IV, vi, V)),
        Pattern("ii-IV-I-V", "ii–IV–I–V", listOf(ii, IV, I, V)),
    )

    fun build(
        library: ChordLibrary,
        instrument: Instrument,
        keyPitchClass: Int,
        pattern: Pattern,
        indices: List<Int> = emptyList(),
    ): List<ProgressionChord> = pattern.steps.mapIndexed { i, step ->
        val chord = library.chord(instrument, (keyPitchClass + step.semitones) % 12, step.quality)
        ProgressionChord(chord, indices.getOrElse(i) { 0 } % chord.voicings.size)
    }
}
