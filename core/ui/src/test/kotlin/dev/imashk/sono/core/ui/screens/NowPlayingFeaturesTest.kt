package dev.imashk.sono.core.ui.screens

import dev.imashk.sono.core.model.PlaybackQueueSource
import dev.imashk.sono.core.model.PlaybackQueueSourceType
import dev.imashk.sono.core.ui.model.AudioQualityUi
import dev.imashk.sono.core.ui.model.UiLyricLine
import dev.imashk.sono.core.ui.model.UiLyricWord
import dev.imashk.sono.core.ui.model.formatBitrateKbps
import dev.imashk.sono.core.ui.model.formatSampleRateKhz
import dev.imashk.sono.core.ui.model.formattedDetails
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NowPlayingFeaturesTest {

    @Test
    fun `formats lossless and lossy audio quality details accurately`() {
        val losslessFlac = AudioQualityUi(
            isLossless = true,
            bitrateKbps = 980,
            sampleRateHz = 44_100,
            formatLabel = "FLAC",
        )
        assertEquals("Lossless · 980 kb/s · 44.1 kHz", losslessFlac.formattedDetails())

        val hiResFlac = AudioQualityUi(
            isLossless = true,
            bitrateKbps = 2_840,
            sampleRateHz = 96_000,
            formatLabel = "FLAC",
        )
        assertEquals("Lossless · 2840 kb/s · 96 kHz", hiResFlac.formattedDetails())

        val mp3 = AudioQualityUi(
            isLossless = false,
            bitrateKbps = 320,
            sampleRateHz = 48_000,
            formatLabel = "MP3",
        )
        assertEquals("MP3 · 320 kb/s · 48 kHz", mp3.formattedDetails())

        assertNull(formatBitrateKbps(0))
        assertNull(formatSampleRateKhz(0))
        assertEquals("176.4 kHz", formatSampleRateKhz(176_400))
        assertEquals("192 kHz", formatSampleRateKhz(192_000))
    }

    @Test
    fun `resolveTimedWords uses explicit word timestamps when present`() {
        val line = UiLyricLine(
            timestampMs = 10_000L,
            text = "Hold the light",
            words = listOf(
                UiLyricWord(10_000L, 10_400L, "Hold "),
                UiLyricWord(10_400L, 10_700L, "the "),
                UiLyricWord(10_700L, null, "light"),
            ),
        )
        val spans = LyricsWordSync.resolveTimedWords(
            line = line,
            nextLineTimestampMs = 11_500L,
            trackDurationMs = 180_000L,
        )
        assertEquals(3, spans.size)
        assertEquals(TimedWordSpan("Hold ", 10_000L, 10_400L), spans[0])
        assertEquals(TimedWordSpan("the ", 10_400L, 10_700L), spans[1])
        assertEquals(TimedWordSpan("light", 10_700L, 11_500L), spans[2])

        assertEquals(0f, LyricsWordSync.wordProgress(spans[1], 10_300L), 0.001f)
        assertEquals(0.5f, LyricsWordSync.wordProgress(spans[1], 10_550L), 0.001f)
        assertEquals(1f, LyricsWordSync.wordProgress(spans[1], 10_700L), 0.001f)
    }

    @Test
    fun `resolveTimedWords estimates smooth sequential word windows for line-synced lyrics`() {
        val line = UiLyricLine(
            timestampMs = 20_000L,
            text = "Signals fading out",
        )
        val spans = LyricsWordSync.resolveTimedWords(
            line = line,
            nextLineTimestampMs = 23_000L,
            trackDurationMs = 180_000L,
        )
        assertEquals(3, spans.size)
        assertEquals("Signals fading out", spans.joinToString("") { it.text })
        assertEquals(20_000L, spans.first().startMs)
        assertEquals(23_000L, spans.last().endMs)
        assertTrue(spans[0].endMs == spans[1].startMs)
        assertTrue(spans[1].endMs == spans[2].startMs)
    }

    @Test
    fun `activeLineIndex tracks synced lines and ignores unsynced lyrics`() {
        val lines = listOf(
            UiLyricLine(1_000L, "Line 1"),
            UiLyricLine(4_000L, "Line 2"),
            UiLyricLine(8_000L, "Line 3"),
        )
        assertEquals(-1, LyricsWordSync.activeLineIndex(lines, isSynced = false, positionMs = 5_000L))
        assertEquals(-1, LyricsWordSync.activeLineIndex(lines, isSynced = true, positionMs = 500L))
        assertEquals(0, LyricsWordSync.activeLineIndex(lines, isSynced = true, positionMs = 1_000L))
        assertEquals(1, LyricsWordSync.activeLineIndex(lines, isSynced = true, positionMs = 6_000L))
        assertEquals(2, LyricsWordSync.activeLineIndex(lines, isSynced = true, positionMs = 10_000L))
    }

    @Test
    fun `queueSourceHeaderSubtitle formats all source types and ignores blank names`() {
        for (type in PlaybackQueueSourceType.entries) {
            val label = defaultQueueSourceTypeLabel(type)
            val source = PlaybackQueueSource(type = type, name = "  Anime/J-pop  ")
            assertEquals("$label · Anime/J-pop", queueSourceHeaderSubtitle(source, label))
        }
        assertNull(queueSourceHeaderSubtitle(null, "Playlist"))
        assertNull(
            queueSourceHeaderSubtitle(
                PlaybackQueueSource(PlaybackQueueSourceType.PLAYLIST, "   "),
                "Playlist",
            ),
        )
    }
}
