package dev.imashk.sono.core.media.cast

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CastQueueBuilderTest {

    private data class FakeCastTrack(
        val id: Long,
        val title: String,
        val artist: String = "Artist Name",
        val album: String = "Album Title",
        val contentUrl: String = "http://192.168.1.42:45678/media/0123456789abcdef0123456789abcdef/$id.flac",
        val artworkUrl: String? = "http://192.168.1.42:45678/art/0123456789abcdef0123456789abcdef/$id.jpg",
        val mimeType: String = "audio/flac",
    )

    private fun estimate(track: FakeCastTrack): Int = CastQueueBuilder.estimateItemPayloadBytes(
        title = track.title,
        artist = track.artist,
        album = track.album,
        contentUrl = track.contentUrl,
        artworkUrl = track.artworkUrl,
        mimeType = track.mimeType,
        mediaId = track.id.toString(),
    )

    private fun buildTracks(count: Int, titlePrefix: String = "Track"): List<FakeCastTrack> =
        (0 until count).map { idx ->
            FakeCastTrack(id = idx.toLong() + 1L, title = "$titlePrefix $idx")
        }

    @Test
    fun emptyQueueReturnsEmptyWindow() {
        val window = CastQueueBuilder.buildWindow(
            items = emptyList<FakeCastTrack>(),
            currentIndex = 0,
            estimateItemBytes = ::estimate,
        )

        assertTrue(window.items.isEmpty())
        assertEquals(0, window.windowStartIndex)
        assertEquals(0, window.windowEndIndexExclusive)
        assertEquals(0, window.originalQueueSize)
        assertNull(window.toOriginalIndex(0))
        assertNull(window.toWindowIndex(0))
    }

    @Test
    fun smallQueueKeepsAllItemsAndExactIndices() {
        val tracks = buildTracks(10)
        val window = CastQueueBuilder.buildWindow(
            items = tracks,
            currentIndex = 4,
            estimateItemBytes = ::estimate,
        )

        assertEquals(10, window.items.size)
        assertEquals(0, window.windowStartIndex)
        assertEquals(10, window.windowEndIndexExclusive)
        assertEquals(4, window.localStartIndex)
        assertEquals(4, window.originalStartIndex)
        assertEquals(tracks[4], window.items[window.localStartIndex])
        assertEquals(7, window.toOriginalIndex(7))
        assertEquals(7, window.toWindowIndex(7))
        assertTrue(window.estimatedPayloadBytes <= CastQueueBuilder.DEFAULT_MAX_PAYLOAD_BYTES)
    }

    @Test
    fun startOf500TrackQueueWindowsFirst40() {
        val tracks = buildTracks(500)
        val window = CastQueueBuilder.buildWindow(
            items = tracks,
            currentIndex = 0,
            estimateItemBytes = ::estimate,
        )

        assertEquals(CastQueueBuilder.DEFAULT_MAX_WINDOW_SIZE, window.items.size)
        assertEquals(0, window.windowStartIndex)
        assertEquals(40, window.windowEndIndexExclusive)
        assertEquals(0, window.localStartIndex)
        assertEquals(tracks.first(), window.items.first())
        assertEquals(tracks[39], window.items.last())
        assertEquals(0, window.toOriginalIndex(0))
        assertEquals(39, window.toOriginalIndex(39))
        assertNull(window.toOriginalIndex(40))
        assertNull(window.toWindowIndex(40))
        assertTrue(window.estimatedPayloadBytes <= CastQueueBuilder.DEFAULT_MAX_PAYLOAD_BYTES)
    }

    @Test
    fun middleOf500TrackQueueCentersWithLookaheadBias() {
        val tracks = buildTracks(500)
        val currentIndex = 250
        val window = CastQueueBuilder.buildWindow(
            items = tracks,
            currentIndex = currentIndex,
            estimateItemBytes = ::estimate,
        )

        assertEquals(CastQueueBuilder.DEFAULT_MAX_WINDOW_SIZE, window.items.size)
        assertTrue(window.windowStartIndex < currentIndex)
        assertTrue(window.windowEndIndexExclusive > currentIndex + 1)
        val itemsBefore = currentIndex - window.windowStartIndex
        val itemsAfter = window.windowEndIndexExclusive - currentIndex - 1
        assertTrue("Expected more lookahead ($itemsAfter) than lookbehind ($itemsBefore)", itemsAfter >= itemsBefore)

        assertEquals(tracks[currentIndex], window.items[window.localStartIndex])
        assertEquals(currentIndex, window.toOriginalIndex(window.localStartIndex))
        assertEquals(window.localStartIndex, window.toWindowIndex(currentIndex))
        assertTrue(window.estimatedPayloadBytes <= CastQueueBuilder.DEFAULT_MAX_PAYLOAD_BYTES)
    }

    @Test
    fun endOf500TrackQueueWindowsLast40() {
        val tracks = buildTracks(500)
        val currentIndex = 499
        val window = CastQueueBuilder.buildWindow(
            items = tracks,
            currentIndex = currentIndex,
            estimateItemBytes = ::estimate,
        )

        assertEquals(CastQueueBuilder.DEFAULT_MAX_WINDOW_SIZE, window.items.size)
        assertEquals(460, window.windowStartIndex)
        assertEquals(500, window.windowEndIndexExclusive)
        assertEquals(39, window.localStartIndex)
        assertEquals(tracks[499], window.items[window.localStartIndex])
        assertEquals(460, window.toOriginalIndex(0))
        assertEquals(499, window.toOriginalIndex(39))
        assertNull(window.toWindowIndex(459))
        assertEquals(0, window.toWindowIndex(460))
        assertTrue(window.estimatedPayloadBytes <= CastQueueBuilder.DEFAULT_MAX_PAYLOAD_BYTES)
    }

    @Test
    fun payloadSizeLimitCapsWindowBeforeMaxItemCount() {
        val hugeMetadata = "x".repeat(4_000)
        val tracks = (0 until 40).map { idx ->
            FakeCastTrack(
                id = idx.toLong(),
                title = hugeMetadata,
                artist = hugeMetadata,
                album = hugeMetadata,
            )
        }

        val maxPayloadBytes = 32_000
        val window = CastQueueBuilder.buildWindow(
            items = tracks,
            currentIndex = 20,
            maxWindowSize = 40,
            maxPayloadBytes = maxPayloadBytes,
            estimateItemBytes = ::estimate,
        )

        assertTrue(window.items.size < 40)
        assertTrue(window.items.isNotEmpty())
        assertTrue(
            "Expected payload ${window.estimatedPayloadBytes} <= $maxPayloadBytes",
            window.estimatedPayloadBytes <= maxPayloadBytes,
        )
        assertEquals(tracks[20], window.items[window.localStartIndex])
    }

    @Test
    fun singleOversizedItemIsStillIncluded() {
        val huge = "🎵".repeat(20_000)
        val tracks = listOf(FakeCastTrack(id = 1L, title = huge))

        val window = CastQueueBuilder.buildWindow(
            items = tracks,
            currentIndex = 0,
            maxPayloadBytes = 10_000,
            estimateItemBytes = ::estimate,
        )

        assertEquals(1, window.items.size)
        assertEquals(0, window.localStartIndex)
        assertEquals(tracks[0], window.items[0])
    }

    @Test
    fun outOfBoundsCurrentIndexIsClampedSafely() {
        val tracks = buildTracks(15)
        val low = CastQueueBuilder.buildWindow(tracks, currentIndex = -5, estimateItemBytes = ::estimate)
        val high = CastQueueBuilder.buildWindow(tracks, currentIndex = 999, estimateItemBytes = ::estimate)

        assertEquals(0, low.originalStartIndex)
        assertEquals(14, high.originalStartIndex)
        assertEquals(tracks.first(), low.items[low.localStartIndex])
        assertEquals(tracks.last(), high.items[high.localStartIndex])
    }

    @Test
    fun truncateMetadataFieldCapsLongStringsAndDropsBlanks() {
        assertNull(CastQueueBuilder.truncateMetadataField(null))
        assertNull(CastQueueBuilder.truncateMetadataField("   "))
        assertEquals("Short", CastQueueBuilder.truncateMetadataField("  Short  "))
        val long = "A".repeat(300)
        val truncated = CastQueueBuilder.truncateMetadataField(long)
        assertNotNull(truncated)
        assertEquals(CastQueueBuilder.MAX_METADATA_FIELD_CHARS, truncated?.length)
    }

    @Test
    fun unicodeAndEscapedCharsIncreasePayloadEstimate() {
        val ascii = CastQueueBuilder.estimateItemPayloadBytes(
            title = "aaaa",
            artist = "b",
            album = "c",
            contentUrl = "http://x/1.mp3",
            artworkUrl = null,
            mimeType = "audio/mpeg",
        )
        val escapedAndUnicode = CastQueueBuilder.estimateItemPayloadBytes(
            title = "\"\"\"\"日本語",
            artist = "b",
            album = "c",
            contentUrl = "http://x/1.mp3",
            artworkUrl = null,
            mimeType = "audio/mpeg",
        )
        assertTrue(escapedAndUnicode > ascii)
    }
}
