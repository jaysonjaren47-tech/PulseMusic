package com.jason.pulse

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import java.util.concurrent.Executors

class PulseWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        PulseWidget.update(context)
    }
}

/** Buttons of the home-screen widget. */
class WidgetActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            PulseWidget.ACTION_TOGGLE -> PulseEngine.toggle()
            PulseWidget.ACTION_NEXT -> PulseEngine.next()
            PulseWidget.ACTION_PREV -> PulseEngine.previous()
        }
    }
}

object PulseWidget {
    const val ACTION_TOGGLE = "com.jason.pulse.TOGGLE"
    const val ACTION_NEXT = "com.jason.pulse.NEXT"
    const val ACTION_PREV = "com.jason.pulse.PREV"

    private val executor = Executors.newSingleThreadExecutor()

    fun update(context: Context) {
        val app = context.applicationContext
        executor.execute {
            try {
                val mgr = AppWidgetManager.getInstance(app)
                val ids = mgr.getAppWidgetIds(ComponentName(app, PulseWidgetProvider::class.java))
                if (ids.isEmpty()) return@execute
                mgr.updateAppWidget(ids, build(app))
            } catch (e: Exception) {
                // widget host not ready
            }
        }
    }

    private fun action(context: Context, action: String, code: Int): PendingIntent {
        val i = Intent(context, WidgetActionReceiver::class.java).setAction(action)
        return PendingIntent.getBroadcast(context, code, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun build(context: Context): RemoteViews {
        val rv = RemoteViews(context.packageName, R.layout.widget_player)
        val song = PlayerState.current
        rv.setTextViewText(R.id.widget_title, song?.title ?: "Pulse")
        rv.setTextViewText(R.id.widget_artist, song?.artist ?: "Tap to open")
        rv.setImageViewResource(
            R.id.widget_play,
            if (PlayerState.isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play,
        )
        if (song != null) {
            val bmp = Artwork.forSong(context, song, 192)
            if (bmp != null) rv.setImageViewBitmap(R.id.widget_art, bmp) else rv.setImageViewResource(R.id.widget_art, R.drawable.bg_art_placeholder)
        } else {
            rv.setImageViewResource(R.id.widget_art, R.drawable.bg_art_placeholder)
        }
        rv.setOnClickPendingIntent(R.id.widget_play, action(context, ACTION_TOGGLE, 1))
        rv.setOnClickPendingIntent(R.id.widget_next, action(context, ACTION_NEXT, 2))
        rv.setOnClickPendingIntent(R.id.widget_prev, action(context, ACTION_PREV, 3))
        val open = PendingIntent.getActivity(
            context, 4, Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        rv.setOnClickPendingIntent(R.id.widget_root, open)
        rv.setOnClickPendingIntent(R.id.widget_art, open)
        return rv
    }
}
