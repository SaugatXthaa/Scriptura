#!/usr/bin/env python3
"""Part B: swap in the new renderTuner/updateTunerUI/renderChords/renderMetro."""
import subprocess, sys

PATH = "/home/z/my-project/download/scriptura-web/index.html"
html = open(PATH, encoding="utf-8").read()


def span_replace(html, start, end, new_text, label):
    i = html.find(start)
    assert i >= 0, f"FAIL [{label}]: start missing"
    j = html.find(end, i + len(start))
    assert j > i, f"FAIL [{label}]: end missing"
    print("ok:", label)
    return html[:i] + new_text + html[j:]


# ── dial helpers + new renderTuner + updateTunerUI ────────────────────────────
TUNER_NEW = r"""
/* chromatic targets: C3..B4 (24 keys) */
const PIANO_TARGETS = [];
["C","C#","D","D#","E","F","F#","G","G#","A","A#","B"].forEach(n=>{
  for (let o = 3; o <= 4; o++) PIANO_TARGETS.push({ note: n, octave: o });
});
/* ── dial geometry (240° sweep, ±50 cents, gap at the bottom) ── */
function dialPolar(ang, r){
  const a = ((ang - 90) * Math.PI) / 180;
  return { x: 170 + r * Math.cos(a), y: 190 + r * Math.sin(a) };
}
function dialArcPath(c0, c1, r){
  const a0 = Math.max(-50, Math.min(50, c0)) * 2.4;
  const a1 = Math.max(-50, Math.min(50, c1)) * 2.4;
  const p0 = dialPolar(a0, r), p1 = dialPolar(a1, r);
  const large = (a1 - a0) > 180 ? 1 : 0;
  return `M ${p0.x.toFixed(1)} ${p0.y.toFixed(1)} A ${r} ${r} 0 ${large} 1 ${p1.x.toFixed(1)} ${p1.y.toFixed(1)}`;
}
function renderTuner(){
  stopTuner();
  view.innerHTML = "";
  scrollWrap().scrollTop = 0;
  const instLabel = (TUNER_INSTR[T.inst] || {}).name || "Tuner";
  const wrap = el("div", "tdark");
  /* top bar */
  const top = el("div", "ttop2");
  top.innerHTML = `
    <button class="nm" id="tname"><b>${instLabel} ›</b><span>${T.tuning.name} · ${(TUNER_INSTR[T.inst]||{}).head==="none"?"Chromatic":String(T.tuning.notes.length)+" strings"} · A4 ${T.a4}Hz</span></button>
    <select class="a4sel" id="ta4">${[430,432,434,436,438,440,442,444,446,448,450].map(h=>`<option ${h===T.a4?"selected":""}>${h}Hz</option>`).join("")}</select>
    <button class="autob${T.auto?" on":""}" id="tauto">AUTO</button>`;
  top.querySelector("#tname").onclick = () => renderSelectTuning();
  top.querySelector("#ta4").onchange = (e) => { T.a4 = parseInt(e.target.value, 10) || 440; renderTuner(); };
  top.querySelector("#tauto").onclick = (e) => {
    T.auto = !T.auto; if (!T.auto && T.manualIdx == null) T.manualIdx = 0;
    e.currentTarget.classList.toggle("on", T.auto);
  };
  wrap.appendChild(top);
  /* dial */
  const dial = el("div", "tdial");
  let ticksSvg = "", labelsSvg = "";
  for (let c = -50; c <= 50; c += 10) {
    const a = c * 2.4;
    const p0 = dialPolar(a, 124), p1 = dialPolar(a, 152);
    ticksSvg += `<line x1="${p0.x.toFixed(1)}" y1="${p0.y.toFixed(1)}" x2="${p1.x.toFixed(1)}" y2="${p1.y.toFixed(1)}" stroke="${c===0?"#8fa2b5":"#35485c"}" stroke-width="${c%50===0?2.2:1.1}"/>`;
    if (c % 25 === 0) {
      const lp = dialPolar(a, 164);
      labelsSvg += `<text x="${lp.x.toFixed(1)}" y="${(lp.y+4).toFixed(1)}" font-size="11" fill="#5c7086" text-anchor="middle" font-weight="600">${c>0?"+"+c:c}</text>`;
    }
  }
  dial.innerHTML = `
    <svg viewBox="0 0 340 316" preserveAspectRatio="xMidYMid meet">
      <path d="${dialArcPath(-50, 50, 138)}" fill="none" stroke="#1d2a3a" stroke-width="20" stroke-linecap="round"/>
      <path d="${dialArcPath(-8, 8, 138)}" fill="none" stroke="#1f7a55" stroke-width="20"/>
      <path id="tglow" d="${dialArcPath(0, 0, 138)}" fill="none" stroke="#34d399" stroke-width="20" opacity="0"/>
      ${ticksSvg}${labelsSvg}
      <g id="tneedle" style="transform-origin:170px 190px;transition:transform 90ms linear">
        <line x1="170" y1="190" x2="170" y2="64" stroke="#8ea3b8" stroke-width="5" stroke-linecap="round"/>
      </g>
      <circle cx="170" cy="190" r="9" fill="#111b28" stroke="#3a4c5c" stroke-width="2"/>
      <text id="tnote" x="170" y="156" text-anchor="middle" font-family="'Crimson Pro',Georgia,serif" font-size="86" font-weight="700" fill="#eef3f8"></text>
      <text id="tcents" x="170" y="186" text-anchor="middle" font-size="16" font-weight="600" fill="#93a5b8"></text>
      <text id="thz" x="170" y="206" text-anchor="middle" font-size="11" fill="#54687d"></text>
      <text id="tstatus" x="170" y="238" text-anchor="middle" font-size="12.5" fill="#7c8ea2">Tap the mic, then play any string</text>
    </svg>`;
  wrap.appendChild(dial);
  /* string dots / piano strip */
  const body = el("div", "sdotrow");
  body.id = "tdots";
  const isChrom = (TUNER_INSTR[T.inst] || {}).head === "none";
  if (isChrom) {
    /* compact piano strip: C3..B4, tap = target */
    const WHITE = ["C","D","E","F","G","A","B"], BLACK_AFTER = {C:"C#",D:"D#",F:"F#",G:"G#",A:"A#"};
    const keyW = 13, whiteH = 58, blackH = 36;
    let whites = "", blacks = "";
    for (let oct = 3; oct <= 4; oct++) {
      WHITE.forEach((n, i) => {
        const idx = (oct - 3) * 7 + i;
        const x = idx * keyW;
        whites += `<rect data-idx="${PIANO_TARGETS.findIndex(p=>p.note===n&&p.octave===oct)}" x="${x}" y="4" width="${keyW-1}" height="${whiteH}" fill="#e8edf2" stroke="#2a3b4d" stroke-width="0.5" rx="2" style="cursor:pointer"/>`;
        const bn = BLACK_AFTER[n];
        if (bn) blacks += `<rect data-idx="${PIANO_TARGETS.findIndex(p=>p.note===bn&&p.octave===oct)}" x="${x+keyW*0.62}" y="4" width="${keyW*0.7}" height="${blackH}" fill="#16222e" stroke="#2a3b4d" stroke-width="0.4" rx="1.5" style="cursor:pointer"/>`;
      });
    }
    body.innerHTML = `<svg viewBox="0 0 ${14*keyW} ${whiteH+10}" style="width:min(88vw,320px);height:auto">${whites}${blacks}</svg>`;
  } else {
    tTargets().forEach((t, i) => {
      const b = el("button", "sdot");
      b.dataset.idx = i;
      b.innerHTML = `<b>${t.note.replace("#","♯")}</b><i>${tTargets().length - i}</i>`;
      b.onclick = () => {
        if (!T.auto) { T.manualIdx = i; prevTarget = null; }
        playReferenceTone(noteToFrequency(t.note, t.octave, T.a4));
      };
      body.appendChild(b);
    });
  }
  wrap.appendChild(body);
  /* volume + mic row */
  const microw = el("div", "microw");
  microw.style.cssText = "display:flex;align-items:center;justify-content:center;gap:18px;width:100%";
  microw.innerHTML = `
    <button class="micb forkb" id="tfork" title="Reference tone" style="background:#16222e;border:1px solid rgba(255,255,255,.1);border-radius:99px;display:flex;align-items:center;justify-content:center">
      <svg viewBox="0 0 24 24" width="18" height="18" fill="none" stroke="#7dd3fc" stroke-width="1.8" stroke-linecap="round"><path d="M7 3v7a5 5 0 0 0 10 0V3"/><path d="M12 15v6"/><path d="M9 21h6"/></svg>
    </button>
    <button class="micb" id="tmic" title="Listen">
      <svg viewBox="0 0 24 24" width="24" height="24" fill="none" stroke="rgba(255,255,255,.7)" stroke-width="1.8" stroke-linecap="round"><path d="M12 3a3 3 0 0 1 3 3v6a3 3 0 0 1-6 0V6a3 3 0 0 1 3-3z"/><path d="M6 11a6 6 0 0 0 12 0"/><path d="M12 17v4"/></svg>
    </button>
    <span style="width:44px"></span>`;
  microw.querySelector("#tmic").onclick = () => T.listening ? stopTuner() : startTuner();
  microw.querySelector("#tfork").onclick = () => {
    const ts = tTargets();
    const i = T.targetNote ? ts.findIndex(t => t.note === T.targetNote.note && t.octave === T.targetNote.octave) : (T.manualIdx ?? 0);
    const t = ts[Math.max(0, i)];
    if (t) playReferenceTone(noteToFrequency(t.note, t.octave, T.a4));
  };
  wrap.appendChild(microw);
  const vol = el("div");
  vol.style.cssText = "padding:0 40px 10px;width:100%";
  vol.innerHTML = `<div class="voldot"><i id="tvolbar"></i></div>`;
  wrap.appendChild(vol);
  view.appendChild(wrap);
  tRefs = { body, needle: wrap.querySelector("#tneedle"), glow: wrap.querySelector("#tglow"),
    note: wrap.querySelector("#tnote"), oct: null, cents: wrap.querySelector("#tcents"),
    hz: wrap.querySelector("#thz"), status: wrap.querySelector("#tstatus"),
    mic: microw.querySelector("#tmic"), volbar: wrap.querySelector("#tvolbar"),
    circ: null, big: null, pill: null };
  body.querySelectorAll("rect[data-idx]").forEach(r => {
    r.onclick = () => {
      const i = Number(r.dataset.idx);
      if (i < 0) return;
      T.auto = false; T.manualIdx = i; prevTarget = null;
      const t = PIANO_TARGETS[i];
      playReferenceTone(noteToFrequency(t.note, t.octave, T.a4));
    };
  });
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
  view.appendChild(el("p","note","Every instrument uses its real concert pitches. Pick one and the tuner re-draws with its own strings."));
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
    hd.tunings.forEach(tn=>{
      const row = el("button","instrow");
      row.innerHTML = `<span class="hex">${hexBadge(hd.fam[0])}</span><span><b>${hd.fam}</b><i>${tn.name}</i><i class="dim2">${tn.notes.map(n=>n.replace("#","♯")).join(" ")}</i></span>`;
      row.onclick = ()=>{ stopTuner(); T.inst = hd.inst; T.tuning = tn; T.auto = true; T.manualIdx = null; T.targetNote = null; T.cents = null; T.inTune = false; prevTarget = null; smoothCents = null; streak = 0; renderTuner(); };
      view.appendChild(row);
    });
  });
}

function updateTunerUI(){
  if (!tRefs.needle) return;
  const ang = T.cents === null ? 0 : Math.max(-50, Math.min(50, T.cents)) * 2.4;
  tRefs.needle.style.transform = `rotate(${ang}deg)`;
  tRefs.needle.querySelector("line").setAttribute("stroke", T.inTune ? "#34d399" : T.cents === null ? "#8ea3b8" : (T.cents < 0 ? "#6d9bef" : "#ef7b7b"));
  tRefs.glow.setAttribute("opacity", T.cents === null ? 0 : .35);
  tRefs.glow.setAttribute("stroke", T.inTune ? "#34d399" : (T.cents < 0 ? "#4f83e0" : "#e05a5a"));
  tRefs.glow.setAttribute("d", dialArcPath(0, Math.max(-50, Math.min(50, T.cents || 0)), 138));
  tRefs.note.textContent = T.targetNote ? T.targetNote.note : "";
  tRefs.note.setAttribute("fill", T.inTune ? "#34d399" : "#eef3f8");
  tRefs.cents.textContent = T.cents === null ? "" : (T.cents > 0 ? "+" : "") + T.cents + " ¢";
  tRefs.hz.textContent = T.listening && T.freq ? T.freq.toFixed(1) + " Hz" : "";
  tRefs.status.textContent = !T.listening
    ? "Tap the mic, then play any string"
    : T.cents === null ? "Play a string…" : T.inTune ? "✓ In tune"
    : T.cents < 0 ? "◀ Too low — tighten" : "Too high — loosen ▶";
  tRefs.status.setAttribute("fill", T.inTune ? "#34d399" : "#7c8ea2");
  const ts = tTargets();
  tRefs.body.querySelectorAll(".sdot").forEach(b => {
    const i = Number(b.dataset.idx), tt = ts[i];
    const hit = T.targetNote && T.targetNote.note === tt.note && T.targetNote.octave === tt.octave;
    b.className = "sdot" + (hit && T.inTune ? " lock" : hit ? " hit" : "");
  });
  tRefs.body.querySelectorAll("rect[data-idx]").forEach(r => {
    const tt = PIANO_TARGETS[Number(r.dataset.idx)];
    if (!tt) return;
    const hit = T.targetNote && T.targetNote.note === tt.note && T.targetNote.octave === tt.octave;
    r.setAttribute("fill", hit ? (T.inTune ? "#22c55e" : "#86efac") : r.getAttribute("stroke") === "#2a3b4d" && r.getAttribute("width") === "9.1" ? "#16222e" : "#e8edf2");
  });
  if (tRefs.volbar) tRefs.volbar.style.width = Math.round((T.volume || 0) * 100) + "%";
  if (tRefs.mic) tRefs.mic.classList.toggle("on", T.listening);
}
"""

html = span_replace(html, "/* ══════════ TUNER (reference-app circular dial) ══════════ */" if "/* ══════════ TUNER (reference-app circular dial) ══════════ */" in html else "function renderTuner(){",
                    "function startTuner(){", TUNER_NEW + "\n", "renderTuner+updateTunerUI")

open(PATH, "w", encoding="utf-8").write(html)
print(f"Part B1: {len(html):,} chars")

s = re.findall(r"<script>(.*?)</script>", html, re.S)[0]
open("/tmp/chk7.js", "w", encoding="utf-8").write(s)
r = subprocess.run(["node", "--check", "/tmp/chk7.js"], capture_output=True, text=True)
print("JS syntax:", "OK" if r.returncode == 0 else r.stderr[:600])
if r.returncode:
    sys.exit(1)
