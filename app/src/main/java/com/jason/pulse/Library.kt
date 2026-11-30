package com.jason.pulse

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.MediaStore
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

val AppScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

fun Context.hasPermission(permission: String): Boolean =
    ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED

fun audioPermission(): String =
    if (android.os.Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE

/** Every song on the phone, plus albums, artists and folders worked out from them. */
object Library {

    var songs by mutableStateOf<List<Song>>(emptyList())
        private set
    var albums by mutableStateOf<List<Album>>(emptyList())
        private set
    var artists by mutableStateOf<List<Artist>>(emptyList())
        private set
    var folders by mutableStateOf<List<FolderInfo>>(emptyList())
        private set
    var genres by mutableStateOf<List<Pair<String, List<Song>>>>(emptyList())
        private set
    var loaded by mutableStateOf(false)
        private set
    var scanning by mutableStateOf(false)
        private set

    private var byId: Map<Long, Song> = emptyMap()

    fun song(id: Long): Song? = byId[id]

    fun songs(ids: List<Long>): List<Song> = ids.mapNotNull { byId[it] }

    fun refresh(context: Context) {
        val app = context.applicationContext
        if (!app.hasPermission(audioPermission())) return
        if (scanning) return
        scanning = true
        AppScope.launch {
            val list = withContext(Dispatchers.IO) {
                try {
                    scan(app)
                } catch (e: Exception) {
                    emptyList()
                }
            }
            publish(list)
            scanning = false
            loaded = true
        }
    }

    private fun publish(list: List<Song>) {
        byId = list.associateBy { it.id }
        songs = list
        albums = list.groupBy { it.albumId }.map { (id, s) ->
            val sorted = s.sortedWith(compareBy({ it.track }, { it.title.lowercase() }))
            Album(id, sorted.first().album, sorted.first().artist, sorted, s.maxOf { it.year })
        }.sortedBy { it.title.lowercase() }
        artists = list.groupBy { it.artistKey }.map { (_, s) ->
            Artist(s.first().artist, s, s.map { it.albumId }.distinct().size)
        }.sortedBy { it.name.lowercase() }
        folders = list.groupBy { it.folder }.map { FolderInfo(it.key, it.value) }.sortedBy { it.name.lowercase() }
        genres = list.filter { it.genre.isNotBlank() }.groupBy { it.genre }.toList().sortedBy { it.first.lowercase() }
    }

    private val skipPaths = listOf(
        "voice notes", "/recordings/", "/call/", "callrecord", "call recorder", "/sounds/", "/ringtones/", "/notifications/", "/alarms/",
    )

    private fun scan(context: Context): List<Song> {
        val result = ArrayList<Song>()
        val hidden = Prefs.hiddenFolders
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.ALBUM_ID,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.DATE_ADDED,
            MediaStore.Audio.Media.DATA,
            MediaStore.Audio.Media.TRACK,
            MediaStore.Audio.Media.YEAR,
            MediaStore.Audio.Media.MIME_TYPE,
            MediaStore.Audio.Media.SIZE,
        )
        val selection = "${MediaStore.Audio.Media.DURATION} >= ? AND " +
            "${MediaStore.Audio.Media.IS_RINGTONE} = 0 AND ${MediaStore.Audio.Media.IS_ALARM} = 0 AND " +
            "${MediaStore.Audio.Media.IS_NOTIFICATION} = 0"
        val genreOf = loadGenres(context)
        context.contentResolver.query(
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
            projection,
            selection,
            arrayOf((Prefs.minDurationSec * 1000L).toString()),
            "${MediaStore.Audio.Media.TITLE} COLLATE NOCASE ASC",
        )?.use { c ->
            while (c.moveToNext()) {
                val id = c.getLong(0)
                val path = c.getString(7) ?: ""
                val lower = path.lowercase()
                if (skipPaths.any { lower.contains(it) }) continue
                val folder = path.substringBeforeLast('/', "")
                if (folder in hidden) continue
                val rawTitle = c.getString(1)?.takeIf { it.isNotBlank() }
                val title = rawTitle ?: path.substringAfterLast('/').substringBeforeLast('.').ifBlank { "Unknown" }
                val artist = c.getString(2)?.takeIf { it.isNotBlank() && it != "<unknown>" } ?: "Unknown Artist"
                val album = c.getString(3)?.takeIf { it.isNotBlank() && it != "<unknown>" } ?: "Unknown Album"
                result.add(
                    Song(
                        id = id,
                        title = title,
                        artist = artist,
                        album = album,
                        albumId = c.getLong(4),
                        durationMs = c.getLong(5),
                        dateAdded = c.getLong(6),
                        path = path,
                        folder = folder,
                        track = c.getInt(8) % 1000,
                        year = c.getInt(9),
                        mime = c.getString(10) ?: "",
                        size = c.getLong(11),
                        genre = genreOf[id] ?: "",
                    )
                )
            }
        }
        return result
    }

    private fun loadGenres(context: Context): Map<Long, String> {
        val map = HashMap<Long, String>()
        try {
            val genreIds = ArrayList<Pair<Long, String>>()
            context.contentResolver.query(
                MediaStore.Audio.Genres.EXTERNAL_CONTENT_URI,
                arrayOf(MediaStore.Audio.Genres._ID, MediaStore.Audio.Genres.NAME),
                null, null, null,
            )?.use { c ->
                while (c.moveToNext()) {
                    val name = c.getString(1)?.trim().orEmpty()
                    if (name.isNotBlank() && name.length > 1 && !name.all { it.isDigit() } && !name.equals("unknown", true)) {
                        genreIds.add(Pair(c.getLong(0), name))
                    }
                }
            }
            for ((gid, name) in genreIds) {
                context.contentResolver.query(
                    MediaStore.Audio.Genres.Members.getContentUri("external", gid),
                    arrayOf(MediaStore.Audio.Genres.Members.AUDIO_ID),
                    null, null, null,
                )?.use { c ->
                    while (c.moveToNext()) map[c.getLong(0)] = name
                }
            }
        } catch (e: Exception) {
            // Genres are a nice extra: ignore when the phone does not provide them.
        }
        return map
    }

    // ---- searching and sorting ---------------------------------------------------------------

    fun searchSongs(query: String, limit: Int = 100): List<Song> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return emptyList()
        return songs.filter { it.title.lowercase().contains(q) || it.artist.lowercase().contains(q) || it.album.lowercase().contains(q) }.take(limit)
    }

    fun searchAlbums(query: String): List<Album> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return emptyList()
        return albums.filter { it.title.lowercase().contains(q) || it.artist.lowercase().contains(q) }.take(30)
    }

    fun searchArtists(query: String): List<Artist> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return emptyList()
        return artists.filter { it.name.lowercase().contains(q) }.take(30)
    }

    fun sorted(list: List<Song>, mode: String): List<Song> = when (mode) {
        "artist" -> list.sortedWith(compareBy({ it.artist.lowercase() }, { it.album.lowercase() }, { it.track }))
        "added" -> list.sortedByDescending { it.dateAdded }
        "duration" -> list.sortedByDescending { it.durationMs }
        "plays" -> list.sortedByDescending { Store.playCounts[it.id] ?: 0 }
        else -> list.sortedBy { it.title.lowercase() }
    }

    fun letterOf(song: Song, mode: String): Char {
        val text = if (mode == "artist") song.artist else song.title
        val c = text.trim().firstOrNull()?.uppercaseChar() ?: '#'
        return if (c in 'A'..'Z') c else '#'
    }
}

/** Runs [block] on the main thread. */
fun CoroutineScope.launchMain(block: () -> Unit) {
    launch(Dispatchers.Main) { block() }
}
