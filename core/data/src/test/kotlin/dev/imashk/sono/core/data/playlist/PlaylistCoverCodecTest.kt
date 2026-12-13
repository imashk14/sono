package dev.imashk.sono.core.data.playlist

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.text.Normalizer

class PlaylistCoverCodecTest {

    @Test
    fun `normalizeKey applies NFC normalization, trimming, and lowercasing`() {
        val decomposed = Normalizer.normalize("  Café Mix.M3U8  ", Normalizer.Form.NFD)
        val composed = Normalizer.normalize("café mix.m3u8", Normalizer.Form.NFC)
        assertEquals(composed, PlaylistCoverCodec.normalizeKey(decomposed))
    }

    @Test
    fun `encodeMap and decodeMap round-trip valid entries and drop invalid ones`() {
        val entries = mapOf(
            "Night Drive.m3u" to StoredPlaylistCover(
                type = StoredPlaylistCover.TYPE_IMAGE,
                imageFileName = "cover_123.jpg",
            ),
            "Focus.m3u8" to StoredPlaylistCover(
                type = StoredPlaylistCover.TYPE_ICON,
                iconKey = "headphones",
                colorKey = "teal",
            ),
        )

        val encoded = PlaylistCoverCodec.encodeMap(entries)
        assertNotNull(encoded)
        val decoded = PlaylistCoverCodec.decodeMap(encoded)
        assertEquals(2, decoded.size)
        assertEquals(
            StoredPlaylistCover(type = StoredPlaylistCover.TYPE_IMAGE, imageFileName = "cover_123.jpg"),
            decoded["night drive.m3u"],
        )
        assertEquals(
            StoredPlaylistCover(type = StoredPlaylistCover.TYPE_ICON, iconKey = "headphones", colorKey = "teal"),
            decoded["focus.m3u8"],
        )
        assertNull(PlaylistCoverCodec.encodeMap(emptyMap()))
    }

    @Test
    fun `decodeMap handles blank, malformed json, unknown types, and unsafe filenames`() {
        assertEquals(emptyMap<String, StoredPlaylistCover>(), PlaylistCoverCodec.decodeMap(null))
        assertEquals(emptyMap<String, StoredPlaylistCover>(), PlaylistCoverCodec.decodeMap("   "))
        assertEquals(emptyMap<String, StoredPlaylistCover>(), PlaylistCoverCodec.decodeMap("{not json"))

        val malicious = """
            {
              "bad_traversal.m3u": {"type":"image","imageFileName":"../secret.jpg"},
              "bad_slash.m3u": {"type":"image","imageFileName":"sub/a.jpg"},
              "bad_type.m3u": {"type":"video","imageFileName":"a.mp4"},
              "bad_icon.m3u": {"type":"icon","iconKey":"   ","colorKey":"primary"},
              "Good.m3u": {"type":"icon","iconKey":"music_note","colorKey":"primary"}
            }
        """.trimIndent()
        val decoded = PlaylistCoverCodec.decodeMap(malicious)
        assertEquals(1, decoded.size)
        assertEquals(
            StoredPlaylistCover(type = StoredPlaylistCover.TYPE_ICON, iconKey = "music_note", colorKey = "primary"),
            decoded["good.m3u"],
        )
        assertFalse(PlaylistCoverCodec.isSafeFileName("../secret.jpg"))
        assertFalse(PlaylistCoverCodec.isSafeFileName("sub/file.jpg"))
        assertTrue(PlaylistCoverCodec.isSafeFileName("cover_abc-123.jpg"))
    }

    @Test
    fun `migrateKey moves entry across rename and preserves case-only rename`() {
        val original = mapOf(
            "chill.m3u" to StoredPlaylistCover(
                type = StoredPlaylistCover.TYPE_ICON,
                iconKey = "local_cafe",
                colorKey = "warm",
            ),
        )

        val caseOnly = PlaylistCoverCodec.migrateKey(
            entries = original,
            oldRelativePath = "Chill.m3u",
            newRelativePath = "CHILL.M3U",
        )
        assertEquals(original, caseOnly)

        val renamed = PlaylistCoverCodec.migrateKey(
            entries = original,
            oldRelativePath = "Chill.m3u",
            newRelativePath = "Late Night.m3u",
        )
        assertFalse(renamed.containsKey("chill.m3u"))
        assertEquals(original["chill.m3u"], renamed["late night.m3u"])
    }

    @Test
    fun `removeKey deletes normalized entry and returns removed item`() {
        val iconCover = StoredPlaylistCover(
            type = StoredPlaylistCover.TYPE_ICON,
            iconKey = "bolt",
            colorKey = "primary",
        )
        val map = mapOf("workout.m3u" to iconCover)

        val (remaining, removed) = PlaylistCoverCodec.removeKey(map, "WORKOUT.M3U")
        assertEquals(iconCover, removed)
        assertTrue(remaining.isEmpty())

        val (unchanged, missing) = PlaylistCoverCodec.removeKey(map, "other.m3u")
        assertNull(missing)
        assertEquals(map, unchanged)
    }

    @Test
    fun `computeSquareCropAndTargetSize handles landscape, portrait, square, and small images`() {
        // Landscape high-res: shorter edge (1500) scales down to 768
        val landscape = PlaylistCoverCodec.computeSquareCropAndTargetSize(
            srcWidth = 3000,
            srcHeight = 1500,
            maxEdgePx = 768,
        )
        assertEquals(1536, landscape.decodedWidth)
        assertEquals(768, landscape.decodedHeight)
        assertEquals(768, landscape.cropSize)
        assertEquals(384, landscape.cropLeft)
        assertEquals(0, landscape.cropTop)

        // Portrait high-res: shorter edge (1200) scales down to 768
        val portrait = PlaylistCoverCodec.computeSquareCropAndTargetSize(
            srcWidth = 1200,
            srcHeight = 2400,
            maxEdgePx = 768,
        )
        assertEquals(768, portrait.decodedWidth)
        assertEquals(1536, portrait.decodedHeight)
        assertEquals(768, portrait.cropSize)
        assertEquals(0, portrait.cropLeft)
        assertEquals(384, portrait.cropTop)

        // Square high-res: scales down to 768x768
        val square = PlaylistCoverCodec.computeSquareCropAndTargetSize(
            srcWidth = 2048,
            srcHeight = 2048,
            maxEdgePx = 768,
        )
        assertEquals(768, square.decodedWidth)
        assertEquals(768, square.decodedHeight)
        assertEquals(768, square.cropSize)
        assertEquals(0, square.cropLeft)
        assertEquals(0, square.cropTop)

        // Small image: never upscaled
        val small = PlaylistCoverCodec.computeSquareCropAndTargetSize(
            srcWidth = 400,
            srcHeight = 300,
            maxEdgePx = 768,
        )
        assertEquals(400, small.decodedWidth)
        assertEquals(300, small.decodedHeight)
        assertEquals(300, small.cropSize)
        assertEquals(50, small.cropLeft)
        assertEquals(0, small.cropTop)
    }
}
