"""Round 5 web: tuner gauge same-to-same (hanging needle, centered readout,
deviation-Hz, segmented Manual|Auto), mic gesture fallback, piano voicings
rewrite (root + 1st + 2nd inversion, all chord tones preserved)."""
import re

PAGE = "/home/z/my-project/download/scriptura-web/index.html"
html = open(PAGE).read()
orig = len(html)

def swap(old, new, s, label=""):
    n = s.count(old)
    assert n == 1, f"literal not unique ({n}): {label}"
    return s.replace(old, new, 1)

# ── 1. piano voicings: root position + 1st + 2nd inversion, all tones kept ──
html = swap('''  if(!open){ // piano: root position + 1st inversion, exact MIDI voicings
    const fit = (arr)=>{ // keep every note inside the C3..C5 diagram range
      let a = [...arr]; let guard = 0;
      while(Math.max(...a) > 72 && guard++ < 4) a = a.map(m=>m-12);
      while(Math.min(...a) < 48 && guard++ < 8) a = a.map(m=>m+12);
      return a;
    };
    const rootPos = fit(t.intervals.map(i=> 60 + ((rootPc+i)%12) + (rootPc+i>=12?12:0)));
    const invRaw = [rootPos[1], rootPos[2], rootPos[0]+12];
    const inv = fit(invRaw);
    out = [
      {piano:{midis:rootPos}, frets:[], fingers:[], baseFret:1, rootPc, intervals:t.intervals, posName:"Root position"},
      {piano:{midis:inv}, frets:[], fingers:[], baseFret:1, rootPc, intervals:t.intervals, posName:"1st inversion"}
    ];
    voiceCache.set(key, out); return out;
  }''',
'''  if(!open){ // piano: root position + 1st + 2nd inversion — exact MIDI voicings.
    // Rotations keep EVERY chord tone; each voicing is octave-folded as a whole
    // chord (never per-note) into the C3..C5 diagram range so inversions stay
    // distinct and no chord tone is ever dropped or doubled.
    const shiftFit = (arr)=>{
      let a = [...arr].sort((x,y)=>x-y); let guard = 0;
      while(Math.max(...a) > 72 && guard++ < 4) a = a.map(m=>m-12);
      while(Math.min(...a) < 48 && guard++ < 6) a = a.map(m=>m+12);
      return a;
    };
    const ivs = [...t.intervals].sort((a,b)=>a-b);
    const rootPos = shiftFit(ivs.map(i=> 60 + rootPc + i));
    const rot = (a, k)=>[...a.slice(k), ...a.slice(0, k).map(m=>m+12)];
    const inv1 = shiftFit(rot(rootPos, 1));
    const inv2 = shiftFit(rot(rootPos, 2));
    out = [];
    const seenV = new Set();
    [["Root position", rootPos], ["1st inversion", inv1], ["2nd inversion", inv2]].forEach(([nm, arr])=>{
      const k = arr.join(",");
      if(seenV.has(k)) return;
      seenV.add(k);
      out.push({piano:{midis:arr}, frets:[], fingers:[], baseFret:1, rootPc, intervals:t.intervals, posName:nm});
    });
    voiceCache.set(key, out); return out;
  }''',
html, label="piano voicings")

# ── 2. gauge: hanging needle from the arc, centered readout (reference layout) ──
html = swap('''  const cx=180, cy=152, R=118;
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
  const a0=pol(-55,R), a1=pol(55,R);''',
'''  const cx=180, cy=206, R=148;
  const pol=(a,r)=>{ const rad=a*Math.PI/180; return {x:cx+r*Math.sin(rad), y:cy-r*Math.cos(rad)}; };
  let ticks="", labels="";
  for(let c=-50;c<=50;c+=5){
    const a=c/50*55;
    const major=c%25===0;
    const p0=pol(a,R-(major?10:5)), p1=pol(a,R);
    ticks+=`<line x1="${p0.x.toFixed(1)}" y1="${p0.y.toFixed(1)}" x2="${p1.x.toFixed(1)}" y2="${p1.y.toFixed(1)}" stroke="${major?"#8A8A92":"#4A4A52"}" stroke-width="${major?1.8:1}"/>`;
    if(major){
      const lp=pol(a,R+18);
      labels+=`<text x="${lp.x.toFixed(1)}" y="${(lp.y+4).toFixed(1)}" font-size="11.5" font-weight="600" fill="${c===0?"#FFFFFF":"#9CA0A8"}" text-anchor="middle">${c>0?"+"+c:c}</text>`;
    }
  }
  const a0=pol(-55,R), a1=pol(55,R);''',
html, label="gauge geometry")

html = swap('''    <rect width="360" height="192" rx="18" fill="url(#gpgBase)" stroke="rgba(255,255,255,.07)"/>
    <rect id="gtpR" width="360" height="192" rx="18" fill="url(#gpgRed)"/>
    <rect id="gtpG" width="360" height="192" rx="18" fill="url(#gpgGreen)"/>''',
'''    <rect width="360" height="172" rx="16" fill="url(#gpgBase)" stroke="rgba(255,255,255,.07)"/>
    <rect id="gtpR" width="360" height="172" rx="16" fill="url(#gpgRed)"/>
    <rect id="gtpG" width="360" height="172" rx="16" fill="url(#gpgGreen)"/>''',
html, label="panel rects")

html = swap('''    <g id="gtneedle" style="transform-origin:180px 152px;transition:transform .12s cubic-bezier(.2,.7,.3,1)">
      <line id="gtline" x1="180" y1="152" x2="180" y2="42" stroke="#8A8A92" stroke-width="2.6" stroke-linecap="round"/>
      <circle id="gtblobG" cx="180" cy="34" r="15" fill="url(#gtglowR)" opacity="0"/>
      <circle id="gtblob" cx="180" cy="34" r="4.6" fill="#FF5A3C" opacity="0"/>
    </g>
    <text id="gtfreq" x="180" y="126" text-anchor="middle" font-size="16.5" font-weight="600" fill="#FFFFFF"></text>
    <text id="gtstatus" x="180" y="148" text-anchor="middle" font-size="14.5" font-weight="800" letter-spacing="2.2" fill="#A1A1AA"></text>
    <text id="gtstrname" x="180" y="167" text-anchor="middle" font-size="10" letter-spacing="2.2" font-weight="600" fill="#9CA0A8"></text>
    <text x="18" y="180" font-size="16" fill="#7A7A82">♭</text>
    <text x="342" y="180" font-size="16" fill="#7A7A82" text-anchor="end">♯</text>
  </svg>`;''',
'''    <g id="gtneedle" style="transform-origin:180px 206px;transition:transform .12s cubic-bezier(.2,.7,.3,1)">
      <line id="gtline" x1="180" y1="58" x2="180" y2="118" stroke="#8A8A92" stroke-width="2.4" stroke-linecap="round"/>
      <circle id="gtblobG" cx="180" cy="58" r="15" fill="url(#gtglowR)" opacity="0"/>
      <circle id="gtblob" cx="180" cy="58" r="4.6" fill="#FF5A3C" opacity="0"/>
    </g>
    <text id="gtfreq" x="180" y="134" text-anchor="middle" font-size="16.5" font-weight="600" fill="#FFFFFF"></text>
    <text id="gtstatus" x="180" y="151" text-anchor="middle" font-size="14.5" font-weight="800" letter-spacing="2.2" fill="#A1A1AA"></text>
    <text id="gtstrname" x="180" y="166" text-anchor="middle" font-size="10" letter-spacing="2.2" font-weight="600" fill="#9CA0A8"></text>
    <text x="16" y="166" font-size="16" fill="#7A7A82">♭</text>
    <text x="344" y="166" font-size="16" fill="#7A7A82" text-anchor="end">♯</text>
  </svg>`;''',
html, label="needle+readout")

# ── 3. deviation shown in Hz like the reference (-31.2 Hz / 0.1 Hz) ──
html = swap('''  if (tRefs.freq) tRefs.freq.textContent = T.listening ? (T.freq ? T.freq.toFixed(1)+" Hz" : "-- Hz") : "";''',
'''  if (tRefs.freq){
    let ft = "";
    if (T.listening){
      if (!T.freq) ft = "-- Hz";
      else {
        const ts = tTargets();
        const i = T.manualIdx != null ? T.manualIdx
          : (T.targetNote ? ts.findIndex(tt=>tt.note===T.targetNote.note && tt.octave===T.targetNote.octave) : -1);
        ft = (i >= 0 && ts[i]) ? (T.freq - noteToFrequency(ts[i].note, ts[i].octave, T.a4)).toFixed(1)+" Hz"
          : T.freq.toFixed(1)+" Hz";
      }
    }
    tRefs.freq.textContent = ft;
  }''',
html, label="deviation Hz")

# ── 4. segmented Manual | Auto pill (single container, reference) ──
html = swap('''  modes.innerHTML = `<button id="gtauto" class="auto on">${L("AUTO","अटो")}</button><button id="gtmanual" class="manual">${L("MANUAL","म्यानुअल")}</button>`;''',
'''  modes.innerHTML = `<div class="gtseg"><button id="gtmanual" class="manual">${L("MANUAL","म्यानुअल")}</button><button id="gtauto" class="auto">${L("AUTO","अटो")}</button></div>`;''',
html, label="modes markup")

html = swap('''  tRefs.manualBtn.onclick = ()=>{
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
    }
    updateTunerUI();
  };''',
html, label="manual no-op")

# segmented pill CSS + white title
html = swap('''.gttop .gttitle{position:absolute;left:16px;top:18px;font-size:14px;font-weight:600;color:#A1A1AA;letter-spacing:.4px}''',
'''.gttop .gttitle{position:absolute;left:16px;top:16px;font-size:16px;font-weight:700;color:#FFFFFF;letter-spacing:.3px}
.gtseg{display:flex;background:#1C1C1E;border:1px solid #3F3F46;border-radius:9999px;padding:3px;gap:2px}
.gtseg button{padding:9px 24px;border-radius:9999px;border:none;background:transparent;color:#9CA3AF;
  font-size:12px;font-weight:700;letter-spacing:2.5px;font-family:inherit;cursor:pointer}
.gtseg button.on{background:#E4E4E7;color:#111118}''',
html, label="title+seg css")

# ── 5. mic: error-specific hint + first-gesture fallback ──
html = swap('''    .catch(()=>{
      if(tRefs.msg){
        tRefs.msg.textContent = L("Tap to enable the microphone","माइक्रोफोन खोल्न थिच्नुहोस्");
        tRefs.msg.onclick = startTuner;
      }
    });''',
'''    .catch((err)=>{
      if(tRefs.msg){
        const denied = err && (err.name==="NotAllowedError" || err.name==="SecurityError");
        tRefs.msg.textContent = denied
          ? L("Microphone blocked — allow it in browser settings, then tap here","माइक रोकिएको छ — सेटिङमा अनुमति दिनुहोस्, अनि यहाँ थिच्नुहोस्")
          : L("Tap to enable the microphone","माइक्रोफोन खोल्न थिच्नुहोस्");
        tRefs.msg.onclick = startTuner;
      }
    });''',
html, label="mic hint")

html = swap('''  updateTunerUI();
  /* detection starts immediately (called from a user-gesture chain) */
  startTuner();
}''',
'''  updateTunerUI();
  /* detection starts immediately (called from a user-gesture chain) */
  startTuner();
  /* iOS Safari/Chrome only grant the mic inside a user gesture: if the
     automatic start was blocked, the first tap anywhere on the tuner page
     opens the mic without any extra button */
  wrap.addEventListener("pointerdown", ()=>{ if(!T.listening) startTuner(); }, true);
}''',
html, label="gesture fallback")

open(PAGE, "w").write(html)
print(f"splice5 ok: {orig} -> {len(html)} bytes")
