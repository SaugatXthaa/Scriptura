"""Round-5 verification: piano voicing correctness matrix (web+PWA), tuner
same-to-same elements, segmented pill, fake-mic auto detection."""
import asyncio
from playwright.async_api import async_playwright

# ground truth: chord type → intervals (semitones from root)
TYPES = {
    "major": [0, 4, 7], "minor": [0, 3, 7], "5": [0, 7], "7": [0, 4, 7, 10],
    "maj7": [0, 4, 7, 11], "m7": [0, 3, 7, 10], "sus4": [0, 5, 7], "sus2": [0, 2, 7],
    "dim": [0, 3, 6], "aug": [0, 4, 8], "6": [0, 4, 7, 9], "m6": [0, 3, 7, 9],
    "add9": [0, 4, 7, 2], "m7b5": [0, 3, 6, 10],
}
ROOTS = ["C", "C#", "D", "Eb", "E", "F", "F#", "G", "Ab", "A", "Bb", "B"]
ROOT_PC = {"C": 0, "C#": 1, "Db": 1, "D": 2, "D#": 3, "Eb": 3, "E": 4, "F": 5,
           "F#": 6, "Gb": 6, "G": 7, "G#": 8, "Ab": 8, "A": 9, "A#": 10, "Bb": 10, "B": 11}
PC_NAME = {"C": 0, "C#": 1, "D": 2, "D#": 3, "E": 4, "F": 5, "F#": 6,
           "G": 7, "G#": 8, "A": 9, "A#": 10, "B": 11}

def check_web(vl):
    """vl = list of dicts {name, root, type, pos, midis} from the page."""
    bad, distinct_bad, range_bad = [], [], []
    for v in vl:
        rpc, ivs = ROOT_PC[v["root"]], TYPES[v["type"]]
        want = {((rpc + i) % 12) for i in ivs}
        got = {m % 12 for m in v["midis"]}
        if got != want:
            bad.append(f"{v['root']}{v['type']}[{v['pos']}]: want{sorted(want)} got{sorted(got)} {v['midis']}")
        if min(v["midis"]) < 48 or max(v["midis"]) > 72:
            range_bad.append(f"{v['root']}{v['type']}[{v['pos']}]:{v['midis']}")
        if v["midis"] != sorted(v["midis"]):
            bad.append(f"{v['root']}{v['type']}[{v['pos']}]: unsorted {v['midis']}")
    # distinctness per chord
    from collections import defaultdict
    by = defaultdict(set)
    for v in vl:
        by[(v["root"], v["type"])].add(tuple(v["midis"]))
    for k, s in by.items():
        if len(s) < 2:
            distinct_bad.append(f"{k}: {s}")
    return bad[:6], distinct_bad[:4], range_bad[:4]

async def main():
    async with async_playwright() as p:
        browser = await p.chromium.launch(args=["--use-fake-device-for-media-stream", "--use-fake-ui-for-media-stream"])
        errs = []

        # ── WEB: full piano matrix + tuner ──
        page = await browser.new_page(viewport={"width": 390, "height": 844}, is_mobile=True, has_touch=True)
        page.on("pageerror", lambda e: errs.append("W:" + str(e)[:100]))
        await page.goto("http://127.0.0.1:8777/index.html", wait_until="domcontentloaded", timeout=60000)
        await page.wait_for_timeout(1500)
        await page.wait_for_timeout(1000)
        vl = await page.evaluate("""() => {
          const out = [];
          ALL_ROOTS.forEach(r => CHORD_TYPES.forEach(t => {
            allVoicings('piano', r, t.id).forEach(v =>
              out.push({name: r+t.id, root: r, type: t.id, pos: v.posName, midis: [...v.piano.midis]}));
          }));
          return out;
        }""")
        bad, dup, rng = check_web(vl)
        n_chords = len({(v["root"], v["type"]) for v in vl})
        print(f"WEB piano: {len(vl)} voicings / {n_chords} chords | wrongNotes={len(bad)} dupChords={len(dup)} outOfRange={len(rng)}")
        for b in bad + dup + rng: print("  ", b)
        # tuner
        await page.evaluate("goTab('guitar', true)")
        await page.wait_for_timeout(2200)
        tun = await page.evaluate("""() => ({
            listening: T.listening,
            seg: [...document.querySelectorAll('.gtseg button')].map(b=>({id:b.id,on:b.classList.contains('on')})),
            title: getComputedStyle(document.querySelector('.gttitle')).color,
            needleY: document.querySelector('#gtline')?.getAttribute('y1'),
            freq: document.querySelector('#gtfreq')?.textContent,
        })""")
        print("WEB tuner:", tun)
        await page.screenshot(path="/tmp/render/r5_web_tuner.png")
        await page.close()

        # ── PWA: piano UI sample + tuner ──
        page = await browser.new_page(viewport={"width": 390, "height": 844}, is_mobile=True, has_touch=True)
        page.on("pageerror", lambda e: errs.append("P:" + str(e)[:100]))
        await page.goto("http://127.0.0.1:4173/", wait_until="domcontentloaded", timeout=60000)
        await page.wait_for_timeout(3000)
        await page.evaluate("""() => { const els=[...document.querySelectorAll('button, div')].filter(e=>/^Chords Library$/.test(e.textContent.trim()) && e.offsetParent); if(els.length) els[els.length-1].click(); }""")
        await page.wait_for_timeout(1600)
        # pick piano in the instrument row
        await page.evaluate("""() => { const b=[...document.querySelectorAll('button')].find(x=>x.textContent.trim()==='Piano' && x.offsetParent); if(b) b.click(); }""")
        await page.wait_for_timeout(900)
        vl2 = []
        for ri, root in enumerate(["C", "E", "F#", "A#"]):
            for ti, typ in enumerate(["major", "minor", "maj7", "sus2", "add9"]):
                await page.evaluate(f"""() => {{
                  const pick = (txt) => {{ const b=[...document.querySelectorAll('button')].find(x=>x.textContent.trim()===txt && x.offsetParent); if(b) b.click(); }};
                  pick({root!r}); pick({typ!r});
                }}""")
                await page.wait_for_timeout(260)
                r = await page.evaluate("""() => {
                  let names = [];
                  document.querySelectorAll('svg').forEach(sv => {
                    const ns = [...sv.querySelectorAll('text')].map(t=>t.textContent.trim()).filter(t=>/^[A-G]#?$/.test(t));
                    if (ns.length > names.length) names = ns;
                  });
                  const labels = [...document.querySelectorAll('span,div')].map(e=>e.textContent).find(t=>t && t.includes('inversion'));
                  return {names, hasInv: !!labels};
                }""")
                pc = sorted({PC_NAME[n] for n in r["names"]})
                vl2.append({"root": root, "type": typ, "pcs": pc, "keys": r["names"], "hasInv": r["hasInv"]})
        bad2 = []
        for v in vl2:
            want = sorted({(ROOT_PC[v["root"]] + i) % 12 for i in TYPES[v["type"]]})
            if v["pcs"] != want:
                bad2.append(f"{v['root']}{v['type']}: want{want} got{v['pcs']} keys={v['keys']}")
        print(f"PWA piano UI: {len(vl2)} sampled | wrong={len(bad2)}")
        for b in bad2[:8]: print("  ", b)
        # tuner quick check
        await page.evaluate("""() => { const els=[...document.querySelectorAll('button, div')].filter(e=>e.textContent.trim()==='Guitar' && e.offsetParent); if(els.length) els[els.length-1].click(); }""")
        await page.wait_for_timeout(2400)
        pt = await page.evaluate("""() => ({
            pill: [...document.querySelectorAll('button')].map(b=>b.textContent.trim()).find(t=>t.includes('strings')),
            seg: document.body.innerText.includes('MANUAL') && document.body.innerText.includes('AUTO'),
        })""")
        print("PWA tuner:", pt)
        print("ERRORS:", errs if errs else "none")
        await browser.close()

asyncio.run(main())
