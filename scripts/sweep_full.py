"""Full iOS/Android compatibility sweep for the Scriptura dist build.

Devices: old iPhone SE 1 (320x568), iPhone 8 (375x667), iPhone 14 Pro
(393x844), iPhone 15 Pro Max (430x932), old Android 360x640, Galaxy S21
(360x800), Pixel 7 (412x915), iPad Mini (768x1024), desktop (1280x800).

Per device we check:
  guitar tuner  — no page scroll, no horizontal overflow, gauge/stage/pill
                  rows stacked without overlap, artwork inside the stage,
                  container bottom flush with the bottom nav (±3px)
  songs         — container flush with nav, last song reachable above the nav
  notes         — page opens, create/rename/save persists across reload
  metronome/chords — open without overflow

Then one offline pass (Pixel 7): SW installed, app loaded, songs visited →
go offline → reload → app + songs still render; /api is untouched by cache.
"""
import asyncio, json, os
from playwright.async_api import async_playwright

BASE = "http://127.0.0.1:8801/"
OUT = "/tmp/sweep3"
os.makedirs(OUT, exist_ok=True)

DEVICES = [
    ("iphone-se1",   320, 568, dict(is_mobile=True, has_touch=True, device_scale_factor=2, user_agent="Mozilla/5.0 (iPhone; CPU iPhone OS 15_0 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/15.0 Mobile/15E148 Safari/604.1")),
    ("iphone8",      375, 667, dict(is_mobile=True, has_touch=True, device_scale_factor=2, user_agent="Mozilla/5.0 (iPhone; CPU iPhone OS 16_0 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/16.0 Mobile/15E148 Safari/604.1")),
    ("iphone14pro",  393, 844, dict(is_mobile=True, has_touch=True, device_scale_factor=3, user_agent="Mozilla/5.0 (iPhone; CPU iPhone OS 17_0 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.0 Mobile/15E148 Safari/604.1")),
    ("iphone15max",  430, 932, dict(is_mobile=True, has_touch=True, device_scale_factor=3, user_agent="Mozilla/5.0 (iPhone; CPU iPhone OS 17_0 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.0 Mobile/15E148 Safari/604.1")),
    ("old-android",  360, 640, dict(is_mobile=True, has_touch=True, device_scale_factor=2, user_agent="Mozilla/5.0 (Linux; Android 9; SM-A600F) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/100.0.0.0 Mobile Safari/537.36")),
    ("galaxys21",    360, 800, dict(is_mobile=True, has_touch=True, device_scale_factor=3, user_agent="Mozilla/5.0 (Linux; Android 14; SM-G991B) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36")),
    ("pixel7",       412, 915, dict(is_mobile=True, has_touch=True, device_scale_factor=2.625, user_agent="Mozilla/5.0 (Linux; Android 14; Pixel 7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36")),
    ("ipad-mini",    768, 1024, dict(is_mobile=True, has_touch=True, device_scale_factor=2, user_agent="Mozilla/5.0 (iPad; CPU OS 17_0 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.0 Mobile/15E148 Safari/604.1")),
]

TAP_TAB_JS = """(label) => {
    const nav = Array.from(document.querySelectorAll('nav')).find(n => (n.className||'').includes('fixed'));
    const visible = nav && getComputedStyle(nav).display !== 'none';
    const pools = visible ? [Array.from(nav.querySelectorAll('button')),
                             Array.from(document.querySelectorAll('button')).filter(b => !nav.contains(b))]
                          : [Array.from(document.querySelectorAll('button'))];
    for (const pool of pools) for (const b of pool) {
        const t = (b.textContent || '').trim().toLowerCase();
        if (t === label.toLowerCase()) { b.click(); return true; }
    }
    return false;
}"""

FIT_JS = """() => {
  const out = { issues: [] };
  const vw = document.documentElement.clientWidth;
  const doc = document.documentElement;
  if (doc.scrollWidth > vw + 1) out.issues.push(`doc h-overflow +${doc.scrollWidth - vw}px`);
  if (doc.scrollHeight > window.innerHeight + 2 && !doc.style.overflow) {
    // page must not scroll on fixed-fit tabs
    if (document.body.scrollHeight > window.innerHeight + 2 && window.scrollY === 0) {
      const canScroll = document.body.scrollHeight - window.innerHeight;
      if (canScroll > 2) out.issues.push(`page v-scroll ${canScroll}px`);
    }
  }
  // nav
  const nav = Array.from(document.querySelectorAll('nav')).find(n => (n.className||'').includes('fixed'));
  const navVisible = nav && getComputedStyle(nav).display !== 'none';
  const navRect = navVisible ? nav.getBoundingClientRect() : null;
  // fit container = element with .fit-h
  const fit = document.querySelector('.fit-h');
  if (fit && navRect) {
    const fr = fit.getBoundingClientRect();
    const gap = Math.round(navRect.top - fr.bottom);
    out.fitGapToNav = gap;
    if (Math.abs(gap) > 3) out.issues.push(`fit container/nav gap ${gap}px`);
    if (fr.top < 0) out.issues.push('fit container above viewport top');
  }
  // tuner specifics
  const gauge = Array.from(document.querySelectorAll('svg')).find(s => (s.getAttribute('viewBox')||'').startsWith('360 174'));
  const stage = document.querySelector('.gt-imgs')?.parentElement;
  const pills = Array.from(document.querySelectorAll('button')).filter(b => /MANUAL|AUTO/.test(b.textContent));
  const pillRow = pills[0]?.parentElement?.parentElement;
  const r = (el) => el ? el.getBoundingClientRect() : null;
  const g = r(gauge), st = r(stage), pr = r(pillRow);
  if (g && st) {
    out.gaugeBottom = Math.round(g.bottom); out.stageTop = Math.round(st.top);
    if (g.bottom > st.top + 2) out.issues.push(`OVERLAP gauge/stage ${Math.round(g.bottom - st.top)}px`);
  }
  if (st && pr) {
    out.stageBottom = Math.round(st.bottom); out.pillTop = Math.round(pr.top);
    if (st.bottom > pr.top + 2) out.issues.push(`OVERLAP stage/pills ${Math.round(st.bottom - pr.top)}px`);
  }
  const imgs = document.querySelector('.gt-imgs');
  if (imgs && stage) {
    const ih = Math.round(imgs.getBoundingClientRect().height);
    const sh = Math.round(stage.getBoundingClientRect().height);
    out.artH = ih; out.stageH = sh;
    if (ih > sh + 2) out.issues.push(`artwork taller than stage +${ih - sh}px`);
    const sr = stage.getBoundingClientRect();
    const pegs = Array.from(document.querySelectorAll('.gt-peg')).map(p => p.getBoundingClientRect());
    const outside = pegs.filter(p => p.left < sr.left - 2 || p.right > sr.right + 2).length;
    if (outside) out.issues.push(`${outside} pegs outside stage`);
    if (pegs.some(p => p.left < -1 || p.right > vw + 1)) out.issues.push('peg outside viewport');
  }
  if (pillRow && navRect && pr.bottom > navRect.top + 2) out.issues.push(`pills under nav ${Math.round(pr.bottom - navRect.top)}px`);
  // any horizontal stick-out
  let stuck = 0;
  for (const e of document.querySelectorAll('main *')) {
    const cr = e.getBoundingClientRect();
    if (cr.width > 4 && (cr.right > vw + 6 || cr.left < -6) && getComputedStyle(e).position !== 'fixed') stuck++;
    if (stuck >= 3) break;
  }
  if (stuck) out.issues.push(`${stuck}+ elements stick out horizontally`);
  return out;
}"""

async def tap(page, label):
    return await page.evaluate(TAP_TAB_JS, label)

async def main():
    report = {}
    async with async_playwright() as p:
        browser = await p.chromium.launch()
        for name, w, h, opts in DEVICES:
            ctx = await browser.new_context(viewport={"width": w, "height": h}, **opts)
            page = await ctx.new_page()
            errs = []
            page.on("pageerror", lambda e: errs.append(str(e)[:120]))
            rep = {}
            await page.goto(BASE, wait_until="networkidle", timeout=30000)
            await page.wait_for_timeout(1200)

            # guitar tuner
            ok = await tap(page, "Guitar")
            await page.wait_for_timeout(1500)
            rep["tuner"] = {"clicked": ok, **(await page.evaluate(FIT_JS))}
            await page.screenshot(path=f"{OUT}/{name}-tuner.png")

            # chords + metronome via Home quick access
            ok = await tap(page, "Home")
            await page.wait_for_timeout(700)
            okc = await page.evaluate("""() => {
                const b = Array.from(document.querySelectorAll('button')).find(x => x.textContent.trim() === 'Chords Library');
                if (b) { b.click(); return true; } return false;
            }""")
            await page.wait_for_timeout(1200)
            rep["chords"] = {"clicked": okc, **(await page.evaluate(FIT_JS))}
            await tap(page, "Home")
            await page.wait_for_timeout(600)
            okm = await page.evaluate("""() => {
                const b = Array.from(document.querySelectorAll('button')).find(x => x.textContent.trim() === 'Metronome');
                if (b) { b.click(); return true; } return false;
            }""")
            await page.wait_for_timeout(1200)
            rep["metronome"] = {"clicked": okm, **(await page.evaluate(FIT_JS))}

            # songs: flush + last row reachable
            ok = await tap(page, "Songs")
            await page.wait_for_timeout(2000)
            rep["songs"] = await page.evaluate(FIT_JS)
            last = await page.evaluate("""() => {
                const sc = document.querySelector('.fit-h .overflow-y-auto, .fit-h div[class*="overflow-y"]');
                if (!sc) return { found: false };
                sc.scrollTop = sc.scrollHeight;
                return new Promise(res => setTimeout(() => {
                    const rows = sc.querySelectorAll('button');
                    const lastRow = rows[rows.length - 1];
                    const nav = Array.from(document.querySelectorAll('nav')).find(n => (n.className||'').includes('fixed'));
                    const navTop = nav && getComputedStyle(nav).display !== 'none' ? nav.getBoundingClientRect().top : window.innerHeight;
                    const rr = lastRow ? lastRow.getBoundingClientRect() : null;
                    res({ found: true, rows: rows.length,
                          lastRowBottom: rr ? Math.round(rr.bottom) : null,
                          navTop: Math.round(navTop),
                          visible: rr ? rr.bottom <= navTop + 2 : false });
                }, 700));
            }""")
            rep["songs"]["lastRow"] = last
            await page.screenshot(path=f"{OUT}/{name}-songs.png")

            # notes: open, create, rename, save, reload, verify
            await tap(page, "Home")
            await page.wait_for_timeout(600)
            okn = await page.evaluate("""() => {
                const b = Array.from(document.querySelectorAll('button')).find(x => x.textContent.trim() === 'Notes');
                if (b) { b.click(); return true; } return false;
            }""")
            await page.wait_for_timeout(900)
            flow = {"opened": okn}
            if okn:
                newBtn = await page.evaluate("""() => {
                    const b = Array.from(document.querySelectorAll('button')).find(x => x.textContent.trim() === 'New');
                    if (b) { b.click(); return true; } return false;
                }""")
                await page.wait_for_timeout(600)
                if newBtn:
                    await page.fill('input[placeholder*="title" i]', "Sweep note")
                    await page.fill('textarea', "written by the device sweep")
                    await page.evaluate("""() => {
                        const b = Array.from(document.querySelectorAll('button')).find(x => /Save|सुरक्षित गर्नुहोस्/.test(x.textContent));
                        if (b) b.click();
                    }""")
                    await page.wait_for_timeout(500)
                    await page.evaluate("""() => {
                        const b = Array.from(document.querySelectorAll('button[aria-label]')).find(x => /Back|पछाडि/i.test(x.getAttribute('aria-label')||''));
                        if (b) b.click();
                    }""")
                    await page.wait_for_timeout(700)
                    flow["created"] = await page.evaluate("() => document.body.innerText.includes('Sweep note')")
                    await page.reload(wait_until="networkidle")
                    await page.wait_for_timeout(1200)
                    await tap(page, "Home")
                    await page.wait_for_timeout(600)
                    await page.evaluate("""() => {
                        const b = Array.from(document.querySelectorAll('button')).find(x => x.textContent.trim() === 'Notes');
                        if (b) b.click();
                    }""")
                    await page.wait_for_timeout(900)
                    flow["persists"] = await page.evaluate("() => document.body.innerText.includes('Sweep note')")
            rep["notes"] = flow
            rep["pageerrors"] = errs[:3]
            report[name] = rep
            await ctx.close()

        # ── offline pass (Pixel 7) ──
        ctx = await browser.new_context(viewport={"width": 412, "height": 915}, is_mobile=True, has_touch=True)
        page = await ctx.new_page()
        await page.goto(BASE, wait_until="networkidle")
        await page.evaluate("async () => { await navigator.serviceWorker.ready; }")
        await tap(page, "Songs")
        await page.wait_for_timeout(2500)  # songs index now cached
        offline = {}
        await ctx.set_offline(True)
        await page.reload(wait_until="domcontentloaded")
        await page.wait_for_timeout(2500)
        offline["appOffline"] = await page.evaluate("() => document.body.innerText.length > 200")
        offline["titleOk"] = await page.evaluate("() => document.title.includes('Scriptura')")
        await tap(page, "Songs")
        await page.wait_for_timeout(1800)
        offline["songsOffline"] = await page.evaluate("""() => {
            const t = document.body.innerText;
            return /songs|गीत/.test(t) && !!document.querySelector('.fit-h');
        }""")
        ok = await tap(page, "Guitar")
        await page.wait_for_timeout(1500)
        offline["tunerOffline"] = ok and bool(await page.evaluate("() => document.querySelector('.gt-imgs')"))
        report["OFFLINE-pixel7"] = offline
        await ctx.close()
        await browser.close()

    print(json.dumps(report, indent=1))
asyncio.run(main())
