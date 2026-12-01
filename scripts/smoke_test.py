#!/usr/bin/env python3
"""End-to-end smoke test of the updated Bible plumbing (mirrors app code paths)."""
import json, urllib.request

def get(url):
    req = urllib.request.Request(url, headers={"User-Agent": "scriptura-smoke/1.0"})
    with urllib.request.urlopen(req, timeout=40) as r:
        return json.load(r)

BASE = "https://bible.helloao.org/api"
BOOK = "GEN"
checks = []

# 1. New translations serve Genesis 1 with real verse text
for tid, name in [("eng_ylt", "YLT"), ("eng_gnv", "GNV"), ("eng_dra", "DRA"),
                  ("eng_leb", "LEB"), ("eng_lsv", "LSV"), ("eng_rv5", "RV")]:
    d = get(f"{BASE}/{tid}/{BOOK}/1.json")
    content = d.get("chapter", {}).get("content", [])
    verses = [c for c in content if c.get("type") == "verse"]
    text = " ".join(x for x in verses[0]["content"] if isinstance(x, str))
    checks.append((name, len(verses), text[:60]))

# 2. Obadiah (bible-api KJV) now returns 21 verses (was broken: only verse 1)
d = get("https://bible-api.com/obadiah+1:1-21?translation=kjv")
verses = [v for v in d.get("verses", []) if v.get("chapter") == 1]
checks.append(("KJV Obadiah verses", len(verses), verses[0]["text"][:50]))

# 3. 2 John 1 -> 13 verses via bible-api
d = get("https://bible-api.com/2+john+1:1-13?translation=asv")
verses = [v for v in d.get("verses", []) if v.get("chapter") == 1]
checks.append(("ASV 2 John verses", len(verses), verses[0]["text"][:50]))

# 4. KJV audio link (eng_kjv chapter JSON -> wordproject reader)
d = get(f"{BASE}/eng_kjv/PSA/23.json")
links = d.get("thisChapterAudioLinks", {})
checks.append(("KJV Ps23 audio", len(links), str(links)))

for name, n, sample in checks:
    print(f"{name:22} count={n:3}  {sample}")
print("\nALL SMOKE CHECKS DONE")
