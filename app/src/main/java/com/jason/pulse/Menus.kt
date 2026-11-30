package com.jason.pulse

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** A dim background with a glass sheet sliding up from the bottom. */
@Composable
fun BottomSheet(visible: Boolean, onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    AnimatedVisibility(visible, enter = fadeIn(), exit = fadeOut()) {
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.5f)).tap(onDismiss))
    }
    AnimatedVisibility(
        visible, enter = slideInVertically { it }, exit = slideOutVertically { it },
        modifier = Modifier.fillMaxSize(),
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
            Column(
                Modifier.fillMaxWidth().heightIn(max = 640.dp)
                    .glass(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp), colors.surface)
                    .tap { }
                    .navigationBarsPadding().padding(top = 10.dp, bottom = 16.dp),
            ) {
                Box(Modifier.align(Alignment.CenterHorizontally).width(40.dp).height(5.dp).clip(RoundedCornerShape(3.dp)).background(colors.secondary.copy(alpha = 0.5f)))
                Spacer(Modifier.height(10.dp))
                content()
            }
        }
    }
}

@Composable
fun MenuItem(icon: ImageVector, text: String, tint: Color = colors.text, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().tap(onClick).padding(horizontal = 22.dp, vertical = 13.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = if (tint == colors.text) colors.accent else tint, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(16.dp))
        Text(text, color = tint, fontSize = 16.sp)
    }
}

/** All pop-ups, drawn above everything else. */
@Composable
fun SheetsHost() {
    val context = LocalContext.current
    val menuSong = Sheets.songMenu
    var lastMenu by remember { mutableStateOf<Song?>(null) }
    if (menuSong != null) lastMenu = menuSong

    BottomSheet(menuSong != null, { Sheets.songMenu = null }) {
        val s = lastMenu
        if (s != null) {
            Row(Modifier.padding(horizontal = 22.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                CoverImage(s, 56.dp, 12.dp)
                Spacer(Modifier.width(14.dp))
                Column {
                    Text(s.title, color = colors.text, fontSize = 17.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(s.artist, color = colors.secondary, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Spacer(Modifier.height(6.dp))
            Column(Modifier.verticalScroll(rememberScrollState())) {
                MenuItem(Icons.Filled.SkipNext, "Play next") { PulseEngine.playNext(listOf(s)); Sheets.songMenu = null }
                MenuItem(Icons.Filled.QueueMusic, "Add to queue") { PulseEngine.addToQueue(listOf(s)); Sheets.songMenu = null }
                MenuItem(if (Store.isFavorite(s.id)) Icons.Filled.FavoriteBorder else Icons.Filled.Favorite, if (Store.isFavorite(s.id)) "Remove from favourites" else "Add to favourites") {
                    Store.toggleFavorite(s.id); Sheets.songMenu = null
                }
                MenuItem(Icons.Filled.PlaylistAdd, "Add to playlist") { Sheets.pickPlaylistFor = listOf(s); Sheets.songMenu = null }
                MenuItem(Icons.Filled.Album, "Go to album") {
                    Sheets.songMenu = null
                    if (s.albumId > 0) Nav.push(Screen.Album(s.albumId))
                }
                MenuItem(Icons.Filled.Person, "Go to artist") { Sheets.songMenu = null; Nav.push(Screen.ArtistOf(s.artist)) }
                MenuItem(Icons.Filled.Share, "Send song file") { Sheets.songMenu = null; ShareCard.shareFile(context, s) }
                MenuItem(Icons.Filled.ContentCut, "Make ringtone") { Sheets.songMenu = null; Nav.push(Screen.RingtoneOf(s.id)) }
                MenuItem(Icons.Filled.Info, "Song info") { Sheets.songMenu = null; Sheets.songInfo = s }
            }
        }
    }

    // pick a playlist
    val picking = Sheets.pickPlaylistFor
    var lastPick by remember { mutableStateOf<List<Song>>(emptyList()) }
    if (picking != null) lastPick = picking
    BottomSheet(picking != null, { Sheets.pickPlaylistFor = null }) {
        Text("Add to playlist", color = colors.text, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 22.dp, vertical = 6.dp))
        MenuItem(Icons.Filled.Add, "New playlist") {
            val songs = lastPick
            Sheets.pickPlaylistFor = null
            Sheets.prompt = Sheets.Prompt("New playlist", "", "Create") { name ->
                Store.createPlaylist(name, songs.map { it.id }) {}
                Toast.makeText(context, "Playlist created", Toast.LENGTH_SHORT).show()
            }
        }
        LazyColumn(Modifier.heightIn(max = 380.dp)) {
            items(Store.playlists, key = { it.id }) { p ->
                MenuItem(Icons.Filled.PlaylistPlay, "${p.name} · ${p.songIds.size}") {
                    Store.addToPlaylist(p.id, lastPick.map { it.id })
                    Toast.makeText(context, "Added to ${p.name}", Toast.LENGTH_SHORT).show()
                    Sheets.pickPlaylistFor = null
                }
            }
        }
    }

    SleepSheet()
    SpeedSheet()
    PromptDialog()
    ConfirmDialog()
    InfoDialog()
}

@Composable
fun PromptDialog() {
    val p = Sheets.prompt
    var text by remember { mutableStateOf("") }
    var shown by remember { mutableStateOf<Sheets.Prompt?>(null) }
    if (p != null && shown !== p) {
        shown = p
        text = p.initial
    }
    if (p == null) return
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f)).tap { Sheets.prompt = null }, contentAlignment = Alignment.Center) {
        Column(Modifier.padding(32.dp).fillMaxWidth().glass(RoundedCornerShape(24.dp), colors.surface).tap { }.padding(22.dp)) {
            Text(p.title, color = colors.text, fontSize = 19.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(14.dp))
            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(colors.surfaceHigh).padding(14.dp)) {
                BasicTextField(
                    text, { text = it }, singleLine = true,
                    textStyle = TextStyle(color = colors.text, fontSize = 17.sp, fontFamily = InterFamily),
                    cursorBrush = SolidColor(colors.accent),
                )
            }
            Spacer(Modifier.height(18.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(colors.surfaceHigh).tap { Sheets.prompt = null }.padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
                    Text("Cancel", color = colors.text, fontSize = 16.sp)
                }
                Box(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(colors.accent).tap {
                    val v = text.trim()
                    Sheets.prompt = null
                    if (v.isNotEmpty()) p.onDone(v)
                }.padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
                    Text(p.button, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
fun ConfirmDialog() {
    val c = Sheets.confirm ?: return
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f)).tap { Sheets.confirm = null }, contentAlignment = Alignment.Center) {
        Column(Modifier.padding(32.dp).fillMaxWidth().glass(RoundedCornerShape(24.dp), colors.surface).tap { }.padding(22.dp)) {
            Text(c.title, color = colors.text, fontSize = 19.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            Text(c.message, color = colors.secondary, fontSize = 15.sp, lineHeight = 21.sp)
            Spacer(Modifier.height(18.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(colors.surfaceHigh).tap { Sheets.confirm = null }.padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
                    Text("Cancel", color = colors.text, fontSize = 16.sp)
                }
                Box(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(Color(0xFFFF453A)).tap {
                    Sheets.confirm = null
                    c.onYes()
                }.padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
                    Text(c.button, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
fun InfoDialog() {
    val s = Sheets.songInfo ?: return
    fun row(k: String, v: String) = k to v
    val rows = listOf(
        row("Title", s.title), row("Artist", s.artist), row("Album", s.album),
        row("Genre", s.genre.ifBlank { "-" }), row("Year", if (s.year > 0) s.year.toString() else "-"),
        row("Length", formatTime(s.durationMs)), row("Type", s.mime.ifBlank { "-" }),
        row("Size", "%.1f MB".format(s.size / 1048576.0)), row("Where", s.path),
    )
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f)).tap { Sheets.songInfo = null }, contentAlignment = Alignment.Center) {
        Column(Modifier.padding(28.dp).fillMaxWidth().glass(RoundedCornerShape(24.dp), colors.surface).tap { }.padding(20.dp)) {
            Text("Song info", color = colors.text, fontSize = 19.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(10.dp))
            for ((k, v) in rows) {
                Row(Modifier.padding(vertical = 4.dp)) {
                    Text(k, color = colors.secondary, fontSize = 14.sp, modifier = Modifier.width(70.dp))
                    Text(v, color = colors.text, fontSize = 14.sp, modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
fun SleepSheet() {
    val options = listOf(5, 10, 15, 30, 45, 60, 90)
    BottomSheet(Sheets.sleepSheet, { Sheets.sleepSheet = false }) {
        Text("Sleep timer", color = colors.text, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 22.dp, vertical = 6.dp))
        val remaining = PlayerState.sleepRemainingMs
        if (remaining > 0) {
            Text("Stops in ${formatTime(remaining)}, with a soft fade", color = colors.secondary, fontSize = 14.sp, modifier = Modifier.padding(horizontal = 22.dp))
        } else if (PlayerState.sleepEndOfSong) {
            Text("Will stop when this song ends", color = colors.secondary, fontSize = 14.sp, modifier = Modifier.padding(horizontal = 22.dp))
        }
        Column(Modifier.verticalScroll(rememberScrollState())) {
            for (m in options) {
                MenuItem(Icons.Filled.Bedtime, "$m minutes") { PulseEngine.sleepIn(m); Sheets.sleepSheet = false }
            }
            MenuItem(Icons.Filled.MusicNote, "End of this song") { PulseEngine.sleepAtEndOfSong(); Sheets.sleepSheet = false }
            if (remaining > 0 || PlayerState.sleepEndOfSong) {
                MenuItem(Icons.Filled.Close, "Turn timer off", Color(0xFFFF453A)) { PulseEngine.cancelSleep(); Sheets.sleepSheet = false }
            }
        }
    }
}

@Composable
fun SpeedSheet() {
    BottomSheet(Sheets.speedSheet, { Sheets.speedSheet = false }) {
        Text("Speed, pitch and loop", color = colors.text, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 22.dp, vertical = 6.dp))
        Column(Modifier.padding(horizontal = 22.dp)) {
            Text("Speed  ${"%.2f".format(PlayerState.speed)}x", color = colors.text, fontSize = 15.sp)
            PulseSlider(PlayerState.speed, 0.5f, 2f, onChange = { PulseEngine.setSpeed((Math.round(it * 20) / 20f)) })
            Spacer(Modifier.height(6.dp))
            Text("Pitch  ${"%.2f".format(PlayerState.pitch)}x", color = colors.text, fontSize = 15.sp)
            PulseSlider(PlayerState.pitch, 0.5f, 1.5f, onChange = { PulseEngine.setPitch((Math.round(it * 20) / 20f)) })
            Spacer(Modifier.height(10.dp))
            Text(
                "A-B loop",
                color = colors.text, fontSize = 15.sp,
            )
            Text(
                "Repeat one part of the song, great for learning lyrics or a guitar solo. Press A at the start and B at the end.",
                color = colors.secondary, fontSize = 13.sp, lineHeight = 18.sp,
            )
            Spacer(Modifier.height(10.dp))
            val a = PlayerState.loopA
            val b = PlayerState.loopB
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ActionButton(if (a >= 0) "A  ${formatTime(a)}" else "Set A", Icons.Filled.Replay, a >= 0, Modifier.weight(1f)) { PulseEngine.markLoopStart() }
                ActionButton(if (b >= 0) "B  ${formatTime(b)}" else "Set B", Icons.Filled.Replay, b >= 0, Modifier.weight(1f)) { PulseEngine.markLoopEnd() }
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ActionButton("Clear loop", Icons.Filled.Close, false, Modifier.weight(1f)) { PulseEngine.clearLoop() }
                ActionButton("Reset speed", Icons.Filled.Speed, false, Modifier.weight(1f)) { PulseEngine.resetSpeedPitch() }
            }
        }
    }
}
