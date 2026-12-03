"""Fit sweep: every tab/section at 360x740, 390x844, 430x932 — report horizontal overflow."""
import asyncio
from playwright.async_api import async_playwright

BASE = "http://127.0.0.1:8777/index.html"
TABS = ["daily", "bible", "songs", "friends", "chats", "guitar", "chords", "metro"]
VIEWPORTS = [(360, 740), (390, 844), (430, 932)]

async def check(page, tab):
    issues = await page.evaluate("""(tab) => {
        const out = [];
        const vw = document.documentElement.clientWidth;
        const v = document.getElementById('view');
        if (v && v.scrollWidth > v.clientWidth + 1) out.push('view h-overflow ' + (v.scrollWidth - v.clientWidth) + 'px');
        if (document.documentElement.scrollWidth > vw + 1) out.push('doc h-overflow ' + (document.documentElement.scrollWidth - vw) + 'px');
        // any visible element sticking out of the viewport horizontally
        const els = document.querySelectorAll('#view *, .mpw *');
        let stuck = 0;
        for (const e of els) {
            const r = e.getBoundingClientRect();
            if (r.width > 0 && (r.right > vw + 8 || r.left < -8) && getComputedStyle(e).position !== 'fixed') stuck++;
        }
        // check key rows scrollable rather than overflowing
        const car = document.querySelector('.chcar');
        if (car && car.scrollWidth > car.clientWidth && getComputedStyle(car).overflowX !== 'auto') out.push('chcar not scrollable');
        return out.concat(stuck ? ['sticking-out els: ' + stuck] : []);
    }""", tab)
    return issues

async def main():
    async with async_playwright() as p:
        browser = await p.chromium.launch()
        for (w, h) in VIEWPORTS:
            page = await browser.new_page(viewport={"width": w, "height": h}, is_mobile=True, has_touch=True)
            await page.goto(BASE, wait_until="networkidle")
            await page.wait_for_timeout(1100)
            for tab in TABS:
                try:
                    await page.evaluate(f"goTab('{tab}', true)")
                    await page.wait_for_timeout(750)
                    issues = await check(page, tab)
                    tag = "OK" if not issues else "; ".join(issues)
                    print(f"{w}x{h} {tab:8s} {tag}")
                except Exception as e:
                    print(f"{w}x{h} {tab:8s} EXC {str(e)[:60]}")
            # settings page (gear on home)
            try:
                await page.evaluate("goTab('daily', true)")
                await page.wait_for_timeout(500)
                gear = await page.evaluate("""() => {
                    const b=[...document.querySelectorAll('button')].find(x=>(x.title||'').includes('etting')||x.querySelector('svg') && (x.getAttribute('aria-label')||'').includes('etting'));
                    return !!b;
                }""")
                print(f"{w}x{h} settings-gear found: {gear}")
            except Exception as e:
                print("settings exc", str(e)[:50])
            await page.close()
        await browser.close()

asyncio.run(main())
