package com.scriptura.metropulse.chords

/* Public chord voicing models — port of the chord library's types/chord.ts. */

sealed interface ChordVoicing

class FretBarre(val fret: Int, val fromString: Int, val toStr: Int, val finger: Int)

class FretboardVoicing(
    val id: String,              // e.g. "guitar-C-maj-v0"
    val label: String,           // "Open", "3rd Fret Barre", "Inversion" ...
    val position: Int,           // 1 = nut window (frets 1-4), >1 = first visible fret
    val fretSpan: Int,           // frets shown (4)
    val frets: List<Int>,        // per string: -1 muted, 0 open, >0 absolute fret
    val fingers: List<Int>,      // per string: 0 none/open, 1 index ... 4 pinky
    val rootString: Int,         // lowest-pitched string that sounds the root (-1 if none)
    val barre: FretBarre?,
    val midiNotes: List<Int>,    // sounding MIDI pitches, low -> high
    val strumMidi: List<Int>,    // same pitches in string order (strum order; re-entrant on ukulele)
    val difficulty: Int,         // 1 | 2 | 3
    val inversion: Boolean,      // lowest sounding note is not the root
    val stretch: Int,            // extra frets a finger must reach (0 = natural)
) : ChordVoicing

sealed class PianoFinger {
    data object L : PianoFinger()
    data class F(val n: Int) : PianoFinger()
}

class PianoVoicing(
    val id: String,              // e.g. "piano-C-maj-v0"
    val label: String,           // "Root Position", "1st Inversion", "LH Root + RH Voicing 1" ...
    val midiNotes: List<Int>,    // pressed keys, strictly within 60..119
    val rootMidi: Int,           // lowest root key
    val fingers: List<PianoFinger>, // per key (low -> high): 1-5, or L = left-hand root
    val leftHand: Boolean,
    val difficulty: Int,         // 1 | 2 | 3
) : ChordVoicing

class ChordEntry(
    val instrument: ChordInstrumentId,
    val root: String,            // "C", "C#", "Eb" ...
    val rootPitchClass: Int,     // 0..11
    val quality: String,         // "maj", "min", "7" ...
    val displayName: String,     // "Cmaj7"
    val intervals: List<String>, // ["1","3","5","7"]
    val voicings: List<ChordVoicing>,
)
