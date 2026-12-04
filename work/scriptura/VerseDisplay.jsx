import { useState, useEffect } from "react";
import { cn } from "@/lib/utils";
import { Heart, Copy, Check, ChevronDown, ChevronUp, BookOpen, Share2, Link2, StickyNote, Highlighter, X } from "lucide-react";

const HIGHLIGHT_COLORS = [
  { id: "yellow", bg: "bg-yellow-200/70 dark:bg-yellow-800/30", dot: "bg-yellow-400", label: "Yellow" },
  { id: "green", bg: "bg-green-200/70 dark:bg-green-800/30", dot: "bg-green-400", label: "Green" },
  { id: "blue", bg: "bg-blue-200/70 dark:bg-blue-800/30", dot: "bg-blue-400", label: "Blue" },
  { id: "pink", bg: "bg-pink-200/70 dark:bg-pink-800/30", dot: "bg-pink-400", label: "Pink" },
  { id: "orange", bg: "bg-orange-200/70 dark:bg-orange-800/30", dot: "bg-orange-400", label: "Orange" },
  { id: "purple", bg: "bg-purple-200/70 dark:bg-purple-800/30", dot: "bg-purple-400", label: "Purple" },
];
import { toast } from "sonner";
import { TRANSLATIONS } from "@/lib/bibleData";
import { motion, AnimatePresence } from "framer-motion";
import { useAppContext } from "@/lib/AppContext";
import { Textarea } from "@/components/ui/textarea";
import { Button } from "@/components/ui/button";
import CrossReferencePanel from "./CrossReferencePanel";
import AudioPlayer from "./AudioPlayer";

export default function VerseDisplay({
  verses,
  parallelVerses,
  bookName,
  bookId,
  chapter,
  translation,
  parallelTranslation,
  isLoading,
  sideBySide,
  isBookmarked,
  onToggleBookmark,
  getBookmarkNote,
  onUpdateNote,
  onNavigateTo,
}) {
  const [copiedVerse, setCopiedVerse] = useState(null);
  const [expandedNote, setExpandedNote] = useState(null);
  const [expandedCrossRef, setExpandedCrossRef] = useState(null);
  const [highlightPicker, setHighlightPicker] = useState(null);
  const { fontSize, getVerseNote, setVerseNote, markChapterRead, getVerseHighlight, setVerseHighlight } = useAppContext();

  const translationInfo = TRANSLATIONS.find((t) => t.id === translation);
  const parallelInfo = TRANSLATIONS.find((t) => t.id === parallelTranslation);
  const isNepali = translationInfo?.language === "ne";
  const fontStyle = { fontSize: `${fontSize || 16}px`, lineHeight: `${(fontSize || 16) * 1.75}px` };

  // Clipboard helper with fallback for non-secure contexts (http) where
  // navigator.clipboard may be unavailable.
  const copyText = async (text) => {
    try {
      if (navigator.clipboard?.writeText) {
        await navigator.clipboard.writeText(text);
        return true;
      }
      throw new Error("clipboard unavailable");
    } catch {
      try {
        const ta = document.createElement("textarea");
        ta.value = text;
        ta.style.position = "fixed";
        ta.style.opacity = "0";
        document.body.appendChild(ta);
        ta.select();
        const ok = document.execCommand("copy");
        document.body.removeChild(ta);
        return ok;
      } catch {
        return false;
      }
    }
  };

  const handleCopy = async (verse) => {
    const transName = translationInfo?.name || translation;
    const text = `${bookName} ${chapter}:${verse.verse} (${transName})\n"${verse.text}"`;
    const ok = await copyText(text);
    if (ok) {
      setCopiedVerse(verse.verse);
      toast.success("Verse copied");
      setTimeout(() => setCopiedVerse(null), 2000);
    } else {
      toast.error("Could not copy — please copy manually");
    }
  };

  const handleShare = async (verse) => {
    const transName = translationInfo?.name || translation;
    const text = `${bookName} ${chapter}:${verse.verse} (${transName})\n"${verse.text}"`;
    try {
      if (navigator.share) {
        await navigator.share({ text, title: `${bookName} ${chapter}:${verse.verse}` });
      } else {
        const ok = await copyText(text);
        if (ok) toast.success("Verse copied to clipboard");
        else toast.error("Sharing is not available in this browser");
      }
    } catch (err) {
      // User cancelled the share sheet — don't fall back or show an error.
      if (err?.name === "AbortError") return;
      const ok = await copyText(text);
      if (ok) toast.success("Verse copied to clipboard");
      else toast.error("Sharing is not available in this browser");
    }
  };

  const handleBookmark = (verse) => {
    const faved = isBookmarked(bookId, chapter, verse.verse);
    onToggleBookmark({
      bookId,
      bookName,
      chapter,
      verse: verse.verse,
      text: verse.text,
      translation,
    });
    toast.success(faved ? "Removed from bookmarks" : "Verse bookmarked");
  };

  // Mark chapter as read when verses are rendered
  useEffect(() => {
    if (verses && verses.length > 0 && bookId && chapter) {
      markChapterRead(bookId, chapter);
    }
  }, [verses, bookId, chapter, markChapterRead]);

  if (isLoading) {
    return (
      <div className="space-y-4 animate-pulse p-6 max-w-2xl mx-auto">
        {Array.from({ length: 8 }).map((_, i) => (
          <div key={i} className="space-y-2">
            <div className="h-4 bg-muted rounded w-full" />
            <div className="h-4 bg-muted rounded w-5/6" />
          </div>
        ))}
      </div>
    );
  }

  if (!verses || verses.length === 0) {
    return (
      <div className="flex flex-col items-center justify-center py-20 text-center px-6">
        <div className="w-16 h-16 rounded-2xl bg-muted flex items-center justify-center mb-4">
          <BookOpen className="w-7 h-7 text-muted-foreground" />
        </div>
        <h3 className="font-display text-lg font-semibold mb-1">
          {isNepali ? "अध्याय चयन गर्नुहोस्" : "Select a Chapter"}
        </h3>
        <p className="text-sm text-muted-foreground max-w-xs font-body">
          {isNepali
            ? "पढ्न सुरु गर्न बायाँबाट एउटा पुस्तक र अध्याय छान्नुहोस्।"
            : "Choose a book and chapter from the sidebar to begin reading."}
        </p>
      </div>
    );
  }

  const parallelMap = {};
  if (sideBySide && parallelVerses) {
    parallelVerses.forEach((v) => { parallelMap[v.verse] = v.text; });
  }

  return (
    <AnimatePresence mode="wait">
      <motion.div
        key={`${bookId}-${chapter}-${translation}-${parallelTranslation}-${sideBySide}`}
        initial={{ opacity: 0, y: 10 }}
        animate={{ opacity: 1, y: 0 }}
        exit={{ opacity: 0 }}
        transition={{ duration: 0.3 }}
        className="max-w-3xl mx-auto"
      >
        {/* Chapter header */}
        <div className="text-center py-8 px-6">
          <p className="text-xs font-body font-semibold uppercase tracking-[0.2em] text-accent mb-2">
            {translationInfo?.name}
            {sideBySide && parallelInfo ? ` · ${parallelInfo.name}` : ""}
          </p>
          <h2 className={cn("font-display font-semibold mb-1", isNepali ? "text-xl sm:text-2xl" : "text-2xl sm:text-3xl")}>
            {bookName}
          </h2>
          <div className="flex items-center justify-center gap-3 mt-1">
            <div className="h-px w-10 bg-border" />
            <span className="font-display text-lg text-muted-foreground">
              {isNepali ? `अध्याय ${chapter}` : `Chapter ${chapter}`}
            </span>
            <div className="h-px w-10 bg-border" />
          </div>
        </div>

        {/* Audio player (NNRV only) */}
        <AudioPlayer bookId={bookId} chapter={chapter} translation={translation} />

        {/* Verses */}
        <div className="px-3 sm:px-6 pb-12 space-y-1">
          {verses.map((verse) => {
            const faved = isBookmarked(bookId, chapter, verse.verse);
            const noteExpanded = expandedNote === verse.verse;
            const noteText = getVerseNote(bookId, chapter, verse.verse);
            const crossRefKey = `${bookId}.${chapter}.${verse.verse}`;
            const crossRefExpanded = expandedCrossRef === crossRefKey;
            const highlightId = getVerseHighlight(bookId, chapter, verse.verse);
            const highlightColor = HIGHLIGHT_COLORS.find(c => c.id === highlightId);
            const pickerOpen = highlightPicker === verse.verse;

            return (
              <div
                key={verse.verse}
                id={`verse-${verse.verse}`}
                className={cn(
                  "group rounded-xl p-3 -mx-3 transition-colors duration-150 scroll-mt-32",
                  faved ? "bg-accent/10" : "hover:bg-muted/40",
                  highlightColor && highlightColor.bg
                )}
              >
                {/* Side-by-side or single */}
                {sideBySide && parallelMap[verse.verse] ? (
                  <div className="grid grid-cols-2 gap-2 sm:gap-4">
                    <div className="min-w-0">
                      <sup className="text-[10px] font-body font-bold text-accent mr-1 select-none">
                        {verse.verse}
                      </sup>
                      <span className="font-display italic break-words" style={fontStyle}>
                        {verse.text}
                      </span>
                    </div>
                    <div className="min-w-0 border-l border-border/40 pl-2 sm:pl-4">
                      <span
                        className={cn("break-words", parallelInfo?.language === "ne" ? "font-body" : "font-display italic")}
                        style={fontStyle}
                      >
                        {parallelMap[verse.verse]}
                      </span>
                    </div>
                  </div>
                ) : (
                  <div>
                    <sup className="text-[10px] font-body font-bold text-accent mr-1 select-none">
                      {verse.verse}
                    </sup>
                    <span
                      className={isNepali ? "font-body" : "font-display italic"}
                      style={fontStyle}
                    >
                      {verse.text}
                    </span>
                  </div>
                )}

                {/* Action row */}
                <div className={cn(
                  "flex items-center gap-1 mt-2 transition-opacity flex-wrap",
                  faved ? "opacity-100" : "opacity-0 group-hover:opacity-100"
                )}>
                  <button
                    onClick={() => handleBookmark(verse)}
                    className={cn(
                      "flex items-center gap-1 px-2 py-1 rounded-lg text-xs font-body transition-colors",
                      faved
                        ? "bg-red-100 text-red-600 shadow-[0_0_10px_rgba(239,68,68,.35)] dark:bg-red-950 dark:text-red-400"
                        : "hover:bg-muted text-muted-foreground"
                    )}
                  >
                    <Heart className={cn(
                      "w-3.5 h-3.5 transition-all",
                      faved
                        ? "fill-red-500 text-red-500 drop-shadow-[0_0_7px_rgba(239,68,68,.85)] scale-110"
                        : "text-muted-foreground"
                    )} />
                    <span>{faved ? "Saved" : "Bookmark"}</span>
                  </button>

                  <button
                    onClick={() => handleCopy(verse)}
                    className="flex items-center gap-1 px-2 py-1 rounded-lg text-xs font-body text-muted-foreground hover:bg-muted transition-colors"
                  >
                    {copiedVerse === verse.verse
                      ? <Check className="w-3.5 h-3.5 text-green-600" />
                      : <Copy className="w-3.5 h-3.5" />}
                    <span>Copy</span>
                  </button>

                  <button
                    onClick={() => handleShare(verse)}
                    className="flex items-center gap-1 px-2 py-1 rounded-lg text-xs font-body text-muted-foreground hover:bg-muted transition-colors"
                  >
                    <Share2 className="w-3.5 h-3.5" />
                    <span>Share</span>
                  </button>

                  <button
                    onClick={() => setExpandedCrossRef(crossRefExpanded ? null : crossRefKey)}
                    className={cn(
                      "flex items-center gap-1 px-2 py-1 rounded-lg text-xs font-body transition-colors",
                      crossRefExpanded
                        ? "bg-primary/10 text-primary"
                        : "hover:bg-muted text-muted-foreground"
                    )}
                  >
                    <Link2 className="w-3.5 h-3.5" />
                    <span>Cross Refs</span>
                  </button>

                  <button
                    onClick={() => setExpandedNote(noteExpanded ? null : verse.verse)}
                    className={cn(
                      "flex items-center gap-1 px-2 py-1 rounded-lg text-xs font-body transition-colors",
                      noteText
                        ? "bg-yellow-100 text-yellow-700 dark:bg-yellow-950 dark:text-yellow-400"
                        : "hover:bg-muted text-muted-foreground"
                    )}
                  >
                    <StickyNote className="w-3.5 h-3.5" />
                    <span>{noteText ? "Note ✓" : "Note"}</span>
                  </button>

                  <div className="relative">
                    <button
                      onClick={() => setHighlightPicker(pickerOpen ? null : verse.verse)}
                      className={cn(
                        "flex items-center gap-1 px-2 py-1 rounded-lg text-xs font-body transition-colors",
                        highlightColor ? "bg-primary/10 text-primary" : "hover:bg-muted text-muted-foreground"
                      )}
                    >
                      <Highlighter className="w-3.5 h-3.5" />
                      <span>Highlight</span>
                      {highlightColor && <span className={cn("w-2.5 h-2.5 rounded-full", highlightColor.dot)} />}
                    </button>
                    {pickerOpen && (
                      <div className="absolute top-full left-0 mt-1 z-20 flex items-center gap-1.5 p-2 rounded-xl border border-border bg-card shadow-lg">
                        {HIGHLIGHT_COLORS.map(c => (
                          <button
                            key={c.id}
                            onClick={() => {
                              setVerseHighlight(bookId, chapter, verse.verse, highlightId === c.id ? null : c.id);
                              setHighlightPicker(null);
                            }}
                            className={cn(
                              "w-6 h-6 rounded-full border-2 transition-transform hover:scale-110",
                              c.dot,
                              highlightId === c.id ? "border-primary ring-2 ring-primary/30" : "border-border"
                            )}
                            title={c.label}
                          />
                        ))}
                        {highlightId && (
                          <button
                            onClick={() => { setVerseHighlight(bookId, chapter, verse.verse, null); setHighlightPicker(null); }}
                            className="w-6 h-6 rounded-full flex items-center justify-center border border-border bg-muted hover:bg-destructive hover:text-destructive-foreground transition-colors"
                          >
                            <X className="w-3 h-3" />
                          </button>
                        )}
                      </div>
                    )}
                  </div>
                </div>

                {/* Cross Reference Panel */}
                <AnimatePresence>
                  {crossRefExpanded && (
                    <motion.div
                      initial={{ opacity: 0, height: 0 }}
                      animate={{ opacity: 1, height: "auto" }}
                      exit={{ opacity: 0, height: 0 }}
                      className="overflow-hidden"
                    >
                      <div className="mt-3 pl-2">
                        <CrossReferencePanel
                          bookId={bookId}
                          chapter={chapter}
                          verse={verse.verse}
                          translation={translation}
                          onNavigateTo={onNavigateTo}
                          onClose={() => setExpandedCrossRef(null)}
                        />
                      </div>
                    </motion.div>
                  )}
                </AnimatePresence>

                {/* Note panel — available on any verse */}
                <AnimatePresence>
                  {noteExpanded && (
                    <motion.div
                      initial={{ opacity: 0, height: 0 }}
                      animate={{ opacity: 1, height: "auto" }}
                      exit={{ opacity: 0, height: 0 }}
                      className="overflow-hidden"
                    >
                      <div className="mt-3 pt-3 border-t border-border/30">
                        <p className="text-[11px] font-body text-muted-foreground mb-1.5 font-medium">
                          Personal Reflection / Note
                        </p>
                        <Textarea
                          value={noteText}
                          onChange={(e) => setVerseNote(bookId, chapter, verse.verse, e.target.value)}
                          placeholder="Write your reflection or note here..."
                          className="min-h-[80px] text-sm font-body resize-none bg-background/60"
                          autoFocus
                        />
                        <Button
                          size="sm"
                          variant="ghost"
                          className="mt-1.5 text-xs font-body h-7"
                          onClick={() => setExpandedNote(null)}
                        >
                          Done
                        </Button>
                      </div>
                    </motion.div>
                  )}
                </AnimatePresence>
              </div>
            );
          })}
        </div>
      </motion.div>
    </AnimatePresence>
  );
}