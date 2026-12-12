package dev.imashk.sono.core.ui.model

import dev.imashk.sono.core.model.ListeningEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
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

    private fun sampleUiTrack(
        id: Long,
        title: String,
        artist: String = "Artist",
        album: String = "Album",
        genres: List<String> = emptyList(),
    ): UiTrack = UiTrack(
        id = id,
        title = title,
        artist = artist,
        album = album,
        durationMs = 200_000L,
        artworkPalette = SonoArtworkPalettes.MidnightSignal,
        genres = genres,
    )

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
    fun `computeSnapshot aggregates top genres from live tracks and historical fallback`() {
        val track1 = sampleUiTrack(id = 1L, title = "Pulse", genres = listOf("Electronic", "Ambient"))
        val tracksById = mapOf(1L to track1)

        val events = listOf(
            // Live track overrides/provides multi-genre tags
            ListeningEvent(
                id = 1,
                trackId = 1L,
                trackTitle = "Pulse",
                artistName = "Lumen",
                albumKey = "a1",
                albumTitle = "Orb",
                playedAtMs = dayMillis(0, 10),
                durationListenedMs = 300_000L,
                completed = true,
                genres = listOf("OldTag"),
            ),
            // Deleted track (trackId = null) falls back to event.genres
            ListeningEvent(
                id = 2,
                trackId = null,
                trackTitle = "Removed Song",
                artistName = "Kora",
                albumKey = "a2",
                albumTitle = "Dust",
                playedAtMs = dayMillis(1, 18),
                durationListenedMs = 150_000L,
                completed = true,
                genres = listOf("electronic", "Electronic", "Jazz"),
            ),
        )

        val snapshot = ListeningStatsCalculator.computeSnapshot(
            events = events,
            range = StatsTimeRange.WEEK,
            tracksById = tracksById,
            albumsByKey = emptyMap(),
            artistsByName = emptyMap(),
            nowMs = nowMs,
            zoneId = utc,
        )

        assertEquals(3, snapshot.topGenres.size)
        // Electronic: 300k + 150k = 450k; Ambient: 300k; Jazz: 150k; sum = 900k -> 50%
        val topGenre = snapshot.topGenres.first()
        assertEquals("Electronic", topGenre.name)
        assertEquals(450_000L, topGenre.totalDurationMs)
        assertEquals(2, topGenre.playCount)
        assertEquals(0.5f, topGenre.percentage, 0.001f)
        assertEquals("Ambient", snapshot.topGenres[1].name)
        assertEquals("Jazz", snapshot.topGenres[2].name)
    }

    @Test
    fun `computeSnapshot aggregates top playlists and ignores non-playlist plays`() {
        val roadTrip = UiPlaylist(id = 100L, name = "Road Trip Live", trackIds = listOf(1L, 2L))
        val events = listOf(
            ListeningEvent(
                id = 1,
                trackId = 1L,
                trackTitle = "Track A",
                artistName = "Artist",
                albumKey = "a1",
                albumTitle = "Album",
                playedAtMs = dayMillis(0, 9),
                durationListenedMs = 240_000L,
                completed = true,
                playlistId = 100L,
                playlistName = "Road Trip",
            ),
            // Deleted playlist (playlistId = null) keeps name
            ListeningEvent(
                id = 2,
                trackId = 2L,
                trackTitle = "Track B",
                artistName = "Artist",
                albumKey = "a1",
                albumTitle = "Album",
                playedAtMs = dayMillis(1, 19),
                durationListenedMs = 120_000L,
                completed = true,
                playlistId = null,
                playlistName = "Old Mix",
            ),
            // Non-playlist play should not appear in topPlaylists
            ListeningEvent(
                id = 3,
                trackId = 3L,
                trackTitle = "Track C",
                artistName = "Artist",
                albumKey = "a1",
                albumTitle = "Album",
                playedAtMs = dayMillis(1, 20),
                durationListenedMs = 500_000L,
                completed = true,
            ),
        )

        val snapshot = ListeningStatsCalculator.computeSnapshot(
            events = events,
            range = StatsTimeRange.WEEK,
            tracksById = emptyMap(),
            albumsByKey = emptyMap(),
            artistsByName = emptyMap(),
            playlistsById = mapOf(100L to roadTrip),
            nowMs = nowMs,
            zoneId = utc,
        )

        assertEquals(2, snapshot.topPlaylists.size)
        assertEquals("Road Trip Live", snapshot.topPlaylists.first().name)
        assertEquals(roadTrip, snapshot.topPlaylists.first().playlist)
        assertEquals("Old Mix", snapshot.topPlaylists[1].name)
        assertEquals(null, snapshot.topPlaylists[1].playlist)
    }

    @Test
    fun `dayPart fromHour handles all boundary hours and timeOfDay finds peak slot`() {
        assertEquals(DayPart.LATE_NIGHT, DayPart.fromHour(0))
        assertEquals(DayPart.LATE_NIGHT, DayPart.fromHour(4))
        assertEquals(DayPart.MORNING, DayPart.fromHour(5))
        assertEquals(DayPart.MORNING, DayPart.fromHour(11))
        assertEquals(DayPart.AFTERNOON, DayPart.fromHour(12))
        assertEquals(DayPart.AFTERNOON, DayPart.fromHour(16))
        assertEquals(DayPart.EVENING, DayPart.fromHour(17))
        assertEquals(DayPart.EVENING, DayPart.fromHour(21))
        assertEquals(DayPart.LATE_NIGHT, DayPart.fromHour(22))
        assertEquals(DayPart.LATE_NIGHT, DayPart.fromHour(23))

        // 2026-12-11 (daysAgo = 1) is Friday
        val events = listOf(
            ListeningEvent(
                id = 1,
                trackId = 1L,
                trackTitle = "A",
                artistName = "Art",
                albumKey = "ak",
                albumTitle = "Al",
                playedAtMs = dayMillis(1, 19),
                durationListenedMs = 400_000L,
                completed = true,
            ),
            ListeningEvent(
                id = 2,
                trackId = 2L,
                trackTitle = "B",
                artistName = "Art",
                albumKey = "ak",
                albumTitle = "Al",
                playedAtMs = dayMillis(0, 9),
                durationListenedMs = 100_000L,
                completed = true,
            ),
        )

        val snapshot = ListeningStatsCalculator.computeSnapshot(
            events = events,
            range = StatsTimeRange.WEEK,
            tracksById = emptyMap(),
            albumsByKey = emptyMap(),
            artistsByName = emptyMap(),
            nowMs = nowMs,
            zoneId = utc,
        )

        assertTrue(snapshot.timeOfDay.hasData)
        assertEquals(24, snapshot.timeOfDay.hourlyBuckets.size)
        assertEquals(4, snapshot.timeOfDay.dayParts.size)
        assertEquals(DayPart.EVENING, snapshot.timeOfDay.peakDayPart)
        assertEquals(DayOfWeek.FRIDAY, snapshot.timeOfDay.peakDayOfWeek)
        assertEquals("Friday evenings", snapshot.timeOfDay.peakSlotLabel)
        assertEquals(400_000L, snapshot.timeOfDay.hourlyBuckets[19].totalDurationMs)
    }

    @Test
    fun `computeAutoTimePlaylists generates Friday Evening mix and prioritizes current slot`() {
        val t1 = sampleUiTrack(id = 1L, title = "Neon Dusk")
        val t2 = sampleUiTrack(id = 2L, title = "Nightfall")
        val t3 = sampleUiTrack(id = 3L, title = "Morning Dew")
        val t4 = sampleUiTrack(id = 4L, title = "Sunrise")
        val tracksById = mapOf(1L to t1, 2L to t2, 3L to t3, 4L to t4)

        val fridayEveningNowMs = LocalDate.of(2026, 12, 11)
            .atTime(19, 30)
            .toInstant(utc)
            .toEpochMilli()

        val events = listOf(
            // Friday Evening (2 distinct playable tracks)
            ListeningEvent(
                id = 1,
                trackId = 1L,
                trackTitle = t1.title,
                artistName = t1.artist,
                albumKey = "a1",
                albumTitle = "Al",
                playedAtMs = dayMillis(1, 18),
                durationListenedMs = 200_000L,
                completed = true,
            ),
            ListeningEvent(
                id = 2,
                trackId = 2L,
                trackTitle = t2.title,
                artistName = t2.artist,
                albumKey = "a1",
                albumTitle = "Al",
                playedAtMs = dayMillis(1, 20),
                durationListenedMs = 320_000L,
                completed = true,
            ),
            // Deleted track should be ignored and not satisfy >= 2 playable tracks on its own
            ListeningEvent(
                id = 3,
                trackId = 999L,
                trackTitle = "Deleted",
                artistName = "Ghost",
                albumKey = "a9",
                albumTitle = "Gone",
                playedAtMs = dayMillis(1, 21),
                durationListenedMs = 500_000L,
                completed = true,
            ),
            // Saturday Morning with higher raw duration, but not current slot on Friday evening
            ListeningEvent(
                id = 4,
                trackId = 3L,
                trackTitle = t3.title,
                artistName = t3.artist,
                albumKey = "a2",
                albumTitle = "Al2",
                playedAtMs = dayMillis(7, 8),
                durationListenedMs = 500_000L,
                completed = true,
            ),
            ListeningEvent(
                id = 5,
                trackId = 4L,
                trackTitle = t4.title,
                artistName = t4.artist,
                albumKey = "a2",
                albumTitle = "Al2",
                playedAtMs = dayMillis(7, 9),
                durationListenedMs = 400_000L,
                completed = true,
            ),
        )

        val mixes = ListeningStatsCalculator.computeAutoTimePlaylists(
            events = events,
            tracksById = tracksById,
            nowMs = fridayEveningNowMs,
            zoneId = utc,
        )

        assertEquals(2, mixes.size)
        val firstMix = mixes.first()
        assertEquals("FRIDAY_EVENING", firstMix.slotKey)
        assertEquals("Friday Evening", firstMix.title)
        assertTrue(firstMix.isCurrentSlot)
        assertEquals(listOf(2L, 1L), firstMix.trackIds)
    }

    @Test
    fun `computeAutoTimePlaylists falls back to DayPart mixes when single weekday slot has fewer than 2 tracks`() {
        val t1 = sampleUiTrack(id = 1L, title = "Track One")
        val t2 = sampleUiTrack(id = 2L, title = "Track Two")
        val tracksById = mapOf(1L to t1, 2L to t2)

        val eveningNowMs = LocalDate.of(2026, 12, 12)
            .atTime(19, 0)
            .toInstant(utc)
            .toEpochMilli()

        val events = listOf(
            // Friday evening: 1 track
            ListeningEvent(
                id = 1,
                trackId = 1L,
                trackTitle = t1.title,
                artistName = t1.artist,
                albumKey = "a1",
                albumTitle = "Al",
                playedAtMs = dayMillis(1, 19),
                durationListenedMs = 200_000L,
                completed = true,
            ),
            // Thursday evening: 1 different track
            ListeningEvent(
                id = 2,
                trackId = 2L,
                trackTitle = t2.title,
                artistName = t2.artist,
                albumKey = "a1",
                albumTitle = "Al",
                playedAtMs = dayMillis(2, 19),
                durationListenedMs = 250_000L,
                completed = true,
            ),
        )

        val mixes = ListeningStatsCalculator.computeAutoTimePlaylists(
            events = events,
            tracksById = tracksById,
            nowMs = eveningNowMs,
            zoneId = utc,
        )

        assertEquals(1, mixes.size)
        assertEquals("ANY_EVENING", mixes.first().slotKey)
        assertEquals("Evening Mix", mixes.first().title)
        assertTrue(mixes.first().isCurrentSlot)
        assertEquals(listOf(2L, 1L), mixes.first().trackIds)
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

