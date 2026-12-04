import { useRef, useEffect } from "react";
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
// Height comes from the .fit-h CSS rule (measured --fit-top/--fit-bottom vars
// + 100dvh), not from the old magic `calc(100dvh - 121px)` — that left a 16px
// dead strip above the bottom nav on phones and a 74px one on tablet/desktop,
// and JS pixel heights glitched while Safari's URL bar collapsed. overflow-y
// stays `auto`: in portrait everything fits (no scrollbar); only truly short
// viewports (landscape phones) scroll instead of crushing the layout.
//
// The touchmove guard below is what stops the "pumping/glitching" from the
// screen recording: when the tuner fits (nothing to scroll), any drag is
// cancelled so iOS Safari can neither scroll the page nor rubber-band it.
// Touches that land inside an inner scrollable (the instrument picker page)
// are left alone.
export default function GuitarTunerTab({ view = "tuner", onBack, isNe, onOpenMetronome }) {
  const ref = useRef(null);
  useFitHeight(ref, view);
  const fitCls = "fit-h overflow-y-auto overflow-x-hidden nice-scroll";

  // no-scroll guard (non-passive so preventDefault actually cancels the gesture)
  useEffect(() => {
    const el = ref.current;
    if (!el) return;
    const insideScrollable = (node) => {
      for (let n = node; n && n !== el; n = n.parentElement) {
        if (n.nodeType !== 1) continue;
        const s = window.getComputedStyle(n);
        if (/(auto|scroll)/.test(s.overflowY) && n.scrollHeight > n.clientHeight + 2) return true;
      }
      return false;
    };
    const onTouchMove = (e) => {
      if (insideScrollable(e.target)) return;
      if (el.scrollHeight <= el.clientHeight + 2) e.preventDefault();
    };
    el.addEventListener("touchmove", onTouchMove, { passive: false });
    return () => el.removeEventListener("touchmove", onTouchMove);
  }, []);

  if (view === "chords") {
    return <ChordLibrary instrument="guitar" onBack={onBack} isNe={isNe} />;
  }
  if (view === "metronome") {
    return (
      <div ref={ref} className={fitCls} style={{ background: "var(--bg, #59699A)" }}>
        <MetronomeView onBack={onBack} />
      </div>
    );
  }
  return (
    <div ref={ref} className={fitCls} style={{ background: "#ECEDEF" }}>
      <TunerView instrument="guitar" />
    </div>
  );
}
