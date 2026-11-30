package com.jason.pulse

import android.Manifest
import android.content.Context
import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import android.media.audiofx.Virtualizer
import android.media.audiofx.Visualizer
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Equalizer, bass boost, loudness and surround using the sound effects built into Android. */
object Effects {

    var available by mutableStateOf(true)
    var eqEnabled by mutableStateOf(false)
    var bandFreqs by mutableStateOf<List<Int>>(emptyList())     // Hz
    var bandLevels by mutableStateOf<List<Int>>(emptyList())    // millibel
    var minLevel by mutableStateOf(-1500)
    var maxLevel by mutableStateOf(1500)
    var presets by mutableStateOf<List<String>>(emptyList())
    var presetIndex by mutableStateOf(-1)
    var bass by mutableStateOf(0)        // 0..1000
    var loud by mutableStateOf(0)        // 0..1000 (shown as percent)
    var surround by mutableStateOf(0)    // 0..1000

    private var eq: Equalizer? = null
    private var bassBoost: BassBoost? = null
    private var loudness: LoudnessEnhancer? = null
    private var virtualizer: Virtualizer? = null
    private var savedLevels: List<Int> = emptyList()

    fun init(context: Context) {
        eqEnabled = Prefs.getBool("eq_on", false)
        bass = Prefs.getInt("eq_bass", 0)
        loud = Prefs.getInt("eq_loud", 0)
        surround = Prefs.getInt("eq_surround", 0)
        presetIndex = Prefs.getInt("eq_preset", -1)
        savedLevels = Prefs.getString("eq_levels", "").split(',').mapNotNull { it.toIntOrNull() }
    }

    fun attach(sessionId: Int) {
        release()
        if (sessionId == 0 || sessionId == -1) return
        try {
            val e = Equalizer(0, sessionId)
            eq = e
            val n = e.numberOfBands.toInt()
            val range = e.bandLevelRange
            minLevel = range[0].toInt()
            maxLevel = range[1].toInt()
            bandFreqs = (0 until n).map { e.getCenterFreq(it.toShort()) / 1000 }
            presets = (0 until e.numberOfPresets).map { e.getPresetName(it.toShort()) }
            bandLevels = if (savedLevels.size == n) savedLevels else (0 until n).map { e.getBandLevel(it.toShort()).toInt() }
            for (i in 0 until n) e.setBandLevel(i.toShort(), bandLevels[i].coerceIn(minLevel, maxLevel).toShort())
            e.enabled = eqEnabled
            available = true
        } catch (ex: Exception) {
            eq = null
            available = false
        }
        try {
            val b = BassBoost(0, sessionId)
            if (b.strengthSupported) b.setStrength(bass.toShort())
            b.enabled = bass > 0 && eqEnabled
            bassBoost = b
        } catch (ex: Exception) {
            bassBoost = null
        }
        try {
            val l = LoudnessEnhancer(sessionId)
            l.setTargetGain(loud * 2)
            l.enabled = loud > 0 && eqEnabled
            loudness = l
        } catch (ex: Exception) {
            loudness = null
        }
        try {
            val v = Virtualizer(0, sessionId)
            if (v.strengthSupported) v.setStrength(surround.toShort())
            v.enabled = surround > 0 && eqEnabled
            virtualizer = v
        } catch (ex: Exception) {
            virtualizer = null
        }
    }

    private fun release() {
        try { eq?.release() } catch (e: Exception) { }
        try { bassBoost?.release() } catch (e: Exception) { }
        try { loudness?.release() } catch (e: Exception) { }
        try { virtualizer?.release() } catch (e: Exception) { }
        eq = null
        bassBoost = null
        loudness = null
        virtualizer = null
    }

    private fun applyEnabled() {
        try { eq?.enabled = eqEnabled } catch (e: Exception) { }
        try { bassBoost?.enabled = eqEnabled && bass > 0 } catch (e: Exception) { }
        try { loudness?.enabled = eqEnabled && loud > 0 } catch (e: Exception) { }
        try { virtualizer?.enabled = eqEnabled && surround > 0 } catch (e: Exception) { }
    }

    fun setEnabled(on: Boolean) {
        eqEnabled = on
        Prefs.putBool("eq_on", on)
        applyEnabled()
    }

    fun setBand(index: Int, level: Int) {
        if (index !in bandLevels.indices) return
        val v = level.coerceIn(minLevel, maxLevel)
        bandLevels = bandLevels.toMutableList().also { it[index] = v }
        presetIndex = -1
        try { eq?.setBandLevel(index.toShort(), v.toShort()) } catch (e: Exception) { }
        saveLevels()
    }

    fun usePreset(index: Int) {
        val e = eq ?: return
        try {
            e.usePreset(index.toShort())
            bandLevels = (0 until e.numberOfBands.toInt()).map { e.getBandLevel(it.toShort()).toInt() }
            presetIndex = index
            Prefs.putInt("eq_preset", index)
            saveLevels()
        } catch (ex: Exception) {
            // ignore
        }
    }

    fun flat() {
        bandLevels = bandLevels.map { 0 }
        presetIndex = -1
        bandLevels.indices.forEach { try { eq?.setBandLevel(it.toShort(), 0) } catch (e: Exception) { } }
        saveLevels()
    }

    private fun saveLevels() {
        savedLevels = bandLevels
        Prefs.putString("eq_levels", bandLevels.joinToString(","))
        Prefs.putInt("eq_preset", presetIndex)
    }

    fun changeBass(v: Int) {
        bass = v.coerceIn(0, 1000)
        Prefs.putInt("eq_bass", bass)
        try {
            bassBoost?.let { if (it.strengthSupported) it.setStrength(bass.toShort()) }
            bassBoost?.enabled = eqEnabled && bass > 0
        } catch (e: Exception) { }
    }

    fun changeLoud(v: Int) {
        loud = v.coerceIn(0, 1000)
        Prefs.putInt("eq_loud", loud)
        try {
            loudness?.setTargetGain(loud * 2)
            loudness?.enabled = eqEnabled && loud > 0
        } catch (e: Exception) { }
    }

    fun changeSurround(v: Int) {
        surround = v.coerceIn(0, 1000)
        Prefs.putInt("eq_surround", surround)
        try {
            virtualizer?.let { if (it.strengthSupported) it.setStrength(surround.toShort()) }
            virtualizer?.enabled = eqEnabled && surround > 0
        } catch (e: Exception) { }
    }
}

/**
 * Live bars that dance with the music. Android only lets an app read its own audio output
 * when the microphone permission is granted (Pulse never records anything). Without the
 * permission the bars still move, driven by a gentle pattern instead of the real sound.
 */
object Viz {
    const val BARS = 28

    var bars by mutableStateOf(FloatArray(BARS))
    var live by mutableStateOf(false)

    private var visualizer: Visualizer? = null
    private var users = 0
    private var attachedSession = -1
    private val handler = Handler(Looper.getMainLooper())
    private var fakeRunning = false
    private val smooth = FloatArray(BARS)

    fun acquire() {
        users++
        refresh()
    }

    fun release() {
        users = maxOf(0, users - 1)
        refresh()
    }

    fun refresh() {
        val want = users > 0 && PlayerState.isPlaying
        if (!want) {
            stopLive()
            fakeRunning = false
            if (users > 0) settle()
            return
        }
        val granted = try { PulseEngine.app.hasPermission(Manifest.permission.RECORD_AUDIO) } catch (e: Exception) { false }
        val session = PlayerState.audioSessionId
        if (granted && session > 0) {
            if (visualizer == null || attachedSession != session) startLive(session)
        } else {
            stopLive()
        }
        if (visualizer == null && !fakeRunning) {
            fakeRunning = true
            handler.post(fakeTick)
        }
    }

    private fun settle() {
        bars = FloatArray(BARS) { 0.06f }
    }

    private fun startLive(session: Int) {
        stopLive()
        try {
            val v = Visualizer(session)
            val range = Visualizer.getCaptureSizeRange()
            v.captureSize = minOf(range[1], 1024)
            v.setDataCaptureListener(object : Visualizer.OnDataCaptureListener {
                override fun onWaveFormDataCapture(vis: Visualizer?, waveform: ByteArray?, samplingRate: Int) {}
                override fun onFftDataCapture(vis: Visualizer?, fft: ByteArray?, samplingRate: Int) {
                    if (fft != null) process(fft)
                }
            }, minOf(Visualizer.getMaxCaptureRate(), 25000), false, true)
            v.enabled = true
            visualizer = v
            attachedSession = session
            live = true
        } catch (e: Exception) {
            visualizer = null
            live = false
        }
    }

    private fun stopLive() {
        try {
            visualizer?.enabled = false
            visualizer?.release()
        } catch (e: Exception) { }
        visualizer = null
        attachedSession = -1
        live = false
    }

    private fun process(fft: ByteArray) {
        val bins = fft.size / 2
        if (bins < 8) return
        val top = minOf(bins - 1, 190)
        val out = FloatArray(BARS)
        for (b in 0 until BARS) {
            val from = Math.pow(top.toDouble(), b / BARS.toDouble()).toInt().coerceAtLeast(1)
            val to = Math.pow(top.toDouble(), (b + 1) / BARS.toDouble()).toInt().coerceAtLeast(from + 1)
            var peak = 0f
            for (k in from until minOf(to, bins)) {
                val re = fft[2 * k].toInt()
                val im = fft[2 * k + 1].toInt()
                val mag = kotlin.math.sqrt((re * re + im * im).toFloat())
                if (mag > peak) peak = mag
            }
            val level = kotlin.math.sqrt((peak / 100f).coerceIn(0f, 1f))
            smooth[b] = maxOf(smooth[b] * 0.8f, level)
            out[b] = smooth[b]
        }
        bars = out
    }

    private val fakeTick = object : Runnable {
        override fun run() {
            if (!fakeRunning || visualizer != null || !PlayerState.isPlaying || users == 0) {
                fakeRunning = false
                return
            }
            val t = System.currentTimeMillis() / 1000.0
            val out = FloatArray(BARS)
            for (i in 0 until BARS) {
                val v = 0.28 + 0.42 * Math.abs(Math.sin(t * (1.6 + i * 0.13) + i * 1.7)) * (0.65 + 0.35 * Math.sin(t * 0.9 + i))
                out[i] = v.toFloat().coerceIn(0.05f, 1f)
            }
            bars = out
            handler.postDelayed(this, 60)
        }
    }
}
