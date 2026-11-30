import { useState, useEffect } from "react";
import BookSelector from "./BookSelector";
import ChapterPicker from "./ChapterPicker";
import { cn } from "@/lib/utils";

export default function Sidebar({ selectedBook, selectedChapter, onSelectBook, onSelectChapter, language, open, onClose, openToChapters, onSelectVerse }) {
  const [showChapters, setShowChapters] = useState(false);

  useEffect(() => {
    if (open && openToChapters && selectedBook) {
      setShowChapters(true);
    }
  }, [open, openToChapters, selectedBook]);

  const handleSelectBook = (book) => {
    onSelectBook(book);
    setShowChapters(true);
  };

  const handleSelectChapter = (ch) => {
    onSelectChapter(ch);
    setShowChapters(false);
    onClose?.();
  };

  const handleSelectVerse = (v) => {
    onClose?.();
    if (onSelectVerse) onSelectVerse(v);
  };

  const handleBack = () => {
    setShowChapters(false);
  };

  return (
    <>
      {/* Mobile overlay */}
      {open && (
        <div
          className="fixed inset-0 bg-black/30 backdrop-blur-sm z-40 lg:hidden"
          onClick={onClose}
        />
      )}

      <aside
        className={cn(
          "fixed top-[57px] bottom-[60px] sm:bottom-0 left-0 w-72 bg-card border-r border-border/50 z-40 transition-transform duration-300 lg:sticky lg:top-[57px] lg:h-[calc(100vh-57px)] lg:translate-x-0",
          open ? "translate-x-0" : "-translate-x-full"
        )}
      >
        {showChapters && selectedBook ? (
          <ChapterPicker
            book={selectedBook}
            selectedChapter={selectedChapter}
            onSelectChapter={handleSelectChapter}
            onBack={handleBack}
            language={language}
            onSelectVerse={handleSelectVerse}
          />
        ) : (
          <BookSelector
            selectedBook={selectedBook}
            onSelectBook={handleSelectBook}
            language={language}
          />
        )}
      </aside>
    </>
  );
}