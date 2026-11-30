package com.jason.pulse

import android.app.Activity
import android.app.Application
import android.os.Bundle

class PulseApp : Application() {

    private var started = 0

    override fun onCreate() {
        super.onCreate()
        Prefs.init(this)
        Store.init(this)
        PulseEngine.init(this)
        PulseEngine.restore()
        registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
            override fun onActivityStarted(activity: Activity) {
                started++
                foreground = true
                Pill.refresh()
            }

            override fun onActivityStopped(activity: Activity) {
                started = maxOf(0, started - 1)
                if (started == 0) {
                    foreground = false
                    PulseEngine.saveNow()
                    Pill.refresh()
                }
            }

            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {}
            override fun onActivityResumed(activity: Activity) {}
            override fun onActivityPaused(activity: Activity) {}
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}
            override fun onActivityDestroyed(activity: Activity) {}
        })
    }

    companion object {
        /** True while one of the app's screens is visible. The floating pill only shows when this is false. */
        @Volatile
        var foreground = false
    }
}
