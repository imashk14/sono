package dev.imashk.sono.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.imashk.sono.core.data.metadata.CoverArtLoader
import dev.imashk.sono.core.data.repository.LibraryRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.max
import kotlin.math.min

private const val TAG = "WidgetBitmapUtils"

object WidgetBitmapUtils {

    const val MAX_WIDGET_BITMAP_PX = 256

    fun calculateWidgetMemoryCapBytes(context: Context): Long {
        val dm = context.resources.displayMetrics
        val width = if (dm.widthPixels > 0) dm.widthPixels.toLong() else 1080L
        val height = if (dm.heightPixels > 0) dm.heightPixels.toLong() else 1920L
        return 6L * width * height
    }

    fun computeScaledDimensions(
        width: Int,
        height: Int,
        maxWidthPx: Int = MAX_WIDGET_BITMAP_PX,
        maxHeightPx: Int = MAX_WIDGET_BITMAP_PX,
    ): Pair<Int, Int> {
        if (width <= 0 || height <= 0) return 1 to 1
        val cappedMaxW = max(1, maxWidthPx)
        val cappedMaxH = max(1, maxHeightPx)
        val scale = min(
            1f,
            min(cappedMaxW.toFloat() / width.toFloat(), cappedMaxH.toFloat() / height.toFloat()),
        )
        val scaledW = (width * scale).toInt().coerceIn(1, cappedMaxW)
        val scaledH = (height * scale).toInt().coerceIn(1, cappedMaxH)
        return scaledW to scaledH
    }

    fun decodeDownsampledWidgetBitmap(
        context: Context,
        bytes: ByteArray,
        maxWidthDp: Int = 96,
        maxHeightDp: Int = 96,
        distinctImageCount: Int = 1,
        config: Bitmap.Config = Bitmap.Config.RGB_565,
    ): Bitmap? {
        if (bytes.isEmpty()) return null
        val density = context.resources.displayMetrics.density.coerceAtLeast(1f)
        val targetWidthPx = (maxWidthDp * density).toInt().coerceIn(1, MAX_WIDGET_BITMAP_PX)
        val targetHeightPx = (maxHeightDp * density).toInt().coerceIn(1, MAX_WIDGET_BITMAP_PX)

        return try {
            val bounds = BitmapFactory.Options().apply {
                inJustDecodeBounds = true
                inPreferredConfig = config
            }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                Log.w(TAG, "Invalid widget artwork bounds: ${bounds.outWidth}x${bounds.outHeight}")
                return null
            }

            var sampleSize = 1
            while (
                (bounds.outWidth / (sampleSize * 2) >= targetWidthPx &&
                    bounds.outHeight / (sampleSize * 2) >= targetHeightPx) ||
                (bounds.outWidth / sampleSize > targetWidthPx * 2) ||
                (bounds.outHeight / sampleSize > targetHeightPx * 2)
            ) {
                sampleSize *= 2
            }

            val perImageCapBytes = calculateWidgetMemoryCapBytes(context) / max(1, distinctImageCount)
            val bytesPerPixel = when {
                bounds.outConfig != null && bounds.outConfig != config -> 4L
                config == Bitmap.Config.RGB_565 -> 2L
                config == Bitmap.Config.ALPHA_8 -> 1L
                else -> 4L
            }

            while (
                max(1, bounds.outWidth / sampleSize).toLong() *
                max(1, bounds.outHeight / sampleSize).toLong() *
                bytesPerPixel > perImageCapBytes
            ) {
                sampleSize *= 2
            }

            val decodeOptions = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = config
            }
            val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOptions)
                ?: run {
                    Log.w(TAG, "BitmapFactory.decodeByteArray returned null (sampleSize=$sampleSize)")
                    return null
                }

            if (decoded.width > targetWidthPx || decoded.height > targetHeightPx) {
                val (scaledW, scaledH) = computeScaledDimensions(
                    width = decoded.width,
                    height = decoded.height,
                    maxWidthPx = targetWidthPx,
                    maxHeightPx = targetHeightPx,
                )
                val scaled = Bitmap.createScaledBitmap(decoded, scaledW, scaledH, true)
                if (scaled !== decoded) {
                    decoded.recycle()
                }
                scaled
            } else {
                decoded
            }
        } catch (t: Throwable) {
            Log.e(TAG, "Failed to decode downsampled widget bitmap", t)
            null
        }
    }
}

@Singleton
class WidgetArtworkCache @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val libraryRepository: LibraryRepository,
    private val coverArtLoader: CoverArtLoader,
) {
    private val mutex = Mutex()

    @Volatile
    private var cachedTrackId: Long? = null

    @Volatile
    private var cachedLastModified: Long? = null

    @Volatile
    private var cachedBitmap: Bitmap? = null

    fun getCachedIfReady(trackId: Long?, lastModified: Long? = null): Bitmap? {
        if (trackId == null || trackId != cachedTrackId) return null
        if (lastModified != null && lastModified != cachedLastModified) return null
        return cachedBitmap?.takeUnless { it.isRecycled }
    }

    suspend fun getOrLoad(trackId: Long?): Bitmap? {
        if (trackId == null) {
            cachedTrackId = null
            cachedLastModified = null
            cachedBitmap = null
            return null
        }

        return mutex.withLock {
            withContext(Dispatchers.IO) {
                try {
                    val track = libraryRepository.getTrackById(trackId)
                    if (track == null) {
                        cachedTrackId = trackId
                        cachedLastModified = null
                        cachedBitmap = null
                        return@withContext null
                    }
                    getCachedIfReady(trackId, track.lastModified)?.let { return@withContext it }

                    val folderArtUri = libraryRepository.folderArtUris.value[track.folderPath]
                    val art = coverArtLoader.loadCoverArt(
                        documentUri = track.documentUri,
                        hasEmbeddedArt = track.hasEmbeddedArt,
                        folderArtUri = folderArtUri,
                    )
                    val decoded = art?.let {
                        WidgetBitmapUtils.decodeDownsampledWidgetBitmap(
                            context = context,
                            bytes = it.bytes,
                            maxWidthDp = 96,
                            maxHeightDp = 96,
                            distinctImageCount = 1,
                        )
                    }
                    cachedTrackId = trackId
                    cachedLastModified = track.lastModified
                    cachedBitmap = decoded
                    decoded
                } catch (ce: CancellationException) {
                    throw ce
                } catch (t: Throwable) {
                    Log.w(TAG, "Failed to load widget artwork for trackId=$trackId", t)
                    null
                }
            }
        }
    }
}
