package dev.imashk.sono.core.data.metadata

import dev.imashk.sono.core.model.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LrclibClientTest {

    @Test
    fun `builds get and search urls with encoded query parameters`() {
        val getUrl = LrclibClient.buildGetUrl(
            trackName = "Midnight Signal",
            artistName = "A & B",
            albumName = "Night Tape",
            durationSec = 214,
        )
        assertEquals(
            "https://lrclib.net/api/get?track_name=Midnight+Signal&artist_name=A+%26+B&album_name=Night+Tape&duration=214",
            getUrl,
        )

        val getUrlNoOptionals = LrclibClient.buildGetUrl(
            trackName = "Solo",
            artistName = "Artist",
            albumName = null,
            durationSec = null,
        )
        assertEquals(
            "https://lrclib.net/api/get?track_name=Solo&artist_name=Artist",
            getUrlNoOptionals,
        )

        val searchUrl = LrclibClient.buildSearchUrl(
            trackName = "Midnight Signal",
            artistName = "Nora",
        )
        assertEquals(
            "https://lrclib.net/api/search?track_name=Midnight+Signal&artist_name=Nora",
            searchUrl,
        )
    }

    @Test
    fun `parses single lrclib record and prefers synced lyrics over plain`() {
        val body = """
            {
              "id": 42,
              "trackName": "Midnight Signal",
              "artistName": "Nora",
              "albumName": "Night Tape",
              "duration": 214.0,
              "instrumental": false,
              "plainLyrics": "Line one\nLine two",
              "syncedLyrics": "[00:01.00] Line one\n[00:05.00] Line two"
            }
        """.trimIndent()

        val record = LrclibClient.parseSingleRecord(body)
        assertNotNull(record)

        val extracted = LrclibClient.extractLyrics(record!!)
        assertNotNull(extracted)
        assertTrue(extracted!!.isSynced)
        assertEquals("[00:01.00] Line one\n[00:05.00] Line two", extracted.rawLyrics)
    }

    @Test
    fun `falls back to plain lyrics when synced lyrics are absent and returns null for instrumental`() {
        val plainRecord = LrclibRecord(
            id = 1,
            plainLyrics = "Just plain text",
            syncedLyrics = "   ",
        )
        val extracted = LrclibClient.extractLyrics(plainRecord)
        assertNotNull(extracted)
        assertFalse(extracted!!.isSynced)
        assertEquals("Just plain text", extracted.rawLyrics)

        val instrumentalRecord = LrclibRecord(
            id = 2,
            instrumental = true,
            plainLyrics = null,
            syncedLyrics = null,
        )
        assertNull(LrclibClient.extractLyrics(instrumentalRecord))
    }

    @Test
    fun `selects best search match preferring synced lyrics within duration tolerance and matching album`() {
        val records = listOf(
            LrclibRecord(
                id = 1,
                albumName = "Night Tape",
                duration = 214.0,
                plainLyrics = "Plain only",
                syncedLyrics = null,
            ),
            LrclibRecord(
                id = 2,
                albumName = "Live Session",
                duration = 260.0,
                syncedLyrics = "[00:01.00] Wrong duration",
            ),
            LrclibRecord(
                id = 3,
                albumName = "Compilation",
                duration = 215.0,
                syncedLyrics = "[00:01.00] Other album",
            ),
            LrclibRecord(
                id = 4,
                albumName = "Night Tape",
                duration = 216.0,
                syncedLyrics = "[00:01.00] Exact album",
            ),
        )

        val best = LrclibClient.selectBestMatch(
            records = records,
            targetDurationSec = 214,
            targetAlbum = "Night Tape",
        )
        assertEquals(4L, best?.id)
    }

    @Test
    fun `selectBestMatch returns null when all candidates exceed duration tolerance`() {
        val records = listOf(
            LrclibRecord(
                id = 1,
                albumName = "Night Tape",
                duration = 260.0,
                syncedLyrics = "[00:01.00] Mismatched duration",
            ),
        )

        val best = LrclibClient.selectBestMatch(
            records = records,
            targetDurationSec = 214,
            targetAlbum = "Night Tape",
        )
        assertNull(best)
    }

    @Test
    fun `extracts primary artist for lookup from track metadata`() {
        val track = Track(
            id = 1L,
            relativePath = "Artist/Song.flac",
            documentUri = "content://doc/1",
            folderPath = "Artist",
            title = "Song",
            albumTitle = "Album",
            albumArtist = "Album Artist",
            albumKey = "album",
            artistsDisplay = "Primary, Featured",
            artists = listOf("Primary", "Featured"),
            trackNumber = 1,
            discNumber = 1,
            releaseYear = 2026,
            durationMs = 180_000L,
            hasEmbeddedArt = false,
            lastModified = 0L,
            fileSize = 0L,
        )
        assertEquals("Primary", LrclibClient.primaryArtistForLookup(track))

        val unknownTrack = track.copy(
            artists = emptyList(),
            artistsDisplay = "Unknown Artist",
            albumArtist = null,
        )
        assertEquals("", LrclibClient.primaryArtistForLookup(unknownTrack))
    }
}
