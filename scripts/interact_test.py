"""Full interaction test for the MetroPulse metronome + tuner."""
import asyncio
from playwright.async_api import async_playwright

async def main():
    async with async_playwright() as p:
        b = await p.chromium.launch(args=["--autoplay-policy=no-user-gesture-required"])
        page = await b.new_page(viewport={"width": 390, "height": 760})
        errs = []
        page.on("pageerror", lambda e: errs.append(str(e)))
        await page.goto("http://127.0.0.1:8777/index.html", wait_until="networkidle")
        await page.evaluate("goTab('metro', true)")
        await page.wait_for_timeout(600)

        await page.evaluate("document.querySelector('#mpplay').click()")
        await page.wait_for_timeout(900)
        print("playing:", await page.evaluate("M.playing"), "beat:", await page.evaluate("M.beat"))
        await page.evaluate("document.querySelector('#mpplay').click()")

        for _ in range(2):
            await page.evaluate("""() => {
                const svg = document.querySelector('.mpknob svg');
                const r = svg.getBoundingClientRect();
                const opts = {bubbles:true, pointerId:11, clientX:r.left+r.width/2, clientY:r.top+r.height/2, isPrimary:true};
                svg.dispatchEvent(new PointerEvent('pointerdown', opts));
                svg.dispatchEvent(new PointerEvent('pointerup', opts));
            }""")
            await page.wait_for_timeout(130)
        print("bpm after 2 taps (was 100):", await page.evaluate("M.bpm"))

        await page.evaluate("""() => {
            const svg = document.querySelector('.mpknob svg');
            const r = svg.getBoundingClientRect();
            const cx = r.left + r.width/2, cy = r.top + r.height/2;
            const ev = (x,y,type) => svg.dispatchEvent(new PointerEvent(type, {bubbles:true, pointerId:12, clientX:x, clientY:y, isPrimary:true}));
            ev(cx, cy, 'pointerdown');
            ev(cx+10, cy-140, 'pointermove');
            ev(cx+10, cy-140, 'pointerup');
        }""")
        print("bpm after drag to top:", await page.evaluate("M.bpm"))

        await page.evaluate("[...document.querySelectorAll('.mpbpm .pm')][0].click()")
        print("bpm after minus:", await page.evaluate("M.bpm"))

        await page.evaluate("document.querySelector('#mpmenu').click()")
        await page.wait_for_timeout(420)
        sig_ok = await page.evaluate("""() => {
            const t = [...document.querySelectorAll('.mpsheet .csrow')].find(r => r.textContent.includes('4/4'));
            if (!t) return 'row missing';
            t.click(); return 'ok';
        }""")
        print("sig pick:", sig_ok, "→", await page.evaluate("TS_LIST[M.tsIdx]"))

        await page.evaluate("document.querySelector('#mpnote').click()")
        await page.wait_for_timeout(420)
        snd_ok = await page.evaluate("""() => {
            const t = [...document.querySelectorAll('#csrows .csrow')].find(r => r.textContent.includes('DRUM'));
            if (!t) return 'row missing';
            t.click(); return 'ok';
        }""")
        print("sound pick:", snd_ok, "→", await page.evaluate("M.sound"))

        # EQ slider drag
        await page.evaluate("document.querySelector('#mpslid').click()")
        await page.wait_for_timeout(420)
        eq_ok = await page.evaluate("""() => {
            const col = [...document.querySelectorAll('.eqcol')][0];
            const track = col.querySelector('.eqtrack');
            const r = track.getBoundingClientRect();
            const ev = (x,y,type) => track.dispatchEvent(new PointerEvent(type, {bubbles:true, pointerId:13, clientX:x, clientY:y, isPrimary:true}));
            ev(r.left+11, r.top+2, 'pointerdown');
            ev(r.left+11, r.bottom-2, 'pointermove');
            ev(r.left+11, r.bottom-2, 'pointerup');
            return 'eq.pitch=' + M.eq.pitch;
        }""")
        print("eq drag:", eq_ok)
        print("ERRORS:", errs if errs else "none")
        await b.close()

asyncio.run(main())
