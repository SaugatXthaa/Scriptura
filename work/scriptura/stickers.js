// Built-in sticker set (SVG, zero network cost) + emoji picker data shared by
// the messenger UI in both themes. Stickers are sent by index over the wire.

export const STICKERS = [
  { n: "pray", svg: `<svg viewBox="0 0 64 64"><circle cx="32" cy="32" r="30" fill="#fbbf24"/><path d="M32 14c-3 6-8 9-8 16 0 6 3 10 8 12 5-2 8-6 8-12 0-7-5-10-8-16z" fill="#f97316"/><path d="M32 42v8M26 44l-3 6M38 44l3 6" stroke="#92400e" stroke-width="2.4" stroke-linecap="round"/></svg>` },
  { n: "heart", svg: `<svg viewBox="0 0 64 64"><path d="M32 52C14 40 8 30 8 22c0-7 5-12 12-12 5 0 9 3 12 8 3-5 7-8 12-8 7 0 12 5 12 12 0 8-6 18-24 30z" fill="#ef4444"/><path d="M20 20c-3 1-5 4-5 7" stroke="#fca5a5" stroke-width="3" stroke-linecap="round" fill="none"/></svg>` },
  { n: "cross", svg: `<svg viewBox="0 0 64 64"><circle cx="32" cy="32" r="30" fill="#3b82f6"/><path d="M27 12h10v12h12v10H37v18H27V34H15V24h12z" fill="#fff"/></svg>` },
  { n: "dove", svg: `<svg viewBox="0 0 64 64"><path d="M14 40c8 2 14-2 16-8-6 0-10-3-12-8 6 1 10 0 14-3 5-4 12-4 16 1-4 1-6 3-7 6 6 8 2 18-8 22-10 3-18-2-19-10z" fill="#f8fafc"/><circle cx="40" cy="26" r="1.8" fill="#334155"/><path d="M44 30l6 2-6 2" fill="#f59e0b"/></svg>` },
  { n: "music", svg: `<svg viewBox="0 0 64 64"><circle cx="32" cy="32" r="30" fill="#a78bfa"/><path d="M26 44V20l16-4v22" stroke="#fff" stroke-width="3" fill="none" stroke-linecap="round"/><circle cx="23" cy="44" r="4.5" fill="#fff"/><circle cx="39" cy="38" r="4.5" fill="#fff"/></svg>` },
  { n: "smile", svg: `<svg viewBox="0 0 64 64"><circle cx="32" cy="32" r="28" fill="#fbbf24"/><circle cx="24" cy="26" r="3.4" fill="#78350f"/><circle cx="40" cy="26" r="3.4" fill="#78350f"/><path d="M20 36c4 7 20 7 24 0" stroke="#78350f" stroke-width="3" fill="none" stroke-linecap="round"/></svg>` },
  { n: "laugh", svg: `<svg viewBox="0 0 64 64"><circle cx="32" cy="32" r="28" fill="#fbbf24"/><path d="M18 30c2 10 8 16 14 16s12-6 14-16z" fill="#78350f"/><path d="M18 30h28" stroke="#78350f" stroke-width="2"/><circle cx="23" cy="24" r="3.4" fill="#78350f"/><circle cx="41" cy="24" r="3.4" fill="#78350f"/></svg>` },
  { n: "thumbsup", svg: `<svg viewBox="0 0 64 64"><path d="M18 30h8v22h-8a4 4 0 0 1-4-4V34a4 4 0 0 1 4-4z" fill="#f59e0b"/><path d="M28 50V29c0-2 6-6 6-12 0-4 1-6 4-6s4 3 4 7c0 3-1 6-2 9h10c3 0 5 2 4 5l-5 15c-1 3-3 3-5 3H28z" fill="#fbbf24"/></svg>` },
  { n: "fire", svg: `<svg viewBox="0 0 64 64"><path d="M32 8c3 8 10 11 10 20 0 4-2 7-4 9 1-5-2-8-6-10 1 5-2 7-4 10-2-2-4-6-4-9 0-9 5-12 8-20z" fill="#f97316"/><path d="M32 54c-8 0-12-5-12-11 0-3 1-6 3-8 0 5 3 7 6 8-1-4 1-7 3-9 2 3 5 5 5 9 2-1 4-3 5-6 2 2 3 4 3 7 0 5-4 10-9 10z" fill="#ef4444"/></svg>` },
  { n: "star", svg: `<svg viewBox="0 0 64 64"><path d="M32 8l6.5 15.5L56 26l-13 11 4 17-15-9-15 9 4-17-13-11 17.5-2.5z" fill="#facc15"/></svg>` },
  { n: "bible", svg: `<svg viewBox="0 0 64 64"><rect x="12" y="12" width="36" height="40" rx="4" fill="#7c3aed"/><rect x="46" y="14" width="8" height="36" rx="3" fill="#5b21b6"/><path d="M30 22v18M21 31h18" stroke="#fff" stroke-width="3.4" stroke-linecap="round"/></svg>` },
  { n: "amen", svg: `<svg viewBox="0 0 64 64"><circle cx="32" cy="32" r="30" fill="#fbbf24"/><path d="M32 16v20M24 28l8 8 8-8" stroke="#92400e" stroke-width="4" fill="none" stroke-linecap="round" stroke-linejoin="round"/><path d="M22 44h20" stroke="#92400e" stroke-width="3.4" stroke-linecap="round"/></svg>` },
  { n: "party", svg: `<svg viewBox="0 0 64 64"><path d="M10 54L26 18l20 20z" fill="#ec4899" transform="rotate(12 32 32)"/><circle cx="46" cy="14" r="3" fill="#f59e0b"/><circle cx="54" cy="24" r="3" fill="#3b82f6"/><circle cx="50" cy="36" r="3" fill="#22c55e"/><circle cx="40" cy="8" r="3" fill="#8b5cf6"/></svg>` },
  { n: "hug", svg: `<svg viewBox="0 0 64 64"><circle cx="32" cy="32" r="28" fill="#fbbf24"/><circle cx="23" cy="26" r="3.4" fill="#78350f"/><circle cx="41" cy="26" r="3.4" fill="#78350f"/><path d="M22 38c4 5 16 5 20 0" stroke="#78350f" stroke-width="3" fill="none" stroke-linecap="round"/><path d="M14 34c-2 6 2 12 8 12M50 34c2 6-2 12-8 12" stroke="#78350f" stroke-width="3" fill="none" stroke-linecap="round"/></svg>` },
  { n: "cool", svg: `<svg viewBox="0 0 64 64"><circle cx="32" cy="32" r="28" fill="#fbbf24"/><path d="M14 24h36v4c0 3-3 5-6 5h-8c-3 0-4-2-4-4 0 2-1 4-4 4h-8c-3 0-6-2-6-5z" fill="#1e293b"/><path d="M22 42c4 6 16 6 20 0" stroke="#78350f" stroke-width="3" fill="none" stroke-linecap="round"/></svg>` },
  { n: "flower", svg: `<svg viewBox="0 0 64 64"><g fill="#f472b6"><circle cx="32" cy="18" r="8"/><circle cx="46" cy="28" r="8"/><circle cx="42" cy="44" r="8"/><circle cx="22" cy="44" r="8"/><circle cx="18" cy="28" r="8"/></g><circle cx="32" cy="32" r="8" fill="#facc15"/></svg>` },
];

// Emoji picker categories (compact but broad enough for real chat).
export const EMOJI_GROUPS = [
  { n: "Smileys", e: "😀 😃 😄 😁 😆 😅 🤣 😂 🙂 😉 😊 😇 🥰 😍 🤩 😘 😗 😚 😋 😜 🤪 🤗 🤔 🤨 😐 😑 😶 🙄 😏 😣 😥 😮 🤐 😯 😴 😌 😔 😕 🙃 😲 ☹️ 🙁 😖 😞 😟 😤 😢 😭 😦 😧 😨 😩 🤯 😬 😰 🥵 😱 😳 🤪 😡 🤬 😠 😷 🤒 🤕 🥶 🥳 🥺 😭" },
  { n: "Gestures", e: "🙏 🤲 👏 🙌 🤝 👍 👎 👊 ✊ 🤛 🤜 ✌️ 🤞 🤟 🤘 👌 🤌 👈 👉 👆 👇 ☝️ ✋ 🤚 🖐️ 🖖 👋 🤙 💪 🦾 ✍️ 🤳 💅 👀 👁️ 👄 💋 💌 ❤️ 🧡 💛 💚 💙 💜 🖤 🤍 🤎 💔 ❣️ 💕 💞 💓 💗 💖 💘 💝" },
  { n: "Faith", e: "✝️ ☦️ ✡️ 🕊️ 🙏 📖 📜 🕯️ ⛪ 🕌 🛐 💒 ⭐ ✨ 🌟 💫 🎵 🎶 🎸 🎹 🥁 🎤" },
  { n: "Life", e: "🌱 🌸 🌼 🌻 🌈 ☀️ 🌙 ⛰️ 🏔️ 🌊 🔥 💧 🌍 🎉 🎊 🎁 🎈 🍞 🍚 🥘 🍎 ☕ 🎂 ⏰ 📅 📚 ✏️ 💡 🔑 🏠 🚗 ✈️ ⚽ 🏀 🎮 🎧 📱 💻 📷 🎁" },
];

export function isEmojiOnly(text) {
  const t = (text || "").trim();
  if (!t || t.length > 16) return false;
  // strip variation selectors, ZWJ, digits-in-keycap and whitespace
  const stripped = t.replace(/[\uFE0F\u200D\s]/g, "");
  if (!stripped) return false;
  const emojiRe = /^(\p{Extended_Pictographic}|\p{Emoji_Component})+$/u;
  return emojiRe.test(stripped);
}

export const AVATAR_EMOJIS = ["🙂", "😊", "😎", "🤗", "😇", "🔥", "🌈", "🎵", "🙏", "❤️", "⭐", "🕊️", "🎸", "📖", "🌄", "❄️"];
export const AVATAR_COLORS = ["#2563eb", "#16a34a", "#ea580c", "#7c3aed", "#db2777", "#0891b2", "#65a30d", "#d97706"];

export function stickerSVG(i) {
  return STICKERS[((i % STICKERS.length) + STICKERS.length) % STICKERS.length].svg;
}
