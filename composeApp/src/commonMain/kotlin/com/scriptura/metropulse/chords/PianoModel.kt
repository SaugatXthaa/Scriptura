package com.scriptura.metropulse.chords

/* Piano diagram geometry — line-faithful port of the chord library's
 * src/render/pianoModel.ts (pure geometry, no drawing). */

object PK {
    const val KW = 83f
    const val WH = 410f
    const val BH = 245f
    const val BW = 50f
}

private val WHITE = listOf(0, 2, 4, 5, 7, 9, 11)

class PianoKeyModel(
    val midi: Int, val white: Boolean, val x: Float, val cx: Float,
    val label: String, val pressed: Boolean, val finger: PianoFinger?,
)

class PianoModel(
    val width: Float, val height: Float, val start: Int, val whiteKeys: Int, val keys: List<PianoKeyModel>,
)

private fun whitesBetween(a: Int, b: Int): Int {
    var w = 0
    for (m in a..b) if (m % 12 in WHITE) w++
    return w + if (b % 12 in WHITE) 0 else 1
}

// Keyboard window: starts on a C (12+ white keys); very wide voicings start on their lowest white key instead (max 15).
fun pianoModel(v: PianoVoicing, flat: Boolean): PianoModel {
    val mn = v.midiNotes.first()
    val mx = v.midiNotes.last()
    var start = 60 + 12 * ((mn - 60) / 12.0).let { kotlin.math.floor(it).toInt() }
    var nW = maxOf(12, whitesBetween(start, mx))
    if (nW > 15) {
        start = mn
        while (start % 12 !in WHITE) start--
        nW = maxOf(12, whitesBetween(start, mx))
    }
    val names = if (flat) FLAT else SHARP
    val fm = HashMap<Int, PianoFinger>()
    v.midiNotes.forEachIndexed { i, m -> fm[m] = v.fingers.getOrElse(i) { PianoFinger.F(0) } }
    val whites = mutableListOf<PianoKeyModel>()
    val blacks = mutableListOf<PianoKeyModel>()
    var wi = 0
    var m = start
    while (wi < nW) {
        val white = m % 12 in WHITE
        val f = fm[m]
        val key = PianoKeyModel(m, white, 0f, 0f, names[m % 12], f != null, f)
        if (white) {
            whites.add(PianoKeyModel(key.midi, true, wi * PK.KW, wi * PK.KW + PK.KW / 2, key.label, key.pressed, key.finger))
            wi++
        } else {
            blacks.add(PianoKeyModel(key.midi, false, wi * PK.KW - PK.BW / 2, wi * PK.KW, key.label, key.pressed, key.finger))
        }
        m++
    }
    return PianoModel(nW * PK.KW, PK.WH + 8, start, nW, whites + blacks)
}
