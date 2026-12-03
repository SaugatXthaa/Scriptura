"""Round-6 verification: piano tone-visibility matrix (web+PWA), tuner
pixel-matched gauge states, light theme, side-by-side comparison render."""
import asyncio
from playwright.async_api import async_playwright

async def main():
    async with async_playwright() as p:
        browser = await p.chromium.launch(args=["--use-fake-device-for-media-stream", "--use-fake-ui-for-media-stream"])

        # ── WEB: piano full matrix + tuner states ──
        page = await browser.new_page(viewport={"width": 430, "height": 932}, is_mobile=True, has_touch=True)
        errs = []
        page.on("pageerror", lambda e: errs.append("W:" + str(e)[:100]))
        await page.goto("http://127.0.0.1:8777/index.html", wait_until="domcontentloaded", timeout=60000)
        await page.wait_for_timeout(1800)
        pv = await page.evaluate("""() => {
          let checked = 0, bad = [];
          ALL_ROOTS.forEach(r => CHORD_TYPES.forEach(t => {
            allVoicings('piano', r, t.id).forEach(v => {
              const midis = [...new Set(v.piano.midis)];
              const svg = pianoKeysSVG(v.piano.midis, false);
              const greens = (svg.match(/fill="#22c55e"/g) || []).length;
              checked++;
              if (greens !== midis.length) bad.push(r + t.id + '[' + v.posName + '] greens=' + greens + ' want=' + midis.length);
            });
          }));
          // explicit C5 case: C major 1st inversion must show C5
          const cm = allVoicings('piano', 'C', 'major')[1];
          const hasC5 = cm.piano.midis.includes(72) ? pianoKeysSVG(cm.piano.midis, false).includes('>C</text>') : 'n/a';
          return { checked, bad: bad.slice(0, 6), cmMidis: cm.piano.midis, hasC5 };
        }""")
        print("WEB piano:", pv)
        # tuner states via injection
        await page.evaluate("goTab('guitar', true)")
        await page.wait_for_timeout(2200)
        listen = await page.evaluate("T.listening")
        shots = {}
        for name, cents, tune in (("pullup", -30, False), ("perfect", 0, True), ("tunedown", 35, False), ("idle", None, False)):
            await page.evaluate(f"""() => {{
              T.cents = {cents if cents is not None else 'null'};
              T.inTune = {str(tune).lower()};
              T.listening = true;
              T.targetNote = tTargets()[2] || null;
              updateTunerUI();
            }}""")
            await page.wait_for_timeout(450)
            st = await page.evaluate("""() => ({
                deg: document.querySelector('#gtneedle').style.transform,
                domeFill: document.querySelector('#gtblob').getAttribute('fill'),
                domeOp: document.querySelector('#gtblob').getAttribute('opacity'),
                glow: document.querySelector('#gtglow1').getAttribute('opacity'),
                panelG: getComputedStyle(document.querySelector('#gtpG')).opacity,
                panelR: getComputedStyle(document.querySelector('#gtpR')).opacity,
                status: document.querySelector('#gtstatus').textContent,
                freq: document.querySelector('#gtfreq').textContent,
                titleCol: getComputedStyle(document.querySelector('.gttitle')).color,
                pageBg: getComputedStyle(document.querySelector('.gtw')).backgroundColor,
                ticks: document.querySelectorAll('.gtgauge line').length,
            })""")
            shots[name] = st
            await page.screenshot(path=f"/tmp/render/r6_web_{name}.png")
        for k, v in shots.items(): print(f"  {k}: {v}")
        print("WEB listening:", listen, "| errors:", errs or "none")
        await page.close()

        # ── PWA: piano matrix offline bundle already covered; UI probe + tuner visual ──
        page = await browser.new_page(viewport={"width": 430, "height": 932}, is_mobile=True, has_touch=True)
        errs2 = []
        page.on("pageerror", lambda e: errs2.append("P:" + str(e)[:100]))
        await page.goto("http://127.0.0.1:4173/", wait_until="domcontentloaded", timeout=60000)
        await page.wait_for_timeout(3000)
        await page.evaluate("""() => { const els=[...document.querySelectorAll('button, div')].filter(e=>/^Chords Library$/.test(e.textContent.trim()) && e.offsetParent); if(els.length) els[els.length-1].click(); }""")
        await page.wait_for_timeout(1600)
        await page.evaluate("""() => { const b=[...document.querySelectorAll('button')].find(x=>x.textContent.trim()==='Piano' && x.offsetParent); if(b) b.click(); }""")
        await page.wait_for_timeout(600)
        # C major 1st inversion (dot 2) — the C5 case the user reported
        probe = []
        for typ in ("major", "minor"):
            await page.evaluate(f"""() => {{ const b=[...document.querySelectorAll('button')].find(x=>x.textContent.trim()==='{typ}' && x.offsetParent); if(b) b.click(); }}""")
            await page.wait_for_timeout(400)
            dots = await page.evaluate("""() => [...document.querySelectorAll('button')].filter(b=>/^[•●]$/.test(b.textContent.trim()) || b.textContent.trim()==='').length""")
            # click the 2nd dot (1st inversion)
            await page.evaluate("""() => { const dots=[...document.querySelectorAll('button,span,i,div')].filter(e=>e.offsetParent && e.getBoundingClientRect().width<20 && e.getBoundingClientRect().height<20 && e.className && String(e.className).includes('dot')); if(dots[1]) dots[1].click(); }""")
            await page.wait_for_timeout(500)
            r = await page.evaluate("""() => {
                let names = [], greens = 0;
                document.querySelectorAll('svg').forEach(sv => {
                    const ns = [...sv.querySelectorAll('text')].map(t=>t.textContent.trim()).filter(t=>/^[A-G]#?$/.test(t));
                    const g = (sv.outerHTML.match(/#22c55e/g)||[]).length;
                    if (g > greens) { greens = g; names = ns; }
                });
                const pos = [...document.querySelectorAll('span,div')].map(e=>e.textContent.trim()).find(t=>t && /inversion|Root position/.test(t) && t.length < 20);
                return { names, greens, pos };
            }""")
            probe.append({typ: r})
        print("PWA piano UI (1st inversion):", probe)
        await page.screenshot(path="/tmp/render/r6_pwa_piano_inv.png")
        print("PWA errors:", errs2 or "none")
        await browser.close()

asyncio.run(main())
