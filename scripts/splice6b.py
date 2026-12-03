"""Round 6b web: fine-tune gauge to reference (wider panel, bigger labels,
crisper dome with elliptical shape, thicker arc apex, deeper green, subtler
halo, bigger sharp/flat marks)."""
import re

PAGE = "/home/z/my-project/download/scriptura-web/index.html"
html = open(PAGE).read()
orig = len(html)

def swap(old, new, s, label=""):
    n = s.count(old)
    assert n == 1, f"literal not unique ({n}): {label}"
    return s.replace(old, new, 1)

# panel wider (reference: ~94.5% of screen width)
html = swap('.gtgauge svg{display:block;width:min(88vw,400px);height:auto;margin:0 auto}',
            '.gtgauge svg{display:block;width:min(94vw,406px);height:auto;margin:0 auto}',
            html, label="svg width")

# labels bigger (reference ~14 at this scale)
html = swap('''    labels+=`<text x="${lp.x.toFixed(1)}" y="${(lp.y+4).toFixed(1)}" font-size="12.5" font-weight="600" fill="${c===0?"#EFF1F3":"#C7CCD2"}" text-anchor="middle">${c>0?"+"+c:c}</text>`;''',
'''    labels+=`<text x="${lp.x.toFixed(1)}" y="${(lp.y+4).toFixed(1)}" font-size="14" font-weight="600" fill="${c===0?"#EFF1F3":"#C7CCD2"}" text-anchor="middle">${c>0?"+"+c:c}</text>`;''',
html, label="label size")

# white arc: thicker core, slimmer tails (reference taper)
html = swap('''    <path d="${arcPath(-28.5,28.5,R)}" fill="none" stroke="#FAFAFA" stroke-width="1.6" stroke-linecap="round"/>
    <path d="${arcPath(-20,20,R)}" fill="none" stroke="#FAFAFA" stroke-width="2.6" stroke-linecap="round"/>
    <path d="${arcPath(-10,10,R)}" fill="none" stroke="#FFFFFF" stroke-width="3.4" stroke-linecap="round"/>''',
'''    <path d="${arcPath(-28.5,28.5,R)}" fill="none" stroke="#FAFAFA" stroke-width="1.4" stroke-linecap="round"/>
    <path d="${arcPath(-20,20,R)}" fill="none" stroke="#FAFAFA" stroke-width="2.8" stroke-linecap="round"/>
    <path d="${arcPath(-10,10,R)}" fill="none" stroke="#FFFFFF" stroke-width="4.2" stroke-linecap="round"/>''',
html, label="arc taper")

# glow streak: brighter, hugging the arc; halo subtler
html = swap('''      <path id="gtglow2" d="${glowArc}" fill="none" stroke="#FF5A3C" stroke-width="7" stroke-linecap="round" opacity="0"/>
      <path id="gtglow1" d="${glowArc}" fill="none" stroke="#FF5A3C" stroke-width="3.2" stroke-linecap="round" opacity="0"/>
      <circle id="gtblobG" cx="180" cy="66" r="19" fill="url(#gtglowR)" opacity="0"/>
      <path id="gtblob" d="M 170.5 66 A 9.5 9.5 0 0 1 189.5 66 Z" fill="url(#gpgDomeR)" opacity="0"/>''',
'''      <path id="gtglow2" d="${glowArc}" fill="none" stroke="#FF5A3C" stroke-width="8" stroke-linecap="round" opacity="0"/>
      <path id="gtglow1" d="${glowArc}" fill="none" stroke="#FF5A3C" stroke-width="4.5" stroke-linecap="round" opacity="0"/>
      <circle id="gtblobG" cx="180" cy="66" r="13" fill="url(#gtglowR)" opacity="0"/>
      <path id="gtblob" d="M 170.5 66 A 9.5 12 0 0 1 189.5 66 Z" fill="url(#gpgDomeR)" opacity="0"/>''',
html, label="dome+glow")

# readout sizes (reference proportions)
html = swap('''    <text id="gtfreq" x="180" y="98" text-anchor="middle" font-size="19" font-weight="700" fill="#FFFFFF"></text>''',
'''    <text id="gtfreq" x="180" y="98" text-anchor="middle" font-size="20.5" font-weight="700" fill="#FFFFFF"></text>''',
html, label="freq size")

html = swap('''    <text id="gtstatus" x="180" y="123" text-anchor="middle" font-size="16.5" font-weight="800" letter-spacing="1.6" fill="#A8ADB5"></text>''',
'''    <text id="gtstatus" x="180" y="123" text-anchor="middle" font-size="17" font-weight="800" letter-spacing="1.6" fill="#A8ADB5"></text>''',
html, label="status size")

html = swap('''    <text id="gtstrname" x="180" y="143" text-anchor="middle" font-size="12" letter-spacing="2" font-weight="600" fill="#9AA1A9"></text>''',
'''    <text id="gtstrname" x="180" y="143" text-anchor="middle" font-size="12.5" letter-spacing="2" font-weight="600" fill="#9AA1A9"></text>''',
html, label="string size")

# corner marks bigger + brighter
html = swap('''    <text x="30" y="142" font-size="20" fill="rgba(228,233,238,.72)">♭</text>
    <text x="330" y="142" font-size="22" fill="rgba(228,233,238,.72)" text-anchor="end">♯</text>''',
'''    <text x="28" y="141" font-size="21" fill="rgba(232,236,240,.8)">♭</text>
    <text x="332" y="142" font-size="24" fill="rgba(232,236,240,.8)" text-anchor="end">♯</text>''',
html, label="corner marks")

# deeper reference green
html = swap('<radialGradient id="gpgGreen" cx="50%" cy="18%" r="95%"><stop offset="0" stop-color="#356449"/><stop offset=".45" stop-color="#1D3D2D"/><stop offset="1" stop-color="#0C1811"/></radialGradient>',
            '<radialGradient id="gpgGreen" cx="50%" cy="18%" r="95%"><stop offset="0" stop-color="#3A6B4F"/><stop offset=".45" stop-color="#224A31"/><stop offset="1" stop-color="#0D1B12"/></radialGradient>',
            html, label="green tint")

# hamburger heavier
html = swap('<button class="gtmenu" id="gtmenu" title="Select instrument"><svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round"><path d="M4 7h16M4 12h16M4 17h16"/></svg></button>',
            '<button class="gtmenu" id="gtmenu" title="Select instrument"><svg width="22" height="22" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.6" stroke-linecap="round"><path d="M4 7h16M4 12h16M4 17h16"/></svg></button>',
            html, label="hamburger")

open(PAGE, "w").write(html)
print(f"splice6b ok: {orig} -> {len(html)} bytes")
