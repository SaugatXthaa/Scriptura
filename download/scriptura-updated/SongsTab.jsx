const db = globalThis.__B44_DB__ || { auth:{ isAuthenticated: async()=>false, me: async()=>null }, entities:new Proxy({}, { get:()=>({ filter:async()=>[], get:async()=>null, create:async()=>({}), update:async()=>({}), delete:async()=>({}) }) }), integrations:{ Core:{ UploadFile:async()=>({ file_url:'' }) } } };

import { useState, useEffect, useMemo } from "react";

import { Search, Music, MoreVertical, User, ArrowLeft, Mic2, ChevronRight } from "lucide-react";
import { cn } from "@/lib/utils";
import { Input } from "@/components/ui/input";
import { DropdownMenu, DropdownMenuContent, DropdownMenuItem, DropdownMenuTrigger } from "@/components/ui/dropdown-menu";
import SongLyricsView from "./SongLyricsView";
import { SEED_SONGS } from "./songsSeed";

const CATEGORIES = [
  { id: "bhajan", label: "Bhajan", labelNe: "भजन", book: "bhajan" },
  { id: "chorus", label: "Chorus", labelNe: "कोरस", book: "chorus" },
  { id: "kids", label: "Baal Chorus", labelNe: "बाल कोरस", book: "kids" },
];

const FALLBACK_KEYS = ["C", "D", "E", "F", "G", "A", "B"];

function getScale(song) {
  if (song.main_chords) return song.main_chords;
  const chords = song.chords_used || [];
  if (chords.length > 0) return chords[0];
  return FALLBACK_KEYS[(song.number || 0) % FALLBACK_KEYS.length];
}

export default function SongsTab({ language }) {
  const isNe = language === "ne";
  const [view, setView] = useState("category");
  const [activeCategory, setActiveCategory] = useState("bhajan");
  const [songs, setSongs] = useState([]);
  const [loading, setLoading] = useState(true);
  const [search, setSearch] = useState("");
  const [selectedSong, setSelectedSong] = useState(null);
  const [selectedArtist, setSelectedArtist] = useState(null);

  useEffect(() => {
    setLoading(true);
    setSongs([]);
    setSelectedArtist(null);

    let filterPromise;
    let seeds;
    if (view === "category") {
      const book = CATEGORIES.find((c) => c.id === activeCategory)?.book;
      seeds = SEED_SONGS.filter((s) => s.book === book);
      filterPromise = db.entities.Song.filter({ book }, { sort: "number", limit: 900 });
    } else if (view === "artist") {
      // Artist-wise spans every book — the whole built-in book shows here
      seeds = SEED_SONGS;
      filterPromise = db.entities.Song.filter({ book: "songs" }, { sort: "title", limit: 800 });
    } else {
      seeds = SEED_SONGS.filter((s) => s.book === "songs");
      filterPromise = db.entities.Song.filter({ book: "songs" }, { sort: "title", limit: 800 });
    }

    filterPromise
      .then((page) => {
        const remote = Array.isArray(page) ? page : (page.items || []);
        // Built-in songbook: seed songs always show, backend songs merge on top
        const seen = new Set(remote.map((s) => (s.title || "").toLowerCase()));
        setSongs([...seeds.filter((s) => !seen.has((s.title || "").toLowerCase())), ...remote]);
      })
      .catch(() => setSongs(seeds))
      .finally(() => setLoading(false));
  }, [view, activeCategory]);

  // Songs without an artist (the whole built-in book) group together so the
  // Artist-wise view is never empty
  const NO_ARTIST = isNe ? "कलाकार विहीन" : "No artist listed";
  const artistGroups = useMemo(() => {
    if (view !== "artist" || !songs.length) return [];
    const map = new Map();
    songs.forEach((s) => {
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
  }, [songs, view, isNe]);

  const filtered = songs.filter((s) => {
    if (!search.trim()) return true;
    const q = search.toLowerCase();
    return (
      (s.title || "").toLowerCase().includes(q) ||
      String(s.number || "").includes(q) ||
      (s.artist_names || []).some((a) => a.toLowerCase().includes(q))
    );
  });

  const displaySongs = selectedArtist
    ? filtered.filter((s) =>
        selectedArtist === NO_ARTIST
          ? !(s.artist_names || []).length
          : (s.artist_names || []).includes(selectedArtist)
      )
    : view === "artist" && !selectedArtist
    ? []
    : filtered;

  if (selectedSong) {
    return <SongLyricsView song={selectedSong} onClose={() => setSelectedSong(null)} />;
  }

  const titleText =
    view === "artist" ? (isNe ? "कलाकार अनुसार" : "Artist-wise")
    : view === "other" ? (isNe ? "अन्य गीतहरू" : "Other Songs")
    : (isNe ? "गीतहरू" : "Songs");

  return (
    <div className="bg-background overflow-x-hidden overscroll-contain">
      <div className="max-w-2xl mx-auto px-3 sm:px-4 pt-3 pb-28 safe-pb">
        {/* Header row */}
        <div className="flex items-center justify-between mb-3">
          <div className="flex items-center gap-2.5">
            <div className="w-8 h-8 rounded-lg bg-green-500/15 flex items-center justify-center">
              <Music className="w-4 h-4 text-green-600" />
            </div>
            <h1 className="text-[17px] font-heading font-bold text-foreground tracking-tight">{titleText}</h1>
          </div>
          <DropdownMenu>
            <DropdownMenuTrigger asChild>
              <button className="w-9 h-9 -mr-1 flex items-center justify-center rounded-lg text-muted-foreground hover:bg-muted/50 active:bg-muted transition-colors">
                <MoreVertical className="w-5 h-5" />
              </button>
            </DropdownMenuTrigger>
            <DropdownMenuContent align="end" className="min-w-[200px]">
              <DropdownMenuItem
                onClick={() => { setView("artist"); setSearch(""); }}
                className={cn("flex items-center", view === "artist" && "bg-muted")}
              >
                <User className="w-4 h-4 mr-2.5" />
                {isNe ? "कलाकार अनुसार" : "Artist-wise Songs"}
              </DropdownMenuItem>
              <DropdownMenuItem
                onClick={() => { setView("other"); setSearch(""); }}
                className={cn("flex items-center", view === "other" && "bg-muted")}
              >
                <Mic2 className="w-4 h-4 mr-2.5" />
                {isNe ? "अन्य गीतहरू" : "Other Songs"}
              </DropdownMenuItem>
            </DropdownMenuContent>
          </DropdownMenu>
        </div>

        {/* Search bar */}
        <div className="relative mb-3">
          <Input
            placeholder={isNe ? "गीत खोज्नुहोस्..." : "Search songs..."}
            value={search}
            onChange={(e) => setSearch(e.target.value)}
            className="h-10 bg-muted/40 border-border/30 font-body text-[15px] pl-10 pr-4 rounded-xl focus-visible:ring-green-500/30"
          />
          <Search className="absolute left-3.5 top-1/2 -translate-y-1/2 w-4 h-4 text-muted-foreground" />
        </div>

        {/* Category pills */}
        {view === "category" && (
          <div className="flex gap-1.5 mb-3 p-1 bg-muted/30 rounded-xl">
            {CATEGORIES.map((cat) => (
              <button
                key={cat.id}
                onClick={() => setActiveCategory(cat.id)}
                className={cn(
                  "flex-1 py-2 rounded-lg text-[13px] font-body font-semibold transition-all text-center whitespace-nowrap",
                  activeCategory === cat.id
                    ? "bg-green-500 text-white shadow-sm"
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
            className="flex items-center gap-1.5 mb-3 text-[13px] font-body text-green-600 hover:text-green-700 transition-colors"
          >
            <ArrowLeft className="w-4 h-4" />
            {isNe ? "सबै कलाकार" : "All Artists"}
          </button>
        )}

        {/* Results count */}
        <p className="text-[11px] font-body text-muted-foreground/70 mb-2 text-right">
          {view === "artist" && !selectedArtist
            ? isNe ? `कलाकार ${artistGroups.length}` : `${artistGroups.length} artists`
            : isNe ? `गीत ${displaySongs.length}` : `${displaySongs.length} songs`}
        </p>

        {/* Artist list */}
        {view === "artist" && !selectedArtist && !loading && (
          <div>
            {artistGroups
              .filter(([name]) => !search.trim() || name.toLowerCase().includes(search.toLowerCase()))
              .map(([name, artistSongs]) => (
                <button
                  key={name}
                  onClick={() => setSelectedArtist(name)}
                  className="w-full flex items-center gap-3 px-2 py-3 rounded-2xl hover:bg-muted/30 active:bg-muted/50 transition-colors text-left group"
                >
                  <div className="w-11 h-11 rounded-full bg-gradient-to-br from-green-400/20 to-green-600/20 border border-green-500/20 flex items-center justify-center shrink-0">
                    <User className="w-5 h-5 text-green-600" />
                  </div>
                  <div className="flex-1 min-w-0">
                    <p className="text-[15px] font-body font-semibold text-foreground truncate">{name}</p>
                    <p className="text-[12px] text-muted-foreground font-body">{artistSongs.length} {isNe ? "गीत" : "songs"}</p>
                  </div>
                  <ChevronRight className="w-4 h-4 text-muted-foreground/40 group-hover:text-muted-foreground transition-colors shrink-0" />
                </button>
              ))}
            {artistGroups.filter(([name]) => !search.trim() || name.toLowerCase().includes(search.toLowerCase())).length === 0 && (
              <EmptyState icon={User} text={isNe ? "कुनै कलाकार भेटिएन" : "No artists found"} />
            )}
          </div>
        )}

        {/* Song list */}
        {(view !== "artist" || selectedArtist) && (
          loading ? (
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
          ) : displaySongs.length === 0 ? (
            search ? (
              <EmptyState icon={Music} text={isNe ? "कुनै गीत भेटिएन" : "No songs found"} />
            ) : (
              <EmptyState
                icon={Music}
                text={isNe ? "यो पुस्तकमा अहिले कुनै गीत छैन" : "No songs in this book yet"}
                hint={isNe
                  ? "तपाईंको Base44 अडमिनमा गीत थपिए यहाँ स्वतः देखिन्छन्।"
                  : "Songs added in your Base44 admin appear here automatically."}
              />
            )
          ) : (
            <div>
              {displaySongs.map((song) => (
                <button
                  key={song.id}
                  onClick={() => setSelectedSong(song)}
                  className="w-full flex items-center gap-3 px-2 py-2.5 rounded-2xl hover:bg-muted/30 active:bg-muted/50 transition-colors text-left group"
                >
                  <div className="w-10 h-10 rounded-full bg-gradient-to-br from-green-500 to-green-600 flex items-center justify-center shrink-0 text-white font-display font-bold text-[13px] shadow-sm">
                    {song.number || "♪"}
                  </div>
                  <div className="flex-1 min-w-0">
                    <p className="text-[15px] font-body font-medium text-foreground truncate leading-tight">
                      {song.title || `Song ${song.number || ""}`}
                    </p>
                    <div className="flex items-center gap-1.5 mt-0.5">
                      {song.artist_names && song.artist_names.length > 0 && (
                        <p className="text-[12px] text-muted-foreground font-body truncate">
                          {song.artist_names.join(", ")}
                        </p>
                      )}
                      {song.beat && (
                        <span className="text-[10px] text-muted-foreground/60 font-body shrink-0">· {song.beat}</span>
                      )}
                    </div>
                  </div>
                  <span className="text-[13px] font-body font-semibold text-green-600/80 shrink-0 min-w-6 text-center">
                    {getScale(song)}
                  </span>
                  <ChevronRight className="w-4 h-4 text-muted-foreground/30 group-hover:text-muted-foreground/60 transition-colors shrink-0" />
                </button>
              ))}
            </div>
          )
        )}
      </div>
    </div>
  );
}

function EmptyState({ icon: Icon, text, hint }) {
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
    </div>
  );
}