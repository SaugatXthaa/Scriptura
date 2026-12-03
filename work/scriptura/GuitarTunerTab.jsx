import TunerView from "./TunerView.jsx";
import ChordLibrary from "./ChordLibrary.jsx";
import MetronomeView from "./MetronomeView.jsx";

// Guitar tab: the tuner IS the tab (full-screen, non-scrollable). The chord
// library opens as its own page from Home → Quick Access; the metronome is
// MetroPulse — a full-screen design with its own top bar (exit via the app's
// bottom navigation). TunerView's inner "Metronome" tab calls onOpenMetronome
// (a no-op unless a parent provides one).
export default function GuitarTunerTab({ view = "tuner", onBack, isNe, onOpenMetronome }) {
  const openMetronome = typeof onOpenMetronome === "function" ? onOpenMetronome : () => {};
  if (view === "chords") {
    return <ChordLibrary instrument="guitar" onBack={onBack} isNe={isNe} />;
  }
  if (view === "metronome") {
    return (
      <div className="h-[calc(100dvh-121px)] overflow-hidden" style={{ background: "var(--bg, #59699A)" }}>
        <MetronomeView onBack={onBack} />
      </div>
    );
  }
  return (
    <div className="h-[calc(100dvh-121px)] overflow-hidden" style={{ background: "#000" }}>
      <TunerView instrument="guitar" />
    </div>
  );
}
