// GuitarTuna-style multi-position chord engine + diagram renderer.
// Searches every neck position (window [s, s+4]) for shapes whose sounding
// pitch classes exactly cover the chord-tone mask, ≤4 fingers, preferring
// compact low shapes. Audio stays fret-accurate: each string sounds its own
// fretted pitch (chordStringMidis from chordData).
import { NOTE_NAMES } from "@/lib/chordData";
import { getChordsForRoot, chordStringMidis } from "@/lib/chordData";

export const CHORD_TYPE_LIST = [
  { id: "major", suffix: "",     label: "major",  intervals: [0, 4, 7] },
  { id: "minor", suffix: "m",    label: "minor",  intervals: [0, 3, 7] },
  { id: "5",     suffix: "5",    label: "5",      intervals: [0, 7] },
  { id: "7",     suffix: "7",    label: "7",      intervals: [0, 4, 7, 10] },
  { id: "maj7",  suffix: "maj7", label: "maj7",   intervals: [0, 4, 7, 11] },
  { id: "m7",    suffix: "m7",   label: "m7",     intervals: [0, 3, 7, 10] },
  { id: "sus4",  suffix: "sus4", label: "sus4",   intervals: [0, 5, 7] },
  { id: "sus2",  suffix: "sus2", label: "sus2",   intervals: [0, 2, 7] },
  { id: "dim",   suffix: "dim",  label: "dim",    intervals: [0, 3, 6] },
  { id: "aug",   suffix: "aug",  label: "aug",    intervals: [0, 4, 8] },
  { id: "6",     suffix: "6",    label: "6",      intervals: [0, 4, 7, 9] },
  { id: "m6",    suffix: "m6",   label: "m6",     intervals: [0, 3, 7, 9] },
  { id: "add9",  suffix: "add9", label: "add9",   intervals: [0, 4, 7, 2] },
  { id: "m7b5",  suffix: "m7b5", label: "m7b5",   intervals: [0, 3, 6, 10] },
];

export const CHORD_INSTRUMENTS = {
  guitar:  { label: "Guitar",  open: [40, 45, 50, 55, 59, 64] },
  ukulele: { label: "Ukulele", open: [69, 64, 60, 67] },
  bass:    { label: "Bass",    open: [28, 33, 38, 43] },
  piano:   { label: "Piano",   open: null },
};

const FLAT_TO_SHARP = { Db: "C#", Eb: "D#", Gb: "F#", Ab: "G#", Bb: "A#" };
export const FINGER_COLORS = ["#4aa8e8", "#f5993d", "#c94ff0", "#3ddc84"];

/* finger assignment: lowest fret = 1 (barre if ≥2 strings), then 2,3,4 */
function assignFingers(frets) {
  const byF = {};
  frets.forEach((f, i) => { if (f > 0) (byF[f] = byF[f] || []).push(i); });
  const distinct = Object.keys(byF).map(Number).sort((a, b) => a - b);
  const fingers = new Array(frets.length).fill(0);
  distinct.forEach((f, gi) => {
    const fing = (byF[f].length >= 2 && gi === 0 && distinct.length > 1) ? 1 : Math.min(4, gi + 1);
    byF[f].forEach((i) => { fingers[i] = fing; });
  });
  const barre = distinct.length > 1 && byF[distinct[0]].length >= 2 ? distinct[0] : null;
  return { fingers, barre };
}

const voiceCache = new Map();

// All playable positions of one chord, best first. Piano gets two exact
// MIDI voicings (root position + first inversion).
export function allVoicings(instId, root, typeId, maxResults = 7) {
  const key = `${instId}:${root}:${typeId}`;
  if (voiceCache.has(key)) return voiceCache.get(key);
  const t = CHORD_TYPE_LIST.find((x) => x.id === typeId) || CHORD_TYPE_LIST[0];
  const open = CHORD_INSTRUMENTS[instId]?.open;
  const rootPc = NOTE_NAMES.indexOf(FLAT_TO_SHARP[root] || root);
  let out = [];

  if (!open) {
    // Piano: root position + 1st + 2nd inversion — exact MIDI voicings.
    // Rotations keep EVERY chord tone; each voicing is octave-folded as a whole
    // chord (never per-note) into the C3..C5 display range so inversions stay
    // distinct and no chord tone is ever dropped or doubled.
    const shiftFit = (arr) => {
      let a = [...arr].sort((x, y) => x - y);
      let guard = 0;
      while (Math.max(...a) > 72 && guard++ < 4) a = a.map((m) => m - 12);
      while (Math.min(...a) < 48 && guard++ < 6) a = a.map((m) => m + 12);
      return a;
    };
    const ivs = [...t.intervals].sort((a, b) => a - b);
    const rootPos = shiftFit(ivs.map((i) => 60 + rootPc + i));
    const rot = (a, k) => [...a.slice(k), ...a.slice(0, k).map((m) => m + 12)];
    const inv1 = shiftFit(rot(rootPos, 1));
    const inv2 = shiftFit(rot(rootPos, 2));
    out = [];
    const seenV = new Set();
    [["Root position", rootPos], ["1st inversion", inv1], ["2nd inversion", inv2]].forEach(([nm, arr]) => {
      const k = arr.join(",");
      if (seenV.has(k)) return;
      seenV.add(k);
      out.push({ piano: { midis: arr }, frets: [], fingers: [], baseFret: 1, rootPc, intervals: t.intervals, posName: nm });
    });
    voiceCache.set(key, out);
    return out;
  }

  const n = open.length;
  const maxFret = 16;
  const mask = t.intervals.reduce((m, i) => m | (1 << ((rootPc + i) % 12)), 0);
  const pcBit = open.map((m) => 1 << (m % 12));
  const minTones = Math.max(3, Math.min(4, t.intervals.length));
  const results = [];

  // DFS over strings: each is muted, open, or inside the [s, s+4] window.
  const dfs = (s, str, frets, covered, fretted, lo, hi, muted) => {
    if (results.length > 900) return;
    if (str === n) {
      if (covered !== mask) return;
      const sounding = frets.filter((f) => f >= 0).length;
      if (sounding < minTones || fretted.size > 4) return;
      if (frets[0] < 0) return; // lowest string must sound
      let score = s * 10 + muted * 9 + (hi - lo);
      results.push({ frets: [...frets], score, s });
      return;
    }
    // muted (only from string 1 upward — bass strings stay alive)
    if (str > 0 && n - str >= 1) dfs(s, str + 1, frets, covered, fretted, lo, hi, muted + 1);
    // open string (always allowed)
    {
      const nf = [...frets]; nf[str] = 0;
      dfs(s, str + 1, nf, covered | pcBit[str], fretted, lo, hi, muted);
    }
    // fretted inside the window
    for (let f = s; f <= s + 4 && f <= maxFret; f++) {
      const bit = 1 << ((open[str] + f) % 12);
      const gained = (covered & bit) !== bit;
      // skip useless additions once coverage is complete
      if (covered === mask && !gained) continue;
      const nf = [...frets]; nf[str] = f;
      const nft = new Set(fretted); nft.add(f);
      if (nft.size > 4) continue;
      dfs(s, str + 1, nf, covered | bit, nft, Math.min(lo, f), Math.max(hi, f), muted);
    }
  };

  for (let s = 1; s <= 12 && results.length < maxResults * 4; s++) {
    // root string: any string that can carry the root pitch class
    for (let ri = 0; ri < n; ri++) {
      const diff = ((rootPc - (open[ri] % 12)) % 12 + 12) % 12;
      const cands = [];
      if (diff === 0) cands.push(0); // open root
      for (let rf = Math.max(diff, s); rf <= Math.min(s + 4, maxFret); rf += 12) {
        if (rf > 0 && rf >= s) cands.push(rf);
      }
      cands.forEach((rf) => {
        const frets = new Array(n).fill(-1);
        frets[ri] = rf;
        dfs(s, 0, frets, 1 << rootPc, new Set(rf > 0 ? [rf] : []), rf || s, rf || s, 0);
      });
    }
  }

  // dedupe + score + fingers
  const seen = new Set();
  out = results
    .filter((r) => {
      const k = r.frets.join(",");
      if (seen.has(k)) return false;
      seen.add(k);
      return true;
    })
    .sort((a, b) => a.score - b.score)
    .slice(0, maxResults)
    .map((r) => {
      const { fingers, barre } = assignFingers(r.frets);
      return { frets: r.frets, fingers, barre, baseFret: 1, rootPc, intervals: t.intervals };
    });

  if (!out.length) {
    // fall back to the curated/common shape
    const curated = getChordsForRoot(root, instId === "bass" ? "guitar" : instId)
      .find((c) => c.type?.toLowerCase?.() === typeId || c.name?.endsWith(CHORD_TYPE_LIST.find((x) => x.id === typeId)?.suffix || ""));
    if (curated?.frets) {
      const { fingers, barre } = assignFingers(curated.frets);
      out = [{ frets: curated.frets, fingers, barre, baseFret: curated.baseFret || 1, rootPc, intervals: t.intervals }];
    }
  }
  voiceCache.set(key, out);
  return out;
}

// Sounding MIDI per string (fret-accurate). Piano voicings use v.piano.midis.
export function voicingMidis(v, instId) {
  if (v.piano) return v.piano.midis;
  const open = CHORD_INSTRUMENTS[instId]?.open;
  if (!open) return [];
  return open.map((m, i) => (v.frets && v.frets[i] >= 0 ? m + v.frets[i] : null)).filter((m) => m !== null);
}

/* GT-style diagram: rounded frame, red nut at baseFret, orange barre pill,
   colored finger dots, fret numbers on the left, ✕/○ markers above. */
export function gtChordSVG(v, instId, { width = 210 } = {}) {
  const nStrings = CHORD_INSTRUMENTS[instId]?.open?.length || 6;
  const frets = v.frets || [];
  if (v.piano || !frets.length) return "";
  const positive = frets.filter((f) => f > 0);
  if (!positive.length) return "";
  const minF = Math.min(...positive);
  const maxF = Math.max(...positive);
  const span = 4;
  const base = maxF <= span ? 1 : minF;
  const rows = span + 1;
  const W = width, H = width * 1.18;
  const padL = 34, padR = 12, padT = 26, padB = 14;
  const w = W - padL - padR, h = H - padT - padB;
  const sx = (i) => padL + (w * i) / (nStrings - 1);
  const sy = (r) => padT + (h * r) / rows;
  const fretLabel = (r) => base + r - 1;
  const showNums = base > 1;
  let s = `<svg viewBox="0 0 ${W} ${H}" style="width:100%;max-width:${W}px;display:block">`;
  // strings (vertical) — thick low to thin high is a nice touch; keep uniform
  for (let i = 0; i < nStrings; i++) {
    s += `<line x1="${sx(i)}" y1="${padT}" x2="${sx(i)}" y2="${padT + h}" stroke="#c9d2dc" stroke-width="${i === 0 ? 3.4 : 2.2}"/>`;
  }
  // frets (horizontal) — nut red at base 1, otherwise gray
  for (let r = 0; r <= rows; r++) {
    const isNut = base === 1 && r === 0;
    s += `<line x1="${padL - (isNut ? 6 : 0)}" y1="${sy(r)}" x2="${sx(nStrings - 1) + (isNut ? 6 : 0)}" y2="${sy(r)}" stroke="${isNut ? "#8a3b2f" : "#c9d2dc"}" stroke-width="${isNut ? 7 : 2.2}"/>`;
  }
  // fret labels
  for (let r = 1; r <= rows; r++) {
    if (!showNums && r === 1) continue;
    s += `<text x="${padL - 10}" y="${sy(r - 0.5) + 4}" font-size="12" fill="#8a94a0" text-anchor="end" font-family="Georgia,serif">${fretLabel(r)}</text>`;
  }
  // markers above: ✕ muted, ○ open
  frets.forEach((f, i) => {
    const x = sx(i);
    if (f < 0) s += `<text x="${x}" y="${padT - 9}" font-size="13" fill="#8a94a0" text-anchor="middle">✕</text>`;
    else if (f === 0) s += `<circle cx="${x}" cy="${padT - 13}" r="5" fill="none" stroke="#8a94a0" stroke-width="1.8"/>`;
  });
  // barre pill
  if (v.barre) {
    const rIdx = v.barre - base + 1;
    if (rIdx >= 0 && rIdx <= span) {
      const first = frets.findIndex((f) => f === v.barre);
      const last = frets.reduce((acc, f, i) => (f === v.barre ? i : acc), first);
      const y = sy(rIdx);
      s += `<rect x="${sx(first) - 9}" y="${y - 7.5}" width="${sx(last) - sx(first) + 18}" height="15" rx="7.5" fill="#f5993d"/>`;
    }
  }
  // finger dots
  frets.forEach((f, i) => {
    if (f <= 0) return;
    if (v.barre && f === v.barre) return; // covered by the pill
    const rIdx = f - base + 1;
    if (rIdx < 0 || rIdx > span) return;
    const col = FINGER_COLORS[(v.fingers?.[i] || 1) - 1] || FINGER_COLORS[0];
    s += `<circle cx="${sx(i)}" cy="${sy(rIdx - 0.5)}" r="10" fill="${col}"/>`;
    if (v.fingers?.[i]) {
      s += `<text x="${sx(i)}" y="${sy(rIdx - 0.5) + 3.6}" font-size="10.5" font-weight="700" fill="#fff" text-anchor="middle">${v.fingers[i]}</text>`;
    }
  });
  s += `</svg>`;
  return s;
}

// Simple exact-pitch piano diagram (C3..C5, 15 white keys) with highlighted,
// labelled keys (same-to-same with the web library: note names on every
// highlighted key; the C5 top key renders so inversions never lose a note)
export function pianoSVG(midis, { width = 230 } = {}) {
  const WHITE = ["C", "D", "E", "F", "G", "A", "B"];
  const SEMI = { C: 0, D: 2, E: 4, F: 5, G: 7, A: 9, B: 11 }; // semitone offset per white key
  const BLACK_AFTER = { C: "C#", D: "D#", F: "F#", G: "G#", A: "A#" };
  const NN = ["C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B"];
  const set = new Set(midis || []);
  const keyW = width / 15;
  const whiteH = keyW * 4.6, blackH = whiteH * 0.62;
  let s = `<svg viewBox="0 0 ${width} ${whiteH + 8}" style="width:100%;max-width:${width}px;display:block">`;
  const blacks = [];
  for (let k = 0; k < 15; k++) {
    const name = WHITE[k % 7];
    const oct = 3 + Math.floor(k / 7);
    const midi = (oct + 1) * 12 + SEMI[name];
    const x = k * keyW;
    const on = set.has(midi);
    s += `<rect x="${x}" y="4" width="${keyW - 1}" height="${whiteH}" rx="2.5" fill="${on ? "#22c55e" : "#eef2f6"}" stroke="#9aa6b2"/>`;
    if (on) s += `<text x="${x + keyW / 2}" y="${whiteH - 8}" font-size="10.5" fill="#064e3b" text-anchor="middle" font-weight="800">${NN[midi % 12]}</text>`;
    if (BLACK_AFTER[name]) {
      const bOn = set.has(midi + 1);
      let b = `<rect x="${x + keyW * 0.62}" y="4" width="${keyW * 0.7}" height="${blackH}" rx="2" fill="${bOn ? "#22c55e" : "#1c2733"}" stroke="#9aa6b2"/>`;
      if (bOn) b += `<text x="${x + keyW * 0.62 + keyW * 0.35}" y="${blackH - 5}" font-size="8.5" fill="#eafff2" text-anchor="middle" font-weight="800">${NN[(midi + 1) % 12]}</text>`;
      blacks.push(b);
    }
  }
  s += blacks.join("") + `</svg>`;
  return s;
}
