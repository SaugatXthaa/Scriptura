import { useState, useMemo, useRef, useEffect, useCallback } from "react";
import { ChevronLeft, Volume2, Hand, Music as MusicIcon, Guitar as GuitarIcon, Piano as PianoIcon, AudioLines } from "lucide-react";
import { cn } from "@/lib/utils";
import { NOTE_NAMES } from "@/lib/chordData";
import { playPlucked, playPianoChord } from "@/lib/chordAudio";
import { CHORD_TYPE_LIST, CHORD_INSTRUMENTS, allVoicings, voicingMidis, gtChordSVG, pianoSVG } from "@/lib/chordVoicings";
import { useFitHeight } from "@/lib/use-fit-height";

const ROOT_SHARPS = ["C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B"];
const ROOT_FLATS = ["C", "Db", "D", "Eb", "E", "F", "Gb", "G", "Ab", "A", "Bb", "B"];
const INST_ICON = { guitar: GuitarIcon, ukulele: AudioLines, bass: MusicIcon, piano: PianoIcon };

/* GuitarTuna-style chord library that FITS the screen: one big diagram per
   chord, position dots instead of a sliding pager (nothing scrolls except
   the two chip rows), exact per-voicing audio. All four instruments. */
export default function ChordLibrary({ instrument = "guitar", onBack, isNe }) {
  const [instId, setInstId] = useState(instrument);
  const [rootIdx, setRootIdx] = useState(0);
  const [typeIdx, setTypeIdx] = useState(0);
  const [flat, setFlat] = useState(false);
  const [pos, setPos] = useState(0);
  const [showFingers, setShowFingers] = useState(true);
  const fitRef = useRef(null);
  const fitH = useFitHeight(fitRef, "chords");

  // swipeable carousels: selected chip centres itself, swiping picks the nearest centre
  const rootRowRef = useRef(null);
  const typeRowRef = useRef(null);
  const centerChip = (car, idx, smooth) => {
    if (!car) return;
    const btn = car.querySelectorAll("button")[idx];
    if (!btn) return;
    car.scrollTo({ left: btn.offsetLeft - (car.clientWidth - btn.offsetWidth) / 2, behavior: smooth ? "smooth" : "auto" });
  };
  useEffect(() => { centerChip(rootRowRef.current, rootIdx, false); }, [rootIdx, flat]);
  useEffect(() => { centerChip(typeRowRef.current, typeIdx, false); }, [typeIdx]);
  const nearestIdx = (car) => {
    if (!car) return 0;
    const mid = car.getBoundingClientRect().left + car.clientWidth / 2;
    let best = 0, bd = Infinity;
    [...car.querySelectorAll("button")].forEach((b, i) => {
      const r = b.getBoundingClientRect();
      const d = Math.abs((r.left + r.width / 2) - mid);
      if (d < bd) { bd = d; best = i; }
    });
    return best;
  };
  const onRootScroll = () => {
    clearTimeout(onRootScroll._t);
    onRootScroll._t = setTimeout(() => setRootIdx(nearestIdx(rootRowRef.current)), 90);
  };
  const onTypeScroll = () => {
    clearTimeout(onTypeScroll._t);
    onTypeScroll._t = setTimeout(() => setTypeIdx(nearestIdx(typeRowRef.current)), 90);
  };
  const onRootPick = (i) => { setRootIdx(i); centerChip(rootRowRef.current, i, true); };
  const onTypePick = (i) => { setTypeIdx(i); centerChip(typeRowRef.current, i, true); };
  // diagram swipe refs (swipe left/right = previous/next voicing)
  const swipeStart = useRef(null);
  const swipeRef = useRef(false);
  const touchStart = useRef(null);
  // slide animation when moving between voicings (swipe or dots)
  const lastPosRef = useRef(null);
  const [slideCls, setSlideCls] = useState("");
  useEffect(() => {
    const prev = lastPosRef.current;
    lastPosRef.current = pos;
    if (prev == null || pos === prev) return undefined;
    setSlideCls(pos > prev ? "cl-slide-l" : "cl-slide-r");
    const t = setTimeout(() => setSlideCls(""), 260);
    return () => clearTimeout(t);
  }, [pos]);

  const root = flat ? ROOT_FLATS[rootIdx] : ROOT_SHARPS[rootIdx];
  const type = CHORD_TYPE_LIST[typeIdx];
  const voicings = useMemo(
    () => allVoicings(instId, ROOT_SHARPS[rootIdx], type.id),
    [instId, rootIdx, type.id]
  );
  const v = voicings[Math.min(pos, voicings.length - 1)] || voicings[0];

  const play = useCallback((voicing, arpeggio = false) => {
    if (!voicing) return;
    if (voicing.piano) playPianoChord(voicing.piano.midis, { arpeggio });
    else playPlucked(voicingMidis(voicing, instId), { arpeggio, strumDelay: 0.028 });
  }, [instId]);

  // New chord: reset position and strum it once.
  useEffect(() => {
    setPos(0);
    play(voicings[0]);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [instId, rootIdx, typeIdx, flat]);

  const chordName = `${root}${type.suffix}`;
  const svgHtml = useMemo(() => {
    if (!v) return "";
    return v.piano ? pianoSVG(v.piano.midis, { width: 240 }) : gtChordSVG(v, instId, { width: 216 });
  }, [v, instId]);

  const gotoPos = (i) => { setPos(i); play(voicings[i]); };

  return (
    <div
      ref={fitRef}
      className="flex flex-col overflow-hidden bg-background"
      style={fitH ? { height: `${fitH}px` } : { height: "calc(100dvh - 105px)" }}
    >
      {/* Header — back · title · ♭/♯ */}
      <div className="flex items-center gap-2 px-3 py-2 border-b border-border/40 shrink-0">
        <button onClick={onBack} className="p-2 -ml-1 rounded-lg hover:bg-muted text-muted-foreground">
          <ChevronLeft className="w-6 h-6" />
        </button>
        <h2 className="flex-1 text-[16px] font-heading font-bold text-center truncate">
          {isNe ? "कॉर्ड लाइब्रेरी" : "Chord library"}
        </h2>
        <button
          onClick={() => setFlat((f) => !f)}
          className="w-9 h-9 rounded-lg hover:bg-muted text-foreground font-serif text-lg"
          title="Switch sharp / flat names"
        >
          {flat ? "♯" : "♭"}
        </button>
      </div>

      {/* Instrument chips */}
      <div className="flex gap-1.5 px-3 py-1.5 overflow-x-auto shrink-0 scrollbar-none">
        {Object.entries(CHORD_INSTRUMENTS).map(([id, cfg]) => {
          const Icon = INST_ICON[id] || MusicIcon;
          return (
            <button
              key={id}
              onClick={() => setInstId(id)}
              className={cn(
                "flex items-center gap-1.5 px-3 py-1.5 rounded-full text-xs font-body font-semibold shrink-0 transition-all",
                instId === id ? "bg-primary text-primary-foreground shadow-sm" : "bg-muted/40 text-muted-foreground"
              )}
            >
              <Icon className="w-3.5 h-3.5" />
              {cfg.label}
            </button>
          );
        })}
      </div>

      {/* Root letters — swipeable snap carousel, selected note centres itself */}
      <div
        ref={rootRowRef} onScroll={onRootScroll}
        className="flex items-baseline gap-x-3.5 overflow-x-auto pt-1 pb-1 shrink-0 scrollbar-none border-b border-border/25"
        style={{ scrollSnapType: "x mandatory", WebkitOverflowScrolling: "touch", overscrollBehaviorX: "contain" }}
      >
        <div className="shrink-0" style={{ width: "calc(50% - 40px)" }} />
        {ROOT_SHARPS.map((r, i) => (
          <button
            key={r}
            onClick={() => onRootPick(i)}
            className={cn(
              "shrink-0 font-serif leading-none font-semibold transition-all",
              i === rootIdx ? "text-foreground font-bold" : "text-muted-foreground/55"
            )}
            style={{ fontSize: i === rootIdx ? "clamp(25px, 7.6vw, 34px)" : "clamp(19px, 5.8vw, 26px)", scrollSnapAlign: "center" }}
          >
            {flat ? ROOT_FLATS[i] : r}
          </button>
        ))}
        <div className="shrink-0" style={{ width: "calc(50% - 40px)" }} />
      </div>

      {/* Type row — same swipeable carousel */}
      <div
        ref={typeRowRef} onScroll={onTypeScroll}
        className="flex items-center gap-x-3.5 overflow-x-auto py-1.5 shrink-0 scrollbar-none border-b border-border/25"
        style={{ scrollSnapType: "x mandatory", WebkitOverflowScrolling: "touch", overscrollBehaviorX: "contain" }}
      >
        <div className="shrink-0" style={{ width: "calc(50% - 44px)" }} />
        {CHORD_TYPE_LIST.map((t, i) => (
          <button
            key={t.id}
            onClick={() => onTypePick(i)}
            className={cn(
              "shrink-0 font-body font-semibold transition-all",
              i === typeIdx ? "text-foreground font-bold" : "text-muted-foreground"
            )}
            style={{ fontSize: i === typeIdx ? "clamp(15px, 4.4vw, 19px)" : "clamp(13px, 3.7vw, 15px)", scrollSnapAlign: "center" }}
          >
            {t.label}
          </button>
        ))}
        <div className="shrink-0" style={{ width: "calc(50% - 44px)" }} />
      </div>

      {/* One big diagram, centered — never scrolls */}
      <div className="flex-1 min-h-0 flex flex-col items-center justify-center gap-1 px-4">
        <div className="font-heading font-bold text-xl leading-tight">{chordName}</div>
        {v?.posName && <div className="text-[11px] text-muted-foreground font-body -mt-0.5">{v.posName}</div>}
        <div
          onClick={() => { if (swipeRef.current) return; play(v); }}
          onPointerDown={(e) => { swipeRef.current = null; swipeStart.current = { x: e.clientX, y: e.clientY }; }}
          onPointerUp={(e) => {
            const st = swipeStart.current;
            swipeStart.current = null;
            if (!st) return;
            const dx = e.clientX - st.x, dy = e.clientY - st.y;
            if (Math.abs(dx) < 36 || Math.abs(dx) < Math.abs(dy) * 1.2) return;
            // swipe the diagram left/right to move between voicings — no need to tap the dots
            if (dx < 0 && pos < voicings.length - 1) { swipeRef.current = true; setPos(pos + 1); }
            else if (dx > 0 && pos > 0) { swipeRef.current = true; setPos(pos - 1); }
            if (swipeRef.current) setTimeout(() => { swipeRef.current = false; }, 400);
          }}
          onTouchStart={(e) => { const t = e.changedTouches[0]; touchStart.current = { x: t.clientX, y: t.clientY }; }}
          onTouchEnd={(e) => {
            if (swipeRef.current) { touchStart.current = null; return; }
            const st = touchStart.current;
            touchStart.current = null;
            if (!st) return;
            const t = e.changedTouches[0];
            const dx = t.clientX - st.x, dy = t.clientY - st.y;
            if (Math.abs(dx) < 36 || Math.abs(dx) < Math.abs(dy) * 1.2) return;
            if (dx < 0 && pos < voicings.length - 1) { swipeRef.current = true; setPos(pos + 1); }
            else if (dx > 0 && pos > 0) { swipeRef.current = true; setPos(pos - 1); }
            if (swipeRef.current) setTimeout(() => { swipeRef.current = false; }, 400);
          }}
          className={`cursor-pointer active:scale-[0.98] transition-transform [&_svg]:max-h-full touch-pan-y ${slideCls}`}
          style={{ maxHeight: "100%" }}
          dangerouslySetInnerHTML={{ __html: svgHtml }}
        />
        {showFingers && v && !v.piano && v.frets?.length > 0 && (
          <p className="text-[12px] font-body text-muted-foreground">
            {v.frets.map((f) => (f < 0 ? "✕" : f === 0 ? "○" : f)).join(" ")}
            {v.barre ? ` · barre ${v.barre}` : ""}
          </p>
        )}
        {v?.piano && (
          <p className="text-[12px] font-body text-muted-foreground">
            {v.piano.midis.map((m) => NOTE_NAMES[m % 12]).join(" · ")}
          </p>
        )}
      </div>

      {/* Bottom controls — speaker · position dots · fingers */}
      <div className="shrink-0 flex items-center justify-between px-5 py-2.5 border-t border-border/40">
        <button
          onClick={() => play(voicings[pos])}
          className="w-11 h-11 rounded-2xl bg-muted/60 border border-border/40 flex items-center justify-center active:scale-95 transition-all"
          title={isNe ? "बजाउनुहोस्" : "Play chord"}
        >
          <Volume2 className="w-5 h-5 text-foreground" />
        </button>
        <div className="flex items-center gap-1.5">
          {voicings.map((_, i) => (
            <button
              key={i}
              onClick={() => gotoPos(i)}
              className={cn(
                "rounded-full transition-all",
                i === pos ? "w-2.5 h-2.5 bg-foreground" : "w-2 h-2 bg-muted-foreground/35"
              )}
              title={`Position ${i + 1}`}
            />
          ))}
        </div>
        <button
          onClick={() => setShowFingers((f) => !f)}
          className={cn(
            "w-11 h-11 rounded-2xl border flex items-center justify-center active:scale-95 transition-all",
            showFingers ? "bg-primary/10 border-primary/40 text-primary" : "bg-muted/60 border-border/40 text-muted-foreground"
          )}
          title={isNe ? "औंला नम्बर" : "Finger numbers"}
        >
          <Hand className="w-5 h-5" />
        </button>
      </div>
    </div>
  );
}
