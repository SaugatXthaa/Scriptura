#!/usr/bin/env python3
"""
Web messenger patch: replaces the demo chats/friends stubs with a working
peer-to-peer messenger (PeerJS), adds audio/video calling, and fixes quick
access + scrollbar. Chat, friends, requests, profile, photos/videos/files,
emojis and stickers all travel directly between devices; the free PeerJS
cloud is only used for signaling. Calls reuse the same shared peer.
"""
import re, subprocess, sys

PATH = "/home/z/my-project/download/scriptura-web/index.html"
html = open(PATH, encoding="utf-8").read()


def sub(old, new, label):
    global html
    n = html.count(old)
    if n == 0 and new in html:
        print("skip:", label)
        return
    assert n == 1, f"FAIL [{label}]: {n}x"
    html = html.replace(old, new, 1)
    print("ok:", label)


# ── 1. CSS ────────────────────────────────────────────────────────────────────
sub("""
</style>""",
"""
/* ── messenger (P2P) ── */
.msrrow{display:flex;align-items:center;gap:11px;padding:9px 6px;border-radius:14px;cursor:pointer}
.msrrow:hover{background:var(--panel2)}
.mav{width:46px;height:46px;border-radius:99px;display:flex;align-items:center;justify-content:center;font-size:21px;flex-shrink:0;position:relative}
.mav .dot{position:absolute;right:-1px;bottom:-1px;width:13px;height:13px;border-radius:99px;background:#9aa3ad;border:2.5px solid var(--panel)}
.mav .dot.on{background:#22c55e}
.mfi{flex:1;min-width:0}
.mfi b{display:block;font-size:15px;color:var(--ink);white-space:nowrap;overflow:hidden;text-overflow:ellipsis}
.mfi span{display:block;font-size:12.5px;color:var(--dim);white-space:nowrap;overflow:hidden;text-overflow:ellipsis;margin-top:1px}
.mside{display:flex;flex-direction:column;align-items:flex-end;gap:3px;flex-shrink:0}
.mside time{font-size:10.5px;color:var(--dim)}
.munread{min-width:19px;height:19px;border-radius:99px;background:var(--grn);color:#fff;font-size:10.5px;font-weight:700;display:flex;align-items:center;justify-content:center;padding:0 5px}
.mchead{display:flex;align-items:center;gap:9px;padding:8px 4px 10px;border-bottom:1px solid var(--line);position:sticky;top:0;background:var(--panel);z-index:5}
.mchead b{font-size:15px;color:var(--ink)}
.mchead .st{font-size:11px;color:var(--dim)}
.mchead .st.on{color:#16a34a;font-weight:600}
.mmsgs{display:flex;flex-direction:column;gap:3px;padding:12px 2px 6px;height:calc(100dvh - 320px);min-height:280px;overflow-y:auto;scrollbar-width:thin;-webkit-overflow-scrolling:touch}
.mmsgs::-webkit-scrollbar{width:4px}
.mmsgs::-webkit-scrollbar-thumb{background:rgba(100,116,139,.4);border-radius:99px}
.mday{text-align:center;font-size:10.5px;color:var(--dim);margin:8px 0;background:var(--panel2);border-radius:99px;padding:3px 10px;align-self:center}
.bub2{max-width:82%;padding:8px 13px;border-radius:18px;font-size:14.5px;line-height:1.35;word-break:break-word;white-space:pre-wrap}
.bub2.me{align-self:flex-end;background:var(--grn);color:#fff;border-bottom-right-radius:6px}
.bub2.you{align-self:flex-start;background:var(--panel2);color:var(--ink);border-bottom-left-radius:6px}
.bub2 time{display:block;font-size:9.5px;opacity:.65;margin-top:3px;text-align:right}
.bubimg{max-width:82%;align-self:flex-end;display:flex;flex-direction:column;align-items:flex-end}
.bubimg.you{align-self:flex-start;align-items:flex-start}
.bubimg img,.bubimg video{max-width:100%;max-height:280px;border-radius:16px;display:block;background:#111}
.bigemoji{font-size:42px;line-height:1.15;padding:2px 4px}
.stk{width:96px;height:96px;padding:4px}
.mcomp{display:flex;align-items:flex-end;gap:6px;padding:8px 2px 4px;border-top:1px solid var(--line);position:sticky;bottom:0;background:var(--panel)}
.mcomp input{flex:1;min-width:0;height:42px;border-radius:99px;border:1px solid var(--line);background:var(--panel2);color:var(--ink);padding:0 14px;font-size:14.5px;font-family:inherit;outline:none}
.mcomp button{width:42px;height:42px;border-radius:99px;display:flex;align-items:center;justify-content:center;color:var(--grn2);flex-shrink:0}
.mcomp button.send{background:var(--grn);color:#fff}
.mpanel{border-top:1px solid var(--line);padding:8px 4px;display:flex;gap:6px;overflow-x:auto}
.mpanel.stickers{display:grid;grid-template-columns:repeat(6,1fr);gap:6px;overflow-y:auto;max-height:180px}
.mpanel button{flex-shrink:0}
.mpanel .em{font-size:24px;padding:6px;border-radius:10px}
.mpanel .em:hover{background:var(--panel2)}
.mpanel .stk{width:56px;height:56px;padding:3px;border-radius:12px}
.mpanel .stk:hover{background:var(--panel2)}
.attitem{display:flex;flex-direction:column;align-items:center;gap:4px;padding:8px 12px;border-radius:14px;font-size:10.5px;color:var(--dim);background:var(--panel2)}
.mycard{display:flex;align-items:center;gap:12px;background:var(--panel);border:1px solid var(--line);border-radius:16px;padding:14px;margin-bottom:14px}
.segrow{display:flex;gap:6px;margin:10px 0 12px}
.segrow button{flex:1;padding:9px 10px;border-radius:12px;background:var(--panel2);font-size:13px;font-weight:600;color:var(--dim)}
.segrow button.on{background:var(--grn);color:#fff}
.addrow{display:flex;gap:8px;margin-bottom:12px}
.addrow input{flex:1;min-width:0;height:44px;border-radius:12px;border:1px solid var(--line);background:var(--panel2);color:var(--ink);padding:0 12px 0 30px;font-size:14px;font-family:inherit;outline:none}
.addrow button{padding:0 16px;border-radius:12px;background:var(--grn);color:#fff;font-weight:700;font-size:13.5px;display:flex;align-items:center;gap:6px}
.modal{position:fixed;inset:0;z-index:90;background:rgba(0,0,0,.45);display:flex;align-items:center;justify-content:center;padding:18px}
.modal .box{background:var(--panel);border-radius:20px;padding:18px;width:100%;max-width:360px;max-height:80dvh;overflow-y:auto}
.avgrid{display:grid;grid-template-columns:repeat(8,1fr);gap:4px;margin:8px 0 10px}
.avgrid button{font-size:20px;padding:5px;border-radius:9px}
.avgrid button.on{background:var(--grnsoft);outline:1.5px solid var(--grn2)}
.colrow{display:flex;gap:8px;margin-bottom:10px}
.colrow button{width:26px;height:26px;border-radius:99px}
.colrow button.on{outline:2px solid var(--grn2);outline-offset:2px}
/* call overlay */
.callov{position:fixed;inset:0;z-index:95;background:hsla(225,25%,12%,.97);display:flex;flex-direction:column;align-items:center;justify-content:center;color:#fff}
.callov .rvideo{position:absolute;inset:0;width:100%;height:100%;object-fit:cover}
.callov .lvideo{position:absolute;right:14px;bottom:110px;width:110px;border-radius:14px;border:1px solid rgba(255,255,255,.25);z-index:2}
.callov .ctr{position:relative;z-index:2;text-align:center}
.callov .av{width:92px;height:92px;border-radius:99px;background:rgba(255,255,255,.12);display:flex;align-items:center;justify-content:center;font-size:42px;margin:0 auto 14px}
.callov .nm{font-size:20px;font-weight:700}
.callov .sub{font-size:13px;color:rgba(255,255,255,.6);margin-top:6px}
.callov .btns{position:relative;z-index:2;display:flex;gap:16px;margin-top:34px}
.callov .btns button{width:60px;height:60px;border-radius:99px;display:flex;align-items:center;justify-content:center;font-size:22px}
.cbtn{background:rgba(255,255,255,.12)}
.cbtn.on{background:#ef4444}
.cbtn.go{background:#22c55e}
.cbtn.end{background:#ef4444}
.mprog{font-size:10.5px;color:var(--dim);margin-top:2px}
.wrap{scrollbar-width:thin;scrollbar-color:rgba(100,116,139,.45) transparent;-webkit-overflow-scrolling:touch}
.wrap::-webkit-scrollbar{width:4px}
.wrap::-webkit-scrollbar-thumb{background:rgba(100,116,139,.45);border-radius:99px}

</style>""", "messenger CSS")

# ── 2. Remove Side by Side from Home Quick Access ─────────────────────────────
sub("""    {ic:"columns", col:"#22c55e", bg:"var(--grnsoft)", label:L("Side by Side","साइड बाइ साइड"), go:()=>{ S.paraOn=true; applySettings(); B.page=B.book?"read":"books"; goTab("bible", true); }},
    {ic:"musici", col:"#16a34a", bg:"var(--grnsoft)", label:L("Chords Library","कॉर्ड लाइब्रेरी"), go:()=>goTab("chords")},
    {ic:"clocki", col:"#9333ea", bg:"rgba(147,51,234,.1)", label:L("Metronome","मेट्रोनोम"), go:()=>goTab("metro")},
  ];""",
"""    {ic:"musici", col:"#16a34a", bg:"var(--grnsoft)", label:L("Chords Library","कॉर्ड लाइब्रेरी"), go:()=>goTab("chords")},
    {ic:"clocki", col:"#9333ea", bg:"rgba(147,51,234,.1)", label:L("Metronome","मेट्रोनोम"), go:()=>goTab("metro")},
  ];""",
"quick access: drop side-by-side")

open(PATH, "w", encoding="utf-8").write(html)
print(f"Part A patched: {len(html):,} chars")

s = re.findall(r"<script>(.*?)</script>", html, re.S)[0]
open("/tmp/chk_web4.js", "w", encoding="utf-8").write(s)
r = subprocess.run(["node", "--check", "/tmp/chk_web4.js"], capture_output=True, text=True)
print("JS syntax:", "OK" if r.returncode == 0 else r.stderr[:600])
if r.returncode:
    sys.exit(1)
