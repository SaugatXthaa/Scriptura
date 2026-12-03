"""Screenshot + exercise the Gibson-style tuner (guitar/bass, string-image swap)."""
import asyncio, os
from playwright.async_api import async_playwright

BASE = "http://127.0.0.1:8777/index.html"
OUT = "/tmp/render"

async def main():
    os.makedirs(OUT, exist_ok=True)
    async with async_playwright() as p:
        browser = await p.chromium.launch(args=["--autoplay-policy=no-user-gesture-required"])
        page = await browser.new_page(viewport={"width": 390, "height": 760})
        errors = []
        page.on("pageerror", lambda e: errors.append("PAGEERROR: " + str(e)))
        page.on("console", lambda m: errors.append("CONSOLE: " + m.text) if m.type == "error" else None)
        await page.goto(BASE, wait_until="networkidle")
        await page.wait_for_timeout(1200)

        # 1. Guitar tab idle: plain headstock, gold Start Tuning, pegs, chips
        await page.evaluate("goTab('guitar', true)")
        await page.wait_for_timeout(900)
        state = await page.evaluate("""() => ({
            ovCount: document.querySelectorAll('.gtov').length,
            baseOk: !!document.querySelector('.gtbase') && document.querySelector('.gtbase').naturalWidth > 0,
            pegs: document.querySelectorAll('.gtstr').length,
            pegLabels: [...document.querySelectorAll('.gtstr')].map(b=>b.textContent),
            startLabel: document.querySelector('#gtstart')?.textContent,
            chips: [...document.querySelectorAll('.gtinst button')].map(b=>b.textContent+(b.className.includes('on')?'*':'')),
            imgH: document.querySelector('.gtbase')?.clientHeight,
            imgW: document.querySelector('.gtbase')?.clientWidth,
        })""")
        print("GUITAR IDLE:", state)
        await page.screenshot(path=f"{OUT}/tun_guitar_idle.png")

        dec = await page.evaluate("""async () => {
            const imgs=[...document.querySelectorAll('.gtimgs img')];
            await Promise.all(imgs.map(im=>im.decode().catch(e=>'ERR')));
            return imgs.map(im=>im.className+':'+im.naturalWidth+'x'+im.naturalHeight);
        }""")
        print("DECODED:", dec)

        # 2. Simulate live tuning of string idx1 (A2) flat -12c
        await page.evaluate("""() => {
            T.listening = true; T.targetNote = {note:'A', octave:2};
            T.cents = -12; T.inTune = false; updateTunerUI();
        }""")
        await page.wait_for_timeout(250)
        sw = await page.evaluate("""() => ({
            on: [...document.querySelectorAll('.gtov')].filter(o=>o.classList.contains('on')).map(o=>o.dataset.i),
            pegOn: [...document.querySelectorAll('.gtstr')].filter(b=>b.classList.contains('on')).map(b=>b.textContent),
            status: document.querySelector('#gtstatus')?.textContent,
            strname: document.querySelector('#gtstrname')?.textContent,
        })""")
        print("SWAP A:", sw)
        await page.screenshot(path=f"{OUT}/tun_guitar_A.png")

        # 3. Switch to string idx5 (high E) in-tune -> green needle
        await page.evaluate("""() => {
            T.targetNote = {note:'E', octave:4}; T.cents = 2; T.inTune = true; updateTunerUI();
        }""")
        await page.wait_for_timeout(250)
        await page.screenshot(path=f"{OUT}/tun_guitar_E_intune.png")

        # 4. Idle again -> plain image only
        await page.evaluate("""() => {
            T.listening = false; T.targetNote = null; T.cents = null; T.inTune = false;
            T.manualIdx = null; updateTunerUI();
        }""")
        await page.wait_for_timeout(250)
        idle = await page.evaluate("() => [...document.querySelectorAll('.gtov')].filter(o=>o.classList.contains('on')).length")
        print("IDLE overlays on (expect 0):", idle)

        # 5. Tap a peg (manual lock) without mic -> its image shows
        await page.evaluate("""() => {
            const pegs=[...document.querySelectorAll('.gtstr')];
            pegs.find(b=>b.textContent==='D').click();
        }""")
        await page.wait_for_timeout(200)
        lock = await page.evaluate("""() => ({
            on: [...document.querySelectorAll('.gtov')].filter(o=>o.classList.contains('on')).map(o=>o.dataset.i),
            manualIdx: T.manualIdx,
        })""")
        print("PEG LOCK D:", lock)
        await page.screenshot(path=f"{OUT}/tun_guitar_D_lock.png")

        # 6. Bass tab: idle + string swap
        await page.evaluate("document.querySelector('#gi-bass').click()")
        await page.wait_for_timeout(700)
        b = await page.evaluate("""() => ({
            pegs: [...document.querySelectorAll('.gtstr')].map(b=>b.textContent),
            ov: document.querySelectorAll('.gtov').length,
            imgSize: [document.querySelector('.gtbase')?.clientWidth, document.querySelector('.gtbase')?.clientHeight],
        })""")
        print("BASS IDLE:", b)
        await page.screenshot(path=f"{OUT}/tun_bass_idle.png")
        await page.evaluate("""() => {
            T.listening = true; T.targetNote = {note:'G', octave:2};
            T.cents = 30; T.inTune = false; updateTunerUI();
        }""")
        await page.wait_for_timeout(250)
        bs = await page.evaluate("() => [...document.querySelectorAll('.gtov')].filter(o=>o.classList.contains('on')).map(o=>o.dataset.i)")
        print("BASS G overlay (expect 3):", bs)
        await page.screenshot(path=f"{OUT}/tun_bass_G.png")

        # 7. Regression: other pages still render
        for tab in ["daily", "chords", "metro", "songs"]:
            await page.evaluate(f"goTab('{tab}', true)")
            await page.wait_for_timeout(700)
            await page.screenshot(path=f"{OUT}/tun_regress_{tab}.png")
        await page.evaluate("goTab('guitar', true)")
        await page.wait_for_timeout(500)
        await page.screenshot(path=f"{OUT}/tun_final.png")

        print("ERRORS:", errors if errors else "none")
        await browser.close()

asyncio.run(main())
