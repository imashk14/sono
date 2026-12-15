package dev.imashk.sono.core.ui.coil

import android.content.Context
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.decode.DataSource
import coil3.decode.ImageSource
import coil3.disk.DiskCache
import coil3.fetch.FetchResult
import coil3.fetch.Fetcher
import coil3.fetch.SourceFetchResult
import coil3.key.Keyer
import coil3.memory.MemoryCache
import coil3.request.Options
import dev.imashk.sono.core.data.metadata.CoverArtLoader
import kotlinx.coroutines.CancellationException
import okio.Buffer
import okio.FileSystem
import okio.Path.Companion.toOkioPath
import java.io.File

data class TrackCoverRequest(
    val documentUri: String,
    val hasEmbeddedArt: Boolean,
    val folderArtUri: String? = null,
    val lastModified: Long = 0L,
)

private fun trackCoverCacheKey(data: TrackCoverRequest): String =
    "sono_art:${data.documentUri}:${data.hasEmbeddedArt}:${data.folderArtUri.orEmpty()}:${data.lastModified}"

class CoverArtKeyer : Keyer<TrackCoverRequest> {
    override fun key(data: TrackCoverRequest, options: Options): String =
        trackCoverCacheKey(data)
}

class CoverArtFetcher(
    private val data: TrackCoverRequest,
    private val coverArtLoader: CoverArtLoader,
    private val diskCache: DiskCache?,
    private val cacheKey: String,
) : Fetcher {

    override suspend fun fetch(): FetchResult? {
        // 1. Check disk cache for already-extracted artwork bytes
        diskCache?.openSnapshot(cacheKey)?.let { snapshot ->
            return SourceFetchResult(
                source = ImageSource(
                    file = snapshot.data,
                    fileSystem = FileSystem.SYSTEM,
                    diskCacheKey = cacheKey,
                    closeable = snapshot,
                ),
                mimeType = null,
                dataSource = DataSource.DISK,
            )
        }

        // 2. Extract embedded cover art via TagLib or read folder art fallback
        val art = coverArtLoader.loadCoverArt(
            documentUri = data.documentUri,
            hasEmbeddedArt = data.hasEmbeddedArt,
            folderArtUri = data.folderArtUri,
        ) ?: return null

        // 3. Persist into Coil disk cache for future fast loads
        val editor = diskCache?.openEditor(cacheKey)
        if (editor != null) {
            try {
                FileSystem.SYSTEM.write(editor.data) {
                    write(art.bytes)
                }
                val snapshot = editor.commitAndOpenSnapshot()
                if (snapshot != null) {
                    return SourceFetchResult(
                        source = ImageSource(
                            file = snapshot.data,
                            fileSystem = FileSystem.SYSTEM,
                            diskCacheKey = cacheKey,
                            closeable = snapshot,
                        ),
                        mimeType = art.mimeType,
                        dataSource = DataSource.DISK,
                    )
                }
            } catch (e: CancellationException) {
                editor.abort()
                throw e
            } catch (_: Exception) {
                editor.abort()
            }
        }

        // 4. Fallback to in-memory buffer if disk cache is unavailable
        val buffer = Buffer().apply { write(art.bytes) }
        return SourceFetchResult(
            source = ImageSource(
                source = buffer,
                fileSystem = FileSystem.SYSTEM,
            ),
            mimeType = art.mimeType,
            dataSource = DataSource.DISK,
        )
    }

    class Factory(
        private val coverArtLoader: CoverArtLoader,
        private val diskCacheProvider: () -> DiskCache?,
    ) : Fetcher.Factory<TrackCoverRequest> {
        override fun create(
            data: TrackCoverRequest,
            options: Options,
            imageLoader: ImageLoader,
        ): Fetcher? {
            if (!data.hasEmbeddedArt && data.folderArtUri.isNullOrBlank()) {
                return null
            }
            val key = trackCoverCacheKey(data)
            return CoverArtFetcher(
                data = data,
                coverArtLoader = coverArtLoader,
                diskCache = diskCacheProvider(),
                cacheKey = key,
            )
        }
    }
}

object SonoCoilInitializer {
    fun install(
        context: Context,
        coverArtLoader: CoverArtLoader,
    ) {
        val appContext = context.applicationContext
        SingletonImageLoader.setSafe {
            var loaderDiskCache: DiskCache? = null
            val cacheDir = File(appContext.cacheDir, "sono_cover_cache")
            val diskCache = DiskCache.Builder()
                .directory(cacheDir.toOkioPath())
                .maxSizeBytes(128L * 1024L * 1024L)
                .build()
                .also { loaderDiskCache = it }

            ImageLoader.Builder(appContext)
                .memoryCache {
                    MemoryCache.Builder()
                        .maxSizePercent(appContext, 0.20)
                        .build()
                }
                .diskCache(diskCache)
                .components {
                    add(CoverArtKeyer())
                    add(
                        CoverArtFetcher.Factory(
                            coverArtLoader = coverArtLoader,
                            diskCacheProvider = { loaderDiskCache },
                        ),
                    )
                }
                .build()
        }
    }
}
