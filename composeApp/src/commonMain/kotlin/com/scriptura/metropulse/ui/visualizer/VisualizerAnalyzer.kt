package com.scriptura.metropulse.ui.visualizer

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/* ═══════════════════════════════════════════════════════════════════════
 * The chord Analyzer — ported VERBATIM from the reference GuitarVisualizer
 * source (ui/Analyzer.kt): pick notes on the fretboard, get every chord
 * they spell (with omitted-5th detection, slash-chord bass names and the
 * scale-degree role of each picked note), free like everything else.
 * The panel's CHROME follows the app's black & white themes through
 * LocalViz (dark mode stays byte-identical to the reference).
 * ═══════════════════════════════════════════════════════════════════════ */

internal data class Match(val name: String, val root: Int, val omitted5: Boolean, val slash: Boolean)

internal fun findChords(midis: List<Int>): List<Match> {
    val bass = midis.minOrNull()?.mod(12) ?: return emptyList()
    val classes = midis.map { it.mod(12) }.toSet()
    return classes.flatMap { root ->
        val have = classes.map { (it - root).mod(12) }.toSet()
        CHORDS.getValue("Chords").mapNotNull { shape ->
            val want = shape.steps.toSet()
            val omitted = want.size > 3 && have == want - 7
            if (have != want && !omitted) return@mapNotNull null
            val suffix = when (shape.name) { "Major" -> ""; "Minor" -> "m"; else -> shape.name.lowercase() }
            val slash = if (root == bass) "" else "/" + NAMES[bass]
            Match(NAMES[root] + suffix + slash, root, omitted, root != bass)
        }
    }.sortedWith(compareBy<Match>({ it.omitted5 }, { it.slash }))
}

@Composable
internal fun AnalyzerPanel(picked: Map<Int, Int>, modifier: Modifier, onClear: () -> Unit, onDone: () -> Unit) {
    val vz = LocalViz.current
    val midis = picked.map { (string, fret) -> OPEN[string] + fret }.sorted()
    val matches = findChords(midis)
    val best = matches.firstOrNull()
    Column(
        modifier.fillMaxHeight().background(vz.drawerBg).verticalScroll(rememberScrollState()).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Label("Analyzer", vz.cyan, 16)
        Label("Done", vz.cyan, 14, Modifier.clickable(onClick = onDone))
        Label(best?.name ?: "Tap notes", vz.ink, 28)
        if (best?.omitted5 == true) Label("omitted 5th", vz.dim, 12)
        midis.forEach { midi ->
            val role = best?.let { "  " + DEGREES[(midi - it.root).mod(12)] } ?: ""
            Label(NAMES[midi % 12] + role, vz.ink, 14)
        }
        matches.drop(1).forEach { Label("or ${it.name}", vz.dim, 13) }
        Chip("Clear", false, onClick = onClear)
    }
}
