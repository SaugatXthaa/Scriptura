import { useState, useRef, useEffect, useCallback, useMemo } from "react";
import { autoCorrelate } from "@/lib/pitchDetect";
import { noteToFrequency } from "@/lib/chordData";
import { playReferenceTone } from "@/lib/chordAudio";
import { TUNER_INSTR, TUNING_FAMILIES, splitNote, prettyNote } from "./tunerData";
import GIBSON_IMAGES from "./gibsonTunerImages";
import HEADSTOCK_IMAGES from "./headstockImages";
import { headstockSVG } from "./headstockSvg";

/* Gibson free online tuner — same-to-same port of gibson.app/guitar-tuner &
   gibson.app/bass-tuner with the reference round-2 tweaks:
   full-screen black page, gold "Start Tuning" button, ±50-cent needle gauge
   (left = flat → tune up, right = sharp → tune down, needle centres and turns
   green when in tune), Gibson headstock artwork with per-string highlight
   overlays for guitar/bass and photo/drawn artwork for the other instruments,
   round string pegs placed exactly at the artwork's tuner positions (peg size
   follows the artwork height so they never overlap), AUTO/MANUAL chips at the
   bottom (auto detects the string you play, manual shows pitch data for the
   selected string only) and the instrument selector in the top-right corner.
   The mic/pitch engine (getUserMedia → analyser → autoCorrelate, smoothing +
   streak lock) is unchanged. Fits one screen — no scrolling. */

// peg columns / vertical positions per artwork: string pegs sit exactly in line
// with the artwork's tuner buttons (fractions of artwork height, top→bottom per
// side), measured from the Gibson artwork and each instrument photo/drawing
const LAYOUTS = {
  guitar6: { cols: { left: [2, 1, 0], right: [3, 4, 5] }, tops: [12.2, 27.4, 42.5] },
  bass4: { cols: { left: [1, 0], right: [2, 3] }, tops: [13.4, 39.0] },
  uke: { cols: { left: [1, 0], right: [2, 3] }, tops: [23, 46] },
  bass5: { cols: { left: [2, 1, 0], right: [3, 4] }, tops: { left: [23, 35, 47], right: [34, 51] } },
  guitar7: { cols: { left: [6, 5, 4], right: [3, 2, 1, 0] }, tops: { left: [36, 47.5, 58.5], right: [32, 43.5, 55, 66] } },
  guitar12: { cols: { left: [4, 5, 2, 3, 0, 1], right: [6, 7, 8, 9, 10, 11] }, tops: [42, 50, 58, 66, 74, 82] },
  violin: { cols: { left: [0, 1], right: [2, 3] }, tops: { left: [29.1, 50.9], right: [40, 61.8] } },
  cello: { cols: { left: [0, 1], right: [2, 3] }, tops: { left: [29.1, 50.9], right: [40, 61.8] } },
  mandolin: { cols: { left: [0, 1], right: [2, 3] }, tops: [27.9, 45.5] },
  banjo: { cols: { left: [3, 2, 1, 0], right: [4] }, tops: { left: [30.3, 44.2, 58.2, 72.1], right: [26.7] } },
};
// photo artwork key per instrument head (fallback = drawn SVG)
const ART_KEY = { acoustic: "guitar6", ukulele: "uke", jbass: "bass4", electric7: "guitar7", black12: "guitar12", modern5: "bass5" };

// gauge polar helper (cx 180, cy 146, sweep ±55° = ±50 cents)
const gPol = (a, r) => {
  const rad = (a * Math.PI) / 180;
  return { x: 180 + r * Math.sin(rad), y: 146 - r * Math.cos(rad) };
};

export default function TunerView({ instrument = "guitar", compact = false }) {
  const [instKey, setInstKey] = useState(instrument === "bass" ? "bass4" : "guitar6");

  const [listening, setListening] = useState(false);
  const [targetNote, setTargetNote] = useState(null); // { note, octave } of current target
  const [cents, setCents] = useState(null);           // smoothed deviation from target
  const [detectedFreq, setDetectedFreq] = useState(null);
  const [inTune, setInTune] = useState(false);
  const [manualIdx, setManualIdx] = useState(null);   // locked string (peg tap / LOCK)
  const [error, setError] = useState(null);
  const [sheetOpen, setSheetOpen] = useState(false);
  const [pegSz, setPegSz] = useState(50);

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
  const imgsRef = useRef(null);

  const head = useMemo(
    () => TUNING_FAMILIES.flatMap((f) => f.heads).find((h) => h.inst === instKey),
    [instKey]
  );
  const [tuningId, setTuningId] = useState(null);
  const tuning = useMemo(() => {
    const t = head?.tunings.find((x) => x.id === tuningId);
    return t || head?.tunings[0];
  }, [head, tuningId]);

  const targets = useMemo(() => (tuning?.notes || []).map((n) => splitNote(n)), [tuning]);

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
      // resolve target: the locked string wins, else nearest (auto)
      const idx = manualIdxRef.current != null && targets[manualIdxRef.current] ? manualIdxRef.current : findNearestTarget(freq);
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

  const switchTuning = (hd, tn) => {
    stop();
    setSheetOpen(false);
    setInstKey(hd.inst);
    setTuningId(tn.id);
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

  // peg layout for this instrument
  const layout = LAYOUTS[instKey];
  const cols = useMemo(() => {
    if (layout) return layout.cols;
    const n = targets.length, mid = Math.ceil(n / 2);
    const left = [], right = [];
    for (let i = mid - 1; i >= 0; i--) left.push(i);
    for (let i = mid; i < n; i++) right.push(i);
    return { left, right };
  }, [layout, targets.length]);
  const topsFor = (side, j) => {
    const t = layout?.tops;
    if (!t) return pegTop(cols[side].length, j);
    const arr = Array.isArray(t) ? t : t[side];
    return arr[Math.min(j, arr.length - 1)];
  };
  const pegTop = (k, j) => (k > 1 ? 12 + (40 * j) / (k - 1) : 30);

  const gi = instKey === "bass4" ? GIBSON_IMAGES.bass : instKey === "guitar6" ? GIBSON_IMAGES.guitar : null;
  const artKey = ART_KEY[TUNER_INSTR[instKey]?.head];
  const artSrc = !gi && artKey ? HEADSTOCK_IMAGES[artKey] : null;

  // peg size follows the artwork height so pegs never overlap and stay on the tuners
  useEffect(() => {
    const fit = () => {
      const h = imgsRef.current?.clientHeight || 420;
      let s = Math.min(58, Math.max(30, Math.round(h * 0.115)));
      ["left", "right"].forEach((side) => {
        const t = layout?.tops
          ? (Array.isArray(layout.tops) ? layout.tops : layout.tops[side])
          : cols[side].map((_, j) => pegTop(cols[side].length, j));
        for (let j = 1; j < t.length; j++) {
          const gap = Math.abs(t[j] - t[j - 1]) / 100 * h;
          if (gap > 10) s = Math.min(s, Math.max(22, Math.round(gap * 0.9)));
        }
      });
      setPegSz(s);
    };
    fit();
    const t = setTimeout(fit, 120);
    let ro;
    if (window.ResizeObserver && imgsRef.current) {
      ro = new ResizeObserver(fit);
      ro.observe(imgsRef.current);
    }
    return () => { clearTimeout(t); if (ro) ro.disconnect(); };
  }, [instKey, layout, cols.left.length, cols.right.length]);

  // pre-decode every frame on mount / instrument change → first live swap is instant
  useEffect(() => {
    const imEls = imgsRef.current?.querySelectorAll("img") || [];
    imEls.forEach((im) => { if (im.decode) im.decode().catch(() => {}); });
  }, [instKey, tuningId]);

  const pegBtn = (idx, side) => {
    const t = targets[idx];
    if (!t) return null;
    const on = showIdx === idx;
    const col = side === "L" ? cols.left : cols.right;
    const j = col.indexOf(idx);
    const sideStyle = side === "L" ? { left: -(pegSz + 9) } : { right: -(pegSz + 9) };
    return (
      <button
        key={`${side}-${idx}`} onClick={() => tapPeg(idx)}
        className={`gt-peg${on ? " gt-pegOn" : ""}`}
        style={{
          top: `${topsFor(side === "L" ? "left" : "right", j)}%`,
          width: pegSz, height: pegSz, fontSize: Math.round(pegSz * 0.35),
          ...sideStyle,
        }}
        title={`${prettyNote(t.note)}${t.octave}`}
      >
        {prettyNote(t.note)}
      </button>
    );
  };

  return (
    <div className="relative w-full h-full flex flex-col overflow-hidden select-none"
      style={{ background: "#000", color: "#E4E4E7", WebkitUserSelect: "none" }}>
      {/* top bar — instrument selector in the top-right corner */}
      <div style={{ flex: "0 0 auto", display: "flex", alignItems: "center", justifyContent: "flex-end", position: "relative", minHeight: 48, padding: "10px 12px 0" }}>
        <span style={{ position: "absolute", left: 16, top: 18, fontSize: 14, fontWeight: 600, color: "#A1A1AA", letterSpacing: 0.4 }}>Tuner</span>
        <button onClick={() => setSheetOpen(true)} title="Select instrument"
          style={{ width: 38, height: 38, borderRadius: "50%", border: "1.5px solid #3F3F46", background: "#18181B", color: "#E4E4E7", display: "flex", alignItems: "center", justifyContent: "center", cursor: "pointer" }}>
          <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round"><path d="M4 7h16M4 12h16M4 17h16" /></svg>
        </button>
      </div>
      {/* gold Start Tuning button + message line */}
      <div style={{ flex: "0 0 auto", display: "flex", justifyContent: "center", padding: "12px 12px 0" }}>
        <button onClick={() => (listening ? stop() : start())}
          style={{
            height: "clamp(46px,11.5vw,54px)", padding: "0 clamp(24px,7vw,36px)", border: "none",
            borderRadius: 10, background: "#ECBF61", color: "#18181B", fontSize: 16.5, fontWeight: 700,
            display: "flex", alignItems: "center", justifyContent: "center", letterSpacing: 0.2, cursor: "pointer",
            animation: listening ? "gtpulse 1.6s ease-in-out infinite" : "none",
          }}>
          {listening ? "Stop Tuning" : "Start Tuning"}
        </button>
      </div>
      <div style={{
        flex: "0 0 auto", minHeight: 18, textAlign: "center", fontSize: 12, fontWeight: 500,
        color: "#ECBF61", padding: "8px 18px 0", lineHeight: 1.45,
      }}>
        {error || ""}
      </div>

      {/* needle gauge */}
      <div style={{ flex: "0 0 auto", margin: "0 10px" }}>
        <svg viewBox="0 0 360 158" preserveAspectRatio="xMidYMid meet"
          style={{ display: "block", width: "min(88vw,400px)", height: "auto", margin: "0 auto" }}>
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
          <g style={{ transform: `rotate(${needleDeg}deg)`, transformOrigin: "180px 146px", transition: "transform .25s cubic-bezier(.3,1.25,.4,1)" }}>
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

      {/* headstock stage: plain base + per-string overlays (guitar/bass), artwork for the rest */}
      <div style={{ flex: "1 1 auto", minHeight: 0, position: "relative", display: "flex", alignItems: "center", justifyContent: "center" }}>
        <div ref={imgsRef} className="gt-imgs" style={{ position: "relative", height: "min(100%,540px)", display: "flex", alignItems: "center", justifyContent: "center" }}>
          {gi ? (
            <>
              <img src={gi.base} alt={`${instKey === "bass4" ? "bass" : "guitar"} headstock`} decoding="async"
                style={{ height: "100%", width: "auto", display: "block", position: "relative" }} />
              {targets.map((_, i) => gi[String(i)] ? (
                <img key={i} src={gi[String(i)]} alt="" decoding="async"
                  style={{
                    position: "absolute", inset: 0, height: "100%", width: "auto",
                    opacity: showIdx === i ? 1 : 0, transition: "opacity .09s linear", willChange: "opacity",
                  }} />
              ) : null)}
            </>
          ) : artSrc ? (
            <img className="gtoth" src={artSrc} alt={`${TUNER_INSTR[instKey]?.name || instKey} headstock`} decoding="async"
              style={{ height: "100%", maxHeight: "100%", width: "auto", maxWidth: "min(56vw,340px)", objectFit: "contain", display: "block" }} />
          ) : (
            <div className="gtsvg" style={{ height: "96%", display: "flex", alignItems: "center", justifyContent: "center" }}>
              {headstockSVG()}
            </div>
          )}
          {cols.left.map((i) => pegBtn(i, "L"))}
          {cols.right.map((i) => pegBtn(i, "R"))}
        </div>
      </div>

      {/* AUTO / MANUAL — auto detects the string you play, manual pins the selected string */}
      <div style={{ flex: "0 0 auto", display: "flex", justifyContent: "center", gap: 10, padding: "2px 0 calc(12px + env(safe-area-inset-bottom))" }}>
        <button onClick={() => setManualIdx(null)}
          style={{
            padding: "10px 30px", borderRadius: 9999, border: "1px solid", fontSize: 12, fontWeight: 700, letterSpacing: 2.5, cursor: "pointer",
            borderColor: manualIdx == null ? "#22C55E" : "#3F3F46", background: manualIdx == null ? "#22C55E" : "#18181B", color: manualIdx == null ? "#052E12" : "#A1A1AA",
          }}>
          AUTO
        </button>
        <button onClick={() => {
          if (manualIdx == null) {
            const idx = Math.max(0, Math.ceil(targets.length / 2) - 1);
            setManualIdx(idx);
            playTarget(idx);
          } else setManualIdx(null);
        }}
          style={{
            padding: "10px 30px", borderRadius: 9999, border: "1px solid", fontSize: 12, fontWeight: 700, letterSpacing: 2.5, cursor: "pointer",
            borderColor: manualIdx != null ? "#E4E4E7" : "#3F3F46", background: manualIdx != null ? "#E4E4E7" : "#18181B", color: manualIdx != null ? "#18181B" : "#A1A1AA",
          }}>
          MANUAL
        </button>
      </div>

      {/* instrument sheet (dark) — same UX as the earlier tuning picker */}
      {sheetOpen && (
        <div style={{ position: "absolute", inset: 0, zIndex: 20, background: "rgba(0,0,0,.45)" }} onClick={() => setSheetOpen(false)}>
          <div onClick={(e) => e.stopPropagation()}
            style={{
              position: "absolute", left: 0, right: 0, bottom: 0, background: "#18181B", color: "#E4E4E7",
              borderRadius: "22px 22px 0 0", boxShadow: "0 -14px 44px rgba(0,0,0,.5)", maxHeight: "74%",
              display: "flex", flexDirection: "column",
            }}>
            <div style={{ flex: "0 0 auto", display: "flex", alignItems: "center", justifyContent: "space-between", padding: "14px 18px 8px" }}>
              <b style={{ fontSize: 15, fontWeight: 700 }}>Select instrument</b>
              <button onClick={() => setSheetOpen(false)} style={{ border: "none", background: "none", fontSize: 17, color: "#A1A1AA", cursor: "pointer" }}>✕</button>
            </div>
            <div style={{ flex: "1 1 auto", minHeight: 0, overflowY: "auto", padding: "0 10px 18px", scrollbarWidth: "thin" }}>
              {TUNING_FAMILIES.filter((f) => f.key !== "chromatic").map((f) => (
                <div key={f.key}>
                  <div style={{ display: "flex", alignItems: "center", gap: 10, padding: "12px 8px", fontSize: 14, fontWeight: 600, color: "#E4E4E7" }}>
                    {f.label}
                  </div>
                  {f.heads.map((hd) => hd.tunings.map((tn) => {
                    const cur = hd.inst === instKey && tn.id === (tuning?.id);
                    return (
                      <button key={hd.inst + tn.id} onClick={() => switchTuning(hd, tn)}
                        style={{ width: "100%", display: "flex", alignItems: "center", gap: 10, padding: "10px 8px 10px 30px", border: "none", background: "none", textAlign: "left", cursor: "pointer" }}>
                        <b style={{ fontSize: 13.5, fontWeight: 600, color: cur ? "#ECBF61" : "#E4E4E7", flex: "0 0 auto" }}>{hd.fam}</b>
                        <i style={{ fontSize: 11.5, fontStyle: "normal", color: "#A1A1AA", whiteSpace: "nowrap", overflow: "hidden", textOverflow: "ellipsis" }}>
                          {tn.name} · {tn.notes.map(prettyNote).join(" ")}
                        </i>
                      </button>
                    );
                  }))}
                </div>
              ))}
            </div>
          </div>
        </div>
      )}

      <style>{`
        .gt-peg{position:absolute;transform:translateY(-50%);border-radius:50%;background:rgba(24,24,27,.92);
          border:1.5px solid #52525B;color:#E4E4E7;font-weight:700;display:flex;align-items:center;justify-content:center;
          padding:0;cursor:pointer;transition:background .12s,color .12s,border-color .12s}
        .gt-pegOn{background:#E4E4E7;border-color:#E4E4E7;color:#18181B}
        @keyframes gtpulse{0%,100%{box-shadow:0 0 0 0 rgba(236,191,97,.42)}50%{box-shadow:0 0 0 10px rgba(236,191,97,0)}}
      `}</style>
    </div>
  );
}
