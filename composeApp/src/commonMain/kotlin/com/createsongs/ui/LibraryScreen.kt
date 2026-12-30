package com.createsongs.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.createsongs.data.Song
import com.createsongs.data.newId

private sealed class LibrarySheet {
    data object New : LibrarySheet()
    data object Import : LibrarySheet()
    data class Rename(val song: Song) : LibrarySheet()
    data class Delete(val song: Song) : LibrarySheet()
    data object Collections : LibrarySheet()
    data class Use(val tool: Tool, val song: Song) : LibrarySheet()
}

@Composable
fun LibraryScreen(app: AppState) {
    val repo = app.repo
    var sheet by remember { mutableStateOf<LibrarySheet?>(null) }
    var search by remember { mutableStateOf<String?>(null) }
    var sortMenu by remember { mutableStateOf(false) }
    var addMenu by remember { mutableStateOf(false) }
    var rowMenu by remember { mutableStateOf<String?>(null) }
    var collection by remember { mutableStateOf<String?>(null) }
    var failure by remember { mutableStateOf<String?>(null) }

    OnBack(app) {
        when {
            sheet != null -> { sheet = null; true }
            search != null -> { search = null; true }
            else -> false
        }
    }

    val query = search.orEmpty().trim()
    val songs = repo.songs
        .filter { it.title.contains(query, true) || it.artist.contains(query, true) }
        .filter { song -> collection == null || collection in repo.extras(song.id).collections }
        .let { list ->
            if (repo.display.sortByTitle) list.sortedBy { it.title.lowercase() }
            else list.sortedByDescending { it.updatedAt }
        }

    var busy by remember { mutableStateOf(false) }
    fun finished(added: List<Song>, fromPicture: Boolean, error: String?) {
        busy = false
        failure = error
        if (error != null) {
            sheet = LibrarySheet.Import
            return
        }
        added.forEach { repo.save(it) }
        sheet = null
        added.singleOrNull()?.let {
            if (fromPicture) app.checkSong = it.id
            app.screen = Screen.View(it.id)
        }
    }
    fun imported(name: String, content: ByteArray) {
        busy = true
        app.readFile(name, content, ::finished)
    }
    fun photographed(images: List<ByteArray>) {
        if (images.isEmpty()) return
        busy = true
        app.readPictures(images, isPdf = false, "Imported song", ::finished)
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.weight(1f).clickable { sheet = LibrarySheet.Collections }, verticalAlignment = Alignment.CenterVertically) {
                    T("☰", size = 18.sp)
                    T(collection ?: "All songs", Modifier.padding(start = 12.dp), size = 17.sp, weight = FontWeight.Bold, maxLines = 1)
                }
                IconButton(Glyph.Search) { search = if (search == null) "" else null }
                Box {
                    IconButton(Glyph.More) { sortMenu = true }
                    if (sortMenu) Menu({ sortMenu = false }) {
                        MenuItem("Sort by last edited") { repo.setDisplay(repo.display.copy(sortByTitle = false)); sortMenu = false }
                        MenuItem("Sort by title") { repo.setDisplay(repo.display.copy(sortByTitle = true)); sortMenu = false }
                        MenuItem("Perform these songs") {
                            sortMenu = false
                            if (songs.isNotEmpty()) app.screen = Screen.Perform(songs.map { it.id }, 0)
                        }
                        MenuItem("Download all songs") {
                            sortMenu = false
                            if (repo.songs.isNotEmpty()) app.downloadSongs(repo.songs)
                        }
                    }
                }
                Box {
                    Box(
                        Modifier.size(34.dp).clip(RoundedCornerShape(8.dp)).background(Palette.blue).clickable { addMenu = true },
                        Alignment.Center,
                    ) { Icon(Glyph.Plus, Color.White, 16.dp) }
                    if (addMenu) Menu({ addMenu = false }) {
                        MenuItem("New song") { addMenu = false; sheet = LibrarySheet.New }
                        MenuItem("Import songs") { addMenu = false; failure = null; sheet = LibrarySheet.Import }
                    }
                }
            }
            if (search != null) {
                Input(search.orEmpty(), { search = it }, "Search songs", Modifier.padding(horizontal = 16.dp))
            }

            Box(Modifier.weight(1f).fillMaxWidth()) {
                if (repo.songs.isEmpty()) {
                    Column(Modifier.fillMaxWidth().padding(top = 70.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            Modifier.size(42.dp).clip(RoundedCornerShape(10.dp)).background(Palette.blueSoft),
                            Alignment.Center,
                        ) { Icon(Glyph.Note, Palette.blue, 20.dp) }
                        Spacer(Modifier.height(16.dp))
                        T("Write your first song", size = 17.sp, weight = FontWeight.SemiBold)
                        Spacer(Modifier.height(20.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Btn("New song", filled = true, glyph = Glyph.Plus) { sheet = LibrarySheet.New }
                            Btn("Import songs") { failure = null; sheet = LibrarySheet.Import }
                        }
                    }
                } else {
                    LazyColumn(Modifier.fillMaxSize()) {
                        items(songs, key = { it.id }) { song ->
                            Row(
                                Modifier.fillMaxWidth().clickable { app.screen = Screen.View(song.id) }
                                    .padding(start = 16.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f)) {
                                    T(song.title, size = 16.sp, weight = FontWeight.Medium, maxLines = 1)
                                    val draft = if (repo.draft(song.id) != null) " · Unsaved changes" else ""
                                    T(timeAgo(song.updatedAt) + draft, size = 12.sp, color = Palette.muted)
                                }
                                Box {
                                    IconButton(Glyph.More, Palette.muted) { rowMenu = song.id }
                                    if (rowMenu == song.id) Menu({ rowMenu = null }, 220.dp) {
                                        MenuItem("Perform") {
                                            rowMenu = null
                                            app.screen = Screen.Perform(songs.map { it.id }, songs.indexOf(song))
                                        }
                                        MenuItem("Print / Download…") { rowMenu = null; sheet = LibrarySheet.Use(Tool.Export, song) }
                                        MenuItem("Add to collection…") { rowMenu = null; sheet = LibrarySheet.Use(Tool.Collections, song) }
                                        MenuItem("Rename") { rowMenu = null; sheet = LibrarySheet.Rename(song) }
                                        MenuItem("Make a copy") {
                                            rowMenu = null
                                            repo.save(song.copy(id = newId(), title = "${song.title} copy"))
                                        }
                                        MenuItem("Delete song", Palette.red) { rowMenu = null; sheet = LibrarySheet.Delete(song) }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // The "Create Songs" tab.
            Box(Modifier.fillMaxWidth().height(1.dp).background(Palette.line))
            Column(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(Glyph.Note, Palette.blue)
                T("Create Songs", size = 12.sp, color = Palette.blue, weight = FontWeight.SemiBold)
            }
        }

        when (val open = sheet) {
            LibrarySheet.New -> Sheet("New song", { sheet = null }) {
                NameForm("", "Untitled song", "Create song", { sheet = null }) { name ->
                    val song = Song(title = name.ifBlank { "Untitled song" })
                    repo.save(song)
                    app.screen = Screen.Editor(song.id, isNew = true)
                }
            }
            LibrarySheet.Import -> Sheet("Import songs", { sheet = null }) {
              Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState())) {
                var pasted by remember { mutableStateOf("") }
                T("Works offline. Choose several screenshots together for a long song.", size = 13.sp, color = Palette.muted)
                failure?.let { T(it, size = 13.sp, color = Palette.red) }
                Spacer(Modifier.height(12.dp))
                Btn("Photos or screenshots", Modifier.fillMaxWidth(), filled = true) {
                    if (!busy) app.platform.pickImages(::photographed)
                }
                Spacer(Modifier.height(8.dp))
                Btn("PDF, text or other file", Modifier.fillMaxWidth()) { if (!busy) app.platform.pickFile(::imported) }
                if (busy) T("Reading…", Modifier.padding(top = 8.dp), size = 13.sp, color = Palette.blue)
                Spacer(Modifier.height(12.dp))
                Input(pasted, { pasted = it }, "…or paste a song here", Modifier.height(90.dp), singleLine = false)
                Spacer(Modifier.height(10.dp))
                Btn("Import pasted text", Modifier.fillMaxWidth()) {
                    if (pasted.isNotBlank()) imported("Imported song", pasted.encodeToByteArray())
                }
              }
            }
            is LibrarySheet.Rename -> Sheet("Rename", { sheet = null }) {
                NameForm(open.song.title, "Untitled song", "Rename", { sheet = null }) { name ->
                    val title = name.ifBlank { open.song.title }
                    repo.draft(open.song.id)?.let { repo.saveDraft(it.copy(title = title)) }
                    repo.song(open.song.id)?.let { song ->
                        val draft = repo.draft(song.id)
                        repo.save(song.copy(title = title))
                        draft?.let { repo.saveDraft(it) }
                    }
                    sheet = null
                }
            }
            is LibrarySheet.Delete -> Sheet("Delete “${open.song.title}”?", { sheet = null }) {
                Btn("Delete song", Modifier.fillMaxWidth(), filled = true, color = Palette.red) {
                    app.deleteSong(open.song.id)
                    sheet = null
                }
                Spacer(Modifier.height(8.dp))
                Btn("Cancel", Modifier.fillMaxWidth()) { sheet = null }
            }
            LibrarySheet.Collections -> Sheet("Collections", { sheet = null }) {
                MenuItem("All songs", if (collection == null) Palette.blue else Palette.ink) { collection = null; sheet = null }
                var name by remember { mutableStateOf("") }
                repo.collections.forEach { each ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f)) {
                            MenuItem(each, if (collection == each) Palette.blue else Palette.ink) { collection = each; sheet = null }
                        }
                        IconButton(Glyph.Close, Palette.muted) {
                            if (collection == each) collection = null
                            repo.deleteCollection(each)
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Input(name, { name = it }, "New collection")
                Spacer(Modifier.height(8.dp))
                Btn("Create", Modifier.fillMaxWidth(), filled = true) {
                    repo.addCollection(name.trim())
                    name = ""
                }
            }
            is LibrarySheet.Use -> ToolSheet(app, open.tool, open.song, { sheet = null })
            null -> Unit
        }
    }
}

@Composable
fun NameForm(initial: String, placeholder: String, action: String, onCancel: () -> Unit, onDone: (String) -> Unit) {
    var name by remember { mutableStateOf(initial) }
    Input(name, { name = it }, placeholder)
    Spacer(Modifier.height(14.dp))
    Btn(action, Modifier.fillMaxWidth(), filled = true) { onDone(name.trim()) }
    Spacer(Modifier.height(8.dp))
    Btn("Cancel", Modifier.fillMaxWidth(), onClick = onCancel)
}
