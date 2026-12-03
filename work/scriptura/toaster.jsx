import { useRef, useState } from "react";
import { useToast } from "@/components/ui/use-toast";
import { X } from "lucide-react";

/* Global toast renderer.
 * - mobile: top center, below the safe-area inset (matches the app's toasts)
 * - desktop: bottom-right
 * - auto-dismiss is handled by the store (use-toast.jsx: 2.3s + exit anim)
 * - swipe right-to-left (or the ✕) dismisses immediately
 */
function SwipeableToast({ toast: t, onClose }) {
  const [dx, setDx] = useState(0);
  const [dragging, setDragging] = useState(false);
  const drag = useRef(null);

  const onPointerDown = (e) => {
    if (e.pointerType === "mouse" && e.button !== 0) return;
    drag.current = { x0: e.clientX, y0: e.clientY, id: e.pointerId };
    setDragging(true);
    try { e.currentTarget.setPointerCapture(e.pointerId); } catch { /* ignore */ }
  };
  const onPointerMove = (e) => {
    if (!drag.current) return;
    const ddx = e.clientX - drag.current.x0;
    const ddy = e.clientY - drag.current.y0;
    // mostly-horizontal, leftward drags move the card (right-to-left swipe)
    if (Math.abs(ddx) > Math.abs(ddy)) setDx(Math.min(0, ddx));
  };
  const endDrag = () => {
    if (!drag.current) return;
    const wasFar = dx < -56;
    drag.current = null;
    setDragging(false);
    if (wasFar) onClose();
    else setDx(0);
  };

  const closed = t.open === false;
  return (
    <div
      role="status"
      aria-live="polite"
      onPointerDown={onPointerDown}
      onPointerMove={onPointerMove}
      onPointerUp={endDrag}
      onPointerCancel={endDrag}
      className="pointer-events-auto relative flex w-full max-w-[420px] select-none items-start justify-between gap-3 rounded-xl border border-border/50 bg-background px-4 py-3 shadow-[0_10px_30px_rgba(0,0,0,0.18)] sm:w-80"
      style={{
        transform: closed
          ? undefined
          : `translateX(${dx}px) ${dx !== 0 ? "" : ""}`,
        opacity: dx < -20 ? Math.max(0, 1 + dx / 90) : undefined,
        transition: dragging
          ? "none"
          : "transform .22s cubic-bezier(.2,.8,.3,1), opacity .22s ease, margin-top .2s ease, max-height .2s ease",
        ...(closed
          ? { opacity: 0, marginTop: -12, maxHeight: 0, paddingTop: 0, paddingBottom: 0, overflow: "hidden" }
          : { maxHeight: 120 }),
      }}
    >
      <div className="min-w-0 flex-1">
        {t.title != null && (
          <p className="text-sm font-body font-semibold text-foreground leading-snug">{t.title}</p>
        )}
        {t.description != null && (
          <p className="mt-0.5 text-[13px] font-body text-muted-foreground leading-snug">{t.description}</p>
        )}
      </div>
      <button
        onClick={onClose}
        aria-label="Dismiss"
        className="-mr-1 -mt-1 rounded-md p-1.5 text-muted-foreground/70 hover:text-foreground active:bg-muted/60 transition-colors"
      >
        <X className="h-4 w-4" />
      </button>
    </div>
  );
}

export function Toaster() {
  const { toasts, dismiss } = useToast();

  return (
    <div
      aria-label="Notifications"
      className="pointer-events-none fixed inset-x-0 top-0 z-[100] flex flex-col items-center gap-2 px-4 pt-[calc(env(safe-area-inset-top)+10px)] sm:inset-x-auto sm:right-0 sm:top-auto sm:bottom-0 sm:items-end sm:px-0 sm:pb-[calc(env(safe-area-inset-bottom)+14px)] sm:pr-4"
    >
      {toasts.map((t) => (
        <SwipeableToast key={t.id} toast={t} onClose={() => dismiss(t.id)} />
      ))}
    </div>
  );
}
