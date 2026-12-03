import { useState, useRef, useEffect, useCallback, useMemo } from "react";
import { autoCorrelate } from "@/lib/pitchDetect";
import { noteToFrequency } from "@/lib/chordData";
import { playReferenceTone } from "@/lib/chordAudio";
import { TUNING_FAMILIES, splitNote, prettyNote } from "./tunerData";
import GIBSON_IMAGES from "./gibsonTunerImages";

/* Gibson free online tuner — same-to-same port of gibson.app/guitar-tuner &
   gibson.app/bass-tuner: full-screen black page, gold "Start Tuning" button,
   ±50-cent needle gauge (left = flat → tune up, right = sharp → tune down,
   needle centres and turns green when in tune), the Gibson headstock artwork
   with per-string highlight overlays (the string being tuned lights up its
   tuner and string; plain artwork when idle), round string pegs that lock the
   target on tap (tap again to unlock) and a Guitar/Bass instrument switch.
   The mic/pitch engine (getUserMedia → analyser → autoCorrelate, smoothing +
   streak lock) is unchanged. Fits one screen — no scrolling. */

// Only the two instruments the Gibson tuner offers
const INSTRUMENTS = {
  guitar6: { chip: "GUITAR", imgKey: "guitar", tuningId: "g6std",
    cols: { left: [2, 1, 0], right: [3, 4, 5] }, tops: [17.5, 29.5, 43.5] },
  bass4: { chip: "BASS", imgKey: "bass", tuningId: "b4std",
    cols: { left: [1, 0], right: [2, 3] }, tops: [17.5, 41] },
};

// gauge polar helper (cx 180, cy 146, sweep ±55° = ±50 cents)
const gPol = (a, r) => {
  const rad = (a * Math.PI) / 180;
  return { x: 180 + r * Math.sin(rad), y: 146 - r * Math.cos(rad) };
};

export default function TunerView({ instrument = "guitar", compact = false }) {
  const [instKey, setInstKey] = useState(
    instrument === "bass" ? "bass4" : "guitar6"
  );

  const [listening, setListening] = useState(false);
  const [targetNote, setTargetNote] = useState(null); // { note, octave } of current target
  const [cents, setCents] = useState(null);           // smoothed deviation from target
  const [detectedFreq, setDetectedFreq] = useState(null);
  const [inTune, setInTune] = useState(false);
  const [manualIdx, setManualIdx] = useState(null);   // locked string (peg tap)
  const [error, setError] = useState(null);

  const audioCtxRef = useRef(null);
  const analyserRef = useRef(null);
  const streamRef = useRef(null);
  const rafRef = useRef(null);
  const bufRef = useRef(null);
  const smoothCentsRef = useRef(null);
  const prevTargetRef = useRef(null);
  const streakRef = useRef(0);
  const manualIdxRef = useRef(manualIdx);
  useEffect(() => { manualIdxRef.current = manualIdx; }, [manualIdx]);

  const inst = INSTRUMENTS[instKey];

  const targets = useMemo(() => {
    const head = TUNING_FAMILIES.flatMap((f) => f.heads).find((h) => h.inst === instKey);
    const tun = head?.tunings.find((t) => t.id === inst.tuningId) || head?.tunings[0];
    return (tun?.notes || []).map((n) => splitNote(n));
  }, [instKey, inst]);

  const targetFreqs = useMemo(
    () => targets.map((n) => noteToFrequency(n.note, n.octave, 440)),
    [targets]
  );

  const findNearestTarget = useCallback((freq) => {
    let closest = 0, minDiff = Infinity;
    targetFreqs.forEach((tf, i) => {
      const diff = Math.abs(1200 * Math.log2(freq / tf));
      if (diff < minDiff) { minDiff = diff; closest = i; }
    });
    return closest;
  }, [targetFreqs]);

  const update = useCallback(() => {
    if (!analyserRef.current || !bufRef.current || !audioCtxRef.current) return;
    analyserRef.current.getFloatTimeDomainData(bufRef.current);

    let rms = 0;
    for (let i = 0; i < bufRef.current.length; i++) rms += bufRef.current[i] * bufRef.current[i];
    rms = Math.sqrt(rms / bufRef.current.length);

    const freq = autoCorrelate(bufRef.current, audioCtxRef.current.sampleRate);
    if (freq > 0 && freq < 2000) {
      setDetectedFreq(freq);
      // resolve target: nearest (auto) or the locked string
      const idx = manualIdxRef.current ?? findNearestTarget(freq);
      const tf = targetFreqs[idx];
      if (tf) {
        const rawCents = Math.round(1200 * Math.log2(freq / tf));
        const t = targets[idx];
        // jump straight to the new string when the target changes
        if (prevTargetRef.current !== idx) {
          smoothCentsRef.current = rawCents;
          prevTargetRef.current = idx;
        } else if (smoothCentsRef.current === null) {
          smoothCentsRef.current = rawCents;
        } else {
          smoothCentsRef.current = smoothCentsRef.current * 0.7 + rawCents * 0.3;
        }
        setCents(Math.round(smoothCentsRef.current));
        setTargetNote({ note: t.note, octave: t.octave });

        // sustained ±5 cents lock = in tune
        const locked = Math.abs(rawCents) <= 5 && rms > 0.02;
        streakRef.current = locked ? streakRef.current + 1 : 0;
        setInTune(streakRef.current > 8);
      }
    } else {
      setDetectedFreq(null);
      streakRef.current = 0;
      setInTune(false);
    }
    rafRef.current = requestAnimationFrame(update);
  }, [findNearestTarget, targetFreqs, targets]);

  const start = useCallback(async () => {
    setError(null);
    try {
      const stream = await navigator.mediaDevices.getUserMedia({ audio: { echoCancellation: false, noiseSuppression: false, autoGainControl: false } });
      streamRef.current = stream;
      const ctx = new (window.AudioContext || window.webkitAudioContext)();
      audioCtxRef.current = ctx;
      const source = ctx.createMediaStreamSource(stream);
      const analyser = ctx.createAnalyser();
      analyser.fftSize = 2048;
      source.connect(analyser);
      analyserRef.current = analyser;
      bufRef.current = new Float32Array(analyser.fftSize);
      smoothCentsRef.current = null;
      prevTargetRef.current = null;
      streakRef.current = 0;
      setListening(true);
      update();
    } catch (err) {
      setError("Microphone access was denied. Please allow microphone access in your browser settings and try again.");
    }
  }, [update]);

  const stop = useCallback(() => {
    if (rafRef.current) cancelAnimationFrame(rafRef.current);
    if (streamRef.current) streamRef.current.getTracks().forEach((t) => t.stop());
    if (audioCtxRef.current) audioCtxRef.current.close();
    streamRef.current = null;
    audioCtxRef.current = null;
    analyserRef.current = null;
    rafRef.current = null;
    setListening(false);
    setTargetNote(null);
    setDetectedFreq(null);
    setCents(null);
    setInTune(false);
  }, []);

  useEffect(() => () => stop(), [stop]);

  const playTarget = (idx) => {
    const t = targets[idx];
    if (t) playReferenceTone(noteToFrequency(t.note, t.octave, 440));
  };

  // tap a peg: lock onto that string (tap again → unlock), hear its reference pitch
  const tapPeg = (idx) => {
    if (manualIdx === idx) { setManualIdx(null); return; }
    setManualIdx(idx);
    prevTargetRef.current = null;
    playTarget(idx);
  };

  const switchInst = (key) => {
    if (key === instKey) return;
    stop();
    setInstKey(key);
    setManualIdx(null);
    setTargetNote(null);
    setCents(null);
    setInTune(false);
    setError(null);
  };

  /* ── display wiring ── */
  const needleDeg = cents === null ? 0 : (Math.max(-50, Math.min(50, cents)) / 50) * 55;
  const needleCol = inTune ? "#4ADE80" : cents === null ? "#3F3F46" : "#E4E4E7";
  const statusText = !listening
    ? ""
    : cents === null
      ? (manualIdx != null && targets[manualIdx] ? `Play string ${prettyNote(targets[manualIdx].note)}` : "Listening…")
      : inTune ? "In tune" : cents < 0 ? "Tune up" : "Tune down";
  const freqText = listening && detectedFreq ? detectedFreq.toFixed(1) + " Hz" : "";

  // which string is being tuned: detected target, else the locked peg; null = plain artwork
  const detIdx = targetNote
    ? targets.findIndex((t) => t.note === targetNote.note && t.octave === targetNote.octave)
    : -1;
  const showIdx = detIdx >= 0 ? detIdx : (manualIdx ?? null);

  const gaugeTicks = [];
  for (let c = -50; c <= 50; c += 5) {
    const a = (c / 50) * 55;
    const major = c % 25 === 0;
    const p0 = gPol(a, 112 - (major ? 10 : 5));
    const p1 = gPol(a, 112);
    const lp = gPol(a, 128);
    gaugeTicks.push({ c, major, x: p0.x, y: p0.y, x1: p1.x, y1: p1.y, lx: lp.x, ly: lp.y });
  }
  const arc0 = gPol(-55, 112);
  const arc1 = gPol(55, 112);

  const imgs = GIBSON_IMAGES[inst.imgKey];

  // pre-decode every frame on mount / instrument change → first live swap is instant
  useEffect(() => {
    const imEls = document.querySelectorAll(".gt-imgs img");
    imEls.forEach((im) => { if (im.decode) im.decode().catch(() => {}); });
  }, [instKey]);

  const pegBtn = (idx, side) => {
    const t = targets[idx];
    if (!t) return null;
    const on = showIdx === idx;
    const col = side === "L" ? inst.cols.left : inst.cols.right;
    return (
      <button
        key={`${side}-${idx}`} onClick={() => tapPeg(idx)}
        className={`gt-peg ${side === "L" ? "gt-pegL" : "gt-pegR"}${on ? " gt-pegOn" : ""}`}
        style={{ top: `${inst.tops[col.indexOf(idx)] ?? 30}%` }}
        title={`${prettyNote(t.note)}${t.octave}`}
      >
        {prettyNote(t.note)}
      </button>
    );
  };

  return (
    <div className="relative w-full h-full flex flex-col overflow-hidden select-none"
      style={{ background: "#000", color: "#E4E4E7", WebkitUserSelect: "none" }}>
      {/* gold Start Tuning button + message line */}
      <div style={{ flex: "0 0 auto", display: "flex", justifyContent: "center", padding: "16px 12px 0" }}>
        <button onClick={() => (listening ? stop() : start())}
          style={{
            height: "clamp(46px,11.5vw,54px)", padding: "0 clamp(24px,7vw,36px)", border: "none",
            borderRadius: 10, background: "#ECBF61", color: "#18181B", fontSize: 16.5, fontWeight: 700,
            display: "flex", alignItems: "center", justifyContent: "center", letterSpacing: 0.2, cursor: "pointer",
          }}>
          {listening ? "Stop Tuning" : "Start Tuning"}
        </button>
      </div>
      <div style={{
        flex: "0 0 auto", minHeight: 18, textAlign: "center", fontSize: 12, fontWeight: 500,
        color: "#ECBF61", padding: "9px 18px 0", lineHeight: 1.45,
      }}>
        {error || ""}
      </div>

      {/* needle gauge */}
      <div style={{ flex: "0 0 auto", margin: "0 10px" }}>
        <svg viewBox="0 0 360 158" preserveAspectRatio="xMidYMid meet"
          style={{ display: "block", width: "min(96vw,420px)", height: "auto", margin: "0 auto" }}>
          <path d={`M ${arc0.x.toFixed(1)} ${arc0.y.toFixed(1)} A 112 112 0 0 1 ${arc1.x.toFixed(1)} ${arc1.y.toFixed(1)}`}
            fill="none" stroke="#27272A" strokeWidth="2.5" />
          {gaugeTicks.map((tk) => (
            <g key={tk.c}>
              <line x1={tk.x.toFixed(1)} y1={tk.y.toFixed(1)} x2={tk.x1.toFixed(1)} y2={tk.y1.toFixed(1)}
                stroke={tk.major ? "#71717A" : "#3F3F46"} strokeWidth={tk.major ? 1.8 : 1} />
              {tk.major && (
                <text x={tk.lx.toFixed(1)} y={(tk.ly + 4).toFixed(1)} fontSize="11" fontWeight="600"
                  fill={tk.c === 0 ? "#E4E4E7" : "#71717A"} textAnchor="middle">
                  {tk.c > 0 ? "+" + tk.c : tk.c}
                </text>
              )}
            </g>
          ))}
          <g style={{ transform: `rotate(${needleDeg}deg)`, transformOrigin: "180px 146px", transition: "transform .12s cubic-bezier(.2,.7,.3,1)" }}>
            <line x1="180" y1="146" x2="180" y2="40" stroke={needleCol} strokeWidth="2.6" strokeLinecap="round" />
          </g>
          <circle cx="180" cy="146" r="4" fill="#3F3F46" />
          <text x="180" y="112" textAnchor="middle" fontSize="20" fontWeight="800" letterSpacing="1.5"
            fill={inTune ? "#4ADE80" : "#E4E4E7"}>{statusText}</text>
          <text x="180" y="133" textAnchor="middle" fontSize="12" fontWeight="500" fill="#A1A1AA">{freqText}</text>
          <text x="180" y="150" textAnchor="middle" fontSize="10" letterSpacing="2.2" fontWeight="600" fill="#71717A">
            {showIdx != null && targets[showIdx] ? "STRING · " + prettyNote(targets[showIdx].note) : ""}
          </text>
          <text x="16" y="152" fontSize="16" fill="#52525B">♭</text>
          <text x="344" y="152" fontSize="16" fill="#52525B" textAnchor="end">♯</text>
        </svg>
      </div>

      {/* headstock stage: plain base + per-string overlays; swapping opacity only */}
      <div style={{ flex: "1 1 auto", minHeight: 0, position: "relative", display: "flex", alignItems: "center", justifyContent: "center" }}>
        <div className="gt-imgs" style={{ position: "relative", height: "min(100%,540px)", display: "flex", alignItems: "center", justifyContent: "center" }}>
          <img src={imgs.base} alt={`${inst.chip.toLowerCase()} headstock`} decoding="async"
            style={{ height: "100%", width: "auto", display: "block", position: "relative" }} />
          {targets.map((_, i) => imgs[String(i)] ? (
            <img key={i} src={imgs[String(i)]} alt="" decoding="async"
              style={{
                position: "absolute", inset: 0, height: "100%", width: "auto",
                opacity: showIdx === i ? 1 : 0, transition: "opacity .09s linear", willChange: "opacity",
              }} />
          ) : null)}
          {inst.cols.left.map((i) => pegBtn(i, "L"))}
          {inst.cols.right.map((i) => pegBtn(i, "R"))}
        </div>
      </div>

      {/* instrument select: guitar / bass */}
      <div style={{ flex: "0 0 auto", display: "flex", justifyContent: "center", gap: 10, padding: "4px 0 calc(12px + env(safe-area-inset-bottom))" }}>
        {Object.entries(INSTRUMENTS).map(([key, v]) => (
          <button key={key} onClick={() => switchInst(key)}
            style={{
              padding: "9px 28px", borderRadius: 9999, border: "1px solid",
              borderColor: key === instKey ? "#E4E4E7" : "#3F3F46",
              background: key === instKey ? "#E4E4E7" : "#18181B",
              color: key === instKey ? "#18181B" : "#A1A1AA",
              fontSize: 12, fontWeight: 700, letterSpacing: 2.5, cursor: "pointer",
            }}>
            {v.chip}
          </button>
        ))}
      </div>

      <style>{`
        .gt-peg{position:absolute;transform:translateY(-50%);width:clamp(44px,12.6vw,58px);height:clamp(44px,12.6vw,58px);
          border-radius:50%;background:#18181B;border:1.5px solid #52525B;color:#E4E4E7;
          font-size:clamp(15px,4.2vw,19px);font-weight:700;display:flex;align-items:center;justify-content:center;
          padding:0;cursor:pointer;transition:background .12s,color .12s,border-color .12s}
        .gt-pegOn{background:#E4E4E7;border-color:#E4E4E7;color:#18181B}
        .gt-pegL{left:calc(-1 * clamp(54px,15vw,72px))}
        .gt-pegR{right:calc(-1 * clamp(54px,15vw,72px))}
      `}</style>
    </div>
  );
}
