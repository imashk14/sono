package dev.imashk.sono.core.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.util.BitmapLoader
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSourceBitmapLoader
import com.google.common.util.concurrent.ListenableFuture
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.imashk.sono.core.data.metadata.CoverArtLoader
import dev.imashk.sono.core.data.repository.LibraryRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.guava.future
import javax.inject.Inject
import javax.inject.Singleton

@OptIn(UnstableApi::class)
@Singleton
class SonoBitmapLoader @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val libraryRepository: LibraryRepository,
    private val coverArtLoader: CoverArtLoader,
) : BitmapLoader {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val delegate: BitmapLoader by lazy {
        DataSourceBitmapLoader.Builder(context).build()
    }

    override fun supportsMimeType(mimeType: String): Boolean =
        delegate.supportsMimeType(mimeType)

    override fun decodeBitmap(data: ByteArray): ListenableFuture<Bitmap> =
        delegate.decodeBitmap(data)

    override fun loadBitmap(uri: Uri): ListenableFuture<Bitmap> {
        if (uri.scheme == "sono" && uri.host == "art") {
            val trackId = uri.lastPathSegment?.toLongOrNull()
            return scope.future {
                val track = trackId?.let { id ->
                    libraryRepository.getTrackById(id)
                } ?: run {
                    Log.w(TAG, "Track not found for artwork URI: $uri")
                    error("Track not found for artwork URI: $uri")
                }

                val folderArtUri = libraryRepository.folderArtUris.value[track.folderPath]
                val art = coverArtLoader.loadCoverArt(
                    documentUri = track.documentUri,
                    hasEmbeddedArt = track.hasEmbeddedArt,
                    folderArtUri = folderArtUri,
                ) ?: run {
                    Log.w(TAG, "No artwork available for track ${track.id} (rev=${uri.getQueryParameter("rev")})")
                    error("No artwork available for track ${track.id}")
                }

                decodeDownsampledBitmap(art.bytes, maxDimensionPx = 512)
                    ?: run {
                        Log.w(TAG, "Failed to decode artwork for track ${track.id} (${art.bytes.size} bytes)")
                        error("Failed to decode artwork for track ${track.id}")
                    }
            }
        }
        return delegate.loadBitmap(uri)
    }

    private fun decodeDownsampledBitmap(
        bytes: ByteArray,
        maxDimensionPx: Int,
    ): Bitmap? {
        if (bytes.isEmpty()) {
            Log.w(TAG, "Cannot decode empty artwork byte array")
            return null
        }
        val bounds = BitmapFactory.Options().apply {
            inJustDecodeBounds = true
        }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            Log.w(TAG, "Invalid artwork dimensions: ${bounds.outWidth}x${bounds.outHeight}")
            return null
        }

        var sampleSize = 1
        while (
            (bounds.outWidth / sampleSize) > maxDimensionPx * 2 ||
            (bounds.outHeight / sampleSize) > maxDimensionPx * 2
        ) {
            sampleSize *= 2
        }

        val decodeOptions = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
        }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOptions).also { decoded ->
            if (decoded == null) {
                Log.w(TAG, "BitmapFactory returned null for ${bounds.outWidth}x${bounds.outHeight} with inSampleSize=$sampleSize")
            }
        }
    }

    private companion object {
        const val TAG = "SonoBitmapLoader"
    }
}
