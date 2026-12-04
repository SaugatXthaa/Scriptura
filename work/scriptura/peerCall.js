// WebRTC calling over PeerJS (https://peerjs.com). Uses the free public PeerJS
// cloud signaling server — no API key or backend function required. Media flows
// directly between the two browsers (P2P) once signaling completes.
//
// Self-hosting (no Base44 involvement): the signaling server and ICE/TURN
// servers can be overridden without touching code, in order of priority:
//   1. localStorage "scriptura_peerjs_config" — JSON, per-device, e.g.:
//      {"host":"my.peer.server","port":443,"path":"/peerjs","secure":true,
//       "config":{"iceServers":[{"urls":"turn:turn.example.com","username":"u","credential":"p"}]}}
//   2. window.__PEERJS_CONFIG__ — global variable set by a wrapper/embedder
//   3. Defaults below (public PeerJS cloud + Google STUN + free OpenRelay TURN)

const PEERJS_CDN = "https://unpkg.com/peerjs@1.5.4/dist/peerjs.min.js";

// Default ICE servers: Google STUN plus the OpenRelay free TURN relay so calls
// also connect behind strict NATs/corporate firewalls (TURN relays media, but
// is only used when direct P2P fails).
const DEFAULT_ICE_SERVERS = [
  { urls: "stun:stun.l.google.com:19302" },
  { urls: "stun:global.stun.twilio.com:3478" },
  { urls: "turn:openrelay.metered.ca:80", username: "openrelayproject", credential: "openrelayproject" },
  { urls: "turn:openrelay.metered.ca:443", username: "openrelayproject", credential: "openrelayproject" },
  { urls: "turn:openrelay.metered.ca:443?transport=tcp", username: "openrelayproject", credential: "openrelayproject" },
];

// Resolve the PeerJS constructor options: defaults < window.__PEERJS_CONFIG__
// < localStorage override. Invalid JSON in localStorage is ignored safely.
export function getPeerOptions() {
  let stored = null;
  try {
    stored = JSON.parse(localStorage.getItem("scriptura_peerjs_config") || "null");
  } catch { /* invalid JSON — ignore */ }
  const injected = (typeof window !== "undefined" && window.__PEERJS_CONFIG__) || {};
  const merged = { ...injected, ...(stored || {}) };
  return {
    ...merged,
    config: {
      iceServers: [...(merged.config?.iceServers || DEFAULT_ICE_SERVERS)],
      ...(merged.config || {}),
    },
  };
}

// Human-readable diagnosis for getUserMedia failures — includes the wrapped
// WebView case (WKWebView/Android WebView must grant mic/camera permission to
// the app before the page inside it is allowed to ask).
export function describeMediaError(err) {
  const name = err?.name || "";
  if (name === "NotAllowedError" || name === "SecurityError" || err?.name === "PermissionDeniedError") {
    return {
      en: "Microphone/camera permission was blocked. Allow it in the browser (or in the app's system settings if you are using a wrapped/native build), then try again.",
      ne: "माइक/क्यामेराको अनुमति रोकिएको छ। ब्राउजरमा (वा र्याप्ड/नेटिभ बिल्डमा एपको सिस्टम सेटिङमा) अनुमति दिनुहोस्, अनि फेरि प्रयास गर्नुहोस्।",
    };
  }
  if (name === "NotFoundError" || name === "DevicesNotFoundError") {
    return {
      en: "No microphone was found on this device.",
      ne: "यो यन्त्रमा माइक भेटिएन।",
    };
  }
  if (name === "NotReadableError" || name === "TrackStartError") {
    return {
      en: "The microphone is in use by another app. Close it and try again.",
      ne: "माइक अर्को एपले प्रयोग गरिरहेको छ। बन्द गरेर फेरि प्रयास गर्नुहोस्।",
    };
  }
  if (name === "OverconstrainedError") {
    return {
      en: "The requested camera quality is not supported on this device.",
      ne: "यो यन्त्रले मागिएको क्यामेरा गुणस्तर समर्थन गर्दैन।",
    };
  }
  return {
    en: "Could not access the microphone/camera on this device.",
    ne: "यो यन्त्रमा माइक/क्यामेरा प्रयोग गर्न सकिएन।",
  };
}

let loadPromise = null;

export function loadPeerJS() {
  if (typeof window !== "undefined" && window.Peer) {
    return Promise.resolve(window.Peer);
  }
  if (loadPromise) return loadPromise;

  loadPromise = new Promise((resolve, reject) => {
    const script = document.createElement("script");
    script.src = PEERJS_CDN;
    script.async = true;
    script.onload = () => {
      if (window.Peer) {
        resolve(window.Peer);
      } else {
        loadPromise = null;
        reject(new Error("PeerJS loaded but the Peer constructor was not found"));
      }
    };
    script.onerror = () => {
      loadPromise = null;
      reject(new Error("Failed to load PeerJS from CDN — check your connection"));
    };
    document.head.appendChild(script);
  });

  return loadPromise;
}

// PeerJS ids allow alphanumerics plus "-" and "_". Prefix with the app namespace.
export function peerIdForUser(userId) {
  return `scriptura-${userId}`;
}

// Stable user id for the signed-in user (falls back to email hash when the
// platform user object has no id).
export function userIdOf(user) {
  if (user?.id) return user.id;
  const email = user?.email || "anonymous";
  let hash = 5381;
  for (let i = 0; i < email.length; i++) hash = ((hash << 5) + hash + email.charCodeAt(i)) >>> 0;
  return `email-${hash}`;
}

// Request local media. Audio-only calls skip video entirely (less permission
// friction on iOS/Android).
export async function getCallMedia(video) {
  const constraints = video
    ? { audio: true, video: { facingMode: "user", width: { ideal: 1280 }, height: { ideal: 720 } } }
    : { audio: true, video: false };
  return navigator.mediaDevices.getUserMedia(constraints);
}

// Toggle a local track kind (audio/video) on or off; returns the new state.
export function toggleTrack(stream, kind, enabled) {
  if (!stream) return false;
  const tracks = kind === "audio" ? stream.getAudioTracks() : stream.getVideoTracks();
  tracks.forEach((t) => { t.enabled = enabled; });
  return enabled;
}

// Stop every track of the given stream (used on hangup).
export function stopStream(stream) {
  if (!stream) return;
  stream.getTracks().forEach((t) => { try { t.stop(); } catch { /* already stopped */ } });
}

// Simple looping ringtone via WebAudio. Autoplay policies may block it before
// the first user gesture — the visual ringer is always shown as well.
export function createRingtone() {
  let ctx = null;
  let timer = null;

  const beep = () => {
    try {
      ctx = ctx || new (window.AudioContext || window.webkitAudioContext)();
      if (ctx.state === "suspended") ctx.resume().catch(() => {});
      const osc = ctx.createOscillator();
      const gain = ctx.createGain();
      osc.type = "sine";
      osc.frequency.value = 660;
      gain.gain.setValueAtTime(0.0, ctx.currentTime);
      gain.gain.linearRampToValueAtTime(0.18, ctx.currentTime + 0.05);
      gain.gain.linearRampToValueAtTime(0.0, ctx.currentTime + 0.45);
      osc.connect(gain).connect(ctx.destination);
      osc.start();
      osc.stop(ctx.currentTime + 0.5);
    } catch { /* audio unavailable */ }
  };

  return {
    start() {
      this.stop();
      beep();
      timer = setInterval(beep, 1500);
    },
    stop() {
      if (timer) { clearInterval(timer); timer = null; }
    },
  };
}
