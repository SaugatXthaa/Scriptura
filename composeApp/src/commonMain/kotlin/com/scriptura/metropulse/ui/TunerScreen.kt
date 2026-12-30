package com.scriptura.metropulse.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.scriptura.metropulse.audio.MetronomeEngine
import com.scriptura.metropulse.core.ScBackHandler
import com.scriptura.metropulse.core.SettingsStore
import com.scriptura.metropulse.core.TUNING_FAMILIES
import com.scriptura.metropulse.core.Tuning
import com.scriptura.metropulse.core.HeadDef
import com.scriptura.metropulse.core.instrument
import com.scriptura.metropulse.core.ne
import com.scriptura.metropulse.core.openAppSettings
import com.scriptura.metropulse.core.prettyNote
import com.scriptura.metropulse.core.requestMicPermission
import com.scriptura.metropulse.core.tunerColors
import com.scriptura.metropulse.core.watchAppLifecycle
import com.scriptura.metropulse.tuner.NoteMath
import com.scriptura.metropulse.tuner.TunerController
import com.scriptura.metropulse.tuner.TuningCatalog

/* Tuner page — the same design as TunerView.jsx / IMG_5907: title + instrument
 * pill, gauge panel, guitar heads straight on the page (no box), Manual/Auto
 * pill, full-page heads mode and the full-page instrument picker.
 *
 * v1.56 — the instrument pill now opens the instrument's TUNING LIST page
 * (user: "when user presses to guitar open the guitar tab and list the tuning
 * options and provide back option to get back do same for all instruments"):
 * categorized presets from TuningCatalog, search, the global transpose
 * stepper, the Custom Tuning Builder and the existing heads-picker. The
 * gauge, the heads, the peg layout, the string label distances, the
 * Manual/Auto pill and the mic-permission flow are untouched — the targets
 * simply come from the catalog (MIDI integers + transpose) instead of the
 * single hard-coded standard table. The scroll states of BOTH overlays are
 * hoisted to this composable, so back-and-reopen restores the exact scrolled
 * position (user request).
 *
 * v1.57 — back from the tunings list opens the INSTRUMENTS LIST (the
 * pre-v1.56 "Select instrument" page) instead of dropping straight onto the
 * tuner, and the tunings list's "Switch instrument" chip is removed (user
 * requests): Tuner → tunings list ⇢ instruments list ⇢ tuner, with every
 * list keeping its exact scroll position.
 *
 * v1.61 — the instrument pill ABOVE the tuner animation now opens the
 * INSTRUMENTS SELECTION FIRST — every single time (user: "when user presses
 * to this guitar 6 strings option in top always show the instruments
 * selection first … when user presses the instrument option above of tuner
 * animation then again show the list of instruments"). Picking an instrument
 * shows its TUNING CATEGORIES list, picking a category shows that
 * category's tunings (the selection section), and the tuner follows the
 * selected tuning; a CLOSE (X) at the top-left of the categories chooser
 * closes it straight onto the tuner with the selected tuning applied
 * (TunerTuningsPage). */

@Composable
fun TunerScreen(controller: TunerController, engine: MetronomeEngine, settings: SettingsStore) {
    // session selection lives in the controller's StateFlow (survives tab
    // switches and app restarts — persisted via SettingsStore)
    val tunerState by controller.state.collectAsState()
    var pickerOpen by remember { mutableStateOf(false) }
    var tuningsOpen by remember { mutableStateOf(false) }
    var headsOpen by remember { mutableStateOf(false) }
    // custom editor request — kept non-null through the exit animation
    var editorReq by remember { mutableStateOf<CustomEditorRequest?>(null) }
    var editorVisible by remember { mutableStateOf(false) }

    // HOISTED SCROLL STATES (exact scroll restore on back + reopen)
    val pickerScroll = rememberScrollState()
    val tuningsScrolls = remember { mutableMapOf<String, ScrollState>() }

    val instKey = tunerState.selectedInstrument
    val manualIdx = tunerState.lockedStringIndex
    val transpose = tunerState.transposeSemitones

    // targets: active catalog/custom preset + global transposition, as MIDI
    // integers → note names (headstock labels, same rendering as always)
    // and frequencies (DSP). Standard + 0 transpose reproduces the previous
    // strings bit-for-bit.
    val resolved = TuningCatalog.resolve(instKey, tunerState.selectedPresetId, tunerState.customTunings)
    val activeMidi = TuningCatalog.transposed(resolved.midi, transpose)
    val targets = activeMidi.map { NoteMath.noteWithOctave(it) }
    val targetNotes = targets
    val targetFreqs = activeMidi.map { NoteMath.midiToFreq(it) }

    // push targets + manual lock into the controller
    controller.targetFreqs = targetFreqs
    controller.targetMidis = activeMidi
    controller.manualIdx = manualIdx
    LaunchedEffect(instKey, resolved.id, transpose) { controller.resetForNewTargets() }
    LaunchedEffect(Unit) { controller.start() }
    /* leaving the tuner screen MUST release the mic + the play-and-record
     * session: a live recorder after the tuner closes is what blocked
     * Bluetooth A2DP (songs silent in BT earbuds, BT disconnecting) and
     * held the route hostage when the user switched to Songs. */
    DisposableEffect(Unit) { onDispose {
        controller.stop()
        engine.stopReferenceTone()
    } }

    /* CONTEXTUAL mic permission (user: tuner "not tuning anything"): the old
     * flow asked for RECORD_AUDIO exactly once at app launch — a user who
     * denied that pre-emptive prompt (before ever seeing the tuner) was
     * stranded forever: every start() failed with "allow it in system
     * settings" and no dialog ever came again. Now, when the tuner opens
     * without mic access, the system permission dialog is requested right
     * here; a grant immediately starts the tuner. A denial keeps the hint
     * visible — tapping it then opens the app's settings page. */
    var micAskedFor by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(tunerState.error) {
        val err = tunerState.error ?: return@LaunchedEffect
        if (micAskedFor == err) return@LaunchedEffect
        micAskedFor = err
        if (!err.contains("settings")) {
            requestMicPermission { granted -> if (granted) controller.start() }
        }
    }

    /* MIC ACCESS POLICY (user request): the microphone may run ONLY while the
     * app is in the foreground AND the tuner screen is open. Minimizing the
     * app (or answering a call, opening another app) STOPS the mic — the
     * Dynamic Island / privacy dot must go dark — and coming back restarts
     * it automatically. Tab changes are covered by onDispose above. */
    var micWasRunning by remember { mutableStateOf(false) }
    DisposableEffect(Unit) {
        val dispose = watchAppLifecycle(
            onBackground = {
                micWasRunning = controller.state.value.listening
                controller.stop()
                // a ringing reference string must NOT keep playing while the
                // app is in the background (user: the string sound kept going
                // until the app was reopened and closed again)
                engine.stopReferenceTone()
            },
            onForeground = {
                if (micWasRunning && !controller.state.value.listening) {
                    micWasRunning = false
                    controller.start()
                }
            },
        )
        onDispose { dispose() }
    }

    val detIdx = tunerState.targetIdx
    val showIdx = if (detIdx != null) detIdx else manualIdx
    val stringLabel = showIdx?.let { idx -> targets.getOrNull(idx)?.let { n -> "STRING: " + prettyNote(n) } } ?: ""
    val devIdx = detIdx ?: manualIdx
    val detected = tunerState.detectedFreq
    val centsNow = tunerState.cents
    val freqText = when {
        !tunerState.listening -> ""
        detected != null -> fmtHz(detected - (devIdx?.let { targetFreqs.getOrNull(it) } ?: 0.0))
        else -> "-- Hz"
    }
    val statusText = when {
        !tunerState.listening -> ""
        centsNow == null ->
            manualIdx?.let { idx -> targets.getOrNull(idx)?.let { "Play string " + prettyNote(it) } } ?: ne("Listening…", "सुन्दै…")
        tunerState.inTune -> ne("PERFECT", "ठीक छ")
        // reference wording: too low (flat) → tighten = PULL UP, too high
        // (sharp) → loosen = PULL DOWN (user replaced "TUNE DOWN")
        centsNow < 0 -> ne("PULL UP", "माथि तान्नुहोस्")
        else -> ne("PULL DOWN", "तल तान्नुहोस्")
    }
    val dark = scColors().isDark
    val tc = tunerColors(dark)

    // system back gesture walks the overlay stack innermost-out (user: back
    // should behave like the app's own back option). v1.61 flow: selection
    // section ⇢ categories (inside TunerTuningsPage) ⇢ instruments list ⇢
    // tuner — the categories page's own ScBackHandler pops its selection
    // stage first; this handler then walks the categories chooser back to
    // the instruments list, exactly the v1.57 destination.
    ScBackHandler(enabled = editorVisible || pickerOpen || tuningsOpen || headsOpen) {
        when {
            editorVisible -> editorVisible = false   // request kept for the exit animation
            pickerOpen -> pickerOpen = false         // instruments list → tuner
            tuningsOpen -> { tuningsOpen = false; pickerOpen = true }   // categories chooser → instruments list
            headsOpen -> headsOpen = false
        }
    }

    val statusFill = when {
        tunerState.inTune -> tc.statusGood
        tunerState.listening && tunerState.cents != null && !tunerState.inTune -> tc.statusOff
        else -> tc.statusIdle
    }

    fun onPegTap(idx: Int) {
        if (manualIdx == idx) {
            controller.setLockedString(null)
        } else {
            controller.setLockedString(idx)
            controller.resetForNewTargets()
            targetFreqs.getOrNull(idx)?.let { engine.playReferenceTone(it, refTimbre(instKey)) }
        }
    }
    fun manualFromAuto() {
        if (manualIdx == null) {
            // Manual mode opens on the LAST string — the low "bass E" of the
            // standard 6-string (targets are ordered low→high, so index 0) —
            // and likewise the lowest string of every instrument (user request)
            val idx = 0
            controller.setLockedString(idx)
            controller.resetForNewTargets()
            targetFreqs.getOrNull(idx)?.let { engine.playReferenceTone(it, refTimbre(instKey)) }
        }
    }

    Box(Modifier.fillMaxSize().background(tc.pageBg)) {
        // status bar is padded at the App root — do NOT pad again here
        Column(Modifier.fillMaxSize()) {
            // top bar — instrument pill only (the "Tuner" label is removed per
            // user request). v1.61: the pill sits ABOVE the tuner animation
            // and opens the INSTRUMENTS SELECTION FIRST — ALWAYS (user:
            // "when user presses to this guitar 6 strings option in top always
            // show the instruments selection first … and when user presses
            // the instrument option above of tuner animation then again show
            // the list of instruments"); picking an instrument continues to
            // its tuning categories.
            Row(
                Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 10.dp).height(42.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier
                        .height(42.dp)
                        .widthIn(max = 240.dp)
                        .clip(RoundedCornerShape(50))
                        .background(glassFillBrush(dark))
                        .border(1.dp, glassRimBrush(dark), RoundedCornerShape(50))
                        .noRippleClickable { pickerOpen = true }
                        .padding(horizontal = 16.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column {
                            Text(
                                instrument(instKey).name.replace("-string", " strings"),
                                maxLines = 1,
                                style = TextStyle(fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold, color = tc.titleInk),
                            )
                            Text(
                                resolved.name + if (transpose != 0) (if (transpose > 0) " +" else " −") + kotlin.math.abs(transpose) else "",
                                maxLines = 1,
                                style = TextStyle(fontSize = 9.sp, fontWeight = FontWeight.Medium, color = tc.titleInk.copy(alpha = 0.55f)),
                            )
                        }
                        Spacer(Modifier.width(6.dp))
                        ChevronDownIcon(Modifier.size(13.dp), tc.titleInk)
                    }
                }
                Spacer(Modifier.weight(1f))
            }

            Spacer(Modifier.height(2.dp))

            // gauge panel
            Box(Modifier.fillMaxWidth().padding(horizontal = 10.dp)) {
                TunerGauge(
                    cents = tunerState.cents,
                    inTune = tunerState.inTune,
                    off = tunerState.listening && tunerState.cents != null && !tunerState.inTune,
                    freqText = freqText,
                    statusText = statusText,
                    statusFill = statusFill,
                    stringLabel = stringLabel,
                )
            }

            // heads — no box outline, fill the remaining space EXACTLY and
            // bottom-aligned: the guitar neck runs to the very bottom of the
            // screen so it meets the floating glass tab bar with NO gap
            // (reference IMG_6255). The Manual/Auto pill floats over the
            // neck, just above the tab bar, instead of stealing a row below
            // it (which used to leave the art short of the footer).
            Box(Modifier.weight(1f).fillMaxWidth()) {
                HeadsSection(
                    instKey = instKey,
                    targets = targetNotes,
                    showIdx = showIdx,
                    onPegTap = { idx -> onPegTap(idx) },
                    fullPage = false,
                    onOpenFull = { headsOpen = true },
                    onBackFromFull = {},
                    modifier = Modifier.fillMaxSize(),
                )

                // Manual | Auto pill (floats over the artwork bottom, just
                // above the floating glass tab bar)
                Row(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(bottom = 68.dp),
                    horizontalArrangement = Arrangement.Center,
                ) {
                    ManualAutoPill(manualIdx != null, onManual = { manualFromAuto() }, onAuto = { controller.setLockedString(null) }, dark = dark)
                }
            }
        }

        // floating mic hint (never shifts the layout) — tapping it asks the
        // OS for the microphone again (the request now fires from the tuner,
        // not only once at launch); when the permission was permanently
        // denied it opens the system settings page for this app
        tunerState.error?.let { err ->
            Box(
                Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 56.dp)
                    .padding(horizontal = 24.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFFFEF3C7))
                    .clickable {
                        if (err.contains("settings")) {
                            openAppSettings()
                        } else {
                            requestMicPermission { granted ->
                                if (granted) controller.start()
                                else openAppSettings()
                            }
                        }
                    }
                    .padding(horizontal = 14.dp, vertical = 8.dp),
            ) {
                Text(err, style = TextStyle(fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF92400E)), textAlign = TextAlign.Center)
            }
        }

        // full-page heads mode — the very same HeadsSection rendered fullscreen
        // (bitmaps are cached, so nothing re-decodes and nothing flickers)
        AnimatedVisibility(visible = headsOpen, enter = fadeIn(), exit = fadeOut()) {
            Box(Modifier.fillMaxSize().background(tc.pageBg)) {
                HeadsSection(
                    instKey = instKey,
                    targets = targetNotes,
                    showIdx = showIdx,
                    onPegTap = { idx -> onPegTap(idx) },
                    fullPage = true,
                    onOpenFull = {},
                    onBackFromFull = { headsOpen = false },
                )
                Row(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(bottom = 68.dp),
                    horizontalArrangement = Arrangement.Center,
                ) {
                    ManualAutoPill(manualIdx != null, onManual = { manualFromAuto() }, onAuto = { controller.setLockedString(null) }, dark = dark)
                }
            }
        }

        // per-instrument TUNING CHOOSER — reached AFTER an instrument is
        // picked from the (always-first) instruments list: it opens on the
        // instrument's TUNING CATEGORIES, a category choice shows its
        // selection section, and the top-left CLOSE (X) dismisses the whole
        // chooser straight onto the tuner with the selected tuning applied
        // (user request). Its ScrollState is hoisted above (one per
        // instrument) and the chooser always opens on the categories top.
        AnimatedVisibility(visible = tuningsOpen, enter = fadeIn(), exit = fadeOut()) {
            TunerTuningsPage(
                instKey = instKey,
                activePresetId = tunerState.selectedPresetId,
                transpose = transpose,
                customTunings = tunerState.customTunings,
                scroll = tuningsScrolls.getOrPut(instKey) { ScrollState(0) },
                onSelectPreset = { controller.selectPreset(it) },
                onTranspose = { controller.setTranspose(it) },
                onNewCustom = {
                    editorReq = CustomEditorRequest(null, resolved.midi)
                    editorVisible = true
                },
                onEditCustom = { ct ->
                    editorReq = CustomEditorRequest(ct, ct.midi)
                    editorVisible = true
                },
                onClose = { tuningsOpen = false },
            )
        }

        // instrument picker — FULL PAGE instruments list (IMG_6731). v1.61:
        // this list is the pill's FIRST and ONLY destination (user: pressing
        // the instrument option above the tuner animation shows the
        // instruments selection), and picking an instrument opens ITS tuning
        // categories (preserving that instrument's scroll); this list's back
        // closes to the tuner
        AnimatedVisibility(visible = pickerOpen, enter = fadeIn(), exit = fadeOut()) {
            InstrumentPicker(
                instKey = instKey,
                tuningId = null,
                scroll = pickerScroll,
                onSelect = { hd, _ ->
                    controller.selectInstrument(hd.inst)
                    pickerOpen = false
                    tuningsOpen = true
                },
                onClose = { pickerOpen = false },
            )
        }

        // custom tuning editor — modal over everything
        AnimatedVisibility(visible = editorVisible, enter = fadeIn(), exit = fadeOut()) {
            val req = editorReq
            if (req != null) {
                CustomTuningEditor(
                    instKey = instKey,
                    editing = req.editing,
                    baseMidi = req.base,
                    onSave = { ct ->
                        controller.saveCustomTuning(ct)
                        editorVisible = false
                    },
                    onDelete = {
                        req.editing?.let { controller.deleteCustomTuning(it.id) }
                        editorVisible = false
                    },
                    onClose = { editorVisible = false },
                )
            }
        }
    }
}

@Composable
private fun ManualAutoPill(manualActive: Boolean, onManual: () -> Unit, onAuto: () -> Unit, dark: Boolean) {
    // reference IMG_6295: a SMALL centered pill (~174×34pt), not a full-width
    // bar — GlassSegmented's weighted row otherwise stretches to the screen
    GlassSegmented(
        options = listOf(ne("Manual", "म्यानुअल"), ne("Auto", "अटो")),
        selected = if (manualActive) 0 else 1,
        onSelect = { if (it == 0) onManual() else onAuto() },
        modifier = Modifier.width(176.dp),
        height = 34.dp,
        fontSize = 13.sp,
        dark = dark,
    )
}

/* ── full-page instrument picker (heads browser) ───────────────────── */

@Composable
fun InstrumentPicker(
    instKey: String,
    tuningId: String?,
    onSelect: (HeadDef, Tuning) -> Unit,
    onClose: () -> Unit,
    // hoisted ScrollState (exact scroll restore on back + reopen); callers
    // that don't pass one keep the previous self-contained behaviour
    scroll: ScrollState? = null,
) {
    // the picker follows the app theme as well (dark sheet in dark, light in light)
    val tc = tunerColors(scColors().isDark)
    val sc = scroll ?: rememberScrollState()
    // warm all six BASE artworks in the BACKGROUND the moment the sheet
    // opens — the rows below call HeadImages.bitmap() for every family and
    // the decode must never run on the UI thread (async cache; the art pops
    // in within a beat the first time, then stays cached)
    LaunchedEffect(Unit) {
        com.scriptura.metropulse.headdata.HeadArtIndex.baseKeys.forEach { HeadImages.warmUp(listOf(it)) }
    }
    Column(Modifier.fillMaxSize().background(tc.sheetBg)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(36.dp).clickable { onClose() }, contentAlignment = Alignment.Center) {
                ScArrowLeft(Modifier.size(20.dp), tc.sheetSub) // v1.67.0: user back-arrow SVG
            }
            Spacer(Modifier.width(10.dp))
            Text(ne("Select instrument", "बाज छान्नुहोस्"), modifier = Modifier.weight(1f), style = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.Bold, color = tc.sheetText))
            // X — closes the WHOLE instrument-choosing tab straight onto the
            // tuner (user: "remove this 6 heads text and add x icon for
            // closing the whole tab"); the old "$n heads" counter is gone
            Box(Modifier.size(36.dp).clickable { onClose() }, contentAlignment = Alignment.Center) {
                ScCloseIcon(Modifier.size(20.dp), tc.sheetSub)
            }
        }
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(sc)
                .navigationBarsPadding()
                .padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 84.dp),
        ) {
            TUNING_FAMILIES.forEach { f ->
                Text(
                    f.label.uppercase(),
                    modifier = Modifier.padding(start = 4.dp, top = 10.dp, bottom = 8.dp),
                    style = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.5.sp, color = tc.sheetHead),
                )
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    f.heads.forEach { hd ->
                        val cur = hd.inst == instKey
                        val artKey = headArtKey(hd.inst)
                        val bmp = artKey?.let { HeadImages.bitmap(it) }
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(if (cur) tc.mint.copy(alpha = 0.10f) else tc.sheetCard.copy(alpha = 0.6f))
                                .let { m ->
                                    if (cur) m.border(1.5.dp, tc.mint, RoundedCornerShape(16.dp))
                                    else m.border(1.dp, tc.sheetHead.copy(alpha = 0.3f), RoundedCornerShape(16.dp))
                                }
                                .clickable { onSelect(hd, hd.tunings.first()) }
                                .padding(10.dp),
                        ) {
                            Column {
                                Box(Modifier.fillMaxWidth().height(64.dp), contentAlignment = Alignment.Center) {
                                    if (bmp != null) {
                                        val h = 64.dp
                                        val w = 64.0 * bmp.width / bmp.height
                                        Image(bmp, hd.fam, Modifier.height(h).width(w.dp))
                                    } else {
                                        DrawnHeadFallback(Modifier.height(60.dp).width(46.dp))
                                    }
                                }
                                Spacer(Modifier.height(8.dp))
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        instrument(hd.inst).name.replace("-string", " strings"),
                                        style = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Bold, color = if (cur) tc.mint else tc.sheetText),
                                    )
                                    if (cur) {
                                        Spacer(Modifier.width(6.dp))
                                        CheckIcon(Modifier.size(13.dp), tc.mint)
                                    }
                                }
                                Text(
                                    hd.tunings.first().notes.joinToString(" ") { prettyNote(it) },
                                    modifier = Modifier.padding(top = 3.dp),
                                    style = TextStyle(fontSize = 11.sp, color = tc.sheetSub),
                                )
                                if (hd.tunings.size > 1) {
                                    Row(Modifier.padding(top = 7.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                        hd.tunings.forEach { tn ->
                                            val selT = hd.inst == instKey && tn.id == tuningId
                                            Box(
                                                Modifier
                                                    .clip(RoundedCornerShape(50))
                                                    .background(if (selT) tc.mint else tc.sheetHead.copy(alpha = 0.15f))
                                                    .clickable { onSelect(hd, tn) }
                                                    .padding(horizontal = 8.dp, vertical = 3.dp),
                                            ) {
                                                Text(
                                                    tn.name,
                                                    style = TextStyle(fontSize = 10.sp, fontWeight = FontWeight.SemiBold, color = if (selT) Color(0xFF0B0D0C) else tc.sheetSub),
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/* frequency deviation formatting for the gauge readout ("-31.2 Hz") —
 * Math.round keeps the sign, the old truncating version turned -0.3 Hz
 * into "0.3 Hz" */
internal fun fmtHz(v: Double): String {
    val rounded = kotlin.math.round(v * 10.0) / 10.0
    var s = "$rounded"
    if (s.endsWith(".0")) s = s.dropLast(2)
    return "$s Hz"
}

/* Reference-tone timbre per instrument — every family sounds like its own
 * kind of string (steel guitar / bass / nylon ukulele / lighter-gauge
 * 12-string), not one shared beep (user: "make the tuner sound real proper
 * for each notes … different for guitar, bass, ukulele instruments"). */
fun refTimbre(instKey: String): String = when (instKey) {
    "bass4", "bass5" -> "bass"
    "uke" -> "uke"
    "guitar7" -> "guitar7"
    "guitar12" -> "guitar12"
    else -> "guitar"
}
