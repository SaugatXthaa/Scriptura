package com.createsongs.ui

import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.*
import androidx.compose.ui.input.pointer.pointerInput
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.createsongs.data.Block
import com.createsongs.tab.TabColors
import com.createsongs.theory.sheetLines

/** Scrolls steadily down while [running]; calls [onEnd] at the bottom. */
@Composable
fun AutoScroll(scroll: ScrollState, running: Boolean, speed: Float, onEnd: () -> Unit) {
    val density = LocalDensity.current
    val end by rememberUpdatedState(onEnd)
    LaunchedEffect(running, speed) {
        if (!running) return@LaunchedEffect
        val perSecond = with(density) { (14 * speed).dp.toPx() }
        var last = withFrameNanos { it }
        var carry = 0f
        while (scroll.value < scroll.maxValue) {
            val time = withFrameNanos { it }
            carry += (time - last) / 1_000_000_000f * perSecond
            last = time
            val whole = carry.toInt()
            if (whole > 0) {
                scroll.scrollBy(whole.toFloat())
                carry -= whole
            }
        }
        end()
    }
}

/** Stage view: large text, dark background, screen kept on, next and previous song. */
@Composable
fun PerformScreen(app: AppState, ids: List<String>, start: Int) {
    var index by remember { mutableStateOf(start.coerceIn(0, ids.lastIndex)) }
    var running by remember { mutableStateOf(false) }
    var speed by remember { mutableStateOf(1f) }
    val scroll = remember(index) { ScrollState(0) }
    val dragged by scroll.interactionSource.collectIsDraggedAsState()
    LaunchedEffect(dragged) { if (dragged) running = false }
    val focus = remember { FocusRequester() }
    val scope = rememberCoroutineScope()
    val amber = Color(0xFFFFD54F)
    var size by remember { mutableStateOf(19) }
    var controls by remember { mutableStateOf(true) }
    val song = app.repo.song(ids[index])
    val none = remember { MutableInteractionSource() }

    DisposableEffect(Unit) {
        app.platform.keepScreenOn(true)
        onDispose { app.platform.keepScreenOn(false) }
    }
    fun exit() {
        app.screen = Screen.View(ids[index])
    }
    OnBack(app) { exit(); true }
    if (song == null) {
        LaunchedEffect(Unit) { app.screen = Screen.Library }
        return
    }

    LaunchedEffect(Unit) { focus.requestFocus() }
    fun page(direction: Int) {
        running = false
        scope.launch { scroll.animateScrollBy(direction * scroll.viewportSize * 0.6f) }
    }
    Column(
        Modifier.fillMaxSize().background(Color.Black)
            .focusRequester(focus)
            // Bluetooth pedals send ordinary keys.
            .onPreviewKeyEvent {
                val ours = it.key == Key.Spacebar || it.key == Key.PageDown || it.key == Key.PageUp ||
                    it.key == Key.DirectionDown || it.key == Key.DirectionUp
                if (ours && it.type == KeyEventType.KeyDown) when (it.key) {
                    Key.Spacebar -> running = !running
                    Key.PageDown, Key.DirectionDown -> page(1)
                    else -> page(-1)
                }
                ours
            }
            .focusable(),
    ) {
        if (controls) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(Glyph.Close, Color.White) { exit() }
                T(song.title, Modifier.weight(1f), color = Color.White, weight = FontWeight.Bold, maxLines = 1)
                T("${index + 1} / ${ids.size}", Modifier.padding(end = 10.dp), color = Color.Gray, size = 13.sp)
            }
        }
        key(song.id) {
            AutoScroll(scroll, running, speed * 2) { running = false }
            val style = TextStyle(fontFamily = FontFamily.Monospace, fontSize = size.sp, color = Color.White)
            Column(
                Modifier.weight(1f).fillMaxWidth()
                    .clickable(none, null) { controls = !controls }
                    .verticalScroll(scroll),
            ) {
                song.blocks.forEach { block ->
                    when (block) {
                        is Block.Section -> {
                            if (block.label.isNotEmpty()) {
                                T(
                                    song.heading(block).uppercase(),
                                    Modifier.padding(start = 24.dp, top = 22.dp, bottom = 10.dp),
                                    size = 13.sp,
                                    color = Color.Gray,
                                    weight = FontWeight.Bold,
                                    spacing = 3.sp,
                                )
                            }
                            ChordSheet(sheetLines(block.text), style, amber) {}
                        }
                        is Block.Tab -> Box(Modifier.padding(16.dp)) {
                            TabGrid(block, song.beatsPerBar, null, TabColors.Dark.copy(showBars = true)) { _, _ -> }
                        }
                    }
                }
                Spacer(Modifier.height(300.dp))
            }
        }
        if (controls) {
            fun set(x: Float, width: Int) { speed = 0.2f + (x / width).coerceIn(0f, 1f) * 2.3f }
            Box(
                Modifier.fillMaxWidth().background(Palette.dark).padding(horizontal = 24.dp).height(32.dp)
                    .pointerInput(Unit) { detectTapGestures { set(it.x, this.size.width) } }
                    .pointerInput(Unit) { detectHorizontalDragGestures { change, _ -> set(change.position.x, this.size.width) } }
                    .drawBehind {
                        val y = center.y
                        val x = this.size.width * (speed - 0.2f) / 2.3f
                        drawLine(Color.Gray, Offset(0f, y), Offset(this.size.width, y), 3.dp.toPx())
                        drawCircle(amber, 9.dp.toPx(), Offset(x, y))
                    },
            )
            Row(
                Modifier.fillMaxWidth().background(Palette.dark).padding(10.dp),
                Arrangement.SpaceBetween,
                Alignment.CenterVertically,
            ) {
                IconButton(Glyph.Left, if (index > 0) Color.White else Color.Gray) {
                    if (index > 0) { running = false; index-- }
                }
                Btn("A−") { size = (size - 2).coerceAtLeast(13) }
                Btn(if (running) "Pause" else "Scroll", filled = true) { running = !running }
                T("${(speed * 10).roundToInt() / 10f}×", color = Color.White)
                Btn("A+") { size = (size + 2).coerceAtMost(31) }
                IconButton(Glyph.Right, if (index < ids.lastIndex) Color.White else Color.Gray) {
                    if (index < ids.lastIndex) { running = false; index++ }
                }
            }
        }
    }
}
