package com.jason.pulse

import android.content.ContentUris
import android.net.Uri
import android.provider.MediaStore

data class Song(
    val id: Long,
    val title: String,
    val artist: String,
    val album: String,
    val albumId: Long,
    val durationMs: Long,
    val dateAdded: Long,       // seconds
    val path: String,
    val folder: String,
    val track: Int,
    val year: Int,
    val mime: String,
    val size: Long,
    val genre: String = "",
) {
    val uri: Uri get() = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id)
    val artistKey: String get() = artist.trim().lowercase()
    val albumKey: String get() = albumId.toString()
}

data class Album(val id: Long, val title: String, val artist: String, val songs: List<Song>, val year: Int) {
    val coverSong: Song get() = songs.first()
}

data class Artist(val name: String, val songs: List<Song>, val albums: Int)

data class FolderInfo(val path: String, val songs: List<Song>) {
    val name: String get() = path.trimEnd('/').substringAfterLast('/').ifBlank { path }
}

data class Playlist(val id: Long, val name: String, val songIds: List<Long>)

/** One line of lyrics. [timeMs] is -1 for plain, unsynced text. */
data class LyricLine(val timeMs: Long, val text: String)

data class Lyrics(val lines: List<LyricLine>, val synced: Boolean, val source: String)

fun formatTime(ms: Long): String {
    val total = (ms / 1000).coerceAtLeast(0)
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

fun formatLong(ms: Long): String {
    val minutes = ms / 60000
    return when {
        minutes >= 60 -> "${minutes / 60} h ${minutes % 60} min"
        else -> "$minutes min"
    }
}
