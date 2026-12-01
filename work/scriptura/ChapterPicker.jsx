import { useState, useEffect } from "react";
import { cn } from "@/lib/utils";
import { ArrowLeft } from "lucide-react";
import { Button } from "@/components/ui/button";
import { ScrollArea } from "@/components/ui/scroll-area";
import { getChapterVerseCount } from "@/lib/bibleApi";

export default function ChapterPicker({ book, selectedChapter, onSelectChapter, onBack, language, onSelectVerse }) {
  const [pickedChapter, setPickedChapter] = useState(null);

  // Reset the verse-picker state when the book changes, otherwise a previously
  // picked chapter from another book stays selected (empty/wrong verse grid).
  useEffect(() => {
    setPickedChapter(null);
  }, [book?.id]);

  if (!book) return null;

  const chapters = Array.from({ length: book.chapters }, (_, i) => i + 1);

  const handleChapterClick = (ch) => {
    if (pickedChapter === ch) {
      // Already picked, confirm selection
      onSelectChapter(ch);
    } else {
      setPickedChapter(ch);
    }
  };

  const handleVerseClick = (v) => {
    onSelectChapter(pickedChapter);
    if (onSelectVerse) onSelectVerse(v);
  };

  const verses = pickedChapter ? getChapterVerseCount(book.id, pickedChapter) : 0;
  const verseList = verses > 0 ? Array.from({ length: verses }, (_, i) => i + 1) : [];

  return (
    <div className="h-full flex flex-col">
      <div className="p-3 border-b border-border/50">
        <Button variant="ghost" size="sm" className="gap-1.5 text-muted-foreground" onClick={onBack}>
          <ArrowLeft className="w-3.5 h-3.5" />
          <span className="text-xs">{language === "ne" ? "पुस्तकहरू" : "Books"}</span>
        </Button>
        <h3 className="font-heading text-base font-semibold mt-1 px-2">
          {language === "ne" ? book.nepali : book.name}
        </h3>
        <p className="text-[11px] text-muted-foreground px-2">
          {book.chapters} {language === "ne" ? "अध्यायहरू" : "chapters"}
        </p>
      </div>
      <ScrollArea className="flex-1">
        <div className="p-3 pb-20 sm:pb-3">
          {!pickedChapter ? (
            <>
              <p className="text-[10px] font-body font-semibold text-muted-foreground uppercase tracking-wider px-2 mb-2">
                {language === "ne" ? "अध्याय चयन गर्नुहोस्" : "Select Chapter"}
              </p>
              <div className="grid grid-cols-5 gap-1.5">
                {chapters.map((ch) => (
                  <button
                    key={ch}
                    onClick={() => handleChapterClick(ch)}
                    className={cn(
                      "aspect-square rounded-lg flex items-center justify-center text-sm font-body font-medium transition-all duration-200",
                      selectedChapter === ch
                        ? "bg-primary text-primary-foreground shadow-sm"
                        : "bg-muted/40 hover:bg-muted text-foreground"
                    )}
                  >
                    {ch}
                  </button>
                ))}
              </div>
            </>
          ) : (
            <>
              <button
                onClick={() => setPickedChapter(null)}
                className="flex items-center gap-1.5 text-xs font-body text-muted-foreground hover:text-foreground transition-colors mb-2 px-2"
              >
                <ArrowLeft className="w-3 h-3" />
                {language === "ne" ? `अध्याय ${pickedChapter}` : `Chapter ${pickedChapter}`}
              </button>
              <p className="text-[10px] font-body font-semibold text-muted-foreground uppercase tracking-wider px-2 mb-2">
                {language === "ne" ? "पद चयन गर्नुहोस्" : "Select Verse"}
              </p>
              <div className="grid grid-cols-5 gap-1.5">
                {verseList.map((v) => (
                  <button
                    key={v}
                    onClick={() => handleVerseClick(v)}
                    className="aspect-square rounded-lg flex items-center justify-center text-sm font-body font-medium transition-all duration-200 bg-muted/40 hover:bg-muted text-foreground"
                  >
                    {v}
                  </button>
                ))}
              </div>
            </>
          )}
        </div>
      </ScrollArea>
    </div>
  );
}