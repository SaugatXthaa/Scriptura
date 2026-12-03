"""Verify locked-peg behavior + mic-denied message in the web tuner."""
import asyncio
from playwright.async_api import async_playwright

BASE = "http://127.0.0.1:8777/index.html"

async def main():
    async with async_playwright() as p:
        browser = await p.chromium.launch()
        page = await browser.new_page(viewport={"width": 390, "height": 760})
        errors = []
        page.on("pageerror", lambda e: errors.append(str(e)))
        page.on("console", lambda m: errors.append(m.text) if m.type == "error" else None)
        await page.goto(BASE, wait_until="networkidle")
        await page.wait_for_timeout(1000)
        await page.evaluate("goTab('guitar', true)")
        await page.wait_for_timeout(800)

        # lock the D peg, then simulate the engine resolving a detected A2:
        # the D overlay must stay (locked string wins), cents relative to D
        await page.evaluate("""() => {
            [...document.querySelectorAll('.gtstr')].find(b=>b.textContent==='D').click();
        }""")
        await page.wait_for_timeout(150)
        r = await page.evaluate("""() => {
            // engine path check: manualIdx wins over nearest detection
            T.freq = 110;                      // A2 on the nose
            const idx = (T.manualIdx != null && tTargets()[T.manualIdx]) ? T.manualIdx : nearestTarget(T.freq);
            return { idx, manualIdx: T.manualIdx, note: tTargets()[idx].note };
        }""")
        print("ENGINE LOCK (expect idx=2 note=D):", r)
        lock = await page.evaluate("""() => ({
            on: [...document.querySelectorAll('.gtov')].filter(o=>o.classList.contains('on')).map(o=>o.dataset.i),
            pegOn: [...document.querySelectorAll('.gtstr')].filter(b=>b.classList.contains('on')).map(b=>b.textContent),
            strname: document.querySelector('#gtstrname')?.textContent,
        })""")
        print("DISPLAY LOCK (expect D / idx 2):", lock)

        # tap again -> unlock, image returns to plain
        await page.evaluate("""() => {
            [...document.querySelectorAll('.gtstr')].find(b=>b.textContent==='D').click();
        }""")
        await page.wait_for_timeout(150)
        unlocked = await page.evaluate("() => [...document.querySelectorAll('.gtov')].filter(o=>o.classList.contains('on')).length")
        print("UNLOCKED overlays (expect 0):", unlocked)

        # mic-denied path shows the gold Gibson wording (fake permission denial)
        await page.evaluate("""() => {
            navigator.mediaDevices.getUserMedia = () => Promise.reject(new Error('denied'));
            document.querySelector('#gtstart').click();
        }""")
        await page.wait_for_timeout(400)
        msg = await page.evaluate("() => document.querySelector('#gtmsg')?.textContent")
        print("DENIED MSG:", msg)
        await page.screenshot(path="/tmp/render/tun_denied.png")
        print("ERRORS:", errors if errors else "none")
        await browser.close()

asyncio.run(main())
