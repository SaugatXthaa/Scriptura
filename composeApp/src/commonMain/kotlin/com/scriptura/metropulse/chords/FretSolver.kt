package com.scriptura.metropulse.chords

/* Fretted-instrument voicing solver — line-faithful port of the chord
 * library's engine/fretSolver.ts (the zip reference implementation).
 * A DFS over every fret window keeps only playable shapes: required chord
 * tones, no muted string between sounded ones, ≤4-fret span, ≤4 fingers,
 * one-fret-per-finger reach, and an identity guard so a reduced shape can
 * never read as a different chord. Verified textbook shapes merge in as seeds. */

import kotlin.math.abs

class FretConfig(
    val label: String,
    val strings: List<String>,
    val tuning: List<Int>,
    val maxFret: Int,
    val gapMs: Int,
    val strokePx: Int,
)

val FRET_CONFIG: Map<ChordInstrumentId, FretConfig> = mapOf(
    ChordInstrumentId.GUITAR to FretConfig("Guitar", listOf("E", "A", "D", "G", "B", "E"), listOf(40, 45, 50, 55, 59, 64), 12, 40, 12),
    ChordInstrumentId.BASS to FretConfig("Bass", listOf("E", "A", "D", "G"), listOf(28, 33, 38, 43), 9, 50, 16),
    ChordInstrumentId.UKULELE to FretConfig("Ukulele", listOf("G", "C", "E", "A"), listOf(67, 60, 64, 69), 9, 35, 9),
)

fun isFretted(i: ChordInstrumentId): Boolean = i != ChordInstrumentId.PIANO

// Verified textbook shapes ("root quality frets"). They go through the same validation as solver shapes.
private const val GUITAR_SEED_TEXT =
    "0 maj -1,3,2,0,1,0|9 maj -1,0,2,2,2,0|7 maj 3,2,0,0,0,3|4 maj 0,2,2,1,0,0|2 maj -1,-1,0,2,3,2|5 maj 1,3,3,2,1,1|" +
    "9 min -1,0,2,2,1,0|4 min 0,2,2,0,0,0|2 min -1,-1,0,2,3,1|0 7 -1,3,2,3,1,0|9 7 -1,0,2,0,2,0|7 7 3,2,0,0,0,1|" +
    "4 7 0,2,0,1,0,0|2 7 -1,-1,0,2,1,2|11 7 -1,2,1,2,0,2|0 maj7 -1,3,2,0,0,0|9 maj7 -1,0,2,1,2,0|7 maj7 3,2,0,0,0,2|" +
    "5 maj7 -1,-1,3,2,1,0|2 maj7 -1,-1,0,2,2,2|4 maj7 0,2,1,1,0,0|9 min7 -1,0,2,0,1,0|4 min7 0,2,0,0,0,0|" +
    "2 min7 -1,-1,0,2,1,1|9 sus2 -1,0,2,2,0,0|2 sus2 -1,-1,0,2,3,0|9 sus4 -1,0,2,2,3,0|2 sus4 -1,-1,0,2,3,3|" +
    "4 sus4 0,2,2,2,0,0|4 5 0,2,2,-1,-1,-1|9 5 -1,0,2,2,-1,-1|2 5 -1,-1,0,2,3,-1|0 5 -1,3,5,5,-1,-1|7 5 3,5,5,-1,-1,-1"

private const val UKULELE_SEED_TEXT =
    "0 maj 0,0,0,3|1 maj 1,1,1,4|2 maj 2,2,2,0|3 maj 0,3,3,1|4 maj 4,4,4,2|5 maj 2,0,1,0|6 maj 3,1,2,1|" +
    "7 maj 0,2,3,2|8 maj 5,3,4,3|9 maj 2,1,0,0|10 maj 3,2,1,1|11 maj 4,3,2,2|0 min 0,3,3,3|1 min 1,4,4,4|" +
    "2 min 2,2,1,0|3 min 3,3,2,1|4 min 0,4,3,2|5 min 1,0,1,3|6 min 2,1,2,0|7 min 0,2,3,1|8 min 4,3,4,2|" +
    "9 min 2,0,0,0|10 min 3,1,1,1|11 min 4,2,2,2|0 7 0,0,0,1|2 7 2,2,2,3|4 7 1,2,0,2|5 7 2,3,1,0|7 7 0,2,1,2|" +
    "9 7 0,1,0,0|11 7 2,3,2,2|0 maj7 0,0,0,2|2 maj7 2,2,2,4|5 maj7 2,4,1,0|7 maj7 0,2,2,2|9 maj7 1,1,0,0|" +
    "0 min7 3,3,3,3|2 min7 2,2,1,3|4 min7 0,2,0,2|7 min7 0,2,1,1|9 min7 0,0,0,0"

private val SEEDS: Map<ChordInstrumentId, Map<String, List<IntArray>>> = mapOf(
    ChordInstrumentId.GUITAR to parseSeeds(GUITAR_SEED_TEXT),
    ChordInstrumentId.BASS to emptyMap(),
    ChordInstrumentId.UKULELE to parseSeeds(UKULELE_SEED_TEXT),
)

private fun parseSeeds(text: String): Map<String, List<IntArray>> {
    val map = mutableMapOf<String, MutableList<IntArray>>()
    if (text.isEmpty()) return map
    text.split("|").forEach { x ->
        val parts = x.split(" ")
        val r = parts[0]; val q = parts[1]; val f = parts[2]
        map.getOrPut(r + "|" + q) { mutableListOf() }.add(f.split(",").map { it.toInt() }.toIntArray())
    }
    return map
}

// Qualities whose 5th is part of their identity (omitting it turns e.g. C6 into Am).
private val FULL = setOf("6", "min6", "6/9", "9/6", "add9", "min(add9)", "7sus9", "7sus4", "7sus2", "7#11", "7b13")

// 7#11 / 7b13 only differ from 7b5 / 7#5 by also having the perfect 5th. With too few strings, keep root, 5th, b7 and the extension instead.
private val DROP3 = setOf("7#11")

class Barre(val fret: Int, val a: Int, val b: Int)

class Run(val x: Int, val s: MutableList<Int>)

class Dot(val s: Int, val f: Int, val fg: Int)

// NOTE: identity equality (no data class) — mirrors the JS object semantics in solve().
class Candidate(
    val fr: IntArray,
    val pos: Int,
    val bar: Barre?,
    val dots: List<Dot>,
    val label: String,
    val midi: IntArray,
    val inv: Boolean,
    val stretch: Int,
    var score: Double,
    var rank: Int,
)

class SolveOptions(val maxFret: Int? = null, val noRoot: Boolean = false, val cap: Double = 16.0)

class Plan(val f: IntArray, val st: Int, val cost: Double)

private fun barreOf(fr: IntArray): Barre? {
    val f = fr.filter { x -> x > 0 }
    if (f.size < 2) return null
    val m = f.min()
    val idx = mutableListOf<Int>()
    fr.forEachIndexed { i, x -> if (x == m) idx.add(i) }
    if (idx.size < 2) return null
    val a = idx.first(); val b = idx.last()
    for (i in a..b) if (fr[i] < m) return null
    if (fr.any { it == 0 } && f.size <= 4) return null
    return Barre(m, a, b)
}

// Fingers rise with the frets. "stretch" = frets a finger must reach beyond one-fret-per-finger.
private fun plan(fin: List<Run>, bar: Barre?): Plan {
    val seq = mutableListOf<Pair<Int, Boolean>>() // (x, isBarre)
    if (bar != null) seq.add(bar.fret to true)
    fin.forEach { r -> seq.add(r.x to false) }
    val k = seq.size
    if (k == 0) return Plan(IntArray(0), 0, 0.0)
    var best: Plan? = null
    val acc = IntArray(k)
    fun rec(j: Int, last: Int, st: Int, dev: Double) {
        if (j == k) {
            val c = st * 10.0 + dev
            val b = best
            if (b == null || c < b.cost) best = Plan(acc.copyOf(), st, c)
            return
        }
        val hi = if (seq[j].second) 1 else 4 - (k - j - 1)
        var f = last + 1
        while (f <= hi) {
            var s2 = st; var d2 = dev
            if (j > 0) {
                val d = seq[j].first - seq[j - 1].first
                val e = f - acc[j - 1]
                s2 += maxOf(0, d - e)
                d2 += abs(e - d) * 0.1
            } else d2 += (f - 1) * 0.05
            acc[j] = f
            rec(j + 1, f, s2, d2)
            f++
        }
    }
    rec(0, 0, 0, 0.0)
    return best ?: Plan(IntArray(0), 99, 99.0)
}

private val byPosScore = compareBy<Candidate>({ it.pos }, { if (it.inv) 1 else 0 }, { it.score })

// mode 0: root must be the lowest note. 1: any inversion. 2: root lowest, plus inversions only at positions 1-2.
private fun solve(inst: ChordInstrumentId, root: Int, qKey: String, mode: Int, maxSt: Int, o: SolveOptions = SolveOptions()): List<Candidate> {
    val cfg = FRET_CONFIG.getValue(inst); val t = cfg.tuning; val n = t.size; val maxF = o.maxFret ?: cfg.maxFret
    val q = qualityOf(qKey); val ivs = q.intervals; val len = ivs.size
    val set = ivs.map { i -> (root + i) % 12 }.toSet()
    val alt = len > 2 && (ivs[2] != 7 || (qKey in FULL && len <= n))
    val drop3 = qKey in DROP3 && len > n
    val pr: List<Int> = when {
        drop3 -> listOf(ivs[0]) + ivs.drop(2)
        alt || len < 3 -> ivs
        else -> listOf(ivs[0], ivs[1]) + ivs.drop(3) + listOf(ivs[2])
    }
    val need = minOf(if (alt) len else if (len >= 4) len - 1 else len, n)
    val req = (if (o.noRoot) pr.drop(1).take(need - 1) else pr.take(need)).map { i -> (root + i) % 12 }
    val minS = if (len <= 2) 2 else maxOf(need, if (n >= 6) 4 else 3)
    val tMask = maskOf(set)
    val out = LinkedHashMap<String, Candidate>()

    fun check(fr: IntArray, seed: Boolean = false) {
        val snd = mutableListOf<Int>()
        fr.forEachIndexed { i, x -> if (x >= 0) snd.add(i) }
        if (snd.size < minS) return
        if (n >= 6 && snd[0] > 2) return
        for (i in snd[0]..snd[snd.size - 1]) if (fr[i] < 0) return
        val fd = fr.filter { x -> x > 0 }
        val mn = if (fd.isNotEmpty()) fd.min() else 0
        val mx = if (fd.isNotEmpty()) fd.max() else 0
        if (mx - mn > 3 || mx > maxF + 3) return
        val ms = mutableListOf<Int>()
        fr.forEachIndexed { i, x -> if (x >= 0) ms.add(t[i] + x) }
        if (!ms.all { m -> m % 12 in set }) return
        val pcs = mutableSetOf<Int>(); ms.forEach { m -> pcs.add(m % 12) }
        if (!req.all { p -> p in pcs }) return
        val opens = fr.count { x -> x == 0 }; val hasOpen = opens > 0
        val pos = if (hasOpen || mn <= 1 || mx <= 4) 1 else mn
        val inv = ms.min() % 12 != root
        if (inv && (mode == 0 || (mode == 2 && pos > 2))) return
        // Identity guard: if chord tones are left out and the notes spell a different chord, the name would be wrong.
        val pm = maskOf(pcs)
        if (pm != tMask) {
            val rivals = CHORD_BY_MASK[pm] ?: emptyList()
            if (rivals.any { rq -> rq.root == root }) return // reads as a simpler chord on the same root
            if (inv && rivals.isNotEmpty()) return           // reads as another root's chord and the root isn't even in the bass
        }
        val key = fr.joinToString(",")
        val prev = out[key]
        if (prev != null) { if (seed) prev.score -= 8.0; return }
        val bar = barreOf(fr)
        val pts = mutableListOf<Pair<Int, Int>>() // (x, i)
        fr.forEachIndexed { i, x ->
            if (x > 0 && !(bar != null && x == bar.fret && i >= bar.a && i <= bar.b)) pts.add(x to i)
        }
        pts.sortWith(compareBy({ it.first }, { it.second }))
        val runs = mutableListOf<Run>()
        pts.forEach { p ->
            val L = runs.lastOrNull()
            if (L != null && L.x == p.first && L.s[L.s.size - 1] == p.second - 1) L.s.add(p.second)
            else runs.add(Run(p.first, mutableListOf(p.second)))
        }
        val fin = mutableListOf<Run>()
        runs.forEach { g ->
            if (g.s.size >= 3) fin.add(g) else g.s.forEach { si -> fin.add(Run(g.x, mutableListOf(si))) }
        }
        val nF = fin.size + (if (bar != null) 1 else 0)
        if (nF > 4) return
        val pl = plan(fin, bar); val fg = if (bar != null) pl.f.drop(1) else pl.f.toList()
        if (pl.st > maxSt) return
        val dots = mutableListOf<Dot>()
        fin.forEachIndexed { j, g -> g.s.forEach { si -> dots.add(Dot(si, g.x, fg[j])) } }
        val label =
            if (root !in pcs) "No Root"
            else if (inv && inst != ChordInstrumentId.UKULELE) "Inversion"
            else if (pos == 1 && hasOpen) "Open"
            else if (bar != null) ordinal(bar.fret) + " Fret Barre"
            else ordinal(pos) + " Position"
        out[key] = Candidate(
            fr, pos, bar, dots, label, ms.toIntArray(), inv, pl.st,
            nF * 2.0 - snd.size - 1.5 * opens + (if (bar != null) 1.0 else 0.0) + mn * 0.05 +
                (if (fd.isEmpty()) 3.0 else 0.0) + (if (inv) 1.5 else 0.0) -
                (if ((root + 7) % 12 in pcs) 0.8 else 0.0) + pl.st * 4.0 + pl.cost * 0.2 - (if (seed) 8.0 else 0.0),
            0,
        )
    }

    val cur = IntArray(n) { -1 }
    for (f0 in 0..maxF) {
        val lo = if (f0 == 0) 1 else f0
        val hi = if (f0 == 0) 4 else f0 + 3
        fun rec(s: Int) {
            if (s == n) { check(cur.copyOf()); return }
            cur[s] = -1; rec(s + 1)
            if (f0 == 0 && (t[s] % 12) in set) { cur[s] = 0; rec(s + 1) }
            var f = lo
            while (f <= hi) {
                if ((t[s] + f) % 12 in set) { cur[s] = f; rec(s + 1) }
                f++
            }
        }
        rec(0)
    }
    (SEEDS[inst]?.get("$root|$qKey") ?: emptyList()).forEach { fr -> if (fr.size == n) check(fr.copyOf(), true) }

    val all = out.values.toMutableList()
    all.sortBy { it.score } // stable, like Array.prototype.sort
    var list: List<Candidate> = all
    if (mode == 2 && list.any { v -> !v.inv && v.pos <= 2 }) list = list.filter { v -> !v.inv }
    val cap = o.cap
    if (!cap.isFinite()) return list.sortedWith(byPosScore)
    val cnt = mutableMapOf<Int, Int>()
    list.forEach { v -> val r = (cnt[v.pos] ?: -1) + 1; cnt[v.pos] = r; v.rank = r }
    var L = list.filter { v -> v.rank < (if (v.pos == 1) 4 else if (v.pos == 2) 2 else 1) }
    if (L.size > cap) {
        val low = L.filter { v -> v.pos <= 2 }
        L = low + L.filter { v -> v.pos > 2 }.take((cap - low.size).toInt().coerceAtLeast(0))
    } else {
        for (v in list) { if (L.size >= cap) break; if (!L.contains(v)) L = L + v }
    }
    return L.sortedWith(byPosScore)
}

private fun toPublic(c: Candidate, inst: ChordInstrumentId, root: Int, qKey: String, idx: Int): FretboardVoicing {
    val t = FRET_CONFIG.getValue(inst).tuning
    val fingers = c.fr.mapIndexed { i, x ->
        if (x <= 0) 0
        else if (c.bar != null && x == c.bar.fret && i >= c.bar.a && i <= c.bar.b) 1
        else c.dots.find { d -> d.s == i }?.fg ?: 0
    }
    var rootString = -1; var low = Int.MAX_VALUE
    c.fr.forEachIndexed { i, x ->
        if (x >= 0 && (t[i] + x) % 12 == root && t[i] + x < low) { low = t[i] + x; rootString = i }
    }
    val nF = fingers.filter { f -> f > 0 }.toSet().size
    val difficulty = if (c.bar != null || c.stretch > 0 || c.pos >= 5) 3 else if (nF >= 4 || c.pos > 1) 2 else 1
    return FretboardVoicing(
        id = "${inst.name.lowercase()}-${ROOT_NAMES[root]}-$qKey-v$idx", label = c.label, position = c.pos, fretSpan = 4,
        frets = c.fr.toList(), fingers = fingers, rootString = rootString,
        barre = if (c.bar != null) FretBarre(c.bar.fret, c.bar.a, c.bar.b, 1) else null,
        midiNotes = c.midi.toList().sorted(), strumMidi = c.midi.toList(), difficulty = difficulty, inversion = c.inv, stretch = c.stretch,
    )
}

// Tier ladder: natural reach first, then a 1-fret reach, then inversions, then higher frets, finally no-root shapes.
fun getFretVoicings(inst: ChordInstrumentId, root: Int, qKey: String, cap: Int = 16): List<FretboardVoicing> {
    val m: Int = when (inst) { ChordInstrumentId.BASS -> 2; ChordInstrumentId.UKULELE -> 1; else -> 0 }
    val hi = FRET_CONFIG.getValue(inst).maxFret + 3
    var r = solve(inst, root, qKey, m, 0, SolveOptions(cap = cap.toDouble()))
    if (r.isEmpty()) r = solve(inst, root, qKey, m, 1, SolveOptions(cap = cap.toDouble()))
    if (r.isEmpty()) r = solve(inst, root, qKey, 1, 1, SolveOptions(cap = cap.toDouble()))
    if (r.isEmpty()) r = solve(inst, root, qKey, 1, 1, SolveOptions(cap = cap.toDouble(), maxFret = hi))
    if (r.isEmpty()) r = solve(inst, root, qKey, 1, 1, SolveOptions(cap = cap.toDouble(), maxFret = hi, noRoot = true))
    if (inst == ChordInstrumentId.BASS && r.isNotEmpty() && r.size < 6 && cap >= 6) {
        // too few shapes: top up with inversions and higher positions (still fully validated)
        val have = r.map { c -> c.fr.joinToString(",") }.toSet()
        val extra = solve(inst, root, qKey, 1, 0, SolveOptions(cap = Double.POSITIVE_INFINITY, maxFret = hi))
            .filter { c -> c.fr.joinToString(",") !in have }
        r = r + extra.take((cap - r.size).coerceAtLeast(0)) // appended after the root-lowest shapes, so voicings[0] stays root-first
    }
    if (inst == ChordInstrumentId.BASS && r.isNotEmpty() && r[0].inv && r[0].pos > 2)
        r = r.sortedWith(compareBy({ if (it.inv) 1 else 0 }, { it.pos }, { it.score })) // root-lowest shapes lead
    return r.mapIndexed { i, c -> toPublic(c, inst, root, qKey, i) }
}
