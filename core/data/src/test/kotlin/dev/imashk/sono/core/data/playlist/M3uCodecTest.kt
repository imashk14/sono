package dev.imashk.sono.core.data.playlist

import dev.imashk.sono.core.database.dao.TrackPathLookup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.text.Normalizer

class M3uCodecTest {

    @Test
    fun `parse strips UTF-8 BOM parses EXTINF and normalizes relative paths`() {
        val m3u = buildString {
            append('\uFEFF')
            append("#EXTM3U\r\n")
            append("#EXTINF:222,Nova Lines - Midnight Signal\r\n")
            append(".\\Electronic\\Nova Lines - Midnight Signal.flac\r\n")
            append("\r\n")
            append("# Comment line\r\n")
            append("Pop/Sub/../Artist + Guest.mp3\r\n")
            append("../../outside/forbidden.flac\r\n")
            append("https://example.com/stream.mp3\r\n")
            append(".syncthing.temp.flac.tmp\r\n")
        }.toByteArray(Charsets.UTF_8)

        val parsed = M3uCodec.parse(m3u)

        assertEquals(2, parsed.entries.size)

        val first = parsed.entries[0]
        assertEquals(0, first.position)
        assertEquals(".\\Electronic\\Nova Lines - Midnight Signal.flac", first.rawRelativePath)
        assertEquals("Electronic/Nova Lines - Midnight Signal.flac", first.normalizedPath)
        assertEquals(222, first.extinfDurationSec)
        assertEquals("Nova Lines - Midnight Signal", first.extinfTitle)

        val second = parsed.entries[1]
        assertEquals(1, second.position)
        assertEquals("Pop/Sub/../Artist + Guest.mp3", second.rawRelativePath)
        assertEquals("Pop/Artist + Guest.mp3", second.normalizedPath)
        assertEquals(-1, second.extinfDurationSec)
        assertNull(second.extinfTitle)
    }

    @Test
    fun `track path index resolves NFC vs NFD and percent-encoded paths without mangling plus`() {
        val lookup = listOf(
            TrackPathLookup(id = 10L, relativePath = "Łódź/Artist + Guest.flac"),
            TrackPathLookup(id = 20L, relativePath = "Ambient/Soft Static.mp3"),
        )
        val index = TrackPathIndex(lookup)

        val nfdPath = Normalizer.normalize("Łódź/Artist + Guest.flac", Normalizer.Form.NFD)
        val nfcNormalized = M3uCodec.normalizeRelativePath(nfdPath)!!
        assertEquals(10L, index.resolve(nfcNormalized))

        val percentEncoded = M3uCodec.normalizeRelativePath("Ambient/Soft%20Static.mp3")!!
        assertEquals(20L, index.resolve(percentEncoded))

        val withPlusAndPercent = M3uCodec.normalizeRelativePath("%C5%81%C3%B3d%C5%BA/Artist%20+%20Guest.flac")!!
        assertEquals(10L, index.resolve(withPlusAndPercent))

        assertNull(index.resolve("Missing/Track.flac"))
    }

    @Test
    fun `encode and parse round-trip preserves canonical UTF-8 and deterministic hash`() {
        val entries = listOf(
            M3uWriteEntry(
                rawRelativePath = "Electronic/Midnight Signal.flac",
                extinfDurationSec = 222,
                extinfTitle = "Nova Lines - Midnight Signal",
            ),
            M3uWriteEntry(
                rawRelativePath = "Harbor/Low Tide.mp3",
                extinfDurationSec = 248,
                extinfTitle = "Marin Vale - Low Tide",
            ),
        )

        val encoded = M3uCodec.encode(entries)
        val text = encoded.toString(Charsets.UTF_8)
        assertEquals(
            "#EXTM3U\n" +
                "#EXTINF:222,Nova Lines - Midnight Signal\n" +
                "Electronic/Midnight Signal.flac\n" +
                "#EXTINF:248,Marin Vale - Low Tide\n" +
                "Harbor/Low Tide.mp3\n",
            text,
        )

        val reparsed = M3uCodec.parse(encoded)
        assertEquals(2, reparsed.entries.size)
        assertEquals(M3uCodec.sha256Hex(encoded), reparsed.contentHash)
        assertNotEquals("", reparsed.contentHash)
    }

    @Test
    fun `playlist filename sanitization and display name extraction`() {
        assertEquals("Chill", M3uCodec.playlistNameFromFileName("Chill.m3u"))
        assertEquals("Late Night", M3uCodec.playlistNameFromFileName("Late Night.M3U8"))
        assertEquals("Road_Trip.m3u", M3uCodec.sanitizePlaylistFileName("Road/Trip"))
        assertEquals("Focus.m3u8", M3uCodec.sanitizePlaylistFileName("Focus.m3u8"))
        assertEquals("Playlist.m3u", M3uCodec.sanitizePlaylistFileName("   ...  "))
        assertEquals("Trailing.m3u", M3uCodec.sanitizePlaylistFileName("Trailing..  "))
        assertEquals("_CON.m3u", M3uCodec.sanitizePlaylistFileName("CON"))
        assertEquals("_lpt1.m3u8", M3uCodec.sanitizePlaylistFileName("lpt1.m3u8"))
    }

    @Test
    fun `parse handles float EXTINF durations and encode strips line breaks`() {
        val m3u = "#EXTM3U\n#EXTINF:123.75,Float Track\nAlbum/Track.flac\n".toByteArray(Charsets.UTF_8)
        val parsed = M3uCodec.parse(m3u)
        assertEquals(1, parsed.entries.size)
        assertEquals(123, parsed.entries[0].extinfDurationSec)
        assertEquals("Float Track", parsed.entries[0].extinfTitle)

        val encoded = M3uCodec.encode(
            listOf(
                M3uWriteEntry(
                    rawRelativePath = "Album/Track\r\n.flac",
                    extinfDurationSec = 123,
                    extinfTitle = "Line1\nLine2\r",
                ),
            ),
        ).toString(Charsets.UTF_8)
        assertEquals("#EXTM3U\n#EXTINF:123,Line1 Line2 \nAlbum/Track.flac\n", encoded)
    }
}
