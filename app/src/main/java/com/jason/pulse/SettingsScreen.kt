package com.jason.pulse

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
private fun Label(text: String) {
    Text(text.uppercase(), color = colors.secondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 28.dp, top = 22.dp, bottom = 8.dp))
}

@Composable
private fun ChipRow(content: @Composable RowScope.() -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), content = content)
}

@Composable
fun SettingsScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var micGranted by remember { mutableStateOf(context.hasPermission(Manifest.permission.RECORD_AUDIO)) }
    var overlayOk by remember { mutableStateOf(Pill.canDraw(context)) }

    val micLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        micGranted = it
        Viz.refresh()
    }
    val backupLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) {
            scope.launch {
                val ok = withContext(Dispatchers.IO) {
                    try {
                        context.contentResolver.openOutputStream(uri)?.use { it.write(Store.exportJson().toByteArray()) }
                        true
                    } catch (e: Exception) {
                        false
                    }
                }
                Toast.makeText(context, if (ok) "Backup saved" else "Couldn't save the backup", Toast.LENGTH_LONG).show()
            }
        }
    }
    val restoreLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                val message = withContext(Dispatchers.IO) {
                    try {
                        val text = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } ?: ""
                        Store.importJson(text)
                    } catch (e: Exception) {
                        "That file couldn't be read"
                    }
                }
                Toast.makeText(context, message, Toast.LENGTH_LONG).show()
            }
        }
    }

    Column(Modifier.fillMaxSize()) {
        BackBar("Settings", { Nav.pop() })
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = BottomSpace)) {

            Label("Appearance")
            Card {
                ChipRow {
                    for ((key, label) in listOf("system" to "System", "dark" to "Dark", "amoled" to "AMOLED black", "light" to "Light")) {
                        Chip(label, Prefs.themeMode == key) { Prefs.updateTheme(key) }
                    }
                }
                Divider()
                SettingRow("Glass effect", "Translucent bars and sheets", { Toggle(Prefs.glass) { Prefs.updateGlass(it) } })
                Divider()
                SettingRow("Live visualizer", "Dancing bars on the player screen", { Toggle(Prefs.showVisualizer) { Prefs.updateVisualizer(it) } })
                Divider()
                SettingRow(
                    "Real sound for the visualizer",
                    if (micGranted) "On. Bars follow the real music. Pulse never records anything."
                    else "Android only lets apps read their own sound with the microphone permission. Pulse never records. Without it the bars use a gentle animation.",
                    { if (!micGranted) Chip("Allow", true) { micLauncher.launch(Manifest.permission.RECORD_AUDIO) } },
                )
            }

            Label("Playback")
            Card {
                SettingRow("Soft fade in and out", "Each song fades in at the start and out at the end")
                ChipRow {
                    for ((sec, label) in listOf(0 to "Off", 2 to "2 s", 4 to "4 s", 6 to "6 s")) {
                        Chip(label, Prefs.fadeSeconds == sec) { Prefs.updateFade(sec) }
                    }
                }
                Divider()
                SettingRow("Shake to skip", "Shake the phone firmly to play the next song", { Toggle(Prefs.shakeSkip) { Prefs.updateShake(it); Sensors.refresh() } })
                Divider()
                SettingRow("Flip to pause", "Put the phone face down to pause, face up to continue", { Toggle(Prefs.flipPause) { Prefs.updateFlip(it); Sensors.refresh() } })
                Divider()
                SettingRow("Equalizer", "Presets, bass boost, loudness and surround", { Chip("Open", false) { Nav.push(Screen.Equalizer) } })
            }
            Text(
                "Shake and flip use the motion sensor while music is playing. Some phones switch sensors off when the screen is off.",
                color = colors.secondary, fontSize = 12.sp, lineHeight = 17.sp, modifier = Modifier.padding(horizontal = 28.dp, vertical = 8.dp),
            )

            Label("Floating player")
            Card {
                SettingRow(
                    "Floating pill",
                    if (overlayOk) "A small player floats over other apps while Pulse is in the background. Drag it, tap it to open Pulse."
                    else "Needs the \"Display over other apps\" permission.",
                    {
                        Toggle(Prefs.pillEnabled) { on ->
                            Prefs.updatePill(on)
                            if (on && !Pill.canDraw(context)) {
                                try {
                                    context.startActivity(
                                        Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + context.packageName)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                                    )
                                } catch (e: Exception) { }
                            }
                            overlayOk = Pill.canDraw(context)
                            Pill.refresh()
                        }
                    },
                )
            }

            Label("Library")
            Card {
                SettingRow("Ignore songs shorter than", "Skips short clips and voice messages")
                ChipRow {
                    for ((sec, label) in listOf(0 to "Show all", 15 to "15 s", 30 to "30 s", 60 to "1 min")) {
                        Chip(label, Prefs.minDurationSec == sec) {
                            Prefs.updateMinDuration(sec)
                            Library.refresh(context)
                        }
                    }
                }
                Divider()
                SettingRow("Rescan music", "${Library.songs.size} songs found", { Chip(if (Library.scanning) "Scanning" else "Rescan", false) { Library.refresh(context) } })
                if (Prefs.hiddenFolders.isNotEmpty()) {
                    Divider()
                    SettingRow("Hidden folders", "Tap a folder to show it again")
                    for (path in Prefs.hiddenFolders.toList().sorted()) {
                        SettingRow(path.trimEnd('/').substringAfterLast('/').ifBlank { path }, path, { Chip("Show", false) {
                            Prefs.updateHidden(Prefs.hiddenFolders - path)
                            Library.refresh(context)
                        } })
                    }
                }
            }

            Label("Online extras")
            Card {
                SettingRow("Find lyrics online", "Uses the free LRCLIB service. Sends only the song name, artist and length.", { Toggle(Prefs.onlineLyrics) { Prefs.updateOnlineLyrics(it) } })
                Divider()
                SettingRow("Artist photos", "Downloads small pictures from Deezer, then keeps them on the phone.", { Toggle(Prefs.onlineArtistImages) { Prefs.updateOnlineArtists(it) } })
            }

            Label("Your data")
            Card {
                SettingRow("Listening stats", "Minutes, top songs, streaks", { Chip("Open", false) { Nav.push(Screen.Stats) } })
                Divider()
                SettingRow("Back up playlists and favourites", "Saves a file you can keep or send to yourself", { Chip("Save", false) { backupLauncher.launch("pulse-backup.json") } })
                Divider()
                SettingRow("Restore from backup", "Brings your playlists and favourites back on a new phone", { Chip("Choose", false) { restoreLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) } })
            }

            Label("Background playback")
            Card {
                SettingRow(
                    "Keep music playing with the screen off",
                    "Shows the steps for Xiaomi, Redmi and other phones that stop background apps.",
                    { Chip("Show", false) { Prefs.updateSetupShown(false) } },
                )
                Divider()
                SettingRow(
                    "Open Pulse in phone settings", "Battery, autostart, notifications and permissions",
                    {
                        Chip("Open", false) {
                            try {
                                context.startActivity(
                                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + context.packageName)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                                )
                            } catch (e: Exception) { }
                        }
                    },
                )
            }

            Label("About")
            Card {
                SettingRow("Pulse 1.0", "No ads. No account. No tracking. Your music stays on your phone.")
            }
        }
    }
}
