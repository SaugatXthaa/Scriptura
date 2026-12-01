#!/usr/bin/env python3
"""Extract the upgraded feature blocks from the patched web version
(download/scriptura-web/index.html) into standalone files for porting
into the React app."""
import json, re, os

SRC = "/home/z/my-project/download/scriptura-web/index.html"
OUT = "/home/z/my-project/scripts/port"
os.makedirs(OUT, exist_ok=True)
src = open(SRC).read()

def block(start_marker, end_marker, name, include_end=False):
    i = src.index(start_marker)
    j = src.index(end_marker, i + len(start_marker))
    chunk = src[i: j + (len(end_marker) if include_end else 0)]
    path = os.path.join(OUT, name)
    open(path, "w").write(chunk)
    print(f"{name}: {len(chunk)} bytes (from {i})")
    return chunk

# 1. baked-in songs: `const SONGS = ...` up to the closing `];` on its own line
i = src.index("const SONGS")
j = src.index("\n];", i) + len("\n];")
songs = src[i:j]
open(f"{OUT}/songs_data.txt", "w").write(songs)
print("songs_data.txt:", len(songs), "bytes")

# 2. TUNER_INSTR full object (definition after 300000)
i = src.index("TUNER_INSTR", 300000)
i = src.index("=", i) + 1
# find matching closing brace of the object literal
depth = 0
k = i
while True:
    c = src[k]
    if c == "{": depth += 1
    elif c == "}":
        depth -= 1
        if depth == 0: break
    k += 1
tuner_instr = "TUNER_INSTR = " + src[i:k+1] + ";"
open(f"{OUT}/tuner_instr.js", "w").write(tuner_instr)
print("tuner_instr.js:", len(tuner_instr), "bytes")

# 3. TUNING_FAMILIES (definition at 40012)
i = src.index("TUNING_FAMILIES", 40000)
i = src.index("=", i) + 1
depth = 0; k = i
while True:
    c = src[k]
    if c == "[": depth += 1
    elif c == "]":
        depth -= 1
        if depth == 0: break
    k += 1
fam = "TUNING_FAMILIES = " + src[i:k+1] + ";"
open(f"{OUT}/tuning_families.js", "w").write(fam)
print("tuning_families.js:", len(fam), "bytes")

# 4. headstockSVG + pianoStripSVG functions
block("function headstockSVG", "\nfunction pianoStripSVG", "headstock_svg.txt", include_end=False)
block("function pianoStripSVG", "\nfunction ", "piano_strip_svg.txt", include_end=False)

# 5. HEADSTOCK usage context
for m in re.finditer("HEADSTOCK", src):
    a = max(0, m.start()-150)
    print("---- HEADSTOCK context ----")
    print(src[a:m.start()+200].replace("\n", " | ")[:400])
EOF = None
