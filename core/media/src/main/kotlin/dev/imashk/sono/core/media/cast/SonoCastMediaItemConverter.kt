package dev.imashk.sono.core.media.cast

import android.net.Uri
import android.util.Log
import androidx.annotation.OptIn
import androidx.core.net.toUri
import androidx.media3.cast.DefaultMediaItemConverter
import androidx.media3.cast.MediaItemConverter
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.util.UnstableApi
import com.google.android.gms.cast.MediaInfo
import com.google.android.gms.cast.MediaMetadata as CastMediaMetadata
import com.google.android.gms.cast.MediaQueueItem
import com.google.android.gms.common.images.WebImage
import dev.imashk.sono.core.media.MediaItemMapper
import dev.imashk.sono.core.model.Track

/**
 * Converts between Sono's [MediaItem]s (which may carry `content://` and `sono://art/` URIs)
 * and Google Cast [MediaQueueItem]s pointing at the temporary LAN HTTP server.
 *
 * Metadata strings are truncated via [CastQueueBuilder.truncateMetadataField] and no
 * oversized `customData` payloads are attached so `QUEUE_LOAD` stays well under Cast's
 * 64 KB WebSocket limit.
 */
@OptIn(UnstableApi::class)
class SonoCastMediaItemConverter(
    private val endpointProvider: () -> CastServerEndpoint?,
    private val trackLookup: (Long) -> Track?,
    private val folderArtLookup: (String) -> String? = { null },
) : MediaItemConverter {

    private val fallback = DefaultMediaItemConverter()

    override fun toMediaQueueItem(mediaItem: MediaItem): MediaQueueItem {
        val localConfig = mediaItem.localConfiguration
        val rawUri = localConfig?.uri
        val trackId = mediaItem.mediaId.toLongOrNull()
        val track = trackId?.let(trackLookup)
        val endpoint = endpointProvider()

        val contentUrl: String
        val mimeType: String
        if (rawUri != null && isHttpScheme(rawUri)) {
            contentUrl = rawUri.toString()
            mimeType = CastMimeTypes.resolveAudioMimeType(
                fileExtension = track?.fileExtension ?: rawUri.lastPathSegment?.substringAfterLast('.', ""),
                reportedMimeType = localConfig.mimeType,
            )
        } else if (endpoint != null && trackId != null) {
            mimeType = CastMimeTypes.resolveAudioMimeType(
                fileExtension = track?.fileExtension,
                reportedMimeType = localConfig?.mimeType,
            )
            contentUrl = endpoint.mediaUrl(
                trackId = trackId,
                fileExtension = track?.fileExtension,
                mimeType = mimeType,
            )
        } else {
            Log.w(TAG, "Cannot map non-HTTP MediaItem without active Cast server endpoint: mediaId=${mediaItem.mediaId}")
            return fallback.toMediaQueueItem(mediaItem)
        }

        val mediaMeta = mediaItem.mediaMetadata
        val title = CastQueueBuilder.truncateMetadataField(mediaMeta.title?.toString() ?: track?.title)
        val artist = CastQueueBuilder.truncateMetadataField(mediaMeta.artist?.toString() ?: track?.artistsDisplay)
        val album = CastQueueBuilder.truncateMetadataField(mediaMeta.albumTitle?.toString() ?: track?.albumTitle)

        val castMetadata = CastMediaMetadata(CastMediaMetadata.MEDIA_TYPE_MUSIC_TRACK).apply {
            title?.let { putString(CastMediaMetadata.KEY_TITLE, it) }
            artist?.let { putString(CastMediaMetadata.KEY_ARTIST, it) }
            album?.let { putString(CastMediaMetadata.KEY_ALBUM_TITLE, it) }
            (mediaMeta.trackNumber ?: track?.trackNumber)?.takeIf { it > 0 }?.let {
                putInt(CastMediaMetadata.KEY_TRACK_NUMBER, it)
            }
            (mediaMeta.discNumber ?: track?.discNumber)?.takeIf { it > 0 }?.let {
                putInt(CastMediaMetadata.KEY_DISC_NUMBER, it)
            }

            val artworkUrl = resolveCastArtworkUrl(
                existingArtworkUri = mediaMeta.artworkUri,
                trackId = trackId,
                track = track,
                endpoint = endpoint,
            )
            if (artworkUrl != null) {
                addImage(WebImage(artworkUrl.toUri()))
            }
        }

        val durationMs = mediaMeta.durationMs?.takeIf { it > 0L }
            ?: track?.durationMs?.takeIf { it > 0L }
            ?: 0L

        val mediaInfo = MediaInfo.Builder(contentUrl)
            .setStreamType(MediaInfo.STREAM_TYPE_BUFFERED)
            .setContentType(mimeType)
            .setMetadata(castMetadata)
            .apply {
                if (durationMs > 0L) {
                    setStreamDuration(durationMs)
                }
                if (trackId != null) {
                    setEntity(trackId.toString())
                }
            }
            .build()

        return MediaQueueItem.Builder(mediaInfo)
            .setAutoplay(true)
            .build()
    }

    override fun toMediaItem(mediaQueueItem: MediaQueueItem): MediaItem {
        val mediaInfo = mediaQueueItem.media ?: return fallback.toMediaItem(mediaQueueItem)
        val castMeta = mediaInfo.metadata
        val contentId = mediaInfo.contentId

        val entityTrackId = mediaInfo.entity?.toLongOrNull()
        val parsedTrackId = entityTrackId ?: parseTrackIdFromUrl(contentId)
        val mediaId = parsedTrackId?.toString() ?: contentId
        val track = parsedTrackId?.let(trackLookup)

        val artworkUri: Uri? = when {
            track != null -> {
                val folderArt = folderArtLookup(track.folderPath)
                MediaItemMapper.artworkUriString(track, folderArt)?.toUri()
            }
            parsedTrackId != null && castMeta?.images?.isNotEmpty() == true -> {
                "sono://art/$parsedTrackId".toUri()
            }
            else -> castMeta?.images?.firstOrNull()?.url
        }

        val title = castMeta?.getString(CastMediaMetadata.KEY_TITLE) ?: track?.title
        val artist = castMeta?.getString(CastMediaMetadata.KEY_ARTIST) ?: track?.artistsDisplay
        val album = castMeta?.getString(CastMediaMetadata.KEY_ALBUM_TITLE) ?: track?.albumTitle
        val durationMs = mediaInfo.streamDuration.takeIf { it > 0L } ?: track?.durationMs?.takeIf { it > 0L }

        val metadata = MediaMetadata.Builder()
            .setTitle(title)
            .setArtist(artist)
            .setAlbumTitle(album)
            .setDurationMs(durationMs)
            .setIsPlayable(true)
            .setIsBrowsable(false)
            .setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC)
            .apply {
                if (artworkUri != null) {
                    setArtworkUri(artworkUri)
                }
            }
            .build()

        return MediaItem.Builder()
            .setMediaId(mediaId)
            .setUri(contentId.toUri())
            .apply {
                mediaInfo.contentType?.takeIf { it.isNotBlank() }?.let(::setMimeType)
            }
            .setMediaMetadata(metadata)
            .build()
    }

    private fun resolveCastArtworkUrl(
        existingArtworkUri: Uri?,
        trackId: Long?,
        track: Track?,
        endpoint: CastServerEndpoint?,
    ): String? {
        if (existingArtworkUri != null && isHttpScheme(existingArtworkUri)) {
            return existingArtworkUri.toString()
        }
        if (endpoint == null || trackId == null) return null

        val hasArtFromExistingUri = existingArtworkUri?.scheme == "sono" && existingArtworkUri.host == "art"
        val hasArtFromTrack = track != null && (track.hasEmbeddedArt || !folderArtLookup(track.folderPath).isNullOrBlank())
        if (!hasArtFromExistingUri && !hasArtFromTrack) return null

        val revision = track?.lastModified?.takeIf { it > 0L }
            ?: existingArtworkUri?.getQueryParameter("rev")?.toLongOrNull()?.takeIf { it > 0L }
        return endpoint.artworkUrl(trackId = trackId, revision = revision)
    }

    private fun isHttpScheme(uri: Uri): Boolean {
        val scheme = uri.scheme?.lowercase()
        return scheme == "http" || scheme == "https"
    }

    private fun parseTrackIdFromUrl(url: String): Long? {
        val path = url.substringBefore('?').substringBefore('#')
        val markerIndex = path.indexOf("/media/")
        if (markerIndex < 0) return null
        val afterMarker = path.substring(markerIndex + "/media/".length)
        // Expected: <token>/<trackId>[.<ext>]
        val slashIndex = afterMarker.indexOf('/')
        if (slashIndex < 0) return null
        val filePart = afterMarker.substring(slashIndex + 1)
        val idPart = filePart.substringBefore('.')
        return idPart.toLongOrNull()
    }

    private companion object {
        const val TAG = "SonoCastConverter"
    }
}
