#!/usr/bin/env python3
"""
Download the NNRV full Bible JSON (13.5MB from godlytalias/Bible-Database) once
and split it into 66 per-book files so the apps fetch one book (~150-400KB)
instead of the whole Bible on first use.

Output: download/scriptura-web/nnrv/<bookid>.json   (web version)
        work/scriptura/public/nnrv/<bookid>.json    (React app)

Per-book file shape keeps the original relative structure so the fetch code
change is minimal:  {"id": "gen", "Chapter": [ {"Verse":[{"Verse": "..."}]}, ... ]}
Book ids come from the web version's BIBLE_BOOKS (lowercase, e.g. "gen") —
the same ids the React app uses.
"""
import json
import os
import re
import subprocess
import sys

SRC_DIR = "/home/z/my-project/scripts/nnrv_src"
SRC_FILE = os.path.join(SRC_DIR, "bible.json")
NNRV_URL = "https://raw.githubusercontent.com/godlytalias/Bible-Database/master/Nepali/bible.json"
WEB_HTML = "/home/z/my-project/download/scriptura-web/index.html"
OUT_DIRS = [
    "/home/z/my-project/download/scriptura-web/nnrv",
    "/home/z/my-project/work/scriptura/public/nnrv",
]

# ── 1. Book ids from the web version's BIBLE_BOOKS ────────────────────────────
html = open(WEB_HTML, encoding="utf-8").read()
block = html[html.find("BIBLE_BOOKS"): html.find("const ALL_BOOKS")]
ids = re.findall(r'id:\s*"([a-z0-9]+)"', block)
if len(ids) != 66:
    print(f"FATAL: expected 66 book ids, got {len(ids)}: {ids}")
    sys.exit(1)

# ── 2. Download source (own directory, untrusted data) ───────────────────────
os.makedirs(SRC_DIR, exist_ok=True)
if not os.path.exists(SRC_FILE) or os.path.getsize(SRC_FILE) < 10_000_000:
    print("Downloading NNRV bible.json …")
    subprocess.run(["curl", "-sL", "--fail", "-o", SRC_FILE, NNRV_URL], check=True)
print(f"Source: {SRC_FILE} {os.path.getsize(SRC_FILE):,} B")

data = json.load(open(SRC_FILE, encoding="utf-8"))
books = data.get("Book")
if not books or len(books) != 66:
    print(f"FATAL: source has {len(books) if books else 0} books, expected 66")
    sys.exit(1)

# ── 3. Split per book ─────────────────────────────────────────────────────────
for out_dir in OUT_DIRS:
    os.makedirs(out_dir, exist_ok=True)
    # clean stale files
    for f in os.listdir(out_dir):
        os.remove(os.path.join(out_dir, f))

total = 0
for i, book in enumerate(books):
    bid = ids[i]
    payload = {"id": bid, "Chapter": book.get("Chapter", [])}
    blob = json.dumps(payload, ensure_ascii=False, separators=(",", ":"))
    total += len(blob.encode("utf-8"))
    for out_dir in OUT_DIRS:
        with open(os.path.join(out_dir, f"{bid}.json"), "w", encoding="utf-8") as f:
            f.write(blob)

sizes = sorted(
    (f, os.path.getsize(os.path.join(OUT_DIRS[0], f)))
    for f in os.listdir(OUT_DIRS[0])
)
print(f"Wrote {len(sizes)} book files x{len(OUT_DIRS)} dirs, total {total:,} B")
print("smallest:", sizes[0], " largest:", sizes[-1])
# sanity: Genesis chapters/verses
g = json.load(open(os.path.join(OUT_DIRS[0], "gen.json"), encoding="utf-8"))
print("gen chapters:", len(g["Chapter"]), "gen1 verses:", len(g["Chapter"][0]["Verse"]))
print("gen1:1 =", g["Chapter"][0]["Verse"][0]["Verse"][:60])
