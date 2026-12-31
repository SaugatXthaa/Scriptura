package com.scriptura.metropulse.ui

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale

/* Scriptura app icons — hand-drawn 24×24 vector paths matching the web app's
 * Lucide-style inline SVGs (home, book-open, music, users, guitar …).
 * Stroke-based so they tint cleanly in both themes.
 * Path strokes run through [pathBlock]; direct draws (circles, rects) go
 * through [block] so each runs on the right receiver. */

private fun scStroke(w: Float = 1.8f, cap: StrokeCap = StrokeCap.Round) =
    Stroke(width = w, cap = cap, join = StrokeJoin.Round)

@Composable
private fun scDraw(modifier: Modifier, tint: Color, pathBlock: Path.() -> Unit = {}, block: DrawScope.() -> Unit = {}) {
    Canvas(modifier) {
        scale(size.width / 24f, size.height / 24f, Offset.Zero) {
            if (pathBlock != {}) {
                drawPath(Path().apply(pathBlock), tint, style = scStroke())
            }
            block()
        }
    }
}

/* NOTE(icons v1.67.0): the section icons below now draw the shapes from the
 * user-supplied SVG set (SvIcons.kt) instead of the old hand-drawn paths.
 * Tint stays a parameter, so every logo still renders black in the light
 * theme and white in the dark theme. The MetroPulse metronome keeps its own
 * icon set (Icons.kt) completely untouched, as requested. */
@Composable fun ScHomeIcon(m: Modifier, c: Color) = SvHomeIcon(m, c)

@Composable fun ScBibleIcon(m: Modifier, c: Color) = SvBookIcon(m, c)

@Composable fun ScSongsIcon(m: Modifier, c: Color) = SvSongsIcon(m, c)

@Composable fun ScFriendsIcon(m: Modifier, c: Color) = scDraw(m, c, {
    moveTo(2.8f, 20f)
    cubicTo(2.8f, 15.8f, 5.4f, 13.6f, 9f, 13.6f)
    cubicTo(12.6f, 13.6f, 15.2f, 15.8f, 15.2f, 20f)
}, {
    drawCircle(c, 3.4f, Offset(9f, 7.6f), style = scStroke())
    // second person
    drawArc(
        c, 180f, 180f, false,
        topLeft = Offset(16f, 4.4f), size = Size(6f, 7.6f),
        style = scStroke(),
    )
    drawPath(
        Path().apply {
            moveTo(17.4f, 14.2f)
            cubicTo(19.8f, 15f, 21.2f, 16.9f, 21.2f, 20f)
        }, c, style = scStroke(),
    )
})

@Composable fun ScGuitarIcon(m: Modifier, c: Color) = SvGuitarIcon(m, c)

@Composable fun ScBookmarkIcon(m: Modifier, c: Color) = SvBookmarkIcon(m, c)

@Composable fun ScCopyIcon(m: Modifier, c: Color) = SvCopyIcon(m, c)

@Composable fun ScShareIcon(m: Modifier, c: Color) = SvShareIcon(m, c)

@Composable fun ScCrossRefIcon(m: Modifier, c: Color) = SvDualVerseIcon(m, c)

@Composable fun ScNoteIcon(m: Modifier, c: Color) = SvNotesIcon(m, c)

@Composable fun ScHighlightIcon(m: Modifier, c: Color) = scDraw(m, c, {
    moveTo(14.5f, 3.5f); lineTo(20.5f, 9.5f); lineTo(9f, 21f); lineTo(3f, 21f); lineTo(3f, 15f); close()
    moveTo(12f, 6f); lineTo(18f, 12f)
})

@Composable fun ScPlayIcon(m: Modifier, c: Color) {
    Canvas(m) {
        scale(size.width / 24f, size.height / 24f, Offset.Zero) {
            drawPath(Path().apply {
                moveTo(7f, 4.5f); lineTo(20f, 12f); lineTo(7f, 19.5f); close()
            }, c)
        }
    }
}

@Composable fun ScPauseIcon(m: Modifier, c: Color) {
    Canvas(m) {
        scale(size.width / 24f, size.height / 24f, Offset.Zero) {
            drawRoundRect(c, topLeft = Offset(6f, 4.5f), size = Size(4.2f, 15f), cornerRadius = CornerRadius(1.2f))
            drawRoundRect(c, topLeft = Offset(13.8f, 4.5f), size = Size(4.2f, 15f), cornerRadius = CornerRadius(1.2f))
        }
    }
}

@Composable fun ScChevronRight(m: Modifier, c: Color) = scDraw(m, c, {
    moveTo(9f, 5f); lineTo(16f, 12f); lineTo(9f, 19f)
})

@Composable fun ScChevronDown(m: Modifier, c: Color) = scDraw(m, c, {
    moveTo(5f, 9f); lineTo(12f, 16f); lineTo(19f, 9f)
})

@Composable fun ScArrowLeft(m: Modifier, c: Color) = SvBackIcon(m, c)

@Composable fun ScSearchIcon(m: Modifier, c: Color) = scDraw(m, c, {
    moveTo(15.8f, 15.8f); lineTo(21f, 21f)
}, {
    drawCircle(c, 7f, Offset(10.5f, 10.5f), style = scStroke())
})

@Composable fun ScMenuIcon(m: Modifier, c: Color) = scDraw(m, c, {
    moveTo(4f, 6.5f); lineTo(20f, 6.5f)
    moveTo(4f, 12f); lineTo(20f, 12f)
    moveTo(4f, 17.5f); lineTo(20f, 17.5f)
})

@Composable fun ScBellIcon(m: Modifier, c: Color) = scDraw(m, c, {
    moveTo(6f, 9.5f)
    cubicTo(6f, 5.9f, 8.7f, 3.2f, 12f, 3.2f)
    cubicTo(15.3f, 3.2f, 18f, 5.9f, 18f, 9.5f)
    lineTo(18f, 14f); lineTo(20f, 17.5f); lineTo(4f, 17.5f); lineTo(6f, 14f); close()
    moveTo(10f, 20.5f); lineTo(14f, 20.5f)
})

@Composable fun ScBellOffIcon(m: Modifier, c: Color) = scDraw(m, c, {
    moveTo(6f, 9.5f)
    cubicTo(6f, 5.9f, 8.7f, 3.2f, 12f, 3.2f)
    cubicTo(15.3f, 3.2f, 18f, 5.9f, 18f, 9.5f)
    lineTo(18f, 14f); lineTo(20f, 17.5f); lineTo(4f, 17.5f); lineTo(6f, 14f); close()
    moveTo(10f, 20.5f); lineTo(14f, 20.5f)
    moveTo(3f, 3f); lineTo(21f, 21f)
})

@Composable fun ScPlusIcon(m: Modifier, c: Color) = scDraw(m, c, {
    moveTo(12f, 5f); lineTo(12f, 19f)
    moveTo(5f, 12f); lineTo(19f, 12f)
})

@Composable fun ScCloseIcon(m: Modifier, c: Color) = scDraw(m, c, {
    moveTo(6f, 6f); lineTo(18f, 18f)
    moveTo(18f, 6f); lineTo(6f, 18f)
})

@Composable fun ScCheckIcon(m: Modifier, c: Color) = scDraw(m, c, {
    moveTo(4.5f, 12.5f); lineTo(9.5f, 17.5f); lineTo(19.5f, 6.5f)
})

@Composable fun ScClockIcon(m: Modifier, c: Color) = scDraw(m, c, {
    moveTo(12f, 7f); lineTo(12f, 12f); lineTo(15.5f, 14f)
}, {
    drawCircle(c, 8.5f, Offset(12f, 12f), style = scStroke())
})

@Composable fun ScRefreshIcon(m: Modifier, c: Color) = scDraw(m, c, {
    moveTo(20f, 5f); lineTo(20f, 10f); lineTo(15f, 10f)
    moveTo(19.4f, 10f)
    cubicTo(18.5f, 7f, 15.6f, 4.8f, 12f, 4.8f)
    cubicTo(7.9f, 4.8f, 4.5f, 8f, 4.5f, 12f)
    cubicTo(4.5f, 16f, 7.9f, 19.2f, 12f, 19.2f)
    cubicTo(14.9f, 19.2f, 17.4f, 17.6f, 18.6f, 15.3f)
})

@Composable fun ScTrendingIcon(m: Modifier, c: Color) = scDraw(m, c, {
    moveTo(3f, 17f); lineTo(9f, 11f); lineTo(13f, 15f); lineTo(21f, 7f)
    moveTo(15f, 7f); lineTo(21f, 7f); lineTo(21f, 13f)
})

@Composable fun ScChartIcon(m: Modifier, c: Color) = scDraw(m, c, {
    moveTo(4f, 20f); lineTo(4f, 10f)
    moveTo(10f, 20f); lineTo(10f, 4f)
    moveTo(16f, 20f); lineTo(16f, 13f)
    moveTo(21f, 20f); lineTo(3f, 20f)
})

@Composable fun ScHeartIcon(m: Modifier, c: Color) = scDraw(m, c, {
    moveTo(12f, 20.5f)
    cubicTo(12f, 20.5f, 3.5f, 15.5f, 3.5f, 9.5f)
    cubicTo(3.5f, 6.5f, 5.9f, 4.5f, 8.5f, 4.5f)
    cubicTo(10f, 4.5f, 11.3f, 5.3f, 12f, 6.5f)
    cubicTo(12.7f, 5.3f, 14f, 4.5f, 15.5f, 4.5f)
    cubicTo(18.1f, 4.5f, 20.5f, 6.5f, 20.5f, 9.5f)
    cubicTo(20.5f, 15.5f, 12f, 20.5f, 12f, 20.5f)
    close()
})

@Composable fun ScSettingsIcon(m: Modifier, c: Color) = SvSettingsIcon(m, c)


@Composable fun ScMusicNoteIcon(m: Modifier, c: Color) = SvNotesIcon(m, c)

@Composable fun ScLyricsIcon(m: Modifier, c: Color) = scDraw(m, c, {
    moveTo(4f, 4.5f); lineTo(20f, 4.5f)
    moveTo(4f, 9.5f); lineTo(16f, 9.5f)
    moveTo(4f, 14.5f); lineTo(20f, 14.5f)
    moveTo(4f, 19.5f); lineTo(13f, 19.5f)
})

/* picture (verse image / share-as-image) */
@Composable fun ScImageIcon(m: Modifier, c: Color) = SvImageUploadIcon(m, c)

/* vertical three dots — the saved-note context menu affordance */
@Composable fun ScMoreIcon(m: Modifier, c: Color) = scDraw(m, c, {}, {
    val dot = 1.3f
    drawCircle(c, dot, Offset(12f, 5.5f))
    drawCircle(c, dot, Offset(12f, 12f))
    drawCircle(c, dot, Offset(12f, 18.5f))
})

/* pencil — edit note */
@Composable fun ScEditIcon(m: Modifier, c: Color) = scDraw(m, c, {
    moveTo(4f, 20f); lineTo(4.6f, 16.4f); lineTo(15.8f, 5.2f)
    cubicTo(16.6f, 4.4f, 17.9f, 4.4f, 18.7f, 5.2f)
    cubicTo(19.5f, 6f, 19.5f, 7.3f, 18.7f, 8.1f)
    lineTo(7.5f, 19.3f); close()
    moveTo(14.4f, 6.6f); lineTo(17.3f, 9.5f)
})

/* trash — delete note (reference menu: red destructive row) */
@Composable fun ScTrashIcon(m: Modifier, c: Color) = scDraw(m, c, {
    moveTo(5f, 7f); lineTo(19f, 7f)
    moveTo(9.5f, 4.5f); lineTo(14.5f, 4.5f); lineTo(15.2f, 7f); lineTo(8.8f, 7f); close()
    moveTo(6.5f, 7f); lineTo(7.5f, 20f); lineTo(16.5f, 20f); lineTo(17.5f, 7f)
    moveTo(10.2f, 10.5f); lineTo(10.2f, 16.5f)
    moveTo(13.8f, 10.5f); lineTo(13.8f, 16.5f)
})


/* speaker — the ONE Audio Bible icon: the reader top-bar control AND the
 * global mini player tile. v1.68.0 (user request): the Bible audio button
 * now draws the METRONOME's own audio speaker (Icons.kt SpeakerIcon — the
 * same glyph the MetroPulse player uses) instead of the SVG-set speaker. */
@Composable fun ScSpeakerIcon(m: Modifier, c: Color) = SpeakerIcon(m, c)

/* the Tools tab icon — wrench glyph replaced by the user's tools1 SVG */
@Composable fun ScToolsIcon(m: Modifier, c: Color) = SvToolsIcon(m, c)

/* Fretboard — the Tools tile glyph for the new Fretboard section (the
 * renamed guitar visualizer): a guitar neck seen straight on — rounded
 * outline, nut, three frets and two inlay dots. Hand-drawn in the same
 * stroke style as the other section logos so it tints BLACK in the light
 * theme and WHITE in the dark one. */
@Composable fun ScFretboardIcon(m: Modifier, c: Color) = scDraw(m, c, {
    // neck outline
    moveTo(7.2f, 2.6f); lineTo(16.8f, 2.6f); lineTo(16.8f, 21.4f); lineTo(7.2f, 21.4f); close()
    // frets
    moveTo(7.2f, 7.4f); lineTo(16.8f, 7.4f)
    moveTo(7.2f, 12f); lineTo(16.8f, 12f)
    moveTo(7.2f, 16.6f); lineTo(16.8f, 16.6f)
}, {
    // nut (thicker band under the top edge) + inlay dots
    drawLine(c, Offset(7.2f, 4.6f), Offset(16.8f, 4.6f), 2.6f, cap = StrokeCap.Butt)
    drawCircle(c, 0.95f, Offset(10.1f, 9.9f))
    drawCircle(c, 0.95f, Offset(13.9f, 14.5f))
})
