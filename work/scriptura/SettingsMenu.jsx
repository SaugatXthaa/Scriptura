import { useState, useRef } from "react";
import { createPortal } from "react-dom";
import { Settings, Sun, Moon, Monitor, Download, CheckCircle2, Loader2, User, Globe, StickyNote, ChevronDown, ChevronUp, Trash2, Heart, LayoutDashboard, Library, BookOpen, ArrowLeft, ChevronRight, Clapperboard, Baby, XCircle } from "lucide-react";
import AccountSection from "@/components/bible/AccountSection";
import { Button } from "@/components/ui/button";
import { Switch } from "@/components/ui/switch";
import { useAppContext } from "@/lib/AppContext";
import { cn } from "@/lib/utils";
import { TRANSLATIONS } from "@/lib/bibleData";
import { downloadTranslationForOffline, downloadAudioForOffline, cancelOfflineDownload, cancelAllOfflineDownloads } from "@/lib/bibleApi";

const FONT_SIZES = [12, 14, 16, 18, 20, 24];

export default function SettingsMenu({ onNavigate }) {
  const [open, setOpen] = useState(false);
  const [biblesOpen, setBiblesOpen] = useState(false);

  return (
    <>
      <Button variant="ghost" size="icon" className="h-9 w-9" onClick={() => setOpen(true)}>
        <Settings className="w-4 h-4" />
      </Button>
      {open && createPortal(
        <FullScreenSettings
          onClose={() => setOpen(false)}
          onNavigate={(tab) => { setOpen(false); onNavigate?.(tab); }}
          onOpenBibles={() => setBiblesOpen(true)}
        />,
        document.body
      )}
      {biblesOpen && createPortal(
        <FullScreenBibles onClose={() => setBiblesOpen(false)} />,
        document.body
      )}
    </>
  );
}

function useSwipeClose(onClose) {
  const touchStartX = useRef(0);
  const touchStartY = useRef(0);
  const tracking = useRef(false);

  const handleTouchStart = (e) => {
    const touch = e.touches[0];
    touchStartX.current = touch.clientX;
    touchStartY.current = touch.clientY;
    tracking.current = touch.clientX < 40;
  };

  const handleTouchEnd = (e) => {
    if (!tracking.current) return;
    const touch = e.changedTouches[0];
    const deltaX = touch.clientX - touchStartX.current;
    const deltaY = touch.clientY - touchStartY.current;
    if (deltaX > 80 && Math.abs(deltaY) < 100) {
      onClose();
    }
    tracking.current = false;
  };

  return { handleTouchStart, handleTouchEnd };
}

function FullScreenSettings({ onClose, onNavigate, onOpenBibles }) {
  const {
    theme, setTheme,
    fontSize, setFontSize,
    alwaysOn, setAlwaysOn,
    appLanguage, setAppLanguage,
    getAllNotes, setVerseNote,
  } = useAppContext();
  const [showNotes, setShowNotes] = useState(false);
  const { handleTouchStart, handleTouchEnd } = useSwipeClose(onClose);
  const notes = getAllNotes ? getAllNotes() : [];

  return (
    <div
      className="fixed inset-0 z-[90] bg-background flex flex-col safe-pt"
      onTouchStart={handleTouchStart}
      onTouchEnd={handleTouchEnd}
    >
      <div className="flex items-center gap-3 px-4 py-3 border-b border-border/50 shrink-0">
        <button onClick={onClose} className="text-muted-foreground hover:text-foreground transition-colors p-1 -ml-1">
          <ArrowLeft className="w-6 h-6" />
        </button>
        <h1 className="font-heading text-lg font-semibold">{appLanguage === "ne" ? "सेटिङ्स" : "Settings"}</h1>
      </div>

      <div className="flex-1 overflow-y-auto overscroll-contain">
        <div className="max-w-2xl mx-auto px-4 py-4 space-y-6 pb-12 safe-pb">
          {/* Account */}
          <Section title="Account" icon={User}>
            <AccountSection />
          </Section>

          <Divider />

          {/* My Library */}
          <Section title={appLanguage === "ne" ? "मेरो पुस्तकालय" : "My Library"} icon={Library}>
            <div className="space-y-1">
              <NavButton icon={Heart} iconColor="text-red-500" title={appLanguage === "ne" ? "सेभ भर्सहरू" : "Saved Verses"} subtitle={appLanguage === "ne" ? "बुकमार्क गरिएका भर्सहरू" : "Bookmarked verses"} onClick={() => onNavigate("favorites")} />
              <NavButton icon={LayoutDashboard} iconColor="text-blue-500" title={appLanguage === "ne" ? "अध्ययन ड्यासबोर्ड" : "Study Dashboard"} subtitle={appLanguage === "ne" ? "पढाइ प्रगति र तथ्याङ्क" : "Reading progress and stats"} onClick={() => onNavigate("study")} />
              <NavButton icon={Clapperboard} iconColor="text-purple-500" title={appLanguage === "ne" ? "सुपरबुक भिडियोहरू" : "Superbook Videos"} subtitle={appLanguage === "ne" ? "बाइबल कथाको एनिमेसन" : "Animated Bible stories"} onClick={() => onNavigate("superbook")} />
              <NavButton icon={Baby} iconColor="text-pink-500" title={appLanguage === "ne" ? "बालबालकाको बाइबल" : "Children's Bible"} subtitle={appLanguage === "ne" ? "बच्चाहरूको लागि कथाहरू" : "Bible stories for kids"} onClick={() => onNavigate("childrens")} />
            </div>
          </Section>

          <Divider />

          {/* App Language */}
          <Section title="App Language" icon={Globe}>
            <div className="flex gap-2">
              {[
                { id: "en", label: "English", sub: "English" },
                { id: "ne", label: "नेपाली", sub: "Nepali" },
              ].map(({ id, label, sub }) => (
                <button
                  key={id}
                  onClick={() => setAppLanguage(id)}
                  className={cn(
                    "flex-1 flex flex-col items-center gap-0.5 py-2.5 rounded-lg border text-xs font-body transition-all",
                    appLanguage === id ? "bg-primary text-primary-foreground border-primary" : "border-border hover:bg-muted"
                  )}
                >
                  <span className="font-semibold">{label}</span>
                  <span className="text-[10px] opacity-70">{sub}</span>
                </button>
              ))}
            </div>
          </Section>

          <Divider />

          {/* Display Theme */}
          <Section title={appLanguage === "ne" ? "थिम" : "Display Theme"}>
            <div className="flex gap-1.5">
              {[
                { id: "light", icon: Sun, label: appLanguage === "ne" ? "उज्यालो" : "Light" },
                { id: "dark", icon: Moon, label: appLanguage === "ne" ? "अँध्यारो" : "Dark" },
                { id: "system", icon: Monitor, label: appLanguage === "ne" ? "प्रणाली" : "System" },
              ].map(({ id, icon: Icon, label }) => (
                <button
                  key={id}
                  onClick={() => {
                    // "system" follows the OS light/dark preference live
                    // (AppContext listens to matchMedia changes).
                    setTheme(id);
                  }}
                  className={cn(
                    "flex-1 flex flex-col items-center gap-1 py-2.5 px-1 rounded-lg border text-xs font-body transition-all",
                    theme === id ? "bg-primary text-primary-foreground border-primary" : "border-border hover:bg-muted"
                  )}
                >
                  <Icon className="w-4 h-4" />
                  {label}
                </button>
              ))}
            </div>
          </Section>

          <Divider />

          {/* Font Size */}
          <Section title={appLanguage === "ne" ? "अक्षर आकार" : "Font Size"}>
            <div className="flex items-center gap-1 flex-wrap">
              {FONT_SIZES.map((s) => (
                <button
                  key={s}
                  onClick={() => setFontSize(s)}
                  className={cn(
                    "flex-1 min-w-[36px] py-2 rounded-md text-xs font-body font-semibold border transition-all",
                    fontSize === s ? "bg-primary text-primary-foreground border-primary" : "border-border bg-muted hover:bg-muted/80 text-muted-foreground"
                  )}
                >
                  {s}
                </button>
              ))}
            </div>
          </Section>

          <Divider />

          {/* Always On */}
          <div className="flex items-center justify-between py-1">
            <div>
              <p className="text-sm font-body font-medium">{appLanguage === "ne" ? "स्क्रिन सधैं अन" : "Always On Display"}</p>
              <p className="text-[11px] text-muted-foreground font-body">{appLanguage === "ne" ? "पढ्दा स्क्रिन अन राख्नुहोस्" : "Keep screen awake while reading"}</p>
            </div>
            <Switch checked={alwaysOn} onCheckedChange={setAlwaysOn} />
          </div>

          <Divider />

          {/* Bible Translations - tappable */}
          <button
            onClick={onOpenBibles}
            className="w-full flex items-center gap-3 py-3 px-3 rounded-xl bg-muted/40 hover:bg-muted transition-colors"
          >
            <BookOpen className="w-5 h-5 text-primary shrink-0" />
            <div className="flex-1 text-left">
              <p className="text-sm font-body font-medium">{appLanguage === "ne" ? "बाइबल अनुवाद" : "Bible Translations"}</p>
              <p className="text-[11px] text-muted-foreground font-body">{appLanguage === "ne" ? "अफलाइन पठनको लागि डाउनलोड" : "Download for offline reading"}</p>
            </div>
            <ChevronRight className="w-5 h-5 text-muted-foreground shrink-0" />
          </button>

          <Divider />

          {/* My Notes */}
          <button
            onClick={() => setShowNotes(!showNotes)}
            className="w-full flex items-center justify-between py-2 text-left"
          >
            <div className="flex items-center gap-2">
              <StickyNote className="w-4 h-4 text-muted-foreground" />
              <span className="text-sm font-body font-semibold text-muted-foreground uppercase tracking-wide">
                {appLanguage === "ne" ? "मेरा नोटहरू" : "My Notes"}
              </span>
              {notes.length > 0 && (
                <span className="px-1.5 py-0.5 text-[10px] bg-accent/20 text-accent rounded-full font-body font-medium">{notes.length}</span>
              )}
            </div>
            {showNotes ? <ChevronUp className="w-4 h-4 text-muted-foreground" /> : <ChevronDown className="w-4 h-4 text-muted-foreground" />}
          </button>
          {showNotes && (
            <div className="space-y-2 pb-4">
              {notes.length === 0 ? (
                <p className="text-xs text-muted-foreground font-body py-2 text-center">{appLanguage === "ne" ? "कुनै नोट छैन" : "No notes yet. Tap a verse to add notes."}</p>
              ) : (
                notes.sort((a, b) => b.updatedAt - a.updatedAt).map((note) => (
                  <div key={`${note.bookId}_${note.chapter}_${note.verse}`} className="rounded-lg bg-muted/40 p-3 border border-border/40">
                    <div className="flex items-center justify-between mb-1">
                      <span className="text-[10px] font-body font-semibold text-accent uppercase tracking-wide">{note.bookId?.toUpperCase()} {note.chapter}:{note.verse}</span>
                      <button onClick={() => setVerseNote(note.bookId, note.chapter, note.verse, "")} className="p-0.5 text-muted-foreground hover:text-destructive transition-colors"><Trash2 className="w-3 h-3" /></button>
                    </div>
                    <p className="text-xs font-body text-foreground/80 leading-relaxed line-clamp-3">{note.text}</p>
                    <p className="text-[10px] text-muted-foreground mt-1">{new Date(note.updatedAt).toLocaleDateString()}</p>
                  </div>
                ))
              )}
            </div>
          )}
        </div>
      </div>
    </div>
  );
}

function FullScreenBibles({ onClose }) {
  const { appLanguage } = useAppContext();
  const [downloading, setDownloading] = useState({});
  const [downloadingAll, setDownloadingAll] = useState(false);
  const { handleTouchStart, handleTouchEnd } = useSwipeClose(onClose);
  const downloadingRef = useRef({});
  downloadingRef.current = downloading;

  const englishTranslations = TRANSLATIONS.filter((t) => t.language === "en");
  const nepaliTranslations = TRANSLATIONS.filter((t) => t.language === "ne");

  // Stop every running download when the screen closes.
  useEffect(() => {
    return () => cancelAllOfflineDownloads();
  }, []);

  const startDownload = async (translationId, includeAudio) => {
    const TOTAL = 1189;
    setDownloading((prev) => ({ ...prev, [translationId]: { progress: 0, total: TOTAL, done: false } }));
    const textDone = await downloadTranslationForOffline(translationId, (done, total) => {
      setDownloading((prev) => ({ ...prev, [translationId]: { progress: done, total, done: false } }));
    });
    if (textDone && includeAudio) {
      const audioDone = await downloadAudioForOffline(translationId, (done, total) => {
        setDownloading((prev) => ({ ...prev, [translationId]: { progress: TOTAL + done, total: TOTAL * 2, done: false } }));
      });
      setDownloading((prev) => ({ ...prev, [translationId]: { progress: TOTAL, total: TOTAL, done: audioDone } }));
    } else {
      setDownloading((prev) => ({ ...prev, [translationId]: { progress: TOTAL, total: TOTAL, done: textDone } }));
    }
  };

  const cancelDownload = (translationId) => {
    cancelOfflineDownload(translationId);
  };

  const downloadAll = async () => {
    setDownloadingAll(true);
    // Read the done-flags from a ref so the loop sees updates made during the run
    // (the `downloading` state captured at call time would be stale).
    for (const t of TRANSLATIONS) {
      if (downloadingRef.current[t.id]?.done) continue;
      await startDownload(t.id, t.hasAudio);
    }
    setDownloadingAll(false);
  };

  const renderTranslation = (t) => {
    const dl = downloading[t.id];
    const pct = dl ? Math.round((dl.progress / dl.total) * 100) : 0;
    return (
      <div key={t.id} className="flex items-center gap-2 py-2.5 rounded-lg bg-muted/40 px-3">
        <div className="flex-1 min-w-0">
          <div className="flex items-center gap-1.5">
            <span className="text-sm font-body font-medium">{t.name}</span>
            {t.hasAudio && <span className="text-[10px] text-green-600">🔊</span>}
          </div>
          <p className="text-[11px] text-muted-foreground truncate">{t.fullName}</p>
          {dl && !dl.done && (
            <div className="mt-1 h-1 bg-border rounded-full overflow-hidden">
              <div className="h-full bg-accent transition-all" style={{ width: `${pct}%` }} />
            </div>
          )}
        </div>
        {dl?.done ? (
          <CheckCircle2 className="w-5 h-5 text-green-600 shrink-0" />
        ) : dl && !dl.done ? (
          <button
            onClick={() => cancelDownload(t.id)}
            className="shrink-0 flex items-center gap-1 px-2.5 py-1.5 rounded-md bg-destructive/10 text-destructive text-[11px] font-body font-medium hover:bg-destructive/20 transition-colors"
            title={appLanguage === "ne" ? "रद्द गर्नुहोस्" : "Cancel"}
          >
            <XCircle className="w-3.5 h-3.5" />
            {pct}%
          </button>
        ) : (
          <button
            onClick={() => startDownload(t.id, t.hasAudio)}
            className="shrink-0 flex items-center gap-1 px-2.5 py-1.5 rounded-md bg-primary/10 text-primary text-[11px] font-body font-medium hover:bg-primary/20 transition-colors"
          >
            <Download className="w-3.5 h-3.5" />
            {t.hasAudio ? "Text + Audio" : "Text"}
          </button>
        )}
      </div>
    );
  };

  return (
    <div
      className="fixed inset-0 z-[95] bg-background flex flex-col safe-pt"
      onTouchStart={handleTouchStart}
      onTouchEnd={handleTouchEnd}
    >
      <div className="flex items-center gap-3 px-4 py-3 border-b border-border/50 shrink-0">
        <button onClick={onClose} className="text-muted-foreground hover:text-foreground transition-colors p-1 -ml-1">
          <ArrowLeft className="w-6 h-6" />
        </button>
        <h1 className="font-heading text-lg font-semibold">{appLanguage === "ne" ? "बाइबल अनुवाद" : "Bible Translations"}</h1>
      </div>

      <div className="flex-1 overflow-y-auto overscroll-contain">
        <div className="max-w-2xl mx-auto px-4 py-4 space-y-4 pb-12 safe-pb">
          <p className="text-sm text-muted-foreground font-body">{appLanguage === "ne" ? "अफलाइन पठनको लागि बाइबल डाउनलोड गर्नुहोस्।" : "Download Bible translations for offline reading."}</p>
          <button
            onClick={downloadAll}
            disabled={downloadingAll}
            className="w-full flex items-center justify-center gap-2 px-3 py-3 rounded-xl bg-primary text-primary-foreground text-sm font-body font-medium hover:bg-primary/90 transition-colors disabled:opacity-50"
          >
            {downloadingAll ? (
              <><Loader2 className="w-4 h-4 animate-spin" />{appLanguage === "ne" ? "डाउनलोड हुँदै..." : "Downloading..."}</>
            ) : (
              <><Download className="w-4 h-4" />{appLanguage === "ne" ? "सबै डाउनलोड गर्नुहोस्" : "Download All"}</>
            )}
          </button>

          <div>
            <p className="text-xs font-body font-semibold text-foreground/60 uppercase tracking-wider mb-2">English</p>
            <div className="space-y-2">{englishTranslations.map(renderTranslation)}</div>
          </div>
          <div>
            <p className="text-xs font-body font-semibold text-foreground/60 uppercase tracking-wider mb-2">नेपाली</p>
            <div className="space-y-2">{nepaliTranslations.map(renderTranslation)}</div>
          </div>
        </div>
      </div>
    </div>
  );
}

function Section({ title, icon: Icon, children }) {
  return (
    <div>
      <div className="flex items-center gap-2 mb-2">
        {Icon && <Icon className="w-4 h-4 text-muted-foreground" />}
        <h2 className="text-xs font-body font-semibold text-muted-foreground uppercase tracking-wide">{title}</h2>
      </div>
      {children}
    </div>
  );
}

function NavButton({ icon: Icon, iconColor, title, subtitle, onClick }) {
  return (
    <button onClick={onClick} className="w-full flex items-center gap-2.5 px-2 py-2 rounded-lg hover:bg-muted transition-colors text-left">
      <Icon className={cn("w-4 h-4 shrink-0", iconColor)} />
      <div className="min-w-0">
        <p className="text-sm font-body font-medium">{title}</p>
        <p className="text-[11px] text-muted-foreground font-body">{subtitle}</p>
      </div>
    </button>
  );
}

function Divider() {
  return <div className="h-px bg-border/40" />;
}