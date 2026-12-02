#!/usr/bin/env python3
"""Inject engine + UI into index.html, replacing the demo renderChats/renderFriends."""
import re, subprocess, sys

PATH = "/home/z/my-project/download/scriptura-web/index.html"
html = open(PATH, encoding="utf-8").read()
engine = open("/home/z/my-project/scripts/msg_engine.js", encoding="utf-8").read()
ui = open("/home/z/my-project/scripts/msg_ui.js", encoding="utf-8").read()

def span_replace(html, start_marker, end_marker, new_text, label):
    i = html.find(start_marker)
    assert i >= 0, f"FAIL [{label}]: start missing"
    j = html.find(end_marker, i + len(start_marker))
    assert j > i, f"FAIL [{label}]: end missing"
    html = html[:i] + new_text + html[j:]
    print("ok:", label)
    return html

if "const MSG = {" not in html:
    marker = "/* ══════════ SETTINGS VIEW ══════════ */"
    i = html.find(marker)
    assert i >= 0, "FAIL: marker missing"
    html = html[:i] + engine + "\n" + ui + "\n" + html[i:]
    print("ok: engine+ui inject")
else:
    print("skip: engine already present")

open(PATH, "w", encoding="utf-8").write(html)
print(f"Part B patched: {len(html):,} chars")

s = re.findall(r"<script>(.*?)</script>", html, re.S)[0]
open("/tmp/chk_web5.js", "w", encoding="utf-8").write(s)
r = subprocess.run(["node", "--check", "/tmp/chk_web5.js"], capture_output=True, text=True)
print("JS syntax:", "OK" if r.returncode == 0 else r.stderr[:800])
if r.returncode:
    sys.exit(1)
