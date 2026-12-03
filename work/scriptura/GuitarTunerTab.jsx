import { useRef } from "react";
import TunerView from "./TunerView.jsx";
import ChordLibrary from "./ChordLibrary.jsx";
import MetronomeView from "./MetronomeView.jsx";
import { useFitHeight } from "@/lib/use-fit-height";

// Guitar tab: the tuner IS the tab (full-screen, non-scrollable). The chord
// library opens as its own page from Home → Quick Access; the metronome is
// MetroPulse — a full-screen design with its own top bar (exit via the app's
// bottom navigation). TunerView's inner "Metronome" tab calls onOpenMetronome
// (a no-op unless a parent provides one).
//
// Height is measured (viewport − top chrome − bottom nav) instead of the old
// magic `calc(100dvh - 121px)`, which left a 16px dead strip above the bottom
// nav on phones and a 74px one on tablet/desktop. On very short viewports
// (landscape phones) the container scrolls instead of crushing the layout.
export default function GuitarTunerTab({ view = "tuner", onBack, isNe, onOpenMetronome }) {
  const openMetronome = typeof onOpenMetronome === "function" ? onOpenMetronome : () => {};
  const ref = useRef(null);
  const fitH = useFitHeight(ref, view);
  const fitStyle = fitH
    ? { height: `${fitH}px`, overflowY: fitH < 560 ? "auto" : "hidden", overscrollBehavior: "contain" }
    : { height: "calc(100dvh - 105px)" };
  if (view === "chords") {
    return <ChordLibrary instrument="guitar" onBack={onBack} isNe={isNe} />;
  }
  if (view === "metronome") {
    return (
      <div ref={ref} className="overflow-x-hidden" style={{ ...fitStyle, background: "var(--bg, #59699A)" }}>
        <MetronomeView onBack={onBack} />
      </div>
    );
  }
  return (
    <div ref={ref} className="overflow-x-hidden" style={{ ...fitStyle, background: "#000" }}>
      <TunerView instrument="guitar" />
    </div>
  );
}
