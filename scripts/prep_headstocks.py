#!/usr/bin/env python3
"""Optimize the user's headstock images for embedding: resize to display size
(~560px tall), save as WebP, emit a JS module with data-URI strings."""
import base64, io, os
from PIL import Image

UP = "/home/z/my-project/upload"
OUT = "/home/z/my-project/scripts/headstock_assets.js"

# upload file -> instrument key (same mapping the app uses)
MAP = {
    "IMG_5849.png":  "guitar6",   # crown acoustic 6-string
    "IMG_5850.webp": "uke",       # ukulele
    "IMG_5851.png":  "bass4",     # jazz bass 4-string
    "IMG_5852.png":  "guitar7",   # black electric 7-string
    "IMG_5853.png":  "guitar12",  # black 12-string
    "IMG_5854.png":  "bass5",     # modern bass 5-string
}

results = {}
for fname, key in MAP.items():
    path = os.path.join(UP, fname)
    im = Image.open(path)
    im.load()
    if im.mode in ("RGBA", "LA", "P"):
        im = im.convert("RGBA")
    else:
        im = im.convert("RGB")
    w, h = im.size
    # normalize to 560px tall, keep aspect
    target_h = 560
    if h > target_h:
        im = im.resize((round(w * target_h / h), target_h), Image.LANCZOS)
    buf = io.BytesIO()
    im.save(buf, "WEBP", quality=88, method=6)
    data = buf.getvalue()
    results[key] = "data:image/webp;base64," + base64.b64encode(data).decode()
    print(f"{key}: {fname} {w}x{h} -> {im.size[0]}x{im.size[1]}  {len(data)/1024:.0f} KB")

with open(OUT, "w") as f:
    f.write("// Auto-generated: user-supplied headstock images as data URIs\n")
    f.write("const HEADSTOCK_IMAGES = {\n")
    for k, v in results.items():
        f.write(f'  {k}: "{v}",\n')
    f.write("};\n")
total = sum(len(v) for v in results.values()) / 1024
print(f"total payload: {total:.0f} KB -> {OUT}")
