// ─── Note frequencies and helpers ─────────────────────────────────────────────
export const NOTE_NAMES = ["C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B"];

// Reference pitch A4 (default 440 Hz, adjustable 430–450)
export function noteToFrequency(noteName, octave, a4 = 440) {
  const noteIndex = NOTE_NAMES.indexOf(noteName);
  if (noteIndex < 0) return 0;
  const midi = (octave + 1) * 12 + noteIndex;
  return a4 * Math.pow(2, (midi - 69) / 12);
}

export function frequencyToNote(freq, a4 = 440) {
  if (freq <= 0) return null;
  const semitones = 12 * Math.log2(freq / a4);
  const noteNumber = Math.round(semitones) + 69;
  const exactCents = 1200 * Math.log2(freq / a4);
  const roundedCents = 100 * Math.round(semitones);
  const cents = Math.round(exactCents - roundedCents);
  const noteIndex = ((noteNumber % 12) + 12) % 12;
  const octave = Math.floor(noteNumber / 12) - 1;
  return {
    note: NOTE_NAMES[noteIndex],
    noteIndex,
    octave,
    cents,
    frequency: freq,
    targetFreq: a4 * Math.pow(2, (noteNumber - 69) / 12),
  };
}

// ─── Guitar tuning presets ────────────────────────────────────────────────────
export const TUNING_PRESETS = [
  { id: "standard", name: "Standard", notes: [
    { note: "E", octave: 2 }, { note: "A", octave: 2 }, { note: "D", octave: 3 },
    { note: "G", octave: 3 }, { note: "B", octave: 3 }, { note: "E", octave: 4 },
  ]},
  { id: "dropd", name: "Drop D", notes: [
    { note: "D", octave: 2 }, { note: "A", octave: 2 }, { note: "D", octave: 3 },
    { note: "G", octave: 3 }, { note: "B", octave: 3 }, { note: "E", octave: 4 },
  ]},
  { id: "dropc", name: "Drop C", notes: [
    { note: "C", octave: 2 }, { note: "G", octave: 2 }, { note: "C", octave: 3 },
    { note: "F", octave: 3 }, { note: "A", octave: 3 }, { note: "D", octave: 4 },
  ]},
  { id: "openg", name: "Open G", notes: [
    { note: "D", octave: 2 }, { note: "G", octave: 2 }, { note: "D", octave: 3 },
    { note: "G", octave: 3 }, { note: "B", octave: 3 }, { note: "D", octave: 4 },
  ]},
  { id: "dadgad", name: "DADGAD", notes: [
    { note: "D", octave: 2 }, { note: "A", octave: 2 }, { note: "D", octave: 3 },
    { note: "G", octave: 3 }, { note: "A", octave: 3 }, { note: "D", octave: 4 },
  ]},
  { id: "opend", name: "Open D", notes: [
    { note: "D", octave: 2 }, { note: "A", octave: 2 }, { note: "D", octave: 3 },
    { note: "F#", octave: 3 }, { note: "A", octave: 3 }, { note: "D", octave: 4 },
  ]},
];

// ─── Guitar chord library ─────────────────────────────────────────────────────
export const CHORDS = {
  C: [
    { name: "C",      type: "Major",  frets: [-1,3,2,0,1,0], fingers: [0,3,2,0,1,0], baseFret: 1 },
    { name: "Cm",     type: "Minor",  frets: [-1,3,5,5,4,3], fingers: [0,1,3,3,2,1], baseFret: 1 },
    { name: "C7",     type: "7",      frets: [-1,3,2,3,1,0], fingers: [0,3,2,4,1,0], baseFret: 1 },
    { name: "Cmaj7",  type: "Maj7",   frets: [-1,3,2,0,0,0], fingers: [0,3,2,0,0,0], baseFret: 1 },
    { name: "Cm7",    type: "m7",     frets: [-1,3,5,3,4,3], fingers: [0,1,3,1,2,1], baseFret: 1 },
    { name: "Cadd9",  type: "add9",   frets: [-1,3,2,0,3,0], fingers: [0,2,1,0,3,0], baseFret: 1 },
  ],
  D: [
    { name: "D",      type: "Major",  frets: [-1,-1,0,2,3,2], fingers: [0,0,0,1,3,2], baseFret: 1 },
    { name: "Dm",     type: "Minor",  frets: [-1,-1,0,2,3,1], fingers: [0,0,0,2,3,1], baseFret: 1 },
    { name: "D7",     type: "7",      frets: [-1,-1,0,2,1,2], fingers: [0,0,0,2,1,3], baseFret: 1 },
    { name: "Dmaj7",  type: "Maj7",   frets: [-1,-1,0,2,2,2], fingers: [0,0,0,1,1,1], baseFret: 1 },
    { name: "Dm7",    type: "m7",     frets: [-1,-1,0,2,1,1], fingers: [0,0,0,2,1,1], baseFret: 1 },
    { name: "Dsus4",  type: "sus4",   frets: [-1,-1,0,2,3,3], fingers: [0,0,0,1,2,3], baseFret: 1 },
    { name: "Dsus2",  type: "sus2",   frets: [-1,-1,0,2,3,0], fingers: [0,0,0,1,2,0], baseFret: 1 },
  ],
  E: [
    { name: "E",      type: "Major",  frets: [0,2,2,1,0,0], fingers: [0,2,3,1,0,0], baseFret: 1 },
    { name: "Em",     type: "Minor",  frets: [0,2,2,0,0,0], fingers: [0,2,3,0,0,0], baseFret: 1 },
    { name: "E7",     type: "7",      frets: [0,2,0,1,0,0], fingers: [0,2,0,1,0,0], baseFret: 1 },
    { name: "Emaj7",  type: "Maj7",   frets: [0,2,1,1,0,0], fingers: [0,3,1,2,0,0], baseFret: 1 },
    { name: "Em7",    type: "m7",     frets: [0,2,0,0,0,0], fingers: [0,2,0,0,0,0], baseFret: 1 },
    { name: "Esus4",  type: "sus4",   frets: [0,2,2,2,0,0], fingers: [0,1,2,3,0,0], baseFret: 1 },
  ],
  F: [
    { name: "F",      type: "Major",  frets: [1,3,3,2,1,1], fingers: [1,3,4,2,1,1], baseFret: 1 },
    { name: "Fm",     type: "Minor",  frets: [1,3,3,1,1,1], fingers: [1,3,4,1,1,1], baseFret: 1 },
    { name: "F7",     type: "7",      frets: [1,3,1,2,1,1], fingers: [1,3,1,2,1,1], baseFret: 1 },
    { name: "Fmaj7",  type: "Maj7",   frets: [-1,-1,3,2,1,0], fingers: [0,0,3,2,1,0], baseFret: 1 },
    { name: "Fm7",    type: "m7",     frets: [1,3,1,1,1,1], fingers: [1,3,1,1,1,1], baseFret: 1 },
  ],
  G: [
    { name: "G",      type: "Major",  frets: [3,2,0,0,0,3], fingers: [2,1,0,0,0,3], baseFret: 1 },
    { name: "Gm",     type: "Minor",  frets: [3,5,5,3,3,3], fingers: [1,3,4,1,1,1], baseFret: 1 },
    { name: "G7",     type: "7",      frets: [3,2,0,0,0,1], fingers: [3,2,0,0,0,1], baseFret: 1 },
    { name: "Gmaj7",  type: "Maj7",   frets: [3,2,0,0,0,2], fingers: [3,2,0,0,0,1], baseFret: 1 },
    { name: "Gm7",    type: "m7",     frets: [3,5,3,3,3,3], fingers: [1,3,1,1,1,1], baseFret: 1 },
    { name: "Gsus4",  type: "sus4",   frets: [3,3,0,0,1,3], fingers: [2,3,0,0,1,4], baseFret: 1 },
  ],
  A: [
    { name: "A",      type: "Major",  frets: [-1,0,2,2,2,0], fingers: [0,0,1,2,3,0], baseFret: 1 },
    { name: "Am",     type: "Minor",  frets: [-1,0,2,2,1,0], fingers: [0,0,2,3,1,0], baseFret: 1 },
    { name: "A7",     type: "7",      frets: [-1,0,2,0,2,0], fingers: [0,0,2,0,3,0], baseFret: 1 },
    { name: "Amaj7",  type: "Maj7",   frets: [-1,0,2,1,2,0], fingers: [0,0,2,1,3,0], baseFret: 1 },
    { name: "Am7",    type: "m7",     frets: [-1,0,2,0,1,0], fingers: [0,0,2,0,1,0], baseFret: 1 },
    { name: "Asus4",  type: "sus4",   frets: [-1,0,2,2,3,0], fingers: [0,0,1,2,3,0], baseFret: 1 },
    { name: "Asus2",  type: "sus2",   frets: [-1,0,2,2,0,0], fingers: [0,0,1,2,0,0], baseFret: 1 },
  ],
  B: [
    { name: "B",      type: "Major",  frets: [-1,2,4,4,4,2], fingers: [0,1,3,3,3,1], baseFret: 1 },
    { name: "Bm",     type: "Minor",  frets: [-1,2,4,4,3,2], fingers: [0,1,3,3,2,1], baseFret: 1 },
    { name: "B7",     type: "7",      frets: [-1,2,1,2,0,2], fingers: [0,2,1,3,0,4], baseFret: 1 },
    { name: "Bmaj7",  type: "Maj7",   frets: [-1,2,4,3,4,2], fingers: [0,1,3,2,3,1], baseFret: 1 },
    { name: "Bm7",    type: "m7",     frets: [-1,2,0,2,0,2], fingers: [0,1,0,2,0,3], baseFret: 1 },
  ],
};

export const ROOT_NOTES = ["C", "D", "E", "F", "G", "A", "B"];

// ─── Ukulele tuning presets ───────────────────────────────────────────────────
export const UKULELE_TUNING_PRESETS = [
  { id: "uke-standard", name: "Standard (GCEA)", notes: [
    { note: "G", octave: 4 }, { note: "C", octave: 4 }, { note: "E", octave: 4 }, { note: "A", octave: 4 },
  ]},
  { id: "uke-lowg", name: "Low G", notes: [
    { note: "G", octave: 3 }, { note: "C", octave: 4 }, { note: "E", octave: 4 }, { note: "A", octave: 4 },
  ]},
  { id: "uke-d", name: "D Tuning (ADF#B)", notes: [
    { note: "A", octave: 4 }, { note: "D", octave: 4 }, { note: "F#", octave: 4 }, { note: "B", octave: 4 },
  ]},
  { id: "uke-baritone", name: "Baritone (DGBE)", notes: [
    { note: "D", octave: 3 }, { note: "G", octave: 3 }, { note: "B", octave: 3 }, { note: "E", octave: 4 },
  ]},
];

// ─── Ukulele chords ───────────────────────────────────────────────────────────
export const UKULELE_CHORDS = {
  C: [
    { name: "C",     type: "Major",  frets: [0,0,0,3], fingers: [0,0,0,3], baseFret: 1 },
    { name: "Cm",    type: "Minor",  frets: [0,3,3,3], fingers: [0,1,1,1], baseFret: 1 },
    { name: "C7",    type: "7",      frets: [0,0,0,1], fingers: [0,0,0,1], baseFret: 1 },
    { name: "Cmaj7", type: "Maj7",   frets: [0,0,0,2], fingers: [0,0,0,2], baseFret: 1 },
    { name: "Cm7",   type: "m7",     frets: [0,3,3,2], fingers: [0,1,1,2], baseFret: 1 },
  ],
  D: [
    { name: "D",     type: "Major",  frets: [2,2,2,0], fingers: [1,1,1,0], baseFret: 1 },
    { name: "Dm",    type: "Minor",  frets: [2,2,1,0], fingers: [2,3,1,0], baseFret: 1 },
    { name: "D7",    type: "7",      frets: [2,0,2,0], fingers: [1,0,2,0], baseFret: 1 },
    { name: "Dmaj7", type: "Maj7",   frets: [2,2,2,4], fingers: [1,1,1,4], baseFret: 1 },
    { name: "Dm7",   type: "m7",     frets: [2,2,1,3], fingers: [2,3,1,4], baseFret: 1 },
  ],
  E: [
    { name: "E",     type: "Major",  frets: [4,4,4,2], fingers: [1,1,1,2], baseFret: 1 },
    { name: "Em",    type: "Minor",  frets: [0,4,3,2], fingers: [0,3,2,1], baseFret: 1 },
    { name: "E7",    type: "7",      frets: [1,2,0,2], fingers: [1,2,0,3], baseFret: 1 },
    { name: "Em7",   type: "m7",     frets: [0,2,0,2], fingers: [0,1,0,2], baseFret: 1 },
  ],
  F: [
    { name: "F",     type: "Major",  frets: [2,0,1,0], fingers: [2,0,1,0], baseFret: 1 },
    { name: "Fm",    type: "Minor",  frets: [1,3,1,1], fingers: [1,3,1,1], baseFret: 1 },
    { name: "F7",    type: "7",      frets: [1,3,1,0], fingers: [1,3,1,0], baseFret: 1 },
    { name: "Fmaj7", type: "Maj7",   frets: [2,0,1,1], fingers: [2,0,1,1], baseFret: 1 },
    { name: "Fm7",   type: "m7",     frets: [1,3,1,3], fingers: [1,3,1,3], baseFret: 1 },
  ],
  G: [
    { name: "G",     type: "Major",  frets: [0,2,3,2], fingers: [0,1,3,2], baseFret: 1 },
    { name: "Gm",    type: "Minor",  frets: [0,2,3,1], fingers: [0,2,3,1], baseFret: 1 },
    { name: "G7",    type: "7",      frets: [0,2,1,2], fingers: [0,2,1,3], baseFret: 1 },
    { name: "Gmaj7", type: "Maj7",   frets: [0,2,2,2], fingers: [0,1,2,3], baseFret: 1 },
    { name: "Gm7",   type: "m7",     frets: [0,2,1,1], fingers: [0,2,1,1], baseFret: 1 },
  ],
  A: [
    { name: "A",     type: "Major",  frets: [2,1,0,0], fingers: [2,1,0,0], baseFret: 1 },
    { name: "Am",    type: "Minor",  frets: [2,0,0,0], fingers: [2,0,0,0], baseFret: 1 },
    { name: "A7",    type: "7",      frets: [0,1,0,0], fingers: [0,1,0,0], baseFret: 1 },
    { name: "Amaj7", type: "Maj7",   frets: [1,1,0,0], fingers: [1,2,0,0], baseFret: 1 },
    { name: "Am7",   type: "m7",     frets: [0,0,0,0], fingers: [0,0,0,0], baseFret: 1 },
  ],
  B: [
    { name: "B",     type: "Major",  frets: [4,3,2,2], fingers: [3,2,1,1], baseFret: 1 },
    { name: "Bm",    type: "Minor",  frets: [4,2,2,2], fingers: [3,1,1,1], baseFret: 1 },
    { name: "B7",    type: "7",      frets: [2,3,2,2], fingers: [1,3,2,1], baseFret: 1 },
  ],
};

// ─── Piano chords (generated from intervals) ─────────────────────────────────
// notes: array of note names using sharp notation, e.g. ["C","E","G"]
const PIANO_CHORD_FORMULAS = {
  "Major":  { suffix: "",      intervals: [0, 4, 7] },
  "Minor":  { suffix: "m",     intervals: [0, 3, 7] },
  "7":      { suffix: "7",     intervals: [0, 4, 7, 10] },
  "Maj7":   { suffix: "maj7",  intervals: [0, 4, 7, 11] },
  "m7":     { suffix: "m7",    intervals: [0, 3, 7, 10] },
  "sus4":   { suffix: "sus4",  intervals: [0, 5, 7] },
  "sus2":   { suffix: "sus2",  intervals: [0, 2, 7] },
  "dim":    { suffix: "dim",   intervals: [0, 3, 6] },
  "add9":   { suffix: "add9",  intervals: [0, 4, 7, 14] },
};

function generatePianoChords() {
  const chords = {};
  for (const root of ROOT_NOTES) {
    const rootIdx = NOTE_NAMES.indexOf(root);
    chords[root] = [];
    for (const [type, { suffix, intervals }] of Object.entries(PIANO_CHORD_FORMULAS)) {
      const notes = intervals.map(i => NOTE_NAMES[(rootIdx + i) % 12]);
      chords[root].push({ name: root + suffix, type, notes });
    }
  }
  return chords;
}

export const PIANO_CHORDS = generatePianoChords();

// ─── Piano keyboard layout helpers ────────────────────────────────────────────
// White keys in one octave (left to right)
export const PIANO_WHITE_KEYS = ["C", "D", "E", "F", "G", "A", "B"];
// Black keys: map from white key index to the black key that follows it
// After C(0)→C#, D(1)→D#, E(2)→none, F(3)→F#, G(4)→G#, A(5)→A#, B(6)→none
export const PIANO_BLACK_AFTER = { 0: "C#", 1: "D#", 3: "F#", 4: "G#", 5: "A#" };

// Normalize a note name to sharp notation (for matching on keyboard)
const FLAT_TO_SHARP = { Db: "C#", Eb: "D#", Gb: "F#", Ab: "G#", Bb: "A#" };
export function normalizeNote(note) {
  if (!note) return note;
  // Handle multi-character roots like "Bb", "Eb"
  const base = note.length > 1 && (note[1] === "b" || note[1] === "#") ? note.substring(0, 2) : note[0];
  const rest = note.length > 1 && (note[1] === "b" || note[1] === "#") ? note.substring(2) : note.substring(1);
  return (FLAT_TO_SHARP[base] || base) + rest;
}