package com.jason.pulse

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

enum class Tab { Home, Library, Search, Playlists }

sealed class Screen {
    data class Album(val id: Long) : Screen()
    data class ArtistOf(val name: String) : Screen()
    data class FolderOf(val path: String) : Screen()
    data class GenreOf(val name: String) : Screen()
    data class PlaylistOf(val id: Long) : Screen()
    data class Smart(val key: String) : Screen()
    object Favorites : Screen()
    object Recent : Screen()
    object Equalizer : Screen()
    object Stats : Screen()
    object Settings : Screen()
    data class RingtoneOf(val songId: Long) : Screen()
}

/** Which page the full-screen player is showing. */
enum class NpPage { Player, Lyrics, Queue, Equalizer }

object Nav {
    var tab by mutableStateOf(Tab.Home)
    val stack = mutableStateListOf<Screen>()
    var nowPlaying by mutableStateOf(false)
    var npPage by mutableStateOf(NpPage.Player)
    var libraryPage by mutableStateOf(0)

    fun push(screen: Screen) {
        nowPlaying = false
        stack.add(screen)
    }

    fun pop() {
        if (stack.isNotEmpty()) stack.removeAt(stack.size - 1)
    }

    fun openTab(t: Tab) {
        stack.clear()
        tab = t
    }

    fun openPlayer() {
        npPage = NpPage.Player
        nowPlaying = true
    }
}

/** Menus and pop-ups that can be opened from anywhere. */
object Sheets {
    var songMenu by mutableStateOf<Song?>(null)
    var pickPlaylistFor by mutableStateOf<List<Song>?>(null)
    var prompt by mutableStateOf<Prompt?>(null)
    var confirm by mutableStateOf<Confirm?>(null)
    var sleepSheet by mutableStateOf(false)
    var speedSheet by mutableStateOf(false)
    var songInfo by mutableStateOf<Song?>(null)

    class Prompt(val title: String, val initial: String, val button: String, val onDone: (String) -> Unit)
    class Confirm(val title: String, val message: String, val button: String, val onYes: () -> Unit)
}
