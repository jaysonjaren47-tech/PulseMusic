package com.jason.pulse

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.Timeline
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Everything the screens need to know about playback. Reading these in a composable keeps the screen up to date. */
object PlayerState {
    var current by mutableStateOf<Song?>(null)
    var isPlaying by mutableStateOf(false)
    var positionMs by mutableStateOf(0L)
    var durationMs by mutableStateOf(0L)
    var shuffle by mutableStateOf(false)
    var repeat by mutableStateOf(0)                 // 0 off, 1 all, 2 one
    var queue by mutableStateOf<List<Long>>(emptyList())
    var index by mutableStateOf(-1)
    var speed by mutableStateOf(1f)
    var pitch by mutableStateOf(1f)
    var loopA by mutableStateOf(-1L)
    var loopB by mutableStateOf(-1L)
    var sleepRemainingMs by mutableStateOf(0L)      // 0 means no timer
    var sleepEndOfSong by mutableStateOf(false)
    var audioSessionId by mutableStateOf(0)
    var accent by mutableStateOf(0xFFFF2D55.toInt())
    var backdrop by mutableStateOf<Bitmap?>(null)   // tiny copy of the cover, stretched to make a soft background
}

/**
 * The one player of the app. It lives as long as the process, so the screens, the lock-screen controls,
 * the widget and the floating pill all talk to the very same player.
 */
object PulseEngine {

    lateinit var app: Context
        private set
    lateinit var player: ExoPlayer
        private set

    private var ready = false
    private val handler = Handler(Looper.getMainLooper())

    private var original: List<Long> = emptyList()   // order of the queue before shuffling
    private var tracked: Song? = null
    private var listened = 0L
    private var lastTick = 0L
    private var lastVolume = 1f
    private var sleepEndAt = 0L
    private var artJob: Job? = null
    private var tickerRunning = false

    fun init(context: Context) {
        if (ready) return
        app = context.applicationContext
        val attrs = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()
        player = ExoPlayer.Builder(app)
            .setAudioAttributes(attrs, true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_LOCAL)
            .build()
        player.addListener(listener)
        ready = true
        PlayerState.repeat = player.repeatMode
        PlayerState.audioSessionId = player.audioSessionId
        Effects.init(app)
        Effects.attach(player.audioSessionId)
    }

    // ---- listener -----------------------------------------------------------------------------

    private val listener = object : Player.Listener {
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            flushPlay()
            onItemChanged()
            if (PlayerState.sleepEndOfSong && reason != Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED) {
                PlayerState.sleepEndOfSong = false
                player.pauseAtEndOfMediaItems = false
            }
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            PlayerState.isPlaying = isPlaying
            if (isPlaying) {
                lastTick = 0L
                if (sleepEndAt > 0 && SystemClock.elapsedRealtime() > sleepEndAt) cancelSleep()
                startTicker()
            } else {
                flushPlay()
                tick()
            }
            afterStateChange()
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            tick()
            if (playbackState == Player.STATE_ENDED) afterStateChange()
        }

        override fun onTimelineChanged(timeline: Timeline, reason: Int) {
            rebuildQueue()
        }

        override fun onAudioSessionIdChanged(audioSessionId: Int) {
            PlayerState.audioSessionId = audioSessionId
            Effects.attach(audioSessionId)
            Viz.refresh()
        }

        override fun onRepeatModeChanged(repeatMode: Int) {
            PlayerState.repeat = repeatMode
            saveSoon()
        }

        override fun onPlayerError(error: PlaybackException) {
            val title = PlayerState.current?.title ?: "this song"
            Toast.makeText(app, "Can't play $title, skipping", Toast.LENGTH_SHORT).show()
            player.prepare()
            if (player.hasNextMediaItem()) {
                player.seekToNextMediaItem()
                player.play()
            }
        }
    }

    private fun afterStateChange() {
        Pill.refresh()
        PulseWidget.update(app)
        Sensors.refresh()
        Viz.refresh()
        saveSoon()
    }

    private fun onItemChanged() {
        val id = player.currentMediaItem?.mediaId?.toLongOrNull()
        val song = if (id != null) Library.song(id) else null
        PlayerState.current = song
        PlayerState.index = player.currentMediaItemIndex
        PlayerState.durationMs = song?.durationMs ?: 0L
        PlayerState.positionMs = 0L
        PlayerState.loopA = -1L
        PlayerState.loopB = -1L
        tracked = song
        listened = 0L
        updateArt(song)
        Pill.refresh()
        PulseWidget.update(app)
        saveSoon()
    }

    private fun rebuildQueue() {
        val n = player.mediaItemCount
        val ids = ArrayList<Long>(n)
        for (i in 0 until n) {
            val id = player.getMediaItemAt(i).mediaId.toLongOrNull()
            if (id != null) ids.add(id)
        }
        PlayerState.queue = ids
        PlayerState.index = player.currentMediaItemIndex
        saveSoon()
    }

    private fun updateArt(song: Song?) {
        artJob?.cancel()
        if (song == null) {
            PlayerState.backdrop = null
            PlayerState.accent = 0xFFFF2D55.toInt()
            return
        }
        artJob = AppScope.launch {
            val bmp = withContext(Dispatchers.IO) { Artwork.forSong(app, song, 256) }
            if (bmp != null) {
                val color = withContext(Dispatchers.Default) { Artwork.dominantColor(bmp) }
                val tiny = withContext(Dispatchers.Default) { Artwork.tiny(bmp) }
                PlayerState.accent = color
                PlayerState.backdrop = tiny
            } else {
                PlayerState.accent = 0xFFFF2D55.toInt()
                PlayerState.backdrop = null
            }
            PulseWidget.update(app)
        }
    }

    // ---- ticker: position, fades, sleep timer, loop, listening time ------------------------------

    private fun startTicker() {
        if (tickerRunning) return
        tickerRunning = true
        handler.post(tickerRunnable)
    }

    private val tickerRunnable = object : Runnable {
        override fun run() {
            tick()
            if (player.isPlaying) {
                handler.postDelayed(this, 120)
            } else {
                tickerRunning = false
            }
        }
    }

    private fun tick() {
        val now = SystemClock.elapsedRealtime()
        val dt = if (lastTick == 0L) 0L else (now - lastTick).coerceIn(0L, 500L)
        lastTick = now
        val pos = player.currentPosition.coerceAtLeast(0L)
        PlayerState.positionMs = pos
        val dur = player.duration
        if (dur > 0) PlayerState.durationMs = dur
        if (!player.isPlaying) return
        listened += dt

        val a = PlayerState.loopA
        val b = PlayerState.loopB
        if (a >= 0 && b > a && pos >= b) player.seekTo(a)

        var vol = 1f
        val fadeMs = Prefs.fadeSeconds * 1000L
        if (fadeMs > 0 && dur > 0) {
            if (pos < fadeMs) vol = minOf(vol, (pos / fadeMs.toFloat()).coerceIn(0.04f, 1f))
            val remaining = dur - pos
            if (remaining < fadeMs) vol = minOf(vol, (remaining / fadeMs.toFloat()).coerceIn(0f, 1f))
        }
        if (sleepEndAt > 0) {
            val remain = sleepEndAt - now
            if (remain <= 0) {
                player.pause()
                cancelSleep()
                vol = 1f
            } else {
                PlayerState.sleepRemainingMs = remain
                if (remain < SLEEP_FADE_MS) vol *= remain / SLEEP_FADE_MS.toFloat()
            }
        }
        if (kotlin.math.abs(vol - lastVolume) > 0.01f) {
            lastVolume = vol
            player.volume = vol
        }
    }

    private fun flushPlay() {
        val song = tracked ?: return
        val need = minOf(30_000L, maxOf(5_000L, song.durationMs / 2))
        if (listened >= need) Store.recordPlay(song.id, listened)
        listened = 0L
    }

    // ---- starting playback ----------------------------------------------------------------------

    private fun mediaItem(song: Song): MediaItem {
        val meta = MediaMetadata.Builder()
            .setTitle(song.title)
            .setArtist(song.artist)
            .setAlbumTitle(song.album)
            .setArtworkUri(song.uri)
            .setIsPlayable(true)
            .build()
        return MediaItem.Builder()
            .setMediaId(song.id.toString())
            .setUri(song.uri)
            .setMediaMetadata(meta)
            .build()
    }

    private fun startService() {
        try {
            app.startService(Intent(app, PlaybackService::class.java))
        } catch (e: Exception) {
            // Android may refuse when the app is in the background; the notification then appears on the next play.
        }
    }

    private fun resetVolume() {
        lastVolume = 1f
        player.volume = 1f
    }

    /** Plays [list] starting at [start]. With [shuffle] true (or the shuffle button on) the rest is mixed up. */
    fun play(list: List<Song>, start: Int, shuffle: Boolean? = null) {
        if (list.isEmpty()) return
        val s = start.coerceIn(0, list.size - 1)
        val sh = shuffle ?: PlayerState.shuffle
        flushPlay()
        original = list.map { it.id }
        val ordered: List<Song>
        val first: Int
        if (sh) {
            val rest = list.filterIndexed { i, _ -> i != s }.shuffled()
            ordered = listOf(list[s]) + rest
            first = 0
        } else {
            ordered = list
            first = s
        }
        PlayerState.shuffle = sh
        resetVolume()
        player.setMediaItems(ordered.map { mediaItem(it) }, first, 0L)
        player.prepare()
        startService()
        player.play()
        saveSoon()
    }

    fun shuffleAll(list: List<Song>) {
        if (list.isEmpty()) return
        play(list, (list.indices).random(), true)
    }

    fun toggle() {
        if (player.mediaItemCount == 0) {
            restore(autoPlay = true)
            return
        }
        if (player.isPlaying) {
            player.pause()
        } else {
            if (player.playbackState == Player.STATE_ENDED) player.seekTo(0, 0L)
            if (player.playbackState == Player.STATE_IDLE) player.prepare()
            startService()
            player.play()
        }
    }

    fun pause() {
        if (player.isPlaying) player.pause()
    }

    fun resume() {
        if (!player.isPlaying && player.mediaItemCount > 0) {
            startService()
            player.play()
        }
    }

    fun next() {
        if (player.hasNextMediaItem()) player.seekToNextMediaItem()
    }

    fun previous() {
        if (player.currentPosition > 3000 || !player.hasPreviousMediaItem()) {
            player.seekTo(0)
            tick()
        } else {
            player.seekToPreviousMediaItem()
        }
    }

    fun seekTo(ms: Long) {
        player.seekTo(ms.coerceAtLeast(0L))
        tick()
    }

    fun jumpTo(index: Int) {
        if (index in 0 until player.mediaItemCount) {
            player.seekTo(index, 0L)
            player.play()
        }
    }

    fun isCurrent(song: Song) = PlayerState.current?.id == song.id

    // ---- queue ----------------------------------------------------------------------------------

    fun addToQueue(songs: List<Song>) {
        if (songs.isEmpty()) return
        if (player.mediaItemCount == 0) {
            play(songs, 0, false)
            return
        }
        player.addMediaItems(songs.map { mediaItem(it) })
        original = original + songs.map { it.id }
        toast(if (songs.size == 1) "Added to queue" else "${songs.size} songs added to queue")
    }

    fun playNext(songs: List<Song>) {
        if (songs.isEmpty()) return
        if (player.mediaItemCount == 0) {
            play(songs, 0, false)
            return
        }
        val at = player.currentMediaItemIndex + 1
        player.addMediaItems(at, songs.map { mediaItem(it) })
        val cur = PlayerState.current?.id
        val pos = original.indexOf(cur ?: -1L)
        original = if (pos >= 0) original.take(pos + 1) + songs.map { it.id } + original.drop(pos + 1) else original + songs.map { it.id }
        toast(if (songs.size == 1) "Playing next" else "${songs.size} songs play next")
    }

    fun removeFromQueue(index: Int) {
        if (index in 0 until player.mediaItemCount) {
            val id = player.getMediaItemAt(index).mediaId.toLongOrNull()
            player.removeMediaItem(index)
            if (id != null) {
                val at = original.indexOf(id)
                if (at >= 0) original = original.toMutableList().also { it.removeAt(at) }
            }
        }
    }

    fun moveInQueue(from: Int, to: Int) {
        val n = player.mediaItemCount
        if (from in 0 until n && to in 0 until n && from != to) player.moveMediaItem(from, to)
    }

    fun clearUpcoming() {
        val n = player.mediaItemCount
        val cur = player.currentMediaItemIndex
        if (cur + 1 < n) player.removeMediaItems(cur + 1, n)
    }

    fun toggleShuffle() {
        val n = player.mediaItemCount
        val turnOn = !PlayerState.shuffle
        PlayerState.shuffle = turnOn
        if (n > 1) {
            val cur = player.currentMediaItemIndex
            val currentId = player.getMediaItemAt(cur).mediaId.toLongOrNull()
            if (turnOn) {
                val ids = PlayerState.queue
                original = ids
                val others = ids.filterIndexed { i, _ -> i != cur }.shuffled()
                val songs = Library.songs(others)
                if (cur + 1 < n) player.removeMediaItems(cur + 1, n)
                if (cur > 0) player.removeMediaItems(0, cur)
                player.addMediaItems(songs.map { mediaItem(it) })
            } else {
                val k = original.indexOf(currentId ?: -1L)
                if (k >= 0) {
                    val before = Library.songs(original.take(k))
                    val after = Library.songs(original.drop(k + 1))
                    if (cur + 1 < n) player.removeMediaItems(cur + 1, n)
                    if (cur > 0) player.removeMediaItems(0, cur)
                    player.addMediaItems(0, before.map { mediaItem(it) })
                    player.addMediaItems(after.map { mediaItem(it) })
                }
            }
        }
        saveSoon()
    }

    fun cycleRepeat() {
        player.repeatMode = when (player.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
    }

    // ---- speed, pitch, A-B loop -------------------------------------------------------------------

    fun setSpeed(speed: Float) {
        PlayerState.speed = speed
        player.playbackParameters = PlaybackParameters(speed, PlayerState.pitch)
    }

    fun setPitch(pitch: Float) {
        PlayerState.pitch = pitch
        player.playbackParameters = PlaybackParameters(PlayerState.speed, pitch)
    }

    fun resetSpeedPitch() {
        PlayerState.speed = 1f
        PlayerState.pitch = 1f
        player.playbackParameters = PlaybackParameters(1f, 1f)
    }

    fun markLoopStart() {
        PlayerState.loopA = player.currentPosition
        if (PlayerState.loopB in 0..PlayerState.loopA) PlayerState.loopB = -1L
    }

    fun markLoopEnd() {
        val pos = player.currentPosition
        if (PlayerState.loopA in 0 until pos) {
            PlayerState.loopB = pos
            player.seekTo(PlayerState.loopA)
        }
    }

    fun clearLoop() {
        PlayerState.loopA = -1L
        PlayerState.loopB = -1L
    }

    // ---- sleep timer ------------------------------------------------------------------------------

    fun sleepIn(minutes: Int) {
        PlayerState.sleepEndOfSong = false
        player.pauseAtEndOfMediaItems = false
        sleepEndAt = SystemClock.elapsedRealtime() + minutes * 60_000L
        PlayerState.sleepRemainingMs = minutes * 60_000L
        startTicker()
    }

    fun sleepAtEndOfSong() {
        sleepEndAt = 0L
        PlayerState.sleepRemainingMs = 0L
        PlayerState.sleepEndOfSong = true
        player.pauseAtEndOfMediaItems = true
    }

    fun cancelSleep() {
        sleepEndAt = 0L
        PlayerState.sleepRemainingMs = 0L
        PlayerState.sleepEndOfSong = false
        player.pauseAtEndOfMediaItems = false
        resetVolume()
    }

    // ---- saving and restoring what was playing ------------------------------------------------------

    private val saver = Runnable { saveNow() }

    private fun saveSoon() {
        handler.removeCallbacks(saver)
        handler.postDelayed(saver, 1000)
    }

    fun saveNow() {
        if (!ready) return
        handler.removeCallbacks(saver)
        val ids = PlayerState.queue
        if (ids.isEmpty()) return
        Prefs.putString("q", ids.take(4000).joinToString(","))
        Prefs.putString("q_orig", original.take(4000).joinToString(","))
        Prefs.putLong("q_cur", PlayerState.current?.id ?: -1L)
        Prefs.putLong("q_pos", player.currentPosition.coerceAtLeast(0L))
        Prefs.putBool("q_shuffle", PlayerState.shuffle)
        Prefs.putInt("q_repeat", player.repeatMode)
    }

    private var restoring = false
    private var wantAutoPlay = false

    /** Puts the last queue back (paused) after the app was closed. */
    fun restore(autoPlay: Boolean = false) {
        if (!ready) return
        if (autoPlay) wantAutoPlay = true
        if (player.mediaItemCount > 0) {
            if (autoPlay) resume()
            wantAutoPlay = false
            return
        }
        if (restoring) return
        val saved = Prefs.getString("q", "")
        if (saved.isBlank()) {
            wantAutoPlay = false
            return
        }
        restoring = true
        AppScope.launch {
            if (!Library.loaded) Library.refresh(app)
            snapshotFlow { Library.loaded }.first { it }
            restoring = false
            if (player.mediaItemCount > 0) return@launch
            val songs = Library.songs(saved.split(',').mapNotNull { it.toLongOrNull() })
            if (songs.isEmpty()) {
                wantAutoPlay = false
                return@launch
            }
            val cur = Prefs.getLong("q_cur", -1L)
            val idx = songs.indexOfFirst { it.id == cur }.coerceAtLeast(0)
            val pos = Prefs.getLong("q_pos", 0L)
            original = Prefs.getString("q_orig", "").split(',').mapNotNull { it.toLongOrNull() }.ifEmpty { songs.map { it.id } }
            PlayerState.shuffle = Prefs.getBool("q_shuffle", false)
            player.repeatMode = Prefs.getInt("q_repeat", Player.REPEAT_MODE_OFF)
            player.setMediaItems(songs.map { mediaItem(it) }, idx, pos)
            player.prepare()
            if (wantAutoPlay) {
                startService()
                player.play()
            }
            wantAutoPlay = false
        }
    }

    private fun toast(text: String) {
        Toast.makeText(app, text, Toast.LENGTH_SHORT).show()
    }

    private const val SLEEP_FADE_MS = 15_000L
}
