package com.jason.pulse

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

@Composable
fun LibraryScreen() {
    val pages = listOf("Songs", "Albums", "Artists", "Folders", "Genres")
    val context = androidx.compose.ui.platform.LocalContext.current
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Title("Library", Modifier.weight(1f))
            if (Library.scanning) Text("Scanning…", color = colors.secondary, fontSize = 13.sp, modifier = Modifier.padding(end = 12.dp))
            IconBtn(Icons.Filled.Refresh, "Rescan") { Library.refresh(context.applicationContext) }
        }
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            pages.forEachIndexed { i, name -> Chip(name, Nav.libraryPage == i) { Nav.libraryPage = i } }
        }
        when (Nav.libraryPage) {
            0 -> SongsPage()
            1 -> AlbumsPage()
            2 -> ArtistsPage()
            3 -> FoldersPage()
            else -> GenresPage()
        }
    }
}

@Composable
fun SongsPage() {
    val songs = Library.songs
    val sort = Prefs.songSort
    val sorted = remember(Library.songs, sort, Store.playCounts) { Library.sorted(songs, sort) }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val letters = remember(sorted, sort) {
        if (sort == "title" || sort == "artist") sorted.map { Library.letterOf(it, sort) }.distinct() else emptyList()
    }
    val firstIndex = remember(sorted, sort) {
        val m = HashMap<Char, Int>()
        sorted.forEachIndexed { i, s -> m.getOrPut(Library.letterOf(s, sort)) { i } }
        m
    }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for ((key, label) in listOf("title" to "A-Z", "artist" to "Artist", "added" to "Newest", "duration" to "Longest", "plays" to "Most played")) {
                Chip(label, sort == key) { Prefs.updateSort(key) }
            }
        }
        if (songs.isEmpty()) {
            EmptyNote("No songs yet", if (Library.loaded) "Nothing found on this phone." else "Looking for your music…")
            return
        }
        Box(Modifier.fillMaxSize()) {
            LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = PaddingValues(bottom = BottomSpace)) {
                item { PlayShuffleRow(sorted) }
                items(sorted.size, key = { sorted[it].id }) { i ->
                    SongRow(sorted[i], { playList(sorted, i) })
                }
            }
            if (letters.size > 3 && sorted.size > 40) {
                AlphaIndex(
                    letters,
                    { ch -> firstIndex[ch]?.let { idx -> scope.launch { listState.scrollToItem(idx + 1) } } },
                    Modifier.align(Alignment.CenterEnd).padding(end = 2.dp).heightIn(max = 520.dp),
                )
            }
        }
    }
}

@Composable
fun AlphaIndex(letters: List<Char>, onSelect: (Char) -> Unit, modifier: Modifier = Modifier) {
    val select by rememberUpdatedState(onSelect)
    Column(
        modifier.width(22.dp).clip(RoundedCornerShape(11.dp)).background(colors.surface.copy(alpha = 0.7f))
            .pointerInput(letters) {
                detectVerticalDragGestures { change, _ ->
                    change.consume()
                    val i = (change.position.y / size.height * letters.size).toInt().coerceIn(0, letters.size - 1)
                    select(letters[i])
                }
            }
            .pointerInput(letters) {
                detectTapGestures { o ->
                    val i = (o.y / size.height * letters.size).toInt().coerceIn(0, letters.size - 1)
                    select(letters[i])
                }
            }
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceEvenly,
    ) {
        for (c in letters) Text(c.toString(), color = colors.accent, fontSize = 10.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun AlbumsPage() {
    val albums = remember(Library.albums) { Library.albums.sortedBy { it.title.lowercase() } }
    if (albums.isEmpty()) {
        EmptyNote("No albums", "Albums appear when your songs have album names.", Icons.Filled.Album)
        return
    }
    val w = (LocalConfiguration.current.screenWidthDp.dp - 32.dp - 14.dp) / 2
    LazyVerticalGrid(
        GridCells.Fixed(2), Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = BottomSpace),
        horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        items(albums, key = { it.id }) { a ->
            CoverCard(a.coverSong, a.title, "${a.artist} · ${a.songs.size} songs", w) { Nav.push(Screen.Album(a.id)) }
        }
    }
}

@Composable
fun ArtistsPage() {
    val artists = remember(Library.artists) { Library.artists.sortedBy { it.name.lowercase() } }
    if (artists.isEmpty()) {
        EmptyNote("No artists", "Artists appear when your songs have artist names.", Icons.Filled.Person)
        return
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = BottomSpace)) {
        items(artists, key = { it.name }) { a ->
            Row(Modifier.fillMaxWidth().tap { Nav.push(Screen.ArtistOf(a.name)) }.padding(horizontal = 20.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                ArtistImage(a.name, 56.dp)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(a.name, color = colors.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("${a.songs.size} songs · ${a.albums} albums", color = colors.secondary, fontSize = 13.sp)
                }
                Icon(Icons.Filled.KeyboardArrowRight, null, tint = colors.secondary)
            }
        }
    }
}

@Composable
fun FoldersPage() {
    val folders = Library.folders
    if (folders.isEmpty()) {
        EmptyNote("No folders", "Folders with music in them show up here, for example Download or WhatsApp.", Icons.Filled.Folder)
        return
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = BottomSpace)) {
        items(folders, key = { it.path }) { f ->
            Row(Modifier.fillMaxWidth().tap { Nav.push(Screen.FolderOf(f.path)) }.padding(start = 20.dp, end = 6.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(52.dp).clip(RoundedCornerShape(12.dp)).background(colors.surface), contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.Folder, null, tint = colors.accent, modifier = Modifier.size(28.dp))
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(f.name, color = colors.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("${f.songs.size} songs · ${f.path}", color = colors.secondary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                IconBtn(Icons.Filled.VisibilityOff, "Hide folder", tint = colors.secondary, size = 40.dp, iconSize = 20.dp) {
                    Sheets.confirm = Sheets.Confirm("Hide ${f.name}?", "Songs in this folder will not show in Pulse. You can show it again in Settings.", "Hide") {
                        Prefs.updateHidden(Prefs.hiddenFolders + f.path)
                        Library.refresh(PulseEngine.app)
                    }
                }
            }
        }
    }
}

@Composable
fun GenresPage() {
    val genres = Library.genres
    if (genres.isEmpty()) {
        EmptyNote("No genres", "Genres appear when your songs have genre tags.", Icons.Filled.GraphicEq)
        return
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = BottomSpace)) {
        items(genres, key = { it.first }) { (name, list) ->
            val (a, b) = Artwork.placeholderColors(name.hashCode().toLong())
            Row(Modifier.fillMaxWidth().tap { Nav.push(Screen.GenreOf(name)) }.padding(horizontal = 20.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(52.dp).clip(CircleShape).background(Brush.linearGradient(listOf(a, b))), contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.GraphicEq, null, tint = Color.White, modifier = Modifier.size(26.dp))
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(name, color = colors.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    Text("${list.size} songs", color = colors.secondary, fontSize = 13.sp)
                }
                Icon(Icons.Filled.KeyboardArrowRight, null, tint = colors.secondary)
            }
        }
    }
}
