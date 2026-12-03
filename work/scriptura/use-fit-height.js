import { useEffect, useState } from "react";

/* Measures the height a fixed-fit (non-scrolling) view can actually use:
 * viewport height minus the chrome above the container (sticky tab bar /
 * header) and minus the fixed mobile bottom nav while it is visible.
 *
 * Replaces the old magic constants `calc(100dvh - 121px)` / `calc(100dvh - 120px)`
 * which misfit on every device class:
 *   - phones: real chrome is 105px (45px tab bar + 60px nav) → 16px dead strip
 *     between the view and the bottom nav (and more once safe-area padding is on)
 *   - tablets/desktop ≥ sm: the nav is hidden, so subtracting 121px left a
 *     74px empty band at the bottom of the tuner / chord library / messenger.
 *
 * Re-measures on resize / orientation change / layout settle, and whenever the
 * optional `dep` argument changes (view switches remount the measured node). */
export function useFitHeight(ref, dep) {
  const [height, setHeight] = useState(null);

  useEffect(() => {
    let raf = 0;
    const compute = () => {
      raf = 0;
      const el = ref.current;
      if (!el || !el.isConnected) return;
      const rect = el.getBoundingClientRect();
      const absTop = rect.top + (window.scrollY || window.pageYOffset || 0);
      const nav = Array.from(document.querySelectorAll("nav")).find((n) =>
        String(n.className || "").includes("fixed")
      );
      const navVisible = nav && getComputedStyle(nav).display !== "none";
      const navH = navVisible ? nav.getBoundingClientRect().height : 0;
      const h = Math.round(window.innerHeight - absTop - navH);
      setHeight((prev) => (prev === h ? prev : Math.max(240, h)));
    };
    const schedule = () => {
      if (!raf) raf = requestAnimationFrame(compute);
    };
    compute();
    // late ticks: webfont swap, image decode and first layout shifts
    const t1 = setTimeout(schedule, 200);
    const t2 = setTimeout(schedule, 700);
    window.addEventListener("resize", schedule);
    window.addEventListener("orientationchange", schedule);
    let ro;
    if (window.ResizeObserver) {
      ro = new ResizeObserver(schedule);
      ro.observe(document.body);
    }
    return () => {
      if (raf) cancelAnimationFrame(raf);
      clearTimeout(t1);
      clearTimeout(t2);
      window.removeEventListener("resize", schedule);
      window.removeEventListener("orientationchange", schedule);
      if (ro) ro.disconnect();
    };
  }, [ref, dep]);

  return height;
}
