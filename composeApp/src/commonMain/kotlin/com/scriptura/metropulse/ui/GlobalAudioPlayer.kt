package com.scriptura.metropulse.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.scriptura.metropulse.audio.AudioBible
import com.scriptura.metropulse.bible.translation

/* ── Global Audio Bible mini player ───────────────────────────────────────
 * Floating glass bar above the tab bar (reference IMG_6355): the audio
 * book is playable and CONTROLS live here everywhere — Home, Songs, Notes,
 * Settings — while it keeps playing across tab changes. NOT shown on the
 * Guitar tab (its mic does the tuning; App.kt pauses playback there).
 * The progress line is fully SLIDEABLE/SEEKABLE (drag or tap) — recorded
 * chapters seek in time, device-voice chapters jump segment. */

@Composable
fun AudioBibleMiniBar(
    onOpenChapter: (String, Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val dark = scColors().isDark
    // while the thumb is being dragged the bar follows the finger, not the
    // playback state; null = not dragging
    var dragFrac by remember { mutableStateOf<Float?>(null) }

    Box(
        modifier
            .clip(RoundedCornerShape(18.dp))
            .background(glassFillBrush(dark))
            .border(1.dp, glassRimBrush(dark), RoundedCornerShape(18.dp)),
    ) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                // title block — tapping opens the chapter that is playing
                Row(
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onOpenChapter(AudioBible.bookId, AudioBible.chapter) },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(scColors().primary.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        ScSpeakerIcon(Modifier.size(17.dp), scColors().accent)
                    }
                    Spacer(Modifier.width(9.dp))
                    Column {
                        Text(
                            "Audio Bible — ${AudioBible.bookName} ${AudioBible.chapter}",
                            fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold,
                            color = scColors().foreground, maxLines = 1,
                        )
                        Text(
                            when {
                                AudioBible.downloading ->
                                    "${translation(AudioBible.transId).name} · Loading… ${(AudioBible.downloadProgress * 100).toInt()}%"
                                AudioBible.voice ->
                                    "${translation(AudioBible.transId).name} · Offline voice"
                                else ->
                                    "${translation(AudioBible.transId).name} · Recorded audio"
                            },
                            fontSize = 10.sp, color = scColors().mutedFg, maxLines = 1,
                        )
                    }
                }
                Spacer(Modifier.width(6.dp))
                // speed cycle pill (0.75x … 2x)
                Box(
                    Modifier
                        .clip(RoundedCornerShape(50))
                        .background(scColors().muted.copy(alpha = 0.55f))
                        .clickable { AudioBible.cycleSpeed() }
                        .padding(horizontal = 8.dp, vertical = 5.dp),
                ) {
                    Text(
                        speedLabel(AudioBible.speed),
                        fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold,
                        color = scColors().foreground,
                    )
                }
                Spacer(Modifier.width(7.dp))
                // play / pause
                Box(
                    Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(scColors().primary)
                        .clickable { if (AudioBible.playing) AudioBible.pause() else AudioBible.resume() },
                    contentAlignment = Alignment.Center,
                ) {
                    if (AudioBible.playing) {
                        ScPauseIcon(Modifier.size(14.dp), scColors().primaryFg)
                    } else {
                        ScPlayIcon(Modifier.size(14.dp), scColors().primaryFg)
                    }
                }
                Spacer(Modifier.width(7.dp))
                // close / unload
                Box(
                    Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .clickable { AudioBible.stop() },
                    contentAlignment = Alignment.Center,
                ) {
                    ScCloseIcon(Modifier.size(14.dp), scColors().mutedFg)
                }
            }

            Spacer(Modifier.height(7.dp))

            // slideable / seekable progress line — tap or drag anywhere
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (AudioBible.voice) "${AudioBible.voiceSeg + 1}/${AudioBible.segCount.coerceAtLeast(1)}" else fmtTime(AudioBible.pos),
                    fontSize = 10.sp, color = scColors().mutedFg,
                    textAlign = TextAlign.End, modifier = Modifier.width(40.dp),
                )
                Spacer(Modifier.width(8.dp))

                val stateFrac = if (AudioBible.voice) {
                    if (AudioBible.segCount > 0) (AudioBible.voiceSeg + 1f) / AudioBible.segCount else 0f
                } else if (AudioBible.dur > 0) AudioBible.pos / AudioBible.dur else 0f
                val frac = dragFrac ?: stateFrac

                Box(
                    Modifier
                        .weight(1f)
                        .height(22.dp)
                        .pointerInput(Unit) {
                            detectTapGestures { offset ->
                                AudioBible.seekToFraction(
                                    (offset.x / size.width.toDouble()).toFloat(),
                                )
                            }
                        }
                        .pointerInput(Unit) {
                            detectHorizontalDragGestures(
                                onDragStart = { offset ->
                                    dragFrac = (offset.x / size.width.toDouble())
                                        .toFloat().coerceIn(0f, 1f)
                                },
                                onHorizontalDrag = { change, _ ->
                                    dragFrac = (change.position.x / size.width.toDouble())
                                        .toFloat().coerceIn(0f, 1f)
                                    change.consume()
                                },
                                onDragEnd = {
                                    dragFrac?.let { AudioBible.seekToFraction(it) }
                                    dragFrac = null
                                },
                                onDragCancel = { dragFrac = null },
                            )
                        },
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(5.dp)
                            .align(Alignment.Center)
                            .clip(RoundedCornerShape(50))
                            .background(scColors().border),
                    )
                    Box(
                        Modifier
                            .fillMaxWidth(frac.coerceIn(0f, 1f))
                            .height(5.dp)
                            .align(Alignment.Center)
                            .clip(RoundedCornerShape(50))
                            .background(scColors().accent),
                    )
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    if (AudioBible.voice) "voice" else fmtTime(if (AudioBible.dur > 0) AudioBible.dur else 0f),
                    fontSize = 10.sp, color = scColors().mutedFg,
                    modifier = Modifier.width(40.dp),
                )
            }
        }
    }
}

/* "1.0" → "1x", "0.75" → "0.75x" */
private fun speedLabel(rate: Float): String {
    val s = rate.toString()
    return if (s.endsWith(".0")) s.dropLast(2) + "x" else s + "x"
}

/* "1:23" / "12:05" — shared by the mini bar */
internal fun fmtTime(sec: Float): String {
    val s = sec.toInt().coerceAtLeast(0)
    return "${s / 60}:${(s % 60).toString().padStart(2, '0')}"
}
