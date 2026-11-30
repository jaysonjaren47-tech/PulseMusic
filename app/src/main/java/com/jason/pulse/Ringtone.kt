package com.jason.pulse

import android.content.ContentValues
import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer

/** Cuts a piece out of a song and saves it as a ringtone, notification or alarm sound. MP3 and M4A/AAC songs are supported. */
object RingtoneMaker {

    class Result(val uri: Uri?, val error: String?)

    fun cut(context: Context, song: Song, startMs: Long, endMs: Long, name: String): Result {
        if (endMs - startMs < 1000) return Result(null, "Pick at least one second.")
        val extractor = MediaExtractor()
        try {
            extractor.setDataSource(context, song.uri, null)
            var track = -1
            var format: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val f = extractor.getTrackFormat(i)
                if ((f.getString(MediaFormat.KEY_MIME) ?: "").startsWith("audio/")) {
                    track = i
                    format = f
                    break
                }
            }
            if (track < 0 || format == null) return Result(null, "No audio found in this file.")
            val mime = format.getString(MediaFormat.KEY_MIME) ?: ""
            extractor.selectTrack(track)
            extractor.seekTo(startMs * 1000, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)

            val dir = File(context.cacheDir, "ringtones")
            dir.mkdirs()
            dir.listFiles()?.forEach { it.delete() }
            val file: File
            val outMime: String
            val ext: String
            when (mime) {
                "audio/mpeg" -> {
                    file = File(dir, "cut.mp3")
                    copyMp3(extractor, file, endMs * 1000)
                    outMime = "audio/mpeg"
                    ext = "mp3"
                }
                "audio/mp4a-latm" -> {
                    file = File(dir, "cut.m4a")
                    muxAac(extractor, format, file, startMs * 1000, endMs * 1000)
                    outMime = "audio/mp4"
                    ext = "m4a"
                }
                else -> return Result(null, "This file type can't be cut here. MP3 and M4A/AAC songs work.")
            }
            if (file.length() < 1000) return Result(null, "Nothing could be cut from this song.")
            val uri = saveToMediaStore(context, file, name.ifBlank { song.title }, ext, outMime)
                ?: return Result(null, "Couldn't save the ringtone on this phone.")
            return Result(uri, null)
        } catch (e: Exception) {
            return Result(null, "Couldn't cut this song (${e.javaClass.simpleName}).")
        } finally {
            try { extractor.release() } catch (e: Exception) { }
        }
    }

    private fun copyMp3(extractor: MediaExtractor, out: File, endUs: Long) {
        val buffer = ByteBuffer.allocate(512 * 1024)
        FileOutputStream(out).use { stream ->
            while (true) {
                buffer.clear()
                val size = extractor.readSampleData(buffer, 0)
                if (size < 0) break
                if (extractor.sampleTime > endUs) break
                val bytes = ByteArray(size)
                buffer.position(0)
                buffer.get(bytes, 0, size)
                stream.write(bytes)
                if (!extractor.advance()) break
            }
        }
    }

    private fun muxAac(extractor: MediaExtractor, format: MediaFormat, out: File, startUs: Long, endUs: Long) {
        val muxer = MediaMuxer(out.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        var started = false
        try {
            val index = muxer.addTrack(format)
            muxer.start()
            started = true
            val buffer = ByteBuffer.allocate(512 * 1024)
            val info = MediaCodec.BufferInfo()
            while (true) {
                buffer.clear()
                val size = extractor.readSampleData(buffer, 0)
                if (size < 0) break
                val t = extractor.sampleTime
                if (t > endUs) break
                info.set(0, size, (t - startUs).coerceAtLeast(0L), MediaCodec.BUFFER_FLAG_KEY_FRAME)
                muxer.writeSampleData(index, buffer, info)
                if (!extractor.advance()) break
            }
        } finally {
            try { if (started) muxer.stop() } catch (e: Exception) { }
            try { muxer.release() } catch (e: Exception) { }
        }
    }

    private fun saveToMediaStore(context: Context, file: File, name: String, ext: String, mime: String): Uri? {
        val safe = name.replace(Regex("[\\\\/:*?\"<>|]"), "_")
        val resolver = context.contentResolver
        return if (Build.VERSION.SDK_INT >= 29) {
            val v = ContentValues()
            v.put(MediaStore.Audio.Media.DISPLAY_NAME, "$safe.$ext")
            v.put(MediaStore.Audio.Media.TITLE, safe)
            v.put(MediaStore.Audio.Media.MIME_TYPE, mime)
            v.put(MediaStore.Audio.Media.RELATIVE_PATH, Environment.DIRECTORY_RINGTONES)
            v.put(MediaStore.Audio.Media.IS_RINGTONE, 1)
            v.put(MediaStore.Audio.Media.IS_NOTIFICATION, 1)
            v.put(MediaStore.Audio.Media.IS_ALARM, 1)
            v.put(MediaStore.Audio.Media.IS_MUSIC, 0)
            v.put(MediaStore.Audio.Media.IS_PENDING, 1)
            val uri = resolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, v) ?: return null
            resolver.openOutputStream(uri)?.use { out -> file.inputStream().use { it.copyTo(out) } } ?: return null
            val done = ContentValues()
            done.put(MediaStore.Audio.Media.IS_PENDING, 0)
            resolver.update(uri, done, null, null)
            uri
        } else {
            @Suppress("DEPRECATION")
            val dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_RINGTONES)
            dir.mkdirs()
            val target = File(dir, "$safe.$ext")
            file.copyTo(target, overwrite = true)
            val v = ContentValues()
            @Suppress("DEPRECATION")
            v.put(MediaStore.Audio.Media.DATA, target.absolutePath)
            v.put(MediaStore.Audio.Media.TITLE, safe)
            v.put(MediaStore.Audio.Media.MIME_TYPE, mime)
            v.put(MediaStore.Audio.Media.IS_RINGTONE, 1)
            v.put(MediaStore.Audio.Media.IS_NOTIFICATION, 1)
            v.put(MediaStore.Audio.Media.IS_ALARM, 1)
            v.put(MediaStore.Audio.Media.IS_MUSIC, 0)
            resolver.insert(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, v)
        }
    }

    fun canWriteSettings(context: Context): Boolean =
        Build.VERSION.SDK_INT < 23 || android.provider.Settings.System.canWrite(context)

    /** [type] is RingtoneManager.TYPE_RINGTONE, TYPE_NOTIFICATION or TYPE_ALARM. */
    fun setAs(context: Context, uri: Uri, type: Int): Boolean = try {
        RingtoneManager.setActualDefaultRingtoneUri(context, type, uri)
        true
    } catch (e: Exception) {
        false
    }
}
