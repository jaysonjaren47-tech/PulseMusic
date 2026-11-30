package com.jason.pulse

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat

class MainActivity : ComponentActivity() {

    private var lastScan = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { PulseTheme { AppRoot() } }
    }

    override fun onStart() {
        super.onStart()
        val now = System.currentTimeMillis()
        if (now - lastScan > 20_000) {
            lastScan = now
            Library.refresh(this)
        }
    }
}

@Composable
fun AppRoot() {
    val context = LocalContext.current
    var granted by remember { mutableStateOf(context.hasPermission(audioPermission())) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        granted = context.hasPermission(audioPermission())
        if (granted) Library.refresh(context)
    }

    val dark = colors.isDark
    val view = LocalView.current
    SideEffect {
        val window = (view.context as? Activity)?.window
        if (window != null) {
            val c = WindowCompat.getInsetsController(window, view)
            c.isAppearanceLightStatusBars = !dark
            c.isAppearanceLightNavigationBars = !dark
        }
    }

    BackHandler(
        enabled = Sheets.prompt != null || Sheets.confirm != null || Sheets.songInfo != null || Sheets.songMenu != null ||
            Sheets.pickPlaylistFor != null || Sheets.sleepSheet || Sheets.speedSheet || Nav.nowPlaying ||
            Nav.stack.isNotEmpty() || Nav.tab != Tab.Home,
    ) {
        when {
            Sheets.prompt != null -> Sheets.prompt = null
            Sheets.confirm != null -> Sheets.confirm = null
            Sheets.songInfo != null -> Sheets.songInfo = null
            Sheets.songMenu != null -> Sheets.songMenu = null
            Sheets.pickPlaylistFor != null -> Sheets.pickPlaylistFor = null
            Sheets.sleepSheet -> Sheets.sleepSheet = false
            Sheets.speedSheet -> Sheets.speedSheet = false
            Nav.nowPlaying -> if (Nav.npPage != NpPage.Player) Nav.npPage = NpPage.Player else Nav.nowPlaying = false
            Nav.stack.isNotEmpty() -> Nav.pop()
            else -> Nav.tab = Tab.Home
        }
    }

    Box(Modifier.fillMaxSize().background(colors.background)) {
        if (!granted) {
            Onboarding {
                val list = ArrayList<String>()
                list.add(audioPermission())
                if (Build.VERSION.SDK_INT >= 33) list.add(Manifest.permission.POST_NOTIFICATIONS)
                launcher.launch(list.toTypedArray())
            }
            return@Box
        }

        // the four main pages
        Box(Modifier.fillMaxSize()) {
            when (Nav.tab) {
                Tab.Home -> HomeScreen()
                Tab.Library -> LibraryScreen()
                Tab.Search -> SearchScreen()
                Tab.Playlists -> PlaylistsScreen()
            }
        }

        // pages opened on top of them
        for (screen in Nav.stack.toList()) {
            key(screen) {
                val state = remember { MutableTransitionState(false).apply { targetState = true } }
                AnimatedVisibility(state, enter = slideInHorizontally { it / 3 } + fadeIn(), exit = fadeOut()) {
                    Box(Modifier.fillMaxSize().background(colors.background).tap { }) { ScreenHost(screen) }
                }
            }
        }

        // mini player and tab bar
        Column(Modifier.align(Alignment.BottomCenter).navigationBarsPadding()) {
            MiniPlayer()
            if (Nav.stack.isEmpty()) TabBar()
            else Spacer(Modifier.height(8.dp))
        }

        // full screen player
        AnimatedVisibility(
            Nav.nowPlaying,
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
        ) {
            NowPlayingScreen()
        }

        SheetsHost()

        if (!Prefs.setupShown && Library.loaded) SetupGuide()
    }
}

@Composable
fun ScreenHost(screen: Screen) {
    when (screen) {
        is Screen.Album -> AlbumScreen(screen.id)
        is Screen.ArtistOf -> ArtistScreen(screen.name)
        is Screen.FolderOf -> FolderScreen(screen.path)
        is Screen.GenreOf -> GenreScreen(screen.name)
        is Screen.PlaylistOf -> PlaylistScreen(screen.id)
        is Screen.Smart -> SmartScreen(screen.key)
        Screen.Favorites -> FavoritesScreen()
        Screen.Recent -> RecentScreen()
        Screen.Equalizer -> Column(Modifier.fillMaxSize()) {
            BackBar("Equalizer", { Nav.pop() })
            EqualizerPanel()
        }
        Screen.Stats -> StatsScreen()
        Screen.Settings -> SettingsScreen()
        is Screen.RingtoneOf -> RingtoneScreen(screen.songId)
    }
}

@Composable
fun MiniPlayer() {
    val song = PlayerState.current ?: return
    var drag by remember { mutableStateOf(0f) }
    Column(
        Modifier.padding(horizontal = 12.dp).padding(bottom = 6.dp).fillMaxWidth()
            .glass(RoundedCornerShape(22.dp))
            .tap { Nav.openPlayer() }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { drag = 0f },
                    onDragEnd = {
                        if (drag < -90f) PulseEngine.next() else if (drag > 90f) PulseEngine.previous()
                        drag = 0f
                    },
                ) { change, amount ->
                    change.consume()
                    drag += amount
                }
            },
    ) {
        Row(Modifier.fillMaxWidth().height(62.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            CoverImage(song, 46.dp, 12.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(song.title, color = colors.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(song.artist, color = colors.secondary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            IconBtn(if (PlayerState.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow, "Play or pause", iconSize = 30.dp) { PulseEngine.toggle() }
            IconBtn(Icons.Filled.SkipNext, "Next", iconSize = 28.dp) { PulseEngine.next() }
        }
        val dur = PlayerState.durationMs.coerceAtLeast(1L)
        Box(Modifier.fillMaxWidth().padding(horizontal = 18.dp).padding(bottom = 6.dp).height(3.dp).clip(RoundedCornerShape(2.dp)).background(colors.surfaceHigh)) {
            Box(Modifier.fillMaxWidth((PlayerState.positionMs.toFloat() / dur).coerceIn(0f, 1f)).fillMaxHeight().background(Color(PlayerState.accent)))
        }
    }
}

@Composable
fun TabBar() {
    Row(
        Modifier.padding(horizontal = 20.dp).padding(bottom = 8.dp).fillMaxWidth()
            .glass(RoundedCornerShape(32.dp)).padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceAround,
    ) {
        TabItem(Tab.Home, "Home", Icons.Filled.Home)
        TabItem(Tab.Library, "Library", Icons.Filled.LibraryMusic)
        TabItem(Tab.Search, "Search", Icons.Filled.Search)
        TabItem(Tab.Playlists, "Playlists", Icons.Filled.QueueMusic)
    }
}

@Composable
fun TabItem(tab: Tab, label: String, icon: ImageVector) {
    val selected = Nav.tab == tab
    Column(
        Modifier.clip(RoundedCornerShape(18.dp)).tap { Nav.openTab(tab) }.padding(horizontal = 14.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, label, tint = if (selected) colors.accent else colors.secondary, modifier = Modifier.size(25.dp))
        Text(label, color = if (selected) colors.accent else colors.secondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun Onboarding(onAllow: () -> Unit) {
    Column(
        Modifier.fillMaxSize().systemBarsPadding().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            Modifier.size(110.dp).clip(RoundedCornerShape(28.dp)).background(
                androidx.compose.ui.graphics.Brush.linearGradient(listOf(Color(0xFFFF5E7E), Color(0xFF7B2FF7), Color(0xFF3F4BFF))),
            ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Filled.GraphicEq, null, tint = Color.White, modifier = Modifier.size(60.dp))
        }
        Spacer(Modifier.height(28.dp))
        Text("Pulse", color = colors.text, fontSize = 36.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(10.dp))
        Text(
            "Your music, all in one place. Pulse finds the songs on your phone, from downloads, WhatsApp and storage, " +
                "and plays them without ads or an account.",
            color = colors.secondary, fontSize = 16.sp, lineHeight = 23.sp, textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(36.dp))
        Box(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(colors.accent).tap(onAllow).padding(vertical = 16.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text("Allow access to music", color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(12.dp))
        Text(
            "Pulse only reads audio files. It also asks to show a notification so you can control music from the lock screen.",
            color = colors.secondary, fontSize = 13.sp, textAlign = TextAlign.Center, lineHeight = 18.sp,
        )
    }
}

/** Shown once: how to stop the phone from killing the music in the background. */
@Composable
fun SetupGuide() {
    val context = LocalContext.current
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.6f)).tap { }, contentAlignment = Alignment.Center) {
        Column(
            Modifier.padding(24.dp).fillMaxWidth().heightIn(max = 600.dp)
                .glass(RoundedCornerShape(26.dp), colors.surface).padding(22.dp),
        ) {
            Text("Keep music playing", color = colors.text, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                Text(
                    "Some phones (Xiaomi, Redmi, Tecno, Infinix and others) stop apps in the background to save battery, " +
                        "and the music can cut off when the screen is off. Do these once:",
                    color = colors.secondary, fontSize = 15.sp, lineHeight = 21.sp,
                )
                Spacer(Modifier.height(12.dp))
                for ((i, step) in listOf(
                    "Tap Open settings below, then Battery saver and choose No restrictions.",
                    "Turn on Autostart for Pulse.",
                    "Open the recent apps screen, pull the Pulse card down or long press it, and tap the lock icon.",
                ).withIndex()) {
                    Row(Modifier.padding(vertical = 4.dp)) {
                        Text("${i + 1}.", color = colors.accent, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(24.dp))
                        Text(step, color = colors.text, fontSize = 15.sp, lineHeight = 21.sp)
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            Box(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(colors.accent).tap {
                    Prefs.updateSetupShown(true)
                    try {
                        context.startActivity(
                            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + context.packageName))
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                        )
                    } catch (e: Exception) { }
                }.padding(vertical = 14.dp),
                contentAlignment = Alignment.Center,
            ) { Text("Open settings", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold) }
            Spacer(Modifier.height(8.dp))
            Box(Modifier.fillMaxWidth().tap { Prefs.updateSetupShown(true) }.padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
                Text("Maybe later", color = colors.secondary, fontSize = 15.sp)
            }
        }
    }
}
