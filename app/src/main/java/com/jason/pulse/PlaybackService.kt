package com.jason.pulse

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.util.BitmapLoader
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.SettableFuture
import java.util.concurrent.Executors

/** Keeps music playing in the background and shows the notification, lock-screen and Bluetooth controls. */
@OptIn(UnstableApi::class)
class PlaybackService : MediaSessionService() {

    private var session: MediaSession? = null

    override fun onCreate() {
        super.onCreate()
        PulseEngine.init(applicationContext)
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        setMediaNotificationProvider(DefaultMediaNotificationProvider(this).also { it.setSmallIcon(R.drawable.ic_notif) })
        session = MediaSession.Builder(this, PulseEngine.player)
            .setSessionActivity(open)
            .setBitmapLoader(PulseBitmapLoader(applicationContext))
            .build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onTaskRemoved(rootIntent: Intent?) {
        val p = session?.player
        if (p == null || !p.playWhenReady || p.mediaItemCount == 0) stopSelf()
    }

    override fun onDestroy() {
        session?.release()
        session = null
        super.onDestroy()
    }
}

/** Gives the notification and lock screen the album cover of the playing song. */
@OptIn(UnstableApi::class)
class PulseBitmapLoader(private val context: Context) : BitmapLoader {

    private val executor = Executors.newFixedThreadPool(2)

    override fun supportsMimeType(mimeType: String): Boolean = true

    override fun decodeBitmap(data: ByteArray): ListenableFuture<Bitmap> = submit {
        BitmapFactory.decodeByteArray(data, 0, data.size) ?: throw IllegalStateException("Bad image")
    }

    override fun loadBitmap(uri: Uri): ListenableFuture<Bitmap> = submit {
        Artwork.forUri(context, uri, 512) ?: throw IllegalStateException("No artwork")
    }

    private fun submit(block: () -> Bitmap): ListenableFuture<Bitmap> {
        val future = SettableFuture.create<Bitmap>()
        executor.execute {
            try {
                future.set(block())
            } catch (e: Exception) {
                future.setException(e)
            }
        }
        return future
    }
}
