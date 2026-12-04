import { ALL_BOOKS } from "./bibleData";

// ─── API Sources ──────────────────────────────────────────────────────────────
// 1. bible.helloao.org — BSB, WEB, BBE, NET, YLT, GNV, DRA, LEB, LSV, RV, KJV
//    (text); chapter audio links (thisChapterAudioLinks) for BSB and eng_kjv.
// 2. bible-api.com — KJV, ASV, DBY (free, CORS-friendly, no key needed)
// 3. GitHub godlytalias/Bible-Database — NNRV Nepali (full 66-book JSON)
const HELLOAO_BASE = "https://bible.helloao.org/api";
const HELLOAO_AUDIO_BASE = "https://audio.bible.helloao.org/api";
const BIBLE_API_BASE = "https://bible-api.com";
const NNRV_GODLYTALIAS_URL = "https://raw.githubusercontent.com/godlytalias/Bible-Database/master/Nepali/bible.json";

// ─── Translation routing ──────────────────────────────────────────────────────
export const HELLOAO_TRANSLATIONS = {
  BSB: "BSB",
  WEB: "ENGWEBP",
  NPIULB: "npi_ulb",
  NPNCB: "npi_ncb",
  BBE: "eng_bbe",
  NET: "eng_net",
  DRA: "eng_dra",
  GNV: "eng_gnv",
  LEB: "eng_leb",
  LSV: "eng_lsv",
  RV: "eng_rv5",
  YLT: "eng_ylt",
};

// bible-api.com translation slugs
export const BIBLE_API_TRANSLATIONS = {
  KJV: "kjv",
  ASV: "asv",
  DBY: "darby",
};

// ─── Book ID map (lowercase id → uppercase for helloao, NNRV) ────────────────
export const BOOK_ID_MAP = {
  gen: "GEN", exo: "EXO", lev: "LEV", num: "NUM", deu: "DEU",
  jos: "JOS", jdg: "JDG", rut: "RUT", "1sa": "1SA", "2sa": "2SA",
  "1ki": "1KI", "2ki": "2KI", "1ch": "1CH", "2ch": "2CH",
  ezr: "EZR", neh: "NEH", est: "EST", job: "JOB", psa: "PSA",
  pro: "PRO", ecc: "ECC", sng: "SNG", isa: "ISA", jer: "JER",
  lam: "LAM", ezk: "EZK", dan: "DAN", hos: "HOS", jol: "JOL",
  amo: "AMO", oba: "OBA", jon: "JON", mic: "MIC", nam: "NAM",
  hab: "HAB", zep: "ZEP", hag: "HAG", zec: "ZEC", mal: "MAL",
  mat: "MAT", mrk: "MRK", luk: "LUK", jhn: "JHN", act: "ACT",
  rom: "ROM", "1co": "1CO", "2co": "2CO", gal: "GAL", eph: "EPH",
  php: "PHP", col: "COL", "1th": "1TH", "2th": "2TH",
  "1ti": "1TI", "2ti": "2TI", tit: "TIT", phm: "PHM",
  heb: "HEB", jas: "JAS", "1pe": "1PE", "2pe": "2PE",
  "1jn": "1JN", "2jn": "2JN", "3jn": "3JN", jud: "JUD", rev: "REV",
};

// bible-api.com book name map (lowercase id → URL-friendly name)
export const BIBLE_API_BOOK_NAMES = {
  gen:"genesis", exo:"exodus", lev:"leviticus", num:"numbers", deu:"deuteronomy",
  jos:"joshua", jdg:"judges", rut:"ruth", "1sa":"1+samuel", "2sa":"2+samuel",
  "1ki":"1+kings", "2ki":"2+kings", "1ch":"1+chronicles", "2ch":"2+chronicles",
  ezr:"ezra", neh:"nehemiah", est:"esther", job:"job", psa:"psalms",
  pro:"proverbs", ecc:"ecclesiastes", sng:"song+of+solomon", isa:"isaiah",
  jer:"jeremiah", lam:"lamentations", ezk:"ezekiel", dan:"daniel",
  hos:"hosea", jol:"joel", amo:"amos", oba:"obadiah", jon:"jonah",
  mic:"micah", nam:"nahum", hab:"habakkuk", zep:"zephaniah", hag:"haggai",
  zec:"zechariah", mal:"malachi",
  mat:"matthew", mrk:"mark", luk:"luke", jhn:"john", act:"acts",
  rom:"romans", "1co":"1+corinthians", "2co":"2+corinthians", gal:"galatians",
  eph:"ephesians", php:"philippians", col:"colossians",
  "1th":"1+thessalonians", "2th":"2+thessalonians",
  "1ti":"1+timothy", "2ti":"2+timothy", tit:"titus", phm:"philemon",
  heb:"hebrews", jas:"james", "1pe":"1+peter", "2pe":"2+peter",
  "1jn":"1+john", "2jn":"2+john", "3jn":"3+john", jud:"jude", rev:"revelation",
};

// ─── In-memory cache ──────────────────────────────────────────────────────────
const chapterCache = new Map();
// helloao chapter audio links (reader → MP3 URL), shared by fetchHelloao and
// getAudioUrl. Key: "{apiId}:{BOOK}:{chapter}".
const audioLinksCache = new Map();

// ─── IndexedDB offline helpers ────────────────────────────────────────────────
// Bump version to "v2" to invalidate old cached verse offsets (Esther fix)
const IDB_DB = "bible_offline_v2";
const IDB_TEXT = "chapters";
const IDB_AUDIO = "audio";

function openIDB() {
  return new Promise((resolve, reject) => {
    const req = indexedDB.open(IDB_DB, 1);
    req.onupgradeneeded = (e) => {
      const db = e.target.result;
      if (!db.objectStoreNames.contains(IDB_TEXT)) db.createObjectStore(IDB_TEXT);
      if (!db.objectStoreNames.contains(IDB_AUDIO)) db.createObjectStore(IDB_AUDIO);
    };
    req.onsuccess = () => resolve(req.result);
    req.onerror = () => reject(req.error);
  });
}

async function idbGet(store, key) {
  try {
    const db = await openIDB();
    return new Promise((resolve) => {
      const tx = db.transaction(store, "readonly");
      const r = tx.objectStore(store).get(key);
      r.onsuccess = () => resolve(r.result ?? null);
      r.onerror = () => resolve(null);
    });
  } catch { return null; }
}

async function idbSet(store, key, value) {
  try {
    const db = await openIDB();
    return new Promise((resolve, reject) => {
      const tx = db.transaction(store, "readwrite");
      tx.objectStore(store).put(value, key);
      tx.oncomplete = resolve;
      tx.onerror = () => reject(tx.error);
    });
  } catch { /* ignore */ }
}

async function idbGetAudioObjectUrl(key) {
  const blob = await idbGet(IDB_AUDIO, key);
  if (!blob) return null;
  return URL.createObjectURL(blob);
}

// ─── Helloao parser ───────────────────────────────────────────────────────────
function parseHelloaoContent(content) {
  if (!Array.isArray(content)) return [];
  const verses = [];
  for (const item of content) {
    if (item?.type === "verse") {
      const text = (item.content || []).filter((c) => typeof c === "string").join(" ").trim();
      if (text) verses.push({ verse: item.number, text });
    }
  }
  return verses;
}

// ─── Fetch from helloao (BSB, WEB) ───────────────────────────────────────────
async function fetchHelloao(bookId, chapter, translationId) {
  try {
    const apiTrans = HELLOAO_TRANSLATIONS[translationId];
    if (!apiTrans) return [];
    const apiBook = BOOK_ID_MAP[bookId];
    if (!apiBook) return [];
    const url = `${HELLOAO_BASE}/${apiTrans}/${apiBook}/${chapter}.json`;
    const res = await fetch(url);
    if (!res.ok) return [];
    const data = await res.json();
    // Free audio-link discovery: cache thisChapterAudioLinks alongside text.
    if (data?.thisChapterAudioLinks) {
      audioLinksCache.set(`${apiTrans}:${apiBook}:${chapter}`, data.thisChapterAudioLinks);
    }
    return parseHelloaoContent(data?.chapter?.content ?? []);
  } catch { return []; }
}

// ─── Chapter audio from helloao (BSB, KJV) ────────────────────────────────────
// helloao exposes per-chapter audio via thisChapterAudioLinks (reader → MP3,
// CORS-friendly on audio.bible.helloao.org). Verified availability (Genesis 1,
// Nov 2026): BSB → david/hays/souer, eng_kjv → wordproject. No Nepali
// translation currently has free audio — NNRV has none, so it returns null.
const HELLOAO_AUDIO_SOURCES = {
  BSB: { apiId: "BSB", prefer: "david" },
  KJV: { apiId: "eng_kjv", prefer: "wordproject" },
};

async function getHelloaoAudioLinks(bookId, chapter, apiId) {
  const apiBook = BOOK_ID_MAP[bookId];
  if (!apiBook) return null;
  const key = `${apiId}:${apiBook}:${chapter}`;
  if (audioLinksCache.has(key)) return audioLinksCache.get(key);
  try {
    const res = await fetch(`${HELLOAO_BASE}/${apiId}/${apiBook}/${chapter}.json`);
    if (!res.ok) return null;
    const data = await res.json();
    const links = data?.thisChapterAudioLinks || null;
    if (links) audioLinksCache.set(key, links);
    return links;
  } catch { return null; }
}

// Direct BSB fallback (verified URL pattern, avoids a fetch when links fail).
function getBSBAudioUrl(bookId, chapter) {
  const apiBook = BOOK_ID_MAP[bookId];
  if (!apiBook) return null;
  return `${HELLOAO_AUDIO_BASE}/BSB/${apiBook}/${chapter}/audio/david.mp3`;
}

// ─── Fetch from bible-api.com (ASV, KJV, YLT, DBY) ──────────────────────────
// Uses ranges like: https://bible-api.com/genesis+1:1-31?translation=ylt
async function fetchBibleApi(bookId, chapter, translationId) {
  try {
    const slug = BIBLE_API_TRANSLATIONS[translationId];
    if (!slug) return [];
    const bookName = BIBLE_API_BOOK_NAMES[bookId];
    if (!bookName) return [];

    const totalVerses = getChapterVerseCount(bookId, chapter);
    if (totalVerses === 0) return [];

    const url = `${BIBLE_API_BASE}/${bookName}+${chapter}:1-${totalVerses}?translation=${slug}`;
    const res = await fetch(url);
    if (!res.ok) return [];
    const data = await res.json();

    const verseList = data?.verses || [];
    const result = verseList
      .filter((v) => Number(v.chapter) === chapter)
      .map((v) => ({ verse: Number(v.verse), text: (v.text || "").replace(/\s+/g, " ").trim() }))
      .filter((v) => v.text.length > 0);

    if (result.length > 0) return result;

    const url2 = `${BIBLE_API_BASE}/${bookName}+${chapter}?translation=${slug}`;
    const res2 = await fetch(url2);
    if (!res2.ok) return [];
    const data2 = await res2.json();
    return (data2?.verses || [])
      .filter((v) => Number(v.chapter) === chapter)
      .map((v) => ({ verse: Number(v.verse), text: (v.text || "").replace(/\s+/g, " ").trim() }))
      .filter((v) => v.text.length > 0);
  } catch { return []; }
}

// ─── NNRV from godlytalias/Bible-Database (full JSON, cached) ─────────────────
// Source: https://github.com/godlytalias/Bible-Database — Nepali/bible.json
// Structure: { Book: [ { Chapter: [ { Verse: [ { Verse: "text" } ] } ] } ] }
// Books are in standard Protestant canon order (matches ALL_BOOKS).
let nnrvFullData = null;
let nnrvLoadPromise = null;

async function loadNNRVFullData() {
  if (nnrvFullData) return nnrvFullData;
  if (nnrvLoadPromise) return nnrvLoadPromise;

  // Try IndexedDB cache first (13.5MB, persists across sessions)
  const cached = await idbGet(IDB_TEXT, "NNRV_FULL_DATA");
  if (cached && cached.Book) {
    nnrvFullData = cached;
    return nnrvFullData;
  }

  nnrvLoadPromise = (async () => {
    try {
      const res = await fetch(NNRV_GODLYTALIAS_URL);
      if (!res.ok) throw new Error("NNRV fetch failed");
      const data = await res.json();
      if (data?.Book?.length === 66) {
        nnrvFullData = data;
        idbSet(IDB_TEXT, "NNRV_FULL_DATA", data); // cache for offline use
      }
      return data;
    } finally {
      nnrvLoadPromise = null;
    }
  })();

  return nnrvLoadPromise;
}

// ─── NNRV per-book files (public/nnrv/<bookId>.json) ──────────────────────────
// The same godlytalias source split into 66 files (~40-350KB each) so a
// chapter fetch never downloads the whole 13.5MB Bible. Cached per book in
// IndexedDB; loadNNRVFullData stays as the fallback.
const nnrvBookCache = new Map();
const nnrvBookPromises = new Map();

async function loadNNRVBook(bookId) {
  if (nnrvBookCache.has(bookId)) return nnrvBookCache.get(bookId);
  const idbKey = `NNRV_BOOK_${bookId}`;
  const cached = await idbGet(IDB_TEXT, idbKey);
  if (cached && cached.Chapter) {
    nnrvBookCache.set(bookId, cached);
    return cached;
  }
  if (!nnrvBookPromises.has(bookId)) {
    nnrvBookPromises.set(
      bookId,
      (async () => {
        try {
          const base = (import.meta.env && import.meta.env.BASE_URL) || "/";
          const res = await fetch(`${base.replace(/\/$/, "")}/nnrv/${encodeURIComponent(bookId)}.json`);
          if (!res.ok) throw new Error(`NNRV book fetch failed: ${res.status}`);
          const data = await res.json();
          if (data?.Chapter) {
            nnrvBookCache.set(bookId, data);
            idbSet(IDB_TEXT, idbKey, data); // cache for offline use
          }
          return data;
        } catch {
          return null; // caller falls back to the full-data loader
        } finally {
          nnrvBookPromises.delete(bookId);
        }
      })()
    );
  }
  return nnrvBookPromises.get(bookId);
}

async function fetchNNRV(bookId, chapter) {
  try {
    const bookIndex = ALL_BOOKS.findIndex((b) => b.id === bookId);
    if (bookIndex < 0) return [];

    // Per-book file first; fall back to the legacy full-Bible loader.
    let chapterData = (await loadNNRVBook(bookId))?.Chapter?.[chapter - 1];
    if (!chapterData?.Verse) {
      const data = await loadNNRVFullData();
      if (!data?.Book) return [];
      const book = data.Book[bookIndex];
      chapterData = book?.Chapter?.[chapter - 1];
    }
    if (!chapterData?.Verse) return [];

    return (chapterData.Verse || [])
      .map((v, i) => ({ verse: i + 1, text: (v.Verse || "").trim() }))
      .filter((v) => v.text.length > 0);
  } catch { return []; }
}

// ─── Verse counts (verified data) ────────────────────────────────────────────
// Standard Protestant canon verse counts — one entry per chapter.
// VERIFIED chapter-by-chapter against bible-api.com (KJV) for all 1,189
// chapters (31,009 verses as served by that API). These counts drive the
// bible-api.com verse-range URLs and the verse pickers. The NPIULB Nepali
// translation is served by the chaptered helloao API (npi_ulb), so no
// corpus line-offset table is needed.
const VERSE_COUNTS = {
  gen: [31, 25, 24, 26, 32, 22, 24, 22, 29, 32, 32, 20, 18, 24, 21, 16, 27, 33, 38, 18, 34, 24, 20, 67, 34, 35, 46, 22, 35, 43, 55, 32, 20, 31, 29, 43, 36, 30, 23, 23, 57, 38, 34, 34, 28, 34, 31, 22, 33, 26],
  exo: [22, 25, 22, 31, 23, 30, 25, 32, 35, 29, 10, 51, 22, 31, 27, 36, 16, 27, 25, 26, 36, 31, 33, 18, 40, 37, 21, 43, 46, 38, 18, 35, 23, 35, 35, 38, 29, 31, 43, 38],
  lev: [17, 16, 17, 35, 19, 30, 38, 36, 24, 20, 47, 8, 59, 57, 33, 34, 16, 30, 37, 27, 24, 33, 44, 23, 55, 46, 34],
  num: [54, 34, 51, 49, 31, 27, 89, 26, 23, 36, 35, 16, 33, 45, 41, 50, 13, 32, 22, 29, 35, 41, 30, 25, 18, 65, 23, 31, 40, 16, 54, 42, 56, 29, 34, 13],
  deu: [46, 37, 29, 49, 33, 25, 26, 20, 29, 22, 32, 32, 18, 29, 23, 22, 20, 22, 21, 20, 23, 30, 25, 22, 19, 19, 26, 68, 29, 20, 30, 52, 29, 12],
  jos: [18, 24, 17, 24, 15, 27, 26, 35, 27, 43, 23, 24, 33, 15, 63, 10, 18, 28, 51, 9, 45, 34, 16, 33],
  jdg: [36, 23, 31, 24, 31, 40, 25, 35, 57, 18, 40, 15, 25, 20, 20, 31, 13, 31, 30, 48, 25],
  rut: [22, 23, 18, 22],
  "1sa": [28, 36, 21, 22, 12, 21, 17, 22, 27, 27, 15, 25, 23, 52, 35, 23, 58, 30, 24, 42, 15, 23, 29, 22, 44, 25, 12, 25, 11, 31, 13],
  "2sa": [27, 32, 39, 12, 25, 23, 29, 18, 13, 19, 27, 31, 39, 33, 37, 23, 29, 33, 43, 26, 22, 51, 39, 25],
  "1ki": [53, 46, 28, 34, 18, 38, 51, 66, 28, 29, 43, 33, 34, 31, 34, 34, 24, 46, 21, 43, 29, 53],
  "2ki": [18, 25, 27, 44, 27, 33, 20, 29, 37, 36, 21, 21, 25, 29, 38, 20, 41, 37, 37, 21, 26, 20, 37, 20, 30],
  "1ch": [54, 55, 24, 43, 26, 81, 40, 40, 44, 14, 47, 40, 14, 17, 29, 43, 27, 17, 19, 8, 30, 19, 32, 31, 31, 32, 34, 21, 30],
  "2ch": [17, 18, 17, 22, 14, 42, 22, 18, 31, 19, 23, 16, 22, 15, 19, 14, 19, 34, 11, 37, 20, 12, 21, 27, 28, 23, 9, 27, 36, 27, 21, 33, 25, 33, 27, 23],
  ezr: [11, 70, 13, 24, 17, 22, 28, 36, 15, 44],
  neh: [11, 20, 32, 23, 19, 19, 73, 18, 38, 39, 36, 47, 31],
  est: [22, 23, 15, 17, 14, 14, 10, 17, 32, 3],
  job: [22, 13, 26, 21, 27, 30, 21, 22, 35, 22, 20, 25, 28, 22, 35, 22, 16, 21, 29, 29, 34, 30, 17, 25, 6, 14, 23, 28, 25, 31, 40, 22, 33, 37, 16, 33, 24, 41, 30, 24, 34, 17],
  psa: [6, 12, 8, 8, 12, 10, 17, 9, 20, 18, 7, 8, 6, 7, 5, 11, 15, 50, 14, 9, 13, 31, 6, 10, 22, 12, 14, 9, 11, 12, 24, 11, 22, 22, 28, 12, 40, 22, 13, 17, 13, 11, 5, 26, 17, 11, 9, 14, 20, 23, 19, 9, 6, 7, 23, 13, 11, 11, 17, 12, 8, 12, 11, 10, 13, 20, 7, 35, 36, 5, 24, 20, 28, 23, 10, 12, 20, 72, 13, 19, 16, 8, 18, 12, 13, 17, 7, 18, 52, 17, 16, 15, 5, 23, 11, 13, 12, 9, 9, 5, 8, 28, 22, 35, 45, 48, 43, 13, 31, 7, 10, 10, 9, 8, 18, 19, 2, 29, 176, 7, 8, 9, 4, 8, 5, 6, 5, 6, 8, 8, 3, 18, 3, 3, 21, 26, 9, 8, 24, 13, 10, 7, 12, 15, 21, 10, 20, 14, 9, 6],
  pro: [33, 22, 35, 27, 23, 35, 27, 36, 18, 32, 31, 28, 25, 35, 33, 33, 28, 24, 29, 30, 31, 29, 35, 34, 28, 28, 27, 28, 27, 33, 31],
  ecc: [18, 26, 22, 16, 20, 12, 29, 17, 18, 20, 10, 14],
  sng: [17, 17, 11, 16, 16, 13, 13, 14],
  isa: [31, 22, 26, 6, 30, 13, 25, 22, 21, 34, 16, 6, 22, 32, 9, 14, 14, 7, 25, 6, 17, 25, 18, 23, 12, 21, 13, 29, 24, 33, 9, 20, 24, 17, 10, 22, 38, 22, 8, 31, 29, 25, 28, 28, 25, 13, 15, 22, 26, 11, 23, 15, 12, 17, 13, 12, 21, 14, 21, 22, 11, 12, 19, 12, 25, 24],
  jer: [19, 37, 25, 31, 31, 30, 34, 22, 26, 25, 23, 17, 27, 22, 21, 21, 27, 23, 15, 18, 14, 30, 40, 10, 38, 24, 22, 17, 32, 24, 40, 44, 26, 22, 19, 32, 21, 28, 18, 16, 18, 22, 13, 30, 5, 28, 7, 47, 39, 46, 64, 34],
  lam: [22, 22, 66, 22, 22],
  ezk: [28, 10, 27, 17, 17, 14, 27, 18, 11, 22, 25, 28, 23, 23, 8, 63, 24, 32, 14, 49, 32, 31, 49, 27, 17, 21, 36, 26, 21, 26, 18, 32, 33, 31, 15, 38, 28, 23, 29, 49, 26, 20, 27, 31, 25, 24, 23, 35],
  dan: [21, 49, 30, 37, 31, 28, 28, 27, 27, 21, 45, 13],
  hos: [11, 23, 5, 19, 15, 11, 16, 14, 17, 15, 12, 14, 16, 9],
  jol: [20, 32, 21],
  amo: [15, 16, 15, 13, 27, 14, 17, 14, 15],
  oba: [21],
  jon: [17, 10, 10, 11],
  mic: [16, 13, 12, 13, 15, 16, 20],
  nam: [15, 13, 19],
  hab: [17, 20, 19],
  zep: [18, 15, 20],
  hag: [15, 23],
  zec: [21, 13, 10, 14, 11, 15, 14, 23, 17, 12, 17, 14, 9, 21],
  mal: [14, 17, 18, 6],
  mat: [25, 23, 17, 25, 48, 34, 29, 34, 38, 42, 30, 50, 58, 36, 39, 28, 27, 35, 30, 34, 46, 46, 39, 51, 46, 75, 66, 20],
  mrk: [45, 28, 35, 41, 43, 56, 37, 38, 50, 52, 33, 44, 37, 72, 47, 20],
  luk: [80, 52, 38, 44, 39, 49, 50, 56, 62, 42, 54, 59, 35, 35, 32, 31, 37, 43, 48, 47, 38, 71, 56, 53],
  jhn: [51, 25, 36, 54, 47, 71, 53, 59, 41, 42, 57, 50, 38, 31, 27, 33, 26, 40, 42, 31, 25],
  act: [26, 47, 26, 37, 42, 15, 60, 40, 43, 48, 30, 25, 52, 28, 41, 40, 34, 28, 41, 38, 40, 30, 35, 27, 27, 32, 44, 31],
  rom: [32, 29, 31, 25, 21, 23, 25, 39, 33, 21, 36, 21, 14, 23, 33, 27],
  "1co": [31, 16, 23, 21, 13, 20, 40, 13, 27, 33, 34, 31, 13, 40, 58, 24],
  "2co": [24, 17, 18, 18, 21, 18, 16, 24, 15, 18, 33, 21, 14],
  gal: [24, 21, 29, 31, 26, 18],
  eph: [23, 22, 21, 32, 33, 24],
  php: [30, 30, 21, 23],
  col: [29, 23, 25, 18],
  "1th": [10, 20, 13, 18, 28],
  "2th": [12, 17, 18],
  "1ti": [20, 15, 16, 16, 25, 21],
  "2ti": [18, 26, 17, 22],
  tit: [16, 15, 15],
  phm: [25],
  heb: [14, 18, 19, 16, 14, 20, 28, 13, 28, 39, 40, 29, 25],
  jas: [27, 26, 18, 17, 20],
  "1pe": [25, 25, 22, 19, 14],
  "2pe": [21, 22, 18],
  "1jn": [10, 29, 24, 21, 21],
  "2jn": [13],
  "3jn": [14],
  jud: [25],
  rev: [20, 29, 22, 11, 14, 17, 17, 13, 21, 11, 19, 17, 18, 20, 8, 21, 18, 24, 21, 15, 27, 21],
};

export function getChapterVerseCount(bookId, chapter) {
  const counts = VERSE_COUNTS[bookId];
  if (!counts) return 0;
  return counts[chapter - 1] || 0;
}

// (The old BibleNLP/ebible corpus path — fetchNPIULB/getVerseLineIndex — was removed:
// it was never called, and the NPIULB translation is served by the chaptered
// helloao API (npi_ulb) instead.)

// ─── Public: get audio URL for any translation ────────────────────────────────
export async function getAudioUrl(bookId, chapter, translationId) {
  // Check offline audio cache first
  const offlineKey = `${translationId}:${bookId}:${chapter}`;
  const offlineUrl = await idbGetAudioObjectUrl(offlineKey);
  if (offlineUrl) return offlineUrl;

  const src = HELLOAO_AUDIO_SOURCES[translationId];
  if (!src) return null; // NNRV and every other translation: no audio available
  const links = await getHelloaoAudioLinks(bookId, chapter, src.apiId);
  if (links) {
    const url = links[src.prefer] || Object.values(links)[0];
    if (url) return url;
  }
  // BSB keeps a direct, verified fallback URL if the chapter fetch failed.
  if (translationId === "BSB") return getBSBAudioUrl(bookId, chapter);
  return null;
}

// ─── Main fetch entry point ───────────────────────────────────────────────────
export async function getChapterVerses(bookId, chapter, translationId) {
  const cacheKey = `${translationId}:${bookId}:${chapter}`;
  if (chapterCache.has(cacheKey)) return chapterCache.get(cacheKey);

  // Check IndexedDB offline cache first
  const offlineData = await idbGet(IDB_TEXT, cacheKey);
  if (offlineData && offlineData.length > 0) {
    chapterCache.set(cacheKey, offlineData);
    return offlineData;
  }

  let verses = [];

  // Try up to 2 times to handle transient API failures
  for (let attempt = 0; attempt < 2 && verses.length === 0; attempt++) {
    if (translationId === "NNRV") {
      verses = await fetchNNRV(bookId, chapter);
    } else if (HELLOAO_TRANSLATIONS[translationId]) {
      verses = await fetchHelloao(bookId, chapter, translationId);
    } else if (BIBLE_API_TRANSLATIONS[translationId]) {
      verses = await fetchBibleApi(bookId, chapter, translationId);
    }
    if (verses.length === 0 && attempt === 0) {
      await new Promise((r) => setTimeout(r, 300));
    }
  }

  if (verses.length > 0) {
    chapterCache.set(cacheKey, verses);
    idbSet(IDB_TEXT, cacheKey, verses); // opportunistic cache
  }
  return verses;
}

// ─── Full-text search ─────────────────────────────────────────────────────────
// Chapters are fetched in small parallel batches so a full-Bible search takes
// seconds-to-a-minute instead of many sequential minutes, and results stream
// back progressively through onResults. Pass a token (from createSearchToken)
// and call cancelSearch(token) to stop early.
export function createSearchToken() {
  return { cancelled: false };
}

export function cancelSearch(token) {
  if (token) token.cancelled = true;
}

export async function searchTranslation(translationId, query, bookList, maxResults = 50, opts = {}) {
  const q = query.toLowerCase().trim();
  if (!q) return [];
  const { token = null, onResults = null } = opts;
  const results = [];

  // Flatten the chapter list, then fetch in parallel batches.
  const chapters = [];
  for (const book of bookList) {
    for (let ch = 1; ch <= book.chapters; ch++) chapters.push({ book, ch });
  }
  const BATCH = 6;

  for (let i = 0; i < chapters.length; i += BATCH) {
    if (token?.cancelled || results.length >= maxResults) break;
    const batch = chapters.slice(i, i + BATCH);
    const fetched = await Promise.all(
      batch.map(({ book, ch }) => getChapterVerses(book.id, ch, translationId))
    );
    for (let b = 0; b < batch.length; b++) {
      const { book, ch } = batch[b];
      const verses = fetched[b] || [];
      for (const v of verses) {
        if (v.text.toLowerCase().includes(q)) {
          results.push({ bookId: book.id, bookName: book.name, chapter: ch, verse: v.verse, text: v.text, translation: translationId });
          if (results.length >= maxResults) break;
        }
      }
      if (results.length >= maxResults) break;
    }
    if (results.length > 0) onResults?.([...results]);
  }
  return results;
}

// ─── Fetch single verse ───────────────────────────────────────────────────────
export async function getSingleVerse(bookId, chapter, verse, translationId) {
  const verses = await getChapterVerses(bookId, chapter, translationId);
  return verses.find((v) => v.verse === verse) || null;
}

// ─── Offline download helpers (used by SettingsMenu) ─────────────────────────
// Downloads run with small parallel batches and can be cancelled per
// translation via cancelOfflineDownload(translationId) (the Settings screen
// cancels everything when it closes).
const activeDownloads = new Map(); // translationId -> { cancelled }

export function cancelOfflineDownload(translationId) {
  const handle = activeDownloads.get(translationId);
  if (handle) handle.cancelled = true;
}

export function cancelAllOfflineDownloads() {
  for (const handle of activeDownloads.values()) handle.cancelled = true;
}

export async function downloadTranslationForOffline(translationId, onProgress) {
  const { ALL_BOOKS } = await import("./bibleData.js");
  const handle = { cancelled: false };
  activeDownloads.set(translationId, handle);

  const chapters = [];
  for (const book of ALL_BOOKS) {
    for (let ch = 1; ch <= book.chapters; ch++) chapters.push({ book, ch });
  }
  const total = chapters.length;
  let done = 0;
  const BATCH = 6;

  try {
    for (let i = 0; i < chapters.length && !handle.cancelled; i += BATCH) {
      const batch = chapters.slice(i, i + BATCH);
      await Promise.all(batch.map(async ({ book, ch }) => {
        const key = `${translationId}:${book.id}:${ch}`;
        const existing = await idbGet(IDB_TEXT, key);
        if (!existing && !handle.cancelled) {
          const verses = await getChapterVerses(book.id, ch, translationId);
          if (verses.length > 0) await idbSet(IDB_TEXT, key, verses);
        }
        done++;
        onProgress?.(done, total);
      }));
    }
  } finally {
    activeDownloads.delete(translationId);
  }
  return !handle.cancelled;
}

export async function downloadAudioForOffline(translationId, onProgress) {
  const { ALL_BOOKS } = await import("./bibleData.js");
  const handle = { cancelled: false };
  activeDownloads.set(translationId, handle);

  const chapters = [];
  for (const book of ALL_BOOKS) {
    for (let ch = 1; ch <= book.chapters; ch++) chapters.push({ book, ch });
  }
  const total = chapters.length;
  let done = 0;
  const BATCH = 4;

  try {
    for (let i = 0; i < chapters.length && !handle.cancelled; i += BATCH) {
      const batch = chapters.slice(i, i + BATCH);
      await Promise.all(batch.map(async ({ book, ch }) => {
        const key = `${translationId}:${book.id}:${ch}`;
        const existing = await idbGet(IDB_AUDIO, key);
        if (!existing && !handle.cancelled) {
          const url = await getAudioUrl(book.id, ch, translationId);
          if (url && !url.startsWith("blob:")) {
            try {
              const res = await fetch(url);
              if (res.ok) {
                const blob = await res.blob();
                await idbSet(IDB_AUDIO, key, blob);
              }
            } catch (_) { /* skip chapter audio */ }
          }
        }
        done++;
        onProgress?.(done, total);
      }));
    }
  } finally {
    activeDownloads.delete(translationId);
  }
  return !handle.cancelled;
}