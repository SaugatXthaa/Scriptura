/* Scriptura service worker — offline-first app shell + self-hosted notifications.
 *
 * No platform (Base44) dependence: the app registers this worker itself.
 *  - install:            precaches the app shell (navigation entry; hashed
 *                        assets are picked up by the runtime caches below)
 *  - fetch:              cache-first for same-origin static assets (js/css/
 *                        images/fonts/data), stale-while-revalidate for page
 *                        navigations, network-first-with-cache-fallback for
 *                        Bible/song APIs so every chapter or song once viewed
 *                        stays readable offline
 *  - NOT cached:         /api/* (auth, chats, calls) and non-GET requests —
 *                        calling & messaging need the network and never serve
 *                        stale responses
 *  - push:               shows a notification for an incoming push payload
 *  - message:            app code can trigger a notification through the worker
 *                        ("show-notification"), which also works while the app
 *                        is backgrounded on Android / installed PWA builds
 *  - notificationclick:  focuses an open window or opens the app at data.url
 *
 * Note: on wrapped iOS/Android WebViews, notifications additionally require
 * the wrapper to allow web notifications and the OS to grant them.
 */

const VERSION = "v3-offline";
const SHELL_CACHE = `scriptura-shell-${VERSION}`;
const ASSET_CACHE = `scriptura-assets-${VERSION}`;
const DATA_CACHE = `scriptura-data-${VERSION}`;

const ICON = "/icons/icon-192.png";
const BADGE = "/icons/icon-192.png";

function safeParse(text) {
  try {
    const v = JSON.parse(text);
    return typeof v === "object" && v ? v : { body: String(v ?? "") };
  } catch {
    return { body: String(text ?? "") };
  }
}

async function showFromPayload(payload) {
  const data = typeof payload === "string" ? safeParse(payload) : payload || {};
  await self.registration.showNotification(data.title || "Scriptura", {
    body: data.body || "",
    icon: data.icon || ICON,
    badge: BADGE,
    tag: data.tag || undefined,
    renotify: Boolean(data.tag) || undefined,
    data: { url: data.url || "/" },
  });
}

/* ── offline strategies ──────────────────────────────────────────────── */

// Never intercepted: platform auth, chats, calls (anything under /api/).
function isNetworkOnly(url) {
  return (
    url.pathname.startsWith("/api/") ||
    (url.origin !== self.location.origin && url.pathname.includes("/api/"))
  );
}

// Third-party read APIs (Bible text, translations, song data mirrors) —
// network first so content is fresh, but every successful GET lands in the
// cache and is served from it when the device is offline.
function isRemoteDataApi(url) {
  return (
    url.origin !== self.location.origin &&
    /bible\.helloao\.org|bible-api\.com|raw\.githubusercontent\.com/.test(url.hostname)
  );
}

async function cacheFirst(request) {
  const cache = await caches.open(ASSET_CACHE);
  const hit = await cache.match(request);
  if (hit) return hit;
  try {
    const res = await fetch(request);
    if (res && res.ok) cache.put(request, res.clone());
    return res;
  } catch (err) {
    return hit || Response.error();
  }
}

async function staleWhileRevalidate(request) {
  const cache = await caches.open(SHELL_CACHE);
  const hit = await cache.match(request);
  const network = fetch(request)
    .then((res) => {
      if (res && res.ok) cache.put(request, res.clone());
      return res;
    })
    .catch(() => null);
  return hit || (await network) || (await caches.match("/")) || Response.error();
}

async function networkFirstData(request) {
  const cache = await caches.open(DATA_CACHE);
  try {
    const res = await fetch(request);
    if (res && res.ok) cache.put(request, res.clone());
    return res;
  } catch (err) {
    return (await cache.match(request)) || Response.error();
  }
}

/* ── lifecycle ───────────────────────────────────────────────────────── */

self.addEventListener("install", (event) => {
  event.waitUntil(
    caches
      .open(SHELL_CACHE)
      .then((cache) => Promise.allSettled([
        cache.add("/"),
        cache.add("/index.html"),
        cache.add("/manifest.webmanifest"),
        cache.add(ICON),
      ]))
      .then(() => self.skipWaiting())
  );
});

self.addEventListener("activate", (event) => {
  event.waitUntil(
    caches
      .keys()
      .then((keys) =>
        Promise.all(
          keys
            .filter((k) => ![SHELL_CACHE, ASSET_CACHE, DATA_CACHE].includes(k))
            .map((k) => caches.delete(k))
        )
      )
      .then(() => self.clients.claim())
  );
});

self.addEventListener("fetch", (event) => {
  const req = event.request;
  if (req.method !== "GET") return; // POSTs (auth, chat, calls) pass through untouched
  let url;
  try { url = new URL(req.url); } catch { return; }
  if (isNetworkOnly(url)) return;

  let strategy;
  if (req.mode === "navigate") strategy = staleWhileRevalidate(req);
  else if (isRemoteDataApi(url)) strategy = networkFirstData(req);
  else if (url.origin === self.location.origin) strategy = cacheFirst(req);
  else if (/fonts\.gstatic\.com|fonts\.googleapis\.com/.test(url.hostname)) strategy = networkFirstData(req);
  else return; // other third parties (CDN images etc.) pass through

  event.respondWith(strategy);
});

/* ── notifications ───────────────────────────────────────────────────── */

self.addEventListener("push", (event) => {
  event.waitUntil(showFromPayload(event.data ? event.data.text() : {}));
});

self.addEventListener("notificationclick", (event) => {
  event.notification.close();
  const url = (event.notification.data && event.notification.data.url) || "/";
  event.waitUntil(
    (async () => {
      const all = await self.clients.matchAll({ type: "window", includeUncontrolled: true });
      for (const client of all) {
        if (client.url.startsWith(self.location.origin)) {
          await client.focus();
          if (url !== "/" && "navigate" in client) {
            try { await client.navigate(url); } catch { /* keep current view */ }
          }
          return;
        }
      }
      return self.clients.openWindow(url);
    })()
  );
});

self.addEventListener("message", (event) => {
  const msg = event.data || {};
  if (msg.type === "show-notification") {
    event.waitUntil(showFromPayload(msg));
  }
});
