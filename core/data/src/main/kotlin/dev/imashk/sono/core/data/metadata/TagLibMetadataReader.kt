package dev.imashk.sono.core.data.metadata

import android.content.Context
import android.provider.DocumentsContract
import androidx.core.net.toUri
import com.kyant.taglib.AudioProperties
import com.kyant.taglib.AudioPropertiesReadStyle
import com.kyant.taglib.Metadata
import com.kyant.taglib.PropertyMap
import com.kyant.taglib.TagLib
import dagger.hilt.android.qualifiers.ApplicationContext
import dev.imashk.sono.core.data.saf.ScannedAudioFile
import dev.imashk.sono.core.database.dao.TrackUpsertPayload
import dev.imashk.sono.core.database.entity.TrackEntity
import dev.imashk.sono.core.model.Track
import dev.imashk.sono.core.model.TrackFileDetails
import dev.imashk.sono.core.model.TrackMetadataEdit
import java.io.IOException
import java.text.Normalizer
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class TagLibMetadataReader @Inject constructor(
    @param:ApplicationContext private val context: Context,
) {
    fun read(
        file: ScannedAudioFile,
        existingTrackId: Long = 0L,
    ): TrackUpsertPayload? {
        return try {
            val uri = file.documentUri.toUri()
            val resolver = context.contentResolver
            val audioProps: AudioProperties? = resolver.openFileDescriptor(uri, "r")?.use { pfd ->
                TagLib.getAudioProperties(pfd.detachFd(), AudioPropertiesReadStyle.Average)
            }
            val metadata: Metadata? = resolver.openFileDescriptor(uri, "r")?.use { pfd ->
                TagLib.getMetadata(pfd.detachFd(), readPictures = false)
            }
            if (audioProps == null && metadata == null) {
                return null
            }
            val hasEmbeddedArt = resolver.openFileDescriptor(uri, "r")?.use { pfd ->
                TagLib.getFrontCover(pfd.detachFd())?.data?.isNotEmpty() == true
            } ?: false

            TagMetadataMapper.toTrackUpsertPayload(
                file = file,
                existingTrackId = existingTrackId,
                audioProperties = audioProps,
                metadata = metadata,
                hasEmbeddedArtOverride = hasEmbeddedArt,
            )
        } catch (_: Exception) {
            // Skip unreadable or in-progress Syncthing files; they will be retried on the next scan.
            null
        }
    }

    fun readEmbeddedLyrics(documentUri: String): String? = try {
        context.contentResolver.openFileDescriptor(documentUri.toUri(), "r")?.use { pfd ->
            val metadata = TagLib.getMetadata(pfd.detachFd(), readPictures = false) ?: return@use null
            val props = TagMetadataMapper.normalizePropertyKeys(metadata.propertyMap)
            props["LYRICS"]?.firstOrNull()
                ?: props["UNSYNCEDLYRICS"]?.firstOrNull()
                ?: props["USLT"]?.firstOrNull()
        }
    } catch (_: Exception) {
        null
    }

    fun readAudioProperties(documentUri: String): AudioProperties? = try {
        context.contentResolver.openFileDescriptor(documentUri.toUri(), "r")?.use { pfd ->
            TagLib.getAudioProperties(pfd.detachFd(), AudioPropertiesReadStyle.Average)
        }
    } catch (_: Exception) {
        null
    }

    fun readTrackFileDetails(track: Track): TrackFileDetails {
        return try {
            val uri = track.documentUri.toUri()
            val resolver = context.contentResolver
            val audioProps: AudioProperties? = resolver.openFileDescriptor(uri, "r")?.use { pfd ->
                TagLib.getAudioProperties(pfd.detachFd(), AudioPropertiesReadStyle.Average)
            }
            val metadata: Metadata? = resolver.openFileDescriptor(uri, "r")?.use { pfd ->
                TagLib.getMetadata(pfd.detachFd(), readPictures = false)
            }
            TagMetadataMapper.toTrackFileDetails(
                track = track,
                audioProperties = audioProps,
                metadata = metadata,
            )
        } catch (_: Exception) {
            TagMetadataMapper.toTrackFileDetails(
                track = track,
                audioProperties = null,
                metadata = null,
            )
        }
    }

    fun writeTrackMetadata(
        track: Track,
        edit: TrackMetadataEdit,
    ): Result<TrackUpsertPayload> = runCatching {
        val uri = track.documentUri.toUri()
        val resolver = context.contentResolver

        val existingPropertyMap = resolver.openFileDescriptor(uri, "r")?.use { pfd ->
            TagLib.getMetadata(pfd.detachFd(), readPictures = false)?.propertyMap
        } ?: throw IOException("Unable to read existing metadata from audio file")

        val updatedMap = TagMetadataMapper.applyMetadataEdit(
            existing = existingPropertyMap,
            edit = edit,
        )

        val pfd = try {
            resolver.openFileDescriptor(uri, "rw")
        } catch (e: SecurityException) {
            throw IOException(
                "Unable to open file for writing. Make sure your Music folder has write access.",
                e,
            )
        } ?: throw IOException(
            "Unable to open file for writing. Make sure your Music folder has write access.",
        )

        pfd.use { descriptor ->
            val saved = TagLib.savePropertyMap(descriptor.detachFd(), updatedMap)
            if (!saved) {
                throw IOException("Failed to save metadata to audio file")
            }
        }

        val fallbackName = track.relativePath.substringAfterLast('/', track.relativePath)
        var displayName = fallbackName
        var lastModified = System.currentTimeMillis()
        var fileSize = track.fileSize
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED,
            DocumentsContract.Document.COLUMN_SIZE,
        )
        runCatching {
            resolver.query(uri, projection, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                    val modifiedIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)
                    val sizeIdx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
                    if (nameIdx >= 0 && !cursor.isNull(nameIdx)) {
                        displayName = cursor.getString(nameIdx) ?: fallbackName
                    }
                    if (modifiedIdx >= 0 && !cursor.isNull(modifiedIdx)) {
                        lastModified = cursor.getLong(modifiedIdx)
                    }
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                        fileSize = cursor.getLong(sizeIdx)
                    }
                }
            }
        }

        val scannedFile = ScannedAudioFile(
            relativePath = track.relativePath,
            folderPath = track.folderPath,
            documentUri = track.documentUri,
            displayName = displayName,
            lastModified = lastModified,
            fileSize = fileSize,
        )
        read(file = scannedFile, existingTrackId = track.id)
            ?: throw IOException("Unable to re-read updated audio file")
    }
}

internal object TagMetadataMapper {

    fun toTrackUpsertPayload(
        file: ScannedAudioFile,
        existingTrackId: Long,
        audioProperties: AudioProperties?,
        metadata: Metadata?,
        hasEmbeddedArtOverride: Boolean? = null,
    ): TrackUpsertPayload {
        val props = normalizePropertyKeys(metadata?.propertyMap)
        val fallbackTitle = file.displayName.substringBeforeLast('.', file.displayName)

        val title = firstValue(props, "TITLE") ?: fallbackTitle
        val albumTitle = firstValue(props, "ALBUM") ?: "Unknown Album"
        val rawArtists = values(props, "ARTIST")
        val rawAlbumArtists = values(props, "ALBUMARTIST", "ALBUM ARTIST")
        val genres = values(props, "GENRE")

        val artists = if (rawArtists.isNotEmpty()) rawArtists else listOf("Unknown Artist")
        val primaryAlbumArtist = rawAlbumArtists.firstOrNull()
        val artistsDisplay = artists.joinToString(", ")

        val albumGroupingArtist = (primaryAlbumArtist ?: artists.first()).lowercase(Locale.ROOT)
        val albumKey = "${albumTitle.lowercase(Locale.ROOT)}::$albumGroupingArtist"

        val trackNumber = parseLeadingInt(firstValue(props, "TRACKNUMBER", "TRACK")) ?: 0
        val discNumber = parseLeadingInt(firstValue(props, "DISCNUMBER", "DISC")) ?: 1
        val releaseYear = parseYear(firstValue(props, "DATE", "YEAR", "ORIGINALDATE")) ?: 0
        val durationMs = (audioProperties?.length ?: 0).coerceAtLeast(0).toLong()
        val bitrateKbps = (audioProperties?.bitrate ?: 0).coerceAtLeast(0)
        val sampleRateHz = (audioProperties?.sampleRate ?: 0).coerceAtLeast(0)
        val hasEmbeddedArt = hasEmbeddedArtOverride ?: (metadata?.pictures?.isNotEmpty() == true)

        val entity = TrackEntity(
            id = existingTrackId,
            relativePath = file.relativePath,
            documentUri = file.documentUri,
            folderPath = file.folderPath,
            lastModified = file.lastModified,
            fileSize = file.fileSize,
            title = title,
            albumTitle = albumTitle,
            albumArtist = primaryAlbumArtist,
            albumKey = albumKey,
            artistsDisplay = artistsDisplay,
            trackNumber = trackNumber,
            discNumber = discNumber,
            releaseYear = releaseYear,
            durationMs = durationMs,
            bitrateKbps = bitrateKbps,
            sampleRateHz = sampleRateHz,
            hasEmbeddedArt = hasEmbeddedArt,
        )

        return TrackUpsertPayload(
            entity = entity,
            trackArtists = rawArtists,
            albumArtists = rawAlbumArtists,
            genres = genres,
        )
    }

    fun toTrackFileDetails(
        track: Track,
        audioProperties: AudioProperties?,
        metadata: Metadata?,
    ): TrackFileDetails {
        val props = normalizePropertyKeys(metadata?.propertyMap)
        return TrackFileDetails(
            trackId = track.id,
            relativePath = track.relativePath,
            fileSizeBytes = track.fileSize,
            durationMs = (audioProperties?.length ?: 0).takeIf { it > 0 }?.toLong() ?: track.durationMs,
            formatLabel = track.fileExtension.takeIf { it.isNotEmpty() }?.uppercase(Locale.ROOT) ?: "AUDIO",
            isLossless = track.isLossless,
            bitrateKbps = (audioProperties?.bitrate ?: 0).takeIf { it > 0 } ?: track.bitrateKbps,
            sampleRateHz = (audioProperties?.sampleRate ?: 0).takeIf { it > 0 } ?: track.sampleRateHz,
            channels = (audioProperties?.channels ?: 0).coerceAtLeast(0),
            title = firstValue(props, "TITLE") ?: track.title,
            artists = values(props, "ARTIST").takeIf { it.isNotEmpty() }?.joinToString(", ")
                ?: track.artistsDisplay,
            album = firstValue(props, "ALBUM") ?: track.albumTitle,
            albumArtist = firstValue(props, "ALBUMARTIST", "ALBUM ARTIST") ?: track.albumArtist.orEmpty(),
            genres = values(props, "GENRE").takeIf { it.isNotEmpty() }?.joinToString(", ")
                ?: track.genres.joinToString(", "),
            year = firstValue(props, "DATE", "YEAR", "ORIGINALDATE")
                ?: track.releaseYear.takeIf { it > 0 }?.toString().orEmpty(),
            trackNumber = firstValue(props, "TRACKNUMBER", "TRACK")
                ?: track.trackNumber.takeIf { it > 0 }?.toString().orEmpty(),
            discNumber = firstValue(props, "DISCNUMBER", "DISC")
                ?: track.discNumber.takeIf { it > 0 }?.toString().orEmpty(),
            comment = firstValue(props, "COMMENT", "DESCRIPTION").orEmpty(),
        )
    }

    fun applyMetadataEdit(
        existing: PropertyMap?,
        edit: TrackMetadataEdit,
    ): PropertyMap {
        val result = PropertyMap()
        if (existing != null) {
            for ((key, value) in existing) {
                result[key] = value.copyOf()
            }
        }

        fun removeKeysIgnoreCase(vararg keys: String) {
            val upperTargets = keys.mapTo(HashSet()) { it.uppercase(Locale.ROOT) }
            val toRemove = result.keys.filter { it.uppercase(Locale.ROOT) in upperTargets }
            for (key in toRemove) {
                result.remove(key)
            }
        }

        fun setSingleTag(
            canonicalKey: String,
            value: String,
            vararg aliasKeys: String,
        ) {
            removeKeysIgnoreCase(canonicalKey, *aliasKeys)
            val trimmed = value.trim()
            if (trimmed.isNotEmpty()) {
                result[canonicalKey] = arrayOf(trimmed)
            }
        }

        fun setMultiTag(
            canonicalKey: String,
            rawSeparated: String,
            delimiters: CharArray,
            vararg aliasKeys: String,
        ) {
            removeKeysIgnoreCase(canonicalKey, *aliasKeys)
            val items = rawSeparated
                .split(*delimiters)
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .distinct()
            if (items.isNotEmpty()) {
                result[canonicalKey] = items.toTypedArray()
            }
        }

        setSingleTag("TITLE", edit.title)
        setMultiTag("ARTIST", edit.artists, charArrayOf(';', '\n'))
        setSingleTag("ALBUM", edit.album)
        setSingleTag("ALBUMARTIST", edit.albumArtist, "ALBUM ARTIST")
        setMultiTag("GENRE", edit.genres, charArrayOf(',', ';', '\n'))
        setSingleTag("DATE", edit.year, "YEAR", "ORIGINALDATE")
        setSingleTag("TRACKNUMBER", edit.trackNumber, "TRACK")
        setSingleTag("DISCNUMBER", edit.discNumber, "DISC")
        setSingleTag("COMMENT", edit.comment, "DESCRIPTION")

        return result
    }

    fun normalizePropertyKeys(propertyMap: PropertyMap?): Map<String, List<String>> {
        if (propertyMap == null || propertyMap.isEmpty()) return emptyMap()
        val normalized = HashMap<String, MutableList<String>>(propertyMap.size)
        for ((key, values) in propertyMap) {
            val upperKey = key.uppercase(Locale.ROOT)
            val bucket = normalized.getOrPut(upperKey) { mutableListOf() }
            for (raw in values) {
                val cleaned = raw.trim()
                if (cleaned.isNotEmpty()) {
                    val nfc = if (Normalizer.isNormalized(cleaned, Normalizer.Form.NFC)) {
                        cleaned
                    } else {
                        Normalizer.normalize(cleaned, Normalizer.Form.NFC)
                    }
                    bucket.add(nfc)
                }
            }
        }
        return normalized
    }

    private fun firstValue(props: Map<String, List<String>>, vararg keys: String): String? {
        for (key in keys) {
            val match = props[key]?.firstOrNull()
            if (!match.isNullOrBlank()) return match
        }
        return null
    }

    private fun values(props: Map<String, List<String>>, vararg keys: String): List<String> {
        for (key in keys) {
            val list = props[key]
            if (!list.isNullOrEmpty()) return list
        }
        return emptyList()
    }

    private fun parseLeadingInt(raw: String?): Int? {
        if (raw.isNullOrBlank()) return null
        val beforeSlash = raw.substringBefore('/').trim()
        return beforeSlash.toIntOrNull()
    }

    private fun parseYear(raw: String?): Int? {
        if (raw.isNullOrBlank()) return null
        val digits = Regex("""\b(\d{4})\b""").find(raw)?.groupValues?.getOrNull(1)
        return digits?.toIntOrNull()
    }
}
