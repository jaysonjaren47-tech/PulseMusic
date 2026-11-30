package com.jason.pulse

import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun RingtoneScreen(songId: Long) {
    val song = Library.song(songId)
    if (song == null) {
        LaunchedEffect(Unit) { Nav.pop() }
        return
    }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val dur = song.durationMs.coerceAtLeast(6000L)
    var start by remember { mutableStateOf(0f) }
    var length by remember { mutableStateOf(minOf(30000L, dur).toFloat()) }
    var busy by remember { mutableStateOf(false) }
    var previewing by remember { mutableStateOf(false) }
    val maxLen = minOf(40000L, dur).toFloat()
    val end = minOf(start + length, dur.toFloat())
    val supported = song.mime.contains("mpeg") || song.mime.contains("mp4") || song.mime.contains("aac") ||
        song.path.lowercase().endsWith(".mp3") || song.path.lowercase().endsWith(".m4a")

    DisposableEffect(Unit) {
        onDispose { if (previewing) PulseEngine.clearLoop() }
    }

    fun preview() {
        if (previewing) {
            PulseEngine.clearLoop()
            PulseEngine.pause()
            previewing = false
            return
        }
        if (PlayerState.current?.id != song.id) PulseEngine.play(listOf(song), 0, false)
        PulseEngine.resume()
        PulseEngine.seekTo(start.toLong())
        PlayerState.loopA = start.toLong()
        PlayerState.loopB = end.toLong()
        previewing = true
    }

    fun make(type: Int, label: String) {
        if (busy) return
        busy = true
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                RingtoneMaker.cut(context, song, start.toLong(), end.toLong(), song.title + " (Pulse cut)")
            }
            busy = false
            val uri = result.uri
            if (uri == null) {
                Toast.makeText(context, result.error ?: "Something went wrong", Toast.LENGTH_LONG).show()
                return@launch
            }
            if (RingtoneMaker.canWriteSettings(context)) {
                val ok = RingtoneMaker.setAs(context, uri, type)
                Toast.makeText(context, if (ok) "Set as your $label" else "Saved in your Ringtones folder", Toast.LENGTH_LONG).show()
            } else {
                Toast.makeText(context, "Saved. Allow Pulse to change system settings, then tap the button again.", Toast.LENGTH_LONG).show()
                try {
                    context.startActivity(
                        Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.parse("package:" + context.packageName)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    )
                } catch (e: Exception) { }
            }
        }
    }

    Column(Modifier.fillMaxSize()) {
        BackBar("Make ringtone", { Nav.pop() })
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = BottomSpace)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CoverImage(song, 80.dp, 16.dp)
                Spacer(Modifier.width(14.dp))
                Column {
                    Text(song.title, color = colors.text, fontSize = 18.sp, fontWeight = FontWeight.Bold, maxLines = 2)
                    Text(song.artist, color = colors.secondary, fontSize = 14.sp)
                    Text("Song length ${formatTime(song.durationMs)}", color = colors.secondary, fontSize = 13.sp)
                }
            }
            Spacer(Modifier.height(24.dp))
            if (!supported) {
                Text(
                    "This song is not an MP3 or M4A file, so it can't be cut here.",
                    color = androidx.compose.ui.graphics.Color(0xFFFF453A), fontSize = 14.sp, modifier = Modifier.padding(bottom = 12.dp),
                )
            }
            Text("Start at ${formatTime(start.toLong())}", color = colors.text, fontSize = 15.sp)
            PulseSlider(start, 0f, (dur - 5000L).toFloat(), { start = it; if (previewing) previewing = false })
            Spacer(Modifier.height(10.dp))
            Text("Length ${(length / 1000).toInt()} seconds  (ends at ${formatTime(end.toLong())})", color = colors.text, fontSize = 15.sp)
            PulseSlider(length, 5000f, maxLen.coerceAtLeast(5001f), { length = it; if (previewing) previewing = false })
            Spacer(Modifier.height(20.dp))
            ActionButton(if (previewing) "Stop preview" else "Preview this part", if (previewing) Icons.Filled.Pause else Icons.Filled.PlayArrow, false, Modifier.fillMaxWidth()) { preview() }
            Spacer(Modifier.height(20.dp))
            Text("Save and use as", color = colors.secondary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(8.dp))
            ActionButton(if (busy) "Working…" else "Phone ringtone", Icons.Filled.ContentCut, true, Modifier.fillMaxWidth()) {
                if (supported) make(RingtoneManager.TYPE_RINGTONE, "ringtone")
            }
            Spacer(Modifier.height(10.dp))
            ActionButton("Notification sound", Icons.Filled.ContentCut, false, Modifier.fillMaxWidth()) {
                if (supported) make(RingtoneManager.TYPE_NOTIFICATION, "notification sound")
            }
            Spacer(Modifier.height(10.dp))
            ActionButton("Alarm sound", Icons.Filled.ContentCut, false, Modifier.fillMaxWidth()) {
                if (supported) make(RingtoneManager.TYPE_ALARM, "alarm sound")
            }
            Spacer(Modifier.height(16.dp))
            Text(
                "The cut is saved in your Ringtones folder so you can also pick it from the phone's Sound settings. " +
                    "On dual-SIM phones, the SIM-specific ringtone may need to be chosen in Settings.",
                color = colors.secondary, fontSize = 12.sp, lineHeight = 17.sp,
            )
        }
    }
}
