"""Verify VERSE_COUNTS from bibleApi.js against bible-api.com (KJV) for suspect books."""
import json, urllib.request, time, sys

# Chapter counts as claimed in the app's VERSE_COUNTS table
claimed = {
    "est": [22,28,15,17,28,21,27,16,18,17],
    "job": [22,14,17,21,22,17,18,21,22,18,16,17,17,13,20,16,23,14,18,23,15,15,22,18,23,17,19,14,19,8],
}
urlnames = {"est": "esther", "job": "job"}

for book, counts in claimed.items():
    name = urlnames[book]
    nchapters = len(counts) if book == "est" else 42
    mismatches = []
    for ch in range(1, nchapters + 1):
        url = f"https://bible-api.com/{name}+{ch}?translation=kjv"
        try:
            with urllib.request.urlopen(url, timeout=20) as r:
                data = json.loads(r.read())
            verses = data.get("verses", [])
            actual = max((v["verse"] for v in verses), default=0)
            claimed_n = counts[ch-1] if ch <= len(counts) else 0
            status = "OK" if actual == claimed_n else "MISMATCH"
            if status == "MISMATCH":
                mismatches.append((ch, claimed_n, actual))
        except Exception as e:
            mismatches.append((ch, counts[ch-1] if ch <= len(counts) else 0, f"ERR {e}"))
        time.sleep(0.15)
    print(f"{book}: checked {nchapters} chapters, {len(mismatches)} mismatches")
    for m in mismatches:
        print(f"   ch {m[0]}: app says {m[1]}, KJV has {m[2]}")
