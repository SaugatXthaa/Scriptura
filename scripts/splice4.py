"""Round 4 web: tuner gauge panel (IMG_5907 same-to-same), auto-start mic,
instrument pill, chord slide animation, metronome settings (COLD BLUES/METAL
palettes x light/dark, accent toggle)."""
import re

PAGE = "/home/z/my-project/download/scriptura-web/index.html"
html = open(PAGE).read()
orig = len(html)

def swap(old, new, s, label=""):
    n = s.count(old)
    assert n == 1, f"literal not unique ({n}): {label}"
    return s.replace(old, new, 1)

# ── 1. MetroPulse METAL palette (steel backgrounds, cyan accent on dark) ──
html = swap(""".mpw.light{--bg:#F2F3F7;--sheet:#FFFFFF;--ink:#3B4262;--dim:rgba(59,66,98,.62);--faint:rgba(59,66,98,.3);
  --acc:#7B6FEA;--knobHi:#FFFFFF;--knobLo:#E2E4EF;--playbg:#3B4262;--playfg:#FFFFFF;--tick:rgba(59,66,98,.3)}""",
""".mpw.light{--bg:#F2F3F7;--sheet:#FFFFFF;--ink:#3B4262;--dim:rgba(59,66,98,.62);--faint:rgba(59,66,98,.3);
  --acc:#7B6FEA;--knobHi:#FFFFFF;--knobLo:#E2E4EF;--playbg:#3B4262;--playfg:#FFFFFF;--tick:rgba(59,66,98,.3)}
/* METAL palette — steel backgrounds (reference set 2) */
.mpw.metal{--bg:#54606F;--sheet:#47525F;--acc:#8FE7F7;--knobHi:#67737F;--knobLo:#4B5663;--playbg:#FFFFFF;--playfg:#47525F;--tick:rgba(255,255,255,.4)}
.mpw.metal.light{--bg:#ECEEF1;--sheet:#FFFFFF;--ink:#454F5E;--dim:rgba(69,79,94,.62);--faint:rgba(69,79,94,.3);
  --acc:#7B6FEA;--knobHi:#FFFFFF;--knobLo:#DCE0E6;--playbg:#454F5E;--playfg:#FFFFFF;--tick:rgba(69,79,94,.3)}""",
html, label="metal palette")

# settings-sheet extras: palette cards
html = swap("""/* sig + volume chooser sheet rows */
.sigsheet .csrow{padding:10px 2px}""",
"""/* sig + volume chooser sheet rows */
.sigsheet .csrow{padding:10px 2px}
.palrow{display:flex;gap:10px;padding:2px 0 4px}
.palbtn{flex:1;height:44px;border-radius:14px;border:1.5px solid var(--faint);background:none;color:var(--ink);
  font-size:10.5px;font-weight:600;letter-spacing:1.6px;display:flex;align-items:center;justify-content:center;gap:8px}
.palbtn .dot{width:12px;height:12px;border-radius:99px;display:inline-block;flex:0 0 auto}
.palbtn.on{border-color:var(--acc);color:var(--acc)}""",
html, label="palette css")

# chord slide animation keyframes
html = swap("/* ── Guitar Tuner App — light same-to-same ── */",
"""/* chord voicing slide animation (swipe / dots) */
@keyframes chInL{from{opacity:.2;transform:translateX(30px)}to{opacity:1;transform:none}}
@keyframes chInR{from{opacity:.2;transform:translateX(-30px)}to{opacity:1;transform:none}}
/* ── Guitar Tuner App — light same-to-same ── */""",
html, label="chord anim css")

# ── 2. tuner CSS: instrument pill + gauge panel crossfade ──
html = swap(""".gtstartrow{flex:0 0 auto;display:flex;justify-content:center;padding:12px 12px 0}""",
""".gtpill{position:absolute;left:50%;top:11px;transform:translateX(-50%);height:34px;padding:0 14px;border:none;
  border-radius:99px;background:#FFFFFF;color:#18181B;font-size:12.5px;font-weight:600;display:flex;align-items:center;
  gap:6px;max-width:58vw;white-space:nowrap;overflow:hidden;cursor:pointer;font-family:inherit}
.gtpill svg{flex:0 0 auto}
#gtpR,#gtpG{opacity:0;transition:opacity .3s ease}
.gtmsg{cursor:pointer}
.gtstartrow{flex:0 0 auto;display:flex;justify-content:center;padding:12px 12px 0}""",
html, label="tuner css")

# ── 3. gauge: rounded panel same-to-same with the reference ──
OLD_GAUGE = '''function gtGaugeSVG(){
  const cx=180, cy=146, R=112;
  const pol=(a,r)=>{ const rad=a*Math.PI/180; return {x:cx+r*Math.sin(rad), y:cy-r*Math.cos(rad)}; };
  let ticks="", labels="";
  for(let c=-50;c<=50;c+=5){
    const a=c/50*55;
    const major=c%25===0;
    const p0=pol(a,R-(major?10:5)), p1=pol(a,R);
    ticks+=`<line x1="${p0.x.toFixed(1)}" y1="${p0.y.toFixed(1)}" x2="${p1.x.toFixed(1)}" y2="${p1.y.toFixed(1)}" stroke="${major?"#71717A":"#3F3F46"}" stroke-width="${major?1.8:1}"/>`;
    if(major){
      const lp=pol(a,R+16);
      labels+=`<text x="${lp.x.toFixed(1)}" y="${(lp.y+4).toFixed(1)}" font-size="11" font-weight="600" fill="${c===0?"#E4E4E7":"#71717A"}" text-anchor="middle">${c>0?"+"+c:c}</text>`;
    }
  }
  const a0=pol(-55,R), a1=pol(55,R);
  return `<svg viewBox="0 0 360 158" preserveAspectRatio="xMidYMid meet">
    <path d="M ${a0.x.toFixed(1)} ${a0.y.toFixed(1)} A ${R} ${R} 0 0 1 ${a1.x.toFixed(1)} ${a1.y.toFixed(1)}" fill="none" stroke="#27272A" stroke-width="2.5"/>
    ${ticks}${labels}
    <g id="gtneedle" style="transform-origin:180px 146px;transition:transform .12s cubic-bezier(.2,.7,.3,1)">
      <line x1="180" y1="146" x2="180" y2="40" stroke="#3F3F46" stroke-width="2.6" stroke-linecap="round"/>
    </g>
    <circle cx="180" cy="146" r="4" fill="#3F3F46"/>
    <text id="gtstatus" x="180" y="112" text-anchor="middle" font-size="20" font-weight="800" letter-spacing="1.5" fill="#E4E4E7"></text>
    <text id="gtfreq" x="180" y="133" text-anchor="middle" font-size="12" font-weight="500" fill="#A1A1AA"></text>
    <text id="gtstrname" x="180" y="150" text-anchor="middle" font-size="10" letter-spacing="2.2" font-weight="600" fill="#71717A"></text>
    <text x="16" y="152" font-size="16" fill="#52525B">♭</text>
    <text x="344" y="152" font-size="16" fill="#52525B" text-anchor="end">♯</text>
  </svg>`;
}'''

NEW_GAUGE = '''function gtGaugeSVG(){
  /* rounded gauge panel — same-to-same with the reference: -50..+50 ticks on an
     arc, needle with a glowing blob riding the arc, Hz + status + STRING readout
     inside the panel, flat/sharp marks in the corners; panel tints maroon when
     off-target and green when PERFECT */
  const cx=180, cy=152, R=118;
  const pol=(a,r)=>{ const rad=a*Math.PI/180; return {x:cx+r*Math.sin(rad), y:cy-r*Math.cos(rad)}; };
  let ticks="", labels="";
  for(let c=-50;c<=50;c+=5){
    const a=c/50*55;
    const major=c%25===0;
    const p0=pol(a,R-(major?10:5)), p1=pol(a,R);
    ticks+=`<line x1="${p0.x.toFixed(1)}" y1="${p0.y.toFixed(1)}" x2="${p1.x.toFixed(1)}" y2="${p1.y.toFixed(1)}" stroke="${major?"#8A8A92":"#4A4A52"}" stroke-width="${major?1.8:1}"/>`;
    if(major){
      const lp=pol(a,R+16);
      labels+=`<text x="${lp.x.toFixed(1)}" y="${(lp.y+4).toFixed(1)}" font-size="11.5" font-weight="600" fill="${c===0?"#FFFFFF":"#9CA0A8"}" text-anchor="middle">${c>0?"+"+c:c}</text>`;
    }
  }
  const a0=pol(-55,R), a1=pol(55,R);
  return `<svg viewBox="0 0 360 192" preserveAspectRatio="xMidYMid meet">
    <defs>
      <linearGradient id="gpgBase" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#232326"/><stop offset="1" stop-color="#141416"/></linearGradient>
      <linearGradient id="gpgRed" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#3D150A"/><stop offset="1" stop-color="#240A05"/></linearGradient>
      <linearGradient id="gpgGreen" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#0F3A23"/><stop offset="1" stop-color="#092313"/></linearGradient>
      <radialGradient id="gtglowR"><stop offset="0" stop-color="#FF7A52" stop-opacity=".9"/><stop offset=".45" stop-color="#FF5A3C" stop-opacity=".38"/><stop offset="1" stop-color="#FF5A3C" stop-opacity="0"/></radialGradient>
      <radialGradient id="gtglowG"><stop offset="0" stop-color="#4ADE80" stop-opacity=".9"/><stop offset=".45" stop-color="#34D399" stop-opacity=".38"/><stop offset="1" stop-color="#34D399" stop-opacity="0"/></radialGradient>
    </defs>
    <rect width="360" height="192" rx="18" fill="url(#gpgBase)" stroke="rgba(255,255,255,.07)"/>
    <rect id="gtpR" width="360" height="192" rx="18" fill="url(#gpgRed)"/>
    <rect id="gtpG" width="360" height="192" rx="18" fill="url(#gpgGreen)"/>
    <path d="M ${a0.x.toFixed(1)} ${a0.y.toFixed(1)} A ${R} ${R} 0 0 1 ${a1.x.toFixed(1)} ${a1.y.toFixed(1)}" fill="none" stroke="rgba(255,255,255,.14)" stroke-width="2.5"/>
    ${ticks}${labels}
    <g id="gtneedle" style="transform-origin:180px 152px;transition:transform .12s cubic-bezier(.2,.7,.3,1)">
      <line id="gtline" x1="180" y1="152" x2="180" y2="42" stroke="#8A8A92" stroke-width="2.6" stroke-linecap="round"/>
      <circle id="gtblobG" cx="180" cy="34" r="15" fill="url(#gtglowR)" opacity="0"/>
      <circle id="gtblob" cx="180" cy="34" r="4.6" fill="#FF5A3C" opacity="0"/>
    </g>
    <text id="gtfreq" x="180" y="126" text-anchor="middle" font-size="16.5" font-weight="600" fill="#FFFFFF"></text>
    <text id="gtstatus" x="180" y="148" text-anchor="middle" font-size="14.5" font-weight="800" letter-spacing="2.2" fill="#A1A1AA"></text>
    <text id="gtstrname" x="180" y="167" text-anchor="middle" font-size="10" letter-spacing="2.2" font-weight="600" fill="#9CA0A8"></text>
    <text x="18" y="180" font-size="16" fill="#7A7A82">♭</text>
    <text x="342" y="180" font-size="16" fill="#7A7A82" text-anchor="end">♯</text>
  </svg>`;
}'''
html = swap(OLD_GAUGE, NEW_GAUGE, html, label="gauge")

# ── 4. renderTuner: drop Start Tuning, add instrument pill, auto-start ──
html = swap('''  const wrap = el("div","gtw");
  /* top bar — instrument selector in the top-right corner (earlier design) */
  const top = el("div","gttop");
  top.innerHTML = `<span class="gttitle">${L("Tuner","ट्युनर")}</span>
    <button class="gtmenu" id="gtmenu" title="Select instrument"><svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round"><path d="M4 7h16M4 12h16M4 17h16"/></svg></button>`;
  wrap.appendChild(top);
  /* gold Start Tuning button + status message line */
  const startrow = el("div","gtstartrow");
  startrow.innerHTML = `<button class="gtstart" id="gtstart">${L("Start Tuning","ट्युनिङ सुरु गर्नुहोस्")}</button>`;
  const msg = el("div","gtmsg"); msg.id="gtmsg";
  wrap.append(startrow, msg);
  /* needle gauge: needle left = flat (tune up), right = sharp (tune down),
     centres and turns green when the string is in tune */
  const gauge = el("div","gtgauge");
  gauge.innerHTML = gtGaugeSVG();
  wrap.appendChild(gauge);''',
'''  const wrap = el("div","gtw");
  /* top bar — Tuner title + instrument pill (reference) + top-right menu */
  const top = el("div","gttop");
  const pillLbl = (TUNER_INSTR[T.inst]?.name||"").replace("-string"," strings");
  top.innerHTML = `<span class="gttitle">${L("Tuner","ट्युनर")}</span>
    <button class="gtpill" id="gtpill" title="Select instrument">${pillLbl}
      <svg width="13" height="13" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.4" stroke-linecap="round" stroke-linejoin="round"><path d="m6 9 6 6 6-6"/></svg></button>
    <button class="gtmenu" id="gtmenu" title="Select instrument"><svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round"><path d="M4 7h16M4 12h16M4 17h16"/></svg></button>`;
  wrap.appendChild(top);
  /* status message line (only used for microphone hints; tap to retry) */
  const msg = el("div","gtmsg"); msg.id="gtmsg";
  wrap.appendChild(msg);
  /* gauge panel: needle left = flat (PULL UP), right = sharp (TUNE DOWN),
     turns green with PERFECT when the string is in tune */
  const gauge = el("div","gtgauge");
  gauge.innerHTML = gtGaugeSVG();
  wrap.appendChild(gauge);''',
html, label="renderTuner head")

html = swap('''  tRefs = { imgs, start: wrap.querySelector("#gtstart"), msg,
    autoBtn: wrap.querySelector("#gtauto"), manualBtn: wrap.querySelector("#gtmanual"),
    needle: wrap.querySelector("#gtneedle"), glow:null,
    freq: wrap.querySelector("#gtfreq"), status: wrap.querySelector("#gtstatus"),
    strname: wrap.querySelector("#gtstrname"),
    oct:null, cents:null, hz:null, mic:null, volbar:null, circ:null, big:null, pill:null, err:"" };
  tRefs.start.onclick = ()=>{ if(T.listening) stopTuner(); else startTuner(); };''',
'''  tRefs = { imgs, start:null, msg,
    autoBtn: wrap.querySelector("#gtauto"), manualBtn: wrap.querySelector("#gtmanual"),
    needle: wrap.querySelector("#gtneedle"), glow:null,
    gtpR: wrap.querySelector("#gtpR"), gtpG: wrap.querySelector("#gtpG"),
    blob: wrap.querySelector("#gtblob"), blobG: wrap.querySelector("#gtblobG"), gtline: wrap.querySelector("#gtline"),
    freq: wrap.querySelector("#gtfreq"), status: wrap.querySelector("#gtstatus"),
    strname: wrap.querySelector("#gtstrname"),
    oct:null, cents:null, hz:null, mic:null, volbar:null, circ:null, big:null, pill:null, err:"" };
  /* mic starts automatically — detection begins as soon as the tuner is open */''',
html, label="tRefs")

# pill opens the same instrument sheet as the hamburger (wire after the sheet block)
html = swap('''  /* top-right instrument sheet — same UX as the earlier tuning picker, dark */
  wrap.querySelector("#gtmenu").onclick = ()=>{''',
'''  /* top-right instrument sheet — same UX as the earlier tuning picker, dark */
  const openInstSheet = ()=>{''',
html, label="inst sheet open")
# close of that arrow function: wire pill + menu to it, then auto-start the mic
html = swap('''    sh.querySelector(".gtx").onclick = ()=>{ sh.classList.remove("open"); setTimeout(()=>sh.remove(),320); };
    requestAnimationFrame(()=>sh.classList.add("open"));
  };
  /* pre-decode every frame now so the first live swap is instant */''',
'''    sh.querySelector(".gtx").onclick = ()=>{ sh.classList.remove("open"); setTimeout(()=>sh.remove(),320); };
    requestAnimationFrame(()=>sh.classList.add("open"));
  };
  wrap.querySelector("#gtmenu").onclick = openInstSheet;
  wrap.querySelector("#gtpill").onclick = openInstSheet;
  /* pre-decode every frame now so the first live swap is instant */''',
html, label="inst sheet close")
html = swap('''  updateTunerUI();
}

/* ── Select tuning: the all-instruments list (reference screen) ── */''',
'''  updateTunerUI();
  /* detection starts immediately (called from a user-gesture chain) */
  startTuner();
}

/* ── Select tuning: the all-instruments list (reference screen) ── */''',
html, label="auto-start")

# ── 5. updateTunerUI: panel tint, glowing blob, reference status words ──
html = swap('''function updateTunerUI(){
  if (!tRefs.imgs) return;
  const cents = T.cents;
  const deg = cents === null ? 0 : Math.max(-50, Math.min(50, cents))/50*55;
  const green = !!T.inTune;
  if (tRefs.needle){
    tRefs.needle.style.transform = `rotate(${deg}deg)`;
    const ln = tRefs.needle.querySelector("line");
    if (ln) ln.setAttribute("stroke", green ? "#4ADE80" : cents === null ? "#3F3F46" : "#E4E4E7");
  }
  if (tRefs.status){
    const ts = tTargets();
    let st = "";
    if (T.listening){
      st = cents === null
        ? (T.manualIdx != null && ts[T.manualIdx] ? L("Play string "+ts[T.manualIdx].note.replace("#","♯"),"स्ट्रिङ बजाउनुहोस्") : L("Listening…","सुन्दै…"))
        : green ? L("In tune","मिल्यो") : cents < 0 ? L("Tune up","माथि मिलाउनुहोस्") : L("Tune down","तल मिलाउनुहोस्");
    }
    tRefs.status.setAttribute("fill", green ? "#4ADE80" : "#E4E4E7");
    tRefs.status.textContent = st;
  }
  if (tRefs.freq) tRefs.freq.textContent = T.listening && T.freq ? T.freq.toFixed(1)+" Hz" : "";
  if (tRefs.strname){
    const ts = tTargets();
    const i = T.manualIdx != null ? T.manualIdx
      : (T.targetNote ? ts.findIndex(tt=>tt.note===T.targetNote.note && tt.octave===T.targetNote.octave) : -1);
    tRefs.strname.textContent = i >= 0 && ts[i] ? "STRING · "+ts[i].note.replace("#","♯") : "";
  }''',
'''function updateTunerUI(){
  if (!tRefs.imgs) return;
  const cents = T.cents;
  const deg = cents === null ? 0 : Math.max(-50, Math.min(50, cents))/50*55;
  const green = !!T.inTune;
  const off = T.listening && cents !== null && !green;
  /* panel tint: maroon while off-target, green when PERFECT */
  if (tRefs.gtpR) tRefs.gtpR.style.opacity = off ? 1 : 0;
  if (tRefs.gtpG) tRefs.gtpG.style.opacity = green ? 1 : 0;
  if (tRefs.needle){
    tRefs.needle.style.transform = `rotate(${deg}deg)`;
    const ln = tRefs.gtline;
    if (ln) ln.setAttribute("stroke", green ? "#34D399" : off ? "#FF5A3C" : "#8A8A92");
    if (tRefs.blob){
      tRefs.blob.setAttribute("fill", green ? "#34D399" : "#FF5A3C");
      tRefs.blob.setAttribute("opacity", cents === null ? 0 : 1);
    }
    if (tRefs.blobG){
      tRefs.blobG.setAttribute("fill", green ? "url(#gtglowG)" : "url(#gtglowR)");
      tRefs.blobG.setAttribute("opacity", cents === null ? 0 : 1);
    }
  }
  if (tRefs.status){
    const ts = tTargets();
    let st = "";
    if (T.listening){
      st = cents === null
        ? (T.manualIdx != null && ts[T.manualIdx] ? L("Play string "+ts[T.manualIdx].note.replace("#","♯"),"स्ट्रिङ बजाउनुहोस्") : L("Listening…","सुन्दै…"))
        : green ? L("PERFECT","परफेक्ट") : cents < 0 ? L("PULL UP","तान्नुहोस्") : L("TUNE DOWN","खुकाउनुहोस्");
    }
    tRefs.status.setAttribute("fill", green ? "#4ADE80" : off ? "#FF8A66" : "#A1A1AA");
    tRefs.status.textContent = st;
  }
  if (tRefs.freq) tRefs.freq.textContent = T.listening ? (T.freq ? T.freq.toFixed(1)+" Hz" : "-- Hz") : "";
  if (tRefs.strname){
    const ts = tTargets();
    const i = T.manualIdx != null ? T.manualIdx
      : (T.targetNote ? ts.findIndex(tt=>tt.note===T.targetNote.note && tt.octave===T.targetNote.octave) : -1);
    tRefs.strname.textContent = i >= 0 && ts[i] ? "STRING: "+ts[i].note.replace("#","♯") : "";
  }''',
html, label="updateTunerUI")

# ── 6. start/stop: no start button, auto-retry hint ──
html = swap('''function startTuner(){
  if(tRefs.msg) tRefs.msg.textContent = "";''',
'''function startTuner(){
  if(T.listening) return;
  if(tRefs.msg){ tRefs.msg.textContent = ""; tRefs.msg.onclick = null; }''',
html, label="startTuner head")
html = swap('''      smoothCents=null; prevTarget=null; streak=0; lastPillKey="";
      T.listening = true;
      if(tRefs.start) tRefs.start.textContent = L("Stop Tuning","ट्युनिङ रोक्नुहोस्");
      updateTunerUI();
      tunerUpdate();
    })
    .catch(()=>{ if(tRefs.msg) tRefs.msg.textContent = L("Microphone access was denied. Please allow microphone access in your browser settings and try again.","माइक्रोफोन पहुँच निषेध भयो। कृपया ब्राउजर सेटिङमा अनुमति दिनुहोस् र फेरि प्रयास गर्नुहोस्।"); });''',
'''      smoothCents=null; prevTarget=null; streak=0; lastPillKey="";
      T.listening = true;
      updateTunerUI();
      tunerUpdate();
    })
    .catch(()=>{
      if(tRefs.msg){
        tRefs.msg.textContent = L("Tap to enable the microphone","माइक्रोफोन खोल्न थिच्नुहोस्");
        tRefs.msg.onclick = startTuner;
      }
    });''',
html, label="startTuner tail")
html = swap('''  T.listening=false; T.targetNote=null; T.cents=null; T.freq=null; T.inTune=false;
  smoothCents=null; prevTarget=null; streak=0; lastPillKey="";
  if(tRefs.mic){ tRefs.mic.classList.remove("on"); tRefs.mic.innerHTML = ICONS.micOff; }
  if(tRefs.start) tRefs.start.textContent = L("Start Tuning","ट्युनिङ सुरु गर्नुहोस्");''',
'''  T.listening=false; T.targetNote=null; T.cents=null; T.freq=null; T.inTune=false;
  smoothCents=null; prevTarget=null; streak=0; lastPillKey="";
  if(tRefs.mic){ tRefs.mic.classList.remove("on"); tRefs.mic.innerHTML = ICONS.micOff; }''',
html, label="stopTuner")

# ── 7. metronome state: palette + accent ──
html = swap('''const M = {bpm:100, playing:false, tsIdx:3, beat:0, nextTime:0, timer:null, taps:[], flashTimers:[],
  sound:"stick", volume:.85, eqOn:true, eq:{pitch:0,low:0,mid:0,high:0}, stickF:2300, theme:"dark", preview:null};''',
'''const M = {bpm:100, playing:false, tsIdx:3, beat:0, nextTime:0, timer:null, taps:[], flashTimers:[],
  sound:"stick", volume:.85, eqOn:true, eq:{pitch:0,low:0,mid:0,high:0}, stickF:2300, theme:"dark", pal:"cold", accent:true, preview:null};''',
html, label="M defaults")
html = swap('''    if(saved.theme==="light"||saved.theme==="dark") M.theme = saved.theme;
    if(typeof saved.bpm==="number") M.bpm = Math.min(240,Math.max(30,Math.round(saved.bpm)));''',
'''    if(saved.theme==="light"||saved.theme==="dark") M.theme = saved.theme;
    if(saved.pal==="cold"||saved.pal==="metal") M.pal = saved.pal;
    if(typeof saved.accent==="boolean") M.accent = saved.accent;
    if(typeof saved.bpm==="number") M.bpm = Math.min(240,Math.max(30,Math.round(saved.bpm)));''',
html, label="M load")
html = swap('''  try{ localStorage.setItem("sc_mp1", JSON.stringify({ts:TS_LIST[M.tsIdx], sound:M.sound, volume:M.volume,
    eqOn:M.eqOn, eq:M.eq, stickF:M.stickF, theme:M.theme, bpm:M.bpm})); }catch(e){}''',
'''  try{ localStorage.setItem("sc_mp1", JSON.stringify({ts:TS_LIST[M.tsIdx], sound:M.sound, volume:M.volume,
    eqOn:M.eqOn, eq:M.eq, stickF:M.stickF, theme:M.theme, pal:M.pal, accent:M.accent, bpm:M.bpm})); }catch(e){}''',
html, label="mpPersist")
html = swap('''  const wrap=el("div","mpw"+(M.theme==="light"?" light":""));''',
'''  const wrap=el("div","mpw"+(M.theme==="light"?" light":"")+(M.pal==="metal"?" metal":""));''',
html, label="wrap class")
html = swap('''        const accent = beatIdx === 0;''',
'''        const accent = beatIdx === 0 && M.accent !== false;''',
html, label="accent gate")

# ── 8. settings sheet (hamburger): time signature + theme palettes + mode + accent ──
OLD_SHEET = '''  function openSigSheet(){
    closeSheets(null);
    const sh=el("div","mpsheet sigsheet temp");
    sh.innerHTML=`<div class="mpcst">${L("TIME SIGNATURE","टाइम सिग्नेचर")}</div><div class="csrows" id="sigrows"></div>
      <div class="mpcst" style="padding-top:2px">${L("THEME","थिम")}</div>
      <div style="display:flex;gap:10px;padding:2px 0 12px">
        <button class="csconfirm" data-th="light" style="height:40px;flex:1;font-size:11px">LIGHT</button>
        <button class="csconfirm" data-th="dark" style="height:40px;flex:1;font-size:11px">DARK</button>
      </div>`;
    const rows=sh.querySelector("#sigrows");
    TS_LIST.forEach(t=>{
      const r=el("div","csrow"+(TS_LIST[M.tsIdx]===t?" sel":""));
      r.innerHTML=`<span class="nm"><svg class="chk" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.4" stroke-linecap="round" stroke-linejoin="round"><path d="M20 6 9 17l-5-5"/></svg>${t}</span>`;
      r.onclick=()=>{ const i=TS_LIST.indexOf(t); if(i>=0){ M.tsIdx=i; M.beat=0; mpPersist(); syncAll(); }
        [...rows.children].forEach((x,xi)=>x.classList.toggle("sel", xi===M.tsIdx)); };
      rows.appendChild(r);
    });
    sh.querySelectorAll("[data-th]").forEach(b=>{
      b.classList.toggle("on", M.theme===b.dataset.th);
      b.onclick=()=>{ M.theme=b.dataset.th; mpPersist();
        wrap.classList.toggle("light", M.theme==="light");
        sh.querySelectorAll("[data-th]").forEach(x=>x.classList.toggle("on", M.theme===x.dataset.th)); };
    });
    const ok=el("button","csconfirm",L("CONFIRM","पुष्टि गर्नुहोस्"));
    ok.style.marginTop="2px";
    ok.onclick=()=>closeSheets(null);
    sh.appendChild(ok);
    wrap.appendChild(sh);
    requestAnimationFrame(()=>sh.classList.add("open"));
  }'''

NEW_SHEET = '''  function openSigSheet(){
    closeSheets(null);
    const sh=el("div","mpsheet sigsheet temp");
    sh.innerHTML=`<div class="mpcst">${L("TIME SIGNATURE","टाइम सिग्नेचर")}</div><div class="csrows" id="sigrows"></div>
      <div class="mpcst" style="padding-top:2px">${L("THEME","थिम")}</div>
      <div class="palrow">
        <button class="palbtn" data-pal="cold"><span class="dot" style="background:#7B6FEA"></span>${L("COLD BLUES","कोल्ड ब्लूज")}</button>
        <button class="palbtn" data-pal="metal"><span class="dot" style="background:#8FE7F7"></span>${L("METAL","मेटल")}</button>
      </div>
      <div class="palrow" style="padding-top:0">
        <button class="palbtn" data-th="dark">${L("DARK","डार्क")}</button>
        <button class="palbtn" data-th="light">${L("LIGHT","लाइट")}</button>
      </div>
      <div class="csrow" style="padding:8px 2px"><span class="nm">${L("ACCENT FIRST BEAT","पहिलो बिट जोड")}</span>
        <button class="togpill" id="mpacc"><i></i></button></div>`;
    const rows=sh.querySelector("#sigrows");
    TS_LIST.forEach(t=>{
      const r=el("div","csrow"+(TS_LIST[M.tsIdx]===t?" sel":""));
      r.innerHTML=`<span class="nm"><svg class="chk" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.4" stroke-linecap="round" stroke-linejoin="round"><path d="M20 6 9 17l-5-5"/></svg>${t}</span>`;
      r.onclick=()=>{ const i=TS_LIST.indexOf(t); if(i>=0){ M.tsIdx=i; M.beat=0; mpPersist(); syncAll(); }
        [...rows.children].forEach((x,xi)=>x.classList.toggle("sel", xi===M.tsIdx)); };
      rows.appendChild(r);
    });
    /* theme palette — recolours the whole metronome instantly */
    const applyPal=()=>{
      wrap.classList.toggle("light", M.theme==="light");
      wrap.classList.toggle("metal", M.pal==="metal");
    };
    sh.querySelectorAll("[data-pal]").forEach(b=>{
      b.classList.toggle("on", M.pal===b.dataset.pal);
      b.onclick=()=>{ M.pal=b.dataset.pal; mpPersist(); applyPal();
        sh.querySelectorAll("[data-pal]").forEach(x=>x.classList.toggle("on", M.pal===x.dataset.pal)); };
    });
    sh.querySelectorAll("[data-th]").forEach(b=>{
      b.classList.toggle("on", M.theme===b.dataset.th);
      b.onclick=()=>{ M.theme=b.dataset.th; mpPersist(); applyPal();
        sh.querySelectorAll("[data-th]").forEach(x=>x.classList.toggle("on", M.theme===x.dataset.th)); };
    });
    const acc=sh.querySelector("#mpacc");
    acc.classList.toggle("on", M.accent !== false);
    acc.onclick=()=>{ M.accent = M.accent === false; mpPersist(); acc.classList.toggle("on", M.accent !== false); };
    const ok=el("button","csconfirm",L("CONFIRM","पुष्टि गर्नुहोस्"));
    ok.style.marginTop="2px";
    ok.onclick=()=>closeSheets(null);
    sh.appendChild(ok);
    wrap.appendChild(sh);
    requestAnimationFrame(()=>sh.classList.add("open"));
  }'''
html = swap(OLD_SHEET, NEW_SHEET, html, label="settings sheet")

# ── 9. chord diagram: slide animation on voicing change ──
html = swap('''  function draw(){
    const vs=allVoicings(CL.inst, CL.root, CL.type);
    const v=vs[Math.min(CL.page||0, vs.length-1)] || vs[0];
    cname.textContent=chordName();
    cpos.textContent=v.posName||"";
    csvg.innerHTML=v.piano ? pianoKeysSVG(v.piano.midis, true) : gtChordSVG(v, CL.inst, CL.fingers);''',
'''  function draw(){
    const vs=allVoicings(CL.inst, CL.root, CL.type);
    const v=vs[Math.min(CL.page||0, vs.length-1)] || vs[0];
    cname.textContent=chordName();
    cpos.textContent=v.posName||"";
    csvg.innerHTML=v.piano ? pianoKeysSVG(v.piano.midis, true) : gtChordSVG(v, CL.inst, CL.fingers);
    /* slide animation when moving between voicings (swipe, dots, auto change) */
    const pg=CL.page||0;
    if(CL._lp!=null && pg!==CL._lp){
      csvg.style.animation="none"; void csvg.offsetWidth;
      csvg.style.animation=(pg>CL._lp?"chInL .22s cubic-bezier(.2,.7,.3,1)":"chInR .22s cubic-bezier(.2,.7,.3,1)");
    }
    CL._lp=pg;''',
html, label="draw slide")

open(PAGE, "w").write(html)
print(f"splice4 ok: {orig} -> {len(html)} bytes")
