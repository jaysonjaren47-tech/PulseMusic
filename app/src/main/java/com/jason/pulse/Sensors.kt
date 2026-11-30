package com.jason.pulse

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.SystemClock
import kotlin.math.sqrt

/** Shake the phone to skip, turn it face down to pause. */
object Sensors : SensorEventListener {

    private var registered = false
    private var lastShake = 0L
    private var firstJolt = 0L
    private var pausedByFlip = false
    private var lastFlipAction = 0L

    fun refresh() {
        val ctx = try { PulseEngine.app } catch (e: Exception) { return }
        val want = (Prefs.shakeSkip || Prefs.flipPause) && (PlayerState.isPlaying || pausedByFlip)
        val sm = ctx.getSystemService(Context.SENSOR_SERVICE) as? SensorManager ?: return
        if (want && !registered) {
            val acc = sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER) ?: return
            sm.registerListener(this, acc, SensorManager.SENSOR_DELAY_UI)
            registered = true
        } else if (!want && registered) {
            sm.unregisterListener(this)
            registered = false
            pausedByFlip = false
        }
    }

    override fun onSensorChanged(event: SensorEvent) {
        val x = event.values[0]
        val y = event.values[1]
        val z = event.values[2]
        val now = SystemClock.elapsedRealtime()

        if (Prefs.shakeSkip) {
            val g = sqrt(x * x + y * y + z * z) / SensorManager.GRAVITY_EARTH
            if (g > 2.6f && now - lastShake > 1800) {
                if (now - firstJolt in 80..700) {
                    lastShake = now
                    firstJolt = 0L
                    PulseEngine.next()
                } else {
                    firstJolt = now
                }
            }
        }
        if (Prefs.flipPause && now - lastFlipAction > 1500) {
            if (z < -8.3f && PlayerState.isPlaying) {
                lastFlipAction = now
                pausedByFlip = true
                PulseEngine.pause()
            } else if (z > 8.3f && pausedByFlip && !PlayerState.isPlaying) {
                lastFlipAction = now
                pausedByFlip = false
                PulseEngine.resume()
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
}
