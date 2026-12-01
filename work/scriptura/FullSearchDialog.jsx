import { useState, useCallback, useEffect, useRef } from "react";
import { Dialog, DialogContent, DialogHeader, DialogTitle } from "@/components/ui/dialog";
import { Input } from "@/components/ui/input";
import { Button } from "@/components/ui/button";
import { Search, BookOpen, Loader2, Filter, Share2, Copy, Check, XCircle } from "lucide-react";
import { ALL_BOOKS, TRANSLATIONS, parseVerseReference, getBookById } from "@/lib/bibleData";
import { getChapterVerses, createSearchToken, cancelSearch } from "@/lib/bibleApi";
import { cn } from "@/lib/utils";
import { toast } from "sonner";

// Highlight every occurrence of the query (case-insensitive), not just the first.
function highlightText(text, query) {
  if (!query) return text;
  const lowerText = text.toLowerCase();
  const lowerQuery = query.toLowerCase();
  if (!lowerQuery) return text;
  const parts = [];
  let idx = 0;
  let found;
  while ((found = lowerText.indexOf(lowerQuery, idx)) !== -1) {
    if (found > idx) parts.push(text.slice(idx, found));
    parts.push(
      <mark key={found} className="bg-accent/30 text-foreground rounded px-0.5">
        {text.slice(found, found + query.length)}
      </mark>
    );
    idx = found + query.length;
    if (parts.length > 200) break; // safety cap for pathological input
  }
  if (idx < text.length) parts.push(text.slice(idx));
  return <>{parts}</>;
}

export default function FullSearchDialog({ open, onClose, onNavigateTo, language }) {
  const [query, setQuery] = useState("");
  const [selectedTranslation, setSelectedTranslation] = useState("BSB");
  const [results, setResults] = useState([]);
  const [isSearching, setIsSearching] = useState(false);
  const [copied, setCopied] = useState(null);
  const [hasSearched, setHasSearched] = useState(false);
  const searchTokenRef = useRef(null);

  // Stop any running search when the dialog closes or unmounts.
  useEffect(() => {
    return () => cancelSearch(searchTokenRef.current);
  }, []);

  const englishTranslations = TRANSLATIONS.filter((t) => t.language === "en");
  const nepaliTranslations = TRANSLATIONS.filter((t) => t.language === "ne");

  const handleSearch = useCallback(async () => {
    const q = query.trim();
    if (!q || q.length < 2) return;

    cancelSearch(searchTokenRef.current); // stop any previous search
    const token = createSearchToken();
    searchTokenRef.current = token;

    setIsSearching(true);
    setHasSearched(true);
    setResults([]);

    // Try verse reference first (e.g. "John 3:16")
    const ref = parseVerseReference(q);
    if (ref) {
      const verses = await getChapterVerses(ref.book.id, ref.chapter, selectedTranslation);
      const matched = verses.filter((v) => v.verse === ref.verse);
      const refResults = matched.map((v) => ({
        bookId: ref.book.id,
        bookName: ref.book.name,
        chapter: ref.chapter,
        verse: v.verse,
        text: v.text,
        translation: selectedTranslation,
      }));
      setResults(refResults);
      setIsSearching(false);
      return;
    }

    // Full-text search across the whole Bible — chapters are fetched in parallel
    // batches and results appear progressively as they are found.
    const MAX = 40;
    try {
      await searchTranslation(selectedTranslation, q, ALL_BOOKS, MAX, {
        token,
        onResults: (partial) => setResults(partial),
      });
    } finally {
      if (!token.cancelled) setIsSearching(false);
    }
  }, [query, selectedTranslation]);

  const handleCancel = () => {
    cancelSearch(searchTokenRef.current);
    setIsSearching(false);
  };

  const handleKeyDown = (e) => {
    if (e.key === "Enter") handleSearch();
  };

  const handleNavigate = (result) => {
    const book = getBookById(result.bookId);
    if (book) onNavigateTo(result.bookId, result.chapter);
    onClose();
  };

  const handleShare = async (result) => {
    const transName = TRANSLATIONS.find((t) => t.id === result.translation)?.name || result.translation;
    const text = `${result.bookName} ${result.chapter}:${result.verse} (${transName})\n"${result.text}"`;
    try {
      if (navigator.share) {
        await navigator.share({ text });
      } else {
        await navigator.clipboard.writeText(text);
        setCopied(`${result.bookId}.${result.chapter}.${result.verse}`);
        toast.success("Verse copied to clipboard");
        setTimeout(() => setCopied(null), 2000);
      }
    } catch {
      await navigator.clipboard.writeText(text);
      toast.success("Verse copied to clipboard");
    }
  };

  const handleClose = () => {
    cancelSearch(searchTokenRef.current);
    setQuery("");
    setResults([]);
    setHasSearched(false);
    setIsSearching(false);
    onClose();
  };

  return (
    <Dialog open={open} onOpenChange={handleClose}>
      <DialogContent className="max-w-2xl p-0 gap-0 overflow-hidden max-h-[85vh] flex flex-col">
        <DialogHeader className="p-4 pb-0 shrink-0">
          <DialogTitle className="font-display text-lg">
            {language === "ne" ? "बाइबल खोज्नुहोस्" : "Search the Bible"}
          </DialogTitle>
        </DialogHeader>

        {/* Search bar */}
        <div className="p-4 space-y-3 shrink-0">
          <div className="flex gap-2">
            <div className="relative flex-1">
              <Search className="absolute left-3 top-1/2 -translate-y-1/2 w-4 h-4 text-muted-foreground" />
              <Input
                placeholder={language === "ne"
                  ? 'शब्द, वाक्यांश वा सन्दर्भ खोज्नुहोस् (जस्तै "John 3:16")'
                  : 'Search words, phrases or references (e.g. "John 3:16")'}
                value={query}
                onChange={(e) => setQuery(e.target.value)}
                onKeyDown={handleKeyDown}
                className="pl-10 font-body"
                autoFocus
              />
            </div>
            <Button onClick={handleSearch} disabled={isSearching || query.trim().length < 2} className="gap-1.5">
              {isSearching ? <Loader2 className="w-4 h-4 animate-spin" /> : <Search className="w-4 h-4" />}
              {language === "ne" ? "खोज" : "Search"}
            </Button>
            {isSearching && (
              <Button variant="ghost" onClick={handleCancel} className="gap-1.5 shrink-0" title={language === "ne" ? "रोक्नुहोस्" : "Stop"}>
                <XCircle className="w-4 h-4" />
              </Button>
            )}
          </div>

          {/* Translation filter */}
          <div className="flex items-center gap-2 flex-wrap">
            <Filter className="w-3.5 h-3.5 text-muted-foreground shrink-0" />
            <span className="text-xs text-muted-foreground font-body">Translation:</span>
            <div className="flex gap-1 flex-wrap">
              {[...englishTranslations, ...nepaliTranslations].map((t) => (
                <button
                  key={t.id}
                  onClick={() => setSelectedTranslation(t.id)}
                  className={cn(
                    "px-2 py-0.5 text-xs rounded-full border font-body transition-colors",
                    selectedTranslation === t.id
                      ? "bg-primary text-primary-foreground border-primary"
                      : "border-border hover:bg-muted"
                  )}
                >
                  {t.name}
                </button>
              ))}
            </div>
          </div>
        </div>

        {/* Results */}
        <div className="flex-1 overflow-y-auto border-t">
          {isSearching && results.length === 0 ? (
            <div className="flex flex-col items-center justify-center py-16 gap-3">
              <Loader2 className="w-8 h-8 animate-spin text-muted-foreground" />
              <p className="text-sm text-muted-foreground font-body">
                {language === "ne" ? "खोजिरहेको छ..." : "Searching across all books..."}
              </p>
            </div>
          ) : results.length > 0 ? (
            <div className="divide-y divide-border/40">
              <div className="px-4 py-2 bg-muted/30 flex items-center justify-between">
                <p className="text-xs font-body text-muted-foreground">
                  {results.length} {results.length === 40 ? "+" : ""} result{results.length !== 1 ? "s" : ""} in <strong>{TRANSLATIONS.find(t => t.id === selectedTranslation)?.fullName}</strong>
                </p>
                {isSearching && (
                  <span className="flex items-center gap-1.5 text-xs font-body text-muted-foreground">
                    <Loader2 className="w-3 h-3 animate-spin" />
                    {language === "ne" ? "खोजिरहेको..." : "Searching..."}
                  </span>
                )}
              </div>
              {results.map((result, idx) => {
                const key = `${result.bookId}.${result.chapter}.${result.verse}`;
                const transName = TRANSLATIONS.find((t) => t.id === result.translation)?.name || result.translation;
                return (
                  <div key={idx} className="px-4 py-3 hover:bg-muted/30 transition-colors group border-l-2 border-transparent hover:border-primary/40">
                    <div className="flex items-start justify-between gap-3">
                      <button
                        className="flex-1 text-left"
                        onClick={() => handleNavigate(result)}
                      >
                        <div className="flex items-center gap-2 mb-1.5 flex-wrap">
                          <span className="text-sm font-body font-bold text-primary">
                            {result.bookName}
                          </span>
                          <span className="inline-flex items-center gap-0.5 px-1.5 py-0.5 rounded-md bg-primary/10 text-primary text-xs font-body font-bold">
                            <BookOpen className="w-3 h-3" />
                            {result.chapter}:{result.verse}
                          </span>
                          <span className="text-[10px] px-1.5 py-0.5 rounded-full bg-muted text-muted-foreground font-body font-medium">
                            {transName}
                          </span>
                        </div>
                        <p className="text-sm font-display italic text-foreground/90 leading-relaxed pl-1">
                          {highlightText(result.text, query.trim())}
                        </p>
                      </button>
                      <div className="flex gap-1 shrink-0 opacity-0 group-hover:opacity-100 transition-opacity">
                        <button
                          onClick={() => handleShare(result)}
                          className="p-1.5 rounded-lg hover:bg-muted text-muted-foreground transition-colors"
                          title="Copy / Share"
                        >
                          {copied === key
                            ? <Check className="w-3.5 h-3.5 text-green-600" />
                            : <Copy className="w-3.5 h-3.5" />}
                        </button>
                        <button
                          onClick={() => handleNavigate(result)}
                          className="p-1.5 rounded-lg hover:bg-muted text-muted-foreground transition-colors"
                          title="Go to chapter"
                        >
                          <BookOpen className="w-3.5 h-3.5" />
                        </button>
                      </div>
                    </div>
                  </div>
                );
              })}
            </div>
          ) : hasSearched && !isSearching ? (
            <div className="flex flex-col items-center justify-center py-16 gap-2 text-center px-6">
              <Search className="w-10 h-10 text-muted-foreground/40" />
              <p className="text-sm font-body text-muted-foreground">
                {language === "ne" ? "कुनै नतिजा भेटिएन" : "No results found"}
              </p>
              <p className="text-xs font-body text-muted-foreground">
                Try a different translation or search term
              </p>
            </div>
          ) : !hasSearched ? (
            <div className="flex flex-col items-center justify-center py-16 gap-2 text-center px-6">
              <Search className="w-10 h-10 text-muted-foreground/30" />
              <p className="text-sm font-body text-muted-foreground">
                {language === "ne"
                  ? 'शब्द वा वाक्यांश टाइप गरी "खोज" थिच्नुहोस्'
                  : 'Type a word, phrase, or verse reference and press "Search"'}
              </p>
              <p className="text-xs text-muted-foreground font-body">e.g. "love", "faith", "John 3:16", "Ps 23:1"</p>
            </div>
          ) : null}
        </div>
      </DialogContent>
    </Dialog>
  );
}