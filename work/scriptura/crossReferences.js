// ─── Cross Reference Data ──────────────────────────────────────────────────────
// Format: "bookId.chapter.verse" → [{ bookId, chapter, verseStart, verseEnd?, label }]
// Labels use English book abbreviations for compactness

const CROSS_REFS = {
  // Genesis 1:1
  "gen.1.1": [
    { bookId: "jhn", chapter: 1, verseStart: 1, label: "John 1:1" },
    { bookId: "heb", chapter: 11, verseStart: 3, label: "Heb 11:3" },
    { bookId: "psa", chapter: 33, verseStart: 6, label: "Ps 33:6" },
    { bookId: "pro", chapter: 8, verseStart: 22, label: "Pro 8:22" },
  ],
  "gen.1.26": [
    { bookId: "gen", chapter: 1, verseStart: 27, label: "Gen 1:27" },
    { bookId: "col", chapter: 1, verseStart: 16, label: "Col 1:16" },
    { bookId: "psa", chapter: 8, verseStart: 5, label: "Ps 8:5" },
  ],
  "gen.2.24": [
    { bookId: "mat", chapter: 19, verseStart: 5, label: "Matt 19:5" },
    { bookId: "eph", chapter: 5, verseStart: 31, label: "Eph 5:31" },
    { bookId: "mrk", chapter: 10, verseStart: 7, label: "Mark 10:7" },
  ],
  // Psalm 23
  "psa.23.1": [
    { bookId: "jhn", chapter: 10, verseStart: 11, label: "John 10:11" },
    { bookId: "isa", chapter: 40, verseStart: 11, label: "Isa 40:11" },
    { bookId: "rev", chapter: 7, verseStart: 17, label: "Rev 7:17" },
  ],
  "psa.23.4": [
    { bookId: "isa", chapter: 43, verseStart: 2, label: "Isa 43:2" },
    { bookId: "rom", chapter: 8, verseStart: 38, label: "Rom 8:38" },
  ],
  // Psalm 119:105
  "psa.119.105": [
    { bookId: "pro", chapter: 6, verseStart: 23, label: "Pro 6:23" },
    { bookId: "psa", chapter: 19, verseStart: 8, label: "Ps 19:8" },
    { bookId: "2pe", chapter: 1, verseStart: 19, label: "2 Pet 1:19" },
  ],
  // John 1:1
  "jhn.1.1": [
    { bookId: "gen", chapter: 1, verseStart: 1, label: "Gen 1:1" },
    { bookId: "col", chapter: 1, verseStart: 16, label: "Col 1:16" },
    { bookId: "heb", chapter: 1, verseStart: 1, label: "Heb 1:1-3" },
    { bookId: "rev", chapter: 19, verseStart: 13, label: "Rev 19:13" },
  ],
  "jhn.1.14": [
    { bookId: "php", chapter: 2, verseStart: 7, label: "Phil 2:7" },
    { bookId: "col", chapter: 1, verseStart: 19, label: "Col 1:19" },
    { bookId: "isa", chapter: 7, verseStart: 14, label: "Isa 7:14" },
  ],
  // John 3:16
  "jhn.3.16": [
    { bookId: "rom", chapter: 5, verseStart: 8, label: "Rom 5:8" },
    { bookId: "1jn", chapter: 4, verseStart: 9, label: "1 John 4:9" },
    { bookId: "jhn", chapter: 3, verseStart: 36, label: "John 3:36" },
    { bookId: "act", chapter: 16, verseStart: 31, label: "Acts 16:31" },
    { bookId: "eph", chapter: 2, verseStart: 8, label: "Eph 2:8" },
  ],
  "jhn.3.17": [
    { bookId: "luk", chapter: 9, verseStart: 56, label: "Luke 9:56" },
    { bookId: "jhn", chapter: 12, verseStart: 47, label: "John 12:47" },
  ],
  "jhn.14.6": [
    { bookId: "act", chapter: 4, verseStart: 12, label: "Acts 4:12" },
    { bookId: "jhn", chapter: 11, verseStart: 25, label: "John 11:25" },
    { bookId: "heb", chapter: 10, verseStart: 19, label: "Heb 10:19" },
  ],
  // Romans 3:23
  "rom.3.23": [
    { bookId: "rom", chapter: 3, verseStart: 10, label: "Rom 3:10" },
    { bookId: "psa", chapter: 14, verseStart: 3, label: "Ps 14:3" },
    { bookId: "isa", chapter: 64, verseStart: 6, label: "Isa 64:6" },
  ],
  "rom.5.8": [
    { bookId: "jhn", chapter: 3, verseStart: 16, label: "John 3:16" },
    { bookId: "1jn", chapter: 4, verseStart: 10, label: "1 John 4:10" },
    { bookId: "tit", chapter: 3, verseStart: 4, label: "Tit 3:4" },
  ],
  "rom.6.23": [
    { bookId: "gen", chapter: 2, verseStart: 17, label: "Gen 2:17" },
    { bookId: "jhn", chapter: 3, verseStart: 36, label: "John 3:36" },
    { bookId: "eph", chapter: 2, verseStart: 8, label: "Eph 2:8-9" },
  ],
  "rom.8.28": [
    { bookId: "gen", chapter: 50, verseStart: 20, label: "Gen 50:20" },
    { bookId: "php", chapter: 4, verseStart: 6, label: "Phil 4:6" },
    { bookId: "isa", chapter: 46, verseStart: 10, label: "Isa 46:10" },
  ],
  "rom.8.38": [
    { bookId: "psa", chapter: 23, verseStart: 4, label: "Ps 23:4" },
    { bookId: "psa", chapter: 139, verseStart: 7, label: "Ps 139:7" },
    { bookId: "mat", chapter: 28, verseStart: 20, label: "Matt 28:20" },
  ],
  // Matthew 5:3-12 (Beatitudes)
  "mat.5.3": [
    { bookId: "luk", chapter: 6, verseStart: 20, label: "Luke 6:20" },
    { bookId: "isa", chapter: 57, verseStart: 15, label: "Isa 57:15" },
    { bookId: "psa", chapter: 34, verseStart: 18, label: "Ps 34:18" },
  ],
  "mat.5.8": [
    { bookId: "psa", chapter: 24, verseStart: 4, label: "Ps 24:4" },
    { bookId: "heb", chapter: 12, verseStart: 14, label: "Heb 12:14" },
    { bookId: "1jn", chapter: 3, verseStart: 2, label: "1 John 3:2" },
  ],
  // Philippians 4
  "php.4.6": [
    { bookId: "mat", chapter: 6, verseStart: 25, label: "Matt 6:25" },
    { bookId: "1pe", chapter: 5, verseStart: 7, label: "1 Pet 5:7" },
    { bookId: "psa", chapter: 55, verseStart: 22, label: "Ps 55:22" },
  ],
  "php.4.7": [
    { bookId: "jhn", chapter: 14, verseStart: 27, label: "John 14:27" },
    { bookId: "isa", chapter: 26, verseStart: 3, label: "Isa 26:3" },
  ],
  "php.4.13": [
    { bookId: "2co", chapter: 12, verseStart: 9, label: "2 Cor 12:9" },
    { bookId: "jhn", chapter: 15, verseStart: 5, label: "John 15:5" },
    { bookId: "eph", chapter: 6, verseStart: 10, label: "Eph 6:10" },
  ],
  // Isaiah 40
  "isa.40.31": [
    { bookId: "psa", chapter: 27, verseStart: 14, label: "Ps 27:14" },
    { bookId: "heb", chapter: 12, verseStart: 1, label: "Heb 12:1" },
    { bookId: "2co", chapter: 4, verseStart: 16, label: "2 Cor 4:16" },
  ],
  // Proverbs 3
  "pro.3.5": [
    { bookId: "psa", chapter: 37, verseStart: 5, label: "Ps 37:5" },
    { bookId: "mat", chapter: 6, verseStart: 33, label: "Matt 6:33" },
    { bookId: "isa", chapter: 26, verseStart: 3, label: "Isa 26:3" },
  ],
  "pro.3.6": [
    { bookId: "psa", chapter: 32, verseStart: 8, label: "Ps 32:8" },
    { bookId: "isa", chapter: 30, verseStart: 21, label: "Isa 30:21" },
  ],
  // Ephesians 2:8-9
  "eph.2.8": [
    { bookId: "rom", chapter: 6, verseStart: 23, label: "Rom 6:23" },
    { bookId: "tit", chapter: 3, verseStart: 5, label: "Tit 3:5" },
    { bookId: "jhn", chapter: 3, verseStart: 16, label: "John 3:16" },
  ],
  // 1 Corinthians 13
  "1co.13.4": [
    { bookId: "col", chapter: 3, verseStart: 14, label: "Col 3:14" },
    { bookId: "1jn", chapter: 4, verseStart: 8, label: "1 John 4:8" },
    { bookId: "rom", chapter: 13, verseStart: 10, label: "Rom 13:10" },
  ],
  "1co.13.13": [
    { bookId: "gal", chapter: 5, verseStart: 22, label: "Gal 5:22" },
    { bookId: "1th", chapter: 1, verseStart: 3, label: "1 Thes 1:3" },
    { bookId: "heb", chapter: 11, verseStart: 1, label: "Heb 11:1" },
  ],
  // Galatians 5:22-23 (Fruit of the Spirit)
  "gal.5.22": [
    { bookId: "eph", chapter: 5, verseStart: 9, label: "Eph 5:9" },
    { bookId: "col", chapter: 3, verseStart: 12, label: "Col 3:12" },
    { bookId: "2pe", chapter: 1, verseStart: 5, label: "2 Pet 1:5" },
  ],
  // Revelation 21
  "rev.21.1": [
    { bookId: "isa", chapter: 65, verseStart: 17, label: "Isa 65:17" },
    { bookId: "2pe", chapter: 3, verseStart: 13, label: "2 Pet 3:13" },
    { bookId: "gen", chapter: 1, verseStart: 1, label: "Gen 1:1" },
  ],
  "rev.21.4": [
    { bookId: "isa", chapter: 25, verseStart: 8, label: "Isa 25:8" },
    { bookId: "psa", chapter: 23, verseStart: 4, label: "Ps 23:4" },
    { bookId: "jhn", chapter: 11, verseStart: 25, label: "John 11:25" },
  ],
  // John 10
  "jhn.10.11": [
    { bookId: "psa", chapter: 23, verseStart: 1, label: "Ps 23:1" },
    { bookId: "isa", chapter: 40, verseStart: 11, label: "Isa 40:11" },
    { bookId: "heb", chapter: 13, verseStart: 20, label: "Heb 13:20" },
  ],
  // Acts 16:31
  "act.16.31": [
    { bookId: "jhn", chapter: 3, verseStart: 16, label: "John 3:16" },
    { bookId: "rom", chapter: 10, verseStart: 9, label: "Rom 10:9" },
    { bookId: "eph", chapter: 2, verseStart: 8, label: "Eph 2:8" },
  ],
  // Hebrews 11:1
  "heb.11.1": [
    { bookId: "rom", chapter: 8, verseStart: 24, label: "Rom 8:24" },
    { bookId: "2co", chapter: 4, verseStart: 18, label: "2 Cor 4:18" },
    { bookId: "1pe", chapter: 1, verseStart: 8, label: "1 Pet 1:8" },
  ],
  // 2 Timothy 3:16
  "2ti.3.16": [
    { bookId: "rom", chapter: 15, verseStart: 4, label: "Rom 15:4" },
    { bookId: "psa", chapter: 119, verseStart: 105, label: "Ps 119:105" },
    { bookId: "heb", chapter: 4, verseStart: 12, label: "Heb 4:12" },
  ],
  // 1 Peter 5:7
  "1pe.5.7": [
    { bookId: "psa", chapter: 55, verseStart: 22, label: "Ps 55:22" },
    { bookId: "php", chapter: 4, verseStart: 6, label: "Phil 4:6" },
    { bookId: "mat", chapter: 11, verseStart: 28, label: "Matt 11:28" },
  ],
  // Matthew 28:19-20
  "mat.28.19": [
    { bookId: "mrk", chapter: 16, verseStart: 15, label: "Mark 16:15" },
    { bookId: "luk", chapter: 24, verseStart: 47, label: "Luke 24:47" },
    { bookId: "act", chapter: 1, verseStart: 8, label: "Acts 1:8" },
  ],
  "mat.28.20": [
    { bookId: "jhn", chapter: 14, verseStart: 16, label: "John 14:16" },
    { bookId: "heb", chapter: 13, verseStart: 5, label: "Heb 13:5" },
  ],
  // Isaiah 53
  "isa.53.5": [
    { bookId: "1pe", chapter: 2, verseStart: 24, label: "1 Pet 2:24" },
    { bookId: "rom", chapter: 5, verseStart: 8, label: "Rom 5:8" },
    { bookId: "2co", chapter: 5, verseStart: 21, label: "2 Cor 5:21" },
  ],
  "isa.53.6": [
    { bookId: "rom", chapter: 3, verseStart: 23, label: "Rom 3:23" },
    { bookId: "jhn", chapter: 1, verseStart: 29, label: "John 1:29" },
    { bookId: "1pe", chapter: 2, verseStart: 25, label: "1 Pet 2:25" },
  ],
};

/**
 * Get cross references for a specific verse.
 * @param {string} bookId - e.g. "jhn"
 * @param {number} chapter
 * @param {number} verse
 * @returns {Array} cross-reference objects with { bookId, chapter, verseStart, label }
 */
export function getCrossReferences(bookId, chapter, verse) {
  const key = `${bookId}.${chapter}.${verse}`;
  return CROSS_REFS[key] || [];
}