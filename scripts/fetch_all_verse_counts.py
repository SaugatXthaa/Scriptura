"""Fetch all 66 books chapter-by-chapter from bible-api.com (KJV) and print
per-chapter verse counts as a corrected VERSE_COUNTS table, plus a diff vs
the counts currently in the app's bibleApi.js (app table passed in counts_app.py).
"""
import json, urllib.request, time, sys, os

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from counts_app import APP_COUNTS  # bookId -> list of claimed counts

BOOKS = [
    ("gen","genesis",50),("exo","exodus",40),("lev","leviticus",27),("num","numbers",36),
    ("deu","deuteronomy",34),("jos","joshua",24),("jdg","judges",21),("rut","ruth",4),
    ("1sa","1+samuel",31),("2sa","2+samuel",24),("1ki","1+kings",22),("2ki","2+kings",25),
    ("1ch","1+chronicles",29),("2ch","2+chronicles",36),("ezr","ezra",10),("neh","nehemiah",13),
    ("est","esther",10),("job","job",42),("psa","psalms",150),("pro","proverbs",31),
    ("ecc","ecclesiastes",12),("sng","song+of+solomon",8),("isa","isaiah",66),("jer","jeremiah",52),
    ("lam","lamentations",5),("ezk","ezekiel",48),("dan","daniel",12),("hos","hosea",14),
    ("jol","joel",3),("amo","amos",9),("oba","obadiah",1),("jon","jonah",4),
    ("mic","micah",7),("nam","nahum",3),("hab","habakkuk",3),("zep","zephaniah",3),
    ("hag","haggai",2),("zec","zechariah",14),("mal","malachi",4),
    ("mat","matthew",28),("mrk","mark",16),("luk","luke",24),("jhn","john",21),
    ("act","acts",28),("rom","romans",16),("1co","1+corinthians",16),("2co","2+corinthians",13),
    ("gal","galatians",6),("eph","ephesians",6),("php","philippians",4),("col","colossians",4),
    ("1th","1+thessalonians",5),("2th","2+thessalonians",3),("1ti","1+timothy",6),("2ti","2+timothy",4),
    ("tit","titus",3),("phm","philemon",1),("heb","hebrews",13),("jas","james",5),
    ("1pe","1+peter",5),("2pe","2+peter",3),("1jn","1+john",5),("2jn","2+john",1),
    ("3jn","3+john",1),("jud","jude",1),("rev","revelation",22),
]

# books already hand-verified as correct in a previous run
VERIFIED = set()

out_path = os.path.join(os.path.dirname(os.path.abspath(__file__)), "counts_real.json")
progress_path = os.path.join(os.path.dirname(os.path.abspath(__file__)), "counts_progress.json")
progress = {}
if os.path.exists(progress_path):
    with open(progress_path) as f:
        progress = json.load(f)

real = {}
if os.path.exists(out_path):
    with open(out_path) as f:
        real = json.load(f)

for bid, urlname, nch in BOOKS:
    if bid in real and len(real[bid]) == nch:
        continue
    counts = []
    for ch in range(1, nch + 1):
        url = f"https://bible-api.com/{urlname}+{ch}?translation=kjv"
        data = None
        for attempt in range(3):
            try:
                with urllib.request.urlopen(url, timeout=25) as r:
                    data = json.loads(r.read())
                break
            except Exception:
                time.sleep(1.0)
        if not data:
            counts.append(-1)  # signal fetch failure
        else:
            counts.append(max((v["verse"] for v in data.get("verses", [])), default=0))
        time.sleep(0.12)
    real[bid] = counts
    progress[bid] = nch
    with open(out_path, "w") as f:
        json.dump(real, f)
    with open(progress_path, "w") as f:
        json.dump(progress, f)

# Report diffs vs the app's current table
diffs = []
for bid, urlname, nch in BOOKS:
    app_counts = APP_COUNTS.get(bid, [])
    got = real.get(bid, [])
    for i in range(nch):
        a = app_counts[i] if i < len(app_counts) else 0
        g = got[i] if i < len(got) else 0
        if a != g:
            diffs.append((bid, i + 1, a, g))

print("DIFFS (book, chapter, app, kjv):", len(diffs))
for d in diffs:
    print(d)

with open(os.path.join(os.path.dirname(os.path.abspath(__file__)), "counts_table.js.txt"), "w") as f:
    for bid, urlname, nch in BOOKS:
        key = f'"{bid}"' if not bid.isalpha() else bid
        f.write(f"  {key}: {json.dumps(real[bid])},\n")
print("WROTE counts_table.js.txt and counts_real.json")
