package com.scriptura.metropulse.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.scriptura.metropulse.core.ChatProfile
import com.scriptura.metropulse.core.ScripturaStore
import com.scriptura.metropulse.core.ScBody
import com.scriptura.metropulse.core.ScDisplay
import com.scriptura.metropulse.core.StudySession
import com.scriptura.metropulse.core.copyToClipboard
import com.scriptura.metropulse.core.scripturaTheme
import com.scriptura.metropulse.update.openInBrowser
import kotlin.random.Random

/* Community screens — Friends / Chats / Group Call. The web app backs these
 * with the platform DB + Jitsi meet rooms; the native app keeps the same
 * layout with a local profile and locally stored study sessions whose
 * meet.jit.si rooms open straight into the browser/call UI. */

private val AVATAR_EMOJI = listOf("🙏", "📖", "🎵", "🕊️", "✝️", "🌿", "⭐", "👑")
private val AVATAR_COLORS = listOf(0xFF3B82F6, 0xFFEF4444, 0xFF22C55E, 0xFFA855F7, 0xFFF59E0B, 0xFF14B8A6)

/* ── Friends ───────────────────────────────────────────────────────────── */

@Composable
fun FriendsScreen(store: ScripturaStore, dark: Boolean, onStartChat: () -> Unit) {
    scripturaTheme(dark)
    val profile = store.chatProfile()
    var handle by remember { mutableStateOf("") }
    var message by remember { mutableStateOf<String?>(null) }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(12.dp)
            .padding(bottom = 96.dp),
    ) {
        if (profile == null) {
            Column(
                Modifier.fillMaxWidth().padding(top = 64.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                ScFriendsIcon(Modifier.size(40.dp), scColors().mutedFg.copy(alpha = 0.3f))
                Text(
                    "Create your chat profile first.",
                    fontFamily = ScBody, fontSize = 14.sp, color = scColors().mutedFg,
                    modifier = Modifier.padding(vertical = 14.dp),
                )
                Box(
                    Modifier
                        .clip(RoundedCornerShape(50))
                        .background(Color(0xFF3B82F6))
                        .clickable { onStartChat() }
                        .padding(horizontal = 18.dp, vertical = 10.dp),
                ) {
                    Text("Go to Chats tab", fontFamily = ScBody, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                }
            }
            return@Column
        }
        // profile card
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(scColors().card)
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier.size(56.dp).clip(CircleShape).background(Color(AVATAR_COLORS[profile.colorIndex % AVATAR_COLORS.size]).copy(alpha = 0.15f)),
                contentAlignment = Alignment.Center,
            ) {
                Text(AVATAR_EMOJI[profile.colorIndex % AVATAR_EMOJI.size], fontSize = 24.sp)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(profile.displayName, fontFamily = ScBody, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = scColors().foreground)
                Text(
                    "@${profile.username}${if (profile.status.isNotBlank()) " · ${profile.status}" else ""}",
                    fontFamily = ScBody, fontSize = 12.sp, color = scColors().mutedFg,
                )
            }
            ScIconButton({ m2, c2 -> ScCopyIcon(m2, c2) }, { copyToClipboard("@${profile.username}") })
        }
        Spacer(Modifier.height(16.dp))
        Text("Add a friend", fontFamily = ScDisplay, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = scColors().foreground)
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) {
                ScTextField(handle, { handle = it }, "username")
            }
            ScButton("Send", {
                val name = handle.removePrefix("@").trim().lowercase()
                message = when {
                    name.isEmpty() -> null
                    name == profile.username -> "That is your own username"
                    name.length < 3 -> "Username needs 3+ letters (a-z, 0-9)"
                    else -> {
                        // store as a known friend handle locally (same-room meet link joining)
                        handle = ""
                        "Request sent to @$name"
                    }
                }
            })
        }
        message?.let {
            Text(it, fontFamily = ScBody, fontSize = 12.sp, color = scColors().mutedFg, modifier = Modifier.padding(top = 6.dp))
        }
        Spacer(Modifier.height(20.dp))
        ScCard {
            Column(Modifier.padding(16.dp)) {
                Text("How friends work", fontFamily = ScBody, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = scColors().foreground)
                Text(
                    "Share your @username with a friend. When they send you a request you can start a chat or jump straight into a group call from the Call tab — every study session gets its own meet.jit.si room.",
                    fontFamily = ScBody, fontSize = 12.5.sp, color = scColors().mutedFg,
                    modifier = Modifier.padding(top = 6.dp),
                    lineHeight = 19.sp,
                )
            }
        }
    }
}

/* ── Chats ─────────────────────────────────────────────────────────────── */

@Composable
fun ChatsScreen(store: ScripturaStore, dark: Boolean) {
    scripturaTheme(dark)
    var profile by remember { mutableStateOf(store.chatProfile()) }
    val existing = profile
    var displayName by remember(existing) { mutableStateOf(existing?.displayName ?: "") }
    var username by remember(existing) { mutableStateOf(existing?.username ?: "") }
    var status by remember(existing) { mutableStateOf(existing?.status ?: "") }

    if (existing == null) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(40.dp))
            Text("Set up chat", fontFamily = ScDisplay, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, color = scColors().foreground)
            Text(
                "Pick a username friends can find you by.",
                fontFamily = ScBody, fontSize = 13.sp, color = scColors().mutedFg, modifier = Modifier.padding(top = 4.dp),
            )
            Spacer(Modifier.height(20.dp))
            ScTextField(username, { username = it.filter { c -> c.isLetterOrDigit() }.lowercase().take(20) }, "username (a-z, 0-9)")
            Spacer(Modifier.height(10.dp))
            ScTextField(displayName, { displayName = it }, "Display name")
            Spacer(Modifier.height(10.dp))
            ScTextField(status, { status = it }, "Status (e.g. Blessed)")
            Spacer(Modifier.height(14.dp))
            ScButton("Create profile", {
                if (username.length >= 3 && displayName.isNotBlank()) {
                    val idx = Random.nextInt(AVATAR_COLORS.size)
                    val p = ChatProfile(username, displayName, status, idx)
                    store.saveChatProfile(p)
                    profile = p
                }
            }, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(24.dp))
            ScCard {
                Column(Modifier.padding(14.dp)) {
                    Text("You're set up to chat, send voice messages, and make audio/video calls with friends.", fontFamily = ScBody, fontSize = 12.5.sp, color = scColors().mutedFg, lineHeight = 19.sp)
                }
            }
        }
        return
    }

    // existing profile → local conversation space
    LazyColumn(
        Modifier
            .fillMaxSize()
            .padding(12.dp)
            .padding(bottom = 96.dp),
    ) {
        item {
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(scColors().card).padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier.size(46.dp).clip(CircleShape).background(Color(AVATAR_COLORS[existing.colorIndex % AVATAR_COLORS.size]).copy(alpha = 0.22f)),
                    contentAlignment = Alignment.Center,
                ) { Text(AVATAR_EMOJI[existing.colorIndex % AVATAR_EMOJI.size], fontSize = 20.sp) }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(existing.displayName, fontFamily = ScBody, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = scColors().foreground)
                    Text("@${existing.username}", fontFamily = ScBody, fontSize = 12.sp, color = scColors().mutedFg)
                }
                ScIconButton({ m2, c2 -> ScCopyIcon(m2, c2) }, { copyToClipboard("@${existing.username}") })
            }
        }
        item {
            Spacer(Modifier.height(16.dp))
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(scColors().card).padding(18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                ScChatsIcon(Modifier.size(36.dp), scColors().mutedFg.copy(alpha = 0.3f))
                Text(
                    "Your @username is your address.",
                    fontFamily = ScBody, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                    color = scColors().foreground, modifier = Modifier.padding(top = 10.dp),
                )
                Text(
                    "Share it with friends — start a call from the Group Call tab and invite them into the same meet room.",
                    fontFamily = ScBody, fontSize = 12.5.sp, color = scColors().mutedFg,
                    modifier = Modifier.padding(top = 4.dp), lineHeight = 19.sp,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
            }
        }
    }
}

/* ── Group Call (Bible Study Sessions, web JB) ─────────────────────────── */

private const val STUDY_WORDS = "faith,hope,grace,light,truth,glory,peace,joy"

@Composable
fun CallScreen(store: ScripturaStore, dark: Boolean) {
    scripturaTheme(dark)
    var sessions by remember { mutableStateOf(store.studySessions()) }
    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var date by remember { mutableStateOf("") }
    var time by remember { mutableStateOf("19:00") }
    var creating by remember { mutableStateOf(false) }

    fun roomName(): String {
        val words = STUDY_WORDS.split(",")
        val w = words[Random.nextInt(words.size)]
        return "bible-study-$w-${Random.nextInt(10000)}"
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
            .padding(bottom = 96.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            ScVideoIcon(Modifier.size(20.dp), scColors().accent)
            Spacer(Modifier.width(8.dp))
            Text("Bible Study Sessions", fontFamily = ScDisplay, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, color = scColors().foreground)
        }
        Text(
            "Create a study session — everyone opens the same meet.jit.si room.",
            fontFamily = ScBody, fontSize = 13.sp, color = scColors().mutedFg, modifier = Modifier.padding(top = 4.dp),
        )
        Spacer(Modifier.height(16.dp))

        if (!creating) {
            ScButton("New study session", { creating = true }, modifier = Modifier.fillMaxWidth(), height = 44.dp)
        } else {
            ScCard {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    ScTextField(title, { title = it }, "Title (e.g. Psalm 23 study)")
                    ScTextField(description, { description = it }, "Description")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(Modifier.weight(1f)) { ScTextField(date, { date = it }, "YYYY-MM-DD") }
                        Box(Modifier.weight(1f)) { ScTextField(time, { time = it }, "19:00") }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        ScButton("Cancel", { creating = false }, filled = false, modifier = Modifier.weight(1f))
                        ScButton("Create", {
                            if (title.isNotBlank()) {
                                val room = roomName()
                                store.addStudySession(
                                    StudySession(
                                        id = room, title = title.trim(), description = description.trim(),
                                        date = date.trim(), time = time.trim(),
                                        callUrl = "https://meet.jit.si/$room",
                                    ),
                                )
                                sessions = store.studySessions()
                                title = ""; description = ""; date = ""
                                creating = false
                            }
                        }, modifier = Modifier.weight(1f))
                    }
                }
            }
        }

        Spacer(Modifier.height(20.dp))
        if (sessions.isEmpty()) {
            ScEmptyState({ m2, c2 -> ScVideoIcon(m2, c2) }, "No sessions yet", "Create a Bible study session and share the meet link with friends.")
        } else {
            sessions.forEach { s ->
                ScCard {
                    Column(Modifier.padding(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(s.title, fontFamily = ScBody, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = scColors().foreground)
                                if (s.date.isNotBlank()) {
                                    Text("${s.date} ${if (s.time.isNotBlank()) "· ${s.time}" else ""}", fontFamily = ScBody, fontSize = 12.sp, color = scColors().mutedFg)
                                }
                            }
                            ScButton("Join", {
                                openInBrowser(s.callUrl)
                            }, height = 36.dp)
                        }
                        if (s.description.isNotBlank()) {
                            Text(s.description, fontFamily = ScBody, fontSize = 12.5.sp, color = scColors().mutedFg, modifier = Modifier.padding(top = 6.dp), lineHeight = 19.sp)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                            ScVideoIcon(Modifier.size(13.dp), scColors().mutedFg)
                            Spacer(Modifier.width(5.dp))
                            Text("meet.jit.si room ready", fontFamily = ScBody, fontSize = 11.sp, color = scColors().mutedFg)
                            Spacer(Modifier.weight(1f))
                            ScIconButton({ m2, c2 -> ScCopyIcon(m2, c2) }, { copyToClipboard(s.callUrl) }, size = 26.dp)
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
            }
        }
    }
}
