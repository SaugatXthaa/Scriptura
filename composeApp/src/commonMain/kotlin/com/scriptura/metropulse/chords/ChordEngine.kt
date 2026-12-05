package com.scriptura.metropulse.chords

/* Chord voicing engine — ported from the web app's chordVoicings.js: a DFS
 * over the fretboard that finds every playable shape (≤4 fingers, 5-fret
 * window, pitch-class mask must be exactly covered), scored best-first. */

data class ChordType(val id: String, val suffix: String, val label: String, val intervals: List<Int>)

val CHORD_TYPES: List<ChordType> = listOf(
    ChordType("major", "", "major", listOf(0, 4, 7)),
    ChordType("minor", "m", "minor", listOf(0, 3, 7)),
    ChordType("5", "5", "5", listOf(0, 7)),
    ChordType("7", "7", "7", listOf(0, 4, 7, 10)),
    ChordType("maj7", "maj7", "maj7", listOf(0, 4, 7, 11)),
    ChordType("m7", "m7", "m7", listOf(0, 3, 7, 10)),
    ChordType("sus4", "sus4", "sus4", listOf(0, 5, 7)),
    ChordType("sus2", "sus2", "sus2", listOf(0, 2, 7)),
    ChordType("dim", "dim", "dim", listOf(0, 3, 6)),
    ChordType("aug", "aug", "aug", listOf(0, 4, 8)),
    ChordType("6", "6", "6", listOf(0, 4, 7, 9)),
    ChordType("m6", "m6", "m6", listOf(0, 3, 7, 9)),
    ChordType("add9", "add9", "add9", listOf(0, 4, 7, 2)),
    ChordType("m7b5", "m7b5", "m7b5", listOf(0, 3, 6, 10)),
)

fun chordType(id: String): ChordType = CHORD_TYPES.firstOrNull { it.id == id } ?: CHORD_TYPES[0]

data class ChordInstrument(val id: String, val label: String, val open: List<Int>?)

val CHORD_INSTRUMENTS: List<ChordInstrument> = listOf(
    ChordInstrument("guitar", "Guitar", listOf(40, 45, 50, 55, 59, 64)),
    ChordInstrument("ukulele", "Ukulele", listOf(69, 64, 60, 67)),
    ChordInstrument("bass", "Bass", listOf(28, 33, 38, 43)),
    ChordInstrument("piano", "Piano", null),
)

fun chordInstrument(id: String): ChordInstrument =
    CHORD_INSTRUMENTS.firstOrNull { it.id == id } ?: CHORD_INSTRUMENTS[0]

val NOTE_NAMES = listOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")
private val FLAT_TO_SHARP = mapOf("Db" to "C#", "Eb" to "D#", "Gb" to "F#", "Ab" to "G#", "Bb" to "A#")

/** One playable chord shape. frets: per-string fret (-1 = muted), 1-based
 *  finger assignment per sounding string (0 = open), baseFret for display. */
data class Voicing(
    val frets: List<Int>,
    val fingers: List<Int>,
    val barre: Int?,
    val baseFret: Int,
    val posName: String?,
    val pianoMidis: List<Int>?,   // piano voicings only
)

private fun noteIndex(root: String): Int {
    val norm = FLAT_TO_SHARP[root.trim()] ?: root.trim()
    return NOTE_NAMES.indexOf(norm)
}

/** Chord display name, e.g. "C", "Am7", "F#maj7". */
fun chordName(root: String, typeId: String): String = root + chordType(typeId).suffix

/** All playable positions of one chord, best first (cached per key). */
private val voiceCache = mutableMapOf<String, List<Voicing>>()

fun allVoicings(instId: String, root: String, typeId: String, maxResults: Int = 7): List<Voicing> {
    val t = chordType(typeId)
    val inst = chordInstrument(instId)
    val rootPc = noteIndex(root)
    if (rootPc < 0) return emptyList()
    val key = "$instId:$root:$typeId"
    voiceCache[key]?.let { return it }

    val out: List<Voicing> = if (inst.open == null) {
        // Piano: root position + 1st + 2nd inversion, octave-folded into C3..C5.
        fun shiftFit(arr: List<Int>): List<Int> {
            var a = arr.sorted()
            var guard = 0
            while (a.max() > 72 && guard++ < 4) a = a.map { it - 12 }
            guard = 0
            while (a.min() < 48 && guard++ < 6) a = a.map { it + 12 }
            return a
        }
        val ivs = t.intervals.sorted()
        val rootPos = shiftFit(ivs.map { 60 + rootPc + it })
        fun rot(a: List<Int>, k: Int): List<Int> = a.drop(k) + a.take(k).map { it + 12 }
        val inv1 = shiftFit(rot(rootPos, 1))
        val inv2 = shiftFit(rot(rootPos, 2))
        val seenV = mutableSetOf<String>()
        listOf("Root position" to rootPos, "1st inversion" to inv1, "2nd inversion" to inv2)
            .mapNotNull { (nm, arr) ->
                if (!seenV.add(arr.joinToString(","))) return@mapNotNull null
                Voicing(emptyList(), emptyList(), null, 1, nm, arr)
            }
    } else {
        fretboardVoicings(inst.open, rootPc, t.intervals, maxResults)
    }
    voiceCache[key] = out
    return out
}

private data class Raw(val frets: IntArray, val score: Int)

private fun fretboardVoicings(open: List<Int>, rootPc: Int, intervals: List<Int>, maxResults: Int): List<Voicing> {
    val n = open.size
    val maxFret = 16
    val mask = intervals.fold(0) { m, i -> m or (1 shl ((rootPc + i) % 12)) }
    val pcBits = open.map { 1 shl (it % 12) }
    val minTones = maxOf(3, minOf(4, intervals.size))
    val results = mutableListOf<Raw>()

    fun dfs(s: Int, str: Int, frets: IntArray, covered: Int, fretted: Set<Int>, lo: Int, hi: Int, muted: Int) {
        if (results.size > 900) return
        if (str == n) {
            if (covered != mask) return
            val sounding = frets.count { it >= 0 }
            if (sounding < minTones || fretted.size > 4) return
            if (frets[0] < 0) return // lowest string must sound
            results.add(Raw(frets.copyOf(), s * 10 + muted * 9 + (hi - lo)))
            return
        }
        // muted (never mute the lowest string)
        if (str > 0) dfs(s, str + 1, frets, covered, fretted, lo, hi, muted + 1)
        // open string
        run {
            val nf = frets.copyOf(); nf[str] = 0
            dfs(s, str + 1, nf, covered or pcBits[str], fretted, lo, hi, muted)
        }
        // fretted inside the [s, s+4] window
        var f = s
        while (f <= s + 4 && f <= maxFret) {
            val bit = 1 shl ((open[str] + f) % 12)
            val gained = (covered and bit) != bit
            if (covered != mask || gained) {
                val nft = fretted + f
                if (nft.size <= 4) {
                    val nf = frets.copyOf(); nf[str] = f
                    dfs(s, str + 1, nf, covered or bit, nft, minOf(lo, f), maxOf(hi, f), muted)
                }
            }
            f++
        }
    }

    var s = 1
    while (s <= 12 && results.size < maxResults * 4) {
        for (ri in 0 until n) {
            val diff = ((rootPc - (open[ri] % 12)) % 12 + 12) % 12
            val cands = mutableListOf<Int>()
            if (diff == 0) cands.add(0) // open root
            var rf = maxOf(diff, s)
            while (rf <= minOf(s + 4, maxFret)) {
                if (rf > 0) cands.add(rf)
                rf += 12
            }
            cands.forEach { rfCand ->
                val frets = IntArray(n) { -1 }
                frets[ri] = rfCand
                dfs(s, 0, frets, 1 shl rootPc, if (rfCand > 0) setOf(rfCand) else emptySet(), rfCand.takeIf { it > 0 } ?: s, rfCand.takeIf { it > 0 } ?: s, 0)
            }
        }
        s++
    }

    // dedupe by shape, score best-first, then assign fingers
    val seen = mutableSetOf<String>()
    return results
        .filter { r -> seen.add(r.frets.joinToString(",")) }
        .sortedBy { it.score }
        .take(maxResults)
        .map { r -> assignFingers(r.frets.toList()) }
}

/** 1-based finger numbers per string (-1/0 stay), plus the barre fret. */
private fun assignFingers(frets: List<Int>): Voicing {
    val byF = LinkedHashMap<Int, MutableList<Int>>()
    frets.forEachIndexed { i, f -> if (f > 0) byF.getOrPut(f) { mutableListOf() }.add(i) }
    val distinct = byF.keys.sorted()
    val fingers = IntArray(frets.size)
    distinct.forEachIndexed { gi, f ->
        val fing = if (byF[f]!!.size >= 2 && gi == 0 && distinct.size > 1) 1 else minOf(4, gi + 1)
        byF[f]!!.forEach { fingers[it] = fing }
    }
    val barre = if (distinct.size > 1 && (byF[distinct[0]]?.size ?: 0) >= 2) distinct[0] else null
    return Voicing(frets, fingers.toList(), barre, 1, null, null)
}
