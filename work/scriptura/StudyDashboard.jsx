import { useAppContext } from "@/lib/AppContext";
import { ALL_BOOKS, getBookById } from "@/lib/bibleData";
import { LayoutDashboard, TrendingUp, Heart, StickyNote, Highlighter, ChevronRight } from "lucide-react";
import { cn } from "@/lib/utils";

const HIGHLIGHT_COLORS = [
  { id: "yellow", dot: "bg-yellow-400", bg: "bg-yellow-200/70 dark:bg-yellow-800/30", label: "Yellow" },
  { id: "green", dot: "bg-green-400", bg: "bg-green-200/70 dark:bg-green-800/30", label: "Green" },
  { id: "blue", dot: "bg-blue-400", bg: "bg-blue-200/70 dark:bg-blue-800/30", label: "Blue" },
  { id: "pink", dot: "bg-pink-400", bg: "bg-pink-200/70 dark:bg-pink-800/30", label: "Pink" },
  { id: "orange", dot: "bg-orange-400", bg: "bg-orange-200/70 dark:bg-orange-800/30", label: "Orange" },
  { id: "purple", dot: "bg-purple-400", bg: "bg-purple-200/70 dark:bg-purple-800/30", label: "Purple" },
];

export default function StudyDashboard({ bookmarks, onNavigateTo, language }) {
  const { getBookProgress, getAllNotes, getAllHighlights } = useAppContext();
  const isNe = language === "ne";

  const totalChapters = ALL_BOOKS.reduce((s, b) => s + b.chapters, 0);
  const readCount = ALL_BOOKS.reduce((s, b) => s + getBookProgress(b).read, 0);
  const overallPct = Math.round((readCount / totalChapters) * 100);

  const notes = getAllNotes().sort((a, b) => b.updatedAt - a.updatedAt);
  const highlights = getAllHighlights();
  const recentBookmarks = bookmarks.slice(0, 5);

  const inProgress = ALL_BOOKS
    .filter(b => { const { read, total } = getBookProgress(b); return read > 0 && read < total; })
    .sort((a, b) => {
      const pa = getBookProgress(a), pb = getBookProgress(b);
      return (pb.read / pb.total) - (pa.read / pa.total);
    })
    .slice(0, 5);

  return (
    <div className="max-w-3xl mx-auto px-4 py-6 space-y-8 pb-24">
      <div className="flex items-center gap-2">
        <LayoutDashboard className="w-5 h-5 text-accent" />
        <h1 className="font-display text-2xl font-bold">{isNe ? "मेरो अध्ययन" : "My Study Dashboard"}</h1>
      </div>

      {/* Reading Progress */}
      <section className="bg-card border border-border/50 rounded-2xl p-5 shadow-sm">
        <div className="flex items-center justify-between mb-4">
          <div className="flex items-center gap-2">
            <TrendingUp className="w-4 h-4 text-accent" />
            <h2 className="font-display text-lg font-semibold">{isNe ? "पठन प्रगति" : "Reading Progress"}</h2>
          </div>
          <span className="text-2xl font-display font-bold text-accent">{overallPct}%</span>
        </div>
        <div className="h-3 bg-muted rounded-full overflow-hidden mb-3">
          <div className="h-full bg-accent rounded-full transition-all duration-700" style={{ width: `${overallPct}%` }} />
        </div>
        <p className="text-xs font-body text-muted-foreground mb-4">
          {isNe ? `${readCount} / ${totalChapters} अध्याय पढिएको` : `${readCount} of ${totalChapters} chapters read`}
        </p>
        {inProgress.length > 0 && (
          <div className="space-y-2">
            <p className="text-[11px] font-body text-muted-foreground uppercase tracking-wide font-medium">
              {isNe ? "जारी पुस्तकहरू" : "Books In Progress"}
            </p>
            {inProgress.map(book => {
              const { read, total } = getBookProgress(book);
              const pct = Math.round((read / total) * 100);
              return (
                <button
                  key={book.id}
                  onClick={() => onNavigateTo(book.id, 1)}
                  className="w-full flex items-center gap-3 px-3 py-2.5 rounded-xl border border-border/40 bg-card hover:bg-muted/40 transition-colors text-left"
                >
                  <div className="flex-1 min-w-0">
                    <div className="flex items-center justify-between mb-1">
                      <span className="text-xs font-body font-medium truncate">{isNe ? book.nepali : book.name}</span>
                      <span className="text-[10px] text-muted-foreground font-body ml-2 shrink-0">{read}/{total} · {pct}%</span>
                    </div>
                    <div className="h-1.5 bg-muted rounded-full overflow-hidden">
                      <div className="h-full bg-accent/70 rounded-full transition-all" style={{ width: `${pct}%` }} />
                    </div>
                  </div>
                </button>
              );
            })}
          </div>
        )}
      </section>

      {/* Recent Bookmarks */}
      <section>
        <div className="flex items-center gap-2 mb-3">
          <Heart className="w-4 h-4 text-accent" />
          <h2 className="font-display text-lg font-semibold">{isNe ? "भर्खरका बुकमार्कहरू" : "Recent Bookmarks"}</h2>
        </div>
        {recentBookmarks.length === 0 ? (
          <div className="text-center py-8 text-muted-foreground">
            <Heart className="w-8 h-8 mx-auto mb-2 opacity-30" />
            <p className="text-sm font-body">{isNe ? "कुनै बुकमार्क छैन" : "No bookmarks yet"}</p>
          </div>
        ) : (
          <div className="space-y-2">
            {recentBookmarks.map(bm => (
              <button
                key={bm.id}
                onClick={() => onNavigateTo(bm.book_id, bm.chapter)}
                className="w-full flex items-start gap-3 px-4 py-3 rounded-xl border border-border/40 bg-card hover:bg-muted/40 transition-colors text-left"
              >
                <div className="flex-1 min-w-0">
                  <p className="text-xs font-body font-semibold text-accent mb-1">{bm.book_name} {bm.chapter}:{bm.verse}</p>
                  <p className="text-xs font-body text-foreground/70 line-clamp-2 italic">"{bm.verse_text}"</p>
                </div>
                <ChevronRight className="w-4 h-4 text-muted-foreground shrink-0 mt-1" />
              </button>
            ))}
          </div>
        )}
      </section>

      {/* Verse Notes */}
      <section>
        <div className="flex items-center gap-2 mb-3">
          <StickyNote className="w-4 h-4 text-accent" />
          <h2 className="font-display text-lg font-semibold">{isNe ? "मेरा नोटहरू" : "My Verse Notes"}</h2>
          {notes.length > 0 && (
            <span className="px-2 py-0.5 text-[10px] bg-accent/15 text-accent rounded-full font-body font-medium">{notes.length}</span>
          )}
        </div>
        {notes.length === 0 ? (
          <div className="text-center py-8 text-muted-foreground">
            <StickyNote className="w-8 h-8 mx-auto mb-2 opacity-30" />
            <p className="text-sm font-body">{isNe ? "कुनै नोट छैन" : "No notes yet"}</p>
          </div>
        ) : (
          <div className="space-y-2">
            {notes.slice(0, 10).map(note => {
              const book = getBookById(note.bookId);
              return (
                <button
                  key={`${note.bookId}_${note.chapter}_${note.verse}`}
                  onClick={() => onNavigateTo(note.bookId, note.chapter)}
                  className="w-full flex items-start gap-3 px-4 py-3 rounded-xl border border-border/40 bg-card hover:bg-muted/40 transition-colors text-left"
                >
                  <div className="flex-1 min-w-0">
                    <p className="text-xs font-body font-semibold text-accent mb-1">
                      {book ? (isNe ? book.nepali : book.name) : note.bookId?.toUpperCase()} {note.chapter}:{note.verse}
                    </p>
                    <p className="text-xs font-body text-foreground/70 line-clamp-3">{note.text}</p>
                    <p className="text-[10px] text-muted-foreground mt-1">{new Date(note.updatedAt).toLocaleDateString()}</p>
                  </div>
                  <ChevronRight className="w-4 h-4 text-muted-foreground shrink-0 mt-1" />
                </button>
              );
            })}
          </div>
        )}
      </section>

      {/* Highlights */}
      <section>
        <div className="flex items-center gap-2 mb-3">
          <Highlighter className="w-4 h-4 text-accent" />
          <h2 className="font-display text-lg font-semibold">{isNe ? "हाइलाइट गरिएका वचनहरू" : "Highlighted Verses"}</h2>
          {highlights.length > 0 && (
            <span className="px-2 py-0.5 text-[10px] bg-accent/15 text-accent rounded-full font-body font-medium">{highlights.length}</span>
          )}
        </div>
        {highlights.length === 0 ? (
          <div className="text-center py-8 text-muted-foreground">
            <Highlighter className="w-8 h-8 mx-auto mb-2 opacity-30" />
            <p className="text-sm font-body">{isNe ? "कुनै हाइलाइट छैन" : "No highlights yet"}</p>
          </div>
        ) : (
          <div className="space-y-2">
            {highlights.map(hl => {
              const book = getBookById(hl.bookId);
              const color = HIGHLIGHT_COLORS.find(c => c.id === hl.color);
              return (
                <button
                  key={hl.key}
                  onClick={() => onNavigateTo(hl.bookId, hl.chapter)}
                  className={cn("w-full flex items-center gap-3 px-4 py-3 rounded-xl border border-border/40 transition-colors text-left", color?.bg || "bg-card")}
                >
                  <span className={cn("w-3 h-3 rounded-full shrink-0", color?.dot)} />
                  <div className="flex-1 min-w-0">
                    <p className="text-xs font-body font-semibold text-foreground/80">
                      {book ? (isNe ? book.nepali : book.name) : hl.bookId?.toUpperCase()} {hl.chapter}:{hl.verse}
                    </p>
                  </div>
                  <ChevronRight className="w-4 h-4 text-muted-foreground shrink-0" />
                </button>
              );
            })}
          </div>
        )}
      </section>
    </div>
  );
}