/* ══════════ MESSENGER — free P2P chat/calls over PeerJS ══════════ */
/* Profile, friends, requests, text/emoji/sticker messages, photos, videos,
   audio and files travel directly between browsers. The free public PeerJS
   cloud only performs signaling. One shared peer serves chat + calls. */
const MSG = {
  profile: null, friends: [], reqIn: [], online: new Set(),
  conns: new Map(), peer: null, ready: false, pendingFiles: new Map(),
  urlCache: new Map(),
};
const MSG_LS = {
  profile: "sc_profile", friends: "sc_friends", reqIn: "sc_req_in",
  chat: (u) => `sc_chat_${u}`, unread: (u) => `sc_unread_${u}`,
};
const MSG_CHUNK = 256 * 1024, MSG_MAXFILE = 30 * 1024 * 1024, MSG_MAXHIST = 300;
const MSG_AV_EMOJIS = ["🙂","😊","😎","🤗","😇","🔥","🌈","🎵","🙏","❤️","⭐","🕊️","🎸","📖","🌄","❄️"];
const MSG_AV_COLORS = ["#2563eb","#16a34a","#ea580c","#7c3aed","#db2777","#0891b2","#65a30d","#d97706"];
const MSG_STICKERS = [
  '<svg viewBox="0 0 64 64"><circle cx="32" cy="32" r="30" fill="#fbbf24"/><path d="M32 14c-3 6-8 9-8 16 0 6 3 10 8 12 5-2 8-6 8-12 0-7-5-10-8-16z" fill="#f97316"/><path d="M32 42v8M26 44l-3 6M38 44l3 6" stroke="#92400e" stroke-width="2.4" stroke-linecap="round"/></svg>',
  '<svg viewBox="0 0 64 64"><path d="M32 52C14 40 8 30 8 22c0-7 5-12 12-12 5 0 9 3 12 8 3-5 7-8 12-8 7 0 12 5 12 12 0 8-6 18-24 30z" fill="#ef4444"/></svg>',
  '<svg viewBox="0 0 64 64"><circle cx="32" cy="32" r="30" fill="#3b82f6"/><path d="M27 12h10v12h12v10H37v18H27V34H15V24h12z" fill="#fff"/></svg>',
  '<svg viewBox="0 0 64 64"><circle cx="32" cy="32" r="28" fill="#fbbf24"/><circle cx="24" cy="26" r="3.4" fill="#78350f"/><circle cx="40" cy="26" r="3.4" fill="#78350f"/><path d="M20 36c4 7 20 7 24 0" stroke="#78350f" stroke-width="3" fill="none" stroke-linecap="round"/></svg>',
  '<svg viewBox="0 0 64 64"><circle cx="32" cy="32" r="28" fill="#fbbf24"/><path d="M18 30c2 10 8 16 14 16s12-6 14-16z" fill="#78350f"/><circle cx="23" cy="24" r="3.4" fill="#78350f"/><circle cx="41" cy="24" r="3.4" fill="#78350f"/></svg>',
  '<svg viewBox="0 0 64 64"><circle cx="32" cy="32" r="30" fill="#a78bfa"/><path d="M26 44V20l16-4v22" stroke="#fff" stroke-width="3" fill="none" stroke-linecap="round"/><circle cx="23" cy="44" r="4.5" fill="#fff"/><circle cx="39" cy="38" r="4.5" fill="#fff"/></svg>',
  '<svg viewBox="0 0 64 64"><path d="M18 30h8v22h-8a4 4 0 0 1-4-4V34a4 4 0 0 1 4-4z" fill="#f59e0b"/><path d="M28 50V29c0-2 6-6 6-12 0-4 1-6 4-6s4 3 4 7c0 3-1 6-2 9h10c3 0 5 2 4 5l-5 15c-1 3-3 3-5 3H28z" fill="#fbbf24"/></svg>',
  '<svg viewBox="0 0 64 64"><circle cx="32" cy="32" r="30" fill="#fbbf24"/><path d="M32 16v20M24 28l8 8 8-8" stroke="#92400e" stroke-width="4" fill="none" stroke-linecap="round" stroke-linejoin="round"/><path d="M22 44h20" stroke="#92400e" stroke-width="3.4" stroke-linecap="round"/></svg>',
  '<svg viewBox="0 0 64 64"><g fill="#f472b6"><circle cx="32" cy="18" r="8"/><circle cx="46" cy="28" r="8"/><circle cx="42" cy="44" r="8"/><circle cx="22" cy="44" r="8"/><circle cx="18" cy="28" r="8"/></g><circle cx="32" cy="32" r="8" fill="#facc15"/></svg>',
  '<svg viewBox="0 0 64 64"><path d="M32 8l6.5 15.5L56 26l-13 11 4 17-15-9-15 9 4-17-13-11 17.5-2.5z" fill="#facc15"/></svg>',
];
const MSG_EMOJI = [
  "😀 😃 😄 😁 😆 😅 🤣 😂 🙂 😉 😊 😇 🥰 😍 🤩 😘 😗 😚 😋 😜 🤪 🤗 🤔 😐 😶 🙄 😏 😣 😥 😮 🤐 😯 😴 😌 😔 😕 🙃 😲 🙁 😖 😞 😟 😤 😢 😭 😦 😨 😩 🤯 😬 😰 🥵 😱 😳 😡 🤬 😠 😷 🤒 🥶 🥳 🥺",
  "🙏 🤲 👏 🙌 🤝 👍 👎 👊 ✊ 🤛 🤜 ✌️ 🤞 🤟 🤘 👌 🤌 👈 👉 👆 👇 ☝️ ✋ 🤚 🖐️ 🖖 👋 🤙 💪 ✍️ 🤳 👀 👄 💋 ❤️ 🧡 💛 💚 💙 💜 🖤 🤍 💔 ❣️ 💕 💞 💓 💗 💖 💘 💝",
  "✝️ ☦️ ✡️ 🕊️ 📖 📜 🕯️ ⛪ 🛐 💒 ⭐ ✨ 🌟 💫 🎵 🎶 🎸 🎹 🥁 🎤",
  "🌱 🌸 🌼 🌻 🌈 ☀️ 🌙 ⛰️ 🌊 🔥 💧 🌍 🎉 🎊 🎁 🎈 🍞 🍚 🥘 🍎 ☕ 🎂 ⏰ 📅 📚 ✏️ 💡 🔑 🏠 🚗 ✈️ ⚽ 🎮 🎧 📱 💻 📷",
];
const MSG_EMOJI_NAMES = ["Smileys", "Gestures", "Faith", "Life"];

let MSG_uiNotify = () => {};
function MSG_notify() { MSG_uiNotify(); }
function msgLSget(k, fb) { try { return JSON.parse(localStorage.getItem(k)) ?? fb; } catch { return fb; } }
function msgLSset(k, v) { try { localStorage.setItem(k, JSON.stringify(v)); } catch {} }

function loadPeerScript() {
  if (window.Peer) return Promise.resolve(window.Peer);
  if (loadPeerScript._p) return loadPeerScript._p;
  loadPeerScript._p = new Promise((res, rej) => {
    const s = document.createElement("script");
    s.src = "https://unpkg.com/peerjs@1.5.4/dist/peerjs.min.js";
    s.onload = () => window.Peer ? res(window.Peer) : rej(new Error("PeerJS missing"));
    s.onerror = () => { loadPeerScript._p = null; rej(new Error("PeerJS CDN failed")); };
    document.head.appendChild(s);
  });
  return loadPeerScript._p;
}
const MSG_PEER_OPTS = () => ({
  config: { iceServers: [
    { urls: "stun:stun.l.google.com:19302" },
    { urls: "turn:openrelay.metered.ca:80", username: "openrelayproject", credential: "openrelayproject" },
    { urls: "turn:openrelay.metered.ca:443", username: "openrelayproject", credential: "openrelayproject" },
  ] },
});

/* media store (IndexedDB) */
let MSG_dbP = null;
function msgDB() {
  if (MSG_dbP) return MSG_dbP;
  MSG_dbP = new Promise((res, rej) => {
    const rq = indexedDB.open("scriptura_chat_media", 1);
    rq.onupgradeneeded = () => rq.result.createObjectStore("m");
    rq.onsuccess = () => res(rq.result);
    rq.onerror = () => rej(rq.error);
  });
  return MSG_dbP;
}
async function msgPut(mid, blob) {
  try {
    const db = await msgDB();
    await new Promise((res, rej) => {
      const tx = db.transaction("m", "readwrite");
      tx.objectStore("m").put(blob, mid);
      tx.oncomplete = res; tx.onerror = () => rej(tx.error);
    });
  } catch {}
}
async function msgMediaURL(mid) {
  if (MSG.urlCache.has(mid)) return MSG.urlCache.get(mid);
  let blob = null;
  try {
    const db = await msgDB();
    blob = await new Promise((res) => {
      const rq = db.transaction("m").objectStore("m").get(mid);
      rq.onsuccess = () => res(rq.result || null);
      rq.onerror = () => res(null);
    });
  } catch {}
  if (!blob) return null;
  const url = URL.createObjectURL(blob);
  MSG.urlCache.set(mid, url);
  return url;
}

const msgSanitize = (s) => String(s || "").toLowerCase().replace(/[^a-z0-9_]/g, "").slice(0, 20);
function msgPeerId(u) { return `scriptura-u-${u}`; }

function msgEnsureProfile() {
  const stored = msgLSget(MSG_LS.profile, null);
  if (stored?.u) { MSG.profile = stored; return MSG.profile; }
  MSG.profile = { u: "", n: "", e: 0, c: 0, s: "", needsUsername: true };
  return MSG.profile;
}
function msgSaveProfile(patch) {
  MSG.profile = { ...MSG.profile, ...patch, needsUsername: false };
  if (patch.u) MSG.profile.u = msgSanitize(patch.u);
  msgLSset(MSG_LS.profile, MSG.profile);
  MSG.conns.forEach((c) => { try { c.send({ t: "hi", p: msgPublic() }); } catch {} });
  if (patch.u) msgStartPeer();
  MSG_notify();
}
function msgPublic() {
  const p = MSG.profile;
  return p ? { u: p.u, n: p.n || p.u, e: p.e, c: p.c, s: p.s || "" } : null;
}
function msgFriendsLoad() { MSG.friends = msgLSget(MSG_LS.friends, []); }
function msgReqLoad() { MSG.reqIn = msgLSget(MSG_LS.reqIn, []); }
function msgSaveFriends() { msgLSset(MSG_LS.friends, MSG.friends); MSG_notify(); }

function msgMsgs(u) { return msgLSget(MSG_LS.chat(u), []); }
function msgPush(u, m, outgoing) {
  const list = msgMsgs(u);
  if (list.some((x) => x.mid === m.mid)) return;
  list.push(m);
  if (list.length > MSG_MAXHIST) list.splice(0, list.length - MSG_MAXHIST);
  msgLSset(MSG_LS.chat(u), list);
  if (!outgoing) {
    const n = (msgLSget(MSG_LS.unread(u), 0) || 0) + 1;
    msgLSset(MSG_LS.unread(u), n);
  }
  MSG_notify();
}
function msgUnread(u) { return msgLSget(MSG_LS.unread(u), 0) || 0; }
function msgMarkRead(u) { msgLSset(MSG_LS.unread(u), 0); MSG_notify(); }
function msgClearHist(u) { msgLSset(MSG_LS.chat(u), []); msgLSset(MSG_LS.unread(u), 0); MSG_notify(); }
function msgRemoveFriend(u) {
  MSG.friends = MSG.friends.filter((f) => f.u !== u);
  msgSaveFriends();
  const c = MSG.conns.get(u);
  if (c) { try { c.close(); } catch {} MSG.conns.delete(u); }
  MSG.online.delete(u);
  MSG_notify();
}
function msgIsOnline(u) { return MSG.online.has(u); }
function msgTotalUnread() { return MSG.friends.reduce((a, f) => a + msgUnread(f.u), 0); }

const msgGenId = () => `${Date.now().toString(36)}-${Math.random().toString(36).slice(2, 8)}`;
function msgSend(conn, obj) { try { conn.send(obj); return true; } catch { return false; } }

function msgWire(conn) {
  conn.on("data", (d) => msgData(conn, d));
  conn.on("open", () => {
    const u = conn._peerU;
    MSG.conns.set(u, conn);
    if (!MSG.online.has(u)) { MSG.online.add(u); MSG_notify(); }
    msgSend(conn, { t: "hi", p: msgPublic() });
  });
  conn.on("close", () => {
    const u = conn._peerU;
    if (MSG.conns.get(u) === conn) MSG.conns.delete(u);
    if (MSG.online.has(u)) { MSG.online.delete(u); MSG_notify(); }
    setTimeout(() => msgConnect(u), 8000);
  });
  conn.on("error", () => {});
}

function msgData(conn, d) {
  if (!d || typeof d !== "object" || !d.t) return;
  const u = conn._peerU;
  switch (d.t) {
    case "hi":
      if (d.p?.u) { conn._peerU = d.p.u; msgUpdateCard(d.p); }
      break;
    case "req":
      if (d.p?.u) {
        msgUpdateCard(d.p);
        if (!MSG.reqIn.some((r) => r.u === d.p.u)) {
          MSG.reqIn = [...MSG.reqIn, d.p];
          msgLSset(MSG_LS.reqIn, MSG.reqIn);
          toast(L(`Friend request from ${d.p.n || d.p.u}`, `${d.p.n || d.p.u} बाट साथी अनुरोध`));
          MSG_notify();
        }
      }
      break;
    case "ack":
      msgUpdateCard(d.p);
      msgAddFriend(d.p);
      break;
    case "nak": toast(L("Your request was declined", "अनुरोध अस्वीकार भयो")); break;
    case "ping": msgSend(conn, { t: "pong" }); break;
    case "msg": msgPush(u, { mid: d.mid, kind: "text", text: d.text, ts: d.ts || Date.now() }); break;
    case "stk": msgPush(u, { mid: d.mid, kind: "sticker", s: d.s, ts: d.ts || Date.now() }); break;
    case "f-meta": MSG.pendingFiles.set(d.mid, { meta: d, parts: [], got: 0 }); break;
    case "f-data": {
      const pf = MSG.pendingFiles.get(d.mid);
      if (!pf) break;
      pf.parts.push(d.buf);
      pf.got += d.buf?.byteLength || 0;
      MSG_notify();
      break;
    }
    case "f-end": {
      const pf = MSG.pendingFiles.get(d.mid);
      if (!pf) break;
      MSG.pendingFiles.delete(d.mid);
      const blob = new Blob(pf.parts, { type: pf.meta.mime || "application/octet-stream" });
      msgPut(d.mid, blob);
      msgPush(u, { mid: d.mid, kind: pf.meta.kind || "file", name: pf.meta.name, mime: pf.meta.mime, size: pf.meta.size, ts: pf.meta.ts || Date.now() });
      break;
    }
    default: break;
  }
}
function msgUpdateCard(p) {
  if (!p?.u) return;
  const f = MSG.friends.find((x) => x.u === p.u);
  if (f && (f.n !== p.n || f.e !== p.e || f.c !== p.c || f.s !== p.s)) {
    Object.assign(f, { n: p.n, e: p.e, c: p.c, s: p.s });
    msgSaveFriends();
  }
}
function msgAddFriend(p) {
  if (!p?.u) return;
  if (!MSG.friends.some((f) => f.u === p.u)) {
    MSG.friends = [...MSG.friends, { u: p.u, n: p.n || p.u, e: p.e ?? 0, c: p.c ?? 0, s: p.s || "" }];
    msgSaveFriends();
  }
  MSG.reqIn = MSG.reqIn.filter((r) => r.u !== p.u);
  msgLSset(MSG_LS.reqIn, MSG.reqIn);
  msgConnect(p.u);
  MSG_notify();
}

async function msgStartPeer() {
  if (!MSG.profile?.u) return;
  try {
    const Peer = await loadPeerScript();
    if (MSG.peer && !MSG.peer.destroyed) { try { MSG.peer.destroy(); } catch {} }
    MSG.ready = false;
    MSG.peer = new Peer(msgPeerId(MSG.profile.u), MSG_PEER_OPTS());
    MSG.peer.on("open", () => {
      MSG.ready = true;
      MSG.friends.forEach((f) => msgConnect(f.u));
      if (!msgStartPeer._sweep) {
        msgStartPeer._sweep = setInterval(() => {
          MSG.friends.forEach((f) => { if (!MSG.conns.has(f.u)) msgConnect(f.u); });
        }, 45000);
      }
      MSG_notify();
    });
    MSG.peer.on("connection", (conn) => { conn._peerU = conn._peerU || String(conn.peer).replace("scriptura-u-", ""); msgWire(conn); });
    MSG.peer.on("call", (call) => msgIncomingCall(call));
    MSG.peer.on("error", (err) => {
      if (err?.type === "unavailable-id") {
        MSG.profile.u = MSG.profile.u.slice(0, 16) + "-k" + Math.abs((MSG.profile.u + "x").split("").reduce((a, c) => (a * 31 + c.charCodeAt(0)) | 0, 7) % 46656).toString(36).padStart(3, "0");
        msgLSset(MSG_LS.profile, MSG.profile);
        msgStartPeer();
      }
    });
    MSG.peer.on("disconnected", () => { try { MSG.peer.reconnect(); } catch {} });
  } catch (e) { console.warn("msg peer", e); }
}

function msgConnect(u) {
  if (!MSG.ready || !MSG.peer || MSG.peer.destroyed || MSG.conns.has(u)) return;
  let conn;
  try { conn = MSG.peer.connect(msgPeerId(u), { reliable: true }); } catch { return; }
  conn._peerU = u;
  msgWire(conn);
  const onErr = (err) => { if (err?.type === "peer-unavailable") MSG_notify(); };
  MSG.peer.on("error", onErr);
  setTimeout(() => { try { MSG.peer.off("error", onErr); } catch {} }, 6000);
}

async function msgAddFriendRequest(u) {
  const clean = msgSanitize(u);
  if (!clean || clean.length < 3) return { ok: false, err: "bad-name" };
  if (MSG.profile && clean === MSG.profile.u) return { ok: false, err: "self" };
  if (MSG.friends.some((f) => f.u === clean)) return { ok: false, err: "already" };
  if (!MSG.ready) return { ok: false, err: "not-ready" };
  return await new Promise((resolve) => {
    const tmp = new Peer(undefined, MSG_PEER_OPTS());
    const done = (r) => { try { tmp.destroy(); } catch {} resolve(r); };
    const timer = setTimeout(() => done({ ok: false, err: "timeout" }), 12000);
    tmp.on("open", () => {
      const conn = tmp.connect(msgPeerId(clean), { reliable: true });
      const failT = setTimeout(() => { clearTimeout(timer); done({ ok: false, err: "offline" }); }, 9000);
      conn.on("open", () => {
        clearTimeout(failT); clearTimeout(timer);
        msgSend(conn, { t: "req", p: msgPublic() });
        setTimeout(() => done({ ok: true }), 600);
      });
      conn.on("error", () => { clearTimeout(failT); clearTimeout(timer); done({ ok: false, err: "offline" }); });
    });
    tmp.on("error", (err) => { clearTimeout(timer); done({ ok: false, err: err?.type === "peer-unavailable" ? "offline" : "error" }); });
  });
}
function msgAcceptReq(u) {
  const req = MSG.reqIn.find((r) => r.u === u);
  if (!req) return;
  MSG.reqIn = MSG.reqIn.filter((r) => r.u !== u);
  msgLSset(MSG_LS.reqIn, MSG.reqIn);
  msgAddFriend(req);
  const conn = MSG.conns.get(u);
  if (conn) msgSend(conn, { t: "ack", p: msgPublic() });
  else msgFireForget(u, { t: "ack", p: msgPublic() });
}
function msgDeclineReq(u) {
  MSG.reqIn = MSG.reqIn.filter((r) => r.u !== u);
  msgLSset(MSG_LS.reqIn, MSG.reqIn);
  msgFireForget(u, { t: "nak" });
}
function msgFireForget(u, payload) {
  try {
    const tmp = new Peer(undefined, MSG_PEER_OPTS());
    tmp.on("open", () => {
      const conn = tmp.connect(msgPeerId(u), { reliable: true });
      conn.on("open", () => { msgSend(conn, payload); setTimeout(() => { try { tmp.destroy(); } catch {} }, 500); });
      setTimeout(() => { try { tmp.destroy(); } catch {} }, 8000);
    });
    setTimeout(() => { try { tmp.destroy(); } catch {} }, 12000);
  } catch {}
}

function msgSendText(u, t) {
  t = (t || "").trim();
  if (!t) return false;
  const conn = MSG.conns.get(u);
  if (!conn || !conn.open) { toast(L(`${u} is not online right now`, `${u} अहिले अनलाइन छैन`)); return false; }
  const m = { mid: msgGenId(), kind: "text", text: t, ts: Date.now(), mine: true };
  msgSend(conn, { t: "msg", mid: m.mid, text: t, ts: m.ts });
  msgPush(u, m, true);
  return true;
}
function msgSendSticker(u, i) {
  const conn = MSG.conns.get(u);
  if (!conn || !conn.open) { toast(L(`${u} is not online right now`, `${u} अहिले अनलाइन छैन`)); return false; }
  const m = { mid: msgGenId(), kind: "sticker", s: i, ts: Date.now(), mine: true };
  msgSend(conn, { t: "stk", mid: m.mid, s: i, ts: m.ts });
  msgPush(u, m, true);
  return true;
}
function msgKindOf(mime) {
  if ((mime || "").startsWith("image/")) return "image";
  if ((mime || "").startsWith("video/")) return "video";
  if ((mime || "").startsWith("audio/")) return "audio";
  return "file";
}
async function msgSendFile(u, file) {
  if (!file) return { ok: false, err: "none" };
  if (file.size > MSG_MAXFILE) return { ok: false, err: "too-big" };
  const conn = MSG.conns.get(u);
  if (!conn || !conn.open) { toast(L(`${u} is not online right now`, `${u} अहिले अनलाइन छैन`)); return { ok: false, err: "offline" }; }
  const mid = msgGenId();
  const kind = msgKindOf(file.type);
  const meta = { mid, kind, name: file.name || kind, mime: file.type || "", size: file.size, ts: Date.now() };
  msgSend(conn, { t: "f-meta", ...meta });
  msgPut(mid, file);
  const buf = await file.arrayBuffer();
  let off = 0;
  while (off < buf.byteLength) {
    const slice = buf.slice(off, Math.min(off + MSG_CHUNK, buf.byteLength));
    if (!msgSend(conn, { t: "f-data", mid, buf: slice })) break;
    off += slice.byteLength;
    MSG_notify();
    await new Promise((r) => setTimeout(r, 0));
  }
  msgSend(conn, { t: "f-end", mid });
  msgPush(u, { ...meta, mine: true }, true);
  return { ok: true };
}

/* ── calls over the same peer ── */
const CALL = { phase: "idle", call: null, remote: null, local: null, t0: 0, timer: null, micOn: true, camOn: true, video: false, ringTimer: null, _remoteStream: null };
let CALL_ring = null;
function callRingtone() {
  let ctx = null, timer = null;
  const beep = () => {
    try {
      ctx = ctx || new (window.AudioContext || window.webkitAudioContext)();
      if (ctx.state === "suspended") ctx.resume().catch(() => {});
      const o = ctx.createOscillator(), g = ctx.createGain();
      o.frequency.value = 660;
      g.gain.setValueAtTime(0.0, ctx.currentTime);
      g.gain.linearRampToValueAtTime(0.16, ctx.currentTime + 0.05);
      g.gain.linearRampToValueAtTime(0.0, ctx.currentTime + 0.42);
      o.connect(g).connect(ctx.destination);
      o.start(); o.stop(ctx.currentTime + 0.45);
    } catch {}
  };
  return { start() { this.stop(); beep(); timer = setInterval(beep, 1500); }, stop() { if (timer) clearInterval(timer); timer = null; } };
}
async function msgGetMedia(video) {
  return navigator.mediaDevices.getUserMedia(video ? { audio: true, video: { facingMode: "user", width: { ideal: 1280 } } } : { audio: true, video: false });
}
function msgStopStream(s) { if (s) s.getTracks().forEach((t) => { try { t.stop(); } catch {} }); }
function callCleanup() {
  if (CALL.ringTimer) { clearTimeout(CALL.ringTimer); CALL.ringTimer = null; }
  if (CALL.timer) { clearInterval(CALL.timer); CALL.timer = null; }
  if (CALL_ring) CALL_ring.stop();
  if (CALL.call) { try { CALL.call.close(); } catch {} CALL.call = null; }
  msgStopStream(CALL.local); CALL.local = null;
  CALL._remoteStream = null;
  const ov = document.getElementById("callov"); if (ov) ov.remove();
  CALL.phase = "idle";
}
function callOverlay() {
  callCleanup();
  const ov = el("div", "callov");
  ov.id = "callov";
  ov.innerHTML = `
    <video class="rvideo" autoplay playsinline style="display:none"></video>
    <video class="lvideo" autoplay playsinline muted style="display:none"></video>
    <div class="ctr"><div class="av" id="cav"></div><div class="nm" id="cnm"></div><div class="sub" id="csub"></div></div>
    <div class="btns" id="cbtns"></div>`;
  document.getElementById("app").appendChild(ov);
  return ov;
}
function callRender() {
  const ov = document.getElementById("callov");
  if (!ov) return;
  const st = CALL.phase;
  ov.querySelector("#cav").textContent = MSG_AV_EMOJIS[(CALL.remote?.e || 0) % MSG_AV_EMOJIS.length];
  ov.querySelector("#cnm").textContent = CALL.remote?.n || CALL.remote?.u || "";
  const sub = ov.querySelector("#csub");
  const btns = ov.querySelector("#cbtns");
  const secs = CALL.t0 ? Math.floor((Date.now() - CALL.t0) / 1000) : 0;
  const fmt = (s) => `${Math.floor(s / 60)}:${String(s % 60).padStart(2, "0")}`;
  sub.textContent = st === "incoming" ? (CALL.video ? L("Incoming video call…", "आउँदै भिडियो कल…") : L("Incoming audio call…", "आउँदै अडियो कल…"))
    : st === "outgoing" ? L("Ringing…", "घण्टी बज्दै…")
    : st === "active" ? fmt(secs) : "";
  const mk = (cls, html2, fn) => {
    const b = el("button", "cbtn " + cls);
    b.innerHTML = html2;
    b.onclick = fn;
    return b;
  };
  btns.innerHTML = "";
  if (st === "incoming") {
    btns.append(
      mk("end", `<svg width="24" height="24" viewBox="0 0 24 24" fill="#fff"><path d="M12 9c-1.6 0-3.15.25-4.6.72v3.1c0 .4-.23.74-.56.9-.9.44-1.7 1-2.4 1.7a1 1 0 0 1-1.42 0L.9 13.7a1 1 0 0 1 0-1.42C3.34 9.83 7.46 8 12 8s8.66 1.83 11.1 4.28a1 1 0 0 1 0 1.42l-2.12 2.12a1 1 0 0 1-1.42 0c-.7-.7-1.5-1.26-2.4-1.7a1.01 1.01 0 0 1-.56-.9v-3.1A14.8 14.8 0 0 0 12 9z"/></svg>`, () => { try { CALL.call.close(); } catch {} callCleanup(); }),
      mk("go", `<svg width="24" height="24" viewBox="0 0 24 24" fill="#fff"><path d="M6.62 10.79a15.05 15.05 0 0 0 6.59 6.59l2.2-2.2a1 1 0 0 1 1.02-.24c1.12.37 2.33.57 3.57.57a1 1 0 0 1 1 1V20a1 1 0 0 1-1 1C10.85 21 3 13.15 3 3.5a1 1 0 0 1 1-1H7.5a1 1 0 0 1 1 1c0 1.25.2 2.45.57 3.57a1 1 0 0 1-.25 1.02l-2.2 2.2z"/></svg>`, () => callAccept())
    );
  } else {
    btns.append(
      mk(CALL.micOn ? "" : "on", CALL.micOn ? "🎙️" : "🔇", () => { CALL.micOn = !CALL.micOn; if (CALL.local) CALL.local.getAudioTracks().forEach((t) => { t.enabled = CALL.micOn; }); callRender(); }),
      (CALL.video || (CALL.local && CALL.local.getVideoTracks().length)) ? mk(CALL.camOn ? "" : "on", CALL.camOn ? "📹" : "📷", () => { CALL.camOn = !CALL.camOn; if (CALL.local) CALL.local.getVideoTracks().forEach((t) => { t.enabled = CALL.camOn; }); callRender(); }) : el("span"),
      mk("end", `<svg width="24" height="24" viewBox="0 0 24 24" fill="#fff"><path d="M12 9c-1.6 0-3.15.25-4.6.72v3.1c0 .4-.23.74-.56.9-.9.44-1.7 1-2.4 1.7a1 1 0 0 1-1.42 0L.9 13.7a1 1 0 0 1 0-1.42C3.34 9.83 7.46 8 12 8s8.66 1.83 11.1 4.28a1 1 0 0 1 0 1.42l-2.12 2.12a1 1 0 0 1-1.42 0c-.7-.7-1.5-1.26-2.4-1.7a1.01 1.01 0 0 1-.56-.9v-3.1A14.8 14.8 0 0 0 12 9z"/></svg>`, () => { try { CALL.call.close(); } catch {} callCleanup(); })
    );
  }
  const rv = ov.querySelector(".rvideo"), lv = ov.querySelector(".lvideo");
  const showV = CALL.video && (st === "active" || st === "outgoing");
  rv.style.display = showV ? "" : "none";
  lv.style.display = showV ? "" : "none";
  if (showV) {
    if (CALL._remoteStream && rv.srcObject !== CALL._remoteStream) rv.srcObject = CALL._remoteStream;
    if (CALL.local && lv.srcObject !== CALL.local) lv.srcObject = CALL.local;
  }
  if (st === "active" && !CALL.video && CALL._remoteStream) {
    let au = ov.querySelector("audio.remoteau");
    if (!au) { au = document.createElement("audio"); au.className = "remoteau"; au.autoplay = true; ov.appendChild(au); }
    if (au.srcObject !== CALL._remoteStream) au.srcObject = CALL._remoteStream;
  }
}
function callWire(call) {
  call.on("stream", (remote) => {
    CALL._remoteStream = remote;
    CALL.t0 = Date.now();
    CALL.phase = "active";
    if (CALL.ringTimer) { clearTimeout(CALL.ringTimer); CALL.ringTimer = null; }
    if (CALL_ring) CALL_ring.stop();
    CALL.timer = setInterval(callRender, 1000);
    callRender();
  });
  call.on("close", () => callCleanup());
}
async function msgDial(friend, video) {
  if (CALL.phase !== "idle") { toast(L("A call is already in progress", "कल पहिले नै चालु छ")); return; }
  if (!MSG.ready) { toast(L("Chat service is still connecting", "च्याट सेवा जडान हुँदैछ")); return; }
  try {
    CALL.video = video;
    CALL.remote = friend;
    CALL.local = await msgGetMedia(video);
    CALL.micOn = true; CALL.camOn = video;
    CALL.phase = "outgoing";
    callOverlay();
    callRender();
    const call = MSG.peer.call(msgPeerId(friend.u), CALL.local, { metadata: { name: MSG.profile?.n || "Scriptura", u: MSG.profile?.u, video } });
    CALL.call = call;
    callWire(call);
    CALL.ringTimer = setTimeout(() => { if (CALL.phase === "outgoing") { callCleanup(); toast(L("No answer", "उत्तर आएन")); } }, 45000);
  } catch (err) {
    callCleanup();
    toast(L("Microphone/camera permission needed", "माइक/क्यामेरा अनुमति चाहिन्छ"));
  }
}
function msgIncomingCall(call) {
  if (CALL.phase !== "idle") { try { call.close(); } catch {} return; }
  const meta = call.metadata || {};
  CALL.call = call;
  CALL.video = Boolean(meta.video);
  CALL.remote = { n: meta.name || "Unknown", u: meta.u || "", e: 0, c: 0 };
  CALL.phase = "incoming";
  CALL_ring = CALL_ring || callRingtone();
  CALL_ring.start();
  callOverlay();
  callRender();
  CALL.ringTimer = setTimeout(() => { if (CALL.phase === "incoming") { callCleanup(); toast(L("Missed call", "उत्तर नआएको कल")); } }, 45000);
  callWire(call);
}
async function callAccept() {
  const call = CALL.call;
  if (!call) return;
  try {
    CALL.local = await msgGetMedia(CALL.video);
    CALL.micOn = true; CALL.camOn = CALL.video;
    call.answer(CALL.local);
    CALL.phase = "outgoing";
    callRender();
  } catch { try { call.close(); } catch {} callCleanup(); }
}

/* boot the engine on load */
msgEnsureProfile(); msgFriendsLoad(); msgReqLoad();
if (MSG.profile?.u) msgStartPeer();
