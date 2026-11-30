// WebRTC calling over PeerJS (https://peerjs.com). Uses the free public PeerJS
// cloud signaling server — no API key or backend function required. Media flows
// directly between the two browsers (P2P) once signaling completes.

const PEERJS_CDN = "https://unpkg.com/peerjs@1.5.4/dist/peerjs.min.js";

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
