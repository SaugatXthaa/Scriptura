import { useState, useRef, useEffect, useCallback, useMemo } from "react";
import { Mic, MicOff, ArrowLeft, ArrowRight, Check } from "lucide-react";
import { autoCorrelate } from "@/lib/pitchDetect";
import { noteToFrequency, TUNING_PRESETS, UKULELE_TUNING_PRESETS, NOTE_NAMES } from "@/lib/chordData";
import { playReferenceTone } from "@/lib/chordAudio";
import { cn } from "@/lib/utils";
import { Select, SelectContent, SelectItem, SelectTrigger, SelectValue } from "@/components/ui/select";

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

export default function TunerView({ instrument = "guitar" }) {
  const [listening, setListening] = useState(false);
  const [targetNote, setTargetNote] = useState(null); // { note, octave } of current target
  const [cents, setCents] = useState(null);           // smoothed deviation from target
  const [detectedFreq, setDetectedFreq] = useState(null);
  const [volume, setVolume] = useState(0);
  const [inTune, setInTune] = useState(false);
  const [auto, setAuto] = useState(true);
  const [manualIdx, setManualIdx] = useState(null);   // selected string / piano key
  const [tuningId, setTuningId] = useState(instrument === "guitar" ? "standard" : "uke-standard");
  const [a4, setA4] = useState(440);
  const [error, setError] = useState(null);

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

  const presets = instrument === "guitar" ? TUNING_PRESETS : instrument === "ukulele" ? UKULELE_TUNING_PRESETS : [];
  const preset = presets.find((t) => t.id === tuningId) || presets[0];
  const numStrings = instrument === "guitar" ? 6 : instrument === "ukulele" ? 4 : 0;

  // Target list: strings for guitar/ukulele, chromatic C3–B4 for piano
  const targets = useMemo(() => {
    if (instrument === "piano") return PIANO_REFERENCE_NOTES;
    return (preset?.notes || []).map((n) => ({ note: n.note, octave: n.octave }));
  }, [instrument, preset]);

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

  // Reset per-instrument state
  useEffect(() => {
    setTuningId(instrument === "guitar" ? "standard" : instrument === "ukulele" ? "uke-standard" : "");
    setManualIdx(null);
    setAuto(true);
    setTargetNote(null);
    setCents(null);
    setInTune(false);
  }, [instrument]);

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
    ? (instrument === "piano" ? "Tap the mic, then play any key" : "Tap the mic, then play any string")
    : cents === null
      ? (instrument === "piano" ? "Play a key…" : "Play a string…")
      : inTune
        ? "In tune!"
        : cents < 0 ? "Too low — tighten" : "Too high — loosen";

  // ─── Piano keyboard strip ────────────────────────────────────────────────────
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

  return (
    <div className="py-3">
      {/* ── Dark tuner panel (GuitarTuna-style) ── */}
      <div className={cn(
        "relative rounded-3xl overflow-hidden transition-colors",
        "bg-[#0e1a26] border shadow-xl",
        inTune ? "border-green-500/60" : "border-white/5"
      )}>
        {inTune && (
          <div className="absolute inset-0 bg-green-500/10 pointer-events-none animate-pulse" />
        )}

        {/* Top bar: tuning preset + A4 + AUTO */}
        <div className="relative flex items-center gap-2 px-4 pt-4 pb-1">
          {instrument !== "piano" && (
            <Select value={tuningId} onValueChange={setTuningId}>
              <SelectTrigger className="flex-1 h-9 bg-[#16222e] border-white/10 text-white text-xs font-body [&>svg]:text-white/60">
                <SelectValue />
              </SelectTrigger>
              <SelectContent className="z-[80]">
                {presets.map((t) => <SelectItem key={t.id} value={t.id}>{t.name}</SelectItem>)}
              </SelectContent>
            </Select>
          )}
          {instrument === "piano" && (
            <p className="flex-1 text-xs font-body text-white/50">Chromatic · tap a key to target it</p>
          )}
          <Select value={String(a4)} onValueChange={(v) => setA4(Number(v))}>
            <SelectTrigger className="w-20 h-9 bg-[#16222e] border-white/10 text-white text-xs font-body [&>svg]:text-white/60">
              <SelectValue />
            </SelectTrigger>
            <SelectContent className="z-[80]">
              {A4_OPTIONS.map((h) => <SelectItem key={h} value={String(h)}>{h}Hz</SelectItem>)}
            </SelectContent>
          </Select>
          {instrument !== "piano" && (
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
          <svg viewBox="0 0 300 175" className="w-full max-w-[320px]">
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
              {targetNote ? targetNote.note : "—"}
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

        {/* String pills (guitar / ukulele) */}
        {instrument !== "piano" && (
          <div className="relative flex justify-center gap-1.5 px-3 pb-3 flex-wrap">
            {targets.map((t, i) => {
              const isTarget = targetNote && targetNote.note === t.note && targetNote.octave === t.octave && listening;
              const isManual = !auto && manualIdx === i;
              return (
                <button
                  key={i}
                  onClick={() => (auto ? playTarget(i) : selectString(i))}
                  className={cn(
                    "flex flex-col items-center justify-center w-11 h-12 rounded-xl border transition-all",
                    isTarget && inTune
                      ? "bg-green-500 border-green-400 text-white shadow-md shadow-green-500/30"
                      : isTarget
                        ? "bg-[#1f3040] border-green-500/60 text-green-400"
                        : isManual
                          ? "bg-[#1f3040] border-white/40 text-white"
                          : "bg-[#16222e] border-white/10 text-white/70 hover:text-white"
                  )}
                >
                  <span className="text-[15px] font-heading font-bold leading-none">{t.note}</span>
                  <span className="text-[8px] font-body opacity-60 mt-0.5">{numStrings - i}</span>
                </button>
              );
            })}
          </div>
        )}

        {/* Piano keyboard strip */}
        {instrument === "piano" && (
          <div className="relative overflow-x-auto scrollbar-hide px-3 pb-3 flex justify-center">
            {renderPianoStrip()}
          </div>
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
        <div className="relative flex items-center justify-center gap-6 pb-5 pt-1">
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
              "w-16 h-16 rounded-full flex items-center justify-center shadow-lg active:scale-95 transition-all",
              listening
                ? "bg-green-500 shadow-green-500/30 hover:bg-green-400"
                : "bg-[#1f3040] border border-white/15 hover:bg-[#25394c]"
            )}
          >
            {listening ? <Mic className="w-7 h-7 text-white" /> : <MicOff className="w-7 h-7 text-white/70" />}
          </button>
          <div className="w-11 h-11" />
        </div>

        {error && <p className="relative text-center text-xs text-red-400 font-body pb-4 px-4">{error}</p>}
      </div>

      {/* Help text */}
      <p className="text-center text-[11px] text-muted-foreground font-body mt-3 px-2">
        {instrument === "piano"
          ? "Chromatic tuner: play any key — the dial shows the nearest note and how far off it is."
          : auto
            ? "Auto mode: play any string — the tuner finds it. Tap a string pill to hear its reference pitch."
            : "Manual mode: tap a string to target it, then tune until the needle locks green."}
      </p>
    </div>
  );
}
