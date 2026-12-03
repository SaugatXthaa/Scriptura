"""Round 2: tuner pegs exact placement + AUTO/LOCK chips + top-right instrument
selector (all instruments same design), Yousician-style swipeable chord carousels,
metronome back button + full time-signature list. Web version."""
import re

PAGE = "/home/z/my-project/download/scriptura-web/index.html"
html = open(PAGE).read()
orig = len(html)

def sub1(pattern, repl, s, flags=re.S, label=""):
    p = re.compile(pattern, flags)
    n = len(p.findall(s))
    assert n == 1, f"anchor not unique ({n}): {label}"
    return p.sub(lambda m: repl, s, count=1)

# ── 1. restore HEADSTOCK_IMAGES (other-instrument artwork) from previous commit ──
import subprocess
old = subprocess.run(["git", "show", "HEAD~2:download/scriptura-web/index.html"],
                     capture_output=True, text=True).stdout
m = re.search(r'// Auto-generated: user-supplied headstock images as data URIs\nconst HEADSTOCK_IMAGES = \{.*?\n\};', old, re.S)
assert m, "HEADSTOCK_IMAGES not found in git history"
hs_block = m.group(0)
assert "const GIBSON_IMAGES" in html
html = html.replace("const GIBSON_IMAGES", hs_block + "\nconst GIBSON_IMAGES", 1)

# ── 2. tuner CSS: top bar, peg size var, AUTO/LOCK chips, dark instrument sheet ──
NEW_GTCSS = r'''/* Gibson free tuner — full-screen black, gold Start Tuning, needle gauge,
   headstock images with per-string highlight overlays, peg buttons */
.gtw{height:calc(100dvh - var(--tabh,66px));background:#000;display:flex;flex-direction:column;overflow:hidden;color:#E4E4E7;user-select:none;-webkit-user-select:none}
.gttop{flex:0 0 auto;display:flex;align-items:center;justify-content:flex-end;padding:10px 12px 0;position:relative;min-height:48px}
.gttop .gttitle{position:absolute;left:16px;top:18px;font-size:14px;font-weight:600;color:#A1A1AA;letter-spacing:.4px}
.gtmenu{width:38px;height:38px;border-radius:50%;border:1.5px solid #3F3F46;background:#18181B;color:#E4E4E7;display:flex;align-items:center;justify-content:center;padding:0}
.gtstartrow{flex:0 0 auto;display:flex;justify-content:center;padding:12px 12px 0}
.gtstart{height:clamp(46px,11.5vw,54px);padding:0 clamp(24px,7vw,36px);border:none;border-radius:10px;background:#ECBF61;color:#18181B;
  font-size:16.5px;font-weight:700;display:flex;align-items:center;justify-content:center;letter-spacing:.2px}
.gtstart:active{transform:scale(.97)}
.gtstart.live{animation:gtpulse 1.6s ease-in-out infinite}
@keyframes gtpulse{0%,100%{box-shadow:0 0 0 0 rgba(236,191,97,.42)}50%{box-shadow:0 0 0 10px rgba(236,191,97,0)}}
.gtmsg{flex:0 0 auto;min-height:18px;text-align:center;font-size:12px;font-weight:500;color:#ECBF61;padding:8px 18px 0;line-height:1.45}
.gtgauge{flex:0 0 auto;margin:0 10px}
.gtgauge svg{display:block;width:min(88vw,400px);height:auto;margin:0 auto}
.gtstage{flex:1 1 auto;min-height:0;position:relative;display:flex;align-items:center;justify-content:center}
.gtimgs{position:relative;height:min(100%,540px);display:flex;align-items:center;justify-content:center}
.gtimgs img{height:100%;width:auto;display:block}
.gtimgs .gtbase{position:relative}
.gtimgs .gtov{position:absolute;inset:0;height:100%;opacity:0;transition:opacity .09s linear;will-change:opacity}
.gtimgs .gtov.on{opacity:1}
.gtoth{height:100%;max-height:100%;width:auto;max-width:min(56vw,340px);object-fit:contain;display:block}
.gtimgs .gtsvg{height:96%;max-height:96%;display:flex;align-items:center;justify-content:center}
.gtimgs .gtsvg svg{height:100%;width:auto;max-width:min(56vw,340px)}
.gtstr{position:absolute;transform:translateY(-50%);width:var(--pegsz,50px);height:var(--pegsz,50px);border-radius:50%;
  background:rgba(24,24,27,.92);border:1.5px solid #52525B;color:#E4E4E7;font-size:calc(var(--pegsz,50px)*.35);font-weight:700;
  display:flex;align-items:center;justify-content:center;padding:0;transition:background .12s,color .12s,border-color .12s}
.gtstr.on{background:#E4E4E7;border-color:#E4E4E7;color:#18181B}
.gtstr.gtL{left:calc(-1 * var(--pegsz,50px) - 9px)}
.gtstr.gtR{right:calc(-1 * var(--pegsz,50px) - 9px)}
/* AUTO / LOCK chips (reference: green AUTO toggle) */
.gtmodes{flex:0 0 auto;display:flex;justify-content:center;gap:10px;padding:2px 0 calc(12px + env(safe-area-inset-bottom))}
.gtmodes button{padding:10px 30px;border-radius:99px;border:1px solid #3F3F46;background:#18181B;color:#A1A1AA;font-size:12px;font-weight:700;letter-spacing:2.5px;cursor:pointer}
.gtmodes button.on.auto{background:#22C55E;border-color:#22C55E;color:#052E12}
.gtmodes button.on.lock{background:#E4E4E7;border-color:#E4E4E7;color:#18181B}
/* instrument sheet (dark, same UX as the earlier tuning picker) */
.gtsheet2{position:absolute;left:0;right:0;bottom:0;z-index:9;background:#18181B;border-radius:22px 22px 0 0;box-shadow:0 -14px 44px rgba(0,0,0,.5);
  transform:translateY(104%);transition:transform .3s cubic-bezier(.2,.8,.2,1);display:flex;flex-direction:column;max-height:74%;color:#E4E4E7}
.gtsheet2.open{transform:translateY(0)}
.gtsheet2 .shead{flex:0 0 auto;display:flex;align-items:center;justify-content:space-between;padding:14px 18px 8px}
.gtsheet2 .shead b{font-size:15px;font-weight:700}
.gtsheet2 .sbody{flex:1 1 auto;min-height:0;overflow-y:auto;padding:0 10px 18px;scrollbar-width:thin}
.gtfam2{width:100%;display:flex;align-items:center;gap:10px;padding:12px 8px;border:none;background:none;font-size:14px;font-weight:600;color:#E4E4E7;text-align:left}
.gtfam2 .chv{margin-left:auto;color:#71717A;display:flex}
.gttn2{width:100%;display:flex;align-items:center;gap:10px;padding:10px 8px 10px 30px;border:none;background:none;text-align:left}
.gttn2 b{font-size:13.5px;font-weight:600;color:#E4E4E7;flex:0 0 auto}
.gttn2 i{font-size:11.5px;font-style:normal;color:#A1A1AA;white-space:nowrap;overflow:hidden;text-overflow:ellipsis}
.gttn2.on b{color:#ECBF61}'''

html = sub1(r'/\* Gibson free tuner — full-screen black.*?\.gtinst button\.on\{background:#E4E4E7;color:#18181B;border-color:#E4E4E7\}',
            NEW_GTCSS, html, label="gt css block")

# ── 3. chords carousel CSS ──
NEW_CHCSS = r'''.chcar{display:flex;align-items:center;gap:clamp(16px,5.5vw,30px);overflow-x:auto;flex:0 0 auto;scrollbar-width:none;
  scroll-snap-type:x mandatory;padding:6px 0 2px;overscroll-behavior-x:contain;-webkit-overflow-scrolling:touch}
.chcar::-webkit-scrollbar{display:none;scrollbar-width:none}
.chcar::before,.chcar::after{content:"";flex:0 0 calc(50% - 40px)}
.chcar button{flex:0 0 auto;scroll-snap-align:center;border:none;background:none;font-family:'Crimson Pro',Georgia,serif;
  font-size:clamp(19px,5.4vw,25px);line-height:1.15;color:#8A8F98;font-weight:600;transition:font-size .18s,color .18s;padding:2px 0}
.chcar button.on{color:#fff;font-weight:700;font-size:clamp(25px,7vw,33px)}
.chcar.chcar2 button{font-family:inherit;font-size:clamp(13px,3.6vw,15px);font-weight:600;padding:4px 0}
.chcar.chcar2 button.on{font-size:clamp(15px,4.4vw,19px)}'''

html = sub1(r'\.chrootrow\{display:flex[^}]*\}\n\.chrootrow::-webkit-scrollbar\{display:none\}\n\.chrootrow button\{[^}]*\}\n\.chrootrow button\.on\{[^}]*\}\n\.chtyperow\{[^}]*\}\n\.chtyperow::-webkit-scrollbar\{display:none\}\n\.chtyperow button\{[^}]*\}\n\.chtyperow button\.on\{[^}]*\}',
            NEW_CHCSS, html, label="chord rows css")

open(PAGE, "w").write(html)
print(f"pass1 ok: {orig} -> {len(html)} bytes")
