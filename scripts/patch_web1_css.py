#!/usr/bin/env python3
"""Website version, part 1: light theme CSS + Bible/Social/Settings styles +
Bible data (66 books, verse counts) + bible API layer (whole-chapter-first
fetch with rate-limit backoff) + settings state + daily verse list."""
PATH = "/home/z/my-project/download/scriptura-web/index.html"
src = open(PATH).read()

CSS = r'''
/* ── light theme (music stages keep their dark palette via .stagedark) ── */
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
#app{max-width:760px}

/* ── app top bar ── */
.appbar{display:flex;align-items:center;gap:10px;padding:10px 16px;border-bottom:1px solid var(--line);
  background:rgba(13,15,14,.96);backdrop-filter:blur(8px);position:sticky;top:0;z-index:55}
[data-theme="light"] .appbar{background:rgba(255,255,255,.96)}
.appbar .logo{width:30px;height:30px;border-radius:9px;background:var(--grn);display:flex;align-items:center;justify-content:center;color:#fff;font-weight:800;font-size:15px;flex:0 0 auto}
.appbar b{font-size:16px;font-weight:800;letter-spacing:-.01em}
.appbar b em{font-style:normal;color:var(--grn2)}
.appbar .grow{flex:1}
.appbar button{color:var(--mut);display:flex;align-items:center}

/* ── daily view ── */
.dv-hero{padding:18px 2px 6px}
.dv-hero h2{margin:0;font-size:clamp(21px,6vw,26px);font-weight:800}
.dv-hero p{margin:3px 0 0;color:var(--mut);font-size:13px}
.card{background:var(--panel);border:1px solid var(--line);border-radius:16px;padding:16px;margin-bottom:12px}
.dv-card{position:relative;overflow:hidden}
.dv-card .badge{font-size:10.5px;font-weight:700;color:var(--grn2);letter-spacing:.08em;text-transform:uppercase}
.dv-card blockquote{margin:10px 0 8px;font-family:"Crimson Pro",Georgia,serif;font-size:19px;line-height:1.5;color:var(--ink)}
.dv-card .ref{font-size:13px;font-weight:700;color:var(--grn2)}
.dv-card .acts{display:flex;gap:8px;margin-top:12px}
.minib{display:flex;align-items:center;gap:6px;padding:7px 12px;border-radius:99px;background:rgba(255,255,255,.07);
  font-size:12px;font-weight:600;color:var(--ink)}
[data-theme="light"] .minib{background:rgba(10,20,12,.07)}
.minib.on{background:var(--grn);color:#fff}
.quickgrid{display:grid;grid-template-columns:repeat(2,1fr);gap:10px}
.quick{display:flex;align-items:center;gap:10px;background:var(--panel);border:1px solid var(--line);
  border-radius:14px;padding:13px 14px;text-align:left;color:var(--ink);font-size:13.5px;font-weight:600}
.quick .qi{width:34px;height:34px;border-radius:10px;background:var(--grnsoft);display:flex;align-items:center;justify-content:center;color:var(--grn2);flex:0 0 auto}
.statrow{display:flex;gap:10px;margin:2px 0 12px}
.stat{flex:1;background:var(--panel);border:1px solid var(--line);border-radius:14px;padding:12px;text-align:center}
.stat b{display:block;font-size:20px;font-weight:800}
.stat span{font-size:11px;color:var(--mut)}

/* ── bible view ── */
.bhead{display:flex;align-items:center;gap:8px;padding:12px 2px 8px;flex-wrap:wrap}
.bhead .loc{font-size:17px;font-weight:800;flex:1;min-width:0;white-space:nowrap;overflow:hidden;text-overflow:ellipsis}
.transrow{display:flex;gap:6px;overflow-x:auto;padding:2px 2px 10px;scrollbar-width:none}
.transrow::-webkit-scrollbar{display:none}
.tchip{flex:0 0 auto;padding:7px 12px;border-radius:12px;background:var(--panel);border:1px solid var(--line);
  font-size:12.5px;font-weight:700;color:var(--mut)}
.tchip.on{background:var(--grn);border-color:var(--grn);color:#fff}
.tchip small{display:block;font-size:9px;font-weight:600;opacity:.75}
.bksec{font-size:11px;font-weight:800;color:var(--dim);letter-spacing:.08em;text-transform:uppercase;margin:14px 2px 8px}
.bkgrid{display:grid;grid-template-columns:repeat(auto-fill,minmax(150px,1fr));gap:8px}
.bk{display:flex;align-items:center;justify-content:space-between;gap:6px;background:var(--panel);border:1px solid var(--line);
  border-radius:12px;padding:10px 12px;text-align:left;color:var(--ink)}
.bk b{font-size:13.5px;font-weight:600;white-space:nowrap;overflow:hidden;text-overflow:ellipsis}
.bk span{font-size:11px;color:var(--dim);flex:0 0 auto}
.chgrid{display:grid;grid-template-columns:repeat(auto-fill,minmax(52px,1fr));gap:8px}
.ch{aspect-ratio:1;border-radius:12px;background:var(--panel);border:1px solid var(--line);color:var(--ink);
  font-size:14px;font-weight:700;display:flex;align-items:center;justify-content:center}
.vs{padding:7px 0;font-size:var(--bfs,17px);line-height:1.75;color:var(--ink);cursor:pointer;border-radius:8px}
.vs .vn{display:inline-block;min-width:20px;margin-right:6px;font-size:.72em;font-weight:800;color:var(--grn2);vertical-align:.14em}
.vs.bmk .vn{color:#eab308}
.vs.sel{background:var(--grnsoft)}
.vspara{margin-top:6px;padding:8px 10px;border-left:2.5px solid var(--line);font-size:calc(var(--bfs,17px) - 2px);
  color:var(--mut);line-height:1.65}
.vact{display:flex;gap:8px;padding:8px 2px 4px;flex-wrap:wrap;align-items:center}
.audiorow{display:flex;align-items:center;gap:10px;margin:4px 0 10px}
.chapternav{display:flex;gap:10px;padding:14px 0 8px}
.chapternav button{flex:1;padding:12px;border-radius:14px;background:var(--panel);border:1px solid var(--line);font-weight:700;color:var(--ink);font-size:14px}
.srch{position:fixed;inset:0;z-index:95;background:rgba(0,0,0,.55);display:flex;align-items:flex-start;justify-content:center;padding:56px 14px}
.srchbox{width:100%;max-width:560px;background:var(--panel);border:1px solid var(--line);border-radius:16px;overflow:hidden;max-height:78vh;display:flex;flex-direction:column}
.srchbox .in{display:flex;align-items:center;gap:8px;padding:12px 14px;border-bottom:1px solid var(--line)}
.srchbox input{flex:1;background:none;border:none;outline:none;color:var(--ink);font-size:15px;font-family:inherit}
.srchres{overflow-y:auto;padding:6px 0}
.srchres .r{width:100%;text-align:left;padding:10px 14px;border-bottom:1px solid var(--line);color:var(--ink)}
.srchres .r b{font-size:12.5px;color:var(--grn2)}
.srchres .r p{margin:3px 0 0;font-size:13px;color:var(--mut);line-height:1.5;display:-webkit-box;-webkit-line-clamp:2;-webkit-box-orient:vertical;overflow:hidden}
.srchfoot{padding:9px 14px;font-size:11.5px;color:var(--dim);border-top:1px solid var(--line)}

/* ── guitar wrapper + community + settings ── */
.subpill{display:flex;gap:6px;padding:10px 2px}
.subpill button{flex:1;padding:9px;border-radius:12px;background:var(--panel);border:1px solid var(--line);font-size:13px;font-weight:700;color:var(--mut)}
.subpill button.on{background:var(--grn);border-color:var(--grn);color:#fff}
.frrow{display:flex;align-items:center;gap:12px;padding:12px 2px;border-bottom:1px solid var(--line)}
.avatar{width:40px;height:40px;border-radius:99px;background:linear-gradient(135deg,#22c55e,#0e7a3c);color:#fff;
  display:flex;align-items:center;justify-content:center;font-weight:800;flex:0 0 auto}
.frrow .fi{flex:1;min-width:0}
.frrow .fi b{display:block;font-size:14.5px}
.frrow .fi span{font-size:12px;color:var(--mut)}
.chatwrap{display:flex;flex-direction:column;gap:8px;padding:10px 0 4px}
.bub{max-width:78%;padding:9px 13px;border-radius:16px;font-size:14px;line-height:1.45}
.bub.me{align-self:flex-end;background:var(--grn);color:#fff;border-bottom-right-radius:5px}
.bub.them{align-self:flex-start;background:var(--panel);border:1px solid var(--line);color:var(--ink);border-bottom-left-radius:5px}
.bub time{display:block;font-size:9.5px;opacity:.65;margin-top:3px}
.callcard{text-align:center;padding:26px 16px}
.callcard .ca{width:92px;height:92px;border-radius:99px;margin:0 auto 14px;background:linear-gradient(135deg,#22c55e,#0e7a3c);
  display:flex;align-items:center;justify-content:center;color:#fff}
.setsec{background:var(--panel);border:1px solid var(--line);border-radius:16px;margin-bottom:14px;overflow:hidden}
.setsec h3{margin:0;padding:13px 16px 0;font-size:11px;font-weight:800;color:var(--dim);text-transform:uppercase;letter-spacing:.08em}
.setrow{display:flex;align-items:center;gap:12px;padding:13px 16px;border-top:1px solid var(--line)}
.setrow:first-of-type{border-top:none}
.setrow .si{width:32px;height:32px;border-radius:10px;background:var(--grnsoft);display:flex;align-items:center;justify-content:center;color:var(--grn2);flex:0 0 auto}
.setrow .st{flex:1;min-width:0}
.setrow .st b{display:block;font-size:14px;font-weight:600;color:var(--ink)}
.setrow .st span{display:block;font-size:11.5px;color:var(--mut);margin-top:1px}
.seg{display:flex;background:rgba(127,140,130,.15);border-radius:99px;padding:3px;gap:2px}
.seg button{padding:6px 12px;border-radius:99px;font-size:12px;font-weight:700;color:var(--mut)}
.seg button.on{background:var(--grn);color:#fff}
.stepb{display:flex;align-items:center;gap:8px}
.stepb button{width:30px;height:30px;border-radius:9px;background:var(--grn);color:#fff;font-size:16px;font-weight:800;display:flex;align-items:center;justify-content:center}
.stepb span{min-width:26px;text-align:center;font-weight:800;font-size:14px}
select.ssel{background:var(--panel2);color:var(--ink);border:1px solid var(--line);border-radius:10px;padding:8px 10px;font-size:13px;font-family:inherit;font-weight:600;max-width:200px}
'''

anchor = "</style>"
assert anchor in src
src = src.replace(anchor, CSS + "\n</style>", 1)
open(PATH, "w").write(src)
print("CSS added,", len(src))
