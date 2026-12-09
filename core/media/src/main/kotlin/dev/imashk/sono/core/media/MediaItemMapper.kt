package dev.imashk.sono.core.media

import android.net.Uri
import androidx.core.net.toUri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import dev.imashk.sono.core.model.Track

object MediaItemMapper {

    const val ROOT_ID = "sono_root"
    const val SONGS_ID = "sono_songs"
    const val ALBUMS_ID = "sono_albums"
    const val ARTISTS_ID = "sono_artists"
    const val PLAYLISTS_ID = "sono_playlists"

    const val ALBUM_PREFIX = "album::"
    const val ARTIST_PREFIX = "artist::"
    const val PLAYLIST_PREFIX = "playlist::"

    private const val ART_URI_PREFIX = "sono://art/"

    fun artworkUriString(
        track: Track,
        folderArtUri: String?,
    ): String? {
        val hasArt = track.hasEmbeddedArt || !folderArtUri.isNullOrBlank()
        return if (hasArt) "$ART_URI_PREFIX${track.id}" else null
    }

    fun buildTrackMetadata(
        track: Track,
        artworkUri: Uri? = null,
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
        }
        .build()

    fun toMediaItem(
        track: Track,
        folderArtUri: String?,
    ): MediaItem {
        val artworkUri = artworkUriString(track, folderArtUri)?.toUri()
        val metadata = buildTrackMetadata(track, artworkUri)

        return MediaItem.Builder()
            .setMediaId(track.id.toString())
            .setUri(track.documentUri.toUri())
            .setMediaMetadata(metadata)
            .build()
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
