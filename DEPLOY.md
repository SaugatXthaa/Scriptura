# Deploying Scriptura on Render

The app lives in `work/scriptura/` (Vite + React). It builds to static files —
there is **no Node server**, so deploy it as a **Static Site**, not a Web
Service. Never use `npm start` (there is no `start` script; the repo root also
has no `package.json`, which is what caused the
`ENOENT /opt/render/project/src/package.json` status 254 error).

## Option A — Blueprint (one click)

1. Push this repo to GitHub (done: `SaugatXthaa/Scriptura`).
2. Render Dashboard → **New + → Blueprint** → select `SaugatXthaa/Scriptura`.
3. Render reads the root `render.yaml` and creates the static site
   `scriptura` with the right root directory, build command, publish
   directory, SPA rewrite and caching. Click **Apply**.
4. First build runs `npm ci && npm run build` (~2–3 min) and publishes
   `work/scriptura/dist` on **https://scriptura-app-d6dd.onrender.com**.

## Option B — Manual (same settings)

Render Dashboard → **New + → Static Site** → connect the repo:

| Setting | Value |
| --- | --- |
| Root Directory | `work/scriptura` |
| Build Command | `npm ci --no-audit --no-fund && npm run build` |
| Publish Directory | `dist` |
| Environment variable | `NODE_VERSION` = `24.22.3` |

Then **Rewrites** (or Settings → Routes): add a Rewrite with
source `/*` and destination `/index.html` so client-side routes work.
Delete the old broken **Web Service**.

## Why these settings (verified)

- `npm ci && npm run build` was run locally with Node 24.22.3: exit 0,
  produces `dist/` (index.html + hashed assets + icons + manifest + sw.js).
- The built site was served and loaded in a headless browser: correct title,
  full UI renders, zero console errors; SPA routes return HTTP 200.
- The committed `package-lock.json` is in sync with `package.json`, so
  `npm ci` works on Render.
- Render docs: `staticPublishPath` is relative to `rootDir`; rewrite rules
  never shadow real files; `NODE_VERSION` applies to static sites.

## Notes

- The tuner microphone and service-worker notifications need HTTPS — Render
  static sites are served over HTTPS automatically.
- Bible text streams live from bible.helloao.org / bible-api.com; Friends /
  Chats run on the bundled demo backend (`base44Client.js` stub), so no
  backend keys are needed.
- If you prefer a zero-build deploy, `download/scriptura-web/` contains the
  whole app as one static `index.html` with its own `render.yaml`.
