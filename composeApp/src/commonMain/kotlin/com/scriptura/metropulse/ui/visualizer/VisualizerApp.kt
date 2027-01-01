/* ═══════════════════════════════════════════════════════════════════════
 * The Fretboard — ported VERBATIM from the reference GuitarVisualizer
 * source (ui/App.kt), with exactly these host adjustments (everything
 * else is the reference app, feature for feature, free — no paywall):
 *
 *   1. no safeDrawingPadding: the app shell owns the insets;
 *   2. one onEnded hook so the mic button un-lights if capture dies;
 *   3. the section is hosted inside the Tools tab's keep-alive park, so
 *      an [active] gate closes the mic and the auto-player the moment the
 *      user switches sections (the old onDispose behaviour);
 *   4. the CHROME (page, drawers, sheets, chips, HUD, text) follows the
 *      app's black & white themes through LocalViz — user: "use our same
 *      black and white themes for this newly added fretboard section".
 *      DARK  = the reference's own deep-charcoal surfaces, byte-identical;
 *      LIGHT = the app's Warm Alabaster family. The fretboard CANVAS
 *      (rosewood board, cream nut, steel strings, the cyan/pink/gold
 *      layer markers and the mic glow) is the instrument display and
 *      stays identical in both modes — exactly like the tuner's black
 *      gauge panel. The settings and mic buttons draw the app's own
 *      black/white icons (ScSettingsIcon, the user-supplied mic SVG).
 *
 * Features, same to same:
 *
 *   • Fretboard 22 frets on the shared OPEN tuning, dark rosewood canvas,
 *     PINCH zoom 1×–2.5× (calculateZoom on two pointers — never double-tap;
 *     the tour caption says it too) with vertical scrolling when zoomed,
 *     fret numbers on every fret while zoomed, inlay dots at 3/5/7/9/12/
 *     15/17/19/21, left-handed flip, tap any slot to pluck it
 *     (the chords-library guitar samples — the SAME sound engine, sample
 *     bank, strum gaps and sustain the Chords Library screen plays).
 *     v1.74.0: the top bar is the reference's own — the chord-library ‹
 *     back glyph sits BEFORE the TUNING STANDARD pill (user request), no
 *     title row, no header gaps; the bottom overlays land above the glass
 *     pill bar like the reference screen.
 *   • Layer A (cyan) / Layer B (pink): scales (11) and chords (10) with
 *     real enharmonic spelling (one letter per degree, #4/#5 vs b5/b6),
 *     pentatonic BOX positions 1–5 or REAL CAGED fingerings (E/A/D forms
 *     transposed to any root+chord, lowest playable picked automatically,
 *     muted strings marked ✕, "Show scale under chord" toggle, and an
 *     auto-strum of the true voicing on every chord change), gold TARGET
 *     notes, note/degree/clean display modes, A/B overlap drawn as rings.
 *   • Tunings: Standard, Drop D, DADGAD, 7-string, Bass + fully custom
 *     (per-string ± semitones, add/remove strings, 4–8 strings, persisted).
 *   • Live mic via YIN (the reference detector, on the tuner's AudioCapture
 *     bridge): the played note GLOWS same to same as the user's reference
 *     recording — the shape's dot turns hot white with a bright ring and
 *     a soft halo washing over the neighbouring cells, the string lights
 *     from the nut down to the dot, off-shape pitches draw a red ring.
 *   • Ear training: 5-round find-notes / interval quizzes, result card,
 *     daily 🔥 streak — persisted via the app's SettingsStore.
 *   • Auto player (Up / Down / Up & Down at 40–240 BPM), strum-chord mix,
 *     A4 calibration 432–445 Hz, sharps↔flats, presets save/apply/delete
 *     (tap a preset to see AND hear it — the sheet closes, the active one
 *     stays highlighted), 6-step guided tour, left-handed mode — all in
 *     the settings sheet.
 *   • Analyzer drawer: pick notes, every matching chord (omitted 5ths,
 *     slash chords, degree roles).
 * ═══════════════════════════════════════════════════════════════════════ */
package com.scriptura.metropulse.ui.visualizer

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.ui.input.pointer.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import com.scriptura.metropulse.core.ScBackHandler
import com.scriptura.metropulse.core.epochMillis
import com.scriptura.metropulse.ui.ScBackButton
import com.scriptura.metropulse.ui.ScSettingsIcon
import com.scriptura.metropulse.ui.SvMicIcon
import kotlin.math.roundToInt

/* ── the fretboard canvas palette — the instrument display, both themes ── */
internal val Cyan = Color(0xFF00C8E8)
private val LocalAccent = compositionLocalOf { Cyan }
private val Gold = Color(0xFFFFD84A)
private val Pink = Color(0xFFFF5E98)

/* ── the chrome palette — the app's black & white themes ──────────────── */
internal data class VizColors(
    val pageBg: Color,      // screen behind the board
    val drawerBg: Color,    // layer drawer + analyzer panel
    val sheetBg: Color,     // bottom settings sheet
    val overlayBg: Color,   // player bar / tour / quiz rows
    val pill: Color,        // chips, segmented track, square buttons
    val active: Color,      // selected chip fill (cyan layer)
    val activePink: Color,  // selected chip fill (pink layer)
    val activeGold: Color,  // selected chip fill (gold target rows)
    val segSel: Color,      // segmented control selected fill
    val dim: Color,         // secondary text
    val ink: Color,         // primary text + the black/white icons
    val line: Color,        // dividers
    val hudBg: Color,       // floating HUD chips
    val openLabel: Color,   // open-string labels above the nut
    val streakBg: Color,
    val streakFg: Color,
    val cyan: Color,        // UI accent (Layer A) — readable on chrome
    val pink: Color,        // UI accent (Layer B)
    val gold: Color,        // UI accent (targets / streak)
)

internal val VizDark = VizColors(
    pageBg = Color.Black, drawerBg = Color(0xFF0C0C0F), sheetBg = Color(0xFF141418),
    overlayBg = Color(0xF2141418), pill = Color(0xFF1C1C21), active = Color(0xFF082E36),
    activePink = Color(0xFF3A1222), activeGold = Color(0xFF3A3216), segSel = Color(0xFF34343A),
    dim = Color(0xFF8C8C92), ink = Color.White, line = Color(0xFF222228), hudBg = Color(0xCC17171B),
    openLabel = Color.White, streakBg = Color(0xFF3A2D1A), streakFg = Color(0xFFF5B841),
    cyan = Cyan, pink = Pink, gold = Gold,
)

internal val VizLight = VizColors(
    // the app-wide Warm Alabaster white theme (bg #F8F5EE / sheet #FFFDF9,
    // near-black ink) — the same white theme every other section uses
    pageBg = Color(0xFFF8F5EE), drawerBg = Color(0xFFFFFDF9), sheetBg = Color(0xFFFFFDF9),
    overlayBg = Color(0xF2FFFDF9), pill = Color(0xFFFFFFFF), active = Color(0xFFD8F0F7),
    activePink = Color(0xFFFCE1EC), activeGold = Color(0xFFF7EFDA), segSel = Color(0xFFEDE6D6),
    dim = Color(0xFF6E6E75), ink = Color(0xFF18181B), line = Color(0xFFE7E0D2), hudBg = Color(0xCCFFFFFF),
    openLabel = Color(0xFF18181B), streakBg = Color(0xFFF7EFDA), streakFg = Color(0xFF9A7B18),
    cyan = Color(0xFF0090AC), pink = Color(0xFFD8326F), gold = Color(0xFFA87908),
)

internal val LocalViz = compositionLocalOf { VizDark }

private val SHARPS = listOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")
private val FLATS = listOf("C", "Db", "D", "Eb", "E", "F", "Gb", "G", "Ab", "A", "Bb", "B")
internal var NAMES by mutableStateOf(SHARPS)
internal val DEGREES = listOf("1", "b2", "2", "b3", "3", "4", "b5", "5", "b6", "6", "b7", "7")
internal var OPEN by mutableStateOf(listOf(40, 45, 50, 55, 59, 64)) // standard, low E first
private const val FRETS = 22

internal class Shape(val name: String, val steps: List<Int>)
private fun s(name: String, vararg i: Int) = Shape(name, i.toList())

private val SCALES = linkedMapOf(
    "Major / Minor" to listOf(s("Major", 0,2,4,5,7,9,11), s("Natural Minor", 0,2,3,5,7,8,10)),
    "Pentatonic" to listOf(s("Pentatonic Major", 0,2,4,7,9), s("Pentatonic Minor", 0,3,5,7,10)),
    "Modes" to listOf(s("Dorian", 0,2,3,5,7,9,10), s("Phrygian", 0,1,3,5,7,8,10),
        s("Lydian", 0,2,4,6,7,9,11), s("Mixolydian", 0,2,4,5,7,9,10), s("Locrian", 0,1,3,5,6,8,10)),
    "Minor Variants" to listOf(s("Harmonic Minor", 0,2,3,5,7,8,11), s("Melodic Minor", 0,2,3,5,7,9,11)),
    "Blues" to listOf(s("Blues", 0,3,5,6,7,10)),
)
internal val CHORDS = linkedMapOf("Chords" to listOf(
    s("Major", 0,4,7), s("Minor", 0,3,7), s("Dim", 0,3,6), s("Aug", 0,4,8), s("Sus2", 0,2,7),
    s("Sus4", 0,5,7), s("5", 0,7), s("7", 0,4,7,10), s("maj7", 0,4,7,11), s("m7", 0,3,7,10)))

private val FORMS = mapOf( // E form, A form, D form
    "Major" to listOf("022100", "x02220", "xx0232"), "Minor" to listOf("022000", "x02210", "xx0231"),
    "7" to listOf("020100", "x02020", "xx0212"), "maj7" to listOf("0x110x", "x02120", "xx0222"),
    "m7" to listOf("020000", "x02010", "xx0211"), "Sus2" to listOf("xx2452", "x02200", "xx0230"),
    "Sus4" to listOf("022200", "x02230", "xx0233"), "5" to listOf("022xxx", "x022xx", "xx023x"),
    "Dim" to listOf("0120xx", "x0121x", "xx0131"), "Aug" to listOf("032110", "x03221", "xx0332"),
)

internal data class Layer(
    val on: Boolean, val root: Int = 9, val chord: Boolean = false,
    val shape: Shape = SCALES.getValue("Pentatonic")[1],
    val boxes: Set<Int> = emptySet(), val targets: Set<Int> = emptySet(),
) {
    fun interval(midi: Int) = (midi - root).mod(12)

    fun has(string: Int, fret: Int): Boolean {
        val midi = OPEN[string] + fret
        if (!on || interval(midi) !in shape.steps) return false
        return boxes.isEmpty() || boxes.any { if (chord) voicing(it)[string] == fret else inBox(it, string, fret) }
    }

    // Real fingerings, low E first; -1 is a muted string. Each form is written at its open root.
    fun positions() = if (shape.name == "Major" || shape.name == "Minor") listOf(0, 1, 2, 3, 4) else listOf(3, 1, 4)

    fun voicing(box: Int): List<Int?> {
        val major = shape.name == "Major" || shape.name == "Minor"
        val (base, text) = when (box) {
            0 -> 0 to "x32010"
            2 -> 7 to "320003"
            else -> {
                val name = if (major) "Major" else shape.name
                val forms = FORMS[name] ?: FORMS.getValue("Major")
                when (box) { 3 -> 4 to forms[0]; 1 -> 9 to forms[1]; else -> 2 to forms[2] }
            }
        }
        val standard = listOf(40, 45, 50, 55, 59, 64)
        var frets = text.mapIndexed { i, ch -> if (ch == 'x') null else ch.digitToInt() }
        if (shape.name == "Minor") frets = frets.mapIndexed { i, f ->
            if (f != null && (standard[i] + f - base).mod(12) == 4) (f - 1).takeIf { it >= 0 } else f
        }
        val offset = (root - base).mod(12)
        val moved = OPEN.indices.map { string ->
            val k = if (OPEN.size >= 6) string - (OPEN.size - 6) else string
            frets.getOrNull(k)?.let { it + offset + (standard[k] - OPEN[string] + 6).mod(12) - 6 }
        }
        return if (moved.any { it != null && it < 0 }) moved.map { it?.plus(12) } else moved
    }

    /** The same chord, showing its lowest playable fingering. */
    fun voiced() = if (!chord) this else
        copy(boxes = setOf(positions().minBy { voicing(it).filterNotNull().maxOrNull() ?: 99 }))

    fun midis(): List<Int> {
        val box = boxes.firstOrNull() ?: return shape.steps.map { 48 + root + it }
        return voicing(box).mapIndexedNotNull { string, fret -> fret?.let { OPEN[string] + it } }
    }

    // Position n starts on anchor degree n. Each string runs up to where the next string takes over,
    // so pentatonic, blues and seven-note scales keep every scale note with no gaps.
    private fun inBox(box: Int, string: Int, fret: Int): Boolean {
        val anchor = when {
            shape.steps.size == 5 -> shape.steps
            3 in shape.steps && 4 !in shape.steps -> listOf(0, 3, 5, 7, 10)
            else -> listOf(0, 2, 4, 7, 9)
        }
        val low = OPEN[0] + (root - OPEN[0]).mod(12) + anchor[box]
        // Unusual tunings: each string covers the notes up to the next open string's pitch.
        if (OPEN.zipWithNext().any { (x, y) -> y - x !in 4..5 }) {
            val width = if (string == OPEN.lastIndex) 5 else (OPEN[string + 1] - OPEN[string]).takeIf { it > 0 } ?: 5
            return (fret - (low - OPEN[0])).mod(12) < width
        }
        val notes = (low..low + 60).filter { interval(it) in anchor }
        val from = notes[string * 2] - OPEN[string]
        val until = if (string == OPEN.lastIndex) notes[string * 2 + 1] - OPEN[string] + 1
            else notes[string * 2 + 2] - OPEN[string]
        return (fret - from).mod(12) < until - from
    }
}

// Which letter (counted from the root) a note takes, so #4 and #5 are not written as b5 and b6.
private fun letterStep(interval: Int, steps: List<Int>) = when {
    interval == 6 && 4 in steps && 5 !in steps -> 3
    interval == 8 && 4 in steps && 7 !in steps -> 4
    else -> listOf(0, 1, 1, 2, 2, 3, 4, 4, 5, 5, 6, 6)[interval]
}

internal fun degree(interval: Int, steps: List<Int>) = when {
    interval == 6 && letterStep(6, steps) == 3 -> "#4"
    interval == 8 && letterStep(8, steps) == 4 -> "#5"
    else -> DEGREES[interval]
}

/** Correct note spelling for a scale or chord: one letter per degree. */
internal fun spell(root: Int, interval: Int, steps: List<Int>): String {
    val natural = listOf(0, 2, 4, 5, 7, 9, 11)
    fun accidental(pc: Int, letter: Int) = (pc - natural[letter % 7] + 18) % 12 - 6
    val rootLetter = (0..6).filter { accidental(root, it) in -1..1 }.minBy { letter ->
        steps.sumOf { kotlin.math.abs(accidental((root + it) % 12, letter + letterStep(it, steps))) } * 10 +
            if (NAMES[root].startsWith("CDEFGAB"[letter])) 0 else 1
    }
    val letter = (rootLetter + letterStep(interval, steps)) % 7
    val offset = accidental((root + interval) % 12, letter)
    return "CDEFGAB"[letter] + if (offset < 0) "b".repeat(-offset) else "#".repeat(offset)
}

@Composable
fun App(
    audio: AudioIO = SilentAudio, store: Store = NoStore,
    dark: Boolean = true, active: Boolean = true,
    onBack: () -> Unit = {},
) {
    val quizScope = rememberCoroutineScope()
    val quiz = remember(quizScope) { Quiz(audio, store, quizScope) }
    var a4 by remember { mutableStateOf(440) }
    var cents by remember { mutableStateOf(0) }
    var bpm by remember { mutableStateOf(100) }
    var playing by remember { mutableStateOf("") }
    var presets by remember { mutableStateOf(store.get("presets")?.split("\n")?.filter { it.isNotEmpty() } ?: emptyList()) }
    var activePreset by remember { mutableStateOf(-1) } // last applied preset, highlighted in settings
    var trail by remember { mutableStateOf(listOf<Int>()) }
    var listening by remember { mutableStateOf(false) }
    // the "keep your phone close" hint: shown on EVERY mic start press and
    // auto-hidden 3 s later — the counter restarts the window on re-press
    var micHint by remember { mutableStateOf(false) }
    var micHintAt by remember { mutableStateOf(0) }
    LaunchedEffect(micHintAt) {
        if (micHintAt > 0) { kotlinx.coroutines.delay(3000); micHint = false }
    }
    var heard by remember { mutableStateOf<Int?>(null) }
    // when the pitch was last detected — drives the fretboard glow decay
    var heardAt by remember { mutableStateOf(0L) }
    var lefty by remember { mutableStateOf(false) }
    var settings by remember { mutableStateOf(false) }
    DisposableEffect(audio) { onDispose { audio.stop() } }
    // Tools keep-alive: this section is PARKED (still composed, never
    // drawn) while the user is on another tab — the mic and the auto-player
    // must stop exactly like the old onDispose did, or a parked screen
    // would hold the microphone open / keep playing into the next section
    LaunchedEffect(active) {
        if (!active) {
            if (listening) audio.stop()
            listening = false
            heard = null
            playing = ""
        }
    }
    remember {
        val saved = store.get("tuning")?.split(",")?.mapNotNull { it.toIntOrNull() }
        if (saved != null && saved.size in 4..8) OPEN = saved
        true
    }
    LaunchedEffect(OPEN) { store.put("tuning", OPEN.joinToString(",")) }
    var a by remember { mutableStateOf(Layer(on = true)) }
    var b by remember { mutableStateOf(Layer(on = false, root = 7, chord = true, shape = CHORDS.getValue("Chords")[0])) }
    var editB by remember { mutableStateOf(false) }
    var open by remember { mutableStateOf(false) }
    var display by remember { mutableStateOf("Notes") }
    LaunchedEffect(heard) {
        heard?.let { trail = (trail - it % 12 + it % 12).takeLast(4) }
    }
    LaunchedEffect(playing) {
        if (playing.isEmpty()) return@LaunchedEffect
        val up = OPEN.indices.flatMap { s -> (0..FRETS).filter { (if (a.on) a else b).has(s, it) }.map { OPEN[s] + it } }.distinct().sorted()
        val notes = when (playing) { "Down" -> up.reversed(); "Up & Down" -> up + up.reversed(); else -> up }
        for (midi in notes) {
            heard = midi
            heardAt = epochMillis()
            audio.playPluck(midi)
            kotlinx.coroutines.delay(60000L / bpm)
        }
        heard = null
        playing = ""
    }
    var expanded by remember { mutableStateOf(setOf("Root", "Pentatonic")) }
    var zoom by remember { mutableStateOf(1f) }
    var player by remember { mutableStateOf(false) }
    var scaleUnder by remember { mutableStateOf(false) }
    var showTunings by remember { mutableStateOf(false) }
    var analyzing by remember { mutableStateOf(false) }
    var tour by remember { mutableStateOf(if (store.get("toured") == null) 0 else -1) }
    LaunchedEffect(tour) {
        when (tour) {
            1 -> { open = true; editB = false; a = Layer(on = true, boxes = setOf(0)) }
            2 -> a = a.copy(boxes = emptySet())
            3 -> a = a.copy(targets = setOf(0, 3))
            4 -> { a = a.copy(targets = emptySet()); editB = true; b = Layer(on = true, root = 0, chord = true, shape = CHORDS.getValue("Chords")[0]) }
            5 -> { open = false; editB = false; b = b.copy(on = false) }
        }
    }
    var picked by remember { mutableStateOf(mapOf<Int, Int>()) } // string to fret

    /* BACK GESTURE — walk the Fretboard's OWN layers innermost-out before the
     * screen pops (user: "when user does back using back gesture do just back
     * and get to the exact sections not fully back to home page"). The
     * handlers register in declaration order, so the LAST enabled one pops
     * first — tour (visually on top) → quiz result → quiz → settings sheet →
     * analyzer → tunings list → layer drawer — and only when NONE is open
     * does the FretboardScreen handler return to the Tools tile menu.
     * Every handler is gated on [active]: the Tools tab is PARKED (still
     * composed, never placed) while the user is on another tab, and a parked
     * screen's handler must never eat the back gesture of the visible one. */
    ScBackHandler(enabled = active && open) { open = false }
    ScBackHandler(enabled = active && open && showTunings) { showTunings = false }
    ScBackHandler(enabled = active && analyzing) { analyzing = false }
    ScBackHandler(enabled = active && settings) { settings = false }
    ScBackHandler(enabled = active && quiz.round > 0) { quiz.round = 0 }
    ScBackHandler(enabled = active && quiz.result != null) { quiz.result = null }
    ScBackHandler(enabled = active && tour >= 0) {
        tour = -1
        store.put("toured", "yes")
    }

    val vz = if (dark) VizDark else VizLight
    CompositionLocalProvider(LocalViz provides vz, LocalAccent provides vz.cyan) {
    // the app shell already pads the status/nav bars — the reference's
    // safeDrawingPadding() would double-pad inside MetroPulse
    BoxWithConstraints(Modifier.fillMaxSize().background(vz.pageBg)) {
        val drawer = maxWidth * 0.5f
        Row {
            AnimatedVisibility(open, enter = expandHorizontally(), exit = shrinkHorizontally()) {
                val layer = if (editB) b else a
                fun set(l: Layer) {
                    val changed = l.chord && (l.root != layer.root || l.shape != layer.shape || !layer.chord)
                    val next = if (changed) l.voiced() else l
                    if (editB) b = next else a = next
                    // the auto-strum on a chord change — the chords-library
                    // guitar strum (humanized gaps + sustain), same to same
                    // with the Chords Library screen
                    if (next.chord && (changed || next.boxes != layer.boxes) && !listening) audio.playStrum(next.midis())
                }
                CompositionLocalProvider(LocalAccent provides if (editB) vz.pink else vz.cyan) {
                Column(
                    Modifier.width(drawer).fillMaxHeight().background(vz.drawerBg)
                        .verticalScroll(rememberScrollState()).padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                        Label("Fretboard", vz.cyan, 17)
                        Label("Done", vz.cyan, 14, Modifier.clickable { open = false })
                    }
                    Line()
                    Label("● ${spell(layer.root, 0, layer.shape.steps)} ${layer.shape.name}", LocalAccent.current, 15)
                    LayerCard("Layer A", vz.cyan, !editB, { editB = false }) { a = a.copy(on = false) }
                    LayerCard("Layer B", vz.pink, editB, { editB = true; b = b.copy(on = true).voiced() }) { b = b.copy(on = false) }
                    Line()
                    Label("TUNING", vz.dim, 11)
                    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(vz.pill).clickable {
                        showTunings = !showTunings
                    }.padding(12.dp)) {
                        Label(TUNINGS.find { it.second == OPEN }?.first ?: "Custom", vz.ink, 14)
                        Label(OPEN.joinToString("  ") { NAMES[it % 12] } + "   ›", vz.dim, 11)
                    }
                    if (showTunings) TUNINGS.forEach { (name, strings) ->
                        Chip(name + "  " + strings.joinToString(" ") { NAMES[it % 12] }, strings == OPEN) {
                            picked = emptyMap(); OPEN = strings; showTunings = false
                        }
                    }
                    Line()
                    Label("VIEW", vz.dim, 11)
                    Segmented(listOf("Scale", "Chord"), if (layer.chord) 1 else 0, LocalAccent.current, vz.active) {
                        val c = it == 1
                        if (c != layer.chord) set(layer.copy(on = true, chord = c, targets = emptySet(), boxes = emptySet(),
                            shape = if (c) CHORDS.getValue("Chords")[0] else SCALES.getValue("Pentatonic")[1]))
                    }
                    Label(if (layer.chord) "POSITIONS" else "BOX", vz.dim, 11)
                    Chip("All", layer.boxes.isEmpty()) { set(layer.copy(boxes = emptySet())) }
                    val ids = if (layer.chord) layer.positions() else listOf(0, 1, 2, 3, 4)
                    val names = if (layer.chord) listOf("C", "A", "G", "E", "D") else listOf("1", "2", "3", "4", "5")
                    Grid(ids.map { names[it] }, ids.size, { ids[it] in layer.boxes }) {
                        val id = ids[it]
                        // A chord shows one fingering at a time; scale boxes can be combined.
                        set(layer.copy(boxes = if (layer.chord) setOf(id) else if (id in layer.boxes) layer.boxes - id else layer.boxes + id))
                    }
                    if (layer.chord) Chip("Show scale under chord", scaleUnder) { scaleUnder = !scaleUnder }
                    Line()
                    Label("DISPLAY", vz.dim, 11)
                    val modes = listOf("Clean", "Notes", "1 2 3")
                    Segmented(modes, modes.indexOf(display), vz.ink, vz.segSel) { display = modes[it] }
                    Line()
                    fun toggle(key: String) { expanded = if (key in expanded) expanded - key else expanded + key }
                    Header("Root Note", NAMES[layer.root], "Root" in expanded, 17) { toggle("Root") }
                    if ("Root" in expanded) Grid(NAMES, 3, { it == layer.root }) { set(layer.copy(on = true, root = it)) }
                    Line()
                    Label(if (layer.chord) "CHORD QUALITY" else "SCALE TYPE", vz.dim, 11)
                    (if (layer.chord) CHORDS else SCALES).forEach { (group, shapes) ->
                        val current = if (layer.shape in shapes) layer.shape.name else ""
                        Header(group, current, group in expanded, 14) { toggle(group) }
                        if (group in expanded) shapes.forEach { sh ->
                            Chip(sh.name, sh.name == layer.shape.name) {
                                set(layer.copy(on = true, shape = sh, targets = emptySet()))
                            }
                        }
                    }
                    Line()
                    Label("TARGET NOTES", vz.dim, 11)
                    val steps = layer.shape.steps
                    Grid(steps.map { "${spell(layer.root, it, layer.shape.steps)}\n${degree(it, layer.shape.steps)}" }, 4, { steps[it] in layer.targets }) {
                        val t = steps[it]
                        set(layer.copy(targets = if (t in layer.targets) layer.targets - t else layer.targets + t))
                    }
                }
                }
            }
            Box(Modifier.weight(1f).fillMaxHeight()) {
                BoxWithConstraints(Modifier.fillMaxSize()) {
                    val boardHeight = maxHeight * zoom
                    Box(Modifier.verticalScroll(rememberScrollState())) {
                        Fretboard(if (b.on && b.chord && b.boxes.isNotEmpty() && !scaleUnder) a.copy(on = false) else a, b, display, picked, zoom, { zoom = (zoom * it).coerceIn(1f, 2.5f) }, lefty, heard, heardAt, trail,
                            Modifier.fillMaxWidth().height(boardHeight).padding(vertical = 8.dp)) { column, fret ->
                        val string = if (lefty) OPEN.size - 1 - column else column
                        // pluck through the chords-library engine — the SAME
                        // guitar string samples and audios the Chords Library
                        // plays (user: "use same guitar strings and chords
                        // sounds and audios from our chords library")
                        if (!listening) audio.playPluck(OPEN[string] + fret)
                        if (!quiz.ear) quiz.answer(OPEN[string] + fret)
                    if (analyzing) picked = if (picked[string] == fret) picked - string else picked + (string to fret)
                        }
                    }
                }
                if (!open && !analyzing) {
                    // the reference's own top bar, same to same: the TUNING
                    // STANDARD pill is the FIRST thing on the left — with the
                    // chord-library ‹ back glyph directly BEFORE it (user:
                    // "add back button icon before of the tuning standard
                    // option without breaking the fretboard"; the fretboard
                    // title row and its gaps are gone from the top)
                    Row(
                        Modifier.align(Alignment.TopStart).padding(top = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ScBackButton(onClick = onBack, color = vz.ink)
                        Column(Modifier, Arrangement.spacedBy(6.dp)) {
                            if (zoom > 1.3f) Hud("INSTRUMENT", "${OPEN.size} STRING")
                            Hud("TUNING", TUNINGS.find { it.second == OPEN }?.first?.uppercase() ?: "CUSTOM")
                        }
                    }
                    Row(Modifier.align(Alignment.TopEnd).padding(8.dp), Arrangement.spacedBy(8.dp), Alignment.Top) {
                        // the daily-quiz streak tile — the reference's 🔥 chip
                        Square(vz.streakBg) {
                            Label("🔥 ${streak(store)}", if (streak(store) == 0) vz.dim else vz.streakFg, 14)
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            // settings — the app's own black/white gear icon
                            Square(vz.pill, { settings = !settings }) {
                                ScSettingsIcon(Modifier.size(17.dp), vz.ink)
                            }
                            // live mic — the user-supplied microphone SVG,
                            // black in the light theme / white in the dark one
                            Square(if (listening) vz.active else vz.pill, {
                                if (listening) { audio.stop(); listening = false; heard = null }
                                else {
                                    // live capture died on its own → un-light the mic
                                    audio.onEnded = { listening = false }
                                    // every start press shows the hint again for 3 s
                                    micHint = true; micHintAt++
                                    listening = audio.listen {
                                    val pitch = detectMidi(it, a4)
                                    if (pitch != null) {
                                        val midi = pitch.roundToInt()
                                        heard = midi
                                        heardAt = epochMillis()
                                        cents = ((pitch - midi) * 100).roundToInt()
                                        if (!quiz.ear) quiz.answer(midi, mic = true)
                                    }
                                    }
                                }
                            }) {
                                SvMicIcon(Modifier.size(17.dp), vz.ink)
                            }
                            if (listening) heard?.let { Label("${NAMES[it % 12]} $cents¢", vz.ink, 14) }
                        }
                    }
                }
                if (!analyzing && !open) Box(
                    Modifier.align(Alignment.CenterEnd).size(28.dp, 120.dp)
                        .background(vz.pill, RoundedCornerShape(topStart = 10.dp, bottomStart = 10.dp))
                        .clickable { analyzing = true },
                    Alignment.Center,
                ) { Label("Analyzer", vz.dim, 11, Modifier.requiredWidth(70.dp).rotate(90f))
                    Box(Modifier.align(Alignment.CenterStart).size(2.5.dp, 80.dp).background(vz.cyan)) }
                if (!open) Box(
                    Modifier.align(Alignment.CenterStart).size(28.dp, 120.dp)
                        .background(vz.pill, RoundedCornerShape(topEnd = 10.dp, bottomEnd = 10.dp))
                        .clickable { open = true; analyzing = false },
                    Alignment.Center,
                ) { Label("Visualizer", vz.dim, 11, Modifier.requiredWidth(70.dp).rotate(-90f))
                    Box(Modifier.align(Alignment.CenterEnd).size(2.5.dp, 80.dp).background(vz.cyan)) }
                if (micHint) Box(Modifier.align(Alignment.TopCenter).padding(top = 110.dp).background(vz.pill).padding(8.dp)) {
                    Label("Keep your phone close to the guitar or amp", vz.ink, 11)
                }
                if (player) Column(
                    Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(vz.overlayBg).padding(10.dp),
                    Arrangement.spacedBy(6.dp),
                ) {
                    val modes = listOf("Up", "Down", "Up & Down")
                    Grid(modes, 3, { modes[it] == playing }) { playing = modes[it] }
                    Grid(listOf("− BPM", "$bpm", "+ BPM", "Stop", "Close"), 5, { false }) {
                        if (it == 0) bpm = (bpm - 10).coerceAtLeast(40)
                        if (it == 2) bpm = (bpm + 10).coerceAtMost(240)
                        if (it >= 3) { playing = ""; heard = null }
                        if (it == 4) player = false
                    }
                }
                val captions = listOf(
                    "Welcome. See scales and chords across the whole neck.",
                    "Box 1: learn one shape at a time.",
                    "Tap All to connect the shapes.",
                    "Target notes turn gold.",
                    "Layer B places a chord over your scale.",
                    "Pinch to zoom. Tap the mic and play a note.",
                )
                if (tour in captions.indices) Column(
                    Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(vz.overlayBg).padding(12.dp),
                    Arrangement.spacedBy(6.dp),
                ) {
                    Label(captions[tour], vz.ink, 14)
                    Grid(listOf("Skip", if (tour == captions.lastIndex) "Finish" else "Next"), 2, { false }) {
                        tour = if (it == 0 || tour == captions.lastIndex) -1 else tour + 1
                        if (tour == -1) store.put("toured", "yes")
                    }
                }
                QuizCard(quiz, Modifier.align(Alignment.BottomCenter))
                if (settings) Column(
                    Modifier.align(Alignment.BottomCenter).fillMaxWidth().heightIn(max = 420.dp)
                        .background(vz.sheetBg).verticalScroll(rememberScrollState()).padding(12.dp),
                    Arrangement.spacedBy(6.dp),
                ) {
                    Chip("Close", false) { settings = false }
                    Chip("Reset to defaults", false) {
                        // every visualizer setting back to a fresh-install
                        // state — presets, streak and the tour flag survive
                        if (listening) audio.stop()
                        listening = false; heard = null; cents = 0
                        playing = ""; trail = listOf(); picked = emptyMap()
                        a4 = 440; bpm = 100; lefty = false
                        NAMES = SHARPS; OPEN = TUNINGS.first().second
                        store.put("tuning", OPEN.joinToString(","))
                        a = Layer(on = true)
                        b = Layer(on = false, root = 7, chord = true, shape = CHORDS.getValue("Chords")[0])
                        editB = false; open = false; display = "Notes"
                        expanded = setOf("Root", "Pentatonic")
                        zoom = 1f; player = false; scaleUnder = false
                        showTunings = false; analyzing = false
                    }
                    Chip("Left-handed", lefty) { lefty = !lefty }
                    Chip("Use flats", NAMES == FLATS) { NAMES = if (NAMES == FLATS) SHARPS else FLATS }
                    Label("A4 = $a4 Hz", vz.ink, 13)
                    Grid(listOf("A4 −", "A4 +"), 2, { false }) { a4 = (a4 + it * 2 - 1).coerceIn(432, 445) }
                    Label("Auto-play: $bpm BPM", vz.ink, 13)
                    Grid(listOf("Slower", "Faster"), 2, { false }) { bpm = (bpm + it * 20 - 10).coerceIn(40, 240) }
                    Chip("Show auto player", player) { player = !player; settings = false }
                    Chip("Strum chord", false) {
                        val held = listOf(b, a).firstOrNull { it.on && it.chord }
                            ?: a.copy(chord = true, shape = CHORDS.getValue("Chords")[if (4 in a.shape.steps) 0 else 1]).voiced()
                        audio.playStrum(held.midis())
                    }
                    Chip("Guided tour", false) { settings = false; tour = 0 }
                    Chip("Quiz: find notes", false) { settings = false; quiz.start(false) }
                    Chip("Quiz: intervals", false) { settings = false; quiz.start(true) }
                    Label("Custom tuning (tap − or +)", vz.ink, 13)
                    OPEN.forEachIndexed { s, midi ->
                        Grid(listOf("−", NAMES[midi % 12], "+"), 3, { false }) {
                            if (it != 1) OPEN = OPEN.mapIndexed { n, m -> if (n == s) m + it - 1 else m }
                        }
                    }
                    Grid(listOf("Remove string", "Add string"), 2, { false }) {
                        picked = emptyMap()
                        if (it == 0 && OPEN.size > 4) OPEN = OPEN.drop(1)
                        if (it == 1 && OPEN.size < 8) OPEN = listOf(OPEN[0] - 5) + OPEN
                    }
                    Chip("Save preset", false) {
                        val data = listOf(a, b).joinToString(";") { l ->
                            "${l.on}|${l.root}|${l.chord}|${l.shape.name}|${l.boxes.joinToString(",")}|${l.targets.joinToString(",")}"
                        }
                        presets = presets + data
                        store.put("presets", presets.joinToString("\n"))
                        activePreset = presets.lastIndex
                    }
                    Label("PRESETS", vz.dim, 11)
                    if (presets.isEmpty()) Label("Save your current setup — tap it later to apply it", vz.dim, 11)
                    presets.forEachIndexed { index, data ->
                        val name = data.split(";").mapNotNull { text ->
                            val p = text.split("|")
                            val root = p[1].toIntOrNull() ?: return@mapNotNull null
                            if (p[0].toBoolean()) "${NAMES[root % 12]} ${p[3]}" else null
                        }.joinToString(" + ").ifEmpty { "Preset ${index + 1}" }
                        Grid(listOf(name, "Delete"), 2, { column -> column == 0 && activePreset == index }) { column ->
                            if (column == 1) {
                                presets = presets.filterIndexed { n, _ -> n != index }
                                store.put("presets", presets.joinToString("\n"))
                                activePreset = when {
                                    activePreset == index -> -1
                                    activePreset > index -> activePreset - 1
                                    else -> activePreset
                                }
                            } else {
                                // APPLY — restore both layers (boxes and target
                                // notes), close the sheet so the fretboard is
                                // seen, and strum a loaded chord so the preset is
                                // heard the moment it lands
                                val layers = data.split(";").mapNotNull { text ->
                                    val p = text.split("|")
                                    val chord = p[2].toBoolean()
                                    val shape = (if (chord) CHORDS else SCALES).values.flatten()
                                        .firstOrNull { it.name == p[3] } ?: return@mapNotNull null
                                    Layer(p[0].toBoolean(), p[1].toIntOrNull() ?: return@mapNotNull null, chord, shape,
                                        p[4].split(",").mapNotNull { it.toIntOrNull() }.toSet(),
                                        p.getOrNull(5)?.split(",")?.mapNotNull { it.toIntOrNull() }?.toSet() ?: emptySet())
                                }
                                if (layers.size == 2) {
                                    a = layers[0]; b = layers[1]
                                    settings = false
                                    if (!listening) listOf(b, a).firstOrNull { it.on && it.chord }
                                        ?.let { audio.playStrum(it.midis()) }
                                    activePreset = index
                                }
                            }
                        }
                    }
                }
            }
            AnimatedVisibility(analyzing, enter = expandHorizontally(), exit = shrinkHorizontally()) {
                AnalyzerPanel(picked, Modifier.width(drawer), { picked = emptyMap() }, { analyzing = false })
            }
        }
    }
    }
}

@Composable
private fun Line() = Box(Modifier.fillMaxWidth().height(1.dp).background(LocalViz.current.line))

@Composable
private fun Header(title: String, value: String, open: Boolean, size: Int, onClick: () -> Unit) =
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 8.dp),
        Arrangement.SpaceBetween, Alignment.CenterVertically,
    ) {
        // title and value share the narrow drawer — give the title all the
        // space the value leaves and let each side truncate cleanly instead
        // of colliding; one size step down keeps even "Minor Variants" +
        // "Harmonic Minor" on one line
        Text(title, Modifier.weight(1f),
            color = if (size > 14) LocalViz.current.ink else LocalViz.current.dim,
            fontSize = (size - 1).sp, fontWeight = FontWeight.SemiBold,
            maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Start)
        val chevron = if (open) "▴" else "▾"
        Text(if (value.isEmpty()) chevron else "$value $chevron",
            Modifier.padding(start = 6.dp),
            color = LocalAccent.current, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
            maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.End)
    }

@Composable
private fun LayerCard(name: String, dot: Color, selected: Boolean, onSelect: () -> Unit, onClear: () -> Unit) =
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
            .background(if (selected) LocalViz.current.active else LocalViz.current.pill)
            .clickable(onClick = onSelect).padding(14.dp),
        Arrangement.SpaceBetween,
    ) {
        Label("●  $name", if (selected) dot else LocalViz.current.dim, 14)
        if (selected) Label("Clear", LocalViz.current.dim, 12, Modifier.clickable(onClick = onClear))
    }

@Composable
private fun Segmented(items: List<String>, selected: Int, color: Color, fill: Color, onClick: (Int) -> Unit) =
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(LocalViz.current.pill).padding(3.dp)) {
        items.forEachIndexed { i, item ->
            Box(
                Modifier.weight(1f).clip(RoundedCornerShape(10.dp)).background(if (i == selected) fill else Color.Transparent)
                    .clickable { onClick(i) }.padding(vertical = 10.dp),
                Alignment.Center,
            ) { Label(item, if (i == selected) color else LocalViz.current.dim, 13) }
        }
    }

@Composable
private fun Hud(title: String, value: String) = Column(
    Modifier.clip(RoundedCornerShape(12.dp)).background(LocalViz.current.hudBg).padding(horizontal = 10.dp, vertical = 6.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
) { Label(title, LocalViz.current.dim, 9); Label(value, LocalViz.current.cyan, 11) }

/* top-right square buttons — the reference's emoji glyphs (⚙ 🎙) are now
 * the app's own black/white icons passed as [content]; the streak tile
 * keeps its 🔥 text */
@Composable
private fun Square(fill: Color, onClick: () -> Unit = {}, content: @Composable () -> Unit) = Box(
    Modifier.height(40.dp).widthIn(min = 40.dp).clip(RoundedCornerShape(12.dp))
        .background(fill).clickable(onClick = onClick).padding(horizontal = 8.dp),
    Alignment.Center,
) { content() }

@Composable
internal fun Label(text: String, color: Color, size: Int, modifier: Modifier = Modifier) =
    Text(text, modifier, color = color, fontSize = size.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, textAlign = TextAlign.Center)

@Composable
internal fun Chip(text: String, selected: Boolean, modifier: Modifier = Modifier.fillMaxWidth(), onClick: () -> Unit) =
    Box(
        modifier.clip(RoundedCornerShape(12.dp)).background(
            if (!selected) LocalViz.current.pill
            else if ('\n' in text) LocalViz.current.activeGold
            else if (LocalAccent.current == LocalViz.current.pink) LocalViz.current.activePink
            else LocalViz.current.active,
        ).clickable(onClick = onClick).padding(vertical = 10.dp),
        Alignment.Center,
    ) { Label(text, if (!selected) LocalViz.current.dim else if ('\n' in text) LocalViz.current.gold else LocalAccent.current, 13) }

@Composable
internal fun Grid(items: List<String>, columns: Int, selected: (Int) -> Boolean, onClick: (Int) -> Unit) =
    items.indices.chunked(columns).forEach { row ->
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp)) {
            row.forEach { Chip(items[it], selected(it), Modifier.weight(1f)) { onClick(it) } }
            repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }

@Composable
private fun Fretboard(a: Layer, b: Layer, display: String, picked: Map<Int, Int>, scale: Float, onZoom: (Float) -> Unit, lefty: Boolean, heard: Int?, heardAt: Long, trail: List<Int>, modifier: Modifier, onTap: (Int, Int) -> Unit) {
    val vz = LocalViz.current
    val measurer = rememberTextMeasurer()
    val pulse by rememberInfiniteTransition().animateFloat(
        0.85f, 1.15f, infiniteRepeatable(tween(500), RepeatMode.Reverse),
    )
    val tap by rememberUpdatedState(onTap)
    val pinch by rememberUpdatedState(onZoom)
    val zoomScale by rememberUpdatedState(scale)
    Canvas(modifier.pointerInput(Unit) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false)
            do {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                if (event.changes.size > 1) {
                    pinch(event.calculateZoom())
                    event.changes.forEach { it.consume() }
                }
            } while (event.changes.any { it.pressed })
        }
    }.pointerInput(Unit) {
        detectTapGestures { p ->
            val width = minOf(size.width - 56.dp.toPx(), (170 * zoomScale).coerceAtMost(340f).dp.toPx())
            val x = p.x - (size.width - width) / 2
            val top = 30.dp.toPx()
            if (x >= 0 && x < width) {
                val fret = if (p.y < top) 0 else ((p.y - top) / ((size.height - top) / FRETS)).toInt() + 1
                tap((x / (width / OPEN.size)).toInt().coerceIn(0, OPEN.size - 1), fret.coerceAtMost(FRETS))
            }
        }
    }) {
        fun text(t: String, at: Offset, color: Color, size: Float) {
            val r = measurer.measure(t, TextStyle(color = color, fontSize = size.sp, fontWeight = FontWeight.Bold))
            drawText(r, topLeft = at - Offset(r.size.width / 2f, r.size.height / 2f))
        }
        val zoom = scale > 1.3f
        val gutter = 28.dp.toPx()
        val width = minOf(size.width - gutter * 2, (170 * scale).coerceAtMost(340f).dp.toPx())
        val left = (size.width - width) / 2
        val top = 30.dp.toPx()
        val fretH = (size.height - top) / FRETS
        val gap = width / OPEN.size
        fun x(string: Int) = left + gap * ((if (lefty) OPEN.size - 1 - string else string) + 0.5f)

        drawRect(
            Brush.horizontalGradient(listOf(Color(0xFF2B1D13), Color(0xFF483221), Color(0xFF2B1D13)), left, left + width),
            Offset(left, top), Size(width, size.height - top),
        )
        for (f in 1..FRETS) {
            val y = top + f * fretH
            drawLine(Color(0xFF8A847D), Offset(left, y), Offset(left + width, y), 1.5.dp.toPx())
            val cy = y - fretH / 2
            val marked = f in listOf(3, 5, 7, 9, 12, 15, 17, 19, 21)
            if (zoom || marked) text("$f", Offset(left - gutter / 2, cy), vz.dim, if (zoom) 16f else 11f)
            if (marked) {
                val xs = if (f == 12) listOf(left + gap * 2, left + gap * 4) else listOf(left + width / 2)
                xs.forEach { drawCircle(Color(0x30FFFFFF), 4.dp.toPx(), Offset(it, cy)) }
            }
        }
        drawRect(Color(0xFFE4DCCB), Offset(left, top - 4.dp.toPx()), Size(width, 5.dp.toPx()))
        for (s in OPEN.indices) {
            drawLine(Color(0xFFB5B0AA), Offset(x(s), top), Offset(x(s), size.height), (2.6f - 0.3f * s).dp.toPx())
        }
        for (s in OPEN.indices) for (f in 0..FRETS) {
            val inA = a.has(s, f)
            val inB = b.has(s, f)
            val c = Offset(x(s), if (f == 0) top / 2 else top + (f - 0.5f) * fretH)
            if (!inA && !inB) {
                if (f == 0) {
                    val held = listOf(b, a).firstOrNull { it.on && it.chord && it.boxes.size == 1 }
                    val muted = held != null && held.voicing(held.boxes.first())[s] == null
                    text(if (muted) "✕" else NAMES[OPEN[s] % 12], c, vz.openLabel, 11f)
                }
                continue
            }
            val layer = if (inA) a else b
            val i = layer.interval(OPEN[s] + f)
            val target = (inA && a.interval(OPEN[s] + f) in a.targets) || (inB && b.interval(OPEN[s] + f) in b.targets)
            val rootB = inB && b.interval(OPEN[s] + f) == 0
            val big = target || rootB || i == 0
            val color = when { target -> Gold; rootB -> Pink; inA -> Cyan; else -> Pink }
            val r = minOf((if (big) (if (zoom) 16f else 8.5f) else (if (zoom) 11f else 6.75f)).dp.toPx(), fretH * 0.48f, gap * 0.46f)
            marker(c, r, color, big)
            if (inA && inB && !target && !rootB) {
                drawCircle(Pink, r, c, style = Stroke(2.5.dp.toPx()))
            }
            if (rootB && inA) drawCircle(Cyan, r * 0.55f, c)
            if (display != "Clean") {
                text(if (display == "Notes") spell(layer.root, i, layer.shape.steps) else degree(i, layer.shape.steps), c, Color(0xFF081216), if (big) 10f else 8f)
            }
        }
        // MIC GLOW — same to same as the reference recording: the played
        // pitch lights the dots OF THE SELECTED SHAPE (the box/voicing
        // position — one dot per note, several when a chord rings), each
        // as a hot WHITE dot with a bright ring and a soft halo washing
        // over the neighbouring fret cells, and the string glows from the
        // nut down to the dot. While the note sounds the glow holds, then
        // it fades out in under a second and the plain layer dot is back —
        // exactly like the recording. Off-shape pitches keep the red ring
        // so wrong notes stay obvious.
        if (heard != null) {
            val age = (epochMillis() - heardAt) / 1000f
            val live = (1f - (age - 0.15f) / 0.75f).coerceIn(0f, 1f)
            if (live > 0f) {
                val inShape = (a.on && a.interval(heard) in a.shape.steps) ||
                    (b.on && b.interval(heard) in b.shape.steps)
                val neutral = !a.on && !b.on
                val off = Color(0xFFFF5C5C)
                for (s in OPEN.indices) {
                    val fret = heard - OPEN[s]
                    if (fret !in 0..FRETS) continue
                    val litA = a.has(s, fret)
                    val litB = b.has(s, fret)
                    val c = Offset(x(s), if (fret == 0) top / 2 else top + (fret - 0.5f) * fretH)
                    if (litA || litB || neutral) {
                        drawLine(Color.White.copy(alpha = 0.10f * live), Offset(x(s), top), Offset(x(s), c.y), (3.4f - 0.3f * s).dp.toPx())
                        val r = minOf(15.dp.toPx(), fretH * 0.6f)
                        drawCircle(Color.White.copy(alpha = 0.16f * live), r * 2.1f * pulse, c)
                        drawCircle(Color.White.copy(alpha = 0.32f * live), r * 1.5f * pulse, c)
                        drawCircle(Color.White.copy(alpha = 0.92f * live), r, c)
                        drawCircle(Color.White.copy(alpha = live), r * 1.28f, c, style = Stroke(2.5.dp.toPx()))
                        val layer = if (litA) a else b
                        if ((litA || litB) && display != "Clean") {
                            val i = layer.interval(OPEN[s] + fret)
                            val big = i == 0 || i in layer.targets
                            text(if (display == "Notes") spell(layer.root, i, layer.shape.steps) else degree(i, layer.shape.steps), c, Color(0xFF081216), if (big) 10f else 8f)
                        }
                    } else if (!inShape) {
                        val r = minOf(15.dp.toPx(), fretH * 0.6f) * pulse
                        drawCircle(off.copy(alpha = 0.25f * live), r * 1.8f, c)
                        drawCircle(off, r, c, style = Stroke(3.dp.toPx()))
                    }
                }
            }
        }
        val previous = trail.filter { it != heard?.rem(12) }
        for (s in OPEN.indices) for (f in 0..FRETS) {
            val age = previous.indexOf((OPEN[s] + f) % 12)
            if (age >= 0 && a.has(s, f)) {
                val c = Offset(x(s), if (f == 0) top / 2 else top + (f - 0.5f) * fretH)
                drawCircle(Color.White.copy(alpha = 0.15f * (age + 1)), minOf(13.dp.toPx(), fretH * 0.55f), c, style = Stroke(1.5.dp.toPx()))
            }
        }
        picked.forEach { (string, fret) ->
            val c = Offset(x(string), if (fret == 0) top / 2 else top + (fret - 0.5f) * fretH)
            drawCircle(Color.White, minOf(12.dp.toPx(), fretH * 0.5f), c, style = Stroke(2.dp.toPx()))
        }
    }
}

private fun DrawScope.marker(center: Offset, radius: Float, color: Color, big: Boolean) {
    if (big) drawCircle(color.copy(alpha = 0.12f), radius * 1.7f, center)
    drawCircle(color.copy(alpha = 0.24f), radius * 1.35f, center)
    drawCircle(color, radius, center)
}
