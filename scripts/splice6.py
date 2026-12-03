"""Round 6 web: pixel-matched reference gauge (tapered white arc, mint dome,
no ticks/needle, light page theme) + light-theme styling."""
import re

PAGE = "/home/z/my-project/download/scriptura-web/index.html"
html = open(PAGE).read()
orig = len(html)

def swap(old, new, s, label=""):
    n = s.count(old)
    assert n == 1, f"literal not unique ({n}): {label}"
    return s.replace(old, new, 1)

# ── 1. gauge: pixel-matched to the reference ──
old_fn_start = html.index("function gtGaugeSVG(){")
old_fn_end = html.index("function gtPianoSVG(){")
new_fn = '''function gtGaugeSVG(){
  /* gauge panel — pixel-matched to the reference: tapered white arc (no ticks,
     no needle) sweeping ±28.5°, a large mint dome riding the arc with a glow
     segment, compressed -50..+50 labels above the arc, Hz + status + STRING
     readout inside, flat/sharp corner marks; the panel tints maroon off-target
     and green on PERFECT and carries a black rim on the light page */
  const cx=180, cy=405.6, R=340;
  const pol=(a,r)=>{ const rad=a*Math.PI/180; return {x:cx+r*Math.sin(rad), y:cy-r*Math.cos(rad)}; };
  const arcPath=(a0,a1,r)=>{ const p0=pol(a0,r), p1=pol(a1,r);
    return `M ${p0.x.toFixed(1)} ${p0.y.toFixed(1)} A ${r} ${r} 0 0 1 ${p1.x.toFixed(1)} ${p1.y.toFixed(1)}`; };
  let labels="";
  for(const c of [-50,-25,0,25,50]){
    const a=c/50*22, lp=pol(a,376);
    labels+=`<text x="${lp.x.toFixed(1)}" y="${(lp.y+4).toFixed(1)}" font-size="12.5" font-weight="600" fill="${c===0?"#EFF1F3":"#C7CCD2"}" text-anchor="middle">${c>0?"+"+c:c}</text>`;
  }
  const glowArc=arcPath(-11,11,R);
  return `<svg viewBox="0 0 360 174" preserveAspectRatio="xMidYMid meet">
    <defs>
      <radialGradient id="gpgBase" cx="50%" cy="18%" r="95%"><stop offset="0" stop-color="#2A2E2C"/><stop offset=".45" stop-color="#171A18"/><stop offset="1" stop-color="#0B0D0C"/></radialGradient>
      <radialGradient id="gpgRed" cx="50%" cy="18%" r="95%"><stop offset="0" stop-color="#5C2A1C"/><stop offset=".45" stop-color="#34190F"/><stop offset="1" stop-color="#120806"/></radialGradient>
      <radialGradient id="gpgGreen" cx="50%" cy="18%" r="95%"><stop offset="0" stop-color="#356449"/><stop offset=".45" stop-color="#1D3D2D"/><stop offset="1" stop-color="#0C1811"/></radialGradient>
      <linearGradient id="gpgDomeG" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#C9F9E2"/><stop offset="1" stop-color="#55D9A8"/></linearGradient>
      <linearGradient id="gpgDomeR" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#FFB49B"/><stop offset="1" stop-color="#FF5A3C"/></linearGradient>
      <radialGradient id="gtglowG"><stop offset="0" stop-color="#7CEFC8" stop-opacity=".6"/><stop offset="1" stop-color="#7CEFC8" stop-opacity="0"/></radialGradient>
      <radialGradient id="gtglowR"><stop offset="0" stop-color="#FF7A52" stop-opacity=".6"/><stop offset="1" stop-color="#FF7A52" stop-opacity="0"/></radialGradient>
    </defs>
    <rect width="360" height="174" rx="11" fill="url(#gpgBase)" stroke="#0A0A0A" stroke-width="3.4"/>
    <rect id="gtpR" width="360" height="174" rx="11" fill="url(#gpgRed)"/>
    <rect id="gtpG" width="360" height="174" rx="11" fill="url(#gpgGreen)"/>
    ${labels}
    <path d="${arcPath(-28.5,28.5,R)}" fill="none" stroke="#FAFAFA" stroke-width="1.6" stroke-linecap="round"/>
    <path d="${arcPath(-20,20,R)}" fill="none" stroke="#FAFAFA" stroke-width="2.6" stroke-linecap="round"/>
    <path d="${arcPath(-10,10,R)}" fill="none" stroke="#FFFFFF" stroke-width="3.4" stroke-linecap="round"/>
    <g id="gtneedle" style="transform-origin:180px 405.6px;transition:transform .12s cubic-bezier(.2,.7,.3,1)">
      <path id="gtglow2" d="${glowArc}" fill="none" stroke="#FF5A3C" stroke-width="7" stroke-linecap="round" opacity="0"/>
      <path id="gtglow1" d="${glowArc}" fill="none" stroke="#FF5A3C" stroke-width="3.2" stroke-linecap="round" opacity="0"/>
      <circle id="gtblobG" cx="180" cy="66" r="19" fill="url(#gtglowR)" opacity="0"/>
      <path id="gtblob" d="M 170.5 66 A 9.5 9.5 0 0 1 189.5 66 Z" fill="url(#gpgDomeR)" opacity="0"/>
    </g>
    <text id="gtfreq" x="180" y="98" text-anchor="middle" font-size="19" font-weight="700" fill="#FFFFFF"></text>
    <text id="gtstatus" x="180" y="123" text-anchor="middle" font-size="16.5" font-weight="800" letter-spacing="1.6" fill="#A8ADB5"></text>
    <text id="gtstrname" x="180" y="143" text-anchor="middle" font-size="12" letter-spacing="2" font-weight="600" fill="#9AA1A9"></text>
    <text x="30" y="142" font-size="20" fill="rgba(228,233,238,.72)">♭</text>
    <text x="330" y="142" font-size="22" fill="rgba(228,233,238,.72)" text-anchor="end">♯</text>
  </svg>`;
}
'''
html = html[:old_fn_start] + new_fn + html[old_fn_end:]

# ── 2. updateTunerUI: new sweep angle, dome/gradients, glow segments ──
html = swap('''  const deg = cents === null ? 0 : Math.max(-50, Math.min(50, cents))/50*55;''',
'''  const deg = cents === null ? 0 : Math.max(-50, Math.min(50, cents))/50*28.5;''',
html, label="deg 28.5")

html = swap('''  if (tRefs.needle){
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
  }''',
'''  if (tRefs.needle){
    tRefs.needle.style.transform = `rotate(${deg}deg)`;
    const domeCol = green ? "url(#gpgDomeG)" : "url(#gpgDomeR)";
    const glowCol = green ? "#7CEFC8" : "#FF5A3C";
    if (tRefs.blob){
      tRefs.blob.setAttribute("fill", domeCol);
      tRefs.blob.setAttribute("opacity", cents === null ? 0 : 1);
    }
    if (tRefs.blobG){
      tRefs.blobG.setAttribute("fill", green ? "url(#gtglowG)" : "url(#gtglowR)");
      tRefs.blobG.setAttribute("opacity", cents === null ? 0 : 1);
    }
    if (tRefs.glow1){
      tRefs.glow1.setAttribute("stroke", glowCol);
      tRefs.glow1.setAttribute("opacity", cents === null ? 0 : .85);
    }
    if (tRefs.glow2){
      tRefs.glow2.setAttribute("stroke", glowCol);
      tRefs.glow2.setAttribute("opacity", cents === null ? 0 : .4);
    }
  }''',
html, label="needle update")

html = swap('''    tRefs.status.setAttribute("fill", green ? "#4ADE80" : off ? "#FF8A66" : "#A1A1AA");''',
'''    tRefs.status.setAttribute("fill", green ? "#7CEFC8" : off ? "#FF8A66" : "#A8ADB5");''',
html, label="status colors")

html = swap('''    blob: wrap.querySelector("#gtblob"), blobG: wrap.querySelector("#gtblobG"), gtline: wrap.querySelector("#gtline"),''',
'''    blob: wrap.querySelector("#gtblob"), blobG: wrap.querySelector("#gtblobG"),
    glow1: wrap.querySelector("#gtglow1"), glow2: wrap.querySelector("#gtglow2"),''',
html, label="tRefs glow")

# ── 3. light page theme ──
html = swap('.gtw{height:calc(100dvh - var(--tabh,66px));background:#000;display:flex;flex-direction:column;overflow:hidden;color:#E4E4E7;user-select:none;-webkit-user-select:none}',
'.gtw{height:calc(100dvh - var(--tabh,66px));background:#ECEDEF;display:flex;flex-direction:column;overflow:hidden;color:#1B1F24;user-select:none;-webkit-user-select:none}',
html, label="page bg")

html = swap('.gttop .gttitle{position:absolute;left:16px;top:16px;font-size:16px;font-weight:700;color:#FFFFFF;letter-spacing:.3px}',
'.gttop .gttitle{position:absolute;left:18px;top:13px;font-size:20px;font-weight:800;color:#111827;letter-spacing:.2px}',
html, label="title")

html = swap('.gtmenu{width:38px;height:38px;border-radius:50%;border:1.5px solid #3F3F46;background:#18181B;color:#E4E4E7;display:flex;align-items:center;justify-content:center;padding:0}',
'.gtmenu{width:38px;height:38px;border:none;background:transparent;color:#111827;display:flex;align-items:center;justify-content:center;padding:0;cursor:pointer}',
html, label="hamburger")

html = swap('''  border-radius:99px;background:#FFFFFF;color:#18181B;font-size:12.5px;font-weight:600;display:flex;align-items:center;
  gap:6px;max-width:58vw;white-space:nowrap;overflow:hidden;cursor:pointer;font-family:inherit}''',
'''  border-radius:99px;background:#FFFFFF;color:#111827;font-size:14.5px;font-weight:600;display:flex;align-items:center;
  gap:6px;max-width:58vw;white-space:nowrap;overflow:hidden;cursor:pointer;font-family:inherit;box-shadow:0 1px 4px rgba(15,23,42,.12)}''',
html, label="pill")

html = swap('.gtmsg{flex:0 0 auto;min-height:18px;text-align:center;font-size:12px;font-weight:500;color:#ECBF61;padding:8px 18px 0;line-height:1.45}',
'.gtmsg{flex:0 0 auto;min-height:18px;text-align:center;font-size:12px;font-weight:600;color:#A16207;padding:8px 18px 0;line-height:1.45}',
html, label="hint")

html = swap('.gtstage{flex:1 1 auto;min-height:0;position:relative;display:flex;align-items:center;justify-content:center}',
'.gtstage{flex:1 1 auto;min-height:0;position:relative;display:flex;align-items:center;justify-content:center;background:#101013;border-radius:26px;margin:6px 12px 0}',
html, label="stage card")

html = swap('.gtseg{display:flex;background:#1C1C1E;border:1px solid #3F3F46;border-radius:9999px;padding:3px;gap:2px}',
'.gtseg{display:flex;background:#242427;border:none;border-radius:9999px;padding:3px;gap:2px;box-shadow:0 1px 4px rgba(15,23,42,.14)}',
html, label="seg container")

html = swap('''.gtseg button{padding:9px 24px;border-radius:9999px;border:none;background:transparent;color:#9CA3AF;
  font-size:12px;font-weight:700;letter-spacing:2.5px;font-family:inherit;cursor:pointer}''',
'''.gtseg button{padding:9px 24px;border-radius:9999px;border:none;background:transparent;color:#A6AAB2;
  font-size:12px;font-weight:700;letter-spacing:2.5px;font-family:inherit;cursor:pointer}''',
html, label="seg button")

html = swap('.gtseg button.on{background:#E4E4E7;color:#111118}',
'.gtseg button.on{background:#F4F4F5;color:#111118}',
html, label="seg active")

open(PAGE, "w").write(html)
print(f"splice6 ok: {orig} -> {len(html)} bytes")
