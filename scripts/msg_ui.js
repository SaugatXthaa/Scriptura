/* ── messenger UI (replaces the demo chats/friends) ── */
function escapeHtml(s) {
  return String(s || "").replace(/[&<>"']/g, (c) => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" }[c]));
}
const MSGUI = { active: null, panel: null, tab: "friends" /* friends|requests */, editOpen: false, chatsSearch: "" };

function msgAvatar(f, size = 46) {
  const d = el("div", "mav");
  d.style.cssText = `width:${size}px;height:${size}px;background:${MSG_AV_COLORS[(f.c || 0) % MSG_AV_COLORS.length]}22`;
  d.innerHTML = `${MSG_AV_EMOJIS[(f.e || 0) % MSG_AV_EMOJIS.length]}<span class="dot ${msgIsOnline(f.u) ? "on" : ""}"></span>`;
  return d;
}
function msgFmtListTime(ts) {
  try {
    const d = new Date(ts), today = new Date();
    if (d.toDateString() === today.toDateString()) return d.toLocaleTimeString([], { hour: "2-digit", minute: "2-digit" });
    return d.toLocaleDateString([], { month: "short", day: "numeric" });
  } catch { return ""; }
}
function msgPreview(m) {
  switch (m.kind) {
    case "text": return m.text;
    case "sticker": return L("Sticker", "स्टिकर");
    case "image": return L("📷 Photo", "📷 तस्बिर");
    case "video": return L("🎬 Video", "🎬 भिडियो");
    case "audio": return L("🎤 Audio", "🎤 अडियो");
    case "file": return `📄 ${m.name || "File"}`;
    default: return "";
  }
}
function msgIsEmojiOnly(text) {
  const t = (text || "").trim();
  if (!t || t.length > 16) return false;
  try { return /^(\p{Extended_Pictographic}|\p{Emoji_Component})+$/u.test(t.replace(/[\uFE0F\u200D\s]/g, "")); } catch { return false; }
}
function msgFmtSize(n) {
  if (!n && n !== 0) return "";
  if (n < 1024) return `${n} B`;
  if (n < 1048576) return `${(n / 1024).toFixed(1)} KB`;
  return `${(n / 1048576).toFixed(1)} MB`;
}

/* ── profile editor modal ── */
function msgProfileEditor() {
  const p = MSG.profile || {};
  const ov = el("div", "modal");
  const e = p.e || 0, c = p.c || 0;
  let ne = e, nc = c;
  const box = el("div", "box");
  const render = () => {
    box.innerHTML = `
      <div style="display:flex;align-items:center;justify-content:space-between;margin-bottom:12px">
        <b style="font-family:'Crimson Pro',Georgia,serif;font-size:18px">${L("My Profile", "मेरो प्रोफाइल")}</b>
        <button class="minib" data-x>✕</button>
      </div>
      <div style="display:flex;align-items:center;gap:12px;margin-bottom:10px">
        <div class="mav" style="width:54px;height:54px;font-size:26px;background:${MSG_AV_COLORS[nc]}22">${MSG_AV_EMOJIS[ne]}</div>
        <div><b style="color:var(--ink)">@${p.u || ""}</b><br>
        <button class="minib" data-copy>${L("Copy username", "username कपी")}</button></div>
      </div>
      <div style="font-size:11px;font-weight:700;color:var(--dim);text-transform:uppercase;letter-spacing:.06em">${L("Avatar", "अवतार")}</div>
      <div class="avgrid"></div>
      <div style="font-size:11px;font-weight:700;color:var(--dim);text-transform:uppercase;letter-spacing:.06em">${L("Color", "रङ")}</div>
      <div class="colrow"></div>
      <div style="font-size:11px;font-weight:700;color:var(--dim);text-transform:uppercase;letter-spacing:.06em">${L("Name", "नाम")}</div>
      <input data-n style="width:100%;height:42px;border-radius:12px;border:1px solid var(--line);background:var(--panel2);color:var(--ink);padding:0 12px;font-family:inherit;margin:6px 0 10px" value="${(p.n || "").replace(/"/g, "&quot;")}">
      <div style="font-size:11px;font-weight:700;color:var(--dim);text-transform:uppercase;letter-spacing:.06em">${L("Status", "स्ट्याटस")}</div>
      <input data-s style="width:100%;height:42px;border-radius:12px;border:1px solid var(--line);background:var(--panel2);color:var(--ink);padding:0 12px;font-family:inherit;margin:6px 0 12px" placeholder="${L("Available", "उपलब्ध छु")}" value="${(p.s || "").replace(/"/g, "&quot;")}">
      <button data-save style="width:100%;height:46px;border-radius:12px;background:var(--grn);color:#fff;font-weight:700;font-family:inherit">${L("Save profile", "सुरक्षित गर्नुहोस्")}</button>`;
    const av = box.querySelector(".avgrid");
    MSG_AV_EMOJIS.forEach((em, i) => {
      const b = el("button", i === ne ? "on" : "");
      b.textContent = em;
      b.onclick = () => { ne = i; render(); };
      av.appendChild(b);
    });
    const col = box.querySelector(".colrow");
    MSG_AV_COLORS.forEach((colr, i) => {
      const b = el("button", i === nc ? "on" : "");
      b.style.background = colr;
      b.onclick = () => { nc = i; render(); };
      col.appendChild(b);
    });
    box.querySelector("[data-x]").onclick = () => ov.remove();
    box.querySelector("[data-copy]").onclick = () => { try { navigator.clipboard.writeText(`@${p.u}`); toast(L("Copied", "कपी भयो")); } catch {} };
    box.querySelector("[data-save]").onclick = () => {
      msgSaveProfile({ n: box.querySelector("[data-n]").value.trim() || p.u, s: box.querySelector("[data-s]").value.trim(), e: ne, c: nc });
      ov.remove();
      renderFriends();
    };
  };
  render();
  ov.appendChild(box);
  ov.onclick = (ev) => { if (ev.target === ov) ov.remove(); };
  document.getElementById("app").appendChild(ov);
}

/* ── CHATS TAB ── */
function renderChats(){
  curTab="chats"; syncTabbar();
  document.getElementById("subnav").innerHTML="";
  view.innerHTML="";
  scrollWrap().scrollTop=0;
  MSG_uiNotify = () => { if (curTab === "chats" || curTab === "friends") { clearTimeout(MSGUI._t); MSGUI._t = setTimeout(() => { if (curTab === "chats") renderChats(); else if (curTab === "friends") renderFriends(); }, 150); } };

  const profile = MSG.profile;
  if (!profile?.u || profile.needsUsername) {
    view.appendChild(secRow("msgcir", L("Chats", "च्याटहरू")));
    const card = el("div");
    card.style.cssText = "max-width:380px;margin:26px auto;text-align:center;padding:0 8px";
    card.innerHTML = `
      <div style="width:60px;height:60px;border-radius:99px;background:var(--grnsoft);display:flex;align-items:center;justify-content:center;margin:0 auto 14px;font-size:28px">💬</div>
      <div style="font-family:'Crimson Pro',Georgia,serif;font-weight:700;font-size:20px;margin-bottom:6px">${L("Chat Profile", "च्याट प्रोफाइल")}</div>
      <p style="font-size:13.5px;color:var(--dim);margin:0 0 18px">${L("Pick a username — friends find you by @username to chat and call for free.", "username रोज्नुहोस् — साथीहरूले @username बाट फेला पारेर निःशुल्क च्याट र कल गर्छन्।")}</p>
      <input data-n placeholder="${L("Your name", "तपाईंको नाम")}" style="width:100%;height:44px;border-radius:12px;border:1px solid var(--line);background:var(--panel2);color:var(--ink);padding:0 12px;font-family:inherit;margin-bottom:10px">
      <div style="position:relative;margin-bottom:14px">
        <span style="position:absolute;left:12px;top:12px;color:var(--dim)">@</span>
        <input data-u placeholder="username" style="width:100%;height:44px;border-radius:12px;border:1px solid var(--line);background:var(--panel2);color:var(--ink);padding:0 12px 0 28px;font-family:inherit">
      </div>
      <button data-go style="width:100%;height:46px;border-radius:12px;background:var(--grn);color:#fff;font-weight:700;font-family:inherit">${L("Start chatting", "सुरु गर्नुहोस्")}</button>`;
    card.querySelector("[data-go]").onclick = () => {
      const u = msgSanitize(card.querySelector("[data-u]").value);
      const n = card.querySelector("[data-n]").value.trim();
      if (!u || u.length < 3) { toast(L("Username needs 3+ letters (a-z, 0-9)", "Username मा कम्तीमा ३ अक्षर (a-z, 0-9)")); return; }
      msgSaveProfile({ u, n: n || u });
      renderChats();
    };
    view.appendChild(card);
    return;
  }

  /* thread view */
  if (MSGUI.active) {
    const u = MSGUI.active;
    const f = MSG.friends.find((x) => x.u === u) || { u, n: u, e: 0, c: 0 };
    view.appendChild(secRow("msgcir", L("Chats", "च्याटहरू")));
    const head = el("div", "mchead");
    const icon = (svg) => `<span style="display:flex;width:38px;height:38px;border-radius:99px;align-items:center;justify-content:center;color:var(--grn2)">${svg}</span>`;
    const phoneSVG = `<svg width="20" height="20" viewBox="0 0 24 24" fill="currentColor"><path d="M6.62 10.79a15.05 15.05 0 0 0 6.59 6.59l2.2-2.2a1 1 0 0 1 1.02-.24c1.12.37 2.33.57 3.57.57a1 1 0 0 1 1 1V20a1 1 0 0 1-1 1C10.85 21 3 13.15 3 3.5a1 1 0 0 1 1-1H7.5a1 1 0 0 1 1 1c0 1.25.2 2.45.57 3.57a1 1 0 0 1-.25 1.02l-2.2 2.2z"/></svg>`;
    const videoSVG = `<svg width="21" height="21" viewBox="0 0 24 24" fill="currentColor"><path d="M15 8v8H5a2 2 0 0 1-2-2V10a2 2 0 0 1 2-2h10zm2 5.5 4 2.5V8l-4 2.5v3z"/></svg>`;
    head.appendChild((() => { const b = el("button", "iconb"); b.innerHTML = ICONS.back; b.onclick = () => { MSGUI.active = null; MSGUI.panel = null; renderChats(); }; return b; })());
    head.appendChild(msgAvatar(f, 40));
    const fi = el("div", "mfi");
    fi.innerHTML = `<b>${f.n}</b><span class="st ${msgIsOnline(u) ? "on" : ""}">${msgIsOnline(u) ? L("Online", "अनलाइन") : L("Offline", "अफलाइन")}</span>`;
    fi.style.cursor = "pointer";
    fi.onclick = () => { goTab("friends", true); MSGUI.tab = "friends"; };
    head.appendChild(fi);
    const bA = el("button", "iconb"); bA.innerHTML = phoneSVG; bA.title = L("Audio call", "अडियो कल"); bA.onclick = () => msgDial(f, false);
    const bV = el("button", "iconb"); bV.innerHTML = videoSVG; bV.title = L("Video call", "भिडियो कल"); bV.onclick = () => msgDial(f, true);
    head.append(bA, bV);
    view.appendChild(head);

    /* messages */
    const box = el("div", "mmsgs");
    const msgs = msgMsgs(u);
    const fmtDay = (ts) => {
      const d = new Date(ts), today = new Date(), y = new Date(today); y.setDate(today.getDate() - 1);
      if (d.toDateString() === today.toDateString()) return L("Today", "आज");
      if (d.toDateString() === y.toDateString()) return L("Yesterday", "हिजो");
      return d.toLocaleDateString([], { month: "short", day: "numeric" });
    };
    msgs.forEach((m, i) => {
      if (i === 0 || fmtDay(msgs[i - 1]?.ts) !== fmtDay(m.ts)) {
        box.appendChild(el("div", "mday", fmtDay(m.ts)));
      }
      const mine = m.mine === true;
      const time = new Date(m.ts).toLocaleTimeString([], { hour: "2-digit", minute: "2-digit" });
      if (m.kind === "sticker") {
        const w = el("div", mine ? "bubimg" : "bubimg you");
        const s = el("div", "stk");
        s.innerHTML = MSG_STICKERS[((m.s % MSG_STICKERS.length) + MSG_STICKERS.length) % MSG_STICKERS.length];
        w.appendChild(s);
        box.appendChild(w);
        return;
      }
      if (m.kind === "image") {
        const w = el("div", "bubimg " + (mine ? "me" : "you"));
        const img = el("img");
        img.style.maxHeight = "280px";
        img.alt = m.name || "photo";
        msgMediaURL(m.mid).then((url) => { if (url) img.src = url; });
        w.appendChild(img);
        w.appendChild(el("div", "mprog", `${msgFmtSize(m.size)} · ${time}`));
        box.appendChild(w);
        return;
      }
      if (m.kind === "video") {
        const w = el("div", "bubimg " + (mine ? "me" : "you"));
        const v = el("video");
        v.controls = true; v.playsInline = true;
        msgMediaURL(m.mid).then((url) => { if (url) v.src = url; });
        w.appendChild(v);
        w.appendChild(el("div", "mprog", `${msgFmtSize(m.size)} · ${time}`));
        box.appendChild(w);
        return;
      }
      if (m.kind === "audio") {
        const b = el("div", "bub2 " + (mine ? "me" : "you"));
        b.innerHTML = `🎤 <audio controls style="height:36px;max-width:210px;vertical-align:middle"></audio><time>${msgFmtSize(m.size)} · ${time}</time>`;
        msgMediaURL(m.mid).then((url) => { if (url) b.querySelector("audio").src = url; });
        box.appendChild(b);
        return;
      }
      if (m.kind === "file") {
        const b = el("div", "bub2 " + (mine ? "me" : "you"));
        b.innerHTML = `📄 <b>${(m.name || "file").slice(0, 34)}</b><br><time>${msgFmtSize(m.size)} · ${time}</time>`;
        const a = el("a");
        a.textContent = L("Save", "सेभ");
        a.style.cssText = "font-size:11px;color:inherit;text-decoration:underline;font-weight:700;margin-left:8px";
        msgMediaURL(m.mid).then((url) => { if (url) { a.href = url; a.download = m.name || "file"; } });
        b.appendChild(a);
        box.appendChild(b);
        return;
      }
      const big = msgIsEmojiOnly(m.text);
      if (big) {
        const w = el("div", mine ? "bubimg" : "bubimg you");
        w.appendChild(el("div", "bigemoji", m.text));
        box.appendChild(w);
        return;
      }
      const b = el("div", "bub2 " + (mine ? "me" : "you"));
      b.innerHTML = `${escapeHtml(m.text)}<time>${time}</time>`;
      box.appendChild(b);
    });
    requestAnimationFrame(() => { box.scrollTop = box.scrollHeight; });
    view.appendChild(box);

    /* panels */
    if (MSGUI.panel === "emoji") {
      const pn = el("div", "mpanel");
      pn.style.flexWrap = "wrap";
      MSG_EMOJI.forEach((group) => {
        group.split(" ").filter(Boolean).forEach((em) => {
          const b = el("button", "em", em);
          b.onclick = () => { const inp = view.querySelector(".mcomp input"); inp.value = (inp.value || "") + em; inp.focus(); };
          pn.appendChild(b);
        });
      });
      view.appendChild(pn);
    }
    if (MSGUI.panel === "sticker") {
      const pn = el("div", "mpanel stickers");
      MSG_STICKERS.forEach((svg, i) => {
        const b = el("button", "stk");
        b.innerHTML = svg;
        b.onclick = () => { if (msgSendSticker(u, i)) { MSGUI.panel = null; renderChats(); } };
        pn.appendChild(b);
      });
      view.appendChild(pn);
    }
    if (MSGUI.panel === "attach") {
      const pn = el("div", "mpanel");
      const mk = (label, accept, ic) => {
        const b = el("button", "attitem");
        b.innerHTML = `${ic}<span>${label}</span>`;
        b.onclick = () => {
          const inp = document.createElement("input");
          inp.type = "file";
          if (accept) inp.accept = accept;
          inp.onchange = async () => {
            const file = inp.files[0];
            if (file && await msgSendFile(u, file)) { MSGUI.panel = null; renderChats(); }
            else if (file) toast(L("File is larger than 30 MB", "फाइल ३० MB भन्दा ठूलो छ"));
          };
          inp.click();
        };
        return b;
      };
      pn.append(
        mk(L("Photo", "तस्बिर"), "image/*", "🖼️"),
        mk(L("Video", "भिडियो"), "video/*", "🎬"),
        mk(L("Audio", "अडियो"), "audio/*", "🎤"),
        mk(L("File", "फाइल"), "", "📄"),
        (() => { const b = el("button", "attitem"); b.innerHTML = `✨<span>${L("Sticker", "स्टिकर")}</span>`; b.onclick = () => { MSGUI.panel = "sticker"; renderChats(); }; return b; })()
      );
      view.appendChild(pn);
    }

    /* composer */
    const comp = el("div", "mcomp");
    const plus = el("button", "", "＋");
    plus.style.fontSize = "24px";
    plus.onclick = () => { MSGUI.panel = MSGUI.panel === "attach" ? null : "attach"; renderChats(); };
    const emo = el("button", "", "😊");
    emo.style.fontSize = "22px";
    emo.onclick = () => { MSGUI.panel = MSGUI.panel === "emoji" ? null : "emoji"; renderChats(); };
    const inp = el("input");
    inp.placeholder = L("Message…", "सन्देश…");
    inp.onkeydown = (e) => { if (e.key === "Enter") { e.preventDefault(); send(); } };
    const send = () => {
      const t = inp.value.trim();
      if (!t) return;
      if (msgSendText(u, t)) { inp.value = ""; renderChats(); }
    };
    const sb = el("button", "send", "➤");
    sb.onclick = send;
    comp.append(plus, emo, inp, sb);
    view.appendChild(comp);
    return;
  }

  /* chat list */
  view.appendChild(secRow("msgcir", L("Chats", "च्याटहरू")));
  const toprow = el("div");
  toprow.style.cssText = "display:flex;justify-content:flex-end;gap:10px;margin:-26px 0 12px";
  const profBtn = el("button", "chip", L("My profile", "मेरो प्रोफाइल"));
  profBtn.onclick = () => msgProfileEditor();
  toprow.appendChild(profBtn);
  view.appendChild(toprow);

  const srch = el("input");
  srch.placeholder = L("Search friends…", "साथी खोज्नुहोस्…");
  srch.style.cssText = "width:100%;height:44px;border-radius:14px;border:1px solid var(--line);background:var(--panel2);color:var(--ink);padding:0 14px;font-size:14px;font-family:inherit;margin-bottom:10px;outline:none";
  srch.value = MSGUI.chatsSearch;
  srch.oninput = () => { MSGUI.chatsSearch = srch.value; renderChatList(); };
  view.appendChild(srch);

  const listWrap = el("div");
  view.appendChild(listWrap);
  function renderChatList() {
    listWrap.innerHTML = "";
    const q = MSGUI.chatsSearch.trim().toLowerCase();
    const rows = [...MSG.friends]
      .filter((f) => !q || (f.n || "").toLowerCase().includes(q) || (f.u || "").toLowerCase().includes(q))
      .sort((a, b) => {
        const am = msgMsgs(a.u), bm = msgMsgs(b.u);
        return (bm[bm.length - 1]?.ts || 0) - (am[am.length - 1]?.ts || 0);
      });
    if (!MSG.friends.length) {
      const empty = el("div");
      empty.style.cssText = "text-align:center;padding:40px 16px;color:var(--dim)";
      empty.innerHTML = `<div style="font-size:40px;margin-bottom:10px">💬</div>
        <p style="font-size:13.5px;margin:0 0 14px">${L("No friends yet — open the Friends tab and send a request by @username.", "साथी छैन — Friends ट्याबमा गएर @username ले अनुरोध पठाउनुहोस्।")}</p>`;
      const go = el("button", "chip", L("Go to Friends", "साथीहरूमा जानुहोस्"));
      go.style.margin = "0 auto";
      go.onclick = () => goTab("friends", true);
      empty.appendChild(go);
      listWrap.appendChild(empty);
      return;
    }
    rows.forEach((f) => {
      const msgs = msgMsgs(f.u);
      const last = msgs[msgs.length - 1];
      const unread = msgUnread(f.u);
      const row = el("div", "msrrow");
      row.appendChild(msgAvatar(f));
      const fi = el("div", "mfi");
      fi.innerHTML = `<b>${f.n}</b><span>${last ? msgPreview(last) : `@${f.u}`}</span>`;
      row.appendChild(fi);
      const side = el("div", "mside");
      side.innerHTML = `<time>${last ? msgFmtListTime(last.ts) : ""}</time>${unread ? `<span class="munread">${unread}</span>` : ""}`;
      row.appendChild(side);
      row.onclick = () => { MSGUI.active = f.u; MSGUI.panel = null; msgMarkRead(f.u); renderChats(); };
      listWrap.appendChild(row);
    });
    if (!rows.length) listWrap.appendChild(el("p", "note", L("No friends match your search.", "कुनै साथी भेटिएन।")));
  }
  renderChatList();
}

/* ── FRIENDS TAB ── */
function renderFriends(){
  curTab="friends"; syncTabbar();
  document.getElementById("subnav").innerHTML="";
  view.innerHTML="";
  scrollWrap().scrollTop=0;
  MSG_uiNotify = () => { if (curTab === "friends") { clearTimeout(MSGUI._t); MSGUI._t = setTimeout(renderFriends, 150); } };

  const profile = MSG.profile;
  if (!profile?.u || profile.needsUsername) {
    view.appendChild(secRow("users", L("Friends", "साथीहरू")));
    const p = el("p", "note", L("Create your chat profile in the Chats tab first.", "पहिले Chats ट्याबमा च्याट प्रोफाइल बनाउनुहोस्।"));
    const go = el("button", "chip", L("Go to Chats", "च्याटमा जानुहोस्"));
    go.onclick = () => goTab("chats", true);
    view.append(p, go);
    return;
  }

  view.appendChild(secRow("users", L("Friends", "साथीहरू")));

  /* my profile card */
  const card = el("div", "mycard");
  card.appendChild(msgAvatar(profile, 54));
  const fi = el("div", "mfi");
  fi.innerHTML = `<b>${profile.n || profile.u}</b><span>@${profile.u}${profile.s ? ` · ${profile.s}` : ""}</span>`;
  card.appendChild(fi);
  const edit = el("button", "minib", L("Edit", "सम्पादन"));
  edit.onclick = () => msgProfileEditor();
  card.appendChild(edit);
  view.appendChild(card);

  /* add by username */
  const addrow = el("div", "addrow");
  const inp = el("input");
  inp.placeholder = "username";
  inp.onkeydown = (e) => { if (e.key === "Enter") addBtn.click(); };
  const addBtn = el("button", "", `＋ ${L("Add", "थप्नुहोस्")}`);
  addBtn.onclick = async () => {
    const u = inp.value.replace(/^@/, "").trim();
    if (!u) return;
    addBtn.disabled = true;
    const res = await msgAddFriendRequest(u);
    addBtn.disabled = false;
    if (res.ok) { toast(L(`Request sent to @${u}`, `@${u} लाई अनुरोध पठाइयो`)); inp.value = ""; }
    else {
      const msgs = {
        "offline": [L("That friend is not online right now", "साथी अहिले अनलाइन छैन")],
        "already": [L("Already friends", "पहिले नै साथी")],
        "self": [L("That is your own username", "तपाईंकै username हो")],
        "bad-name": [L("3+ letters (a-z, 0-9)", "कम्तीमा ३ अक्षर (a-z, 0-9)")],
        "not-ready": [L("Still connecting — try again shortly", "जडान हुँदैछ — अलिकति पछि")],
      };
      toast((msgs[res.err] || [L("Could not send the request", "अनुरोध पठाउन सकिएन")])[0]);
    }
  };
  addrow.append(inp, addBtn);
  view.appendChild(addrow);

  /* section tabs */
  const seg = el("div", "segrow");
  const fBtn = el("button", MSGUI.tab === "friends" ? "on" : "", `${L("Friends", "साथीहरू")} ${MSG.friends.length}`);
  fBtn.onclick = () => { MSGUI.tab = "friends"; renderFriends(); };
  const rBtn = el("button", MSGUI.tab === "requests" ? "on" : "", `${L("Requests", "अनुरोध")} ${MSG.reqIn.length}`);
  rBtn.onclick = () => { MSGUI.tab = "requests"; renderFriends(); };
  seg.append(fBtn, rBtn);
  view.appendChild(seg);

  if (MSGUI.tab === "requests") {
    if (!MSG.reqIn.length) {
      view.appendChild(el("p", "note", L("No pending requests.", "कुनै अनुरोध छैन।")));
    } else {
      MSG.reqIn.forEach((r) => {
        const row = el("div", "msrrow");
        row.appendChild(msgAvatar(r));
        const fi = el("div", "mfi");
        fi.innerHTML = `<b>${r.n}</b><span>@${r.u}</span>`;
        row.appendChild(fi);
        const yes = el("button", "minib", "✓");
        yes.style.cssText = "background:var(--grnsoft);color:var(--grn2);font-weight:800";
        yes.onclick = () => { msgAcceptReq(r.u); toast(L("Friend added", "साथी थपियो")); };
        const no = el("button", "minib", "✕");
        no.onclick = () => msgDeclineReq(r.u);
        row.append(yes, no);
        view.appendChild(row);
      });
    }
    return;
  }

  if (!MSG.friends.length) {
    view.appendChild(el("p", "note", L("No friends yet — add one by @username above.", "साथी छैन — माथि @username ले थप्नुहोस्।")));
    return;
  }
  const phoneSVG = `<svg width="17" height="17" viewBox="0 0 24 24" fill="currentColor"><path d="M6.62 10.79a15.05 15.05 0 0 0 6.59 6.59l2.2-2.2a1 1 0 0 1 1.02-.24c1.12.37 2.33.57 3.57.57a1 1 0 0 1 1 1V20a1 1 0 0 1-1 1C10.85 21 3 13.15 3 3.5a1 1 0 0 1 1-1H7.5a1 1 0 0 1 1 1c0 1.25.2 2.45.57 3.57a1 1 0 0 1-.25 1.02l-2.2 2.2z"/></svg>`;
  const videoSVG = `<svg width="18" height="18" viewBox="0 0 24 24" fill="currentColor"><path d="M15 8v8H5a2 2 0 0 1-2-2V10a2 2 0 0 1 2-2h10zm2 5.5 4 2.5V8l-4 2.5v3z"/></svg>`;
  MSG.friends.forEach((f) => {
    const row = el("div", "msrrow");
    row.appendChild(msgAvatar(f));
    const fi = el("div", "mfi");
    fi.innerHTML = `<b>${f.n}</b><span class="${msgIsOnline(f.u) ? "" : ""}" style="color:${msgIsOnline(f.u) ? "var(--grn2)" : "var(--dim)"}">@${f.u}${msgIsOnline(f.u) ? ` · ${L("Online", "अनलाइन")}` : ""}</span>`;
    row.appendChild(fi);
    const chat = el("button", "minib", L("Chat", "च्याट"));
    chat.onclick = () => { MSGUI.active = f.u; msgMarkRead(f.u); goTab("chats", true); };
    const callB = el("button", "minib", phoneSVG);
    callB.style.color = "var(--grn2)";
    callB.title = L("Audio call", "अडियो कल");
    callB.onclick = () => msgDial(f, false);
    const vidB = el("button", "minib", videoSVG);
    vidB.style.color = "var(--grn2)";
    vidB.title = L("Video call", "भिडियो कल");
    vidB.onclick = () => msgDial(f, true);
    const rm = el("button", "minib", "🗑");
    rm.title = L("Remove", "हटाउनुहोस्");
    rm.onclick = () => { if (confirm(L(`Remove ${f.n}?`, `${f.n} लाई हटाउने?`))) msgRemoveFriend(f.u); };
    row.append(chat, callB, vidB, rm);
    view.appendChild(row);
  });
}
