import { useState, useEffect, useRef, useMemo } from "react";
import { ArrowLeft, MoreVertical, Music, X, Plus, Minus, Check, Download, Printer, Settings, Youtube, Volume2, Sliders, RotateCcw } from "lucide-react";
import { cn } from "@/lib/utils";
import { DropdownMenu, DropdownMenuContent, DropdownMenuItem, DropdownMenuSeparator, DropdownMenuTrigger } from "@/components/ui/dropdown-menu";
import ChordDiagram from "./ChordDiagram";
import { getChordsForRoot } from "@/lib/chordData";

const KEYS = ["C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B"];

function transposeChord(chord, semitones) {
  if (!chord) return chord;
  // Split "root[suffix][/bass]" so both the root and the bass note transpose,
  // e.g. "Bb/F" -> "A#/F".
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

// ─── Song lyric rows loader ───────────────────────────────────────────────────
// Lyric rows ship per book as static JSON (/public/songs/lyrics-<book>.json):
//   { [songId]: { ne: [[text, [[utf16Offset, chord], ...]], ...], ro: [...] } }
// A chord sits above the character at its offset — the exact model the
// flutter_chord library renders. Rows are cached per book for the session.
const LYRICS_CACHE = {}; // book -> Promise<rows-by-id>

function fetchBookLyrics(book) {
  if (LYRICS_CACHE[book]) return LYRICS_CACHE[book];
  const base = (import.meta.env && import.meta.env.BASE_URL) || "/";
  const url = `${base.replace(/\/$/, "")}/songs/lyrics-${encodeURIComponent(book)}.json`;
  LYRICS_CACHE[book] = fetch(url).then((r) => {
    if (!r.ok) throw new Error(`HTTP ${r.status}`);
    return r.json();
  }).catch((err) => {
    delete LYRICS_CACHE[book]; // allow retry on next open
    throw err;
  });
  return LYRICS_CACHE[book];
}

// Legacy songs (Base44 entities) carry lyrics as inline-bracket text:
// "hey[Dm]he ..." -> rows with the chord above the following character.
function inlineTextToRows(text) {
  const rows = [];
  String(text || "").split(/\r?\n/).forEach((line) => {
    let buf = "";
    const chords = [];
    let i = 0;
    while (i < line.length) {
      if (line[i] === "[") {
        const end = line.indexOf("]", i);
        if (end !== -1) {
          chords.push([buf.length, line.substring(i + 1, end)]);
          i = end + 1;
          continue;
        }
      }
      buf += line[i];
      i++;
    }
    rows.push([buf, chords]);
  });
  return rows;
}

// Rows -> inline-bracket text (for download / print), chords transposed.
function rowsToInlineText(rows, transpose) {
  return rows
    .map(([text, chords]) => {
      let out = text;
      // Insert from the end so earlier offsets stay valid while splicing.
      [...(chords || [])]
        .sort((a, b) => b[0] - a[0])
        .forEach(([off, ch]) => {
          const safe = Math.min(off, out.length);
          out = out.slice(0, safe) + `[${transposeChord(ch, transpose)}]` + out.slice(safe);
        });
      return out;
    })
    .join("\n");
}

// Resolve a chord name ("Dm", "A#", "G7", "Bb/F"...) to a guitar shape.
function findChordShape(chordName) {
  const m = String(chordName || "").split("/")[0].match(/^([A-G][#b]?)(.*)$/);
  if (!m) return null;
  const flatToSharp = { Db: "C#", Eb: "D#", Gb: "F#", Ab: "G#", Bb: "A#" };
  const root = flatToSharp[m[1]] || m[1];
  const suffix = m[2].trim().toLowerCase();
  const TYPE_BY_SUFFIX = {
    "": "Major", m: "Minor", "7": "7", maj7: "Maj7", m7: "m7",
    sus4: "sus4", sus2: "sus2", dim: "dim", aug: "aug",
    "6": "6", m6: "m6", add9: "add9", m7b5: "m7b5",
  };
  const typeId = TYPE_BY_SUFFIX[suffix];
  if (!typeId) return null;
  const list = getChordsForRoot(root, "guitar");
  return list.find((c) => c.type === typeId) || null;
}

// ─── Chord-aware lyric row (flutter_chord segment model) ──────────────────────
// Each chord + the grapheme cluster it points at render as one inline-block
// column with the chord label stacked directly above its own text piece —
// flutter_chord's Wrap layout. Labels can never overlap or drift apart from
// their syllable, and when a line wraps, label and text move together.
// Grapheme segmentation keeps Devanagari matras/conjuncts from being split.
function graphemeSegmenter(text, off) {
  try {
    if (typeof Intl !== "undefined" && Intl.Segmenter) {
      const seg = new Intl.Segmenter("ne", { granularity: "grapheme" });
      let start = 0;
      for (const s of seg.segment(text)) {
        const end = start + s.segment.length;
        if (end > off) return [start, end];
        start = end;
      }
      return [start, start];
    }
  } catch (e) { /* fall through to code-unit mode */ }
  return [off, Math.min(off + 1, text.length)];
}

function buildSegments(text, chords) {
  const groups = [];
  chords.forEach((pc) => {
    const name = Array.isArray(pc) ? pc[1] : pc;
    const off = Math.min(Array.isArray(pc) ? pc[0] : 0, text.length);
    const last = groups[groups.length - 1];
    if (last && last.off === off) last.names.push(name);
    else groups.push({ off, names: [name] });
  });
  const segs = [];
  let pos = 0;
  groups.forEach((g) => {
    const [cs, ce] = g.off >= text.length ? [text.length, text.length] : graphemeSegmenter(text, g.off);
    const off = Math.max(pos, cs);
    if (off > pos) {
      segs.push({ type: "text", text: text.slice(pos, off) });
      pos = off;
    }
    const end = g.off >= text.length ? text.length : Math.max(pos, ce);
    segs.push({ type: "chord", labels: g.names, text: text.slice(off, end) });
    pos = end;
  });
  if (pos < text.length) segs.push({ type: "text", text: text.slice(pos) });
  return segs;
}

function LyricRow({ row, fontSize, isNepaliScript, transpose, showChords, onChordTap }) {
  const text = row[0] || "";
  const chords = row[1] || [];
  const hasChords = showChords && chords.length > 0;

  const segs = useMemo(
    () => (hasChords ? buildSegments(text, chords) : null),
    [text, chords, hasChords]
  );

  const textClassName = cn(
    "leading-relaxed break-words text-foreground",
    isNepaliScript ? "font-body whitespace-pre-wrap" : "font-display whitespace-pre-wrap"
  );
  const textStyle = { fontSize: `${fontSize}px`, lineHeight: `${fontSize * 1.8}px` };

  // Blank row -> vertical spacer between verse blocks.
  if (!text.trim() && !(showChords && chords.length)) {
    return <div style={{ height: `${fontSize * 0.9}px` }} />;
  }

  if (!hasChords) {
    return (
      <p className={textClassName} style={textStyle}>
        {text || "\u00A0"}
      </p>
    );
  }

  const chordFont = Math.max(11, fontSize - 4);

  return (
    <p className={textClassName} style={textStyle}>
      {segs.map((s, i) =>
        s.type === "text" ? (
          <span key={i}>{s.text}</span>
        ) : (
          <span key={i} className="inline-block">
            <button
              onClick={() => onChordTap && onChordTap(s.labels[0])}
              className="block whitespace-pre font-body font-semibold leading-none text-primary hover:text-primary/80 active:scale-95 transition-transform cursor-pointer"
              style={{ fontSize: `${chordFont}px`, height: `${chordFont * 1.4}px`, lineHeight: `${chordFont * 1.4}px` }}
            >
              {s.labels.map((l) => transposeChord(l, transpose) || l).join(" ")}
            </button>
            {s.text && <span>{s.text}</span>}
          </span>
        )
      )}
    </p>
  );
}

// Pick the view (nepali / romanized) with fallback when only one exists.
function pickRows(songData, lang) {
  if (!songData) return null;
  if (lang === "nepali") return songData.ne || songData.ro || null;
  return songData.ro || songData.ne || null;
}

export default function SongLyricsView({ song, onClose }) {
  const [songLang, setSongLang] = useState("nepali");
  const [showSettings, setShowSettings] = useState(false);
  const [transpose, setTranspose] = useState(0);
  const [autoScroll, setAutoScroll] = useState(0);
  const [fontSize, setFontSize] = useState(18);
  const [showChords, setShowChords] = useState(true);
  const [rowsData, setRowsData] = useState(null); // { ne: rows, ro: rows }
  const [rowsLoading, setRowsLoading] = useState(true);
  const [rowsError, setRowsError] = useState(null);
  const [tapChord, setTapChord] = useState(null);
  const [media, setMedia] = useState(null); // null | "audio" | "video"

  const scrollRef = useRef(null);

  // Load the render-ready rows for this song (bundled library). Songs coming
  // from the backend without a book id fall back to their inline-bracket text.
  useEffect(() => {
    let alive = true;
    setRowsLoading(true);
    setRowsError(null);

    const legacyRows = () => {
      const ne = song.nepali_lyrics ? inlineTextToRows(song.nepali_lyrics) : null;
      const ro = song.romanized_lyrics ? inlineTextToRows(song.romanized_lyrics) : null;
      if (!ne && !ro) return null;
      return { ne, ro };
    };

    const book = song.book;
    if (book && typeof book === "string") {
      fetchBookLyrics(book)
        .then((byId) => {
          if (!alive) return;
          const rows = byId[song.id];
          setRowsData(rows || legacyRows());
          if (!rows && !legacyRows()) {
            setRowsError("Lyrics not found for this song");
          }
          setRowsLoading(false);
        })
        .catch(() => {
          if (!alive) return;
          const legacy = legacyRows();
          if (legacy) setRowsData(legacy);
          else setRowsError("Could not load lyrics");
          setRowsLoading(false);
        });
    } else {
      const legacy = legacyRows();
      setRowsData(legacy);
      if (!legacy) setRowsError("Lyrics not found for this song");
      setRowsLoading(false);
    }
    return () => { alive = false; };
  }, [song.id, song.book, song.nepali_lyrics, song.romanized_lyrics]);

  useEffect(() => {
    if (autoScroll <= 0) return;
    // Speeds are 1-10. Level 1 crawls (~15 px/s — comfortably readable);
    // each step up adds ~15 px/s (level 10 ≈ 150 px/s). 40 ms ticks keep the
    // motion smooth even at the slowest level.
    const speed = Math.min(autoScroll, 10);
    const interval = setInterval(() => {
      if (scrollRef.current) {
        scrollRef.current.scrollBy({ top: speed * 0.6, behavior: "auto" });
      }
    }, 40);
    return () => clearInterval(interval);
  }, [autoScroll]);

  const rows = pickRows(rowsData, songLang);
  const title = song.title || "";
  const isNepaliScript = songLang === "nepali";

  const scale = song.main_chords || (song.chords_used && song.chords_used[0]) || "";
  const beat = song.beat || "4/4";
  const artistNames =
    song.artist_names && song.artist_names.length
      ? song.artist_names
      : song.artist
      ? [song.artist]
      : [];

  const bookLabel =
    song.book === "bhajan" ? "Bhajan"
    : song.book === "chorus" ? "Chorus"
    : song.book === "kids" ? "Baal Chorus"
    : song.book === "songs" ? "Others"
    : "Song";

  const plainLyrics = rows ? rowsToInlineText(rows, transpose) : "";

  const handleDownload = () => {
    let content = `${title}\n${bookLabel}${song.number ? " #" + song.number : ""}\nScale: ${transposeChord(scale, transpose) || scale} | Beat: ${beat}\n\n`;
    content += plainLyrics;
    const blob = new Blob([content], { type: "text/plain;charset=utf-8" });
    const url = URL.createObjectURL(blob);
    const a = document.createElement("a");
    a.href = url;
    a.download = `${song.number || ""}-${(title || "song").replace(/\s+/g, "_")}.txt`;
    a.click();
    setTimeout(() => URL.revokeObjectURL(url), 1000);
  };

  // Real HTML escaping — entities are escaped so song data can never inject
  // markup into the print document.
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
    const escapedLyrics = escapeHtml(plainLyrics);
    w.document.write(`<!DOCTYPE html><html><head><title>${safeTitle}</title>
      <style>body{font-family:serif;max-width:640px;margin:40px auto;padding:20px;line-height:1.8;color:#222}
      .hdr{text-align:center;margin-bottom:30px;border-bottom:2px solid #4CAF50;padding-bottom:15px}
      .hdr h1{margin:0 0 5px;font-size:22px}.hdr p{margin:0;font-size:13px;color:#666}
      .verse{white-space:pre-wrap;margin-bottom:12px}</style>
      </head><body><div class="hdr"><h1>${safeTitle}</h1><p>${safeMeta} &middot; Scale: ${escapeHtml(transposeChord(scale, transpose) || scale)} &middot; Beat: ${escapeHtml(beat)}</p></div>
      <div class="verse">${escapedLyrics.replace(/\n/g, "<br>")}</div>
      </body></html>`);
    w.document.close();
    w.focus();
    w.print();
  };

  const tapShape = tapChord ? findChordShape(tapChord) : null;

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
            {title}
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
            <div className="w-9 h-9 rounded-full bg-primary flex items-center justify-center text-primary-foreground font-display font-bold text-[13px] shrink-0 shadow-sm">
              {song.number || "♪"}
            </div>
            <span className="text-[12px] font-body text-muted-foreground">{bookLabel}</span>
          </div>
          {(song.video_url || song.audio_url) && (
            <div className="flex items-center gap-1">
              {song.video_url && (
                <button
                  onClick={() => setMedia(media === "video" ? null : "video")}
                  className={cn("w-9 h-9 flex items-center justify-center rounded-lg transition-colors", media === "video" ? "text-red-500 bg-red-500/10" : "text-muted-foreground hover:text-red-500 hover:bg-red-500/10")}
                  aria-label="Play video in app"
                >
                  <Youtube className="w-5 h-5" />
                </button>
              )}
              {song.audio_url && (
                <button
                  onClick={() => setMedia(media === "audio" ? null : "audio")}
                  className={cn("w-9 h-9 flex items-center justify-center rounded-lg transition-colors", media === "audio" ? "text-primary bg-primary/10" : "text-muted-foreground hover:text-primary hover:bg-primary/10")}
                  aria-label="Play audio in app"
                >
                  <Volume2 className="w-5 h-5" />
                </button>
              )}
            </div>
          )}
        </div>

        {/* Info bar: Scale | Lang toggle | Beat */}
        <div className="flex items-center justify-between px-3 sm:px-4 pb-2.5">
          <div className="text-center w-14 shrink-0">
            <p className="text-[15px] font-body font-bold text-foreground">{transposeChord(scale, transpose) || scale || "—"}</p>
            <p className="text-[10px] text-muted-foreground font-body">Scale</p>
          </div>
          <div className="flex items-center bg-muted/40 rounded-full p-0.5">
            <button
              onClick={() => setSongLang("nepali")}
              className={cn(
                "px-3.5 sm:px-4 py-1.5 rounded-full text-[12px] font-body font-semibold transition-all",
                songLang === "nepali" ? "bg-primary text-primary-foreground shadow-sm" : "text-muted-foreground"
              )}
            >
              नेपाली
            </button>
            <button
              onClick={() => setSongLang("romanized")}
              className={cn(
                "px-3.5 sm:px-4 py-1.5 rounded-full text-[12px] font-body font-semibold transition-all",
                songLang === "romanized" ? "bg-primary text-primary-foreground shadow-sm" : "text-muted-foreground"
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
        <div className="max-w-2xl mx-auto px-4 sm:px-6 py-5 pb-28">
          {/* Title */}
          <div className="text-center mb-4">
            <h2 className={cn("font-display font-bold mb-1.5", isNepaliScript ? "font-body text-[22px]" : "text-[26px]")}>
              {title}
            </h2>
            {artistNames.length > 0 && (
              <p className="text-[13px] text-muted-foreground font-body">
                {artistNames.join(", ")}
              </p>
            )}
          </div>
          {/* Lyrics rows */}
          {rowsLoading ? (
            <div className="flex flex-col items-center justify-center py-20 text-muted-foreground">
              <div className="w-8 h-8 rounded-full border-2 border-muted-foreground/30 border-t-primary animate-spin mb-3" />
              <p className="text-[13px] font-body">Loading lyrics...</p>
            </div>
          ) : rowsError && !rows ? (
            <div className="flex flex-col items-center justify-center py-20 text-muted-foreground px-4">
              <Music className="w-8 h-8 opacity-30 mb-3" />
              <p className="text-sm font-body text-center">{rowsError}</p>
            </div>
          ) : rows && rows.length > 0 ? (
            <div className="space-y-1.5">
              {rows.map((row, idx) => (
                <LyricRow
                  key={idx}
                  row={row}
                  fontSize={fontSize}
                  isNepaliScript={isNepaliScript}
                  transpose={transpose}
                  showChords={showChords}
                  onChordTap={setTapChord}
                />
              ))}
            </div>
          ) : (
            <div className="flex flex-col items-center justify-center py-20 text-muted-foreground px-4">
              <Music className="w-8 h-8 opacity-30 mb-3" />
              <p className="text-sm font-body text-center">No lyrics available in this language</p>
            </div>
          )}
        </div>
      </div>

      {/* FAB with safe area */}
      <button
        onClick={() => setShowSettings(!showSettings)}
        className="fixed bottom-5 right-4 sm:right-6 w-12 h-12 rounded-2xl bg-primary flex items-center justify-center shadow-lg shadow-primary/30 hover:bg-primary/90 active:scale-95 transition-all z-[65]"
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

      {/* Chord diagram dialog (tap a chord label) */}
      {tapChord && (
        <div
          className="fixed inset-0 z-[80] flex items-center justify-center p-6"
          onClick={() => setTapChord(null)}
        >
          <div className="absolute inset-0 bg-black/60 backdrop-blur-sm" />
          <div
            className="relative bg-card border border-border/30 rounded-3xl p-5 w-full max-w-[260px] shadow-2xl"
            onClick={(e) => e.stopPropagation()}
          >
            <div className="flex items-center justify-between mb-3">
              <span className="text-[17px] font-body font-bold text-foreground">{tapChord}</span>
              <button
                onClick={() => setTapChord(null)}
                className="w-8 h-8 flex items-center justify-center rounded-lg text-muted-foreground hover:bg-muted transition-colors"
              >
                <X className="w-5 h-5" />
              </button>
            </div>
            {tapShape ? (
              <ChordDiagram chord={tapShape} size="lg" numStrings={6} />
            ) : (
              <p className="text-[13px] text-muted-foreground font-body text-center py-8">
                No guitar diagram available for this chord
              </p>
            )}
          </div>
        </div>
      )}
      {media && <SongInlineMedia song={song} media={media} onClose={() => setMedia(null)} />}
    </div>
  );
}

// ─── In-app song media ────────────────────────────────────────────────────────
// Audio plays inside the app with a seekable player bar; YouTube videos embed
// inline in a floating panel — nothing opens externally.
function ytVideoId(url) {
  const m = String(url || "").match(/(?:youtu\.be\/|v=|shorts\/|embed\/)([A-Za-z0-9_-]{11})/);
  return m ? m[1] : null;
}

function SongInlineMedia({ song, media, onClose }) {
  const audioRef = useRef(null);
  const seekingRef = useRef(false);
  const [playing, setPlaying] = useState(false);
  const [time, setTime] = useState(0);
  const [dur, setDur] = useState(0);
  const videoId = media === "video" ? ytVideoId(song.video_url) : null;

  // Create/attach the audio element whenever the audio mode turns on.
  useEffect(() => {
    if (media !== "audio" || !song.audio_url) return;
    const au = new Audio(song.audio_url);
    au.preload = "metadata";
    audioRef.current = au;
    const onTime = () => { if (!seekingRef.current) setTime(au.currentTime); };
    const onMeta = () => setDur(au.duration || 0);
    const onEnd = () => { setPlaying(false); setTime(0); };
    const onPlay = () => setPlaying(true);
    const onPause = () => setPlaying(false);
    au.addEventListener("timeupdate", onTime);
    au.addEventListener("loadedmetadata", onMeta);
    au.addEventListener("durationchange", onMeta);
    au.addEventListener("ended", onEnd);
    au.addEventListener("play", onPlay);
    au.addEventListener("pause", onPause);
    au.play().catch(() => {});
    return () => {
      au.pause();
      au.removeEventListener("timeupdate", onTime);
      au.removeEventListener("loadedmetadata", onMeta);
      au.removeEventListener("durationchange", onMeta);
      au.removeEventListener("ended", onEnd);
      au.removeEventListener("play", onPlay);
      au.removeEventListener("pause", onPause);
      if (audioRef.current === au) audioRef.current = null;
    };
  }, [media, song.audio_url]);

  const fmt = (s) => {
    s = Math.max(0, Math.floor(s || 0));
    return `${Math.floor(s / 60)}:${String(s % 60).padStart(2, "0")}`;
  };

  if (!media) return null;

  if (media === "video") {
    return (
      <div className="fixed left-3 right-3 bottom-3 z-[80] rounded-2xl overflow-hidden bg-black border border-border shadow-2xl">
        <div className="flex items-center gap-2 px-3 py-2">
          <b className="flex-1 text-[13px] font-body text-white truncate">{song.title || "Video"}</b>
          <button onClick={onClose} className="text-white/80 hover:text-white px-2 py-1 text-[15px]" aria-label="Close video">✕</button>
        </div>
        {videoId ? (
          <div className="relative w-full pt-[56.25%] bg-black">
            <iframe
              className="absolute inset-0 w-full h-full border-0"
              src={`https://www.youtube-nocookie.com/embed/${videoId}?autoplay=1&rel=0&playsinline=1`}
              allow="autoplay; encrypted-media; picture-in-picture"
              allowFullScreen
              title={song.title || "Song video"}
            />
          </div>
        ) : (
          <a href={song.video_url} target="_blank" rel="noopener noreferrer" className="block px-4 py-6 text-center text-[13px] text-muted-foreground">
            Open video externally ↗
          </a>
        )}
      </div>
    );
  }

  // Audio bar — play/pause, times and a seek slider, like a mini music player.
  return (
    <div className="fixed left-3 right-3 bottom-3 z-[80] flex items-center gap-2.5 rounded-2xl bg-black/90 backdrop-blur px-3 py-2.5 border border-white/10 text-white">
      <button onClick={onClose} aria-label="Close player" className="text-white/80 hover:text-white shrink-0">
        <ArrowLeft className="w-5 h-5" />
      </button>
      <button
        onClick={() => {
          const au = audioRef.current;
          if (!au) return;
          if (au.paused) au.play().catch(() => {});
          else au.pause();
        }}
        aria-label={playing ? "Pause" : "Play"}
        className="shrink-0"
      >
        {playing ? (
          <span className="flex gap-[3px]">
            <span className="w-[5px] h-[18px] bg-white rounded-[1px] inline-block" />
            <span className="w-[5px] h-[18px] bg-white rounded-[1px] inline-block" />
          </span>
        ) : (
          <span className="inline-block w-0 h-0 border-y-[9px] border-y-transparent border-l-[15px] border-l-white" />
        )}
      </button>
      <span className="text-[11.5px] font-body font-semibold tabular-nums text-white/85 w-9 text-center">{fmt(time)}</span>
      <input
        type="range" min={0} max={1000} value={dur ? Math.round((time / dur) * 1000) : 0}
        onInput={(e) => { seekingRef.current = true; setTime((Number(e.target.value) / 1000) * (dur || 0)); }}
        onChange={(e) => { if (audioRef.current && dur) audioRef.current.currentTime = (Number(e.target.value) / 1000) * dur; seekingRef.current = false; }}
        className="flex-1 min-w-0 h-1.5 rounded-full bg-white/25 accent-white cursor-pointer"
        aria-label="Seek"
      />
      <span className="text-[11.5px] font-body font-semibold tabular-nums text-white/85 w-9 text-center">{dur ? fmt(dur) : "--:--"}</span>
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
                showChords ? "bg-primary text-primary-foreground shadow-sm" : "bg-muted text-muted-foreground border border-border"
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
      className="w-9 h-9 rounded-xl bg-primary text-primary-foreground flex items-center justify-center hover:bg-primary/90 active:scale-95 transition-all shrink-0"
    >
      {icon}
    </button>
  );
}
