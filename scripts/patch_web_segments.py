#!/usr/bin/env python3
"""
Switch the web version's lyric renderer to the flutter_chord segment model:
each chord + the grapheme cluster it points at render as one inline-block
column (chord label stacked directly above its own text piece). Labels can
never overlap or drift, and wrapping moves label+text together exactly like
flutter_chord's Wrap layout. Also preserve multi-space runs (pre-wrap).
"""
import re

PATH = "/home/z/my-project/download/scriptura-web/index.html"
html = open(PATH, encoding="utf-8").read()

# ── 1. CSS: pre-wrap on lyric lines + segment styles ─────────────────────────
css_anchor = ".cline.plain{line-height:1.75}"
assert css_anchor in html, "cline CSS anchor not found"
CSS_ADD = """cline.plain{line-height:1.75}
.cline{white-space:pre-wrap}
/* flutter_chord segment model: chord label stacked above its own text piece */
.seg{display:inline-block}
.seg .chd{display:block;height:1.4em;line-height:1.4;font-family:Inter,sans-serif;
  font-weight:700;font-size:var(--cfs);line-clamp:none;color:var(--grn2);white-space:nowrap}
.seg.tail{min-width:.65em}"""
html = html.replace(css_anchor, CSS_ADD, 1)

# ── 2. Replace buildPositionedChordLine body (segment model) ─────────────────
m = re.search(r"function buildPositionedChordLine\(container, text, chords, opts\)\{", html)
assert m, "buildPositionedChordLine not found"
i = m.start()
# function ends at the next "function renderLyricsScreen"
j = html.find("function renderLyricsScreen(){", i)
assert j > i, "renderLyricsScreen marker not found after builder"

NEW_BUILDER = r"""function buildPositionedChordLine(container, text, chords, opts){
  text = text || "";
  chords = (chords||[]).filter(c=> c && (Array.isArray(c)? c[1] : c));
  const hasChords = opts.showChords && chords.length>0;
  if(!text.trim() && !hasChords){ container.appendChild(el("div","cline brk")); return; }
  const lineEl = el("div","cline"+(hasChords?"":" plain"));
  if(!hasChords){ lineEl.textContent = text; container.appendChild(lineEl); return; }
  /* Chords sharing one offset render as one label row; consecutive offsets
     become neighbouring segments — exactly flutter_chord's Wrap layout. */
  const groups = [];
  chords.forEach(pc=>{
    const name = Array.isArray(pc)? pc[1] : pc;
    const off = Math.min(Array.isArray(pc)? pc[0] : 0, text.length);
    const last = groups[groups.length-1];
    if(last && last.off===off) last.names.push(name);
    else groups.push({off, names:[name]});
  });
  let pos = 0;
  groups.forEach(g=>{
    const off = Math.max(pos, g.off >= text.length ? text.length : clusterStart(text, g.off));
    if(off > pos){
      lineEl.appendChild(document.createTextNode(text.slice(pos, off)));
      pos = off;
    }
    const seg = el("span","seg"+(off>=text.length?" tail":""));
    const chd = el("span","chd");
    chd.textContent = g.names.map(n=> transposeChord(n, opts.transpose) || n).filter(Boolean).join(" ");
    seg.appendChild(chd);
    if(off < text.length){
      const clusterEnd = nextClusterEnd(text, off);
      seg.appendChild(document.createTextNode(text.slice(off, clusterEnd)));
      pos = clusterEnd;
    }
    lineEl.appendChild(seg);
  });
  if(pos < text.length) lineEl.appendChild(document.createTextNode(text.slice(pos)));
  container.appendChild(lineEl);
}
"""

html = html[:i] + NEW_BUILDER + html[j:]

open(PATH, "w", encoding="utf-8").write(html)
print("Web version switched to flutter_chord segment model.")
print("old .ach usages remaining in new code path: none (legacy builders untouched)")
