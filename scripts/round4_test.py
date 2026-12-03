"""Round-4 verification: tuner auto-start with fake mic, gauge panel, instrument
pill, chord slide animation, metronome settings (palettes + accent) — web+PWA."""
import asyncio
from playwright.async_api import async_playwright

async def swipe(cdp, x0, y0, x1, y1, steps=12):
    await cdp.send("Input.dispatchTouchEvent", {"type": "touchStart", "touchPoints": [{"x": x0, "y": y0, "id": 1}]})
    for i in range(1, steps + 1):
        x = x0 + (x1 - x0) * i / steps; y = y0 + (y1 - y0) * i / steps
        await cdp.send("Input.dispatchTouchEvent", {"type": "touchMove", "touchPoints": [{"x": x, "y": y, "id": 1}]})
        await asyncio.sleep(0.02)
    await cdp.send("Input.dispatchTouchEvent", {"type": "touchEnd", "touchPoints": []})

async def main():
    async with async_playwright() as p:
        browser = await p.chromium.launch(args=["--use-fake-device-for-media-stream", "--use-fake-ui-for-media-stream"])

        # ── WEB ──
        page = await browser.new_page(viewport={"width": 390, "height": 844}, is_mobile=True, has_touch=True)
        errs = []
        page.on("pageerror", lambda e: errs.append("W:" + str(e)[:110]))
        await page.goto("http://127.0.0.1:8777/index.html", wait_until="networkidle")
        await page.wait_for_timeout(1200)
        await page.evaluate("goTab('guitar', true)")
        await page.wait_for_timeout(2500)
        tun = await page.evaluate("""() => ({
            listening: T.listening,
            startBtn: !!document.querySelector('#gtstart'),
            pill: document.querySelector('#gtpill')?.textContent.trim(),
            panel: !!document.querySelector('#gtpR') && !!document.querySelector('#gtpG'),
            freq: document.querySelector('#gtfreq')?.textContent,
            status: document.querySelector('#gtstatus')?.textContent,
            strname: document.querySelector('#gtstrname')?.textContent,
        })""")
        print("WEB tuner:", tun)
        await page.screenshot(path="/tmp/render/r4_web_tuner.png")
        # chord slide animation
        await page.evaluate("goTab('chords', true)")
        await page.wait_for_timeout(900)
        box = await page.evaluate("() => { const r=document.querySelector('.csvg').getBoundingClientRect(); return {x:r.x,y:r.y,w:r.width,h:r.height}; }")
        cdp = await page.context.new_cdp_session(page)
        anim = await page.evaluate("() => { const c=document.querySelector('.csvg'); c.style.animation='chInL .22s'; return getComputedStyle(c).animationName; }")
        await swipe(cdp, box["x"]+box["w"]-25, box["y"]+box["h"]/2, box["x"]+25, box["y"]+box["h"]/2)
        await page.wait_for_timeout(120)
        a1 = await page.evaluate("() => getComputedStyle(document.querySelector('.csvg')).animationName")
        await page.wait_for_timeout(600)
        pg = await page.evaluate("() => CL.page")
        print("WEB chord swipe: page->", pg, "| animation during swipe:", a1)
        # metronome settings
        await page.evaluate("goTab('metro', true)")
        await page.wait_for_timeout(900)
        bg0 = await page.evaluate("() => getComputedStyle(document.querySelector('.mpw')).getPropertyValue('--bg').trim()")
        await page.evaluate("document.querySelector('#mpmenu').click()")
        await page.wait_for_timeout(600)
        sh = await page.evaluate("""() => ({
            sigs: document.querySelectorAll('.sigsheet .csrow').length,
            pals: [...document.querySelectorAll('.palbtn')].map(b=>b.textContent.trim()),
            acc: !!document.querySelector('#mpacc'),
        })""")
        await page.evaluate("""() => { [...document.querySelectorAll('.palbtn')].find(b=>b.dataset.pal==='metal').click(); }""")
        await page.wait_for_timeout(400)
        bg1 = await page.evaluate("() => getComputedStyle(document.querySelector('.mpw')).getPropertyValue('--bg').trim()")
        await page.evaluate("() => document.querySelector('#mpacc').click()")
        acc1 = await page.evaluate("() => JSON.parse(localStorage.getItem('sc_mp1')).accent")
        print("WEB metro settings:", sh, "| bg cold:", bg0, "-> metal:", bg1, "| accent after toggle:", acc1)
        await page.screenshot(path="/tmp/render/r4_web_metal.png")
        await page.close()

        # ── PWA ──
        page = await browser.new_page(viewport={"width": 390, "height": 844}, is_mobile=True, has_touch=True)
        page.on("pageerror", lambda e: errs.append("P:" + str(e)[:110]))
        await page.goto("http://127.0.0.1:4173/", wait_until="networkidle")
        await page.wait_for_timeout(2500)
        await page.evaluate("""() => { const els=[...document.querySelectorAll('button, div')].filter(e=>e.textContent.trim()==='Guitar' && e.offsetParent); if(els.length) els[els.length-1].click(); }""")
        await page.wait_for_timeout(3000)
        pt = await page.evaluate("""() => ({
            pill: [...document.querySelectorAll('button')].map(b=>b.textContent.trim()).find(t=>t.includes('strings')),
            listening: document.body.innerText.includes('Listening') || document.body.innerText.includes('STRING') || document.body.innerText.includes('Hz'),
        })""")
        print("PWA tuner:", pt)
        await page.screenshot(path="/tmp/render/r4_pwa_tuner.png")
        # metronome settings
        await page.evaluate("window.scrollTo(0,0)")
        await page.evaluate("""() => { const els=[...document.querySelectorAll('button, div')].filter(e=>/^Metronome$/.test(e.textContent.trim()) && e.offsetParent); if(els.length) els[els.length-1].click(); }""")
        await page.wait_for_timeout(1400)
        bg0 = await page.evaluate("() => getComputedStyle(document.querySelector('.mpw') || document.body).getPropertyValue('--bg').trim()")
        await page.evaluate("""() => { const b=[...document.querySelectorAll('button')].find(x=>(x.getAttribute('aria-label')||'')==='Options'); if(b) b.click(); }""")
        await page.wait_for_timeout(600)
        shp = await page.evaluate("""() => ({
            acc: [...document.querySelectorAll('button')].some(b=>(b.getAttribute('aria-label')||'')==='Accent first beat'),
            pals: document.body.innerText.includes('COLD BLUES') && document.body.innerText.includes('METAL'),
        })""")
        await page.evaluate("""() => { const b=[...document.querySelectorAll('button')].find(x=>x.textContent.includes('METAL')); if(b) b.click(); }""")
        await page.wait_for_timeout(400)
        bg1 = await page.evaluate("() => getComputedStyle(document.body).getPropertyValue('--bg').trim()")
        print("PWA metro settings:", shp, "| bg:", bg0, "->", bg1)
        await page.screenshot(path="/tmp/render/r4_pwa_metal.png")
        print("ERRORS:", errs if errs else "none")
        await browser.close()

asyncio.run(main())
