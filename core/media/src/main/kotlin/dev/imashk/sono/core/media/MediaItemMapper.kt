package dev.imashk.sono.core.media

import android.net.Uri
import android.os.Bundle
import androidx.core.net.toUri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import dev.imashk.sono.core.model.PlaybackQueueSource
import dev.imashk.sono.core.model.PlaybackQueueSourceType
import dev.imashk.sono.core.model.Track

object MediaItemMapper {

    const val ROOT_ID = "sono_root"
    const val RECENT_ID = "sono_recent"
    const val SONGS_ID = "sono_songs"
    const val ALBUMS_ID = "sono_albums"
    const val ARTISTS_ID = "sono_artists"
    const val PLAYLISTS_ID = "sono_playlists"

    const val ALBUM_PREFIX = "album::"
    const val ARTIST_PREFIX = "artist::"
    const val PLAYLIST_PREFIX = "playlist::"

    const val EXTRA_PLAYLIST_ID = "dev.imashk.sono.extra.PLAYLIST_ID"
    const val EXTRA_PLAYLIST_NAME = "dev.imashk.sono.extra.PLAYLIST_NAME"
    const val EXTRA_QUEUE_SOURCE_TYPE = "dev.imashk.sono.extra.QUEUE_SOURCE_TYPE"
    const val EXTRA_QUEUE_SOURCE_NAME = "dev.imashk.sono.extra.QUEUE_SOURCE_NAME"

    private const val ART_URI_PREFIX = "sono://art/"

    fun artworkUriString(
        track: Track,
        folderArtUri: String?,
    ): String? {
        val hasArt = track.hasEmbeddedArt || !folderArtUri.isNullOrBlank()
        return if (hasArt) "$ART_URI_PREFIX${track.id}?rev=${track.lastModified}" else null
    }

    fun buildTrackMetadata(
        track: Track,
        artworkUri: Uri? = null,
        playlistId: Long? = null,
        playlistName: String? = null,
        queueSource: PlaybackQueueSource? = null,
    ): MediaMetadata = MediaMetadata.Builder()
        .setTitle(track.title)
        .setArtist(track.artistsDisplay)
        .setAlbumTitle(track.albumTitle)
        .setAlbumArtist(track.albumArtist)
        .setTrackNumber(track.trackNumber.takeIf { it > 0 })
        .setDiscNumber(track.discNumber.takeIf { it > 0 })
        .setReleaseYear(track.releaseYear.takeIf { it > 0 })
        .setDurationMs(track.durationMs.takeIf { it > 0L })
        .setIsPlayable(true)
        .setIsBrowsable(false)
        .setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC)
        .apply {
            if (artworkUri != null) {
                setArtworkUri(artworkUri)
            }
            val cleanSourceName = queueSource?.name?.trim()?.takeIf { it.isNotEmpty() }
            if (playlistId != null || !playlistName.isNullOrBlank() || (queueSource != null && cleanSourceName != null)) {
                val extras = Bundle().apply {
                    if (playlistId != null && playlistId > 0L) {
                        putLong(EXTRA_PLAYLIST_ID, playlistId)
                    }
                    if (!playlistName.isNullOrBlank()) {
                        putString(EXTRA_PLAYLIST_NAME, playlistName.trim())
                    }
                    if (queueSource != null && cleanSourceName != null) {
                        putString(EXTRA_QUEUE_SOURCE_TYPE, queueSource.type.name)
                        putString(EXTRA_QUEUE_SOURCE_NAME, cleanSourceName)
                    }
                }
                setExtras(extras)
            }
        }
        .build()

    fun toMediaItem(
        track: Track,
        folderArtUri: String?,
        playlistId: Long? = null,
        playlistName: String? = null,
        queueSource: PlaybackQueueSource? = null,
    ): MediaItem {
        val artworkUri = artworkUriString(track, folderArtUri)?.toUri()
        val metadata = buildTrackMetadata(
            track = track,
            artworkUri = artworkUri,
            playlistId = playlistId,
            playlistName = playlistName,
            queueSource = queueSource,
        )

        return MediaItem.Builder()
            .setMediaId(track.id.toString())
            .setUri(track.documentUri.toUri())
            .setMediaMetadata(metadata)
            .build()
    }

    fun queueSourceFrom(mediaItem: MediaItem?): PlaybackQueueSource? {
        val extras = mediaItem?.mediaMetadata?.extras ?: return null
        return resolveQueueSource(
            typeRaw = extras.getString(EXTRA_QUEUE_SOURCE_TYPE),
            nameRaw = extras.getString(EXTRA_QUEUE_SOURCE_NAME),
            fallbackPlaylistName = playlistNameFrom(mediaItem),
        )
    }

    internal fun resolveQueueSource(
        typeRaw: String?,
        nameRaw: String?,
        fallbackPlaylistName: String?,
    ): PlaybackQueueSource? {
        val name = nameRaw?.trim()?.takeIf { it.isNotEmpty() }
        val type = typeRaw?.let { raw ->
            PlaybackQueueSourceType.entries.find { it.name == raw }
        }
        if (type != null && name != null) {
            return PlaybackQueueSource(type = type, name = name)
        }
        val playlistName = fallbackPlaylistName?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        return PlaybackQueueSource(type = PlaybackQueueSourceType.PLAYLIST, name = playlistName)
    }

    fun playlistIdFrom(mediaItem: MediaItem?): Long? {
        val extras = mediaItem?.mediaMetadata?.extras ?: return null
        if (!extras.containsKey(EXTRA_PLAYLIST_ID)) return null
        return extras.getLong(EXTRA_PLAYLIST_ID).takeIf { it > 0L }
    }

    fun playlistNameFrom(mediaItem: MediaItem?): String? {
        val extras = mediaItem?.mediaMetadata?.extras ?: return null
        return extras.getString(EXTRA_PLAYLIST_NAME)?.trim()?.takeIf { it.isNotEmpty() }
    }

    fun browsableFolderItem(
        mediaId: String,
        title: String,
        mediaType: Int = MediaMetadata.MEDIA_TYPE_FOLDER_MIXED,
        subtitle: String? = null,
        artworkUri: Uri? = null,
    ): MediaItem {
        val metadata = MediaMetadata.Builder()
            .setTitle(title)
            .setIsBrowsable(true)
            .setIsPlayable(false)
            .setMediaType(mediaType)
            .apply {
                if (!subtitle.isNullOrBlank()) {
                    setSubtitle(subtitle)
                    setArtist(subtitle)
                }
                if (artworkUri != null) {
                    setArtworkUri(artworkUri)
                }
            }
            .build()

        return MediaItem.Builder()
            .setMediaId(mediaId)
            .setMediaMetadata(metadata)
            .build()
    }
}
