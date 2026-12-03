"""Screenshots of real React app: guitar tab + subviews + key tabs, mobile devices."""
import asyncio, os
from playwright.async_api import async_playwright

OUT = "/tmp/shots2"
os.makedirs(OUT, exist_ok=True)

DEVICES = [
    ("iphone-se",  375, 667, "iPhone"),
    ("galaxys21",  360, 800, "Android"),
    ("pixel7",     412, 915, "Android"),
    ("iphone14pro",393, 852, "iPhone"),
    ("ipad-mini",  768, 1024, "iPad"),
]

async def tap_tab(page, label):
    return await page.evaluate("""(label) => {
        const nav = Array.from(document.querySelectorAll('nav')).find(n => (n.className||'').includes('fixed'));
        const pools = nav && getComputedStyle(nav).display !== 'none'
            ? [Array.from(nav.querySelectorAll('button')), Array.from(document.querySelectorAll('button')).filter(b => !nav.contains(b))]
            : [Array.from(document.querySelectorAll('button'))];
        for (const pool of pools) for (const b of pool) if ((b.textContent||'').trim() === label) { b.click(); return true; }
        return false;
    }""", label)

async def shot(page, name):
    await page.screenshot(path=f"{OUT}/{name}.png")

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
            await page.wait_for_timeout(1500)
            if name == "iphone-se":
                await shot(page, f"{name}-daily")
            await tap_tab(page, "Guitar")
            await page.wait_for_timeout(1100)
            await shot(page, f"{name}-guitar")
            # chords sub-view via the sheet? GuitarTunerTab chords view is opened from Home quick access; try metronome via TunerView tab? TunerView has no metronome button in this build.
            await ctx.close()
        await browser.close()

asyncio.run(main())
