package com.jason.pulse

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private class StatsData(
    val totals: Store.Totals,
    val week: List<Pair<String, Long>>,
    val hours: IntArray,
    val songs: List<Pair<Song, Int>>,
    val artists: List<Pair<String, Int>>,
    val streak: Int,
)

@Composable
fun StatsScreen() {
    var range by remember { mutableStateOf(0) }
    var data by remember { mutableStateOf<StatsData?>(null) }
    LaunchedEffect(range, Library.songs.size) {
        data = withContext(Dispatchers.IO) {
            val now = System.currentTimeMillis() / 1000
            val since = when (range) {
                1 -> now - 30L * 86400
                2 -> now - 7L * 86400
                else -> 0L
            }
            val top = Store.topSongs(since, 200)
            val songs = top.mapNotNull { (id, n) -> Library.song(id)?.let { it to n } }
            val artists = songs.groupBy { it.first.artist }.map { (a, l) -> a to l.sumOf { it.second } }.sortedByDescending { it.second }
            StatsData(Store.totals(), Store.lastWeek(), Store.hourHistogram(), songs.take(10), artists.take(8), Store.streakDays())
        }
    }

    Column(Modifier.fillMaxSize()) {
        BackBar("Your stats", { Nav.pop() })
        val d = data
        if (d == null) {
            EmptyNote("Counting…", "")
            return
        }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = BottomSpace)) {
            if (d.totals.plays == 0) {
                EmptyNote("No listening yet", "Play some music and your numbers will appear here. A song counts after about 30 seconds.", Icons.Filled.BarChart)
                return@Column
            }
            Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StatCard("Time listened", formatLong(d.totals.listenedMs), Icons.Filled.Timer, Modifier.weight(1f))
                StatCard("Plays", d.totals.plays.toString(), Icons.Filled.PlayArrow, Modifier.weight(1f))
            }
            Spacer(Modifier.height(12.dp))
            Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StatCard("Different songs", d.totals.songs.toString(), Icons.Filled.MusicNote, Modifier.weight(1f))
                StatCard("Day streak", if (d.streak == 1) "1 day" else "${d.streak} days", Icons.Filled.Whatshot, Modifier.weight(1f))
            }

            SectionHeader("Last 7 days")
            val maxWeek = (d.week.maxOfOrNull { it.second } ?: 1L).coerceAtLeast(1L)
            Card {
                Row(Modifier.fillMaxWidth().padding(16.dp).height(140.dp), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.Bottom) {
                    for ((day, ms) in d.week) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(if (ms > 0) "${ms / 60000}m" else "", color = colors.secondary, fontSize = 10.sp)
                            Box(
                                Modifier.width(26.dp).height((90.dp * (ms.toFloat() / maxWeek)).coerceAtLeast(4.dp))
                                    .clip(RoundedCornerShape(7.dp)).background(if (ms > 0) colors.accent else colors.surfaceHigh),
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(day, color = colors.secondary, fontSize = 11.sp)
                        }
                    }
                }
            }

            SectionHeader("When you listen")
            val maxHour = (d.hours.maxOrNull() ?: 1).coerceAtLeast(1)
            Card {
                Column(Modifier.padding(16.dp)) {
                    Row(Modifier.fillMaxWidth().height(70.dp), horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.Bottom) {
                        for (h in 0 until 24) {
                            Box(
                                Modifier.weight(1f).height((70.dp * (d.hours[h].toFloat() / maxHour)).coerceAtLeast(3.dp))
                                    .clip(RoundedCornerShape(3.dp)).background(if (d.hours[h] > 0) colors.accent else colors.surfaceHigh),
                            )
                        }
                    }
                    Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
                        for (label in listOf("12 AM", "6 AM", "12 PM", "6 PM", "11 PM")) {
                            Text(label, color = colors.secondary, fontSize = 10.sp, modifier = Modifier.weight(1f))
                        }
                    }
                    val peak = d.hours.indices.maxByOrNull { d.hours[it] } ?: 0
                    Spacer(Modifier.height(8.dp))
                    Text("You listen most around ${hourLabel(peak)}.", color = colors.text, fontSize = 14.sp)
                }
            }

            Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Chip("All time", range == 0) { range = 0 }
                Chip("Last 30 days", range == 1) { range = 1 }
                Chip("Last 7 days", range == 2) { range = 2 }
            }

            SectionHeader("Top songs")
            if (d.songs.isEmpty()) Text("Nothing in this period yet.", color = colors.secondary, fontSize = 14.sp, modifier = Modifier.padding(horizontal = 20.dp))
            d.songs.forEachIndexed { i, (song, n) ->
                SongRow(song, { PulseEngine.play(d.songs.map { it.first }, i) }, subtitle = "${song.artist} · $n plays", number = i + 1)
            }

            SectionHeader("Top artists")
            d.artists.forEachIndexed { i, (name, n) ->
                Row(Modifier.fillMaxWidth().tap { Nav.push(Screen.ArtistOf(name)) }.padding(horizontal = 20.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("${i + 1}", color = colors.secondary, fontSize = 15.sp, modifier = Modifier.width(30.dp))
                    ArtistImage(name, 44.dp)
                    Spacer(Modifier.width(12.dp))
                    Text(name, color = colors.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    Text("$n plays", color = colors.secondary, fontSize = 13.sp)
                }
            }
        }
    }
}

private fun hourLabel(h: Int): String {
    val suffix = if (h < 12) "AM" else "PM"
    val hh = if (h % 12 == 0) 12 else h % 12
    return "$hh $suffix"
}

@Composable
private fun StatCard(title: String, value: String, icon: ImageVector, modifier: Modifier) {
    Column(modifier.clip(RoundedCornerShape(18.dp)).background(colors.surface).padding(16.dp)) {
        Icon(icon, null, tint = colors.accent, modifier = Modifier.size(22.dp))
        Spacer(Modifier.height(10.dp))
        Text(value, color = colors.text, fontSize = 22.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        Text(title, color = colors.secondary, fontSize = 13.sp)
    }
}
