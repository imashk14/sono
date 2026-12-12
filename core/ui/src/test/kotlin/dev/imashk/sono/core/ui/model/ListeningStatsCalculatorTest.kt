package dev.imashk.sono.core.ui.model

import dev.imashk.sono.core.model.ListeningEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

class ListeningStatsCalculatorTest {

    private val utc = ZoneOffset.UTC
    private val nowMs = LocalDate.of(2026, 12, 12)
        .atTime(15, 0)
        .toInstant(utc)
        .toEpochMilli()

    private fun dayMillis(daysAgo: Long, hour: Int = 12): Long = LocalDate.of(2026, 12, 12)
        .minusDays(daysAgo)
        .atTime(hour, 0)
        .toInstant(utc)
        .toEpochMilli()

    @Test
    fun `computeSnapshot filters by time range and ranks artists albums and tracks`() {
        val events = listOf(
            ListeningEvent(
                id = 1,
                trackId = 10L,
                trackTitle = "Midnight Drive",
                artistName = "Lumen",
                albumKey = "album_1",
                albumTitle = "Afterglow",
                playedAtMs = dayMillis(0),
                durationListenedMs = 240_000L,
                completed = true,
            ),
            ListeningEvent(
                id = 2,
                trackId = 10L,
                trackTitle = "Midnight Drive",
                artistName = "Lumen",
                albumKey = "album_1",
                albumTitle = "Afterglow",
                playedAtMs = dayMillis(1),
                durationListenedMs = 240_000L,
                completed = true,
            ),
            ListeningEvent(
                id = 3,
                trackId = 20L,
                trackTitle = "Static Echo",
                artistName = "Kora",
                albumKey = "album_2",
                albumTitle = "Drift",
                playedAtMs = dayMillis(2),
                durationListenedMs = 180_000L,
                completed = true,
            ),
            // Older than 7 days, within 30 days
            ListeningEvent(
                id = 4,
                trackId = 30L,
                trackTitle = "Old Signal",
                artistName = "Vesper",
                albumKey = "album_3",
                albumTitle = "Archive",
                playedAtMs = dayMillis(14),
                durationListenedMs = 600_000L,
                completed = true,
            ),
            // Older than 30 days
            ListeningEvent(
                id = 5,
                trackId = 30L,
                trackTitle = "Old Signal",
                artistName = "Vesper",
                albumKey = "album_3",
                albumTitle = "Archive",
                playedAtMs = dayMillis(45),
                durationListenedMs = 600_000L,
                completed = true,
            ),
        )

        val weekly = ListeningStatsCalculator.computeSnapshot(
            events = events,
            range = StatsTimeRange.WEEK,
            tracksById = emptyMap(),
            albumsByKey = emptyMap(),
            artistsByName = emptyMap(),
            nowMs = nowMs,
            zoneId = utc,
        )

        assertTrue(weekly.hasData)
        assertEquals(660_000L, weekly.totalDurationMs)
        assertEquals(3, weekly.totalPlays)
        assertEquals(2, weekly.uniqueTracksCount)
        assertEquals(2, weekly.uniqueArtistsCount)
        assertEquals(3, weekly.currentStreakDays)
        assertEquals("Lumen", weekly.topArtists.first().name)
        assertEquals("Afterglow", weekly.topAlbums.first().title)
        assertEquals("Midnight Drive", weekly.topTracks.first().title)
        assertEquals(2, weekly.topTracks.first().playCount)

        val monthly = ListeningStatsCalculator.computeSnapshot(
            events = events,
            range = StatsTimeRange.MONTH,
            tracksById = emptyMap(),
            albumsByKey = emptyMap(),
            artistsByName = emptyMap(),
            nowMs = nowMs,
            zoneId = utc,
        )
        assertEquals(4, monthly.totalPlays)
        assertEquals("Vesper", monthly.topArtists.first().name)

        val allTime = ListeningStatsCalculator.computeSnapshot(
            events = events,
            range = StatsTimeRange.ALL_TIME,
            tracksById = emptyMap(),
            albumsByKey = emptyMap(),
            artistsByName = emptyMap(),
            nowMs = nowMs,
            zoneId = utc,
        )
        assertEquals(5, allTime.totalPlays)
        assertEquals(1_860_000L, allTime.totalDurationMs)
    }

    @Test
    fun `computeHomeSummary falls back to all time when no events in last 7 days`() {
        val oldEvent = ListeningEvent(
            id = 1,
            trackId = 1L,
            trackTitle = "Echo",
            artistName = "Sol",
            albumKey = "a1",
            albumTitle = "Orbit",
            playedAtMs = dayMillis(20),
            durationListenedMs = 300_000L,
            completed = true,
        )

        val summary = ListeningStatsCalculator.computeHomeSummary(
            events = listOf(oldEvent),
            tracksById = emptyMap(),
            albumsByKey = emptyMap(),
            artistsByName = emptyMap(),
            nowMs = nowMs,
            zoneId = utc,
        )

        assertTrue(summary.hasData)
        assertEquals("All time", summary.periodLabel)
        assertEquals(300_000L, summary.totalDurationMs)
        assertEquals("Sol", summary.topArtistName)
        assertEquals(0, summary.currentStreakDays)
    }

    @Test
    fun `empty listening events return empty summary`() {
        val summary = ListeningStatsCalculator.computeHomeSummary(
            events = emptyList(),
            tracksById = emptyMap(),
            albumsByKey = emptyMap(),
            artistsByName = emptyMap(),
            nowMs = nowMs,
            zoneId = utc,
        )
        assertFalse(summary.hasData)
        assertEquals(7, summary.dailyBars.size)
    }

    @Test
    fun `formatListeningDuration formats hours minutes and sub-minute cleanly`() {
        assertEquals("0m", formatListeningDuration(0L))
        assertEquals("<1m", formatListeningDuration(25_000L))
        assertEquals("14m", formatListeningDuration(14 * 60_000L))
        assertEquals("2h", formatListeningDuration(120 * 60_000L))
        assertEquals("2h 15m", formatListeningDuration(135 * 60_000L))
    }
}
