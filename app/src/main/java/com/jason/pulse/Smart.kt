package com.jason.pulse

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.ui.graphics.vector.ImageVector

/** Playlists that fill themselves from how you listen. */
object Smart {
    val keys = listOf("recent", "most", "never", "forgotten", "late", "repeat")

    fun title(key: String) = when (key) {
        "recent" -> "Recently Added"
        "most" -> "Most Played"
        "never" -> "Never Played"
        "forgotten" -> "Forgotten Favourites"
        "late" -> "Late Night"
        "repeat" -> "On Repeat"
        else -> "Mix"
    }

    fun subtitle(key: String) = when (key) {
        "recent" -> "Your newest songs"
        "most" -> "All time favourites"
        "never" -> "Songs waiting to be heard"
        "forgotten" -> "Loved, but not played lately"
        "late" -> "What you play after 10 PM"
        "repeat" -> "This week's replays"
        else -> ""
    }

    fun icon(key: String): ImageVector = when (key) {
        "recent" -> Icons.Filled.NewReleases
        "most" -> Icons.Filled.Whatshot
        "never" -> Icons.Filled.MusicNote
        "forgotten" -> Icons.Filled.Favorite
        "late" -> Icons.Filled.Nightlight
        "repeat" -> Icons.Filled.Replay
        else -> Icons.Filled.AutoAwesome
    }

    fun songs(key: String): List<Song> {
        val all = Library.songs
        val now = System.currentTimeMillis() / 1000
        return when (key) {
            "recent" -> all.sortedByDescending { it.dateAdded }.take(60)
            "most" -> Store.playCounts.entries.sortedByDescending { it.value }.take(60).mapNotNull { Library.song(it.key) }
            "never" -> all.filter { (Store.playCounts[it.id] ?: 0) == 0 }.shuffled(java.util.Random(now / 86400)).take(80)
            "forgotten" -> all.filter { Store.isFavorite(it.id) && now - (Store.lastPlayed[it.id] ?: 0L) > 30L * 86400 }
                .sortedBy { Store.lastPlayed[it.id] ?: 0L }
            "late" -> Library.songs(Store.lateNightSongs(60))
            "repeat" -> Library.songs(Store.topSongs(now - 7L * 86400, 40).map { it.first })
            else -> emptyList()
        }
    }
}
