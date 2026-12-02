import { ChevronLeft } from "lucide-react";
import TunerView from "./TunerView.jsx";
import ChordLibrary from "./ChordLibrary.jsx";
import MetronomeView from "./MetronomeView.jsx";

// Guitar tab: the tuner IS the tab (full-screen, non-scrollable). The chord
// library and metronome open as their own pages from Home → Quick Access and
// return "home" with the back chevron.
export default function GuitarTunerTab({ view = "tuner", onBack, isNe }) {
  if (view === "chords") {
    return <ChordLibrary instrument="guitar" onBack={onBack} isNe={isNe} />;
  }
  if (view === "metronome") {
    return (
      <div className="h-[calc(100dvh-121px)] overflow-hidden bg-background flex flex-col">
        <div className="flex items-center gap-2 px-3 py-2.5 border-b border-border/40 shrink-0">
          <button onClick={onBack} className="p-2 -ml-1 rounded-lg hover:bg-muted text-muted-foreground">
            <ChevronLeft className="w-6 h-6" />
          </button>
          <h2 className="flex-1 text-[16px] font-heading font-bold text-center truncate">
            {isNe ? "मेट्रोनोम" : "Metronome"}
          </h2>
          <span className="w-9" />
        </div>
        <div className="flex-1 min-h-0 overflow-hidden">
          <MetronomeView />
        </div>
      </div>
    );
  }
  return (
    <div className="h-[calc(100dvh-121px)] overflow-hidden bg-background">
      <TunerView instrument="guitar" compact />
    </div>
  );
}
