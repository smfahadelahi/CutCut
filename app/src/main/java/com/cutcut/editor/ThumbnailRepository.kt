package com.cutcut.editor

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.util.LruCache
import com.cutcut.model.Clip
import com.cutcut.model.MediaType
import com.cutcut.timeline.ThumbnailSampling
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.roundToInt

/** Bounded, off-main-thread thumbnails. Only one decoder runs at a time. */
class ThumbnailRepository(context: Context) {
    private val appContext = context.applicationContext
    private data class Key(val uri: String, val type: MediaType, val sourceMs: Long)
    private val mutex = Mutex()
    private val cache = object : LruCache<Key, Bitmap>(12 * 1024 * 1024) {
        override fun sizeOf(key: Key, value: Bitmap): Int = value.allocationByteCount
        // Do not recycle evicted bitmaps: a visible Compose item may still be drawing one.
    }

    suspend fun load(clip: Clip, index: Int): Bitmap? {
        val key = Key(clip.sourceUri, clip.mediaType, ThumbnailSampling.sampleSourceTime(clip, index))
        return mutex.withLock {
            cache.get(key) ?: withContext(Dispatchers.IO) {
                val bitmap = try {
                    if (key.type == MediaType.IMAGE) decodeImage(Uri.parse(key.uri)) else decodeVideo(Uri.parse(key.uri), key.sourceMs)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    null // Missing, inaccessible or unsupported media is represented by the clip label.
                }
                if (bitmap != null) cache.put(key, bitmap)
                bitmap
            }
        }
    }

    private fun decodeVideo(uri: Uri, sourceMs: Long): Bitmap? {
        // Before API 27 only full-resolution frame extraction is available; avoid unbounded 4K allocations.
        if (Build.VERSION.SDK_INT < 27) return null
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(appContext, uri)
            retriever.getScaledFrameAtTime(Math.multiplyExact(sourceMs, 1000), MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 192, 108)
        } finally {
            retriever.release()
        }
    }

    private fun decodeImage(uri: Uri): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        val boundsStream = appContext.contentResolver.openInputStream(uri) ?: return null
        boundsStream.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        val longest = max(bounds.outWidth, bounds.outHeight)
        while (longest / sample > 512 && sample <= (1 shl 29)) sample *= 2
        val options = BitmapFactory.Options().apply { inSampleSize = sample; inPreferredConfig = Bitmap.Config.RGB_565 }
        val bitmap = appContext.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) } ?: return null
        val factor = 192f / max(bitmap.width, bitmap.height)
        if (factor >= 1f) return bitmap
        val scaled = Bitmap.createScaledBitmap(bitmap, (bitmap.width * factor).roundToInt().coerceAtLeast(1),
            (bitmap.height * factor).roundToInt().coerceAtLeast(1), true)
        if (scaled !== bitmap) bitmap.recycle()
        return scaled
    }
}
