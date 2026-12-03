"""Diff-encode the Gibson tuner images: plain base + small per-string highlight overlays.

Each string image differs from the plain one only in the highlighted tuner button
(pure white) and the highlighted string line. Overlay = exactly those differing
pixels at full quality; the page stacks plain (bottom) + one overlay (opacity swap).
"""
import base64, io, os
import numpy as np
from PIL import Image

OUT = "/tmp/gibson_tuner"
os.makedirs(OUT, exist_ok=True)

GUITAR = {"plain": "IMG_5938", "0": "IMG_5931", "1": "IMG_5930", "2": "IMG_5929",
          "3": "IMG_5927", "4": "IMG_5926", "5": "IMG_5925"}
BASS   = {"plain": "IMG_5939", "0": "IMG_5935", "1": "IMG_5934", "2": "IMG_5933", "3": "IMG_5932"}

def encode_plain(name, width):
    im = Image.open(f"/tmp/tunerpng/{name}.PNG").convert("RGBA")
    h = round(im.height * width / im.width)
    im = im.resize((width, h), Image.LANCZOS)
    buf = io.BytesIO()
    im.save(buf, "WEBP", quality=82, method=6, alpha_quality=100)
    return im, buf.getvalue()

def encode_overlay(name, plain_im, width):
    im = Image.open(f"/tmp/tunerpng/{name}.PNG").convert("RGBA")
    im = im.resize(plain_im.size, Image.LANCZOS)
    a = np.array(im).astype(int); b = np.array(plain_im).astype(int)
    diff = (np.abs(a - b).max(axis=2) > 8) & (a[..., 3] > 30)
    out = np.zeros_like(a)
    out[diff] = a[diff]
    ov = Image.fromarray(out.astype(np.uint8))
    buf = io.BytesIO()
    ov.save(buf, "WEBP", lossless=True, method=6)
    return buf.getvalue()

def b64(d): return base64.b64encode(d).decode()

total = 0
js = ["/* Gibson tuner headstock images: plain base + per-string highlight overlays (auto-generated).",
      "   Stack: base image always visible; overlay[k] fades in when string k is being tuned. */",
      "const GIBSON_IMAGES = {"]
js.append("  guitar: {")
for k, name in GUITAR.items():
    if k == "plain":
        im, d = encode_plain(name, 760); plain_g = im
        js.append(f'    base: "data:image/webp;base64,{b64(d)}",')
    else:
        d = encode_overlay(name, plain_g, 760)
    total += len(d)
    print(f"guitar {k:5s} {name}  {len(d)/1024:6.1f} KB")
    if k != "plain":
        js.append(f'    {k}: "data:image/webp;base64,{b64(d)}",')
js.append("  },")
js.append("  bass: {")
for k, name in BASS.items():
    if k == "plain":
        im, d = encode_plain(name, 900); plain_b = im
        js.append(f'    base: "data:image/webp;base64,{b64(d)}",')
    else:
        d = encode_overlay(name, plain_b, 900)
    total += len(d)
    print(f"bass   {k:5s} {name}  {len(d)/1024:6.1f} KB")
    if k != "plain":
        js.append(f'    {k}: "data:image/webp;base64,{b64(d)}",')
js.append("  },")
js.append("};")
open(f"{OUT}/gibson_images.js", "w").write("\n".join(js))
print(f"TOTAL binary: {total/1024:.0f} KB   base64: {total*4/3/1024:.0f} KB")

# verify overlays visually: composite each onto its base and save a proof sheet
sheet = Image.new("RGB", (4*300, 3*560), (10,10,12))
from PIL import ImageDraw
dr = ImageDraw.Draw(sheet)
def comp(base, key, w):
    im = base.copy()
    buf = io.BytesIO()
    a = np.array(im).astype(int)
    ov = Image.open(io.BytesIO(overlay_bytes[key])).convert("RGBA")
    im.alpha_composite(ov)
    im.thumbnail((290, 540))
    return im
overlay_bytes = {}
for k, name in GUITAR.items():
    if k != "plain":
        overlay_bytes[k] = encode_overlay(name, plain_g, 760)
for k, name in BASS.items():
    if k != "plain":
        overlay_bytes["b"+k] = encode_overlay(name, plain_b, 900)
pos = 0
for key in ["0","1","2","3","4","5"]:
    im = plain_g.copy(); im.alpha_composite(Image.open(io.BytesIO(overlay_bytes[key])).convert("RGBA")); im.thumbnail((290,540))
    x=(pos%4)*300; y=(pos//4)*560
    sheet.paste(im.convert("RGB"), (x+5, y+30)); dr.text((x+5, y+8), f"guitar str idx {key}", fill=(255,255,255)); pos+=1
for key in ["0","1","2","3"]:
    im = plain_b.copy(); im.alpha_composite(Image.open(io.BytesIO(overlay_bytes["b"+key])).convert("RGBA")); im.thumbnail((290,540))
    x=(pos%4)*300; y=(pos//4)*560
    sheet.paste(im.convert("RGB"), (x+5, y+30)); dr.text((x+5, y+8), f"bass str idx {key}", fill=(255,255,255)); pos+=1
sheet.save("/tmp/gibson_tuner/proof_sheet.jpg", quality=82)
print("proof sheet saved")
