package com.scriptura.metropulse

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.scriptura.metropulse.audio.MetronomeEngine
import com.scriptura.metropulse.audio.MicSource
import com.scriptura.metropulse.audio.AudioBible
import com.scriptura.metropulse.bible.translation
import com.scriptura.metropulse.core.BIBLE_ALL_BOOKS
import com.scriptura.metropulse.core.CrashBox
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.delay
import com.scriptura.metropulse.core.ScripturaStore
import com.scriptura.metropulse.core.SettingsStore
import com.scriptura.metropulse.core.ScBody
import com.scriptura.metropulse.core.LocalScriptura
import com.scriptura.metropulse.core.LocalMetroPal
import com.scriptura.metropulse.core.scripturaTheme
import com.scriptura.metropulse.tuner.TunerController
import com.scriptura.metropulse.ui.AppHeader
import com.scriptura.metropulse.ui.AudioBibleMiniBar
import com.scriptura.metropulse.ui.BibleSidebar
import com.scriptura.metropulse.ui.BibleScreen
import com.scriptura.metropulse.ui.GlassSurface
import com.scriptura.metropulse.ui.GlassTab
import com.scriptura.metropulse.ui.GlassTabBar
import com.scriptura.metropulse.ui.LocalGlassBackdrop
import com.scriptura.metropulse.ui.rememberGlassBackdrop
import com.scriptura.metropulse.ui.SearchOverlay
import com.scriptura.metropulse.ui.SettingsScreen
import com.scriptura.metropulse.ui.FavoritesScreen
import com.scriptura.metropulse.ui.GuitarScreen
import com.scriptura.metropulse.ui.HomeScreen
import com.scriptura.metropulse.ui.NotesScreen
import com.scriptura.metropulse.ui.PrayerScreen
import com.scriptura.metropulse.ui.ScBibleIcon
import com.scriptura.metropulse.ui.ScGuitarIcon
import com.scriptura.metropulse.ui.ScHomeIcon
import com.scriptura.metropulse.ui.ScSongsIcon
import com.scriptura.metropulse.ui.SongsScreen
import com.scriptura.metropulse.update.BuildInfo
import com.scriptura.metropulse.update.UpdateCenter
import com.scriptura.metropulse.update.UpdateStatus
import kotlinx.coroutines.launch

/* Scriptura — the full app, ported from the web version
 * (https://scriptura-app.onrender.com). Four bottom tabs:
 * Home · Bible · Songs · Guitar. The calling and messaging features
 * (Friends / Chats / Call) were removed at the user's request, along with
 * their options in the floating pill bar. The Guitar tab
 * hosts the tuner (with the untouched guitar heads), the chord library and
 * the MetroPulse metronome. Dark Scriptura theme (deep navy + gold) by
 * default, matching the reference screenshots. */

private enum class AppTab(val id: String, val label: String, val icon: @Composable (Modifier, Color) -> Unit) {
    DAILY("daily", "Home", { m2, c2 -> ScHomeIcon(m2, c2) }),
    READ("read", "Bible", { m2, c2 -> ScBibleIcon(m2, c2) }),
    SONGS("songs", "Songs", { m2, c2 -> ScSongsIcon(m2, c2) }),
    GUITAR("guitar", "Guitar", { m2, c2 -> ScGuitarIcon(m2, c2) }),
}

private enum class Overlay { NONE, PRAYER, FAVORITES, NOTES }

/* full-screen overlays the header opens (web: settings q6, full search) */
private enum class AppScreen { MAIN, SETTINGS, SEARCH }

@Composable
fun App() {
    /* Audio hardware must NEVER be touched at app startup — on iOS an eager
     * AVAudioEngine/AVAudioSession at first frame killed sideloaded builds.
     * The lazy delegates construct the engine/mic on first access, which only
     * happens when the Guitar (tuner / metronome) tab actually opens. */
    val engine by remember { lazy { MetronomeEngine() } }
    val mic by remember { lazy { MicSource() } }
    val tunerController = remember { TunerController(mic) }
    val settings = remember { SettingsStore() }
    val store = remember { ScripturaStore(settings) }
    val scope = rememberCoroutineScope()

    var dark by remember { mutableStateOf(settings.getString("sc_theme")?.toBooleanStrictOrNull() ?: true) }
    // the App Theme PALETTE (Settings' COLD BLUES / METAL chips) — provided
    // app-wide through LocalMetroPal so EVERY tab, the settings screen and all
    // option surfaces follow the palette, exactly like the LIGHT/DARK mode
    // already does (the palette used to reach only the metronome dial)
    var pal by remember { mutableStateOf(settings.getString("pal") ?: "cold") }

    /* Crash black box report from the previous run — shown once, cleared on
     * dismiss. Null on every normal launch, so the UI is untouched unless the
     * app actually died. iOS-only forensics for the device-only launch crash. */
    var crashReport by remember { mutableStateOf(CrashBox.collect()) }

    var tab by remember { mutableStateOf(AppTab.DAILY) }
    var guitarView by remember { mutableStateOf("tuner") }
    var overlay by remember { mutableStateOf(Overlay.NONE) }
    // pending "open chapter" target for the Bible tab (Home → Read Chapter)
    var bibleBookId by remember { mutableStateOf<String?>(null) }
    var bibleChapter by remember { mutableStateOf(1) }
    // Selected Bible translation for the whole session (web: Home.jsx holds the
    // same session-scoped state). It drives the BOOK-NAME language everywhere:
    // Nepali bible selected → sidebar/book-list names render in Nepali,
    // English bible → English names (web BookSelector `language === "ne"`).
    // Persisted too: reopening the app restores the last translation used.
    var bibleTransId by remember {
        mutableStateOf(settings.getString("bible_trans")?.takeIf { it.isNotBlank() } ?: "BSB")
    }
    // header-driven overlays (web Z6): logo → sidebar, pill → search, gear → settings
    var sidebarOpen by remember { mutableStateOf(false) }
    var screen by remember { mutableStateOf(AppScreen.MAIN) }

    val theme = scripturaTheme(dark, pal)

    /* In-app OTA updates — DEFERRED so the forensic timeline can never
     * confuse the update check with startup rendering, and so the app's
     * first network activity stays clear of the critical post-launch
     * window (v1.9.7 on-device evidence: the killed run died ~2.8 s in,
     * with the LAST app-driven network request being the OTA check —
     * while the identical app ran flawlessly in Airplane Mode. The
     * network-online kill is the system's own deferred signature
     * validation, so our traffic must neither startle it nor shadow it
     * in the timeline):
     *   1. wait for the FIRST RENDERED FRAME, mark "ui-ready";
     *   2. idle 6 s (first frame, images and any heavy UI settle);
     *   3. only then attach and run the network check ("ota-start" →
     *      "ota-net" → "ota-done"; the whole check is capped at 20 s).
     * A silent kill before "ota-start" is now, by construction, not the
     * update check; a kill after "ota-done" is not in the network window.
     * Either way the report isolates the cause to the environment, not
     * the app. */
    LaunchedEffect(Unit) {
        try {
            withFrameNanos { } // resume when the first frame is produced
            CrashBox.markStage("ui-ready")
            delay(6_000)
            CrashBox.markStage("ota-start")
            UpdateCenter.attach(settings)
            if (UpdateCenter.autoCheck) {
                withTimeoutOrNull(20_000) {
                    UpdateCenter.check()
                    UpdateCenter.maybeShowPrompt()
                }
            }
        } catch (_: Throwable) {
            // a failed update check must never take the app down
        } finally {
            CrashBox.markStage("ota-done")
        }
    }

    fun openChapter(bookId: String, chapter: Int) {
        bibleBookId = bookId
        bibleChapter = chapter
        overlay = Overlay.NONE
        sidebarOpen = false
        screen = AppScreen.MAIN
        tab = AppTab.READ
    }

    fun setDark(v: Boolean) {
        settings.putString("sc_theme", v.toString())
        dark = v
    }

    fun setPal(v: String) {
        settings.putString("pal", v)
        pal = v
    }

    // Real Liquid Glass frost (iOS 26): mirror the app content into an
    // offscreen GraphicsLayer every frame; floating glass chrome (the tab
    // bar) draws a blurred copy of that layer behind its translucent fill —
    // genuine backdrop blur on Android and iOS.
    val (glassBackdrop, frostRecorder) = rememberGlassBackdrop()
    androidx.compose.runtime.CompositionLocalProvider(
        LocalScriptura provides theme,
        LocalMetroPal provides pal,
        LocalGlassBackdrop provides glassBackdrop,
    ) {
        // statusBarsPadding keeps ALL tab content (top bars, option pills,
        // settings icons) below the phone's status bar — edge-to-edge is
        // enforced on Android 15, so without this the header draws behind
        // the clock/battery. Per-screen insets were removed accordingly.
        // Root is a Box so the floating Liquid Glass tab bar can OVERLAY the
        // content (iOS 26 style): scrollable screens run underneath the glass
        // capsule, and the tuner's guitar headstock extends flush into it —
        // the neck touches the footer with no gap.
        Box(Modifier.fillMaxSize().background(theme.background).statusBarsPadding()) {
            Column(
                Modifier
                    .fillMaxSize()
                    .then(frostRecorder)
                    // track the recording node's origin so glass surfaces can
                    // align the frosted backdrop with what sits behind them
                    .onGloballyPositioned { glassBackdrop.contentOrigin = it.positionInRoot() },
            ) {
            Box(Modifier.weight(1f).fillMaxWidth()) {
                Column(Modifier.fillMaxSize()) {
                    // web: the header (logo + search + gear) shows on the Home
                    // and Bible tabs only (Z = daily || read)
                    val headerShown = screen == AppScreen.MAIN &&
                        overlay == Overlay.NONE && (tab == AppTab.DAILY || tab == AppTab.READ)
                    if (headerShown) {
                        AppHeader(
                            dark = dark,
                            sidebarOpen = sidebarOpen,
                            onLogoClick = { sidebarOpen = !sidebarOpen },
                            onOpenSearch = { screen = AppScreen.SEARCH },
                            onOpenSettings = { screen = AppScreen.SETTINGS },
                        )
                    }
                    // Screens clear the floating glass bar (bar = 64dp + 8dp
                    // bottom margin, riding on the system nav bar ≈ nav+72dp
                    // zone) EXCEPT the Guitar tab: its tuner headstock must
                    // reach the very bottom of the screen so the neck meets
                    // the glass footer with NO gap (reference IMG_6255).
                    val guitarEdgeToEdge = screen == AppScreen.MAIN &&
                        overlay == Overlay.NONE && tab == AppTab.GUITAR
                    Box(
                        Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .then(
                                if (guitarEdgeToEdge) Modifier
                                else Modifier.navigationBarsPadding().padding(bottom = 78.dp)
                            )
                    ) {
                        when (overlay) {
                            Overlay.PRAYER -> PrayerScreen(store, dark) { overlay = Overlay.NONE }
                            Overlay.FAVORITES -> FavoritesScreen(store, dark, { overlay = Overlay.NONE }, ::openChapter)
                            Overlay.NOTES -> NotesScreen(store, dark, { overlay = Overlay.NONE }, ::openChapter)
                            Overlay.NONE -> when (screen) {
                                AppScreen.SETTINGS -> SettingsScreen(
                                    store, dark,
                                    onClose = { screen = AppScreen.MAIN },
                                    onSetDark = ::setDark,
                                    onSetPal = ::setPal,
                                    onOpenChapter = ::openChapter,
                                )
                                AppScreen.SEARCH -> SearchOverlay(
                                    store, dark,
                                    onClose = { screen = AppScreen.MAIN },
                                    onOpenChapter = ::openChapter,
                                )
                                AppScreen.MAIN -> when (tab) {
                                    AppTab.DAILY -> HomeScreen(
                                        store,
                                        dark,
                                        nepaliNames = translation(bibleTransId).nepali,
                                        onReadChapter = ::openChapter,
                                        onOpenTab = { route ->
                                            when (route) {
                                                "prayer" -> overlay = Overlay.PRAYER
                                                "favorites" -> overlay = Overlay.FAVORITES
                                                "notes" -> overlay = Overlay.NOTES
                                            }
                                        },
                                        onOpenGuitarTool = { tool ->
                                            // the tuner's MICROPHONE owns the Guitar
                                            // tab — audio bible playback stops there
                                            // (user request: playable everywhere BUT
                                            // the guitar tuner)
                                            AudioBible.pause()
                                            guitarView = tool
                                            tab = AppTab.GUITAR
                                        },
                                    )
                                    AppTab.READ -> {
                                        val book = BIBLE_ALL_BOOKS.firstOrNull { it.id == bibleBookId }
                                        BibleScreen(
                                            store, dark, book, bibleChapter,
                                            initialTransId = bibleTransId,
                                            onTransIdChanged = {
                                                bibleTransId = it
                                                settings.putString("bible_trans", it)
                                            },
                                            // the reader's book pill opens the same slide-in
                                            // sidebar the header logo toggles (user request:
                                            // "make the books selection for slide menu")
                                            onOpenSidebar = { sidebarOpen = true },
                                        )
                                    }
                                    AppTab.SONGS -> SongsScreen(store, dark)
                                    AppTab.GUITAR -> GuitarScreen(guitarView, tunerController, engine, settings)
                                }
                            }
                        }
                    }
                }

                // Bible book sidebar (web S8) — toggled by the logo; picking a
                // chapter opens the reader from either the Home or Bible tab
                if (screen == AppScreen.MAIN) {
                    val sb = BIBLE_ALL_BOOKS.firstOrNull { it.id == bibleBookId }
                    BibleSidebar(
                        dark = dark,
                        open = sidebarOpen,
                        nepaliNames = translation(bibleTransId).nepali,
                        selectedBook = sb,
                        selectedChapter = bibleChapter,
                        onClose = { sidebarOpen = false },
                        onSelectChapter = { b, c -> openChapter(b.id, c) },
                    )
                }
            }

        }

            // ── GLOBAL Audio Bible mini player (reference IMG_6355) ──
            // floats above the glass tab bar while a chapter is loaded, on
            // EVERY tab except the Guitar one (its mic does the tuning —
            // entering that tab pauses playback). Slideable/seekable; tapping
            // the title opens the chapter that is playing. Playback itself
            // lives in AudioBible (audio/AudioBible.kt) and NEVER stops on a
            // tab change — Home, Songs, Notes, Settings all keep it audible.
            if (AudioBible.active && tab != AppTab.GUITAR) {
                AudioBibleMiniBar(
                    onOpenChapter = ::openChapter,
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(horizontal = 12.dp)
                        .padding(bottom = 78.dp),
                )
            }

        // ── floating Liquid Glass tab bar (iOS 26 App-Store style) ──
        // Four tabs (Friends / Chats / Call removed), same click logic as
        // before — a translucent glass capsule with a lifted lens on the
        // selected tab, overlaying the content instead of being a flat
        // footer strip.
        GlassTabBar(
            tabs = AppTab.entries.map { t -> GlassTab(t.label, t.icon) },
            selected = if (overlay == Overlay.NONE && screen == AppScreen.MAIN) tab.ordinal else -1,
            onSelect = { idx ->
                val t = AppTab.entries[idx]
                if (t == AppTab.GUITAR) {
                    // the tuner's microphone must own this tab — the audio
                    // bible pauses the moment the user enters the Guitar tab
                    AudioBible.pause()
                    guitarView = "tuner"
                }
                overlay = Overlay.NONE
                screen = AppScreen.MAIN
                sidebarOpen = false
                tab = t
            },
            modifier = Modifier.align(Alignment.BottomCenter),
        )
    }

    // crash black box report (shown only when the previous run died)
    if (crashReport != null) {
        Dialog(onDismissRequest = { CrashBox.clear(); crashReport = null }) {
            GlassSurface(
                Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                fillAlpha = 1f,
            ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(theme.card.copy(alpha = 0.55f))
                    .padding(22.dp),
            ) {
                Text(
                    "DIAGNOSTIC REPORT",
                    style = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 2.sp, color = theme.accent),
                )
                Text(
                    crashReport ?: "",
                    style = TextStyle(fontSize = 13.sp, color = theme.foreground),
                    modifier = Modifier
                        .padding(top = 10.dp)
                        .height(300.dp)
                        .verticalScroll(rememberScrollState()),
                )
                Box(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 18.dp)
                        .height(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(theme.primary)
                        .clickable { CrashBox.clear(); crashReport = null },
                    contentAlignment = Alignment.Center,
                ) {
                    Text("OK", style = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.sp, color = theme.primaryFg))
                }
            }
            }
        }
    }

    // OTA update prompt (Scriptura-styled Liquid Glass dialog)
    if (UpdateCenter.showPrompt) {
        val rel = UpdateCenter.release
        Dialog(onDismissRequest = { UpdateCenter.dismissPrompt() }) {
            GlassSurface(
                Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                fillAlpha = 1f,
            ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(theme.card.copy(alpha = 0.55f))
                    .padding(22.dp),
            ) {
                Text(
                    "UPDATE AVAILABLE",
                    style = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 2.sp, color = theme.accent),
                )
                Text(
                    "Version ${rel?.version ?: ""} is ready to install (you have ${BuildInfo.VERSION_NAME}).",
                    style = TextStyle(fontSize = 14.sp, color = theme.foreground),
                    modifier = Modifier.padding(top = 10.dp),
                )
                Row(
                    Modifier.fillMaxWidth().padding(top = 18.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        Modifier
                            .weight(1f)
                            .height(44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .border(1.dp, theme.border, RoundedCornerShape(12.dp))
                            .clickable { UpdateCenter.dismissPrompt() },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("LATER", style = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.sp, color = theme.mutedFg))
                    }
                    Box(
                        Modifier
                            .weight(1f)
                            .height(44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(theme.primary)
                            .clickable {
                                UpdateCenter.dismissPrompt()
                                scope.launch { UpdateCenter.install() }
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("INSTALL", style = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.sp, color = theme.primaryFg))
                    }
                }
            }
            }
        }
    }
}
}
