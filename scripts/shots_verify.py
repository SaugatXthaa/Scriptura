"""Post-fix visual verification: tuner, daily, metronome, chords, chats."""
import asyncio, os
from playwright.async_api import async_playwright

OUT = "/tmp/shots3"
os.makedirs(OUT, exist_ok=True)

DEVICES = [
    ("iphone-se",  375, 667, "iPhone"),
    ("galaxys21",  360, 800, "Android"),
    ("pixel7",     412, 915, "Android"),
    ("ipad-mini",  768, 1024, "iPad"),
]

async def tap(page, text, exact=True):
    return await page.evaluate("""([text, exact]) => {
        const nav = Array.from(document.querySelectorAll('nav')).find(n => (n.className||'').includes('fixed'));
        const pools = nav && getComputedStyle(nav).display !== 'none'
            ? [Array.from(nav.querySelectorAll('button')), Array.from(document.querySelectorAll('button')).filter(b => !nav.contains(b))]
            : [Array.from(document.querySelectorAll('button'))];
        for (const pool of pools) for (const b of pool) {
            const t = (b.textContent||'').trim();
            if ((exact && t === text) || (!exact && t.includes(text))) { b.click(); return true; }
        }
        return false;
    }""", [text, exact])

async def main():
    async with async_playwright() as p:
        browser = await p.chromium.launch()
        for name, w, h, kind in DEVICES:
            ua = {
              "iPhone": "Mozilla/5.0 (iPhone; CPU iPhone OS 17_0 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.0 Mobile/15E148 Safari/604.1",
              "Android": "Mozilla/5.0 (Linux; Android 14; Pixel 7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36",
              "iPad": "Mozilla/5.0 (iPad; CPU OS 17_0 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.0 Mobile/15E148 Safari/604.1",
            }[kind]
            ctx = await browser.new_context(viewport={"width": w, "height": h}, is_mobile=True, has_touch=True, user_agent=ua)
            page = await ctx.new_page()
            await page.goto("http://127.0.0.1:8777/", wait_until="networkidle", timeout=30000)
            await page.wait_for_timeout(1600)
            if name in ("iphone-se", "galaxys21"):
                await page.screenshot(path=f"{OUT}/{name}-daily.png")
            # metronome via quick access (daily tab)
            if name == "galaxys21":
                ok = await tap(page, "Metronome", exact=False)
                await page.wait_for_timeout(1000)
                await page.screenshot(path=f"{OUT}/{name}-metronome.png")
                # back to daily
                await tap(page, "Home")
                await page.wait_for_timeout(700)
                ok2 = await tap(page, "Chords Library", exact=False)
                await page.wait_for_timeout(1100)
                await page.screenshot(path=f"{OUT}/{name}-chords.png")
                # chats list
                await tap(page, "Chats")
                await page.wait_for_timeout(900)
                await page.screenshot(path=f"{OUT}/{name}-chats.png")
            # guitar tuner
            await tap(page, "Guitar")
            await page.wait_for_timeout(1100)
            await page.screenshot(path=f"{OUT}/{name}-guitar.png")
            # landscape phone check (iPhone SE landscape)
            if name == "iphone-se":
                await page.set_viewport_size({"width": 667, "height": 375})
                await page.wait_for_timeout(900)
                await page.screenshot(path=f"{OUT}/{name}-guitar-landscape.png")
            await ctx.close()
        await browser.close()

asyncio.run(main())
