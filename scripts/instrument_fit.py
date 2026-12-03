"""Verify instrument switching fit: bass, ukulele, 12-string on iPhone SE + Pixel 7."""
import asyncio, os
from playwright.async_api import async_playwright

OUT = "/tmp/shots5"
os.makedirs(OUT, exist_ok=True)

async def main():
    async with async_playwright() as p:
        browser = await p.chromium.launch()
        for name, w, h, kind in [("iphone-se", 375, 667, True), ("pixel7", 412, 915, True)]:
            ua = "Mozilla/5.0 (iPhone; CPU iPhone OS 17_0 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.0 Mobile/15E148 Safari/604.1" if kind else None
            ctx = await browser.new_context(viewport={"width": w, "height": h}, is_mobile=True, has_touch=True, user_agent=ua)
            page = await ctx.new_page()
            await page.goto("http://127.0.0.1:8777/", wait_until="networkidle", timeout=30000)
            await page.wait_for_timeout(1500)
            await page.evaluate("""() => {
                const nav = Array.from(document.querySelectorAll('nav')).find(n => (n.className||'').includes('fixed'));
                for (const b of nav.querySelectorAll('button')) if (b.textContent.trim() === 'Guitar') { b.click(); return; }
            }""")
            await page.wait_for_timeout(1000)
            for label in ["Bass 4-string", "Ukulele", "Guitar 12-string"]:
                try:
                    await page.evaluate("""(label) => {
                        const open = [...document.querySelectorAll('button')].find(b => (b.title||'').includes('instrument'));
                        if (open) { open.click(); return true; }
                        return false;
                    }""", label)
                    await page.wait_for_timeout(500)
                    ok = await page.evaluate("""(label) => {
                        const btns = [...document.querySelectorAll('button')];
                        const b = btns.find(x => x.textContent.includes(label));
                        if (b) { b.click(); return true; }
                        return false;
                    }""", label)
                    await page.wait_for_timeout(1100)
                    # fit check: pegs inside stage, container flush with nav
                    res = await page.evaluate("""() => {
                        const pegs = [...document.querySelectorAll('.gt-peg')].map(p => p.getBoundingClientRect());
                        const nav = Array.from(document.querySelectorAll('nav')).find(n => (n.className||'').includes('fixed'));
                        const navTop = nav.getBoundingClientRect().top;
                        const out = { pegs: pegs.length };
                        out.pegsOffscreen = pegs.filter(r => r.left < -1 || r.right > window.innerWidth + 1).length;
                        const root = document.querySelector('.gt-imgs');
                        out.imgs = root ? { w: Math.round(root.getBoundingClientRect().width), h: Math.round(root.getBoundingClientRect().height) } : null;
                        return out;
                    }""")
                    print(f"{name} {label:18s} click={ok} {res}")
                    if label == "Bass 4-string":
                        await page.screenshot(path=f"{OUT}/{name}-bass.png")
                    if label == "Ukulele":
                        await page.screenshot(path=f"{OUT}/{name}-ukulele.png")
                except Exception as e:
                    print(f"{name} {label}: EXC {str(e)[:80]}")
            await ctx.close()
        await browser.close()

asyncio.run(main())
