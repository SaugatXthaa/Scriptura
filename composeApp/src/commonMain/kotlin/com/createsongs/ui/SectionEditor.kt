package com.createsongs.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.createsongs.audio.chordSound
import com.createsongs.audio.voicings
import com.createsongs.data.Block
import com.createsongs.data.Instrument
import com.createsongs.data.Song
import com.createsongs.data.TextSize
import com.createsongs.smart.looksLikeSong
import com.createsongs.theory.Chord
import com.createsongs.theory.chordSuggestions
import com.createsongs.theory.chordTokens
import com.createsongs.theory.isChordLine
import com.createsongs.theory.rhymeKey
import com.createsongs.theory.syllables
import com.createsongs.theory.tokens

val SECTION_TYPES = listOf("Verse", "Chorus", "Pre-chorus", "Bridge", "Intro", "Outro")

/** Asks a section to take focus; [serial] makes repeated requests distinct. */
data class FocusTarget(val id: String, val cursor: Int, val serial: Int)

private val RHYME_COLORS = listOf(Color(0xFFB0306A), Color(0xFF2E7D32), Color(0xFF8E4BC0), Color(0xFFC26100))

private fun highlight(text: String, rhymes: Boolean): AnnotatedString = buildAnnotatedString {
    append(text)
    val lines = text.split('\n')
    val repeated = if (!rhymes) emptyList() else lines.filterNot(::isChordLine).mapNotNull(::rhymeKey)
        .groupingBy { it }.eachCount().filterValues { it > 1 }.keys.toList()
    var offset = 0
    for (line in lines) {
        val chords = chordTokens(line)
        chords.forEach { (token, _) ->
            addStyle(SpanStyle(color = Palette.blue, fontWeight = FontWeight.Bold), offset + token.start, offset + token.end)
        }
        if (rhymes && !isChordLine(line)) {
            val index = repeated.indexOf(rhymeKey(line))
            val end = line.trimEnd().length
            if (index >= 0) {
                val start = line.lastIndexOf(' ', end - 1) + 1
                addStyle(SpanStyle(color = RHYME_COLORS[index % RHYME_COLORS.size]), offset + start, offset + end)
            }
        }
        offset += line.length + 1
    }
}

@Composable
fun SectionEditor(
    app: AppState,
    song: Song,
    section: Block.Section,
    focusTarget: FocusTarget?,
    onCursor: (Int) -> Unit,
    onText: (String) -> Unit,
    /** Add a block at the cursor line: [label] null means a tab block. */
    onSplit: (before: String, after: String, label: String?) -> Unit,
    onCustom: (before: String, after: String) -> Unit,
    /** Text holding chords, headings or tabs was pasted between [before] and [after]. */
    onPaste: (before: String, pasted: String, after: String) -> Unit,
) {
    val display = app.repo.display
    val density = LocalDensity.current
    var value by remember(section.id) { mutableStateOf(TextFieldValue(section.text, TextRange(section.text.length))) }
    // The text can change from outside (transpose, inserting a chord).
    val shown = if (value.text == section.text) value
    else TextFieldValue(section.text, TextRange(value.selection.end.coerceIn(0, section.text.length)))

    var focused by remember { mutableStateOf(false) }
    var typing by remember { mutableStateOf(false) }
    var tapped by remember { mutableStateOf<Chord?>(null) }
    var variant by remember { mutableStateOf(0) }
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    var typeMenu by remember { mutableStateOf(false) }
    val requester = remember { FocusRequester() }
    val scroll = rememberScrollState()

    LaunchedEffect(focusTarget) {
        if (focusTarget?.id == section.id) {
            value = TextFieldValue(section.text, TextRange(focusTarget.cursor.coerceIn(0, section.text.length)))
            requester.requestFocus()
        }
    }

    val text = shown.text
    val cursor = shown.selection.end.coerceIn(0, text.length)
    val lineStart = if (cursor == 0) 0 else text.lastIndexOf('\n', cursor - 1) + 1
    val lineEnd = text.indexOf('\n', cursor).let { if (it < 0) text.length else it }
    val line = text.substring(lineStart, lineEnd)
    val before = text.substring(0, lineStart).trimEnd('\n')
    val after = text.substring(lineEnd).trimStart('\n')

    val fontSize = when (display.textSize) {
        TextSize.Small -> 13.sp
        TextSize.Medium -> 15.sp
        TextSize.Large -> 18.sp
    }
    val style = TextStyle(fontFamily = FontFamily.Monospace, fontSize = fontSize, lineHeight = fontSize * 1.6f, color = Palette.ink)
    val rhymes = display.rhymeColors
    val transformation = remember(rhymes) {
        VisualTransformation { TransformedText(highlight(it.text, rhymes), OffsetMapping.Identity) }
    }

    fun change(next: TextFieldValue) {
        val start = shown.selection.min.coerceIn(0, shown.text.length)
        val head = shown.text.substring(0, start)
        val tail = shown.text.substring(shown.selection.max.coerceIn(start, shown.text.length))
        if (next.text.length - head.length - tail.length >= 12 && next.text.startsWith(head) && next.text.endsWith(tail)) {
            val pasted = next.text.substring(head.length, next.text.length - tail.length)
            if ('\n' in pasted && looksLikeSong(pasted)) {
                value = next
                tapped = null
                typing = false
                onPaste(head, pasted, tail)
                return
            }
        }
        val textChanged = next.text != shown.text
        val moved = next.selection != shown.selection
        value = next
        onCursor(next.selection.end)
        if (textChanged) {
            typing = true
            tapped = null
            typeMenu = false
            onText(next.text)
        } else if (moved) {
            typing = false
            val at = next.selection.end
            val start = if (at == 0) 0 else next.text.lastIndexOf('\n', at - 1) + 1
            val current = next.text.substring(start).substringBefore('\n')
            tapped = if (!next.selection.collapsed) null
            else chordTokens(current).firstOrNull { at - start in it.first.start..it.first.end }?.second
            variant = 0
        }
    }

    Row(Modifier.fillMaxWidth()) {
        // Syllable counts, beside each lyric line.
        Box(Modifier.width(30.dp)) {
            val result = layout
            if (display.syllableCounts && result != null) {
                var offset = 0
                text.split('\n').forEach { row ->
                    if (row.isNotBlank() && (!isChordLine(row) || tokens(row).any { Chord.parse(it.text) == null })) {
                        val at = offset.coerceAtMost(result.layoutInput.text.length)
                        val top = with(density) { result.getLineTop(result.getLineForOffset(at)).toDp() }
                        T(
                            "${syllables(row)}",
                            Modifier.align(Alignment.TopEnd).offset(x = (-10).dp, y = top + 3.dp),
                            size = 12.sp,
                            color = Palette.muted,
                            mono = true,
                        )
                    }
                    offset += row.length + 1
                }
            }
        }
        BoxWithConstraints(Modifier.weight(1f)) {
            val minWidth = maxWidth
            // No soft wrap, so chords stay above the syllables they belong to.
            Box(Modifier.horizontalScroll(scroll)) {
                BasicTextField(
                    value = shown,
                    onValueChange = ::change,
                    modifier = Modifier.widthIn(min = minWidth).heightIn(min = 40.dp)
                        .focusRequester(requester)
                        .onFocusChanged {
                            focused = it.isFocused
                            if (it.isFocused) onCursor(value.selection.end) else { tapped = null; typing = false }
                        },
                    textStyle = style,
                    cursorBrush = SolidColor(Palette.blue),
                    visualTransformation = transformation,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None, autoCorrectEnabled = false),
                    onTextLayout = { layout = it },
                )
            }

            val result = layout
            if (focused && result != null) {
                val rect = result.getCursorRect(cursor.coerceAtMost(result.layoutInput.text.length))
                val x = (rect.left - scroll.value).toInt()
                val below = rect.bottom.toInt() + with(density) { 4.dp.roundToPx() }
                val suggestions = if (typing && shown.selection.collapsed) chordSuggestions(line, cursor - lineStart) else null
                val chord = tapped

                if (suggestions != null) {
                    val (token, options) = suggestions
                    Floating(IntOffset(x, below)) {
                        Column(Modifier.width(96.dp)) {
                            options.forEachIndexed { i, option ->
                                Box(
                                    Modifier.fillMaxWidth().background(if (i == 0) Palette.blue else Color.White)
                                        .clickable {
                                            val next = text.replaceRange(lineStart + token.start, lineStart + token.end, option)
                                            change(TextFieldValue(next, TextRange(lineStart + token.start + option.length)))
                                            typing = false
                                        }.padding(horizontal = 10.dp, vertical = 7.dp),
                                ) { T(option, size = 13.sp, mono = true, color = if (i == 0) Color.White else Palette.ink) }
                            }
                        }
                    }
                } else if (chord != null) {
                    Floating(IntOffset(x, below)) {
                        val piano = song.instrument == Instrument.Piano
                        val count = if (piano) 1 else voicings(chord, song.instrument, song.tuning).size
                        Column(Modifier.width(180.dp).padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            T(chord.symbol, color = Palette.blue, weight = FontWeight.Bold, size = 14.sp)
                            Spacer(Modifier.height(8.dp))
                            ChordDiagram(chord, song.instrument, song.tuning, if (piano) 160.dp else 90.dp, variant)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (count > 1) {
                                    IconButton(Glyph.Left) { variant = (variant - 1).mod(count) }
                                    T("${variant + 1} of $count", size = 12.sp, color = Palette.muted)
                                    IconButton(Glyph.Right) { variant = (variant + 1).mod(count) }
                                }
                                IconButton(Glyph.Play, Palette.blue) {
                                    app.platform.audio.play(chordSound(chord, song.capo), loop = false, volume = 1f)
                                }
                            }
                        }
                    }
                }

                if (line.isBlank()) {
                    val top = rect.top.toInt() - with(density) { 6.dp.roundToPx() }
                    Popup(Alignment.TopEnd, IntOffset(0, top), null, PopupProperties(focusable = false)) {
                        Column(horizontalAlignment = Alignment.End) {
                            Card {
                                Row {
                                    Box(Modifier.clickable { typeMenu = !typeMenu }.padding(10.dp)) { T("Section", size = 12.sp) }
                                    Box(Modifier.clickable { onSplit(before, after, null) }.padding(10.dp)) { T("Tab block", size = 12.sp) }
                                }
                            }
                            if (typeMenu) {
                                Card {
                                    Column(Modifier.width(150.dp).padding(4.dp)) {
                                        SECTION_TYPES.forEach { type ->
                                            MenuItem(type) { typeMenu = false; onSplit(before, after, type) }
                                        }
                                        MenuItem("Custom…") { typeMenu = false; onCustom(before, after) }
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

@Composable
private fun Card(content: @Composable () -> Unit) {
    val shape = RoundedCornerShape(8.dp)
    Box(
        Modifier.padding(4.dp).shadow(6.dp, shape).clip(shape).background(Color.White).border(1.dp, Palette.line, shape),
    ) { content() }
}

/** A card at [offset] from the text's top-left that leaves the keyboard open. */
@Composable
private fun Floating(offset: IntOffset, content: @Composable () -> Unit) {
    Popup(Alignment.TopStart, offset, null, PopupProperties(focusable = false)) { Card(content) }
}
