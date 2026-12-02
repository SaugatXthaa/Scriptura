import { useState, useRef, useEffect, useCallback, useMemo } from "react";
import { Mic, MicOff, ArrowLeft, ArrowRight, Check, ChevronRight, ChevronDown } from "lucide-react";
import { autoCorrelate } from "@/lib/pitchDetect";
import { noteToFrequency, NOTE_NAMES } from "@/lib/chordData";
import { playReferenceTone } from "@/lib/chordAudio";
import { cn } from "@/lib/utils";
import { Select, SelectContent, SelectItem, SelectTrigger, SelectValue } from "@/components/ui/select";
import {
  TUNER_INSTR, TUNING_FAMILIES, splitNote, prettyNote, defaultTuning, HEADER_TO_INST,
} from "./tunerData";
import { headstockSVG } from "./headstockSvg";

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

export default function TunerView({ instrument = "guitar", compact = false }) {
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

  // ── v2: full instrument set + Select tuning flow ──
  const [instKey, setInstKey] = useState(HEADER_TO_INST[instrument] || "guitar6");
  const [tuning, setTuning] = useState(() => defaultTuning(HEADER_TO_INST[instrument] || "guitar6"));
  const [page, setPage] = useState("tuner"); // "tuner" | "select" | "family"
  const [familyKey, setFamilyKey] = useState(null);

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

  // Header switcher (Guitar / Ukulele / Piano) jumps to the matching tuner
  useEffect(() => {
    const k = HEADER_TO_INST[instrument] || "guitar6";
    setInstKey(k);
    setTuning(defaultTuning(k));
    setPage("tuner");
    setManualIdx(null);
    setAuto(true);
    setTargetNote(null);
    setCents(null);
    setInTune(false);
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
      setError("Microphone access denied. Please allow microphone permissions.");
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

  // Open the "Select tuning" browser — leave the mic like the web version
  const openSelect = (famKey = null) => {
    stop();
    setFamilyKey(famKey);
    setPage(famKey ? "family" : "select");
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
    setPage("tuner");
  };

  // ─── Gauge geometry ──────────────────────────────────────────────────────────
  const cx = 150, cy = 150, R = 112;
  const centsToAngle = (c) => Math.max(-50, Math.min(50, c || 0)) * 1.2; // ±60°
  const polar = (angleDeg, radius) => {
    const rad = ((angleDeg - 90) * Math.PI) / 180;
    return { x: cx + radius * Math.cos(rad), y: cy + radius * Math.sin(rad) };
  };
  const arcPath = (fromC, toC, radius) => {
    const a1 = polar(centsToAngle(fromC), radius);
    const a2 = polar(centsToAngle(toC), radius);
    return `M ${a1.x} ${a1.y} A ${radius} ${radius} 0 0 1 ${a2.x} ${a2.y}`;
  };
  const needleAngle = centsToAngle(cents);
  const needleTip = polar(needleAngle, R - 22);
  const needleColor = inTune ? "#22c55e" : cents === null ? "#64748b" : (cents || 0) < 0 ? "#60a5fa" : "#f87171";

  const statusText = !listening
    ? (isChromatic(instKey) ? "Tap the mic, then play any key" : "Tap the mic, then play any string")
    : cents === null
      ? (isChromatic(instKey) ? "Play a key…" : "Play a string…")
      : inTune
        ? "In tune!"
        : cents < 0 ? "Too low — tighten" : "Too high — loosen";

  // ─── Piano keyboard strip (chromatic) ────────────────────────────────────────
  const keyW = 13, whiteH = 64, blackH = 40;
  const renderPianoStrip = () => {
    const octaves = 2;
    const totalWhite = WHITE_KEYS.length * octaves;
    const w = totalWhite * keyW;
    const h = whiteH + 10;
    const whiteKeys = [];
    const blackKeys = [];
    for (let oct = 3; oct <= 4; oct++) {
      WHITE_KEYS.forEach((note, i) => {
        const idx = (oct - 3) * WHITE_KEYS.length + i;
        const targetIdx = PIANO_REFERENCE_NOTES.findIndex((n) => n.note === note && n.octave === oct);
        const isTarget = targetNote && targetNote.note === note && targetNote.octave === oct;
        const x = idx * keyW;
        whiteKeys.push(
          <g key={`w-${note}${oct}`}>
            <rect
              x={x} y={4} width={keyW - 1} height={whiteH}
              fill={isTarget ? "#22c55e" : "#e8edf2"}
              stroke="#2a3b4d" strokeWidth="0.5" rx={2}
              className="cursor-pointer"
              onClick={() => { setAuto(false); setManualIdx(targetIdx); prevTargetRef.current = null; playTarget(targetIdx); }}
            />
            <text x={x + keyW / 2 - 0.5} y={whiteH - 2} fontSize="6" fill="#64748b" textAnchor="middle" className="pointer-events-none">{note}</text>
          </g>
        );
        const blackNote = BLACK_AFTER[note];
        if (blackNote) {
          const isBlackTarget = targetNote && targetNote.note === blackNote && targetNote.octave === oct;
          blackKeys.push(
            <rect
              key={`b-${blackNote}${oct}`}
              x={x + keyW * 0.62} y={4} width={keyW * 0.7} height={blackH}
              fill={isBlackTarget ? "#22c55e" : "#16222e"}
              stroke="#2a3b4d" strokeWidth="0.4" rx={1.5}
              className="cursor-pointer"
              onClick={() => {
                const bi = PIANO_REFERENCE_NOTES.findIndex((n) => n.note === blackNote && n.octave === oct);
                setAuto(false); setManualIdx(bi); prevTargetRef.current = null; playTarget(bi);
              }}
            />
          );
        }
      });
    }
    return (
      <svg viewBox={`0 0 ${w} ${h}`} className="w-full h-auto max-w-[340px]">
        {whiteKeys}
        {blackKeys}
      </svg>
    );
  };

  // ─── Headstock + side string pills (all string instruments) ──────────────────
  const renderHeadstockBody = () => {
    const cfg = TUNER_INSTR[instKey];
    const html = headstockSVG(instKey);
    const pill = (i) => {
      const t = targets[i];
      if (!t) return null;
      const isTarget = targetNote && targetNote.note === t.note && targetNote.octave === t.octave && listening;
      const isManual = !auto && manualIdx === i;
      return (
        <button
          key={i}
          onClick={() => (auto ? playTarget(i) : selectString(i))}
          className={cn(
            "flex flex-col items-center justify-center w-11 h-12 rounded-xl border transition-all shrink-0",
            isTarget && inTune
              ? "bg-green-500 border-green-400 text-white shadow-md shadow-green-500/30"
              : isTarget
                ? "bg-[#1f3040] border-green-500/60 text-green-400"
                : isManual
                  ? "bg-[#1f3040] border-white/40 text-white"
                  : "bg-[#16222e] border-white/10 text-white/70 hover:text-white"
          )}
        >
          <span className="text-[15px] font-heading font-bold leading-none">{prettyNote(t.note)}</span>
          <span className="text-[8px] font-body opacity-60 mt-0.5">{numStrings - i}</span>
        </button>
      );
    };
    const onHeadClick = (e) => {
      const g = e.target.closest("[data-idx]");
      if (!g) return;
      const idx = Number(g.dataset.idx);
      if (targets[idx] == null) return;
      if (auto) playTarget(idx); else selectString(idx);
    };
    return (
      <div className="flex items-start justify-center gap-2 px-3 pb-3">
        <div className="flex flex-col gap-2 pt-6">{cfg.pills.left.map(pill)}</div>
        <div
          className={cn(
            "flex-1 min-w-0 flex justify-center [&_svg]:max-w-full [&_svg]:h-auto [&_svg]:max-h-[300px]",
            compact && "[&_svg]:max-h-[32vh]"
          )}
          onClick={onHeadClick}
          dangerouslySetInnerHTML={{ __html: html }}
        />
        <div className="flex flex-col gap-2 pt-6">{cfg.pills.right.map(pill)}</div>
      </div>
    );
  };

  // ─── Select tuning pages ─────────────────────────────────────────────────────
  const hexBadge = (letter) => (
    <svg width="34" height="36" viewBox="0 0 34 36" fill="none" stroke="currentColor" strokeWidth="1.6" className="text-primary shrink-0">
      <path d="M17 2 30 9.5v17L17 34 4 26.5v-17z" />
      <text x="17" y="22.5" textAnchor="middle" fontSize="13" fontWeight="700" fill="currentColor" stroke="none" fontFamily="Inter">{letter}</text>
    </svg>
  );

  const renderSelectPage = () => (
    <div className="py-3">
      <div className="flex items-center gap-2 mb-3">
        <button
          onClick={() => setPage("tuner")}
          className="w-9 h-9 rounded-lg bg-muted/40 flex items-center justify-center text-muted-foreground hover:text-foreground active:bg-muted transition-colors"
        >
          <ArrowLeft className="w-4.5 h-4.5" />
        </button>
        <h2 className="text-[15px] font-heading font-bold">Select tuning</h2>
      </div>
      <p className="text-[13px] font-heading font-bold text-foreground mb-2">All instruments</p>
      <div className="rounded-2xl border border-border/40 bg-card overflow-hidden">
        {TUNING_FAMILIES.map((f) => (
          <button
            key={f.key}
            onClick={() => openSelect(f.key)}
            className="w-full flex items-center gap-3 px-4 py-3.5 border-b border-border/30 last:border-0 hover:bg-muted/40 active:bg-muted/60 transition-colors text-left"
          >
            {hexBadge(f.hex)}
            <span className="flex-1 text-[14px] font-body font-semibold">{f.label}</span>
            <ChevronRight className="w-4 h-4 text-muted-foreground" />
          </button>
        ))}
      </div>
      <p className="text-center text-[11px] text-muted-foreground font-body mt-3 px-2">
        Every instrument uses its real concert pitches. Pick one and the tuner re-draws with its own headstock and strings.
      </p>
    </div>
  );

  const renderFamilyPage = () => {
    const fam = TUNING_FAMILIES.find((f) => f.key === familyKey);
    if (!fam) return renderSelectPage();
    return (
      <div className="py-3">
        <div className="flex items-center gap-2 mb-3">
          <button
            onClick={() => setPage("select")}
            className="w-9 h-9 rounded-lg bg-muted/40 flex items-center justify-center text-muted-foreground hover:text-foreground active:bg-muted transition-colors"
          >
            <ArrowLeft className="w-4.5 h-4.5" />
          </button>
          <h2 className="text-[15px] font-heading font-bold">{fam.label} tuning</h2>
        </div>
        <div className="rounded-2xl border border-border/40 bg-card overflow-hidden">
          {fam.heads.map((hd) =>
            hd.tunings.map((tn) => (
              <button
                key={tn.id}
                onClick={() => pickTuning(hd.inst, tn)}
                className="w-full flex items-center justify-between gap-3 px-4 py-3.5 border-b border-border/30 last:border-0 hover:bg-muted/40 active:bg-muted/60 transition-colors text-left"
              >
                <div>
                  <p className="text-[14px] font-body font-bold leading-tight">{hd.fam}</p>
                  <p className="text-[12px] font-body text-muted-foreground">{tn.name}</p>
                </div>
                <div className="flex gap-1 flex-wrap justify-end">
                  {tn.notes.slice(0, 6).map((n, i) => (
                    <span key={i} className="px-1.5 py-0.5 rounded-md bg-muted/50 text-[10px] font-body font-semibold text-foreground/70">
                      {prettyNote(n)}
                    </span>
                  ))}
                  {tn.notes.length > 6 && <span className="px-1 py-0.5 text-[10px] font-body text-muted-foreground">+{tn.notes.length - 6}</span>}
                </div>
              </button>
            ))
          )}
        </div>
      </div>
    );
  };

  // ─── Tuner page ──────────────────────────────────────────────────────────────
  const renderTunerPage = () => (
    <div className="py-3">
      {/* Instrument / tuning row — tapping opens the Select tuning browser */}
      <button
        onClick={() => openSelect()}
        className="w-full flex items-center justify-between gap-2 mb-2.5 px-4 py-3 rounded-2xl bg-card border border-border/40 hover:bg-muted/40 active:bg-muted/60 transition-colors text-left"
      >
        <div className="min-w-0">
          <p className="text-[14px] font-heading font-bold text-foreground flex items-center gap-1">
            {TUNER_INSTR[instKey].name}
            <ChevronRight className="w-3.5 h-3.5 text-muted-foreground" />
          </p>
          <p className="text-[12px] font-body text-muted-foreground truncate">
            {tuning?.name} · A4 {a4}Hz
          </p>
        </div>
        <ChevronDown className="w-4 h-4 text-muted-foreground shrink-0" />
      </button>

      {/* ── Dark tuner panel (GuitarTuna-style) ── */}
      <div className={cn(
        "relative rounded-3xl overflow-hidden transition-colors",
        "bg-[#0e1a26] border shadow-xl",
        inTune ? "border-green-500/60" : "border-white/5"
      )}>
        {inTune && (
          <div className="absolute inset-0 bg-green-500/10 pointer-events-none animate-pulse" />
        )}

        {/* Top bar: A4 + AUTO */}
        <div className="relative flex items-center gap-2 px-4 pt-4 pb-1">
          <p className="flex-1 text-xs font-body text-white/50">
            {isChromatic(instKey) ? "Chromatic · tap a key to target it" : `${tuning?.name} · ${numStrings} strings`}
          </p>
          <Select value={String(a4)} onValueChange={(v) => setA4(Number(v))}>
            <SelectTrigger className="w-20 h-9 bg-[#16222e] border-white/10 text-white text-xs font-body [&>svg]:text-white/60">
              <SelectValue />
            </SelectTrigger>
            <SelectContent className="z-[80]">
              {A4_OPTIONS.map((h) => <SelectItem key={h} value={String(h)}>{h}Hz</SelectItem>)}
            </SelectContent>
          </Select>
          {!isChromatic(instKey) && (
            <button
              onClick={() => { setAuto(!auto); if (auto) setManualIdx(null); }}
              className={cn(
                "shrink-0 h-9 px-3 rounded-lg text-[11px] font-body font-bold tracking-wide transition-colors",
                auto ? "bg-green-500 text-white shadow-sm" : "bg-[#16222e] text-white/60 border border-white/10"
              )}
            >
              AUTO
            </button>
          )}
        </div>

        {/* Gauge */}
        <div className="relative flex flex-col items-center px-4 pt-2">
          <svg viewBox="0 0 300 175" className={cn("w-full", compact ? "max-w-[270px]" : "max-w-[320px]")}>
            {/* outer arc */}
            <path d={arcPath(-50, 50, R)} fill="none" stroke="#22303d" strokeWidth="12" strokeLinecap="round" />
            {/* green in-tune zone (±10 cents) */}
            <path d={arcPath(-10, 10, R)} fill="none" stroke={inTune ? "#4ade80" : "#22c55e"} strokeWidth="12" />
            {/* ticks */}
            {[-50, -40, -30, -20, -10, 0, 10, 20, 30, 40, 50].map((c) => {
              const a1 = polar(centsToAngle(c), R - 12);
              const a2 = polar(centsToAngle(c), R + 8);
              return (
                <line
                  key={c} x1={a1.x} y1={a1.y} x2={a2.x} y2={a2.y}
                  stroke={c === 0 ? "#94a3b8" : "#3a4c5c"} strokeWidth={c % 50 === 0 ? 2 : 1}
                />
              );
            })}
            <text x={polar(-60, R + 16).x} y={polar(-60, R + 16).y + 4} fontSize="10" fill="#64748b" textAnchor="middle">-50</text>
            <text x={polar(0, R + 16).x} y={polar(0, R + 16).y + 2} fontSize="10" fill="#64748b" textAnchor="middle">0</text>
            <text x={polar(60, R + 16).x} y={polar(60, R + 16).y + 4} fontSize="10" fill="#64748b" textAnchor="middle">+50</text>
            {/* needle */}
            <line
              x1={cx} y1={cy} x2={needleTip.x} y2={needleTip.y}
              stroke={needleColor} strokeWidth="4" strokeLinecap="round"
              style={{ transition: "all 90ms linear" }}
            />
            <circle cx={cx} cy={cy} r="7" fill="#1b2a38" stroke="#3a4c5c" strokeWidth="1.5" />
            {/* big note readout */}
            <text
              x={cx} y={cy - 18} textAnchor="middle"
              fontSize="44" fontWeight="800"
              fill={inTune ? "#4ade80" : "#f1f5f9"}
            >
              {targetNote ? prettyNote(targetNote.note) : "—"}
              {targetNote && (
                <tspan fontSize="16" fill="#94a3b8" fontWeight="600">{targetNote.octave}</tspan>
              )}
            </text>
            <text x={cx} y={cy + 2} textAnchor="middle" fontSize="13"
              fill={inTune ? "#4ade80" : "#94a3b8"}>
              {cents === null ? (listening ? "listening…" : " ") : `${cents > 0 ? "+" : ""}${cents} ¢`}
            </text>
          </svg>

          {/* status line with direction hint */}
          <div className="flex items-center gap-1.5 -mt-2 mb-2">
            {!inTune && listening && cents !== null && cents < 0 && <ArrowLeft className="w-3.5 h-3.5 text-blue-400" />}
            {inTune && <Check className="w-4 h-4 text-green-400" />}
            <p className={cn("text-[13px] font-body font-medium", inTune ? "text-green-400" : "text-white/60")}>
              {statusText}
            </p>
            {!inTune && listening && cents !== null && cents > 0 && <ArrowRight className="w-3.5 h-3.5 text-red-400" />}
            {listening && detectedFreq && (
              <span className="text-[10px] font-body text-white/30 ml-1">{detectedFreq.toFixed(1)} Hz</span>
            )}
          </div>
        </div>

        {/* Headstock with pegs + string pills, or piano strip for chromatic */}
        {isChromatic(instKey) ? (
          <div className="relative overflow-x-auto scrollbar-hide px-3 pb-3 flex justify-center">
            {renderPianoStrip()}
          </div>
        ) : (
          renderHeadstockBody()
        )}

        {/* Volume meter */}
        {listening && (
          <div className="relative flex items-center gap-2 px-5 pb-3">
            <div className="flex-1 h-1.5 rounded-full bg-white/10 overflow-hidden">
              <div
                className={cn("h-full rounded-full transition-all", inTune ? "bg-green-400" : "bg-blue-400")}
                style={{ width: `${Math.round(volume * 100)}%` }}
              />
            </div>
          </div>
        )}

        {/* Bottom controls: reference tone + mic */}
        <div className={cn("relative flex items-center justify-center gap-4 pt-1", compact ? "pb-3" : "pb-5")}>
          <button
            onClick={() => {
              const idx = targetNote
                ? targets.findIndex((t) => t.note === targetNote.note && t.octave === targetNote.octave)
                : (manualIdx ?? 0);
              playTarget(Math.max(0, idx));
            }}
            className="w-11 h-11 rounded-full bg-[#16222e] border border-white/10 flex items-center justify-center hover:bg-[#1f3040] active:scale-95 transition-all"
            title="Play reference tone"
          >
            {/* tuning fork icon */}
            <svg viewBox="0 0 24 24" className="w-5 h-5" fill="none" stroke="#7dd3fc" strokeWidth="1.8" strokeLinecap="round">
              <path d="M7 3v7a5 5 0 0 0 10 0V3" />
              <path d="M12 15v6" />
              <path d="M9 21h6" />
            </svg>
          </button>
          <button
            onClick={listening ? stop : start}
            className={cn(
              "rounded-full flex items-center justify-center shadow-lg active:scale-95 transition-all",
              compact ? "w-14 h-14" : "w-16 h-16",
              listening
                ? "bg-green-500 shadow-green-500/30 hover:bg-green-400"
                : "bg-[#1f3040] border border-white/15 hover:bg-[#25394c]"
            )}
          >
            {listening ? <Mic className={compact ? "w-6 h-6 text-white" : "w-7 h-7 text-white"} /> : <MicOff className={compact ? "w-6 h-6 text-white/70" : "w-7 h-7 text-white/70"} />}
          </button>
          <div className="w-11 h-11" />
        </div>

        {error && <p className="relative text-center text-xs text-red-400 font-body pb-4 px-4">{error}</p>}
      </div>

      {/* Help text (hidden on the compact full-screen page) */}
      {!compact && (
        <p className="text-center text-[11px] text-muted-foreground font-body mt-3 px-2">
          {isChromatic(instKey)
            ? "Chromatic tuner: play any key — the dial shows the nearest note and how far off it is."
            : auto
              ? "AUTO finds the string you play. Tap a string circle or tuning peg to hear its reference pitch."
              : "Manual mode: tap a string to target it, then tune until the needle locks green."}
        </p>
      )}
    </div>
  );

  if (page === "select") return renderSelectPage();
  if (page === "family") return renderFamilyPage();
  return renderTunerPage();
}
