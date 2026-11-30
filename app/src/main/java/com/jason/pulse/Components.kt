package com.jason.pulse

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Click without the grey ripple, like iOS. */
@Composable
fun Modifier.tap(onClick: () -> Unit): Modifier =
    this.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)

@Composable
fun Title(text: String, modifier: Modifier = Modifier) {
    Text(text, color = colors.text, fontSize = 32.sp, fontWeight = FontWeight.Bold, modifier = modifier)
}

@Composable
fun SectionHeader(text: String, action: String? = null, onAction: () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, color = colors.text, fontSize = 21.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        if (action != null) Text(action, color = colors.accent, fontSize = 15.sp, modifier = Modifier.tap(onAction))
    }
}

@Composable
fun IconBtn(icon: ImageVector, desc: String, tint: Color = colors.text, size: Dp = 44.dp, iconSize: Dp = 24.dp, onClick: () -> Unit) {
    Box(Modifier.size(size).clip(CircleShape).tap(onClick), contentAlignment = Alignment.Center) {
        Icon(icon, desc, tint = tint, modifier = Modifier.size(iconSize))
    }
}

@Composable
fun BackBar(title: String, onBack: () -> Unit, trailing: @Composable RowScope.() -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconBtn(Icons.AutoMirrored.Filled.ArrowBack, "Back", onClick = onBack)
        Text(
            title, color = colors.text, fontSize = 20.sp, fontWeight = FontWeight.Bold, maxLines = 1,
            overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(horizontal = 6.dp),
        )
        trailing()
    }
}

@Composable
fun Chip(text: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.clip(RoundedCornerShape(20.dp))
            .background(if (selected) colors.accent else colors.surface)
            .tap(onClick).padding(horizontal = 16.dp, vertical = 9.dp),
    ) {
        Text(text, color = if (selected) Color.White else colors.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun ActionButton(text: String, icon: ImageVector, filled: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Row(
        modifier.clip(RoundedCornerShape(16.dp))
            .background(if (filled) colors.accent else colors.surface)
            .tap(onClick).padding(vertical = 13.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = if (filled) Color.White else colors.accent, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
        Text(text, color = if (filled) Color.White else colors.accent, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun EmptyNote(title: String, text: String, icon: ImageVector = Icons.Filled.MusicNote) {
    Column(Modifier.fillMaxWidth().padding(40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(icon, null, tint = colors.secondary, modifier = Modifier.size(46.dp))
        Spacer(Modifier.height(12.dp))
        Text(title, color = colors.text, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        Text(text, color = colors.secondary, fontSize = 14.sp, lineHeight = 20.sp, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    }
}

/** One song in a list. Tap plays, long press or the dots open the menu. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SongRow(song: Song, onClick: () -> Unit, modifier: Modifier = Modifier, subtitle: String? = null, showArt: Boolean = true, number: Int? = null) {
    val playing = PlayerState.current?.id == song.id
    Row(
        modifier.fillMaxWidth()
            .combinedClickable(
                interactionSource = remember { MutableInteractionSource() }, indication = null,
                onClick = onClick, onLongClick = { Sheets.songMenu = song },
            )
            .padding(start = 20.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (number != null) {
            Text("$number", color = colors.secondary, fontSize = 15.sp, modifier = Modifier.width(30.dp))
        }
        if (showArt) {
            Box {
                CoverImage(song, 52.dp, 10.dp)
                if (playing) {
                    Box(Modifier.size(52.dp).clip(RoundedCornerShape(10.dp)).background(Color.Black.copy(alpha = 0.45f)), contentAlignment = Alignment.Center) {
                        Icon(Icons.Filled.GraphicEq, null, tint = Color.White, modifier = Modifier.size(24.dp))
                    }
                }
            }
            Spacer(Modifier.width(14.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(
                song.title, color = if (playing) colors.accent else colors.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Text(
                subtitle ?: "${song.artist} · ${song.album}", color = colors.secondary, fontSize = 13.sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        if (Store.isFavorite(song.id)) {
            Icon(Icons.Filled.Favorite, null, tint = colors.accent, modifier = Modifier.padding(horizontal = 4.dp).size(14.dp))
        }
        IconBtn(Icons.Filled.MoreVert, "More", tint = colors.secondary, size = 40.dp, iconSize = 20.dp) { Sheets.songMenu = song }
    }
}

/** A square cover with a title below, used in rows of albums and playlists. */
@Composable
fun CoverCard(song: Song?, title: String, subtitle: String, width: Dp = 140.dp, onClick: () -> Unit) {
    Column(Modifier.width(width).tap(onClick)) {
        CoverImage(song, width, 16.dp)
        Spacer(Modifier.height(8.dp))
        Text(title, color = colors.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(subtitle, color = colors.secondary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Plays a list of songs starting at [index], respecting the shuffle button. */
fun playList(list: List<Song>, index: Int) {
    PulseEngine.play(list, index)
    Nav.nowPlaying = false
}

/** The standard header of a list of songs: Play and Shuffle buttons. */
@Composable
fun PlayShuffleRow(songs: List<Song>) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        ActionButton("Play", Icons.Filled.PlayArrow, true, Modifier.weight(1f)) { PulseEngine.play(songs, 0, false) }
        ActionButton("Shuffle", Icons.Filled.Shuffle, false, Modifier.weight(1f)) { PulseEngine.shuffleAll(songs) }
    }
}

@Composable
fun GlassCircleButton(icon: ImageVector, desc: String, onClick: () -> Unit) {
    Box(Modifier.size(44.dp).glass(CircleShape).tap(onClick), contentAlignment = Alignment.Center) {
        Icon(icon, desc, tint = colors.text, modifier = Modifier.size(22.dp))
    }
}

@Composable
fun Toggle(on: Boolean, onChange: (Boolean) -> Unit) {
    val track = if (on) Color(0xFF34C759) else colors.surfaceHigh
    Box(
        Modifier.width(52.dp).height(32.dp).clip(RoundedCornerShape(16.dp)).background(track).tap { onChange(!on) }.padding(3.dp),
        contentAlignment = if (on) Alignment.CenterEnd else Alignment.CenterStart,
    ) {
        Box(Modifier.size(26.dp).clip(CircleShape).background(Color.White))
    }
}

@Composable
fun SettingRow(title: String, subtitle: String? = null, trailing: @Composable () -> Unit = {}, onClick: (() -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().then(if (onClick != null) Modifier.tap(onClick) else Modifier).padding(horizontal = 18.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, color = colors.text, fontSize = 16.sp)
            if (subtitle != null) Text(subtitle, color = colors.secondary, fontSize = 13.sp, lineHeight = 18.sp)
        }
        trailing()
    }
}

@Composable
fun Card(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth().padding(horizontal = 16.dp).clip(RoundedCornerShape(18.dp)).background(colors.surface), content = content)
}

@Composable
fun Divider() {
    Box(Modifier.fillMaxWidth().padding(start = 18.dp).height(0.5.dp).background(colors.divider))
}

@Composable
fun GlassPanel(modifier: Modifier = Modifier, shape: androidx.compose.ui.graphics.Shape = RoundedCornerShape(22.dp), content: @Composable BoxScope.() -> Unit) {
    Box(modifier.glass(shape), content = content)
}

val BottomSpace = 190.dp
