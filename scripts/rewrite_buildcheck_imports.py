"""Rewrite '@/...' imports to real flat-file paths in the throwaway build copy.
Strips known virtual directory prefixes until an existing file is found."""
import os, re, sys

root = sys.argv[1] if len(sys.argv) > 1 else "/tmp/buildcheck"
VIRTUAL = {"components", "lib", "hooks", "pages", "integrations", "entities", "src"}
EXTS = ["", ".jsx", ".js", ".ts", ".css", "/index.jsx", "/index.js", "/index.ts"]

def resolve(spec):
    parts = [p for p in spec.split("/") if p and p != "@"]
    # Try suffixes from longest to shortest: "@/components/bible/Header" ->
    # "components/bible/Header", then "bible/Header", then "Header".
    for i in range(len(parts)):
        candidate = "/".join(parts[i:])
        for ext in EXTS:
            path = os.path.join(root, candidate + ext)
            if os.path.isfile(path):
                return "./" + candidate + ext
    return None

changed = 0
unresolved = []
for dirpath, dirs, files in os.walk(root):
    if "node_modules" in dirpath or "dist" in dirpath:
        continue
    for fn in files:
        if not fn.endswith((".jsx", ".js", ".ts", ".html")):
            continue
        p = os.path.join(dirpath, fn)
        src = open(p, encoding="utf-8").read()
        def repl(m):
            global changed
            spec = m.group(2)
            r = resolve(spec)
            if r is None:
                unresolved.append((fn, spec))
                return m.group(0)
            changed += 1
            return f'{m.group(1)}{r}{m.group(3)}'
        new = re.sub(r'(from\s*["\']|import\s*["\']|import\(["\'])(@/[^"\']+)(["\'])', repl, src)
        if new != src:
            open(p, "w", encoding="utf-8").write(new)

print("rewritten imports:", changed)
print("unresolved:", unresolved if unresolved else "NONE")
