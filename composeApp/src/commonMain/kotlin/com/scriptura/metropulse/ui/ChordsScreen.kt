package com.scriptura.metropulse.ui

import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.scriptura.metropulse.chords.CHORD_INSTRUMENTS
import com.scriptura.metropulse.chords.CHORD_TYPES
import com.scriptura.metropulse.chords.NOTE_NAMES
import com.scriptura.metropulse.chords.allVoicings
import com.scriptura.metropulse.chords.chordInstrument
import com.scriptura.metropulse.chords.chordName
import com.scriptura.metropulse.core.ScDisplay

/* Chords — interactive chord library: 12 roots × 14 chord types across
 * Guitar / Ukulele / Bass / Piano, with fret-accurate diagrams computed by
 * the ported voicing engine (best shape first, 7 positions). Styled to the
 * web app's chord library (FH): Scriptura surfaces, primary chips, ♯/♭ toggle. */

private val FretboardBg = Color(0xFF2A2118)
private val FretWire = Color(0xFFB9A98C)
private val FretMetal = Color(0xFF8B8B93)
private val DotInk = Color(0xFF111111)
private val FingerColors = listOf(Color(0xFF4AA8E8), Color(0xFFF5993D), Color(0xFFC94FF0), Color(0xFF3DDC84))

@Composable
fun ChordsScreen(full: Boolean = false, onToggleFull: () -> Unit = {}) {
    var instId by remember { mutableStateOf("guitar") }
    var root by remember { mutableStateOf("C") }
    var typeId by remember { mutableStateOf("major") }
    var voicingIdx by remember(instId, root, typeId) { mutableIntStateOf(0) }
    var sharpNames by remember { mutableStateOf(false) }

    val inst = chordInstrument(instId)
    val voicings = allVoicings(instId, root, typeId)
    val idx = if (voicings.isEmpty()) 0 else voicingIdx.coerceIn(0, voicings.size - 1)

    Column(
        // status bar is padded at the App root — no extra inset here
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            // in full-screen the content scrolls UNDER the floating glass tab
            // bar (iOS-style), so the scroll tail carries its own clearance
            .then(if (full) Modifier.padding(bottom = 100.dp) else Modifier),
    ) {
        Spacer(Modifier.height(14.dp))
        // header — back (full-screen only) · title · ♯/♭ toggle · expand
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                if (full) {
                    ScIconButton({ m2, c2 -> BackArrowIcon(m2, c2) }, onToggleFull, size = 30.dp, tint = scColors().mutedFg)
                    Spacer(Modifier.width(4.dp))
                }
                Text("Chord library", fontFamily = ScDisplay, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = scColors().foreground)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
                ScIconButton(
                    icon = { m2, c2 -> Text("♯", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = c2, modifier = m2) },
                    onClick = { sharpNames = !sharpNames },
                    tint = scColors().mutedFg,
                )
                // full-screen toggle — the same affordance as the tuner's
                // full-page heads (expand out, back arrow to return)
                ScIconButton(
                    icon = { m2, c2 -> ExpandIcon(m2, c2) },
                    onClick = onToggleFull,
                    tint = scColors().mutedFg,
                )
            }
        }
        Spacer(Modifier.height(12.dp))

        // instrument chips
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            CHORD_INSTRUMENTS.forEach { i ->
                Chip(i.label, instId == i.id) {
                    instId = i.id
                    voicingIdx = 0
                }
            }
        }

        Spacer(Modifier.height(16.dp))

        // diagram + voicing pager
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            if (voicings.isEmpty()) {
                Text(
                    "No playable shape found for ${chordName(root, typeId)} on ${inst.label}.",
                    style = TextStyle(fontSize = 13.sp, color = scColors().mutedFg),
                    modifier = Modifier.padding(vertical = 40.dp),
                )
            } else {
                val v = voicings[idx]
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        chordName(root, typeId),
                        style = TextStyle(fontSize = 30.sp, fontWeight = FontWeight.ExtraBold, color = scColors().foreground),
                    )
                    v.posName?.let {
                        Text(it, style = TextStyle(fontSize = 12.sp, color = scColors().mutedFg))
                    }
                    Spacer(Modifier.height(10.dp))
                    if (v.pianoMidis != null) {
                        PianoDiagram(v.pianoMidis)
                    } else {
                        FretboardDiagram(
                            frets = v.frets,
                            fingers = v.fingers,
                            barre = v.barre,
                            stringCount = inst.open!!.size,
                            openLabel = inst.label,
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    if (voicings.size > 1) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            Box(Modifier.size(34.dp).clip(CircleShape).background(scColors().muted).clickable { voicingIdx = (idx - 1 + voicings.size) % voicings.size }, contentAlignment = Alignment.Center) {
                                Text("‹", style = TextStyle(fontSize = 18.sp, fontWeight = FontWeight.Bold, color = scColors().foreground))
                            }
                            Text("Position ${idx + 1} / ${voicings.size}", style = TextStyle(fontSize = 11.5.sp, color = scColors().mutedFg))
                            Box(Modifier.size(34.dp).clip(CircleShape).background(scColors().muted).clickable { voicingIdx = (idx + 1) % voicings.size }, contentAlignment = Alignment.Center) {
                                Text("›", style = TextStyle(fontSize = 18.sp, fontWeight = FontWeight.Bold, color = scColors().foreground))
                            }
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(18.dp))

        // root notes
        Text("ROOT", style = TextStyle(fontSize = 10.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 2.5.sp, color = scColors().mutedFg))
        Spacer(Modifier.height(8.dp))
        NOTE_NAMES.chunked(6).forEach { rowNotes ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                rowNotes.forEach { n ->
                    Box(Modifier.weight(1f)) { Chip(n, root == n, fill = true) { root = n; voicingIdx = 0 } }
                }
                repeat(6 - rowNotes.size) { Spacer(Modifier.weight(1f)) }
            }
            Spacer(Modifier.height(8.dp))
        }

        // chord types (4 per row)
        Spacer(Modifier.height(6.dp))
        Text("TYPE", style = TextStyle(fontSize = 10.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 2.5.sp, color = scColors().mutedFg))
        Spacer(Modifier.height(8.dp))
        CHORD_TYPES.chunked(4).forEach { rowTypes ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                rowTypes.forEach { t ->
                    Box(Modifier.weight(1f)) {
                        Chip(t.suffix.ifEmpty { "maj" }, typeId == t.id, fill = true) {
                            typeId = t.id
                            voicingIdx = 0
                        }
                    }
                }
                repeat(4 - rowTypes.size) { Spacer(Modifier.weight(1f)) }
            }
            Spacer(Modifier.height(8.dp))
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun Chip(text: String, active: Boolean, fill: Boolean = false, onClick: () -> Unit) {
    Box(
        Modifier
            .let { if (fill) it.fillMaxWidth() else it }
            .clip(RoundedCornerShape(50))
            .background(if (active) scColors().primary else scColors().muted.copy(alpha = 0.5f))
            .clickable { onClick() }
            .padding(horizontal = 13.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            style = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = if (active) scColors().primaryFg else scColors().mutedFg),
        )
    }
}

/* ── fretboard diagram ──────────────────────────────────────────────────── */

@Composable
internal fun FretboardDiagram(frets: List<Int>, fingers: List<Int>, barre: Int?, stringCount: Int, openLabel: String) {
    val measurer = rememberTextMeasurer()
    Canvas(Modifier.size(width = 250.dp, height = 300.dp)) {
        val w = size.width
        val h = size.height
        val topPad = 34f
        val botPad = 14f
        val leftPad = 26f
        val rightPad = 18f
        val fretCount = 4
        val gridW = w - leftPad - rightPad
        val gridH = h - topPad - botPad
        val stringGap = gridW / (stringCount - 1).coerceAtLeast(1)
        val fretGap = gridH / fretCount

        // board
        drawRoundRect(FretboardBg, topLeft = Offset(leftPad, topPad), size = Size(gridW, gridH), cornerRadius = CornerRadius(8f))
        // nut (thicker first fret line)
        drawLine(FretWire, Offset(leftPad, topPad), Offset(leftPad + gridW, topPad), 5f, StrokeCap.Round)
        // frets
        for (f in 1..fretCount) {
            val y = topPad + fretGap * f
            drawLine(FretMetal, Offset(leftPad, y), Offset(leftPad + gridW, y), 2.5f, StrokeCap.Round)
        }
        // strings
        for (s in 0 until stringCount) {
            val x = leftPad + stringGap * s
            drawLine(Color(0x66DDDDDD), Offset(x, topPad), Offset(x, topPad + gridH), 2f)
        }

        val maxFret = frets.filter { it > 0 }.maxOrNull() ?: 1
        val baseFret = if (maxFret > fretCount) maxOf(1, maxFret - 2) else 1

        // base fret label
        if (baseFret > 1) {
            val layout = measurer.measure("$baseFret", TextStyle(fontSize = 12.sp, color = Color(0xFFAAAAAA), fontWeight = FontWeight.Bold))
            drawText(layout, topLeft = Offset(4f, topPad + fretGap * 0.35f))
        }

        // barre arc
        if (barre != null) {
            val s0 = frets.indexOfFirst { it == barre }
            val s1 = frets.indexOfLast { it == barre }
            if (s0 >= 0) {
                val x0 = leftPad + stringGap * s0 - stringGap * 0.28f
                val x1 = leftPad + stringGap * s1 + stringGap * 0.28f
                val y = topPad + fretGap * (barre - baseFret + 0.5f)
                drawRoundRect(
                    FingerColors[0].copy(alpha = 0.9f),
                    topLeft = Offset(x0, y - 11f),
                    size = Size(x1 - x0, 22f),
                    cornerRadius = CornerRadius(11f),
                )
            }
        }

        // markers + dots
        for (s in 0 until stringCount) {
            val x = leftPad + stringGap * s
            val f = frets.getOrNull(s) ?: -1
            if (f < 0) {
                // muted X
                val layout = measurer.measure("×", TextStyle(fontSize = 13.sp, color = Color(0xFF999999)))
                drawText(layout, topLeft = Offset(x - layout.size.width / 2f, 6f))
            } else if (f == 0) {
                drawCircle(Color.Transparent, 6f, Offset(x, 17f), style = Stroke(2.2f))
            } else {
                val row = f - baseFret + 0.5f
                val y = topPad + fretGap * row
                if (barre == null || f != barre) {
                    val fing = fingers.getOrNull(s) ?: 0
                    val col = if (fing in 1..4) FingerColors[fing - 1] else FingerColors[0]
                    drawCircle(col, 11.5f, Offset(x, y))
                }
                val fing = fingers.getOrNull(s) ?: 0
                if (fing in 1..4) {
                    val layout = measurer.measure("$fing", TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Bold, color = DotInk))
                    drawText(layout, topLeft = Offset(x - layout.size.width / 2f, y - layout.size.height / 2f))
                }
            }
        }

        // string labels (standard tunings per instrument, low → high)
        val labels = when (stringCount) {
            6 -> listOf("E", "A", "D", "G", "B", "E")
            4 -> if (openLabel == "Bass") listOf("E", "A", "D", "G") else listOf("G", "C", "E", "A")
            else -> emptyList()
        }
        labels.forEachIndexed { s, l ->
            val layout = measurer.measure(l, TextStyle(fontSize = 11.sp, color = Color(0xFF888888)))
            drawText(layout, topLeft = Offset(leftPad + stringGap * s - layout.size.width / 2f, h - botPad + 4f))
        }
    }
}

/* ── piano keys diagram ─────────────────────────────────────────────────── */

@Composable
private fun PianoDiagram(midis: List<Int>) {
    val measurer = rememberTextMeasurer()
    val activeColor = scColors().primary
    Canvas(Modifier.size(width = 250.dp, height = 120.dp)) {
        // C3..C5 range → white keys
        val whites = (48..72).filter { isWhite(it) }
        val wkw = size.width / whites.size
        // draw white keys
        whites.forEachIndexed { i, m ->
            val x = i * wkw
            val active = midis.contains(m)
            drawRect(
                if (active) activeColor else Color(0xFFF6F6F8),
                topLeft = Offset(x, 0f),
                size = Size(wkw - 1f, size.height),
            )
            drawRect(
                Color(0x22000000),
                topLeft = Offset(x, 0f),
                size = Size(wkw - 1f, size.height),
                style = Stroke(1f),
            )
            if (active) {
                val name = noteName(m)
                val layout = measurer.measure(name, TextStyle(fontSize = 9.sp, fontWeight = FontWeight.Bold, color = DotInk))
                drawText(layout, topLeft = Offset(x + wkw / 2 - layout.size.width / 2, size.height - 18f))
            }
        }
        // black keys — each sits directly above its lower white neighbour
        (48..72).filter { !isWhite(it) }.forEach { m ->
            val idxW = whites.indexOf(m - 1)
            if (idxW >= 0) {
                val x = (idxW + 1) * wkw - wkw * 0.3f
                drawRect(Color(0xFF15151A), topLeft = Offset(x, 0f), size = Size(wkw * 0.6f, size.height * 0.62f))
            }
        }
    }
}

private fun isWhite(midi: Int): Boolean {
    val pc = ((midi % 12) + 12) % 12
    return pc !in setOf(1, 3, 6, 8, 10) // not C#/D#/F#/G#/A#
}

private fun noteName(midi: Int): String =
    NOTE_NAMES[((midi % 12) + 12) % 12] + "${midi / 12 - 1}"
