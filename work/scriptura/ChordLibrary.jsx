import { useState } from "react";
import { Search } from "lucide-react";
import { CHORDS, UKULELE_CHORDS, PIANO_CHORDS, ROOT_NOTES } from "@/lib/chordData";
import { cn } from "@/lib/utils";
import { Input } from "@/components/ui/input";
import ChordDiagram from "./ChordDiagram.jsx";
import PianoChordDiagram from "./PianoChordDiagram.jsx";

const TYPE_LABELS = {
  Major: "Major", Minor: "Minor", "7": "7th", Maj7: "Maj7", m7: "m7",
  sus4: "sus4", sus2: "sus2", add9: "add9", dim: "dim",
};

export default function ChordLibrary({ instrument = "guitar" }) {
  const [root, setRoot] = useState("C");
  const [query, setQuery] = useState("");

  const chordSet = instrument === "guitar" ? CHORDS : instrument === "ukulele" ? UKULELE_CHORDS : PIANO_CHORDS;
  const numStrings = instrument === "guitar" ? 6 : 4;

  const allChords = ROOT_NOTES.flatMap((r) => (chordSet[r] || []).map((c) => ({ ...c, root: r })));
  const filtered = query
    ? allChords.filter((c) => c.name.toLowerCase().includes(query.toLowerCase()))
    : (chordSet[root] || []).map((c) => ({ ...c, root }));

  return (
    <div className="py-3">
      {/* Search */}
      <div className="relative mb-3">
        <Input
          placeholder={`Search ${instrument} chords (e.g. Am, C7, Gmaj7)...`}
          value={query}
          onChange={(e) => setQuery(e.target.value)}
          className="bg-muted/40 border-border/40 font-body text-sm pr-10 rounded-xl"
        />
        <Search className="absolute right-3 top-1/2 -translate-y-1/2 w-4 h-4 text-muted-foreground" />
      </div>

      {/* Root note selector */}
      {!query && (
        <div className="flex gap-1.5 mb-4 overflow-x-auto pb-1 scrollbar-hide">
          {ROOT_NOTES.map((r) => (
            <button
              key={r}
              onClick={() => setRoot(r)}
              className={cn(
                "shrink-0 w-10 h-10 rounded-full text-sm font-body font-semibold transition-colors",
                root === r
                  ? "bg-primary text-primary-foreground"
                  : "bg-muted/40 text-foreground hover:bg-muted"
              )}
            >
              {r}
            </button>
          ))}
        </div>
      )}

      {/* Chord grid */}
      <div className="grid grid-cols-2 sm:grid-cols-3 gap-3">
        {filtered.map((chord, idx) => (
          <div key={`${chord.name}-${idx}`} className="flex flex-col items-center bg-card rounded-xl border border-border/40 p-3">
            <div className="text-center mb-1">
              <span className="text-lg font-heading font-bold text-foreground">{chord.name}</span>
              <span className="text-[10px] text-muted-foreground font-body block">{TYPE_LABELS[chord.type] || chord.type}</span>
            </div>
            {instrument === "piano" ? (
              <PianoChordDiagram chord={chord} />
            ) : (
              <ChordDiagram chord={chord} numStrings={numStrings} />
            )}
          </div>
        ))}
      </div>

      {filtered.length === 0 && (
        <p className="text-center text-sm text-muted-foreground font-body py-8">No chords found for "{query}"</p>
      )}
    </div>
  );
}