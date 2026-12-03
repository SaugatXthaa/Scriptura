"""Final verification: songs tab fit + full device sweep on the real app."""
import asyncio, json, os
from playwright.async_api import async_playwright

OUT = "/tmp/shots4"
os.makedirs(OUT, exist_ok=True)

DEVICES = [
    ("iphone-se",  375, 667, "iPhone"),
    ("galaxys21",  360, 800, "Android"),
    ("pixel7",     412, 915, "Android"),
    ("ipad-mini",  768, 1024, "iPad"),
    ("desktop",    1280, 800, None),
]

FIT = """(tab) => {
  const out = { issues: [] };
  const main = document.querySelector('main');
  const nav = Array.from(document.querySelectorAll('nav')).find(n => (n.className || '').includes('fixed'));
  const navVisible = nav && getComputedStyle(nav).display !== 'none';
  // deepest visible bottom inside main
  let maxBottom = 0;
  for (const e of main.querySelectorAll('*')) {
    const r = e.getBoundingClientRect();
    const cs = getComputedStyle(e);
    if (cs.display === 'none' || cs.visibility === 'hidden' || r.height < 2) continue;
    if (r.bottom > maxBottom) maxBottom = r.bottom;
  }
  out.contentBottom = Math.round(maxBottom);
  out.navTop = navVisible ? Math.round(nav.getBoundingClientRect().top) : null;
  out.navH = navVisible ? Math.round(nav.getBoundingClientRect().height) : 0;
  out.winH = window.innerHeight;
  out.docScrollable = document.documentElement.scrollHeight > window.innerHeight + 1;
  if (navVisible && out.contentBottom < out.navTop - 24) out.issues.push(`dead gap ${Math.round(out.navTop - out.contentBottom)}px above nav`);
  if (navVisible && out.contentBottom > out.navTop + 4 && !out.docScrollable) out.issues.push('content under nav, page cannot scroll');
  if (!navVisible && out.contentBottom < out.winH - 24) out.issues.push(`dead gap ${out.winH - out.contentBottom}px at page bottom`);
  if (out.navVisible_check) {}
  if (navVisible && out.navH > 70) out.issues.push(`nav too tall ${out.navH}px`);
  return out;
}"""

async def tap(page, text, exact=True):
    return await page.evaluate("""([text, exact]) => {
        const nav = Array.from(document.querySelectorAll('nav')).find(n => (n.className||'').includes('fixed'));
        const pools = nav && getComputedStyle(nav).display !== 'none'
            ? [Array.from(nav.querySelectorAll('button')), Array.from(document.querySelectorAll('button')).filter(b => !nav.contains(b))]
            : [Array.from(document.querySelectorAll('button'))];
        for (const pool of pools) for (const b of pool) {
            const t = (b.textContent||'').trim();
            if ((exact && t === text) || (!exact && t.includes(text))) { b.click(); return true; }
        }
        return false;
    }""", [text, exact])

async def main():
    report = {}
    async with async_playwright() as p:
        browser = await p.chromium.launch()
        for name, w, h, kind in DEVICES:
            ua = {
              "iPhone": "Mozilla/5.0 (iPhone; CPU iPhone OS 17_0 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.0 Mobile/15E148 Safari/604.1",
              "Android": "Mozilla/5.0 (Linux; Android 14; Pixel 7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36",
              "iPad": "Mozilla/5.0 (iPad; CPU OS 17_0 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.0 Mobile/15E148 Safari/604.1",
              None: None,
            }[kind]
            ctx = await browser.new_context(viewport={"width": w, "height": h}, is_mobile=kind is not None,
                                            has_touch=kind is not None, user_agent=ua)
            page = await ctx.new_page()
            errors = []
            page.on("pageerror", lambda e: errors.append(str(e)[:150]))
            await page.goto("http://127.0.0.1:8777/", wait_until="networkidle", timeout=30000)
            await page.wait_for_timeout(1500)
            for tab in ["daily", "songs", "chats", "guitar", "video"]:
                await tap(page, {"daily": "Home", "video": "Group Call"}.get(tab, tab.capitalize()))
                await page.wait_for_timeout(1000)
                res = await page.evaluate(FIT, tab)
                if errors:
                    res["issues"].append("jserr: " + errors.pop(0))
                report[f"{name}:{tab}"] = res
            # screenshots: songs on S21 + pixel7 guitar final
            if name == "galaxys21":
                await tap(page, "Songs")
                await page.wait_for_timeout(1100)
                await page.screenshot(path=f"{OUT}/galaxys21-songs.png")
            if name == "pixel7":
                await tap(page, "Guitar")
                await page.wait_for_timeout(1100)
                await page.screenshot(path=f"{OUT}/pixel7-guitar.png")
            await ctx.close()
        await browser.close()
    for k, v in report.items():
        tag = "OK" if not v["issues"] else "ISSUES"
        print(f"{k:24s} {tag} bottom={v['contentBottom']} navTop={v['navTop']} navH={v['navH']} scrollable={v['docScrollable']}")
        for i in v["issues"]:
            print(f"    - {i}")

asyncio.run(main())
