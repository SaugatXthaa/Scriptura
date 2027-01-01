package com.createsongs.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties

/** Warm light and dark colours; [isDark] follows the phone's setting. */
object Palette {
    var isDark by mutableStateOf(false)

    private fun pick(light: Long, night: Long) = Color(if (isDark) night else light)

    val bg get() = pick(0xFFFCF9F6, 0xFF1F1A17)
    val card get() = pick(0xFFF8F2ED, 0xFF2A2420)
    val surface get() = pick(0xFFFFFDFB, 0xFF2A2420)
    val chip get() = pick(0xFFF3ECE6, 0xFF342D28)
    val ink get() = pick(0xFF1E1A17, 0xFFF5EEE8)
    val muted get() = pick(0xFF7A6E66, 0xFFA89C93)
    val brown get() = pick(0xFF7A3B22, 0xFFEADFD6)
    val line get() = pick(0xFFE8DDD4, 0xFF453C36)
    val soft get() = chip
    val accent get() = Color(0xFFE8593B)
    val accentSoft get() = pick(0xFFFBE0D8, 0xFF4A2C24)
    val badge get() = pick(0xFFFBE8CC, 0xFFF2A516)
    val badgeText get() = pick(0xFF8A5212, 0xFF2A1B00)
    val green get() = Color(0xFF5BAA6B)
    val notice get() = pick(0xFFFFF3CD, 0xFF453A1F)
    val blue get() = accent
    val blueSoft get() = accentSoft
    val teal get() = accent
    val tealSoft get() = chip
    val red get() = Color(0xFFC62828)
    val dark get() = pick(0xFF2C2420, 0xFF171311)
}

@Composable
fun T(
    text: String,
    modifier: Modifier = Modifier,
    size: TextUnit = 15.sp,
    color: Color = Palette.ink,
    weight: FontWeight = FontWeight.Normal,
    mono: Boolean = false,
    spacing: TextUnit = TextUnit.Unspecified,
    maxLines: Int = Int.MAX_VALUE,
) = BasicText(
    text,
    modifier,
    TextStyle(
        color = color,
        fontSize = size,
        fontWeight = weight,
        fontFamily = if (mono) FontFamily.Monospace else FontFamily.Default,
        letterSpacing = spacing,
    ),
    maxLines = maxLines,
    overflow = TextOverflow.Ellipsis,
)

enum class Glyph { Back, More, MoreVertical, Plus, Search, Play, Pause, Close, Share, Note, Down, Left, Right, Scroll, Fork, Menu, Wave, Mic }

@Composable
fun Icon(glyph: Glyph, color: Color = Palette.ink, size: Dp = 18.dp) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        val s = w / 11f
        fun line(x1: Float, y1: Float, x2: Float, y2: Float) =
            drawLine(color, Offset(x1 * w, y1 * w), Offset(x2 * w, y2 * w), s, StrokeCap.Round)
        fun dot(x: Float, y: Float, r: Float = 0.08f) = drawCircle(color, r * w, Offset(x * w, y * w))
        when (glyph) {
            Glyph.Back, Glyph.Left -> { line(.62f, .18f, .32f, .5f); line(.32f, .5f, .62f, .82f) }
            Glyph.Right -> { line(.38f, .18f, .68f, .5f); line(.68f, .5f, .38f, .82f) }
            Glyph.Down -> { line(.2f, .38f, .5f, .66f); line(.5f, .66f, .8f, .38f) }
            Glyph.More -> { dot(.18f, .5f); dot(.5f, .5f); dot(.82f, .5f) }
            Glyph.MoreVertical -> { dot(.5f, .18f); dot(.5f, .5f); dot(.5f, .82f) }
            Glyph.Plus -> { line(.5f, .15f, .5f, .85f); line(.15f, .5f, .85f, .5f) }
            Glyph.Close -> { line(.22f, .22f, .78f, .78f); line(.78f, .22f, .22f, .78f) }
            Glyph.Search -> {
                drawCircle(color, .28f * w, Offset(.43f * w, .43f * w), style = Stroke(s))
                line(.64f, .64f, .86f, .86f)
            }
            Glyph.Play -> drawPath(Path().apply {
                moveTo(.28f * w, .18f * w); lineTo(.84f * w, .5f * w); lineTo(.28f * w, .82f * w); close()
            }, color)
            Glyph.Pause -> {
                drawRect(color, Offset(.26f * w, .2f * w), Size(.16f * w, .6f * w))
                drawRect(color, Offset(.58f * w, .2f * w), Size(.16f * w, .6f * w))
            }
            Glyph.Share -> {
                line(.5f, .1f, .5f, .62f); line(.3f, .3f, .5f, .1f); line(.7f, .3f, .5f, .1f)
                line(.18f, .5f, .18f, .9f); line(.18f, .9f, .82f, .9f); line(.82f, .9f, .82f, .5f)
            }
            Glyph.Note -> {
                line(.38f, .72f, .38f, .2f); line(.38f, .2f, .78f, .14f); line(.78f, .14f, .78f, .66f)
                dot(.27f, .74f, .13f); dot(.67f, .68f, .13f)
            }
            Glyph.Menu -> { line(.1f, .25f, .9f, .25f); line(.1f, .5f, .9f, .5f); line(.1f, .75f, .9f, .75f) }
            Glyph.Wave -> {
                listOf(.12f to .14f, .31f to .3f, .5f to .42f, .69f to .24f, .88f to .12f).forEach { (x, h) ->
                    line(x, .5f - h, x, .5f + h)
                }
            }
            Glyph.Mic -> {
                line(.34f, .22f, .34f, .48f); line(.34f, .22f, .46f, .1f); line(.46f, .1f, .58f, .22f); line(.58f, .22f, .58f, .48f)
                line(.34f, .48f, .46f, .6f); line(.46f, .6f, .58f, .48f); line(.18f, .42f, .24f, .66f); line(.24f, .66f, .46f, .76f)
                line(.46f, .76f, .68f, .66f); line(.68f, .66f, .74f, .42f); line(.46f, .76f, .46f, .92f)
            }
            Glyph.Fork -> {
                line(.3f, .1f, .3f, .48f); line(.7f, .1f, .7f, .48f); line(.3f, .48f, .5f, .62f)
                line(.7f, .48f, .5f, .62f); line(.5f, .62f, .5f, .92f)
            }
            Glyph.Scroll -> {
                line(.14f, .2f, .6f, .2f); line(.14f, .45f, .5f, .45f); line(.14f, .7f, .4f, .7f)
                line(.78f, .2f, .78f, .85f); line(.64f, .7f, .78f, .85f); line(.92f, .7f, .78f, .85f)
            }
        }
    }
}

@Composable
fun IconButton(glyph: Glyph, color: Color = Palette.ink, onClick: () -> Unit) {
    Box(Modifier.size(40.dp).clip(CircleShape).clickable(onClick = onClick), Alignment.Center) { Icon(glyph, color) }
}

/** v1.71.0 (user request): the ONE back control across the app — the chord
 *  library's borderless "‹" glyph button (38×44 dp tap target, 30 sp). */
@Composable
fun BackGlyphButton(color: Color = Palette.ink, onClick: () -> Unit) {
    Box(
        Modifier.size(width = 38.dp, height = 44.dp).clickable(onClick = onClick),
        Alignment.Center,
    ) { T("‹", size = 30.sp, color = color) }
}

@Composable
fun Btn(
    text: String,
    modifier: Modifier = Modifier,
    filled: Boolean = false,
    color: Color = Palette.blue,
    glyph: Glyph? = null,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(50)
    Row(
        modifier.clip(shape)
            .background(if (filled) color else Palette.surface)
            .border(1.dp, if (filled) color else Palette.line, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 11.dp),
        Arrangement.Center,
        Alignment.CenterVertically,
    ) {
        val content = if (filled) Color.White else Palette.ink
        if (glyph != null) {
            Icon(glyph, content, 14.dp)
            Spacer(Modifier.width(7.dp))
        }
        T(text, color = content, weight = FontWeight.SemiBold, size = 14.sp, maxLines = 1)
    }
}

@Composable
fun <V> Segmented(options: List<V>, selected: V, label: (V) -> String, accent: Color? = null, onSelect: (V) -> Unit) {
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(9.dp)).background(Palette.soft).padding(3.dp)) {
        options.forEach { option ->
            val on = option == selected
            Box(
                Modifier.weight(1f).clip(RoundedCornerShape(7.dp))
                    .background(if (on) accent ?: Palette.surface else Color.Transparent)
                    .clickable { onSelect(option) }.padding(vertical = 9.dp),
                Alignment.Center,
            ) { T(label(option), size = 13.sp, color = if (on && accent != null) Color.White else Palette.ink, maxLines = 1) }
        }
    }
}

@Composable
fun Toggle(label: String, on: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable { onChange(!on) }.padding(vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        T(label, Modifier.weight(1f), size = 14.sp)
        Box(
            Modifier.size(36.dp, 20.dp).clip(CircleShape).background(if (on) Palette.blue else Palette.line).padding(2.dp),
            if (on) Alignment.CenterEnd else Alignment.CenterStart,
        ) { Box(Modifier.size(16.dp).clip(CircleShape).background(Color.White)) }
    }
}

@Composable
fun Stepper(label: String, value: Int, range: IntRange, onChange: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        T(label, Modifier.weight(1f), size = 14.sp)
        Row(
            Modifier.border(1.dp, Palette.line, RoundedCornerShape(8.dp)),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.clickable { if (value > range.first) onChange(value - 1) }.padding(horizontal = 14.dp, vertical = 8.dp)) { T("−") }
            Box(Modifier.width(42.dp), Alignment.Center) { T("$value", weight = FontWeight.SemiBold) }
            Box(Modifier.clickable { if (value < range.last) onChange(value + 1) }.padding(horizontal = 14.dp, vertical = 8.dp)) { T("+") }
        }
    }
}

@Composable
fun Input(
    value: String,
    onChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    singleLine: Boolean = true,
    keyboard: KeyboardOptions = KeyboardOptions.Default,
) {
    BasicTextField(
        value,
        onChange,
        modifier.fillMaxWidth().border(1.dp, Palette.line, RoundedCornerShape(8.dp)).padding(12.dp),
        singleLine = singleLine,
        keyboardOptions = keyboard,
        textStyle = TextStyle(fontSize = 15.sp, color = Palette.ink),
        cursorBrush = SolidColor(Palette.blue),
        decorationBox = { field ->
            Box {
                if (value.isEmpty()) T(placeholder, color = Palette.muted)
                field()
            }
        },
    )
}

/** Dropdown card anchored to the Box that contains it. */
@Composable
fun Menu(
    onDismiss: () -> Unit,
    width: Dp = 210.dp,
    alignment: Alignment = Alignment.TopEnd,
    content: @Composable ColumnScope.() -> Unit,
) {
    val offset = with(LocalDensity.current) { IntOffset(0, 44.dp.roundToPx()) }
    Popup(alignment, offset, onDismiss, PopupProperties(focusable = true)) {
        val shape = RoundedCornerShape(10.dp)
        Column(
            Modifier.padding(6.dp).width(width).shadow(8.dp, shape).clip(shape).background(Palette.surface)
                .border(1.dp, Palette.line, shape).heightIn(max = 460.dp).verticalScroll(rememberScrollState())
                .padding(8.dp),
            content = content,
        )
    }
}

@Composable
fun MenuItem(text: String, color: Color = Palette.ink, onClick: () -> Unit) {
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(6.dp)).clickable(onClick = onClick).padding(10.dp)) {
        T(text, color = color, size = 14.sp)
    }
}

/** Bottom sheet; place it last inside a full-screen Box. imePadding lifts the
 *  card above the keyboard while typing — the app root no longer carries the
 *  keyboard inset (a stuck iOS inset crushed whole screens; see App.kt). */
@Composable
fun BoxScope.Sheet(title: String?, onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val none = remember { MutableInteractionSource() }
    Box(Modifier.matchParentSize().background(Color(0x55000000)).clickable(none, null, onClick = onDismiss))
    val shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)
    Column(
        Modifier.align(Alignment.BottomCenter).fillMaxWidth().imePadding().clip(shape).background(Palette.surface)
            .clickable(none, null) {}.padding(18.dp),
    ) {
        Box(Modifier.align(Alignment.CenterHorizontally).size(36.dp, 4.dp).clip(CircleShape).background(Palette.line))
        Spacer(Modifier.height(10.dp))
        if (title != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                T(title, Modifier.weight(1f), size = 19.sp, weight = FontWeight.Bold)
                IconButton(Glyph.Close, onClick = onDismiss)
            }
            Spacer(Modifier.height(10.dp))
        }
        content()
    }
}
