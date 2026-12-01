// ─── Note frequencies and helpers ─────────────────────────────────────────────
export const NOTE_NAMES = ["C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B"];

// All 12 chromatic roots (sharp spelling — matches the transposer in SongLyricsView)
export const ALL_ROOTS = ["C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B"];

// Legacy export (natural roots) kept for compatibility
export const ROOT_NOTES = ["C", "D", "E", "F", "G", "A", "B"];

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

// MIDI → frequency
export function midiToFreq(midi, a4 = 440) {
  return a4 * Math.pow(2, (midi - 69) / 12);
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

// ─── Chord type formulas (used by the voicing engine and the piano library) ──
export const CHORD_TYPES = [
  { id: "Major",  suffix: "",     intervals: [0, 4, 7] },
  { id: "Minor",  suffix: "m",    intervals: [0, 3, 7] },
  { id: "7",      suffix: "7",    intervals: [0, 4, 7, 10] },
  { id: "Maj7",   suffix: "maj7", intervals: [0, 4, 7, 11] },
  { id: "m7",     suffix: "m7",   intervals: [0, 3, 7, 10] },
  { id: "sus4",   suffix: "sus4", intervals: [0, 5, 7] },
  { id: "sus2",   suffix: "sus2", intervals: [0, 2, 7] },
  { id: "dim",    suffix: "dim",  intervals: [0, 3, 6] },
  { id: "aug",    suffix: "aug",  intervals: [0, 4, 8] },
  { id: "6",      suffix: "6",    intervals: [0, 4, 7, 9] },
  { id: "m6",     suffix: "m6",   intervals: [0, 3, 7, 9] },
  { id: "add9",   suffix: "add9", intervals: [0, 4, 7, 2] },
  { id: "m7b5",   suffix: "m7b5", intervals: [0, 3, 6, 10] },
];

export function chordSuffix(typeId) {
  const t = CHORD_TYPES.find((t) => t.id === typeId);
  return t ? t.suffix : "";
}

// ─── Guitar chord library (hand-curated shapes; engine fills the rest) ───────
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

// ─── Ukulele chords (hand-curated) ────────────────────────────────────────────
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

// ─── Voicing engine ───────────────────────────────────────────────────────────
// Finds playable fretboard voicings for any root × chord type on any stringed
// tuning. Curated shapes above always win when available; the engine covers
// every sharp root and the remaining chord types so "all chords" truly exists.
const GUITAR_OPEN_MIDI = [40, 45, 50, 55, 59, 64]; // E2 A2 D3 G3 B3 E4 (standard)
const UKE_OPEN_MIDI = [67, 60, 64, 69];            // G4 C4 E4 A4 (standard, reentrant)

function voicingFromSearch(openMidi, rootPc, intervals) {
  const nStrings = openMidi.length;
  const maxFret = 16;
  const classMask = intervals.reduce((m, i) => m | (1 << ((rootPc + i) % 12)), 0);
  // Per string: bit of its open-note pitch class, and frets that give the root pc
  const pcBit = openMidi.map((m) => 1 << (m % 12));
  const rootFrets = openMidi.map((m) => {
    const out = [];
    const diff = ((rootPc - (m % 12)) % 12 + 12) % 12;
    for (let f = diff; f <= maxFret; f += 12) out.push(f);
    return out;
  });

  let best = null;

  for (let s = 1; s <= 12; s++) {
    // Anchor each candidate on a root position inside the fret window
    for (let ri = 0; ri < nStrings; ri++) {
      for (const rf of rootFrets[ri]) {
        if (rf !== 0 && (rf < s || rf > s + 4)) continue;
        const rootMidi = openMidi[ri] + rf;
        const frets = new Array(nStrings).fill(-1);
        frets[ri] = rf;
        const fretted = new Set(rf > 0 ? [rf] : []);
        // The anchor note's pitch class is rootPc by construction — start there.
        let covered = 1 << rootPc;

        const rec = (str, sounding) => {
          if (str === nStrings) {
            if (sounding < 3 || covered !== classMask || fretted.size > 4) return;
            let score = 0, innerMutes = 0, seenPlayed = false;
            let maxF = 0, minF = maxFret;
            for (let i = 0; i < nStrings; i++) {
              const f = frets[i];
              if (f === 0) score += 3;
              if (f > 0) { maxF = Math.max(maxF, f); minF = Math.min(minF, f); }
              if (f >= 0) seenPlayed = true;
              else if (seenPlayed) innerMutes += 1;
            }
            const span = fretted.size ? maxF - minF + 1 : 1;
            score -= fretted.size * 1.2 + maxF * 0.35 + span * 0.6 + innerMutes * 5 + s * 0.15;
            score += sounding * 0.5;
            if (s === 1) score += 2;
            if (!best || score > best.score) best = { frets: [...frets], score };
            return;
          }
          if (str === ri) { rec(str + 1, sounding + 1); return; }
          const remaining = nStrings - str;
          if ((classMask & ~covered) && popcount(classMask & ~covered) > remaining) return;

          // mute
          frets[str] = -1;
          rec(str + 1, sounding);
          // open (must not sound below the root)
          if (openMidi[str] >= rootMidi) {
            frets[str] = 0;
            const added0 = !(covered & pcBit[str]);
            covered |= pcBit[str];
            rec(str + 1, sounding + 1);
            if (added0) covered &= ~pcBit[str];
          }
          // frets s..s+4 (must not sound below the root)
          const from = Math.max(s, rootMidi - openMidi[str]);
          for (let f = from; f <= s + 4 && f <= maxFret; f++) {
            frets[str] = f;
            const bit = 1 << ((openMidi[str] + f) % 12);
            const isNewFret = !fretted.has(f);
            if (isNewFret) fretted.add(f);
            if (fretted.size <= 4) {
              const had = covered;
              covered |= bit;
              rec(str + 1, sounding + 1);
              covered = had;
            }
            if (isNewFret) fretted.delete(f);
          }
          frets[str] = -1;
        };
        rec(0, 0);
        if (best && s > 4 && best.frets.some((f) => f > 0 && f >= s - 1)) break;
      }
      if (best && s > 4) break;
    }
  }
  if (!best) return null;

  // Assign finger numbers: distinct fretted frets ascending → 1..4 (barre shares)
  const frettedArr = best.frets.filter((f) => f > 0);
  const distinct = [...new Set(frettedArr)].sort((a, b) => a - b);
  const fingers = best.frets.map((f) => (f > 0 ? distinct.indexOf(f) + 1 : 0));
  // Diagram window: keep baseFret 1 while everything fits in frets 1–5,
  // otherwise shift the window so every dot is visible (span ≤ 5 guaranteed).
  const baseFret = frettedArr.length && Math.max(...frettedArr) > 5 ? Math.min(...frettedArr) : 1;
  return { frets: best.frets, fingers, baseFret };
}

function popcount(x) {
  let c = 0;
  while (x) { x &= x - 1; c++; }
  return c;
}

// Cache so shapes are computed once per (instrument, root)
const voicingCache = new Map();

export function getChordsForRoot(root, instrument = "guitar") {
  const key = `${instrument}:${root}`;
  if (voicingCache.has(key)) return voicingCache.get(key);

  const rootPc = NOTE_NAMES.indexOf(root);
  const curated = instrument === "guitar" ? CHORDS[root] : instrument === "ukulele" ? UKULELE_CHORDS[root] : null;
  const openMidi = instrument === "guitar" ? GUITAR_OPEN_MIDI : UKE_OPEN_MIDI;

  const list = CHORD_TYPES.map(({ id, suffix, intervals }) => {
    const name = `${root}${suffix}`;
    if (curated) {
      const c = curated.find((c) => c.type === id);
      if (c) return { ...c, name };
    }
    if (instrument === "piano") return null;
    const v = voicingFromSearch(openMidi, rootPc, intervals);
    if (!v) return null;
    return { name, type: id, frets: v.frets, fingers: v.fingers, baseFret: v.baseFret };
  }).filter(Boolean);

  voicingCache.set(key, list);
  return list;
}

// Sounding string MIDI notes for audio playback (guitar/ukulele)
export function chordStringMidis(chord, instrument = "guitar") {
  const openMidi = instrument === "guitar" ? GUITAR_OPEN_MIDI : UKE_OPEN_MIDI;
  return openMidi.map((m, i) => (chord.frets && chord.frets[i] >= 0 ? m + chord.frets[i] : null));
}

// Unique chord tones as note names (for display)
export function chordToneNames(root, typeId) {
  const t = CHORD_TYPES.find((t) => t.id === typeId);
  const rootPc = NOTE_NAMES.indexOf(root);
  if (!t || rootPc < 0) return [];
  return t.intervals.map((i) => NOTE_NAMES[(rootPc + i) % 12]);
}

// ─── Piano chords (generated from intervals, all 12 roots × all types) ───────
function generatePianoChords() {
  const chords = {};
  for (const root of ALL_ROOTS) {
    const rootIdx = NOTE_NAMES.indexOf(root);
    chords[root] = CHORD_TYPES.map(({ id, suffix, intervals }) => ({
      name: root + suffix,
      type: id,
      notes: intervals.map((i) => NOTE_NAMES[(rootIdx + i) % 12]),
      midis: intervals.map((i) => 60 + ((rootIdx + i) % 12) + (i >= 12 ? 12 : 0)),
    }));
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
