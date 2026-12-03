"""Screenshot the tuner / metronome / chords pages at phone size to verify fit."""
import asyncio, sys
from playwright.async_api import async_playwright

BASE = "http://127.0.0.1:8777/index.html"
OUT = "/tmp/render"

async def main():
    async with async_playwright() as p:
        browser = await p.chromium.launch(args=["--autoplay-policy=no-user-gesture-required"])
        page = await browser.new_page(viewport={"width": 390, "height": 760})
        errors = []
        page.on("pageerror", lambda e: errors.append(str(e)))
        page.on("console", lambda m: errors.append(m.text) if m.type == "error" else None)
        await page.goto(BASE, wait_until="networkidle")
        await page.wait_for_timeout(1200)

        async def shot(tab, name, extra=None):
            await page.evaluate(f"goTab('{tab}', true)")
            await page.wait_for_timeout(900)
            if extra:
                await extra()
            await page.screenshot(path=f"{OUT}/{name}.png")
            # report scroll overflow of the view container
            info = await page.evaluate("""() => {
                const v = document.getElementById('view');
                return {scrollH: v.scrollHeight, clientH: v.clientHeight,
                        scrollW: v.scrollWidth, clientW: v.clientWidth};
            }""")
            print(f"{name}: {info}")

        import os
        os.makedirs(OUT, exist_ok=True)
        await shot("guitar", "tuner_guitar")
        # switch to ukulele via the internal picker (open sheet → family → tuning)
        await page.evaluate("""() => document.querySelector('#gtpick').click()""")
        await page.wait_for_timeout(400)
        await page.evaluate("""() => { const b=[...document.querySelectorAll('.gtfam')].find(x=>x.textContent.includes('Ukulele')); if(b) b.click(); }""")
        await page.wait_for_timeout(300)
        await page.evaluate("""() => { const b=[...document.querySelectorAll('.gttn')].find(x=>x.textContent.includes('Ukulele')); if(b) b.click(); }""")
        await page.wait_for_timeout(700)
        await page.screenshot(path=f"{OUT}/tuner_ukulele.png")
        await shot("metro", "metro_dark")
        # open click sound sheet
        await page.evaluate("""() => { const b=document.querySelector('#mpnote'); if(b) b.click(); }""")
        await page.wait_for_timeout(500)
        await page.screenshot(path=f"{OUT}/metro_clicksound.png")
        await page.evaluate("""() => { const b=document.querySelector('#csok'); if(b) b.click(); }""")
        await page.wait_for_timeout(400)
        # modify sound overlay
        await page.evaluate("""() => { const b=document.querySelector('#mpslid'); if(b) b.click(); }""")
        await page.wait_for_timeout(500)
        await page.screenshot(path=f"{OUT}/metro_modify.png")
        await page.evaluate("""() => { const b=document.querySelector('#modback'); if(b) b.click(); }""")
        await page.wait_for_timeout(400)
        # light theme
        await page.evaluate("""() => { M.theme='light'; document.querySelector('.mpw').classList.add('light'); }""")
        await page.wait_for_timeout(300)
        await page.screenshot(path=f"{OUT}/metro_light.png")
        await shot("chords", "chords")
        # piano chords
        await page.evaluate("""() => { switchInstrument('piano'); }""")
        await page.wait_for_timeout(700)
        await page.screenshot(path=f"{OUT}/chords_piano.png")

        print("PAGE ERRORS:", errors[:12] if errors else "none")
        await browser.close()

asyncio.run(main())
