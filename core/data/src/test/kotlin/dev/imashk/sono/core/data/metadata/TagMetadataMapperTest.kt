package dev.imashk.sono.core.data.metadata

import com.kyant.taglib.AudioProperties
import com.kyant.taglib.Metadata
import com.kyant.taglib.Picture
import com.kyant.taglib.PropertyMap
import dev.imashk.sono.core.data.saf.ScannedAudioFile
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
}
