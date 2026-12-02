// Scriptura messenger engine — free peer-to-peer chat over PeerJS/WebRTC.
//
// Everything runs without any backend: profile, friends, friend requests,
// text/emoji/sticker messages, photos, videos, audio notes and arbitrary files
// travel directly between the two browsers through a DataConnection. The free
// public PeerJS cloud is used only for signaling (and our OpenRelay TURN
// fallback carries media when direct P2P is blocked — same setup as calling).
//
// One shared Peer instance serves BOTH chat and calls (CallCenter dials through
// getSharedPeer()), so a device is reachable under a single id:
//   peer id = "scriptura-u-<username>"   ("-k<hash>" suffix if the name is taken)
//
// Wire protocol (DataConnection messages):
//   {t:'hi',  p}                  introduced on every open connection
//   {t:'req', p}                  friend request
//   {t:'ack', p}                  request accepted
//   {t:'nak'}                     request declined
//   {t:'ping'} / {t:'pong'}       presence heartbeat
//   {t:'msg', mid, text, ts}      chat text (emojis included)
//   {t:'stk', mid, s, ts}         sticker index
//   {t:'f-meta', mid, name, mime, size, kind, ts}   file header
//   {t:'f-data', mid, buf}        ArrayBuffer chunk (256 KB)
//   {t:'f-end', mid}              file complete
import { loadPeerJS, getPeerOptions } from "@/lib/peerCall";
import { AVATAR_EMOJIS, AVATAR_COLORS } from "@/lib/stickers";

const LS = {
  profile: "sc_profile",
  friends: "sc_friends",
  reqIn: "sc_req_in",
  chat: (u) => `sc_chat_${u}`,
  unread: (u) => `sc_unread_${u}`,
};

const CHUNK = 256 * 1024;              // 256 KB file chunks
const MAX_FILE = 30 * 1024 * 1024;     // 30 MB cap per file
const MAX_HISTORY = 300;               // messages kept per friend
const HB_MS = 20000;                   // heartbeat interval
const SWEEP_MS = 45000;                // reconnect sweep for offline friends

// ── tiny event emitter ────────────────────────────────────────────────────────
const listeners = {};
function emit(ev, data) {
  (listeners[ev] || []).forEach((fn) => {
    try { fn(data); } catch (e) { console.warn("chat listener", e); }
  });
}
export function onChat(ev, fn) {
  (listeners[ev] = listeners[ev] || []).push(fn);
  return () => {
    listeners[ev] = (listeners[ev] || []).filter((f) => f !== fn);
  };
}

// ── localStorage helpers (survive private-mode failures) ──────────────────────
const lsGet = (k, fb) => { try { return JSON.parse(localStorage.getItem(k)) ?? fb; } catch { return fb; } };
const lsSet = (k, v) => { try { localStorage.setItem(k, JSON.stringify(v)); } catch { /* quota */ } };

// ── IndexedDB media store (blobs for sent/received files) ─────────────────────
let dbPromise = null;
function idb() {
  if (dbPromise) return dbPromise;
  dbPromise = new Promise((resolve, reject) => {
    const req = indexedDB.open("scriptura_chat_media", 1);
    req.onupgradeneeded = () => req.result.createObjectStore("m");
    req.onsuccess = () => resolve(req.result);
    req.onerror = () => reject(req.error);
  });
  return dbPromise;
}
async function mediaPut(mid, blob) {
  try {
    const db = await idb();
    await new Promise((res, rej) => {
      const tx = db.transaction("m", "readwrite");
      tx.objectStore("m").put(blob, mid);
      tx.oncomplete = res; tx.onerror = () => rej(tx.error);
    });
  } catch { /* store unavailable — message keeps metadata only */ }
}
export async function mediaGet(mid) {
  try {
    const db = await idb();
    return await new Promise((res) => {
      const rq = db.transaction("m").objectStore("m").get(mid);
      rq.onsuccess = () => res(rq.result || null);
      rq.onerror = () => res(null);
    });
  } catch { return null; }
}

const urlCache = new Map();
export async function mediaURL(mid) {
  if (urlCache.has(mid)) return urlCache.get(mid);
  const blob = await mediaGet(mid);
  if (!blob) return null;
  const url = URL.createObjectURL(blob);
  urlCache.set(mid, url);
  return url;
}

// ── state ─────────────────────────────────────────────────────────────────────
let profile = null;                  // {u, n, e, c, s}
let peer = null;                     // shared PeerJS instance
let ready = false;
const conns = new Map();             // username -> DataConnection
const online = new Set();            // usernames with an open connection
const friends = lsGet(LS.friends, []);
let reqIn = lsGet(LS.reqIn, []);
const hbTimer = null;
let sweepTimer = null;
const pendingFiles = new Map();      // mid -> {meta, parts, got}

export function getProfile() { return profile; }
export function getFriends() { return friends; }
export function getRequests() { return reqIn; }
export function isOnline(u) { return online.has(u); }
export function getSharedPeer() { return (ready && peer && !peer.destroyed) ? peer : null; }

function saveFriends() { lsSet(LS.friends, friends); emit("friends", friends); }

// ── profile ───────────────────────────────────────────────────────────────────
const sanitizeUsername = (s) =>
  String(s || "").toLowerCase().replace(/[^a-z0-9_]/g, "").slice(0, 20);

// Resolve the local profile from the signed-in user (or previous local state).
// Returns the profile; `needsUsername` marks accounts that never picked a handle.
export function ensureProfile(currentUser) {
  const stored = lsGet(LS.profile, null);
  if (stored?.u) {
    profile = stored;
    if (currentUser && !stored.uid) {
      profile.uid = currentUser.id || null;
      profile.n = currentUser.full_name || stored.n;
      lsSet(LS.profile, profile);
    }
    return profile;
  }
  const email = currentUser?.email || "";
  const u = sanitizeUsername(email.split("@")[0] || currentUser?.full_name || "");
  profile = {
    u: u && u.length >= 3 ? u : "",
    n: currentUser?.full_name || (email ? email.split("@")[0] : ""),
    e: 0, c: 0, s: "",
    uid: currentUser?.id || null,
    needsUsername: !(u && u.length >= 3),
  };
  if (profile.u) lsSet(LS.profile, profile);
  return profile;
}

export function saveProfile(patch) {
  const prev = lsGet(LS.profile, {});
  profile = { ...prev, ...patch, needsUsername: false };
  if (patch.u) profile.u = sanitizeUsername(patch.u);
  lsSet(LS.profile, profile);
  // re-announce ourselves to everyone we can reach
  conns.forEach((c) => safeSend(c, { t: "hi", p: publicProfile() }));
  emit("profile", profile);
  // username changed → rebind identity
  if (patch.u && patch.u !== prev.u) startPeer();
  return profile;
}

function publicProfile() {
  return profile ? { u: profile.u, n: profile.n || profile.u, e: profile.e, c: profile.c, s: profile.s || "" } : null;
}

// ── history & unread ──────────────────────────────────────────────────────────
export function getMessages(u) { return lsGet(LS.chat(u), []); }

function pushMessage(u, msg, { outgoing = false } = {}) {
  const list = getMessages(u);
  if (list.some((m) => m.mid === msg.mid)) return false;
  list.push(msg);
  if (list.length > MAX_HISTORY) list.splice(0, list.length - MAX_HISTORY);
  lsSet(LS.chat(u), list);
  if (!outgoing) {
    const n = (lsGet(LS.unread(u), 0) || 0) + 1;
    lsSet(LS.unread(u), n);
    emit("unread", { u, n });
  }
  emit("message", { u, msg, outgoing });
  return true;
}

export function markRead(u) {
  lsSet(LS.unread(u), 0);
  emit("unread", { u, n: 0 });
}
export function unreadCount(u) { return lsGet(LS.unread(u), 0) || 0; }

export function totalUnread() {
  return friends.reduce((a, f) => a + unreadCount(f.u), 0);
}

export function clearHistory(u) {
  lsSet(LS.chat(u), []);
  lsSet(LS.unread(u), 0);
  emit("message", { u, msg: null, outgoing: true });
}

export function removeFriend(u) {
  const i = friends.findIndex((f) => f.u === u);
  if (i >= 0) { friends.splice(i, 1); saveFriends(); }
  const c = conns.get(u);
  if (c) { try { c.close(); } catch { /* closed */ } conns.delete(u); }
  online.delete(u);
  emit("presence", { u, on: false });
}

// ── connection plumbing ───────────────────────────────────────────────────────
function safeSend(conn, obj) {
  try { conn.send(obj); return true; } catch { return false; }
}

function wireConn(conn) {
  conn.on("data", (d) => handleData(conn, d));
  conn.on("open", () => {
    const u = conn._peerU;
    conns.set(u, conn);
    if (!online.has(u)) {
      online.add(u);
      emit("presence", { u, on: true });
    }
    safeSend(conn, { t: "hi", p: publicProfile() });
  });
  conn.on("close", () => {
    const u = conn._peerU;
    if (conns.get(u) === conn) conns.delete(u);
    if (online.has(u)) {
      online.delete(u);
      emit("presence", { u, on: false });
    }
    setTimeout(() => { if (profile) connectFriend(u); }, 8000);
  });
  conn.on("error", () => { /* close handler does the cleanup */ });
}

function handleData(conn, d) {
  if (!d || typeof d !== "object" || !d.t) return;
  const u = conn._peerU;
  switch (d.t) {
    case "hi": {
      if (d.p?.u && u !== d.p.u) conn._peerU = d.p.u;
      updateFriendCard(d.p);
      break;
    }
    case "req": {
      if (!d.p?.u) break;
      updateFriendCard(d.p);
      if (!reqIn.some((r) => r.u === d.p.u)) {
        reqIn = [...reqIn, d.p];
        lsSet(LS.reqIn, reqIn);
        emit("req", d.p);
      }
      break;
    }
    case "ack": {
      updateFriendCard(d.p);
      addFriend(d.p);
      break;
    }
    case "nak": {
      emit("req-declined", { u });
      break;
    }
    case "ping": safeSend(conn, { t: "pong" }); break;
    case "pong": break;
    case "msg": pushMessage(u, { mid: d.mid, kind: "text", text: d.text, ts: d.ts || Date.now() }); break;
    case "stk": pushMessage(u, { mid: d.mid, kind: "sticker", s: d.s, ts: d.ts || Date.now() }); break;
    case "f-meta": {
      pendingFiles.set(d.mid, { meta: d, parts: [], got: 0 });
      break;
    }
    case "f-data": {
      const pf = pendingFiles.get(d.mid);
      if (!pf) break;
      pf.parts.push(d.buf);
      pf.got += d.buf?.byteLength || 0;
      emit("progress", { u, mid: d.mid, got: pf.got, size: pf.meta.size });
      break;
    }
    case "f-end": {
      const pf = pendingFiles.get(d.mid);
      if (!pf) break;
      pendingFiles.delete(d.mid);
      const blob = new Blob(pf.parts, { type: pf.meta.mime || "application/octet-stream" });
      mediaPut(d.mid, blob);
      pushMessage(u, {
        mid: d.mid, kind: pf.meta.kind || "file", name: pf.meta.name,
        mime: pf.meta.mime, size: pf.meta.size, ts: pf.meta.ts || Date.now(),
      });
      break;
    }
    default: break;
  }
}

function updateFriendCard(p) {
  if (!p?.u) return;
  const f = friends.find((x) => x.u === p.u);
  if (f && (f.n !== p.n || f.e !== p.e || f.c !== p.c || f.s !== p.s)) {
    Object.assign(f, { n: p.n, e: p.e, c: p.c, s: p.s });
    saveFriends();
  }
}

function addFriend(p) {
  if (!p?.u) return;
  if (!friends.some((f) => f.u === p.u)) {
    friends.push({ u: p.u, n: p.n || p.u, e: p.e ?? 0, c: p.c ?? 0, s: p.s || "" });
    saveFriends();
  }
  reqIn = reqIn.filter((r) => r.u !== p.u);
  lsSet(LS.reqIn, reqIn);
  emit("friends", friends);
  connectFriend(p.u);
}

// ── peer lifecycle ────────────────────────────────────────────────────────────
async function startPeer() {
  if (!profile?.u) return;
  try {
    const Peer = await loadPeerJS();
    if (peer && !peer.destroyed) { try { peer.destroy(); } catch { /* old socket */ } }
    ready = false;
    peer = new Peer(peerIdFor(profile.u), getPeerOptions());

    peer.on("open", () => {
      ready = true;
      emit("ready", profile);
      friends.forEach((f) => connectFriend(f.u));
      if (!sweepTimer) {
        sweepTimer = setInterval(() => {
          friends.forEach((f) => { if (!conns.has(f.u)) connectFriend(f.u); });
        }, SWEEP_MS);
      }
    });

    // Any inbound connection: label it with the remote username and wire it.
    peer.on("connection", (conn) => {
      conn._peerU = conn._peerU || null;
      conn.on("open", () => { /* 'hi' names the peer */ });
      wireConn(conn);
    });

    peer.on("error", (err) => {
      if (err?.type === "unavailable-id") {
        // Username registered elsewhere (other device/tab) — rebind with a
        // stable suffix so this device still gets its own inbox.
        const suffix = shortHash(profile.u + "|" + (profile.uid || ""));
        profile.u = `${profile.u}`.slice(0, 16) + `-k${suffix}`;
        lsSet(LS.profile, profile);
        emit("profile", profile);
        startPeer();
      } else if (err?.type !== "peer-unavailable") {
        emit("error", err?.type || "peer-error");
      }
    });

    peer.on("disconnected", () => { try { peer.reconnect(); } catch { /* retrying */ } });
  } catch (err) {
    emit("error", err?.message || "chat init failed");
  }
}

export function peerIdFor(u) { return `scriptura-u-${u}`; }
function shortHash(s) {
  let h = 5381;
  for (let i = 0; i < s.length; i++) h = ((h << 5) + h + s.charCodeAt(i)) >>> 0;
  return (h % 46656).toString(36).padStart(3, "0");
}

// ── outbound actions ──────────────────────────────────────────────────────────
function connFor(u) { return conns.get(u) || null; }

export function connectFriend(u) {
  if (!ready || !peer || peer.destroyed || conns.has(u) || !profile) return;
  let conn;
  try { conn = peer.connect(peerIdFor(u), { reliable: true }); }
  catch { return; }
  conn._peerU = u;
  wireConn(conn);
  // surface "not online" once per attempt
  const onErr = (err) => {
    if (err?.type === "peer-unavailable") emit("offline-peer", { u });
  };
  peer.once ? peer.once("error", onErr) : peer.on("error", onErr);
  setTimeout(() => { try { peer.off("error", onErr); } catch { /* noop */ } }, 6000);
}

// Send a friend request by exact username (they must be online to receive it).
export async function sendFriendRequest(u) {
  const clean = sanitizeUsername(u);
  if (!clean || clean.length < 3) return { ok: false, err: "bad-name" };
  if (clean === profile?.u) return { ok: false, err: "self" };
  if (friends.some((f) => f.u === clean)) return { ok: false, err: "already" };
  if (!ready) return { ok: false, err: "not-ready" };
  return await new Promise((resolve) => {
    const PeerCtor = peer.constructor;
    const tmp = new PeerCtor(undefined, getPeerOptions());
    const done = (res) => { try { tmp.destroy(); } catch { /* done */ } resolve(res); };
    const timer = setTimeout(() => done({ ok: false, err: "timeout" }), 12000);
    tmp.on("open", () => {
      const conn = tmp.connect(peerIdFor(clean), { reliable: true });
      const failT = setTimeout(() => { clearTimeout(timer); done({ ok: false, err: "offline" }); }, 9000);
      conn.on("open", () => {
        clearTimeout(failT); clearTimeout(timer);
        safeSend(conn, { t: "req", p: publicProfile() });
        setTimeout(() => done({ ok: true }), 600);
      });
      conn.on("error", () => { clearTimeout(failT); clearTimeout(timer); done({ ok: false, err: "offline" }); });
    });
    tmp.on("error", (err) => {
      clearTimeout(timer);
      done({ ok: false, err: err?.type === "peer-unavailable" ? "offline" : (err?.type || "error") });
    });
  });
}

export function acceptRequest(u) {
  const req = reqIn.find((r) => r.u === u);
  if (!req) return;
  reqIn = reqIn.filter((r) => r.u !== u);
  lsSet(LS.reqIn, reqIn);
  addFriend(req);
  const conn = connFor(u);
  if (conn) safeSend(conn, { t: "ack", p: publicProfile() });
  else { // answer on a one-shot connection
    fireAndForget(u, { t: "ack", p: publicProfile() });
  }
  emit("req", null);
}

export function declineRequest(u) {
  reqIn = reqIn.filter((r) => r.u !== u);
  lsSet(LS.reqIn, reqIn);
  fireAndForget(u, { t: "nak" });
  emit("req", null);
}

async function fireAndForget(u, payload) {
  try {
    const PeerCtor = peer.constructor;
    const tmp = new PeerCtor(undefined, getPeerOptions());
    tmp.on("open", () => {
      const conn = tmp.connect(peerIdFor(u), { reliable: true });
      conn.on("open", () => { safeSend(conn, payload); setTimeout(() => { try { tmp.destroy(); } catch { /* done */ } }, 500); });
      setTimeout(() => { try { tmp.destroy(); } catch { /* done */ } }, 8000);
    });
    setTimeout(() => { try { tmp.destroy(); } catch { /* done */ } }, 12000);
  } catch { /* best effort */ }
}

const genId = () => `${Date.now().toString(36)}-${Math.random().toString(36).slice(2, 8)}`;

export function sendText(u, text) {
  const t = (text || "").trim();
  if (!t) return false;
  const conn = connFor(u);
  const msg = { mid: genId(), kind: "text", text: t, ts: Date.now(), mine: true };
  if (conn && conn.open) safeSend(conn, { t: "msg", mid: msg.mid, text: t, ts: msg.ts });
  else { emit("offline-peer", { u }); return false; }
  pushMessage(u, msg, { outgoing: true });
  return true;
}

export function sendSticker(u, idx) {
  const conn = connFor(u);
  const msg = { mid: genId(), kind: "sticker", s: idx, ts: Date.now(), mine: true };
  if (conn && conn.open) safeSend(conn, { t: "stk", mid: msg.mid, s: idx, ts: msg.ts });
  else return false;
  pushMessage(u, msg, { outgoing: true });
  return true;
}

export function kindOf(mime, name) {
  const m = mime || "";
  if (m.startsWith("image/")) return "image";
  if (m.startsWith("video/")) return "video";
  if (m.startsWith("audio/")) return "audio";
  return "file";
}

// Send a photo / video / audio / any file with progress + optimistic history.
export async function sendFile(u, file) {
  if (!file) return { ok: false };
  if (file.size > MAX_FILE) return { ok: false, err: "too-big" };
  const conn = connFor(u);
  if (!conn || !conn.open) { emit("offline-peer", { u }); return { ok: false, err: "offline" }; }
  const mid = genId();
  const kind = kindOf(file.type, file.name);
  const meta = { mid, kind, name: file.name || kind, mime: file.type || "", size: file.size, ts: Date.now() };
  safeSend(conn, { t: "f-meta", ...meta });
  mediaPut(mid, file); // keep our own copy so history survives reloads
  const buf = await file.arrayBuffer();
  let off = 0;
  while (off < buf.byteLength) {
    const slice = buf.slice(off, Math.min(off + CHUNK, buf.byteLength));
    if (!safeSend(conn, { t: "f-data", mid, buf: slice })) break;
    off += slice.byteLength;
    emit("progress", { u, mid, got: off, size: file.size, outgoing: true });
    await new Promise((r) => setTimeout(r, 0)); // let the UI breathe
  }
  safeSend(conn, { t: "f-end", mid });
  pushMessage(u, { ...meta, kind, mine: true }, { outgoing: true });
  return { ok: true, mid };
}

// ── boot ──────────────────────────────────────────────────────────────────────
export function initChat(currentUser) {
  ensureProfile(currentUser);
  if (profile?.u && (!peer || peer.destroyed)) startPeer();
  return profile;
}

export function stopChat() {
  if (sweepTimer) { clearInterval(sweepTimer); sweepTimer = null; }
  if (peer && !peer.destroyed) { try { peer.destroy(); } catch { /* done */ } }
  peer = null; ready = false;
}

export { AVATAR_EMOJIS, AVATAR_COLORS };
