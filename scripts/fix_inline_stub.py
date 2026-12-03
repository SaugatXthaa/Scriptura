"""Replace the long inline DB fallback (line 1) in all views with the shared
complete stub from base44Client.js. Keeps platform behaviour unchanged:
__B44_DB__ still wins when present."""
import re, pathlib

ROOT = pathlib.Path("/home/z/my-project/work/scriptura")
FILES = [
    "AccountSection.jsx", "AuthContext.jsx", "BibleStudyScheduler.jsx",
    "ForgotPassword.jsx", "Header.jsx", "Home.jsx", "Login.jsx",
    "OAuthConsent.jsx", "PageNotFound.jsx", "PrayerListTab.jsx",
    "Register.jsx", "ResetPassword.jsx", "authMfa.js", "authMfaFlow.js",
    "friends.js",
]

NEW = """import { db as base44Stub } from "@/lib/base44Client";

const db = globalThis.__B44_DB__ || base44Stub;"""

changed = []
for name in FILES:
    p = ROOT / name
    lines = p.read_text().splitlines(keepends=True)
    if lines and lines[0].startswith("const db = globalThis.__B44_DB__"):
        rest = "".join(lines[1:])
        p.write_text(NEW + "\n" + rest)
        changed.append(name)
    else:
        print(f"NO MATCH: {name}")

print(f"updated {len(changed)}/{len(FILES)}")
