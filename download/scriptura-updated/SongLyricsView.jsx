import { useState, useEffect, useRef, useMemo, useCallback, useLayoutEffect } from "react";
import { ArrowLeft, MoreVertical, Music, X, Plus, Minus, Check, Download, Printer, Settings, Youtube, Volume2, Sliders, RotateCcw } from "lucide-react";
import { cn } from "@/lib/utils";
import { DropdownMenu, DropdownMenuContent, DropdownMenuItem, DropdownMenuSeparator, DropdownMenuTrigger } from "@/components/ui/dropdown-menu";

const KEYS = ["C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B"];

function transposeChord(chord, semitones) {
  if (!chord) return chord;
  // Split "root[suffix][/bass]" so both the root and the bass note transpose,
  // e.g. "Bb/F" -> "A#/F". Rebuilding the string (instead of a text replace)
  // guarantees only the root is rewritten, never an accidental mid-string match.
  const slashIdx = chord.indexOf("/");
  const main = slashIdx === -1 ? chord : chord.slice(0, slashIdx);
  const bass = slashIdx === -1 ? null : chord.slice(slashIdx + 1);
  const transposeOne = (note) => {
    const match = note.match(/^([A-G][#b]?)(.*)$/);
    if (!match) return note;
    const [, root, suffix] = match;
    const flatToSharp = { Db: "C#", Eb: "D#", Gb: "F#", Ab: "G#", Bb: "A#" };
    const normalized = flatToSharp[root] || root;
    const idx = KEYS.indexOf(normalized);
    if (idx === -1) return note; // unusual notes (E#, Cb...) stay unchanged
    const newIdx = (idx + semitones + KEYS.length * 4) % KEYS.length;
    return KEYS[newIdx] + suffix;
  };
  const newMain = transposeOne(main);
  if (bass === null) return newMain;
  return `${newMain}/${transposeOne(bass)}`;
}

// Split a lyric line into an ordered sequence of text pieces and [chord] markers.
// The whole line — verse/chorus number included — stays ONE continuous text row;
// chord labels are drawn above it at the measured anchor positions.
function splitChordNodes(text) {
  const nodes = []; // { type: "text", text } | { type: "chord", chord }
  let buf = "";
  let i = 0;
  while (i < text.length) {
    if (text[i] === "[") {
      const end = text.indexOf("]", i);
      if (end !== -1) {
        if (buf) {
          nodes.push({ type: "text", text: buf });
          buf = "";
        }
        nodes.push({ type: "chord", chord: text.substring(i + 1, end) });
        i = end + 1;
        continue;
      }
    }
    buf += text[i];
    i++;
  }
  if (buf) nodes.push({ type: "text", text: buf });
  return nodes;
}

// ─── Chord-aware lyric line ───────────────────────────────────────────────────
// Numbers ("1:", "९:", "कोरस :") and lyrics render in the same row; chords
// float in an overlay row directly above the words they precede. Anchors are
// zero-width inline spans inside the text flow; their pixel positions are
// measured after layout, so alignment works with any font, size and wrapping.
function LyricLine({ text, fontSize, isNepaliScript, transpose, showChords }) {
  const containerRef = useRef(null);
  const [anchors, setAnchors] = useState([]); // [{ left, top }] px, per chord
  const nodes = useMemo(() => splitChordNodes(text), [text]);
  const chords = useMemo(
    () => nodes.filter((n) => n.type === "chord" && n.chord).map((n) => n.chord),
    [nodes]
  );
  const hasChords = chords.length > 0;
  // A line that contains only chord markers (the real app's "chord row above
  // the lyric" format) renders as a compact chord row hugging the lyric line
  // below it, instead of a full-height empty text row.
  const isChordOnly = hasChords && nodes.every((n) => n.type === "chord" || !n.text.trim());

  const measure = useCallback(() => {
    const el = containerRef.current;
    if (!el || !showChords || !hasChords) {
      setAnchors((prev) => (prev.length ? [] : prev));
      return;
    }
    const cRect = el.getBoundingClientRect();
    const arr = [];
    el.querySelectorAll("[data-anchor]").forEach((a) => {
      const r = a.getBoundingClientRect();
      arr.push({ left: r.left - cRect.left, top: r.top - cRect.top });
    });
    setAnchors(arr);
  }, [showChords, hasChords]);

  useLayoutEffect(() => {
    measure();
    // Web fonts (Devanagari + display) shift glyph widths as they load.
    if (document.fonts && document.fonts.ready) {
      document.fonts.ready.then(() => measure()).catch(() => {});
    }
    const onResize = () => measure();
    window.addEventListener("resize", onResize);
    return () => window.removeEventListener("resize", onResize);
  }, [measure, text, fontSize, isNepaliScript, transpose]);

  const textClassName = cn(
    "leading-relaxed break-words text-foreground",
    isNepaliScript ? "font-body whitespace-pre-wrap" : "font-display whitespace-pre-wrap"
  );
  const textStyle = { fontSize: `${fontSize}px`, lineHeight: `${fontSize * 1.8}px` };

  if (!hasChords || !showChords) {
    // Hide chords: strip the [chord] markers so raw brackets never leak into
    // the visible lyrics.
    const bare = text.replace(/\[[^\]]*\]/g, "");
    return (
      <p className={textClassName} style={textStyle}>
        {bare || "\u00A0"}
      </p>
    );
  }

  const chordFont = Math.max(11, fontSize - 4);
  const chordH = chordFont * 1.3;
  // Extra clearance keeps chord labels clear of tall Devanagari conjuncts and
  // Latin ascenders — the previous 1px gap made chords look glued to the words.
  const padTop = isChordOnly ? 0 : chordH + 8;

  // Overlay label positions with simple collision resolution (labels can never
  // overlap horizontally within the same visual row) and a right-edge clamp so
  // trailing chord runs never overflow the container.
  const containerWidth = containerRef.current ? containerRef.current.clientWidth : Infinity;
  const labels = [];
  let lastRight = -Infinity;
  let lastTop = -1;
  chords.forEach((ch, i) => {
    if (!anchors[i]) return;
    const a = anchors[i];
    const label = transposeChord(ch, transpose) || "";
    const labelWidth = label.length * chordFont * 0.62 + 4;
    let left = Math.max(0, a.left);
    if (a.top === lastTop && left < lastRight + 6) left = lastRight + 6;
    if (left + labelWidth > containerWidth) left = Math.max(0, containerWidth - labelWidth);
    labels.push({ label, left, top: Math.max(0, isChordOnly ? a.top : a.top - chordH - 6) });
    lastRight = left + labelWidth;
    lastTop = a.top;
  });

  // Chord-only rows shrink to the chord height so the chord row sits directly
  // above its lyric line, the way the reference app lays songs out.
  const rowStyle = isChordOnly
    ? { fontSize: `${chordFont}px`, lineHeight: `${chordH}px` }
    : textStyle;

  return (
    <div ref={containerRef} className="relative" style={{ paddingTop: `${padTop}px` }}>
      {labels.map((l, i) => (
        <span
          key={i}
          className="absolute text-green-600 font-body font-semibold whitespace-pre leading-none pointer-events-none"
          style={{ left: `${l.left}px`, top: `${l.top}px`, fontSize: `${chordFont}px` }}
        >
          {l.label}
        </span>
      ))}
      <p className={textClassName} style={rowStyle}>
        {nodes.map((n, i) =>
          n.type === "text" ? (
            <span key={i}>{n.text}</span>
          ) : (
            <span
              key={i}
              data-anchor
              // align-top pins the zero-height box to the TOP of the line box,
              // so the measured anchor position marks the text row's top edge
              // (default baseline alignment measured ~20px lower, which pushed
              // chord labels down into the lyrics).
              className="inline-block w-0 h-0 align-top overflow-visible"
            />
          )
        )}
      </p>
    </div>
  );
}

export default function SongLyricsView({ song, onClose }) {
  const [songLang, setSongLang] = useState("nepali");
  const [showSettings, setShowSettings] = useState(false);
  const [transpose, setTranspose] = useState(0);
  const [autoScroll, setAutoScroll] = useState(0);
  const [fontSize, setFontSize] = useState(18);
  const [showChords, setShowChords] = useState(true);

  const scrollRef = useRef(null);

  useEffect(() => {
    if (autoScroll <= 0) return;
    // Speeds are 1-10; scroll ~4px per tick at 50ms => speed 1 ≈ 80 px/s,
    // speed 10 ≈ 800 px/s. (The old 1-3 px/s was imperceptible.)
    const speed = Math.min(autoScroll, 10);
    const interval = setInterval(() => {
      if (scrollRef.current) {
        scrollRef.current.scrollBy({ top: speed * 4, behavior: "auto" });
      }
    }, 50);
    return () => clearInterval(interval);
  }, [autoScroll]);

  // Songs may only carry one language (e.g. #21 romanized-only, #47 Nepali-only).
  // Fall back to whichever lyrics exist so no toggle shows a blank page.
  const lyrics = songLang === "nepali"
    ? song.nepali_lyrics || song.romanized_lyrics || ""
    : song.romanized_lyrics || song.nepali_lyrics || "";
  const title = song.title || "";
  const isNepaliScript = songLang === "nepali";

  const scale = song.main_chords || (song.chords_used && song.chords_used[0]) || "";
  const beat = song.beat || "4/4";

  const bookLabel =
    song.book === "bhajan" ? "Bhajan"
    : song.book === "chorus" ? "Chorus"
    : song.book === "kids" ? "Baal Chorus"
    : song.book === "songs" ? "Others"
    : "Song";

  const handleDownload = () => {
    let content = `${title}\n${bookLabel}${song.number ? " #" + song.number : ""}\nScale: ${scale} | Beat: ${beat}\n\n`;
    content += lyrics;
    const blob = new Blob([content], { type: "text/plain;charset=utf-8" });
    const url = URL.createObjectURL(blob);
    const a = document.createElement("a");
    a.href = url;
    a.download = `${song.number || ""}-${(title || "song").replace(/\s+/g, "_")}.txt`;
    a.click();
    // Revoke on the next tick — revoking synchronously can abort the download
    // in some browsers.
    setTimeout(() => URL.revokeObjectURL(url), 1000);
  };

  // Real HTML escaping — the previous "escape" replaced & with &, < with < etc.
  // (entities decoded to literals), which injected raw song data into the
  // print document unescaped.
  const escapeHtml = (s) =>
    String(s)
      .replace(/&/g, "&amp;")
      .replace(/</g, "&lt;")
      .replace(/>/g, "&gt;")
      .replace(/"/g, "&quot;");

  const handlePrint = () => {
    const w = window.open("", "_blank");
    if (!w) return;
    const safeTitle = escapeHtml(title);
    const safeMeta = escapeHtml(`${bookLabel}${song.number ? " #" + song.number : ""}`);
    const escapedLyrics = escapeHtml(lyrics);
    w.document.write(`<!DOCTYPE html><html><head><title>${safeTitle}</title>
      <style>body{font-family:serif;max-width:640px;margin:40px auto;padding:20px;line-height:1.8;color:#222}
      .hdr{text-align:center;margin-bottom:30px;border-bottom:2px solid #4CAF50;padding-bottom:15px}
      .hdr h1{margin:0 0 5px;font-size:22px}.hdr p{margin:0;font-size:13px;color:#666}
      .verse{white-space:pre-wrap;margin-bottom:12px}</style>
      </head><body><div class="hdr"><h1>${safeTitle}</h1><p>${safeMeta} &middot; Scale: ${escapeHtml(scale)} &middot; Beat: ${escapeHtml(beat)}</p></div>
      <div class="verse">${escapedLyrics.replace(/\n/g, "<br>")}</div>
      </body></html>`);
    w.document.close();
    w.focus();
    w.print();
  };

  const renderLine = (text, key) => (
    <LyricLine
      text={text}
      key={key}
      fontSize={fontSize}
      isNepaliScript={isNepaliScript}
      transpose={transpose}
      showChords={showChords}
    />
  );

  return (
    <div className="fixed inset-0 z-[60] bg-background flex flex-col">
      {/* Header with safe area */}
      <div className="shrink-0 safe-pt bg-background/95 backdrop-blur-md border-b border-border/20">
        <div className="flex items-center justify-between px-3 sm:px-4 py-2.5">
          <button
            onClick={onClose}
            className="w-9 h-9 flex items-center justify-center -ml-1 rounded-lg text-muted-foreground hover:bg-muted/50 active:bg-muted transition-colors"
          >
            <ArrowLeft className="w-5 h-5" />
          </button>
          <h1 className="font-body font-semibold text-[15px] text-foreground truncate max-w-[45%] text-center">
            {song.title || `Song ${song.number || ""}`}
          </h1>
          <DropdownMenu>
            <DropdownMenuTrigger asChild>
              <button className="w-9 h-9 -mr-1 flex items-center justify-center rounded-lg text-muted-foreground hover:bg-muted/50 active:bg-muted transition-colors">
                <MoreVertical className="w-5 h-5" />
              </button>
            </DropdownMenuTrigger>
            <DropdownMenuContent align="end" className="z-[70] min-w-[220px]">
              {/* Transpose controls */}
              <div className="px-2 py-1.5">
                <label className="text-[11px] font-body text-muted-foreground uppercase tracking-wide block mb-1.5">Transpose</label>
                <div className="flex items-center gap-2">
                  <button
                    onClick={() => setTranspose(transpose - 1)}
                    className="w-8 h-8 rounded-lg bg-muted flex items-center justify-center hover:bg-muted/70 transition-colors"
                  >
                    <Minus className="w-4 h-4" />
                  </button>
                  <span className="flex-1 text-center text-sm font-body font-bold text-foreground">
                    {transpose > 0 ? `+${transpose}` : transpose}
                  </span>
                  <button
                    onClick={() => setTranspose(transpose + 1)}
                    className="w-8 h-8 rounded-lg bg-muted flex items-center justify-center hover:bg-muted/70 transition-colors"
                  >
                    <Plus className="w-4 h-4" />
                  </button>
                </div>
              </div>
              <DropdownMenuSeparator />
              {transpose !== 0 && (
                <DropdownMenuItem onClick={() => setTranspose(0)} className="text-xs">
                  <RotateCcw className="w-4 h-4 mr-2.5" />
                  Reset Transpose
                </DropdownMenuItem>
              )}
              <DropdownMenuItem onClick={() => setShowChords(!showChords)}>
                <Music className="w-4 h-4 mr-2.5" />
                {showChords ? "Hide Chords" : "Show Chords"}
              </DropdownMenuItem>
              <DropdownMenuItem onClick={handleDownload}>
                <Download className="w-4 h-4 mr-2.5" />
                Download
              </DropdownMenuItem>
              <DropdownMenuItem onClick={handlePrint}>
                <Printer className="w-4 h-4 mr-2.5" />
                Print
              </DropdownMenuItem>
              <DropdownMenuSeparator />
              <DropdownMenuItem onClick={() => setShowSettings(true)}>
                <Settings className="w-4 h-4 mr-2.5" />
                Settings
              </DropdownMenuItem>
            </DropdownMenuContent>
          </DropdownMenu>
        </div>

        {/* Metadata bar */}
        <div className="flex items-center justify-between px-3 sm:px-4 pb-2.5">
          <div className="flex items-center gap-2.5">
            <div className="w-9 h-9 rounded-full bg-gradient-to-br from-green-500 to-green-600 flex items-center justify-center text-white font-display font-bold text-[13px] shrink-0 shadow-sm">
              {song.number || "♪"}
            </div>
            <span className="text-[12px] font-body text-muted-foreground">{bookLabel}</span>
          </div>
          {(song.video_url || song.audio_url) && (
            <div className="flex items-center gap-1">
              {song.video_url && (
                <a href={song.video_url} target="_blank" rel="noopener noreferrer" className="w-9 h-9 flex items-center justify-center rounded-lg text-muted-foreground hover:text-red-500 hover:bg-red-500/10 transition-colors">
                  <Youtube className="w-5 h-5" />
                </a>
              )}
              {song.audio_url && (
                <a href={song.audio_url} target="_blank" rel="noopener noreferrer" className="w-9 h-9 flex items-center justify-center rounded-lg text-muted-foreground hover:text-green-600 hover:bg-green-500/10 transition-colors">
                  <Volume2 className="w-5 h-5" />
                </a>
              )}
            </div>
          )}
        </div>

        {/* Info bar: Scale | Lang toggle | Beat */}
        <div className="flex items-center justify-between px-3 sm:px-4 pb-2.5">
          <div className="text-center w-14 shrink-0">
            <p className="text-[15px] font-body font-bold text-foreground">{scale || "—"}</p>
            <p className="text-[10px] text-muted-foreground font-body">Scale</p>
          </div>
          <div className="flex items-center bg-muted/40 rounded-full p-0.5">
            <button
              onClick={() => setSongLang("nepali")}
              className={cn(
                "px-3.5 sm:px-4 py-1.5 rounded-full text-[12px] font-body font-semibold transition-all",
                songLang === "nepali" ? "bg-green-500 text-white shadow-sm" : "text-muted-foreground"
              )}
            >
              नेपाली
            </button>
            <button
              onClick={() => setSongLang("romanized")}
              className={cn(
                "px-3.5 sm:px-4 py-1.5 rounded-full text-[12px] font-body font-semibold transition-all",
                songLang === "romanized" ? "bg-green-500 text-white shadow-sm" : "text-muted-foreground"
              )}
            >
              English
            </button>
          </div>
          <div className="text-center w-14 shrink-0">
            <p className="text-[15px] font-body font-bold text-foreground">{beat}</p>
            <p className="text-[10px] text-muted-foreground font-body">Beat</p>
          </div>
        </div>
      </div>

      {/* Lyrics */}
      <div ref={scrollRef} className="flex-1 overflow-y-auto overflow-x-hidden scrollbar-hide overscroll-contain">
        <div className="max-w-2xl mx-auto px-4 sm:px-6 py-5 pb-28 space-y-5">
          {/* Title */}
          <div className="text-center mb-4">
            <h2 className={cn("font-display font-bold mb-1.5", isNepaliScript ? "font-body text-[22px]" : "text-[26px]")}>
              {title}
            </h2>
            {song.artist_names && song.artist_names.length > 0 && (
              <p className="text-[13px] text-muted-foreground font-body">
                {song.artist_names.join(", ")}
              </p>
            )}
          </div>
          {/* Lyrics lines */}
          {lyrics.split("\n").map((line, idx) => (
            <div key={idx}>
              {renderLine(line, `l${idx}`)}
            </div>
          ))}
        </div>
      </div>

      {/* FAB with safe area */}
      <button
        onClick={() => setShowSettings(!showSettings)}
        className="fixed bottom-5 right-4 sm:right-6 w-12 h-12 rounded-2xl bg-green-500 flex items-center justify-center shadow-lg shadow-green-500/30 hover:bg-green-600 active:scale-95 transition-all z-[65]"
        style={{ marginBottom: "env(safe-area-inset-bottom, 0px)" }}
      >
        <Sliders className="w-5 h-5 text-white" />
      </button>

      {/* Settings overlay */}
      {showSettings && (
        <SettingsOverlay
          transpose={transpose}
          setTranspose={setTranspose}
          autoScroll={autoScroll}
          setAutoScroll={setAutoScroll}
          fontSize={fontSize}
          setFontSize={setFontSize}
          showChords={showChords}
          setShowChords={setShowChords}
          onClose={() => setShowSettings(false)}
        />
      )}
    </div>
  );
}

function SettingsOverlay({ transpose, setTranspose, autoScroll, setAutoScroll, fontSize, setFontSize, showChords, setShowChords, onClose }) {
  return (
    <div className="fixed inset-0 z-[70] flex items-end" onClick={onClose}>
      <div className="absolute inset-0 bg-black/50 backdrop-blur-sm" />
      <div
        className="relative w-full bg-card border-t border-border/20 rounded-t-3xl p-4 sm:p-5 space-y-4 max-w-2xl mx-auto shadow-2xl safe-pb safe-pl safe-pr"
        onClick={(e) => e.stopPropagation()}
      >
        {/* Drag handle */}
        <div className="w-10 h-1 rounded-full bg-muted-foreground/30 mx-auto mb-3" />
        <div className="flex items-center justify-between mb-1">
          <span className="text-[15px] font-body font-semibold text-foreground">Settings</span>
          <button onClick={onClose} className="w-8 h-8 flex items-center justify-center rounded-lg text-muted-foreground hover:bg-muted transition-colors">
            <X className="w-5 h-5" />
          </button>
        </div>

        <div className="grid grid-cols-2 gap-3">
          <SettingCard label="Transpose">
            <div className="flex items-center gap-2">
              <StepperButton onClick={() => setTranspose(transpose - 1)} icon={<Minus className="w-4 h-4" />} />
              <span className="flex-1 text-center text-[15px] font-body font-bold text-foreground">{transpose}</span>
              <StepperButton onClick={() => setTranspose(transpose + 1)} icon={<Plus className="w-4 h-4" />} />
            </div>
          </SettingCard>
          <SettingCard label="Auto Scroll">
            <div className="flex items-center gap-2">
              <StepperButton onClick={() => setAutoScroll(Math.max(0, autoScroll - 1))} icon={<Minus className="w-4 h-4" />} />
              <span className="flex-1 text-center text-[15px] font-body font-bold text-foreground">{autoScroll}</span>
              <StepperButton onClick={() => setAutoScroll(autoScroll + 1)} icon={<Plus className="w-4 h-4" />} />
            </div>
          </SettingCard>
          <SettingCard label="Font Size">
            <div className="flex items-center gap-2">
              <StepperButton onClick={() => setFontSize(Math.max(12, fontSize - 1))} icon={<Minus className="w-4 h-4" />} />
              <span className="flex-1 text-center text-[15px] font-body font-bold text-foreground">{fontSize}</span>
              <StepperButton onClick={() => setFontSize(Math.min(32, fontSize + 1))} icon={<Plus className="w-4 h-4" />} />
            </div>
          </SettingCard>
          <SettingCard label="Show Chords">
            <button
              onClick={() => setShowChords(!showChords)}
              className={cn(
                "h-9 w-9 rounded-xl flex items-center justify-center transition-all",
                showChords ? "bg-green-500 text-white shadow-sm" : "bg-muted text-muted-foreground border border-border"
              )}
            >
              {showChords && <Check className="w-4 h-4" />}
            </button>
          </SettingCard>
        </div>
      </div>
    </div>
  );
}

function SettingCard({ label, children }) {
  return (
    <div className="bg-muted/30 rounded-2xl p-3">
      <label className="text-[11px] font-body text-muted-foreground mb-2.5 block uppercase tracking-wide">{label}</label>
      {children}
    </div>
  );
}

function StepperButton({ onClick, icon }) {
  return (
    <button
      onClick={onClick}
      className="w-9 h-9 rounded-xl bg-green-500 text-white flex items-center justify-center hover:bg-green-600 active:scale-95 transition-all shrink-0"
    >
      {icon}
    </button>
  );
}