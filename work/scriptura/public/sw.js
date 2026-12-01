/* Scriptura service worker — self-hosted notifications.
 *
 * No platform (Base44) dependence: the app registers this worker itself.
 *  - push:              shows a notification for an incoming push payload
 *                       (usable the moment any push service is wired up)
 *  - message:           app code can trigger a notification through the worker
 *                       ("show-notification"), which also works while the app
 *                       is backgrounded on Android / installed PWA builds
 *  - notificationclick: focuses an open window or opens the app at data.url
 *
 * Note: on wrapped iOS/Android WebViews, notifications additionally require
 * the wrapper to allow web notifications and the OS to grant them.
 */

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

self.addEventListener("install", () => {
  self.skipWaiting();
});

self.addEventListener("activate", (event) => {
  event.waitUntil(self.clients.claim());
});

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
