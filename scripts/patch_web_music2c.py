#!/usr/bin/env python3
"""Part B2: MetroPulse renderMetro + fitted renderChords for the web version."""
import re, subprocess, sys

PATH = "/home/z/my-project/download/scriptura-web/index.html"
html = open(PATH, encoding="utf-8").read()


def span_replace(html, start, end, new_text, label):
    i = html.find(start)
    assert i >= 0, f"FAIL [{label}]: start missing"
    j = html.find(end, i + len(start))
    assert j > i, f"FAIL [{label}]: end missing"
    print("ok:", label)
    return html[:i] + new_text + html[j:]


# ── MetroPulse metronome ──────────────────────────────────────────────────────
METRO_NEW = r"""
function renderMetro(){
  stopTuner(); stopMetro();
  view.innerHTML="";
  scrollWrap().scrollTop=0;
  const mhead=el("div","pghead");
  mhead.innerHTML=`<button id="pgback">${ICONS.back}</button><b>${L("Metronome","मेट्रोनोम")}</b><span class="sp"></span>`;
  mhead.querySelector("#pgback").onclick=()=>goTab("daily", true);
  view.appendChild(mhead);

  const wrap=el("div","metrodark");
  /* dial */
  const dial=el("div","mdialwrap");
  let ticks="", dotsSvg="";
  const cx=160, cy=168, R=128;
  const pol=(a,r)=>{ const rad=((a-90)*Math.PI)/180; return {x:cx+r*Math.cos(rad), y:cy+r*Math.sin(rad)}; };
  const arc=(a0,a1,r,w,col,extra="")=>{
    const p0=pol(a0,r), p1=pol(a1,r);
    return `<path d="M ${p0.x.toFixed(1)} ${p0.y.toFixed(1)} A ${r} ${r} 0 ${(a1-a0)>180?1:0} 1 ${p1.x.toFixed(1)} ${p1.y.toFixed(1)}" fill="none" stroke="${col}" stroke-width="${w}" stroke-linecap="round" ${extra}/>`;
  };
  for(let a=-104;a<=104;a+=13){
    const p0=pol(a,R-7), p1=pol(a,R+3);
    ticks+=`<line x1="${p0.x.toFixed(1)}" y1="${p0.y.toFixed(1)}" x2="${p1.x.toFixed(1)}" y2="${p1.y.toFixed(1)}" stroke="${Math.abs(a)%52===0?"rgba(255,190,140,.75)":"rgba(255,190,140,.28)"}" stroke-width="${Math.abs(a)%52===0?2.6:1.4}" stroke-linecap="round"/>`;
  }
  dial.innerHTML=`
    <svg viewBox="0 0 320 312" preserveAspectRatio="xMidYMid meet">
      ${arc(-104,104,R,18,"rgba(255,214,170,0.13)")}
      <path id="mglow" d="" fill="none" stroke="#ff8a3d" stroke-width="18" stroke-linecap="round" opacity="0"/>
      ${ticks}
      <g id="mdots"></g>
      <g id="mneedle" style="transform-origin:${cx}px ${cy}px;transition:transform 90ms linear">
        <line x1="${cx}" y1="${cy}" x2="${cx}" y2="${cy-R+14}" stroke="#ffd9b8" stroke-width="3" stroke-linecap="round"/>
        <circle cx="${cx}" cy="${cy-R+14}" r="7" fill="#ff8a3d"/>
      </g>
      <circle cx="${cx}" cy="${cy}" r="13" fill="#31210f" stroke="rgba(255,178,122,.4)" stroke-width="2"/>
      <circle cx="${cx}" cy="${cy}" r="4" fill="#ff8a3d"/>
      <text id="mbpm" x="${cx}" y="${cy-30}" text-anchor="middle" font-family="'Crimson Pro',Georgia,serif" font-weight="700" font-size="58" fill="#ffd9b8">${M.bpm}</text>
      <text x="${cx}" y="${cy-8}" text-anchor="middle" font-size="11" letter-spacing="3" fill="rgba(255,178,122,.75)">BPM</text>
    </svg>`;
  wrap.appendChild(dial);

  /* stepper */
  const step=el("div","mstep");
  const minus=el("button","pm","−"), plus=el("button","pm","＋");
  const sl=el("input"); sl.type="range"; sl.min="30"; sl.max="300"; sl.step="1"; sl.value=M.bpm;
  const nudge=(d)=>{ M.bpm=Math.max(30,Math.min(300,M.bpm+d)); syncAll(); };
  minus.onclick=()=>nudge(-1); plus.onclick=()=>nudge(1);
  step.append(minus, sl, plus);
  wrap.appendChild(step);

  /* presets */
  const pres=el("div","mpres");
  [40,60,80,100,120,140,160,180,200].forEach(p=>{
    const c=el("button", M.bpm===p?"on":"", String(p));
    c.dataset.p=p;
    c.onclick=()=>{ M.bpm=p; syncAll(); };
    pres.appendChild(c);
  });
  wrap.appendChild(pres);

  /* time signatures */
  const sigrow=el("div","msigrow");
  TS_LIST.forEach(t=>{
    const c=el("button", TS_LIST[M.tsIdx]===t?"on":"", t);
    c.dataset.t=t;
    c.onclick=()=>{ const i=TS_LIST.indexOf(t); if(i>=0){ M.tsIdx=i; M.beat=0; syncAll(); } };
    sigrow.appendChild(c);
  });
  wrap.appendChild(sigrow);

  /* sound options */
  const sndrow=el("div","msndrow");
  [["wood","Wood"],["click","Click"],["rim","Rim"],["beep","Beep"]].forEach(([k,label])=>{
    const c=el("button", (M.sound||"wood")===k?"on":"", label);
    c.dataset.s=k;
    c.onclick=()=>{ M.sound=k; [...sndrow.children].forEach(x=>x.classList.toggle("on", x.dataset.s===k)); };
    sndrow.appendChild(c);
  });
  wrap.appendChild(sndrow);

  /* simple EQ */
  const eq=el("div","meq");
  const vol=el("input"); vol.type="range"; vol.min="0"; vol.max="1"; vol.step="0.01"; vol.value=M.volume;
  const tone=el("input"); tone.type="range"; tone.min="0.7"; tone.max="1.6"; tone.step="0.01"; tone.value=M.tone;
  eq.innerHTML=`<span>${L("Volume","आवाज")}</span>`;
  eq.append(vol);
  eq.insertAdjacentHTML("beforeend", `<span>${L("Tone","टोन")}</span>`);
  eq.append(tone);
  vol.oninput=()=>{ M.volume=parseFloat(vol.value); };
  tone.oninput=()=>{ M.tone=parseFloat(tone.value); };
  wrap.appendChild(eq);

  /* play + tap */
  const foot=el("div","mfoot");
  const tap=el("button","tap",L("Tap tempo","ट्याप टेम्पो"));
  tap.onclick=()=>tapTempo();
  const playBtn=el("button","mplay"+(M.playing?" on":""));
  playBtn.innerHTML=metroPlayIcon();
  playBtn.onclick=()=>toggleMetro();
  const st=el("div","st", TS_LIST[M.tsIdx]);
  foot.append(tap, playBtn, st);
  wrap.appendChild(foot);
  view.appendChild(wrap);

  function drawDots(){
    const beats=TS_BEATS[TS_LIST[M.tsIdx]];
    const dotsG=wrap.querySelector("#mdots");
    let svg="";
    for(let i=0;i<beats;i++){
      const a=-78+(156*i)/Math.max(1,beats-1);
      const p=pol(a,92);
      const acc=i===0;
      const on=(i===M.beat%beats && M.playing);
      svg+=`<circle cx="${p.x.toFixed(1)}" cy="${p.y.toFixed(1)}" r="${on?(acc?13:11):acc?9.5:8}" fill="${on?(acc?"#ff8a3d":"#ffb27a"):"rgba(255,178,122,.14)"}" ${acc&&!on?'stroke="rgba(255,138,61,.5)" stroke-width="1.5"':''}/>`;
      if(acc) svg+=`<text x="${p.x.toFixed(1)}" y="${(p.y+3.4).toFixed(1)}" font-size="9.5" font-weight="700" fill="${on?"#1c120b":"rgba(255,178,122,.65)"}" text-anchor="middle">1</text>`;
    }
    dotsG.innerHTML=svg;
    /* needle swings across the beats */
    const beat=Math.min(beats-1, M.beat%beats);
    const ang=-52+(104*beat)/Math.max(1,beats-1);
    const needle=wrap.querySelector("#mneedle");
    if(needle) needle.style.transform=`rotate(${M.playing?ang:0}deg)`;
    /* lit arc up to the needle */
    const glow=wrap.querySelector("#mglow");
    if(glow){
      if(M.playing){ glow.setAttribute("d", arc(-104, ang, R, 18, "#ff8a3d").match(/d="([^"]*)"/)[1]); glow.setAttribute("opacity","0.85"); }
      else { glow.setAttribute("opacity","0"); }
    }
    st.textContent=M.playing?`${TS_LIST[M.tsIdx]} · ${L("playing","चालु")}`:TS_LIST[M.tsIdx];
  }
  function syncAll(){
    wrap.querySelector("#mbpm").textContent=M.bpm;
    sl.value=M.bpm;
    [...pres.children].forEach(c=>c.classList.toggle("on", parseInt(c.dataset.p,10)===M.bpm));
    [...sigrow.children].forEach(c=>c.classList.toggle("on", c.dataset.t===TS_LIST[M.tsIdx]));
    [...sndrow.children].forEach(c=>c.classList.toggle("on", c.dataset.s===(M.sound||"wood")));
    drawDots();
    updateMetro();
  }
  sl.oninput=()=>{ M.bpm=parseInt(sl.value,10)||120; syncAll(); };
  mRefs={bpnum:wrap.querySelector("#mbpm"), mark:null, play:playBtn, drawDots, _playIcon:metroPlayIcon};
  drawDots();
  updateMetro();
}
"""

html = span_replace(html, "function renderMetro(){", "function metroPlayIcon(){", METRO_NEW + "\n", "renderMetro")

# ── fitted chord library ──────────────────────────────────────────────────────
CHORDS_NEW = r"""
function renderChords(){
  stopMetro();
  view.innerHTML="";
  scrollWrap().scrollTop=0;
  const clhead=el("div","pghead");
  clhead.innerHTML=`<button id="clback">${ICONS.back}</button><b>${L("Chord library","कॉर्ड लाइब्रेरी")}</b>
    <button class="iconb" id="flattog" style="margin-left:auto" title="Switch sharp / flat names">${CL.flat?"♯":"♭"}</button>`;
  clhead.querySelector("#clback").onclick=()=>goTab("daily", true);
  clhead.querySelector("#flattog").onclick=()=>{ CL.flat=!CL.flat; CL.page=0; renderChords(); };
  view.appendChild(clhead);

  const lib=el("div","chlib");
  /* instrument chips */
  const inst=el("div","chiprow");
  Object.keys(INSTRUMENTS).forEach(k=>{
    const b=el("button","chip"+(CL.inst===k?" on":""), INSTRUMENTS[k].label);
    b.onclick=()=>switchInstrument(k);
    inst.appendChild(b);
  });
  lib.appendChild(inst);
  /* root letters */
  const roots=el("div","chrootrow");
  (CL.flat?FLAT_ROOTS:ALL_ROOTS).forEach(r=>{
    const b=el("button", CL.root===r?"on":"", r.replace("#","♯"));
    b.onclick=()=>{ CL.root=r; CL.page=0; renderChords(); };
    roots.appendChild(b);
  });
  lib.appendChild(roots);
  /* type chips */
  const types=el("div","chtyperow");
  CHORD_TYPES.forEach(t=>{
    const b=el("button", CL.type===t.id?"on":"", t.label);
    b.onclick=()=>{ CL.type=t.id; CL.page=0; renderChords(); };
    types.appendChild(b);
  });
  lib.appendChild(types);
  /* stage: one big diagram */
  const stage=el("div","chstage");
  const cname=el("div","cname");
  const cpos=el("div","", "");
  cpos.style.cssText="font-size:11px;color:var(--dim)";
  const csvg=el("div","csvg");
  const cfing=el("div","cfing");
  stage.append(cname, cpos, csvg, cfing);
  lib.appendChild(stage);
  /* footer controls */
  const foot=el("div","chfoot");
  const speak=el("button","cb");
  speak.innerHTML=`<svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round"><path d="M11 5 6 9H3v6h3l5 4z"/><path d="M15.5 8.5a5 5 0 0 1 0 7"/><path d="M18.5 5.5a9 9 0 0 1 0 13"/></svg>`;
  speak.title=L("Play chord","कॉर्ड बजाउनुहोस्");
  const dots=el("div","dots");
  const fing=el("button","cb");
  fing.innerHTML=`<svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round"><path d="M8 13V5a2 2 0 0 1 4 0v6"/><path d="M12 11V7a2 2 0 0 1 4 0v5"/><path d="M16 12v-1a2 2 0 0 1 4 0v4a7 7 0 0 1-7 7h-2a7 7 0 0 1-7-7v-3a2 2 0 0 1 4 0"/></svg>`;
  fing.title=L("Finger numbers","औंला नम्बर");
  foot.append(speak, dots, fing);
  lib.appendChild(foot);
  view.appendChild(lib);

  const chordName=()=> CL.root.replace("#","♯") + (CHORD_TYPES.find(t=>t.id===CL.type)?.suffix || "");
  function draw(){
    const vs=allVoicings(CL.inst, CL.root, CL.type);
    const v=vs[Math.min(CL.page||0, vs.length-1)] || vs[0];
    cname.textContent=chordName();
    cpos.textContent=v.posName||"";
    csvg.innerHTML=v.piano ? pianoKeysSVG(v.piano.midis, true) : gtChordSVG(v, CL.inst, CL.fingers);
    cfing.textContent = (!v.piano && v.frets && v.frets.length) ?
      (v.frets.map(f=>f<0?"✕":f===0?"○":f).join(" ") + (v.barre?` · barre ${v.barre}`:"")) :
      (v.piano ? v.piano.midis.map(m=>NOTE_NAMES[m%12]).join(" · ") : "");
    dots.innerHTML="";
    vs.forEach((_,i)=>{ const d=el("i", i===CL.page?"on":""); d.onclick=()=>{ CL.page=i; draw(); playV(v=i>=0?vs[i]:v); }; dots.appendChild(d); });
    return v;
  }
  function playV(v){
    if(!v) return;
    if(v.piano) playPianoChord(v.piano.midis, {arpeggio:false});
    else playPlucked(chordStringMidis(v, CL.inst), {arpeggio:false, strumDelay:0.028});
  }
  speak.onclick=()=>playV(draw());
  csvg.onclick=()=>playV(allVoicings(CL.inst, CL.root, CL.type)[Math.min(CL.page||0, 6)]);
  fing.onclick=()=>{ CL.fingers=!CL.fingers; fing.classList.toggle("on", CL.fingers); draw(); };
  fing.classList.toggle("on", !!CL.fingers);
  const v0=draw();
  playV(v0);
}
"""

html = span_replace(html, "function renderChords(){", "/* ══════════ METRONOME (reference-app circular dial) ══════════ */", CHORDS_NEW + "\n", "renderChords")

open(PATH, "w", encoding="utf-8").write(html)
print(f"Part B2: {len(html):,} chars")

s = re.findall(r"<script>(.*?)</script>", html, re.S)[0]
open("/tmp/chk9.js", "w", encoding="utf-8").write(s)
r = subprocess.run(["node", "--check", "/tmp/chk9.js"], capture_output=True, text=True)
print("JS syntax:", "OK" if r.returncode == 0 else r.stderr[:600])
if r.returncode:
    sys.exit(1)
