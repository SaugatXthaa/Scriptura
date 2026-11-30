#!/usr/bin/env python3
"""Audit: godlytalias Nepali + English JSON vs expected canon; check book maps in app."""
import json, re, sys

EXPECTED_CH = {  # book order -> chapter counts (standard Protestant canon)
 'gen':50,'exo':40,'lev':27,'num':36,'deu':34,'jos':24,'jdg':21,'rut':4,'1sa':31,'2sa':24,
 '1ki':22,'2ki':25,'1ch':29,'2ch':36,'ezr':10,'neh':13,'est':10,'job':42,'psa':150,'pro':31,
 'ecc':12,'sng':8,'isa':66,'jer':52,'lam':5,'ezk':48,'dan':12,'hos':14,'jol':3,'amo':9,
 'oba':1,'jon':4,'mic':7,'nam':3,'hab':3,'zep':3,'hag':2,'zec':14,'mal':4,'mat':28,'mrk':16,
 'luk':24,'jhn':21,'act':28,'rom':16,'1co':16,'2co':13,'gal':6,'eph':6,'php':4,'col':4,
 '1th':5,'2th':3,'1ti':6,'2ti':4,'tit':3,'phm':1,'heb':13,'jas':5,'1pe':5,'2pe':3,'1jn':5,
 '2jn':1,'3jn':1,'jud':1,'rev':22}
BOOK_IDS = list(EXPECTED_CH.keys())

def audit(path, label):
    d = json.load(open(path))
    books = d.get('Book')
    print(f"== {label}: books={len(books)}")
    issues = []
    total_v = 0
    empty_ch = 0
    for i, b in enumerate(books):
        bid = BOOK_IDS[i] if i < len(BOOK_IDS) else f"extra{i}"
        chs = b.get('Chapter', [])
        if len(chs) != EXPECTED_CH.get(bid, -1):
            issues.append(f"{bid}: {len(chs)} chapters (expected {EXPECTED_CH.get(bid)})")
        for ci, c in enumerate(chs):
            vs = c.get('Verse', [])
            texts = [v.get('Verse') for v in vs]
            empty = sum(1 for t in texts if not (t or '').strip())
            if empty:
                empty_ch += 1
                issues.append(f"{bid} {ci+1}: {empty} empty verses")
            # check Verseid sequence integrity
            for vi, v in enumerate(vs):
                vid = v.get('Verseid')
                if vid is not None and not re.match(r'^\d{8}$', str(vid)):
                    issues.append(f"{bid} {ci+1}:{vi+1} bad Verseid {vid!r}")
                    break
            total_v += len(vs)
    print(f"   total verses={total_v}, chapter issues={len(issues)}")
    for x in issues[:20]: print("   -", x)
    return total_v

audit('/tmp/bible-db/Nepali/bible.json', 'Nepali (NNRV source)')
audit('/tmp/bible-db/English/bible.json', 'English (KJV)')

# App maps coverage
src = open('/home/z/my-project/work/scriptura/bibleApi.js').read()
m = re.search(r'const BOOK_ID_MAP = \{(.*?)\};', src, re.S)
ids = re.findall(r'(\w+):\s*"', m.group(1)) if m else []
print(f"\nBOOK_ID_MAP entries: {len(ids)}")
missing = [b for b in BOOK_IDS if b not in ids]
print("missing in BOOK_ID_MAP:", missing or "none")

m2 = re.search(r'const BIBLE_API_BOOK_NAMES = \{(.*?)\};', src, re.S)
ids2 = re.findall(r'(\w+):', m2.group(1)) if m2 else []
print(f"BIBLE_API_BOOK_NAMES entries: {len(ids2)}")
missing2 = [b for b in BOOK_IDS if b not in ids2]
print("missing in BIBLE_API_BOOK_NAMES:", missing2 or "none")

# VERSE_COUNTS totals
m3 = re.search(r'const VERSE_COUNTS = \{(.*?)\n\};', src, re.S)
body = m3.group(1)
tot = 0
for line in re.finditer(r'(\w+|"[^"]+"):\s*\[([^\]]*)\]', body):
    nums = [int(x) for x in line.group(2).split(',') if x.strip()]
    tot += sum(nums)
print(f"\nVERSE_COUNTS total verses: {tot}")

# NNRV per-book verse counts vs VERSE_COUNTS (versification check)
d = json.load(open('/tmp/bible-db/Nepali/bible.json'))
mism = []
for i, b in enumerate(d['Book']):
    bid = BOOK_IDS[i]
    app_counts = re.search(rf'{bid}:\s*\[([^\]]*)\]', body)
    exp = sum(int(x) for x in app_counts.group(1).split(',') if x.strip()) if app_counts else None
    got = sum(len(c.get('Verse', [])) for c in b['Chapter'])
    if exp is not None and exp != got:
        mism.append(f"{bid}: data={got} appVERSE_COUNTS={exp}")
print("\nNNRV vs VERSE_COUNTS mismatches:", len(mism))
for x in mism[:30]: print("  -", x)
