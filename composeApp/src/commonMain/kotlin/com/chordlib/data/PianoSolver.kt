package com.chordlib.data

import com.chordlib.model.MusicTheory
import com.chordlib.model.PianoFinger
import com.chordlib.model.PianoVoicing

object PianoSolver {
    private val INVERSIONS = listOf("Root Position", "1st Inversion", "2nd Inversion", "3rd Inversion")
    private val RIGHT_HAND = mapOf(
        1 to listOf(1), 2 to listOf(1, 5), 3 to listOf(1, 3, 5), 4 to listOf(1, 2, 3, 5), 5 to listOf(1, 2, 3, 4, 5),
    )

    private fun mod12(x: Int) = ((x % 12) + 12) % 12

    fun voicings(root: Int, key: String): List<PianoVoicing> {
        val pcs = MusicTheory.quality(key).intervals.map { (root + it) % 12 }
        val size = pcs.size
        val base = 60 + root
        val out = mutableListOf<PianoVoicing>()
        val seen = mutableSetOf<List<Int>>()

        fun stack(rotation: List<Int>, start: Int): List<Int> {
            val first = rotation[0]
            val notes = mutableListOf(start)
            var previous = start
            rotation.drop(1).sortedBy { mod12(it - first) }.forEach { pc ->
                var m = previous + 1
                while (m % 12 != pc) m++
                notes.add(m)
                previous = m
            }
            return notes
        }
        fun rotate(a: List<Int>, r: Int) = a.drop(r) + a.take(r)
        fun above(pc: Int) = base + 1 + mod12(pc - base - 1)

        fun add(label: String, leftHand: Boolean, right: List<Int>, difficulty: Int) {
            val notes = if (leftHand) listOf(base) + right else right
            val fingers = RIGHT_HAND[right.size] ?: return
            if (right.last() - right.first() > 12 || notes.first() < 60 || notes.last() > 119 || !seen.add(notes)) return
            out.add(
                PianoVoicing(
                    id = "piano-${MusicTheory.ROOT_NAMES[root]}-$key-v${out.size}",
                    label = label,
                    midiNotes = notes,
                    rootMidi = notes.firstOrNull { it % 12 == root } ?: base,
                    fingers = (if (leftHand) listOf(PianoFinger.LEFT_HAND) else emptyList()) + fingers.map { PianoFinger(it) },
                    leftHand = leftHand,
                    difficulty = difficulty,
                )
            )
        }

        if (size <= 4) {
            for (r in 0 until size) {
                val rotation = rotate(pcs, r)
                add(INVERSIONS[r], false, stack(rotation, 60 + mod12(rotation[0] - 60)), if (r == 0) 1 else 2)
            }
            add("Octave Up (8va)", false, stack(pcs, base + 12), 1)
            add("LH Root + RH Root Position", true, stack(pcs, base + 12), 2)
            for (r in 1 until minOf(size, 3)) {
                val rotation = rotate(pcs, r)
                add("LH Root + RH " + INVERSIONS[r], true, stack(rotation, above(rotation[0])), 3)
            }
        } else {
            val upper = pcs.drop(1)
            for (r in upper.indices) {
                val rotation = rotate(upper, r)
                add("LH Root + RH Voicing ${r + 1}", true, stack(rotation, above(rotation[0])), 3)
            }
        }
        return out
    }
}
