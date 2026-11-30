package com.jason.pulse

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

object LyricsRepo {

    /** Reads text in the common ".lrc" format: "[01:23.45] words". Lines without time stamps become plain text. */
    fun parse(text: String, source: String): Lyrics? {
        val synced = ArrayList<LyricLine>()
        val plain = ArrayList<LyricLine>()
        var offset = 0L
        val stamp = Regex("\\[(\\d{1,3}):(\\d{1,2})(?:[.:](\\d{1,3}))?]")
        for (raw in text.lines()) {
            val line = raw.trim()
            if (line.isEmpty()) continue
            if (line.startsWith("[offset:", ignoreCase = true)) {
                offset = line.substringAfter(':').trimEnd(']').trim().toLongOrNull() ?: 0L
                continue
            }
            val matches = stamp.findAll(line).toList()
            if (matches.isEmpty()) {
                // Skip tags such as [ar:Artist] or [ti:Title].
                if (line.startsWith("[") && line.contains(":") && line.endsWith("]")) continue
                plain.add(LyricLine(-1, line))
                continue
            }
            val words = line.substring(matches.last().range.last + 1).trim()
            for (m in matches) {
                val min = m.groupValues[1].toLong()
                val sec = m.groupValues[2].toLong()
                val frac = m.groupValues[3]
                val ms = when (frac.length) {
                    0 -> 0L
                    1 -> frac.toLong() * 100
                    2 -> frac.toLong() * 10
                    else -> frac.take(3).toLong()
                }
                synced.add(LyricLine((min * 60 + sec) * 1000 + ms - offset, words))
            }
        }
        return when {
            synced.size >= 2 -> Lyrics(synced.sortedBy { it.timeMs }, true, source)
            plain.isNotEmpty() -> Lyrics(plain, false, source)
            else -> null
        }
    }

    /** Looks in the saved copy, then next to the song file, then online. Run on a background thread. */
    fun load(context: Context, song: Song, allowOnline: Boolean = true, forceOnline: Boolean = false): Lyrics? {
        if (!forceOnline) {
            val saved = Store.loadLyrics(song.id)
            if (saved != null) {
                if (saved.third == "none") {
                    if (!allowOnline) return null
                } else {
                    parse(saved.first, saved.third)?.let { return it }
                }
            }
            val side = sidecar(song)
            if (side != null) {
                parse(side, "file")?.let {
                    Store.saveLyrics(song.id, side, it.synced, "file")
                    return it
                }
            }
            if (saved != null && saved.third == "none") return null
        }
        if (!allowOnline || !Prefs.onlineLyrics && !forceOnline) return null
        val online = fetchOnline(song)
        if (online == null) {
            Store.saveLyrics(song.id, "", false, "none")
            return null
        }
        val (body, synced) = online
        Store.saveLyrics(song.id, body, synced, "lrclib")
        return parse(body, "lrclib")
    }

    private fun sidecar(song: Song): String? {
        return try {
            if (song.path.isBlank()) return null
            val base = song.path.substringBeforeLast('.')
            for (ext in listOf("lrc", "LRC", "txt")) {
                val f = File("$base.$ext")
                if (f.exists() && f.length() in 1..400_000) return f.readText()
            }
            null
        } catch (e: Exception) {
            null
        }
    }

    private fun get(url: String): String? {
        var conn: HttpURLConnection? = null
        return try {
            conn = URL(url).openConnection() as HttpURLConnection
            conn.connectTimeout = 8000
            conn.readTimeout = 8000
            conn.setRequestProperty("User-Agent", "Pulse/1.0 (Android music player)")
            if (conn.responseCode != 200) null else conn.inputStream.bufferedReader().use { it.readText() }
        } catch (e: Exception) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    /** Free lyrics service LRCLIB (no account needed). Returns (text, isSynced). */
    private fun fetchOnline(song: Song): Pair<String, Boolean>? {
        val artist = if (song.artist == "Unknown Artist") "" else song.artist
        val exact = get(
            "https://lrclib.net/api/get?track_name=${enc(song.title)}&artist_name=${enc(artist)}" +
                "&album_name=${enc(song.album)}&duration=${song.durationMs / 1000}"
        )
        if (exact != null) pick(JSONObject(exact))?.let { return it }
        val search = get("https://lrclib.net/api/search?q=${enc("$artist ${song.title}".trim())}") ?: return null
        return try {
            val arr = JSONArray(search)
            var plainFallback: Pair<String, Boolean>? = null
            for (i in 0 until minOf(arr.length(), 8)) {
                val o = arr.getJSONObject(i)
                val dur = o.optDouble("duration", 0.0)
                if (dur > 0 && kotlin.math.abs(dur * 1000 - song.durationMs) > 15000) continue
                val p = pick(o) ?: continue
                if (p.second) return p
                if (plainFallback == null) plainFallback = p
            }
            plainFallback
        } catch (e: Exception) {
            null
        }
    }

    private fun pick(o: JSONObject): Pair<String, Boolean>? {
        val synced = o.optString("syncedLyrics", "")
        if (synced.isNotBlank() && synced != "null") return Pair(synced, true)
        val plain = o.optString("plainLyrics", "")
        if (plain.isNotBlank() && plain != "null") return Pair(plain, false)
        return null
    }

    /** Index of the line that is being sung at [positionMs], or -1 before the first line. */
    fun currentIndex(lyrics: Lyrics, positionMs: Long): Int {
        if (!lyrics.synced) return -1
        var lo = 0
        var hi = lyrics.lines.size - 1
        var ans = -1
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            if (lyrics.lines[mid].timeMs <= positionMs) {
                ans = mid
                lo = mid + 1
            } else hi = mid - 1
        }
        return ans
    }
}

/** Artist photos from the free Deezer search (optional, needs internet). Saved on the phone after the first time. */
object ArtistImages {

    private val missing: MutableSet<String> = java.util.Collections.synchronizedSet(HashSet<String>())

    fun cached(context: Context, name: String): File? {
        val f = File(File(context.filesDir, "artists"), name.lowercase().hashCode().toString() + ".jpg")
        return if (f.exists() && f.length() > 0) f else null
    }

    /** Run on a background thread. */
    fun fetch(context: Context, name: String): File? {
        cached(context, name)?.let { return it }
        if (!Prefs.onlineArtistImages || name == "Unknown Artist" || missing.contains(name)) return null
        var conn: HttpURLConnection? = null
        try {
            conn = URL("https://api.deezer.com/search/artist?q=${URLEncoder.encode(name, "UTF-8")}&limit=1").openConnection() as HttpURLConnection
            conn.connectTimeout = 8000
            conn.readTimeout = 8000
            if (conn.responseCode != 200) return null
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val data = JSONObject(body).optJSONArray("data")
            if (data == null || data.length() == 0) {
                missing.add(name)
                return null
            }
            val url = data.getJSONObject(0).optString("picture_big", "")
            if (url.isBlank() || url.contains("/images/artist//")) {
                missing.add(name)
                return null
            }
            conn.disconnect()
            conn = URL(url).openConnection() as HttpURLConnection
            conn.connectTimeout = 8000
            conn.readTimeout = 10000
            if (conn.responseCode != 200) return null
            val bytes = conn.inputStream.use { it.readBytes() }
            val dir = File(context.filesDir, "artists")
            dir.mkdirs()
            val f = File(dir, name.lowercase().hashCode().toString() + ".jpg")
            f.writeBytes(bytes)
            return f
        } catch (e: Exception) {
            return null
        } finally {
            conn?.disconnect()
        }
    }
}
