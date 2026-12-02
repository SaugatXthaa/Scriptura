#!/usr/bin/env python3
"""
Convert the Nepali Christian Songs full export into app-ready data files.

Input : scripts/songs_extract/nepali_christian_songs/all_songs_full.json
Output: work/scriptura/public/songs/index.json          (slim list of all songs)
        work/scriptura/public/songs/lyrics-<book>.json  (render-ready chord rows)
        download/scriptura-web/songs/...                (same set for the web version)

Line format in lyrics files: [text, [[utf16CharPos, chord], ...]]
Chord char positions are converted from Python code points to UTF-16 code
units so JavaScript can slice strings directly.
"""
import json
import os
import shutil

SRC = "/home/z/my-project/scripts/songs_extract/nepali_christian_songs/all_songs_full.json"
OUT_DIRS = [
    "/home/z/my-project/work/scriptura/public/songs",
    "/home/z/my-project/download/scriptura-web/songs",
]

BOOK_FILES = {
    "bhajan": "lyrics-bhajan.json",
    "chorus": "lyrics-chorus.json",
    "kids": "lyrics-kids.json",
    "songs": "lyrics-songs.json",
}


def utf16_len(s: str) -> int:
    return len(s.encode("utf-16-le")) // 2


def convert_line(line):
    """{"t": text, "c": [[cpPos, chord], ...]} -> [text, [[u16pos, chord], ...]]"""
    text = line.get("t", "")
    chords = []
    for pos, chord in line.get("c") or []:
        # Drop serialization junk injected by the source app's own data bug
        # (e.g. "object Object"); keep every real token verbatim.
        if "object" in str(chord).lower():
            continue
        u16 = utf16_len(text[:pos])
        chords.append([u16, chord])
    chords.sort(key=lambda x: x[0])
    return [text, chords]


def main():
    with open(SRC, encoding="utf-8") as f:
        songs = json.load(f)

    print(f"Loaded {len(songs)} songs")

    index = []
    lyrics_by_book = {b: {} for b in BOOK_FILES}

    for s in songs:
        book = s.get("book") or "songs"
        title = " ".join(str(s.get("name") or "Untitled").split())  # strip stray \r/\n/spaces
        entry = {
            "id": s.get("id"),
            "t": title,
            "n": s.get("songNumber"),
            "b": book,
            "a": [" ".join(str(a).split()) for a in (s.get("artistNames") or [])],
            "k": s.get("mainChords"),
            "bt": s.get("beat"),
        }
        v = s.get("videoUrl")
        au = s.get("audioUrl")
        if v:
            entry["v"] = v
        if au:
            entry["au"] = au

        # chordsUsed may also carry the source app's "object Object" junk
        chords_used = [c for c in (s.get("chordsUsed") or []) if "object" not in str(c).lower()]
        entry["c"] = chords_used

        lyr = s.get("lyrics") or {}
        ne_lines = (lyr.get("nepali") or {}).get("lines") or []
        ro_lines = (lyr.get("roman") or {}).get("lines") or []
        if ne_lines:
            entry["ne"] = 1
        if ro_lines:
            entry["ro"] = 1

        index.append(entry)

        if ne_lines or ro_lines:
            lyrics_by_book[book][entry["id"]] = {
                "ne": [convert_line(l) for l in ne_lines],
                "ro": [convert_line(l) for l in ro_lines],
            }

    total = 0
    for out_dir in OUT_DIRS:
        os.makedirs(out_dir, exist_ok=True)
        with open(os.path.join(out_dir, "index.json"), "w", encoding="utf-8") as f:
            json.dump(index, f, ensure_ascii=False, separators=(",", ":"))
        for book, fname in BOOK_FILES.items():
            with open(os.path.join(out_dir, fname), "w", encoding="utf-8") as f:
                json.dump(lyrics_by_book[book], f, ensure_ascii=False, separators=(",", ":"))

    print("\nOutput sizes:")
    for out_dir in OUT_DIRS:
        print(f"  {out_dir}")
        idx = os.path.join(out_dir, "index.json")
        print(f"    index.json          {os.path.getsize(idx):>12,} B")
        for fname in BOOK_FILES.values():
            p = os.path.join(out_dir, fname)
            print(f"    {fname:<20}{os.path.getsize(p):>12,} B")
            total += os.path.getsize(p)

    # Sanity checks
    n_ne = sum(1 for e in index if e.get("ne"))
    n_ro = sum(1 for e in index if e.get("ro"))
    print(f"\nSongs with Nepali rows: {n_ne}, with Roman rows: {n_ro}")
    for book, fname in BOOK_FILES.items():
        n = len(lyrics_by_book[book])
        in_index = sum(1 for e in index if e["b"] == book and (e.get("ne") or e.get("ro")))
        status = "OK" if n == in_index else "MISMATCH"
        print(f"  {book:<8} lyrics for {n} songs (index {in_index}) {status}")

    # Verify every song in the index has lyrics entries
    missing = [e["id"] for e in index if (e.get("ne") or e.get("ro")) and e["id"] not in lyrics_by_book[e["b"]]]
    print(f"  Songs missing lyrics entries: {len(missing)}")
    assert not missing


if __name__ == "__main__":
    main()
