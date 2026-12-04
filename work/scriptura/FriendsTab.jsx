import { useState, useEffect } from "react";
import {
  UserPlus, Search, Check, X, Phone, Video as VideoIcon,
  Pencil, Trash2, Loader2, Copy, Users, Circle,
} from "lucide-react";
import { cn } from "@/lib/utils";
import { toast } from "sonner";
import { Input } from "@/components/ui/input";
import {
  onChat, getProfile, saveProfile, getFriends, getRequests, isOnline,
  sendFriendRequest, acceptRequest, declineRequest, removeFriend,
  initChat, AVATAR_EMOJIS, AVATAR_COLORS,
} from "@/lib/p2pChat";

// Friends tab for the P2P messenger: my profile card (username, avatar,
// status), add-friend by @username, incoming requests, and the friends list
// with presence dots plus one-tap chat / audio-call / video-call buttons.
export default function FriendsTab({ currentUser, language, onStartChat, onStartCall }) {
  const isNe = language === "ne";
  const [tick, setTick] = useState(0);
  const [tab, setTab] = useState("friends"); // friends | requests
  const [addU, setAddU] = useState("");
  const [adding, setAdding] = useState(false);
  const [query, setQuery] = useState("");
  const [editing, setEditing] = useState(false);
  const profile = getProfile();
  const friends = getFriends();
  const reqs = getRequests();

  useEffect(() => { initChat(currentUser); }, [currentUser?.id]);

  useEffect(() => {
    const offs = [
      onChat("friends", () => setTick((t) => t + 1)),
      onChat("presence", () => setTick((t) => t + 1)),
      onChat("req", () => setTick((t) => t + 1)),
      onChat("profile", () => setTick((t) => t + 1)),
    ];
    return () => offs.forEach((off) => off());
  }, []);

  const sendReq = async () => {
    const u = addU.replace(/^@/, "").trim();
    if (!u) return;
    setAdding(true);
    const res = await sendFriendRequest(u);
    setAdding(false);
    if (res.ok) {
      toast.success(isNe ? `अनुरोध @${u} पठाइयो` : `Request sent to @${u}`);
      setAddU("");
    } else {
      const msgs = {
        "offline": ["That friend is not online right now — they must open the app to receive requests", "साथी अहिले अनलाइन छैन — अनुरोध पाउन एप खोल्नुपर्छ"],
        "already": ["Already friends", "पहिले नै साथी हुनुहुन्छ"],
        "self": ["That is your own username", "यो तपाईंकै username हो"],
        "bad-name": ["Username needs 3+ letters (a-z, 0-9)", "Username मा कम्तीमा ३ अक्षर (a-z, 0-9)"],
        "not-ready": ["Chat service still connecting — try again in a moment", "च्याट सेवा जडान हुँदैछ — अलिकति पछि प्रयास गर्नुहोस्"],
        "timeout": ["Could not reach that friend", "साथीसँग जडान हुन सकेन"],
      };
      const m = msgs[res.err] || ["Could not send the request", "अनुरोध पठाउन सकिएन"];
      toast.error(isNe ? m[1] : m[0]);
    }
  };

  if (!profile?.u || profile.needsUsername) {
    return (
      <div className="max-w-2xl mx-auto px-4 py-16 text-center">
        <Users className="w-10 h-10 mx-auto mb-3 text-muted-foreground opacity-30" />
        <p className="text-sm font-body text-muted-foreground mb-4">
          {isNe ? "पहिले च्याट प्रोफाइल बनाउनुहोस्।" : "Create your chat profile first."}
        </p>
        <button
          onClick={() => window.dispatchEvent(new CustomEvent("sc-goto-chats"))}
          className="px-4 py-2.5 rounded-full bg-blue-500 text-white text-sm font-body font-semibold"
        >
          {isNe ? "च्याट ट्याबमा जानुहोस्" : "Go to Chats tab"}
        </button>
      </div>
    );
  }

  const filtered = friends.filter((f) => {
    if (!query.trim()) return true;
    const q = query.toLowerCase();
    return (f.n || "").toLowerCase().includes(q) || (f.u || "").toLowerCase().includes(q);
  });

  return (
    <div className="max-w-2xl mx-auto px-3 py-3 pb-24">
      {/* My profile card */}
      <div className="flex items-center gap-3 p-4 rounded-2xl border border-border/50 bg-card mb-4">
        <div className="w-14 h-14 rounded-full flex items-center justify-center text-2xl shrink-0" style={{ background: `${AVATAR_COLORS[profile.c % AVATAR_COLORS.length]}22` }}>
          {AVATAR_EMOJIS[profile.e % AVATAR_EMOJIS.length]}
        </div>
        <div className="flex-1 min-w-0">
          <p className="text-[15px] font-body font-semibold truncate">{profile.n}</p>
          <p className="text-[12px] font-body text-muted-foreground truncate">@{profile.u}{profile.s ? ` · ${profile.s}` : ""}</p>
        </div>
        <button
          onClick={() => { try { navigator.clipboard.writeText(`@${profile.u}`); toast.success(isNe ? "कपी भयो" : "Copied"); } catch { /* noop */ } }}
          className="p-2 rounded-lg text-muted-foreground hover:bg-muted"
          title={isNe ? "कपी" : "Copy username"}
        >
          <Copy className="w-4 h-4" />
        </button>
        <button onClick={() => setEditing(true)} className="p-2 rounded-lg text-blue-600 hover:bg-blue-500/10" title={isNe ? "सम्पादन" : "Edit profile"}>
          <Pencil className="w-4 h-4" />
        </button>
      </div>

      {/* Add friend by username */}
      <div className="flex gap-2 mb-4">
        <div className="relative flex-1">
          <span className="absolute left-3 top-1/2 -translate-y-1/2 text-muted-foreground font-body">@</span>
          <Input
            value={addU}
            onChange={(e) => setAddU(e.target.value)}
            onKeyDown={(e) => { if (e.key === "Enter") sendReq(); }}
            placeholder={isNe ? "username" : "username"}
            className="pl-8 font-body rounded-xl bg-muted/30"
          />
        </div>
        <button
          onClick={sendReq}
          disabled={adding}
          className="px-4 rounded-xl bg-blue-500 text-white flex items-center gap-1.5 font-body font-semibold text-sm"
        >
          {adding ? <Loader2 className="w-4 h-4 animate-spin" /> : <UserPlus className="w-4 h-4" />}
          {isNe ? "थप्नुहोस्" : "Add"}
        </button>
      </div>

      {/* Tabs */}
      <div className="flex gap-2 mb-3">
        {[
          ["friends", isNe ? `साथीहरू ${friends.length}` : `Friends ${friends.length}`],
          ["requests", isNe ? `अनुरोध ${reqs.length}` : `Requests ${reqs.length}`],
        ].map(([id, label]) => (
          <button
            key={id}
            onClick={() => setTab(id)}
            className={cn(
              "px-4 py-2 rounded-xl text-sm font-body font-semibold transition-all",
              tab === id ? "bg-primary text-primary-foreground" : "bg-muted/40 text-muted-foreground"
            )}
          >
            {label}
          </button>
        ))}
      </div>

      {tab === "requests" ? (
        <div className="space-y-2">
          {reqs.length === 0 ? (
            <p className="text-center py-10 text-sm font-body text-muted-foreground">
              {isNe ? "कुनै अनुरोध छैन।" : "No pending requests."}
            </p>
          ) : reqs.map((r) => (
            <div key={r.u} className="flex items-center gap-3 px-3 py-3 rounded-2xl border border-border/50 bg-card">
              <div className="w-11 h-11 rounded-full flex items-center justify-center text-xl" style={{ background: `${AVATAR_COLORS[r.c % AVATAR_COLORS.length]}22` }}>
                {AVATAR_EMOJIS[r.e % AVATAR_EMOJIS.length]}
              </div>
              <div className="flex-1 min-w-0">
                <p className="text-sm font-body font-semibold truncate">{r.n}</p>
                <p className="text-[12px] font-body text-muted-foreground truncate">@{r.u}</p>
              </div>
              <button
                onClick={() => { acceptRequest(r.u); toast.success(isNe ? "साथी थपियो" : "Friend added"); }}
                className="p-2.5 rounded-xl bg-green-100 text-green-700 hover:bg-green-200 dark:bg-green-950 dark:text-green-400"
                title={isNe ? "स्वीकार" : "Accept"}
              >
                <Check className="w-4 h-4" />
              </button>
              <button
                onClick={() => declineRequest(r.u)}
                className="p-2.5 rounded-xl bg-red-100 text-red-600 hover:bg-red-200 dark:bg-red-950 dark:text-red-400"
                title={isNe ? "अस्वीकार" : "Decline"}
              >
                <X className="w-4 h-4" />
              </button>
            </div>
          ))}
        </div>
      ) : (
        <>
          {friends.length > 6 && (
            <div className="relative mb-2">
              <Search className="absolute left-3 top-1/2 -translate-y-1/2 w-4 h-4 text-muted-foreground" />
              <Input value={query} onChange={(e) => setQuery(e.target.value)} placeholder={isNe ? "खोज्नुहोस्..." : "Search..."} className="pl-9 font-body text-sm rounded-full bg-muted/30" />
            </div>
          )}
          <div className="space-y-1">
            {filtered.length === 0 ? (
              <p className="text-center py-10 text-sm font-body text-muted-foreground">
                {isNe ? "साथी छैन — माथि @username ले थप्नुहोस्।" : "No friends yet — add one by @username above."}
              </p>
            ) : filtered.map((f) => (
              <div key={f.u} className="flex items-center gap-3 px-3 py-2.5 rounded-2xl hover:bg-muted/40 transition-colors">
                <div className="relative shrink-0">
                  <div className="w-12 h-12 rounded-full flex items-center justify-center text-xl" style={{ background: `${AVATAR_COLORS[f.c % AVATAR_COLORS.length]}22` }}>
                    {AVATAR_EMOJIS[f.e % AVATAR_EMOJIS.length]}
                  </div>
                  <Circle
                    className={cn("absolute bottom-0 right-0 w-3.5 h-3.5 border-2 border-background rounded-full",
                      isOnline(f.u) ? "text-green-500 fill-green-500" : "text-gray-300 fill-gray-300")}
                  />
                </div>
                <button onClick={() => onStartChat?.({ userId: f.u, name: f.n, email: `@${f.u}` })} className="flex-1 min-w-0 text-left">
                  <p className="text-[15px] font-body font-semibold truncate">{f.n}</p>
                  <p className={cn("text-[12px] font-body truncate", isOnline(f.u) ? "text-green-600" : "text-muted-foreground")}>
                    @{f.u}{f.s ? ` · ${f.s}` : ""}{isOnline(f.u) ? (isNe ? " · अनलाइन" : " · Online") : ""}
                  </p>
                </button>
                <button
                  onClick={() => onStartCall?.({ userId: f.u, name: f.n, u: f.u }, { video: false })}
                  className="p-2.5 rounded-full text-blue-500 hover:bg-blue-500/10"
                  title={isNe ? "अडियो कल" : "Audio call"}
                >
                  <Phone className="w-4.5 h-4.5" />
                </button>
                <button
                  onClick={() => onStartCall?.({ userId: f.u, name: f.n, u: f.u }, { video: true })}
                  className="p-2.5 rounded-full text-blue-500 hover:bg-blue-500/10"
                  title={isNe ? "भिडियो कल" : "Video call"}
                >
                  <VideoIcon className="w-4.5 h-4.5" />
                </button>
                <button
                  onClick={() => { if (confirm(isNe ? `${f.n} लाई हटाउने?` : `Remove ${f.n}?`)) removeFriend(f.u); }}
                  className="p-2 text-muted-foreground hover:text-red-500"
                  title={isNe ? "हटाउनुहोस्" : "Remove"}
                >
                  <Trash2 className="w-4 h-4" />
                </button>
              </div>
            ))}
          </div>
        </>
      )}

      {editing && <ProfileEditorModal isNe={isNe} onClose={() => setEditing(false)} />}
    </div>
  );
}

function ProfileEditorModal({ isNe, onClose }) {
  const p = getProfile() || {};
  const [n, setN] = useState(p.n || "");
  const [s, setS] = useState(p.s || "");
  const [e, setE] = useState(p.e || 0);
  const [c, setC] = useState(p.c || 0);
  return (
    <div className="fixed inset-0 z-[70] flex items-end sm:items-center justify-center bg-black/40" onClick={onClose}>
      <div className="bg-background w-full sm:max-w-sm rounded-t-3xl sm:rounded-3xl p-5" onClick={(ev) => ev.stopPropagation()}>
        <div className="flex items-center justify-between mb-4">
          <h3 className="font-display font-semibold">{isNe ? "मेरो प्रोफाइल" : "My Profile"}</h3>
          <button onClick={onClose} className="p-1 text-muted-foreground"><X className="w-5 h-5" /></button>
        </div>
        <div className="w-14 h-14 rounded-full flex items-center justify-center text-2xl mb-3" style={{ background: `${AVATAR_COLORS[c]}22` }}>
          {AVATAR_EMOJIS[e]}
        </div>
        <p className="text-[11px] font-body font-semibold text-muted-foreground uppercase tracking-wide mb-1">Avatar</p>
        <div className="grid grid-cols-8 gap-1 mb-3">
          {AVATAR_EMOJIS.map((em, i) => (
            <button key={i} onClick={() => setE(i)} className={cn("text-xl p-1.5 rounded-lg", e === i ? "bg-blue-500/15 ring-1 ring-blue-500" : "hover:bg-muted")}>
              {em}
            </button>
          ))}
        </div>
        <p className="text-[11px] font-body font-semibold text-muted-foreground uppercase tracking-wide mb-1">Color</p>
        <div className="flex gap-2 mb-3">
          {AVATAR_COLORS.map((col, i) => (
            <button key={col} onClick={() => setC(i)} className={cn("w-7 h-7 rounded-full", c === i && "ring-2 ring-offset-2 ring-blue-500")} style={{ background: col }} />
          ))}
        </div>
        <p className="text-[11px] font-body font-semibold text-muted-foreground uppercase tracking-wide">{isNe ? "नाम" : "Name"}</p>
        <Input value={n} onChange={(ev) => setN(ev.target.value)} className="mt-1 mb-3 font-body" />
        <p className="text-[11px] font-body font-semibold text-muted-foreground uppercase tracking-wide">{isNe ? "स्ट्याटस" : "Status"}</p>
        <Input value={s} onChange={(ev) => setS(ev.target.value)} placeholder={isNe ? "उपलब्ध छु" : "Available"} className="mt-1 mb-4 font-body" />
        <button
          onClick={() => { saveProfile({ n: n.trim() || p.u, s: s.trim(), e, c }); onClose(); }}
          className="w-full py-3 rounded-xl bg-blue-500 text-white font-body font-semibold"
        >
          {isNe ? "सुरक्षित गर्नुहोस्" : "Save profile"}
        </button>
      </div>
    </div>
  );
}
