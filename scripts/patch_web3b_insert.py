#!/usr/bin/env python3
"""patch_web3 follow-up: the views JS block was defined but never inserted.
Extract it from patch_web3_views.py and insert before the NAV section."""
PATH = "/home/z/my-project/download/scriptura-web/index.html"
SCRIPT = "/home/z/my-project/scripts/patch_web3_views.py"

src = open(PATH).read()
if "function renderDaily" in src:
    print("already inserted")
    raise SystemExit

text = open(SCRIPT).read()
start = text.index("JS = r'''") + len("JS = r'''")
end = text.index("'''", start)
js = text[start:end]
assert "function renderDaily" in js and js.rstrip().endswith("*/"), "JS extraction failed"

anchor = "/* ══════════ NAV ══════════ */"
assert anchor in src, "NAV anchor missing"
src = src.replace(anchor, js + "\n" + anchor, 1)
open(PATH, "w").write(src)
print("views JS inserted,", len(js), "chars")
