// Sanity tests for the chord voicing engine in work/scriptura/chordData.js
import { getChordsForRoot, chordStringMidis, PIANO_CHORDS, NOTE_NAMES } from "../work/scriptura/chordData.js";

const checks = [
  ["guitar", "C", "Major", [3, 2, 0, 0, 0, 3]],   // curated
  ["guitar", "C#", "Major", [-1, 4, 6, 6, 6, 4]], // A-shape barre at 4
  ["guitar", "F#", "Minor", [2, 4, 4, 2, 2, 2]],  // Em-shape barre at 2
  ["guitar", "G#", "7", null],                    // just verify playable shape
  ["ukulele", "C", "Major", [0, 0, 0, 3]],        // curated
  ["ukulele", "D#", "Major", null],
];

let t0 = Date.now();
for (const [inst, root, type, expect] of checks) {
  const list = getChordsForRoot(root, inst);
  const c = list.find((x) => x.type === type);
  if (!c) { console.log(`FAIL ${inst} ${root}${type}: missing`); continue; }
  const ok = expect ? JSON.stringify(c.frets) === JSON.stringify(expect) : true;
  console.log(`${ok ? "OK  " : "DIFF"} ${inst} ${c.name.padEnd(6)} frets=${JSON.stringify(c.frets)} fingers=${JSON.stringify(c.fingers)} baseFret=${c.baseFret} midis=${JSON.stringify(chordStringMidis(c, inst))}${expect && !ok ? " expected " + JSON.stringify(expect) : ""}`);
}
// Full sweep: every root × every instrument, measure time + shape sanity
for (const inst of ["guitar", "ukulele"]) {
  let n = 0, bad = 0;
  const t = Date.now();
  for (let i = 0; i < 12; i++) {
    const root = NOTE_NAMES[i];
    const list = getChordsForRoot(root, inst);
    n += list.length;
    for (const c of list) {
      const fretted = c.frets.filter((f) => f > 0);
      const span = fretted.length ? Math.max(...fretted) - Math.min(...fretted) + 1 : 1;
      const distinct = new Set(fretted).size;
      if (distinct > 4 || span > 5 || c.frets.every((f) => f === -1)) bad++;
    }
  }
  console.log(`${inst}: ${n} chords, ${bad} bad shapes, ${Date.now() - t}ms total`);
}
console.log("piano roots:", Object.keys(PIANO_CHORDS).length, "types:", PIANO_CHORDS["C#"].length);
console.log("elapsed:", Date.now() - t0, "ms");
