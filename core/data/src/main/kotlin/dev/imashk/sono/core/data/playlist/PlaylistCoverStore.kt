package dev.imashk.sono.core.data.playlist

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.imashk.sono.core.data.preferences.UserPreferencesRepository
import dev.imashk.sono.core.data.saf.SafPathUtils
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.Locale
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.min
import kotlin.math.roundToInt

sealed interface PlaylistCover {
    data class Image(val filePath: String) : PlaylistCover
    data class Icon(val iconKey: String, val colorKey: String) : PlaylistCover
}

@Serializable
data class StoredPlaylistCover(
    val type: String,
    val imageFileName: String? = null,
    val iconKey: String? = null,
    val colorKey: String? = null,
) {
    companion object {
        const val TYPE_IMAGE = "image"
        const val TYPE_ICON = "icon"
    }
}

data class TargetImageSpec(
    val decodedWidth: Int,
    val decodedHeight: Int,
    val cropLeft: Int,
    val cropTop: Int,
    val cropSize: Int,
)

object PlaylistCoverCodec {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = false
        isLenient = true
    }

    fun normalizeKey(relativePath: String): String =
        SafPathUtils.normalizeNfc(relativePath.trim()).lowercase(Locale.ROOT)

    fun isSafeFileName(name: String): Boolean {
        if (name.isBlank() || name == "." || name.contains("..")) return false
        if (name.contains('/') || name.contains('\\')) return false
        return name.none { it.isISOControl() }
    }

    fun encodeMap(entries: Map<String, StoredPlaylistCover>): String? {
        val sanitized = sanitizeMap(entries)
        if (sanitized.isEmpty()) return null
        return json.encodeToString(sanitized)
    }

    fun decodeMap(raw: String?): Map<String, StoredPlaylistCover> {
        if (raw.isNullOrBlank()) return emptyMap()
        val parsed = runCatching {
            json.decodeFromString<Map<String, StoredPlaylistCover>>(raw)
        }.getOrNull() ?: return emptyMap()
        return sanitizeMap(parsed)
    }

    fun migrateKey(
        entries: Map<String, StoredPlaylistCover>,
        oldRelativePath: String,
        newRelativePath: String,
    ): Map<String, StoredPlaylistCover> {
        val oldKey = normalizeKey(oldRelativePath)
        val newKey = normalizeKey(newRelativePath)
        if (oldKey.isBlank() || newKey.isBlank() || oldKey == newKey) {
            return entries
        }
        val existing = entries[oldKey] ?: return entries
        val updated = LinkedHashMap(entries)
        updated.remove(oldKey)
        updated[newKey] = existing
        return updated
    }

    fun removeKey(
        entries: Map<String, StoredPlaylistCover>,
        relativePath: String,
    ): Pair<Map<String, StoredPlaylistCover>, StoredPlaylistCover?> {
        val key = normalizeKey(relativePath)
        val removed = entries[key] ?: return entries to null
        val updated = LinkedHashMap(entries)
        updated.remove(key)
        return updated to removed
    }

    /**
     * Computes scaled decode dimensions and centered square crop bounds so that the resulting
     * square never exceeds [maxEdgePx] and smaller source images are never upscaled.
     */
    fun computeSquareCropAndTargetSize(
        srcWidth: Int,
        srcHeight: Int,
        maxEdgePx: Int = DEFAULT_MAX_COVER_EDGE_PX,
    ): TargetImageSpec {
        val safeW = srcWidth.coerceAtLeast(1)
        val safeH = srcHeight.coerceAtLeast(1)
        val safeMaxEdge = maxEdgePx.coerceAtLeast(1)

        val minEdge = min(safeW, safeH)
        val maxEdge = maxOf(safeW, safeH)
        val scaleForSquare = if (minEdge > safeMaxEdge) {
            safeMaxEdge.toDouble() / minEdge.toDouble()
        } else {
            1.0
        }
        val hardCapMaxDim = safeMaxEdge * 4
        val scaleForMaxDim = if (maxEdge * scaleForSquare > hardCapMaxDim) {
            hardCapMaxDim.toDouble() / maxEdge.toDouble()
        } else {
            scaleForSquare
        }
        val scale = minOf(1.0, scaleForSquare, scaleForMaxDim)

        val decodedWidth = (safeW * scale).roundToInt().coerceAtLeast(1)
        val decodedHeight = (safeH * scale).roundToInt().coerceAtLeast(1)
        val cropSize = min(decodedWidth, decodedHeight).coerceAtLeast(1)
        val cropLeft = ((decodedWidth - cropSize) / 2).coerceAtLeast(0)
        val cropTop = ((decodedHeight - cropSize) / 2).coerceAtLeast(0)

        return TargetImageSpec(
            decodedWidth = decodedWidth,
            decodedHeight = decodedHeight,
            cropLeft = cropLeft,
            cropTop = cropTop,
            cropSize = cropSize,
        )
    }

    private fun sanitizeMap(entries: Map<String, StoredPlaylistCover>): Map<String, StoredPlaylistCover> {
        if (entries.isEmpty()) return emptyMap()
        val result = LinkedHashMap<String, StoredPlaylistCover>(entries.size)
        for ((rawKey, value) in entries) {
            val normKey = normalizeKey(rawKey)
            if (normKey.isBlank()) continue
            val sanitized = when (value.type) {
                StoredPlaylistCover.TYPE_IMAGE -> {
                    val fileName = value.imageFileName?.trim()
                    if (!fileName.isNullOrBlank() && isSafeFileName(fileName)) {
                        StoredPlaylistCover(
                            type = StoredPlaylistCover.TYPE_IMAGE,
                            imageFileName = fileName,
                        )
                    } else {
                        null
                    }
                }

                StoredPlaylistCover.TYPE_ICON -> {
                    val iconKey = value.iconKey?.trim()
                    val colorKey = value.colorKey?.trim()
                    if (!iconKey.isNullOrBlank() && !colorKey.isNullOrBlank()) {
                        StoredPlaylistCover(
                            type = StoredPlaylistCover.TYPE_ICON,
                            iconKey = iconKey,
                            colorKey = colorKey,
                        )
                    } else {
                        null
                    }
                }

                else -> null
            }
            if (sanitized != null) {
                result[normKey] = sanitized
            }
        }
        return result
    }

    const val DEFAULT_MAX_COVER_EDGE_PX = 768
}

@Singleton
class PlaylistCoverStore @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val userPreferencesRepository: UserPreferencesRepository,
) {
    private val storeMutex = Mutex()
    private val coversDir: File by lazy {
        File(context.filesDir, COVERS_DIR_NAME)
    }

    val coversByKey: Flow<Map<String, PlaylistCover>> =
        userPreferencesRepository.playlistCoversJson.map { raw ->
            val stored = PlaylistCoverCodec.decodeMap(raw)
            if (stored.isEmpty()) {
                emptyMap()
            } else {
                val resolved = LinkedHashMap<String, PlaylistCover>(stored.size)
                for ((key, entry) in stored) {
                    when (entry.type) {
                        StoredPlaylistCover.TYPE_IMAGE -> {
                            val fileName = entry.imageFileName ?: continue
                            val file = File(coversDir, fileName)
                            if (file.isFile && file.length() > 0L) {
                                resolved[key] = PlaylistCover.Image(file.absolutePath)
                            }
                        }

                        StoredPlaylistCover.TYPE_ICON -> {
                            val iconKey = entry.iconKey ?: continue
                            val colorKey = entry.colorKey ?: continue
                            resolved[key] = PlaylistCover.Icon(
                                iconKey = iconKey,
                                colorKey = colorKey,
                            )
                        }
                    }
                }
                resolved
            }
        }.flowOn(Dispatchers.IO)

    suspend fun setImageCoverFromUri(
        playlistRelativePath: String,
        sourceUri: Uri,
    ): Result<Unit> = runCatching {
        val normKey = PlaylistCoverCodec.normalizeKey(playlistRelativePath)
        require(normKey.isNotBlank()) { "Invalid playlist path" }

        val newFileName = "cover_${UUID.randomUUID()}.jpg"
        withContext(Dispatchers.IO) {
            writeSquaredCoverImage(
                sourceUri = sourceUri,
                targetFileName = newFileName,
            )
            storeMutex.withLock {
                var replacedEntry: StoredPlaylistCover? = null
                var updatedMap: Map<String, StoredPlaylistCover> = emptyMap()
                try {
                    userPreferencesRepository.updatePlaylistCoversJson { raw ->
                        val current = LinkedHashMap(PlaylistCoverCodec.decodeMap(raw))
                        replacedEntry = current[normKey]
                        current[normKey] = StoredPlaylistCover(
                            type = StoredPlaylistCover.TYPE_IMAGE,
                            imageFileName = newFileName,
                        )
                        updatedMap = current
                        PlaylistCoverCodec.encodeMap(current)
                    }
                } catch (t: Throwable) {
                    runCatching { File(coversDir, newFileName).delete() }
                    throw t
                }
                deleteReplacedImageIfUnused(
                    replaced = replacedEntry,
                    remaining = updatedMap,
                    preserveFileName = newFileName,
                )
            }
        }
    }

    suspend fun setIconCover(
        playlistRelativePath: String,
        iconKey: String,
        colorKey: String,
    ): Result<Unit> = runCatching {
        val normKey = PlaylistCoverCodec.normalizeKey(playlistRelativePath)
        val cleanIconKey = iconKey.trim()
        val cleanColorKey = colorKey.trim()
        require(normKey.isNotBlank()) { "Invalid playlist path" }
        require(cleanIconKey.isNotBlank() && cleanColorKey.isNotBlank()) { "Invalid icon selection" }

        withContext(Dispatchers.IO) {
            storeMutex.withLock {
                var replacedEntry: StoredPlaylistCover? = null
                var updatedMap: Map<String, StoredPlaylistCover> = emptyMap()
                userPreferencesRepository.updatePlaylistCoversJson { raw ->
                    val current = LinkedHashMap(PlaylistCoverCodec.decodeMap(raw))
                    replacedEntry = current[normKey]
                    current[normKey] = StoredPlaylistCover(
                        type = StoredPlaylistCover.TYPE_ICON,
                        iconKey = cleanIconKey,
                        colorKey = cleanColorKey,
                    )
                    updatedMap = current
                    PlaylistCoverCodec.encodeMap(current)
                }
                deleteReplacedImageIfUnused(
                    replaced = replacedEntry,
                    remaining = updatedMap,
                )
            }
        }
    }

    suspend fun clearCover(playlistRelativePath: String): Result<Unit> = runCatching {
        val normKey = PlaylistCoverCodec.normalizeKey(playlistRelativePath)
        if (normKey.isBlank()) return@runCatching
        withContext(Dispatchers.IO) {
            storeMutex.withLock {
                var removedEntry: StoredPlaylistCover? = null
                var updatedMap: Map<String, StoredPlaylistCover> = emptyMap()
                userPreferencesRepository.updatePlaylistCoversJson { raw ->
                    val current = PlaylistCoverCodec.decodeMap(raw)
                    val (next, removed) = PlaylistCoverCodec.removeKey(current, normKey)
                    removedEntry = removed
                    updatedMap = next
                    PlaylistCoverCodec.encodeMap(next)
                }
                deleteReplacedImageIfUnused(
                    replaced = removedEntry,
                    remaining = updatedMap,
                )
            }
        }
    }

    suspend fun onPlaylistRenamed(
        oldRelativePath: String,
        newRelativePath: String,
    ) {
        try {
            withContext(Dispatchers.IO) {
                storeMutex.withLock {
                    var replacedAtTarget: StoredPlaylistCover? = null
                    var updatedMap: Map<String, StoredPlaylistCover> = emptyMap()
                    userPreferencesRepository.updatePlaylistCoversJson { raw ->
                        val current = PlaylistCoverCodec.decodeMap(raw)
                        val oldKey = PlaylistCoverCodec.normalizeKey(oldRelativePath)
                        val newKey = PlaylistCoverCodec.normalizeKey(newRelativePath)
                        if (oldKey.isNotBlank() && newKey.isNotBlank() && oldKey != newKey && current.containsKey(oldKey)) {
                            replacedAtTarget = current[newKey]
                        }
                        val migrated = PlaylistCoverCodec.migrateKey(
                            entries = current,
                            oldRelativePath = oldRelativePath,
                            newRelativePath = newRelativePath,
                        )
                        updatedMap = migrated
                        PlaylistCoverCodec.encodeMap(migrated)
                    }
                    deleteReplacedImageIfUnused(
                        replaced = replacedAtTarget,
                        remaining = updatedMap,
                    )
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
        }
    }

    suspend fun onPlaylistDeleted(relativePath: String) {
        try {
            withContext(Dispatchers.IO) {
                storeMutex.withLock {
                    var removedEntry: StoredPlaylistCover? = null
                    var updatedMap: Map<String, StoredPlaylistCover> = emptyMap()
                    userPreferencesRepository.updatePlaylistCoversJson { raw ->
                        val current = PlaylistCoverCodec.decodeMap(raw)
                        val (next, removed) = PlaylistCoverCodec.removeKey(current, relativePath)
                        removedEntry = removed
                        updatedMap = next
                        PlaylistCoverCodec.encodeMap(next)
                    }
                    deleteReplacedImageIfUnused(
                        replaced = removedEntry,
                        remaining = updatedMap,
                    )
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
        }
    }

    suspend fun pruneOrphanedCovers(validRelativePaths: Set<String>) {
        val validKeys = validRelativePaths
            .mapTo(HashSet(validRelativePaths.size)) { PlaylistCoverCodec.normalizeKey(it) }
        try {
            withContext(Dispatchers.IO) {
                storeMutex.withLock {
                    var updatedMap: Map<String, StoredPlaylistCover> = emptyMap()
                    val removedEntries = ArrayList<StoredPlaylistCover>()
                    userPreferencesRepository.updatePlaylistCoversJson { raw ->
                        val current = PlaylistCoverCodec.decodeMap(raw)
                        if (current.isEmpty()) return@updatePlaylistCoversJson raw
                        val kept = LinkedHashMap<String, StoredPlaylistCover>(current.size)
                        for ((key, value) in current) {
                            if (key in validKeys) {
                                kept[key] = value
                            } else {
                                removedEntries.add(value)
                            }
                        }
                        updatedMap = kept
                        PlaylistCoverCodec.encodeMap(kept)
                    }
                    for (removed in removedEntries) {
                        deleteReplacedImageIfUnused(
                            replaced = removed,
                            remaining = updatedMap,
                        )
                    }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
        }
    }

    private fun writeSquaredCoverImage(
        sourceUri: Uri,
        targetFileName: String,
    ) {
        if (!coversDir.exists() && !coversDir.mkdirs()) {
            throw IOException("Unable to create playlist covers directory")
        }
        val source = ImageDecoder.createSource(context.contentResolver, sourceUri)
        var decoded: Bitmap? = null
        var cropped: Bitmap? = null
        val tempFile = File(coversDir, "$targetFileName.tmp")
        val targetFile = File(coversDir, targetFileName)

        try {
            decoded = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val spec = PlaylistCoverCodec.computeSquareCropAndTargetSize(
                    srcWidth = info.size.width,
                    srcHeight = info.size.height,
                    maxEdgePx = PlaylistCoverCodec.DEFAULT_MAX_COVER_EDGE_PX,
                )
                decoder.setTargetSize(spec.decodedWidth, spec.decodedHeight)
            }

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
                    throw IOException("Failed to encode playlist cover image")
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
        } catch (t: Throwable) {
            runCatching { tempFile.delete() }
            runCatching { targetFile.delete() }
            throw t
        } finally {
            cropped?.let { if (!it.isRecycled) it.recycle() }
            decoded?.let { if (!it.isRecycled) it.recycle() }
        }
    }

    private fun deleteReplacedImageIfUnused(
        replaced: StoredPlaylistCover?,
        remaining: Map<String, StoredPlaylistCover>,
        preserveFileName: String? = null,
    ) {
        if (replaced?.type != StoredPlaylistCover.TYPE_IMAGE) return
        val fileName = replaced.imageFileName ?: return
        if (fileName == preserveFileName || !PlaylistCoverCodec.isSafeFileName(fileName)) return
        val stillReferenced = remaining.values.any {
            it.type == StoredPlaylistCover.TYPE_IMAGE && it.imageFileName == fileName
        }
        if (!stillReferenced) {
            runCatching {
                File(coversDir, fileName).delete()
            }
        }
    }

    private companion object {
        const val COVERS_DIR_NAME = "playlist_covers"
        const val JPEG_QUALITY = 88
    }
}
