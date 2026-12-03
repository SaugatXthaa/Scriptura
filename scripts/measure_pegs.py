"""Measure exact tuner-button y positions for peg alignment.
- Gibson overlays: bright blob centroid per string overlay (the lit tuner button).
- Headstock photos: bright low-saturation metal blobs (tuner buttons), clustered by y.
Outputs fractions of image height (top=0)."""
import re, base64, io
import numpy as np
from PIL import Image

HTML = "/home/z/my-project/download/scriptura-web/index.html"
html = open(HTML).read()

def grab(varname):
    m = re.search(r'const ' + varname + r' = \{(.*?)\n\};', html, re.S)
    body = m.group(1)
    out = {}
    for km in re.finditer(r'(\w+):\s*"data:image\/\w+;base64,([^"]+)"', body):
        out[km] = base64.b64decode(km.group(2))
    return out

def centroid_bright(img, thresh=180):
    a = np.asarray(img.convert("L"), dtype=np.uint8)
    ys, xs = np.where(a > thresh)
    if len(ys) == 0:
        return None, 0
    return (ys.mean() / a.shape[0], xs.mean() / a.shape[1]), len(ys)

def blobs(img, vmin=150, smax=0.45, min_px=30):
    """bright low-saturation blobs; cluster by connected y-bands after x split."""
    import colorsys
    hsv = np.asarray(img.convert("RGB"), dtype=np.float32) / 255.0
    mx = hsv.max(axis=2); mn = hsv.min(axis=2)
    sat = np.where(mx > 0, (mx - mn) / np.maximum(mx, 1e-6), 0)
    mask = (mx >= vmin) & (sat <= smax)
    H, W = mask.shape
    ys, xs = np.where(mask)
    if len(ys) < min_px:
        return []
    # simple 2-pass clustering: split by x half, then cluster y with gap>6%
    out = {}
    for side, xr in (("L", xs < W * 0.5), ("R", xs >= W * 0.5)):
        yy = ys[xr]
        if len(yy) == 0:
            continue
        order = np.argsort(yy)
        yy = yy[order]
        clusters = []
        cur = [yy[0]]
        for v in yy[1:]:
            if (v - cur[-1]) > H * 0.05:
                clusters.append(cur); cur = [v]
            else:
                cur.append(v)
        clusters.append(cur)
        cl = [c for c in clusters if len(c) >= min_px]
        out[side] = [round(float(np.mean(c)) / H, 3) for c in cl]
    return out

print("== GIBSON overlays (string idx -> y frac of tuner button) ==")
m = re.search(r'const GIBSON_IMAGES = \{', html)
blk = html[m.start():html.find("\n};", m.start())]
obj = {}
for segm in re.finditer(r'(\w+):\s*\{(.*?)\n  \}', blk, re.S):
    d = {}
    for km in re.finditer(r'(\w+):\s*"data:image\/\w+;base64,([^"]+)"', segm.group(2)):
        d[km.group(1)] = base64.b64decode(km.group(2))
    obj[segm.group(1)] = d
for key in ("guitar", "bass"):
    d = obj.get(key, {})
    res = {}
    for k in sorted(d.keys(), key=lambda s: (len(s), s)):
        im = Image.open(io.BytesIO(d[k]))
        cen, n = centroid_bright(im)
        if cen: res[k] = (round(cen[0], 3), round(cen[1], 3), n)
    print(key, res)

print("== HEADSTOCK photos (metal blobs y per side) ==")
m2 = re.search(r'const HEADSTOCK_IMAGES = \{(.*?)\n\};', html, re.S)
d2 = {}
for km in re.finditer(r'(\w+):\s*"data:image\/\w+;base64,([^"]+)"', m2.group(1)):
    d2[km.group(1)] = base64.b64decode(km.group(2))
for k in sorted(d2.keys()):
    im = Image.open(io.BytesIO(d2[k])).convert("RGB")
    im = im.resize((min(600, im.width), int(im.height * min(600, im.width) / im.width)))
    print(k, im.size, blobs(im))
