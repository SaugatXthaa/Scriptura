import { useState, useRef, useEffect, useCallback } from "react";
import { cn } from "@/lib/utils";

/* MetroPulse-style metronome ("Warm Modern"): espresso-dark panel, orange
   accents, a circular pendulum dial with beat dots, click sound options with
   a simple EQ, time-signature chips, BPM −/+ flanking a big serif readout,
   presets, slider and tap tempo. Everything fits one screen — no scrolling.
   Audio: drift-free lookahead scheduler on the AudioContext clock. */

const SOUNDS = [
  { id: "wood", label: "Wood", freq: 950, type: "sine", dur: 0.05, gain: 0.5 },
  { id: "click", label: "Click", freq: 1900, type: "square", dur: 0.022, gain: 0.32 },
  { id: "rim", label: "Rim", freq: 2600, type: "triangle", dur: 0.03, gain: 0.4 },
  { id: "beep", label: "Beep", freq: 880, type: "sine", dur: 0.12, gain: 0.38 },
];
const SIGS = [
  { id: "2/4", beats: 2, accents: [0] },
  { id: "3/4", beats: 3, accents: [0] },
  { id: "4/4", beats: 4, accents: [0] },
  { id: "6/4", beats: 6, accents: [0] },
  { id: "6/8", beats: 6, accents: [0, 3] },
];
const PRESETS = [40, 60, 80, 100, 120, 140, 160, 180, 200];

export default function MetronomeView() {
  const [bpm, setBpm] = useState(120);
  const [playing, setPlaying] = useState(false);
  const [beat, setBeat] = useState(-1);
  const [sig, setSig] = useState(SIGS[2]); // 4/4
  const [sound, setSound] = useState(SOUNDS[0]);
  const [volume, setVolume] = useState(0.8);
  const [tone, setTone] = useState(1); // 0.7..1.6 pitch multiplier

  const ctxRef = useRef(null);
  const masterRef = useRef(null);
  const timerRef = useRef(null);
  const beatRef = useRef(0);
  const nextBeatTimeRef = useRef(0);
  const scheduledRef = useRef([]);

  const bpmRef = useRef(bpm);
  useEffect(() => { bpmRef.current = bpm; }, [bpm]);
  const sigRef = useRef(sig);
  useEffect(() => { sigRef.current = sig; }, [sig]);
  const soundRef = useRef(sound);
  useEffect(() => { soundRef.current = sound; }, [sound]);
  const volRef = useRef(volume);
  useEffect(() => { if (masterRef.current) masterRef.current.gain.value = volume; volRef.current = volume; }, [volume]);
  const toneRef = useRef(tone);
  useEffect(() => { toneRef.current = tone; }, [tone]);

  const ensureCtx = useCallback(() => {
    if (!ctxRef.current) {
      const ctx = new (window.AudioContext || window.webkitAudioContext)();
      const master = ctx.createGain();
      master.gain.value = volRef.current;
      master.connect(ctx.destination);
      ctxRef.current = ctx;
      masterRef.current = master;
    }
    if (ctxRef.current.state === "suspended") ctxRef.current.resume().catch(() => {});
    return ctxRef.current;
  }, []);

  // Schedule (not play) a click at an exact AudioContext time — drift-free.
  const scheduleClick = useCallback((time, accent) => {
    const ctx = ctxRef.current;
    if (!ctx) return;
    const s = soundRef.current;
    const osc = ctx.createOscillator();
    const gain = ctx.createGain();
    const f = s.freq * toneRef.current * (accent ? 1.32 : 1);
    osc.type = s.type;
    osc.frequency.setValueAtTime(f, time);
    const g = s.gain * (accent ? 1.5 : 1);
    gain.gain.setValueAtTime(g, time);
    gain.gain.exponentialRampToValueAtTime(0.001, time + s.dur + 0.02);
    osc.connect(gain).connect(masterRef.current);
    osc.start(time);
    osc.stop(time + s.dur + 0.05);
  }, []);

  const scheduler = useCallback(() => {
    const ctx = ctxRef.current;
    if (!ctx) return;
    const LOOKAHEAD_S = 0.1;
    while (nextBeatTimeRef.current < ctx.currentTime + LOOKAHEAD_S) {
      const sigNow = sigRef.current;
      const b = beatRef.current;
      scheduleClick(nextBeatTimeRef.current, sigNow.accents.includes(b));
      scheduledRef.current.push({ time: nextBeatTimeRef.current, beat: b });
      beatRef.current = (b + 1) % sigNow.beats;
      nextBeatTimeRef.current += 60 / bpmRef.current;
    }
    while (scheduledRef.current.length && scheduledRef.current[0].time <= ctx.currentTime) {
      const { beat: b } = scheduledRef.current.shift();
      setBeat(b);
    }
  }, [scheduleClick]);

  const start = useCallback(() => {
    ensureCtx();
    const ctx = ctxRef.current;
    beatRef.current = 0;
    scheduledRef.current = [];
    nextBeatTimeRef.current = ctx.currentTime + 0.12;
    setPlaying(true);
    scheduler();
    timerRef.current = setInterval(scheduler, 25);
  }, [scheduler, ensureCtx]);

  const stop = useCallback(() => {
    if (timerRef.current) { clearInterval(timerRef.current); timerRef.current = null; }
    scheduledRef.current = [];
    setPlaying(false);
    setBeat(-1);
  }, []);

  useEffect(() => () => {
    if (timerRef.current) clearInterval(timerRef.current);
    if (ctxRef.current) { ctxRef.current.close().catch(() => {}); ctxRef.current = null; }
  }, []);

  // Tap tempo: average the last 3 gaps, 2s window
  const tapsRef = useRef([]);
  const tapTempo = () => {
    const now = Date.now();
    const taps = tapsRef.current.filter((t) => now - t < 2000);
    taps.push(now);
    tapsRef.current = taps;
    if (taps.length >= 2) {
      const gaps = [];
      for (let i = 1; i < taps.length; i++) gaps.push(taps[i] - taps[i - 1]);
      const avg = gaps.reduce((a, b) => a + b, 0) / gaps.length;
      const next = Math.min(300, Math.max(30, Math.round(60000 / avg)));
      setBpm(next);
    }
  };

  const nudge = (d) => setBpm((v) => Math.min(300, Math.max(30, v + d)));
  const onSliderKey = () => {};

  /* ── dial geometry ── */
  const beats = sig.beats;
  // Pendulum sweeps left↔right across the beats; angle from −52° to +52°
  const angSpan = 52;
  const needleAng = beat < 0 ? 0 : -angSpan + (angSpan * 2 * beat) / Math.max(1, beats - 1);
  const arcR = 128;
  const cx = 160, cy = 168;
  const pol = (ang, r) => {
    const a = ((ang - 90) * Math.PI) / 180;
    return [cx + r * Math.cos(a), cy + r * Math.sin(a)];
  };
  const arcPath = (a0, a1, r) => {
    const [x0, y0] = pol(a0, r);
    const [x1, y1] = pol(a1, r);
    return `M ${x0.toFixed(1)} ${y0.toFixed(1)} A ${r} ${r} 0 ${a1 - a0 > 180 ? 1 : 0} 1 ${x1.toFixed(1)} ${y1.toFixed(1)}`;
  };
  const ticks = [];
  for (let a = -104; a <= 104; a += 13) {
    const [x0, y0] = pol(a, arcR - 7);
    const [x1, y1] = pol(a, arcR + 3);
    ticks.push({ x0, y0, x1, y1, major: Math.abs(a) % 52 === 0 });
  }

  return (
    <div
      className="w-full h-full flex flex-col items-center text-orange-50 overflow-hidden"
      style={{
        background: "radial-gradient(120% 90% at 50% 0%, #2a1b10 0%, #1c120b 55%, #150d08 100%)",
      }}
    >
      {/* ── dial ── */}
      <div className="relative flex-1 min-h-0 w-full flex items-center justify-center" style={{ marginTop: "2px" }}>
        <svg viewBox="0 0 320 312" style={{ height: "100%", width: "auto", maxWidth: "min(84vw, 330px)" }} className="block">
          {/* track */}
          <path d={arcPath(-104, 104, arcR)} fill="none" stroke="rgba(255,214,170,0.13)" strokeWidth="18" strokeLinecap="round" />
          {/* lit arc up to the needle */}
          {beat >= 0 && (
            <path d={arcPath(-104, needleAng + 0.001, arcR)} fill="none" stroke="#ff8a3d" strokeWidth="18" strokeLinecap="round" opacity="0.85" />
          )}
          {/* ticks */}
          {ticks.map((t, i) => (
            <line key={i} x1={t.x0} y1={t.y0} x2={t.x1} y2={t.y1}
              stroke={t.major ? "rgba(255,190,140,0.75)" : "rgba(255,190,140,0.28)"}
              strokeWidth={t.major ? 2.6 : 1.4} strokeLinecap="round" />
          ))}
          {/* beat dots inside the dial */}
          {Array.from({ length: beats }).map((_, i) => {
            const a = -78 + (156 * i) / Math.max(1, beats - 1);
            const [x, y] = pol(a, 92);
            const on = beat === i;
            const acc = sig.accents.includes(i);
            return (
              <g key={i}>
                <circle cx={x} cy={y} r={on ? (acc ? 13 : 11) : acc ? 9.5 : 8}
                  fill={on ? (acc ? "#ff8a3d" : "#ffb27a") : "rgba(255,178,122,0.14)"}
                  stroke={acc && !on ? "rgba(255,138,61,0.5)" : "none"} strokeWidth="1.5" />
                {acc && <text x={x} y={y + 3.4} fontSize="9.5" fontWeight="700" fill={on ? "#1c120b" : "rgba(255,178,122,0.65)"} textAnchor="middle">{i + 1}</text>}
              </g>
            );
          })}
          {/* pendulum needle */}
          <g style={{ transform: `rotate(${needleAng}deg)`, transformOrigin: `${cx}px ${cy}px`, transition: "transform 90ms linear" }}>
            <line x1={cx} y1={cy} x2={cx} y2={cy - arcR + 14} stroke="#ffd9b8" strokeWidth="3" strokeLinecap="round" />
            <circle cx={cx} cy={cy - arcR + 14} r="7" fill="#ff8a3d" />
          </g>
          {/* hub */}
          <circle cx={cx} cy={cy} r="13" fill="#31210f" stroke="rgba(255,178,122,0.4)" strokeWidth="2" />
          <circle cx={cx} cy={cy} r="4" fill="#ff8a3d" />
          {/* BPM readout */}
          <text x={cx} y={cy - 30} textAnchor="middle" fontFamily="'Crimson Pro', Georgia, serif" fontWeight="700" fontSize="58" fill="#ffd9b8">{bpm}</text>
          <text x={cx} y={cy - 8} textAnchor="middle" fontSize="11" letterSpacing="3" fill="rgba(255,178,122,0.75)">BPM</text>
        </svg>
      </div>

      {/* ── BPM stepper ── */}
      <div className="flex items-center gap-4 shrink-0 -mt-2">
        <button onClick={() => nudge(-1)} onDoubleClick={() => nudge(-5)} onContextMenu={(e) => { e.preventDefault(); nudge(-5); }}
          className="w-12 h-12 rounded-2xl bg-white/5 border border-orange-200/15 text-orange-100 text-2xl font-bold active:scale-95 transition-all">−</button>
        <div className="px-2 text-center">
          <input type="range" min="30" max="300" value={bpm} aria-label="Tempo"
            onChange={(e) => setBpm(Number(e.target.value))} onKeyDown={onSliderKey}
            className="w-56 accent-[#ff8a3d]" style={{ height: 22 }} />
        </div>
        <button onClick={() => nudge(1)} onDoubleClick={() => nudge(5)} onContextMenu={(e) => { e.preventDefault(); nudge(5); }}
          className="w-12 h-12 rounded-2xl bg-white/5 border border-orange-200/15 text-orange-100 text-2xl font-bold active:scale-95 transition-all">＋</button>
      </div>

      {/* presets */}
      <div className="flex gap-1.5 flex-wrap justify-center px-3 mt-2 shrink-0" style={{ maxWidth: 380 }}>
        {PRESETS.map((p) => (
          <button key={p} onClick={() => setBpm(p)}
            className={cn("px-2.5 py-1 rounded-lg text-[11px] font-body font-semibold transition-all",
              bpm === p ? "bg-[#ff8a3d] text-[#1c120b]" : "bg-white/5 text-orange-100/70 border border-orange-200/10")}>
            {p}
          </button>
        ))}
      </div>

      {/* ── time signature ── */}
      <div className="flex gap-1.5 mt-2.5 shrink-0">
        {SIGS.map((s) => (
          <button key={s.id} onClick={() => { setSig(s); beatRef.current = 0; }}
            className={cn("px-3 py-1.5 rounded-xl text-[12.5px] font-body font-semibold transition-all",
              sig.id === s.id ? "bg-[#ff8a3d] text-[#1c120b]" : "bg-white/5 text-orange-100/70 border border-orange-200/10")}>
            {s.id}
          </button>
        ))}
      </div>

      {/* ── sound options + simple EQ ── */}
      <div className="w-full px-4 mt-2.5 shrink-0">
        <div className="flex items-center gap-1.5 justify-center">
          {SOUNDS.map((s) => (
            <button key={s.id} onClick={() => setSound(s)}
              className={cn("px-3 py-1 rounded-lg text-[11.5px] font-body font-semibold transition-all",
                sound.id === s.id ? "bg-[#ffd9b8] text-[#1c120b]" : "bg-white/5 text-orange-100/60 border border-orange-200/10")}>
              {s.label}
            </button>
          ))}
        </div>
        <div className="flex items-center gap-3 mt-2">
          <span className="text-[10px] font-body text-orange-100/60 w-10 text-right">Volume</span>
          <input type="range" min="0" max="1" step="0.01" value={volume} onChange={(e) => setVolume(Number(e.target.value))} className="flex-1 accent-[#ff8a3d]" style={{ height: 16 }} />
          <span className="text-[10px] font-body text-orange-100/60 w-10">Tone</span>
          <input type="range" min="0.7" max="1.6" step="0.01" value={tone} onChange={(e) => setTone(Number(e.target.value))} className="flex-1 accent-[#ff8a3d]" style={{ height: 16 }} />
        </div>
      </div>

      {/* ── play + tap ── */}
      <div className="flex items-center gap-6 mt-auto mb-3 shrink-0">
        <button onClick={tapTempo}
          className="px-4 py-2.5 rounded-full bg-white/5 border border-orange-200/15 text-orange-100/80 text-[12.5px] font-body font-semibold active:scale-95 transition-all">
          Tap tempo
        </button>
        <button
          onClick={playing ? stop : start}
          aria-label={playing ? "Pause" : "Play"}
          className={cn("w-[72px] h-[72px] rounded-full flex items-center justify-center shadow-xl active:scale-95 transition-all",
            playing ? "bg-[#e0512f]" : "bg-[#ff8a3d]")}
          style={{ boxShadow: playing ? "0 8px 30px rgba(224,81,47,0.45)" : "0 8px 30px rgba(255,138,61,0.4)" }}
        >
          {playing ? (
            <svg width="26" height="26" viewBox="0 0 24 24" fill="#1c120b"><rect x="6" y="5" width="4" height="14" rx="1.2" /><rect x="14" y="5" width="4" height="14" rx="1.2" /></svg>
          ) : (
            <svg width="28" height="28" viewBox="0 0 24 24" fill="#1c120b"><path d="M8 5.5v13a1 1 0 0 0 1.53.85l10-6.5a1 1 0 0 0 0-1.7l-10-6.5A1 1 0 0 0 8 5.5z" /></svg>
          )}
        </button>
        <div className="w-[92px] text-center text-[11px] font-body text-orange-100/50">
          {playing ? `${sig.id} · ${SOUNDS.find((s) => s.id === sound.id)?.label}` : `${sig.id}`}
        </div>
      </div>
    </div>
  );
}
