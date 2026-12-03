import { useState, useEffect, useRef, useCallback, useMemo } from "react";
import {
  Search, MessageCircle, ArrowLeft, Users, Phone, Video as VideoIcon,
  SendHorizonal, Plus, Smile, Paperclip, X, Image as ImageIcon, Film,
  FileText, Mic2, Loader2, ChevronLeft, Settings2, Download, Play, UserPlus,
} from "lucide-react";
import { cn } from "@/lib/utils";
import { toast } from "sonner";
import { Input } from "@/components/ui/input";
import {
  initChat, onChat, getProfile, saveProfile, getFriends, getMessages, markRead,
  unreadCount, sendText, sendSticker, sendFile, mediaURL, isOnline, getRequests,
  acceptRequest, declineRequest, sendFriendRequest, clearHistory, AVATAR_EMOJIS, AVATAR_COLORS,
} from "@/lib/p2pChat";
import { STICKERS, EMOJI_GROUPS, isEmojiOnly, stickerSVG } from "@/lib/stickers";
import { useFitHeight } from "@/lib/use-fit-height";

// Messenger-style chat: local P2P identity, chat list, thread with photos,
// videos, audio, files, emojis and stickers. All over the p2pChat engine.
export default function MessengerTab({ currentUser, language, initialChat, onGoToFriends }) {
  const isNe = language === "ne";
  const [tick, setTick] = useState(0);            // engine event pump
  const [active, setActive] = useState(null);     // friend username
  const [query, setQuery] = useState("");
  const [draft, setDraft] = useState("");
  const [panel, setPanel] = useState(null);       // null | "emoji" | "sticker" | "attach" | "profile"
  const [sending, setSending] = useState(false);
  const [prog, setProg] = useState({});           // mid -> {got, size, outgoing}
  const [editProfile, setEditProfile] = useState(false);
  const fitRef = useRef(null);
  const fitH = useFitHeight(fitRef, active || "list");
  const profile = getProfile();
  const friends = getFriends();
  const reqCount = getRequests().length;
  const [media, setMedia] = useState({});         // mid -> object URL
  const endRef = useRef(null);
  const fileInputRef = useRef(null);
  const fileKindRef = useRef("file");
  const activeRef = useRef(null);
  activeRef.current = active;

  // Boot the engine and pump events into render.
  useEffect(() => { initChat(currentUser); }, [currentUser?.id]);

  useEffect(() => {
    const offs = [
      onChat("message", () => setTick((t) => t + 1)),
      onChat("friends", () => setTick((t) => t + 1)),
      onChat("presence", () => setTick((t) => t + 1)),
      onChat("unread", ({ u, n }) => { if (activeRef.current === u && n > 0) markRead(u); setTick((t) => t + 1); }),
      onChat("req", () => setTick((t) => t + 1)),
      onChat("progress", ({ mid, got, size }) => setProg((p) => ({ ...p, [mid]: { got, size } }))),
      onChat("offline-peer", ({ u }) => {
        toast.error(isNe ? `${u} अहिले अनलाइन छैन` : `${u} is not online right now`);
      }),
      onChat("ready", () => setTick((t) => t + 1)),
    ];
    return () => offs.forEach((off) => off());
  }, [isNe]);

  // Resolve media object URLs for the open chat (images/videos/audio/files).
  useEffect(() => {
    let alive = true;
    if (!active) return;
    getMessages(active).forEach(async (m) => {
      if (m.kind !== "text" && m.kind !== "sticker" && !media[m.mid]) {
        const url = await mediaURL(m.mid);
        if (alive && url) setMedia((prev) => ({ ...prev, [m.mid]: url }));
      }
    });
    return () => { alive = false; };
  }, [active, tick]);

  // Auto-scroll to newest message
  useEffect(() => {
    if (active) endRef.current?.scrollIntoView({ block: "end" });
  }, [tick, active, media]);

  // Open chat passed from FriendsTab / elsewhere
  useEffect(() => {
    if (initialChat?.userId) {
      initChat(currentUser);
      setActive(initialChat.userId);
      markRead(initialChat.userId);
      setPanel(null);
    }
  }, [initialChat?.userId]);

  const openChat = (u) => { setActive(u); markRead(u); setPanel(null); };
  const closeChat = () => { setActive(null); setPanel(null); };

  const doSend = () => {
    const t = draft.trim();
    if (!t || !active) return;
    if (sendText(active, t)) setDraft("");
    else setDraft(t);
  };

  const pickFile = (kind) => {
    fileKindRef.current = kind;
    setPanel(null);
    setTimeout(() => fileInputRef.current?.click(), 120);
  };

  const onFilePicked = async (e) => {
    const f = e.target.files?.[0];
    e.target.value = "";
    if (!f || !active) return;
    setSending(true);
    const res = await sendFile(active, f);
    setSending(false);
    if (!res.ok) {
      const msgs = {
        "too-big": ["File is larger than 30 MB", "फाइल ३० MB भन्दा ठूलो छ"],
        "offline": ["Friend is not online right now", "साथी अहिले अनलाइन छैन"],
      };
      const m = msgs[res.err] || ["Could not send the file", "फाइल पठाउन सकिएन"];
      toast.error(isNe ? m[1] : m[0]);
    }
  };

  // ── onboarding: pick a username before anything else ────────────────────────
  if (!profile?.u || profile.needsUsername) {
    return <ChatOnboarding isNe={isNe} currentUser={currentUser} onDone={() => setTick((t) => t + 1)} />;
  }

  // ── conversation view ────────────────────────────────────────────────────────
  if (active) {
    const friend = friends.find((f) => f.u === active) || { u: active, n: active, e: 0, c: 0 };
    return (
      <div
        ref={fitRef}
        className="max-w-2xl mx-auto flex flex-col min-h-0"
        style={fitH ? { height: `${fitH}px` } : { height: "calc(100dvh - 105px)" }}
      >
        {/* Header — avatar, name, presence, call buttons (mockup style) */}
        <div className="flex items-center gap-2 px-2 py-2.5 border-b border-border/50 bg-background/95">
          <button onClick={closeChat} className="p-2 rounded-lg hover:bg-muted text-muted-foreground">
            <ChevronLeft className="w-6 h-6" />
          </button>
          <div
            className="w-10 h-10 rounded-full flex items-center justify-center text-lg shrink-0"
            style={{ background: `${AVATAR_COLORS[friend.c % AVATAR_COLORS.length]}22` }}
          >
            {AVATAR_EMOJIS[friend.e % AVATAR_EMOJIS.length]}
          </div>
          <div className="flex-1 min-w-0">
            <p className="text-[15px] font-body font-semibold truncate">{friend.n}</p>
            <p className={cn("text-[11px] font-body truncate", isOnline(active) ? "text-green-600" : "text-muted-foreground")}>
              {isOnline(active) ? (isNe ? "अनलाइन" : "Online") : (isNe ? "अफलाइन" : "Offline")}
            </p>
          </div>
          <button
            onClick={() => window.dispatchEvent(new CustomEvent("sc-call", { detail: { friend, video: false } }))}
            className="p-2.5 rounded-full text-blue-500 hover:bg-blue-500/10 transition-colors" title="Audio call"
          >
            <Phone className="w-5 h-5" />
          </button>
          <button
            onClick={() => window.dispatchEvent(new CustomEvent("sc-call", { detail: { friend, video: true } }))}
            className="p-2.5 rounded-full text-blue-500 hover:bg-blue-500/10 transition-colors" title="Video call"
          >
            <VideoIcon className="w-5 h-5" />
          </button>
        </div>

        {/* Messages */}
        <div className="flex-1 overflow-y-auto px-3 py-3 overscroll-contain" style={{ WebkitOverflowScrolling: "touch" }}>
          <ChatThread u={active} media={media} prog={prog} isNe={isNe} endRef={endRef} />
        </div>

        {/* Emoji / sticker panel */}
        {panel === "emoji" && (
          <EmojiPanel onPick={(em) => setDraft((d) => d + em)} onClose={() => setPanel(null)} />
        )}
        {panel === "sticker" && (
          <div className="border-t border-border/50 p-3 grid grid-cols-6 gap-2 max-h-44 overflow-y-auto">
            {STICKERS.map((s, i) => (
              <button
                key={s.n}
                onClick={() => { if (sendSticker(active, i)) setPanel(null); }}
                className="p-1.5 rounded-xl hover:bg-muted active:scale-95 transition-all"
                dangerouslySetInnerHTML={{ __html: s.svg }}
                title={s.n}
              />
            ))}
          </div>
        )}
        {panel === "attach" && (
          <div className="border-t border-border/50 p-3 flex items-center gap-2 overflow-x-auto">
            <AttachBtn icon={ImageIcon} label={isNe ? "तस्बिर" : "Photo"} color="text-purple-500 bg-purple-500/10" onClick={() => pickFile("image")} />
            <AttachBtn icon={Film} label={isNe ? "भिडियो" : "Video"} color="text-red-500 bg-red-500/10" onClick={() => pickFile("video")} />
            <AttachBtn icon={Mic2} label={isNe ? "अडियो" : "Audio"} color="text-orange-500 bg-orange-500/10" onClick={() => pickFile("audio")} accept="audio/*" />
            <AttachBtn icon={FileText} label={isNe ? "फाइल" : "File"} color="text-blue-500 bg-blue-500/10" onClick={() => pickFile("file")} />
            <AttachBtn icon={Smile} label={isNe ? "स्टिकर" : "Sticker"} color="text-pink-500 bg-pink-500/10" onClick={() => setPanel("sticker")} />
          </div>
        )}

        {/* Composer — ⊕ field 😊 send (mockup) */}
        <div className="flex items-end gap-1.5 px-2 py-2 border-t border-border/50 bg-background/95">
          <button
            onClick={() => setPanel(panel === "attach" ? null : "attach")}
            className={cn("p-2.5 rounded-full transition-colors", panel === "attach" ? "bg-blue-500/10 text-blue-500" : "text-blue-500 hover:bg-muted")}
            title="Attach"
          >
            <Plus className="w-6 h-6" />
          </button>
          <button
            onClick={() => setPanel(panel === "emoji" ? null : "emoji")}
            className={cn("p-2.5 rounded-full transition-colors", panel === "emoji" ? "bg-blue-500/10 text-blue-500" : "text-blue-500 hover:bg-muted")}
            title="Emoji"
          >
            <Smile className="w-6 h-6" />
          </button>
          <Input
            value={draft}
            onChange={(e) => setDraft(e.target.value)}
            onKeyDown={(e) => { if (e.key === "Enter" && !e.shiftKey) { e.preventDefault(); doSend(); } }}
            placeholder={isNe ? "सन्देश..." : "Aa"}
            className="flex-1 h-11 font-body text-[15px] rounded-full bg-muted/40 border-border/40"
          />
          <button
            onClick={doSend}
            disabled={!draft.trim()}
            className={cn(
              "p-2.5 rounded-full transition-all shrink-0",
              draft.trim() ? "bg-blue-500 text-white shadow-sm" : "text-blue-500 hover:bg-muted"
            )}
            title="Send"
          >
            {draft.trim() ? <SendHorizonal className="w-5 h-5" /> : <Plus className="w-6 h-6 rotate-45" />}
          </button>
        </div>

        <input ref={fileInputRef} type="file" className="hidden" onChange={onFilePicked} />
      </div>
    );
  }

  // ── chat list view ───────────────────────────────────────────────────────────
  const rows = friends
    .filter((f) => {
      if (!query.trim()) return true;
      const q = query.toLowerCase();
      return (f.n || "").toLowerCase().includes(q) || (f.u || "").toLowerCase().includes(q);
    })
    .sort((a, b) => {
      const am = getMessages(a.u), bm = getMessages(b.u);
      return (bm[bm.length - 1]?.ts || 0) - (am[am.length - 1]?.ts || 0);
    });

  return (
    <div className="max-w-2xl mx-auto px-3 py-3 pb-24">
      <div className="flex items-center justify-between mb-3">
        <h2 className="font-display text-lg font-semibold">{isNe ? "च्याटहरू" : "Chats"}</h2>
        <div className="flex items-center gap-2">
          <button onClick={() => setEditProfile(true)} className="p-2 rounded-lg text-muted-foreground hover:bg-muted" title="My profile">
            <Settings2 className="w-5 h-5" />
          </button>
          <button
            onClick={onGoToFriends}
            className="flex items-center gap-1.5 text-xs font-body text-blue-600 hover:underline"
          >
            <UserPlus className="w-4 h-4" />
            {isNe ? "साथीहरू" : "Friends"}
            {reqCount > 0 && (
              <span className="min-w-[18px] h-[18px] px-1 rounded-full bg-red-500 text-white text-[10px] font-bold flex items-center justify-center">
                {reqCount}
              </span>
            )}
          </button>
        </div>
      </div>

      <div className="relative mb-3">
        <Search className="absolute left-3 top-1/2 -translate-y-1/2 w-4 h-4 text-muted-foreground" />
        <Input
          placeholder={isNe ? "साथी खोज्नुहोस्..." : "Search friends..."}
          value={query}
          onChange={(e) => setQuery(e.target.value)}
          className="pl-9 font-body text-sm rounded-full bg-muted/30"
        />
      </div>

      {friends.length === 0 ? (
        <div className="text-center py-14 text-muted-foreground">
          <MessageCircle className="w-12 h-12 mx-auto mb-3 opacity-25" />
          <p className="text-sm font-body mb-4 px-6">
            {isNe ? "च्याट गर्न पहिले साथी थप्नुहोस् — साथीहरू ट्याबमा गएर @username ले अनुरोध पठाउनुहोस्।"
                 : "Add a friend first — open the Friends tab and send a request by @username."}
          </p>
          <button
            onClick={onGoToFriends}
            className="mx-auto flex items-center gap-2 px-4 py-2.5 rounded-full bg-blue-500 text-white text-sm font-body font-semibold"
          >
            <Users className="w-4 h-4" />
            {isNe ? "साथीहरूमा जानुहोस्" : "Go to Friends"}
          </button>
        </div>
      ) : rows.length === 0 ? (
        <p className="text-center py-8 text-sm font-body text-muted-foreground">
          {isNe ? "कुनै साथी भेटिएन।" : "No friends match your search."}
        </p>
      ) : (
        <div className="space-y-1">
          {rows.map((f) => {
            const msgs = getMessages(f.u);
            const last = msgs[msgs.length - 1];
            const unread = unreadCount(f.u);
            return (
              <button
                key={f.u}
                onClick={() => openChat(f.u)}
                className="w-full flex items-center gap-3 px-3 py-2.5 rounded-2xl hover:bg-muted/40 active:bg-muted/70 transition-colors text-left"
              >
                <div className="relative shrink-0">
                  <div
                    className="w-12 h-12 rounded-full flex items-center justify-center text-xl"
                    style={{ background: `${AVATAR_COLORS[f.c % AVATAR_COLORS.length]}22` }}
                  >
                    {AVATAR_EMOJIS[f.e % AVATAR_EMOJIS.length]}
                  </div>
                  {isOnline(f.u) && (
                    <span className="absolute bottom-0 right-0 w-3.5 h-3.5 rounded-full bg-green-500 border-2 border-background" />
                  )}
                </div>
                <div className="flex-1 min-w-0">
                  <div className="flex items-center justify-between gap-2">
                    <p className="text-[15px] font-body font-semibold truncate">{f.n}</p>
                    <p className="text-[11px] text-muted-foreground font-body shrink-0">
                      {last ? fmtListTime(last.ts, isNe) : ""}
                    </p>
                  </div>
                  <div className="flex items-center justify-between gap-2">
                    <p className="text-[13px] text-muted-foreground font-body truncate">
                      {last ? previewOf(last, media, isNe) : `@${f.u}`}
                    </p>
                    {unread > 0 && (
                      <span className="shrink-0 min-w-[20px] h-5 px-1.5 rounded-full bg-blue-500 text-white text-[11px] font-body font-bold flex items-center justify-center">
                        {unread}
                      </span>
                    )}
                  </div>
                </div>
              </button>
            );
          })}
        </div>
      )}

      {editProfile && <ProfileEditor isNe={isNe} onClose={() => setEditProfile(false)} />}
    </div>
  );
}

// ── helpers ───────────────────────────────────────────────────────────────────
function fmtListTime(ts, isNe) {
  try {
    const d = new Date(ts);
    const today = new Date();
    if (d.toDateString() === today.toDateString()) {
      return d.toLocaleTimeString([], { hour: "2-digit", minute: "2-digit" });
    }
    return d.toLocaleDateString([], { month: "short", day: "numeric" });
  } catch { return ""; }
}

function previewOf(m, media, isNe) {
  switch (m.kind) {
    case "text": return m.text;
    case "sticker": return isNe ? "स्टिकर" : "Sticker";
    case "image": return isNe ? "📷 तस्बिर" : "📷 Photo";
    case "video": return isNe ? "🎬 भिडियो" : "🎬 Video";
    case "audio": return isNe ? "🎤 अडियो" : "🎤 Audio";
    case "file": return `📄 ${m.name || (isNe ? "फाइल" : "File")}`;
    default: return "";
  }
}

function fmtSize(n) {
  if (!n && n !== 0) return "";
  if (n < 1024) return `${n} B`;
  if (n < 1024 * 1024) return `${(n / 1024).toFixed(1)} KB`;
  return `${(n / (1024 * 1024)).toFixed(1)} MB`;
}

// ── thread renderer ───────────────────────────────────────────────────────────
function ChatThread({ u, media, prog, isNe, endRef }) {
  const msgs = getMessages(u);
  const fmtDay = (ts) => {
    const d = new Date(ts);
    const today = new Date(); const yesterday = new Date(today); yesterday.setDate(today.getDate() - 1);
    if (d.toDateString() === today.toDateString()) return isNe ? "आज" : "Today";
    if (d.toDateString() === yesterday.toDateString()) return isNe ? "हिजो" : "Yesterday";
    return d.toLocaleDateString([], { month: "short", day: "numeric" });
  };
  if (!msgs.length) {
    return (
      <div className="text-center py-14 text-muted-foreground">
        <MessageCircle className="w-10 h-10 mx-auto mb-2 opacity-25" />
        <p className="text-sm font-body">{isNe ? "नमस्ते भन्नुहोस्!" : "Say hello!"}</p>
      </div>
    );
  }
  return (
    <div>
      {msgs.map((m, i) => {
        const showDay = i === 0 || fmtDay(msgs[i - 1]?.ts) !== fmtDay(m.ts);
        const p = prog[m.mid];
        const isMine = isOutgoing(m, u);
        const big = m.kind === "text" && isEmojiOnly(m.text);
        return (
          <div key={m.mid}>
            {showDay && (
              <div className="text-center my-3">
                <span className="text-[10px] font-body text-muted-foreground bg-muted/60 rounded-full px-3 py-1">
                  {fmtDay(m.ts)}
                </span>
              </div>
            )}
            <div className={cn("flex mb-1", isMine ? "justify-end" : "justify-start")}>
              <Bubble m={m} mine={isMine} big={big} url={media[m.mid]} prog={p} isNe={isNe} />
            </div>
          </div>
        );
      })}
      <div ref={endRef} />
    </div>
  );
}

// Outgoing = stored locally with an explicit outgoing flag kept in memory only;
// persisted history marks mine messages by pushing them while sending. We stamp
// outgoing messages with `mine: true` at push time inside the engine.
function isOutgoing(m) { return m.mine === true; }

function Bubble({ m, mine, big, url, prog, isNe }) {
  if (m.kind === "sticker") {
    return (
      <div className={cn("px-1 py-1", mine && "order-2")}>
        <div
          className="w-24 h-24"
          dangerouslySetInnerHTML={{ __html: stickerSVG(m.s) }}
          title={STICKERS[((m.s % STICKERS.length) + STICKERS.length) % STICKERS.length].n}
        />
      </div>
    );
  }
  if (m.kind === "image") {
    return (
      <div className="max-w-[78%]">
        {url ? (
          <img src={url} alt={m.name || "photo"} className="rounded-2xl max-h-72 object-contain bg-muted/40" />
        ) : (
          <div className="w-56 h-40 rounded-2xl bg-muted/40 flex items-center justify-center">
            <Loader2 className="w-5 h-5 animate-spin text-muted-foreground" />
          </div>
        )}
        {prog && prog.got < prog.size && (
          <p className="text-[10px] text-muted-foreground mt-1">{fmtSize(prog.got)} / {fmtSize(prog.size)}</p>
        )}
        <p className={cn("text-[10px] mt-0.5", mine ? "text-right text-primary-foreground/60 pr-1" : "text-muted-foreground")}>
          {new Date(m.ts).toLocaleTimeString([], { hour: "2-digit", minute: "2-digit" })}
        </p>
      </div>
    );
  }
  if (m.kind === "video") {
    return (
      <div className="max-w-[85%]">
        {url ? (
          <video src={url} controls playsInline className="rounded-2xl max-h-72 bg-black" />
        ) : (
          <div className="w-56 h-36 rounded-2xl bg-muted/40 flex items-center justify-center">
            <Loader2 className="w-5 h-5 animate-spin text-muted-foreground" />
          </div>
        )}
        {prog && prog.got < prog.size && (
          <p className="text-[10px] text-muted-foreground mt-1">{fmtSize(prog.got)} / {fmtSize(prog.size)}</p>
        )}
        <p className={cn("text-[10px] mt-0.5", mine ? "text-right text-muted-foreground" : "text-muted-foreground")}>
          {fmtSize(m.size)} · {new Date(m.ts).toLocaleTimeString([], { hour: "2-digit", minute: "2-digit" })}
        </p>
      </div>
    );
  }
  if (m.kind === "audio") {
    return (
      <div className={cn("max-w-[80%] rounded-2xl px-3 py-2", mine ? "bg-blue-500 text-white" : "bg-muted")}>
        <div className="flex items-center gap-2">
          <Mic2 className="w-4 h-4 shrink-0" />
          {url ? <audio src={url} controls className="h-9 max-w-[220px]" /> : <Loader2 className="w-4 h-4 animate-spin" />}
        </div>
        <p className={cn("text-[10px] mt-0.5", mine ? "text-white/70" : "text-muted-foreground")}>
          {fmtSize(m.size)}
        </p>
      </div>
    );
  }
  if (m.kind === "file") {
    return (
      <div className={cn("max-w-[80%] rounded-2xl px-3.5 py-2.5", mine ? "bg-blue-500 text-white" : "bg-muted")}>
        <div className="flex items-center gap-2.5">
          <div className={cn("w-9 h-9 rounded-lg flex items-center justify-center shrink-0", mine ? "bg-white/15" : "bg-background/60")}>
            <FileText className="w-4.5 h-4.5" />
          </div>
          <div className="min-w-0 flex-1">
            <p className="text-[13px] font-body font-semibold truncate">{m.name}</p>
            <p className={cn("text-[11px]", mine ? "text-white/70" : "text-muted-foreground")}>{fmtSize(m.size)}</p>
          </div>
          {url && (
            <a href={url} download={m.name} className="p-1.5 rounded-lg hover:bg-black/10" title="Save">
              <Download className="w-4 h-4" />
            </a>
          )}
        </div>
        {prog && prog.got < prog.size && (
          <div className="h-1 rounded-full bg-black/10 mt-2 overflow-hidden">
            <div className="h-full bg-current opacity-60" style={{ width: `${Math.round((prog.got / prog.size) * 100)}%` }} />
          </div>
        )}
      </div>
    );
  }
  // text / emoji
  if (big) {
    return (
      <p className={cn("px-2 text-4xl leading-tight select-none", mine && "order-2")}>{m.text}</p>
    );
  }
  return (
    <div className={cn("max-w-[80%] rounded-2xl px-3.5 py-2", mine ? "bg-blue-500 text-white rounded-br-sm" : "bg-muted text-foreground rounded-bl-sm")}>
      <p className="text-[15px] font-body whitespace-pre-wrap break-words">{m.text}</p>
      <p className={cn("text-[10px] mt-0.5 text-right", mine ? "text-white/60" : "text-muted-foreground")}>
        {new Date(m.ts).toLocaleTimeString([], { hour: "2-digit", minute: "2-digit" })}
      </p>
    </div>
  );
}

function AttachBtn({ icon: Icon, label, color, onClick }) {
  return (
    <button onClick={onClick} className="flex flex-col items-center gap-1.5 px-3 py-2 rounded-2xl hover:bg-muted/60 shrink-0">
      <span className={cn("w-11 h-11 rounded-full flex items-center justify-center", color)}>
        <Icon className="w-5 h-5" />
      </span>
      <span className="text-[10px] font-body text-muted-foreground">{label}</span>
    </button>
  );
}

function EmojiPanel({ onPick, onClose }) {
  const [tab, setTab] = useState(0);
  return (
    <div className="border-t border-border/50 p-2 max-h-52 overflow-y-auto">
      <div className="flex items-center gap-1 mb-2">
        {EMOJI_GROUPS.map((g, i) => (
          <button
            key={g.n}
            onClick={() => setTab(i)}
            className={cn("px-2 py-1 rounded-lg text-[11px] font-body font-semibold", tab === i ? "bg-blue-500/10 text-blue-600" : "text-muted-foreground hover:bg-muted")}
          >
            {g.n}
          </button>
        ))}
        <button onClick={onClose} className="ml-auto p-1 text-muted-foreground hover:text-foreground"><X className="w-4 h-4" /></button>
      </div>
      <div className="grid grid-cols-8 gap-0.5">
        {EMOJI_GROUPS[tab].e.split(" ").filter(Boolean).map((em, i) => (
          <button key={`${em}${i}`} onClick={() => onPick(em)} className="text-[22px] leading-none p-1.5 rounded-lg hover:bg-muted active:scale-90 transition-transform">
            {em}
          </button>
        ))}
      </div>
    </div>
  );
}

// ── onboarding ────────────────────────────────────────────────────────────────
function ChatOnboarding({ isNe, currentUser, onDone }) {
  const suggested = getProfile()?.u || "";
  const [u, setU] = useState(suggested);
  const [name, setName] = useState(getProfile()?.n || currentUser?.full_name || "");
  const [busy, setBusy] = useState(false);
  const save = () => {
    const clean = (v) => v.toLowerCase().replace(/[^a-z0-9_]/g, "").slice(0, 20);
    const cu = clean(u);
    if (cu.length < 3) {
      toast.error(isNe ? "Username कम्तीमा ३ अक्षर (a-z, 0-9)" : "Username needs 3+ letters (a-z, 0-9)");
      return;
    }
    setBusy(true);
    saveProfile({ u: cu, n: name.trim() || cu });
    setBusy(false);
    onDone();
  };
  return (
    <div className="max-w-sm mx-auto px-6 py-12 text-center">
      <div className="w-16 h-16 rounded-full bg-blue-500/10 text-blue-500 flex items-center justify-center mx-auto mb-4">
        <MessageCircle className="w-8 h-8" />
      </div>
      <h3 className="font-display text-lg font-semibold mb-1">{isNe ? "च्याट प्रोफाइल" : "Chat Profile"}</h3>
      <p className="text-[13px] font-body text-muted-foreground mb-5">
        {isNe ? "तपाईंको @username साथीहरूले खोजेर अनुरोध पठाउँछन्।" : "Friends find you by your @username to send requests."}
      </p>
      <div className="space-y-3 text-left">
        <div>
          <label className="text-[11px] font-body font-semibold text-muted-foreground uppercase tracking-wide">Display name</label>
          <Input value={name} onChange={(e) => setName(e.target.value)} placeholder={isNe ? "तपाईंको नाम" : "Your name"} className="mt-1 font-body" />
        </div>
        <div>
          <label className="text-[11px] font-body font-semibold text-muted-foreground uppercase tracking-wide">Username</label>
          <div className="relative mt-1">
            <span className="absolute left-3 top-1/2 -translate-y-1/2 text-muted-foreground font-body">@</span>
            <Input value={u} onChange={(e) => setU(e.target.value)} placeholder="username" className="pl-8 font-body" />
          </div>
        </div>
        <button
          onClick={save}
          disabled={busy}
          className="w-full py-3 rounded-xl bg-blue-500 text-white font-body font-semibold flex items-center justify-center gap-2"
        >
          {busy ? <Loader2 className="w-4 h-4 animate-spin" /> : null}
          {isNe ? "सुरु गर्नुहोस्" : "Start chatting"}
        </button>
        <p className="text-[11px] text-muted-foreground font-body text-center">
          {isNe ? "मेसेजिङ P2P हो — तपाईंका सन्देश यन्त्रहरू बीच सिधै जान्छन्।" : "Messaging is peer-to-peer — messages travel directly between devices."}
        </p>
      </div>
    </div>
  );
}

// ── profile editor ────────────────────────────────────────────────────────────
function ProfileEditor({ isNe, onClose }) {
  const p = getProfile() || {};
  const [n, setN] = useState(p.n || "");
  const [s, setS] = useState(p.s || "");
  const [e, setE] = useState(p.e || 0);
  const [c, setC] = useState(p.c || 0);
  const save = () => {
    saveProfile({ n: n.trim() || p.u, s: s.trim(), e, c });
    onClose();
  };
  return (
    <div className="fixed inset-0 z-[70] flex items-end sm:items-center justify-center bg-black/40" onClick={onClose}>
      <div className="bg-background w-full sm:max-w-sm rounded-t-3xl sm:rounded-3xl p-5" onClick={(ev) => ev.stopPropagation()}>
        <div className="flex items-center justify-between mb-4">
          <h3 className="font-display font-semibold">{isNe ? "मेरो प्रोफाइल" : "My Profile"}</h3>
          <button onClick={onClose} className="p-1 text-muted-foreground"><X className="w-5 h-5" /></button>
        </div>
        <div className="flex items-center gap-3 mb-4">
          <div className="w-14 h-14 rounded-full flex items-center justify-center text-2xl" style={{ background: `${AVATAR_COLORS[c]}22` }}>
            {AVATAR_EMOJIS[e]}
          </div>
          <div className="min-w-0">
            <p className="text-[13px] font-body font-semibold truncate">@{p.u}</p>
            <button
              onClick={() => { try { navigator.clipboard.writeText(`@${p.u}`); toast.success(isNe ? "कपी भयो" : "Copied"); } catch { /* noop */ } }}
              className="text-[11px] text-blue-600 font-body hover:underline"
            >
              {isNe ? "username कपी गर्नुहोस्" : "Copy username"}
            </button>
          </div>
        </div>
        <label className="text-[11px] font-body font-semibold text-muted-foreground uppercase tracking-wide">Avatar</label>
        <div className="grid grid-cols-8 gap-1 my-2">
          {AVATAR_EMOJIS.map((em, i) => (
            <button key={i} onClick={() => setE(i)} className={cn("text-xl p-1.5 rounded-lg", e === i ? "bg-blue-500/15 ring-1 ring-blue-500" : "hover:bg-muted")}>
              {em}
            </button>
          ))}
        </div>
        <label className="text-[11px] font-body font-semibold text-muted-foreground uppercase tracking-wide">Color</label>
        <div className="flex gap-2 my-2">
          {AVATAR_COLORS.map((col, i) => (
            <button key={col} onClick={() => setC(i)} className={cn("w-7 h-7 rounded-full", c === i && "ring-2 ring-offset-2 ring-blue-500")} style={{ background: col }} />
          ))}
        </div>
        <label className="text-[11px] font-body font-semibold text-muted-foreground uppercase tracking-wide">{isNe ? "नाम" : "Name"}</label>
        <Input value={n} onChange={(ev) => setN(ev.target.value)} className="mt-1 mb-3 font-body" />
        <label className="text-[11px] font-body font-semibold text-muted-foreground uppercase tracking-wide">{isNe ? "स्ट्याटस" : "Status"}</label>
        <Input value={s} onChange={(ev) => setS(ev.target.value)} placeholder={isNe ? "उपलब्ध छु" : "Available"} className="mt-1 mb-4 font-body" />
        <button onClick={save} className="w-full py-3 rounded-xl bg-blue-500 text-white font-body font-semibold">
          {isNe ? "सुरक्षित गर्नुहोस्" : "Save profile"}
        </button>
      </div>
    </div>
  );
}
