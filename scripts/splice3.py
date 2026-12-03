"""Round 3 web: AUTO/MANUAL chips, exact peg layouts for every instrument,
diagram swipe for voicings, toast() helper with auto-dismiss."""
import re

PAGE = "/home/z/my-project/download/scriptura-web/index.html"
html = open(PAGE).read()
orig = len(html)

def swap(old, new, s, label=""):
    n = s.count(old)
    assert n == 1, f"literal not unique ({n}): {label}"
    return s.replace(old, new, 1)

# ── 1. peg layouts: string pegs exactly on the artwork's tuner-button rows ──
OLD_COLS = '''  const pegTop = (k, j)=> k>1 ? 12 + 40*j/(k-1) : 30;   /* spread 12%..52% */
  let cols, tops;
  if(isGtr){ cols = {left:[2,1,0], right:[3,4,5]}; tops = [18,30,44]; }
  else if(isBass){ cols = {left:[1,0], right:[2,3]}; tops = [18,41]; }
  else { cols = gtStringCols(); tops = null; }'''

NEW_COLS = '''  /* peg columns + vertical positions: string pegs sit exactly in line with the
     artwork's tuner buttons (fractions of artwork height, top→bottom per side),
     measured from the Gibson artwork and each instrument photo/drawing */
  const pegTop = (k, j)=> k>1 ? 12 + 40*j/(k-1) : 30;   /* fallback spread */
  const LAYOUTS = {
    guitar6:  { left:[2,1,0],       right:[3,4,5],         tops:[12.2,27.4,42.5] },
    bass4:    { left:[1,0],         right:[2,3],           tops:[13.4,39.0] },
    uke:      { left:[1,0],         right:[2,3],           tops:[23,46] },
    bass5:    { left:[2,1,0],       right:[3,4],           tops:{left:[23,35,47], right:[34,51]} },
    guitar7:  { left:[6,5,4],       right:[3,2,1,0],       tops:{left:[36,47.5,58.5], right:[32,43.5,55,66]} },
    guitar12: { left:[4,5,2,3,0,1], right:[6,7,8,9,10,11], tops:[42,50,58,66,74,82] },
    violin:   { left:[0,1],         right:[2,3],           tops:{left:[29.1,50.9], right:[40,61.8]} },
    cello:    { left:[0,1],         right:[2,3],           tops:{left:[29.1,50.9], right:[40,61.8]} },
    mandolin: { left:[0,1],         right:[2,3],           tops:[27.9,45.5] },
    banjo:    { left:[3,2,1,0],     right:[4],             tops:{left:[30.3,44.2,58.2,72.1], right:[26.7]} },
  };
  const lay = LAYOUTS[T.inst] || (()=>{ const c = gtStringCols(); return {left:c.left, right:c.right, tops:null}; })();
  const cols = { left: lay.left, right: lay.right };
  const topsFor = (side, j)=>{
    if(!lay.tops) return pegTop(cols[side].length, j);
    const t = Array.isArray(lay.tops) ? lay.tops : lay.tops[side];
    return t[Math.min(j, t.length-1)];
  };'''

html = swap(OLD_COLS, NEW_COLS, html, label="cols")

html = swap('''  cols.left.forEach((i,j)=> mkPeg(i, tops ? tops[j] : pegTop(cols.left.length, j), "L"));
  cols.right.forEach((i,j)=> mkPeg(i, tops ? tops[j] : pegTop(cols.right.length, j), "R"));''',
'''  cols.left.forEach((i,j)=> mkPeg(i, topsFor("left", j), "L"));
  cols.right.forEach((i,j)=> mkPeg(i, topsFor("right", j), "R"));''', html, label="mkPeg loops")

# ── 2. peg size from the artwork height AND the measured row gaps ──
OLD_FIT = '''  const fitPegs = ()=>{
    const h = imgs.clientHeight || 420;
    const perSide = Math.max(cols.left.length, cols.right.length);
    let s = Math.min(58, Math.max(30, Math.round(h*0.115)));
    if(perSide>1) s = Math.min(s, Math.max(22, Math.round(h*0.40/(perSide-1)*0.9)));
    wrap.style.setProperty("--pegsz", s+"px");
  };'''
NEW_FIT = '''  const fitPegs = ()=>{
    const h = imgs.clientHeight || 420;
    let s = Math.min(58, Math.max(30, Math.round(h*0.115)));
    ["left","right"].forEach(side=>{
      const t = lay.tops
        ? (Array.isArray(lay.tops) ? lay.tops : lay.tops[side])
        : cols[side].map((_,j)=>pegTop(cols[side].length, j));
      for(let j=1;j<t.length;j++){
        const gap = Math.abs(t[j]-t[j-1]) / 100 * h;
        if(gap > 10) s = Math.min(s, Math.max(22, Math.round(gap*0.9)));
      }
    });
    wrap.style.setProperty("--pegsz", s+"px");
  };'''
html = swap(OLD_FIT, NEW_FIT, html, label="fitPegs")

# ── 3. AUTO / MANUAL chips ──
html = swap('<button id="gtauto" class="auto on">${L("AUTO","अटो")}</button><button id="gtlock" class="lock">${L("LOCK","लक")}</button>',
            '<button id="gtauto" class="auto on">${L("AUTO","अटो")}</button><button id="gtmanual" class="manual">${L("MANUAL","म्यानुअल")}</button>',
            html, label="modes html")
html = swap('.gtmodes button.on.lock{background:#E4E4E7;border-color:#E4E4E7;color:#18181B}',
            '.gtmodes button.on.manual{background:#E4E4E7;border-color:#E4E4E7;color:#18181B}',
            html, label="modes css")
html = swap('autoBtn: wrap.querySelector("#gtauto"), lockBtn: wrap.querySelector("#gtlock"),',
            'autoBtn: wrap.querySelector("#gtauto"), manualBtn: wrap.querySelector("#gtmanual"),',
            html, label="tRefs")
html = swap('''  tRefs.lockBtn.onclick = ()=>{
    if(T.manualIdx==null){
      T.manualIdx = Math.max(0, Math.ceil(tTargets().length/2)-1);
      const t = tTargets()[T.manualIdx];
      if(t) playReferenceTone(noteToFrequency(t.note, t.octave, T.a4));
    } else { T.manualIdx = null; }
    updateTunerUI();
  };''',
'''  tRefs.manualBtn.onclick = ()=>{
    if(T.manualIdx==null){
      T.manualIdx = Math.max(0, Math.ceil(tTargets().length/2)-1);
      const t = tTargets()[T.manualIdx];
      if(t) playReferenceTone(noteToFrequency(t.note, t.octave, T.a4));
    } else { T.manualIdx = null; }
    updateTunerUI();
  };''', html, label="manual handler")
html = swap('''  /* AUTO / LOCK chip states */
  if (tRefs.autoBtn) tRefs.autoBtn.classList.toggle("on", T.manualIdx == null);
  if (tRefs.lockBtn) tRefs.lockBtn.classList.toggle("on", T.manualIdx != null);''',
'''  /* AUTO / MANUAL chip states */
  if (tRefs.autoBtn) tRefs.autoBtn.classList.toggle("on", T.manualIdx == null);
  if (tRefs.manualBtn) tRefs.manualBtn.classList.toggle("on", T.manualIdx != null);''',
            html, label="chip states")
html = swap('''  /* AUTO / LOCK — reference behaviour: auto detects the string you play,
     lock shows pitch data for the selected string only */''',
'''  /* AUTO / MANUAL — reference behaviour: auto detects the string you play,
     manual shows pitch data for the selected string only */''',
            html, label="modes comment")

# ── 4. toast() helper (was undefined → calls threw; now a real auto-dismiss toast) ──
m = re.search(r'\nfunction el\(', html)
assert m, "el() helper not found"
TOAST_FN = '''
/* small top toast — shows briefly then removes itself (2.4s) */
function toast(msg){
  let host = document.getElementById("toasthost");
  if(!host){
    host = document.createElement("div");
    host.id = "toasthost";
    host.style.cssText = "position:fixed;top:14px;left:50%;transform:translateX(-50%);z-index:9999;display:flex;flex-direction:column;gap:8px;align-items:center;pointer-events:none";
    document.body.appendChild(host);
  }
  const t = document.createElement("div");
  t.textContent = msg;
  t.style.cssText = "background:#FFF7ED;color:#1F2937;border:1px solid #FDBA74;border-radius:14px;padding:10px 18px;font-size:13.5px;font-weight:600;box-shadow:0 10px 30px rgba(0,0,0,.18);max-width:min(86vw,420px);text-align:center;opacity:0;transform:translateY(-6px);transition:opacity .2s,transform .2s";
  host.appendChild(t);
  requestAnimationFrame(()=>{ t.style.opacity="1"; t.style.transform="translateY(0)"; });
  setTimeout(()=>{ t.style.opacity="0"; t.style.transform="translateY(-6px)"; setTimeout(()=>t.remove(), 250); }, 2200);
}
'''
html = html[:m.start()] + "\n" + TOAST_FN + html[m.start():]

# ── 5. chord diagram: swipe left/right changes the voicing (dots stay in sync) ──
html = swap('''  csvg.onclick=()=>playV(allVoicings(CL.inst, CL.root, CL.type)[Math.min(CL.page||0, 6)]);''',
'''  let swSkip=false;
  csvg.onclick=()=>{ if(swSkip) return; playV(allVoicings(CL.inst, CL.root, CL.type)[Math.min(CL.page||0, 6)]); };
  /* swipe the diagram left/right to move between voicings — no need to tap the dots */
  let swX=null, swY=null;
  csvg.addEventListener("pointerdown", e=>{ swX=e.clientX; swY=e.clientY; }, {passive:true});
  csvg.addEventListener("pointerup", e=>{
    if(swX===null) return;
    const dx=e.clientX-swX, dy=e.clientY-swY;
    swX=swY=null;
    if(Math.abs(dx)<36 || Math.abs(dx)<Math.abs(dy)*1.2) return;
    const vs=allVoicings(CL.inst, CL.root, CL.type);
    if(!vs.length) return;
    if(dx<0 && CL.page < vs.length-1) CL.page++;
    else if(dx>0 && CL.page>0) CL.page--;
    else return;
    swSkip=true; setTimeout(()=>swSkip=false, 400);
    draw(); playV(allVoicings(CL.inst, CL.root, CL.type)[Math.min(CL.page||0, vs.length-1)]);
  });''', html, label="diagram swipe")

html = swap('.chstage .csvg{cursor:pointer;flex:1 1 auto;min-height:0;display:flex;align-items:center;justify-content:center;width:100%}',
            '.chstage .csvg{cursor:pointer;flex:1 1 auto;min-height:0;display:flex;align-items:center;justify-content:center;width:100%;touch-action:pan-y}',
            html, label="csvg touch-action")

open(PAGE, "w").write(html)
print(f"splice3 ok: {orig} -> {len(html)} bytes")
