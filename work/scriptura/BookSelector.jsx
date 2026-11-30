import { BIBLE_BOOKS } from "@/lib/bibleData";
import { ScrollArea } from "@/components/ui/scroll-area";
import { cn } from "@/lib/utils";
import { BookOpen, ChevronRight } from "lucide-react";

export default function BookSelector({ selectedBook, onSelectBook, language }) {
  const sections = [
    { key: "old_testament", label: language === "ne" ? "पुरानो नियम" : "Old Testament", books: BIBLE_BOOKS.old_testament },
    { key: "new_testament", label: language === "ne" ? "नयाँ नियम" : "New Testament", books: BIBLE_BOOKS.new_testament },
  ];

  return (
    <ScrollArea className="h-full">
      <div className="p-3 space-y-5 pb-20 sm:pb-3">
        {sections.map((section) => (
          <div key={section.key}>
            <h3 className="text-[11px] font-body font-semibold uppercase tracking-widest text-muted-foreground px-2 mb-2">
              {section.label}
            </h3>
            <div className="space-y-0.5">
              {section.books.map((book) => (
                <button
                  key={book.id}
                  onClick={() => onSelectBook(book)}
                  className={cn(
                    "w-full flex items-center gap-2.5 px-3 py-2 rounded-lg text-left transition-all duration-200 group",
                    selectedBook?.id === book.id
                      ? "bg-primary text-primary-foreground"
                      : "hover:bg-muted/60 text-foreground"
                  )}
                >
                  <BookOpen className={cn(
                    "w-3.5 h-3.5 shrink-0",
                    selectedBook?.id === book.id ? "text-primary-foreground/70" : "text-muted-foreground"
                  )} />
                  <div className="flex-1 min-w-0">
                    <p className="text-sm font-body font-medium truncate">
                      {language === "ne" ? book.nepali : book.name}
                    </p>
                    {language === "ne" && (
                      <p className="text-[10px] opacity-60 truncate">{book.name}</p>
                    )}
                  </div>
                  <ChevronRight className={cn(
                    "w-3.5 h-3.5 shrink-0 opacity-0 group-hover:opacity-100 transition-opacity",
                    selectedBook?.id === book.id ? "text-primary-foreground/50 opacity-100" : "text-muted-foreground"
                  )} />
                </button>
              ))}
            </div>
          </div>
        ))}
      </div>
    </ScrollArea>
  );
}