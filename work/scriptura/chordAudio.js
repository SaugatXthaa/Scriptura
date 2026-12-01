// ─── Shared Web-Audio playback for chords and reference tones ────────────────
// Everything is synthesized in the browser (Karplus–Strong plucked strings for
// guitar/ukulele, additive voices for piano) — no audio files, no network.

let sharedCtx = null;
function getCtx() {
  if (!sharedCtx) sharedCtx = new (window.AudioContext || window.webkitAudioContext)();
  if (sharedCtx.state === "suspended") sharedCtx.resume();
  return sharedCtx;
}

export function midiToFreq(midi) {
  return 440 * Math.pow(2, (midi - 69) / 12);
}

// Karplus–Strong plucked string rendered offline into an AudioBuffer.
// brightness controls sustain (closer to 1 rings longer).
function pluckBuffer(ctx, freq, dur = 2.2, brightness = 0.996) {
  const sr = ctx.sampleRate;
  const n = Math.max(2, Math.round(sr / freq));
  const len = Math.floor(sr * dur);
  const buf = ctx.createBuffer(1, len, sr);
  const out = buf.getChannelData(0);
  const ring = new Float32Array(n);
  for (let i = 0; i < n; i++) ring[i] = Math.random() * 2 - 1;
  let prev = 0;
  const fadeLen = Math.floor(sr * 0.2);
  for (let i = 0; i < len; i++) {
    const cur = ring[i % n];
    const nxt = brightness * 0.5 * (cur + prev);
    let s = cur;
    if (i > len - fadeLen) s *= Math.max(0, (len - i) / fadeLen); // fade tail
    if (i < 200) s *= i / 200; // soften attack
    out[i] = s;
    ring[i % n] = nxt;
    prev = cur;
  }
  return buf;
}

// Stop whatever is currently ringing, with a short release so chords never
// stack into mush when the user taps around the library.
let current = null;
function stopCurrent(ctx) {
  if (!current) return;
  const { master, sources } = current;
  const t = ctx.currentTime;
  try {
    master.gain.cancelScheduledValues(t);
    master.gain.setValueAtTime(master.gain.value, t);
    master.gain.linearRampToValueAtTime(0, t + 0.08);
  } catch (e) { /* ignore */ }
  sources.forEach((s) => { try { s.stop(t + 0.12); } catch (e) { /* ignore */ } });
  current = null;
}

// Plucked-string chord (guitar / ukulele). midis: per-string MIDI or null.
export function playPlucked(midis, { arpeggio = false, strumDelay = 0.025, dur = 2.4 } = {}) {
  const ctx = getCtx();
  stopCurrent(ctx);
  const notes = (midis || []).filter((m) => m !== null && m !== undefined);
  if (!notes.length) return;

  const master = ctx.createGain();
  master.gain.value = 0.85;
  master.connect(ctx.destination);

  const sources = [];
  const delay = arpeggio ? 0.21 : strumDelay;
  notes.forEach((m, i) => {
    const src = ctx.createBufferSource();
    src.buffer = pluckBuffer(ctx, midiToFreq(m), dur);
    const g = ctx.createGain();
    // strings struck later in a strum sound slightly softer (realistic sweep)
    g.gain.value = (0.35 - i * 0.02) / Math.sqrt(notes.length);
    src.connect(g);
    g.connect(master);
    src.start(ctx.currentTime + i * delay);
    sources.push(src);
  });
  current = { master, sources };
}

// Piano chord: additive voice with inharmonic partials and exponential decay.
export function playPianoChord(midis, { arpeggio = false } = {}) {
  const ctx = getCtx();
  stopCurrent(ctx);
  const notes = (midis || []).filter((m) => m !== null && m !== undefined);
  if (!notes.length) return;

  const master = ctx.createGain();
  master.gain.value = 0.75;
  master.connect(ctx.destination);

  const sources = [];
  const delay = arpeggio ? 0.16 : 0.012;
  notes.forEach((m, i) => {
    const freq = midiToFreq(m);
    const t0 = ctx.currentTime + i * delay;
    const g = ctx.createGain();
    g.gain.setValueAtTime(0.0001, t0);
    g.gain.exponentialRampToValueAtTime(0.55 / notes.length, t0 + 0.015);
    g.gain.exponentialRampToValueAtTime(0.0001, t0 + 3.0);
    g.connect(master);
    const partials = [[1, 1.0], [2, 0.32], [3, 0.14], [4.01, 0.05]];
    partials.forEach(([ratio, amp]) => {
      const o = ctx.createOscillator();
      o.type = "sine";
      o.frequency.value = freq * ratio;
      const pg = ctx.createGain();
      pg.gain.value = amp;
      o.connect(pg);
      pg.connect(g);
      o.start(t0);
      o.stop(t0 + 3.1);
      sources.push(o);
    });
  });
  current = { master, sources };
}

// Single reference tone (tuning fork style) — used by the tuner views.
export function playReferenceTone(freq, seconds = 1.8) {
  const ctx = getCtx();
  const o = ctx.createOscillator();
  const o2 = ctx.createOscillator();
  const g = ctx.createGain();
  o.type = "sine";
  o2.type = "sine";
  o.frequency.value = freq;
  o2.frequency.value = freq * 2; // soft octave for clarity
  const g2 = ctx.createGain();
  g2.gain.value = 0.18;
  const t = ctx.currentTime;
  g.gain.setValueAtTime(0, t);
  g.gain.linearRampToValueAtTime(0.35, t + 0.02);
  g.gain.linearRampToValueAtTime(0.0001, t + seconds);
  o.connect(g);
  o2.connect(g2);
  g2.connect(g);
  g.connect(ctx.destination);
  o.start(t);
  o2.start(t);
  o.stop(t + seconds + 0.05);
  o2.stop(t + seconds + 0.05);
}
