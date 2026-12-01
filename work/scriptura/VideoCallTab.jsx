import { useState, useEffect, useRef } from "react";
import { Video, Users, Copy, RefreshCw, X, UserPlus, AlertTriangle } from "lucide-react";
import { Button } from "@/components/ui/button";
import { Input } from "@/components/ui/input";
import { cn } from "@/lib/utils";
import { toast } from "sonner";
import BibleStudyScheduler from "./BibleStudyScheduler";

const RECENT_ROOMS_KEY = "recent_rooms";

function generateRoomName() {
  const words = ["grace", "faith", "hope", "peace", "love", "truth", "light", "blessing"];
  const w1 = words[Math.floor(Math.random() * words.length)];
  const w2 = words[Math.floor(Math.random() * words.length)];
  const num = Math.floor(Math.random() * 9000) + 1000;
  return `${w1}-${w2}-${num}`;
}

function saveRecentRoom(room) {
  try {
    const recent = JSON.parse(localStorage.getItem(RECENT_ROOMS_KEY) || "[]");
    const next = [room, ...recent.filter((r) => r !== room)].slice(0, 5);
    localStorage.setItem(RECENT_ROOMS_KEY, JSON.stringify(next));
  } catch { /* localStorage unavailable */ }
}

function loadRecentRooms() {
  try { return JSON.parse(localStorage.getItem(RECENT_ROOMS_KEY) || "[]"); } catch { return []; }
}

// Group (multi-person) video calls via Jitsi Meet rooms. Rooms are shared by
// name/link; friends can be invited with one tap. Bible study sessions from
// the scheduler appear as suggested rooms.
export default function VideoCallTab({ currentUser, friends = [], language }) {
  const isNe = language === "ne";
  const [roomInput, setRoomInput] = useState(generateRoomName());
  const [activeRoom, setActiveRoom] = useState(null);
  const [copied, setCopied] = useState(false);
  const [recentRooms, setRecentRooms] = useState(loadRecentRooms);
  const [jitsiError, setJitsiError] = useState(null);
  const containerRef = useRef(null);
  const apiRef = useRef(null);
  const pollTimerRef = useRef(null);

  // Clean up Jitsi on unmount or room change
  useEffect(() => {
    return () => {
      if (pollTimerRef.current) { clearTimeout(pollTimerRef.current); pollTimerRef.current = null; }
      if (apiRef.current) {
        apiRef.current.dispose();
        apiRef.current = null;
      }
    };
  }, []);

  const startCall = () => {
    const room = roomInput.trim().replace(/\s+/g, "-").toLowerCase();
    if (!room) return;
    saveRecentRoom(room);
    setRecentRooms(loadRecentRooms());
    setActiveRoom(room);
  };

  // Load Jitsi once activeRoom is set
  useEffect(() => {
    if (!activeRoom || !containerRef.current) return;

    // Dispose previous instance
    if (apiRef.current) {
      apiRef.current.dispose();
      apiRef.current = null;
    }
    setJitsiError(null);

    // Clear container
    containerRef.current.innerHTML = "";

    const createJitsi = () => {
      try {
        apiRef.current = new window.JitsiMeetExternalAPI("meet.jit.si", {
          roomName: activeRoom,
          parentNode: containerRef.current,
          width: "100%",
          height: "100%",
          configOverwrite: {
            startWithAudioMuted: false,
            startWithVideoMuted: false,
            prejoinPageEnabled: false,
            disableDeepLinking: true,
            enableWelcomePage: false,
          },
          interfaceConfigOverwrite: {
            SHOW_JITSI_WATERMARK: false,
            SHOW_WATERMARK_FOR_GUESTS: false,
            TOOLBAR_BUTTONS: [
              "microphone", "camera", "closedcaptions", "desktop",
              "fullscreen", "fodeviceselection", "hangup", "chat",
              "raisehand", "videoquality", "tileview",
            ],
          },
        });
        if (currentUser?.full_name || currentUser?.email) {
          apiRef.current.executeCommand("displayName", currentUser.full_name || currentUser.email);
        }
        // Jitsi is ready — clear any pending poll timer.
        if (pollTimerRef.current) { clearTimeout(pollTimerRef.current); pollTimerRef.current = null; }
      } catch (err) {
        setJitsiError(err.message || "Could not start the meeting");
      }
    };

    const loadJitsi = () => {
      if (!window.JitsiMeetExternalAPI) {
        // Keep polling for a while, then surface a clear error instead of
        // spinning forever.
        pollTimerRef.current = setTimeout(() => {
          if (window.JitsiMeetExternalAPI) {
            createJitsi();
          } else {
            pollTimerRef.current = null;
            setJitsiError(
              isNe
                ? "मिटिङ सेवा लोड गर्न सकिएन — इन्टरनेट जाँच गरी फेरि प्रयास गर्नुहोस्"
                : "Could not load the meeting service — check your connection and try again"
            );
          }
        }, 300);
        return;
      }
      createJitsi();
    };

    // Inject Jitsi script if not already loaded
    if (!document.getElementById("jitsi-script")) {
      const script = document.createElement("script");
      script.id = "jitsi-script";
      script.src = "https://meet.jit.si/external_api.js";
      script.async = true;
      script.onload = loadJitsi;
      script.onerror = () => setJitsiError(
        isNe
          ? "मिटिङ सेवा लोड गर्न सकिएन — इन्टरनेट जाँच गरी फेरि प्रयास गर्नुहोस्"
          : "Could not load the meeting service — check your connection and try again"
      );
      document.head.appendChild(script);
    } else {
      loadJitsi();
    }
  }, [activeRoom, currentUser, isNe]);

  const roomLink = `https://meet.jit.si/${activeRoom || roomInput}`;

  const copyLink = async () => {
    try {
      await navigator.clipboard.writeText(roomLink);
      setCopied(true);
      setTimeout(() => setCopied(false), 2000);
    } catch {
      toast.error(isNe ? "लिंक कपी गर्न सकिएन" : "Could not copy the link");
    }
  };

  const shareToFriend = async (friend) => {
    const text = isNe
      ? `${currentUser?.full_name || "A friend"} ले तपाईंलाई बाइबल अध्ययन कलमा बोलाउनुभयो: ${roomLink}`
      : `${currentUser?.full_name || "A friend"} invited you to a Bible study call: ${roomLink}`;
    try {
      await navigator.clipboard.writeText(text);
      toast.success(isNe ? `${friend.name || friend.email} को लागि निमन्त्रणा कपी भयो — च्याटमा पठाउनुहोस्` : `Invite for ${friend.name || friend.email} copied — paste it in chat`);
    } catch {
      toast.error(isNe ? "कपी गर्न सकिएन" : "Could not copy the invite");
    }
  };

  const endCall = () => {
    if (apiRef.current) {
      apiRef.current.dispose();
      apiRef.current = null;
    }
    setActiveRoom(null);
    setRoomInput(generateRoomName());
  };

  const inviteableFriends = friends.filter((f) => f.userId);

  return (
    <div className="flex flex-col h-full min-h-[calc(100vh-120px)]">
      {!activeRoom ? (
        /* ── Lobby ── */
        <div className="flex-1 overflow-y-auto">
          <BibleStudyScheduler />
          <div className="flex items-center justify-center px-4 py-8">
            <div className="w-full max-w-md space-y-6">
            <div className="text-center space-y-2">
              <div className="w-14 h-14 rounded-2xl bg-primary flex items-center justify-center mx-auto">
                <Video className="w-7 h-7 text-primary-foreground" />
              </div>
              <h2 className="font-display text-2xl font-semibold">
                {isNe ? "बाइबल अध्ययन कल" : "Bible Study Call"}
              </h2>
              <p className="font-body text-sm text-muted-foreground">
                {isNe
                  ? "समूह बाइबल अध्ययनको लागि भिडियो कल सुरु वा जोडिनुहोस्"
                  : "Start or join a video call for group Bible study"}
              </p>
            </div>

            <div className="bg-card border border-border/50 rounded-2xl p-5 space-y-4 shadow-sm">
              <div>
                <label className="block text-xs font-body font-medium text-muted-foreground mb-1.5">
                  {isNe ? "कोठाको नाम" : "Room Name"}
                </label>
                <div className="flex gap-2">
                  <Input
                    value={roomInput}
                    onChange={(e) => setRoomInput(e.target.value)}
                    placeholder={isNe ? "कोठाको नाम लेख्नुहोस्..." : "Enter room name..."}
                    className="font-mono text-sm flex-1"
                    onKeyDown={(e) => e.key === "Enter" && startCall()}
                  />
                  <Button
                    variant="outline"
                    size="icon"
                    onClick={() => setRoomInput(generateRoomName())}
                    title={isNe ? "नयाँ कोठाको नाम" : "Generate new room name"}
                  >
                    <RefreshCw className="w-4 h-4" />
                  </Button>
                </div>
                <p className="text-[11px] text-muted-foreground mt-1.5 font-body">
                  {isNe ? "अरूलाई यो कोठामा जोडिन नाम सेयर गर्नुहोस्" : "Share this room name with others to join your call"}
                </p>
              </div>

              <div className="flex gap-2">
                <Button onClick={startCall} className="flex-1 gap-2">
                  <Video className="w-4 h-4" />
                  {isNe ? "कल सुरु" : "Start Call"}
                </Button>
                <Button variant="outline" size="icon" onClick={copyLink} title={isNe ? "निमन्त्रणा लिंक कपी" : "Copy invite link"}>
                  <Copy className={cn("w-4 h-4", copied && "text-green-500")} />
                </Button>
              </div>

              {copied && (
                <p className="text-xs text-green-600 dark:text-green-400 font-body text-center">
                  ✓ {isNe ? "निमन्त्रणा लिंक कपी भयो!" : "Invite link copied!"}
                </p>
              )}
            </div>

            {/* Invite friends to the next call */}
            {inviteableFriends.length > 0 && (
              <div className="bg-card border border-border/50 rounded-2xl p-5 space-y-3 shadow-sm">
                <p className="text-xs font-body font-medium text-muted-foreground flex items-center gap-1.5">
                  <UserPlus className="w-3.5 h-3.5" />
                  {isNe ? "साथीलाई निमन्त्रणा" : "Invite a friend"}
                </p>
                <div className="flex flex-wrap gap-2">
                  {inviteableFriends.slice(0, 8).map((f) => (
                    <button
                      key={f.userId}
                      onClick={() => shareToFriend(f)}
                      className="px-3 py-1.5 rounded-full text-xs font-body border border-border/50 bg-muted/40 hover:bg-muted transition-colors"
                    >
                      {f.name || f.email}
                    </button>
                  ))}
                </div>
              </div>
            )}

            {/* Recent rooms from localStorage */}
            <RecentRooms rooms={recentRooms} onJoin={(room) => { setRoomInput(room); }} language={language} />
            </div>
          </div>
        </div>
      ) : (
        /* ── Active Call ── */
        <div className="flex flex-col flex-1">
          {/* Call header */}
          <div className="flex items-center justify-between px-4 py-2.5 bg-card border-b border-border/40 shrink-0">
            <div className="flex items-center gap-2">
              <div className="w-2 h-2 rounded-full bg-green-500 animate-pulse" />
              <span className="font-body text-sm font-medium">
                {activeRoom}
              </span>
              <span className="text-xs text-muted-foreground hidden sm:block">· meet.jit.si</span>
            </div>
            <div className="flex items-center gap-2">
              <Button variant="outline" size="sm" className="gap-1.5 text-xs h-8" onClick={copyLink}>
                <Copy className="w-3.5 h-3.5" />
                {copied ? (isNe ? "कपी भयो!" : "Copied!") : (isNe ? "लिंक कपी" : "Copy Link")}
              </Button>
              <Button variant="destructive" size="sm" className="gap-1.5 text-xs h-8" onClick={endCall}>
                <X className="w-3.5 h-3.5" />
                {isNe ? "अन्त्य" : "End"}
              </Button>
            </div>
          </div>

          {/* Jitsi error state */}
          {jitsiError ? (
            <div className="flex-1 flex flex-col items-center justify-center gap-3 px-6 text-center">
              <AlertTriangle className="w-10 h-10 text-amber-500" />
              <p className="text-sm font-body text-muted-foreground max-w-sm">{jitsiError}</p>
              <Button
                variant="outline"
                className="gap-2"
                onClick={() => { const room = activeRoom; setActiveRoom(null); setTimeout(() => setActiveRoom(room), 50); }}
              >
                <RefreshCw className="w-4 h-4" />
                {isNe ? "फेरि प्रयास" : "Retry"}
              </Button>
            </div>
          ) : (
            /* Jitsi container */
            <div
              ref={containerRef}
              className="flex-1 w-full bg-slate-900"
              style={{ minHeight: "calc(100vh - 200px)" }}
            />
          )}
        </div>
      )}
    </div>
  );
}

function RecentRooms({ rooms, onJoin, language }) {
  const isNe = language === "ne";
  if (!rooms || rooms.length === 0) return null;
  return (
    <div>
      <p className="text-xs font-body text-muted-foreground mb-2 flex items-center gap-1.5">
        <Users className="w-3.5 h-3.5" /> {isNe ? "पछिल्ला कोठाहरू" : "Recent rooms"}
      </p>
      <div className="flex flex-wrap gap-2">
        {rooms.slice(0, 5).map((r) => (
          <button
            key={r}
            onClick={() => onJoin(r)}
            className="px-3 py-1.5 rounded-full text-xs font-mono border border-border/50 bg-muted/40 hover:bg-muted transition-colors"
          >
            {r}
          </button>
        ))}
      </div>
    </div>
  );
}
