import { useState, useEffect, useRef, useCallback } from "react";
import { Phone, PhoneOff, Mic, MicOff, Video as VideoIcon, VideoOff } from "lucide-react";
import { cn } from "@/lib/utils";
import { toast } from "sonner";
import {
  loadPeerJS,
  peerIdForUser,
  userIdOf,
  getCallMedia,
  getPeerOptions,
  describeMediaError,
  toggleTrack,
  stopStream,
  createRingtone,
} from "@/lib/peerCall";
import { getSharedPeer, peerIdFor, getProfile } from "@/lib/p2pChat";

const RING_TIMEOUT_MS = 45000;

// App-level 1:1 call manager (audio & video) over PeerJS/WebRTC. Mounted once in
// Home so incoming calls ring no matter which tab the user is on. Outgoing calls
// are triggered through `callRequest` ({ friend, video, ts }) from any feature.
export default function CallCenter({ currentUser, callRequest, onCallHandled, language }) {
  const isNe = language === "ne";
  // phase: idle | outgoing | incoming | active
  const [phase, setPhase] = useState("idle");
  const [statusText, setStatusText] = useState("");
  const [peerError, setPeerError] = useState(null);
  const [remoteInfo, setRemoteInfo] = useState(null); // { name, video }
  const [micOn, setMicOn] = useState(true);
  const [camOn, setCamOn] = useState(true);
  const [duration, setDuration] = useState(0);

  const peerRef = useRef(null);
  const callRef = useRef(null);
  const localStreamRef = useRef(null);
  const remoteStreamRef = useRef(null);
  const ringtoneRef = useRef(createRingtone());
  const ringTimerRef = useRef(null);
  const durationTimerRef = useRef(null);
  const phaseRef = useRef("idle");
  const lastRequestTsRef = useRef(0);
  const remoteVideoRef = useRef(null);
  const localVideoRef = useRef(null);
  const remoteAudioRef = useRef(null);

  phaseRef.current = phase;

  const cleanupMedia = useCallback(() => {
    if (ringTimerRef.current) { clearTimeout(ringTimerRef.current); ringTimerRef.current = null; }
    if (durationTimerRef.current) { clearInterval(durationTimerRef.current); durationTimerRef.current = null; }
    ringtoneRef.current.stop();
    if (callRef.current) { try { callRef.current.close(); } catch { /* closed */ } callRef.current = null; }
    stopStream(localStreamRef.current);
    localStreamRef.current = null;
    remoteStreamRef.current = null;
    if (remoteVideoRef.current) remoteVideoRef.current.srcObject = null;
    if (localVideoRef.current) localVideoRef.current.srcObject = null;
    if (remoteAudioRef.current) remoteAudioRef.current.srcObject = null;
  }, []);

  const endCall = useCallback((reason) => {
    cleanupMedia();
    setPhase("idle");
    phaseRef.current = "idle";
    setRemoteInfo(null);
    setDuration(0);
    setMicOn(true);
    setCamOn(true);
    if (reason) {
      toast.info(reason);
    }
  }, [cleanupMedia]);

  // Attach remote stream to the visible elements whenever it changes.
  useEffect(() => {
    if (remoteStreamRef.current && remoteVideoRef.current) {
      remoteVideoRef.current.srcObject = remoteStreamRef.current;
    }
    if (remoteStreamRef.current && remoteAudioRef.current) {
      remoteAudioRef.current.srcObject = remoteStreamRef.current;
    }
  }, [phase, remoteInfo]);

  // Attach local preview when in an outgoing/active video call.
  useEffect(() => {
    if (localStreamRef.current && localVideoRef.current) {
      localVideoRef.current.srcObject = localStreamRef.current;
    }
  }, [phase, remoteInfo, camOn]);

  const startDurationTimer = () => {
    if (durationTimerRef.current) clearInterval(durationTimerRef.current);
    setDuration(0);
    durationTimerRef.current = setInterval(() => setDuration((d) => d + 1), 1000);
  };

  const fmtDuration = (s) => {
    const m = Math.floor(s / 60);
    const sec = (s % 60).toString().padStart(2, "0");
    return `${m}:${sec}`;
  };

  // ── Reachability: the shared chat Peer (p2pChat) carries calls too, so the
  // device answers on one id for chat + audio + video. Wait for it to open and
  // register the incoming-call handler on it.
  useEffect(() => {
    if (!currentUser) return undefined;
    let cancelled = false;
    let boundPeer = null;

    (async () => {
      // The chat engine boots on mount; poll briefly until the shared Peer is up.
      for (let i = 0; i < 120 && !cancelled; i++) {
        const shared = getSharedPeer();
        if (shared && !shared.destroyed && shared.open) { boundPeer = shared; break; }
        await new Promise((r) => setTimeout(r, 250));
      }
      if (cancelled) return;
      if (!boundPeer) {
        setPeerError(isNe ? "कल सेवा जडान हुन सकेन" : "Could not reach the call service");
        return;
      }

      boundPeer.on("call", (call) => {
        // Only one call at a time: auto-decline when already in a call.
        if (phaseRef.current !== "idle") {
          try { call.close(); } catch { /* closed */ }
          return;
        }
        const meta = call.metadata || {};
        setRemoteInfo({ name: meta.name || "Unknown", u: meta.u || null, video: Boolean(meta.video) });
        setPeerError(null);
        setStatusText(isNe ? "आउँदै..." : "Incoming call...");
        setPhase("incoming");
        phaseRef.current = "incoming";
        callRef.current = call;
        ringtoneRef.current.start();
        ringTimerRef.current = setTimeout(() => endCall(isNe ? "उत्तर नआएको कल" : "Missed call"), RING_TIMEOUT_MS);

        // When the app is backgrounded, surface the incoming call through
        // the service worker so the OS shows a notification (Android/PWA).
        if (document.hidden && "serviceWorker" in navigator) {
          navigator.serviceWorker.ready.then((reg) => {
            reg.active?.postMessage({
              type: "show-notification",
              title: isNe ? "आउँदै कल" : "Incoming call",
              body: meta.name || "Scriptura user",
              tag: "scriptura-call",
              url: "/",
            });
          }).catch(() => { /* SW unavailable — visual ringer still shown */ });
        }

        call.on("stream", (remoteStream) => {
          remoteStreamRef.current = remoteStream;
          startDurationTimer();
          setPhase("active");
          phaseRef.current = "active";
          ringtoneRef.current.stop();
          if (ringTimerRef.current) { clearTimeout(ringTimerRef.current); ringTimerRef.current = null; }
        });
        call.on("close", () => {
          if (phaseRef.current !== "idle") endCall(isNe ? "कल समाप्त भयो" : "Call ended");
        });
      });
    })();

    return () => {
      cancelled = true;
      cleanupMedia();
      boundPeer = null;
      // The shared Peer stays alive — chat owns its lifecycle.
    };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [currentUser?.id]);

  // ── Outgoing call trigger from Home / chat / friends ────────────────────────
  const startOutgoing = useCallback(async (friend, video) => {
    const shared = getSharedPeer();
    if (!shared || shared.destroyed || !shared.open) {
      toast.error(isNe ? "कल सेवा तयार छैन" : "Call service is not ready yet");
      return;
    }
    peerRef.current = shared;
    const handle = friend?.u || friend?.userId;
    if (!handle) {
      toast.error(isNe ? "यो साथीको खाता प्रोफाइलसँग जोडिएको छैन — कल गर्न मिल्दैन" : "This friend's account is not linked yet — cannot call");
      return;
    }
    if (phaseRef.current !== "idle") {
      toast.info(isNe ? "कल पहिले नै चालु छ" : "A call is already in progress");
      return;
    }
    try {
      setStatusText(isNe ? "जडान हुँदै..." : "Connecting...");
      const localStream = await getCallMedia(video);
      localStreamRef.current = localStream;
      setMicOn(true);
      setCamOn(video);
      setRemoteInfo({ name: friend.name || friend.n || "Friend", u: handle, video });
      setPhase("outgoing");
      phaseRef.current = "outgoing";

      const call = shared.call(peerIdFor(handle), localStream, {
        metadata: { name: getProfile()?.n || "Scriptura user", u: getProfile()?.u || null, video },
      });
      callRef.current = call;

      call.on("stream", (remoteStream) => {
        remoteStreamRef.current = remoteStream;
        startDurationTimer();
        setPhase("active");
        phaseRef.current = "active";
        setStatusText("");
      });
      call.on("close", () => {
        if (phaseRef.current !== "idle") endCall(isNe ? "कल समाप्त भयो" : "Call ended");
      });

      // No answer — stop trying after the ring timeout.
      ringTimerRef.current = setTimeout(() => {
        if (phaseRef.current === "outgoing") {
          endCall(isNe ? "उत्तर आएन" : "No answer");
        }
      }, RING_TIMEOUT_MS);
    } catch (err) {
      cleanupMedia();
      setPhase("idle");
      phaseRef.current = "idle";
      const msg = describeMediaError(err);
      toast.error(isNe ? msg.ne : msg.en);
    }
  }, [currentUser, endCall, cleanupMedia, isNe]);

  useEffect(() => {
    if (!callRequest || callRequest.ts === lastRequestTsRef.current) return;
    lastRequestTsRef.current = callRequest.ts;
    startOutgoing(callRequest.friend, callRequest.video);
  }, [callRequest, startOutgoing]);

  const acceptIncoming = async () => {
    const call = callRef.current;
    if (!call) return;
    try {
      setStatusText(isNe ? "जडान हुँदै..." : "Connecting...");
      const wantsVideo = Boolean(remoteInfo?.video);
      const localStream = await getCallMedia(wantsVideo);
      localStreamRef.current = localStream;
      setMicOn(true);
      setCamOn(wantsVideo);
      call.answer(localStream);
      setPhase("outgoing"); // still connecting until their stream arrives
      phaseRef.current = "outgoing";
    } catch (err) {
      try { call.close(); } catch { /* closed */ }
      const msg = describeMediaError(err);
      endCall(isNe ? msg.ne : msg.en);
    }
  };

  const declineIncoming = () => {
    if (callRef.current) { try { callRef.current.close(); } catch { /* closed */ } }
    endCall();
  };

  const hangup = () => {
    if (callRef.current) { try { callRef.current.close(); } catch { /* closed */ } }
    endCall(isNe ? "कल समाप्त भयो" : "Call ended");
  };

  const toggleMic = () => {
    const on = toggleTrack(localStreamRef.current, "audio", !micOn);
    setMicOn(on);
  };

  const toggleCam = () => {
    const on = toggleTrack(localStreamRef.current, "video", !camOn);
    setCamOn(on);
  };

  const inCall = phase !== "idle";
  const showVideo = Boolean(remoteInfo?.video) && (phase === "active" || phase === "outgoing");

  return (
    <>
      {/* Hidden media elements (used for audio-only calls and as the video sink) */}
      <video ref={remoteVideoRef} autoPlay playsInline className={cn("fixed inset-0 w-full h-full object-cover z-[60]", showVideo ? "" : "hidden")} />
      <audio ref={remoteAudioRef} autoPlay className="hidden" />

      {inCall && (
        <div className="fixed inset-0 z-[70] bg-background/95 backdrop-blur-xl flex flex-col">
          {/* Remote video sits behind when active */}
          {showVideo && remoteVideoRef.current && (
            <video
              className="absolute inset-0 w-full h-full object-cover"
              ref={(el) => { if (el && remoteStreamRef.current && el.srcObject !== remoteStreamRef.current) el.srcObject = remoteStreamRef.current; }}
              autoPlay playsInline
            />
          )}
          <div className={cn("relative z-10 flex-1 flex flex-col items-center justify-center px-6 text-center", showVideo && "pointer-events-none")}>
            <div className="w-24 h-24 rounded-full bg-accent/20 flex items-center justify-center mb-4 text-accent font-display font-bold text-3xl">
              {(remoteInfo?.name || "?")[0].toUpperCase()}
            </div>
            <h3 className="font-display text-xl font-semibold mb-1">{remoteInfo?.name}</h3>
            <p className="text-sm font-body text-muted-foreground mb-2">
              {phase === "incoming"
                ? (remoteInfo?.video ? (isNe ? "आउँदै भिडियो कल..." : "Incoming video call...") : (isNe ? "आउँदै अडियो कल..." : "Incoming audio call..."))
                : phase === "outgoing"
                  ? (statusText || (isNe ? "घण्टी बज्दै..." : "Ringing..."))
                  : fmtDuration(duration)}
            </p>
            {peerError && phase !== "active" && (
              <p className="text-xs font-body text-destructive max-w-xs">{peerError}</p>
            )}
          </div>

          {/* Local preview (video calls only) */}
          {showVideo && (
            <video
              ref={localVideoRef}
              autoPlay playsInline muted
              className="absolute z-10 bottom-28 right-4 w-24 sm:w-32 rounded-xl border border-border/60 shadow-lg object-cover"
            />
          )}

          {/* Controls */}
          <div className="relative z-10 pb-10 flex items-center justify-center gap-4">
            {phase === "incoming" ? (
              <>
                <button
                  onClick={declineIncoming}
                  className="w-16 h-16 rounded-full bg-red-500 text-white flex items-center justify-center shadow-lg hover:bg-red-600 transition-colors"
                  title={isNe ? "अस्वीकार" : "Decline"}
                >
                  <PhoneOff className="w-6 h-6" />
                </button>
                <button
                  onClick={acceptIncoming}
                  className="w-16 h-16 rounded-full bg-green-500 text-white flex items-center justify-center shadow-lg hover:bg-green-600 transition-colors animate-pulse"
                  title={isNe ? "स्वीकार" : "Accept"}
                >
                  <Phone className="w-6 h-6" />
                </button>
              </>
            ) : (
              <>
                <button
                  onClick={toggleMic}
                  className={cn(
                    "w-12 h-12 rounded-full flex items-center justify-center shadow transition-colors",
                    micOn ? "bg-muted text-foreground hover:bg-muted/70" : "bg-red-500 text-white"
                  )}
                  title={micOn ? (isNe ? "माइक बन्द" : "Mute") : (isNe ? "माइक खोल्नुहोस्" : "Unmute")}
                >
                  {micOn ? <Mic className="w-5 h-5" /> : <MicOff className="w-5 h-5" />}
                </button>
                {(remoteInfo?.video || localStreamRef.current?.getVideoTracks().length > 0) && (
                  <button
                    onClick={toggleCam}
                    className={cn(
                      "w-12 h-12 rounded-full flex items-center justify-center shadow transition-colors",
                      camOn ? "bg-muted text-foreground hover:bg-muted/70" : "bg-red-500 text-white"
                    )}
                    title={camOn ? (isNe ? "क्यामेरा बन्द" : "Camera off") : (isNe ? "क्यामेरा खोल्नुहोस्" : "Camera on")}
                  >
                    {camOn ? <VideoIcon className="w-5 h-5" /> : <VideoOff className="w-5 h-5" />}
                  </button>
                )}
                <button
                  onClick={hangup}
                  className="w-16 h-16 rounded-full bg-red-500 text-white flex items-center justify-center shadow-lg hover:bg-red-600 transition-colors"
                  title={isNe ? "कल रोक्नुहोस्" : "Hang up"}
                >
                  <PhoneOff className="w-6 h-6" />
                </button>
              </>
            )}
          </div>
        </div>
      )}
    </>
  );
}
