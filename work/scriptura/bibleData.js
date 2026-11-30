// Bible book data — 66 books, Old + New Testament
export const BIBLE_BOOKS = {
  old_testament: [
    { id: "gen", name: "Genesis", nepali: "उत्पत्ति", chapters: 50 },
    { id: "exo", name: "Exodus", nepali: "प्रस्थान", chapters: 40 },
    { id: "lev", name: "Leviticus", nepali: "लेवीय", chapters: 27 },
    { id: "num", name: "Numbers", nepali: "गन्ती", chapters: 36 },
    { id: "deu", name: "Deuteronomy", nepali: "व्यवस्था", chapters: 34 },
    { id: "jos", name: "Joshua", nepali: "यहोशू", chapters: 24 },
    { id: "jdg", name: "Judges", nepali: "न्यायकर्ता", chapters: 21 },
    { id: "rut", name: "Ruth", nepali: "रूथ", chapters: 4 },
    { id: "1sa", name: "1 Samuel", nepali: "१ शमूएल", chapters: 31 },
    { id: "2sa", name: "2 Samuel", nepali: "२ शमूएल", chapters: 24 },
    { id: "1ki", name: "1 Kings", nepali: "१ राजा", chapters: 22 },
    { id: "2ki", name: "2 Kings", nepali: "२ राजा", chapters: 25 },
    { id: "1ch", name: "1 Chronicles", nepali: "१ इतिहास", chapters: 29 },
    { id: "2ch", name: "2 Chronicles", nepali: "२ इतिहास", chapters: 36 },
    { id: "ezr", name: "Ezra", nepali: "एज्रा", chapters: 10 },
    { id: "neh", name: "Nehemiah", nepali: "नहेम्याह", chapters: 13 },
    { id: "est", name: "Esther", nepali: "एस्तर", chapters: 10 },
    { id: "job", name: "Job", nepali: "अय्यूब", chapters: 42 },
    { id: "psa", name: "Psalms", nepali: "भजनसंग्रह", chapters: 150 },
    { id: "pro", name: "Proverbs", nepali: "हितोपदेश", chapters: 31 },
    { id: "ecc", name: "Ecclesiastes", nepali: "उपदेशक", chapters: 12 },
    { id: "sng", name: "Song of Solomon", nepali: "श्रेष्ठगीत", chapters: 8 },
    { id: "isa", name: "Isaiah", nepali: "यशैया", chapters: 66 },
    { id: "jer", name: "Jeremiah", nepali: "यर्मिया", chapters: 52 },
    { id: "lam", name: "Lamentations", nepali: "विलाप", chapters: 5 },
    { id: "ezk", name: "Ezekiel", nepali: "इजकिएल", chapters: 48 },
    { id: "dan", name: "Daniel", nepali: "दानिएल", chapters: 12 },
    { id: "hos", name: "Hosea", nepali: "होशे", chapters: 14 },
    { id: "jol", name: "Joel", nepali: "योएल", chapters: 3 },
    { id: "amo", name: "Amos", nepali: "आमोस", chapters: 9 },
    { id: "oba", name: "Obadiah", nepali: "ओबदिया", chapters: 1 },
    { id: "jon", name: "Jonah", nepali: "योना", chapters: 4 },
    { id: "mic", name: "Micah", nepali: "मीका", chapters: 7 },
    { id: "nam", name: "Nahum", nepali: "नहूम", chapters: 3 },
    { id: "hab", name: "Habakkuk", nepali: "हबकूक", chapters: 3 },
    { id: "zep", name: "Zephaniah", nepali: "सपन्याह", chapters: 3 },
    { id: "hag", name: "Haggai", nepali: "हाग्गै", chapters: 2 },
    { id: "zec", name: "Zechariah", nepali: "जकरिया", chapters: 14 },
    { id: "mal", name: "Malachi", nepali: "मलाकी", chapters: 4 },
  ],
  new_testament: [
    { id: "mat", name: "Matthew", nepali: "मत्ती", chapters: 28 },
    { id: "mrk", name: "Mark", nepali: "मर्कूस", chapters: 16 },
    { id: "luk", name: "Luke", nepali: "लूका", chapters: 24 },
    { id: "jhn", name: "John", nepali: "यूहन्ना", chapters: 21 },
    { id: "act", name: "Acts", nepali: "प्रेरित", chapters: 28 },
    { id: "rom", name: "Romans", nepali: "रोमी", chapters: 16 },
    { id: "1co", name: "1 Corinthians", nepali: "१ कोरिन्थी", chapters: 16 },
    { id: "2co", name: "2 Corinthians", nepali: "२ कोरिन्थी", chapters: 13 },
    { id: "gal", name: "Galatians", nepali: "गलाती", chapters: 6 },
    { id: "eph", name: "Ephesians", nepali: "एफिसी", chapters: 6 },
    { id: "php", name: "Philippians", nepali: "फिलिप्पी", chapters: 4 },
    { id: "col", name: "Colossians", nepali: "कलस्सी", chapters: 4 },
    { id: "1th", name: "1 Thessalonians", nepali: "१ थिस्सलोनिकी", chapters: 5 },
    { id: "2th", name: "2 Thessalonians", nepali: "२ थिस्सलोनिकी", chapters: 3 },
    { id: "1ti", name: "1 Timothy", nepali: "१ तिमोथी", chapters: 6 },
    { id: "2ti", name: "2 Timothy", nepali: "२ तिमोथी", chapters: 4 },
    { id: "tit", name: "Titus", nepali: "तीतस", chapters: 3 },
    { id: "phm", name: "Philemon", nepali: "फिलेमोन", chapters: 1 },
    { id: "heb", name: "Hebrews", nepali: "हिब्रू", chapters: 13 },
    { id: "jas", name: "James", nepali: "याकूब", chapters: 5 },
    { id: "1pe", name: "1 Peter", nepali: "१ पत्रुस", chapters: 5 },
    { id: "2pe", name: "2 Peter", nepali: "२ पत्रुस", chapters: 3 },
    { id: "1jn", name: "1 John", nepali: "१ यूहन्ना", chapters: 5 },
    { id: "2jn", name: "2 John", nepali: "२ यूहन्ना", chapters: 1 },
    { id: "3jn", name: "3 John", nepali: "३ यूहन्ना", chapters: 1 },
    { id: "jud", name: "Jude", nepali: "यहूदा", chapters: 1 },
    { id: "rev", name: "Revelation", nepali: "प्रकाश", chapters: 22 },
  ],
};

export const ALL_BOOKS = [
  ...BIBLE_BOOKS.old_testament,
  ...BIBLE_BOOKS.new_testament,
];

// ─── Translations ─────────────────────────────────────────────────────────────
// Each entry keeps the translation's original name (`fullName`) alongside its
// short abbreviation (`name`) — e.g. KJV = King James Version, YLT = Young's
// Literal Translation. English entries are sorted A→Z by id; Nepali by id.
// hasAudio reflects verified audio availability (helloao chapter audio links).
export const TRANSLATIONS = [
  // ── English (sorted A→Z) ──
  { id: "ASV",  name: "ASV",  fullName: "American Standard Version (1901)",        language: "en", source: "apibible",  hasAudio: false },
  { id: "BBE",  name: "BBE",  fullName: "Bible in Basic English",                  language: "en", source: "helloao",   hasAudio: false },
  { id: "BSB",  name: "BSB",  fullName: "Berean Standard Bible",                   language: "en", source: "helloao",   hasAudio: true  },
  { id: "DBY",  name: "DBY",  fullName: "Darby Translation (1890)",                language: "en", source: "apibible",  hasAudio: false },
  { id: "DRA",  name: "DRA",  fullName: "Douay-Rheims Bible (1899 American Ed.)",  language: "en", source: "helloao",   hasAudio: false },
  { id: "GNV",  name: "GNV",  fullName: "Geneva Bible (1599)",                     language: "en", source: "helloao",   hasAudio: false },
  { id: "KJV",  name: "KJV",  fullName: "King James Version",                      language: "en", source: "apibible",  hasAudio: true  },
  { id: "LEB",  name: "LEB",  fullName: "Lexham English Bible",                    language: "en", source: "helloao",   hasAudio: false },
  { id: "LSV",  name: "LSV",  fullName: "Literal Standard Version",                language: "en", source: "helloao",   hasAudio: false },
  { id: "NET",  name: "NET",  fullName: "NET Bible",                               language: "en", source: "helloao",   hasAudio: false },
  { id: "RV",   name: "RV",   fullName: "Revised Version (1881–1885)",             language: "en", source: "helloao",   hasAudio: false },
  { id: "WEB",  name: "WEB",  fullName: "World English Bible",                     language: "en", source: "helloao",   hasAudio: false },
  { id: "YLT",  name: "YLT",  fullName: "Young's Literal Translation (1898)",      language: "en", source: "helloao",   hasAudio: false },
  // ── Nepali ──
  { id: "NNRV",   name: "NNRV", fullName: "नेपाली नयाँ संशोधित संस्करण",                          language: "ne", source: "godlytalias", hasAudio: false },
  { id: "NPNCB",  name: "NCB",  fullName: "Biblica® नेपाली समकालीन सर्वसुलभ संस्करण (Nepali Contemporary Bible)", language: "ne", source: "helloao", hasAudio: false },
  { id: "NPIULB", name: "NPB",  fullName: "पवित्र बाइबल (Nepali Bible / ULB)",                 language: "ne", source: "helloao",   hasAudio: false },
];

export function getBookById(bookId) {
  return ALL_BOOKS.find((b) => b.id === bookId);
}

// Parse a verse reference like "John 3:16", "Ps 23:1" etc.
export function parseVerseReference(text) {
  const normalized = text.trim();
  const match = normalized.match(/^(.+?)\s+(\d+):(\d+)$/);
  if (!match) return null;
  const bookQuery = match[1].toLowerCase().trim();
  const chapter = parseInt(match[2]);
  const verse = parseInt(match[3]);
  const book = ALL_BOOKS.find(
    (b) =>
      b.name.toLowerCase().startsWith(bookQuery) ||
      b.name.toLowerCase() === bookQuery ||
      b.id === bookQuery ||
      b.nepali.includes(bookQuery)
  );
  if (!book) return null;
  return { book, chapter, verse };
}