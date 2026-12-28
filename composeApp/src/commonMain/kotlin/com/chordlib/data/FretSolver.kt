package com.chordlib.data

import com.chordlib.model.Barre
import com.chordlib.model.FretboardVoicing
import com.chordlib.model.Instrument
import com.chordlib.model.MusicTheory
import kotlin.math.abs
import kotlin.math.max

/** Port of the voicing generator. The app reads the bundled JSON; this regenerates it (see SolverParityTest). */
object FretSolver {
    private const val GUITAR_SEEDS = "0 maj -1,3,2,0,1,0|9 maj -1,0,2,2,2,0|7 maj 3,2,0,0,0,3|4 maj 0,2,2,1,0,0|2 maj -1,-1,0,2,3,2|5 maj 1,3,3,2,1,1|9 min -1,0,2,2,1,0|4 min 0,2,2,0,0,0|2 min -1,-1,0,2,3,1|0 7 -1,3,2,3,1,0|9 7 -1,0,2,0,2,0|7 7 3,2,0,0,0,1|4 7 0,2,0,1,0,0|2 7 -1,-1,0,2,1,2|11 7 -1,2,1,2,0,2|0 maj7 -1,3,2,0,0,0|9 maj7 -1,0,2,1,2,0|7 maj7 3,2,0,0,0,2|5 maj7 -1,-1,3,2,1,0|2 maj7 -1,-1,0,2,2,2|4 maj7 0,2,1,1,0,0|9 min7 -1,0,2,0,1,0|4 min7 0,2,0,0,0,0|2 min7 -1,-1,0,2,1,1|9 sus2 -1,0,2,2,0,0|2 sus2 -1,-1,0,2,3,0|9 sus4 -1,0,2,2,3,0|2 sus4 -1,-1,0,2,3,3|4 sus4 0,2,2,2,0,0|4 5 0,2,2,-1,-1,-1|9 5 -1,0,2,2,-1,-1|2 5 -1,-1,0,2,3,-1|0 5 -1,3,5,5,-1,-1|7 5 3,5,5,-1,-1,-1"
    private const val UKULELE_SEEDS = "0 maj 0,0,0,3|1 maj 1,1,1,4|2 maj 2,2,2,0|3 maj 0,3,3,1|4 maj 4,4,4,2|5 maj 2,0,1,0|6 maj 3,1,2,1|7 maj 0,2,3,2|8 maj 5,3,4,3|9 maj 2,1,0,0|10 maj 3,2,1,1|11 maj 4,3,2,2|0 min 0,3,3,3|1 min 1,4,4,4|2 min 2,2,1,0|3 min 3,3,2,1|4 min 0,4,3,2|5 min 1,0,1,3|6 min 2,1,2,0|7 min 0,2,3,1|8 min 4,3,4,2|9 min 2,0,0,0|10 min 3,1,1,1|11 min 4,2,2,2|0 7 0,0,0,1|2 7 2,2,2,3|4 7 1,2,0,2|5 7 2,3,1,0|7 7 0,2,1,2|9 7 0,1,0,0|11 7 2,3,2,2|0 maj7 0,0,0,2|2 maj7 2,2,2,4|5 maj7 2,4,1,0|7 maj7 0,2,2,2|9 maj7 1,1,0,0|0 min7 3,3,3,3|2 min7 2,2,1,3|4 min7 0,2,0,2|7 min7 0,2,1,1|9 min7 0,0,0,0"

    private fun parseSeeds(text: String): Map<String, List<List<Int>>> = text.split('|')
        .map { it.split(' ') }
        .groupBy({ "${it[0]}|${it[1]}" }, { parts -> parts[2].split(',').map { it.toInt() } })

    private val seeds by lazy {
        mapOf(Instrument.GUITAR to parseSeeds(GUITAR_SEEDS), Instrument.UKULELE to parseSeeds(UKULELE_SEEDS))
    }

    private val FULL = setOf("6", "min6", "6/9", "9/6", "add9", "min(add9)", "7sus9", "7sus4", "7sus2", "7#11", "7b13")

    private class BarreShape(val fret: Int, val a: Int, val b: Int)
    private class Run(val x: Int, val strings: MutableList<Int>)
    private class Plan(val fingers: List<Int>, val stretch: Int, val cost: Double)
    private class Candidate(
        val frets: List<Int>, val pos: Int, val barre: BarreShape?, val dots: Map<Int, Int>, val label: String,
        val midi: List<Int>, val inversion: Boolean, val stretch: Int, var score: Double, var rank: Int = 0,
    )

    private val byPositionThenScore = compareBy<Candidate>({ it.pos }, { it.inversion }, { it.score })

    private fun barreOf(fr: List<Int>): BarreShape? {
        val fretted = fr.filter { it > 0 }
        if (fretted.size < 2) return null
        val m = fretted.min()
        val idx = fr.indices.filter { fr[it] == m }
        if (idx.size < 2) return null
        val a = idx.first()
        val b = idx.last()
        if ((a..b).any { fr[it] < m }) return null
        if (fr.any { it == 0 } && fretted.size <= 4) return null
        return BarreShape(m, a, b)
    }

    private fun plan(runs: List<Run>, barre: BarreShape?): Plan {
        val seq = buildList {
            if (barre != null) add(barre.fret to true)
            runs.forEach { add(it.x to false) }
        }
        val k = seq.size
        if (k == 0) return Plan(emptyList(), 0, 0.0)
        var best: Plan? = null
        val acc = IntArray(k)
        fun rec(j: Int, last: Int, stretch: Int, deviation: Double) {
            if (j == k) {
                val cost = stretch * 10 + deviation
                if (best.let { it == null || cost < it.cost }) best = Plan(acc.toList(), stretch, cost)
                return
            }
            val hi = if (seq[j].second) 1 else 4 - (k - j - 1)
            for (f in last + 1..hi) {
                var s2 = stretch
                var d2 = deviation
                if (j > 0) {
                    val d = seq[j].first - seq[j - 1].first
                    val e = f - acc[j - 1]
                    s2 += max(0, d - e)
                    d2 += abs(e - d) * 0.1
                } else {
                    d2 += (f - 1) * 0.05
                }
                acc[j] = f
                rec(j + 1, f, s2, d2)
            }
        }
        rec(0, 0, 0, 0.0)
        return best ?: Plan(emptyList(), 99, 99.0)
    }

    /** mode 0: root lowest. 1: any inversion. 2: root lowest, plus inversions at positions 1-2. */
    private fun solve(
        inst: Instrument, root: Int, key: String, mode: Int, maxStretch: Int, cap: Int,
        maxFret: Int? = null, noRoot: Boolean = false,
    ): List<Candidate> {
        val cfg = MusicTheory.fretConfig(inst)
        val t = cfg.tuning
        val n = t.size
        val maxF = maxFret ?: cfg.maxFret
        val ivs = MusicTheory.quality(key).intervals
        val len = ivs.size
        val set = ivs.map { (root + it) % 12 }.toSet()
        val alt = len > 2 && (ivs[2] != 7 || (key in FULL && len <= n))
        val drop3 = key == "7#11" && len > n
        val priority = when {
            drop3 -> listOf(ivs[0]) + ivs.drop(2)
            alt || len < 3 -> ivs
            else -> listOf(ivs[0], ivs[1]) + ivs.drop(3) + ivs[2]
        }
        val need = minOf(if (alt) len else if (len >= 4) len - 1 else len, n)
        val required = priority.take(need).drop(if (noRoot) 1 else 0).map { (root + it) % 12 }
        val minStrings = if (len <= 2) 2 else max(need, if (n >= 6) 4 else 3)
        val targetMask = MusicTheory.maskOf(set)
        val out = LinkedHashMap<List<Int>, Candidate>()

        fun check(fr: List<Int>, seed: Boolean = false) {
            val sounded = fr.indices.filter { fr[it] >= 0 }
            if (sounded.size < minStrings) return
            if (n >= 6 && sounded[0] > 2) return
            if ((sounded.first()..sounded.last()).any { fr[it] < 0 }) return
            val fretted = fr.filter { it > 0 }
            val mn = fretted.minOrNull() ?: 0
            val mx = fretted.maxOrNull() ?: 0
            if (mx - mn > 3 || mx > maxF + 3) return
            val midi = sounded.map { t[it] + fr[it] }
            if (!midi.all { it % 12 in set }) return
            val pcs = midi.map { it % 12 }.toSet()
            if (!pcs.containsAll(required)) return
            val opens = fr.count { it == 0 }
            // open-position window (1) only when EVERY fretted note fits in
            // frets 1–4: a voicing like [0,7,6,7,7,7] has an open string but
            // must render at its own position (mn=6), not slide below the
            // 4-fret diagram window
            val pos = if ((opens > 0 || mn <= 1) && mx <= 4) 1 else mn
            val inv = midi.min() % 12 != root
            if (inv && (mode == 0 || (mode == 2 && pos > 2))) return
            val pcsMask = MusicTheory.maskOf(pcs)
            if (pcsMask != targetMask) {
                val rivals = MusicTheory.CHORDS_BY_MASK[pcsMask].orEmpty()
                if (rivals.any { it.root == root }) return
                if (inv && rivals.isNotEmpty()) return
            }
            val previous = out[fr]
            if (previous != null) {
                if (seed) previous.score -= 8.0
                return
            }
            val barre = barreOf(fr)
            val points = fr.indices
                .filter { i -> fr[i] > 0 && !(barre != null && fr[i] == barre.fret && i in barre.a..barre.b) }
                .sortedWith(compareBy({ fr[it] }, { it }))
            val runs = mutableListOf<Run>()
            for (i in points) {
                val lastRun = runs.lastOrNull()
                if (lastRun != null && lastRun.x == fr[i] && lastRun.strings.last() == i - 1) lastRun.strings.add(i)
                else runs.add(Run(fr[i], mutableListOf(i)))
            }
            val fingerRuns = runs.flatMap { g ->
                if (g.strings.size >= 3) listOf(g) else g.strings.map { Run(g.x, mutableListOf(it)) }
            }
            val fingerCount = fingerRuns.size + if (barre != null) 1 else 0
            if (fingerCount > 4) return
            val p = plan(fingerRuns, barre)
            val fingers = if (barre != null) p.fingers.drop(1) else p.fingers
            if (p.stretch > maxStretch) return
            val dots = LinkedHashMap<Int, Int>()
            fingerRuns.forEachIndexed { j, g -> g.strings.forEach { dots[it] = fingers.getOrElse(j) { 0 } } }
            val label = when {
                root !in pcs -> "No Root"
                inv && inst != Instrument.UKULELE -> "Inversion"
                pos == 1 && opens > 0 -> "Open"
                barre != null -> MusicTheory.ordinal(barre.fret) + " Fret Barre"
                else -> MusicTheory.ordinal(pos) + " Position"
            }
            val score = fingerCount * 2 - sounded.size - 1.5 * opens + (if (barre != null) 1 else 0) + mn * 0.05 +
                (if (fretted.isEmpty()) 3 else 0) + (if (inv) 1.5 else 0.0) -
                (if ((root + 7) % 12 in pcs) 0.8 else 0.0) + p.stretch * 4 + p.cost * 0.2 - (if (seed) 8 else 0)
            out[fr] = Candidate(fr, pos, barre, dots, label, midi, inv, p.stretch, score)
        }

        val cur = IntArray(n)
        for (f0 in 0..maxF) {
            val lo = if (f0 == 0) 1 else f0
            val hi = if (f0 == 0) 4 else f0 + 3
            fun rec(s: Int) {
                if (s == n) { check(cur.toList()); return }
                cur[s] = -1; rec(s + 1)
                if (f0 == 0 && t[s] % 12 in set) { cur[s] = 0; rec(s + 1) }
                for (f in lo..hi) if ((t[s] + f) % 12 in set) { cur[s] = f; rec(s + 1) }
            }
            rec(0)
        }
        seeds[inst]?.get("$root|$key")?.forEach { if (it.size == n) check(it, seed = true) }

        var all = out.values.sortedBy { it.score }
        if (mode == 2 && all.any { !it.inversion && it.pos <= 2 }) all = all.filter { !it.inversion }
        if (cap == Int.MAX_VALUE) return all.sortedWith(byPositionThenScore)
        val counts = HashMap<Int, Int>()
        all.forEach { v -> v.rank = (counts[v.pos] ?: -1) + 1; counts[v.pos] = v.rank }
        val picked = all.filter { it.rank < if (it.pos == 1) 4 else if (it.pos == 2) 2 else 1 }.toMutableList()
        if (picked.size > cap) {
            val low = picked.filter { it.pos <= 2 }
            val high = picked.filter { it.pos > 2 }.take(max(0, cap - low.size))
            return (low + high).sortedWith(byPositionThenScore)
        }
        for (v in all) {
            if (picked.size >= cap) break
            if (v !in picked) picked.add(v)
        }
        return picked.sortedWith(byPositionThenScore)
    }

    private fun Candidate.toPublic(inst: Instrument, root: Int, key: String, index: Int): FretboardVoicing {
        val t = MusicTheory.fretConfig(inst).tuning
        val fingers = frets.mapIndexed { i, x ->
            when {
                x <= 0 -> 0
                barre != null && x == barre.fret && i in barre.a..barre.b -> 1
                else -> dots[i] ?: 0
            }
        }
        val rootString = frets.indices
            .filter { frets[it] >= 0 && (t[it] + frets[it]) % 12 == root }
            .minByOrNull { t[it] + frets[it] } ?: -1
        val used = fingers.filter { it > 0 }.toSet().size
        val difficulty = when {
            barre != null || stretch > 0 || pos >= 5 -> 3
            used >= 4 || pos > 1 -> 2
            else -> 1
        }
        return FretboardVoicing(
            id = "${inst.name.lowercase()}-${MusicTheory.ROOT_NAMES[root]}-$key-v$index",
            label = label, position = pos, fretSpan = 4, frets = frets, fingers = fingers, rootString = rootString,
            barre = barre?.let { Barre(it.fret, it.a, it.b, 1) },
            midiNotes = midi.sorted(), strumMidi = midi, difficulty = difficulty, inversion = inversion, stretch = stretch,
        )
    }

    fun voicings(inst: Instrument, root: Int, key: String, cap: Int = 16): List<FretboardVoicing> {
        val mode = when (inst) { Instrument.BASS -> 2; Instrument.UKULELE -> 1; else -> 0 }
        val hi = MusicTheory.fretConfig(inst).maxFret + 3
        var r = solve(inst, root, key, mode, 0, cap)
        if (r.isEmpty()) r = solve(inst, root, key, mode, 1, cap)
        if (r.isEmpty()) r = solve(inst, root, key, 1, 1, cap)
        if (r.isEmpty()) r = solve(inst, root, key, 1, 1, cap, maxFret = hi)
        if (r.isEmpty()) r = solve(inst, root, key, 1, 1, cap, maxFret = hi, noRoot = true)
        if (inst == Instrument.BASS && r.isNotEmpty() && r.size < 6 && cap >= 6) {
            val have = r.map { it.frets }.toSet()
            val extra = solve(inst, root, key, 1, 0, Int.MAX_VALUE, maxFret = hi).filter { it.frets !in have }
            r = r + extra.take(cap - r.size)
        }
        if (inst == Instrument.BASS && r.firstOrNull()?.let { it.inversion && it.pos > 2 } == true) {
            r = r.sortedWith(compareBy<Candidate>({ it.inversion }, { it.pos }, { it.score }))
        }
        r = r.sortedByDescending { c -> c.midi.map { it % 12 }.toSet().size } // complete chords first (stable)
        return r.mapIndexed { i, c -> c.toPublic(inst, root, key, i) }
    }
}
