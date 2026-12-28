package com.scriptura.metropulse.ui

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.scriptura.metropulse.core.TunerPalette
import com.scriptura.metropulse.core.instrument
import com.scriptura.metropulse.core.ne
import com.scriptura.metropulse.core.prettyNote
import com.scriptura.metropulse.core.tunerColors
import com.scriptura.metropulse.tuner.CustomTuning
import com.scriptura.metropulse.tuner.NoteMath
import com.scriptura.metropulse.tuner.TuningCatalog
import com.scriptura.metropulse.tuner.TuningCategory
import kotlin.random.Random

/* TunerTuningsPage — the per-instrument TUNING LIST the instrument pill now
 * opens (user: "when user presses to guitar open the guitar tab and list the
 * tuning options and provide back option to get back do same for all
 * instruments"). Everything visual follows the existing full-page picker's
 * design language (same sheet palette, same section headers, same pill
 * chips) — no new theme, no changed fonts.
 *
 * v1.57 — the header's "Switch instrument" chip is REMOVED (user: "remove
 * this switch instrument option as well"): the back arrow now opens the
 * INSTRUMENTS LIST (the pre-v1.56 "Select instrument" page, like before),
 * so the chip was a duplicate path. The list keeps its hoisted scroll state
 * and its own back closes to the tuner.
 *
 * SCROLL PRESERVATION (user: "when user scroll downs and press back option
 * then get back to exact scrolled place without getting on top again"): the
 * page's ScrollState is OWNED BY TunerScreen (hoisted above the
 * AnimatedVisibility that hosts this page, one per instrument), so closing
 * the page with back and reopening it restores the EXACT scroll position —
 * the state object never leaves composition.
 */

private val CATEGORY_ORDER = listOf(
    TuningCategory.STANDARD, TuningCategory.LOWERED, TuningCategory.RAISED,
    TuningCategory.DROP, TuningCategory.OPEN, TuningCategory.MODAL,
    TuningCategory.SPECIAL, TuningCategory.ALTERNATE,
)

@Composable
fun TunerTuningsPage(
    instKey: String,
    activePresetId: String?,
    transpose: Int,
    customTunings: List<CustomTuning>,
    scroll: ScrollState,
    onSelectPreset: (String) -> Unit,
    onTranspose: (Int) -> Unit,
    onNewCustom: () -> Unit,
    onEditCustom: (CustomTuning) -> Unit,
    onBack: () -> Unit,
) {
    val tc = tunerColors(scColors().isDark)
    var query by remember { mutableStateOf("") }
    var category by remember { mutableStateOf<TuningCategory?>(null) }

    val catalog = TuningCatalog.forInstrument(instKey)
    val customs = customTunings.filter { it.inst == instKey }
    // the transpose stepper is limited to the ACTIVE tuning's detectable
    // window (YinConfig 25–500 Hz): a re-entrant ukulele tops out at +2, the
    // 5-string bass at −2 — beyond that a string target would be physically
    // undetectable and the gauge would move without ever locking
    val transposeRange = TuningCatalog.transposeRangeFor(
        TuningCatalog.resolve(instKey, activePresetId, customTunings).midi,
    )
    val q = query.trim().lowercase()
    val matches = { name: String, notes: List<String> ->
        q.isEmpty() || name.lowercase().contains(q) || notes.any { it.lowercase().contains(q) }
    }

    Column(Modifier.fillMaxSize().background(tc.sheetBg)) {
        // ── header: back + instrument name + switch instrument ──
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(36.dp).clickable { onBack() }, contentAlignment = Alignment.Center) {
                BackArrowIcon(Modifier.size(20.dp), tc.sheetSub)
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    instrument(instKey).name.replace("-string", " strings"),
                    style = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.Bold, color = tc.sheetText),
                )
                Text(
                    ne("Tunings", "ट्यूनिङहरू"),
                    style = TextStyle(fontSize = 11.sp, color = tc.sheetSub),
                )
            }
        }

        // ── global transpose stepper (applies to ANY active preset) ──
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 14.dp).height(44.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(tc.sheetCard.copy(alpha = 0.6f))
                .border(1.dp, tc.sheetHead.copy(alpha = 0.3f), RoundedCornerShape(14.dp))
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                ne("Transpose", "ट्रान्सपोज"),
                style = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = tc.sheetText),
            )
            Spacer(Modifier.weight(1f))
            // −
            Box(
                Modifier.size(30.dp).clip(RoundedCornerShape(50))
                    .background(if (transpose > transposeRange.first) tc.sheetHead.copy(alpha = 0.18f) else Color.Transparent)
                    .clickable(enabled = transpose > transposeRange.first) { onTranspose(transpose - 1) },
                contentAlignment = Alignment.Center,
            ) {
                Text("−", style = TextStyle(fontSize = 17.sp, fontWeight = FontWeight.Bold, color = tc.sheetText))
            }
            Box(Modifier.width(64.dp), contentAlignment = Alignment.Center) {
                Text(
                    if (transpose > 0) "+$transpose" else transpose.toString(),
                    style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Bold, color = if (transpose != 0) tc.mint else tc.sheetSub),
                )
            }
            // +
            Box(
                Modifier.size(30.dp).clip(RoundedCornerShape(50))
                    .background(if (transpose < transposeRange.last) tc.sheetHead.copy(alpha = 0.18f) else Color.Transparent)
                    .clickable(enabled = transpose < transposeRange.last) { onTranspose(transpose + 1) },
                contentAlignment = Alignment.Center,
            ) {
                Text("+", style = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Bold, color = tc.sheetText))
            }
            if (transpose != 0) {
                Spacer(Modifier.width(8.dp))
                Box(
                    Modifier.clip(RoundedCornerShape(50))
                        .background(tc.mint.copy(alpha = 0.14f))
                        .clickable { onTranspose(0) }
                        .padding(horizontal = 9.dp, vertical = 4.dp),
                ) {
                    Text(
                        ne("Reset", "रिसेट"),
                        style = TextStyle(fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, color = tc.mint),
                    )
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        // ── search ──
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 14.dp).height(40.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(tc.sheetCard.copy(alpha = 0.6f))
                .border(1.dp, tc.sheetHead.copy(alpha = 0.3f), RoundedCornerShape(12.dp))
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SearchGlyph(Modifier.size(15.dp), tc.sheetSub)
            Spacer(Modifier.width(8.dp))
            BasicTextField(
                value = query,
                onValueChange = { query = it },
                singleLine = true,
                textStyle = TextStyle(fontSize = 13.5.sp, color = tc.sheetText),
                cursorBrush = SolidColor(tc.mint),
                modifier = Modifier.weight(1f),
                decorationBox = { inner ->
                    Box {
                        if (query.isEmpty()) {
                            Text(
                                ne("Search tunings", "ट्यूनिङ खोज्नुहोस्"),
                                style = TextStyle(fontSize = 13.5.sp, color = tc.sheetSub),
                            )
                        }
                        inner()
                    }
                },
            )
        }

        // ── category chips ──
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            CategoryChip(ne("All", "सबै"), category == null, tc) { category = null }
            CATEGORY_ORDER.forEach { c ->
                if (catalog.any { it.category == c }) {
                    CategoryChip(c.key, category == c, tc) { category = if (category == c) null else c }
                }
            }
            if (customs.isNotEmpty()) {
                CategoryChip(TuningCategory.CUSTOM.key, category == TuningCategory.CUSTOM, tc) {
                    category = if (category == TuningCategory.CUSTOM) null else TuningCategory.CUSTOM
                }
            }
        }

        // ── the scrollable tuning list (hoisted ScrollState → exact restore) ──
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll)
                .navigationBarsPadding()
                .padding(start = 12.dp, end = 12.dp, top = 2.dp, bottom = 84.dp),
        ) {
            CATEGORY_ORDER.forEach { cat ->
                if (category != null && category != cat) return@forEach
                val rows = catalog.filter { it.category == cat && matches(it.name, it.midi.map { m -> NoteMath.noteWithOctave(m) }) }
                if (rows.isEmpty()) return@forEach
                SectionHeader(cat.key.uppercase(), tc)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    rows.forEach { t ->
                        TuningRow(
                            name = t.name,
                            notes = t.midi.map { NoteMath.noteWithOctave(it) },
                            active = activePresetId == t.id,
                            tc = tc,
                            onClick = { onSelectPreset(t.id) },
                        )
                    }
                }
            }
            // ── custom tunings of this instrument ──
            if ((category == null || category == TuningCategory.CUSTOM)) {
                SectionHeader(TuningCategory.CUSTOM.key.uppercase(), tc)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    customs.forEach { ct ->
                        TuningRow(
                            name = ct.name,
                            notes = ct.midi.map { NoteMath.noteWithOctave(it) },
                            active = activePresetId == CustomTuning.ID_PREFIX + ct.id,
                            tc = tc,
                            onClick = { onSelectPreset(CustomTuning.ID_PREFIX + ct.id) },
                            trailing = {
                                Box(
                                    Modifier.clip(RoundedCornerShape(50))
                                        .background(tc.sheetHead.copy(alpha = 0.15f))
                                        .clickable { onEditCustom(ct) }
                                        .padding(horizontal = 10.dp, vertical = 4.dp),
                                ) {
                                    Text(
                                        ne("Edit", "सम्पादन"),
                                        style = TextStyle(fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, color = tc.sheetSub),
                                    )
                                }
                            },
                        )
                    }
                    NewCustomRow(tc, onNewCustom)
                }
            }
        }
    }
}

@Composable
private fun SectionHeader(label: String, tc: TunerPalette) {
    Text(
        label,
        modifier = Modifier.padding(start = 4.dp, top = 10.dp, bottom = 8.dp),
        style = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.5.sp, color = tc.sheetHead),
    )
}

@Composable
private fun CategoryChip(label: String, selected: Boolean, tc: TunerPalette, onClick: () -> Unit) {
    Box(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(if (selected) tc.mint else tc.sheetHead.copy(alpha = 0.15f))
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 6.dp),
    ) {
        Text(
            label,
            style = TextStyle(
                fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
                color = if (selected) Color(0xFF0B0D0C) else tc.sheetSub,
            ),
        )
    }
}

@Composable
private fun TuningRow(
    name: String,
    notes: List<String>,
    active: Boolean,
    tc: TunerPalette,
    onClick: () -> Unit,
    trailing: (@Composable () -> Unit)? = null,
) {
    Box(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(if (active) tc.mint.copy(alpha = 0.10f) else tc.sheetCard.copy(alpha = 0.6f))
            .let { m ->
                if (active) m.border(1.5.dp, tc.mint, RoundedCornerShape(14.dp))
                else m.border(1.dp, tc.sheetHead.copy(alpha = 0.3f), RoundedCornerShape(14.dp))
            }
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        name,
                        style = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Bold, color = if (active) tc.mint else tc.sheetText),
                    )
                    if (active) {
                        Spacer(Modifier.width(6.dp))
                        CheckIcon(Modifier.size(13.dp), tc.mint)
                    }
                }
                Text(
                    notes.joinToString(" ") { prettyNote(it) },
                    modifier = Modifier.padding(top = 3.dp),
                    style = TextStyle(fontSize = 11.sp, color = tc.sheetSub),
                )
            }
            trailing?.invoke()
        }
    }
}

@Composable
private fun NewCustomRow(tc: TunerPalette, onClick: () -> Unit) {
    Box(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(tc.sheetCard.copy(alpha = 0.35f))
            .border(1.dp, tc.mint.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            ne("+  New custom tuning", "+  नयाँ कस्टम ट्यूनिङ"),
            style = TextStyle(fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = tc.mint),
        )
    }
}

/* a small magnifier glyph drawn with Canvas — avoids adding a new icon to
 * the shared icon set (nothing existing changes) */
@Composable
private fun SearchGlyph(modifier: Modifier, tint: Color) {
    androidx.compose.foundation.Canvas(modifier) {
        val s = size.minDimension
        val r = s * 0.32f
        drawCircle(color = tint, radius = r, center = androidx.compose.ui.geometry.Offset(s * 0.42f, s * 0.42f), style = androidx.compose.ui.graphics.drawscope.Stroke(width = s * 0.11f))
        drawLine(
            color = tint,
            start = androidx.compose.ui.geometry.Offset(s * 0.66f, s * 0.66f),
            end = androidx.compose.ui.geometry.Offset(s * 0.92f, s * 0.92f),
            strokeWidth = s * 0.11f,
            cap = androidx.compose.ui.graphics.StrokeCap.Round,
        )
    }
}

/* ── Custom Tuning Editor (modal) ─────────────────────────────────────────
 * Opens over the tunings page. Per-string − / + semitone edits on a BASE
 * preset; on the 12-string the two strings of each course move together (the
 * courses must stay octave/unison pairs — the peg layout and the 2-column
 * paired headstock depend on the 12-note shape). Saved tunings persist via
 * SettingsStore. */
@Composable
fun CustomTuningEditor(
    instKey: String,
    editing: CustomTuning?,
    baseMidi: List<Int>,
    onSave: (CustomTuning) -> Unit,
    onDelete: () -> Unit,
    onClose: () -> Unit,
) {
    val tc = tunerColors(scColors().isDark)
    var name by remember(editing?.id) { mutableStateOf(editing?.name ?: "") }
    var midi by remember(editing?.id) { mutableStateOf(baseMidi.toList()) }
    val paired = TuningCatalog.coursePaired(instKey)
    val stringCount = TuningCatalog.stringCount(instKey)

    Column(
        Modifier.fillMaxSize().background(tc.sheetBg)
            .navigationBarsPadding()
            .padding(horizontal = 14.dp),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(36.dp).clickable { onClose() }, contentAlignment = Alignment.Center) {
                BackArrowIcon(Modifier.size(20.dp), tc.sheetSub)
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    if (editing == null) ne("New custom tuning", "नयाँ कस्टम ट्यूनिङ") else ne("Edit custom tuning", "कस्टम ट्यूनिङ सम्पादन"),
                    style = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.Bold, color = tc.sheetText),
                )
                Text(
                    instrument(instKey).name.replace("-string", " strings"),
                    style = TextStyle(fontSize = 11.sp, color = tc.sheetSub),
                )
            }
            Box(
                Modifier.clip(RoundedCornerShape(50))
                    .background(tc.mint)
                    .clickable(enabled = midi.size == stringCount) {
                        val id = editing?.id ?: ("c" + Random.nextInt(0x7fffffff).toString(16))
                        onSave(CustomTuning(id, instKey, name.ifBlank { defaultCustomName(editing == null) }, midi.toList()))
                    }
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            ) {
                Text(
                    ne("Save", "सुरक्षित"),
                    style = TextStyle(fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0B0D0C)),
                )
            }
        }

        // name field
        Row(
            Modifier.fillMaxWidth().height(42.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(tc.sheetCard.copy(alpha = 0.6f))
                .border(1.dp, tc.sheetHead.copy(alpha = 0.3f), RoundedCornerShape(12.dp))
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicTextField(
                value = name,
                onValueChange = { name = it },
                singleLine = true,
                textStyle = TextStyle(fontSize = 14.sp, color = tc.sheetText),
                cursorBrush = SolidColor(tc.mint),
                modifier = Modifier.weight(1f),
                decorationBox = { inner ->
                    Box {
                        if (name.isEmpty()) {
                            Text(
                                ne("Tuning name", "ट्यूनिङको नाम"),
                                style = TextStyle(fontSize = 14.sp, color = tc.sheetSub),
                            )
                        }
                        inner()
                    }
                },
            )
        }

        Spacer(Modifier.height(10.dp))
        Text(
            if (paired) ne("Adjust each COURSE — both strings of the pair move together", "प्रत्येक कोर्स मिलाउनुहोस् — जोडीका दुवै स्ट्रिङ एकसाथ सर्छन्")
            else ne("Adjust each string by ± semitone", "प्रत्येक स्ट्रिङ ± सेमिटोन मिलाउनुहोस्"),
            style = TextStyle(fontSize = 11.sp, color = tc.sheetSub),
        )
        Spacer(Modifier.height(8.dp))

        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val rows = if (paired) stringCount / 2 else stringCount
            for (k in 0 until rows) {
                val i0 = if (paired) 2 * k else k
                val i1 = if (paired) 2 * k + 1 else k
                val label = if (paired) {
                    ne("Course", "कोर्स") + " ${k + 1} — ${prettyNote(NoteMath.noteWithOctave(midi[i0]))} + ${prettyNote(NoteMath.noteWithOctave(midi[i1]))}"
                } else {
                    ne("String", "स्ट्रिङ") + " ${k + 1} — " + prettyNote(NoteMath.noteWithOctave(midi[i0]))
                }
                Row(
                    Modifier.fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(tc.sheetCard.copy(alpha = 0.6f))
                        .border(1.dp, tc.sheetHead.copy(alpha = 0.3f), RoundedCornerShape(14.dp))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        label,
                        modifier = Modifier.weight(1f),
                        style = TextStyle(fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = tc.sheetText),
                    )
                    // −
                    Box(
                        Modifier.size(30.dp).clip(RoundedCornerShape(50))
                            .background(if (midi[i0] > 12) tc.sheetHead.copy(alpha = 0.18f) else Color.Transparent)
                            .clickable(enabled = midi[i0] > 12) {
                                midi = midi.toMutableList().also { list ->
                                    list[i0] = list[i0] - 1
                                    if (paired) list[i1] = list[i1] - 1
                                }
                            },
                        contentAlignment = Alignment.Center,
                    ) { Text("−", style = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.Bold, color = tc.sheetText)) }
                    Spacer(Modifier.width(8.dp))
                    // +
                    Box(
                        Modifier.size(30.dp).clip(RoundedCornerShape(50))
                            .background(if (midi[i0] < 108) tc.sheetHead.copy(alpha = 0.18f) else Color.Transparent)
                            .clickable(enabled = midi[i0] < 108) {
                                midi = midi.toMutableList().also { list ->
                                    list[i0] = list[i0] + 1
                                    if (paired) list[i1] = list[i1] + 1
                                }
                            },
                        contentAlignment = Alignment.Center,
                    ) { Text("+", style = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Bold, color = tc.sheetText)) }
                }
            }
            if (editing != null) {
                Spacer(Modifier.height(4.dp))
                Box(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFFFEF3C7).copy(alpha = 0.9f))
                        .clickable { onDelete() }
                        .padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        ne("Delete this tuning", "यो ट्यूनिङ मेटाउनुहोस्"),
                        style = TextStyle(fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = Color(0xFF92400E)),
                    )
                }
            }
            Spacer(Modifier.height(84.dp))
        }
    }
}

private fun defaultCustomName(isNew: Boolean): String =
    if (isNew) ne("My tuning", "मेरो ट्यूनिङ") else ne("Custom tuning", "कस्टम ट्यूनिङ")

/* request record the screen keeps while the editor overlay animates */
data class CustomEditorRequest(val editing: CustomTuning?, val base: List<Int>)
