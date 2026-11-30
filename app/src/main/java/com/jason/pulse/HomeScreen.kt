package com.jason.pulse

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Calendar

@Composable
fun GradientCard(title: String, subtitle: String, icon: ImageVector, seed: Long, width: Dp, height: Dp = 112.dp, onClick: () -> Unit) {
    val (a, b) = Artwork.placeholderColors(seed)
    Box(
        Modifier.width(width).height(height).clip(RoundedCornerShape(20.dp))
            .background(Brush.linearGradient(listOf(a, b))).tap(onClick).padding(14.dp),
    ) {
        Icon(icon, null, tint = Color.White.copy(alpha = 0.9f), modifier = Modifier.size(26.dp).align(Alignment.TopStart))
        Column(Modifier.align(Alignment.BottomStart)) {
            Text(title, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            Text(subtitle, color = Color.White.copy(alpha = 0.85f), fontSize = 12.sp, maxLines = 1)
        }
    }
}

@Composable
fun HomeScreen() {
    val songs = Library.songs
    val hour = remember { Calendar.getInstance().get(Calendar.HOUR_OF_DAY) }
    val greeting = when {
        hour < 5 -> "Late night"
        hour < 12 -> "Good morning"
        hour < 17 -> "Good afternoon"
        else -> "Good evening"
    }
    val recents = remember(Store.lastPlayed, Library.songs) {
        Store.lastPlayed.entries.sortedByDescending { it.value }.take(14).mapNotNull { Library.song(it.key) }
    }
    val newAlbums = remember(Library.albums) {
        Library.albums.sortedByDescending { a -> a.songs.maxOf { it.dateAdded } }.take(14)
    }
    val most = remember(Store.playCounts, Library.songs) { Smart.songs("most").take(6) }
    val mixes = remember(Library.songs, Store.playCounts, Store.lastPlayed, Store.favorites) {
        Smart.keys.map { it to Smart.songs(it).size }.filter { it.second > 0 }
    }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = BottomSpace)) {
        item {
            Row(Modifier.fillMaxWidth().statusBarsPadding().padding(start = 20.dp, end = 8.dp, top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(greeting, color = colors.secondary, fontSize = 15.sp)
                    Title("Pulse")
                }
                IconBtn(Icons.Filled.BarChart, "Stats") { Nav.push(Screen.Stats) }
                IconBtn(Icons.Filled.Settings, "Settings") { Nav.push(Screen.Settings) }
            }
        }
        if (!Library.loaded) {
            item { EmptyNote("Looking for your music", "This takes a moment the first time.") }
            return@LazyColumn
        }
        if (songs.isEmpty()) {
            item {
                EmptyNote(
                    "No songs found",
                    "Pulse looks at songs on your phone that are longer than ${Prefs.minDurationSec} seconds. " +
                        "Copy some music to the phone, then open Settings and tap Rescan.",
                )
            }
            return@LazyColumn
        }
        item {
            val w = (androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp.dp - 52.dp) / 2
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                GradientCard("Shuffle all", "${songs.size} songs", Icons.Filled.Shuffle, 0L, w) { PulseEngine.shuffleAll(songs) }
                GradientCard("Favourites", "${Store.favorites.size} songs", Icons.Filled.Favorite, 5L, w) { Nav.push(Screen.Favorites) }
            }
        }
        if (recents.isNotEmpty()) {
            item { SectionHeader("Jump back in", "See all") { Nav.push(Screen.Recent) } }
            item {
                LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    items(recents, key = { it.id }) { s ->
                        CoverCard(s, s.title, s.artist, 130.dp) { playList(recents, recents.indexOf(s)) }
                    }
                }
            }
        }
        if (mixes.isNotEmpty()) {
            item { SectionHeader("Made from your listening") }
            item {
                LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(mixes, key = { it.first }) { (key, count) ->
                        GradientCard(Smart.title(key), "$count songs", Smart.icon(key), Smart.keys.indexOf(key).toLong() + 1, 160.dp) {
                            Nav.push(Screen.Smart(key))
                        }
                    }
                }
            }
        }
        if (newAlbums.isNotEmpty()) {
            item { SectionHeader("New in your library") }
            item {
                LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    items(newAlbums, key = { it.id }) { a ->
                        CoverCard(a.coverSong, a.title, a.artist, 140.dp) { Nav.push(Screen.Album(a.id)) }
                    }
                }
            }
        }
        if (most.isNotEmpty()) {
            item { SectionHeader("Most played", "See all") { Nav.push(Screen.Smart("most")) } }
            items(most.size) { i -> SongRow(most[i], { playList(most, i) }) }
        }
    }
}
