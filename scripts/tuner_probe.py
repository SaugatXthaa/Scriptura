"""Precise DOM geometry probe for the guitar tuner tab on iOS/Android devices."""
import asyncio, json
from playwright.async_api import async_playwright

BASE = "http://127.0.0.1:8777/"

DEVICES = [
    ("iphone-se",  375, 667, "iPhone"),
    ("iphone14pro",393, 852, "iPhone"),
    ("pixel7",     412, 915, "Android"),
    ("galaxys21",  360, 800, "Android"),
    ("ipad-mini",  768, 1024, "iPad"),
    ("desktop",    1280, 800, "Desktop"),
]

PROBE = """() => {
  const r = (el) => { if (!el) return null; const b = el.getBoundingClientRect();
    return { x: Math.round(b.x), y: Math.round(b.y), w: Math.round(b.width), h: Math.round(b.height),
             top: Math.round(b.top), bottom: Math.round(b.bottom), left: Math.round(b.left), right: Math.round(b.right) }; };
  const out = {};
  const sticky = Array.from(document.querySelectorAll('div')).find(d => (d.className||'').includes('sticky') && (d.className||'').includes('z-30'));
  out.tabBar = r(sticky);
  // desktop tabs row
  const desktopTabs = document.querySelector('div.hidden');
  const main = document.querySelector('main');
  out.main = r(main);
  // guitar container (direct child of content area, has overflow-hidden)
  const container = Array.from(document.querySelectorAll('main div')).find(d => (d.getAttribute('style')||'').includes('background') && (d.className||'').includes('overflow-hidden'));
  out.tunerContainer = r(container);
  // TunerView root = child of container
  const root = container ? container.firstElementChild : null;
  out.tunerRoot = r(root);
  // gauge svg
  const svg = root ? root.querySelector('svg[viewBox="0 0 360 174"]') : null;
  out.gauge = r(svg);
  // stage: div with borderRadius 26
  const stage = root ? Array.from(root.querySelectorAll('div')).find(d => (d.getAttribute('style')||'').includes('borderRadius: 26') || (d.getAttribute('style')||'').includes('borderRadius:26')) : null;
  out.stage = r(stage);
  // imgsRef
  const imgs = root ? root.querySelector('.gt-imgs') : null;
  out.imgs = r(imgs);
  const baseImg = imgs ? imgs.querySelector('img') : null;
  out.baseImg = r(baseImg);
  if (baseImg) out.baseImgNatural = { nw: baseImg.naturalWidth, nh: baseImg.naturalHeight };
  // pegs
  const pegs = root ? Array.from(root.querySelectorAll('.gt-peg')).map(p => r(p)) : [];
  out.pegs = pegs;
  if (stage && pegs.length) {
    const sr = stage.getBoundingClientRect();
    out.pegsOutsideStage = pegs.filter(p => p.left < sr.left - 1 || p.right > sr.right + 1).length;
    out.pegsOutsideViewport = pegs.filter(p => p.left < -1 || p.right > window.innerWidth + 1).length;
  }
  // pill row: last flex child of root
  const pillRow = root ? Array.from(root.children).find(c => (c.textContent||'').includes('MANUAL')) : null;  out.pillRow = r(pillRow);
  // bottom nav
  const nav = Array.from(document.querySelectorAll('nav')).find(n => (n.className||'').includes('fixed'));
  out.bottomNav = r(nav);
  out.navHidden = nav ? getComputedStyle(nav).display === 'none' : 'no-nav';
  // doc scroll state
  out.docScrollH = document.documentElement.scrollHeight;
  out.winH = window.innerHeight;
  out.scrollable = document.documentElement.scrollHeight > window.innerHeight + 1;
  out.scrollY = Math.round(window.scrollY);
  // safe area padding
  out.safeArea = getComputedStyle(document.documentElement).getPropertyValue('--sat') || 'n/a';
  // truncation check on nav labels
  if (nav && getComputedStyle(nav).display !== 'none') {
    out.clippedLabels = Array.from(nav.querySelectorAll('button')).filter(b => b.scrollWidth > b.clientWidth + 1).map(b => b.textContent.trim()).slice(0, 8);
    out.navLabelW = Array.from(nav.querySelectorAll('button')).map(b => ({ t: b.textContent.trim(), sw: b.scrollWidth, cw: b.clientWidth }));
  }
  return out;
}"""

async def main():
    async with async_playwright() as p:
        browser = await p.chromium.launch()
        for name, w, h, ua_kind in DEVICES:
            ua = {
              "iPhone": "Mozilla/5.0 (iPhone; CPU iPhone OS 17_0 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.0 Mobile/15E148 Safari/604.1",
              "Android": "Mozilla/5.0 (Linux; Android 14; Pixel 7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36",
              "iPad": "Mozilla/5.0 (iPad; CPU OS 17_0 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/17.0 Mobile/15E148 Safari/604.1",
              "Desktop": None,
            }[ua_kind]
            ctx = await browser.new_context(viewport={"width": w, "height": h}, is_mobile=ua_kind != "Desktop",
                                            has_touch=ua_kind != "Desktop", user_agent=ua)
            page = await ctx.new_page()
            await page.goto(BASE, wait_until="networkidle", timeout=30000)
            await page.wait_for_timeout(1200)
            # go to guitar tab
            ok = await page.evaluate("""() => {
                const nav = Array.from(document.querySelectorAll('nav')).find(n => (n.className||'').includes('fixed'));
                const pools = nav ? [Array.from(nav.querySelectorAll('button')), Array.from(document.querySelectorAll('button')).filter(b => !nav.contains(b))] : [Array.from(document.querySelectorAll('button'))];
                for (const pool of pools) for (const b of pool) if ((b.textContent||'').trim() === 'Guitar') { b.click(); return true; }
                return false;
            }""")
            await page.wait_for_timeout(1200)
            data = await page.evaluate(PROBE)
            print(f"===== {name} ({w}x{h}) tab-click={ok} =====")
            print(json.dumps(data))
            await ctx.close()
        await browser.close()

asyncio.run(main())
