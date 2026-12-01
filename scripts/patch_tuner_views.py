#!/usr/bin/env python3
"""Replace the tuner view layer in the mobile app: new renderTuner (instrument
row opens Select tuning), Select tuning page (all instruments), per-family
tuning pages with note pills, new buildTunerBody (per-instrument pills),
updated switchInstrument, toast, and nav handler for bottom tabs."""
import re

PATH = "/home/z/my-project/download/scriptura-mobile/index.html"
src = open(PATH).read()

NEW_VIEWS = r'''function renderTuner(){
  stopMetro();
  view.innerHTML = "";
  scrollWrap().scrollTop = 0;
  /* top: wordmark + AUTO switch */
  const ttop = el("div","ttop");
  ttop.innerHTML = `<div class="wordmark">Scriptura<em>Tuna</em></div>
    <div class="auto">AUTO <button class="sw${T.auto?" on":""}" id="autosw"><i></i></button></div>`;
  view.appendChild(ttop);
  ttop.querySelector("#autosw").onclick = (e)=>{
    T.auto = !T.auto;
    e.currentTarget.classList.toggle("on", T.auto);
    if(T.auto) T.manualIdx = null;
    updateTunerUI();
  };
  /* instrument + tuning row — tapping opens the Select tuning list */
  const instrow = el("button","instgo");
  instrow.innerHTML = `
    <div class="instname">${TUNER_INSTR[T.inst].name} ${ICONS.chevR}<br><span id="tname">${T.tuning.name} · A4 ${T.a4}Hz</span></div>
    <select class="msel" id="a4sel">${A4_OPTIONS.map(h=>`<option ${h===T.a4?"selected":""}>${h}Hz</option>`).join("")}</select>`;
  const a4 = instrow.querySelector("#a4sel");
  a4.onclick = e=> e.stopPropagation();
  a4.onchange = e=>{ T.a4 = parseInt(e.target.value); prevTarget=null;
    instrow.querySelector("#tname").textContent = `${T.tuning.name} · A4 ${T.a4}Hz`; };
  instrow.onclick = ()=> renderSelectTuning();
  view.appendChild(instrow);
  /* stage */
  const stage = el("div","tunerstage");
  stage.innerHTML = `
    <div class="needlezone">
      <span class="flb">♭</span><span class="shb">♯</span>
      <div class="nline" id="nline"></div>
      <div class="ncirc" id="ncirc"></div>
      <div class="nbig" id="nbig"><b style="color:#8b9490">—</b></div>
    </div>
    <div class="stpill" id="stpill">Start tuning by playing any string</div>
    <div id="bodyzone"></div>
    <div class="microw"><button class="micb" id="micb">${ICONS.micOff}</button></div>
    <div class="voldot"><i id="volbar"></i></div>
    <div class="err" id="terr"></div>`;
  view.appendChild(stage);
  view.appendChild(el("div","micnote", TUNER_INSTR[T.inst].head==="none"
    ? "Chromatic tuner: tap the mic and play anything — the dial locks onto the nearest note. Tap keys to hear reference pitches."
    : "AUTO finds the string you play. Tap a string circle or tuning peg to hear its reference pitch. AUTO off = tap a string to target it."));
  tRefs = {circ:stage.querySelector("#ncirc"), big:stage.querySelector("#nbig"), pill:stage.querySelector("#stpill"),
    vol:stage.querySelector("#volbar"), err:stage.querySelector("#terr"), body:stage.querySelector("#bodyzone"), mic:stage.querySelector("#micb")};
  tRefs.mic.onclick = ()=> T.listening ? stopTuner() : startTuner();
  buildTunerBody();
  updateTunerUI();
}
/* ── Select tuning: the all-instruments list (reference screen) ── */
function hexBadge(letter){
  return `<svg width="34" height="36" viewBox="0 0 34 36" fill="none" stroke="currentColor" stroke-width="1.6">
    <path d="M17 2 30 9.5v17L17 34 4 26.5v-17z"/>
    <text x="17" y="22.5" text-anchor="middle" font-size="13" font-weight="700" fill="currentColor" stroke="none" font-family="Inter">${letter}</text></svg>`;
}
function renderSelectTuning(){
  stopTuner();
  view.innerHTML = "";
  scrollWrap().scrollTop = 0;
  const head = el("div","pghead");
  head.innerHTML = `<button id="pgback">${ICONS.back}</button><b>Select tuning</b><span class="sp"></span>`;
  head.querySelector("#pgback").onclick = ()=> renderTuner();
  view.appendChild(head);
  view.appendChild(el("div","pgttl","All instruments"));
  TUNING_FAMILIES.forEach(f=>{
    const row = el("button","instrow");
    row.innerHTML = `<span class="hex">${hexBadge(f.hex)}</span><span>${f.label}</span><span class="chv">${ICONS.chevR}</span>`;
    row.onclick = ()=> renderFamilyTuning(f.key);
    view.appendChild(row);
  });
  view.appendChild(el("p","note","Every instrument uses its real concert pitches. Pick one and the tuner re-draws with its own headstock and strings."));
}
/* ── Family page: tunings for one instrument family (reference screen) ── */
function renderFamilyTuning(key){
  stopTuner();
  const fam = TUNING_FAMILIES.find(f=>f.key===key);
  view.innerHTML = "";
  scrollWrap().scrollTop = 0;
  const head = el("div","pghead");
  head.innerHTML = `<button id="pgback">${ICONS.back}</button><b>${fam.label} tuning</b><span class="sp"></span>`;
  head.querySelector("#pgback").onclick = ()=> renderSelectTuning();
  view.appendChild(head);
  fam.heads.forEach(hd=>{
    view.appendChild(el("div","secsub", hd.fam));
    hd.tunings.forEach(tn=>{
      const row = el("button","tunrow");
      const pills = tn.notes.map(n=>`<span class="npill">${n.replace("#","♯")}</span>`).join("");
      row.innerHTML = `<div class="nm"><b>${hd.fam}</b><span>${tn.name}</span></div>
        ${pills?`<div class="npillrow">${pills}</div>`:""}`;
      row.onclick = ()=>{
        stopTuner();
        T.inst = hd.inst; T.tuning = tn;
        T.auto = true; T.manualIdx=null; T.targetNote=null; T.cents=null; T.inTune=false;
        prevTarget=null; smoothCents=null; streak=0; lastPillKey="";
        renderTuner();
      };
      view.appendChild(row);
    });
    if(hd.tunings.length===1){
      const lock = el("button","tunrow");
      lock.innerHTML = `<div class="nm"><b>${hd.fam}</b></div>
        <svg class="lock" width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2"><rect x="5" y="11" width="14" height="9" rx="2"/><path d="M8 11V7a4 4 0 0 1 7.5-2"/></svg>
        <span class="chv" style="transform:rotate(90deg);display:inline-flex">${ICONS.chevR}</span>`;
      lock.onclick = ()=> toast("Locked — more alternate tunings arrive with the full app");
      view.appendChild(lock);
    }
  });
}
function toast(msg){
  const t = el("div","");
  t.style.cssText = "position:fixed;left:50%;bottom:110px;transform:translateX(-50%);background:#22262a;color:#eef3ee;font-size:12.5px;font-weight:600;padding:10px 16px;border-radius:12px;z-index:120;box-shadow:0 6px 24px rgba(0,0,0,.5);transition:opacity .35s;opacity:1;white-space:nowrap";
  t.textContent = msg; document.body.appendChild(t);
  setTimeout(()=>{ t.style.opacity="0"; setTimeout(()=>t.remove(), 380); }, 1900);
}
function buildTunerBody(){
  const zone = tRefs.body;
  zone.innerHTML = "";
  const ts = tTargets();
  const cfg = TUNER_INSTR[T.inst];
  const wrap = el("div","headwrap");
  if(cfg.head === "none"){
    const sv = el("div","", pianoStripSVG());
    sv.addEventListener("click", e=>{
      const t = e.target.closest("[data-idx]");
      if(!t || t.dataset.idx < 0) return;
      const idx = Number(t.dataset.idx), tt = tTargets()[idx];
      if(!tt) return;
      if(!T.auto){ T.manualIdx = idx; prevTarget=null; }
      playReferenceTone(tt.freq);
      updateTunerUI();
    });
    wrap.appendChild(sv);
    zone.appendChild(wrap);
    return;
  }
  const leftCol = el("div","scol"), rightCol = el("div","scol");
  cfg.pills.left.forEach(i=>{ if(ts[i]) leftCol.appendChild(stringBtn(i, ts[i])); });
  cfg.pills.right.forEach(i=>{ if(ts[i]) rightCol.appendChild(stringBtn(i, ts[i])); });
  const head = el("div","", headstockSVG());
  head.addEventListener("click", e=>{
    const g = e.target.closest("[data-idx]");
    if(!g) return;
    const idx = Number(g.dataset.idx), tt = ts[idx];
    if(!tt) return;
    if(!T.auto){ T.manualIdx = idx; prevTarget=null; }
    playReferenceTone(tt.freq);
    updateTunerUI();
  });
  wrap.append(leftCol, head, rightCol);
  zone.appendChild(wrap);
  function stringBtn(i, tt){
    const b = el("button","scirc");
    b.dataset.idx = i;
    b.innerHTML = tt.note;
    b.onclick = ()=>{
      if(!T.auto){ T.manualIdx = i; prevTarget=null; }
      playReferenceTone(tt.freq);
      updateTunerUI();
    };
    return b;
  }
}'''

pat = re.compile(r"function renderTuner\(\)\{.*?\n\}\n(?=function startTuner)", re.S)
assert pat.search(src), "renderTuner..startTuner block not found"
src = pat.sub(lambda m: NEW_VIEWS + "\nfunction switchInstrument(k){\n  stopTuner();\n  CL.inst = k; CL.root = \"C\"; CL.type = \"major\"; CL.page = 0;\n  if(curTab === \"chords\"){ renderChords(); return; }\n  const map = {guitar:\"guitar6\", ukulele:\"uke\", bass:\"bass4\", piano:\"chromatic\"};\n  const inst = map[k] || \"guitar6\";\n  const hd = findFamilyHead(inst);\n  T.inst = inst; T.tuning = hd.tunings[0];\n  T.auto = true; T.manualIdx=null; T.targetNote=null; T.cents=null; T.inTune=false;\n  prevTarget=null; smoothCents=null; streak=0; lastPillKey=\"\";\n  renderTuner();\n}\n", src, count=1)

# nav handler: bottom tab names
src = src.replace('else if(curTab==="tuner") renderTuner();', 'else if(curTab==="tune") renderTuner();')

# instrument-select CSS
src = src.replace(
".instctl{display:flex;gap:6px}",
".instgo{display:flex;width:100%;align-items:center;justify-content:space-between;gap:8px;padding:2px 2px 6px;text-align:left}\n.instctl{display:flex;gap:6px}")

open(PATH, "w").write(src)
print("tuner views replaced, size:", len(src))
