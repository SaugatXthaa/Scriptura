package com.scriptura.metropulse.tuner

/* TuningCatalog — the categorized tuning library for ALL instruments the
 * tuner supports (6/7/12-string guitar, 4/5-string bass, ukulele) across the
 * categories Standard, Lowered, Raised, Drop, Open, Modal, Special,
 * Alternate and Custom (user-created).
 *
 * CONTRACT (tuner DSP spec):
 *   - every target note is stored strictly as a MIDI INTEGER; the active
 *     preset's frequency is computed dynamically as
 *         referenceA4 * 2^((midi - 69) / 12)      (NoteMath.midiToFreq)
 *     so calibration and the global transposition compose without any
 *     re-parsing of note names;
 *   - lists are ordered lowest/thickest string first — EXCEPT the ukulele,
 *     whose physical string order is kept (the re-entrant High-G
 *     G4 C4 E4 A4 list is NOT ascending by pitch, by design);
 *   - the 12-string guitar lists 12 notes in the app's course order
 *     (octave pairs on courses 1–4, unison pairs on courses 5–6) —
 *     EXACTLY the strings the peg layout and headstock artwork already
 *     render, so the existing 2-column paired head layout is untouched.
 *
 * The STANDARD entry of every instrument renders note-for-note the same
 * string labels the tuner has always shown (verified by unit tests against
 * the legacy TUNING_FAMILIES tables), so selecting Standard reproduces the
 * previous behaviour bit-for-bit.
 */

enum class TuningCategory(val key: String) {
    STANDARD("Standard"),
    LOWERED("Lowered"),
    RAISED("Raised"),
    DROP("Drop"),
    OPEN("Open"),
    MODAL("Modal"),
    SPECIAL("Special"),
    ALTERNATE("Alternate"),
    CUSTOM("Custom"),
}

/** One catalog tuning: MIDI integers, lowest/thickest string first. */
data class CatalogTuning(
    val id: String,
    val name: String,
    val category: TuningCategory,
    /** instrument key — the app's headstock keys ("guitar6", "bass5", …) */
    val inst: String,
    /** open-string MIDI notes, string order (see the file header) */
    val midi: List<Int>,
)

object TuningCatalog {

    // ── Guitar 6-string ─────────────────────────────────────────────────────
    private val G6 = listOf(
        // Standard
        CatalogTuning("g6_std", "Standard", TuningCategory.STANDARD, "guitar6",
            listOf(40, 45, 50, 55, 59, 64)),                       // E2 A2 D3 G3 B3 E4
        // Lowered
        CatalogTuning("g6_eb", "Half-step down", TuningCategory.LOWERED, "guitar6",
            listOf(39, 44, 49, 54, 58, 63)),                       // D#2 G#2 C#3 F#3 A#3 D#4
        CatalogTuning("g6_d", "Full-step down", TuningCategory.LOWERED, "guitar6",
            listOf(38, 43, 48, 53, 57, 62)),                       // D2 G2 C3 F3 A3 D4
        CatalogTuning("g6_csharp", "One-and-a-half down", TuningCategory.LOWERED, "guitar6",
            listOf(37, 42, 47, 52, 56, 61)),                       // C#2 F#2 B2 E3 G#3 C#4
        CatalogTuning("g6_c", "Two-step down", TuningCategory.LOWERED, "guitar6",
            listOf(36, 41, 46, 51, 55, 60)),                       // C2 F2 A#2 D#3 G3 C4
        // Raised
        CatalogTuning("g6_f", "Half-step up", TuningCategory.RAISED, "guitar6",
            listOf(41, 46, 51, 56, 60, 65)),                       // F2 A#2 D#3 G#3 C4 F4
        CatalogTuning("g6_fsharp", "Full-step up", TuningCategory.RAISED, "guitar6",
            listOf(42, 47, 52, 57, 61, 66)),                       // F#2 B2 E3 A3 C#4 F#4
        // Drop
        CatalogTuning("g6_drop_d", "Drop D", TuningCategory.DROP, "guitar6",
            listOf(38, 45, 50, 55, 59, 64)),                       // D2 A2 D3 G3 B3 E4
        CatalogTuning("g6_drop_csharp", "Drop C#", TuningCategory.DROP, "guitar6",
            listOf(37, 44, 49, 54, 58, 63)),                       // C#2 G#2 C#3 F#3 A#3 D#4
        CatalogTuning("g6_drop_c", "Drop C", TuningCategory.DROP, "guitar6",
            listOf(36, 43, 48, 53, 57, 62)),                       // C2 G2 C3 F3 A3 D4
        CatalogTuning("g6_drop_b", "Drop B", TuningCategory.DROP, "guitar6",
            listOf(35, 42, 47, 52, 56, 61)),                       // B1 F#2 B2 E3 G#3 C#4
        CatalogTuning("g6_drop_bb", "Drop A#", TuningCategory.DROP, "guitar6",
            listOf(34, 41, 46, 51, 55, 60)),                       // A#1 F2 A#2 D#3 G3 C4
        CatalogTuning("g6_drop_a", "Drop A", TuningCategory.DROP, "guitar6",
            listOf(33, 40, 45, 50, 54, 59)),                       // A1 E2 A2 D3 F#3 B3
        CatalogTuning("g6_drop_gsharp", "Drop G#", TuningCategory.DROP, "guitar6",
            listOf(32, 39, 44, 49, 53, 58)),                       // G#1 D#2 G#2 C#3 F3 A#3
        CatalogTuning("g6_drop_g", "Drop G", TuningCategory.DROP, "guitar6",
            listOf(31, 38, 43, 48, 52, 57)),                       // G1 D2 G2 C3 E3 A3
        CatalogTuning("g6_drop_fsharp", "Drop F#", TuningCategory.DROP, "guitar6",
            listOf(30, 37, 42, 47, 51, 56)),                       // F#1 C#2 F#2 B2 D#3 G#3
        // Open — major
        CatalogTuning("g6_open_d", "Open D", TuningCategory.OPEN, "guitar6",
            listOf(38, 45, 50, 54, 57, 62)),                       // D2 A2 D3 F#3 A3 D4
        CatalogTuning("g6_open_e", "Open E", TuningCategory.OPEN, "guitar6",
            listOf(40, 47, 52, 56, 59, 64)),                       // E2 B2 E3 G#3 B3 E4
        CatalogTuning("g6_open_g", "Open G", TuningCategory.OPEN, "guitar6",
            listOf(38, 43, 50, 55, 59, 62)),                       // D2 G2 D3 G3 B3 D4
        CatalogTuning("g6_open_a", "Open A", TuningCategory.OPEN, "guitar6",
            listOf(45, 52, 57, 61, 64, 69)),                       // A2 E3 A3 C#4 E4 A4
        CatalogTuning("g6_open_c", "Open C", TuningCategory.OPEN, "guitar6",
            listOf(36, 43, 48, 52, 55, 60)),                       // C2 G2 C3 E3 G3 C4
        // Open — minor
        CatalogTuning("g6_open_dm", "Open D minor", TuningCategory.OPEN, "guitar6",
            listOf(38, 45, 50, 53, 57, 62)),                       // D2 A2 D3 F3 A3 D4
        CatalogTuning("g6_open_em", "Open E minor", TuningCategory.OPEN, "guitar6",
            listOf(40, 47, 52, 55, 59, 64)),                       // E2 B2 E3 G3 B3 E4
        CatalogTuning("g6_open_gm", "Open G minor", TuningCategory.OPEN, "guitar6",
            listOf(38, 43, 50, 55, 58, 62)),                       // D2 G2 D3 G3 A#3 D4
        // Open — suspended
        CatalogTuning("g6_open_dsus2", "Open Dsus2", TuningCategory.OPEN, "guitar6",
            listOf(38, 45, 50, 52, 57, 62)),                       // D2 A2 D3 E3 A3 D4
        CatalogTuning("g6_open_gsus2", "Open Gsus2", TuningCategory.OPEN, "guitar6",
            listOf(38, 43, 50, 55, 57, 62)),                       // D2 G2 D3 G3 A3 D4
        CatalogTuning("g6_open_csus2", "Open Csus2", TuningCategory.OPEN, "guitar6",
            listOf(36, 43, 48, 50, 55, 60)),                       // C2 G2 C3 D3 G3 C4
        // Modal / Celtic
        CatalogTuning("g6_dadgad", "DADGAD", TuningCategory.MODAL, "guitar6",
            listOf(38, 45, 50, 55, 57, 62)),                       // D2 A2 D3 G3 A3 D4
        CatalogTuning("g6_dd_drop_d", "Double Drop D", TuningCategory.MODAL, "guitar6",
            listOf(38, 45, 50, 55, 59, 62)),                       // D2 A2 D3 G3 B3 D4
        CatalogTuning("g6_modal_g", "Modal G", TuningCategory.MODAL, "guitar6",
            listOf(38, 43, 50, 55, 60, 62)),                       // D2 G2 D3 G3 C4 D4
        CatalogTuning("g6_modal_c", "Modal C", TuningCategory.MODAL, "guitar6",
            listOf(36, 43, 48, 55, 60, 62)),                       // C2 G2 C3 G3 C4 D4
        // Special / symmetrical
        CatalogTuning("g6_fourths", "All fourths", TuningCategory.SPECIAL, "guitar6",
            listOf(40, 45, 50, 55, 60, 65)),                       // E2 A2 D3 G3 C4 F4
        CatalogTuning("g6_fifths", "All fifths", TuningCategory.SPECIAL, "guitar6",
            listOf(36, 43, 50, 57, 64, 71)),                       // C2 G2 D3 A3 E4 B4
        CatalogTuning("g6_min_thirds", "Minor thirds", TuningCategory.SPECIAL, "guitar6",
            listOf(40, 43, 47, 50, 53, 57)),                       // E2 G2 B2 D3 F3 A3
    )

    // ── Guitar 7-string ─────────────────────────────────────────────────────
    private val G7 = listOf(
        CatalogTuning("g7_std", "Standard", TuningCategory.STANDARD, "guitar7",
            listOf(35, 40, 45, 50, 55, 59, 64)),                   // B1 E2 A2 D3 G3 B3 E4
        CatalogTuning("g7_eb", "Half-step down", TuningCategory.LOWERED, "guitar7",
            listOf(34, 39, 44, 49, 54, 58, 63)),                   // A#1 D#2 G#2 C#3 F#3 A#3 D#4
        CatalogTuning("g7_d", "Full-step down", TuningCategory.LOWERED, "guitar7",
            listOf(33, 38, 43, 48, 53, 57, 62)),                   // A1 D2 G2 C3 F3 A3 D4
        CatalogTuning("g7_drop_a", "Drop A", TuningCategory.DROP, "guitar7",
            listOf(33, 40, 45, 50, 55, 59, 64)),                   // A1 E2 A2 D3 G3 B3 E4
        CatalogTuning("g7_drop_gsharp", "Drop G#", TuningCategory.DROP, "guitar7",
            listOf(32, 39, 44, 49, 54, 58, 63)),                   // G#1 D#2 G#2 C#3 F#3 A#3 D#4
        CatalogTuning("g7_drop_g", "Drop G", TuningCategory.DROP, "guitar7",
            listOf(31, 38, 43, 48, 53, 57, 62)),                   // G1 D2 G2 C3 F3 A3 D4
        CatalogTuning("g7_drop_fsharp", "Drop F#", TuningCategory.DROP, "guitar7",
            listOf(30, 37, 42, 47, 52, 56, 61)),                   // F#1 C#2 F#2 B2 E3 G#3 C#4
        CatalogTuning("g7_drop_f", "Drop F", TuningCategory.DROP, "guitar7",
            listOf(29, 36, 41, 46, 51, 55, 60)),                   // F1 C2 F2 A#2 D#3 G3 C4
        CatalogTuning("g7_drop_e", "Drop E", TuningCategory.DROP, "guitar7",
            listOf(28, 35, 40, 45, 50, 54, 59)),                   // E1 B1 E2 A2 D3 F#3 B3
    )

    // ── Guitar 12-string (course order = the existing peg layout) ───────────
    private val G12 = listOf(
        CatalogTuning("g12_std", "Standard", TuningCategory.STANDARD, "guitar12",
            listOf(40, 52, 45, 57, 50, 62, 55, 67, 59, 59, 64, 64)),
            // E2+E3, A2+A3, D3+D4, G3+G4, B3+B3, E4+E4 (octave/unison courses)
        CatalogTuning("g12_eb", "Half-step down", TuningCategory.LOWERED, "guitar12",
            listOf(39, 51, 44, 56, 49, 61, 54, 66, 58, 58, 63, 63)),
        CatalogTuning("g12_d", "Full-step down", TuningCategory.LOWERED, "guitar12",
            listOf(38, 50, 43, 55, 48, 60, 53, 65, 57, 57, 62, 62)),
        CatalogTuning("g12_drop_d", "Drop D", TuningCategory.DROP, "guitar12",
            listOf(38, 50, 45, 57, 50, 62, 55, 67, 59, 59, 64, 64)),
        CatalogTuning("g12_dadgad", "DADGAD", TuningCategory.MODAL, "guitar12",
            listOf(38, 50, 45, 57, 50, 62, 55, 67, 57, 57, 62, 62)),
        CatalogTuning("g12_open_g", "Open G", TuningCategory.OPEN, "guitar12",
            listOf(38, 50, 43, 55, 50, 62, 55, 67, 59, 59, 62, 62)),
    )

    // ── Bass 4-string ───────────────────────────────────────────────────────
    private val B4 = listOf(
        CatalogTuning("b4_std", "Standard", TuningCategory.STANDARD, "bass4",
            listOf(28, 33, 38, 43)),                               // E1 A1 D2 G2
        CatalogTuning("b4_eb", "Half-step down", TuningCategory.LOWERED, "bass4",
            listOf(27, 32, 37, 42)),                               // D#1 G#1 C#2 F#2
        CatalogTuning("b4_d", "Full-step down", TuningCategory.LOWERED, "bass4",
            listOf(26, 31, 36, 41)),                               // D1 G1 C2 F2
        CatalogTuning("b4_drop_d", "Drop D", TuningCategory.DROP, "bass4",
            listOf(26, 33, 38, 43)),                               // D1 A1 D2 G2
        CatalogTuning("b4_drop_c", "Drop C", TuningCategory.DROP, "bass4",
            listOf(24, 31, 36, 41)),                               // C1 G1 C2 F2
        CatalogTuning("b4_tenor", "Tenor", TuningCategory.ALTERNATE, "bass4",
            listOf(33, 38, 43, 48)),                               // A1 D2 G2 C3
        CatalogTuning("b4_f", "F tuning", TuningCategory.ALTERNATE, "bass4",
            listOf(29, 34, 39, 44)),                               // F1 A#1 D#2 G#2 (all fourths)
    )

    // ── Bass 5-string ───────────────────────────────────────────────────────
    private val B5 = listOf(
        CatalogTuning("b5_std", "Standard", TuningCategory.STANDARD, "bass5",
            listOf(23, 28, 33, 38, 43)),                           // B0 E1 A1 D2 G2
        CatalogTuning("b5_eb", "Half-step down", TuningCategory.LOWERED, "bass5",
            listOf(22, 27, 32, 37, 42)),                           // A#0 D#1 G#1 C#2 F#2
        CatalogTuning("b5_d", "Full-step down", TuningCategory.LOWERED, "bass5",
            listOf(21, 26, 31, 36, 41)),                           // A0 D1 G1 C2 F2
        CatalogTuning("b5_drop_a", "Drop A", TuningCategory.DROP, "bass5",
            listOf(21, 28, 33, 38, 43)),                           // A0 E1 A1 D2 G2
        CatalogTuning("b5_tenor", "Tenor C", TuningCategory.ALTERNATE, "bass5",
            listOf(28, 33, 38, 43, 48)),                           // E1 A1 D2 G2 C3
    )

    // ── Ukulele (physical string order — re-entrant, NOT pitch-sorted) ─────
    private val UKE = listOf(
        CatalogTuning("uke_std", "Standard", TuningCategory.STANDARD, "uke",
            listOf(67, 60, 64, 69)),                               // G4 C4 E4 A4 (High G)
        CatalogTuning("uke_lowg", "Low-G", TuningCategory.ALTERNATE, "uke",
            listOf(55, 60, 64, 69)),                               // G3 C4 E4 A4
        CatalogTuning("uke_bari", "Baritone", TuningCategory.ALTERNATE, "uke",
            listOf(50, 55, 59, 64)),                               // D3 G3 B3 E4
        CatalogTuning("uke_eb", "Half-step down", TuningCategory.LOWERED, "uke",
            listOf(66, 59, 63, 68)),                               // F#4 B3 D#4 G#4
        CatalogTuning("uke_d", "Full-step down", TuningCategory.LOWERED, "uke",
            listOf(65, 58, 62, 67)),                               // F4 A#3 D4 G4
        CatalogTuning("uke_open_g", "Open G", TuningCategory.OPEN, "uke",
            listOf(55, 59, 62, 67)),                               // G3 B3 D4 G4
        CatalogTuning("uke_open_d", "Open D", TuningCategory.OPEN, "uke",
            listOf(57, 62, 66, 69)),                               // A3 D4 F#4 A4
    )

    val ALL: List<CatalogTuning> = G6 + G7 + G12 + B4 + B5 + UKE

    private val byIdMap: Map<String, CatalogTuning> = ALL.associateBy { it.id }

    fun forInstrument(inst: String): List<CatalogTuning> = ALL.filter { it.inst == inst }

    fun byId(id: String): CatalogTuning? = byIdMap[id]

    /** number of strings each instrument key has (catalog contract) */
    val INSTRUMENT_KEYS = listOf("guitar6", "guitar7", "guitar12", "bass4", "bass5", "uke")

    fun stringCount(inst: String): Int = when (inst) {
        "guitar6" -> 6
        "guitar7" -> 7
        "guitar12" -> 12
        "bass4" -> 4
        "bass5" -> 5
        "uke" -> 4
        else -> 6
    }

    /** true when the instrument's courses are PAIRED (12-string: (2k, 2k+1)) —
     *  custom per-string edits must move both strings of a course together */
    fun coursePaired(inst: String): Boolean = inst == "guitar12"

    /* ── global semitone transposition (−7…+7), applied to ANY preset ─────── */

    const val TRANSPOSE_MIN = -7
    const val TRANSPOSE_MAX = 7

    /** Detectability window of the YIN engine in MIDI notes (YinConfig scans
     *  25–500 Hz). MIDI 21 = A0 (27.5 Hz) is the lowest detectable target;
     *  MIDI 71 = B4 (493.88 Hz) the highest. A transposed target outside this
     *  window would lock the octave-subharmonic (or nothing) — the gauge would
     *  move while the string could never lock. Transpose is therefore clamped
     *  PER TUNING so every string stays inside the window. */
    private const val DETECT_MIN_MIDI = 21
    private const val DETECT_MAX_MIDI = 71

    fun clampTranspose(semis: Int): Int = semis.coerceIn(TRANSPOSE_MIN, TRANSPOSE_MAX)

    /** The transpose semitone range that keeps EVERY string of a tuning with
     *  MIDI notes [midi] inside the detector window, intersected with the
     *  global −7…+7. Standard guitar/bass keep the full range; the re-entrant
     *  ukulele tops out at +2 (A4→B4), the 12-string at +4 (G4 course→B4) and
     *  the 5-string bass bottoms out at −2 (B0→A0). Empty input → 0..0. */
    fun transposeRangeFor(midi: List<Int>): IntRange {
        if (midi.isEmpty()) return 0..0
        val lo = maxOf(TRANSPOSE_MIN, DETECT_MIN_MIDI - midi.min())
        val hi = minOf(TRANSPOSE_MAX, DETECT_MAX_MIDI - midi.max())
        return if (lo > hi) 0..0 else lo..hi
    }

    /** Clamp [semis] into the per-tuning range for [midi]. */
    fun clampTransposeFor(midi: List<Int>, semis: Int): Int {
        val r = transposeRangeFor(midi)
        return semis.coerceIn(r.first, r.last)
    }

    /** the preset shifted by `semis` semitones (new MIDI list, same order) */
    fun transposed(midi: List<Int>, semis: Int): List<Int> =
        if (semis == 0) midi else midi.map { it + semis }

    /* ── resolution ───────────────────────────────────────────────────────── */

    /** the active tuning of one instrument, resolved from a stored preset id */
    fun resolve(inst: String, presetId: String?, customs: List<CustomTuning>): ResolvedTuning {
        if (presetId != null) {
            if (presetId.startsWith(CustomTuning.ID_PREFIX)) {
                val cid = presetId.removePrefix(CustomTuning.ID_PREFIX)
                customs.firstOrNull { it.id == cid && it.inst == inst }?.let {
                    return ResolvedTuning(it.id, it.name, TuningCategory.CUSTOM, it.midi)
                }
            }
            byId(presetId)?.takeIf { it.inst == inst }?.let {
                return ResolvedTuning(it.id, it.name, it.category, it.midi)
            }
        }
        val fallback = forInstrument(inst).first()
        return ResolvedTuning(fallback.id, fallback.name, fallback.category, fallback.midi)
    }

    /* ── analysis window sizing (spec: dynamic buffer from the lowest MIDI) ──
     *
     *   2048  "standard" tier — the lowest target leaves the YIN half-window
     *         (window/2 terms) at least ~4 periods (ukulele: C4 @ 261.6 Hz is
     *         169 samples @44.1 kHz → 6 periods in 1024 terms);
     *   4096  bass / 7-string / drop tier — every preset whose lowest target
     *         sits at D2 or below needs the longer window the v1.30 engine
     *         was validated on (E1's 1070-sample period MUST fit maxLag);
     *   8192  sub-B0 tier (lowest MIDI ≤ 23: bass-5 low B0, full-step-down
     *         A0) — the period (1551–1600 samples @44.1/48 kHz) fills the
     *         half-window of smaller sizes.
     *
     * NOTE on the spec's "2048 standard": a 2048 window halves the YIN
     * integration to 1024 terms = only 1.9 periods of a guitar low E2, which
     * is exactly the "listening forever" regression class v1.30 spent a
     * release fixing — so the 6/12-string guitars KEEP their validated 4096
     * and the 2048 tier applies where it is unambiguously safe (ukulele).
     * Every tier change is a clean analysis-chain restart: the ring buffer is
     * rebuilt at the new size and the gate stage re-allocates, while the mic
     * stream itself stays up (a full AudioRecord restart would glitch audio
     * for no benefit — no stale samples cross the boundary either way). */
    const val WINDOW_STANDARD = 2048
    const val WINDOW_BASS = 4096
    const val WINDOW_BASS_LOW = 8192

    fun requiredWindow(lowestTargetMidi: Int): Int = when {
        lowestTargetMidi <= 23 -> WINDOW_BASS_LOW
        lowestTargetMidi <= 38 -> WINDOW_BASS
        lowestTargetMidi >= 45 -> WINDOW_STANDARD
        else -> WINDOW_BASS
    }

    /** lowest MIDI of a tuning — the buffer-tier key */
    fun lowestMidi(midi: List<Int>): Int = midi.minOrNull() ?: 40

    /** octave-error guardrail scope: instruments whose lowest open string is
     *  D2 (38) or lower — bass 4/5, 7-string and every Drop preset down to
     *  Drop F#/E. Standard-tuned 6/12-string guitars (lowest E2 = 40) and
     *  ukuleles are OUT of scope: their matching never changes. */
    const val OCTAVE_GUARD_MAX_LOWEST_MIDI = 38
}

/** the tuning the tuner is currently targeting */
data class ResolvedTuning(
    val id: String,
    val name: String,
    val category: TuningCategory,
    val midi: List<Int>,
) {
    /** note-name labels for the headstock pegs — sharp convention, the same
     *  rendering the existing heads have always used */
    val noteNames: List<String> by lazy { midi.map { NoteMath.noteWithOctave(it) } }

    /** calibration-scaled open-string frequencies, string order */
    val frequencies: List<Double> by lazy { midi.map { NoteMath.midiToFreq(it) } }
}
