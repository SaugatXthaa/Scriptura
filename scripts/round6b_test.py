"""Round-6b: tuner state screenshots with detector stopped, PWA C5 render
check, and the side-by-side comparison image."""
import asyncio, os
from playwright.async_api import async_playwright

async def main():
    async with async_playwright() as p:
        browser = await p.chromium.launch(args=["--use-fake-device-for-media-stream", "--use-fake-ui-for-media-stream"])
        page = await browser.new_page(viewport={"width": 430, "height": 932}, is_mobile=True, has_touch=True)
        await page.goto("http://127.0.0.1:8777/index.html", wait_until="domcontentloaded", timeout=60000)
        await page.wait_for_timeout(1500)
        await page.evaluate("goTab('guitar', true)")
        await page.wait_for_timeout(2000)
        # stop the live detector so injected states stay put
        await page.evaluate("stopTuner()")
        states = [
            ("pullup",   dict(listening=True, cents=-30, inTune=False, freq=108.8, note=2)),
            ("perfect",  dict(listening=True, cents=0,   inTune=True,  freq=110.0, note=2)),
            ("tunedown", dict(listening=True, cents=35,  inTune=False, freq=135.2, note=2)),
            ("idle",     dict(listening=False, cents=None, inTune=False, freq=None, note=None)),
        ]
        for name, s in states:
            await page.evaluate(f"""() => {{
              T.listening = {str(s['listening']).lower()};
              T.cents = {s['cents'] if s['cents'] is not None else 'null'};
              T.inTune = {str(s['inTune']).lower()};
              T.freq = {s['freq'] if s['freq'] is not None else 'null'};
              T.targetNote = {f"tTargets()[{s['note']}]" if s['note'] is not None else 'null'};
              updateTunerUI();
            }}""")
            await page.wait_for_timeout(500)
            st = await page.evaluate("""() => ({
                deg: document.querySelector('#gtneedle').style.transform,
                dome: document.querySelector('#gtblob').getAttribute('fill'),
                domeOp: document.querySelector('#gtblob').getAttribute('opacity'),
                glow1: document.querySelector('#gtglow1').getAttribute('opacity'),
                glow2: document.querySelector('#gtglow2').getAttribute('opacity'),
                panelG: document.querySelector('#gtpG').style.opacity,
                panelR: document.querySelector('#gtpR').style.opacity,
                status: document.querySelector('#gtstatus').textContent,
                freq: document.querySelector('#gtfreq').textContent,
                str: document.querySelector('#gtstrname').textContent,
            })""")
            print(f"  {name}: {st}")
            await page.screenshot(path=f"/tmp/render/r6b_{name}.png")
        await page.close()

        # PWA C5 render check via bundle
        r = await asyncio.get_event_loop().run_in_executor(None, lambda: os.system(
            "mkdir -p /tmp/cv && sed 's|@/lib/chordData|./chordData.js|g' /home/z/my-project/work/scriptura/chordVoicings.js > /tmp/cv/chordVoicings.js && "
            "cp /home/z/my-project/work/scriptura/chordData.js /tmp/cv/ && "
            "/home/z/my-project/work/scriptura/node_modules/.bin/esbuild /tmp/cv/chordVoicings.js --bundle --format=esm --outfile=/tmp/cv.mjs 2>/dev/null && "
            "node --input-type=module -e \""
            "import { allVoicings, pianoSVG } from 'file:///tmp/cv.mjs';"
            "let bad=0, checked=0;"
            "const R={C:0,'C#':1,D:2,Eb:3,E:4,F:5,'F#':6,G:7,Ab:8,A:9,Bb:10,B:11};"
            "const T={major:[0,4,7],minor:[0,3,7],'5':[0,7],'7':[0,4,7,10],maj7:[0,4,7,11],m7:[0,3,7,10],sus4:[0,5,7],sus2:[0,2,7],dim:[0,3,6],aug:[0,4,8],'6':[0,4,7,9],m6:[0,3,7,9],add9:[0,4,7,2],m7b5:[0,3,6,10]};"
            "for(const r of Object.keys(R)) for(const [t,ivs] of Object.entries(T)){"
            " allVoicings('piano',r,t).forEach(v=>{ checked++;"
            "  const uniq=[...new Set(v.piano.midis)];"
            "  const g=(pianoSVG(v.piano.midis,{width:240}).match(/#22c55e/g)||[]).length;"
            "  if(g!==uniq.length){bad++; if(bad<5)console.log('BAD',r,t,v.posName,g,uniq.length);} });}"
            "const cm=allVoicings('piano','C','major')[1];"
            "const svgC5=pianoSVG(cm.piano.midis,{width:240});"
            "console.log('PWA piano:', checked, 'voicings, bad:', bad, '| C5 case midis', cm.piano.midis, 'C5 label:', svgC5.includes('>C</text>'), 'greens:', (svgC5.match(/#22c55e/g)||[]).length);"
            "\""))
        await browser.close()

asyncio.run(main())
