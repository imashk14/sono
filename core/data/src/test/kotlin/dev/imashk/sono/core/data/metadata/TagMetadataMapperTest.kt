package dev.imashk.sono.core.data.metadata

import com.kyant.taglib.AudioProperties
import com.kyant.taglib.Metadata
import com.kyant.taglib.Picture
import com.kyant.taglib.PropertyMap
import dev.imashk.sono.core.data.saf.ScannedAudioFile
import dev.imashk.sono.core.model.Track
import dev.imashk.sono.core.model.TrackMetadataEdit
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TagMetadataMapperTest {

    @Test
    fun `maps multi-value vorbis tags and audio properties accurately`() {
        val file = ScannedAudioFile(
            relativePath = "Electronic/Nova Lines - Midnight Signal.flac",
            folderPath = "Electronic",
            documentUri = "content://tree/1",
            displayName = "Nova Lines - Midnight Signal.flac",
            lastModified = 1_700_000_000L,
            fileSize = 24_000_000L,
        )
        val propertyMap = PropertyMap().apply {
            put("title", arrayOf("Midnight Signal"))
            put("album", arrayOf("Orbital"))
            put("ARTIST", arrayOf("Nova Lines", "Marin Vale"))
            put("ALBUMARTIST", arrayOf("Nova Lines"))
            put("GENRE", arrayOf("Ambient", "Electronic"))
            put("TRACKNUMBER", arrayOf("3/12"))
            put("DISCNUMBER", arrayOf("2/2"))
            put("DATE", arrayOf("2025-11-04"))
        }
        val picture = Picture(
            data = byteArrayOf(1, 2, 3),
            description = "",
            pictureType = "Front Cover",
            mimeType = "image/jpeg",
        )
        val payload = TagMetadataMapper.toTrackUpsertPayload(
            file = file,
            existingTrackId = 42L,
            audioProperties = AudioProperties(
                length = 222_000,
                bitrate = 980,
                sampleRate = 44_100,
                channels = 2,
            ),
            metadata = Metadata(
                propertyMap = propertyMap,
                pictures = arrayOf(picture),
            ),
        )

        assertEquals(42L, payload.entity.id)
        assertEquals("Midnight Signal", payload.entity.title)
        assertEquals("Orbital", payload.entity.albumTitle)
        assertEquals("Nova Lines", payload.entity.albumArtist)
        assertEquals("orbital::nova lines", payload.entity.albumKey)
        assertEquals("Nova Lines, Marin Vale", payload.entity.artistsDisplay)
        assertEquals(listOf("Nova Lines", "Marin Vale"), payload.trackArtists)
        assertEquals(listOf("Nova Lines"), payload.albumArtists)
        assertEquals(listOf("Ambient", "Electronic"), payload.genres)
        assertEquals(3, payload.entity.trackNumber)
        assertEquals(2, payload.entity.discNumber)
        assertEquals(2025, payload.entity.releaseYear)
        assertEquals(222_000L, payload.entity.durationMs)
        assertEquals(980, payload.entity.bitrateKbps)
        assertEquals(44_100, payload.entity.sampleRateHz)
        assertTrue(payload.entity.hasEmbeddedArt)
    }

    @Test
    fun `falls back gracefully when tags are missing`() {
        val file = ScannedAudioFile(
            relativePath = "Soft Static.mp3",
            folderPath = "",
            documentUri = "content://tree/2",
            displayName = "Soft Static.mp3",
            lastModified = 100L,
            fileSize = 5_000_000L,
        )
        val payload = TagMetadataMapper.toTrackUpsertPayload(
            file = file,
            existingTrackId = 0L,
            audioProperties = null,
            metadata = null,
        )

        assertEquals("Soft Static", payload.entity.title)
        assertEquals("Unknown Album", payload.entity.albumTitle)
        assertEquals("Unknown Artist", payload.entity.artistsDisplay)
        assertEquals(0, payload.entity.trackNumber)
        assertEquals(1, payload.entity.discNumber)
        assertEquals(0, payload.entity.releaseYear)
        assertEquals(0L, payload.entity.durationMs)
        assertEquals(0, payload.entity.bitrateKbps)
        assertEquals(0, payload.entity.sampleRateHz)
        assertFalse(payload.entity.hasEmbeddedArt)
    }

    @Test
    fun `applyMetadataEdit merges tags, splits multi-value fields, cleans aliases, and preserves untouched tags`() {
        val existing = PropertyMap().apply {
            put("title", arrayOf("Old Title"))
            put("ALBUM ARTIST", arrayOf("Legacy Album Artist"))
            put("year", arrayOf("2020"))
            put("track", arrayOf("1"))
            put("disc", arrayOf("1"))
            put("REPLAYGAIN_TRACK_GAIN", arrayOf("-6.5 dB"))
            put("LYRICS", arrayOf("[00:10.00]Hello"))
            put("MUSICBRAINZ_TRACKID", arrayOf("mbid-123"))
        }

        val updated = TagMetadataMapper.applyMetadataEdit(
            existing = existing,
            edit = TrackMetadataEdit(
                title = "  New Title  ",
                artists = "Artist One; Artist Two; Artist One",
                album = "New Album",
                albumArtist = "New Album Artist",
                genres = "Electronic, Ambient",
                year = "2026",
                trackNumber = "4",
                discNumber = "",
                comment = "Mastered 24-bit",
            ),
        )

        assertArrayEquals(arrayOf("New Title"), updated["TITLE"])
        assertArrayEquals(arrayOf("Artist One", "Artist Two"), updated["ARTIST"])
        assertArrayEquals(arrayOf("New Album"), updated["ALBUM"])
        assertArrayEquals(arrayOf("New Album Artist"), updated["ALBUMARTIST"])
        assertFalse(updated.containsKey("ALBUM ARTIST"))
        assertArrayEquals(arrayOf("Electronic", "Ambient"), updated["GENRE"])
        assertArrayEquals(arrayOf("2026"), updated["DATE"])
        assertFalse(updated.containsKey("year"))
        assertArrayEquals(arrayOf("4"), updated["TRACKNUMBER"])
        assertFalse(updated.containsKey("track"))
        assertFalse(updated.containsKey("DISCNUMBER"))
        assertFalse(updated.containsKey("disc"))
        assertArrayEquals(arrayOf("Mastered 24-bit"), updated["COMMENT"])

        // Untouched tags preserved verbatim
        assertArrayEquals(arrayOf("-6.5 dB"), updated["REPLAYGAIN_TRACK_GAIN"])
        assertArrayEquals(arrayOf("[00:10.00]Hello"), updated["LYRICS"])
        assertArrayEquals(arrayOf("mbid-123"), updated["MUSICBRAINZ_TRACKID"])
    }

    @Test
    fun `applyMetadataEdit preserves commas in artist names and clears ORIGINALDATE and DESCRIPTION`() {
        val existing = PropertyMap().apply {
            put("ARTIST", arrayOf("Old Artist"))
            put("ORIGINALDATE", arrayOf("2015"))
            put("DESCRIPTION", arrayOf("Old description"))
        }

        val updated = TagMetadataMapper.applyMetadataEdit(
            existing = existing,
            edit = TrackMetadataEdit(
                title = "Track",
                artists = "Tyler, The Creator; Frank Ocean",
                album = "Album",
                albumArtist = "",
                genres = "Hip-Hop, Neo-Soul",
                year = "",
                trackNumber = "",
                discNumber = "",
                comment = "",
            ),
        )

        assertArrayEquals(arrayOf("Tyler, The Creator", "Frank Ocean"), updated["ARTIST"])
        assertArrayEquals(arrayOf("Hip-Hop", "Neo-Soul"), updated["GENRE"])
        assertFalse(updated.containsKey("DATE"))
        assertFalse(updated.containsKey("ORIGINALDATE"))
        assertFalse(updated.containsKey("COMMENT"))
        assertFalse(updated.containsKey("DESCRIPTION"))
    }

    @Test
    fun `toTrackFileDetails combines live audio properties and tag fallbacks`() {
        val track = Track(
            id = 7L,
            relativePath = "Ambient/Track.flac",
            documentUri = "content://tree/7",
            folderPath = "Ambient",
            title = "Fallback Title",
            albumTitle = "Fallback Album",
            albumArtist = "Fallback Album Artist",
            albumKey = "fallback album::fallback album artist",
            artistsDisplay = "Fallback Artist",
            artists = listOf("Fallback Artist"),
            genres = listOf("Ambient"),
            trackNumber = 2,
            discNumber = 1,
            releaseYear = 2024,
            durationMs = 200_000L,
            bitrateKbps = 900,
            sampleRateHz = 44_100,
            hasEmbeddedArt = true,
            lastModified = 100L,
            fileSize = 24_000_000L,
        )

        val liveDetails = TagMetadataMapper.toTrackFileDetails(
            track = track,
            audioProperties = AudioProperties(
                length = 215_000,
                bitrate = 1024,
                sampleRate = 96_000,
                channels = 2,
            ),
            metadata = Metadata(
                propertyMap = PropertyMap().apply {
                    put("COMMENT", arrayOf("Vinyl rip"))
                },
                pictures = emptyArray(),
            ),
        )
        assertEquals("FLAC", liveDetails.formatLabel)
        assertTrue(liveDetails.isLossless)
        assertEquals(1024, liveDetails.bitrateKbps)
        assertEquals(96_000, liveDetails.sampleRateHz)
        assertEquals(2, liveDetails.channels)
        assertEquals("Fallback Title", liveDetails.title)
        assertEquals("Vinyl rip", liveDetails.comment)

        val fallbackDetails = TagMetadataMapper.toTrackFileDetails(
            track = track,
            audioProperties = null,
            metadata = null,
        )
        assertEquals(900, fallbackDetails.bitrateKbps)
        assertEquals(44_100, fallbackDetails.sampleRateHz)
        assertEquals(0, fallbackDetails.channels)
        assertEquals("2024", fallbackDetails.year)
    }
}
