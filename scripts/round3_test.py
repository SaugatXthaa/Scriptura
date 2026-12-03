"""Round-3 verification: AUTO/MANUAL chips, peg alignment per instrument,
diagram swipe, toast auto-dismiss — web (8777) then PWA (4173)."""
import asyncio
from playwright.async_api import async_playwright

async def swipe(cdp, x0, y0, x1, y1, steps=12):
    await cdp.send("Input.dispatchTouchEvent", {"type": "touchStart", "touchPoints": [{"x": x0, "y": y0, "id": 1}]})
    for i in range(1, steps + 1):
        x = x0 + (x1 - x0) * i / steps; y = y0 + (y1 - y0) * i / steps
        await cdp.send("Input.dispatchTouchEvent", {"type": "touchMove", "touchPoints": [{"x": x, "y": y, "id": 1}]})
        await asyncio.sleep(0.02)
    await cdp.send("Input.dispatchTouchEvent", {"type": "touchEnd", "touchPoints": []})

WEB = "http://127.0.0.1:8777/index.html"
PWA = "http://127.0.0.1:4173/"

async def test_web():
    async with async_playwright() as p:
        browser = await p.chromium.launch()
        page = await browser.new_page(viewport={"width": 390, "height": 844}, has_touch=True, is_mobile=True)
        errs = []
        page.on("pageerror", lambda e: errs.append("PE:" + str(e)[:120]))
        await page.goto(WEB, wait_until="networkidle")
        await page.wait_for_timeout(1200)
        await page.evaluate("goTab('guitar', true)")
        await page.wait_for_timeout(900)
        st = await page.evaluate("""() => ({
            chips: [...document.querySelectorAll('.gtmodes button')].map(b=>b.textContent),
            pegs: [...document.querySelectorAll('.gtstr')].map(b=>({n:b.textContent, t:Math.round(b.getBoundingClientRect().top)})),
            art: document.querySelector('.gtbase') ? 'gibson' : 'other',
        })""")
        print("WEB tuner:", st["chips"], st["art"], [x["n"] for x in st["pegs"]])
        await page.screenshot(path="/tmp/render/r3_web_guitar.png")
        # switch to ukulele via menu
        await page.evaluate("document.querySelector('#gtmenu').click()")
        await page.wait_for_timeout(450)
        await page.evaluate("""() => { const r=[...document.querySelectorAll('.gttn2')].find(x=>x.textContent.includes('Ukulele') && x.textContent.includes('Standard')); if(r) r.click(); }""")
        await page.wait_for_timeout(700)
        uk = await page.evaluate("""() => ({
            pegs: [...document.querySelectorAll('.gtstr')].map(b=>({n:b.textContent, t:Math.round(b.getBoundingClientRect().top)})),
            photo: !!document.querySelector('.gtoth'),
        })""")
        print("WEB uke:", [x["n"] for x in uk["pegs"]], "photo:", uk["photo"], "tops:", [x["t"] for x in uk["pegs"]])
        await page.screenshot(path="/tmp/render/r3_web_uke.png")
        # guitar7 (photo 3L/4R) and banjo (drawn svg)
        for fam, item in (("Guitar", "7-string"), ("Banjo", None)):
            await page.evaluate("document.querySelector('#gtmenu').click()")
            await page.wait_for_timeout(400)
            await page.evaluate("""(fam) => { const f=[...document.querySelectorAll('.gtfam2')].find(x=>x.textContent.includes(fam)); if(f) f.click(); }""", fam)
            await page.wait_for_timeout(250)
            await page.evaluate("""(item) => {
                const r=[...document.querySelectorAll('.gttn2')].find(x=>x.textContent.includes(item || ''));
                if(r) r.click();
            }""", item or "Open G")
            await page.wait_for_timeout(700)
            g7 = await page.evaluate("""() => ({
                inst: T.inst,
                L: document.querySelectorAll('.gtstr.gtL').length, R: document.querySelectorAll('.gtstr.gtR').length,
                svg: !!document.querySelector('.gtsvg'),
            })""")
            print(f"WEB {fam}{item or ''}:", g7)
            await page.screenshot(path=f"/tmp/render/r3_web_{g7['inst']}.png")
        # chords diagram swipe
        await page.evaluate("goTab('chords', true)")
        await page.wait_for_timeout(900)
        page0 = await page.evaluate("() => CL.page")
        dots0 = await page.evaluate("() => document.querySelectorAll('.dots i.on').length ? [...document.querySelectorAll('.dots i')].findIndex(d=>d.className.includes('on')) : 0")
        box = await page.evaluate("""() => { const r=document.querySelector('.csvg').getBoundingClientRect(); return {x:r.x,y:r.y,w:r.width,h:r.height}; }""")
        cdp = await page.context.new_cdp_session(page)
        await swipe(cdp, box["x"]+box["w"]-30, box["y"]+box["h"]/2, box["x"]+30, box["y"]+box["h"]/2)
        await page.wait_for_timeout(500)
        st2 = await page.evaluate("""() => ({page: CL.page, onDot: [...document.querySelectorAll('.dots i')].findIndex(d=>d.className.includes('on')), name: document.querySelector('.cname')?.textContent})""")
        print("WEB diagram swipe:", page0, "->", st2)
        await page.evaluate("goTab('metro', true)")
        await page.wait_for_timeout(800)
        await page.evaluate("document.querySelector('#mpslid').click()")
        await page.wait_for_timeout(500)
        await page.evaluate("document.querySelector('#eqsave')?.click()")
        await page.wait_for_timeout(300)
        toast1 = await page.evaluate("() => !!document.querySelector('#toasthost')")
        await page.wait_for_timeout(2700)
        toast2 = await page.evaluate("() => !!document.querySelector('#toasthost') || document.querySelectorAll('#toasthost > div').length")
        print("WEB toast: visible after save:", toast1, "| removed after 2.7s:", not toast2 or toast2 is False)
        print("WEB ERRORS:", errs if errs else "none")
        await browser.close()

async def test_pwa():
    async with async_playwright() as p:
        browser = await p.chromium.launch()
        page = await browser.new_page(viewport={"width": 390, "height": 844}, has_touch=True, is_mobile=True)
        errs = []
        page.on("pageerror", lambda e: errs.append("PE:" + str(e)[:120]))
        await page.goto(PWA, wait_until="networkidle")
        await page.wait_for_timeout(2500)
        await page.evaluate("""() => { const els=[...document.querySelectorAll('button, div')].filter(e=>/Chords Library/.test(e.textContent) && e.offsetParent); if(els.length) els[els.length-1].click(); }""")
        await page.wait_for_timeout(1100)
        # go back home then to tuner via bottom nav Guitar
        await page.evaluate("""() => { const els=[...document.querySelectorAll('button, div')].filter(e=>e.textContent.trim()==='Guitar' && e.offsetParent); if(els.length) els[els.length-1].click(); }""")
        await page.wait_for_timeout(1100)
        st = await page.evaluate("""() => ({
            chips: [...document.querySelectorAll('button')].filter(b=>/^(AUTO|MANUAL|LOCK)$/.test(b.textContent.trim())).map(b=>b.textContent.trim()),
            pegs: [...document.querySelectorAll('.gt-peg')].map(b=>b.textContent).join(' '),
        })""")
        print("PWA tuner:", st)
        await page.screenshot(path="/tmp/render/r3_pwa_guitar.png")
        # metronome + toast
        await page.evaluate("window.scrollTo(0,0)")
        await page.evaluate("""() => { const els=[...document.querySelectorAll('button, div')].filter(e=>/^Metronome$/.test(e.textContent.trim()) && e.offsetParent); if(els.length) els[els.length-1].click(); }""")
        await page.wait_for_timeout(1300)
        mt = await page.evaluate("""() => ({
            back: [...document.querySelectorAll('button')].filter(b=>(b.getAttribute('aria-label')||'')==='Back').length,
            slid: [...document.querySelectorAll('button')].filter(b=>(b.getAttribute('aria-label')||'')==='Modify sound').length,
        })""")
        print("PWA metro:", mt)
        await page.screenshot(path="/tmp/render/r3_pwa_metro.png")
        await page.evaluate("""() => { const b=[...document.querySelectorAll('button')].find(x=>(x.getAttribute('aria-label')||'')==='Modify sound'); if(b) b.click(); }""")
        await page.wait_for_timeout(600)
        await page.evaluate("""() => { const b=[...document.querySelectorAll('button')].find(x=>/^SAVE$/.test(x.textContent.trim())); if(b) b.click(); }""")
        await page.wait_for_timeout(250)
        t1 = await page.evaluate("() => document.body.innerText.includes('Sound saved')")
        await page.wait_for_timeout(3200)
        t2 = await page.evaluate("() => document.body.innerText.includes('Sound saved')")
        print("PWA toast: visible:", t1, "| gone after 3.2s:", not t2)
        print("PWA ERRORS:", errs if errs else "none")
        await browser.close()

asyncio.run(test_web())
asyncio.run(test_pwa())
