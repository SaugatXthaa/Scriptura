import { useState, useEffect, useRef } from "react";
import { Bell, BellOff, Clock, Plus, Trash2, BookOpen, Heart, Hand, Bookmark, StickyNote, Guitar, Timer, ChevronDown, ChevronUp } from "lucide-react";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { cn } from "@/lib/utils";
import { toast } from "sonner";
import { useAppContext } from "@/lib/AppContext";
import { DAILY_VERSES } from "./DailyVerse";
import ReadingProgress from "./ReadingProgress";

const PRAYER_TIMES = ["06:00", "09:00", "12:00", "15:00", "18:00", "21:00"];

export default function DailyVerseTab({ language, onNavigateTo, onNavigateTab, onGuitarTool, bookmarksCount = 0 }) {
  const { getAllNotes, setVerseNote } = useAppContext();
  const [showNotes, setShowNotes] = useState(false);

  const [reminders, setReminders] = useState(() => {
    try { return JSON.parse(localStorage.getItem("prayer_reminders") || "[]"); } catch { return []; }
  });
  const [newTime, setNewTime] = useState("07:00");
  const [newLabel, setNewLabel] = useState("");
  const [notifGranted, setNotifGranted] = useState(() => typeof Notification !== "undefined" && Notification.permission === "granted");

  const dayOfYear = Math.floor((Date.now() - new Date(new Date().getFullYear(), 0, 0)) / 86400000);
  const todayVerse = DAILY_VERSES[dayOfYear % DAILY_VERSES.length];

  const notes = getAllNotes ? getAllNotes() : [];

  useEffect(() => {
    localStorage.setItem("prayer_reminders", JSON.stringify(reminders));
  }, [reminders]);

  // ── Reminder scheduler ───────────────────────────────────────────────────────
  // Checks every 30 s whether an enabled reminder matches the current time and
  // fires a browser notification + in-app toast exactly once per day/time.
  // Notifications go through the service worker when available (public/sw.js):
  // they then keep working while the app is backgrounded on Android/installed
  // PWA builds, and fall back to the in-page Notification API otherwise.
  // Closed-app delivery would additionally need a real push service.
  const remindersRef = useRef(reminders);
  remindersRef.current = reminders;

  useEffect(() => {
    const fireKeyFor = (day) => `prayer_fired_${day}`;

    const showNotification = async (title, body, tag) => {
      try {
        if ("serviceWorker" in navigator) {
          const reg = (await navigator.serviceWorker.getRegistration()) || (await navigator.serviceWorker.ready.catch(() => null));
          if (reg && typeof Notification !== "undefined" && Notification.permission === "granted") {
            await reg.showNotification(title, {
              body,
              icon: "/icons/icon-192.png",
              badge: "/icons/icon-192.png",
              tag,
              data: { url: "/" },
            });
            return;
          }
        }
      } catch { /* SW unavailable — fall back to in-page notification */ }
      try {
        if (typeof Notification !== "undefined" && Notification.permission === "granted") {
          new Notification(title, { body });
        }
      } catch { /* notification failed — in-app toast still shows */ }
    };

    const check = () => {
      const now = new Date();
      const hhmm = `${String(now.getHours()).padStart(2, "0")}:${String(now.getMinutes()).padStart(2, "0")}`;
      const day = `${now.getFullYear()}-${String(now.getMonth() + 1).padStart(2, "0")}-${String(now.getDate()).padStart(2, "0")}`;
      const key = fireKeyFor(day);
      let fired;
      try { fired = new Set(JSON.parse(localStorage.getItem(key) || "[]")); }
      catch { fired = new Set(); }

      let changed = false;
      for (const r of remindersRef.current) {
        if (!r.enabled || r.time !== hhmm) continue;
        const fireId = `${r.id}_${hhmm}`;
        if (fired.has(fireId)) continue;
        fired.add(fireId);
        changed = true;
        const title = language === "ne" ? "प्रार्थना सम्झनी" : "Prayer Reminder";
        const body = r.label;
        showNotification(title, body, fireId);
        toast.info(`${title}: ${body}`);
      }

      // Prune fire-state keys older than 7 days.
      try {
        for (let i = 0; i < localStorage.length; i++) {
          const k = localStorage.key(i);
          if (k && k.startsWith("prayer_fired_")) {
            const kDay = k.slice("prayer_fired_".length);
            if (kDay < day) { localStorage.removeItem(k); i--; }
          }
        }
      } catch { /* ignore */ }

      if (changed) {
        try { localStorage.setItem(key, JSON.stringify([...fired])); } catch { /* ignore */ }
      }
    };

    check();
    const timer = setInterval(check, 30000);
    return () => clearInterval(timer);
  }, [language]);

  const requestNotifications = async () => {
    if (!("Notification" in window)) return;
    const perm = await Notification.requestPermission();
    setNotifGranted(perm === "granted");
  };

  const addReminder = () => {
    if (!newTime) return;
    const reminder = { id: Date.now(), time: newTime, label: newLabel || "Prayer Time", enabled: true };
    setReminders((prev) => [...prev, reminder].sort((a, b) => a.time.localeCompare(b.time)));
    setNewLabel("");
  };

  const toggleReminder = (id) => {
    setReminders((prev) => prev.map((r) => r.id === id ? { ...r, enabled: !r.enabled } : r));
  };

  const deleteReminder = (id) => {
    setReminders((prev) => prev.filter((r) => r.id !== id));
  };

  const isNe = language === "ne";

  const QUICK_ACCESS = [
    { id: "prayer", icon: Hand, label: isNe ? "प्रार्थना" : "Prayer", color: "text-blue-500", bg: "bg-blue-500/10", onClick: () => onNavigateTab?.("prayer") },
    { id: "bookmarks", icon: Bookmark, label: isNe ? "बुकमार्क" : "Bookmarks", color: "text-red-500", bg: "bg-red-500/10", badge: bookmarksCount, onClick: () => onNavigateTab?.("favorites") },
    { id: "notes", icon: StickyNote, label: isNe ? "नोटहरू" : "Notes", color: "text-amber-500", bg: "bg-amber-500/10", badge: notes.length, onClick: () => setShowNotes(!showNotes) },
    { id: "chords", icon: Guitar, label: isNe ? "कॉर्ड लाइब्रेरी" : "Chords Library", color: "text-purple-500", bg: "bg-purple-500/10", onClick: () => onGuitarTool?.("chords") },
    { id: "metronome", icon: Timer, label: isNe ? "मेट्रोनोम" : "Metronome", color: "text-indigo-500", bg: "bg-indigo-500/10", onClick: () => onGuitarTool?.("metronome") },
  ];

  return (
    <div className="max-w-2xl mx-auto px-4 py-6 space-y-8 pb-24">
      {/* Reading Progress — top of home */}
      <ReadingProgress language={language} onNavigateTo={onNavigateTo} />

      {/* Today's Verse */}
      <section>
        <div className="flex items-center gap-2 mb-4">
          <BookOpen className="w-4 h-4 text-accent" />
          <h2 className="font-display text-lg font-semibold">
            {isNe ? "आजको वचन" : "Verse of the Day"}
          </h2>
        </div>
        <div className="bg-card border border-border/50 rounded-2xl overflow-hidden shadow-sm">
          <div className="p-5">
            <blockquote className="font-display text-base sm:text-lg italic leading-relaxed text-foreground/90 mb-2">
              "{todayVerse.text}"
            </blockquote>
            <p className="text-xs font-body text-muted-foreground font-medium mb-4">— {todayVerse.ref}</p>
            <div className="h-px bg-border/40 mb-4" />
            <blockquote className="font-body text-sm leading-relaxed text-foreground/80 mb-2">
              "{todayVerse.textNe}"
            </blockquote>
            <p className="text-xs font-body text-muted-foreground">— {todayVerse.refNe}</p>
          </div>
        </div>
      </section>

      {/* Quick Access */}
      <section>
        <div className="flex items-center gap-2 mb-3">
          <Clock className="w-4 h-4 text-accent" />
          <h2 className="font-display text-lg font-semibold">
            {isNe ? "छिटो पहुँच" : "Quick Access"}
          </h2>
        </div>
        <div className="grid grid-cols-2 gap-3">
          {QUICK_ACCESS.map(({ id, icon: Icon, label, color, bg, badge, onClick }) => (
            <button
              key={id}
              onClick={onClick}
              className="flex items-center gap-3 p-3.5 rounded-2xl border border-border/40 bg-card hover:bg-muted/40 active:bg-muted/60 transition-colors text-left"
            >
              <div className={cn("w-10 h-10 rounded-xl flex items-center justify-center shrink-0", bg)}>
                <Icon className={cn("w-5 h-5", color)} />
              </div>
              <div className="flex-1 min-w-0">
                <p className="text-sm font-body font-semibold text-foreground truncate">{label}</p>
                {badge !== undefined && badge > 0 && (
                  <p className="text-[11px] text-muted-foreground font-body">{badge} {isNe ? "वटा" : "items"}</p>
                )}
              </div>
            </button>
          ))}
        </div>

        {/* Inline notes list */}
        {showNotes && (
          <div className="mt-3 space-y-2">
            {notes.length === 0 ? (
              <p className="text-xs text-muted-foreground font-body py-2 text-center">
                {isNe ? "कुनै नोट छैन। वचन थिचेर नोट थप्नुहोस्।" : "No notes yet. Tap a verse to add notes."}
              </p>
            ) : (
              notes.sort((a, b) => b.updatedAt - a.updatedAt).map((note) => (
                <div key={`${note.bookId}_${note.chapter}_${note.verse}`} className="rounded-lg bg-muted/30 p-3 border border-border/30">
                  <div className="flex items-center justify-between mb-1">
                    <span className="text-[10px] font-body font-semibold text-accent uppercase tracking-wide">
                      {note.bookId?.toUpperCase()} {note.chapter}:{note.verse}
                    </span>
                    <button
                      onClick={() => setVerseNote(note.bookId, note.chapter, note.verse, "")}
                      className="p-0.5 text-muted-foreground hover:text-destructive transition-colors"
                    >
                      <Trash2 className="w-3 h-3" />
                    </button>
                  </div>
                  <p className="text-xs font-body text-foreground/80 leading-relaxed line-clamp-3">{note.text}</p>
                  <p className="text-[10px] text-muted-foreground mt-1">{new Date(note.updatedAt).toLocaleDateString()}</p>
                </div>
              ))
            )}
          </div>
        )}
      </section>

      {/* Prayer Reminders */}
      <section>
        <div className="flex items-center justify-between mb-4">
          <div className="flex items-center gap-2">
            <Bell className="w-4 h-4 text-accent" />
            <h2 className="font-display text-lg font-semibold">
              {isNe ? "प्रार्थना सम्झनी" : "Prayer Reminders"}
            </h2>
          </div>
          {!notifGranted && (
            <Button size="sm" variant="outline" className="text-xs gap-1.5" onClick={requestNotifications}>
              <Bell className="w-3.5 h-3.5" />
              Enable Notifications
            </Button>
          )}
        </div>

        {notifGranted && (
          <div className="flex items-center gap-2 mb-3 px-3 py-2 rounded-lg bg-green-50 dark:bg-green-950/30 border border-green-200 dark:border-green-800">
            <Bell className="w-3.5 h-3.5 text-green-600" />
            <span className="text-xs text-green-700 dark:text-green-400">Notifications are enabled</span>
          </div>
        )}

        {/* Add reminder */}
        <div className="flex gap-2 mb-4">
          <Input
            type="time"
            value={newTime}
            onChange={(e) => setNewTime(e.target.value)}
            className="w-32 font-body text-sm"
          />
          <Input
            placeholder="Label (e.g. Morning Prayer)"
            value={newLabel}
            onChange={(e) => setNewLabel(e.target.value)}
            className="flex-1 font-body text-sm"
          />
          <Button size="icon" onClick={addReminder} className="shrink-0">
            <Plus className="w-4 h-4" />
          </Button>
        </div>

        {/* Quick add buttons */}
        <div className="flex flex-wrap gap-2 mb-4">
          {PRAYER_TIMES.map((t) => (
            <button
              key={t}
              onClick={() => setNewTime(t)}
              className={cn(
                "px-2.5 py-1 rounded-full text-xs font-body border transition-colors",
                newTime === t
                  ? "bg-primary text-primary-foreground border-primary"
                  : "border-border hover:bg-muted text-muted-foreground"
              )}
            >
              {t}
            </button>
          ))}
        </div>

        {/* Reminder list */}
        {reminders.length === 0 ? (
          <div className="text-center py-8 text-muted-foreground font-body text-sm">
            <Bell className="w-8 h-8 mx-auto mb-2 opacity-30" />
            <p>{isNe ? "कुनै सम्झनी छैन" : "No reminders set yet"}</p>
          </div>
        ) : (
          <div className="space-y-2">
            {reminders.map((r) => (
              <div key={r.id} className="flex items-center gap-3 px-4 py-3 rounded-xl border border-border/50 bg-card">
                <span className="font-mono text-base font-semibold tabular-nums text-foreground w-14 shrink-0">{r.time}</span>
                <span className="flex-1 font-body text-sm text-foreground/80">{r.label}</span>
                <button
                  onClick={() => toggleReminder(r.id)}
                  className={cn("p-1.5 rounded-lg transition-colors", r.enabled ? "text-accent" : "text-muted-foreground")}
                >
                  {r.enabled ? <Bell className="w-4 h-4" /> : <BellOff className="w-4 h-4" />}
                </button>
                <button onClick={() => deleteReminder(r.id)} className="p-1.5 rounded-lg text-muted-foreground hover:text-destructive transition-colors">
                  <Trash2 className="w-4 h-4" />
                </button>
              </div>
            ))}
          </div>
        )}
      </section>

      {/* Weekly Scripture Plan */}
      <section>
        <div className="flex items-center gap-2 mb-4">
          <Heart className="w-4 h-4 text-accent" />
          <h2 className="font-display text-lg font-semibold">
            {isNe ? "साप्ताहिक पठन योजना" : "Weekly Reading Plan"}
          </h2>
        </div>
        <div className="grid grid-cols-1 gap-2">
          {["Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat"].map((day, i) => {
            const v = DAILY_VERSES[i % DAILY_VERSES.length];
            const today = new Date().getDay();
            return (
              <div key={day} className={cn(
                "flex items-center gap-3 px-4 py-2.5 rounded-xl border transition-colors",
                i === today ? "border-primary/40 bg-primary/5" : "border-border/30 bg-card/50"
              )}>
                <span className={cn("text-xs font-body font-semibold w-8 shrink-0", i === today ? "text-primary" : "text-muted-foreground")}>{day}</span>
                <span className="flex-1 text-xs font-body text-foreground/70 truncate">"{v.text.substring(0, 60)}…"</span>
                <span className="text-[10px] text-muted-foreground shrink-0">{v.ref}</span>
              </div>
            );
          })}
        </div>
      </section>
    </div>
  );
}