#!/usr/bin/env python3
"""
Same-UI patch part 3 (GuitarTuna round):

- Artist-wise already OK on web (bug was React-side) — verified separately.
- Guitar tab = full-screen, non-scrollable tuner (no sub-header tabs).
- Chords library + Metronome become standalone pages opened from Home →
  Quick Access; chords page fills the viewport and ONLY the diagram pager
  scrolls vertically.
- Metronome rebuilt same-to-same with the reference screenshot: beat dots,
  giant serif BPM number, slider, BPM preset chips, Time-sig chips, navy
  round play button (red while playing), tap tempo.
- Chord library fonts sized like GuitarTuna (huge root letters / types).
- Songs list font bumped.
- In-app song media: 🎵 plays the song's mp3 instantly with a seekable
  player bar (times + slider); 📹 embeds YouTube inline in a floating
  panel — nothing opens externally.
- Chord audio: richer pluck synth (dual-layer + body lowpass), fret-accurate
  pitches per voicing (already exact), louder master.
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
    assert n == 1, f"FAIL [{label}]: anchor {n}x"
    html = html.replace(old, new, 1)
    print("ok:", label)


def sub_span(start_marker, end_marker, new_text, label):
    """Replace [start of start_marker, start of end_marker) — used for whole functions."""
    global html
    i = html.find(start_marker)
    assert i >= 0, f"FAIL [{label}]: start anchor missing"
    j = html.find(end_marker, i)
    assert j > i, f"FAIL [{label}]: end anchor missing"
    if new_text in html[i:j]:
        print("skip:", label)
        return
    html = html[:i] + new_text + html[j:]
    print("ok:", label)


# ── 1. Songs list font bump ───────────────────────────────────────────────────
sub(""".songrow .ti{font-weight:700;font-size:15px}""",
""".songrow .ti{font-weight:700;font-size:16.5px}""", "song title font")
sub(""".songrow .meta{font-size:11.5px;color:var(--mut);margin-top:2px}""",
""".songrow .meta{font-size:12.5px;color:var(--mut);margin-top:2px}""", "song meta font")

# ── 2. Chord library fonts like GuitarTuna ────────────────────────────────────
sub(""".rootrow{display:flex;align-items:center;gap:clamp(16px,5vw,30px);overflow-x:auto;padding:14px 2px 13px;scrollbar-width:none;border-bottom:1px solid var(--line)}
.rootrow::-webkit-scrollbar{display:none}
.rootrow button{flex:0 0 auto;font-size:clamp(30px,9vw,42px);color:#828a85;font-family:Georgia,serif;line-height:1;font-weight:600}""",
""".rootrow{display:flex;align-items:baseline;gap:clamp(14px,4.5vw,26px);overflow-x:auto;padding:14px 2px 13px;scrollbar-width:none;border-bottom:1px solid var(--line)}
.rootrow::-webkit-scrollbar{display:none}
.rootrow button{flex:0 0 auto;font-size:clamp(40px,13vw,62px);color:#828a85;font-family:Georgia,serif;line-height:1;font-weight:600}""",
"rootrow GuitarTuna size")
sub(""".typerow{display:flex;align-items:center;gap:clamp(18px,5.5vw,34px);overflow-x:auto;padding:13px 2px;scrollbar-width:none;border-bottom:1px solid var(--line)}
.typerow::-webkit-scrollbar{display:none}
.typerow button{flex:0 0 auto;font-size:clamp(22px,6.5vw,32px);color:#828a85;font-family:Georgia,serif;line-height:1}""",
""".typerow{display:flex;align-items:center;gap:clamp(16px,5vw,30px);overflow-x:auto;padding:13px 2px;scrollbar-width:none;border-bottom:1px solid var(--line)}
.typerow::-webkit-scrollbar{display:none}
.typerow button{flex:0 0 auto;font-size:clamp(24px,7.5vw,40px);color:#828a85;font-family:Georgia,serif;line-height:1}""",
"typerow GuitarTuna size")

# ── 3. CSS for new pages / players (append before </style>) ───────────────────
sub("""
</style>""",
"""
/* ── guitar tools pages ── */
.chordfit{display:flex;flex-direction:column;overflow:hidden;padding-bottom:10px}
.chordfit .pager{flex:1;min-height:240px;height:auto}
.stagedark .pghead{background:rgba(13,15,14,.96);color:var(--ink);border-bottom-color:rgba(255,255,255,.08)}
.stagedark .pghead b{color:var(--ink)}
.stagedark .pghead .iconb{background:rgba(255,255,255,.07)}
/* metronome — reference layout */
.metrofit{display:flex;flex-direction:column;align-items:center;padding:8px 16px 20px}
.mdots{display:flex;gap:12px;margin:18px 0 4px}
.mdots i{width:30px;height:30px;border-radius:99px;background:var(--panel2);transition:background .1s}
.mdots i.on{background:var(--primary)}
.bpmbig{text-align:center;margin:10px 0 16px}
.bpmbig b{display:block;font-family:"Crimson Pro",Georgia,serif;font-size:clamp(56px,17vw,84px);line-height:1;font-weight:700;color:var(--ink);font-variant-numeric:tabular-nums}
.bpmbig span{font-size:15px;color:var(--mut)}
.mslider{-webkit-appearance:none;appearance:none;width:100%;max-width:420px;height:6px;border-radius:99px;
  background:linear-gradient(90deg,var(--primary) var(--fill,50%),var(--panel2) var(--fill,50%));outline:none;margin:0 0 18px}
.mslider::-webkit-slider-thumb{-webkit-appearance:none;width:26px;height:26px;border-radius:99px;background:#fff;
  border:1px solid var(--line);box-shadow:0 1px 4px rgba(0,0,0,.25);cursor:pointer}
.mslider::-moz-range-thumb{width:26px;height:26px;border-radius:99px;background:#fff;border:1px solid var(--line);cursor:pointer}
.mchips{display:flex;gap:8px;flex-wrap:wrap;justify-content:center;margin:0 0 14px}
.mchip{padding:8px 14px;border-radius:12px;background:var(--panel2);font-size:13.5px;font-weight:600;color:var(--mut)}
.mchip.on{background:var(--primary);color:#fff}
.tslab{font-size:12.5px;color:var(--mut);align-self:center;margin-right:2px}
.mplay{width:64px;height:64px;border-radius:99px;background:var(--primary);display:flex;align-items:center;justify-content:center;
  margin:8px 0 8px;box-shadow:0 6px 18px hsla(225,45%,22%,.35)}
.mplay.on{background:var(--red)}
.mtap{font-size:12px;font-weight:600;color:var(--mut);padding:7px 14px;border-radius:99px;background:var(--panel2)}
/* in-app song media */
.lh-media{display:flex;gap:8px;padding:2px 2px 8px}
.lh-media button{width:34px;height:34px;border-radius:10px;background:var(--grnsoft);color:var(--grn2);
  display:flex;align-items:center;justify-content:center}
.aplayer{position:absolute;left:10px;right:10px;bottom:calc(72px + env(safe-area-inset-bottom));z-index:80;display:flex;align-items:center;gap:10px;
  background:rgba(18,20,19,.94);backdrop-filter:blur(10px);border:1px solid rgba(255,255,255,.1);border-radius:16px;padding:10px 12px;color:#eef3ee}
.aplayer button{color:#eef3ee;display:flex;align-items:center}
.aplayer .apt{font-size:11.5px;font-weight:600;font-variant-numeric:tabular-nums;color:#cfd6d1;min-width:36px;text-align:center}
.aplayer input[type=range]{-webkit-appearance:none;appearance:none;flex:1;min-width:0;height:5px;border-radius:99px;background:#3a4140;outline:none}
.aplayer input[type=range]::-webkit-slider-thumb{-webkit-appearance:none;width:16px;height:16px;border-radius:99px;background:#fff;cursor:pointer}
.vpanel{position:absolute;left:10px;right:10px;bottom:calc(72px + env(safe-area-inset-bottom));z-index:80;
  background:rgba(18,20,19,.97);border:1px solid rgba(255,255,255,.1);border-radius:16px;overflow:hidden;color:#eef3ee}
.vphead{display:flex;align-items:center;gap:8px;padding:8px 12px}
.vphead b{flex:1;font-size:13.5px;white-space:nowrap;overflow:hidden;text-overflow:ellipsis}
.vphead button{color:#eef3ee;font-size:15px;padding:4px 8px}
.vpframe{position:relative;width:100%;padding-top:56.25%;background:#000}
.vpframe iframe{position:absolute;inset:0;width:100%;height:100%;border:0}

</style>""", "media + metro + chordfit CSS")

# ── 4. Guitar tab = full-screen tuner; standalone Chords / Metronome pages ────
NEW_GUITAR = """function renderGuitar(){
  curTab="guitar"; syncTabbar();
  scrollWrap().scrollTop=0;
  /* Full-screen tuner: the Guitar tab IS the tuner. Chord library and
     Metronome live in Home → Quick Access as their own pages. */
  renderTuner();
}
function renderChordsPage(){
  curTab="chords"; syncTabbar();
  document.getElementById("subnav").innerHTML="";
  view.classList.add("stagedark");
  view.classList.add("chordfit");
  view.innerHTML="";
  scrollWrap().scrollTop=0;
  const head=el("div","pghead");
  head.innerHTML=`<button id="pgback">${ICONS.back}</button><b>${L("Chord library","कॉर्ड लाइब्रेरी")}</b>
    <button class="iconb" id="flattog" style="margin-left:auto">${CL.flat?"♯":"♭"}</button>`;
  head.querySelector("#pgback").onclick=()=>goTab("daily", true);
  head.querySelector("#flattog").onclick=()=>{ CL.flat=!CL.flat; CL.page=0; renderChordsPage(); };
  view.appendChild(head);
  renderChords();
}
function renderMetroPage(){
  curTab="metro"; syncTabbar();
  document.getElementById("subnav").innerHTML="";
  view.classList.remove("stagedark");
  view.classList.remove("chordfit");
  view.innerHTML="";
  scrollWrap().scrollTop=0;
  const head=el("div","pghead");
  head.innerHTML=`<button id="pgback">${ICONS.back}</button><b>${L("Metronome","मेट्रोनोम")}</b><span class="sp"></span>`;
  head.querySelector("#pgback").onclick=()=>goTab("daily", true);
  view.appendChild(head);
  renderMetro();
}

"""
sub_span("function renderGuitar(){", "/* ══════════ SETTINGS VIEW ══════════ */", NEW_GUITAR, "fullscreen tuner + chords/metro pages")

# ── 5. Metronome rebuilt to the reference layout ──────────────────────────────
NEW_METRO = """function renderMetro(){
  stopTuner(); stopMetro();
  view.innerHTML="";
  scrollWrap().scrollTop=0;
  /* Reference layout: beat dots · giant BPM · slider · presets · time sig · play */
  const wrap=el("div","metrofit");
  const dots=el("div","mdots");
  const big=el("div","bpmbig");
  big.innerHTML=`<b id="bpnum">${M.bpm}</b><span>BPM</span>`;
  const sl=el("input","mslider");
  sl.type="range"; sl.min="30"; sl.max="240"; sl.step="1"; sl.value=M.bpm;
  const setFill=()=> sl.style.setProperty("--fill", (((M.bpm-30)/210)*100).toFixed(1)+"%");
  setFill();
  sl.oninput=()=>{ M.bpm=parseInt(sl.value,10)||120; setFill(); syncChips(); updateMetro(); };
  const chips=el("div","mchips");
  [60,80,100,120,140,160,180].forEach(p=>{
    const c=el("button","mchip"+(M.bpm===p?" on":""), String(p));
    c.onclick=()=>{ M.bpm=p; sl.value=p; setFill(); syncChips(); updateMetro(); };
    chips.appendChild(c);
  });
  const tsrow=el("div","mchips");
  tsrow.appendChild(el("span","tslab",L("Time sig:","ताल:")));
  ["2/4","3/4","4/4","6/4"].forEach(t=>{
    const c=el("button","mchip"+(TS_LIST[M.tsIdx]===t?" on":""), t);
    c.onclick=()=>{ const i=TS_LIST.indexOf(t); if(i>=0){ M.tsIdx=i; M.beat=0; syncChips(); if(mRefs.drawDots) mRefs.drawDots(); } };
    tsrow.appendChild(c);
  });
  const playBtn=el("button","mplay"+(M.playing?" on":""));
  playBtn.innerHTML=metroPlayIcon();
  playBtn.onclick=()=>toggleMetro();
  const tap=el("button","mtap",L("Tap tempo","ट्याप टेम्पो"));
  tap.onclick=()=>tapTempo();
  wrap.append(dots, big, sl, chips, tsrow, playBtn, tap);
  view.appendChild(wrap);
  function syncChips(){
    [...chips.querySelectorAll("button")].forEach(c=>c.classList.toggle("on", parseInt(c.textContent,10)===M.bpm));
    [...tsrow.querySelectorAll("button")].forEach(c=>c.classList.toggle("on", c.textContent===TS_LIST[M.tsIdx]));
  }
  function drawDots(){
    const beats=TS_BEATS[TS_LIST[M.tsIdx]];
    dots.innerHTML="";
    for(let i=0;i<beats;i++){ dots.appendChild(el("i", (i===M.beat%beats && M.playing)?"on":"")); }
  }
  mRefs={bpnum:big.querySelector("#bpnum"), play:playBtn, drawDots, _playIcon:metroPlayIcon};
  drawDots();
  updateMetro();
}
function metroPlayIcon(){
  return M.playing
    ? `<svg width="24" height="24" viewBox="0 0 24 24" fill="#fff"><path d="M7 5h4v14H7zM13 5h4v14h-4z"/></svg>`
    : `<svg width="24" height="24" viewBox="0 0 24 24" fill="#fff"><path d="M8 5v14l11-7z"/></svg>`;
}
"""
sub_span("function renderMetro(){", "function updateMetro(){", NEW_METRO, "reference metronome")

sub("""  mRefs.play.innerHTML = mRefs._playIcon();""",
"""  mRefs.play.innerHTML = mRefs._playIcon();
  if(mRefs.play.classList) mRefs.play.classList.toggle("on", M.playing);""",
"play button state class")

sub("""const TS_LIST = ["4/4","3/4","2/4","6/8","5/4"];
const TS_BEATS = {"4/4":4,"3/4":3,"2/4":2,"6/8":6,"5/4":5};
const M = {bpm:120, playing:false, tsIdx:0,""",
"""const TS_LIST = ["2/4","3/4","4/4","6/4"];
const TS_BEATS = {"2/4":2,"3/4":3,"4/4":4,"6/4":6,"6/8":6,"5/4":5};
const M = {bpm:120, playing:false, tsIdx:2,""", "time signature list")

# ── 6. Chord page: ♭ toggle lives in the pghead now ───────────────────────────
sub("""  /* page header with ♭/♯ enharmonic toggle (like the reference app) */
  const clhead = el("div","clhead");
  clhead.innerHTML = `<span class="sp"></span><b>Chord library</b><button id="flattog" title="Switch sharp / flat names">${CL.flat?"♯":"♭"}</button>`;
  clhead.querySelector("#flattog").onclick = ()=>{ CL.flat = !CL.flat; CL.page = 0; renderChords(); };
  view.appendChild(clhead);
""", "", "remove internal chord header")

# ── 7. goTab: new pages + close media ─────────────────────────────────────────
sub("""  view.classList.toggle("stagedark", id==="guitar");""",
"""  view.classList.toggle("stagedark", id==="guitar"||id==="chords");
  view.classList.toggle("chordfit", id==="chords");""", "goTab stagedark/chordfit")
sub("""  stopTuner(); stopMetro(); stopScroll();
  overlayEl.style.display = "none";""",
"""  stopTuner(); stopMetro(); stopScroll(); closeSongMedia();
  overlayEl.style.display = "none";""", "goTab closeSongMedia")
sub("""  ({daily:renderDaily, bible:renderBible, songs:renderSongs, guitar:renderGuitar,
    friends:renderFriends, chats:renderChats, video:renderVideo,
    prayer:renderPrayer, fav:renderFav, settings:renderSettings})[id]();""",
"""  ({daily:renderDaily, bible:renderBible, songs:renderSongs, guitar:renderGuitar,
    chords:renderChordsPage, metro:renderMetroPage,
    friends:renderFriends, chats:renderChats, video:renderVideo,
    prayer:renderPrayer, fav:renderFav, settings:renderSettings})[id]();""",
"goTab map chords/metro")

# ── 8. Home Quick Access: add Chords Library + Metronome ──────────────────────
sub("""    {ic:"columns", col:"#22c55e", bg:"var(--grnsoft)", label:L("Side by Side","साइड बाइ साइड"), go:()=>{ S.paraOn=true; applySettings(); B.page=B.book?"read":"books"; goTab("bible", true); }},
  ];""",
"""    {ic:"columns", col:"#22c55e", bg:"var(--grnsoft)", label:L("Side by Side","साइड बाइ साइड"), go:()=>{ S.paraOn=true; applySettings(); B.page=B.book?"read":"books"; goTab("bible", true); }},
    {ic:"musici", col:"#16a34a", bg:"var(--grnsoft)", label:L("Chords Library","कॉर्ड लाइब्रेरी"), go:()=>goTab("chords")},
    {ic:"clocki", col:"#9333ea", bg:"rgba(147,51,234,.1)", label:L("Metronome","मेट्रोनोम"), go:()=>goTab("metro")},
  ];""",
"quick access chords+metronome tiles")

# ── 9. In-app song media helpers ──────────────────────────────────────────────
sub("""const COMM={tab:"friends", friend:null, open:false};""",
"""const COMM={tab:"friends", friend:null, open:false};

/* ── in-app song media: audio plays in the app with a seekable player bar;
   video embeds YouTube inline — nothing opens externally ── */
let songAudio=null;
function closeSongMedia(){
  if(songAudio){ try{ songAudio.pause(); }catch{} songAudio=null; }
  const a=document.getElementById("aplayer"); if(a) a.remove();
  const v=document.getElementById("vpanel"); if(v) v.remove();
}
function fmtTime(s){
  s=Math.max(0, Math.floor(s||0));
  return Math.floor(s/60)+":"+String(s%60).padStart(2,"0");
}
function ytId(url){
  const m=String(url||"").match(/(?:youtu\\.be\\/|v=|shorts\\/|embed\\/)([A-Za-z0-9_-]{11})/);
  return m ? m[1] : null;
}
function openSongAudio(e){
  closeSongMedia();
  const bar=el("div","aplayer"); bar.id="aplayer";
  bar.innerHTML=`<button id="apx">${ICONS.back}</button>
    <button id="aplay" aria-label="Play/Pause"></button>
    <span class="apt" id="apt0">0:00</span>
    <input type="range" id="apseek" min="0" max="1000" value="0">
    <span class="apt" id="apt1">--:--</span>`;
  document.getElementById("app").appendChild(bar);
  const au=new Audio(); au.src=e.au; au.preload="metadata"; songAudio=au;
  const btn=bar.querySelector("#aplay");
  const setIcon=()=>{ btn.innerHTML = au.paused
    ? `<svg width="20" height="20" viewBox="0 0 24 24" fill="currentColor"><path d="M8 5v14l11-7z"/></svg>`
    : `<svg width="20" height="20" viewBox="0 0 24 24" fill="currentColor"><path d="M7 5h4v14H7zM13 5h4v14h-4z"/></svg>`; };
  btn.onclick=()=>{ if(au.paused) au.play().catch(()=>toast(L("Could not play this audio","यो अडियो बजाउन सकिएन"))); else au.pause(); };
  bar.querySelector("#apx").onclick=()=>closeSongMedia();
  const seek=bar.querySelector("#apseek");
  let seeking=false;
  seek.oninput=()=>{ seeking=true; bar.querySelector("#apt0").textContent=fmtTime(seek.value/1000*(au.duration||0)); };
  seek.onchange=()=>{ if(au.duration) au.currentTime=seek.value/1000*au.duration; seeking=false; };
  au.addEventListener("loadedmetadata", ()=>{ bar.querySelector("#apt1").textContent=fmtTime(au.duration); });
  au.addEventListener("timeupdate", ()=>{
    if(!seeking && au.duration){
      seek.value=Math.round(au.currentTime/au.duration*1000);
      bar.querySelector("#apt0").textContent=fmtTime(au.currentTime);
    }
  });
  au.addEventListener("ended", ()=>{ seek.value=0; bar.querySelector("#apt0").textContent="0:00"; setIcon(); });
  au.addEventListener("play", setIcon);
  au.addEventListener("pause", setIcon);
  au.play().catch(()=>toast(L("Could not play this audio","यो अडियो बजाउन सकिएन")));
  setIcon();
}
function openSongVideo(e){
  const id=ytId(e.v);
  if(!id){ window.open(e.v, "_blank", "noopener"); return; }
  closeSongMedia();
  const pan=el("div","vpanel"); pan.id="vpanel";
  pan.innerHTML=`<div class="vphead"><b>${songTitle(e)}</b><button id="vpx">✕</button></div>
    <div class="vpframe"><iframe src="https://www.youtube-nocookie.com/embed/${id}?autoplay=1&rel=0&playsinline=1" allow="autoplay; encrypted-media; picture-in-picture" allowfullscreen frameborder="0"></iframe></div>`;
  document.getElementById("app").appendChild(pan);
  pan.querySelector("#vpx").onclick=()=>closeSongMedia();
}""",
"song media helpers")

# ── 10. Lyrics head: audio/video buttons ──────────────────────────────────────
sub("""      <button class="iconb" id="lyrmenu">${ICONS.dots}</button>
    </div>
    <div class="lh-mid">""",
"""      <button class="iconb" id="lyrmenu">${ICONS.dots}</button>
    </div>
    ${(e.v||e.au)?`<div class="lh-media">${e.v?`<button id="mvid" title="Video">${ICONS.videoi}</button>`:""}${e.au?`<button id="maud" title="Listen">${ICONS.musici}</button>`:""}</div>`:""}
    <div class="lh-mid">""",
"lyrics media buttons")
sub("""  head.innerHTML = headHTML(rows || {});
  view.appendChild(head);""",
"""  head.innerHTML = headHTML(rows || {});
  view.appendChild(head);
  const maud=head.querySelector("#maud"); if(maud) maud.onclick=()=>openSongAudio(e);
  const mvid=head.querySelector("#mvid"); if(mvid) mvid.onclick=()=>openSongVideo(e);""",
"lyrics media wiring")

sub("""function renderSongs(){
  stopScroll();
  view.innerHTML = "";""",
"""function renderSongs(){
  stopScroll(); closeSongMedia();
  view.innerHTML = "";""", "songs close media")

# ── 11. Chord synth upgrade (exact pitches, richer pluck) ─────────────────────
sub("""function pluckBuffer(ctx, freq, dur=2.4, brightness=.996){
  const sr = ctx.sampleRate;
  const n = Math.max(2, Math.round(sr/freq));
  const len = Math.floor(sr*dur);
  const buf = ctx.createBuffer(1, len, sr);
  const out = buf.getChannelData(0);
  const ring = new Float32Array(n);
  for(let i=0;i<n;i++) ring[i] = Math.random()*2-1;
  let prev = 0;
  const fadeLen = Math.floor(sr*.2);
  for(let i=0;i<len;i++){
    const cur = ring[i%n];
    const nxt = brightness*.5*(cur+prev);
    let s = cur;
    if(i > len-fadeLen) s *= Math.max(0,(len-i)/fadeLen);
    if(i < 200) s *= i/200;
    out[i] = s;
    ring[i%n] = nxt;
    prev = cur;
  }
  return buf;
}""",
"""function pluckBuffer(ctx, freq, dur=2.4, brightness=.996){
  const sr = ctx.sampleRate;
  const n = Math.max(2, Math.round(sr/freq));
  const len = Math.floor(sr*dur);
  const buf = ctx.createBuffer(1, len, sr);
  const out = buf.getChannelData(0);
  /* two decay strings: the fundamental + one octave up — clearer, more
     guitar-like attack while every string keeps its exact pitch */
  const ring = new Float32Array(n);
  const n2 = Math.max(2, Math.round(sr/(freq*2)));
  const ring2 = new Float32Array(n2);
  for(let i=0;i<n;i++) ring[i] = Math.random()*2-1;
  for(let i=0;i<n2;i++) ring2[i] = Math.random()*2-1;
  let prev = 0, prev2 = 0;
  const fadeLen = Math.floor(sr*.25);
  for(let i=0;i<len;i++){
    const cur = ring[i%n];
    const nxt = brightness*.5*(cur+prev);
    const cur2 = ring2[i%n2];
    const nxt2 = brightness*.5*(cur2+prev2);
    let s = cur*.82 + cur2*.18;
    if(i > len-fadeLen) s *= Math.max(0,(len-i)/fadeLen);
    if(i < 200) s *= i/200;
    out[i] = s;
    ring[i%n] = nxt;
    ring2[i%n2] = nxt2;
    prev = cur; prev2 = cur2;
  }
  return buf;
}""",
"pluck synth dual layer")
sub("""    const master = ctx.createGain(); master.gain.value = .85;
    master.connect(ctx.destination);
    const sources = [];
    const delay = opts.arpeggio ? .21 : .025;""",
"""    const master = ctx.createGain(); master.gain.value = .9;
    const lp = ctx.createBiquadFilter(); lp.type="lowpass"; lp.frequency.value=3200; lp.Q.value=.7;
    master.connect(lp); lp.connect(ctx.destination);
    const sources = [];
    const delay = opts.arpeggio ? .21 : .025;""",
"pluck body lowpass")

open(PATH, "w", encoding="utf-8").write(html)
print(f"Part 3 patched: {len(html):,} chars")

s = re.findall(r"<script>(.*?)</script>", html, re.S)[0]
open("/tmp/chk_web3.js", "w", encoding="utf-8").write(s)
r = subprocess.run(["node", "--check", "/tmp/chk_web3.js"], capture_output=True, text=True)
print("JS syntax:", "OK" if r.returncode == 0 else r.stderr[:600])
if r.returncode:
    sys.exit(1)
