import { useState } from "react";
import { Heart, Trash2, BookOpen, ChevronDown, ChevronUp } from "lucide-react";
import { Button } from "@/components/ui/button";
import { Textarea } from "@/components/ui/textarea";
import { useAppContext } from "@/lib/AppContext";
import { motion, AnimatePresence } from "framer-motion";
import { toast } from "sonner";

export default function FavoritesView({ bookmarks, onNavigateTo, onDelete, onUpdateNote }) {
  const { fontSize } = useAppContext();
  const [expandedNote, setExpandedNote] = useState(null);
  const [localNotes, setLocalNotes] = useState({});
  // fontSize is a number of pixels (see SettingsMenu) — apply it directly.
  const verseStyle = { fontSize: `${fontSize || 16}px` };

  if (!bookmarks || bookmarks.length === 0) {
    return (
      <div className="flex flex-col items-center justify-center min-h-[60vh] text-center px-6">
        <div className="w-16 h-16 rounded-2xl bg-muted flex items-center justify-center mb-4">
          <Heart className="w-7 h-7 text-muted-foreground" />
        </div>
        <h3 className="font-display text-xl font-semibold mb-2">No Bookmarks Yet</h3>
        <p className="text-sm text-muted-foreground max-w-xs font-body">
          Tap the heart icon on any verse while reading to save it here.
        </p>
      </div>
    );
  }

  // Saving goes through the parent's updateBookmarkNote (it persists to the
  // Bookmark entity and refreshes local state) — no duplicate write here.
  const handleSaveNote = async (bookmark) => {
    const note = localNotes[bookmark.id] ?? bookmark.note ?? "";
    try {
      await onUpdateNote?.(bookmark.book_id, bookmark.chapter, bookmark.verse, note);
      toast.success("Note saved");
      setExpandedNote(null);
    } catch {
      toast.error("Could not save the note");
    }
  };

  return (
    <div className="max-w-2xl mx-auto px-4 py-8">
      <div className="mb-6">
        <h2 className="font-display text-2xl font-semibold">My Bookmarks</h2>
        <p className="text-sm text-muted-foreground font-body mt-1">
          {bookmarks.length} saved {bookmarks.length === 1 ? "verse" : "verses"}
        </p>
      </div>

      <div className="space-y-3">
        {bookmarks.map((bookmark) => {
          const noteOpen = expandedNote === bookmark.id;
          const note = localNotes[bookmark.id] ?? bookmark.note ?? "";

          return (
            <div
              key={bookmark.id}
              className="bg-card border border-border/50 rounded-xl p-4 shadow-sm"
            >
              {/* Reference row */}
              <div className="flex items-start justify-between gap-2 mb-3">
                <div>
                  <p className="text-xs font-body font-semibold uppercase tracking-wide text-accent">
                    {bookmark.book_name} {bookmark.chapter}:{bookmark.verse}
                  </p>
                  <p className="text-[11px] text-muted-foreground font-body">
                    {bookmark.translation}
                  </p>
                </div>
                <div className="flex items-center gap-1 shrink-0">
                  <Button
                    variant="ghost"
                    size="icon"
                    className="h-7 w-7"
                    onClick={() => onNavigateTo?.(bookmark.book_id, bookmark.chapter)}
                    title="Go to chapter"
                  >
                    <BookOpen className="w-3.5 h-3.5" />
                  </Button>
                  <Button
                    variant="ghost"
                    size="icon"
                    className="h-7 w-7 text-muted-foreground hover:text-destructive"
                    onClick={async () => {
                      try {
                        await onDelete(bookmark.id);
                        toast.success("Bookmark removed");
                      } catch {
                        toast.error("Could not remove the bookmark");
                      }
                    }}
                  >
                    <Trash2 className="w-3.5 h-3.5" />
                  </Button>
                </div>
              </div>

              {/* Verse text */}
              <p style={verseStyle} className="font-display italic leading-relaxed mb-3">
                "{bookmark.verse_text}"
              </p>

              {/* Note */}
              {bookmark.note && !noteOpen && (
                <div className="bg-muted/40 rounded-lg px-3 py-2 text-xs font-body text-muted-foreground mb-2">
                  📝 {bookmark.note}
                </div>
              )}

              {/* Note toggle */}
              <button
                onClick={() => setExpandedNote(noteOpen ? null : bookmark.id)}
                className="flex items-center gap-1 text-xs font-body text-muted-foreground hover:text-foreground transition-colors"
              >
                {noteOpen ? <ChevronUp className="w-3.5 h-3.5" /> : <ChevronDown className="w-3.5 h-3.5" />}
                {bookmark.note ? "Edit note" : "Add note"}
              </button>

              <AnimatePresence>
                {noteOpen && (
                  <motion.div
                    initial={{ opacity: 0, height: 0 }}
                    animate={{ opacity: 1, height: "auto" }}
                    exit={{ opacity: 0, height: 0 }}
                    className="overflow-hidden"
                  >
                    <div className="mt-3 space-y-2">
                      <Textarea
                        value={note}
                        onChange={(e) =>
                          setLocalNotes((prev) => ({ ...prev, [bookmark.id]: e.target.value }))
                        }
                        placeholder="Write your reflection or note..."
                        className="min-h-[80px] text-sm font-body resize-none"
                        autoFocus
                      />
                      <div className="flex gap-2">
                        <Button size="sm" className="h-7 text-xs" onClick={() => handleSaveNote(bookmark)}>
                          Save Note
                        </Button>
                        <Button
                          size="sm"
                          variant="ghost"
                          className="h-7 text-xs"
                          onClick={() => setExpandedNote(null)}
                        >
                          Cancel
                        </Button>
                      </div>
                    </div>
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