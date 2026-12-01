const db = globalThis.__B44_DB__ || { auth:{ isAuthenticated: async()=>false, me: async()=>null }, entities:new Proxy({}, { get:()=>({ filter:async()=>[], get:async()=>null, create:async()=>({}), update:async()=>({}), delete:async()=>({}) }) }), integrations:{ Core:{ UploadFile:async()=>({ file_url:'' }) } } };

import { useState, useEffect, useRef, useCallback } from "react";

import { Search, MessageCircle, Loader2, ArrowLeft, Users, Phone, Video as VideoIcon, SendHorizonal } from "lucide-react";
import { cn } from "@/lib/utils";
import { Input } from "@/components/ui/input";
import { toast } from "sonner";
import { loadFriendRequests, getFriends, resolveFriendNames } from "@/lib/friends";

const LAST_READ_PREFIX = "dm_last_read_";
const POLL_ACTIVE_MS = 5000;
const POLL_IDLE_MS = 15000;

// Direct-message chat over the DirectMessage entity (persisted in Base44) with
// polling for new messages, unread counts, and 1:1 audio/video call buttons.
export default function MessengerTab({ currentUser, language, initialChat, onGoToFriends, onStartCall }) {
  const isNe = language === "ne";
  const [friends, setFriends] = useState([]);
  const [loading, setLoading] = useState(true);
  const [searchQuery, setSearchQuery] = useState("");
  const [activeChat, setActiveChat] = useState(null); // friend entry
  const [messages, setMessages] = useState([]);
  const [sending, setSending] = useState(false);
  const [draft, setDraft] = useState("");
  const [unread, setUnread] = useState({}); // friendUserId -> count

  const activeChatRef = useRef(null);
  const messagesEndRef = useRef(null);
  const pollRef = useRef(null);

  activeChatRef.current = activeChat;

  const getUnreadMap = useCallback(() => {
    const map = {};
    try {
      for (let i = 0; i < localStorage.length; i++) {
        const key = localStorage.key(i);
        if (key && key.startsWith(LAST_READ_PREFIX)) {
          map[key.slice(LAST_READ_PREFIX.length)] = localStorage.getItem(key);
        }
      }
    } catch { /* localStorage unavailable */ }
    return map;
  }, []);

  const markChatRead = useCallback((friendUserId) => {
    try {
      localStorage.setItem(`${LAST_READ_PREFIX}${friendUserId}`, new Date().toISOString());
    } catch { /* ignore */ }
  }, []);

  // ── Load friends list + unread counts ────────────────────────────────────────
  const loadChatList = useCallback(async () => {
    if (!currentUser) return;
    try {
      const rows = await loadFriendRequests();
      const base = getFriends(rows, currentUser);
      const enriched = await resolveFriendNames(base);
      setFriends(enriched);

      const unreadMap = getUnreadMap();
      const counts = {};
      let incoming = [];
      try {
        incoming = await db.entities.DirectMessage.filter({ to_user_id: currentUser.id });
      } catch { /* entity may not be provisioned yet */ }
      for (const msg of incoming) {
        const ts = msg.created_date || "";
        const lastRead = unreadMap[msg.from_user_id] || "";
        if (lastRead && new Date(ts) <= new Date(lastRead)) continue;
        counts[msg.from_user_id] = (counts[msg.from_user_id] || 0) + 1;
      }
      setUnread(counts);
    } catch {
      // keep previous list on transient failures
    }
    setLoading(false);
  }, [currentUser, getUnreadMap]);

  // ── Load messages for the active chat ────────────────────────────────────────
  const loadMessages = useCallback(async (friend, { silent = false } = {}) => {
    if (!currentUser || !friend?.userId) return;
    try {
      // Two directional queries instead of $or — more portable across API versions.
      const [sent, received] = await Promise.all([
        db.entities.DirectMessage.filter({ from_user_id: currentUser.id, to_user_id: friend.userId }),
        db.entities.DirectMessage.filter({ from_user_id: friend.userId, to_user_id: currentUser.id }),
      ]);
      const active = activeChatRef.current;
      if (!active || active.userId !== friend.userId) return; // chat switched meanwhile
      const merged = [...(sent || []), ...(received || [])]
        .sort((a, b) => new Date(a.created_date || 0) - new Date(b.created_date || 0));
      setMessages(merged);
      markChatRead(friend.userId);
      // reset this friend's unread badge
      setUnread((prev) => (prev[friend.userId] ? { ...prev, [friend.userId]: 0 } : prev));
    } catch (err) {
      if (!silent) toast.error(isNe ? "सन्देशहरू लोड गर्न सकिएन" : "Could not load messages");
    }
  }, [currentUser, markChatRead, isNe]);

  // Initial load
  useEffect(() => {
    if (!currentUser) return;
    loadChatList();
  }, [currentUser, loadChatList]);

  // Open chat passed from FriendsTab / elsewhere
  useEffect(() => {
    if (initialChat && currentUser) {
      setActiveChat(initialChat);
      loadMessages(initialChat);
    }
  }, [initialChat, currentUser, loadMessages]);

  // Polling: active chat refreshes faster; idle refreshes list + unread counts.
  useEffect(() => {
    if (!currentUser) return undefined;
    const tick = async () => {
      if (activeChatRef.current?.userId) {
        await loadMessages(activeChatRef.current, { silent: true });
      }
      await loadChatList();
    };
    const interval = activeChat ? POLL_ACTIVE_MS : POLL_IDLE_MS;
    const timer = setInterval(tick, interval);
    return () => clearInterval(timer);
  }, [currentUser, activeChat, loadMessages, loadChatList]);

  // Auto-scroll to the newest message
  useEffect(() => {
    messagesEndRef.current?.scrollIntoView({ behavior: "smooth" });
  }, [messages]);

  const openChat = (friend) => {
    setActiveChat(friend);
    setMessages([]);
    loadMessages(friend);
  };

  const closeChat = () => {
    setActiveChat(null);
    setMessages([]);
    loadChatList();
  };

  const sendMessage = async () => {
    const text = draft.trim();
    const friend = activeChat;
    if (!text || !friend?.userId || !currentUser || sending) return;
    setSending(true);
    const optimistic = {
      id: `local-${Date.now()}`,
      from_user_id: currentUser.id,
      to_user_id: friend.userId,
      text,
      created_date: new Date().toISOString(),
      pending: true,
    };
    setMessages((prev) => [...prev, optimistic]);
    setDraft("");
    try {
      const created = await db.entities.DirectMessage.create({
        from_user_id: currentUser.id,
        to_user_id: friend.userId,
        text,
      });
      setMessages((prev) => prev.map((m) => (m.id === optimistic.id ? created : m)));
    } catch {
      setMessages((prev) => prev.filter((m) => m.id !== optimistic.id));
      setDraft(text); // restore the draft so nothing is lost
      toast.error(isNe ? "सन्देश पठाउन सकिएन" : "Message failed to send");
    }
    setSending(false);
  };

  const fmtTime = (ts) => {
    try { return new Date(ts).toLocaleTimeString([], { hour: "2-digit", minute: "2-digit" }); }
    catch { return ""; }
  };
  const fmtDay = (ts) => {
    try {
      const d = new Date(ts);
      const today = new Date();
      const yesterday = new Date(today);
      yesterday.setDate(today.getDate() - 1);
      if (d.toDateString() === today.toDateString()) return isNe ? "आज" : "Today";
      if (d.toDateString() === yesterday.toDateString()) return isNe ? "हिजो" : "Yesterday";
      return d.toLocaleDateString();
    } catch { return ""; }
  };

  if (!currentUser) {
    return (
      <div className="flex flex-col items-center justify-center py-20 px-6 text-center">
        <MessageCircle className="w-12 h-12 text-muted-foreground mb-3 opacity-40" />
        <h3 className="font-display text-lg font-semibold mb-2">
          {isNe ? "साइन इन गर्नुहोस्" : "Sign in Required"}
        </h3>
        <p className="text-sm font-body text-muted-foreground">
          {isNe ? "च्याट गर्न साइन इन गर्नुहोस्।" : "Please sign in to chat with friends."}
        </p>
      </div>
    );
  }

  // ── Chat conversation view ───────────────────────────────────────────────────
  if (activeChat) {
    return (
      <div className="max-w-2xl mx-auto flex flex-col h-[calc(100vh-120px)]">
        {/* Chat header */}
        <div className="flex items-center gap-2 px-2 py-3 border-b border-border/50">
          <button onClick={closeChat} className="p-2 rounded-lg hover:bg-muted text-muted-foreground">
            <ArrowLeft className="w-5 h-5" />
          </button>
          <div className="w-9 h-9 rounded-full bg-accent/20 flex items-center justify-center text-accent font-display font-bold">
            {(activeChat.name || activeChat.email || "?")[0].toUpperCase()}
          </div>
          <div className="flex-1 min-w-0">
            <p className="text-sm font-body font-semibold truncate">{activeChat.name || activeChat.email}</p>
            <p className="text-[11px] text-muted-foreground font-body truncate">{activeChat.email}</p>
          </div>
          {activeChat.userId && (
            <>
              <button
                onClick={() => onStartCall?.(activeChat, { video: false })}
                className="p-2 rounded-lg bg-muted hover:bg-green-100 hover:text-green-700 text-muted-foreground transition-colors"
                title={isNe ? "अडियो कल" : "Audio Call"}
              >
                <Phone className="w-4 h-4" />
              </button>
              <button
                onClick={() => onStartCall?.(activeChat, { video: true })}
                className="p-2 rounded-lg bg-muted hover:bg-blue-100 hover:text-blue-600 text-muted-foreground transition-colors"
                title={isNe ? "भिडियो कल" : "Video Call"}
              >
                <VideoIcon className="w-4 h-4" />
              </button>
            </>
          )}
        </div>

        {/* Messages */}
        <div className="flex-1 overflow-y-auto px-3 py-4 space-y-1">
          {messages.length === 0 ? (
            <div className="text-center py-12 text-muted-foreground">
              <MessageCircle className="w-10 h-10 mx-auto mb-2 opacity-30" />
              <p className="text-sm font-body">
                {isNe ? "पहिलो सन्देश पठाउनुहोस्!" : "Say hello — send the first message!"}
              </p>
            </div>
          ) : (
            messages.map((msg, idx) => {
              const mine = msg.from_user_id === currentUser.id;
              const showDay = idx === 0 || fmtDay(messages[idx - 1]?.created_date) !== fmtDay(msg.created_date);
              return (
                <div key={msg.id || idx}>
                  {showDay && (
                    <div className="text-center my-3">
                      <span className="text-[10px] font-body uppercase tracking-wide text-muted-foreground bg-muted/60 rounded-full px-3 py-1">
                        {fmtDay(msg.created_date)}
                      </span>
                    </div>
                  )}
                  <div className={cn("flex mb-1", mine ? "justify-end" : "justify-start")}>
                    <div
                      className={cn(
                        "max-w-[78%] rounded-2xl px-3.5 py-2 text-sm font-body break-words",
                        mine
                          ? "bg-primary text-primary-foreground rounded-br-sm"
                          : "bg-muted text-foreground rounded-bl-sm"
                      )}
                    >
                      <p className="whitespace-pre-wrap">{msg.text}</p>
                      <p className={cn("text-[10px] mt-0.5 text-right", mine ? "text-primary-foreground/70" : "text-muted-foreground")}>
                        {msg.pending ? (isNe ? "पठाउँदै..." : "Sending...") : fmtTime(msg.created_date)}
                      </p>
                    </div>
                  </div>
                </div>
              );
            })
          )}
          <div ref={messagesEndRef} />
        </div>

        {/* Composer */}
        <div className="flex items-center gap-2 p-3 border-t border-border/50">
          <Input
            value={draft}
            onChange={(e) => setDraft(e.target.value)}
            onKeyDown={(e) => { if (e.key === "Enter" && !e.shiftKey) { e.preventDefault(); sendMessage(); } }}
            placeholder={isNe ? "सन्देश लेख्नुहोस्..." : "Type a message..."}
            className="flex-1 font-body text-sm rounded-full"
          />
          <button
            onClick={sendMessage}
            disabled={sending || !draft.trim() || !activeChat.userId}
            className={cn(
              "w-10 h-10 rounded-full flex items-center justify-center shrink-0 transition-colors",
              draft.trim() && activeChat.userId && !sending
                ? "bg-primary text-primary-foreground hover:bg-primary/90"
                : "bg-muted text-muted-foreground cursor-not-allowed"
            )}
            title={isNe ? "पठाउनुहोस्" : "Send"}
          >
            {sending ? <Loader2 className="w-4 h-4 animate-spin" /> : <SendHorizonal className="w-4 h-4" />}
          </button>
        </div>
      </div>
    );
  }

  // ── Chat list view ───────────────────────────────────────────────────────────
  const filteredFriends = friends.filter((f) => {
    if (!searchQuery.trim()) return true;
    const q = searchQuery.toLowerCase();
    return (f.name || "").toLowerCase().includes(q) || (f.email || "").toLowerCase().includes(q);
  });

  return (
    <div className="max-w-2xl mx-auto px-4 py-4 pb-24">
      <div className="flex items-center justify-between mb-4">
        <h2 className="font-display text-lg font-semibold">
          {isNe ? "च्याटहरू" : "Chats"}
        </h2>
        <button
          onClick={onGoToFriends}
          className="flex items-center gap-1.5 text-xs font-body text-primary hover:underline"
        >
          <Users className="w-3.5 h-3.5" />
          {isNe ? "साथीहरू" : "Friends"}
        </button>
      </div>

      <div className="relative mb-4">
        <Search className="absolute left-3 top-1/2 -translate-y-1/2 w-4 h-4 text-muted-foreground" />
        <Input
          placeholder={isNe ? "साथी खोज्नुहोस्..." : "Search friends..."}
          value={searchQuery}
          onChange={(e) => setSearchQuery(e.target.value)}
          className="pl-9 font-body text-sm rounded-full"
        />
      </div>

      {loading ? (
        <div className="space-y-2">
          {[1, 2, 3].map(i => <div key={i} className="h-16 bg-muted rounded-xl animate-pulse" />)}
        </div>
      ) : friends.length === 0 ? (
        <div className="text-center py-12 text-muted-foreground">
          <Users className="w-10 h-10 mx-auto mb-2 opacity-30" />
          <p className="text-sm font-body mb-3">
            {isNe ? "च्याट गर्न पहिले साथी थप्नुहोस्।" : "Add friends first to start chatting."}
          </p>
          <button
            onClick={onGoToFriends}
            className="text-sm font-body text-primary hover:underline"
          >
            {isNe ? "साथीहरूमा जानुहोस्" : "Go to Friends"}
          </button>
        </div>
      ) : filteredFriends.length === 0 ? (
        <p className="text-center py-8 text-sm font-body text-muted-foreground">
          {isNe ? "कुनै साथी भेटिएन।" : "No friends match your search."}
        </p>
      ) : (
        <div className="space-y-2">
          {filteredFriends.map(friend => (
            <button
              key={friend.userId || friend.email}
              onClick={() => friend.userId ? openChat(friend) : toast.info(isNe ? "यो साथीको खाता अझै जोडिएको छैन" : "This friend's account is not linked yet")}
              className={cn(
                "w-full flex items-center gap-3 px-4 py-3 rounded-xl border border-border/50 bg-card text-left transition-colors",
                friend.userId ? "hover:bg-muted/40" : "opacity-60"
              )}
            >
              <div className="w-10 h-10 rounded-full bg-accent/20 flex items-center justify-center shrink-0 text-accent font-display font-bold text-lg">
                {(friend.name || friend.email || "?")[0].toUpperCase()}
              </div>
              <div className="flex-1 min-w-0">
                <p className="text-sm font-body font-semibold truncate">{friend.name || friend.email}</p>
                <p className="text-xs text-muted-foreground font-body truncate">
                  {friend.userId ? (isNe ? "च्याट गर्न ट्याप गर्नुहोस्" : "Tap to chat") : (isNe ? "खाता जोडिएको छैन" : "Account not linked")}
                </p>
              </div>
              {unread[friend.userId] > 0 && (
                <span className="shrink-0 min-w-[20px] h-5 px-1.5 rounded-full bg-primary text-primary-foreground text-[11px] font-body font-bold flex items-center justify-center">
                  {unread[friend.userId]}
                </span>
              )}
            </button>
          ))}
        </div>
      )}
    </div>
  );
}
