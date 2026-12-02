import { useState, useMemo, useRef, useEffect, useCallback } from "react";
import {
  ChevronLeft, Volume2, Hand, Play, Music as MusicIcon, Guitar as GuitarIcon, Piano as PianoIcon, AudioLines,
} from "lucide-react";
import { cn } from "@/lib/utils";
import { NOTE_NAMES } from "@/lib/chordData";
import { playPlucked, playPianoChord } from "@/lib/chordAudio";
import { CHORD_TYPE_LIST, CHORD_INSTRUMENTS, allVoicings, voicingMidis, gtChordSVG, pianoSVG, FINGER_COLORS } from "@/lib/chordVoicings";

const ROOT_SHARPS = ["C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B"];
const ROOT_FLATS = ["C", "Db", "D", "Eb", "E", "F", "Gb", "G", "Ab", "A", "Bb", "B"];
const INST_ICON = { guitar: GuitarIcon, ukulele: AudioLines, bass: MusicIcon, piano: PianoIcon };

// GuitarTuna-style chord library: huge root letters, type row, one big diagram
// per position sliding vertically (only this list scrolls), exact per-voicing
// audio, speaker + position dots + finger-number toggle.
export default function ChordLibrary({ instrument = "guitar", onBack, isNe }) {
  const [instId, setInstId] = useState(instrument);
  const [rootIdx, setRootIdx] = useState(0); // index into ROOT_SHARPS
  const [typeIdx, setTypeIdx] = useState(0);
  const [flat, setFlat] = useState(false);
  const [pos, setPos] = useState(0);
  const [showFingers, setShowFingers] = useState(true);
  const pagerRef = useRef(null);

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

  // Reset the page slider whenever the chord changes; give a reference strum.
  useEffect(() => {
    setPos(0);
    if (pagerRef.current) pagerRef.current.scrollTop = 0;
    play(voicings[0]);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [instId, rootIdx, typeIdx, flat]);

  const onPagerScroll = () => {
    const el = pagerRef.current;
    if (!el) return;
    const i = Math.round(el.scrollTop / el.clientHeight);
    if (i !== pos && i >= 0 && i < voicings.length) setPos(i);
  };
  const gotoPos = (i) => {
    const el = pagerRef.current;
    if (el) el.scrollTo({ top: i * el.clientHeight, behavior: "smooth" });
    setPos(i);
    play(voicings[i]);
  };

  const instLabel = CHORD_INSTRUMENTS[instId]?.label || "Guitar";
  const chordName = `${root}${type.suffix}`;

  return (
    <div className="flex flex-col h-[calc(100dvh-121px)] overflow-hidden bg-background">
      {/* Header — back · title · ♭/♯ (like the reference app) */}
      <div className="flex items-center gap-2 px-3 py-2.5 border-b border-border/40 shrink-0">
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
      <div className="flex gap-1.5 px-3 py-2 overflow-x-auto shrink-0 scrollbar-none">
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

      {/* Root letters — GuitarTuna size */}
      <div className="flex items-baseline gap-x-5 overflow-x-auto px-4 pt-2 pb-2 shrink-0 scrollbar-none border-b border-border/30">
        {ROOT_SHARPS.map((r, i) => (
          <button
            key={r}
            onClick={() => setRootIdx(i)}
            className={cn(
              "shrink-0 font-serif leading-none font-semibold transition-colors",
              i === rootIdx ? "text-foreground font-bold" : "text-muted-foreground/60"
            )}
            style={{ fontSize: "clamp(34px, 11vw, 56px)" }}
          >
            {flat ? ROOT_FLATS[i] : r}
          </button>
        ))}
      </div>

      {/* Type row */}
      <div className="flex items-center gap-x-5 overflow-x-auto px-4 py-2 shrink-0 scrollbar-none border-b border-border/30">
        {CHORD_TYPE_LIST.map((t, i) => (
          <button
            key={t.id}
            onClick={() => setTypeIdx(i)}
            className={cn(
              "shrink-0 font-serif leading-none transition-colors",
              i === typeIdx ? "text-foreground font-semibold" : "text-muted-foreground/60"
            )}
            style={{ fontSize: "clamp(20px, 6.5vw, 34px)" }}
          >
            {t.label}
          </button>
        ))}
      </div>

      {/* Diagram pager — the ONLY vertically scrolling area */}
      <div
        ref={pagerRef}
        onScroll={onPagerScroll}
        className="flex-1 min-h-0 overflow-y-auto snap-y snap-mandatory overscroll-contain"
        style={{ WebkitOverflowScrolling: "touch", scrollbarWidth: "none" }}
      >
        {voicings.map((vo, i) => (
          <div key={i} className="h-full snap-start flex flex-col items-center justify-center gap-2 px-6 py-3">
            <div className="font-heading font-bold text-2xl">{chordName}</div>
            {vo.posName && <div className="text-[11px] text-muted-foreground font-body -mt-1">{vo.posName}</div>}
            {vo.piano ? (
              <div dangerouslySetInnerHTML={{ __html: pianoSVG(vo.piano.midis, { width: 240 }) }} />
            ) : (
              <div
                onClick={() => play(vo)}
                className="cursor-pointer active:scale-[0.98] transition-transform"
                dangerouslySetInnerHTML={{ __html: gtChordSVG(vo, instId, { width: 220 }) }}
              />
            )}
            {showFingers && !vo.piano && vo.frets?.length > 0 && (
              <p className="text-[12px] font-body text-muted-foreground">
                {vo.frets.map((f) => (f < 0 ? "✕" : f === 0 ? "○" : f)).join(" ")}
                {vo.barre ? ` · barre ${vo.barre}` : ""}
              </p>
            )}
          </div>
        ))}
      </div>

      {/* Bottom controls — speaker · dots · fingers (reference layout) */}
      <div className="shrink-0 flex items-center justify-between px-5 py-3 border-t border-border/40">
        <button
          onClick={() => play(voicings[pos])}
          className="w-12 h-12 rounded-2xl bg-muted/60 border border-border/40 flex items-center justify-center active:scale-95 transition-all"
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
          <button
            onClick={() => play(voicings[pos], true)}
            className="ml-2 w-8 h-8 rounded-full bg-muted/60 border border-border/40 flex items-center justify-center"
            title={isNe ? "आर्पेजियो" : "Arpeggio"}
          >
            <Play className="w-3.5 h-3.5 text-foreground" />
          </button>
        </div>
        <button
          onClick={() => setShowFingers((f) => !f)}
          className={cn(
            "w-12 h-12 rounded-2xl border flex items-center justify-center active:scale-95 transition-all",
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
