import { useState, useMemo } from "react";
import { Search, Play, X, ChevronDown } from "lucide-react";
import { ALL_ROOTS, CHORD_TYPES, PIANO_CHORDS, getChordsForRoot, chordStringMidis, chordToneNames } from "@/lib/chordData";
import { playPlucked, playPianoChord } from "@/lib/chordAudio";
import { cn } from "@/lib/utils";
import { Input } from "@/components/ui/input";
import { Dialog, DialogContent } from "@/components/ui/dialog";
import ChordDiagram from "./ChordDiagram.jsx";
import PianoChordDiagram from "./PianoChordDiagram.jsx";

const TYPE_LABELS = {
  Major: "Major", Minor: "Minor", "7": "7th", Maj7: "Maj 7", m7: "m 7",
  sus4: "sus 4", sus2: "sus 2", dim: "dim", aug: "aug", "6": "6",
  m6: "m 6", add9: "add 9", m7b5: "m7b5",
};

export default function ChordLibrary({ instrument = "guitar" }) {
  const [root, setRoot] = useState("C");
  const [typeFilter, setTypeFilter] = useState("All");
  const [query, setQuery] = useState("");
  const [detail, setDetail] = useState(null); // chord open in the detail sheet

  const chordsForRoot = useMemo(() => {
    if (instrument === "piano") return PIANO_CHORDS[root] || [];
    return getChordsForRoot(root, instrument);
  }, [root, instrument]);

  // Search spans every root (voicings are cached per root, so this is cheap
  // after the first sweep)
  const searchResults = useMemo(() => {
    const q = query.trim().toLowerCase().replace(/\s+/g, "");
    if (!q) return [];
    const out = [];
    for (const r of ALL_ROOTS) {
      const list = instrument === "piano" ? PIANO_CHORDS[r] : getChordsForRoot(r, instrument);
      for (const c of list) {
        if (c.name.toLowerCase().includes(q)) out.push(c);
      }
    }
    return out.slice(0, 60);
  }, [query, instrument]);

  const shown = query.trim()
    ? searchResults.filter((c) => typeFilter === "All" || c.type === typeFilter)
    : chordsForRoot.filter((c) => typeFilter === "All" || c.type === typeFilter);

  const playChord = (chord, arpeggio = false) => {
    if (!chord) return;
    if (instrument === "piano") {
      playPianoChord(chord.midis || [], { arpeggio });
    } else {
      playPlucked(chordStringMidis(chord, instrument), { arpeggio });
    }
  };

  const openDetail = (chord) => {
    setDetail(chord);
    playChord(chord); // hear it immediately, like GuitarTuna
  };

  const detailRoot = detail ? ((detail.name.match(/^([A-G](?:#|b)?)/) || [])[1] || root) : root;
  const instrumentLabel = instrument === "guitar" ? "Guitar" : instrument === "ukulele" ? "Ukulele" : "Piano";

  return (
    <div className="py-3">
      {/* Search */}
      <div className="relative mb-3">
        <Input
          placeholder={`Search ${instrumentLabel.toLowerCase()} chords (e.g. Am, C#7, Gmaj7)...`}
          value={query}
          onChange={(e) => setQuery(e.target.value)}
          className="bg-muted/40 border-border/40 font-body text-sm pr-10 rounded-xl"
        />
        <Search className="absolute right-3 top-1/2 -translate-y-1/2 w-4 h-4 text-muted-foreground" />
      </div>

      {/* Root note selector — all 12 chromatic roots */}
      {!query.trim() && (
        <div className="flex gap-1.5 mb-2.5 overflow-x-auto pb-1 scrollbar-hide">
          {ALL_ROOTS.map((r) => (
            <button
              key={r}
              onClick={() => setRoot(r)}
              className={cn(
                "shrink-0 min-w-10 h-10 px-1 rounded-full text-sm font-body font-semibold transition-colors",
                root === r
                  ? "bg-primary text-primary-foreground shadow-sm"
                  : "bg-muted/40 text-foreground hover:bg-muted"
              )}
            >
              {r}
            </button>
          ))}
        </div>
      )}

      {/* Chord type filter */}
      {!query.trim() && (
        <div className="flex gap-1.5 mb-4 overflow-x-auto pb-1 scrollbar-hide">
          {["All", ...CHORD_TYPES.map((t) => t.id)].map((t) => (
            <button
              key={t}
              onClick={() => setTypeFilter(t)}
              className={cn(
                "shrink-0 px-3 py-1.5 rounded-full text-[12px] font-body font-semibold transition-colors",
                typeFilter === t
                  ? "bg-green-500/15 text-green-700 border border-green-500/40"
                  : "bg-muted/30 text-muted-foreground border border-transparent hover:bg-muted/50"
              )}
            >
              {t === "All" ? "All" : TYPE_LABELS[t] || t}
            </button>
          ))}
        </div>
      )}

      {/* Chord grid */}
      <div className="grid grid-cols-2 sm:grid-cols-3 gap-3">
        {shown.map((chord, idx) => (
          <button
            key={`${chord.name}-${idx}`}
            onClick={() => openDetail(chord)}
            className="relative flex flex-col items-center bg-card rounded-xl border border-border/40 p-3 pt-2.5 text-left hover:border-green-500/50 hover:shadow-sm active:scale-[0.98] transition-all"
          >
            <div className="text-center mb-0.5">
              <span className="text-lg font-heading font-bold text-foreground">{chord.name}</span>
              <span className="text-[10px] text-muted-foreground font-body block">{TYPE_LABELS[chord.type] || chord.type}</span>
            </div>
            {instrument === "piano" ? (
              <PianoChordDiagram chord={chord} />
            ) : (
              <ChordDiagram chord={chord} numStrings={instrument === "guitar" ? 6 : 4} />
            )}
            {/* quick play badge */}
            <span
              role="button"
              tabIndex={-1}
              onClick={(e) => { e.stopPropagation(); playChord(chord); }}
              className="absolute bottom-2 right-2 w-7 h-7 rounded-full bg-green-500 flex items-center justify-center shadow-sm hover:bg-green-600 active:scale-90 transition-all"
            >
              <Play className="w-3.5 h-3.5 text-white fill-white ml-0.5" />
            </span>
          </button>
        ))}
      </div>

      {shown.length === 0 && (
        <p className="text-center text-sm text-muted-foreground font-body py-8">
          {query.trim() ? `No chords found for "${query.trim()}"` : "No chords yet"}
        </p>
      )}

      {/* Detail sheet */}
      <Dialog open={!!detail} onOpenChange={(o) => !o && setDetail(null)}>
        <DialogContent className="max-w-xs sm:max-w-sm rounded-2xl p-5 z-[80]">
          {detail && (
            <div className="flex flex-col items-center">
              <button
                onClick={() => setDetail(null)}
                className="absolute top-3 right-3 w-8 h-8 rounded-full bg-muted/60 flex items-center justify-center text-muted-foreground hover:bg-muted"
              >
                <X className="w-4 h-4" />
              </button>
              <h3 className="text-2xl font-heading font-bold text-foreground">{detail.name}</h3>
              <p className="text-xs text-muted-foreground font-body mb-2">
                {instrumentLabel} · {TYPE_LABELS[detail.type] || detail.type}
              </p>
              {instrument === "piano" ? (
                <PianoChordDiagram chord={detail} />
              ) : (
                <ChordDiagram chord={detail} numStrings={instrument === "guitar" ? 6 : 4} size="lg" />
              )}
              {/* Chord tones */}
              <div className="flex items-center gap-1.5 mt-1 mb-3 flex-wrap justify-center">
                {(instrument === "piano"
                  ? detail.notes || []
                  : chordToneNames(detailRoot, detail.type)
                ).map((n, i) => (
                  <span key={i} className="px-2 py-0.5 rounded-full bg-muted/50 text-[11px] font-body font-semibold text-foreground">
                    {n}
                  </span>
                ))}
              </div>
              <div className="flex gap-2 w-full">
                <button
                  onClick={() => playChord(detail)}
                  className="flex-1 h-10 rounded-xl bg-green-500 text-white text-sm font-body font-semibold flex items-center justify-center gap-2 hover:bg-green-600 active:scale-[0.98] transition-all"
                >
                  <Play className="w-4 h-4 fill-white" />
                  Strum
                </button>
                <button
                  onClick={() => playChord(detail, true)}
                  className="flex-1 h-10 rounded-xl bg-muted/60 text-foreground text-sm font-body font-semibold flex items-center justify-center gap-2 hover:bg-muted active:scale-[0.98] transition-all"
                >
                  <ChevronDown className="w-4 h-4" />
                  Arpeggio
                </button>
              </div>
            </div>
          )}
        </DialogContent>
      </Dialog>
    </div>
  );
}
