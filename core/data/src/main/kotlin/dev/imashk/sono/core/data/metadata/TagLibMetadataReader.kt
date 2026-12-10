package dev.imashk.sono.core.data.metadata

import android.content.Context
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
import java.text.Normalizer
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
            context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                val audioProps: AudioProperties? = pfd.dup().use { duped ->
                    TagLib.getAudioProperties(duped.detachFd(), AudioPropertiesReadStyle.Average)
                }
                val metadata: Metadata? = pfd.dup().use { duped ->
                    TagLib.getMetadata(duped.detachFd(), readPictures = true)
                }

                TagMetadataMapper.toTrackUpsertPayload(
                    file = file,
                    existingTrackId = existingTrackId,
                    audioProperties = audioProps,
                    metadata = metadata,
                )
            }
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
}

internal object TagMetadataMapper {

    fun toTrackUpsertPayload(
        file: ScannedAudioFile,
        existingTrackId: Long,
        audioProperties: AudioProperties?,
        metadata: Metadata?,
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

        val albumGroupingArtist = (primaryAlbumArtist ?: artists.first()).lowercase()
        val albumKey = "${albumTitle.lowercase()}::$albumGroupingArtist"

        val trackNumber = parseLeadingInt(firstValue(props, "TRACKNUMBER", "TRACK")) ?: 0
        val discNumber = parseLeadingInt(firstValue(props, "DISCNUMBER", "DISC")) ?: 1
        val releaseYear = parseYear(firstValue(props, "DATE", "YEAR", "ORIGINALDATE")) ?: 0
        val durationMs = (audioProperties?.length ?: 0).coerceAtLeast(0).toLong()
        val bitrateKbps = (audioProperties?.bitrate ?: 0).coerceAtLeast(0)
        val sampleRateHz = (audioProperties?.sampleRate ?: 0).coerceAtLeast(0)
        val hasEmbeddedArt = metadata?.pictures?.isNotEmpty() == true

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

    fun normalizePropertyKeys(propertyMap: PropertyMap?): Map<String, List<String>> {
        if (propertyMap == null || propertyMap.isEmpty()) return emptyMap()
        val normalized = HashMap<String, MutableList<String>>(propertyMap.size)
        for ((key, values) in propertyMap) {
            val upperKey = key.uppercase()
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
