#!/usr/bin/env python3
"""Generate balanced push-group manifests for the Scriptura GitHub push.

Excludes: binaries (png/webp/zip/jpg/pyc), scripts/npiulb.txt (10.5MB),
and the dedicated big files pushed separately.
Writes scripts/push_group_{a,b,c,d}.txt lists + sizes.
"""
import os
import subprocess

ROOT = "/home/z/my-project"
os.chdir(ROOT)

tracked = subprocess.run(["git", "ls-files"], capture_output=True, text=True).stdout.split()

BIG = {
    "scripts/npiulb.txt",
    "download/scriptura-web/index.html",
    "download/scriptura-mobile/index.html",
    "work/scriptura/package-lock.json",
    "scripts/headstock_assets.js",
}

def is_text(path):
    if path.endswith((".png", ".webp", ".zip", ".jpg", ".jpeg", ".gif", ".pyc", ".ico")):
        return False
    if path in BIG:
        return False
    return True

def size(path):
    return os.path.getsize(os.path.join(ROOT, path))

def is_app(path):
    return path.startswith("work/scriptura/")

def is_misc(path):
    return not is_app(path)

normal = [p for p in tracked if is_text(p)]
misc = sorted([p for p in normal if is_misc(p)])
app = sorted([p for p in normal if is_app(p)])

print(f"misc files: {len(misc)}, total {sum(size(p) for p in misc)} bytes")
print(f"app files:  {len(app)}, total {sum(size(p) for p in app)} bytes")

groups = {"a": misc}
# Balance app files into 3 groups ~equal bytes (greedy by size desc)
app_sorted = sorted(app, key=size, reverse=True)
app_sizes = [size(p) for p in app_sorted]
per = sum(app_sizes) / 3.0
cur, cur_sum = [], 0
names = ["b", "c", "d"]
gi = 0
for p, s in zip(app_sorted, app_sizes):
    if cur_sum + s > per and gi < 2:
        groups[names[gi]] = cur
        cur, cur_sum = [], 0
        gi += 1
    cur.append(p)
    cur_sum += s
groups[names[gi]] = cur

for name, files in groups.items():
    total = sum(size(p) for p in files)
    with open(f"scripts/push_group_{name}.txt", "w") as f:
        f.write("\n".join(files) + "\n")
    print(f"group {name}: {len(files)} files, {total} bytes -> scripts/push_group_{name}.txt")
