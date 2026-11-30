const db = globalThis.__B44_DB__ || { auth:{ isAuthenticated: async()=>false, me: async()=>null }, entities:new Proxy({}, { get:()=>({ filter:async()=>[], get:async()=>null, create:async()=>({}), update:async()=>({}), delete:async()=>({}) }) }), integrations:{ Core:{ UploadFile:async()=>({ file_url:'' }) } } };

import { useState, useEffect, useCallback } from "react";

import { UserPlus, Users, Check, X, Clock, Search, MessageCircle, Video, Phone } from "lucide-react";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { toast } from "sonner";
import { cn } from "@/lib/utils";
import { loadFriendRequests, getIncomingRequests, getFriends, hasExistingRelationship, resolveFriendNames } from "@/lib/friends";

export default function FriendsTab({ currentUser, language, onStartChat, onStartCall }) {
  const isNe = language === "ne";
  const [tab, setTab] = useState("friends"); // friends | requests | add
  const [searchEmail, setSearchEmail] = useState("");
  const [sending, setSending] = useState(false);
  const [requests, setRequests] = useState([]);
  const [friends, setFriends] = useState([]);
  const [loading, setLoading] = useState(true);
  const [searchQuery, setSearchQuery] = useState("");
  const [searchResults, setSearchResults] = useState([]);
  const [searching, setSearching] = useState(false);

  useEffect(() => {
    if (!currentUser) return;
    loadAll();
  }, [currentUser]);

  const loadAll = async () => {
    setLoading(true);
    try {
      const rows = await loadFriendRequests();
      setRequests(getIncomingRequests(rows, currentUser));
      const baseFriends = getFriends(rows, currentUser);
      setFriends(await resolveFriendNames(baseFriends));
    } catch (err) {
      toast.error(isNe ? "साथीहरू लोड गर्न सकिएन" : "Could not load friends");
    }
    setLoading(false);
  };

  // Create a friend request, resolving the recipient by user id when they are
  // already registered so the request is visible to them immediately.
  const createRequest = async (toEmail, toUser) => {
    const email = (toEmail || toUser?.email || "").trim();
    if (!email || !currentUser) return false;
    if (email.toLowerCase() === (currentUser.email || "").toLowerCase()) {
      toast.error(isNe ? "आफैलाई अनुरोध पठाउन सकिँदैन" : "Cannot send request to yourself");
      return false;
    }
    const rows = await loadFriendRequests();
    if (hasExistingRelationship(rows, currentUser, email, toUser?.id)) {
      const alreadyFriends = rows.some(r => r.status === "accepted" && (
        (r.from_user_id === currentUser.id && (r.to_email || "").toLowerCase() === email.toLowerCase()) ||
        ((r.from_email || "").toLowerCase() === email.toLowerCase() &&
          (r.to_user_id === currentUser.id || (r.to_email || "").toLowerCase() === (currentUser.email || "").toLowerCase()))
      ));
      toast.error(
        alreadyFriends
          ? (isNe ? "तपाईं पहिले नै साथी हुनुहुन्छ" : "You are already friends")
          : (isNe ? "अनुरोध पहिले नै पठाइएको छ" : "Request already sent")
      );
      return false;
    }
    await db.entities.FriendRequest.create({
      from_user_id: currentUser.id,
      from_name: currentUser.full_name || currentUser.email,
      from_email: currentUser.email,
      to_user_id: toUser?.id || undefined,
      to_email: email,
      status: "pending",
    });
    toast.success(isNe ? "साथी अनुरोध पठाइयो!" : "Friend request sent!");
    return true;
  };

  const sendRequest = async () => {
    if (!searchEmail.trim() || !currentUser) return;
    setSending(true);
    try {
      // If the email belongs to a registered user, link by id as well.
      let toUser = null;
      try {
        const matches = await db.entities.User.filter({ email: searchEmail.trim() });
        toUser = matches.find(u => u.id !== currentUser.id) || null;
      } catch { /* email lookup is best-effort */ }
      const ok = await createRequest(searchEmail.trim(), toUser);
      if (ok) setSearchEmail("");
    } catch (err) {
      toast.error(isNe ? "अनुरोध पठाउन सकिएन" : "Could not send request");
    }
    setSending(false);
  };

  const handleSearch = async (query) => {
    setSearchQuery(query);
    if (!query.trim() || query.trim().length < 2) {
      setSearchResults([]);
      return;
    }
    setSearching(true);
    try {
      const users = await db.entities.User.filter({
        $or: [
          { full_name: { $regex: query.trim(), $options: "i" } },
          { email: { $regex: query.trim(), $options: "i" } },
        ],
      });
      setSearchResults(users.filter((u) => u.id !== currentUser?.id));
    } catch {
      toast.error(isNe ? "खोजी असफल भयो" : "Search failed");
      setSearchResults([]);
    }
    setSearching(false);
  };

  const sendRequestToUser = async (user) => {
    if (!currentUser) return;
    setSending(true);
    try {
      const ok = await createRequest(user.email, user);
      if (ok) {
        setSearchResults((prev) => prev.filter((u) => u.id !== user.id));
        loadAll();
      }
    } catch (err) {
      toast.error(isNe ? "अनुरोध पठाउन सकिएन" : "Could not send request");
    }
    setSending(false);
  };

  const acceptRequest = async (req) => {
    try {
      await db.entities.FriendRequest.update(req.id, {
        status: "accepted",
        to_user_id: currentUser.id,
      });
      toast.success(isNe ? "साथी स्वीकार गरियो!" : "Friend request accepted!");
      loadAll();
    } catch {
      toast.error(isNe ? "स्वीकार गर्न सकिएन" : "Could not accept request");
    }
  };

  const declineRequest = async (req) => {
    try {
      await db.entities.FriendRequest.update(req.id, { status: "declined" });
      toast.success(isNe ? "अनुरोध अस्वीकार गरियो" : "Request declined");
      loadAll();
    } catch {
      toast.error(isNe ? "अस्वीकार गर्न सकिएन" : "Could not decline request");
    }
  };

  if (!currentUser) {
    return (
      <div className="flex flex-col items-center justify-center py-20 px-6 text-center">
        <Users className="w-12 h-12 text-muted-foreground mb-3 opacity-40" />
        <h3 className="font-display text-lg font-semibold mb-2">
          {isNe ? "साइन इन गर्नुहोस्" : "Sign in Required"}
        </h3>
        <p className="text-sm font-body text-muted-foreground">
          {isNe ? "साथीहरू थप्न साइन इन गर्नुहोस्।" : "Please sign in to add friends and connect."}
        </p>
      </div>
    );
  }

  return (
    <div className="max-w-2xl mx-auto px-4 py-4 pb-24">
      {/* Tab switcher */}
      <div className="flex gap-1 bg-muted/50 rounded-xl p-1 mb-5">
        {[
          { id: "friends", label: isNe ? `साथीहरू (${friends.length})` : `Friends (${friends.length})` },
          { id: "requests", label: isNe ? `अनुरोध (${requests.length})` : `Requests (${requests.length})` },
          { id: "add", label: isNe ? "साथी थप्नुहोस्" : "Add Friend" },
        ].map(t => (
          <button
            key={t.id}
            onClick={() => setTab(t.id)}
            className={cn(
              "flex-1 py-2 rounded-lg text-xs font-body font-medium transition-all",
              tab === t.id ? "bg-card shadow text-foreground" : "text-muted-foreground hover:text-foreground"
            )}
          >
            {t.label}
          </button>
        ))}
      </div>

      {/* Add Friend */}
      {tab === "add" && (
        <div>
          <div className="flex items-center gap-2 mb-4">
            <UserPlus className="w-5 h-5 text-accent" />
            <h2 className="font-display text-lg font-semibold">
              {isNe ? "साथी थप्नुहोस्" : "Add a Friend"}
            </h2>
          </div>
          <p className="text-sm font-body text-muted-foreground mb-4">
            {isNe ? "नाम वा ईमेल खोज्नुहोस्।" : "Search by name or email to find and add friends."}
          </p>

          <div className="relative mb-4">
            <Search className="absolute left-3 top-1/2 -translate-y-1/2 w-4 h-4 text-muted-foreground" />
            <Input
              placeholder={isNe ? "नाम वा ईमेल खोज्नुहोस्..." : "Search by name or email..."}
              value={searchQuery}
              onChange={e => handleSearch(e.target.value)}
              className="pl-9 font-body text-sm"
            />
          </div>

          {searching && (
            <div className="text-center py-6">
              <div className="w-6 h-6 border-2 border-muted border-t-primary rounded-full animate-spin mx-auto mb-2" />
              <p className="text-xs text-muted-foreground font-body">{isNe ? "खोज्दै..." : "Searching..."}</p>
            </div>
          )}

          {!searching && searchResults.length > 0 && (
            <div className="space-y-2">
              {searchResults.map(user => (
                <div key={user.id} className="flex items-center gap-3 px-4 py-3 rounded-xl border border-border/50 bg-card">
                  <div className="w-10 h-10 rounded-full bg-accent/20 flex items-center justify-center shrink-0 text-accent font-display font-bold text-lg overflow-hidden">
                    {user.profile_picture ? (
                      <img src={user.profile_picture} alt="" className="w-full h-full object-cover" />
                    ) : (
                      (user.full_name || user.email || "?")[0].toUpperCase()
                    )}
                  </div>
                  <div className="flex-1 min-w-0">
                    <p className="text-sm font-body font-semibold truncate">{user.full_name || (isNe ? "अज्ञात" : "Unknown")}</p>
                    <p className="text-xs text-muted-foreground font-body truncate">{user.email}</p>
                  </div>
                  <Button
                    size="sm"
                    variant="outline"
                    onClick={() => sendRequestToUser(user)}
                    disabled={sending}
                    className="shrink-0 gap-1.5 text-xs h-8"
                  >
                    <UserPlus className="w-3.5 h-3.5" />
                    {isNe ? "थप्नुहोस्" : "Add"}
                  </Button>
                </div>
              ))}
            </div>
          )}

          {!searching && searchQuery.trim().length >= 2 && searchResults.length === 0 && (
            <div className="text-center py-8 text-muted-foreground">
              <Search className="w-8 h-8 mx-auto mb-2 opacity-20" />
              <p className="text-sm font-body mb-3">{isNe ? "कुनै प्रयोगकर्ता भेटिएन।" : "No users found."}</p>
              <p className="text-xs font-body mb-2">{isNe ? "ईमेल मार्फत पठाउनुहोस्:" : "Send by email instead:"}</p>
              <div className="flex gap-2 max-w-xs mx-auto">
                <Input
                  type="email"
                  placeholder={isNe ? "ईमेल ठेगाना" : "Email address"}
                  value={searchEmail}
                  onChange={e => setSearchEmail(e.target.value)}
                  onKeyDown={e => e.key === "Enter" && sendRequest()}
                  className="flex-1 font-body text-sm"
                />
                <Button size="sm" onClick={sendRequest} disabled={sending || !searchEmail.trim()} className="shrink-0">
                  {isNe ? "पठाउनुहोस्" : "Send"}
                </Button>
              </div>
            </div>
          )}

          {!searching && searchQuery.trim().length < 2 && (
            <div className="text-center py-8 text-muted-foreground">
              <Search className="w-8 h-8 mx-auto mb-2 opacity-20" />
              <p className="text-sm font-body">{isNe ? "खोज्न सुरु गर्नुहोस्..." : "Start typing to search..."}</p>
            </div>
          )}
        </div>
      )}

      {/* Incoming Requests */}
      {tab === "requests" && (
        <div>
          <h2 className="font-display text-lg font-semibold mb-4">
            {isNe ? "साथी अनुरोधहरू" : "Friend Requests"}
          </h2>
          {loading ? (
            <div className="space-y-2">
              {[1, 2].map(i => <div key={i} className="h-16 bg-muted rounded-xl animate-pulse" />)}
            </div>
          ) : requests.length === 0 ? (
            <div className="text-center py-12 text-muted-foreground">
              <Clock className="w-10 h-10 mx-auto mb-2 opacity-30" />
              <p className="text-sm font-body">{isNe ? "कुनै अनुरोध छैन" : "No pending requests"}</p>
            </div>
          ) : (
            <div className="space-y-2">
              {requests.map(req => (
                <div key={req.id} className="flex items-center gap-3 px-4 py-3 rounded-xl border border-border/50 bg-card">
                  <div className="w-10 h-10 rounded-full bg-primary/10 flex items-center justify-center shrink-0 text-primary font-display font-bold text-lg">
                    {(req.from_name || req.from_email || "?")[0].toUpperCase()}
                  </div>
                  <div className="flex-1 min-w-0">
                    <p className="text-sm font-body font-semibold truncate">
                      {req.from_name || req.from_email}
                    </p>
                    <p className="text-xs text-muted-foreground font-body truncate">{req.from_email}</p>
                  </div>
                  <div className="flex gap-1 shrink-0">
                    <button
                      onClick={() => acceptRequest(req)}
                      className="p-2 rounded-lg bg-green-100 text-green-700 dark:bg-green-950 dark:text-green-400 hover:bg-green-200 transition-colors"
                    >
                      <Check className="w-4 h-4" />
                    </button>
                    <button
                      onClick={() => declineRequest(req)}
                      className="p-2 rounded-lg bg-red-100 text-red-600 dark:bg-red-950 dark:text-red-400 hover:bg-red-200 transition-colors"
                    >
                      <X className="w-4 h-4" />
                    </button>
                  </div>
                </div>
              ))}
            </div>
          )}
        </div>
      )}

      {/* Friends List */}
      {tab === "friends" && (
        <div>
          <h2 className="font-display text-lg font-semibold mb-4">
            {isNe ? `साथीहरू (${friends.length})` : `Friends (${friends.length})`}
          </h2>
          {loading ? (
            <div className="space-y-2">
              {[1, 2, 3].map(i => <div key={i} className="h-16 bg-muted rounded-xl animate-pulse" />)}
            </div>
          ) : friends.length === 0 ? (
            <div className="text-center py-12 text-muted-foreground">
              <Users className="w-10 h-10 mx-auto mb-2 opacity-30" />
              <p className="text-sm font-body mb-2">{isNe ? "अझै कुनै साथी छैन" : "No friends yet"}</p>
              <Button size="sm" variant="outline" onClick={() => setTab("add")} className="text-xs font-body gap-1.5">
                <UserPlus className="w-3.5 h-3.5" />
                {isNe ? "साथी थप्नुहोस्" : "Add Friends"}
              </Button>
            </div>
          ) : (
            <div className="space-y-2">
              {friends.map(friend => (
                <div key={friend.userId || friend.email} className="flex items-center gap-3 px-4 py-3 rounded-xl border border-border/50 bg-card">
                  <div className="w-10 h-10 rounded-full bg-accent/20 flex items-center justify-center shrink-0 text-accent font-display font-bold text-lg">
                    {(friend.name || friend.email || "?")[0].toUpperCase()}
                  </div>
                  <div className="flex-1 min-w-0">
                    <p className="text-sm font-body font-semibold truncate">{friend.name || friend.email}</p>
                    <p className="text-xs text-muted-foreground font-body truncate">{friend.email}</p>
                  </div>
                  <div className="flex gap-1 shrink-0">
                    <button
                      onClick={() => onStartChat && onStartChat(friend)}
                      className="p-2 rounded-lg bg-muted hover:bg-primary/10 hover:text-primary text-muted-foreground transition-colors"
                      title={isNe ? "च्याट" : "Chat"}
                    >
                      <MessageCircle className="w-4 h-4" />
                    </button>
                    <button
                      onClick={() => onStartCall && onStartCall(friend, { video: false })}
                      className="p-2 rounded-lg bg-muted hover:bg-green-100 hover:text-green-700 text-muted-foreground transition-colors"
                      title={isNe ? "अडियो कल" : "Audio Call"}
                    >
                      <Phone className="w-4 h-4" />
                    </button>
                    <button
                      onClick={() => onStartCall && onStartCall(friend, { video: true })}
                      className="p-2 rounded-lg bg-muted hover:bg-blue-100 hover:text-blue-600 text-muted-foreground transition-colors"
                      title={isNe ? "भिडियो कल" : "Video Call"}
                    >
                      <Video className="w-4 h-4" />
                    </button>
                  </div>
                </div>
              ))}
            </div>
          )}
        </div>
      )}
    </div>
  );
}
