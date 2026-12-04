import { useState, useEffect, useMemo, useRef, useDeferredValue } from "react";

import { Search, Music, MoreVertical, User, ArrowLeft, Mic2, ChevronRight, RefreshCw, X, Library as LibraryIcon } from "lucide-react";
import { cn } from "@/lib/utils";
import { Input } from "@/components/ui/input";
import SongLyricsView from "./SongLyricsView";
import { useFitHeight } from "@/lib/use-fit-height";

// ─── Full built-in songbook (1,987 songs) ─────────────────────────────────────
// The whole library ships as static JSON in /public/songs (index + per-book
// lyric rows), so no backend is required. The index is fetched once and kept
// in a module-level cache; per-book lyric rows are lazy-loaded when a song is
// opened (see SongLyricsView).

const BOOKS = [
  { id: "bhajan", label: "Bhajan", labelNe: "भजन" },
  { id: "chorus", label: "Chorus", labelNe: "कोरस" },
  { id: "kids", label: "Baal Chorus", labelNe: "बाल कोरस" },
  { id: "songs", label: "Others", labelNe: "अन्य" },
];

let INDEX_CACHE = null; // module-level: fetched once per session

function fetchSongIndex() {
  if (INDEX_CACHE) return Promise.resolve(INDEX_CACHE);
  const base = (import.meta.env && import.meta.env.BASE_URL) || "/";
  const url = `${base.replace(/\/$/, "")}/songs/index.json`;
  return fetch(url)
    .then((r) => {
      if (!r.ok) throw new Error(`HTTP ${r.status}`);
      return r.json();
    })
    .then((data) => {
      INDEX_CACHE = data;
      return data;
    });
}

// Index entry -> song shape consumed by SongLyricsView
function toSong(entry) {
  return {
    id: entry.id,
    title: entry.t,
    number: entry.n,
    book: entry.b,
    main_chords: entry.k,
    chords_used: entry.c,
    beat: entry.bt,
    artist_names: entry.a || [],
    video_url: entry.v,
    audio_url: entry.au,
  };
}

const FALLBACK_KEYS = ["C", "D", "E", "F", "G", "A", "B"];

// Progressive list rendering: 120 rows paint first, the rest stream in as the
// user scrolls (invisible IntersectionObserver sentinel) — keeps the
// 1,987-song library and 848-song books painting instantly.
const PAGE_SIZE = 120;

function getScale(song) {
  if (song.main_chords) return song.main_chords;
  const chords = song.chords_used || [];
  if (chords.length > 0) return chords[0];
  return FALLBACK_KEYS[(song.number || 0) % FALLBACK_KEYS.length];
}

export default function SongsTab({ language }) {
  const isNe = language === "ne";
  const fitRef = useRef(null);
  // fixed-fit: measured viewport minus top bar / bottom nav (the old
  // calc(100dvh-64px) let the list run ~41px behind the bottom nav on phones)
  useFitHeight(fitRef, "songs");
  const [view, setView] = useState("category");
  const [activeCategory, setActiveCategory] = useState("bhajan");
  const [allSongs, setAllSongs] = useState([]);
  const [loading, setLoading] = useState(true);
  const [loadError, setLoadError] = useState(null);
  const [search, setSearch] = useState("");
  const [selectedSong, setSelectedSong] = useState(null);
  const [selectedArtist, setSelectedArtist] = useState(null);
  const [visibleCount, setVisibleCount] = useState(PAGE_SIZE);
  const [menuOpen, setMenuOpen] = useState(false);
  const moreSentinelRef = useRef(null);

  // Search typing filters a 1,987-row library — keep typing instant by
  // deferring the heavy filtering one frame behind the caret.
  const deferredSearch = useDeferredValue(search);

  // Re-paginate whenever the visible list changes
  useEffect(() => {
    setVisibleCount(PAGE_SIZE);
  }, [view, selectedArtist, activeCategory, deferredSearch]);

  const loadLibrary = () => {
    setLoading(true);
    setLoadError(null);
    fetchSongIndex()
      .then((data) => setAllSongs(data.map(toSong)))
      .catch((e) => setLoadError(e && e.message ? e.message : "Failed to load songs"))
      .finally(() => setLoading(false));
  };

  useEffect(loadLibrary, []);

  // Songs of the view currently browsed
  const bookSongs = useMemo(() => {
    // All Songs: every song in the library, one alphabetical list
    if (view === "all") {
      return [...allSongs].sort((a, b) => (a.title || "").localeCompare(b.title || ""));
    }
    // Artist-wise / Other Songs browse the "Others" book, like the reference
    const book = (view === "other" || view === "artist") ? "songs" : BOOKS.find((b) => b.id === activeCategory)?.id || "bhajan";
    const list = allSongs.filter((s) => s.book === book);
    if (book === "songs") {
      return [...list].sort((a, b) => (a.title || "").localeCompare(b.title || ""));
    }
    return [...list].sort((a, b) => (a.number || 0) - (b.number || 0));
  }, [allSongs, activeCategory, view]);

  // Artist-wise view groups the Others book by artist (166 artists)
  const NO_ARTIST = isNe ? "कलाकार विहीन" : "No artist listed";
  const artistGroups = useMemo(() => {
    if (view !== "artist") return [];
    const others = allSongs.filter((s) => s.book === "songs");
    const map = new Map();
    others.forEach((s) => {
      const names = s.artist_names || [];
      if (names.length === 0) {
        if (!map.has(NO_ARTIST)) map.set(NO_ARTIST, []);
        map.get(NO_ARTIST).push(s);
        return;
      }
      names.forEach((name) => {
        if (!map.has(name)) map.set(name, []);
        map.get(name).push(s);
      });
    });
    return [...map.entries()].sort((a, b) => {
      if (a[0] === NO_ARTIST) return 1;
      if (b[0] === NO_ARTIST) return -1;
      return a[0].localeCompare(b[0]);
    });
  }, [allSongs, view, isNe]);

  // Search matches inside the CURRENT list only (Bhajan stays in Bhajan,
  // Chorus in Chorus, Baal Chorus in Baal Chorus, All Songs everywhere):
  // numbers (22 -> song #22), titles and artist names.
  const filtered = useMemo(() => {
    const q = deferredSearch.trim().toLowerCase();
    if (!q) return bookSongs;
    return bookSongs.filter(
      (s) =>
        String(s.number || "") === q ||
        String(s.number || "").includes(q) ||
        (s.title || "").toLowerCase().includes(q) ||
        (s.artist_names || []).some((a) => a.toLowerCase().includes(q))
    );
  }, [bookSongs, deferredSearch]);

  const displaySongs = deferredSearch.trim() && view !== "artist"
    ? filtered
    : selectedArtist
    ? filtered.filter((s) =>
        selectedArtist === NO_ARTIST
          ? !(s.artist_names || []).length
          : (s.artist_names || []).includes(selectedArtist)
      )
    : view === "artist" && !selectedArtist
    ? []
    : filtered;

  // Stream more rows in as the invisible sentinel scrolls toward the viewport.
  // Re-created only when the page size or list length changes (not every render).
  const shownCount = Math.min(visibleCount, displaySongs.length);
  useEffect(() => {
    const node = moreSentinelRef.current;
    if (!node || shownCount >= displaySongs.length) return undefined;
    const io = new IntersectionObserver(
      (entries) => {
        if (entries.some((e) => e.isIntersecting)) {
          setVisibleCount((c) => Math.min(c + PAGE_SIZE, displaySongs.length));
        }
      },
      { rootMargin: "900px" }
    );
    io.observe(node);
    return () => io.disconnect();
  }, [shownCount, displaySongs.length]);

  if (selectedSong) {
    return <SongLyricsView song={selectedSong} onClose={() => setSelectedSong(null)} />;
  }

  const shownSongs = displaySongs.slice(0, shownCount);

  const titleText =
    view === "all" ? (isNe ? "सबै गीतहरू" : "All Songs")
    : view === "artist" ? (isNe ? "कलाकार" : "Artists")
    : view === "other" ? (isNe ? "अन्य गीतहरू" : "Other Songs")
    : (isNe ? "भजन / कोरस" : "Bhajan/Chorus");

  const showArtistList = view === "artist" && !selectedArtist;

  const goArtist = () => { setView("artist"); setSelectedArtist(null); setSearch(""); setMenuOpen(false); };
  const goOther = () => { setView("other"); setSelectedArtist(null); setSearch(""); setMenuOpen(false); };
  const goAll = () => { setView("all"); setSelectedArtist(null); setSearch(""); setMenuOpen(false); };
  const goCategory = () => { setView("category"); setSelectedArtist(null); setSearch(""); setMenuOpen(false); };

  return (
    <div className="bg-background">
      <div
        ref={fitRef}
        className="fit-h max-w-2xl mx-auto px-3 sm:px-4 pt-3 flex flex-col"
      >
        {/* Header row */}
        <div className="flex items-center justify-between mb-3 shrink-0">
          <div className="flex items-center gap-2.5">
            <div className="w-8 h-8 rounded-lg bg-primary/15 flex items-center justify-center">
              <Music className="w-4 h-4 text-primary" />
            </div>
            <h1 className="text-[17px] font-heading font-bold text-foreground tracking-tight">{titleText}</h1>
          </div>
          {/* Custom action sheet — radix dropdowns drop taps on mobile */}
          <button
            onClick={() => setMenuOpen(true)}
            className="w-9 h-9 -mr-1 flex items-center justify-center rounded-lg text-muted-foreground hover:bg-muted/50 active:bg-muted transition-colors"
            aria-label="Songs menu"
          >
            <MoreVertical className="w-5 h-5" />
          </button>
        </div>

        {/* Search bar */}
        <div className="relative mb-3 shrink-0">
          <Input
            placeholder={isNe ? "१९८७ गीतहरू खोज्नुहोस्..." : "Search 1,987 songs..."}
            value={search}
            onChange={(e) => setSearch(e.target.value)}
            className="h-10 bg-muted/40 border-border/30 font-body text-[15px] pl-10 pr-4 rounded-xl focus-visible:ring-primary/30"
          />
          <Search className="absolute left-3.5 top-1/2 -translate-y-1/2 w-4 h-4 text-muted-foreground" />
        </div>

        {/* Category pills — the 3 reference categories (Other Songs lives in the 3-dots menu) */}
        {view === "category" && (
          <div className="flex gap-1.5 mb-3 p-1 bg-muted/30 rounded-xl shrink-0">
            {BOOKS.filter((cat) => cat.id !== "songs").map((cat) => (
              <button
                key={cat.id}
                onClick={() => { setActiveCategory(cat.id); setView("category"); setSelectedArtist(null); }}
                className={cn(
                  "flex-1 py-2 rounded-lg text-[13px] font-body font-semibold transition-all text-center whitespace-nowrap",
                  activeCategory === cat.id
                    ? "bg-primary text-primary-foreground shadow-sm"
                    : "text-muted-foreground hover:text-foreground"
                )}
              >
                {isNe ? cat.labelNe : cat.label}
              </button>
            ))}
          </div>
        )}

        {/* Artist back button */}
        {view === "artist" && selectedArtist && (
          <button
            onClick={() => setSelectedArtist(null)}
            className="flex items-center gap-1.5 mb-3 text-[13px] font-body text-primary hover:text-primary/80 transition-colors shrink-0"
          >
            <ArrowLeft className="w-4 h-4" />
            {isNe ? "सबै कलाकार" : "All Artists"}
          </button>
        )}

        {/* Results count */}
        <p className="text-[11px] font-body text-muted-foreground/70 mb-2 text-right shrink-0">
          {showArtistList
            ? isNe ? `कलाकार ${artistGroups.length}` : `${artistGroups.length} artists`
            : isNe ? `गीत ${displaySongs.length}` : `${displaySongs.length} songs`}
        </p>

        <div className="flex-1 min-h-0 overflow-y-auto overscroll-contain nice-scroll -mx-1 px-1 pb-3">
          {loading ? (
            <div className="space-y-1.5">
              {[1, 2, 3, 4, 5, 6, 7].map((i) => (
                <div key={i} className="flex items-center gap-3 px-2 py-3">
                  <div className="w-10 h-10 rounded-full bg-muted animate-pulse shrink-0" />
                  <div className="flex-1 space-y-1.5">
                    <div className="h-3.5 bg-muted rounded animate-pulse w-3/4" />
                    <div className="h-3 bg-muted/60 rounded animate-pulse w-1/2" />
                  </div>
                  <div className="w-6 h-3.5 bg-muted/40 rounded animate-pulse shrink-0" />
                </div>
              ))}
            </div>
          ) : loadError ? (
            <EmptyState
              icon={Music}
              text={isNe ? "गीतहरू लोड गर्न सकिएन" : "Could not load the song library"}
              hint={loadError}
              retry={loadLibrary}
              retryLabel={isNe ? "फेरि प्रयास" : "Retry"}
            />
          ) : (
            <>
              {/* Artist list */}
              {showArtistList && (
                <div>
                  {artistGroups
                    .filter(([name]) => !deferredSearch.trim() || name.toLowerCase().includes(deferredSearch.toLowerCase()))
                    .map(([name, artistSongs]) => (
                      <button
                        key={name}
                        onClick={() => setSelectedArtist(name)}
                        className="w-full flex items-center gap-3 px-2 py-3 rounded-2xl hover:bg-muted/30 active:bg-muted/50 transition-colors text-left group"
                      >
                        <div className="w-11 h-11 rounded-full bg-primary/10 border border-primary/20 flex items-center justify-center shrink-0">
                          <User className="w-5 h-5 text-primary" />
                        </div>
                        <div className="flex-1 min-w-0">
                          <p className="text-[16px] font-body font-semibold text-foreground truncate leading-tight">{name}</p>
                          <p className="text-[12.5px] text-muted-foreground font-body">{artistSongs.length} {isNe ? "गीत" : "songs"}</p>
                        </div>
                        <ChevronRight className="w-4 h-4 text-muted-foreground/40 group-hover:text-muted-foreground transition-colors shrink-0" />
                      </button>
                    ))}
                  {artistGroups.filter(([name]) => !deferredSearch.trim() || name.toLowerCase().includes(deferredSearch.toLowerCase())).length === 0 && (
                    <EmptyState icon={User} text={isNe ? "कुनै कलाकार भेटिएन" : "No artists found"} />
                  )}
                </div>
              )}

              {/* Song list — one row style everywhere (bhajan / others / artist-wise / search) */}
              {!showArtistList && (
                displaySongs.length === 0 ? (
                  <EmptyState icon={Music} text={isNe ? "कुनै गीत भेटिएन" : "No songs found"} />
                ) : (
                  <div>
                    {shownSongs.map((song) => (
                      <SongRow key={song.id} song={song} isNe={isNe} onOpen={() => setSelectedSong(song)} />
                    ))}
                    {displaySongs.length > shownSongs.length && (
                      <div ref={moreSentinelRef} style={{ height: 2 }} aria-hidden="true" />
                    )}
                  </div>
                )
              )}
            </>
          )}
        </div>
      </div>

      {/* 3-dots action sheet */}
      {menuOpen && (
        <div className="fixed inset-0 z-[70] flex items-end sm:items-center justify-center bg-black/40" onClick={() => setMenuOpen(false)}>
          <div
            className="bg-background w-full sm:max-w-sm rounded-t-3xl sm:rounded-3xl p-2 pb-4 shadow-2xl"
            onClick={(e) => e.stopPropagation()}
          >
            <div className="flex items-center justify-between px-3 py-2">
              <span className="text-[13px] font-body font-semibold text-muted-foreground">{isNe ? "गीतहरू" : "Songs"}</span>
              <button onClick={() => setMenuOpen(false)} className="p-1.5 rounded-lg text-muted-foreground hover:bg-muted">
                <X className="w-4.5 h-4.5" />
              </button>
            </div>
            <MenuItem icon={Music} label={isNe ? "भजन / कोरस" : "Bhajan/Chorus"} active={view === "category"} onClick={goCategory} />
            <MenuItem icon={User} label={isNe ? "कलाकार" : "Artists"} active={view === "artist"} onClick={goArtist} />
            <MenuItem icon={LibraryIcon} label={isNe ? "सबै गीतहरू" : "All Songs"} active={view === "all"} onClick={goAll} />
            <MenuItem icon={Mic2} label={isNe ? "अन्य गीतहरू" : "Other Songs"} active={view === "other"} onClick={goOther} />
            <MenuItem icon={RefreshCw} label={isNe ? "पुस्तकालय रिलोड" : "Reload library"} onClick={() => { setMenuOpen(false); loadLibrary(); }} />
          </div>
        </div>
      )}
    </div>
  );
}

// Unified song row — same typography in every list so nothing looks "bigger"
// between Bhajan, Others, Artist-wise and search results.
function SongRow({ song, isNe, onOpen }) {
  return (
    <button
      onClick={onOpen}
      className="w-full flex items-center gap-3 px-2 py-2.5 rounded-2xl hover:bg-muted/30 active:bg-muted/50 transition-colors text-left group"
    >
      <div className="w-10 h-10 rounded-full bg-primary flex items-center justify-center shrink-0 text-primary-foreground font-display font-bold text-[13px] shadow-sm">
        {song.number || "♪"}
      </div>
      <div className="flex-1 min-w-0">
        <p className="text-[16px] font-body font-medium text-foreground truncate leading-tight">
          {song.title || `Song ${song.number || ""}`}
        </p>
        <div className="flex items-center gap-1.5 mt-0.5">
          {song.artist_names && song.artist_names.length > 0 && (
            <p className="text-[12.5px] text-muted-foreground font-body truncate">
              {song.artist_names.join(", ")}
            </p>
          )}
          {song.beat && (
            <span className="text-[10.5px] text-muted-foreground/60 font-body shrink-0">· {song.beat}</span>
          )}
        </div>
      </div>
      <span className="text-[13px] font-body font-semibold text-primary/80 shrink-0 min-w-6 text-center">
        {getScale(song)}
      </span>
      <ChevronRight className="w-4 h-4 text-muted-foreground/30 group-hover:text-muted-foreground/60 transition-colors shrink-0" />
    </button>
  );
}

function MenuItem({ icon: Icon, label, active, onClick }) {
  return (
    <button
      onClick={onClick}
      className={cn(
        "w-full flex items-center gap-3 px-4 py-3.5 rounded-xl text-left transition-colors",
        active ? "bg-muted font-semibold" : "hover:bg-muted/60 active:bg-muted"
      )}
    >
      <Icon className="w-4.5 h-4.5 text-muted-foreground" />
      <span className="text-[15px] font-body">{label}</span>
    </button>
  );
}

function EmptyState({ icon: Icon, text, hint, retry, retryLabel }) {
  return (
    <div className="flex flex-col items-center justify-center py-20 text-muted-foreground px-4">
      <div className="w-16 h-16 rounded-full bg-muted/50 flex items-center justify-center mb-3">
        <Icon className="w-7 h-7 opacity-30" />
      </div>
      <p className="text-sm font-body text-muted-foreground/80 text-center">{text}</p>
      {hint && (
        <p className="text-[11px] font-body text-muted-foreground/50 text-center mt-1.5 max-w-[280px] leading-relaxed">
          {hint}
        </p>
      )}
      {retry && (
        <button
          onClick={retry}
          className="mt-4 flex items-center gap-2 px-4 py-2 rounded-xl bg-primary text-primary-foreground text-[13px] font-body font-semibold hover:bg-primary/90 active:scale-95 transition-all"
        >
          <RefreshCw className="w-4 h-4" />
          {retryLabel || "Retry"}
        </button>
      )}
    </div>
  );
}
