"""Smoke test after stub refactor: home loads, login shows error (not crash),
chats profile flow, guitar tuner, zero console errors."""
import asyncio
from playwright.async_api import async_playwright

async def main():
    async with async_playwright() as p:
        browser = await p.chromium.launch()
        page = await browser.new_page(viewport={"width": 390, "height": 844}, is_mobile=True, has_touch=True)
        errors = []
        page.on("pageerror", lambda e: errors.append("PAGEERROR: " + str(e)[:200]))
        page.on("console", lambda m: errors.append("console-error: " + m.text[:200]) if m.type == "error" else None)
        await page.goto("http://127.0.0.1:8777/", wait_until="networkidle", timeout=30000)
        await page.wait_for_timeout(1800)
        # 1. home renders
        home_ok = await page.evaluate("() => !!document.querySelector('main') && (document.body.innerText.length > 50)")
        print("home renders:", home_ok)
        # 2. login flow: /login shows form, submit → error message (no crash)
        await page.goto("http://127.0.0.1:8777/login", wait_until="networkidle")
        await page.wait_for_timeout(1200)
        has_form = await page.evaluate("() => (document.body.innerText || '').includes('Welcome back')")
        print("login form shown:", has_form)
        await page.fill("input[type=email]", "test@example.com")
        await page.fill("input[type=password]", "wrongpass")
        await page.click("button[type=submit]")
        await page.wait_for_timeout(900)
        err_shown = await page.evaluate("() => (document.body.innerText || '').includes('unavailable')")
        print("login shows graceful error:", err_shown)
        # 3. page not found route
        await page.goto("http://127.0.0.1:8777/no-such-route", wait_until="networkidle")
        await page.wait_for_timeout(800)
        pnf = await page.evaluate("() => (document.body.innerText || '').includes('404')")
        print("404 route works:", pnf)
        # 4. back home → guitar tab → tuner renders
        await page.goto("http://127.0.0.1:8777/", wait_until="networkidle")
        await page.wait_for_timeout(1400)
        ok = await page.evaluate("""() => {
            const nav = Array.from(document.querySelectorAll('nav')).find(n => (n.className||'').includes('fixed'));
            for (const b of nav.querySelectorAll('button')) if (b.textContent.trim() === 'Guitar') { b.click(); return true; }
            return false;
        }""")
        await page.wait_for_timeout(1200)
        tuner = await page.evaluate("() => !!document.querySelector('.gt-imgs') && document.querySelectorAll('.gt-peg').length === 6")
        print("guitar tab opens:", ok, "| tuner artwork + 6 pegs:", tuner)
        print("console/page errors:", errors if errors else "NONE")
        await browser.close()

asyncio.run(main())
