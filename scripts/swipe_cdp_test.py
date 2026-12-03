"""Real-touch swipe test on chord carousels via CDP Input.dispatchTouchEvent."""
import asyncio
from playwright.async_api import async_playwright

BASE = "http://127.0.0.1:8777/index.html"

async def swipe(cdp, x0, y0, x1, y1, steps=10):
    await cdp.send("Input.dispatchTouchEvent", {"type": "touchStart", "touchPoints": [{"x": x0, "y": y0, "id": 1}]})
    for i in range(1, steps + 1):
        x = x0 + (x1 - x0) * i / steps
        y = y0 + (y1 - y0) * i / steps
        await cdp.send("Input.dispatchTouchEvent", {"type": "touchMove", "touchPoints": [{"x": x, "y": y, "id": 1}]})
        await asyncio.sleep(0.016)
    await cdp.send("Input.dispatchTouchEvent", {"type": "touchEnd", "touchPoints": []})

async def main():
    async with async_playwright() as p:
        browser = await p.chromium.launch()
        page = await browser.new_page(viewport={"width": 390, "height": 844}, has_touch=True, is_mobile=True)
        errors = []
        page.on("pageerror", lambda e: errors.append(str(e)[:150]))
        await page.goto(BASE, wait_until="networkidle")
        await page.wait_for_timeout(1200)
        await page.evaluate("goTab('chords', true)")
        await page.wait_for_timeout(900)
        cdp = await page.context.new_cdp_session(page)

        async def state(label):
            s = await page.evaluate("""() => ({
                root: document.querySelector('.chcar .on')?.dataset.v,
                rootScroll: Math.round(document.querySelector('.chcar').scrollLeft),
                type: document.querySelectorAll('.chcar')[1].querySelector('.on')?.dataset.v,
                name: document.querySelector('.cname')?.textContent,
            })""")
            print(label, s)
            return s

        await state("initial:")
        box = await page.evaluate("""() => {
            const r = document.querySelector('.chcar').getBoundingClientRect();
            return {x: r.x, y: r.y, w: r.width, h: r.height};
        }""")
        cy = box["y"] + box["h"] / 2
        # swipe LEFT (next note)
        await swipe(cdp, box["x"] + box["w"] - 40, cy, box["x"] + 30, cy)
        await page.wait_for_timeout(700)
        await state("after swipe left:")
        # swipe RIGHT (back)
        await swipe(cdp, box["x"] + 40, cy, box["x"] + box["w"] - 30, cy)
        await page.wait_for_timeout(700)
        await state("after swipe right:")
        # swipe the type carousel
        tbox = await page.evaluate("""() => {
            const r = document.querySelectorAll('.chcar')[1].getBoundingClientRect();
            return {x: r.x, y: r.y, w: r.width, h: r.height};
        }""")
        ty = tbox["y"] + tbox["h"] / 2
        await swipe(cdp, tbox["x"] + tbox["w"] - 40, ty, tbox["x"] + 30, ty)
        await page.wait_for_timeout(700)
        await state("after type swipe:")
        await page.screenshot(path="/tmp/render/r2_chords_cdp.png")
        print("ERRORS:", errors if errors else "none")
        await browser.close()

asyncio.run(main())
