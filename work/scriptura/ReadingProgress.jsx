import { useState } from "react";
import { TrendingUp, ChevronRight, CheckCircle2 } from "lucide-react";
import { useAppContext } from "@/lib/AppContext";
import { ALL_BOOKS } from "@/lib/bibleData";
import { cn } from "@/lib/utils";

export default function ReadingProgress({ language, onNavigateTo }) {
  const { getBookProgress, isChapterRead } = useAppContext();
  const [expanded, setExpanded] = useState(false);
  const isNe = language === "ne";

  // Compute overall stats
  const totalChapters = ALL_BOOKS.reduce((s, b) => s + b.chapters, 0);
  const readCount = ALL_BOOKS.reduce((s, b) => {
    const { read } = getBookProgress(b);
    return s + read;
  }, 0);
  const overallPct = Math.round((readCount / totalChapters) * 100);

  // Find next unread chapter
  let nextBook = null, nextChapter = null;
  for (const book of ALL_BOOKS) {
    let found = false;
    for (let c = 1; c <= book.chapters; c++) {
      if (!isChapterRead(book.id, c)) {
        nextBook = book;
        nextChapter = c;
        found = true;
        break;
      }
    }
    if (found) break;
  }

  // Books with partial progress (started but not finished)
  const inProgress = ALL_BOOKS.filter(b => {
    const { read, total } = getBookProgress(b);
    return read > 0 && read < total;
  });

  return (
    <section>
      <button
        onClick={() => setExpanded(!expanded)}
        className="w-full flex items-center justify-between mb-3"
      >
        <div className="flex items-center gap-2">
          <TrendingUp className="w-4 h-4 text-accent" />
          <h2 className="font-display text-lg font-semibold">
            {isNe ? "पठन प्रगति" : "Reading Progress"}
          </h2>
        </div>
        <span className="text-sm font-body font-semibold text-accent">{overallPct}%</span>
      </button>

      {/* Progress bar */}
      <div className="h-2 bg-muted rounded-full overflow-hidden mb-3">
        <div
          className="h-full bg-accent rounded-full transition-all duration-700"
          style={{ width: `${overallPct}%` }}
        />
      </div>

      <p className="text-xs font-body text-muted-foreground mb-3">
        {isNe
          ? `${readCount} / ${totalChapters} अध्याय पढिएको`
          : `${readCount} of ${totalChapters} chapters read`}
      </p>

      {/* Next chapter to read */}
      {nextBook && (
        <button
          onClick={() => onNavigateTo(nextBook.id, nextChapter)}
          className="w-full flex items-center gap-3 px-4 py-3 rounded-xl border border-primary/30 bg-primary/5 hover:bg-primary/10 transition-colors mb-3 text-left"
        >
          <div className="flex-1">
            <p className="text-[11px] font-body text-muted-foreground uppercase tracking-wide font-medium mb-0.5">
              {isNe ? "अर्को अध्याय" : "Next Chapter"}
            </p>
            <p className="text-sm font-body font-semibold text-foreground">
              {isNe ? nextBook.nepali : nextBook.name} {isNe ? `अध्याय ${nextChapter}` : `Chapter ${nextChapter}`}
            </p>
          </div>
          <ChevronRight className="w-4 h-4 text-primary shrink-0" />
        </button>
      )}

      {/* In-progress books */}
      {inProgress.length > 0 && (
        <div>
          <p className="text-[11px] font-body text-muted-foreground uppercase tracking-wide font-medium mb-2">
            {isNe ? "जारी पुस्तकहरू" : "In Progress"}
          </p>
          <div className="space-y-2">
            {inProgress.slice(0, expanded ? undefined : 3).map(book => {
              const { read, total } = getBookProgress(book);
              const pct = Math.round((read / total) * 100);
              return (
                <button
                  key={book.id}
                  onClick={() => {
                    // navigate to first unread chapter
                    for (let c = 1; c <= book.chapters; c++) {
                      if (!isChapterRead(book.id, c)) {
                        onNavigateTo(book.id, c);
                        break;
                      }
                    }
                  }}
                  className="w-full flex items-center gap-3 px-3 py-2.5 rounded-xl border border-border/40 bg-card hover:bg-muted/40 transition-colors text-left"
                >
                  <div className="flex-1 min-w-0">
                    <div className="flex items-center justify-between mb-1">
                      <span className="text-xs font-body font-medium truncate">
                        {isNe ? book.nepali : book.name}
                      </span>
                      <span className="text-[10px] text-muted-foreground font-body ml-2 shrink-0">
                        {read}/{total}
                      </span>
                    </div>
                    <div className="h-1.5 bg-muted rounded-full overflow-hidden">
                      <div
                        className="h-full bg-accent/70 rounded-full transition-all"
                        style={{ width: `${pct}%` }}
                      />
                    </div>
                  </div>
                  <ChevronRight className="w-3.5 h-3.5 text-muted-foreground shrink-0" />
                </button>
              );
            })}
          </div>
          {inProgress.length > 3 && (
            <button
              onClick={() => setExpanded(!expanded)}
              className="text-xs font-body text-primary hover:underline mt-2 w-full text-center"
            >
              {expanded ? (isNe ? "कम देखाउनुहोस्" : "Show less") : (isNe ? `${inProgress.length - 3} थप देखाउनुहोस्` : `Show ${inProgress.length - 3} more`)}
            </button>
          )}
        </div>
      )}

      {readCount === 0 && (
        <p className="text-xs font-body text-muted-foreground text-center py-2">
          {isNe ? "बाइबल पढ्न सुरु गर्नुहोस् — प्रगति यहाँ देखिनेछ।" : "Start reading the Bible — your progress will appear here."}
        </p>
      )}
    </section>
  );
}