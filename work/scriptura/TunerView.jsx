import { useState, useRef, useEffect, useCallback, useMemo } from "react";
import { autoCorrelate } from "@/lib/pitchDetect";
import { noteToFrequency, NOTE_NAMES } from "@/lib/chordData";
import { playReferenceTone } from "@/lib/chordAudio";
import {
  TUNER_INSTR, TUNING_FAMILIES, splitNote, prettyNote, defaultTuning, HEADER_TO_INST,
} from "./tunerData";
import { headstockSVG } from "./headstockSvg";
import HEADSTOCK_IMAGES from "./headstockImages";

/* Guitar Tuner App — same-to-same port of the reference light design:
   dark gauge panel with ±50-cent needle, translucent headstock photo flanked
   by string letter buttons, Manual/Auto pills, a chromatic piano strip, and
   an inner Metronome/Tuner/Chromatic tab bar. The mic/pitch engine
   (getUserMedia → analyser → autoCorrelate, smoothing + streak lock) is
   unchanged. Fits one screen — no scrolling. */

// Piano reference notes: 2 octaves from C3 to B4 (chromatic targets)
const PIANO_REFERENCE_NOTES = [];
for (let oct = 3; oct <= 4; oct++) {
  for (const note of NOTE_NAMES) {
    PIANO_REFERENCE_NOTES.push({ note, octave: oct });
  }
}

// White/black key layout for the piano target strip
const WHITE_KEYS = ["C", "D", "E", "F", "G", "A", "B"];
const BLACK_AFTER = { C: "C#", D: "D#", F: "F#", G: "G#", A: "A#" };

const A4_OPTIONS = [430, 432, 434, 436, 438, 440, 442, 444, 446, 448, 450];

const isChromatic = (k) => TUNER_INSTR[k]?.head === "none";

// headstock photo key per instrument head (fallback = drawn SVG)
const HEADSTOCK_KEY = {
  acoustic: "guitar6", ukulele: "uke", jbass: "bass4",
  electric7: "guitar7", black12: "guitar12", modern5: "bass5",
};

// string-button columns: middle strings on the left (top→bottom: …D A E),
// remaining on the right (top→bottom: G B E…) — a 6-string shows D A E | G B E
function gtStringCols(n) {
  const mid = Math.ceil(n / 2);
  const left = [], right = [];
  for (let i = mid - 1; i >= 0; i--) left.push(i);
  for (let i = mid; i < n; i++) right.push(i);
  return { left, right };
}

// gauge polar helper (cx 180, cy 168)
const gPol = (a, r) => {
  const rad = (a * Math.PI) / 180;
  return { x: 180 + r * Math.sin(rad), y: 168 - r * Math.cos(rad) };
};

export default function TunerView({ instrument = "guitar", compact = false, onOpenMetronome }) {
  const [listening, setListening] = useState(false);
  const [targetNote, setTargetNote] = useState(null); // { note, octave } of current target
  const [cents, setCents] = useState(null);           // smoothed deviation from target
  const [detectedFreq, setDetectedFreq] = useState(null);
  const [volume, setVolume] = useState(0);
  const [inTune, setInTune] = useState(false);
  const [auto, setAuto] = useState(true);
  const [manualIdx, setManualIdx] = useState(null);   // selected string / piano key
  const [a4, setA4] = useState(440);
  const [error, setError] = useState(null);
  const [sheet, setSheet] = useState(null); // null | "pick" | "settings"
  const [openFams, setOpenFams] = useState(() => {
    const k0 = HEADER_TO_INST[instrument] || "guitar6";
    const fam = TUNING_FAMILIES.find((f) => f.heads.some((h) => h.inst === k0));
    return fam ? [fam.key] : [];
  });

  // ── full instrument set + tuning picker ──
  const [instKey, setInstKey] = useState(HEADER_TO_INST[instrument] || "guitar6");
  const [tuning, setTuning] = useState(() => defaultTuning(HEADER_TO_INST[instrument] || "guitar6"));
  const gtLastInstRef = useRef("guitar6");

  const audioCtxRef = useRef(null);
  const analyserRef = useRef(null);
  const streamRef = useRef(null);
  const rafRef = useRef(null);
  const bufRef = useRef(null);
  const smoothCentsRef = useRef(null);
  const prevTargetRef = useRef(null);
  const streakRef = useRef(0);

  // live settings for the rAF loop (loop is created once; reads through refs)
  const a4Ref = useRef(a4);
  useEffect(() => { a4Ref.current = a4; }, [a4]);
  const autoRef = useRef(auto);
  useEffect(() => { autoRef.current = auto; }, [auto]);
  const manualIdxRef = useRef(manualIdx);
  useEffect(() => { manualIdxRef.current = manualIdx; }, [manualIdx]);

  // remember the last non-chromatic instrument (Tuner tab switches back to it)
  useEffect(() => {
    if (!isChromatic(instKey)) gtLastInstRef.current = instKey;
  }, [instKey]);

  // Header switcher (Guitar / Ukulele / Piano) jumps to the matching tuner
  useEffect(() => {
    const k = HEADER_TO_INST[instrument] || "guitar6";
    setInstKey(k);
    setTuning(defaultTuning(k));
    setManualIdx(null);
    setAuto(true);
    setTargetNote(null);
    setCents(null);
    setInTune(false);
    setSheet(null);
    setError(null);
  }, [instrument]);

  const numStrings = isChromatic(instKey) ? 0 : (tuning?.notes?.length || 0);

  // Target list: tuning notes for instruments, chromatic C3–B4 for the piano strip
  const targets = useMemo(() => {
    if (isChromatic(instKey)) return PIANO_REFERENCE_NOTES;
    return (tuning?.notes || []).map((n) => splitNote(n));
  }, [instKey, tuning]);

  const targetFreqs = useMemo(
    () => targets.map((n) => noteToFrequency(n.note, n.octave, a4)),
    [targets, a4]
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
    setVolume(Math.min(1, rms * 4));

    const freq = autoCorrelate(bufRef.current, audioCtxRef.current.sampleRate);
    if (freq > 0 && freq < 2000) {
      setDetectedFreq(freq);
      // resolve target: nearest (auto) or the manually selected string/key
      let idx;
      if (autoRef.current) {
        idx = findNearestTarget(freq);
      } else {
        idx = manualIdxRef.current ?? findNearestTarget(freq);
      }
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
      setError("TAP FOR MIC");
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
    setVolume(0);
    setCents(null);
    setInTune(false);
  }, []);

  useEffect(() => () => stop(), [stop]);

  const playTarget = (idx) => {
    const t = targets[idx];
    if (t) playReferenceTone(noteToFrequency(t.note, t.octave, a4));
  };

  const selectString = (idx) => {
    setAuto(false);
    setManualIdx(idx);
    prevTargetRef.current = null;
    playTarget(idx);
  };

  // switch instrument (keeps its factory-default tuning), reset detection
  const switchTuning = (inst) => {
    const head = TUNING_FAMILIES.flatMap((f) => f.heads).find((h) => h.inst === inst);
    if (!head) return;
    stop();
    setInstKey(inst);
    setTuning(head.tunings[0]);
    setAuto(true);
    setManualIdx(null);
    setTargetNote(null);
    setCents(null);
    setInTune(false);
    setError(null);
    setSheet(null);
  };

  const pickTuning = (inst, tun) => {
    stop();
    setInstKey(inst);
    setTuning(tun);
    setAuto(true);
    setManualIdx(null);
    setTargetNote(null);
    setCents(null);
    setInTune(false);
    setError(null);
    setSheet(null);
  };

  /* ── gauge geometry: arc r=118 centred 180,168, ±80° = ±50 cents ── */
  const needleDeg = cents === null ? 0 : (Math.max(-50, Math.min(50, cents)) / 50) * 80;
  const live = listening;
  const gcol = inTune ? "#5BC98A" : live ? "#F08A4B" : "#8B968C";
  const freqText = live && detectedFreq ? detectedFreq.toFixed(1) + " Hz" : live ? "…" : "";
  const statusText = !live
    ? (error || "TAP FOR MIC")
    : cents === null ? "LISTENING…" : inTune ? "PERFECT" : cents < 0 ? "PULL UP" : "PULL DOWN";
  const strText = targetNote
    ? "STRING:" + targetNote.note
    : (auto ? "AUTO" : "MANUAL");

  const gaugeTicks = [];
  for (let c = -50; c <= 50; c += 5) {
    const a = (c / 50) * 80;
    const major = c % 25 === 0;
    const p0 = gPol(a, 118 - (major ? 10 : 5));
    const p1 = gPol(a, 118);
    const lp = gPol(a, 135);
    gaugeTicks.push({ c, major, ...p0, x1: p1.x, y1: p1.y, lx: lp.x, ly: lp.y });
  }
  const arc0 = gPol(-80, 118);
  const arc1 = gPol(80, 118);

  /* ── chromatic piano strip (gtPianoSVG port) ── */
  const keyW = 14, whiteH = 64, blackH = 40;
  const pianoWhites = [];
  const pianoBlacks = [];
  for (let oct = 3; oct <= 4; oct++) {
    WHITE_KEYS.forEach((n, i) => {
      const idx = (oct - 3) * WHITE_KEYS.length + i;
      const x = idx * keyW;
      const pIdx = PIANO_REFERENCE_NOTES.findIndex((p) => p.note === n && p.octave === oct);
      const hit = targetNote && targetNote.note === n && targetNote.octave === oct;
      pianoWhites.push(
        <rect
          key={`w-${n}${oct}`} data-idx={pIdx}
          x={x} y="4" width={keyW - 1} height={whiteH} rx="2"
          fill={hit ? (inTune ? "#57C785" : "#E8402E") : "#F1F1EF"}
          stroke="#D8D8D5" style={{ cursor: "pointer" }}
          onClick={() => { if (pIdx >= 0) { setAuto(false); setManualIdx(pIdx); prevTargetRef.current = null; playTarget(pIdx); } }}
        />
      );
      const bn = BLACK_AFTER[n];
      if (bn) {
        const bIdx = PIANO_REFERENCE_NOTES.findIndex((p) => p.note === bn && p.octave === oct);
        const bHit = targetNote && targetNote.note === bn && targetNote.octave === oct;
        pianoBlacks.push(
          <rect
            key={`b-${bn}${oct}`} data-idx={bIdx}
            x={x + keyW * 0.62} y="4" width={keyW * 0.68} height={blackH} rx="1.5"
            fill={bHit ? (inTune ? "#57C785" : "#E8402E") : "#2A2A28"}
            stroke="#17181A" style={{ cursor: "pointer" }}
            onClick={() => { if (bIdx >= 0) { setAuto(false); setManualIdx(bIdx); prevTargetRef.current = null; playTarget(bIdx); } }}
          />
        );
      }
    });
  }

  /* ── string button columns ── */
  const { left: colLeft, right: colRight } = gtStringCols(numStrings);
  const renderStringCol = (idxs) => (
    <div style={{ display: "flex", flexDirection: "column", justifyContent: "space-between", alignSelf: "stretch", padding: "4px 0", flex: "0 0 auto" }}>
      {idxs.map((i) => {
        const t = targets[i];
        if (!t) return null;
        const hit = targetNote && targetNote.note === t.note && targetNote.octave === t.octave && live;
        return (
          <button
            key={i}
            onClick={() => (auto ? playTarget(i) : selectString(i))}
            style={{
              width: 46, height: 38, borderRadius: 11, background: hit ? "#E8402E" : "#fff",
              border: "1.5px solid", borderColor: hit ? "#E8402E" : "#E5E5E3",
              boxShadow: "0 2px 5px rgba(0,0,0,.08)", fontSize: 15, fontWeight: 700,
              color: hit ? "#fff" : "#17181A", display: "flex", alignItems: "center",
              justifyContent: "center", padding: 0, cursor: "pointer",
            }}
            title={`${prettyNote(t.note)}${t.octave}`}
          >
            {prettyNote(t.note)}
          </button>
        );
      })}
    </div>
  );

  const head = TUNER_INSTR[instKey]?.head;
  const imgKey = HEADSTOCK_KEY[head];
  const headstockContent = (imgKey && HEADSTOCK_IMAGES[imgKey]) ? (
    <img src={HEADSTOCK_IMAGES[imgKey]} alt={`${TUNER_INSTR[instKey]?.name || ""} headstock`}
      style={{ height: "100%", maxWidth: "46vw", objectFit: "contain", display: "block" }} />
  ) : (
    <div style={{ height: "100%", display: "flex", alignItems: "center", justifyContent: "center" }}
      dangerouslySetInnerHTML={{ __html: headstockSVG(instKey) }} />
  );

  const sheetStyle = {
    position: "absolute", left: 0, right: 0, bottom: 0, zIndex: 8, background: "#fff",
    borderRadius: "24px 24px 0 0", boxShadow: "0 -14px 44px rgba(0,0,0,.22)",
    transform: "translateY(104%)", transition: "transform .3s cubic-bezier(.2,.8,.2,1)",
    display: "flex", flexDirection: "column", maxHeight: "76%",
  };
  const openSheetStyle = { ...sheetStyle, transform: "translateY(0)" };
  const closeBtn = (
    <button onClick={() => setSheet(null)}
      style={{ border: "none", background: "none", fontSize: 17, color: "#26282B", cursor: "pointer", lineHeight: 1 }}>✕</button>
  );

  const tabBtn = (key, label, active, icon, onClick) => (
    <button key={key} onClick={onClick}
      style={{
        flex: 1, display: "flex", flexDirection: "column", alignItems: "center", gap: 3,
        fontSize: 9, fontWeight: 600, color: active ? "#E8542F" : "#A6A6A2",
        background: "none", border: "none", cursor: "pointer", padding: 0,
      }}>
      {icon}
      <span>{label}</span>
    </button>
  );

  return (
    <div className="relative w-full h-full flex flex-col overflow-hidden" style={{ background: "#FAFAF9", color: "#17181A" }}>
      {/* ── top bar: Tuner · tuning picker pill · menu ── */}
      <div style={{ flex: "0 0 auto", display: "flex", alignItems: "center", gap: 10, padding: "12px 14px 6px" }}>
        <h1 style={{ fontSize: 21, fontWeight: 800, letterSpacing: 0.2, flex: "0 0 auto", margin: 0 }}>Tuner</h1>
        <button onClick={() => setSheet("pick")}
          style={{
            flex: "1 1 auto", minWidth: 0, height: 38, border: "1.5px solid #E3E3E1", borderRadius: 9999,
            background: "#fff", display: "flex", alignItems: "center", justifyContent: "center", gap: 7,
            fontSize: 12.5, fontWeight: 600, color: "#26282B", boxShadow: "0 1px 3px rgba(0,0,0,.06)",
            padding: "0 12px", cursor: "pointer",
          }}>
          <span style={{ whiteSpace: "nowrap", overflow: "hidden", textOverflow: "ellipsis" }}>
            {TUNER_INSTR[instKey]?.name} · {tuning?.name}
          </span>
          <svg width="13" height="13" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.2" strokeLinecap="round" strokeLinejoin="round" style={{ flex: "0 0 auto" }}>
            <path d="m6 9 6 6 6-6" />
          </svg>
        </button>
        <button aria-label="Tuner settings" onClick={() => setSheet("settings")}
          style={{
            width: 34, height: 34, flex: "0 0 auto", display: "flex", alignItems: "center",
            justifyContent: "center", color: "#26282B", background: "none", border: "none", cursor: "pointer",
          }}>
          <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round">
            <path d="M4 7h16M4 12h16M4 17h16" />
          </svg>
        </button>
      </div>

      {/* ── gauge panel ── */}
      <div
        onClick={() => { if (!listening) start(); }}
        style={{
          flex: "0 0 auto", margin: "2px 12px 0", borderRadius: 20,
          background: inTune ? "#1D3B29" : "#141B15", transition: "background .35s",
          position: "relative", overflow: "hidden",
        }}
      >
        <svg viewBox="0 0 360 200" preserveAspectRatio="xMidYMid meet" style={{ display: "block", width: "100%", height: "auto" }}>
          <path d={`M ${arc0.x.toFixed(1)} ${arc0.y.toFixed(1)} A 118 118 0 1 1 ${arc1.x.toFixed(1)} ${arc1.y.toFixed(1)}`} fill="none" stroke="#39453B" strokeWidth="2" />
          {gaugeTicks.map((tk) => (
            <g key={tk.c}>
              <line x1={tk.x.toFixed(1)} y1={tk.y.toFixed(1)} x2={tk.x1.toFixed(1)} y2={tk.y1.toFixed(1)}
                stroke={tk.major ? "#93A396" : "#43503F"} strokeWidth={tk.major ? 1.8 : 1} />
              {tk.major && (
                <text x={tk.lx.toFixed(1)} y={(tk.ly + 4).toFixed(1)} fontSize="11.5" fontWeight="600"
                  fill={tk.c === 0 ? "#D7DFD8" : "#79857A"} textAnchor="middle">
                  {tk.c > 0 ? "+" + tk.c : tk.c}
                </text>
              )}
            </g>
          ))}
          <path d="M175 27 h10 l-5 7 z" fill="#9BA69C" />
          <g style={{ transform: `rotate(${needleDeg}deg)`, transformOrigin: "180px 168px", transition: "transform .12s cubic-bezier(.2,.7,.3,1)" }}>
            <line x1="180" y1="168" x2="180" y2="56" stroke="#F2F5F1" strokeWidth="2.6" strokeLinecap="round" />
          </g>
          <circle cx="180" cy="168" r="4" fill="#39453B" />
          <text x="180" y="122" textAnchor="middle" fontSize="12.5" fontWeight="500" fill={gcol}>{freqText}</text>
          <text x="180" y="150" textAnchor="middle" fontSize="23" fontWeight="800" letterSpacing="1.5" fill={gcol}>{statusText}</text>
          <text x="180" y="167" textAnchor="middle" fontSize="10.5" letterSpacing="2.2" fontWeight="600" fill={gcol}>{strText}</text>
          <text x="20" y="189" fontSize="17" fill="#6E7A6F">♭</text>
          <text x="340" y="189" fontSize="17" fill="#6E7A6F" textAnchor="end">♯</text>
        </svg>
      </div>

      {/* ── body: headstock with string buttons, or the chromatic piano strip ── */}
      {isChromatic(instKey) ? (
        <div style={{ flex: "1 1 auto", minHeight: 0, display: "flex", alignItems: "center", justifyContent: "center", padding: 4 }}>
          <svg viewBox={`0 0 ${14 * keyW} ${whiteH + 10}`} style={{ width: "min(92vw,330px)", height: "auto", maxHeight: "100%" }}>
            {pianoWhites}
            {pianoBlacks}
          </svg>
        </div>
      ) : (
        <div style={{ flex: "1 1 auto", minHeight: 0, display: "flex", alignItems: "center", justifyContent: "center", gap: 6, padding: "4px 8px" }}>
          {renderStringCol(colLeft)}
          <div style={{ height: "100%", display: "flex", alignItems: "center", justifyContent: "center", minWidth: 0, flex: "0 1 auto" }}>
            {headstockContent}
          </div>
          {renderStringCol(colRight)}
        </div>
      )}

      {/* ── Manual / Auto pills ── */}
      {!isChromatic(instKey) && (
        <div style={{ flex: "0 0 auto", display: "flex", justifyContent: "center", gap: 8, padding: "6px 0 10px" }}>
          <button
            onClick={() => { setAuto(false); if (manualIdx == null) setManualIdx(Math.max(0, Math.ceil(numStrings / 2) - 1)); }}
            style={{
              height: 34, padding: "0 20px", borderRadius: 9999, fontSize: 12.5, fontWeight: 600, border: "none", cursor: "pointer",
              background: !auto ? "#17181A" : "#EFEFED", color: !auto ? "#fff" : "#9C9C98",
            }}>
            Manual
          </button>
          <button
            onClick={() => { setAuto(true); setManualIdx(null); }}
            style={{
              height: 34, padding: "0 20px", borderRadius: 9999, fontSize: 12.5, fontWeight: 600, border: "none", cursor: "pointer",
              background: auto ? "#17181A" : "#EFEFED", color: auto ? "#fff" : "#9C9C98",
            }}>
            Auto
          </button>
        </div>
      )}

      {/* ── inner mini tabs: Metronome · Tuner · Chromatic ── */}
      <div style={{ flex: "0 0 auto", display: "flex", borderTop: "1px solid #ECECEA", background: "#fff", padding: "7px 0 calc(9px + env(safe-area-inset-bottom))" }}>
        {tabBtn("metro", "Metronome", false, (
          <svg width="19" height="19" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.7" strokeLinecap="round" strokeLinejoin="round">
            <path d="M9.2 4h5.6l3.1 15.2a1 1 0 0 1-1 1.2H7.1a1 1 0 0 1-1-1.2z" /><path d="m8.4 15.4 5.8-8" /><circle cx="14.6" cy="6.6" r="1.5" />
          </svg>
        ), () => { if (typeof onOpenMetronome === "function") onOpenMetronome(); })}
        {tabBtn("tuner", "Tuner", true, (
          <svg width="19" height="19" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.7" strokeLinecap="round">
            <path d="M7 3v7a5 5 0 0 0 10 0V3" /><path d="M12 15v6" /><path d="M9 21h6" />
          </svg>
        ), () => { if (isChromatic(instKey)) switchTuning(gtLastInstRef.current); })}
        {tabBtn("chrom", "Chromatic", false, (
          <svg width="19" height="19" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.7" strokeLinecap="round" strokeLinejoin="round">
            <circle cx="12" cy="12" r="9" /><path d="m12 12 4.5-4.5" />
          </svg>
        ), () => { if (!isChromatic(instKey)) switchTuning("chromatic"); })}
      </div>

      {/* ── select-tuning sheet (accordion families) ── */}
      <div style={sheet === "pick" ? openSheetStyle : sheetStyle}>
        <div style={{ flex: "0 0 auto", display: "flex", alignItems: "center", justifyContent: "space-between", padding: "14px 18px 8px" }}>
          <b style={{ fontSize: 15, fontWeight: 700 }}>Select tuning</b>
          {closeBtn}
        </div>
        <div style={{ flex: "1 1 auto", minHeight: 0, overflowY: "auto", padding: "0 10px 18px" }}>
          {TUNING_FAMILIES.map((f) => {
            const open = openFams.includes(f.key);
            return (
              <div key={f.key}>
                <button
                  onClick={() => setOpenFams((prev) => (prev.includes(f.key) ? prev.filter((k) => k !== f.key) : [...prev, f.key]))}
                  style={{
                    width: "100%", display: "flex", alignItems: "center", gap: 10, padding: "12px 8px",
                    border: "none", background: "none", fontSize: 14, fontWeight: 600, color: "#26282B", textAlign: "left", cursor: "pointer",
                  }}>
                  {f.label}
                  <span style={{ marginLeft: "auto", color: "#B6B6B2", display: "flex" }}>
                    <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.2" strokeLinecap="round" strokeLinejoin="round">
                      <path d={open ? "m18 15-6-6-6 6" : "m6 9 6 6 6-6"} />
                    </svg>
                  </span>
                </button>
                {open && f.heads.map((hd) =>
                  hd.tunings.map((tn) => {
                    const cur = hd.inst === instKey && tn.id === tuning?.id;
                    return (
                      <button key={tn.id} onClick={() => pickTuning(hd.inst, tn)}
                        style={{
                          width: "100%", display: "flex", alignItems: "center", gap: 10,
                          padding: "10px 8px 10px 30px", border: "none", background: "none", textAlign: "left", cursor: "pointer",
                        }}>
                        <b style={{ fontSize: 13.5, fontWeight: 600, color: cur ? "#E8542F" : "#26282B", flex: "0 0 auto" }}>{hd.fam}</b>
                        <i style={{ fontSize: 11.5, fontStyle: "normal", color: "#9C9C98", whiteSpace: "nowrap", overflow: "hidden", textOverflow: "ellipsis" }}>
                          {tn.name} · {tn.notes.map((n) => prettyNote(n)).join(" ")}
                        </i>
                      </button>
                    );
                  })
                )}
              </div>
            );
          })}
        </div>
      </div>

      {/* ── settings sheet (A4 reference) ── */}
      <div style={sheet === "settings" ? openSheetStyle : sheetStyle}>
        <div style={{ flex: "0 0 auto", display: "flex", alignItems: "center", justifyContent: "space-between", padding: "14px 18px 8px" }}>
          <b style={{ fontSize: 15, fontWeight: 700 }}>Tuner settings</b>
          {closeBtn}
        </div>
        <div style={{ flex: "1 1 auto", minHeight: 0, overflowY: "auto", padding: "0 10px 18px" }}>
          <div style={{ display: "flex", alignItems: "center", gap: 10, padding: "10px 8px" }}>
            <span style={{ fontSize: 13, fontWeight: 600 }}>A4 reference</span>
            <select value={a4} onChange={(e) => setA4(parseInt(e.target.value, 10) || 440)}
              style={{
                flex: 1, height: 40, border: "1.5px solid #E3E3E1", borderRadius: 12, background: "#fff",
                fontSize: 13, fontWeight: 600, color: "#26282B", padding: "0 8px",
              }}>
              {A4_OPTIONS.map((h) => (
                <option key={h} value={h}>{h} Hz</option>
              ))}
            </select>
          </div>
          <p style={{ fontSize: 12, color: "#9C9C98", padding: 8, lineHeight: 1.5, margin: 0 }}>
            Auto mode detects the string you play. Manual mode locks onto the string you tap — tap again to hear its reference pitch.
          </p>
        </div>
      </div>
    </div>
  );
}
