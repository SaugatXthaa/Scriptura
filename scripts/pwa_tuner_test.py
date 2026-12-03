"""PWA smoke test: guitar tab renders, peg tap lights the string overlay."""
import asyncio
from playwright.async_api import async_playwright

async def main():
    async with async_playwright() as p:
        browser = await p.chromium.launch(args=["--autoplay-policy=no-user-gesture-required"])
        page = await browser.new_page(viewport={"width": 390, "height": 760})
        errors = []
        page.on("pageerror", lambda e: errors.append(str(e)[:200]))
        await page.goto("http://127.0.0.1:4173/", wait_until="networkidle")
        await page.wait_for_timeout(2500)
        clicked = await page.evaluate("""() => {
            const els = [...document.querySelectorAll('button, [role=button], a, div')]
              .filter(e => e.textContent.trim() === 'Guitar' && e.offsetParent);
            if (els.length) { els[els.length-1].click(); return true; } return false;
        }""")
        await page.wait_for_timeout(1200)
        state = await page.evaluate("""() => ({
            pegs: [...document.querySelectorAll('.gt-peg')].map(b=>b.textContent),
            startBtn: [...document.querySelectorAll('button')].some(b=>/Start Tuning/.test(b.textContent)),
            overlays: document.querySelectorAll('.gt-imgs img').length,
        })""")
        print("clicked:", clicked, "PWA GUITAR:", state)
        await page.screenshot(path="/tmp/render/pwa_guitar_idle.png")
        ok = await page.evaluate("""() => {
            const peg = [...document.querySelectorAll('.gt-peg')].find(b=>b.textContent==='A');
            if (peg) { peg.click(); return true; } return false;
        }""")
        await page.wait_for_timeout(300)
        on = await page.evaluate("""() => [...document.querySelectorAll('.gt-imgs img')]
            .filter(im => im.getAttribute('alt') === '' && parseFloat(getComputedStyle(im).opacity) > .5).length""")
        print("PEG A TAP:", ok, "-> overlays visible (expect 1):", on)
        await page.screenshot(path="/tmp/render/pwa_guitar_A.png")
        print("ERRORS:", errors[:3] if errors else "none")
        await browser.close()

asyncio.run(main())
