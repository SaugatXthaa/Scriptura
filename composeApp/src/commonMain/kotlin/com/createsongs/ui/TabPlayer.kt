package com.createsongs.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.createsongs.audio.SAMPLE_RATE
import com.createsongs.audio.samplesPerStep
import com.createsongs.audio.tabSound
import com.createsongs.data.Block
import com.createsongs.data.Song
import com.createsongs.tab.Shape
import com.createsongs.tab.TabColors
import com.createsongs.tab.TabMetrics
import com.createsongs.tab.noteText
import com.createsongs.tab.stringLabel
import com.createsongs.tab.tabShapes
import com.createsongs.tab.techniqueTag
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val STAGE = Color(TabColors.Dark.stage)
private val GOLD = Color(TabColors.Dark.active)
private val CREAM = Color(TabColors.Dark.note)
private val MUTED = Color(TabColors.Dark.text)

private fun time(seconds: Float): String {
    val s = seconds.toInt()
    return "${s / 60}:${(s % 60).toString().padStart(2, '0')}"
}

/** Full-screen playback: the tab scrolls past a fixed playhead. Tap the tab to play or pause. */
@Composable
fun TabPlayer(app: AppState, song: Song, tab: Block.Tab, onBpm: (Int) -> Unit, onClose: () -> Unit) {
    var bpm by remember { mutableStateOf(song.bpm) }
    val total = (tab.columns.indexOfLast { !it.isEmpty } + 3).coerceIn(1, tab.columns.size)
    var position by remember { mutableStateOf(0f) } // in columns
    var playing by remember { mutableStateOf(false) }
    var speed by remember { mutableStateOf(1f) }
    var loop by remember { mutableStateOf(false) }
    var run by remember { mutableStateOf(0) }
    val none = remember { MutableInteractionSource() }

    fun stop() {
        playing = false
        app.platform.audio.stop()
    }
    fun toggle() {
        if (playing) stop() else playing = true
    }
    fun seek(to: Float) {
        position = to.coerceIn(0f, total - 1f)
        run++
    }

    LaunchedEffect(playing, run) {
        app.platform.audio.stop()
        if (!playing) return@LaunchedEffect
        val step = samplesPerStep(bpm, speed)
        val start = position
        val sound = withContext(Dispatchers.Default) {
            val all = tabSound(tab, bpm, speed)
            val from = (start * step).toInt().coerceIn(0, all.size - 1)
            all.copyOfRange(from, all.size)
        }
        app.platform.audio.play(sound, loop = false, volume = 1f)
        val began = withFrameNanos { it }
        val stepNanos = step * 1_000_000_000.0 / SAMPLE_RATE
        while (position < total) {
            position = start + ((withFrameNanos { it } - began) / stepNanos).toFloat()
        }
        position = 0f
        if (loop) run++ else playing = false
    }
    DisposableEffect(Unit) {
        app.platform.keepScreenOn(true)
        onDispose {
            app.platform.keepScreenOn(false)
            app.platform.audio.stop()
        }
    }

    // The last note struck stays lit until the next one.
    val struck = (position.toInt().coerceIn(0, total - 1) downTo 0).firstOrNull { !tab.columns[it].isEmpty }
    val cells = struck?.let { tab.columns[it].cells }.orEmpty()
    val frets = cells.filterNotNull().reversed().joinToString(" · ") { noteText(it) }
    val columnSeconds = samplesPerStep(bpm, speed).toFloat() / SAMPLE_RATE
    val strings = tab.strings.size

    Column(Modifier.fillMaxSize().background(STAGE).clickable(none, null) {}) {
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, top = 10.dp, end = 8.dp)) {
            Column(Modifier.weight(1f)) {
                if (song.artist.isNotBlank()) T(song.artist.uppercase(), size = 12.sp, color = GOLD, weight = FontWeight.Bold, spacing = 2.sp)
                T(song.title, size = 28.sp, color = CREAM, weight = FontWeight.Black, maxLines = 2)
            }
            IconButton(Glyph.Close, CREAM) { stop(); onClose() }
        }
        Spacer(Modifier.weight(.6f))

        val measurer = rememberTextMeasurer()
        val column = 60.dp
        val row = 34.dp
        Canvas(
            Modifier.fillMaxWidth().height(row * (strings + 2)).clipToBounds()
                .pointerInput(tab) { detectTapGestures { toggle() } }
                .pointerInput(tab) {
                    detectHorizontalDragGestures(onDragStart = { stop() }) { change, amount ->
                        change.consume()
                        position = (position - amount / column.toPx()).coerceIn(0f, total - 1f)
                    }
                },
        ) {
            val width = column.toPx()
            val gutter = 34.dp.toPx()
            val head = size.width * .3f
            val metrics = TabMetrics(head - width * (position + .5f), row.toPx(), width, row.toPx())
            val first = (position - head / width - 10).toInt().coerceIn(0, total - 1)
            val last = (position + (size.width - head) / width + 4).toInt().coerceIn(first, total - 1)
            clipRect(left = gutter) {
                drawShapes(tabShapes(tab, metrics, TabColors.Dark, song.beatsPerBar, first..last, struck), measurer)
            }
            for (s in 0 until strings) {
                val lit = cells.getOrNull(s) != null
                val label = Shape.Label(
                    gutter / 2, metrics.y(s, strings), stringLabel(tab, s), 13.dp.toPx(),
                    if (lit) TabColors.Dark.active else TabColors.Dark.text, bold = true, centered = true,
                )
                drawShapes(listOf(label), measurer)
            }
            val top = row.toPx() * .45f
            val bottom = row.toPx() * (strings + 1.55f)
            drawLine(GOLD.copy(alpha = .45f), Offset(head, top), Offset(head, bottom), 1.5.dp.toPx())
            drawLine(GOLD, Offset(head, top), Offset(head, top + 8.dp.toPx()), 3.dp.toPx())
            drawLine(GOLD, Offset(head, bottom - 8.dp.toPx()), Offset(head, bottom), 3.dp.toPx())
        }
        Spacer(Modifier.weight(1f))

        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                T(frets, size = 30.sp, color = CREAM, weight = FontWeight.Black, maxLines = 1)
                T(struck?.let { techniqueTag(tab, it) }.orEmpty(), Modifier.padding(start = 16.dp).weight(1f), size = 12.sp, color = CREAM, weight = FontWeight.Bold)
                T("${time(position * columnSeconds)}  /  ${time(total * columnSeconds)}", size = 13.sp, color = MUTED)
            }
            BoxWithConstraints(
                Modifier.fillMaxWidth().height(22.dp).pointerInput(total) {
                    detectTapGestures { seek(it.x / size.width * total) }
                },
                Alignment.CenterStart,
            ) {
                Box(Modifier.fillMaxWidth().height(3.dp).background(Color(TabColors.Dark.string)))
                Box(Modifier.width(maxWidth * (position / total).coerceIn(0f, 1f)).height(3.dp).background(GOLD))
            }
            Row(Modifier.fillMaxWidth().padding(top = 4.dp), Arrangement.Center, Alignment.CenterVertically) {
                fun tempo(to: Int) {
                    bpm = to.coerceIn(30, 300)
                    onBpm(bpm)
                    run++ // carry on from the same place at the new tempo
                }
                PlayerChip("− 5", false) { tempo(bpm - 5) }
                Spacer(Modifier.width(8.dp))
                PlayerChip("−", false) { tempo(bpm - 1) }
                T("$bpm BPM", Modifier.padding(horizontal = 16.dp), size = 14.sp, color = CREAM, weight = FontWeight.Bold)
                PlayerChip("+", false) { tempo(bpm + 1) }
                Spacer(Modifier.width(8.dp))
                PlayerChip("+ 5", false) { tempo(bpm + 5) }
            }
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                listOf(.5f to "0.5×", .75f to "0.75×", 1f to "1×").forEach { (value, label) ->
                    PlayerChip(label, speed == value) {
                        // Keep the place while changing speed.
                        speed = value
                        run++
                    }
                }
                Box(
                    Modifier.size(52.dp).clip(CircleShape).background(GOLD).clickable { toggle() },
                    Alignment.Center,
                ) { Icon(if (playing) Glyph.Pause else Glyph.Play, STAGE, 22.dp) }
                PlayerChip("Loop", loop) { loop = !loop }
                PlayerChip("Restart", false) { seek(0f) }
            }
        }
    }
}

@Composable
private fun PlayerChip(text: String, on: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.clip(CircleShape).background(if (on) GOLD else Color(0x22FFFFFF))
            .clickable(onClick = onClick).padding(horizontal = 11.dp, vertical = 8.dp),
    ) { T(text, size = 12.sp, color = if (on) STAGE else Color.White, weight = FontWeight.SemiBold) }
}
