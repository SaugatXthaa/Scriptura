package com.createsongs

import com.createsongs.theory.Chord
import com.createsongs.theory.Note
import kotlin.test.Test
import kotlin.test.assertEquals

/** Expected values were produced by running the tonaljs source from tonal-main.zip. */
class TonalParityTest {
    private val chordNotes = listOf(
        "C" to "C E G",
        "Cm" to "C Eb G",
        "C7" to "C E G Bb",
        "Cmaj7" to "C E G B",
        "Cm7b5" to "C Eb Gb Bb",
        "Cdim7" to "C Eb Gb Bbb",
        "Csus4" to "C F G",
        "Cadd9" to "C E G D",
        "C9" to "C E G Bb D",
        "C13" to "C E G Bb D A",
        "F#" to "F# A# C#",
        "F#m" to "F# A C#",
        "F#7" to "F# A# C# E",
        "F#maj7" to "F# A# C# E#",
        "F#m7b5" to "F# A C E",
        "F#dim7" to "F# A C Eb",
        "F#sus4" to "F# B C#",
        "F#add9" to "F# A# C# G#",
        "F#9" to "F# A# C# E G#",
        "F#13" to "F# A# C# E G# D#",
        "Bb" to "Bb D F",
        "Bbm" to "Bb Db F",
        "Bb7" to "Bb D F Ab",
        "Bbmaj7" to "Bb D F A",
        "Bbm7b5" to "Bb Db Fb Ab",
        "Bbdim7" to "Bb Db Fb Abb",
        "Bbsus4" to "Bb Eb F",
        "Bbadd9" to "Bb D F C",
        "Bb9" to "Bb D F Ab C",
        "Bb13" to "Bb D F Ab C G",
        "Eb" to "Eb G Bb",
        "Ebm" to "Eb Gb Bb",
        "Eb7" to "Eb G Bb Db",
        "Ebmaj7" to "Eb G Bb D",
        "Ebm7b5" to "Eb Gb Bbb Db",
        "Ebdim7" to "Eb Gb Bbb Dbb",
        "Ebsus4" to "Eb Ab Bb",
        "Ebadd9" to "Eb G Bb F",
        "Eb9" to "Eb G Bb Db F",
        "Eb13" to "Eb G Bb Db F C",
        "G#" to "G# B# D#",
        "G#m" to "G# B D#",
        "G#7" to "G# B# D# F#",
        "G#maj7" to "G# B# D# F##",
        "G#m7b5" to "G# B D F#",
        "G#dim7" to "G# B D F",
        "G#sus4" to "G# C# D#",
        "G#add9" to "G# B# D# A#",
        "G#9" to "G# B# D# F# A#",
        "G#13" to "G# B# D# F# A# E#",
        "A" to "A C# E",
        "Am" to "A C E",
        "A7" to "A C# E G",
        "Amaj7" to "A C# E G#",
        "Am7b5" to "A C Eb G",
        "Adim7" to "A C Eb Gb",
        "Asus4" to "A D E",
        "Aadd9" to "A C# E B",
        "A9" to "A C# E G B",
        "A13" to "A C# E G B F#",
    )

    private val transpositions = "C 1 Db;C 2 D;C 3 Eb;C 5 F;C 6 Gb;C 8 Ab;C 10 Bb;C 11 B;C# 1 D;C# 2 D#;C# 3 E;C# 5 F#;C# 6 G;C# 8 A;C# 10 B;C# 11 B#;Db 1 Ebb;Db 2 Eb;Db 3 Fb;Db 5 Gb;Db 6 Abb;Db 8 Bbb;Db 10 Cb;Db 11 C;D 1 Eb;D 2 E;D 3 F;D 5 G;D 6 Ab;D 8 Bb;D 10 C;D 11 C#;E 1 F;E 2 F#;E 3 G;E 5 A;E 6 Bb;E 8 C;E 10 D;E 11 D#;F 1 Gb;F 2 G;F 3 Ab;F 5 Bb;F 6 Cb;F 8 Db;F 10 Eb;F 11 E;F# 1 G;F# 2 G#;F# 3 A;F# 5 B;F# 6 C;F# 8 D;F# 10 E;F# 11 E#;G 1 Ab;G 2 A;G 3 Bb;G 5 C;G 6 Db;G 8 Eb;G 10 F;G 11 F#;Ab 1 Bbb;Ab 2 Bb;Ab 3 Cb;Ab 5 Db;Ab 6 Ebb;Ab 8 Fb;Ab 10 Gb;Ab 11 G;A 1 Bb;A 2 B;A 3 C;A 5 D;A 6 Eb;A 8 F;A 10 G;A 11 G#;Bb 1 Cb;Bb 2 C;Bb 3 Db;Bb 5 Eb;Bb 6 Fb;Bb 8 Gb;Bb 10 Ab;Bb 11 A;B 1 C;B 2 C#;B 3 D;B 5 E;B 6 F;B 8 G;B 10 A;B 11 A#"

    @Test
    fun chordNotesMatchTonal() {
        chordNotes.forEach { (symbol, expected) ->
            assertEquals(expected, Chord.parse(symbol)!!.notes.joinToString(" ") { it.name }, symbol)
        }
    }

    @Test
    fun transpositionMatchesTonal() {
        val steps = intArrayOf(0, 1, 1, 2, 2, 3, 4, 4, 5, 5, 6, 6)
        transpositions.split(';').forEach { row ->
            val (from, semitones, expected) = row.split(' ')
            val n = semitones.toInt()
            assertEquals(expected, Note.parse(from)!!.transpose(steps[n], n).name, row)
        }
    }
}
