package com.chordlib.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chordlib.model.Instrument

@Composable
internal fun Label(
    text: String, size: TextUnit, color: Color, modifier: Modifier = Modifier,
    weight: FontWeight = FontWeight.Normal, align: TextAlign = TextAlign.Center,
) = BasicText(text, modifier, TextStyle(color = color, fontSize = size, fontWeight = weight, textAlign = align))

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

@Composable
fun InstrumentTabs(instrument: Instrument, onInstrument: (Instrument) -> Unit) {
    val colors = LocalChordColors.current
    Row(
        Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, bottom = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Instrument.entries.forEach {
            val on = it == instrument
            Pill(
                it.label,
                background = if (on) colors.accent else colors.pill,
                color = if (on) colors.onAccent else colors.dim,
                onClick = { onInstrument(it) },
                modifier = Modifier.weight(1f),
                weight = if (on) FontWeight.SemiBold else FontWeight.Normal,
                horizontal = 0,
            )
        }
    }
}
