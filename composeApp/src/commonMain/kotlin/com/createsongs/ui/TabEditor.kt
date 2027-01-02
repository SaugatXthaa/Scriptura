package com.createsongs.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.createsongs.data.Block
import com.createsongs.data.Harmonic
import com.createsongs.data.Link
import com.createsongs.data.SlideIn
import com.createsongs.data.TabColumn
import com.createsongs.data.TabNote
import com.createsongs.smart.parseSong
import com.createsongs.tab.pasteTab
import com.createsongs.tab.Technique
import com.createsongs.tab.apply
import com.createsongs.tab.caption
import com.createsongs.tab.insertColumn
import com.createsongs.tab.previousNote
import com.createsongs.tab.removeColumn
import com.createsongs.tab.setNote
import com.createsongs.tab.typeFret
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private class PadKey(val text: String, val on: Boolean = false, val press: () -> Unit)

/** The result of the "Add to tab" computation, so the parse can run off the main thread. */
private sealed class PasteOutcome {
    data class Success(val tab: Block.Tab, val startsAt: Int) : PasteOutcome()
    data object NoTab : PasteOutcome()
    data object Strings : PasteOutcome()
}

/**
 * The exact computation behind "Add to tab": read every tab system in the
 * pasted text and merge it into [tab] at [at]. Runs on a background worker
 * (a full web page takes hundreds of milliseconds on older phones — on the
 * UI thread that read as "stuck"). Tabs that parse but hold no notes at all
 * (a page's dashed rules can read as string lines) count as no tab, so the
 * user always sees why nothing was added instead of a silent no-op.
 */
private fun computePaste(tab: Block.Tab, text: String, at: Int): PasteOutcome {
    val found = parseSong(text).blocks.filterIsInstance<Block.Tab>()
        .filter { parsed -> parsed.columns.any { col -> col.cells.any { it != null } } }
    if (found.isEmpty()) return PasteOutcome.NoTab
    var next: Block.Tab? = tab
    var place = if (tab.columns.all { it.isEmpty }) 0 else at
    val start = place
    found.forEach { part ->
        next = next?.let { pasteTab(it, part, place) }
        place += part.columns.size
    }
    val result = next ?: return PasteOutcome.Strings
    return PasteOutcome.Success(result, start)
}

@Composable
fun TabEditor(
    tab: Block.Tab,
    beatsPerBar: Int,
    bpm: Int,
    onBpm: (Int) -> Unit,
    onChange: (Block.Tab) -> Unit,
    onPlay: () -> Unit,
    onDelete: () -> Unit,
    onDone: () -> Unit,
    /** One-tap clipboard read for "Paste from clipboard"; calls back on the main thread. */
    readClipboard: ((String?) -> Unit) -> Unit = {},
) {
    var column by remember(tab.id) { mutableStateOf(0) }
    var string by remember(tab.id) { mutableStateOf(tab.strings.lastIndex) }
    var hint by remember { mutableStateOf<String?>(null) }
    var pasting by remember { mutableStateOf(false) }
    val none = remember { MutableInteractionSource() }
    val at = column.coerceIn(0, tab.columns.lastIndex)
    val note = tab.columns[at].cells.getOrNull(string)

    fun put(next: TabNote?) {
        hint = null
        onChange(setNote(tab, at, string, next))
    }
    fun technique(t: Technique) {
        val current = note ?: if (t == Technique.Dead) TabNote(0) else null
        if (current == null) hint = "Type a fret number first"
        else put(apply(t, current, previousNote(tab, at, string)))
    }
    fun right() {
        if (at == tab.columns.lastIndex) {
            onChange(tab.copy(columns = tab.columns + List(8) { TabColumn.empty(tab.strings.size) }))
        }
        column = at + 1
    }
    fun digit(d: Int) = PadKey("$d") { put(typeFret(note, d)) }

    val bendLabel = when (note?.bend) {
        0.25f -> "Bend ¼"
        0.5f -> "Bend ½"
        1f -> "Bend full"
        1.5f -> "Bend 1½"
        else -> "⤴ Bend"
    }
    val rows = listOf(
        listOf(
            PadKey(if (note?.link == Link.Pull) "⌒ Pull" else "⌒ H/P", note?.link == Link.Hammer || note?.link == Link.Pull) { technique(Technique.HammerPull) },
            PadKey("/ Slide", note?.link == Link.Slide) { technique(Technique.Slide) },
            PadKey(bendLabel, (note?.bend ?: 0f) > 0f) { technique(Technique.Bend) },
            PadKey("~ Vib", note?.vibrato == true) { technique(Technique.Vibrato) },
            PadKey("✕ Mute", note?.dead == true) { technique(Technique.Dead) },
        ),
        listOf(
            PadKey(
                when (note?.slideIn) { SlideIn.Up -> "In ↗"; SlideIn.Down -> "In ↘"; else -> "Slide in" },
                note != null && note.slideIn != SlideIn.None,
            ) { technique(Technique.SlideIn) },
            PadKey("Release", note?.release == true) { technique(Technique.Release) },
            PadKey("Push", note?.push == true) { technique(Technique.Push) },
            PadKey("P.M.", note?.palmMute == true) { technique(Technique.PalmMute) },
            PadKey(
                when (note?.harmonic) { Harmonic.Natural -> "N.H."; Harmonic.Artificial -> "A.H."; else -> "Harm." },
                note != null && note.harmonic != Harmonic.None,
            ) { technique(Technique.Harmonic) },
        ),
        (1..5).map { digit(it) },
        listOf(digit(6), digit(7), digit(8), digit(9), digit(0)),
        listOf(
            PadKey("←") { column = (at - 1).coerceAtLeast(0) },
            PadKey("↑") { string = (string + 1).coerceAtMost(tab.strings.lastIndex) },
            PadKey("↓") { string = (string - 1).coerceAtLeast(0) },
            PadKey("→") { right() },
            PadKey("⌫") { put(null) },
        ),
        listOf(
            PadKey("Hold −") { note?.let { put(it.copy(hold = (it.hold - 1).coerceAtLeast(0))) } },
            PadKey("Hold +") { note?.let { put(it.copy(hold = (it.hold + 1).coerceAtMost(16))) } },
            PadKey("+ Step") { onChange(insertColumn(tab, at)) },
            PadKey("− Step") { onChange(removeColumn(tab, at)) },
            PadKey("▶ Play") { onPlay() },
        ),
    )

    Box(Modifier.fillMaxSize()) {
    Column(Modifier.fillMaxSize().background(Palette.bg).clickable(none, null) {}) {
        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            T("Edit tab", Modifier.weight(1f), weight = FontWeight.Bold)
            Box(Modifier.clickable { pasting = true }.padding(12.dp)) { T("Paste tab", color = Palette.blue, size = 14.sp) }
            Box(Modifier.clickable(onClick = onDelete).padding(12.dp)) { T("Delete", color = Palette.red, size = 14.sp) }
            Btn("Done", filled = true, onClick = onDone)
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Palette.line))
        Box(Modifier.padding(horizontal = 14.dp, vertical = 8.dp)) { Stepper("Tempo (BPM)", bpm, 30..300, onBpm) }
        Column(Modifier.weight(1f).padding(horizontal = 8.dp, vertical = 6.dp)) {
            TabGrid(tab, beatsPerBar, at to string) { c, s -> column = c; string = s; hint = null }
            val text = hint ?: caption(tab, at)
                ?: if (tab.columns.all { it.isEmpty }) "Tap a string, then a fret number below" else ""
            T(text, Modifier.fillMaxWidth().padding(8.dp), size = 13.sp, color = Palette.muted)
        }
        Column(Modifier.fillMaxWidth().background(Palette.soft).padding(8.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            rows.forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    row.forEach { key ->
                        val shape = RoundedCornerShape(7.dp)
                        Box(
                            Modifier.weight(1f).height(40.dp).clip(shape)
                                .background(if (key.on) Palette.blueSoft else Palette.surface)
                                .border(1.dp, if (key.on) Palette.blue else Palette.line, shape)
                                .clickable(onClick = key.press),
                            Alignment.Center,
                        ) { T(key.text, size = 13.sp, maxLines = 1) }
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Btn("Bar |", Modifier.weight(2f)) {
                    onChange(tab.copy(columns = tab.columns.mapIndexed { i, c -> if (i == at) c.copy(bar = !c.bar) else c }))
                }
                Btn("Done", Modifier.weight(3f), filled = true, onClick = onDone)
            }
        }
    }
    if (pasting) {
        // The keyboard must resign BEFORE the field leaves the composition —
        // removing a focused field is what left iOS reporting the keyboard
        // inset forever, crushing the editor ("paste tab is stuck").
        val focusManager = LocalFocusManager.current
        val scope = rememberCoroutineScope()
        fun dismiss() {
            focusManager.clearFocus()
            pasting = false
        }
        Sheet("Paste tab", ::dismiss) {
            var text by remember { mutableStateOf("") }
            var problem by remember { mutableStateOf("") }
            var adding by remember { mutableStateOf(false) }
            T(
                "Paste the lines of a tab from any website, or tap \"Paste from clipboard\" below.",
                size = 13.sp, color = Palette.muted,
            )
            Spacer(Modifier.height(8.dp))
            Input(text, { text = it; problem = "" }, "e|---0---|\nB|---1---|", Modifier.height(150.dp), singleLine = false)
            if (problem.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                T(problem, size = 13.sp, color = Palette.red)
            }
            Spacer(Modifier.height(10.dp))
            Btn(if (adding) "Adding…" else "Add to tab", Modifier.fillMaxWidth(), filled = true) {
                if (adding) return@Btn
                if (text.isBlank()) {
                    problem = "Nothing to add yet — paste the tab lines first."
                    return@Btn
                }
                // Keyboard down first (its field stays composed), then read on
                // a background worker: a large web page takes real time to
                // parse and must not freeze the button under the user's finger.
                focusManager.clearFocus()
                adding = true
                scope.launch {
                    // v1.79.0: a paste the reader cannot handle must leave the
                    // button and the app alive — an exception here used to
                    // kill the whole app with "Adding…" still on screen.
                    val outcome = try {
                        withContext(Dispatchers.Default) { computePaste(tab, text, at) }
                    } catch (e: Throwable) {
                        adding = false
                        problem = "That tab couldn't be read — check the lines and try again."
                        return@launch
                    }
                    adding = false
                    when (outcome) {
                        is PasteOutcome.Success -> {
                            onChange(outcome.tab)
                            column = outcome.startsAt
                            string = 0
                            delay(120) // let the keyboard-finish settle before the field unmounts
                            dismiss()
                        }
                        PasteOutcome.NoTab -> problem = "No tab found. Paste all the string lines together."
                        PasteOutcome.Strings -> problem = "That tab has a different number of strings."
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Btn("Paste from clipboard", Modifier.fillMaxWidth()) {
                readClipboard { pasted ->
                    if (pasted.isNullOrBlank()) {
                        problem = "The clipboard has no text yet — copy the tab lines, then try again."
                    } else {
                        text = if (text.isBlank()) pasted else "$text\n$pasted"
                        problem = ""
                    }
                }
            }
        }
    }
    }
}
