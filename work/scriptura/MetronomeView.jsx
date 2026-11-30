import { useState, useRef, useEffect, useCallback } from "react";
import { Play, Pause } from "lucide-react";
import { Button } from "@/components/ui/button";
import { cn } from "@/lib/utils";

export default function MetronomeView() {
  const [bpm, setBpm] = useState(120);
  const [playing, setPlaying] = useState(false);
  const [beat, setBeat] = useState(-1);
  const [beatsPerMeasure, setBeatsPerMeasure] = useState(4);

  const ctxRef = useRef(null);
  const timerRef = useRef(null);
  const beatRef = useRef(0);
  const nextBeatTimeRef = useRef(0);
  const scheduledRef = useRef([]); // [{ time, beat }] pending visual updates

  // Live settings for the scheduler (no restart needed when they change).
  const bpmRef = useRef(bpm);
  useEffect(() => { bpmRef.current = bpm; }, [bpm]);
  const measureRef = useRef(beatsPerMeasure);
  useEffect(() => { measureRef.current = beatsPerMeasure; }, [beatsPerMeasure]);

  // Schedule (not play) a click at an exact AudioContext time — drift-free.
  const scheduleClick = useCallback((time, isDownbeat) => {
    const ctx = ctxRef.current;
    if (!ctx) return;
    const osc = ctx.createOscillator();
    const gain = ctx.createGain();
    osc.frequency.value = isDownbeat ? 1000 : 660;
    gain.gain.setValueAtTime(0.3, time);
    gain.gain.exponentialRampToValueAtTime(0.001, time + 0.05);
    osc.connect(gain).connect(ctx.destination);
    osc.start(time);
    osc.stop(time + 0.05);
  }, []);

  // Standard lookahead scheduler: every 25 ms, queue all beats falling within
  // the next 100 ms using the audio clock, so clicks never drift.
  const scheduler = useCallback(() => {
    const ctx = ctxRef.current;
    if (!ctx) return;
    const LOOKAHEAD_S = 0.1;
    while (nextBeatTimeRef.current < ctx.currentTime + LOOKAHEAD_S) {
      scheduleClick(nextBeatTimeRef.current, beatRef.current === 0);
      scheduledRef.current.push({ time: nextBeatTimeRef.current, beat: beatRef.current });
      beatRef.current = (beatRef.current + 1) % measureRef.current;
      nextBeatTimeRef.current += 60 / bpmRef.current;
    }
    // Highlight the visual dot only when its beat time is actually reached.
    while (scheduledRef.current.length && scheduledRef.current[0].time <= ctx.currentTime) {
      const { beat: b } = scheduledRef.current.shift();
      setBeat(b);
    }
  }, [scheduleClick]);

  const start = useCallback(() => {
    if (!ctxRef.current) {
      ctxRef.current = new (window.AudioContext || window.webkitAudioContext)();
    }
    const ctx = ctxRef.current;
    if (ctx.state === "suspended") ctx.resume().catch(() => {});
    beatRef.current = 0;
    scheduledRef.current = [];
    nextBeatTimeRef.current = ctx.currentTime + 0.1;
    setPlaying(true);
    scheduler();
    timerRef.current = setInterval(scheduler, 25);
  }, [scheduler]);

  const stop = useCallback(() => {
    if (timerRef.current) { clearInterval(timerRef.current); timerRef.current = null; }
    scheduledRef.current = [];
    setPlaying(false);
    setBeat(-1);
  }, []);

  // Unmount: stop the scheduler and release the AudioContext.
  useEffect(() => () => {
    if (timerRef.current) clearInterval(timerRef.current);
    if (ctxRef.current) { ctxRef.current.close().catch(() => {}); ctxRef.current = null; }
  }, []);

  return (
    <div className="px-4 py-4 max-w-md mx-auto flex flex-col items-center">
      {/* Beat dots */}
      <div className="flex gap-3 mb-8">
        {Array.from({ length: beatsPerMeasure }).map((_, i) => (
          <div
            key={i}
            className={cn(
              "w-8 h-8 rounded-full transition-colors",
              beat === i
                ? i === 0 ? "bg-primary" : "bg-primary/60"
                : "bg-muted"
            )}
          />
        ))}
      </div>

      {/* BPM display */}
      <div className="text-center mb-6">
        <div className="text-6xl font-heading font-bold text-foreground tabular-nums">{bpm}</div>
        <div className="text-sm font-body text-muted-foreground">BPM</div>
      </div>

      {/* BPM slider */}
      <input
        type="range" min="30" max="300" value={bpm}
        onChange={(e) => setBpm(Number(e.target.value))}
        className="w-full mb-4 accent-primary"
      />

      {/* BPM presets */}
      <div className="flex gap-2 mb-6 flex-wrap justify-center">
        {[60, 80, 100, 120, 140, 160, 180].map((p) => (
          <button
            key={p}
            onClick={() => setBpm(p)}
            className={cn(
              "px-2.5 py-1 rounded-lg text-xs font-body transition-colors",
              bpm === p ? "bg-primary text-primary-foreground" : "bg-muted/40 text-muted-foreground hover:bg-muted"
            )}
          >
            {p}
          </button>
        ))}
      </div>

      {/* Time signature */}
      <div className="flex items-center gap-2 mb-6">
        <span className="text-xs font-body text-muted-foreground">Time sig:</span>
        {[2, 3, 4, 6].map((n) => (
          <button
            key={n}
            onClick={() => setBeatsPerMeasure(n)}
            className={cn(
              "px-3 py-1 rounded-lg text-sm font-body font-medium transition-colors",
              beatsPerMeasure === n ? "bg-primary text-primary-foreground" : "bg-muted/40 text-foreground hover:bg-muted"
            )}
          >
            {n}/4
          </button>
        ))}
      </div>

      {/* Play/Stop */}
      <div className="flex gap-3">
        <Button
          onClick={playing ? stop : start}
          size="lg"
          className="rounded-full w-16 h-16 p-0"
          variant={playing ? "destructive" : "default"}
        >
          {playing ? <Pause className="w-6 h-6" /> : <Play className="w-6 h-6 ml-1" />}
        </Button>
      </div>
    </div>
  );
}
