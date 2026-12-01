#!/usr/bin/env python3
"""Generate Scriptura PWA icons (book motif matching the inline favicon)."""
from PIL import Image, ImageDraw

TEAL = (44, 95, 93)      # #2c5f5d
GOLD = (245, 201, 107)   # #f5c96b

def draw_icon(size: int, maskable: bool = False) -> Image.Image:
    img = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    # Background: rounded rect for normal icons, full square for maskable
    pad = 0 if maskable else int(size * 0.02)
    radius = 0 if maskable else int(size * 0.22)
    d.rounded_rectangle([pad, pad, size - pad, size - pad], radius=radius, fill=TEAL)

    # Book motif: gold outline, centered. Safe area padding for maskable (20%).
    m = 0.20 if maskable else 0.16
    x0, y0 = size * m, size * m
    x1, y1 = size - size * m, size - size * m
    w = max(2, int(size * 0.055))
    spine_x = size / 2

    # Two pages (left/right) with a slight bottom curve, drawn as polygons
    for side in (-1, 1):
        xa = spine_x + side * size * 0.05
        xb = spine_x + side * size * 0.30
        top = y0 + size * 0.06
        bot = y1 - size * 0.10
        pts = [
            (spine_x, y0),                       # top of spine
            (xb, top),                           # outer top corner
            (xb, bot),                           # outer bottom corner
            (spine_x, y1),                       # bottom of spine
        ]
        if side == -1:
            pts = [(size - px, py) for (px, py) in pts]  # mirror left page
        d.polygon(pts, fill=TEAL, outline=GOLD, width=w)

    # Spine
    d.line([(spine_x, y0), (spine_x, y1)], fill=GOLD, width=w)

    # Text lines on the right page
    ly = y0 + size * 0.16
    for i in range(3):
        lx0 = spine_x + size * 0.10
        lx1 = spine_x + size * 0.24
        yy = ly + i * size * 0.085
        d.line([(lx0, yy), (lx1, yy)], fill=GOLD, width=max(2, int(size * 0.028)))

    return img

base = "/home/z/my-project/work/scriptura/public/icons"
import os
os.makedirs(base, exist_ok=True)
draw_icon(192).save(f"{base}/icon-192.png")
draw_icon(512).save(f"{base}/icon-512.png")
draw_icon(512, maskable=True).save(f"{base}/icon-maskable-512.png")
# Apple touch icon (opaque background, no transparency needed)
apple = Image.new("RGB", (180, 180), TEAL)
overlay = draw_icon(180)
apple.paste(overlay, (0, 0), overlay)
apple.save(f"{base}/apple-touch-icon.png")
print("icons written:")
for f in sorted(os.listdir(base)):
    p = f"{base}/{f}"
    print(" ", f, os.path.getsize(p), "bytes")
