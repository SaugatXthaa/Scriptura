"""Round 2 pass 2: JS changes — renderTuner v3, AUTO/LOCK chips, instrument sheet,
chord carousels, metronome back + time signatures."""
import re

PAGE = "/home/z/my-project/download/scriptura-web/index.html"
html = open(PAGE).read()
orig = len(html)

def sub1(pattern, repl, s, label="", flags=re.S):
    p = re.compile(pattern, flags)
    n = len(p.findall(s))
    assert n == 1, f"anchor not unique ({n}): {label}"
    return p.sub(lambda m: repl, s, count=1)

def swap(old, new, s, label=""):
    n = s.count(old)
    assert n == 1, f"literal not unique ({n}): {label}"
    return s.replace(old, new, 1)

# ── 1. renderTuner v3 ──
NEW_RENDER = r'''function renderTuner(){
  stopTuner();
  if(tRefs && tRefs._ro){ try{ tRefs._ro.disconnect(); }catch(e){} }
  view.innerHTML="";
  scrollWrap().scrollTop=0;
  /* keep instrument/tuning consistent; default = guitar 6-string standard */
  if(T.inst==="chromatic" || !findFamilyHead(T.inst)){ T.inst = gtLastInst==="bass4" ? "bass4" : "guitar6"; }
  const head = findFamilyHead(T.inst);
  if(!head.tunings.some(t=>t.id===T.tuning.id)) T.tuning = head.tunings[0];
  gtLastInst = T.inst;
  T.auto=true; T.manualIdx=null; T.targetNote=null; T.cents=null; T.inTune=false;
  prevTarget=null; smoothCents=null; streak=0;
  const wrap = el("div","gtw");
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
  wrap.appendChild(gauge);
  /* headstock stage: plain base + per-string highlight overlays for guitar/bass,
     photo or drawn artwork for the other instruments — same UI for all */
  const isBass = T.inst==="bass4", isGtr = T.inst==="guitar6";
  const stage = el("div","gtstage");
  const imgs = el("div","gtimgs");
  const gi = isBass ? GIBSON_IMAGES.bass : isGtr ? GIBSON_IMAGES.guitar : null;
  if(gi){
    const nStr = tTargets().length;
    let ih = `<img class="gtbase" src="${gi.base}" alt="${isBass?"Bass":"Guitar"} headstock" decoding="async">`;
    for(let i=0;i<nStr;i++) if(gi[String(i)]) ih += `<img class="gtov" data-i="${i}" src="${gi[String(i)]}" alt="" decoding="async">`;
    imgs.innerHTML = ih;
  } else {
    const imgKey = {acoustic:"guitar6", ukulele:"uke", jbass:"bass4",
      electric7:"guitar7", black12:"guitar12", modern5:"bass5"}[TUNER_INSTR[T.inst]?.head];
    imgs.innerHTML = (imgKey && HEADSTOCK_IMAGES[imgKey])
      ? `<img class="gtoth" src="${HEADSTOCK_IMAGES[imgKey]}" alt="${TUNER_INSTR[T.inst].name} headstock" decoding="async">`
      : `<div class="gtsvg">${headstockSVG()}</div>`;
  }
  stage.appendChild(imgs);
  wrap.appendChild(stage);
  /* string pegs at the exact tuner positions of the artwork */
  const pegTop = (k, j)=> k>1 ? 12 + 40*j/(k-1) : 30;   /* spread 12%..52% */
  let cols, tops;
  if(isGtr){ cols = {left:[2,1,0], right:[3,4,5]}; tops = [18,30,44]; }
  else if(isBass){ cols = {left:[1,0], right:[2,3]}; tops = [18,41]; }
  else { cols = gtStringCols(); tops = null; }
  const mkPeg = (i, topPct, side)=>{
    const t = tTargets()[i];
    const b = el("button","gtstr "+(side==="L"?"gtL":"gtR"));
    b.dataset.idx = i;
    b.style.top = topPct+"%";
    b.textContent = t.note.replace("#","♯");
    b.onclick = ()=>{
      if(T.manualIdx===i){ T.manualIdx = null; }   /* tap again → unlock */
      else { T.manualIdx = i; playReferenceTone(noteToFrequency(t.note, t.octave, T.a4)); }
      updateTunerUI();
    };
    imgs.appendChild(b);
  };
  cols.left.forEach((i,j)=> mkPeg(i, tops ? tops[j] : pegTop(cols.left.length, j), "L"));
  cols.right.forEach((i,j)=> mkPeg(i, tops ? tops[j] : pegTop(cols.right.length, j), "R"));
  /* peg size follows the artwork height so pegs never overlap and stay on the tuners */
  const fitPegs = ()=>{
    const h = imgs.clientHeight || 420;
    const perSide = Math.max(cols.left.length, cols.right.length);
    let s = Math.min(58, Math.max(30, Math.round(h*0.115)));
    if(perSide>1) s = Math.min(s, Math.max(22, Math.round(h*0.40/(perSide-1)*0.9)));
    wrap.style.setProperty("--pegsz", s+"px");
  };
  /* AUTO / LOCK — reference behaviour: auto detects the string you play,
     lock shows pitch data for the selected string only */
  const modes = el("div","gtmodes");
  modes.innerHTML = `<button id="gtauto" class="auto on">${L("AUTO","अटो")}</button><button id="gtlock" class="lock">${L("LOCK","लक")}</button>`;
  wrap.appendChild(modes);
  view.appendChild(wrap);
  tRefs = { imgs, start: wrap.querySelector("#gtstart"), msg,
    autoBtn: wrap.querySelector("#gtauto"), lockBtn: wrap.querySelector("#gtlock"),
    needle: wrap.querySelector("#gtneedle"), glow:null,
    freq: wrap.querySelector("#gtfreq"), status: wrap.querySelector("#gtstatus"),
    strname: wrap.querySelector("#gtstrname"),
    oct:null, cents:null, hz:null, mic:null, volbar:null, circ:null, big:null, pill:null, err:"" };
  tRefs.start.onclick = ()=>{ if(T.listening) stopTuner(); else startTuner(); };
  tRefs.autoBtn.onclick = ()=>{ T.manualIdx = null; updateTunerUI(); };
  tRefs.lockBtn.onclick = ()=>{
    if(T.manualIdx==null){
      T.manualIdx = Math.max(0, Math.ceil(tTargets().length/2)-1);
      const t = tTargets()[T.manualIdx];
      if(t) playReferenceTone(noteToFrequency(t.note, t.octave, T.a4));
    } else { T.manualIdx = null; }
    updateTunerUI();
  };
  /* top-right instrument sheet — same UX as the earlier tuning picker, dark */
  wrap.querySelector("#gtmenu").onclick = ()=>{
    wrap.querySelectorAll(".gtsheet2").forEach(s=>{ s.classList.remove("open"); setTimeout(()=>s.remove(),320); });
    const sh = el("div","gtsheet2");
    sh.innerHTML = `<div class="shead"><b>${L("Select instrument","साधन छान्नुहोस्")}</b>
      <button class="gtx" style="border:none;background:none;font-size:17px;color:#A1A1AA">✕</button></div>
      <div class="sbody"></div>`;
    const box = sh.querySelector(".sbody");
    TUNING_FAMILIES.filter(f=>f.key!=="chromatic").forEach(f=>{
      const open = f.heads.some(h=>h.inst===T.inst);
      const det = el("div");
      det.innerHTML = `<button class="gtfam2">${f.label}<span class="chv"><svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round"><path d="${open?"m18 15-6-6-6 6":"m6 9 6 6 6-6"}"/></svg></span></button>`;
      const list = el("div");
      list.style.display = open ? "block" : "none";
      f.heads.forEach(hd=>{
        hd.tunings.forEach(tn=>{
          const cur = hd.inst===T.inst && tn.id===T.tuning.id;
          const r = el("button","gttn2"+(cur?" on":""));
          r.innerHTML = `<b>${hd.fam}</b><i>${tn.name} · ${tn.notes.map(n=>n.replace("#","♯")).join(" ")}</i>`;
          r.onclick = ()=>{
            stopTuner(); T.inst = hd.inst; T.tuning = tn;
            T.auto = true; T.manualIdx = null; T.targetNote = null; T.cents = null; T.inTune = false;
            prevTarget = null; smoothCents = null; streak = 0;
            renderTuner();
          };
          list.appendChild(r);
        });
      });
      det.querySelector(".gtfam2").onclick = ()=>{ list.style.display = list.style.display==="none" ? "block" : "none"; };
      box.appendChild(det); box.appendChild(list);
    });
    wrap.appendChild(sh);
    sh.querySelector(".gtx").onclick = ()=>{ sh.classList.remove("open"); setTimeout(()=>sh.remove(),320); };
    requestAnimationFrame(()=>sh.classList.add("open"));
  };
  /* pre-decode every frame now so the first live swap is instant */
  requestAnimationFrame(()=>{ imgs.querySelectorAll("img").forEach(im=>{ if(im.decode) im.decode().catch(()=>{}); }); fitPegs(); });
  if(window.ResizeObserver){
    tRefs._ro = new ResizeObserver(fitPegs);
    tRefs._ro.observe(imgs);
  }
  updateTunerUI();
}'''

html = sub1(r'function renderTuner\(\)\{.*?\n\}\n\n/\* ── Select tuning',
            NEW_RENDER + "\n\n/* ── Select tuning", html, label="renderTuner")

# ── 2. updateTunerUI: AUTO/LOCK chip states ──
html = swap('''  /* peg highlight follows the displayed string */
  tRefs.imgs.querySelectorAll(".gtstr").forEach(b=>b.classList.toggle("on", Number(b.dataset.idx) === show));
}''',
'''  /* peg highlight follows the displayed string */
  tRefs.imgs.querySelectorAll(".gtstr").forEach(b=>b.classList.toggle("on", Number(b.dataset.idx) === show));
  /* AUTO / LOCK chip states */
  if (tRefs.autoBtn) tRefs.autoBtn.classList.toggle("on", T.manualIdx == null);
  if (tRefs.lockBtn) tRefs.lockBtn.classList.toggle("on", T.manualIdx != null);
}''', html, label="updateTunerUI tail")

open(PAGE, "w").write(html)
print(f"pass2 ok: {orig} -> {len(html)} bytes")
