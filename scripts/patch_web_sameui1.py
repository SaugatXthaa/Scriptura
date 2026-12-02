#!/usr/bin/env python3
"""
Same-to-same UI patch (part 1) for download/scriptura-web/index.html.

Aligns the standalone web version with the original Base44 app design
(reference screenshots IMG_5882-5885 + work/scriptura React app):
- light cream theme as default (exact reference palette: cream bg, white
  cards, navy primary hsl(225 45% 22%), amber accent hsl(38 70% 50%));
  old dark palette moves to [data-theme="dark"]
- reference top header: logo tile + "Search Bible..." pill + settings gear
- reference 7-tab bottom bar: Home Bible Songs Friends Chats GroupCall Guitar
  (Settings stays reachable via the gear)
- guitar tools keep their approved dark stage via .stagedark on the view
- chord library pager: vertical swiping instead of horizontal
- compact tuner sizing so the Guitar tab fits the viewport
"""
import re, subprocess, sys

PATH = "/home/z/my-project/download/scriptura-web/index.html"
html = open(PATH, encoding="utf-8").read()


def sub(old, new, label, count=1):
    global html
    n = html.count(old)
    if n == 0 and new in html:
        print("skip (already applied):", label)
        return
    assert n == count, f"PATCH FAILED [{label}]: anchor found {n}x (expected {count})"
    html = html.replace(old, new)
    print("ok:", label)


# ── 1. Reference palette becomes the default (:root) ─────────────────────────
sub(""":root{
  --bg:#0d0f0e; --panel:#161917; --panel2:#1d211e; --line:rgba(255,255,255,.08);
  --ink:#eef3ee; --mut:#9aa5a0; --dim:#6b7671;
  --grn:#22c55e; --grn2:#4ade80; --grnsoft:rgba(34,197,94,.15);
  --blu:#4aa8e8; --org:#f5993d; --pur:#c94ff0; --gd:#3ddc84; --red:#ef4444;
}""",
""":root{
  /* reference-app light cream palette (same tokens as the React app) */
  --bg:hsl(40,30%,97%); --panel:hsl(40,25%,99%); --panel2:hsl(40,20%,94%);
  --line:hsl(38,20%,88%);
  --ink:hsl(222,47%,11%); --mut:hsl(220,10%,46%); --dim:hsl(220,10%,62%);
  --primary:hsl(225,45%,22%); --acc:hsl(38,70%,50%);
  --grn:#22c55e; --grn2:#16a34a; --grnsoft:rgba(34,197,94,.12);
  --blu:#3b82f6; --org:#ea580c; --pur:#9333ea; --gd:#eab308; --red:#ef4444;
}""", "light cream :root palette")

sub("""body{background:#000; color:var(--ink); height:100dvh; overflow:hidden;""",
"""body{background:#e7e2d8; color:var(--ink); height:100dvh; overflow:hidden;""",
"body outer background")

sub("""  position:relative;box-shadow:0 0 60px rgba(0,0,0,.6)}""",
"""  position:relative;box-shadow:0 0 50px rgba(40,35,20,.14)}""", "#app shadow")

# ── 2. Tab bar: light surface, navy active ────────────────────────────────────
sub(""".tabbar{flex:0 0 auto;display:flex;background:rgba(12,14,13,.97);border-top:1px solid var(--line);
  padding:6px 6px calc(8px + env(safe-area-inset-bottom));z-index:60}
.tabbar button{flex:1;display:flex;flex-direction:column;align-items:center;gap:3px;padding:5px 0 2px;
  color:#7d8681;font-size:11px;font-weight:600}
.tabbar button svg{width:22px;height:22px}
.tabbar button.on{color:var(--grn2)}""",
""".tabbar{flex:0 0 auto;display:flex;background:rgba(253,251,247,.97);border-top:1px solid var(--line);
  padding:6px 4px calc(8px + env(safe-area-inset-bottom));z-index:60}
.tabbar button{flex:1;display:flex;flex-direction:column;align-items:center;gap:3px;padding:5px 0 2px;
  color:var(--mut);font-size:10.5px;font-weight:500;min-width:0}
.tabbar button span{white-space:nowrap;overflow:hidden;text-overflow:ellipsis;max-width:100%}
.tabbar button svg{width:21px;height:21px}
.tabbar button.on{color:var(--primary)}""", "light tab bar")

# ── 3. Sticky lyric/page heads → cream ────────────────────────────────────────
sub(""".lyrhead{position:sticky;top:0;z-index:40;background:rgba(13,15,14,.96);backdrop-filter:blur(6px);padding:12px 0 4px;border-bottom:1px solid var(--line)}""",
""".lyrhead{position:sticky;top:0;z-index:40;background:rgba(252,250,246,.96);backdrop-filter:blur(6px);padding:12px 0 4px;border-bottom:1px solid var(--line)}""",
"lyrhead cream")
sub(""".pghead{display:flex;align-items:center;padding:12px 2px 10px;position:sticky;top:0;background:rgba(13,15,14,.96);backdrop-filter:blur(8px);z-index:40;border-bottom:1px solid var(--line)}""",
""".pghead{display:flex;align-items:center;padding:12px 2px 10px;position:sticky;top:0;background:rgba(252,250,246,.96);backdrop-filter:blur(8px);z-index:40;border-bottom:1px solid var(--line)}""",
"pghead cream")

# ── 4. Theme blocks: dark becomes opt-in ─────────────────────────────────────
sub("""/* ── light theme (music stages keep their dark palette via .stagedark) ── */
[data-theme="light"]{
  --bg:#f2f5f2; --panel:#ffffff; --panel2:#eef1ee; --line:rgba(10,20,12,.1);
  --ink:#151b16; --mut:#5c675f; --dim:#8a958c;
}
[data-theme="light"] body{background:#dfe4df}
[data-theme="light"] .tabbar{background:rgba(255,255,255,.97)}
[data-theme="light"] .lyrhead,[data-theme="light"] .pghead{background:rgba(242,245,242,.96)}
.stagedark{--bg:#0d0f0e; --panel:#161917; --panel2:#1d211e; --line:rgba(255,255,255,.08);
  --ink:#eef3ee; --mut:#9aa5a0; --dim:#6b7671; background:var(--bg); color:var(--ink)}
[data-theme="light"] .stagedark .chip{background:rgba(10,20,12,.08); color:#151b16}
[data-theme="light"] .stagedark .chip.on{background:var(--grn); color:#fff}
#app{max-width:760px}""",
"""/* ── dark theme (opt-in via Settings; music stages keep their dark palette
   via .stagedark in both themes) ── */
[data-theme="dark"]{
  --bg:#0d0f0e; --panel:#161917; --panel2:#1d211e; --line:rgba(255,255,255,.08);
  --ink:#eef3ee; --mut:#9aa5a0; --dim:#6b7671; --primary:#4ade80; --acc:#f5993d;
  --grn2:#4ade80;
}
[data-theme="dark"] body{background:#000}
[data-theme="dark"] .tabbar{background:rgba(12,14,13,.97)}
[data-theme="dark"] .lyrhead,[data-theme="dark"] .pghead{background:rgba(13,15,14,.96)}
[data-theme="dark"] .appbar{background:rgba(13,15,14,.96)}
[data-theme="dark"] .appbar .logob{background:rgba(255,255,255,.08)}
[data-theme="dark"] .appbar .hsearch{background:rgba(255,255,255,.07)}
[data-theme="dark"] .minib{background:rgba(255,255,255,.07)}
.stagedark{--bg:#0d0f0e; --panel:#161917; --panel2:#1d211e; --line:rgba(255,255,255,.08);
  --ink:#eef3ee; --mut:#9aa5a0; --dim:#6b7671; background:var(--bg); color:var(--ink)}
.stagedark .chip{background:rgba(255,255,255,.06); color:var(--ink)}
.stagedark .chip.on{background:var(--grn); color:#fff}
#app{max-width:760px}""", "dark theme opt-in block")

# ── 5. Reference top header ───────────────────────────────────────────────────
sub(""".appbar{display:flex;align-items:center;gap:10px;padding:10px 16px;border-bottom:1px solid var(--line);
  background:rgba(13,15,14,.96);backdrop-filter:blur(8px);position:sticky;top:0;z-index:55}
[data-theme="light"] .appbar{background:rgba(255,255,255,.96)}
.appbar .logo{width:30px;height:30px;border-radius:9px;background:var(--grn);display:flex;align-items:center;justify-content:center;color:#fff;font-weight:800;font-size:15px;flex:0 0 auto}
.appbar b{font-size:16px;font-weight:800;letter-spacing:-.01em}
.appbar b em{font-style:normal;color:var(--grn2)}
.appbar .grow{flex:1}
.appbar button{color:var(--mut);display:flex;align-items:center}""",
""".appbar{display:flex;align-items:center;gap:10px;padding:8px 12px;border-bottom:1px solid var(--line);
  background:rgba(253,251,247,.92);backdrop-filter:blur(12px);position:sticky;top:0;z-index:55}
.appbar .logob{width:40px;height:40px;border-radius:11px;background:#fff;border:1px solid var(--line);
  display:flex;align-items:center;justify-content:center;flex:0 0 auto;color:var(--primary)}
.appbar .hsearch{flex:1;min-width:0;max-width:430px;display:flex;align-items:center;gap:8px;padding:9px 12px;
  border:1px solid var(--line);border-radius:11px;background:hsla(40,20%,94%,.55);
  color:var(--mut);font-size:14px;font-weight:500;text-align:left}
.appbar .hsearch svg{flex:0 0 auto}
.appbar .gearb{width:36px;height:36px;border-radius:11px;display:flex;align-items:center;justify-content:center;
  color:var(--mut);flex:0 0 auto}""", "reference header CSS")

# ── 6. Hardcoded dark surfaces → light neutrals (base rules) ─────────────────
sub(""".chip{flex:0 0 auto;min-width:38px;height:36px;padding:0 12px;border-radius:99px;display:flex;align-items:center;justify-content:center;font-size:13px;font-weight:600;background:rgba(255,255,255,.06);color:var(--ink)}""",
""".chip{flex:0 0 auto;min-width:38px;height:36px;padding:0 12px;border-radius:99px;display:flex;align-items:center;justify-content:center;font-size:13px;font-weight:600;background:hsla(225,25%,50%,.08);color:var(--ink)}""",
"chip light")
sub(""".iconb{width:36px;height:36px;border-radius:12px;display:flex;align-items:center;justify-content:center;background:rgba(255,255,255,.07);flex:0 0 auto;color:var(--ink)}""",
""".iconb{width:36px;height:36px;border-radius:12px;display:flex;align-items:center;justify-content:center;background:hsla(225,25%,50%,.08);flex:0 0 auto;color:var(--ink)}""",
"iconb light")
sub(""".langt{display:flex;background:rgba(255,255,255,.07);border-radius:99px;padding:3px}""",
""".langt{display:flex;background:hsla(225,25%,50%,.08);border-radius:99px;padding:3px}""", "langt light")
sub(""".tb{flex:0 0 auto;display:flex;align-items:center;gap:5px;padding:6px 10px;border-radius:11px;background:rgba(255,255,255,.07);font-size:12px;font-weight:700;color:var(--ink)}
.tb button{padding:2px 8px;border-radius:7px;font-size:13px;font-weight:800;background:rgba(255,255,255,.1);color:var(--ink)}""",
""".tb{flex:0 0 auto;display:flex;align-items:center;gap:5px;padding:6px 10px;border-radius:11px;background:hsla(225,25%,50%,.08);font-size:12px;font-weight:700;color:var(--ink)}
.tb button{padding:2px 8px;border-radius:7px;font-size:13px;font-weight:800;background:hsla(225,25%,50%,.12);color:var(--ink)}""",
"toolbar light")
sub(""".minib{display:flex;align-items:center;gap:6px;padding:7px 12px;border-radius:99px;background:rgba(255,255,255,.07);
  font-size:12px;font-weight:600;color:var(--ink)}
[data-theme="light"] .minib{background:rgba(10,20,12,.07)}""",
""".minib{display:flex;align-items:center;gap:6px;padding:7px 12px;border-radius:99px;background:hsla(225,25%,50%,.08);
  font-size:12px;font-weight:600;color:var(--ink)}""", "minib light")
sub(""".msel{background:var(--panel2);color:var(--ink);border:1px solid var(--line);border-radius:9px;height:32px;font-size:11.5px;font-weight:600;padding:0 6px;max-width:130px}""",
""".msel{background:var(--panel);color:var(--ink);border:1px solid var(--line);border-radius:9px;height:32px;font-size:11.5px;font-weight:600;padding:0 6px;max-width:130px}""",
"msel light")

# ── 7. Chord pager → vertical sliding ─────────────────────────────────────────
sub(""".pager{display:flex;overflow-x:auto;scroll-snap-type:x mandatory;scrollbar-width:none;margin-top:6px}
.pager::-webkit-scrollbar{display:none}
.page{flex:0 0 100%;scroll-snap-align:center;display:flex;align-items:center;justify-content:center;padding:10px 0}""",
""".pager{display:flex;flex-direction:column;overflow-y:auto;scroll-snap-type:y mandatory;scrollbar-width:none;
  margin-top:6px;height:calc(100dvh - 348px);min-height:280px}
.pager::-webkit-scrollbar{display:none}
.page{flex:0 0 100%;scroll-snap-align:center;display:flex;align-items:center;justify-content:center;padding:8px 0}""",
"vertical chord pager")

# ── 8. Tuner compaction — fits the viewport without dragging ─────────────────
sub(""".ttop{display:flex;align-items:center;justify-content:space-between;padding:14px 2px 2px}""",
""".ttop{display:flex;align-items:center;justify-content:space-between;padding:8px 2px 0}""", "ttop compact")
sub(""".needlezone{position:relative;height:120px}""",
""".needlezone{position:relative;height:clamp(92px,15dvh,120px)}""", "needlezone compact")
sub(""".headwrap{display:flex;align-items:flex-start;justify-content:center;gap:2px;padding-top:16px}""",
""".headwrap{display:flex;align-items:flex-start;justify-content:center;gap:2px;padding-top:8px}""", "headwrap compact")
sub(""".scol{display:flex;flex-direction:column;gap:clamp(10px,2.5vw,16px);justify-content:flex-start;padding-top:14px}""",
""".scol{display:flex;flex-direction:column;gap:clamp(8px,2vw,13px);justify-content:flex-start;padding-top:8px}""", "scol compact")
sub(""".stpill{display:block;margin:4px auto 0;max-width:92%;background:rgba(255,255,255,.08);color:var(--ink);
  border-radius:22px;padding:12px 18px;font-size:14.5px;text-align:center;font-weight:500}""",
""".stpill{display:block;margin:4px auto 0;max-width:92%;background:rgba(255,255,255,.08);color:var(--ink);
  border-radius:22px;padding:9px 16px;font-size:13.5px;text-align:center;font-weight:500}""", "stpill compact")
sub(""".microw{display:flex;justify-content:center;padding-top:12px}
.micb{width:56px;height:56px;border-radius:99px;background:#1e2220;border:1px solid rgba(255,255,255,.1);display:flex;align-items:center;justify-content:center;color:rgba(255,255,255,.7)}""",
""".microw{display:flex;justify-content:center;padding-top:6px}
.micb{width:48px;height:48px;border-radius:99px;background:#1e2220;border:1px solid rgba(255,255,255,.1);display:flex;align-items:center;justify-content:center;color:rgba(255,255,255,.7)}""",
"mic compact")
sub(""".micnote{background:rgba(34,197,94,.1);border:1px solid rgba(34,197,94,.25);border-radius:12px;padding:10px 12px;font-size:11.5px;color:var(--grn2);margin:10px 0}""",
""".micnote{background:rgba(34,197,94,.1);border:1px solid rgba(34,197,94,.25);border-radius:12px;padding:8px 10px;font-size:11px;color:var(--grn2);margin:8px 0}
@media (max-height:740px){ .micnote{display:none} .nbig b{font-size:30px} .scirc{width:clamp(40px,11vw,48px);height:clamp(40px,11vw,48px)} }""",
"micnote compact + short-screen rules")

# ── 9. New reference chrome CSS ───────────────────────────────────────────────
sub("""select.ssel{background:var(--panel2);color:var(--ink);border:1px solid var(--line);border-radius:10px;padding:8px 10px;font-size:13px;font-family:inherit;font-weight:600;max-width:200px}

</style>""",
"""select.ssel{background:var(--panel2);color:var(--ink);border:1px solid var(--line);border-radius:10px;padding:8px 10px;font-size:13px;font-family:inherit;font-weight:600;max-width:200px}

/* ── reference-app chrome (light cream) ───────────────────────────────── */
.secrow{display:flex;align-items:center;gap:8px;padding:14px 2px 10px;border-bottom:1px solid var(--line);margin-bottom:4px}
.secrow svg{width:18px;height:18px;color:var(--primary);flex:0 0 auto}
.secrow span{font-size:15px;font-weight:600;color:var(--primary)}
.dvh2{display:flex;align-items:center;gap:8px;margin:0 0 14px}
.dvh2 svg{width:18px;height:18px;color:var(--acc);flex:0 0 auto}
.dvh2 h2{margin:0;font-family:"Crimson Pro",Georgia,serif;font-size:18px;font-weight:600;color:var(--ink)}
.dvh2 .pct{margin-left:auto;font-family:Inter,sans-serif;font-size:14px;font-weight:700;color:var(--acc)}
.rpbar{height:8px;border-radius:99px;background:var(--panel2);overflow:hidden;margin-bottom:10px}
.rpbar i{display:block;height:100%;background:var(--acc);border-radius:99px;transition:width .7s}
.rpsub{font-size:12.5px;color:var(--mut);margin:0 0 12px}
.nextch{width:100%;display:flex;align-items:center;gap:10px;padding:13px 16px;border-radius:14px;
  border:1px solid hsla(225,45%,22%,.3);background:hsla(225,45%,22%,.05);text-align:left;color:var(--ink)}
.nextch .nc-kicker{display:block;font-size:11px;letter-spacing:.08em;text-transform:uppercase;color:var(--mut);font-weight:500;margin-bottom:2px}
.nextch .nc-title{display:block;font-size:14.5px;font-weight:600;color:var(--ink)}
.nextch svg{color:var(--primary);flex:0 0 auto}
.rphint{font-size:12.5px;color:var(--mut);text-align:center;padding:6px 0 2px}
.votdcard{background:var(--panel);border:1px solid hsla(38,20%,70%,.45);border-radius:16px;padding:18px;
  box-shadow:0 1px 2px rgba(30,40,60,.05);text-align:left;cursor:default}
.votdcard blockquote{margin:0 0 8px;font-family:"Crimson Pro",Georgia,serif;font-size:17.5px;line-height:1.55;color:var(--ink);font-style:italic}
.votdcard blockquote.vne{font-family:"Noto Sans Devanagari",Inter,sans-serif;font-style:normal;font-size:14px;line-height:1.75;color:hsl(222,25%,28%)}
.votdcard .vref{font-size:12px;font-weight:600;color:var(--mut);margin:0 0 14px}
.votdcard .vdiv{height:1px;background:hsl(38,20%,88%);position:relative;margin:0 0 14px}
.votdcard .vdiv span{position:absolute;top:-9px;left:50%;transform:translateX(-50%);background:var(--panel);padding:0 10px;font-size:12px;color:var(--mut)}
.votd-lab{font-size:11px;font-weight:700;letter-spacing:.18em;color:var(--acc);text-transform:uppercase;margin:0 0 12px}
.qa-grid{display:grid;grid-template-columns:1fr 1fr;gap:10px}
.qa{display:flex;align-items:center;gap:12px;padding:13px;border-radius:16px;border:1px solid var(--line);background:var(--panel);text-align:left}
.qa .qi{width:40px;height:40px;border-radius:12px;display:flex;align-items:center;justify-content:center;flex:0 0 auto}
.qa .qi svg{width:20px;height:20px}
.qa b{font-size:14px;font-weight:600;color:var(--ink);display:block}
.qa small{font-size:11px;color:var(--mut)}
.prayadd{display:flex;gap:8px;margin-bottom:12px}
.prayadd input{font-family:inherit;font-size:13.5px;color:var(--ink);background:var(--panel);border:1px solid var(--line);border-radius:11px;padding:9px 12px;outline:none}
.prayadd input.pt{width:110px;flex:0 0 auto}
.prayadd input.pl{flex:1;min-width:0}
.prayadd button{width:38px;height:38px;border-radius:11px;background:var(--primary);color:#fff;font-size:20px;font-weight:700;display:flex;align-items:center;justify-content:center;flex:0 0 auto}
.prayrow{display:flex;align-items:center;gap:12px;padding:12px 14px;border-radius:14px;border:1px solid var(--line);background:var(--panel);margin-bottom:8px}
.prayrow time{font-size:15px;font-weight:700;font-variant-numeric:tabular-nums;width:52px;flex:0 0 auto;color:var(--ink)}
.prayrow span{flex:1;font-size:13.5px;color:var(--ink)}
.timechip{padding:6px 11px;border-radius:99px;border:1px solid var(--line);font-size:12px;font-weight:600;color:var(--mut)}
.timechip.on{background:var(--primary);color:#fff;border-color:var(--primary)}
.weekrow{display:flex;align-items:center;gap:12px;padding:10px 14px;border-radius:14px;border:1px solid var(--line);margin-bottom:6px;background:var(--panel)}
.weekrow.today{border-color:hsla(225,45%,22%,.4);background:hsla(225,45%,22%,.04)}
.weekrow b{font-size:12px;width:36px;flex:0 0 auto;color:var(--mut)}
.weekrow.today b{color:var(--primary);font-weight:700}
.weekrow p{flex:1;font-size:12px;color:hsl(222,15%,35%);margin:0;white-space:nowrap;overflow:hidden;text-overflow:ellipsis}
.weekrow span{font-size:10.5px;color:var(--dim);flex:0 0 auto}
.songcardhead{display:flex;align-items:center;gap:12px;background:var(--panel);border:1px solid var(--line);border-radius:16px;padding:12px 14px;margin-bottom:12px}
.songcardhead .stile{width:40px;height:40px;border-radius:12px;background:var(--grnsoft);display:flex;align-items:center;justify-content:center;color:var(--grn2);flex:0 0 auto}
.songcardhead h1{flex:1;margin:0;font-family:"Crimson Pro",Georgia,serif;font-size:19px;font-weight:700;color:var(--ink);text-align:left}
.songcardhead .iconb{background:none}
.bookpills{display:flex;gap:6px;background:var(--panel2);border-radius:14px;padding:4px;margin-bottom:12px}
.bookpills button{flex:1;padding:9px 4px;border-radius:10px;font-size:13.5px;font-weight:600;color:var(--mut);white-space:nowrap}
.bookpills button.on{background:var(--grn);color:#fff;box-shadow:0 1px 2px rgba(0,0,0,.15)}
.cnt{text-align:right;font-size:11.5px;color:var(--dim);margin:0 0 8px}
.ddwrap{position:relative}
.ddmenu{position:absolute;right:0;top:6px;z-index:70;background:var(--panel);border:1px solid var(--line);border-radius:14px;
  box-shadow:0 12px 34px rgba(20,30,50,.2);min-width:220px;overflow:hidden;padding:4px;text-align:left}
.ddmenu button{display:flex;align-items:center;gap:10px;width:100%;text-align:left;padding:11px 14px;font-size:14px;font-weight:500;color:var(--ink)}
.ddmenu button:hover,.ddmenu button.on{background:var(--panel2)}
.ddmenu .ddhd{padding:8px 14px 4px;font-size:10.5px;font-weight:700;letter-spacing:.08em;color:var(--dim);text-transform:uppercase}
.ddmenu.scroll{max-height:320px;overflow-y:auto}
.bhead2{display:flex;align-items:center;gap:8px;padding:10px 2px 6px}
.bpill{display:flex;align-items:center;gap:7px;padding:8px 13px;border-radius:12px;border:1px solid var(--line);background:var(--panel);font-size:13.5px;font-weight:600;color:var(--ink);max-width:60%}
.bpill svg{color:var(--mut);flex:0 0 auto}
.bpill .loc{flex:1;min-width:0;overflow:hidden;text-overflow:ellipsis;white-space:nowrap;text-align:left}
.bhead2 .sp{flex:1}
.bread{font-size:12px;color:var(--mut);padding:0 2px 8px}
.bkhero{text-align:center;padding:22px 0 8px}
.bkhero h1{margin:0;font-family:"Crimson Pro",Georgia,serif;font-size:clamp(30px,8vw,38px);font-weight:700;color:var(--ink)}
.bkhero p{margin:6px 0 0;color:var(--mut);font-size:14px}
.fpillrow{display:flex;gap:4px;background:var(--panel2);border-radius:16px;padding:4px;margin:4px 0 16px}
.fpillrow button{flex:1;padding:10px 4px;border-radius:12px;font-size:13px;font-weight:600;color:var(--mut);white-space:nowrap}
.fpillrow button.on{background:var(--panel);color:var(--ink);box-shadow:0 1px 3px rgba(20,30,50,.1)}
.fempty{text-align:center;padding:44px 0;color:var(--mut)}
.fempty svg{width:56px;height:56px;opacity:.35;margin-bottom:10px}
.fempty p{margin:0 0 14px;font-size:14.5px}
.gtitle{font-family:"Crimson Pro",Georgia,serif;font-weight:700;font-size:19px;padding:10px 2px 0;color:var(--ink)}
.noteglass{background:hsla(225,25%,50%,.06);border:1px solid var(--line);border-radius:14px;padding:12px 14px;font-size:12.5px;color:var(--mut);margin-bottom:12px}

</style>""", "reference chrome CSS appended")

# ── 10. Header HTML → reference ───────────────────────────────────────────────
sub("""  <div class="appbar" id="appbar">
    <div class="logo">S</div>
    <b>Scriptura<em>Tuna</em></b>
    <span class="grow"></span>
    <button id="themebtn" title="Theme"></button>
  </div>""",
"""  <div class="appbar" id="appbar">
    <button class="logob" id="logob" title="Home"><svg width="26" height="26" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.6" stroke-linecap="round" stroke-linejoin="round"><path d="M12 4v3"/><path d="M10.5 5.5h3"/><path d="M4 19.5V11a2 2 0 0 1 2-2h5v10.5H6a2 2 0 0 0-2 2z"/><path d="M20 19.5V11a2 2 0 0 0-2-2h-5v10.5h5a2 2 0 0 1 2 2z"/></svg></button>
    <button class="hsearch" id="hsearch"><svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><circle cx="11" cy="11" r="8"/><path d="m21 21-4.3-4.3"/></svg><span>Search Bible...</span></button>
    <button class="gearb" id="gearb" title="Settings"><svg width="21" height="21" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><path d="M12.22 2h-.44a2 2 0 0 0-2 2v.18a2 2 0 0 1-1 1.73l-.43.25a2 2 0 0 1-2 0l-.15-.08a2 2 0 0 0-2.73.73l-.22.38a2 2 0 0 0 .73 2.73l.15.1a2 2 0 0 1 1 1.72v.51a2 2 0 0 1-1 1.74l-.15.09a2 2 0 0 0-.73 2.73l.22.38a2 2 0 0 0 2.73.73l.15-.08a2 2 0 0 1 2 0l.43.25a2 2 0 0 1 1 1.73V20a2 2 0 0 0 2 2h.44a2 2 0 0 0 2-2v-.18a2 2 0 0 1 1-1.73l.43-.25a2 2 0 0 1 2 0l.15.08a2 2 0 0 0 2.73-.73l.22-.39a2 2 0 0 0-.73-2.73l-.15-.08a2 2 0 0 1-1-1.74v-.5a2 2 0 0 1 1-1.74l.15-.09a2 2 0 0 0 .73-2.73l-.22-.38a2 2 0 0 0-2.73-.73l-.15.08a2 2 0 0 1-2 0l-.43-.25a2 2 0 0 1-1-1.73V4a2 2 0 0 0-2-2z"/><circle cx="12" cy="12" r="3"/></svg></button>
  </div>""", "reference header HTML")

# ── 11. Tab bar → reference 7 tabs ────────────────────────────────────────────
old_tabbar = html[html.find('  <nav class="tabbar" id="tabbar">'): html.find("</nav>") + 6]
new_tabbar = """  <nav class="tabbar" id="tabbar">
    <button data-tab="daily" class="on">
      <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round"><circle cx="12" cy="12" r="4"/><path d="M12 2v2M12 20v2M4.9 4.9l1.4 1.4M17.7 17.7l1.4 1.4M2 12h2M20 12h2M4.9 19.1l1.4-1.4M17.7 6.3l1.4-1.4"/></svg>
      <span data-t="Home|गृह">Home</span>
    </button>
    <button data-tab="bible">
      <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round"><path d="M4 19.5A2.5 2.5 0 0 1 6.5 17H20"/><path d="M6.5 2H20v20H6.5A2.5 2.5 0 0 1 4 19.5v-15A2.5 2.5 0 0 1 6.5 2z"/></svg>
      <span data-t="Bible|बाइबल">Bible</span>
    </button>
    <button data-tab="songs">
      <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round"><path d="M9 18V5l12-2v13"/><circle cx="6" cy="18" r="3"/><circle cx="18" cy="16" r="3"/></svg>
      <span data-t="Songs|गीतहरू">Songs</span>
    </button>
    <button data-tab="friends">
      <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round"><path d="M16 21v-2a4 4 0 0 0-4-4H6a4 4 0 0 0-4 4v2"/><circle cx="9" cy="7" r="4"/><path d="M22 21v-2a4 4 0 0 0-3-3.87"/><path d="M16 3.13a4 4 0 0 1 0 7.75"/></svg>
      <span data-t="Friends|साथीहरू">Friends</span>
    </button>
    <button data-tab="chats">
      <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round"><path d="M7.9 20A9 9 0 1 0 4 16.1L2 22Z"/></svg>
      <span data-t="Chats|च्याट">Chats</span>
    </button>
    <button data-tab="video">
      <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round"><path d="m16 13 5.223 3.482a.5.5 0 0 0 .777-.416V7.87a.5.5 0 0 0-.752-.432L16 10.5"/><rect x="2" y="6" width="14" height="12" rx="2"/></svg>
      <span data-t="Group Call|ग्रुप कल">Group Call</span>
    </button>
    <button data-tab="guitar">
      <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round"><path d="M11.5 9.5 15 6l3-1 1-2 2 1-1 2-2 1-1 3-3.5 3.5"/><circle cx="9" cy="15" r="5.5"/><circle cx="9" cy="15" r="2"/></svg>
      <span data-t="Guitar|गिटार">Guitar</span>
    </button>
  </nav>"""
assert old_tabbar.count("<button") == 6, f"tabbar anchor mismatch: {old_tabbar[:120]}"
html = html.replace(old_tabbar, new_tabbar, 1)
print("ok: 7-tab reference tab bar")

sub("""<div id="sheet" style="position:relative;background:#161917;""",
"""<div id="sheet" style="position:relative;background:var(--panel);""", "overlay sheet light")

# ── 12. Extra icons (lucide-style, same stroke language) ─────────────────────
sub("""  fork:'<svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="#7dd3fc" stroke-width="1.8" stroke-linecap="round"><path d="M7 3v7a5 5 0 0 0 10 0V3"/><path d="M12 15v6"/><path d="M9 21h6"/></svg>'
};""",
"""  fork:'<svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round"><path d="M7 3v7a5 5 0 0 0 10 0V3"/><path d="M12 15v6"/><path d="M9 21h6"/></svg>',
  musici:'<svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><path d="M9 18V5l12-2v13"/><circle cx="6" cy="18" r="3"/><circle cx="18" cy="16" r="3"/></svg>',
  users:'<svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><path d="M16 21v-2a4 4 0 0 0-4-4H6a4 4 0 0 0-4 4v2"/><circle cx="9" cy="7" r="4"/><path d="M22 21v-2a4 4 0 0 0-3-3.87"/><path d="M16 3.13a4 4 0 0 1 0 7.75"/></svg>',
  msgcir:'<svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><path d="M7.9 20A9 9 0 1 0 4 16.1L2 22Z"/></svg>',
  videoi:'<svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><path d="m16 13 5.223 3.482a.5.5 0 0 0 .777-.416V7.87a.5.5 0 0 0-.752-.432L16 10.5"/><rect x="2" y="6" width="14" height="12" rx="2"/></svg>',
  handi:'<svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><path d="M18 11V6a2 2 0 0 0-4 0v5"/><path d="M14 10V4a2 2 0 0 0-4 0v6"/><path d="M10 10.5V6a2 2 0 0 0-4 0v8"/><path d="M18 8a2 2 0 1 1 4 0v6a8 8 0 0 1-8 8h-2c-2.8 0-4.5-.86-5.99-2.34l-3.6-3.6a2 2 0 0 1 2.83-2.82L7 15"/></svg>',
  bookmarki:'<svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><path d="m19 21-7-4-7 4V5a2 2 0 0 1 2-2h10a2 2 0 0 1 2 2v16z"/></svg>',
  sticky:'<svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><path d="M21 9V5a2 2 0 0 0-2-2H5a2 2 0 0 0-2 2v14a2 2 0 0 0 2 2h11l5-5V9Z"/><path d="M15 21v-4a2 2 0 0 1 2-2h4"/></svg>',
  columns:'<svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><rect width="18" height="18" x="3" y="3" rx="2"/><path d="M12 3v18"/></svg>',
  bell:'<svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><path d="M6 8a6 6 0 0 1 12 0c0 7 3 9 3 9H3s3-2 3-9"/><path d="M10.3 21a1.94 1.94 0 0 0 3.4 0"/></svg>',
  bellbig:'<svg width="32" height="32" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><path d="M6 8a6 6 0 0 1 12 0c0 7 3 9 3 9H3s3-2 3-9"/><path d="M10.3 21a1.94 1.94 0 0 0 3.4 0"/></svg>',
  clocki:'<svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><circle cx="12" cy="12" r="10"/><path d="M12 6v6l4 2"/></svg>',
  bookopen:'<svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><path d="M2 3h6a4 4 0 0 1 4 4v14a3 3 0 0 0-3-3H2z"/><path d="M22 3h-6a4 4 0 0 0-4 4v14a3 3 0 0 1 3-3h7z"/></svg>',
  trending:'<svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><path d="M22 7 13.5 15.5 8.5 10.5 2 17"/><path d="M16 7h6v6"/></svg>',
  searchi:'<svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><circle cx="11" cy="11" r="8"/><path d="m21 21-4.3-4.3"/></svg>',
  chevD:'<svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="m6 9 6 6 6-6"/></svg>',
  listi:'<svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round"><path d="M4 6h16M4 12h16M4 18h16"/></svg>',
  transl:'<svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><path d="m5 8 6 6"/><path d="m4 14 6-6 2-3"/><path d="M2 5h12"/><path d="M7 2h1"/><path d="m22 22-5-10-5 10"/><path d="M14 18h6"/></svg>',
  trash:'<svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><path d="M3 6h18"/><path d="M19 6v14a2 2 0 0 1-2 2H7a2 2 0 0 1-2-2V6"/><path d="M8 6V4a2 2 0 0 1 2-2h4a2 2 0 0 1 2 2v2"/></svg>',
  userplus:'<svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"><path d="M2 21v-2a4 4 0 0 1 4-4h6a4 4 0 0 1 4 4v2"/><circle cx="9" cy="7" r="4"/><path d="M19 8v6"/><path d="M22 11h-6"/></svg>'
};""", "ICONS2 reference icon set")

# ── 13. Helpers ───────────────────────────────────────────────────────────────
sub("""const L = (en, ne)=> S.appLang==="ne" ? ne : en;""",
"""const L = (en, ne)=> S.appLang==="ne" ? ne : en;
/* ── reference-chrome helpers ── */
function secRow(iconKey, label){
  const r=el("div","secrow");
  r.innerHTML=`${ICONS[iconKey]||""}<span>${label}</span>`;
  return r;
}
const RD_KEY="scriptura_chapters_read";
function getReadSet(){ try{ return new Set(JSON.parse(localStorage.getItem(RD_KEY)||"[]")); }catch{ return new Set(); } }
function markChapterRead(bookId, ch){
  const s=getReadSet(); const k=bookId+":"+ch;
  if(!s.has(k)){ s.add(k); try{ localStorage.setItem(RD_KEY, JSON.stringify([...s])); }catch{} }
}
function npDigits(n){ return String(n).replace(/\\d/g, d=>"०१२३४५६७८९"[d]); }
function totalChapters(){ return BIBLE_BOOKS.old_testament.concat(BIBLE_BOOKS.new_testament).reduce((s,b)=>s+(b.chapters||0),0); }
function nextUnread(){
  const s=getReadSet();
  for(const b of [...BIBLE_BOOKS.old_testament, ...BIBLE_BOOKS.new_testament]){
    for(let c=1;c<=b.chapters;c++){ if(!s.has(b.id+":"+c)) return {b,c}; }
  }
  return null;
}
const PRAYER_TIMES=["06:00","09:00","12:00","15:00","18:00","21:00"];
function getReminders(){ try{ return JSON.parse(localStorage.getItem("prayer_reminders")||"[]"); }catch{ return []; } }
function setReminders(list){ localStorage.setItem("prayer_reminders", JSON.stringify(list)); }""",
"reference helpers")

# ── 14. Light theme by default ────────────────────────────────────────────────
sub("""  { theme:"dark", appLang:"en", trans:"BSB", para:"NNRV", paraOn:false, font:17, lyrFont:19, keepAwake:false },""",
"""  { theme:"light", appLang:"en", trans:"BSB", para:"NNRV", paraOn:false, font:17, lyrFont:19, keepAwake:false },""",
"default theme light")

# ── 15. goTab: new tabs + appbar visibility + stagedark scoping ───────────────
sub("""function goTab(id, force){
  if(id===curTab && !force) return;
  const wasMusic = curTab==="guitar";
  curTab = id;
  stopTuner(); stopMetro(); stopScroll();
  overlayEl.style.display = "none";
  if(id!=="guitar"){ const sub=document.getElementById("subnav"); sub.innerHTML=""; sub.style.cssText=""; sub.className=""; }
  syncTabbar();
  ({daily:renderDaily, bible:renderBible, songs:renderSongs, guitar:renderGuitar, community:renderCommunity, settings:renderSettings})[id]();
}""",
"""function goTab(id, force){
  if(id===curTab && !force) return;
  curTab = id;
  stopTuner(); stopMetro(); stopScroll();
  overlayEl.style.display = "none";
  const sub=document.getElementById("subnav");
  if(id!=="guitar"){ sub.innerHTML=""; sub.style.cssText=""; sub.className=""; }
  view.classList.toggle("stagedark", id==="guitar");
  /* Reference layout: the search header shows on Home / Bible / Settings only */
  document.getElementById("appbar").style.display =
    (id==="daily"||id==="bible"||id==="settings") ? "flex" : "none";
  syncTabbar();
  ({daily:renderDaily, bible:renderBible, songs:renderSongs, guitar:renderGuitar,
    friends:renderFriends, chats:renderChats, video:renderVideo,
    prayer:renderPrayer, fav:renderFav, settings:renderSettings})[id]();
}""", "goTab reference nav")

# ── 16. Header button bindings (replace theme toggle) ────────────────────────
sub("""document.querySelectorAll("#tabbar button").forEach(b=>{ b.onclick = ()=>goTab(b.dataset.tab); });
const themebtn=document.getElementById("themebtn");
function themeIcon(){ themebtn.textContent = document.documentElement.dataset.theme==="light" ? "🌙" : "☀️"; }
themebtn.onclick = ()=>{ S.theme = document.documentElement.dataset.theme==="light" ? "dark" : "light"; applySettings(); themeIcon(); if(curTab==="settings") renderSettings(); };""",
"""document.querySelectorAll("#tabbar button").forEach(b=>{ b.onclick = ()=>goTab(b.dataset.tab); });
document.getElementById("hsearch").onclick = ()=> openSearch();
document.getElementById("logob").onclick = ()=> goTab("daily", true);
document.getElementById("gearb").onclick = ()=> goTab("settings");""",
"header bindings replace theme button")

sub("""applySettings();
lyricState.fontSize = S.lyrFont;
themeIcon();
renderDaily();""",
"""applySettings();
lyricState.fontSize = S.lyrFont;
renderDaily();""", "tail without themeIcon")

# ── 17. Chord pager JS → vertical ─────────────────────────────────────────────
sub("""  pager.onscroll = ()=>{
    const i = Math.round(pager.scrollLeft / pager.clientWidth);
    if(i !== CL.page){ CL.page = i; dots.querySelectorAll("i").forEach((d,j)=>d.classList.toggle("on", j===i)); }
  };""",
"""  pager.onscroll = ()=>{
    const i = Math.round(pager.scrollTop / pager.clientHeight);
    if(i !== CL.page){ CL.page = i; dots.querySelectorAll("i").forEach((d,j)=>d.classList.toggle("on", j===i)); }
  };""", "pager vertical scroll handler")
sub("""    if(idx>=0){ pager.scrollTo({left: idx*pager.clientWidth, behavior:"smooth"}); }""",
"""    if(idx>=0){ pager.scrollTo({top: idx*pager.clientHeight, behavior:"smooth"}); }""", "pager vertical dots")
sub("""`${vs.length} position${vs.length>1?"s":""} — swipe the diagram. Every note × 14 chord types × guitar / ukulele / bass / piano.`""",
"""`${vs.length} position${vs.length>1?"s":""} — slide the diagram vertically. Every note × 14 chord types × guitar / ukulele / bass / piano.`""",
"pager note text")

# ── 18. Mark chapters read while reading ──────────────────────────────────────
sub("""  B.verses=main; B.pverses=para; B.sel=null;
  renderRead();""",
"""  B.verses=main; B.pverses=para; B.sel=null;
  if(main.length>0) markChapterRead(B.book.id, B.chapter);
  renderRead();""", "mark chapter read")

# ── 19. Slim book list for the 3 reference pills ──────────────────────────────
sub("""const BOOKS_META = [
  { id:"bhajan", label:"Bhajan" },
  { id:"chorus", label:"Chorus" },
  { id:"kids",   label:"Baal Chorus" },
  { id:"songs",  label:"Others" }
];""",
"""const BOOKS_META = [
  { id:"bhajan", label:"Bhajan" },
  { id:"chorus", label:"Chorus" },
  { id:"kids",   label:"Baal Chorus" },
  { id:"songs",  label:"Others" }
];
/* Reference layout: only the 3 category pills are visible — "Others" and
   Artist-wise live in the 3-dots menu of the Songs card header. */
const BOOKS3 = BOOKS_META.filter(b=>b.id!=="songs");""", "BOOKS3 slim pills")

open(PATH, "w", encoding="utf-8").write(html)
print(f"Part 1 patched: {len(html):,} chars")

s = re.findall(r"<script>(.*?)</script>", html, re.S)[0]
open("/tmp/chk_web1.js", "w", encoding="utf-8").write(s)
r = subprocess.run(["node", "--check", "/tmp/chk_web1.js"], capture_output=True, text=True)
print("JS syntax:", "OK" if r.returncode == 0 else r.stderr[:600])
if r.returncode:
    sys.exit(1)
