const db = globalThis.__B44_DB__ || { auth:{ isAuthenticated: async()=>false, me: async()=>null }, entities:new Proxy({}, { get:()=>({ filter:async()=>[], get:async()=>null, create:async()=>({}), update:async()=>({}), delete:async()=>({}) }) }), integrations:{ Core:{ UploadFile:async()=>({ file_url:'' }) } } };

// Shared friend-data helpers used by FriendsTab, MessengerTab and the call UI.
// A FriendRequest row: { from_user_id, from_name, from_email, to_user_id, to_email, status }.

// Fetch all friend-request rows (bounded), returning a normalized list.
export async function loadFriendRequests() {
  try {
    const rows = await db.entities.FriendRequest.list("-created_date", 200);
    return Array.isArray(rows) ? rows : (rows?.items || []);
  } catch {
    return [];
  }
}

// Pending requests addressed to me — matched by recipient user id OR by email
// (requests sent before the recipient registered only carry the email).
export function getIncomingRequests(rows, me) {
  if (!me) return [];
  return rows.filter(
    (r) => r.status === "pending" &&
      (r.to_user_id === me.id || (r.to_email && r.to_email.toLowerCase() === (me.email || "").toLowerCase()))
  );
}

// Accepted friends of mine — deduplicated by friend user id (two rows can exist
// when A adds B and B later adds A).
export function getFriends(rows, me) {
  if (!me) return [];
  const byUser = new Map();
  const byEmail = new Map();
  for (const r of rows) {
    if (r.status !== "accepted") continue;
    let friendId = null;
    let name = "";
    let email = "";
    if (r.from_user_id === me.id) {
      friendId = r.to_user_id || null;
      name = r.to_name || r.to_email || "Friend";
      email = r.to_email || "";
    } else if (r.to_user_id === me.id || (r.to_email && r.to_email.toLowerCase() === (me.email || "").toLowerCase())) {
      friendId = r.from_user_id || null;
      name = r.from_name || r.from_email || "Friend";
      email = r.from_email || "";
    } else {
      continue;
    }
    const entry = { userId: friendId, name, email };
    if (friendId) {
      const prev = byUser.get(friendId);
      if (!prev || (!prev.name && entry.name)) byUser.set(friendId, entry);
    } else if (email) {
      const key = email.toLowerCase();
      const prev = byEmail.get(key);
      if (!prev) byEmail.set(key, entry);
    }
  }
  // Email-only friends (recipient never matched by id) are kept separately unless
  // the same friend already exists with a user id.
  const emailOnly = [...byEmail.values()].filter((e) => {
    if (!e.email) return false;
    const lower = e.email.toLowerCase();
    return ![...byUser.values()].some((u) => (u.email || "").toLowerCase() === lower);
  });
  return [...byUser.values(), ...emailOnly];
}

// True when a pending request already exists between the two users in either
// direction, or they are already accepted friends.
export function hasExistingRelationship(rows, me, otherEmail, otherUserId) {
  const myEmail = (me?.email || "").toLowerCase();
  const theirEmail = (otherEmail || "").toLowerCase();
  return rows.some((r) => {
    const rFrom = (r.from_email || "").toLowerCase();
    const rTo = (r.to_email || "").toLowerCase();
    const idMatch =
      (r.from_user_id === me?.id && otherUserId && r.to_user_id === otherUserId) ||
      (r.to_user_id === me?.id && otherUserId && r.from_user_id === otherUserId);
    const emailMatch =
      ((rFrom === myEmail && rTo === theirEmail) || (rFrom === theirEmail && rTo === myEmail));
    return (idMatch || emailMatch) && (r.status === "pending" || r.status === "accepted");
  });
}

// Enrich friend entries with names from the User entity when the stored
// snapshot is missing one.
export async function resolveFriendNames(friends) {
  if (!friends.length) return friends;
  const ids = friends.filter((f) => f.userId).map((f) => f.userId);
  if (!ids.length) return friends;
  let users = [];
  try {
    users = await db.entities.User.filter({ id: { $in: ids } });
  } catch {
    try {
      users = await db.entities.User.list();
    } catch {
      return friends;
    }
  }
  const byId = new Map(users.map((u) => [u.id, u]));
  return friends.map((f) => {
    if (f.userId && byId.has(f.userId)) {
      const u = byId.get(f.userId);
      return { ...f, name: u.full_name || f.name, email: u.email || f.email };
    }
    return f;
  });
}
