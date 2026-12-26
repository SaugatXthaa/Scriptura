package com.chordlib.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chordlib.model.Instrument

@Composable
internal fun Label(
    text: String, size: TextUnit, color: Color, modifier: Modifier = Modifier,
    weight: FontWeight = FontWeight.Normal, align: TextAlign = TextAlign.Center,
    maxLines: Int = Int.MAX_VALUE,
) = BasicText(
    text, modifier,
    TextStyle(color = color, fontSize = size, fontWeight = weight, textAlign = align),
    maxLines = maxLines,
)

/** Rounded text button with a fixed height. */
@Composable
internal fun Pill(
    text: String, background: Color, color: Color, onClick: () -> Unit,
    modifier: Modifier = Modifier, weight: FontWeight = FontWeight.Normal, horizontal: Int = 14, height: Int = 34,
) = Box(
    modifier.height(height.dp).clip(RoundedCornerShape((height / 2).dp)).background(background)
        .clickable(role = Role.Button, onClick = onClick).padding(horizontal = horizontal.dp),
    contentAlignment = Alignment.Center,
) { Label(text, 15.sp, color, weight = weight) }

/** Borderless tappable glyph. */
@Composable
internal fun GlyphButton(
    text: String, description: String, size: TextUnit, color: Color, onClick: () -> Unit,
    modifier: Modifier = Modifier, alignment: Alignment = Alignment.Center,
) = Box(
    modifier.clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = description },
    contentAlignment = alignment,
) { Label(text, size, color) }

/** Clear, always-visible header pill (user: "use a clear and visible text
 *  for vertical/side way and also for LH/RH in top left corner"): the
 *  handedness and diagram-orientation controls read as real buttons now —
 *  full words, foreground colour, pill background + border — instead of the
 *  old dim "RH"/"↕ Vertical" shorthand that merged into the title. */
@Composable
internal fun HeaderChip(text: String, description: String, width: Dp, onClick: () -> Unit) {
    val colors = LocalChordColors.current
    Box(
        Modifier.width(width).height(36.dp).clip(RoundedCornerShape(18.dp))
            .background(colors.pill)
            .border(1.dp, colors.line, RoundedCornerShape(18.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) { Label(text, 13.sp, colors.foreground, weight = FontWeight.SemiBold) }
}

/* The library's top tab row (user: "move this progression in top after piano
 * same sliding like chords notes"). In the CHORDS view the four instruments
 * are followed by Progressions; the PROGRESSION view shows the instruments
 * ONLY — no Progressions tab inside its own section (user request) — and the
 * chip of the CURRENT instrument is the selected one, so opening progressions
 * with the guitar picked highlights Guitar here too ("when user presses the
 * guitar then select the guitar in tab also").
 *
 * Two layouts:
 *  - default (Chords view): the sliding strip — drag to slide, tap to pick,
 *    the active tab is centred (five items don't fit one row);
 *  - fitWidth = true (Progressions view, user request + reference image):
 *    the four instrument chips sit EVENLY across the full width, all always
 *    visible — same slot positions every time, NO sliding, NO centring.
 *    Taps pick directly; accessibility selected-state preserved. */
@Composable
internal fun LibraryTabs(
    instrument: Instrument,
    showProgressions: Boolean,
    fitWidth: Boolean = false,
    onPick: (Int) -> Unit,
) {
    val colors = LocalChordColors.current
    val items = remember(showProgressions) {
        if (showProgressions) Instrument.entries.map { it.label } + "Progressions"
        else Instrument.entries.map { it.label }
    }
    val active = Instrument.entries.indexOf(instrument)
    if (!fitWidth) {
        ChordStrip(items, active, onPick, "Instrument", 48) { i ->
            val on = i == active
            Box(
                Modifier.padding(horizontal = 2.dp).height(40.dp).clip(RoundedCornerShape(20.dp))
                    .background(if (on) colors.accent else colors.pill)
                    .padding(horizontal = 18.dp),
                contentAlignment = Alignment.Center,
            ) {
                Label(
                    items[i], 15.sp, if (on) colors.onAccent else colors.dim,
                    weight = if (on) FontWeight.SemiBold else FontWeight.Normal,
                )
            }
        }
    } else {
        /* Same 48 dp row rhythm as the strip, chips evenly sharing the row
         * width minus the 14 dp side padding the section's other rows use.
         * Labels cap at one line — "Ukulele" at 14 sp fits the smallest
         * supported phone width without ever reflowing to two lines. */
        Row(
            Modifier.fillMaxWidth().height(48.dp)
                .padding(start = 14.dp, end = 14.dp, top = 4.dp, bottom = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            items.forEachIndexed { i, label ->
                val on = i == active
                Box(
                    Modifier.weight(1f).height(40.dp).clip(RoundedCornerShape(20.dp))
                        .background(if (on) colors.accent else colors.pill)
                        .clickable(role = Role.Button) { onPick(i) }
                        .semantics(mergeDescendants = true) {
                            selected = on
                            contentDescription = label
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Label(
                        label, 14.sp, if (on) colors.onAccent else colors.dim,
                        weight = if (on) FontWeight.SemiBold else FontWeight.Normal,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}
