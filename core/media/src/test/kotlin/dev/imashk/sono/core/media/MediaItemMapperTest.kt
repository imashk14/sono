package dev.imashk.sono.core.media

import androidx.media3.common.MediaMetadata
import dev.imashk.sono.core.model.PlaybackQueueSource
import dev.imashk.sono.core.model.PlaybackQueueSourceType
import dev.imashk.sono.core.model.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MediaItemMapperTest {

    private fun sampleTrack(
        id: Long = 17L,
        hasEmbeddedArt: Boolean = true,
    ): Track = Track(
        id = id,
        relativePath = "Electronic/Nova Lines - Midnight Signal.flac",
        folderPath = "Electronic",
        documentUri = "content://com.android.externalstorage.documents/tree/primary%3AMusic/document/17",
        title = "Midnight Signal",
        albumTitle = "Orbital",
        albumArtist = "Nova Lines",
        albumKey = "orbital::nova lines",
        artistsDisplay = "Nova Lines, Marin Vale",
        trackNumber = 3,
        discNumber = 1,
        releaseYear = 2025,
        durationMs = 222_000L,
        hasEmbeddedArt = hasEmbeddedArt,
        lastModified = 1_700_000_000L,
        fileSize = 24_000_000L,
    )

    @Test
    fun `buildTrackMetadata maps track fields and omits zero optional values`() {
        val track = sampleTrack()
        val metadata = MediaItemMapper.buildTrackMetadata(track = track, artworkUri = null)

        assertEquals("Midnight Signal", metadata.title.toString())
        assertEquals("Nova Lines, Marin Vale", metadata.artist.toString())
        assertEquals("Orbital", metadata.albumTitle.toString())
        assertEquals("Nova Lines", metadata.albumArtist.toString())
        assertEquals(3, metadata.trackNumber)
        assertEquals(1, metadata.discNumber)
        assertEquals(2025, metadata.releaseYear)
        assertEquals(222_000L, metadata.durationMs)
        assertEquals(true, metadata.isPlayable)
        assertEquals(false, metadata.isBrowsable)
        assertEquals(MediaMetadata.MEDIA_TYPE_MUSIC, metadata.mediaType)

        val unknownTrack = sampleTrack().copy(
            trackNumber = 0,
            discNumber = 0,
            releaseYear = 0,
            durationMs = 0L,
        )
        val unknownMetadata = MediaItemMapper.buildTrackMetadata(track = unknownTrack)
        assertNull(unknownMetadata.trackNumber)
        assertNull(unknownMetadata.discNumber)
        assertNull(unknownMetadata.releaseYear)
        assertNull(unknownMetadata.durationMs)
    }

    @Test
    fun `artworkUriString resolves sono art uri with revision only when embedded or folder art exists`() {
        val withEmbedded = sampleTrack(id = 5L, hasEmbeddedArt = true).copy(lastModified = 12345L)
        val withoutEmbedded = sampleTrack(id = 8L, hasEmbeddedArt = false).copy(lastModified = 67890L)

        assertEquals("sono://art/5?rev=12345", MediaItemMapper.artworkUriString(withEmbedded, null))
        assertEquals(
            "sono://art/8?rev=67890",
            MediaItemMapper.artworkUriString(withoutEmbedded, "content://folder/cover.jpg"),
        )
        assertNull(MediaItemMapper.artworkUriString(withoutEmbedded, null))
        assertNull(MediaItemMapper.artworkUriString(withoutEmbedded, "  "))
    }

    @Test
    fun `browsableFolderItem marks folder as non-playable and browsable with optional subtitle`() {
        val folder = MediaItemMapper.browsableFolderItem(
            mediaId = MediaItemMapper.ALBUMS_ID,
            title = "Albums",
            mediaType = MediaMetadata.MEDIA_TYPE_FOLDER_ALBUMS,
            subtitle = "3 albums",
        )

        assertEquals(MediaItemMapper.ALBUMS_ID, folder.mediaId)
        assertEquals("Albums", folder.mediaMetadata.title.toString())
        assertEquals("3 albums", folder.mediaMetadata.subtitle.toString())
        assertEquals(true, folder.mediaMetadata.isBrowsable)
        assertEquals(false, folder.mediaMetadata.isPlayable)
        assertEquals(MediaMetadata.MEDIA_TYPE_FOLDER_ALBUMS, folder.mediaMetadata.mediaType)
    }

    @Test
    fun `resolveQueueSource round-trips all source types and falls back to playlistName`() {
        for (type in PlaybackQueueSourceType.entries) {
            val expected = PlaybackQueueSource(type = type, name = "Source ${type.name}")
            assertEquals(
                expected,
                MediaItemMapper.resolveQueueSource(
                    typeRaw = type.name,
                    nameRaw = "  Source ${type.name}  ",
                    fallbackPlaylistName = null,
                ),
            )
        }

        assertEquals(
            PlaybackQueueSource(PlaybackQueueSourceType.PLAYLIST, "Anime/J-pop"),
            MediaItemMapper.resolveQueueSource(
                typeRaw = null,
                nameRaw = null,
                fallbackPlaylistName = "  Anime/J-pop  ",
            ),
        )

        assertNull(MediaItemMapper.resolveQueueSource(null, null, null))
        assertNull(MediaItemMapper.resolveQueueSource("UNKNOWN_TYPE", "Name", null))
        assertNull(MediaItemMapper.resolveQueueSource("ALBUM", "   ", null))
        assertNull(MediaItemMapper.queueSourceFrom(null))
    }
}
