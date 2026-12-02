#!/usr/bin/env python3
"""Port the new MetroPulse metronome, dark full-screen tuner and fitting chord
library from the React app into the web version (same engines, new views)."""
import re, subprocess, sys

PATH = "/home/z/my-project/download/scriptura-web/index.html"
html = open(PATH, encoding="utf-8").read()


def span_replace(html, start, end, new_text, label):
    i = html.find(start)
    assert i >= 0, f"FAIL [{label}]: start missing"
    j = html.find(end, i + len(start))
    assert j > i, f"FAIL [{label}]: end missing"
    return html[:i] + new_text + html[j:]


# ── 1. CSS ────────────────────────────────────────────────────────────────────
css = """
/* ── MetroPulse metronome / dark tuner / fitted chords ── */
.metrodark{background:radial-gradient(120% 90% at 50% 0%, #2a1b10 0%, #1c120b 55%, #150d08 100%);color:#ffddc0;border-radius:0;min-height:calc(100dvh - 118px);display:flex;flex-direction:column;align-items:center;padding:4px 0 10px}
.mdialwrap{flex:1 1 auto;min-height:120px;display:flex;align-items:center;justify-content:center;width:100%}
.mdialwrap svg{height:100%;width:auto;max-width:min(84vw,330px);display:block}
.mstep{display:flex;align-items:center;gap:14px;margin-top:2px}
.mstep .pm{width:46px;height:46px;border-radius:14px;background:rgba(255,255,255,.05);border:1px solid rgba(255,210,160,.15);color:#ffddc0;font-size:22px;font-weight:700}
.mstep input[type=range]{width:min(56vw,230px);accent-color:#ff8a3d;height:20px}
.mpres{display:flex;flex-wrap:wrap;gap:6px;justify-content:center;margin-top:10px;max-width:360px}
.mpres button{padding:5px 10px;border-radius:9px;font-size:11.5px;font-weight:600;background:rgba(255,255,255,.05);border:1px solid rgba(255,210,160,.12);color:rgba(255,221,192,.75)}
.mpres button.on{background:#ff8a3d;color:#1c120b;border-color:transparent}
.msigrow{display:flex;gap:6px;margin-top:12px}
.msigrow button{padding:6px 12px;border-radius:12px;font-size:12.5px;font-weight:600;background:rgba(255,255,255,.05);border:1px solid rgba(255,210,160,.12);color:rgba(255,221,192,.75)}
.msigrow button.on{background:#ff8a3d;color:#1c120b;border-color:transparent}
.msndrow{display:flex;gap:6px;margin-top:10px}
.msndrow button{padding:5px 12px;border-radius:10px;font-size:11.5px;font-weight:600;background:rgba(255,255,255,.05);border:1px solid rgba(255,210,160,.12);color:rgba(255,221,192,.7)}
.msndrow button.on{background:#ffd9b8;color:#1c120b;border-color:transparent}
.meq{display:flex;align-items:center;gap:8px;width:100%;padding:8px 18px 0}
.meq span{font-size:10px;color:rgba(255,221,192,.6);width:44px;text-align:right}
.meq span+input{flex:1}
.meq input[type=range]{flex:1;accent-color:#ff8a3d;height:14px}
.mfoot{display:flex;align-items:center;gap:18px;margin-top:auto;padding:10px 0 6px}
.mfoot .tap{padding:10px 16px;border-radius:99px;background:rgba(255,255,255,.05);border:1px solid rgba(255,210,160,.15);color:rgba(255,221,192,.8);font-size:12.5px;font-weight:600}
.mfoot .st{width:88px;text-align:center;font-size:11px;color:rgba(255,221,192,.5)}
.mplay{width:72px;height:72px;border-radius:99px;background:#ff8a3d;display:flex;align-items:center;justify-content:center;box-shadow:0 8px 30px rgba(255,138,61,.4)}
.mplay.on{background:#e0512f;box-shadow:0 8px 30px rgba(224,81,47,.45)}
/* dark tuner */
.tdark{background:radial-gradient(115% 85% at 50% 0%, #14202e 0%, #0c1420 58%, #080d16 100%);min-height:calc(100dvh - 118px);display:flex;flex-direction:column;color:#eef3f8}
.tdark .ttop2{display:flex;align-items:center;gap:8px;padding:12px 14px 6px}
.tdark .ttop2 .nm{flex:1;min-width:0;text-align:left}
.tdark .ttop2 .nm b{font-size:13px;color:rgba(255,255,255,.9);display:flex;align-items:center;gap:4px}
.tdark .ttop2 .nm span{font-size:11px;color:rgba(255,255,255,.45);display:block;white-space:nowrap;overflow:hidden;text-overflow:ellipsis}
.tdark .a4sel{background:#16222e;border:1px solid rgba(255,255,255,.1);color:#fff;font-size:11px;border-radius:8px;height:32px;padding:0 6px}
.tdark .autob{height:32px;padding:0 12px;border-radius:8px;font-size:11px;font-weight:700;background:#16222e;border:1px solid rgba(255,255,255,.1);color:rgba(255,255,255,.6)}
.tdark .autob.on{background:#22c55e;border-color:transparent;color:#fff}
.tdial{flex:1 1 auto;min-height:140px;display:flex;align-items:center;justify-content:center;padding:0 6px}
.tdial svg{height:100%;width:auto;max-width:min(92vw,360px)}
.sdotrow{display:flex;flex-wrap:wrap;gap:8px;justify-content:center;padding:2px 12px 6px}
.sdot{width:46px;height:46px;border-radius:99px;background:#131c2b;border:1px solid rgba(255,255,255,.1);color:rgba(255,255,255,.65);display:flex;flex-direction:column;align-items:center;justify-content:center}
.sdot b{font-size:15px;line-height:1}
.sdot i{font-size:8px;font-style:normal;opacity:.55;margin-top:1px}
.sdot.hit{background:#1b2739;border-color:rgba(52,211,153,.7);color:#34d399}
.sdot.lock{background:#10b981;border-color:#6ee7b7;color:#fff}
.tdark .microw{padding-bottom:12px}
.tdark .micb{width:64px;height:64px}
.tdark .forkb{width:44px;height:44px}
/* fitted chords */
.chlib{display:flex;flex-direction:column;height:calc(100dvh - 118px);overflow:hidden}
.chlib .chiprow{flex:0 0 auto}
.chrootrow{display:flex;gap:14px;overflow-x:auto;padding:2px 12px;flex:0 0 auto;scrollbar-width:none}
.chrootrow::-webkit-scrollbar{display:none}
.chrootrow button{flex:0 0 auto;font-family:'Crimson Pro',Georgia,serif;font-size:clamp(23px,7vw,32px);line-height:1.15;color:rgba(107,114,128,.55);font-weight:600}
.chrootrow button.on{color:var(--ink);font-weight:700}
.chtyperow{display:flex;gap:6px;overflow-x:auto;padding:6px 12px;flex:0 0 auto;border-bottom:1px solid var(--line);scrollbar-width:none}
.chtyperow::-webkit-scrollbar{display:none}
.chtyperow button{flex:0 0 auto;padding:5px 11px;border-radius:9px;font-size:12px;font-weight:600;background:rgba(100,116,139,.12);color:var(--dim)}
.chtyperow button.on{background:var(--grn);color:#fff}
.chstage{flex:1 1 auto;min-height:0;display:flex;flex-direction:column;align-items:center;justify-content:center;gap:4px;padding:4px 14px}
.chstage .cname{font-family:'Crimson Pro',Georgia,serif;font-weight:700;font-size:21px;color:var(--ink)}
.chstage .csvg{cursor:pointer;max-height:100%;display:flex}
.chstage .csvg svg{max-height:100%;width:auto;max-width:min(66vw,230px)}
.chstage .cfing{font-size:12px;color:var(--dim)}
.chfoot{flex:0 0 auto;display:flex;align-items:center;justify-content:space-between;padding:10px 18px;border-top:1px solid var(--line)}
.chfoot .cb{width:44px;height:44px;border-radius:14px;background:rgba(100,116,139,.12);border:1px solid var(--line);display:flex;align-items:center;justify-content:center;color:var(--ink)}
.chfoot .cb.on{background:rgba(34,197,94,.12);border-color:rgba(34,197,94,.4);color:var(--grn2)}
.chfoot .dots{display:flex;align-items:center;gap:6px}
.chfoot .dots i{width:8px;height:8px;border-radius:99px;background:rgba(100,116,139,.35);display:block}
.chfoot .dots i.on{width:10px;height:10px;background:var(--ink)}
</style>
"""
html = html.replace("</style>", css, 1)
print("ok: music CSS")

# ── 2. M state + TS_LIST + scheduleClick ─────────────────────────────────────
old_m = 'const M = {bpm:120, playing:false, tsIdx:2, beat:0, nextTime:0, timer:null, kind:"click", taps:[], flashTimers:[]};'
new_m = 'const M = {bpm:120, playing:false, tsIdx:2, beat:0, nextTime:0, timer:null, kind:"click", taps:[], flashTimers:[], sound:"wood", volume:.8, tone:1};'
assert html.count(old_m) == 1
html = html.replace(old_m, new_m, 1)
print("ok: M state")

old_ts = 'const TS_LIST = ["2/4","3/4","4/4","6/4"];'
new_ts = 'const TS_LIST = ["2/4","3/4","4/4","6/4","6/8"];'
assert html.count(old_ts) == 1
html = html.replace(old_ts, new_ts, 1)
print("ok: TS_LIST")

old_sched = html[html.find("function scheduleClick(time, accent){"):html.find("function tapTempo(){")]
new_sched = """function scheduleClick(time, accent){
  try{
    const ctx = getCtx();
    const conf = {wood:{f:950,t:"sine",d:.05,g:.5}, click:{f:1900,t:"square",d:.022,g:.32},
      rim:{f:2600,t:"triangle",d:.03,g:.4}, beep:{f:880,t:"sine",d:.12,g:.38}}[M.sound||"wood"]
      || {f:950,t:"sine",d:.05,g:.5};
    const o = ctx.createOscillator(), g = ctx.createGain();
    o.type = conf.t;
    o.frequency.value = conf.f * (M.tone||1) * (accent?1.32:1);
    g.gain.setValueAtTime(0, time);
    g.gain.linearRampToValueAtTime(conf.g*(accent?1.5:1)*(M.volume==null?.8:M.volume), time+.002);
    g.gain.exponentialRampToValueAtTime(.0001, time+conf.d+.02);
    o.connect(g); g.connect(ctx.destination);
    o.start(time); o.stop(time+conf.d+.08);
  }catch(e){}
}
"""
html = span_replace(html, "function scheduleClick(time, accent){", "function tapTempo(){", new_sched, "scheduleClick")

open(PATH, "w", encoding="utf-8").write(html)
print(f"Part A: {len(html):,} chars")
