package com.scriptura.metropulse.ui

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.runtime.LaunchedEffect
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
import com.scriptura.metropulse.core.ScBackHandler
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

/* TunerTuningsPage — the per-instrument TUNING CHOOSER the instrument pill
 * now drives (v1.56 introduced it as a flat list; v1.61 restructures it
 * around the user's flow request):
 *
 *   instrument (from the ALWAYS-FIRST instruments list) → TUNING CATEGORIES
 *   → category's selection section → tuner follows the selected tuning.
 *
 *   - Stage 1 (categories): a card list of the instrument's tuning
 *     categories (Standard / Lowered / Raised / Drop / Open / … / Custom),
 *     each showing its tuning count, a note preview of its first tuning and
 *     a mint highlight when the ACTIVE tuning lives in it. The top-left
 *     button here is the CLOSE (X) the user asked for — pressing it closes
 *     the whole chooser and the tuner shows the selected tuning
 *     (user: "add and option for close on top left corner and when pressed
 *     close the choosing tuner categories and show the selected tuner
 *     categories in tuner").
 *   - Stage 2 (selection section): the chosen category's tunings with the
 *     same rows as before — tapping one applies it to the tuner immediately
 *     (✓ marks it); the top-left back arrow returns to the categories list.
 *   - Searching (either stage) lists ALL matching tunings across categories,
 *     so search keeps working exactly like before.
 *
 * Everything visual follows the existing full-page picker's design language
 * (same sheet palette, same section headers, same pill chips) — no new
 * theme, no changed fonts. The transpose stepper stays available on BOTH
 * stages (it is global).
 *
 * SCROLL: the page's ScrollState is OWNED BY TunerScreen (hoisted above
 * the AnimatedVisibility that hosts this page, one per instrument) so the
 * state object never leaves composition. The chooser now ALWAYS opens on
 * the categories list at the top — every stage change and every reopen
 * resets the scroll (a freshly chosen category starts at its first
 * tuning), which is the natural behaviour for the new
 * instruments → categories → selection flow.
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
    onClose: () -> Unit,
) {
    val tc = tunerColors(scColors().isDark)
    var query by remember { mutableStateOf("") }
    // the chooser's stage: null = TUNING CATEGORIES list (stage 1), a
    // non-null category = that category's SELECTION SECTION (stage 2)
    var stage by remember { mutableStateOf<TuningCategory?>(null) }

    // a freshly chosen category starts at its first tuning (the hoisted
    // ScrollState can carry the previous stage's offset into the new one)
    LaunchedEffect(stage) { scroll.scrollTo(0) }

    // system back inside the SELECTION SECTION walks one step up to the
    // categories list; on stage 1 this handler is disabled and TunerScreen's
    // own handler walks the chooser back to the instruments list
    ScBackHandler(enabled = stage != null) { stage = null }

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
        // ── header: X (close) on the categories stage, back arrow on the
        //    selection stage + instrument name ──
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val s = stage
            Box(
                Modifier.size(36.dp).clickable { if (s == null) onClose() else stage = null },
                contentAlignment = Alignment.Center,
            ) {
                if (s == null) {
                    // CLOSE — dismisses the whole tuner-categories chooser
                    // straight onto the tuner (user request)
                    ScCloseIcon(Modifier.size(20.dp), tc.sheetSub)
                } else {
                    ScArrowLeft(Modifier.size(20.dp), tc.sheetSub) // v1.67.0: user back-arrow SVG
                }
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    instrument(instKey).name.replace("-string", " strings"),
                    style = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.Bold, color = tc.sheetText),
                )
                Text(
                    if (s == null) ne("Tuning categories", "ट्यूनिङ श्रेणीहरू")
                    else ne("Tunings", "ट्यूनिङहरू") + " · " + s.key,
                    style = TextStyle(fontSize = 11.sp, color = tc.sheetSub),
                )
            }
            // X (right) — inside the choosing options: closes the WHOLE
            // tuner-choosing tab straight onto the tuner from ANY stage,
            // including the per-category selection section (user request)
            Box(Modifier.size(36.dp).clickable { onClose() }, contentAlignment = Alignment.Center) {
                ScCloseIcon(Modifier.size(20.dp), tc.sheetSub)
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

        // ── the scrollable body (hoisted ScrollState → exact restore) ──
        // stage 1 with an empty search shows the TUNING CATEGORIES cards;
        // anything else (a chosen category, or any search text) shows the
        // tunings list — a search lists matches across ALL categories so
        // search keeps its old reach
        val s = stage
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll)
                .navigationBarsPadding()
                .padding(start = 12.dp, end = 12.dp, top = 2.dp, bottom = 84.dp),
        ) {
            if (s == null && q.isEmpty()) {
                // ── stage 1: tuning categories ──
                CATEGORY_ORDER.forEach { cat ->
                    val rows = catalog.filter { it.category == cat }
                    if (rows.isEmpty()) return@forEach
                    val first = rows.first()
                    CategoryCard(
                        name = cat.key,
                        preview = first.name + " · " + first.midi.joinToString(" ") { NoteMath.noteWithOctave(it) },
                        count = rows.size,
                        active = rows.any { it.id == activePresetId },
                        tc = tc,
                        onClick = { stage = cat },
                    )
                }
                if (customs.isNotEmpty()) {
                    CategoryCard(
                        name = TuningCategory.CUSTOM.key,
                        preview = ne("+ New custom tuning", "+ नयाँ कस्टम ट्यूनिङ"),
                        count = customs.size,
                        active = activePresetId?.startsWith(CustomTuning.ID_PREFIX) == true,
                        tc = tc,
                        onClick = { stage = TuningCategory.CUSTOM },
                    )
                }
            } else {
                // ── stage 2: the chosen category's tunings / search results ──
                CATEGORY_ORDER.forEach { cat ->
                    if (s != null && s != cat) return@forEach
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
                if ((s == null || s == TuningCategory.CUSTOM)) {
                    val shown = customs.filter { matches(it.name, it.midi.map { m -> NoteMath.noteWithOctave(m) }) }
                    if (shown.isNotEmpty() || (s == TuningCategory.CUSTOM && q.isEmpty())) {
                        SectionHeader(TuningCategory.CUSTOM.key.uppercase(), tc)
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            shown.forEach { ct ->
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
                            if (s == TuningCategory.CUSTOM && q.isEmpty()) {
                                NewCustomRow(tc, onNewCustom)
                            }
                        }
                    }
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

/* stage-1 card — one TUNING CATEGORY of the instrument (Standard, Drop,
 * Open, …). Same card language as TuningRow (same radii, borders, mint
 * active state) so the chooser reads as one surface; the trailing count
 * pill and the first tuning's note preview tell the user what's inside
 * before they tap. */
@Composable
private fun CategoryCard(
    name: String,
    preview: String,
    count: Int,
    active: Boolean,
    tc: TunerPalette,
    onClick: () -> Unit,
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
                    preview,
                    modifier = Modifier.padding(top = 3.dp),
                    style = TextStyle(fontSize = 11.sp, color = tc.sheetSub),
                )
            }
            Spacer(Modifier.width(8.dp))
            Box(
                Modifier.clip(RoundedCornerShape(50))
                    .background(if (active) tc.mint else tc.sheetHead.copy(alpha = 0.15f))
                    .padding(horizontal = 9.dp, vertical = 3.dp),
            ) {
                Text(
                    "$count",
                    style = TextStyle(fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, color = if (active) Color(0xFF0B0D0C) else tc.sheetSub),
                )
            }
        }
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
                ScArrowLeft(Modifier.size(20.dp), tc.sheetSub) // v1.67.0: user back-arrow SVG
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
