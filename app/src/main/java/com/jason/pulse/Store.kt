package com.jason.pulse

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.Executors

/** Playlists, favourites, play history and saved lyrics. A small SQLite database inside the app. */
object Store {

    private class Helper(context: Context) : SQLiteOpenHelper(context, "pulse.db", null, 1) {
        override fun onCreate(db: SQLiteDatabase) {
            db.execSQL("CREATE TABLE favorites (song_id INTEGER PRIMARY KEY, ts INTEGER)")
            db.execSQL("CREATE TABLE plays (id INTEGER PRIMARY KEY AUTOINCREMENT, song_id INTEGER, ts INTEGER, ms INTEGER)")
            db.execSQL("CREATE INDEX plays_song ON plays(song_id)")
            db.execSQL("CREATE TABLE playlists (id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT, created INTEGER)")
            db.execSQL("CREATE TABLE playlist_songs (playlist_id INTEGER, song_id INTEGER, pos INTEGER)")
            db.execSQL("CREATE TABLE lyrics (song_id INTEGER PRIMARY KEY, body TEXT, synced INTEGER, source TEXT)")
        }

        override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {}
    }

    private var helper: Helper? = null
    private val io = Executors.newSingleThreadExecutor()

    var favorites by mutableStateOf<Set<Long>>(emptySet())
        private set
    var playCounts by mutableStateOf<Map<Long, Int>>(emptyMap())
        private set
    var lastPlayed by mutableStateOf<Map<Long, Long>>(emptyMap())   // seconds
        private set
    var playlists by mutableStateOf<List<Playlist>>(emptyList())
        private set

    private fun db(): SQLiteDatabase? = helper?.writableDatabase

    fun init(context: Context) {
        if (helper != null) return
        helper = Helper(context.applicationContext)
        reloadAll()
    }

    private fun reloadAll() {
        val d = db() ?: return
        val fav = HashSet<Long>()
        d.rawQuery("SELECT song_id FROM favorites", null).use { c -> while (c.moveToNext()) fav.add(c.getLong(0)) }
        val counts = HashMap<Long, Int>()
        val last = HashMap<Long, Long>()
        d.rawQuery("SELECT song_id, COUNT(*), MAX(ts) FROM plays GROUP BY song_id", null).use { c ->
            while (c.moveToNext()) {
                counts[c.getLong(0)] = c.getInt(1)
                last[c.getLong(0)] = c.getLong(2)
            }
        }
        favorites = fav
        playCounts = counts
        lastPlayed = last
        reloadPlaylists()
    }

    private fun reloadPlaylists() {
        val d = db() ?: return
        val result = ArrayList<Playlist>()
        d.rawQuery("SELECT id, name FROM playlists ORDER BY created ASC", null).use { c ->
            while (c.moveToNext()) {
                val id = c.getLong(0)
                val ids = ArrayList<Long>()
                d.rawQuery("SELECT song_id FROM playlist_songs WHERE playlist_id = ? ORDER BY pos ASC", arrayOf(id.toString())).use { s ->
                    while (s.moveToNext()) ids.add(s.getLong(0))
                }
                result.add(Playlist(id, c.getString(1) ?: "Playlist", ids))
            }
        }
        playlists = result
    }

    // ---- favourites ---------------------------------------------------------------------------

    fun isFavorite(songId: Long) = favorites.contains(songId)

    fun toggleFavorite(songId: Long) {
        val now = !favorites.contains(songId)
        favorites = if (now) favorites + songId else favorites - songId
        io.execute {
            val d = db() ?: return@execute
            if (now) {
                val v = ContentValues()
                v.put("song_id", songId)
                v.put("ts", System.currentTimeMillis() / 1000)
                d.insertWithOnConflict("favorites", null, v, SQLiteDatabase.CONFLICT_REPLACE)
            } else {
                d.delete("favorites", "song_id = ?", arrayOf(songId.toString()))
            }
        }
    }

    // ---- play history -------------------------------------------------------------------------

    fun recordPlay(songId: Long, listenedMs: Long) {
        val ts = System.currentTimeMillis() / 1000
        playCounts = playCounts + (songId to ((playCounts[songId] ?: 0) + 1))
        lastPlayed = lastPlayed + (songId to ts)
        io.execute {
            val v = ContentValues()
            v.put("song_id", songId)
            v.put("ts", ts)
            v.put("ms", listenedMs)
            db()?.insert("plays", null, v)
        }
    }

    // ---- playlists ----------------------------------------------------------------------------

    fun createPlaylist(name: String, songIds: List<Long> = emptyList(), onDone: (Long) -> Unit = {}) {
        io.execute {
            val d = db() ?: return@execute
            val v = ContentValues()
            v.put("name", name.trim().ifBlank { "New Playlist" })
            v.put("created", System.currentTimeMillis())
            val id = d.insert("playlists", null, v)
            songIds.forEachIndexed { i, sid ->
                val row = ContentValues()
                row.put("playlist_id", id)
                row.put("song_id", sid)
                row.put("pos", i)
                d.insert("playlist_songs", null, row)
            }
            reloadPlaylists()
            AppScope.launchMain { onDone(id) }
        }
    }

    fun renamePlaylist(id: Long, name: String) {
        io.execute {
            val v = ContentValues()
            v.put("name", name.trim().ifBlank { "Playlist" })
            db()?.update("playlists", v, "id = ?", arrayOf(id.toString()))
            reloadPlaylists()
        }
    }

    fun deletePlaylist(id: Long) {
        io.execute {
            val d = db() ?: return@execute
            d.delete("playlist_songs", "playlist_id = ?", arrayOf(id.toString()))
            d.delete("playlists", "id = ?", arrayOf(id.toString()))
            reloadPlaylists()
        }
    }

    fun addToPlaylist(id: Long, songIds: List<Long>) {
        io.execute {
            val d = db() ?: return@execute
            var next = 0
            d.rawQuery("SELECT COALESCE(MAX(pos), -1) + 1 FROM playlist_songs WHERE playlist_id = ?", arrayOf(id.toString())).use { c ->
                if (c.moveToFirst()) next = c.getInt(0)
            }
            val existing = playlists.firstOrNull { it.id == id }?.songIds?.toSet() ?: emptySet()
            for (sid in songIds) {
                if (sid in existing) continue
                val v = ContentValues()
                v.put("playlist_id", id)
                v.put("song_id", sid)
                v.put("pos", next++)
                d.insert("playlist_songs", null, v)
            }
            reloadPlaylists()
        }
    }

    fun removeFromPlaylist(id: Long, songId: Long) {
        io.execute {
            db()?.delete("playlist_songs", "playlist_id = ? AND song_id = ?", arrayOf(id.toString(), songId.toString()))
            reloadPlaylists()
        }
    }

    /** Rewrites a playlist with the songs in a new order. */
    fun setPlaylistOrder(id: Long, ordered: List<Long>) {
        io.execute {
            val d = db() ?: return@execute
            d.beginTransaction()
            try {
                d.delete("playlist_songs", "playlist_id = ?", arrayOf(id.toString()))
                ordered.forEachIndexed { i, sid ->
                    val v = ContentValues()
                    v.put("playlist_id", id)
                    v.put("song_id", sid)
                    v.put("pos", i)
                    d.insert("playlist_songs", null, v)
                }
                d.setTransactionSuccessful()
            } finally {
                d.endTransaction()
            }
            reloadPlaylists()
        }
    }

    // ---- lyrics cache -------------------------------------------------------------------------

    fun saveLyrics(songId: Long, body: String, synced: Boolean, source: String) {
        io.execute {
            val v = ContentValues()
            v.put("song_id", songId)
            v.put("body", body)
            v.put("synced", if (synced) 1 else 0)
            v.put("source", source)
            db()?.insertWithOnConflict("lyrics", null, v, SQLiteDatabase.CONFLICT_REPLACE)
        }
    }

    /** (body, synced, source) or null. */
    fun loadLyrics(songId: Long): Triple<String, Boolean, String>? {
        val d = db() ?: return null
        return d.rawQuery("SELECT body, synced, source FROM lyrics WHERE song_id = ?", arrayOf(songId.toString())).use { c ->
            if (c.moveToFirst()) Triple(c.getString(0) ?: "", c.getInt(1) == 1, c.getString(2) ?: "") else null
        }
    }

    fun deleteLyrics(songId: Long) {
        io.execute { db()?.delete("lyrics", "song_id = ?", arrayOf(songId.toString())) }
    }

    // ---- statistics ---------------------------------------------------------------------------

    class Totals(val listenedMs: Long, val plays: Int, val songs: Int)

    fun totals(): Totals {
        val d = db() ?: return Totals(0, 0, 0)
        return d.rawQuery("SELECT COALESCE(SUM(ms), 0), COUNT(*), COUNT(DISTINCT song_id) FROM plays", null).use { c ->
            if (c.moveToFirst()) Totals(c.getLong(0), c.getInt(1), c.getInt(2)) else Totals(0, 0, 0)
        }
    }

    /** (songId, playCount) most played first, counting only plays after [sinceSec]. */
    fun topSongs(sinceSec: Long, limit: Int): List<Pair<Long, Int>> {
        val d = db() ?: return emptyList()
        val out = ArrayList<Pair<Long, Int>>()
        d.rawQuery(
            "SELECT song_id, COUNT(*) AS n FROM plays WHERE ts >= ? GROUP BY song_id ORDER BY n DESC LIMIT ?",
            arrayOf(sinceSec.toString(), limit.toString()),
        ).use { c -> while (c.moveToNext()) out.add(Pair(c.getLong(0), c.getInt(1))) }
        return out
    }

    /** Plays per hour of the day (0..23), in local time. */
    fun hourHistogram(): IntArray {
        val d = db() ?: return IntArray(24)
        val out = IntArray(24)
        d.rawQuery("SELECT CAST(strftime('%H', ts, 'unixepoch', 'localtime') AS INTEGER), COUNT(*) FROM plays GROUP BY 1", null).use { c ->
            while (c.moveToNext()) {
                val h = c.getInt(0)
                if (h in 0..23) out[h] = c.getInt(1)
            }
        }
        return out
    }

    /** Songs you mostly play late at night (22:00 to 04:59). */
    fun lateNightSongs(limit: Int): List<Long> {
        val d = db() ?: return emptyList()
        val out = ArrayList<Long>()
        d.rawQuery(
            "SELECT song_id, COUNT(*) AS n FROM plays WHERE CAST(strftime('%H', ts, 'unixepoch', 'localtime') AS INTEGER) >= 22 " +
                "OR CAST(strftime('%H', ts, 'unixepoch', 'localtime') AS INTEGER) < 5 GROUP BY song_id ORDER BY n DESC LIMIT ?",
            arrayOf(limit.toString()),
        ).use { c -> while (c.moveToNext()) out.add(c.getLong(0)) }
        return out
    }

    /** Minutes listened on each of the last 7 days, oldest first, with the weekday letter. */
    fun lastWeek(): List<Pair<String, Long>> {
        val d = db() ?: return emptyList()
        val cal = java.util.Calendar.getInstance()
        val out = ArrayList<Pair<String, Long>>()
        for (back in 6 downTo 0) {
            val day = java.util.Calendar.getInstance()
            day.timeInMillis = cal.timeInMillis
            day.add(java.util.Calendar.DAY_OF_YEAR, -back)
            day.set(java.util.Calendar.HOUR_OF_DAY, 0)
            day.set(java.util.Calendar.MINUTE, 0)
            day.set(java.util.Calendar.SECOND, 0)
            val start = day.timeInMillis / 1000
            val end = start + 86400
            var ms = 0L
            d.rawQuery("SELECT COALESCE(SUM(ms), 0) FROM plays WHERE ts >= ? AND ts < ?", arrayOf(start.toString(), end.toString())).use { c ->
                if (c.moveToFirst()) ms = c.getLong(0)
            }
            val letter = java.text.SimpleDateFormat("EEE", java.util.Locale.getDefault()).format(java.util.Date(start * 1000)).take(3)
            out.add(Pair(letter, ms))
        }
        return out
    }

    /** Number of days in a row (ending today or yesterday) with at least one play. */
    fun streakDays(): Int {
        val d = db() ?: return 0
        val days = ArrayList<String>()
        d.rawQuery("SELECT DISTINCT date(ts, 'unixepoch', 'localtime') FROM plays ORDER BY 1 DESC", null).use { c ->
            while (c.moveToNext()) days.add(c.getString(0))
        }
        if (days.isEmpty()) return 0
        val fmt = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US)
        val cal = java.util.Calendar.getInstance()
        val today = fmt.format(cal.time)
        cal.add(java.util.Calendar.DAY_OF_YEAR, -1)
        val yesterday = fmt.format(cal.time)
        if (days[0] != today && days[0] != yesterday) return 0
        var streak = 0
        val walk = java.util.Calendar.getInstance()
        if (days[0] != today) walk.add(java.util.Calendar.DAY_OF_YEAR, -1)
        for (day in days) {
            if (day == fmt.format(walk.time)) {
                streak++
                walk.add(java.util.Calendar.DAY_OF_YEAR, -1)
            } else break
        }
        return streak
    }

    // ---- backup of playlists and favourites ---------------------------------------------------

    fun exportJson(): String {
        val root = JSONObject()
        val favs = JSONArray()
        for (id in favorites) Library.song(id)?.let { favs.put(songJson(it)) }
        root.put("favorites", favs)
        val lists = JSONArray()
        for (p in playlists) {
            val o = JSONObject()
            o.put("name", p.name)
            val arr = JSONArray()
            for (sid in p.songIds) Library.song(sid)?.let { arr.put(songJson(it)) }
            o.put("songs", arr)
            lists.put(o)
        }
        root.put("playlists", lists)
        return root.toString(2)
    }

    private fun songJson(s: Song): JSONObject {
        val o = JSONObject()
        o.put("id", s.id)
        o.put("title", s.title)
        o.put("artist", s.artist)
        o.put("duration", s.durationMs)
        return o
    }

    private fun match(o: JSONObject): Long? {
        val id = o.optLong("id", -1)
        val direct = Library.song(id)
        if (direct != null && direct.title == o.optString("title")) return direct.id
        val title = o.optString("title").lowercase()
        val artist = o.optString("artist").lowercase()
        val duration = o.optLong("duration", 0)
        return Library.songs.firstOrNull {
            it.title.lowercase() == title && it.artist.lowercase() == artist && kotlin.math.abs(it.durationMs - duration) < 3000
        }?.id ?: Library.songs.firstOrNull { it.title.lowercase() == title && it.artist.lowercase() == artist }?.id
    }

    /** Returns a short summary such as "3 playlists, 12 favourites restored". */
    fun importJson(text: String): String {
        return try {
            val root = JSONObject(text)
            var favCount = 0
            val favArr = root.optJSONArray("favorites") ?: JSONArray()
            val newFavs = HashSet<Long>()
            for (i in 0 until favArr.length()) match(favArr.getJSONObject(i))?.let { newFavs.add(it); favCount++ }
            for (id in newFavs) if (!favorites.contains(id)) toggleFavorite(id)
            var listCount = 0
            val lists = root.optJSONArray("playlists") ?: JSONArray()
            for (i in 0 until lists.length()) {
                val o = lists.getJSONObject(i)
                val arr = o.optJSONArray("songs") ?: JSONArray()
                val ids = ArrayList<Long>()
                for (j in 0 until arr.length()) match(arr.getJSONObject(j))?.let { ids.add(it) }
                createPlaylist(o.optString("name", "Playlist"), ids)
                listCount++
            }
            "$listCount playlists and $favCount favourites restored"
        } catch (e: Exception) {
            "That file is not a Pulse backup"
        }
    }
}
