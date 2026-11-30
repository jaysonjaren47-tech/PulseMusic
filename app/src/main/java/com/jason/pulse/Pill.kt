package com.jason.pulse

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Little bars drawn from the live visualizer values. */
class PillWave(context: Context) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()
    private val count = 12

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        paint.color = PlayerState.accent or 0xFF000000.toInt()
        val bars = Viz.bars
        val w = width.toFloat()
        val h = height.toFloat()
        val gap = w / count
        val barW = gap * 0.55f
        for (i in 0 until count) {
            val src = bars[(i * (Viz.BARS - 1)) / (count - 1)]
            val v = (if (PlayerState.isPlaying) src else 0.08f).coerceIn(0.08f, 1f)
            val bh = h * v
            val left = i * gap + (gap - barW) / 2
            rect.set(left, (h - bh) / 2, left + barW, (h + bh) / 2)
            canvas.drawRoundRect(rect, barW / 2, barW / 2, paint)
        }
        if (isAttachedToWindow) postInvalidateDelayed(60)
    }
}

/**
 * A small floating player that sits on top of other apps while Pulse is in the background.
 * Drag it anywhere, tap it to open Pulse. Needs the "display over other apps" permission.
 */
object Pill {

    private val handler = Handler(Looper.getMainLooper())
    private var root: LinearLayout? = null
    private var params: WindowManager.LayoutParams? = null
    private var cover: ImageView? = null
    private var title: TextView? = null
    private var artist: TextView? = null
    private var playBtn: ImageView? = null
    private var shownSong = -1L

    private val hideTask = Runnable { remove() }

    fun canDraw(context: Context): Boolean =
        Build.VERSION.SDK_INT < 23 || Settings.canDrawOverlays(context)

    fun refresh() {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            handler.post { refresh() }
            return
        }
        val ctx = try { PulseEngine.app } catch (e: Exception) { return }
        val song = PlayerState.current
        val show = Prefs.pillEnabled && !PulseApp.foreground && song != null && canDraw(ctx)
        if (!show) {
            remove()
            return
        }
        if (PlayerState.isPlaying) {
            handler.removeCallbacks(hideTask)
            if (root == null) create(ctx)
        } else if (root != null) {
            handler.removeCallbacks(hideTask)
            handler.postDelayed(hideTask, 15_000)
        }
        if (root != null) update(ctx, song!!)
    }

    private fun dp(ctx: Context, v: Int) = (v * ctx.resources.displayMetrics.density).toInt()

    private fun create(ctx: Context) {
        val wm = ctx.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val bg = GradientDrawable().apply {
            setColor(Color.parseColor("#EE161618"))
            cornerRadius = dp(ctx, 30).toFloat()
            setStroke(dp(ctx, 1), Color.parseColor("#33FFFFFF"))
        }
        val layout = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = bg
            setPadding(dp(ctx, 6), dp(ctx, 6), dp(ctx, 10), dp(ctx, 6))
            elevation = dp(ctx, 8).toFloat()
        }
        val art = ImageView(ctx).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            val shape = GradientDrawable()
            shape.setColor(Color.parseColor("#FF2D55"))
            shape.cornerRadius = dp(ctx, 20).toFloat()
            background = shape
            clipToOutline = true
        }
        layout.addView(art, LinearLayout.LayoutParams(dp(ctx, 40), dp(ctx, 40)))

        val texts = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        val t = TextView(ctx).apply {
            setTextColor(Color.WHITE)
            textSize = 13f
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
            setTypeface(typeface, android.graphics.Typeface.BOLD)
        }
        val a = TextView(ctx).apply {
            setTextColor(Color.parseColor("#B3FFFFFF"))
            textSize = 11f
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
        }
        texts.addView(t)
        texts.addView(a)
        val textParams = LinearLayout.LayoutParams(dp(ctx, 110), LinearLayout.LayoutParams.WRAP_CONTENT)
        textParams.leftMargin = dp(ctx, 10)
        layout.addView(texts, textParams)

        val wave = PillWave(ctx)
        val waveParams = LinearLayout.LayoutParams(dp(ctx, 34), dp(ctx, 22))
        waveParams.leftMargin = dp(ctx, 6)
        layout.addView(wave, waveParams)

        val play = ImageView(ctx).apply {
            setImageResource(android.R.drawable.ic_media_pause)
            setColorFilter(Color.WHITE)
            setPadding(dp(ctx, 8), dp(ctx, 8), dp(ctx, 8), dp(ctx, 8))
            setOnClickListener { PulseEngine.toggle() }
        }
        layout.addView(play, LinearLayout.LayoutParams(dp(ctx, 40), dp(ctx, 40)))
        val next = ImageView(ctx).apply {
            setImageResource(android.R.drawable.ic_media_next)
            setColorFilter(Color.WHITE)
            setPadding(dp(ctx, 8), dp(ctx, 8), dp(ctx, 8), dp(ctx, 8))
            setOnClickListener { PulseEngine.next() }
        }
        layout.addView(next, LinearLayout.LayoutParams(dp(ctx, 38), dp(ctx, 38)))

        val type = WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT,
        )
        lp.gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
        lp.x = Prefs.getInt("pill_x", 0)
        lp.y = Prefs.getInt("pill_y", dp(ctx, 44))

        var downX = 0f
        var downY = 0f
        var startX = 0
        var startY = 0
        var moved = false
        layout.setOnTouchListener { _, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> {
                    downX = e.rawX; downY = e.rawY
                    startX = lp.x; startY = lp.y
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = e.rawX - downX
                    val dy = e.rawY - downY
                    if (moved || Math.abs(dx) > 14 || Math.abs(dy) > 14) {
                        moved = true
                        lp.x = startX + dx.toInt()
                        lp.y = (startY + dy.toInt()).coerceAtLeast(0)
                        try { wm.updateViewLayout(layout, lp) } catch (ex: Exception) { }
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (moved) {
                        Prefs.putInt("pill_x", lp.x)
                        Prefs.putInt("pill_y", lp.y)
                    } else {
                        val open = Intent(ctx, MainActivity::class.java)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                        ctx.startActivity(open)
                    }
                    true
                }
                else -> false
            }
        }

        try {
            wm.addView(layout, lp)
            root = layout
            params = lp
            cover = art
            title = t
            artist = a
            playBtn = play
            shownSong = -1L
        } catch (e: Exception) {
            root = null
        }
    }

    private fun update(ctx: Context, song: Song) {
        title?.text = song.title
        artist?.text = song.artist
        playBtn?.setImageResource(if (PlayerState.isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play)
        if (shownSong != song.id) {
            shownSong = song.id
            AppScope.launch {
                val bmp = withContext(Dispatchers.IO) { Artwork.forSong(ctx, song, 96) }
                if (shownSong == song.id && bmp != null) cover?.setImageBitmap(bmp)
            }
        }
        root?.findPillWave()?.postInvalidate()
    }

    private fun LinearLayout.findPillWave(): PillWave? {
        for (i in 0 until childCount) {
            val c = getChildAt(i)
            if (c is PillWave) return c
        }
        return null
    }

    fun remove() {
        handler.removeCallbacks(hideTask)
        val r = root ?: return
        try {
            val wm = r.context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
            wm.removeView(r)
        } catch (e: Exception) {
            // already gone
        }
        root = null
        params = null
        shownSong = -1L
    }
}
