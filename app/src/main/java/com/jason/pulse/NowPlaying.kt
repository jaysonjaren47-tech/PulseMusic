package com.jason.pulse

import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun NowPlayingScreen() {
    val accent = Color(PlayerState.accent)
    Box(Modifier.fillMaxSize().background(colors.background).tap { }) {
        val backdrop = PlayerState.backdrop
        if (backdrop != null) {
            Image(
                backdrop.asImageBitmap(), null,
                Modifier.fillMaxSize().alpha(if (colors.isDark) 0.6f else 0.45f),
                contentScale = ContentScale.Crop,
            )
        }
        Box(Modifier.fillMaxSize().background(accent.copy(alpha = if (colors.isDark) 0.16f else 0.10f)))
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(listOf(Color.Transparent, colors.background.copy(alpha = 0.55f), colors.background.copy(alpha = 0.92f))),
            ),
        )
        Crossfade(Nav.npPage, label = "np") { page ->
            when (page) {
                NpPage.Player -> PlayerPage()
                NpPage.Lyrics -> LyricsPage()
                NpPage.Queue -> QueuePage()
                NpPage.Equalizer -> Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
                    BackBar("Equalizer", { Nav.npPage = NpPage.Player })
                    EqualizerPanel()
                }
            }
        }
    }
}

@Composable
private fun PlayerPage() {
    val context = LocalContext.current
    val song = PlayerState.current
    val accent = Color(PlayerState.accent)
    var dx by remember { mutableStateOf(0f) }

    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 24.dp)) {
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconBtn(Icons.Filled.KeyboardArrowDown, "Close", iconSize = 30.dp) { Nav.nowPlaying = false }
            Text("Now Playing", color = colors.secondary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
            IconBtn(Icons.Filled.MoreVert, "More") { if (song != null) Sheets.songMenu = song }
        }

        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
            val side = minOf(maxWidth, maxHeight)
            val scale by animateFloatAsState(if (PlayerState.isPlaying) 1f else 0.88f, spring(dampingRatio = Spring.DampingRatioMediumBouncy), label = "art")
            Box(
                Modifier.size(side)
                    .graphicsLayer(scaleX = scale, scaleY = scale, translationX = dx * 0.35f)
                    .shadow(24.dp, RoundedCornerShape(28.dp), ambientColor = accent, spotColor = accent)
                    .pointerInput(Unit) {
                        detectHorizontalDragGestures(
                            onDragStart = { dx = 0f },
                            onDragEnd = {
                                if (dx < -140f) PulseEngine.next() else if (dx > 140f) PulseEngine.previous()
                                dx = 0f
                            },
                            onDragCancel = { dx = 0f },
                        ) { change, amount ->
                            change.consume()
                            dx += amount
                        }
                    },
            ) {
                CoverImage(song, side, 28.dp)
            }
        }

        Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(song?.title ?: "Nothing playing", color = colors.text, fontSize = 24.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    song?.artist ?: "", color = accent, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.tap { if (song != null) Nav.push(Screen.ArtistOf(song.artist)) },
                )
            }
            if (song != null) {
                val fav = Store.isFavorite(song.id)
                IconBtn(if (fav) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder, "Favourite", tint = if (fav) colors.accent else colors.text, iconSize = 28.dp) {
                    Store.toggleFavorite(song.id)
                }
            }
        }

        Spacer(Modifier.height(8.dp))
        SeekBar(color = accent)
        if (PlayerState.loopA >= 0) {
            val b = PlayerState.loopB
            Text(
                "Loop  ${formatTime(PlayerState.loopA)}" + if (b >= 0) " - ${formatTime(b)}" else " - …",
                color = accent, fontSize = 12.sp, modifier = Modifier.align(Alignment.CenterHorizontally),
            )
        }

        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            IconBtn(Icons.Filled.Shuffle, "Shuffle", tint = if (PlayerState.shuffle) accent else colors.secondary, size = 50.dp) { PulseEngine.toggleShuffle() }
            IconBtn(Icons.Filled.SkipPrevious, "Previous", size = 60.dp, iconSize = 38.dp) { PulseEngine.previous() }
            Box(Modifier.size(76.dp).clip(CircleShape).background(accent).tap { PulseEngine.toggle() }, contentAlignment = Alignment.Center) {
                Icon(if (PlayerState.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow, "Play or pause", tint = Color.White, modifier = Modifier.size(44.dp))
            }
            IconBtn(Icons.Filled.SkipNext, "Next", size = 60.dp, iconSize = 38.dp) { PulseEngine.next() }
            IconBtn(
                if (PlayerState.repeat == 2) Icons.Filled.RepeatOne else Icons.Filled.Repeat, "Repeat",
                tint = if (PlayerState.repeat != 0) accent else colors.secondary, size = 50.dp,
            ) { PulseEngine.cycleRepeat() }
        }

        if (Prefs.showVisualizer) {
            VisualizerBars(Modifier.height(40.dp).padding(vertical = 2.dp), accent)
        } else {
            Spacer(Modifier.height(8.dp))
        }

        Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            IconBtn(Icons.Filled.Subject, "Lyrics", size = 48.dp) { Nav.npPage = NpPage.Lyrics }
            IconBtn(Icons.Filled.QueueMusic, "Queue", size = 48.dp) { Nav.npPage = NpPage.Queue }
            IconBtn(Icons.Filled.Equalizer, "Equalizer", size = 48.dp, tint = if (Effects.eqEnabled) accent else colors.text) { Nav.npPage = NpPage.Equalizer }
            IconBtn(
                Icons.Filled.Bedtime, "Sleep timer", size = 48.dp,
                tint = if (PlayerState.sleepRemainingMs > 0 || PlayerState.sleepEndOfSong) accent else colors.text,
            ) { Sheets.sleepSheet = true }
            IconBtn(
                Icons.Filled.Speed, "Speed and loop", size = 48.dp,
                tint = if (PlayerState.speed != 1f || PlayerState.pitch != 1f || PlayerState.loopA >= 0) accent else colors.text,
            ) { Sheets.speedSheet = true }
            IconBtn(Icons.Filled.Share, "Share", size = 48.dp) {
                if (song != null) ShareCard.shareCard(context, song, PlayerState.accent)
            }
        }
    }
}

// ---- lyrics ---------------------------------------------------------------------------------------

@Composable
private fun LyricsPage() {
    val song = PlayerState.current
    val context = LocalContext.current
    if (song == null) {
        LaunchedEffect(Unit) { Nav.npPage = NpPage.Player }
        return
    }
    var lyrics by remember(song.id) { mutableStateOf<Lyrics?>(null) }
    var loading by remember(song.id) { mutableStateOf(true) }
    var reload by remember(song.id) { mutableStateOf(0) }
    LaunchedEffect(song.id, reload) {
        loading = true
        lyrics = withContext(Dispatchers.IO) {
            try { LyricsRepo.load(context, song, true, reload > 0) } catch (e: Exception) { null }
        }
        loading = false
    }
    val accent = Color(PlayerState.accent)

    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            IconBtn(Icons.AutoMirrored.Filled.ArrowBack, "Back") { Nav.npPage = NpPage.Player }
            Column(Modifier.weight(1f).padding(horizontal = 6.dp)) {
                Text(song.title, color = colors.text, fontSize = 17.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(song.artist, color = colors.secondary, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            IconBtn(Icons.Filled.Refresh, "Search online again") { reload++ }
        }
        val l = lyrics
        when {
            loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("Looking for lyrics…", color = colors.secondary, fontSize = 16.sp)
            }
            l == null -> EmptyNote(
                "No lyrics found",
                "Pulse looks for a .lrc file with the same name next to the song" +
                    (if (Prefs.onlineLyrics) ", then searches online." else ". Turn on online lyrics in Settings to search the internet."),
                Icons.Filled.Subject,
            )
            else -> {
                val listState = rememberLazyListState()
                val idx = if (l.synced) LyricsRepo.currentIndex(l, PlayerState.positionMs) else -1
                LaunchedEffect(idx) {
                    if (idx >= 0) listState.animateScrollToItem((idx - 3).coerceAtLeast(0))
                }
                LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = PaddingValues(start = 28.dp, end = 28.dp, top = 24.dp, bottom = 260.dp)) {
                    itemsIndexed(l.lines) { i, line ->
                        val current = i == idx
                        val color by animateColorAsState(
                            if (!l.synced) colors.text else if (current) colors.text else colors.secondary.copy(alpha = 0.75f), label = "lyric",
                        )
                        Text(
                            line.text.ifBlank { "♪" }, color = color,
                            fontSize = if (!l.synced) 19.sp else if (current) 28.sp else 23.sp,
                            lineHeight = if (!l.synced) 28.sp else 34.sp,
                            fontWeight = if (l.synced) FontWeight.Bold else FontWeight.Medium,
                            modifier = Modifier.fillMaxWidth().padding(vertical = if (l.synced) 9.dp else 4.dp)
                                .then(if (l.synced) Modifier.tap { PulseEngine.seekTo(line.timeMs) } else Modifier),
                        )
                    }
                    item {
                        Text(
                            "Lyrics from " + (if (l.source == "lrclib") "LRCLIB" else "a file on your phone"),
                            color = colors.secondary, fontSize = 12.sp, modifier = Modifier.padding(top = 24.dp),
                        )
                    }
                }
            }
        }
    }
}

// ---- queue ----------------------------------------------------------------------------------------

@Composable
private fun QueuePage() {
    val ids = PlayerState.queue
    val current = PlayerState.index
    val listState = rememberLazyListState()
    LaunchedEffect(Unit) { if (current > 0) listState.scrollToItem((current - 1).coerceAtLeast(0)) }

    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        BackBar("Queue", { Nav.npPage = NpPage.Player }) {
            Text(
                "Save", color = colors.accent, fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.tap {
                    val songs = Library.songs(ids)
                    Sheets.prompt = Sheets.Prompt("Save queue as playlist", "My queue", "Save") { name -> Store.createPlaylist(name, songs.map { it.id }) }
                }.padding(8.dp),
            )
            Text(
                "Clear next", color = colors.accent, fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.tap { PulseEngine.clearUpcoming() }.padding(8.dp),
            )
        }
        Text("${ids.size} songs" + if (PlayerState.shuffle) " · shuffled" else "", color = colors.secondary, fontSize = 13.sp, modifier = Modifier.padding(start = 20.dp, bottom = 6.dp))
        LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = PaddingValues(bottom = 40.dp)) {
            itemsIndexed(ids, key = { i, id -> "$i-$id" }) { i, id ->
                val s = Library.song(id)
                if (s != null) {
                    val playing = i == current
                    Row(
                        Modifier.fillMaxWidth().tap { PulseEngine.jumpTo(i) }.padding(start = 20.dp, end = 2.dp, top = 5.dp, bottom = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box {
                            CoverImage(s, 46.dp, 10.dp)
                            if (playing) {
                                Box(Modifier.size(46.dp).clip(RoundedCornerShape(10.dp)).background(Color.Black.copy(alpha = 0.45f)), contentAlignment = Alignment.Center) {
                                    Icon(Icons.Filled.GraphicEq, null, tint = Color.White, modifier = Modifier.size(22.dp))
                                }
                            }
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(s.title, color = if (playing) colors.accent else colors.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(s.artist, color = colors.secondary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        IconBtn(Icons.Filled.KeyboardArrowUp, "Move up", tint = colors.secondary, size = 36.dp, iconSize = 22.dp) { PulseEngine.moveInQueue(i, i - 1) }
                        IconBtn(Icons.Filled.KeyboardArrowDown, "Move down", tint = colors.secondary, size = 36.dp, iconSize = 22.dp) { PulseEngine.moveInQueue(i, i + 1) }
                        IconBtn(Icons.Filled.Close, "Remove", tint = colors.secondary, size = 36.dp, iconSize = 20.dp) { PulseEngine.removeFromQueue(i) }
                    }
                }
            }
        }
    }
}
