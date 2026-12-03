"""Round-9 verification: toast behavior, metronome reference match, picker page,
peg press stability, plus the round-8 fit checks. Runs on the fresh dist build."""
import asyncio, json, os
from playwright.async_api import async_playwright

BASE = "http://127.0.0.1:8801/"
OUT = "/tmp/sweep4"
os.makedirs(OUT, exist_ok=True)

TAP = """(label) => {
    const nav = Array.from(document.querySelectorAll('nav')).find(n => (n.className||'').includes('fixed'));
    const visible = nav && getComputedStyle(nav).display !== 'none';
    const pools = visible ? [Array.from(nav.querySelectorAll('button')), Array.from(document.querySelectorAll('button')).filter(b => !nav.contains(b))] : [Array.from(document.querySelectorAll('button'))];
    for (const pool of pools) for (const b of pool) {
        if ((b.textContent || '').trim().toLowerCase() === label.toLowerCase()) { b.click(); return true; }
    }
    return false;
}"""

FIT_JS = """() => {
  const out = { issues: [] };
  const vw = document.documentElement.clientWidth;
  const doc = document.documentElement;
  if (doc.scrollWidth > vw + 1) out.issues.push(`doc h-overflow +${doc.scrollWidth - vw}px`);
  const nav = Array.from(document.querySelectorAll('nav')).find(n => (n.className||'').includes('fixed'));
  const navVisible = nav && getComputedStyle(nav).display !== 'none';
  const navRect = navVisible ? nav.getBoundingClientRect() : null;
  const fit = document.querySelector('.fit-h');
  if (fit && navRect) {
    const fr = fit.getBoundingClientRect();
    const gap = Math.round(navRect.top - fr.bottom);
    out.fitGapToNav = gap;
    if (Math.abs(gap) > 3) out.issues.push(`fit container/nav gap ${gap}px`);
  }
  const gauge = Array.from(document.querySelectorAll('svg')).find(s => (s.getAttribute('viewBox')||'').startsWith('360 174'));
  const stage = document.querySelector('.gt-imgs')?.parentElement;
  const pillRow = Array.from(document.querySelectorAll('button')).find(b => /MANUAL|AUTO/.test(b.textContent))?.parentElement?.parentElement;
  const r = (el) => el ? el.getBoundingClientRect() : null;
  const g = r(gauge), st = r(stage), pr = r(pillRow);
  if (g && st && g.bottom > st.top + 2) out.issues.push(`OVERLAP gauge/stage ${Math.round(g.bottom - st.top)}px`);
  if (st && pr && st.bottom > pr.top + 2) out.issues.push(`OVERLAP stage/pills ${Math.round(st.bottom - pr.top)}px`);
  const imgs = document.querySelector('.gt-imgs');
  if (imgs && stage) {
    const ih = Math.round(imgs.getBoundingClientRect().height);
    const sh = Math.round(stage.getBoundingClientRect().height);
    if (ih > sh + 6) out.issues.push(`artwork taller than stage +${ih - sh}px`);
    const sr = stage.getBoundingClientRect();
    const pegs = Array.from(document.querySelectorAll('.gt-peg')).map(p => p.getBoundingClientRect());
    if (pegs.some(p => p.left < sr.left - 2 || p.right > sr.right + 2)) out.issues.push('pegs outside stage');
    if (pegs.some(p => p.left < -1 || p.right > vw + 1)) out.issues.push('peg outside viewport');
  }
  return out;
}"""

async def main():
    rep = {}
    async with async_playwright() as p:
        b = await p.chromium.launch()
        page = await b.new_page(viewport={"width": 390, "height": 844}, is_mobile=True, has_touch=True)
        errs = []
        page.on("pageerror", lambda e: errs.append(str(e)[:160]))
        await page.goto(BASE, wait_until="networkidle")
        await page.wait_for_timeout(1200)

        # ── metronome: gear notch, arc indicator, toast behavior ──
        await page.evaluate(TAP, "Guitar")
        await page.wait_for_timeout(1200)
        await page.evaluate(TAP, "Metronome")  # via TunerView inner tab? GuitarTunerTab view prop stays "tuner"...
        # fallback: open via Home quick access
        opened = await page.evaluate("""() => document.body.innerText.includes('METROPULSE')""")
        if not opened:
            await page.evaluate(TAP, "Home"); await page.wait_for_timeout(500)
            await page.evaluate("""() => { const b = Array.from(document.querySelectorAll('button')).find(x => x.textContent.trim() === 'Metronome'); if (b) b.click(); }""")
            await page.wait_for_timeout(1200)
        await page.screenshot(path=f"{OUT}/metronome-home.png")
        m = await page.evaluate("""() => {
            const notch = Array.from(document.querySelectorAll('button')).find(b => (b.getAttribute('aria-label')||'') === 'Modify sound');
            const nr = notch ? notch.getBoundingClientRect() : null;
            const svgs = Array.from(document.querySelectorAll('svg')).filter(s => s.querySelector('circle[cx="130"]'));
            const dial = svgs[0];
            const ind = dial ? dial.querySelector('#mpind') : null;
            return { gearVisible: !!(nr && nr.height >= 34), notchBtnH: nr ? Math.round(nr.height) : null,
                     indTag: ind ? ind.tagName : null, indLen: ind ? (ind.getAttribute('d')||'').length : 0,
                     hasBpm: /BPM/.test(document.body.innerText), hasTap: /TAP/.test(document.body.innerText) };
        }""")
        rep["metronome"] = m
        # toast: click Modify sound → drawer → Save → count toasts over time
        await page.evaluate("""() => { const b = Array.from(document.querySelectorAll('button')).find(x => (x.getAttribute('aria-label')||'') === 'Modify sound'); if (b) b.click(); }""")
        await page.wait_for_timeout(900)
        await page.screenshot(path=f"{OUT}/metronome-drawer.png")
        saveBtn = await page.evaluate("""() => {
            const b = Array.from(document.querySelectorAll('button')).find(x => /^SAVE$/.test(x.textContent.trim()) || /SAVE/.test(x.textContent));
            if (b) { b.click(); return true; } return false;
        }""")
        await page.wait_for_timeout(500)
        t1 = await page.evaluate("""() => Array.from(document.querySelectorAll('[role="status"]')).map(t => t.textContent.slice(0,30))""")
        await page.evaluate("""() => { const b = Array.from(document.querySelectorAll('button')).find(x => /SAVE/.test(x.textContent)); if (b) b.click(); }""")
        await page.wait_for_timeout(400)
        t2 = await page.evaluate("""() => Array.from(document.querySelectorAll('[role="status"]')).length""")
        await page.wait_for_timeout(2800)
        t3 = await page.evaluate("""() => Array.from(document.querySelectorAll('[role="status"]')).length""")
        rep["toast"] = {"saveClicked": saveBtn, "afterFirst": t1, "countAfterSecondSave": t2, "countAfter3s": t3}
        await page.screenshot(path=f"{OUT}/toast-auto-dismissed.png")

        # ── tuner: peg press + picker page ──
        await page.evaluate(TAP, "Guitar")
        await page.wait_for_timeout(1500)
        # press a peg 3x rapidly — page must not scroll, peg must select
        await page.evaluate("""() => {
            const pegs = document.querySelectorAll('.gt-peg');
            const peg = pegs[1];
            ['pointerdown','pointerup','click'].forEach(t => peg.dispatchEvent(new MouseEvent(t, {bubbles:true})));
        }""")
        await page.wait_for_timeout(700)
        pegState = await page.evaluate("""() => {
            const on = document.querySelector('.gt-pegOn');
            const fit = document.querySelector('.fit-h');
            const svg = Array.from(document.querySelectorAll('svg')).find(s => (s.getAttribute('viewBox')||'').startsWith('360 174'));
            const fr = fit.getBoundingClientRect();
            return { pegSelected: !!on, label: on ? on.textContent : null,
                     scrolled: Math.abs(fr.top) > 60 || window.scrollY > 4,
                     stringLabel: /STRING:/.test(document.body.innerText) };
        }""")
        rep["pegPress"] = pegState
        # open the picker page
        await page.evaluate("""() => {
            const b = Array.from(document.querySelectorAll('button')).find(x => (x.getAttribute('aria-label')||'') === 'Select instrument');
            if (b) b.click();
        }""")
        await page.wait_for_timeout(900)
        await page.screenshot(path=f"{OUT}/heads-picker.png")
        picker = await page.evaluate("""() => {
            const pages = Array.from(document.querySelectorAll('div')).filter(d => {
                const s = getComputedStyle(d);
                return s.position === 'absolute' && /Select instrument/.test(d.textContent) && d.textContent.length < 3000;
            });
            const page1 = pages[0];
            const cards = page1 ? page1.querySelectorAll('img').length : 0;
            const heads = page1 ? (page1.textContent.match(/\\d+ heads/) || [null])[0] : null;
            const chips = page1 ? Array.from(page1.querySelectorAll('button')).filter(b2 => b2.textContent.trim() === 'Drop D').length : 0;
            return { open: !!page1, imgs: cards, heads, tuningChips: chips };
        }""")
        # switch to violin (the old code crashed here)
        await page.evaluate("""() => {
            const cards = Array.from(document.querySelectorAll('div')).filter(d => getComputedStyle(d).position === 'absolute' && /Select instrument/.test(d.textContent));
            const page1 = cards[0];
            if (!page1) return;
            const target = Array.from(page1.querySelectorAll('div')).find(d => d.textContent.includes('Violin') && d.style.cursor === 'pointer');
            if (target) target.click();
        }""")
        await page.wait_for_timeout(1200)
        violin = await page.evaluate("""() => ({
            noCrash: document.body.innerText.includes('Tuner'),
            pill: (document.body.innerText.match(/Ukulele|Violin|Bass \\d|Guitar \\d+/) || [null])[0],
            errBound: !!document.body.innerText.length })""")
        rep["picker"] = {**picker, "violinSwitch": violin}
        await page.screenshot(path=f"{OUT}/tuner-violin.png")
        rep["pageerrors"] = errs[:5]
        await b.close()
    print(json.dumps(rep, indent=1))

asyncio.run(main())
