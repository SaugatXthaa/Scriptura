"""Splice the Gibson tuner into download/scriptura-web/index.html:
1. Replace renderTuner() with the Gibson same-to-same full-screen design.
2. Replace the old HEADSTOCK_IMAGES const with GIBSON_IMAGES (plain base + per-string overlays).
3. Drop the dead image-lookup branch in headstockSVG().
"""
import re, sys

PAGE = "/home/z/my-project/download/scriptura-web/index.html"
IMAGES = "/tmp/gibson_tuner/gibson_images.js"

html = open(PAGE).read()
orig_len = len(html)

NEW_RENDER = r'''function renderTuner(){
  stopTuner();
  view.innerHTML="";
  scrollWrap().scrollTop=0;
  /* Gibson free tuner: only 6-string guitar and 4-string bass live in this tab */
  if(T.inst!=="guitar6" && T.inst!=="bass4"){
    T.inst = gtLastInst==="bass4" ? "bass4" : "guitar6";
  }
  const want = T.inst==="bass4" ? "b4std" : "g6std";
  const head = TUNING_FAMILIES.flatMap(f=>f.heads).find(h=>h.inst===T.inst);
  T.tuning = (head && head.tunings.find(t=>t.id===want)) || T.tuning;
  gtLastInst = T.inst;
  T.auto=true; T.manualIdx=null; T.targetNote=null; T.cents=null; T.inTune=false;
  prevTarget=null; smoothCents=null; streak=0;
  const wrap = el("div","gtw");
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
  /* headstock stage: plain base image + per-string highlight overlays stacked;
     swapping opacity only = zero-latency, no glitch when the tuned string changes */
  const isBass = T.inst==="bass4";
  const gi = GIBSON_IMAGES[isBass?"bass":"guitar"];
  const stage = el("div","gtstage");
  const imgs = el("div","gtimgs");
  const nStr = tTargets().length;
  let ih = `<img class="gtbase" src="${gi.base}" alt="${isBass?"Bass":"Guitar"} headstock" decoding="async">`;
  for(let i=0;i<nStr;i++) if(gi[String(i)]) ih += `<img class="gtov" data-i="${i}" src="${gi[String(i)]}" alt="" decoding="async">`;
  imgs.innerHTML = ih;
  stage.appendChild(imgs);
  wrap.appendChild(stage);
  /* string pegs beside the tuners they tune, exactly like the reference:
     guitar D A E on the left (top→bottom), G B E on the right; bass A E / D G */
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
  const cols = isBass ? {left:[1,0], right:[2,3]} : {left:[2,1,0], right:[3,4,5]};
  const tops = isBass ? [17.5,41] : [17.5,29.5,43.5];
  cols.left.forEach((i,j)=> mkPeg(i, tops[j] ?? 30, "L"));
  cols.right.forEach((i,j)=> mkPeg(i, tops[j] ?? 30, "R"));
  /* instrument select: guitar / bass */
  const inst = el("div","gtinst");
  inst.innerHTML = `<button id="gi-git" class="${!isBass?"on":""}">GUITAR</button><button id="gi-bass" class="${isBass?"on":""}">BASS</button>`;
  wrap.appendChild(inst);
  view.appendChild(wrap);
  tRefs = { imgs, start: wrap.querySelector("#gtstart"), msg,
    needle: wrap.querySelector("#gtneedle"), glow:null,
    freq: wrap.querySelector("#gtfreq"), status: wrap.querySelector("#gtstatus"),
    strname: wrap.querySelector("#gtstrname"),
    oct:null, cents:null, hz:null, mic:null, volbar:null, circ:null, big:null, pill:null, err:"" };
  tRefs.start.onclick = ()=>{ if(T.listening) stopTuner(); else startTuner(); };
  inst.querySelector("#gi-git").onclick = ()=>{ if(T.inst!=="guitar6"){ T.inst="guitar6"; renderTuner(); } };
  inst.querySelector("#gi-bass").onclick = ()=>{ if(T.inst!=="bass4"){ T.inst="bass4"; renderTuner(); } };
  /* pre-decode every frame now so the first live swap is instant */
  requestAnimationFrame(()=>{ imgs.querySelectorAll("img").forEach(im=>{ if(im.decode) im.decode().catch(()=>{}); }); });
  updateTunerUI();
}'''

# 1. renderTuner replacement (function ends right before the Select-tuning comment)
pat = re.compile(r'function renderTuner\(\)\{.*?\n\}\n\n/\* ── Select tuning', re.S)
assert len(pat.findall(html)) == 1, "renderTuner anchor not unique"
html = pat.sub(lambda m: NEW_RENDER + "\n\n/* ── Select tuning", html, count=1)

# 2. HEADSTOCK_IMAGES const → GIBSON_IMAGES
imgs_js = open(IMAGES).read().strip()
pat2 = re.compile(r'// Auto-generated: user-supplied headstock images as data URIs\nconst HEADSTOCK_IMAGES = \{.*?\n\};', re.S)
assert len(pat2.findall(html)) == 1, "HEADSTOCK_IMAGES anchor not unique"
html = pat2.sub(lambda m: imgs_js, html, count=1)

# 3. headstockSVG: drop the image-lookup branch (const removed)
old_hs = '''  if(imgKey && HEADSTOCK_IMAGES[imgKey]){
    return `<img src="${HEADSTOCK_IMAGES[imgKey]}" alt="${TUNER_INSTR[T.inst].name} headstock"
      style="height:100%;max-height:100%;width:auto;max-width:min(46vw,300px);display:block;object-fit:contain">`;
  }
  return (builders[head] || hsAcoustic)();'''
assert old_hs in html, "headstockSVG branch not found"
html = html.replace(old_hs, "  return (builders[head] || hsAcoustic)();", 1)

open(PAGE, "w").write(html)
print(f"done: {orig_len} -> {len(html)} bytes")
