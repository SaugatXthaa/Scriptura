import { useState, useEffect } from "react";
import { getCrossReferences } from "@/lib/crossReferences";
import { getChapterVerses } from "@/lib/bibleApi";
import { getBookById } from "@/lib/bibleData";
import { Link2, ChevronRight, Loader2, X, RefreshCw } from "lucide-react";
import { motion, AnimatePresence } from "framer-motion";
import { cn } from "@/lib/utils";

export default function CrossReferencePanel({ bookId, chapter, verse, translation, onNavigateTo, onClose }) {
  const [crossRefs, setCrossRefs] = useState([]);
  const [verseTexts, setVerseTexts] = useState({});
  const [loading, setLoading] = useState(false);
  const [errors, setErrors] = useState({});
  const [expanded, setExpanded] = useState(null);

  useEffect(() => {
    if (!bookId || !chapter || !verse) return;
    const refs = getCrossReferences(bookId, chapter, verse);
    setCrossRefs(refs);
    setVerseTexts({});
    setErrors({});
    setExpanded(null);
  }, [bookId, chapter, verse, translation]);

  const loadVerseText = async (ref) => {
    const key = `${ref.bookId}.${ref.chapter}.${ref.verseStart}`;
    if (verseTexts[key]) {
      setExpanded(expanded === key ? null : key);
      return;
    }
    setLoading(key);
    setErrors((prev) => ({ ...prev, [key]: false }));
    try {
      const verses = await getChapterVerses(ref.bookId, ref.chapter, translation);
      const found = verses.find((v) => v.verse === ref.verseStart);
      if (found) {
        setVerseTexts((prev) => ({ ...prev, [key]: found.text }));
        setExpanded(key);
      } else {
        setErrors((prev) => ({ ...prev, [key]: true }));
      }
    } catch {
      setErrors((prev) => ({ ...prev, [key]: true }));
    }
    setLoading(null);
  };

  if (crossRefs.length === 0) return null;

  return (
    <div className="mt-4 border border-border/40 rounded-xl overflow-hidden bg-card">
      <div className="flex items-center justify-between px-4 py-2.5 bg-muted/40 border-b border-border/30">
        <div className="flex items-center gap-2">
          <Link2 className="w-3.5 h-3.5 text-accent" />
          <span className="text-xs font-body font-semibold text-foreground">
            Cross References ({crossRefs.length})
          </span>
        </div>
        {onClose && (
          <button onClick={onClose} className="p-0.5 hover:bg-muted rounded text-muted-foreground">
            <X className="w-3.5 h-3.5" />
          </button>
        )}
      </div>

      <div className="divide-y divide-border/20">
        {crossRefs.map((ref) => {
          const key = `${ref.bookId}.${ref.chapter}.${ref.verseStart}`;
          const isExpanded = expanded === key;
          const isLoading = loading === key;
          const text = verseTexts[key];
          const hasError = errors[key];

          return (
            <div key={key} className="px-4 py-2.5">
              <div className="flex items-center justify-between gap-2">
                <button
                  onClick={() => loadVerseText(ref)}
                  className="flex items-center gap-2 flex-1 text-left group"
                >
                  <span className="text-xs font-body font-semibold text-primary min-w-[80px]">
                    {ref.label}
                  </span>
                  {isLoading ? (
                    <Loader2 className="w-3 h-3 animate-spin text-muted-foreground" />
                  ) : hasError ? (
                    <RefreshCw className="w-3 h-3 text-destructive" />
                  ) : (
                    <ChevronRight
                      className={cn(
                        "w-3 h-3 text-muted-foreground transition-transform",
                        isExpanded && "rotate-90"
                      )}
                    />
                  )}
                  {!isExpanded && !isLoading && text && (
                    <span className="text-xs text-muted-foreground font-body truncate max-w-[200px]">
                      {text}
                    </span>
                  )}
                  {hasError && (
                    <span className="text-[10px] text-destructive font-body">Tap to retry</span>
                  )}
                </button>

                <button
                  onClick={() => {
                    const book = getBookById(ref.bookId);
                    if (book) onNavigateTo(ref.bookId, ref.chapter);
                  }}
                  className="text-[10px] font-body text-muted-foreground hover:text-primary px-2 py-1 rounded hover:bg-muted transition-colors shrink-0"
                >
                  Read →
                </button>
              </div>

              <AnimatePresence>
                {isExpanded && text && (
                  <motion.div
                    initial={{ opacity: 0, height: 0 }}
                    animate={{ opacity: 1, height: "auto" }}
                    exit={{ opacity: 0, height: 0 }}
                    className="overflow-hidden"
                  >
                    <p className="mt-2 text-sm font-display italic text-foreground/80 leading-relaxed pl-3 border-l-2 border-accent/40">
                      "{text}"
                    </p>
                    <p className="text-[10px] text-muted-foreground font-body mt-1 pl-3">
                      — {ref.label} ({translation})
                    </p>
                  </motion.div>
                )}
              </AnimatePresence>
            </div>
          );
        })}
      </div>
    </div>
  );
}