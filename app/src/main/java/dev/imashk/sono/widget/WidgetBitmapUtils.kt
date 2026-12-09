package dev.imashk.sono.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.view.WindowManager
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.imashk.sono.core.data.metadata.CoverArtLoader
import dev.imashk.sono.core.data.repository.LibraryRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.max

object WidgetBitmapUtils {

    fun calculateWidgetMemoryCapBytes(context: Context): Long {
        val bounds = context.getSystemService(WindowManager::class.java)?.currentWindowMetrics?.bounds
        if (bounds != null && bounds.width() > 0 && bounds.height() > 0) {
            return 6L * bounds.width().toLong() * bounds.height().toLong()
        }
        val dm = context.resources.displayMetrics
        return 6L * dm.widthPixels.toLong() * dm.heightPixels.toLong()
    }

    fun decodeDownsampledWidgetBitmap(
        context: Context,
        bytes: ByteArray,
        maxWidthDp: Int = 96,
        maxHeightDp: Int = 96,
        distinctImageCount: Int = 1,
        config: Bitmap.Config = Bitmap.Config.RGB_565,
    ): Bitmap? {
        val density = context.resources.displayMetrics.density.coerceAtLeast(1f)
        val targetWidthPx = max(1, (maxWidthDp * density).toInt())
        val targetHeightPx = max(1, (maxHeightDp * density).toInt())

        val bounds = BitmapFactory.Options().apply {
            inJustDecodeBounds = true
            inPreferredConfig = config
        }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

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
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOptions)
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
    private var cachedBitmap: Bitmap? = null

    fun getCachedIfReady(trackId: Long?): Bitmap? {
        if (trackId == null || trackId != cachedTrackId) return null
        return cachedBitmap?.takeUnless { it.isRecycled }
    }

    suspend fun getOrLoad(trackId: Long?): Bitmap? {
        if (trackId == null) {
            cachedTrackId = null
            cachedBitmap = null
            return null
        }
        getCachedIfReady(trackId)?.let { return it }

        return mutex.withLock {
            getCachedIfReady(trackId)?.let { return@withLock it }
            withContext(Dispatchers.IO) {
                val track = libraryRepository.tracks.first().find { it.id == trackId }
                if (track == null) {
                    cachedTrackId = trackId
                    cachedBitmap = null
                    return@withContext null
                }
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
                cachedBitmap = decoded
                decoded
            }
        }
    }
}
