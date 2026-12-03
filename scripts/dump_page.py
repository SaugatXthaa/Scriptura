"""Dump page state: what is actually rendered?"""
import asyncio
from playwright.async_api import async_playwright

async def main():
    async with async_playwright() as p:
        browser = await p.chromium.launch()
        page = await browser.new_page(viewport={"width": 390, "height": 844}, is_mobile=True, has_touch=True)
        msgs = []
        page.on("console", lambda m: msgs.append(f"{m.type}: {m.text[:150]}"))
        page.on("pageerror", lambda e: msgs.append(f"PAGEERROR: {str(e)[:300]}"))
        await page.goto("http://127.0.0.1:8777/index.html", wait_until="networkidle", timeout=30000)
        await page.wait_for_timeout(2500)
        info = await page.evaluate("""() => ({
            url: location.href,
            title: document.title,
            bodyText: (document.body.innerText || '').slice(0, 400),
            mainExists: !!document.querySelector('main'),
            navCount: document.querySelectorAll('nav').length,
            rootHTML: (document.getElementById('root') || document.body).innerHTML.slice(0, 300),
        })""")
        for k, v in info.items():
            print(f"{k}: {v}")
        print("--- console ---")
        for m in msgs[:20]:
            print(m)
        await browser.close()

asyncio.run(main())
