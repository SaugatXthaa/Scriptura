// Debug: replicate voicingFromSearch on guitar C# major and trace why it fails
const openMidi = [40, 45, 50, 55, 59, 64];
const rootPc = 1;
const intervals = [0, 4, 7];
const maxFret = 16;
const classMask = intervals.reduce((m, i) => m | (1 << ((rootPc + i) % 12)), 0);
console.log("classMask bits:", [1, 5, 8], "mask=", classMask.toString(2));
const pcBit = openMidi.map((m) => 1 << (m % 12));
const rootFrets = openMidi.map((m) => {
  const out = [];
  const diff = ((rootPc - (m % 12)) % 12 + 12) % 12;
  for (let f = diff; f <= maxFret; f += 12) out.push(f);
  return out;
});
console.log("rootFrets per string:", rootFrets);

function popcount(x) { let c = 0; while (x) { x &= x - 1; c++; } return c; }

let found = [];
for (let s = 1; s <= 12; s++) {
  for (let ri = 0; ri < openMidi.length; ri++) {
    for (const rf of rootFrets[ri]) {
      if (rf !== 0 && (rf < s || rf > s + 4)) continue;
      const rootMidi = openMidi[ri] + rf;
      const frets = new Array(6).fill(-1);
      frets[ri] = rf;
      const fretted = new Set(rf > 0 ? [rf] : []);
      let covered = pcBit[ri];
      const rec = (str, sounding) => {
        if (str === 6) {
          if (sounding < 3 || covered !== classMask || fretted.size > 4) return;
          found.push({ s, ri, rf, frets: [...frets] });
          return;
        }
        if (str === ri) { rec(str + 1, sounding + 1); return; }
        const remaining = 6 - str;
        if ((classMask & ~covered) && popcount(classMask & ~covered) > remaining) return;
        frets[str] = -1;
        rec(str + 1, sounding);
        if (openMidi[str] >= rootMidi) {
          frets[str] = 0;
          const added0 = !(covered & pcBit[str]);
          covered |= pcBit[str];
          rec(str + 1, sounding + 1);
          if (added0) covered &= ~pcBit[str];
        }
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
    }
  }
}
console.log("total valid voicings found:", found.length);
console.log("first few:", found.slice(0, 8).map(f => `s=${f.s} frets=${JSON.stringify(f.frets)}`));
