import { useState } from "react";
import {
  Dialog,
  DialogContent,
  DialogHeader,
  DialogTitle,
} from "@/components/ui/dialog";
import { Input } from "@/components/ui/input";
import { Search, BookOpen } from "lucide-react";
import { ALL_BOOKS } from "@/lib/bibleData";

export default function SearchDialog({ open, onClose, onSelectBook, language }) {
  const [query, setQuery] = useState("");

  const filtered = query.trim()
    ? ALL_BOOKS.filter(
        (b) =>
          b.name.toLowerCase().includes(query.toLowerCase()) ||
          b.nepali.includes(query)
      )
    : [];

  const handleSelect = (book) => {
    onSelectBook(book);
    setQuery("");
    onClose();
  };

  return (
    <Dialog open={open} onOpenChange={onClose}>
      <DialogContent className="max-w-md p-0 gap-0 overflow-hidden">
        <DialogHeader className="p-4 pb-0">
          <DialogTitle className="font-display text-lg">
            {language === "ne" ? "पुस्तक खोज्नुहोस्" : "Search Books"}
          </DialogTitle>
        </DialogHeader>
        <div className="p-4">
          <div className="relative">
            <Search className="absolute left-3 top-1/2 -translate-y-1/2 w-4 h-4 text-muted-foreground" />
            <Input
              placeholder={language === "ne" ? "पुस्तकको नाम टाइप गर्नुहोस्..." : "Type a book name..."}
              value={query}
              onChange={(e) => setQuery(e.target.value)}
              className="pl-10 font-body"
              autoFocus
            />
          </div>
        </div>
        {query.trim() && (
          <div className="border-t max-h-[300px] overflow-y-auto">
            {filtered.length === 0 ? (
              <p className="p-6 text-center text-sm text-muted-foreground">
                {language === "ne" ? "कुनै नतिजा भेटिएन" : "No results found"}
              </p>
            ) : (
              <div className="p-2">
                {filtered.map((book) => (
                  <button
                    key={book.id}
                    onClick={() => handleSelect(book)}
                    className="w-full flex items-center gap-3 px-3 py-2.5 rounded-lg hover:bg-muted transition-colors text-left"
                  >
                    <BookOpen className="w-4 h-4 text-muted-foreground shrink-0" />
                    <div>
                      <p className="font-body text-sm font-medium">{book.name}</p>
                      <p className="text-xs text-muted-foreground">{book.nepali} · {book.chapters} chapters</p>
                    </div>
                  </button>
                ))}
              </div>
            )}
          </div>
        )}
      </DialogContent>
    </Dialog>
  );
}