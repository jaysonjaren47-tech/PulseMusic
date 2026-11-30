package com.jason.pulse

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.text.KeyboardOptions

@Composable
fun SearchScreen() {
    var query by remember { mutableStateOf("") }
    val songs = remember(query, Library.songs) { Library.searchSongs(query, 60) }
    val albums = remember(query, Library.albums) { Library.searchAlbums(query) }
    val artists = remember(query, Library.artists) { Library.searchArtists(query) }

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, top = 14.dp)) { Title("Search") }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp).clip(RoundedCornerShape(16.dp))
                .background(colors.surface).padding(horizontal = 14.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Filled.Search, null, tint = colors.secondary, modifier = Modifier.size(22.dp))
            Spacer(Modifier.width(10.dp))
            Box(Modifier.weight(1f)) {
                if (query.isEmpty()) Text("Songs, albums, artists", color = colors.secondary, fontSize = 16.sp)
                BasicTextField(
                    query, { query = it }, singleLine = true,
                    textStyle = TextStyle(color = colors.text, fontSize = 16.sp, fontFamily = InterFamily),
                    cursorBrush = SolidColor(colors.accent),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (query.isNotEmpty()) {
                Icon(Icons.Filled.Close, "Clear", tint = colors.secondary, modifier = Modifier.size(20.dp).tap { query = "" })
            }
        }
        if (query.isBlank()) {
            EmptyNote("Find your music", "Search by song title, artist or album.", Icons.Filled.Search)
        } else if (songs.isEmpty() && albums.isEmpty() && artists.isEmpty()) {
            EmptyNote("No results", "Nothing matches \"$query\".", Icons.Filled.Search)
        } else {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = BottomSpace)) {
                if (artists.isNotEmpty()) {
                    item { SectionHeader("Artists") }
                    item {
                        LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                            items(artists, key = { it.name }) { a ->
                                Column(Modifier.width(88.dp).tap { Nav.push(Screen.ArtistOf(a.name)) }, horizontalAlignment = Alignment.CenterHorizontally) {
                                    ArtistImage(a.name, 80.dp)
                                    Spacer(Modifier.height(6.dp))
                                    Text(a.name, color = colors.text, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
                if (albums.isNotEmpty()) {
                    item { SectionHeader("Albums") }
                    item {
                        LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            items(albums, key = { it.id }) { a -> CoverCard(a.coverSong, a.title, a.artist, 120.dp) { Nav.push(Screen.Album(a.id)) } }
                        }
                    }
                }
                if (songs.isNotEmpty()) {
                    item { SectionHeader("Songs") }
                    items(songs.size, key = { songs[it].id }) { i -> SongRow(songs[i], { playList(songs, i) }) }
                }
            }
        }
    }
}
