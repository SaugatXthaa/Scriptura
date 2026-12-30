package com.createsongs.data

import com.createsongs.theory.Chord
import com.createsongs.theory.Key
import com.createsongs.theory.chordsIn
import com.createsongs.theory.transposeText
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlin.random.Random
// Scriptura build note: the standalone project used kotlin.time.Clock (a
// Kotlin 2.1+ stdlib API); this app compiles on Kotlin 2.0.21, whose
// identical Clock.System lives in kotlinx.datetime — same now() semantics.
import kotlinx.datetime.Clock

fun newId(): String = Random.nextLong().toULong().toString(36)
fun now(): Long = Clock.System.now().toEpochMilliseconds()

@Serializable
enum class Link { None, Hammer, Pull, Slide }

@Serializable
enum class SlideIn { None, Up, Down }

@Serializable
enum class Harmonic { None, Natural, Artificial }

/** One note on one string. Bends are in whole steps: 0.5 half, 1 full, 1.5 = three frets. */
@Serializable
data class TabNote(
    val fret: Int,
    /** How this note is reached from the previous note on the same string. */
    val link: Link = Link.None,
    val slideIn: SlideIn = SlideIn.None,
    val bend: Float = 0f,
    val release: Boolean = false,
    /** Keep bending a little further after the bend. */
    val push: Boolean = false,
    val vibrato: Boolean = false,
    val palmMute: Boolean = false,
    val harmonic: Harmonic = Harmonic.None,
    val dead: Boolean = false,
    /** Extra steps the note keeps ringing. */
    val hold: Int = 0,
)

/** One time step (an eighth note). [cells] go from the lowest string to the highest. */
@Serializable
data class TabColumn(val cells: List<TabNote?>, val bar: Boolean = false) {
    val isEmpty: Boolean get() = cells.all { it == null }

    companion object {
        fun empty(strings: Int) = TabColumn(List(strings) { null })
    }
}

@Serializable
data class Recording(val id: String, val file: String, val name: String, val seconds: Int, val createdAt: Long)

@Serializable
data class Comment(val id: String, val text: String, val createdAt: Long)

@Serializable
data class Version(val savedAt: Long, val song: Song)

/** Things attached to a song that apply at once, outside the edit/Save cycle. */
@Serializable
data class Extras(
    val recordings: List<Recording> = emptyList(),
    val comments: List<Comment> = emptyList(),
    val collections: List<String> = emptyList(),
    val versions: List<Version> = emptyList(),
)

@Serializable
sealed class Block {
    abstract val id: String

    @Serializable
    @SerialName("section")
    data class Section(override val id: String = newId(), val label: String, val text: String = "") : Block()

    /** [strings] and [midi] go from the lowest string to the highest, like each column's cells. */
    @Serializable
    @SerialName("tab")
    data class Tab(
        override val id: String = newId(),
        val strings: List<String>,
        val midi: List<Int>,
        val columns: List<TabColumn>,
    ) : Block()
}

@Serializable
enum class Instrument { Guitar, Ukulele, Piano, Mandolin }

@Serializable
data class Song(
    val id: String = newId(),
    val title: String,
    val artist: String = "",
    val blocks: List<Block> = listOf(Block.Section(label = "Verse")),
    /** Chosen key ("Gm"); null means detect it from the chords. */
    val key: String? = null,
    val transpose: Int = 0,
    val capo: Int = 0,
    val bpm: Int = 100,
    val signature: String = "4/4",
    val instrument: Instrument = Instrument.Guitar,
    val tuning: String = "Standard",
    val notes: String = "",
    val createdAt: Long = now(),
    val updatedAt: Long = now(),
) {
    val sections: List<Block.Section> get() = blocks.filterIsInstance<Block.Section>()
    fun chords(): List<Chord> = sections.flatMap { chordsIn(it.text) }
    fun effectiveKey(): Key? = Key.fromShort(key) ?: Key.suggest(chords(), 1).firstOrNull()
    val beatsPerBar: Int get() = signature.substringBefore('/').toIntOrNull()?.coerceIn(1, 16) ?: 4

    /** "Verse 1", "Verse 2", "Chorus", "Chorus 2". */
    fun heading(section: Block.Section): String {
        // A blank label continues the text after a tab block, without a new header.
        if (section.label.isEmpty()) return ""
        val same = sections.filter { it.label == section.label }
        val index = same.indexOfFirst { it.id == section.id } + 1
        return if (section.label == "Verse" || index > 1) "${section.label} $index" else section.label
    }

    /** Equal apart from the save timestamp. */
    fun sameContent(other: Song): Boolean = copy(updatedAt = other.updatedAt) == other

    fun replace(block: Block): Song = copy(blocks = blocks.map { if (it.id == block.id) block else it })

    fun remove(id: String): Song {
        val left = blocks.filterNot { it.id == id }
        return copy(blocks = left.ifEmpty { listOf(Block.Section(label = "Verse")) })
    }

    fun insertAfter(id: String, block: Block): Song {
        val index = blocks.indexOfFirst { it.id == id }
        val at = if (index < 0) blocks.size else index + 1
        return copy(blocks = blocks.take(at) + block + blocks.drop(at))
    }

    fun transposedBy(delta: Int): Song {
        val target = (transpose + delta).coerceIn(-11, 11)
        val step = target - transpose
        if (step == 0) return this
        val newKey = effectiveKey()?.transpose(step)
        return copy(
            transpose = target,
            key = if (key != null) newKey?.short else null,
            blocks = blocks.map {
                if (it is Block.Section) it.copy(text = transposeText(it.text, step, newKey?.preferFlats)) else it
            },
        )
    }
}

@Serializable
enum class TextSize { Small, Medium, Large }

@Serializable
data class Display(
    val textSize: TextSize = TextSize.Medium,
    val syllableCounts: Boolean = true,
    val rhymeColors: Boolean = false,
    val diagramsAbove: Boolean = false,
    val sortByTitle: Boolean = false,
)
