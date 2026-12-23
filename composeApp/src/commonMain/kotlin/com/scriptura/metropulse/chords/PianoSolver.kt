package com.scriptura.metropulse.chords

/* Piano voicings — line-faithful port of the chord library's engine/pianoSolver.ts.
 * Every voicing is playable: right hand spans at most one octave; wide chords use a left-hand root. */

private fun md(x: Int): Int = ((x % 12) + 12) % 12

private val ORD = listOf("Root Position", "1st Inversion", "2nd Inversion", "3rd Inversion")

private fun stack(rot: List<Int>, m0: Int): List<Int> {
    val f = rot[0]
    val o = mutableListOf(m0)
    var p = m0
    rot.drop(1).sortedBy { md(it - f) }.forEach { pc -> var m = p + 1; while (m % 12 != pc) m++; o.add(m); p = m }
    return o
}

private fun rotOf(a: List<Int>, r: Int): List<Int> = a.drop(r) + a.take(r)

fun getPianoVoicings(root: Int, qKey: String): List<PianoVoicing> {
    val pcs = qualityOf(qKey).intervals.map { i -> (root + i) % 12 }
    val L = pcs.size
    val base = 60 + root
    val out = mutableListOf<PianoVoicing>()
    val seen = mutableSetOf<String>()
    val above = { pc: Int -> base + 1 + md(pc - base - 1) }
    val rfMap = mapOf(1 to listOf(1), 2 to listOf(1, 5), 3 to listOf(1, 3, 5), 4 to listOf(1, 2, 3, 5), 5 to listOf(1, 2, 3, 4, 5))

    fun add(label: String, lh: Boolean, rh: List<Int>, difficulty: Int) {
        val notes = (if (lh) listOf(base) else emptyList()) + rh
        val span = rh[rh.size - 1] - rh[0]
        val rf = rfMap[rh.size]
        if (rf == null || span > 12 || notes[0] < 60 || notes[notes.size - 1] > 119 || notes.joinToString(",") in seen) return
        seen.add(notes.joinToString(","))
        out.add(
            PianoVoicing(
                id = "piano-${ROOT_NAMES[root]}-$qKey-v${out.size}", label = label, midiNotes = notes,
                rootMidi = notes.find { m -> m % 12 == root } ?: base,
                fingers = (if (lh) listOf<PianoFinger>(PianoFinger.L) else emptyList()) + rf.map { PianoFinger.F(it) },
                leftHand = lh, difficulty = difficulty,
            )
        )
    }

    if (L <= 4) {
        for (r in 0 until L) { val rot = rotOf(pcs, r); add(ORD[r], false, stack(rot, 60 + md(rot[0] - 60)), if (r == 0) 1 else 2) }
        add("Octave Up (8va)", false, stack(pcs, base + 12), 1)
        add("LH Root + RH Root Position", true, stack(pcs, base + 12), 2)
        for (r in 1 until minOf(L, 3)) { val rot = rotOf(pcs, r); add("LH Root + RH " + ORD[r], true, stack(rot, above(rot[0])), 3) }
    } else {
        val rp = pcs.drop(1)
        for (r in rp.indices) { val rot = rotOf(rp, r); add("LH Root + RH Voicing " + (r + 1), true, stack(rot, above(rot[0])), 3) }
    }
    return out
}
