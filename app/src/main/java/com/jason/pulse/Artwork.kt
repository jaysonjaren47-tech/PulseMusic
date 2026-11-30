package com.jason.pulse

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color as AColor
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.util.LruCache
import android.util.Size
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Loads album covers (and artist photos) without any extra library, and keeps recent ones in memory. */
object Artwork {

    private val cache = object : LruCache<String, Bitmap>((Runtime.getRuntime().maxMemory() / 10).toInt()) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }
    private val missing: MutableSet<String> = java.util.Collections.synchronizedSet(HashSet<String>())

    private fun key(song: Song, px: Int) = if (song.albumId > 0) "a${song.albumId}_$px" else "s${song.id}_$px"

    /** Cover of a song. Run on a background thread. */
    fun forSong(context: Context, song: Song, px: Int): Bitmap? {
        val k = key(song, px)
        cache.get(k)?.let { return it }
        if (missing.contains(k)) return null
        val bmp = load(context, song.uri, song.albumId, px)
        if (bmp != null) cache.put(k, bmp) else missing.add(k)
        return bmp
    }

    /** Cover for a media item address, used by the notification. */
    fun forUri(context: Context, uri: Uri, px: Int): Bitmap? {
        val k = "u${uri}_$px"
        cache.get(k)?.let { return it }
        val bmp = load(context, uri, -1, px)
        if (bmp != null) cache.put(k, bmp)
        return bmp
    }

    private fun load(context: Context, uri: Uri, albumId: Long, px: Int): Bitmap? {
        if (Build.VERSION.SDK_INT >= 29) {
            try {
                return context.contentResolver.loadThumbnail(uri, Size(px, px), null)
            } catch (e: Exception) {
                // no thumbnail: try the embedded picture below
            }
        }
        try {
            val r = MediaMetadataRetriever()
            try {
                r.setDataSource(context, uri)
                val data = r.embeddedPicture
                if (data != null) {
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeByteArray(data, 0, data.size, bounds)
                    var sample = 1
                    while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= px) sample *= 2
                    val opts = BitmapFactory.Options().apply { inSampleSize = sample }
                    BitmapFactory.decodeByteArray(data, 0, data.size, opts)?.let { return it }
                }
            } finally {
                r.release()
            }
        } catch (e: Exception) {
            // ignore
        }
        if (albumId > 0) {
            try {
                val art = Uri.parse("content://media/external/audio/albumart/$albumId")
                context.contentResolver.openInputStream(art)?.use { BitmapFactory.decodeStream(it) }?.let { return it }
            } catch (e: Exception) {
                // ignore
            }
        }
        return null
    }

    /** Photo of an artist from the downloaded cache. */
    fun artistPhoto(context: Context, name: String, px: Int): Bitmap? {
        val k = "artist_${name}_$px"
        cache.get(k)?.let { return it }
        val file = ArtistImages.fetch(context, name) ?: return null
        val bmp = try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.path, bounds)
            var sample = 1
            while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= px) sample *= 2
            BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample })
        } catch (e: Exception) {
            null
        }
        if (bmp != null) cache.put(k, bmp)
        return bmp
    }

    /** A strong colour taken from the picture, bright enough to show on a dark background. */
    fun dominantColor(bitmap: Bitmap): Int {
        return try {
            val small = Bitmap.createScaledBitmap(bitmap, 32, 32, true)
            val weight = HashMap<Int, Float>()
            val sumR = HashMap<Int, Float>()
            val sumG = HashMap<Int, Float>()
            val sumB = HashMap<Int, Float>()
            val hsv = FloatArray(3)
            for (y in 0 until 32) for (x in 0 until 32) {
                val p = small.getPixel(x, y)
                AColor.colorToHSV(p, hsv)
                val w = (hsv[1] * 0.8f + 0.2f) * (if (hsv[2] < 0.15f) 0.05f else hsv[2])
                val bucket = ((AColor.red(p) shr 5) shl 6) or ((AColor.green(p) shr 5) shl 3) or (AColor.blue(p) shr 5)
                weight[bucket] = (weight[bucket] ?: 0f) + w
                sumR[bucket] = (sumR[bucket] ?: 0f) + AColor.red(p) * w
                sumG[bucket] = (sumG[bucket] ?: 0f) + AColor.green(p) * w
                sumB[bucket] = (sumB[bucket] ?: 0f) + AColor.blue(p) * w
            }
            if (small !== bitmap) small.recycle()
            val best = weight.maxByOrNull { it.value }?.key ?: return 0xFFFF2D55.toInt()
            val w = weight[best] ?: 1f
            val c = AColor.rgb((sumR[best]!! / w).toInt(), (sumG[best]!! / w).toInt(), (sumB[best]!! / w).toInt())
            AColor.colorToHSV(c, hsv)
            hsv[1] = hsv[1].coerceIn(0.45f, 0.95f)
            hsv[2] = hsv[2].coerceIn(0.62f, 0.95f)
            AColor.HSVToColor(hsv)
        } catch (e: Exception) {
            0xFFFF2D55.toInt()
        }
    }

    /** Very small copy of a picture, stretched over the screen it looks like a soft blur. */
    fun tiny(bitmap: Bitmap): Bitmap = try {
        Bitmap.createScaledBitmap(bitmap, 24, 24, true)
    } catch (e: Exception) {
        bitmap
    }

    fun placeholderColors(seed: Long): Pair<Color, Color> {
        val palette = listOf(
            0xFFFF5E7E to 0xFF7B2FF7, 0xFF00C6FF to 0xFF0072FF, 0xFFF7971E to 0xFFFF2D55, 0xFF11998E to 0xFF38EF7D,
            0xFFFC5C7D to 0xFF6A82FB, 0xFFF857A6 to 0xFFFF5858, 0xFF4776E6 to 0xFF8E54E9, 0xFFFDC830 to 0xFFF37335,
        )
        val p = palette[((seed % palette.size) + palette.size).toInt() % palette.size]
        return Pair(Color(p.first), Color(p.second))
    }
}

/** Loads a song's cover for use in Compose. */
@Composable
fun rememberCover(song: Song?, px: Int): State<Bitmap?> {
    val context = LocalContext.current
    return produceState<Bitmap?>(null, song?.albumId, song?.id, px) {
        value = if (song == null) null else withContext(Dispatchers.IO) { Artwork.forSong(context, song, px) }
    }
}

/** A square cover with rounded corners, or a colourful placeholder with a music note. */
@Composable
fun CoverImage(song: Song?, size: Dp, corner: Dp = 10.dp, modifier: Modifier = Modifier) {
    val px = with(androidx.compose.ui.platform.LocalDensity.current) { size.roundToPx() }.coerceIn(96, 1024)
    val bitmap = rememberCover(song, px).value
    val shape = RoundedCornerShape(corner)
    if (bitmap != null) {
        Image(
            bitmap.asImageBitmap(), null,
            modifier = modifier.size(size).clip(shape),
            contentScale = ContentScale.Crop,
        )
    } else {
        val (a, b) = Artwork.placeholderColors(song?.albumId ?: 0L)
        Box(
            modifier.size(size).clip(shape).background(Brush.linearGradient(listOf(a, b))),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Filled.MusicNote, null, tint = Color.White.copy(alpha = 0.85f), modifier = Modifier.size(size / 2.2f))
        }
    }
}

/** Round artist photo from the internet (if allowed), with the first letter as a fallback. */
@Composable
fun ArtistImage(name: String, size: Dp, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val px = with(androidx.compose.ui.platform.LocalDensity.current) { size.roundToPx() }.coerceIn(96, 600)
    val bitmap = produceState<Bitmap?>(null, name, px) {
        value = withContext(Dispatchers.IO) { Artwork.artistPhoto(context, name, px) }
    }.value
    val shape = RoundedCornerShape(size / 2)
    if (bitmap != null) {
        Image(bitmap.asImageBitmap(), null, modifier = modifier.size(size).clip(shape), contentScale = ContentScale.Crop)
    } else {
        val (a, b) = Artwork.placeholderColors(name.hashCode().toLong())
        Box(modifier.size(size).clip(shape).background(Brush.linearGradient(listOf(a, b))), contentAlignment = Alignment.Center) {
            androidx.compose.material3.Text(
                name.trim().firstOrNull()?.uppercase() ?: "?",
                color = Color.White,
                fontSize = (size.value / 2.4f).sp,
            )
        }
    }
}
