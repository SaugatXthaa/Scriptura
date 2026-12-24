package com.scriptura.metropulse.chords

import kotlin.test.Test
import java.io.File

/* Engine parity dump: emits every voicing the Kotlin engine produces, in the
 * exact same JSON shape as tests/tools/dump_engine.ts on the TS reference side,
 * so the two engines can be diffed byte-for-byte by scripts/diff_engines.py. */
class ChordEngineDump {

    private fun fr(v: FretboardVoicing): String = buildString {
        append("{\"id\":\"").append(v.id).append("\",\"label\":\"").append(v.label)
        append("\",\"pos\":").append(v.position)
        append(",\"frets\":").append(v.frets.joinToString(",", "[", "]"))
        append(",\"fingers\":").append(v.fingers.joinToString(",", "[", "]"))
        append(",\"barre\":")
        append(v.barre?.let { "[${it.fret},${it.fromString},${it.toStr},${it.finger}]" } ?: "null")
        append(",\"midi\":").append(v.midiNotes.joinToString(",", "[", "]"))
        append(",\"strum\":").append(v.strumMidi.joinToString(",", "[", "]"))
        append(",\"diff\":").append(v.difficulty)
        append(",\"inv\":").append(v.inversion)
        append(",\"st\":").append(v.stretch)
        append("}")
    }

    private fun pk(v: PianoVoicing): String = buildString {
        append("{\"id\":\"").append(v.id).append("\",\"label\":\"").append(v.label)
        append("\",\"midi\":").append(v.midiNotes.joinToString(",", "[", "]"))
        append(",\"rootMidi\":").append(v.rootMidi)
        append(",\"fingers\":").append(v.fingers.joinToString(",", "[", "]") { f -> if (f is PianoFinger.L) "\"L\"" else "${(f as PianoFinger.F).n}" })
        append(",\"lh\":").append(v.leftHand)
        append(",\"diff\":").append(v.difficulty)
        append("}")
    }

    @Test
    fun dump() {
        val sb = StringBuilder("{\"chords\":{")
        for (inst in INSTRUMENTS) {
            sb.append("\"").append(inst.name.lowercase()).append("\":{")
            for (r in 0 until 12) {
                for (q in QUALITY_KEYS.getValue(inst)) {
                    sb.append("\"").append(ROOT_NAMES[r]).append("|").append(q).append("\":[")
                    val c = getChord(inst, r, q)
                    sb.append(c.voicings.joinToString(",") { v ->
                        when (v) {
                            is FretboardVoicing -> fr(v)
                            is PianoVoicing -> pk(v)
                            else -> "{}"
                        }
                    })
                    sb.append("],")
                }
            }
            if (sb.endsWith(",")) sb.setLength(sb.length - 1)
            sb.append("},")
        }
        if (sb.endsWith(",")) sb.setLength(sb.length - 1)
        sb.append("},\"progs\":{")
        for (inst in INSTRUMENTS) {
            sb.append("\"").append(inst.name.lowercase()).append("\":{")
            for (k in 0 until 12) {
                for (p in PATTERNS) {
                    sb.append("\"").append(k).append("|").append(p.id).append("\":")
                    val e = buildProgression(inst, k, p.id)
                    sb.append("[")
                    sb.append(e.chords.joinToString(",") { c ->
                        val id = when (val v = c.voicing) {
                            is FretboardVoicing -> v.id
                            is PianoVoicing -> v.id
                            else -> ""
                        }
                        "\"${c.displayName}@${c.voicingIndex}/${c.voicingCount}:$id\""
                    })
                    sb.append("],")
                }
            }
            if (sb.endsWith(",")) sb.setLength(sb.length - 1)
            sb.append("},")
        }
        if (sb.endsWith(",")) sb.setLength(sb.length - 1)
        sb.append("}}")
        File("/tmp/kt_engine.json").writeText(sb.toString())
        println("KT DUMP WRITTEN ${sb.length} bytes")
    }
}
