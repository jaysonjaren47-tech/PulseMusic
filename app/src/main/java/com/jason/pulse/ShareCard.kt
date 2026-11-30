package com.jason.pulse

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

/** Makes a nice picture of the song that is playing and sends it to WhatsApp, Instagram or any app. */
object ShareCard {

    private fun font(context: Context, id: Int): Typeface =
        try { ResourcesCompat.getFont(context, id) ?: Typeface.DEFAULT_BOLD } catch (e: Exception) { Typeface.DEFAULT_BOLD }

    fun draw(context: Context, song: Song, art: Bitmap?, accent: Int): Bitmap {
        val w = 1080
        val h = 1350
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)

        val dark = Color.rgb(
            (Color.red(accent) * 0.25f).toInt(), (Color.green(accent) * 0.25f).toInt(), (Color.blue(accent) * 0.25f).toInt(),
        )
        val bg = Paint()
        bg.shader = LinearGradient(0f, 0f, w.toFloat(), h.toFloat(), intArrayOf(accent, dark, Color.rgb(10, 10, 12)), floatArrayOf(0f, 0.6f, 1f), Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), bg)

        val size = 760f
        val left = (w - size) / 2f
        val top = 130f
        val rect = RectF(left, top, left + size, top + size)
        val shadow = Paint(Paint.ANTI_ALIAS_FLAG)
        shadow.color = Color.argb(90, 0, 0, 0)
        c.drawRoundRect(RectF(rect.left + 6, rect.top + 26, rect.right + 6, rect.bottom + 26), 56f, 56f, shadow)
        if (art != null) {
            val clip = Path()
            clip.addRoundRect(rect, 56f, 56f, Path.Direction.CW)
            c.save()
            c.clipPath(clip)
            val srcSize = minOf(art.width, art.height)
            val src = android.graphics.Rect((art.width - srcSize) / 2, (art.height - srcSize) / 2, (art.width + srcSize) / 2, (art.height + srcSize) / 2)
            c.drawBitmap(art, src, rect, Paint(Paint.FILTER_BITMAP_FLAG))
            c.restore()
        } else {
            val p = Paint(Paint.ANTI_ALIAS_FLAG)
            p.shader = LinearGradient(rect.left, rect.top, rect.right, rect.bottom, Color.parseColor("#FF5E7E"), Color.parseColor("#7B2FF7"), Shader.TileMode.CLAMP)
            c.drawRoundRect(rect, 56f, 56f, p)
        }

        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG)
        titlePaint.color = Color.WHITE
        titlePaint.textSize = 64f
        titlePaint.typeface = font(context, R.font.inter_bold)
        val artistPaint = TextPaint(Paint.ANTI_ALIAS_FLAG)
        artistPaint.color = Color.argb(200, 255, 255, 255)
        artistPaint.textSize = 44f
        artistPaint.typeface = font(context, R.font.inter_medium)
        val maxW = w - 160f
        val title = TextUtils.ellipsize(song.title, titlePaint, maxW, TextUtils.TruncateAt.END).toString()
        val artist = TextUtils.ellipsize(song.artist, artistPaint, maxW, TextUtils.TruncateAt.END).toString()
        titlePaint.textAlign = Paint.Align.CENTER
        artistPaint.textAlign = Paint.Align.CENTER
        c.drawText(title, w / 2f, top + size + 120f, titlePaint)
        c.drawText(artist, w / 2f, top + size + 190f, artistPaint)

        // little bars + brand
        val bar = Paint(Paint.ANTI_ALIAS_FLAG)
        bar.color = Color.WHITE
        val heights = floatArrayOf(26f, 46f, 70f, 38f, 56f)
        val bx = w / 2f - 120f
        val by = h - 120f
        for (i in heights.indices) {
            val x = bx + i * 16f
            c.drawRoundRect(RectF(x, by - heights[i] / 2, x + 9f, by + heights[i] / 2), 5f, 5f, bar)
        }
        val brand = TextPaint(Paint.ANTI_ALIAS_FLAG)
        brand.color = Color.WHITE
        brand.textSize = 44f
        brand.typeface = font(context, R.font.inter_bold)
        c.drawText("Pulse", bx + 110f, by + 15f, brand)
        return bmp
    }

    /** Builds the picture and opens the share sheet. */
    fun shareCard(context: Context, song: Song, accent: Int) {
        AppScope.launch {
            val file = withContext(Dispatchers.IO) {
                try {
                    val art = Artwork.forSong(context, song, 800)
                    val bmp = draw(context, song, art, accent)
                    val dir = File(context.cacheDir, "share")
                    dir.mkdirs()
                    dir.listFiles()?.forEach { it.delete() }
                    val f = File(dir, "pulse_${song.id}.png")
                    FileOutputStream(f).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
                    f
                } catch (e: Exception) {
                    null
                }
            }
            if (file == null) {
                android.widget.Toast.makeText(context, "Couldn't make the picture", android.widget.Toast.LENGTH_SHORT).show()
                return@launch
            }
            val uri = FileProvider.getUriForFile(context, context.packageName + ".fileprovider", file)
            val send = Intent(Intent.ACTION_SEND)
            send.type = "image/png"
            send.putExtra(Intent.EXTRA_STREAM, uri)
            send.putExtra(Intent.EXTRA_TEXT, "Listening to ${song.title} by ${song.artist} on Pulse")
            send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            val chooser = Intent.createChooser(send, "Share song card")
            chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(chooser)
        }
    }

    /** Sends the song file itself (for example to a friend on WhatsApp). */
    fun shareFile(context: Context, song: Song) {
        val send = Intent(Intent.ACTION_SEND)
        send.type = song.mime.ifBlank { "audio/*" }
        send.putExtra(Intent.EXTRA_STREAM, song.uri)
        send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        val chooser = Intent.createChooser(send, "Send song")
        chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(chooser)
    }
}
