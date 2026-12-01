// Tuner data ported from the upgraded web version (scriptura-web).
// 11 instruments, per-instrument headstock + peg/pill layout, and the full
// "Select tuning" family browser with real concert pitches.

export const TUNER_INSTR = {
  guitar6:  { name: "Guitar 6-string",  head: "acoustic",  pegs: { left: 3, right: 3 }, pills: { left: [3, 4, 5],        right: [2, 1, 0] } },
  guitar7:  { name: "Guitar 7-string",  head: "electric7", pegs: { left: 4, right: 3 }, pills: { left: [3, 2, 1, 0],    right: [4, 5, 6] } },
  guitar12: { name: "Guitar 12-string", head: "black12",   pegs: { left: 6, right: 6 }, pills: { left: [4, 5, 2, 3, 0, 1], right: [6, 7, 8, 9, 10, 11] } },
  bass4:    { name: "Bass 4-string",    head: "jbass",     pegs: { left: 4, right: 0 }, pills: { left: [1, 0],          right: [2, 3] } },
  bass5:    { name: "Bass 5-string",    head: "modern5",   pegs: { left: 3, right: 2 }, pills: { left: [2, 1, 0],       right: [3, 4] } },
  uke:      { name: "Ukulele",          head: "ukulele",   pegs: { left: 2, right: 2 }, pills: { left: [1, 0],          right: [2, 3] } },
  violin:   { name: "Violin",           head: "violin",    pegs: { left: 2, right: 2 }, pills: { left: [0, 1],          right: [2, 3] } },
  cello:    { name: "Cello",            head: "violin",    pegs: { left: 2, right: 2 }, pills: { left: [0, 1],          right: [2, 3] } },
  mandolin: { name: "Mandolin",         head: "mandolin",  pegs: { left: 2, right: 2 }, pills: { left: [0, 1],          right: [2, 3] } },
  banjo:    { name: "Banjo",            head: "banjo",     pegs: { left: 4, right: 1 }, pills: { left: [3, 2, 1, 0],    right: [4] } },
  chromatic: { name: "Chromatic tuner", head: "none",      pegs: { left: 0, right: 0 }, pills: { left: [],              right: [] } },
};

export const TUNING_FAMILIES = [
  { key: "guitar", label: "Guitar", hex: "G", heads: [
    { fam: "Guitar 6-string", inst: "guitar6", tunings: [
      { id: "g6std",    name: "Standard",        notes: ["E2", "A2", "D3", "G3", "B3", "E4"] },
      { id: "g6dropd",  name: "Drop D",          notes: ["D2", "A2", "D3", "G3", "B3", "E4"] },
      { id: "g6openg",  name: "Open G",          notes: ["D2", "G2", "D3", "G3", "B3", "D4"] },
      { id: "g6dadgad", name: "DADGAD",          notes: ["D2", "A2", "D3", "G3", "A3", "D4"] },
      { id: "g6half",   name: "Half step down",  notes: ["D#2", "G#2", "C#3", "F#3", "A#3", "D#4"] }] },
    { fam: "Guitar 7-string", inst: "guitar7", tunings: [
      { id: "g7std",    name: "Standard",        notes: ["B1", "E2", "A2", "D3", "G3", "B3", "E4"] },
      { id: "g7dropa",  name: "Drop A",          notes: ["A1", "E2", "A2", "D3", "G3", "B3", "E4"] }] },
    { fam: "Guitar 12-string", inst: "guitar12", tunings: [
      { id: "g12std",   name: "Standard",        notes: ["E2", "E3", "A2", "A3", "D3", "D4", "G3", "G4", "B3", "B3", "E4", "E4"] }] }] },
  { key: "bass", label: "Bass", hex: "B", heads: [
    { fam: "Bass 4-string", inst: "bass4", tunings: [
      { id: "b4std",    name: "Standard",        notes: ["E1", "A1", "D2", "G2"] },
      { id: "b4dropd",  name: "Drop D",          notes: ["D1", "A1", "D2", "G2"] }] },
    { fam: "Bass 5-string", inst: "bass5", tunings: [
      { id: "b5std",    name: "Standard",        notes: ["B0", "E1", "A1", "D2", "G2"] }] }] },
  { key: "uke", label: "Ukulele", hex: "U", heads: [
    { fam: "Ukulele", inst: "uke", tunings: [
      { id: "ukestd",   name: "Standard",        notes: ["G4", "C4", "E4", "A4"] },
      { id: "ukebari",  name: "Baritone",        notes: ["D3", "G3", "B3", "E4"] }] }] },
  { key: "violin", label: "Violin family", hex: "V", heads: [
    { fam: "Violin", inst: "violin", tunings: [{ id: "vstd", name: "Standard", notes: ["G3", "D4", "A4", "E5"] }] },
    { fam: "Cello",  inst: "cello",  tunings: [{ id: "cstd", name: "Standard", notes: ["C2", "G2", "D3", "A3"] }] }] },
  { key: "mandolin", label: "Mandolin", hex: "M", heads: [
    { fam: "Mandolin", inst: "mandolin", tunings: [{ id: "mstd", name: "Standard", notes: ["G3", "D4", "A4", "E5"] }] }] },
  { key: "banjo", label: "Banjo", hex: "B", heads: [
    { fam: "Banjo 5-string", inst: "banjo", tunings: [{ id: "bnstd", name: "Open G", notes: ["D3", "G3", "B3", "D4", "G4"] }] }] },
  { key: "chromatic", label: "Chromatic tuner", hex: "C", heads: [
    { fam: "Chromatic tuner", inst: "chromatic", tunings: [{ id: "chrstd", name: "Chromatic", notes: ["C3", "C#3", "D3", "D#3", "E3", "F3", "F#3", "G3", "G#3", "A3", "A#3", "B3", "C4", "C#4", "D4", "D#4", "E4", "F4", "F#4", "G4", "G#4", "A4", "A#4", "B4"] }] }] },
];

// "C#3" -> { note: "C#", octave: 3 }  (also accepts flat spellings by identity)
export function splitNote(n) {
  const m = /^([A-G][#b]?)(-?\d)$/.exec(n);
  return m ? { note: m[1], octave: Number(m[2]) } : { note: n, octave: 4 };
}

// Pretty print a note for pills/readouts: C#3 -> "C♯3"
export const prettyNote = (n) => (n || "").replace("#", "♯");

// First tuning of an instrument (its factory default)
export function defaultTuning(instKey) {
  for (const f of TUNING_FAMILIES) {
    for (const h of f.heads) {
      if (h.inst === instKey) return h.tunings[0];
    }
  }
  return TUNING_FAMILIES[0].heads[0].tunings[0];
}

// Map the Music Tools header instrument (guitar|ukulele|piano) to a tuner key
export const HEADER_TO_INST = { guitar: "guitar6", ukulele: "uke", piano: "chromatic" };
