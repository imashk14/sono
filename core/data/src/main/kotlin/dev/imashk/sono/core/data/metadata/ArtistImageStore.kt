package dev.imashk.sono.core.data.metadata

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.imashk.sono.core.data.playlist.PlaylistCoverCodec
import dev.imashk.sono.core.model.AppBuildInfo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.min

@Singleton
class ArtistImageStore @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val appBuildInfo: AppBuildInfo,
) {
    private val keyMutexes = ConcurrentHashMap<String, Mutex>()
    private val imagesDir: File by lazy {
        File(context.filesDir, IMAGES_DIR_NAME)
    }

    fun existingImagePath(path: String?): String? {
        if (path.isNullOrBlank()) return null
        val file = File(path)
        return if (file.isFile && file.length() > 0L) file.absolutePath else null
    }

    suspend fun downloadAndStore(
        normalizedArtistKey: String,
        imageUrl: String,
    ): String? = withContext(Dispatchers.IO) {
        if (normalizedArtistKey.isBlank() || imageUrl.isBlank()) return@withContext null
        val mutex = keyMutexes.getOrPut(normalizedArtistKey) { Mutex() }
        mutex.withLock {
            currentCoroutineContext().ensureActive()
            val bytes = downloadImageBytes(imageUrl) ?: return@withLock null
            currentCoroutineContext().ensureActive()
            runCatching {
                writeSquaredArtistImage(
                    imageBytes = bytes,
                    targetFileName = fileNameForKey(normalizedArtistKey),
                )
            }.onFailure { e ->
                if (e is CancellationException) throw e
            }.getOrNull()
        }
    }

    suspend fun deleteForKey(normalizedArtistKey: String) {
        if (normalizedArtistKey.isBlank()) return
        withContext(Dispatchers.IO) {
            val mutex = keyMutexes.getOrPut(normalizedArtistKey) { Mutex() }
            mutex.withLock {
                val targetFile = File(imagesDir, fileNameForKey(normalizedArtistKey))
                if (targetFile.exists()) {
                    runCatching { targetFile.delete() }
                }
            }
        }
    }

    suspend fun clearAll() {
        withContext(Dispatchers.IO) {
            if (!imagesDir.exists()) return@withContext
            imagesDir.listFiles()?.forEach { file ->
                runCatching { file.delete() }
            }
        }
    }

    private suspend fun downloadImageBytes(urlString: String): ByteArray? {
        var connection: HttpURLConnection? = null
        return try {
            currentCoroutineContext().ensureActive()
            val userAgent = "Sono/${appBuildInfo.versionName} (https://github.com/imashk14/sono)"
            connection = (URL(urlString).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                instanceFollowRedirects = true
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                setRequestProperty("User-Agent", userAgent)
                setRequestProperty("Accept", "image/*")
            }
            val code = connection.responseCode
            currentCoroutineContext().ensureActive()
            if (code !in 200..299) {
                return null
            }
            connection.inputStream.use { stream ->
                val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                val out = ByteArrayOutputStream()
                var total = 0
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val read = stream.read(buffer)
                    if (read < 0) break
                    total += read
                    if (total > MAX_IMAGE_BYTES) {
                        throw IOException("Artist image exceeded 10 MB limit")
                    }
                    out.write(buffer, 0, read)
                }
                out.toByteArray()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        } finally {
            connection?.disconnect()
        }
    }

    private fun writeSquaredArtistImage(
        imageBytes: ByteArray,
        targetFileName: String,
    ): String {
        if (!imagesDir.exists() && !imagesDir.mkdirs()) {
            throw IOException("Unable to create artist images directory")
        }
        val tempFile = File(imagesDir, "$targetFileName.tmp")
        val targetFile = File(imagesDir, targetFileName)
        var decoded: Bitmap? = null
        var cropped: Bitmap? = null

        try {
            decoded = decodeScaledBitmap(imageBytes)
                ?: throw IOException("Unable to decode artist image")

            val actualW = decoded.width
            val actualH = decoded.height
            val cropSize = min(actualW, actualH).coerceAtLeast(1)
            val cropLeft = ((actualW - cropSize) / 2).coerceAtLeast(0)
            val cropTop = ((actualH - cropSize) / 2).coerceAtLeast(0)

            val outputBitmap = if (cropLeft == 0 && cropTop == 0 && actualW == cropSize && actualH == cropSize) {
                decoded
            } else {
                Bitmap.createBitmap(decoded, cropLeft, cropTop, cropSize, cropSize).also {
                    cropped = it
                }
            }

            FileOutputStream(tempFile).use { out ->
                val ok = outputBitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
                if (!ok) {
                    throw IOException("Failed to encode artist image")
                }
                out.flush()
            }

            if (targetFile.exists()) {
                targetFile.delete()
            }
            if (!tempFile.renameTo(targetFile)) {
                tempFile.copyTo(targetFile, overwrite = true)
                tempFile.delete()
            }
            return targetFile.absolutePath
        } catch (t: Throwable) {
            runCatching { tempFile.delete() }
            runCatching { targetFile.delete() }
            throw t
        } finally {
            cropped?.let { if (!it.isRecycled) it.recycle() }
            decoded?.let { if (!it.isRecycled) it.recycle() }
        }
    }

    private fun decodeScaledBitmap(imageBytes: ByteArray): Bitmap? {
        return runCatching {
            val source = ImageDecoder.createSource(ByteBuffer.wrap(imageBytes))
            ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val spec = PlaylistCoverCodec.computeSquareCropAndTargetSize(
                    srcWidth = info.size.width,
                    srcHeight = info.size.height,
                    maxEdgePx = MAX_IMAGE_EDGE_PX,
                )
                decoder.setTargetSize(spec.decodedWidth, spec.decodedHeight)
            }
        }.getOrElse {
            BitmapFactory.decodeByteArray(imageBytes, 0, imageBytes.size)
        }
    }

    private companion object {
        const val IMAGES_DIR_NAME = "artist_images"
        const val MAX_IMAGE_EDGE_PX = 768
        const val JPEG_QUALITY = 88
        const val CONNECT_TIMEOUT_MS = 8_000
        const val READ_TIMEOUT_MS = 10_000
        const val MAX_IMAGE_BYTES = 10 * 1024 * 1024

        fun fileNameForKey(normalizedKey: String): String {
            val digest = MessageDigest.getInstance("SHA-256")
                .digest(normalizedKey.toByteArray(Charsets.UTF_8))
            val hex = digest.joinToString("") { byte -> "%02x".format(byte) }
            return "artist_${hex.take(32)}.jpg"
        }
    }
}
