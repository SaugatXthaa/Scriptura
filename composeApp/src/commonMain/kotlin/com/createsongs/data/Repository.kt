package com.createsongs.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Small text files in the app's private storage. [write] must be atomic. */
interface FileStore {
    fun read(name: String): String?
    fun write(name: String, text: String)
}

@Serializable
private data class Library(
    val songs: List<Song> = emptyList(),
    /** Unsaved edits of saved songs, by song id. */
    val drafts: Map<String, Song> = emptyMap(),
    val display: Display = Display(),
    val extras: Map<String, Extras> = emptyMap(),
    val collections: List<String> = emptyList(),
)

class Repository(private val files: FileStore) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    /** True when the songs exist but couldn't be read: nothing is written then. */
    private var blocked = false
    private var library by mutableStateOf(load())

    /** Set when reading or writing fails, so the UI can say so. */
    var error by mutableStateOf(if (blocked) BLOCKED else null)

    val songs: List<Song> get() = library.songs
    val display: Display get() = library.display

    private fun load(): Library {
        val text = try {
            files.read(FILE)
        } catch (e: Exception) {
            blocked = true
            null
        } ?: return Library()
        return try {
            json.decodeFromString(Library.serializer(), text)
        } catch (e: Exception) {
            // Keep the unreadable file instead of overwriting the user's songs.
            files.write("library-unreadable-${now()}.json", text)
            Library()
        }
    }

    private fun commit(next: Library) {
        if (next == library) return
        library = next
        if (blocked) {
            error = BLOCKED
            return
        }
        error = try {
            files.write(FILE, json.encodeToString(Library.serializer(), next))
            null
        } catch (e: Exception) {
            "Couldn't save: ${e.message}"
        }
    }

    fun song(id: String): Song? = library.songs.firstOrNull { it.id == id }
    fun draft(id: String): Song? = library.drafts[id]

    /** Insert, or override the song with the same id, and drop its draft. */
    fun save(song: Song, keepVersion: Boolean = false) {
        val old = song(song.id)
        if (old != null && old.sameContent(song)) return discardDraft(song.id)
        val stamped = song.copy(updatedAt = now())
        val songs = if (old == null) library.songs + stamped
        else library.songs.map { if (it.id == song.id) stamped else it }
        var extras = library.extras
        if (old != null && keepVersion) {
            val kept = extras(song.id)
            extras = extras + (song.id to kept.copy(versions = (listOf(Version(old.updatedAt, old)) + kept.versions).take(20)))
        }
        commit(library.copy(songs = songs, drafts = library.drafts - song.id, extras = extras))
    }

    fun saveDraft(song: Song) {
        if (song(song.id)?.sameContent(song) == true) discardDraft(song.id)
        else commit(library.copy(drafts = library.drafts + (song.id to song)))
    }

    fun discardDraft(id: String) = commit(library.copy(drafts = library.drafts - id))

    fun delete(id: String) = commit(
        library.copy(
            songs = library.songs.filterNot { it.id == id },
            drafts = library.drafts - id,
            extras = library.extras - id,
        ),
    )

    fun extras(id: String): Extras = library.extras[id] ?: Extras()
    fun setExtras(id: String, extras: Extras) = commit(library.copy(extras = library.extras + (id to extras)))

    val collections: List<String> get() = library.collections

    fun addCollection(name: String) {
        if (name.isNotBlank() && name !in library.collections) commit(library.copy(collections = library.collections + name))
    }

    fun deleteCollection(name: String) = commit(
        library.copy(
            collections = library.collections - name,
            extras = library.extras.mapValues { (_, e) -> e.copy(collections = e.collections - name) },
        ),
    )

    fun setDisplay(display: Display) = commit(library.copy(display = display))

    private companion object {
        const val FILE = "library.json"
        const val BLOCKED = "Couldn't read your saved songs, so changes won't be saved. Restart the app."
    }
}
