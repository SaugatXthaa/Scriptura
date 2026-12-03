"""PWA round-2 verification: tuner pegs/AUTO-LOCK/sheet, chord swipe, metro back+sig."""
import asyncio
from playwright.async_api import async_playwright

async def swipe(cdp, x0, y0, x1, y1, steps=14):
    await cdp.send("Input.dispatchTouchEvent", {"type": "touchStart", "touchPoints": [{"x": x0, "y": y0, "id": 1}]})
    for i in range(1, steps + 1):
        x = x0 + (x1 - x0) * i / steps
        y = y0 + (y1 - y0) * i / steps
        await cdp.send("Input.dispatchTouchEvent", {"type": "touchMove", "touchPoints": [{"x": x, "y": y, "id": 1}]})
        await asyncio.sleep(0.02)
    await cdp.send("Input.dispatchTouchEvent", {"type": "touchEnd", "touchPoints": []})

async def main():
    async with async_playwright() as p:
        browser = await p.chromium.launch()
        page = await browser.new_page(viewport={"width": 390, "height": 844}, has_touch=True, is_mobile=True)
        errors = []
        page.on("pageerror", lambda e: errors.append("PAGEERROR: " + str(e)[:200]))
        page.on("console", lambda m: errors.append("CONSOLE: " + m.text[:150]) if m.type == "error" else None)
        await page.goto("http://127.0.0.1:4173/", wait_until="networkidle")
        await page.wait_for_timeout(2500)
        # go to guitar tab
        await page.evaluate("""() => {
            const els = [...document.querySelectorAll('button, [role=button], a, div')]
              .filter(e => e.textContent.trim() === 'Guitar' && e.offsetParent);
            if (els.length) els[els.length-1].click();
        }""")
        await page.wait_for_timeout(1200)
        st = await page.evaluate("""() => ({
            pegs: [...document.querySelectorAll('.gt-peg')].map(b=>b.textContent).join(' '),
            pegsN: document.querySelectorAll('.gt-peg').length,
            start: [...document.querySelectorAll('button')].some(b=>/Start Tuning/.test(b.textContent)),
            auto: [...document.querySelectorAll('button')].filter(b=>b.textContent.trim()==='AUTO').length,
            lock: [...document.querySelectorAll('button')].filter(b=>b.textContent.trim()==='LOCK').length,
            menu: [...document.querySelectorAll('button')].filter(b=>(b.title||'').includes('instrument')).length,
            imgs: document.querySelectorAll('.gt-imgs img').length,
            pegSz: [...document.querySelectorAll('.gt-peg')].slice(0,1).map(b=>b.style.width)[0],
        })""")
        print("PWA TUNER:", st)
        await page.screenshot(path="/tmp/render/pwa2_tuner.png")
        # LOCK tap
        await page.evaluate("""() => [...document.querySelectorAll('button')].find(b=>b.textContent.trim()==='LOCK').click()""")
        await page.wait_for_timeout(250)
        lk = await page.evaluate("() => [...document.querySelectorAll('.gt-imgs img')].filter(im=>im.alt==='' && parseFloat(getComputedStyle(im).opacity)>.5).length")
        print("LOCK tap -> overlay lit (expect 1):", lk)
        # open instrument sheet, pick ukulele
        await page.evaluate("""() => [...document.querySelectorAll('button')].find(b=>(b.title||'').includes('instrument')).click()""")
        await page.wait_for_timeout(400)
        await page.screenshot(path="/tmp/render/pwa2_sheet.png")
        await page.evaluate("""() => {
            const b=[...document.querySelectorAll('button')].find(x=>x.textContent.includes('Ukulele') && x.textContent.includes('Standard'));
            if(b){ b.click(); return true; } return false;
        }""")
        await page.wait_for_timeout(700)
        uk = await page.evaluate("""() => ({
            photo: !!document.querySelector('.gtoth'),
            pegs: [...document.querySelectorAll('.gt-peg')].map(b=>b.textContent).join(' '),
        })""")
        print("PWA UKULELE:", uk)
        await page.screenshot(path="/tmp/render/pwa2_uke.png")

        # chords: Home → Quick Access → Chords Library
        await page.evaluate("window.scrollTo(0,0)")
        await page.evaluate("""() => {
            const els=[...document.querySelectorAll('button, div')].filter(e=>e.textContent.trim()==='Chords Library' && e.offsetParent);
            if(els.length) els[0].click();
        }""")
        await page.wait_for_timeout(1000)
        ch = await page.evaluate("""() => {
            const rows=[...document.querySelectorAll('div')].filter(d=>d.style.scrollSnapType==='x mandatory');
            return { snapRows: rows.length,
                     onRoot: rows[0]?.querySelector('button.font-bold')?.textContent };
        }""")
        print("PWA CHORDS:", ch)
        await page.screenshot(path="/tmp/render/pwa2_chords.png")
        if ch["snapRows"]:
            box = await page.evaluate("""() => {
                const r=document.querySelectorAll('div')[0]; return null;
            }""")
            rbox = await page.evaluate("""() => {
                const rows=[...document.querySelectorAll('div')].filter(d=>d.style.scrollSnapType==='x mandatory');
                const r=rows[0].getBoundingClientRect(); return {x:r.x,y:r.y,w:r.width,h:r.height};
            }""")
            cdp = await page.context.new_cdp_session(page)
            cy = rbox["y"]+rbox["h"]/2
            await swipe(cdp, rbox["x"]+rbox["w"]-30, cy, rbox["x"]+40, cy)
            await page.wait_for_timeout(700)
            ch2 = await page.evaluate("""() => {
                const rows=[...document.querySelectorAll('div')].filter(d=>d.style.scrollSnapType==='x mandatory');
                return { root: rows[0].querySelector('button.font-bold')?.textContent };
            }""")
            print("PWA SWIPE root:", ch2)

        # metro: back on guitar tab → Home → Quick Access → Metronome
        await page.evaluate("""() => {
            const els=[...document.querySelectorAll('button, div')].filter(e=>e.textContent.trim()==='Metronome' && e.offsetParent);
            if(els.length) els[0].click();
        }""")
        await page.wait_for_timeout(1000)
        mt = await page.evaluate("""() => ({
            back: [...document.querySelectorAll('button')].filter(b=>(b.getAttribute('aria-label')||'')==='Back').length,
            sigOpen: [...document.querySelectorAll('button')].filter(b=>/^(1\\/4|2\\/4|3\\/4|4\\/4)$/.test(b.textContent.trim())).length,
        })""")
        print("PWA METRO:", mt)
        await page.screenshot(path="/tmp/render/pwa2_metro.png")
        print("ERRORS:", errors if errors else "none")
        await browser.close()

asyncio.run(main())
