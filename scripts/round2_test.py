"""Round-2 verification: tuner pegs/chips/sheet, chord carousels (touch swipe),
metronome back + signatures, at phone viewports."""
import asyncio
from playwright.async_api import async_playwright

BASE = "http://127.0.0.1:8777/index.html"
OUT = "/tmp/render"

async def main():
    async with async_playwright() as p:
        browser = await p.chromium.launch(args=["--autoplay-policy=no-user-gesture-required"])
        page = await browser.new_page(viewport={"width": 390, "height": 844}, has_touch=True, is_mobile=True)
        errors = []
        page.on("pageerror", lambda e: errors.append("PAGEERROR: " + str(e)[:200]))
        page.on("console", lambda m: errors.append("CONSOLE: " + m.text[:150]) if m.type == "error" else None)
        await page.goto(BASE, wait_until="networkidle")
        await page.wait_for_timeout(1200)

        # ── tuner at 390x844 ──
        await page.evaluate("goTab('guitar', true)")
        await page.wait_for_timeout(900)
        st = await page.evaluate("""() => {
            const img = document.querySelector('.gtbase, .gtoth');
            const pegs = [...document.querySelectorAll('.gtstr')].map(b => {
                const r = b.getBoundingClientRect();
                return {n: b.textContent, top: Math.round(r.top), h: Math.round(r.height)};
            });
            pegs.sort((a,b)=>a.top-b.top);
            let overlaps = 0;
            for (let i=1;i<pegs.length;i++){
                const col = pegs.filter(p => Math.abs(p.top) !== undefined);
            }
            // per-column overlap check
            const L = pegs.slice(0, Math.ceil(pegs.length/2)), R = pegs.slice(Math.ceil(pegs.length/2));
            const ov = col => { let c=0; for(let i=1;i<col.length;i++) if(col[i-1].top + col[i-1].h > col[i].top + 2) c++; return c; };
            return { pegsz: getComputedStyle(document.querySelector('.gtw')).getPropertyValue('--pegsz'),
                     imgH: img?.clientHeight, pegs, ovL: ov(L), ovR: ov(R),
                     chips: [...document.querySelectorAll('.gtmodes button')].map(b=>b.textContent),
                     menu: !!document.querySelector('#gtmenu') };
        }""")
        print("TUNER 390:", st)
        await page.screenshot(path=f"{OUT}/r2_tuner_390.png")

        # AUTO/LOCK toggle
        await page.evaluate("document.querySelector('#gtlock').click()")
        await page.wait_for_timeout(150)
        lk = await page.evaluate("""() => ({
            lockOn: document.querySelector('#gtlock').classList.contains('on'),
            autoOn: document.querySelector('#gtauto').classList.contains('on'),
            ovOn: [...document.querySelectorAll('.gtov')].filter(o=>o.classList.contains('on')).map(o=>o.dataset.i),
        })""")
        print("LOCK:", lk)
        await page.evaluate("document.querySelector('#gtauto').click()")
        await page.wait_for_timeout(150)

        # instrument sheet → ukulele
        await page.evaluate("document.querySelector('#gtmenu').click()")
        await page.wait_for_timeout(500)
        await page.screenshot(path=f"{OUT}/r2_sheet.png")
        await page.evaluate("""() => {
            const r=[...document.querySelectorAll('.gttn2')].find(x=>x.textContent.includes('Ukulele') && x.textContent.includes('Standard'));
            if(r) r.click();
        }""")
        await page.wait_for_timeout(700)
        uk = await page.evaluate("""() => ({
            inst: T.inst, artwork: document.querySelector('.gtoth') ? 'photo' : (document.querySelector('.gtsvg') ? 'svg' : 'base'),
            pegs: [...document.querySelectorAll('.gtstr')].map(b=>b.textContent).join(' '),
            chips: [...document.querySelectorAll('.gtmodes button')].map(b=>b.textContent+(b.className.includes('on')?'*':'')),
        })""")
        print("UKULELE:", uk)
        await page.screenshot(path=f"{OUT}/r2_tuner_uke.png")
        # violin (drawn svg)
        await page.evaluate("document.querySelector('#gtmenu').click()")
        await page.wait_for_timeout(450)
        await page.evaluate("""() => {
            const fam=[...document.querySelectorAll('.gtfam2')].find(x=>x.textContent.includes('Violin'));
            if(fam) fam.click();
        }""")
        await page.wait_for_timeout(250)
        await page.evaluate("""() => {
            const r=[...document.querySelectorAll('.gttn2')].find(x=>x.textContent.includes('Violin'));
            if(r) r.click();
        }""")
        await page.wait_for_timeout(700)
        vi = await page.evaluate("() => ({inst: T.inst, svg: !!document.querySelector('.gtsvg'), pegs: document.querySelectorAll('.gtstr').length})")
        print("VIOLIN:", vi)
        await page.screenshot(path=f"{OUT}/r2_tuner_violin.png")

        # ── chords: carousels + swipe ──
        await page.evaluate("goTab('chords', true)")
        await page.wait_for_timeout(900)
        ch = await page.evaluate("""() => {
            const roots=document.querySelector('.chcar');
            const types=document.querySelectorAll('.chcar')[1];
            return { rootBtns: roots?.children.length, typeBtns: types?.children.length,
                     rootScrollable: roots ? roots.scrollWidth > roots.clientWidth : null,
                     rootOn: roots?.querySelector('.on')?.textContent,
                     name: document.querySelector('.cname')?.textContent };
        }""")
        print("CHORDS:", ch)
        await page.screenshot(path=f"{OUT}/r2_chords.png")
        # touch swipe left on the root carousel → selection should move to next note
        box = await page.evaluate("""() => {
            const r=document.querySelector('.chcar').getBoundingClientRect();
            return {x: r.x, y: r.y, w: r.width, h: r.height};
        }""")
        cy = box["y"] + box["h"]/2
        before = await page.evaluate("() => document.querySelector('.chcar .on')?.dataset.v")
        await page.touchscreen.tap(box["x"]+10, cy)  # warm up
        # swipe: touch down → move left → up (via touchscreen not available for move; use dispatch)
        await page.evaluate("""() => {
            const car=document.querySelector('.chcar');
            const r=car.getBoundingClientRect();
            const y=r.top+r.height/2;
            const t=(x)=>new Touch({identifier:1, target:car, clientX:x, clientY:y});
            car.dispatchEvent(new TouchEvent('touchstart', {bubbles:true, cancelable:true, touches:[t(r.left+280)], targetTouches:[t(r.left+280)], changedTouches:[t(r.left+280)]}));
            let x=r.left+280;
            for(let i=1;i<=8;i++){ x-=30; car.dispatchEvent(new TouchEvent('touchmove', {bubbles:true, cancelable:true, touches:[t(x)], targetTouches:[t(x)], changedTouches:[t(x)]})); }
            car.dispatchEvent(new TouchEvent('touchend', {bubbles:true, cancelable:true, touches:[], targetTouches:[], changedTouches:[t(x)]}));
        }""")
        await page.wait_for_timeout(500)
        after = await page.evaluate("""() => ({
            v: document.querySelector('.chcar .on')?.dataset.v,
            name: document.querySelector('.cname')?.textContent,
        })""")
        print(f"SWIPE root: {before} -> {after}")
        await page.screenshot(path=f"{OUT}/r2_chords_swipe.png")

        # ── metronome: back + signatures ──
        await page.evaluate("goTab('metro', true)")
        await page.wait_for_timeout(800)
        mt = await page.evaluate("""() => ({
            back: !!document.querySelector('#mpback'),
            time: document.querySelector('.mptime')?.textContent,
        })""")
        print("METRO:", mt)
        await page.evaluate("document.querySelector('.mptime').click()")
        await page.wait_for_timeout(500)
        sigs = await page.evaluate("() => [...document.querySelectorAll('.sigsheet .csrow .nm')].map(x=>x.textContent.trim())")
        print("SIGNATURES:", sigs)
        await page.screenshot(path=f"{OUT}/r2_sigsheet.png")
        await page.evaluate("""() => {
            const r=[...document.querySelectorAll('.sigsheet .csrow')].find(x=>x.textContent.includes('7/8'));
            if(r) r.click();
        }""")
        await page.wait_for_timeout(300)
        t78 = await page.evaluate("() => ({time: document.querySelector('.mptime')?.textContent, dots: document.querySelectorAll('.mpdots i').length})")
        print("7/8:", t78)
        await page.evaluate("goTab('guitar', true)")
        await page.wait_for_timeout(400)
        print("ERRORS:", errors if errors else "none")
        await browser.close()

asyncio.run(main())
