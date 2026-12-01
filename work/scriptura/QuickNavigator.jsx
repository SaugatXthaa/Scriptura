import { useState } from "react";
import { ChevronDown, BookOpen } from "lucide-react";
import { ALL_BOOKS } from "@/lib/bibleData";
import { getChapterVerseCount } from "@/lib/bibleApi";
import { cn } from "@/lib/utils";

export default function QuickNavigator({ selectedBook, selectedChapter, language, onSelectBook, onSelectChapter, selectedVerse, onSelectVerse }) {
  const [showBookPicker, setShowBookPicker] = useState(false);
  const [showChapterPicker, setShowChapterPicker] = useState(false);
  const [showVersePicker, setShowVersePicker] = useState(false);

  const bookName = selectedBook
    ? (language === "ne" ? selectedBook.nepali : selectedBook.name)
    : (language === "ne" ? "पुस्तक" : "Book");

  const chapters = selectedBook
    ? Array.from({ length: selectedBook.chapters }, (_, i) => i + 1)
    : [];

  const verseCount = selectedBook && selectedChapter
    ? getChapterVerseCount(selectedBook.id, selectedChapter)
    : 0;
  const verses = verseCount > 0
    ? Array.from({ length: verseCount }, (_, i) => i + 1)
    : [];

  const handleSelectBook = (book) => {
    onSelectBook(book);
    setShowBookPicker(false);
    if (book.chapters > 1) setShowChapterPicker(true);
    else { onSelectChapter(1); }
  };

  const handleSelectChapter = (ch) => {
    onSelectChapter(ch);
    setShowChapterPicker(false);
  };

  const handleSelectVerse = (v) => {
    onSelectVerse?.(v);
    setShowVersePicker(false);
  };

  const OT = ALL_BOOKS.slice(0, 39);
  const NT = ALL_BOOKS.slice(39);

  return (
    <div className="relative flex items-center gap-1.5">
      {/* Book button */}
      <button
        onClick={() => { setShowBookPicker(!showBookPicker); setShowChapterPicker(false); setShowVersePicker(false); }}
        className={cn(
          "flex items-center gap-1 px-2.5 py-1.5 rounded-lg border text-xs font-body font-medium transition-colors",
          showBookPicker
            ? "bg-primary text-primary-foreground border-primary"
            : "border-border/60 bg-background hover:bg-muted text-foreground"
        )}
      >
        <BookOpen className="w-3 h-3" />
        <span className="max-w-[90px] truncate">{bookName}</span>
        <ChevronDown className={cn("w-3 h-3 transition-transform", showBookPicker && "rotate-180")} />
      </button>

      {/* Chapter button */}
      {selectedBook && (
        <button
          onClick={() => { setShowChapterPicker(!showChapterPicker); setShowBookPicker(false); setShowVersePicker(false); }}
          className={cn(
            "flex items-center gap-1 px-2.5 py-1.5 rounded-lg border text-xs font-body font-medium transition-colors",
            showChapterPicker
              ? "bg-primary text-primary-foreground border-primary"
              : "border-border/60 bg-background hover:bg-muted text-foreground"
          )}
        >
          <span>{selectedChapter ? (language === "ne" ? `अध्याय ${selectedChapter}` : `Ch. ${selectedChapter}`) : (language === "ne" ? "अध्याय" : "Chapter")}</span>
          <ChevronDown className={cn("w-3 h-3 transition-transform", showChapterPicker && "rotate-180")} />
        </button>
      )}

      {/* Verse button */}
      {selectedBook && selectedChapter && verses.length > 0 && (
        <button
          onClick={() => { setShowVersePicker(!showVersePicker); setShowBookPicker(false); setShowChapterPicker(false); }}
          className={cn(
            "flex items-center gap-1 px-2.5 py-1.5 rounded-lg border text-xs font-body font-medium transition-colors",
            showVersePicker
              ? "bg-primary text-primary-foreground border-primary"
              : "border-border/60 bg-background hover:bg-muted text-foreground"
          )}
        >
          <span>{selectedVerse ? (language === "ne" ? `पद ${selectedVerse}` : `v. ${selectedVerse}`) : (language === "ne" ? "पद" : "Verse")}</span>
          <ChevronDown className={cn("w-3 h-3 transition-transform", showVersePicker && "rotate-180")} />
        </button>
      )}

      {/* Book picker dropdown */}
      {showBookPicker && (
        <>
          <div className="fixed inset-0 z-40" onClick={() => setShowBookPicker(false)} />
          <div className="absolute top-full left-0 mt-1 z-50 w-64 max-h-80 overflow-y-auto rounded-xl border border-border bg-card shadow-xl">
            <div className="sticky top-0 bg-card px-3 py-2 border-b border-border/50">
              <p className="text-[10px] font-body font-semibold text-muted-foreground uppercase tracking-wider">Old Testament</p>
            </div>
            <div className="p-1">
              {OT.map((book) => (
                <button
                  key={book.id}
                  onClick={() => handleSelectBook(book)}
                  className={cn(
                    "w-full text-left px-3 py-1.5 rounded-lg text-xs font-body hover:bg-muted transition-colors",
                    selectedBook?.id === book.id && "bg-primary/10 text-primary font-semibold"
                  )}
                >
                  {language === "ne" ? book.nepali : book.name}
                  <span className="ml-1 text-muted-foreground">({book.chapters})</span>
                </button>
              ))}
            </div>
            <div className="sticky top-0 bg-card px-3 py-2 border-t border-b border-border/50">
              <p className="text-[10px] font-body font-semibold text-muted-foreground uppercase tracking-wider">New Testament</p>
            </div>
            <div className="p-1">
              {NT.map((book) => (
                <button
                  key={book.id}
                  onClick={() => handleSelectBook(book)}
                  className={cn(
                    "w-full text-left px-3 py-1.5 rounded-lg text-xs font-body hover:bg-muted transition-colors",
                    selectedBook?.id === book.id && "bg-primary/10 text-primary font-semibold"
                  )}
                >
                  {language === "ne" ? book.nepali : book.name}
                  <span className="ml-1 text-muted-foreground">({book.chapters})</span>
                </button>
              ))}
            </div>
          </div>
        </>
      )}

      {/* Chapter picker dropdown */}
      {showChapterPicker && selectedBook && (
        <>
          <div className="fixed inset-0 z-40" onClick={() => setShowChapterPicker(false)} />
          <div className="absolute top-full left-0 mt-1 z-50 w-52 max-h-72 overflow-y-auto rounded-xl border border-border bg-card shadow-xl p-2">
            <p className="text-[10px] font-body font-semibold text-muted-foreground uppercase tracking-wider px-2 mb-2">
              {language === "ne" ? "अध्याय चयन गर्नुहोस्" : "Select Chapter"}
            </p>
            <div className="grid grid-cols-5 gap-1">
              {chapters.map((ch) => (
                <button
                  key={ch}
                  onClick={() => handleSelectChapter(ch)}
                  className={cn(
                    "h-8 w-full rounded-lg text-xs font-body font-medium transition-colors",
                    selectedChapter === ch
                      ? "bg-primary text-primary-foreground"
                      : "bg-muted hover:bg-muted/80 text-foreground"
                  )}
                >
                  {ch}
                </button>
              ))}
            </div>
          </div>
        </>
      )}

      {/* Verse picker dropdown */}
      {showVersePicker && selectedBook && selectedChapter && verses.length > 0 && (
        <>
          <div className="fixed inset-0 z-40" onClick={() => setShowVersePicker(false)} />
          <div className="absolute top-full left-0 mt-1 z-50 w-52 max-h-72 overflow-y-auto rounded-xl border border-border bg-card shadow-xl p-2">
            <p className="text-[10px] font-body font-semibold text-muted-foreground uppercase tracking-wider px-2 mb-2">
              {language === "ne" ? "पद चयन गर्नुहोस्" : "Select Verse"}
            </p>
            <div className="grid grid-cols-5 gap-1">
              {verses.map((v) => (
                <button
                  key={v}
                  onClick={() => handleSelectVerse(v)}
                  className={cn(
                    "h-8 w-full rounded-lg text-xs font-body font-medium transition-colors",
                    selectedVerse === v
                      ? "bg-primary text-primary-foreground"
                      : "bg-muted hover:bg-muted/80 text-foreground"
                  )}
                >
                  {v}
                </button>
              ))}
            </div>
          </div>
        </>
      )}
    </div>
  );
}