package com.jason.pulse

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Settings, kept in Compose state so screens update at once, and saved on the phone. */
object Prefs {

    private var sp: SharedPreferences? = null

    var themeMode by mutableStateOf("system")          // system, dark, amoled, light
        private set
    var glass by mutableStateOf(true)
        private set
    var minDurationSec by mutableStateOf(30)
        private set
    var onlineLyrics by mutableStateOf(true)
        private set
    var onlineArtistImages by mutableStateOf(true)
        private set
    var fadeSeconds by mutableStateOf(0)                // soft fade at the start and end of songs
        private set
    var shakeSkip by mutableStateOf(false)
        private set
    var flipPause by mutableStateOf(false)
        private set
    var pillEnabled by mutableStateOf(false)
        private set
    var showVisualizer by mutableStateOf(true)
        private set
    var songSort by mutableStateOf("title")             // title, artist, added, duration, plays
        private set
    var hiddenFolders by mutableStateOf<Set<String>>(emptySet())
        private set
    var setupShown by mutableStateOf(false)
        private set

    fun init(context: Context) {
        if (sp != null) return
        val p = context.applicationContext.getSharedPreferences("pulse_prefs", Context.MODE_PRIVATE)
        sp = p
        themeMode = p.getString("theme", "system") ?: "system"
        glass = p.getBoolean("glass", true)
        minDurationSec = p.getInt("min_duration", 30)
        onlineLyrics = p.getBoolean("online_lyrics", true)
        onlineArtistImages = p.getBoolean("online_artists", true)
        fadeSeconds = p.getInt("fade", 0)
        shakeSkip = p.getBoolean("shake", false)
        flipPause = p.getBoolean("flip", false)
        pillEnabled = p.getBoolean("pill", false)
        showVisualizer = p.getBoolean("visualizer", true)
        songSort = p.getString("sort", "title") ?: "title"
        hiddenFolders = p.getStringSet("hidden", emptySet())?.toSet() ?: emptySet()
        setupShown = p.getBoolean("setup_shown", false)
    }

    private fun edit(block: SharedPreferences.Editor.() -> Unit) {
        val e = sp?.edit() ?: return
        e.block()
        e.apply()
    }

    fun updateTheme(v: String) { themeMode = v; edit { putString("theme", v) } }
    fun updateGlass(v: Boolean) { glass = v; edit { putBoolean("glass", v) } }
    fun updateMinDuration(v: Int) { minDurationSec = v; edit { putInt("min_duration", v) } }
    fun updateOnlineLyrics(v: Boolean) { onlineLyrics = v; edit { putBoolean("online_lyrics", v) } }
    fun updateOnlineArtists(v: Boolean) { onlineArtistImages = v; edit { putBoolean("online_artists", v) } }
    fun updateFade(v: Int) { fadeSeconds = v; edit { putInt("fade", v) } }
    fun updateShake(v: Boolean) { shakeSkip = v; edit { putBoolean("shake", v) } }
    fun updateFlip(v: Boolean) { flipPause = v; edit { putBoolean("flip", v) } }
    fun updatePill(v: Boolean) { pillEnabled = v; edit { putBoolean("pill", v) } }
    fun updateVisualizer(v: Boolean) { showVisualizer = v; edit { putBoolean("visualizer", v) } }
    fun updateSort(v: String) { songSort = v; edit { putString("sort", v) } }
    fun updateSetupShown(v: Boolean) { setupShown = v; edit { putBoolean("setup_shown", v) } }
    fun updateHidden(v: Set<String>) { hiddenFolders = v; edit { putStringSet("hidden", v) } }

    // Small helpers for other parts of the app that need to remember a value.
    fun getString(key: String, default: String): String = sp?.getString(key, default) ?: default
    fun putString(key: String, value: String) = edit { putString(key, value) }
    fun getInt(key: String, default: Int): Int = sp?.getInt(key, default) ?: default
    fun putInt(key: String, value: Int) = edit { putInt(key, value) }
    fun getLong(key: String, default: Long): Long = sp?.getLong(key, default) ?: default
    fun putLong(key: String, value: Long) = edit { putLong(key, value) }
    fun getBool(key: String, default: Boolean): Boolean = sp?.getBoolean(key, default) ?: default
    fun putBool(key: String, value: Boolean) = edit { putBoolean(key, value) }
}
