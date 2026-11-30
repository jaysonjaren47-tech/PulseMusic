package com.jason.pulse

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** The shared look of every list of songs: back bar, big picture, Play and Shuffle, then the songs. */
@Composable
fun SongListPage(
    title: String,
    subtitle: String,
    songs: List<Song>,
    cover: @Composable () -> Unit,
    numbered: Boolean = false,
    trailing: @Composable RowScope.() -> Unit = {},
    emptyText: String = "No songs here yet.",
    extra: LazyListScope.() -> Unit = {},
) {
    Column(Modifier.fillMaxSize()) {
        BackBar(title, { Nav.pop() }, trailing)
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = BottomSpace)) {
            item {
                Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    cover()
                    Spacer(Modifier.height(14.dp))
                    Text(title, color = colors.text, fontSize = 24.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.height(4.dp))
                    Text(subtitle, color = colors.secondary, fontSize = 14.sp, textAlign = TextAlign.Center)
                }
            }
            if (songs.isNotEmpty()) item { PlayShuffleRow(songs) }
            extra()
            if (songs.isEmpty()) item { EmptyNote("Nothing here", emptyText) }
            itemsIndexed(songs, key = { i, s -> "${s.id}_$i" }) { i, s ->
                SongRow(s, { playList(songs, i) }, number = if (numbered) i + 1 else null, showArt = !numbered)
            }
        }
    }
}

private fun summary(songs: List<Song>): String =
    "${songs.size} songs · ${formatLong(songs.sumOf { it.durationMs })}"

@Composable
fun AlbumScreen(id: Long) {
    val album = Library.albums.firstOrNull { it.id == id }
    if (album == null) {
        LaunchedEffect(Unit) { Nav.pop() }
        return
    }
    SongListPage(
        album.title,
        album.artist + (if (album.year > 0) " · ${album.year}" else "") + " · " + summary(album.songs),
        album.songs,
        { CoverImage(album.coverSong, 220.dp, 22.dp) },
        numbered = true,
    )
}

@Composable
fun ArtistScreen(name: String) {
    val key = name.trim().lowercase()
    val artist = Library.artists.firstOrNull { it.name.trim().lowercase() == key }
    if (artist == null) {
        LaunchedEffect(Unit) { Nav.pop() }
        return
    }
    val albums = remember(artist) { Library.albums.filter { it.artist.trim().lowercase() == key || it.songs.any { s -> s.artistKey == key } } }
    SongListPage(
        artist.name, "${artist.albums} albums · " + summary(artist.songs), artist.songs,
        { ArtistImage(artist.name, 170.dp) },
    ) {
        if (albums.size > 1) {
            item { SectionHeader("Albums") }
            item {
                LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    items(albums, key = { it.id }) { a -> CoverCard(a.coverSong, a.title, "${a.songs.size} songs", 130.dp) { Nav.push(Screen.Album(a.id)) } }
                }
            }
            item { SectionHeader("Songs") }
        }
    }
}

@Composable
fun FolderScreen(path: String) {
    val folder = Library.folders.firstOrNull { it.path == path }
    if (folder == null) {
        LaunchedEffect(Unit) { Nav.pop() }
        return
    }
    val songs = remember(folder) { folder.songs.sortedBy { it.title.lowercase() } }
    SongListPage(
        folder.name, summary(songs) + "\n" + folder.path, songs,
        {
            Box(Modifier.size(150.dp).clip(RoundedCornerShape(26.dp)).background(colors.surface), contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.Folder, null, tint = colors.accent, modifier = Modifier.size(80.dp))
            }
        },
    )
}

@Composable
fun GenreScreen(name: String) {
    val songs = Library.genres.firstOrNull { it.first == name }?.second
    if (songs == null) {
        LaunchedEffect(Unit) { Nav.pop() }
        return
    }
    val (a, b) = Artwork.placeholderColors(name.hashCode().toLong())
    SongListPage(
        name, summary(songs), songs,
        {
            Box(Modifier.size(150.dp).clip(RoundedCornerShape(26.dp)).background(Brush.linearGradient(listOf(a, b))), contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.GraphicEq, null, tint = Color.White, modifier = Modifier.size(70.dp))
            }
        },
    )
}

@Composable
fun SmartScreen(key: String) {
    val songs = remember(key, Library.songs, Store.playCounts, Store.lastPlayed, Store.favorites) { Smart.songs(key) }
    val (a, b) = Artwork.placeholderColors(Smart.keys.indexOf(key).toLong() + 1)
    SongListPage(
        Smart.title(key), Smart.subtitle(key) + " · " + summary(songs), songs,
        {
            Box(Modifier.size(150.dp).clip(RoundedCornerShape(26.dp)).background(Brush.linearGradient(listOf(a, b))), contentAlignment = Alignment.Center) {
                Icon(Smart.icon(key), null, tint = Color.White, modifier = Modifier.size(70.dp))
            }
        },
        emptyText = "This list fills up as you listen.",
    )
}

@Composable
fun FavoritesScreen() {
    val songs = remember(Store.favorites, Library.songs) { Library.songs.filter { Store.isFavorite(it.id) }.sortedBy { it.title.lowercase() } }
    SongListPage(
        "Favourites", summary(songs), songs,
        {
            Box(
                Modifier.size(150.dp).clip(RoundedCornerShape(26.dp))
                    .background(Brush.linearGradient(listOf(Color(0xFFFF5E7E), Color(0xFFFF2D55)))),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Filled.Favorite, null, tint = Color.White, modifier = Modifier.size(70.dp)) }
        },
        emptyText = "Tap the heart on any song to keep it here.",
    )
}

@Composable
fun RecentScreen() {
    val songs = remember(Store.lastPlayed, Library.songs) {
        Store.lastPlayed.entries.sortedByDescending { it.value }.take(100).mapNotNull { Library.song(it.key) }
    }
    SongListPage(
        "Recently Played", summary(songs), songs,
        {
            Box(Modifier.size(150.dp).clip(RoundedCornerShape(26.dp)).background(colors.surface), contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.History, null, tint = colors.accent, modifier = Modifier.size(70.dp))
            }
        },
        emptyText = "Songs you play show up here.",
    )
}

// ---- playlists ---------------------------------------------------------------------------------

@Composable
fun PlaylistScreen(id: Long) {
    val playlist = Store.playlists.firstOrNull { it.id == id }
    if (playlist == null) {
        LaunchedEffect(Unit) { Nav.pop() }
        return
    }
    var editing by remember { mutableStateOf(false) }
    val songs = Library.songs(playlist.songIds)
    Column(Modifier.fillMaxSize()) {
        BackBar(
            playlist.name, { Nav.pop() },
            {
                IconBtn(if (editing) Icons.Filled.Check else Icons.Filled.Edit, "Edit order") { editing = !editing }
                IconBtn(Icons.Filled.Delete, "Delete playlist", tint = Color(0xFFFF453A)) {
                    Sheets.confirm = Sheets.Confirm("Delete ${playlist.name}?", "The songs stay on your phone.", "Delete") {
                        Store.deletePlaylist(id)
                    }
                }
            },
        )
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = BottomSpace)) {
            item {
                Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    CoverImage(songs.firstOrNull(), 190.dp, 22.dp)
                    Spacer(Modifier.height(14.dp))
                    Text(
                        playlist.name, color = colors.text, fontSize = 24.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.tap {
                            Sheets.prompt = Sheets.Prompt("Rename playlist", playlist.name, "Save") { Store.renamePlaylist(id, it) }
                        },
                    )
                    Text(summary(songs) + "  ·  tap the name to rename", color = colors.secondary, fontSize = 13.sp)
                }
            }
            if (songs.isNotEmpty()) item { PlayShuffleRow(songs) }
            if (songs.isEmpty()) item { EmptyNote("Empty playlist", "Open a song's menu and choose Add to playlist.") }
            itemsIndexed(songs, key = { i, s -> "${s.id}_$i" }) { i, s ->
                if (!editing) {
                    SongRow(s, { playList(songs, i) })
                } else {
                    Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 4.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        CoverImage(s, 46.dp, 10.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(s.title, color = colors.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(s.artist, color = colors.secondary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        IconBtn(Icons.Filled.KeyboardArrowUp, "Move up", size = 38.dp) {
                            if (i > 0) Store.setPlaylistOrder(id, swap(songs.map { it.id }, i, i - 1))
                        }
                        IconBtn(Icons.Filled.KeyboardArrowDown, "Move down", size = 38.dp) {
                            if (i < songs.size - 1) Store.setPlaylistOrder(id, swap(songs.map { it.id }, i, i + 1))
                        }
                        IconBtn(Icons.Filled.Close, "Remove", tint = Color(0xFFFF453A), size = 38.dp) { Store.removeFromPlaylist(id, s.id) }
                    }
                }
            }
        }
    }
}

private fun swap(list: List<Long>, a: Int, b: Int): List<Long> {
    val m = list.toMutableList()
    val t = m[a]
    m[a] = m[b]
    m[b] = t
    return m
}

@Composable
fun PlaylistsScreen() {
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Title("Playlists", Modifier.weight(1f))
            IconBtn(Icons.Filled.Add, "New playlist") {
                Sheets.prompt = Sheets.Prompt("New playlist", "", "Create") { Store.createPlaylist(it) }
            }
        }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = BottomSpace)) {
            item {
                PlaylistRow("Favourites", "${Store.favorites.size} songs", null, Icons.Filled.Favorite, 5L) { Nav.push(Screen.Favorites) }
            }
            item {
                PlaylistRow("Recently Played", "Your history", null, Icons.Filled.History, 2L) { Nav.push(Screen.Recent) }
            }
            item { SectionHeader("Smart playlists") }
            items(Smart.keys, key = { it }) { key ->
                PlaylistRow(Smart.title(key), Smart.subtitle(key), null, Smart.icon(key), Smart.keys.indexOf(key).toLong() + 1) { Nav.push(Screen.Smart(key)) }
            }
            item { SectionHeader("Your playlists") }
            if (Store.playlists.isEmpty()) {
                item { EmptyNote("No playlists yet", "Tap + to make one, or add songs from any song's menu.", Icons.Filled.QueueMusic) }
            }
            items(Store.playlists, key = { "p${it.id}" }) { p ->
                val first = Library.songs(p.songIds.take(1)).firstOrNull()
                PlaylistRow(p.name, "${p.songIds.size} songs", first, Icons.Filled.QueueMusic, p.id) { Nav.push(Screen.PlaylistOf(p.id)) }
            }
        }
    }
}

@Composable
fun PlaylistRow(title: String, subtitle: String, cover: Song?, icon: androidx.compose.ui.graphics.vector.ImageVector, seed: Long, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().tap(onClick).padding(horizontal = 20.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
        if (cover != null) {
            CoverImage(cover, 56.dp, 12.dp)
        } else {
            val (a, b) = Artwork.placeholderColors(seed)
            Box(Modifier.size(56.dp).clip(RoundedCornerShape(12.dp)).background(Brush.linearGradient(listOf(a, b))), contentAlignment = Alignment.Center) {
                Icon(icon, null, tint = Color.White, modifier = Modifier.size(28.dp))
            }
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = colors.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(subtitle, color = colors.secondary, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Icon(Icons.Filled.KeyboardArrowRight, null, tint = colors.secondary)
    }
}
