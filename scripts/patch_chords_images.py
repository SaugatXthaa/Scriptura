#!/usr/bin/env python3
"""Two fixes for the music app files:
1. Chords 'all showing at the end': trailing [chord] markers (no word after
   them) bunch on the last word. Now: a single trailing chord still anchors to
   the last word, but a CLUSTER of trailing chords spreads evenly across the
   line width, like the reference app. Chord-only rows (.co) spread too.
2. Use the user's actual headstock images (data URIs) for the 6 instruments
   that have them; blended over the dark stage with mix-blend-mode:screen.
Usage: python3 patch_chords_images.py <appfile>"""
import sys, re

appfile = sys.argv[1]
src = open(appfile).read()

# ── 1. trailing chord spread ──────────────────────────────────────────────────
old = """  let lastCh = null;
  marks.forEach(ic=>{
    let w = words.find(x=> ic.off >= x.start && ic.off < x.end)
         || words.find(x=> x.start >= ic.off)
         || words[words.length-1];
    if(w.chords.includes(ic.ch)) return;
    if(ic.ch === lastCh) return;             // avoid the same chord twice in a row
    w.chords.push(ic.ch);
    lastCh = ic.ch;
  });"""
assert old in src, "marks loop not found"
new = """  let lastCh = null;
  const trail = [];
  marks.forEach(ic=>{
    /* chords past the end of the text (the "trailing" cluster of a sheet
       line) have no word to anchor to — one still rides the last word, but a
       cluster spreads evenly across the line like the reference app */
    if(ic.off > words[words.length-1].end){ trail.push(ic.ch); return; }
    let w = words.find(x=> ic.off >= x.start && ic.off < x.end)
         || words.find(x=> x.start >= ic.off)
         || words[words.length-1];
    if(w.chords.includes(ic.ch)) return;
    if(ic.ch === lastCh) return;             // avoid the same chord twice in a row
    w.chords.push(ic.ch);
    lastCh = ic.ch;
  });"""
src = src.replace(old, new)

old2 = """  const tailTxt = stripped.slice(pos);
  if(tailTxt) lineEl.appendChild(document.createTextNode(tailTxt));
  container.appendChild(lineEl);"""
assert old2 in src, "tail block not found"
new2 = """  const tailTxt = stripped.slice(pos);
  if(tailTxt) lineEl.appendChild(document.createTextNode(tailTxt));
  if(trail.length > 1){
    const row = el("span","tailspread");
    trail.forEach(ch=>{
      const s = el("span","chd");
      s.textContent = transposeChord(ch, opts.transpose);
      row.appendChild(s);
    });
    lineEl.appendChild(row);
  } else if(trail.length === 1){
    /* single trailing chord rides above the last word */
    const w = words[words.length-1];
    if(!w.chords.includes(trail[0])){
      const a = el("span","ach");
      const c = el("span","c");
      const s = el("span","chd");
      s.textContent = transposeChord(trail[0], opts.transpose);
      c.appendChild(s);
      a.appendChild(c);
      a.appendChild(document.createTextNode(w.text));
      /* replace the plain last-word text with the anchor */
      const walk = document.createTreeWalker(lineEl, NodeFilter.SHOW_TEXT);
      let node; let replaced = false;
      while((node = walk.nextNode())){
        if(node.nodeValue.endsWith(w.text) && !replaced){
          const idx = node.nodeValue.lastIndexOf(w.text);
          const before = node.nodeValue.slice(0, idx);
          if(before) node.nodeValue = before;
          else node.remove();
          lineEl.insertBefore(a, node.nextSibling);
          replaced = true;
        }
      }
      if(!replaced) lineEl.appendChild(a);
    }
  }
  container.appendChild(lineEl);"""
src = src.replace(old2, new2)

# CSS: tailspread + .co spread
old3 = ".cline.brk{height:clamp(14px,4vw,20px)}"
assert old3 in src
src = src.replace(old3, old3 + """
.cline{position:relative}
.tailspread{position:absolute; top:.08em; left:2.5%; right:2.5%; display:flex;
  justify-content:space-around; gap:.5em; font-family:Inter,sans-serif;
  pointer-events:none}
.tailspread .chd{font-weight:700; font-size:var(--cfs); color:var(--grn2); line-height:1.25}""")

old4 = ".cline.co{position:relative; height:calc(var(--cfs) * 1.7); margin-bottom:8px;\n  display:flex; align-items:flex-end; gap:.7em}"
assert old4 in src
src = src.replace(old4, ".cline.co{position:relative; height:calc(var(--cfs) * 1.7); margin-bottom:8px;\n  display:flex; align-items:flex-end; justify-content:space-around; gap:.7em}")

# ── 2. headstock images ───────────────────────────────────────────────────────
assets = open("/home/z/my-project/scripts/headstock_assets.js").read()
anchor = "function headstockSVG(){"
assert anchor in src
src = src.replace(anchor, assets + "\n" + anchor, 1)
old5 = """  return (builders[head] || hsAcoustic)();
}"""
assert old5 in src
new5 = """  if(HEADSTOCK_IMAGES[head]){
    return `<img src="${HEADSTOCK_IMAGES[head]}" alt="${TUNER_INSTR[T.inst].name} headstock"
      style="width:min(70vw,300px);display:block;margin:0 auto;mix-blend-mode:screen">`;
  }
  return (builders[head] || hsAcoustic)();
}"""
src = src.replace(old5, new5)

open(appfile, "w").write(src)
print("patched:", appfile, len(src))
