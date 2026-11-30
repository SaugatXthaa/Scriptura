import { useState } from "react";
import { Guitar, BookOpen, Clock, Music, Piano as PianoIcon } from "lucide-react";
import TunerView from "./TunerView.jsx";
import ChordLibrary from "./ChordLibrary.jsx";
import MetronomeView from "./MetronomeView.jsx";
import { cn } from "@/lib/utils";

const INSTRUMENTS = [
  { id: "guitar", label: "Guitar", icon: Guitar },
  { id: "ukulele", label: "Ukulele", icon: Music },
  { id: "piano", label: "Piano", icon: PianoIcon },
];

const SUB_TABS = [
  { id: "tuner", label: "Tuner", icon: null },
  { id: "chords", label: "Chords", icon: null },
  { id: "metronome", label: "Metronome", icon: null },
];

export default function GuitarTunerTab() {
  const [subTab, setSubTab] = useState("tuner");
  const [instrument, setInstrument] = useState("guitar");

  return (
    <div className="bg-background overflow-x-hidden overscroll-contain">
      {/* Sub-header */}
      <div className="max-w-2xl mx-auto px-4 pt-3 pb-28 safe-pb">
        <div className="flex items-center justify-between mb-3">
          <h1 className="text-[17px] font-heading font-bold text-foreground tracking-tight">Music Tools</h1>
          {/* Instrument toggle */}
          <div className="flex items-center bg-muted/40 rounded-full p-0.5">
            {INSTRUMENTS.map(({ id, label, icon: Icon }) => (
              <button
                key={id}
                onClick={() => setInstrument(id)}
                className={cn(
                  "flex items-center gap-1.5 px-2.5 sm:px-3 py-1.5 rounded-full text-xs font-body font-semibold transition-all",
                  instrument === id
                    ? "bg-primary text-primary-foreground shadow-sm"
                    : "text-muted-foreground"
                )}
              >
                <Icon className="w-3.5 h-3.5" />
                <span className="hidden sm:inline">{label}</span>
              </button>
            ))}
          </div>
        </div>

        {/* Sub-tabs */}
        <div className="flex gap-1.5 mb-3">
          {SUB_TABS.map((t) => (
            <button
              key={t.id}
              onClick={() => setSubTab(t.id)}
              className={cn(
                "flex-1 py-2 rounded-xl text-sm font-body font-semibold transition-all text-center",
                subTab === t.id
                  ? "bg-primary text-primary-foreground shadow-sm"
                  : "bg-muted/30 text-muted-foreground hover:text-foreground"
              )}
            >
              {t.label}
            </button>
          ))}
        </div>

        {/* Content */}
        <div>
          {subTab === "tuner" && <TunerView instrument={instrument} />}
          {subTab === "chords" && <ChordLibrary instrument={instrument} />}
          {subTab === "metronome" && <MetronomeView />}
        </div>
      </div>
    </div>
  );
}