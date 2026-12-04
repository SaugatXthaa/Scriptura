import { createContext, useContext, useState, useEffect, useCallback, useMemo } from "react";

const AppContext = createContext(null);

const STORAGE_KEY_FONT_SIZE = "bible_font_size_px";
const STORAGE_KEY_THEME = "bible_theme";
const STORAGE_KEY_ALWAYS_ON = "bible_always_on_display";
const STORAGE_KEY_LANGUAGE = "bible_app_language";
const STORAGE_KEY_NOTES = "bible_verse_notes_v2";
const STORAGE_KEY_READ_CHAPTERS = "bible_read_chapters_v1";
const STORAGE_KEY_HIGHLIGHTS = "bible_verse_highlights_v1";
/* MetroPulse preferences — the SAME key the metronome writes (bpm, pal,
 * theme…). The palette (COLD BLUES / METAL) + dark/light mode chosen there
 * drives the app-wide theme; Settings writes the same key so both stay in
 * perfect sync. */
const STORAGE_KEY_MP = "sc_mp1";

function readMpTheme() {
  try {
    const v = JSON.parse(localStorage.getItem(STORAGE_KEY_MP) || "{}");
    return {
      pal: v.pal === "metal" ? "metal" : "cold",
      mode: v.theme === "light" ? "light" : "dark",
    };
  } catch {
    return { pal: "cold", mode: "dark" };
  }
}

// Theme values: "light" | "dark" | "system". "system" follows the OS setting live.
const systemDarkQuery = typeof window !== "undefined" && typeof window.matchMedia === "function"
  ? window.matchMedia("(prefers-color-scheme: dark)")
  : null;

function resolveTheme(theme) {
  if (theme === "system") {
    return systemDarkQuery?.matches ? "dark" : "light";
  }
  return theme === "dark" ? "dark" : "light";
}

export function AppProvider({ children }) {
  const [fontSize, setFontSize] = useState(() => {
    const v = localStorage.getItem(STORAGE_KEY_FONT_SIZE);
    return v ? parseInt(v) : 16;
  });

  const [alwaysOn, setAlwaysOn] = useState(() => {
    const stored = localStorage.getItem(STORAGE_KEY_ALWAYS_ON);
    return stored === null ? true : stored === "true";
  });

  // App language: "en" or "ne"
  const [appLanguage, setAppLanguage] = useState(() => {
    return localStorage.getItem(STORAGE_KEY_LANGUAGE) || "en";
  });

  // Verse notes: { "bookId_chapter_verse": { text, updatedAt } }
  const [verseNotes, setVerseNotes] = useState(() => {
    try { return JSON.parse(localStorage.getItem(STORAGE_KEY_NOTES)) || {}; }
    catch { return {}; }
  });

  // Read chapters: Set stored as array of "bookId_chapter"
  const [readChapters, setReadChapters] = useState(() => {
    try {
      const arr = JSON.parse(localStorage.getItem(STORAGE_KEY_READ_CHAPTERS)) || [];
      return new Set(arr);
    } catch { return new Set(); }
  });

  // Verse highlights: { "bookId_chapter_verse": colorId }
  const [verseHighlights, setVerseHighlights] = useState(() => {
    try { return JSON.parse(localStorage.getItem(STORAGE_KEY_HIGHLIGHTS)) || {}; }
    catch { return {}; }
  });

  /* ── App-wide theme bridge ──
   * The MetroPulse palette (cold / metal) + light / dark mode is the single
   * source of truth for the WHOLE app: it drives the html[data-app-theme]
   * attribute (see index.css theme blocks) AND the tailwind `.dark` class.
   * Settings writes the same sc_mp1 key, the metronome dispatches
   * "sc-theme-changed" — every listener re-reads and re-applies instantly. */
  const [mpTheme, setMpThemeState] = useState(readMpTheme);

  useEffect(() => {
    const root = document.documentElement;
    root.dataset.appTheme = `${mpTheme.pal}-${mpTheme.mode}`;
    root.classList.toggle("dark", mpTheme.mode === "dark");
    // keep the legacy theme key in sync so anything reading it stays consistent
    localStorage.setItem(STORAGE_KEY_THEME, mpTheme.mode);
  }, [mpTheme]);

  useEffect(() => {
    const refresh = () => setMpThemeState(readMpTheme());
    window.addEventListener("sc-theme-changed", refresh);
    window.addEventListener("storage", refresh);
    return () => {
      window.removeEventListener("sc-theme-changed", refresh);
      window.removeEventListener("storage", refresh);
    };
  }, []);

  const setAppTheme = useCallback((patch) => {
    setMpThemeState((prev) => {
      const next = { ...prev, ...(patch || {}) };
      try {
        const raw = JSON.parse(localStorage.getItem(STORAGE_KEY_MP) || "{}");
        localStorage.setItem(STORAGE_KEY_MP, JSON.stringify({ ...raw, pal: next.pal, theme: next.mode }));
      } catch { /* ignore */ }
      return next;
    });
    window.dispatchEvent(new CustomEvent("sc-theme-changed"));
  }, []);

  // Legacy-compatible aliases (theme = light/dark; setTheme updates the mode)
  const theme = mpTheme.mode;
  const setTheme = useCallback((t) => {
    setAppTheme({ mode: t === "dark" ? "dark" : "light" });
  }, [setAppTheme]);

  useEffect(() => { localStorage.setItem(STORAGE_KEY_FONT_SIZE, String(fontSize)); }, [fontSize]);
  useEffect(() => { localStorage.setItem(STORAGE_KEY_ALWAYS_ON, String(alwaysOn)); }, [alwaysOn]);
  useEffect(() => { localStorage.setItem(STORAGE_KEY_LANGUAGE, appLanguage); }, [appLanguage]);
  useEffect(() => { localStorage.setItem(STORAGE_KEY_NOTES, JSON.stringify(verseNotes)); }, [verseNotes]);
  useEffect(() => {
    localStorage.setItem(STORAGE_KEY_READ_CHAPTERS, JSON.stringify([...readChapters]));
  }, [readChapters]);

  useEffect(() => { localStorage.setItem(STORAGE_KEY_HIGHLIGHTS, JSON.stringify(verseHighlights)); }, [verseHighlights]);

  // WakeLock: browsers auto-release the lock when the page is hidden, so re-acquire
  // it whenever the app becomes visible again while alwaysOn is enabled.
  useEffect(() => {
    if (!("wakeLock" in navigator) || !alwaysOn) return;
    let wakeLock = null;
    let released = false;

    const request = async () => {
      if (released || !alwaysOn) return;
      try { wakeLock = await navigator.wakeLock.request("screen"); } catch { /* ignore */ }
    };
    const handleVisibility = () => {
      if (document.visibilityState === "visible" && !wakeLock) request();
    };

    request();
    document.addEventListener("visibilitychange", handleVisibility);
    return () => {
      released = true;
      document.removeEventListener("visibilitychange", handleVisibility);
      if (wakeLock) wakeLock.release().catch(() => {});
    };
  }, [alwaysOn]);

  // Verse notes helpers
  const getNoteKey = (bookId, chapter, verse) => `${bookId}_${chapter}_${verse}`;
  const getVerseNote = useCallback(
    (bookId, chapter, verse) => verseNotes[getNoteKey(bookId, chapter, verse)]?.text || "",
    [verseNotes]
  );
  const setVerseNote = useCallback((bookId, chapter, verse, text) => {
    const key = getNoteKey(bookId, chapter, verse);
    const content = (text ?? "").toString();
    setVerseNotes(prev => {
      const current = prev[key];
      if (!content.trim()) {
        if (!current) return prev; // nothing to delete
        const updated = { ...prev };
        delete updated[key];
        return updated;
      }
      if (current && current.text === content) return prev; // no change
      return { ...prev, [key]: { text: content, bookId, chapter, verse, updatedAt: Date.now() } };
    });
  }, []);
  const getAllNotes = useCallback(
    () => Object.values(verseNotes).filter(n => n.text?.trim()),
    [verseNotes]
  );

  // Verse highlights helpers
  const getVerseHighlight = useCallback(
    (bookId, chapter, verse) => verseHighlights[getNoteKey(bookId, chapter, verse)] || null,
    [verseHighlights]
  );
  const setVerseHighlight = useCallback((bookId, chapter, verse, color) => {
    const key = getNoteKey(bookId, chapter, verse);
    setVerseHighlights(prev => {
      if (color) {
        if (prev[key] === color) return prev; // no change
        return { ...prev, [key]: color };
      }
      if (!prev[key]) return prev; // nothing to delete
      const updated = { ...prev };
      delete updated[key];
      return updated;
    });
  }, []);
  const getAllHighlights = useCallback(
    () => Object.entries(verseHighlights).map(([key, color]) => {
      const [bookId, chapter, verse] = key.split("_");
      return { bookId, chapter: Number(chapter), verse: Number(verse), color, key };
    }),
    [verseHighlights]
  );

  // Reading progress helpers. Returns the previous Set when the chapter was already
  // read so React can bail out of the state update (prevents a re-render loop).
  const markChapterRead = useCallback((bookId, chapter) => {
    const key = `${bookId}_${chapter}`;
    setReadChapters(prev => {
      if (prev.has(key)) return prev;
      const next = new Set(prev);
      next.add(key);
      return next;
    });
  }, []);
  const isChapterRead = useCallback(
    (bookId, chapter) => readChapters.has(`${bookId}_${chapter}`),
    [readChapters]
  );
  const getBookProgress = useCallback((book) => {
    let read = 0;
    for (let c = 1; c <= book.chapters; c++) {
      if (readChapters.has(`${book.id}_${c}`)) read++;
    }
    return { read, total: book.chapters };
  }, [readChapters]);

  const value = useMemo(() => ({
    fontSize, setFontSize,
    theme, setTheme,
    mpTheme, setAppTheme,
    alwaysOn, setAlwaysOn,
    appLanguage, setAppLanguage,
    getVerseNote, setVerseNote, getAllNotes,
    getVerseHighlight, setVerseHighlight, getAllHighlights,
    markChapterRead, isChapterRead, getBookProgress,
    readChapters,
  }), [fontSize, theme, setTheme, mpTheme, setAppTheme, alwaysOn, appLanguage, getVerseNote, setVerseNote, getAllNotes,
    getVerseHighlight, setVerseHighlight, getAllHighlights, markChapterRead, isChapterRead,
    getBookProgress, readChapters]);

  return (
    <AppContext.Provider value={value}>
      {children}
    </AppContext.Provider>
  );
}

export function useAppContext() {
  return useContext(AppContext);
}
