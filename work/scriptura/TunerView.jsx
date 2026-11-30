import { useState, useRef, useEffect, useCallback } from "react";
import { Mic, MicOff, Volume2, Play } from "lucide-react";
import { autoCorrelate } from "@/lib/pitchDetect";
import { frequencyToNote, noteToFrequency, TUNING_PRESETS, UKULELE_TUNING_PRESETS, NOTE_NAMES } from "@/lib/chordData";
import { cn } from "@/lib/utils";
import { Button } from "@/components/ui/button";
import { Select, SelectContent, SelectItem, SelectTrigger, SelectValue } from "@/components/ui/select";

// Piano reference notes: 2 octaves from C3 to B4
const PIANO_REFERENCE_NOTES = [];
for (let oct = 3; oct <= 4; oct++) {
  for (const note of NOTE_NAMES) {
    PIANO_REFERENCE_NOTES.push({ note, octave: oct });
  }
}

// White/black key layout for piano keyboard
const WHITE_KEYS = ["C", "D", "E", "F", "G", "A", "B"];
const BLACK_AFTER = { "C": "C#", "D": "D#", "F": "F#", "G": "G#", "A": "A#" };

export default function TunerView({ instrument = "guitar" }) {
  const [listening, setListening] = useState(false);
  const [detectedNote, setDetectedNote] = useState(null);
  const [cents, setCents] = useState(0);
  const [volume, setVolume] = useState(0);
  const [tuningId, setTuningId] = useState(instrument === "guitar" ? "standard" : "uke-standard");
  const [a4, setA4] = useState(440);
  const [error, setError] = useState(null);
  const [pianoTarget, setPianoTarget] = useState(null);

  const audioCtxRef = useRef(null);
  const analyserRef = useRef(null);
  const streamRef = useRef(null);
  const rafRef = useRef(null);
  const bufRef = useRef(null);
  const oscRef = useRef(null);

  const presets = instrument === "guitar" ? TUNING_PRESETS : UKULELE_TUNING_PRESETS;
  const numStrings = instrument === "guitar" ? 6 : 4;
  const preset = presets.find((t) => t.id === tuningId) || presets[0];
  const targetFreqs = preset.notes.map((n) => noteToFrequency(n.note, n.octave, a4));

  // For piano: all reference notes as frequency targets
  const pianoTargetFreqs = PIANO_REFERENCE_NOTES.map((n) => noteToFrequency(n.note, n.octave, a4));

  const findClosestString = useCallback((freq) => {
    if (freq <= 0) return null;
    const targets = instrument === "piano" ? pianoTargetFreqs : targetFreqs;
    let closest = 0, minDiff = Infinity;
    targets.forEach((tf, i) => {
      const diff = Math.abs(1200 * Math.log2(freq / tf));
      if (diff < minDiff) { minDiff = diff; closest = i; }
    });
    return { index: closest, targetFreq: targets[closest], cents: Math.round(1200 * Math.log2(freq / targets[closest])) };
  }, [targetFreqs, pianoTargetFreqs, instrument]);

  // Latest settings for the rAF loop: the loop closure is created once, so it
  // reads live values through refs — changing A4/instrument while listening
  // takes effect immediately (previously it captured the stale closure).
  const a4Ref = useRef(a4);
  useEffect(() => { a4Ref.current = a4; }, [a4]);
  const instrumentRef = useRef(instrument);
  useEffect(() => { instrumentRef.current = instrument; }, [instrument]);
  const findClosestStringRef = useRef(findClosestString);
  useEffect(() => { findClosestStringRef.current = findClosestString; }, [findClosestString]);

  const update = useCallback(() => {
    if (!analyserRef.current || !bufRef.current || !audioCtxRef.current) return;
    analyserRef.current.getFloatTimeDomainData(bufRef.current);

    let rms = 0;
    for (let i = 0; i < bufRef.current.length; i++) rms += bufRef.current[i] * bufRef.current[i];
    setVolume(Math.min(1, Math.sqrt(rms / bufRef.current.length) * 4));

    const freq = autoCorrelate(bufRef.current, audioCtxRef.current.sampleRate);
    if (freq > 0 && freq < 2000) {
      const info = frequencyToNote(freq, a4Ref.current);
      const closest = findClosestStringRef.current(freq);
      if (info && closest) {
        setDetectedNote({ ...info, stringIndex: closest.index });
        setCents(closest.cents);
      }
    }
    rafRef.current = requestAnimationFrame(update);
  }, []);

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
    setDetectedNote(null);
    setVolume(0);
    setCents(0);
  }, []);

  useEffect(() => () => stop(), [stop]);

  // Play a reference tone
  const playTone = useCallback((note, octave) => {
    if (!audioCtxRef.current) {
      audioCtxRef.current = new (window.AudioContext || window.webkitAudioContext)();
    }
    const ctx = audioCtxRef.current;
    if (oscRef.current) { oscRef.current.stop(); oscRef.current = null; }
    const freq = noteToFrequency(note, octave, a4);
    const osc = ctx.createOscillator();
    const gain = ctx.createGain();
    osc.frequency.value = freq;
    osc.type = "sine";
    gain.gain.setValueAtTime(0, ctx.currentTime);
    gain.gain.linearRampToValueAtTime(0.3, ctx.currentTime + 0.02);
    gain.gain.linearRampToValueAtTime(0, ctx.currentTime + 1.5);
    osc.connect(gain);
    gain.connect(ctx.destination);
    osc.start();
    osc.stop(ctx.currentTime + 1.5);
    oscRef.current = osc;
  }, [a4]);

  useEffect(() => () => {
    if (oscRef.current) { try { oscRef.current.stop(); } catch {} }
  }, []);

  // Reset tuning when instrument changes
  useEffect(() => {
    setTuningId(instrument === "guitar" ? "standard" : "uke-standard");
    setPianoTarget(null);
  }, [instrument]);

  const needleAngle = Math.max(-50, Math.min(50, cents)) * 0.9;
  const inTune = Math.abs(cents) <= 5;

  // ─── Piano keyboard ─────────────────────────────────────────────
  const renderPianoKeyboard = () => {
    const keyW = 14;
    const whiteKeyH = 80;
    const blackKeyH = 50;
    const octaves = 2;
    const totalWhite = WHITE_KEYS.length * octaves;
    const w = totalWhite * keyW;
    const h = whiteKeyH + 16;

    // Build white keys
    const whiteKeys = [];
    for (let oct = 3; oct <= 4; oct++) {
      WHITE_KEYS.forEach((note, i) => {
        const idx = (oct - 3) * WHITE_KEYS.length + i;
        const x = idx * keyW;
        const noteLabel = note + oct;
        const isTarget = pianoTarget && pianoTarget.note === note && pianoTarget.octave === oct;
        const isDetected = detectedNote && detectedNote.note === note && detectedNote.octave === oct;
        whiteKeys.push(
          <g key={`w-${noteLabel}`}>
            <rect
              x={x} y={8} width={keyW - 1} height={whiteKeyH}
              fill={isTarget ? "#22c55e" : isDetected ? "#3b82f6" : "white"}
              stroke="#cbd5e1" strokeWidth="0.5"
              rx={2}
              className="cursor-pointer"
              onClick={() => { setPianoTarget({ note, octave: oct }); playTone(note, oct); }}
            />
            <text x={x + keyW / 2 - 0.5} y={whiteKeyH + 4} fontSize="6" fill="#94a3b8" textAnchor="middle" className="pointer-events-none">{note}</text>
          </g>
        );
      });
    }

    // Build black keys (positioned between white keys)
    const blackKeys = [];
    for (let oct = 3; oct <= 4; oct++) {
      WHITE_KEYS.forEach((note, i) => {
        const blackNote = BLACK_AFTER[note];
        if (!blackNote) return;
        const idx = (oct - 3) * WHITE_KEYS.length + i;
        const x = idx * keyW + keyW * 0.65;
        const noteLabel = blackNote + oct;
        const isTarget = pianoTarget && pianoTarget.note === blackNote && pianoTarget.octave === oct;
        const isDetected = detectedNote && detectedNote.note === blackNote && detectedNote.octave === oct;
        blackKeys.push(
          <g key={`b-${noteLabel}`}>
            <rect
              x={x} y={8} width={keyW * 0.7} height={blackKeyH}
              fill={isTarget ? "#22c55e" : isDetected ? "#3b82f6" : "#1e293b"}
              stroke="#0f172a" strokeWidth="0.3"
              rx={1.5}
              className="cursor-pointer"
              onClick={() => { setPianoTarget({ note: blackNote, octave: oct }); playTone(blackNote, oct); }}
            />
          </g>
        );
      });
    }

    return (
      <svg viewBox={`0 0 ${w} ${h}`} className="w-full h-auto max-w-full">
        {whiteKeys}
        {blackKeys}
      </svg>
    );
  };

  return (
    <div className="py-3">
      {/* Tuning mode + A4 (hidden for piano) */}
      {instrument !== "piano" && (
        <div className="flex gap-2 mb-4">
          <Select value={tuningId} onValueChange={setTuningId}>
            <SelectTrigger className="flex-1 bg-muted/40 border-border/40 text-sm font-body"><SelectValue /></SelectTrigger>
            <SelectContent>
              {presets.map((t) => <SelectItem key={t.id} value={t.id}>{t.name}</SelectItem>)}
            </SelectContent>
          </Select>
          <Select value={String(a4)} onValueChange={(v) => setA4(Number(v))}>
            <SelectTrigger className="w-24 bg-muted/40 border-border/40 text-sm font-body"><SelectValue /></SelectTrigger>
            <SelectContent>
              {[430, 432, 434, 436, 438, 440, 442, 444, 446, 448, 450].map((h) => <SelectItem key={h} value={String(h)}>{h}Hz</SelectItem>)}
            </SelectContent>
          </Select>
        </div>
      )}

      {/* A4 for piano */}
      {instrument === "piano" && (
        <div className="flex items-center justify-between mb-4 px-1">
          <p className="text-xs font-body text-muted-foreground">Tap a key to hear the reference tone</p>
          <Select value={String(a4)} onValueChange={(v) => setA4(Number(v))}>
            <SelectTrigger className="w-24 bg-muted/40 border-border/40 text-sm font-body h-8"><SelectValue /></SelectTrigger>
            <SelectContent>
              {[430, 432, 434, 436, 438, 440, 442, 444, 446, 448, 450].map((h) => <SelectItem key={h} value={String(h)}>{h}Hz</SelectItem>)}
            </SelectContent>
          </Select>
        </div>
      )}

      {/* Gauge */}
      <div className="relative flex flex-col items-center mb-4">
        <svg viewBox="0 0 240 130" className="w-full max-w-[280px]">
          <path d="M 30 115 A 90 90 0 0 1 210 115" fill="none" stroke="currentColor" strokeWidth="2" className="text-border" />
          <path d="M 100 115 A 90 90 0 0 1 140 115" fill="none" stroke="#22c55e" strokeWidth="8" />
          {[-50, -25, 0, 25, 50].map((c) => {
            const angle = (c / 50) * 60 - 90;
            const rad = (angle * Math.PI) / 180;
            const x1 = 120 + 82 * Math.cos(rad), y1 = 115 + 82 * Math.sin(rad);
            const x2 = 120 + 90 * Math.cos(rad), y2 = 115 + 90 * Math.sin(rad);
            return <line key={c} x1={x1} y1={y1} x2={x2} y2={y2} stroke="currentColor" strokeWidth="2" className="text-muted-foreground" />;
          })}
          <line
            x1="120" y1="115"
            x2={120 + 72 * Math.cos(((needleAngle / 50) * 60 - 90) * Math.PI / 180)}
            y2={115 + 72 * Math.sin(((needleAngle / 50) * 60 - 90) * Math.PI / 180)}
            stroke={inTune ? "#22c55e" : cents < 0 ? "#3b82f6" : "#ef4444"}
            strokeWidth="3" strokeLinecap="round"
            style={{ transition: "all 0.1s" }}
          />
          <circle cx="120" cy="115" r="6" className="fill-foreground" />
        </svg>

        <div className="text-center -mt-2">
          <div className="text-5xl font-heading font-bold text-foreground">
            {detectedNote ? `${detectedNote.note}${detectedNote.octave}` : pianoTarget ? `${pianoTarget.note}${pianoTarget.octave}` : "—"}
          </div>
          <div className={cn("text-sm font-body mt-1", inTune ? "text-green-500" : "text-muted-foreground")}>
            {detectedNote ? (inTune ? "✓ In Tune" : `${cents > 0 ? "+" : ""}${cents} cents`) : "Play a note"}
          </div>
        </div>
      </div>

      {/* String indicators (guitar/ukulele) */}
      {instrument !== "piano" && (
        <div className="flex justify-center gap-1.5 mb-4 flex-wrap">
          {preset.notes.map((n, i) => (
            <button
              key={i}
              onClick={() => playTone(n.note, n.octave)}
              className={cn(
                "flex flex-col items-center px-2.5 py-1.5 rounded-lg border text-xs font-body transition-colors",
                detectedNote?.stringIndex === i
                  ? inTune ? "border-green-500 bg-green-500/10 text-green-600" : "border-primary bg-primary/10 text-primary"
                  : "border-border text-muted-foreground hover:bg-muted/30"
              )}
            >
              <span className="font-semibold">{n.note}{n.octave}</span>
              <span className="text-[9px]">str {numStrings - i}</span>
            </button>
          ))}
        </div>
      )}

      {/* Piano keyboard */}
      {instrument === "piano" && (
        <div className="mb-4 overflow-x-auto scrollbar-hide">
          {renderPianoKeyboard()}
        </div>
      )}

      {/* Volume meter */}
      {listening && (
        <div className="flex items-center gap-2 mb-4">
          <Volume2 className="w-4 h-4 text-muted-foreground shrink-0" />
          <div className="flex-1 h-2 rounded-full bg-muted overflow-hidden">
            <div className="h-full bg-green-500 rounded-full transition-all" style={{ width: `${volume * 100}%` }} />
          </div>
        </div>
      )}

      {/* Mic button */}
      <div className="flex justify-center">
        <Button
          onClick={listening ? stop : start}
          variant={listening ? "destructive" : "default"}
          size="lg"
          className="rounded-full w-16 h-16 p-0"
        >
          {listening ? <MicOff className="w-6 h-6" /> : <Mic className="w-6 h-6" />}
        </Button>
      </div>

      {error && <p className="text-center text-sm text-destructive mt-3 font-body">{error}</p>}
    </div>
  );
}