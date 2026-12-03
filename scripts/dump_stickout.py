"""What exactly sticks out horizontally on chords/metronome? + real songs last-row check."""
import asyncio, json
from playwright.async_api import async_playwright

BASE = "http://127.0.0.1:8801/"

TAP = """(label) => {
    const nav = Array.from(document.querySelectorAll('nav')).find(n => (n.className||'').includes('fixed'));
    const visible = nav && getComputedStyle(nav).display !== 'none';
    const pools = visible ? [Array.from(nav.querySelectorAll('button')),
                             Array.from(document.querySelectorAll('button')).filter(b => !nav.contains(b))]
                          : [Array.from(document.querySelectorAll('button'))];
    for (const pool of pools) for (const b of pool) {
        if ((b.textContent || '').trim().toLowerCase() === label.toLowerCase()) { b.click(); return true; }
    }
    return false;
}"""

DUMP = """() => {
  const vw = document.documentElement.clientWidth;
  const out = [];
  for (const e of document.querySelectorAll('main *')) {
    const cr = e.getBoundingClientRect();
    if (cr.width > 4 && (cr.right > vw + 6 || cr.left < -6) && getComputedStyle(e).position !== 'fixed') {
      const cls = String(e.className && e.className.baseVal !== undefined ? e.className.baseVal : e.className).split(' ').slice(0,3).join('.');
      out.push(`${e.tagName}.${cls} left=${Math.round(cr.left)} right=${Math.round(cr.right)} vw=${vw} text="${(e.textContent||'').slice(0,25)}"`);
      if (out.length >= 6) break;
    }
  }
  return out;
}"""

async def main():
    async with async_playwright() as p:
        b = await p.chromium.launch()
        page = await b.new_page(viewport={"width": 412, "height": 915}, is_mobile=True, has_touch=True)
        await page.goto(BASE, wait_until="networkidle")
        await page.wait_for_timeout(1000)
        await page.evaluate(TAP, "Home")
        await page.wait_for_timeout(600)
        for tool in ["Chords Library", "Metronome"]:
            await page.evaluate(TAP, "Home")
            await page.wait_for_timeout(500)
            await page.evaluate(f"""() => {{
                const x = {json.dumps(tool)};
                const btn = Array.from(document.querySelectorAll('button')).find(el => el.textContent.trim() === x);
                if (btn) btn.click();
            }}""")
            await page.wait_for_timeout(1400)
            print(f"--- {tool} ---")
            for line in await page.evaluate(DUMP):
                print("  ", line)
            await page.screenshot(path=f"/tmp/sweep3/pixel7-{tool.split()[0].lower()}-dump.png")

        # real songs last-row check: iterate scroll until stable
        await page.evaluate(TAP, "Home")
        await page.wait_for_timeout(500)
        await page.evaluate(TAP, "Songs")
        await page.wait_for_timeout(2200)
        res = await page.evaluate("""async () => {
            const scs = Array.from(document.querySelectorAll('.fit-h *')).filter(el =>
                el.scrollHeight > el.clientHeight + 10 &&
                /(auto|scroll)/.test(getComputedStyle(el).overflowY));
            const sc = scs[0];
            if (!sc) return { found: false };
            let lastH = 0;
            for (let i = 0; i < 20; i++) {
                sc.scrollTop = sc.scrollHeight;
                await new Promise(r => setTimeout(r, 350));
                if (sc.scrollHeight === lastH) break;
                lastH = sc.scrollHeight;
            }
            const rows = sc.querySelectorAll('button');
            const lastRow = rows[rows.length - 1];
            const nav = Array.from(document.querySelectorAll('nav')).find(n => (n.className||'').includes('fixed'));
            const navTop = nav && getComputedStyle(nav).display !== 'none' ? nav.getBoundingClientRect().top : window.innerHeight;
            const rr = lastRow ? lastRow.getBoundingClientRect() : null;
            return { found: true, scrollH: sc.scrollHeight, rows: rows.length,
                     lastText: (lastRow?.textContent||'').slice(0,30),
                     lastRowBottom: rr ? Math.round(rr.bottom) : null, navTop: Math.round(navTop),
                     ok: rr ? rr.bottom <= navTop + 2 : false };
        }""")
        print("--- songs last row (settled) ---")
        print("  ", json.dumps(res))
        await page.screenshot(path="/tmp/sweep3/pixel7-songs-bottom.png")
        await b.close()

asyncio.run(main())
