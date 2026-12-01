import { useState } from "react";
import { ChevronLeft, ChevronRight, LayoutGrid, X } from "lucide-react";
import { cn } from "@/lib/utils";
import { ALL_BOOKS } from "@/lib/bibleData";

// Real chapter navigation bar for the Read tab: previous/next chapter (crossing
// book boundaries), plus a chapter grid for direct jumps. This restores the
// component that was accidentally overwritten with a duplicate of SongLyricsView.
export default function ChapterNav({ book, chapter, onChangeChapter, language }) {
  const [pickerOpen, setPickerOpen] = useState(false);
  const isNe = language === "ne";

  const bookIndex = ALL_BOOKS.findIndex((b) => b.id === book?.id);
  const currentBook = bookIndex >= 0 ? ALL_BOOKS[bookIndex] : book;

  const goPrev = () => {
    if (!currentBook) return;
    if (chapter > 1) {
      onChangeChapter(chapter - 1);
    } else if (bookIndex > 0) {
      const prevBook = ALL_BOOKS[bookIndex - 1];
      onChangeChapter(prevBook.chapters);
    }
  };

  const goNext = () => {
    if (!currentBook) return;
    if (chapter < currentBook.chapters) {
      onChangeChapter(chapter + 1);
    } else if (bookIndex >= 0 && bookIndex < ALL_BOOKS.length - 1) {
      onChangeChapter(1);
    }
  };

  const atStart = chapter <= 1 && bookIndex <= 0;
  const atEnd = chapter >= currentBook?.chapters && bookIndex >= ALL_BOOKS.length - 1;

  return (
    <div className="fixed bottom-[62px] sm:bottom-0 left-0 right-0 sm:left-72 z-30 px-3 pb-3 sm:pb-4 pointer-events-none">
      <div className="max-w-3xl mx-auto">
        <div className="pointer-events-auto flex items-center justify-between gap-2 rounded-2xl border border-border/60 bg-card/95 backdrop-blur-xl shadow-lg px-2 py-2">
          {/* Previous chapter */}
          <button
            onClick={goPrev}
            disabled={atStart}
            className={cn(
              "flex items-center gap-1 px-3 py-2 rounded-xl text-sm font-body font-medium transition-colors shrink-0",
              atStart
                ? "text-muted-foreground/40 cursor-not-allowed"
                : "text-foreground hover:bg-muted"
            )}
          >
            <ChevronLeft className="w-4 h-4" />
            <span className="hidden sm:inline">{isNe ? "अघिल्लो" : "Prev"}</span>
          </button>

          {/* Book · Chapter (opens chapter grid) */}
          <button
            onClick={() => setPickerOpen((v) => !v)}
            className="flex-1 min-w-0 flex flex-col items-center justify-center px-2 py-1 rounded-xl hover:bg-muted transition-colors"
          >
            <span className="text-sm font-display font-semibold truncate max-w-full">
              {currentBook ? (isNe ? currentBook.nepali : currentBook.name) : ""}
            </span>
            <span className="text-[11px] font-body text-muted-foreground">
              {isNe ? `अध्याय ${chapter}` : `Chapter ${chapter}`}
            </span>
          </button>

          {/* Next chapter */}
          <button
            onClick={goNext}
            disabled={atEnd}
            className={cn(
              "flex items-center gap-1 px-3 py-2 rounded-xl text-sm font-body font-medium transition-colors shrink-0",
              atEnd
                ? "text-muted-foreground/40 cursor-not-allowed"
                : "text-foreground hover:bg-muted"
            )}
          >
            <span className="hidden sm:inline">{isNe ? "अर्को" : "Next"}</span>
            <ChevronRight className="w-4 h-4" />
          </button>
        </div>
      </div>

      {/* Chapter grid popover */}
      {pickerOpen && (
        <div className="pointer-events-auto fixed inset-0 z-40" onClick={() => setPickerOpen(false)}>
          <div
            className="absolute bottom-24 left-1/2 -translate-x-1/2 w-[min(92vw,340px)] max-h-[50vh] overflow-y-auto rounded-2xl border border-border bg-card shadow-2xl p-4"
            onClick={(e) => e.stopPropagation()}
          >
            <div className="flex items-center justify-between mb-3">
              <p className="text-sm font-display font-semibold">
                {currentBook ? (isNe ? currentBook.nepali : currentBook.name) : ""}
              </p>
              <button
                onClick={() => setPickerOpen(false)}
                className="p-1 rounded-lg hover:bg-muted text-muted-foreground"
              >
                <X className="w-4 h-4" />
              </button>
            </div>
            <div className="flex items-center gap-1.5 text-[11px] font-body text-muted-foreground mb-2">
              <LayoutGrid className="w-3 h-3" />
              <span>{isNe ? "अध्याय छान्नुहोस्" : "Choose a chapter"}</span>
            </div>
            <div className="grid grid-cols-6 sm:grid-cols-7 gap-1.5">
              {Array.from({ length: currentBook?.chapters || 0 }, (_, i) => i + 1).map((ch) => (
                <button
                  key={ch}
                  onClick={() => {
                    onChangeChapter(ch);
                    setPickerOpen(false);
                  }}
                  className={cn(
                    "h-9 rounded-lg text-sm font-body font-medium transition-colors",
                    ch === chapter
                      ? "bg-primary text-primary-foreground"
                      : "bg-muted/40 hover:bg-muted text-foreground"
                  )}
                >
                  {ch}
                </button>
              ))}
            </div>
          </div>
        </div>
      )}
    </div>
  );
}
