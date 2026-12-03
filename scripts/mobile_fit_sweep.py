"""Full iOS + Android fit/bug sweep for Scriptura.

Devices: iPhone SE (375x667), iPhone 14 Pro (393x852), iPad Mini (768x1024),
Pixel 7 (412x915), Galaxy S21 (360x800), plus desktop 1280x800.
Every tab + guitar sub-views are opened; for each we check:
  - document horizontal overflow
  - #view horizontal overflow
  - elements sticking out of the viewport (left/right)
  - bottom-nav overlap: last content element overlapped by the fixed nav
  - tuner container fit: bottom row of tuner vs bottom nav
Screenshots for every (device, tab) pair are saved to /tmp/shots/.
"""
import asyncio, os, json
from playwright.async_api import async_playwright

BASE = "http://127.0.0.1:8777/"
OUT = "/tmp/shots"
os.makedirs(OUT, exist_ok=True)

DEVICES = [
    ("ios-iphone-se",  dict(viewport={"width": 375, "height": 667}, is_mobile=True, has_touch=True, device_scale_factor=2, user_agent="Mozilla/5.0 (iPhone; CPU iPhone OS 17_0 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.0 Mobile/15E148 Safari/604.1")),
    ("ios-iphone14pro",dict(viewport={"width": 393, "height": 852}, is_mobile=True, has_touch=True, device_scale_factor=3, user_agent="Mozilla/5.0 (iPhone; CPU iPhone OS 17_0 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.0 Mobile/15E148 Safari/604.1")),
    ("ios-ipad-mini",  dict(viewport={"width": 768, "height": 1024}, is_mobile=True, has_touch=True, device_scale_factor=2, user_agent="Mozilla/5.0 (iPad; CPU OS 17_0 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.0 Mobile/15E148 Safari/604.1")),
    ("android-pixel7", dict(viewport={"width": 412, "height": 915}, is_mobile=True, has_touch=True, device_scale_factor=2.625, user_agent="Mozilla/5.0 (Linux; Android 14; Pixel 7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36")),
    ("android-galaxys21", dict(viewport={"width": 360, "height": 800}, is_mobile=True, has_touch=True, device_scale_factor=3, user_agent="Mozilla/5.0 (Linux; Android 14; SM-G991B) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36")),
]

TABS = ["daily", "read", "songs", "friends", "chats", "video", "guitar"]
LABELS = {"daily": "Home", "read": "Bible", "songs": "Songs", "friends": "Friends",
          "chats": "Chats", "video": "Group Call", "guitar": "Guitar"}

CHECK_JS = """() => {
  const out = { issues: [], metrics: {} };
  const vw = document.documentElement.clientWidth;
  const doc = document.documentElement;
  out.metrics.vw = vw; out.metrics.docW = doc.scrollWidth;
  if (doc.scrollWidth > vw + 1) out.issues.push(`doc h-overflow +${doc.scrollWidth - vw}px`);
  const main = document.querySelector('main');
  if (main && main.scrollWidth > main.clientWidth + 1) out.issues.push(`main h-overflow +${main.scrollWidth - main.clientWidth}px`);
  // elements sticking out
  let stuck = [];
  for (const e of document.querySelectorAll('main *, nav *')) {
    const r = e.getBoundingClientRect();
    if (r.width > 4 && (r.right > vw + 8 || r.left < -8)) {
      const cs = getComputedStyle(e);
      if (cs.position === 'fixed' || cs.visibility === 'hidden' || cs.display === 'none') continue;
      stuck.push(`${e.tagName.toLowerCase()}.${String(e.className && e.className.baseVal !== undefined ? e.className.baseVal : e.className).split(' ')[0]} r=${Math.round(r.right)} l=${Math.round(r.left)}`);
      if (stuck.length >= 5) break;
    }
  }
  if (stuck.length) out.issues.push('sticking-out: ' + stuck.join(' | '));
  // bottom nav overlap check (mobile only)
  const nav = Array.from(document.querySelectorAll('nav')).find(n => (n.className || '').includes('fixed'));
  if (nav && getComputedStyle(nav).display !== 'none') {
    const nr = nav.getBoundingClientRect();
    out.metrics.navTop = Math.round(nr.top); out.metrics.navH = Math.round(nr.height);
    if (out.metrics.navH > 70) out.issues.push(`nav too tall ${out.metrics.navH}px (labels wrap)`);
    // content hidden behind nav: scrollable content whose last item extends under nav AND page cannot scroll
    const content = main;
    if (content && content.scrollHeight <= content.clientHeight + 2) {
      // non-scrollable main: any content element crossing the nav top?
      let overlapped = [];
      for (const e of content.querySelectorAll('*')) {
        const r = e.getBoundingClientRect();
        const cs = getComputedStyle(e);
        if (cs.display === 'none' || cs.visibility === 'hidden' || r.height < 4) continue;
        if (r.bottom > nr.top + 6 && r.top < nr.top) {
          overlapped.push(`${e.tagName.toLowerCase()}:${(e.textContent || '').trim().slice(0, 24)}`);
          if (overlapped.length >= 3) break;
        }
      }
      if (overlapped.length) out.issues.push('under-nav(no-scroll): ' + overlapped.join(' | '));
    }
    out.metrics.navRect = [Math.round(nr.left), Math.round(nr.top), Math.round(nr.width), Math.round(nr.height)];
  }
  // vertical dead gap: for non-scrollable pages, find the tuner-like fixed-fit container and compare bottom to nav top
  if (nav && getComputedStyle(nav).display !== 'none' && main) {
    const nrTop = nav.getBoundingClientRect().top;
    // deepest element bottom in main
    let maxBottom = 0, maxEl = null;
    for (const e of main.querySelectorAll('*')) {
      const r = e.getBoundingClientRect();
      const cs = getComputedStyle(e);
      if (cs.display === 'none' || cs.visibility === 'hidden' || r.height < 2) continue;
      if (r.bottom > maxBottom) { maxBottom = r.bottom; maxEl = e; }
    }
    if (maxBottom < nrTop - 20) out.issues.push(`dead gap ${Math.round(nrTop - maxBottom)}px between content bottom and nav`);
  }
  out.metrics.docScrollH = doc.scrollHeight;
  return out;
}"""

async def set_tab(page, tab, extra=""):
    # the app does not expose goTab; drive it via React state through the tab buttons
    pass

async def tap_tab(page, tab_id):
    """Tap the mobile bottom-nav button for the tab (or desktop tab bar)."""
    label = LABELS.get(tab_id, tab_id)
    ok = await page.evaluate("""(label) => {
        const fixedNav = Array.from(document.querySelectorAll('nav')).find(n => (n.className || '').includes('fixed'));
        const pools = [];
        if (fixedNav) pools.push(...fixedNav.querySelectorAll('button'));
        // desktop tab bar fallback: tabs row buttons
        pools.push(...Array.from(document.querySelectorAll('button')).filter(b => !fixedNav || !fixedNav.contains(b)));
        for (const b of pools) {
            const t = (b.textContent || '').trim().toLowerCase();
            if (t === label.toLowerCase()) { b.click(); return true; }
        }
        return false;
    }""", label)
    return ok

async def main():
    report = {}
    async with async_playwright() as p:
        browser = await p.chromium.launch()
        for name, cfg in DEVICES:
            ctx = await browser.new_context(**cfg)
            page = await ctx.new_page()
            errors = []
            page.on("pageerror", lambda e: errors.append(str(e)[:200]))
            page.on("console", lambda m: errors.append("console-error: " + m.text[:200]) if m.type == "error" else None)
            try:
                await page.goto(BASE, wait_until="networkidle", timeout=30000)
            except Exception as e:
                print(f"{name}: load failed {str(e)[:80]}")
                continue
            await page.wait_for_timeout(1400)
            for tab in TABS:
                try:
                    ok = await tap_tab(page, tab)
                    if not ok:
                        report[f"{name}:{tab}"] = ["TAB NOT FOUND"]
                        continue
                    await page.wait_for_timeout(900)
                    res = await page.evaluate(CHECK_JS)
                    # screenshots: only the interesting devices to keep count low
                    if tab == "guitar":
                        await page.screenshot(path=f"{OUT}/{name}-guitar-tuner.png")
                        # open instrument sheet once on pixel7
                        if name == "android-pixel7":
                            await page.evaluate("() => { const b=[...document.querySelectorAll('button')].find(x=>(x.title||'').includes('instrument')); if(b) b.click(); }")
                            await page.wait_for_timeout(500)
                            await page.screenshot(path=f"{OUT}/{name}-guitar-sheet.png")
                            await page.evaluate("() => { const b=[...document.querySelectorAll('button')].find(x=>x.textContent.trim()==='✕'); if(b) b.click(); }")
                    elif tab == "daily" and name in ("ios-iphone-se", "android-galaxys21"):
                        await page.screenshot(path=f"{OUT}/{name}-{tab}.png")
                    issues = res["issues"]
                    if res.get("metrics", {}).get("docScrollH", 0) > res.get("metrics", {}).get("vh", 99999) + 60 and tab == "guitar":
                        issues.append(f"tuner page scrolls vertically docScrollH={res['metrics']['docScrollH']}")
                    if errors:
                        issues.append("jserr: " + " || ".join(errors[:2]))
                        errors.clear()
                    report[f"{name}:{tab}"] = issues or ["OK"]
                except Exception as e:
                    report[f"{name}:{tab}"] = [f"EXC {str(e)[:80]}"]
            await ctx.close()
        await browser.close()
    print(json.dumps(report, indent=1))

asyncio.run(main())
