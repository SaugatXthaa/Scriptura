"""Round 2 pass 3: chord swipe carousels, metronome back button + time signatures."""
PAGE = "/home/z/my-project/download/scriptura-web/index.html"
html = open(PAGE).read()
orig = len(html)

def swap(old, new, s, label=""):
    n = s.count(old)
    assert n == 1, f"literal not unique ({n}): {label}"
    return s.replace(old, new, 1)

# ── 1. chord root/type rows → swipeable snap carousels ──
OLD_ROWS = '''  /* root letters */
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
  lib.appendChild(types);'''

NEW_ROWS = '''  /* root letters — swipeable snap carousel (selected centres itself, reference style) */
  const roots=el("div","chcar");
  (CL.flat?FLAT_ROOTS:ALL_ROOTS).forEach(r=>{
    const b=el("button", CL.root===r?"on":"", r.replace("#","♯"));
    b.dataset.v=r;
    b.onclick=()=>selRoot(r, true);
    roots.appendChild(b);
  });
  lib.appendChild(roots);
  /* chord types — same swipeable carousel */
  const types=el("div","chcar chcar2");
  CHORD_TYPES.forEach(t=>{
    const b=el("button", CL.type===t.id?"on":"", t.label);
    b.dataset.v=t.id;
    b.onclick=()=>selType(t.id, true);
    types.appendChild(b);
  });
  lib.appendChild(types);'''

html = swap(OLD_ROWS, NEW_ROWS, html, label="chord rows")

# ── 2. carousel helpers + wiring (after draw/playV are defined) ──
OLD_TAIL = '''  speak.onclick=()=>playV(draw());
  csvg.onclick=()=>playV(allVoicings(CL.inst, CL.root, CL.type)[Math.min(CL.page||0, 6)]);
  fing.onclick=()=>{ CL.fingers=!CL.fingers; fing.classList.toggle("on", CL.fingers); draw(); };
  fing.classList.toggle("on", !!CL.fingers);
  const v0=draw();
  playV(v0);
}'''

NEW_TAIL = '''  speak.onclick=()=>playV(draw());
  csvg.onclick=()=>playV(allVoicings(CL.inst, CL.root, CL.type)[Math.min(CL.page||0, 6)]);
  fing.onclick=()=>{ CL.fingers=!CL.fingers; fing.classList.toggle("on", CL.fingers); draw(); };
  fing.classList.toggle("on", !!CL.fingers);
  /* carousel selection: centre the chosen chip; swiping picks the nearest centre */
  function carSel(car, v, scroll){
    [...car.children].forEach(x=>x.classList.toggle("on", x.dataset.v===v));
    const btn=[...car.children].find(x=>x.dataset.v===v);
    if(btn && scroll!==false && car.scrollWidth>car.clientWidth){
      car.scrollTo({left: btn.offsetLeft - (car.clientWidth - btn.offsetWidth)/2, behavior:"smooth"});
    }
  }
  function carWatch(car, apply){
    let t=null;
    car.addEventListener("scroll", ()=>{
      clearTimeout(t);
      t=setTimeout(()=>{
        const rc=car.getBoundingClientRect();
        const mid=rc.left+rc.width/2;
        let best=null, bd=1e9;
        [...car.children].forEach(b=>{
          const r=b.getBoundingClientRect();
          const d=Math.abs((r.left+r.width/2)-mid);
          if(d<bd){ bd=d; best=b; }
        });
        if(best && best.dataset.v!==undefined && best.dataset.v!==currentOf(car)) apply(best.dataset.v);
      }, 90);
    }, {passive:true});
  }
  const currentOf = car => car===roots ? CL.root : CL.type;
  function selRoot(v, click){
    if(CL.root!==v || CL.page!==0){ CL.root=v; CL.page=0; draw(); }
    carSel(roots, v, click);
    if(click) playV(allVoicings(CL.inst, CL.root, CL.type)[Math.min(CL.page||0, 5)]);
  }
  function selType(v, click){
    if(CL.type!==v || CL.page!==0){ CL.type=v; CL.page=0; draw(); }
    carSel(types, v, click);
    if(click) playV(allVoicings(CL.inst, CL.root, CL.type)[Math.min(CL.page||0, 5)]);
  }
  carWatch(roots, v=>selRoot(v, false));
  carWatch(types, v=>selType(v, false));
  requestAnimationFrame(()=>{ carSel(roots, CL.root, false); carSel(types, CL.type, false); });
  const v0=draw();
  playV(v0);
}'''

html = swap(OLD_TAIL, NEW_TAIL, html, label="chords tail")

# ── 3. metronome: full time-signature list ──
html = swap('const TS_LIST = ["2/4","3/4","4/4","5/4","6/4","6/8"];',
            'const TS_LIST = ["1/4","2/4","3/4","4/4","5/4","6/4","7/4","5/8","6/8","7/8","9/8","12/8"];',
            html, label="TS_LIST")
html = swap('const TS_BEATS = {"2/4":2,"3/4":3,"4/4":4,"5/4":5,"6/4":6,"6/8":6};',
            'const TS_BEATS = {"1/4":1,"2/4":2,"3/4":3,"4/4":4,"5/4":5,"6/4":6,"7/4":7,"5/8":5,"6/8":6,"7/8":7,"9/8":9,"12/8":12};',
            html, label="TS_BEATS")

# ── 4. metronome: back chevron in the top bar (same as the chord library) ──
html = swap('top.innerHTML=`\n    <button class="tbtn" id="mpslid" title="Modify sound">',
            'top.innerHTML=`\n    <div style="display:flex;align-items:center;gap:2px">\n      <button class="tbtn" id="mpback" title="Back">${ICONS.back}</button>\n      <button class="tbtn" id="mpslid" title="Modify sound">',
            html, label="mptop left")
html = swap('<circle cx="8" cy="16" r="2.4"/></svg></button>\n    <span class="logo">',
            '<circle cx="8" cy="16" r="2.4"/></svg></button>\n    </div>\n    <span class="logo">',
            html, label="mptop left close")
html = swap('top.querySelector("#mpslid").onclick=openModify;',
            'top.querySelector("#mpback").onclick=()=>goTab("daily", true);\n  top.querySelector("#mpslid").onclick=openModify;',
            html, label="mpback wiring")

open(PAGE, "w").write(html)
print(f"pass3 ok: {orig} -> {len(html)} bytes")
