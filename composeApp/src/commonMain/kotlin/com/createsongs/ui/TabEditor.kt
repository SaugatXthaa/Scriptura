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

private class PadKey(val text: String, val on: Boolean = false, val press: () -> Unit)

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
        Sheet("Paste tab", { pasting = false }) {
            var text by remember { mutableStateOf("") }
            var problem by remember { mutableStateOf("") }
            T("Long-press to paste the lines of a tab, from any website.", size = 13.sp, color = Palette.muted)
            Spacer(Modifier.height(8.dp))
            Input(text, { text = it }, "e|---0---|\nB|---1---|", Modifier.height(150.dp), singleLine = false)
            if (problem.isNotEmpty()) T(problem, size = 13.sp, color = Palette.red)
            Spacer(Modifier.height(10.dp))
            Btn("Add to tab", Modifier.fillMaxWidth(), filled = true) {
                val found = parseSong(text).blocks.filterIsInstance<Block.Tab>()
                if (found.isEmpty()) problem = "No tab found. Paste all the string lines together."
                else {
                    var next: Block.Tab? = tab
                    var place = if (tab.columns.all { it.isEmpty }) 0 else at
                    found.forEach { part ->
                        next = next?.let { pasteTab(it, part, place) }
                        place += part.columns.size
                    }
                    val result = next
                    if (result == null) problem = "That tab has a different number of strings."
                    else {
                        onChange(result)
                        column = 0
                        string = 0
                        pasting = false
                    }
                }
            }
        }
    }
    }
}
