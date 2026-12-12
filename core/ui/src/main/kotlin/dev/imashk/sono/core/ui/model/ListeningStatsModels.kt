package dev.imashk.sono.core.ui.model

import androidx.compose.runtime.Immutable
import dev.imashk.sono.core.model.ListeningEvent
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale

enum class StatsTimeRange(val label: String) {
    WEEK("7 days"),
    MONTH("30 days"),
    ALL_TIME("All time"),
}

@Immutable
data class DailyListeningBucket(
    val dayLabel: String,
    val durationMs: Long,
    val playCount: Int,
)

@Immutable
data class RankedTrackStat(
    val trackId: Long?,
    val title: String,
    val artist: String,
    val albumKey: String,
    val playCount: Int,
    val totalDurationMs: Long,
    val track: UiTrack?,
)

@Immutable
data class RankedAlbumStat(
    val albumKey: String,
    val title: String,
    val artist: String,
    val playCount: Int,
    val totalDurationMs: Long,
    val album: UiAlbum?,
)

@Immutable
data class RankedArtistStat(
    val name: String,
    val playCount: Int,
    val totalDurationMs: Long,
    val artist: UiArtist?,
)

@Immutable
data class ListeningStatsSnapshot(
    val range: StatsTimeRange,
    val totalDurationMs: Long = 0L,
    val totalPlays: Int = 0,
    val uniqueTracksCount: Int = 0,
    val uniqueArtistsCount: Int = 0,
    val currentStreakDays: Int = 0,
    val dailyActivity: List<DailyListeningBucket> = emptyList(),
    val topTracks: List<RankedTrackStat> = emptyList(),
    val topAlbums: List<RankedAlbumStat> = emptyList(),
    val topArtists: List<RankedArtistStat> = emptyList(),
) {
    val hasData: Boolean
        get() = totalDurationMs > 0L || totalPlays > 0
}

@Immutable
data class HomeListeningSummary(
    val periodLabel: String = "This week",
    val totalDurationMs: Long = 0L,
    val playCount: Int = 0,
    val currentStreakDays: Int = 0,
    val topArtistName: String? = null,
    val topArtworkModel: Any? = null,
    val topArtworkPalette: OrbitalArtworkPalette = SonoArtworkPalettes.MidnightSignal,
    val dailyBars: List<Float> = List(7) { 0f },
) {
    val hasData: Boolean
        get() = totalDurationMs > 0L || playCount > 0
}

object ListeningStatsCalculator {

    private const val DAY_MS = 24L * 60L * 60L * 1_000L

    fun computeSnapshot(
        events: List<ListeningEvent>,
        range: StatsTimeRange,
        tracksById: Map<Long, UiTrack>,
        albumsByKey: Map<String, UiAlbum>,
        artistsByName: Map<String, UiArtist>,
        nowMs: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): ListeningStatsSnapshot {
        val cutoffMs = when (range) {
            StatsTimeRange.WEEK -> nowMs - 7L * DAY_MS
            StatsTimeRange.MONTH -> nowMs - 30L * DAY_MS
            StatsTimeRange.ALL_TIME -> Long.MIN_VALUE
        }
        val filtered = events.filter { it.playedAtMs >= cutoffMs }
        val streakDays = computeStreakDays(events = events, nowMs = nowMs, zoneId = zoneId)
        val dailyActivity = computeDailyActivity(
            events = events,
            dayCount = 7,
            nowMs = nowMs,
            zoneId = zoneId,
        )

        if (filtered.isEmpty()) {
            return ListeningStatsSnapshot(
                range = range,
                currentStreakDays = streakDays,
                dailyActivity = dailyActivity,
            )
        }

        val totalDurationMs = filtered.sumOf { it.durationListenedMs.coerceAtLeast(0L) }
        val completedCount = filtered.count { it.completed }
        val totalPlays = if (completedCount > 0) completedCount else filtered.size

        val uniqueTracks = filtered.map { it.trackId?.toString() ?: "${it.albumKey}::${it.trackTitle}" }.distinct().size
        val uniqueArtists = filtered.map { it.artistName.lowercase(Locale.ROOT) }.distinct().size

        val topTracks = filtered
            .groupBy { it.trackId?.toString() ?: "${it.albumKey}::${it.trackTitle.lowercase(Locale.ROOT)}" }
            .values
            .map { group ->
                val latest = group.maxBy { it.playedAtMs }
                val resolvedTrack = latest.trackId?.let { tracksById[it] }
                val plays = group.count { it.completed }.takeIf { it > 0 } ?: group.size
                RankedTrackStat(
                    trackId = resolvedTrack?.id ?: latest.trackId,
                    title = resolvedTrack?.title ?: latest.trackTitle,
                    artist = resolvedTrack?.artist ?: latest.artistName,
                    albumKey = latest.albumKey,
                    playCount = plays,
                    totalDurationMs = group.sumOf { it.durationListenedMs.coerceAtLeast(0L) },
                    track = resolvedTrack,
                )
            }
            .sortedWith(
                compareByDescending<RankedTrackStat> { it.playCount }
                    .thenByDescending { it.totalDurationMs }
                    .thenBy(String.CASE_INSENSITIVE_ORDER) { it.title },
            )
            .take(10)

        val topAlbums = filtered
            .groupBy { it.albumKey }
            .values
            .map { group ->
                val latest = group.maxBy { it.playedAtMs }
                val resolvedAlbum = albumsByKey[latest.albumKey]
                val plays = group.count { it.completed }.takeIf { it > 0 } ?: group.size
                RankedAlbumStat(
                    albumKey = latest.albumKey,
                    title = resolvedAlbum?.title ?: latest.albumTitle,
                    artist = resolvedAlbum?.artist ?: latest.artistName,
                    playCount = plays,
                    totalDurationMs = group.sumOf { it.durationListenedMs.coerceAtLeast(0L) },
                    album = resolvedAlbum,
                )
            }
            .sortedWith(
                compareByDescending<RankedAlbumStat> { it.totalDurationMs }
                    .thenByDescending { it.playCount }
                    .thenBy(String.CASE_INSENSITIVE_ORDER) { it.title },
            )
            .take(6)

        val topArtists = filtered
            .groupBy { it.artistName.trim().lowercase(Locale.ROOT) }
            .values
            .map { group ->
                val latest = group.maxBy { it.playedAtMs }
                val resolvedArtist = artistsByName[latest.artistName]
                    ?: artistsByName.entries.firstOrNull { it.key.equals(latest.artistName, ignoreCase = true) }?.value
                val plays = group.count { it.completed }.takeIf { it > 0 } ?: group.size
                RankedArtistStat(
                    name = resolvedArtist?.name ?: latest.artistName,
                    playCount = plays,
                    totalDurationMs = group.sumOf { it.durationListenedMs.coerceAtLeast(0L) },
                    artist = resolvedArtist,
                )
            }
            .sortedWith(
                compareByDescending<RankedArtistStat> { it.totalDurationMs }
                    .thenByDescending { it.playCount }
                    .thenBy(String.CASE_INSENSITIVE_ORDER) { it.name },
            )
            .take(6)

        return ListeningStatsSnapshot(
            range = range,
            totalDurationMs = totalDurationMs,
            totalPlays = totalPlays,
            uniqueTracksCount = uniqueTracks,
            uniqueArtistsCount = uniqueArtists,
            currentStreakDays = streakDays,
            dailyActivity = dailyActivity,
            topTracks = topTracks,
            topAlbums = topAlbums,
            topArtists = topArtists,
        )
    }

    fun computeHomeSummary(
        events: List<ListeningEvent>,
        tracksById: Map<Long, UiTrack>,
        albumsByKey: Map<String, UiAlbum>,
        artistsByName: Map<String, UiArtist>,
        nowMs: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): HomeListeningSummary {
        val weekly = computeSnapshot(
            events = events,
            range = StatsTimeRange.WEEK,
            tracksById = tracksById,
            albumsByKey = albumsByKey,
            artistsByName = artistsByName,
            nowMs = nowMs,
            zoneId = zoneId,
        )
        val active = if (weekly.hasData) {
            weekly
        } else {
            computeSnapshot(
                events = events,
                range = StatsTimeRange.ALL_TIME,
                tracksById = tracksById,
                albumsByKey = albumsByKey,
                artistsByName = artistsByName,
                nowMs = nowMs,
                zoneId = zoneId,
            )
        }
        val periodLabel = if (weekly.hasData) "This week" else "All time"
        val maxDayDuration = active.dailyActivity.maxOfOrNull { it.durationMs } ?: 0L
        val bars = active.dailyActivity.map { bucket ->
            if (maxDayDuration > 0L) {
                (bucket.durationMs.toFloat() / maxDayDuration.toFloat()).coerceIn(0f, 1f)
            } else {
                0f
            }
        }
        val topArtist = active.topArtists.firstOrNull()
        val topAlbum = active.topAlbums.firstOrNull()
        val topTrack = active.topTracks.firstOrNull()
        val artworkModel = topArtist?.artist?.artworkModel
            ?: topAlbum?.album?.artworkModel
            ?: topTrack?.track?.artworkModel
        val artworkPalette = topArtist?.artist?.artworkPalette
            ?: topAlbum?.album?.artworkPalette
            ?: topTrack?.track?.artworkPalette
            ?: SonoArtworkPalettes.MidnightSignal

        return HomeListeningSummary(
            periodLabel = periodLabel,
            totalDurationMs = active.totalDurationMs,
            playCount = active.totalPlays,
            currentStreakDays = active.currentStreakDays,
            topArtistName = topArtist?.name,
            topArtworkModel = artworkModel,
            topArtworkPalette = artworkPalette,
            dailyBars = bars.ifEmpty { List(7) { 0f } },
        )
    }

    internal fun computeStreakDays(
        events: List<ListeningEvent>,
        nowMs: Long,
        zoneId: ZoneId,
    ): Int {
        if (events.isEmpty()) return 0
        val activeDates = events
            .map { Instant.ofEpochMilli(it.playedAtMs).atZone(zoneId).toLocalDate() }
            .toSet()

        val today = Instant.ofEpochMilli(nowMs).atZone(zoneId).toLocalDate()
        var cursor: LocalDate = when {
            today in activeDates -> today
            today.minusDays(1) in activeDates -> today.minusDays(1)
            else -> return 0
        }
        var streak = 0
        while (cursor in activeDates) {
            streak += 1
            cursor = cursor.minusDays(1)
        }
        return streak
    }

    private fun computeDailyActivity(
        events: List<ListeningEvent>,
        dayCount: Int,
        nowMs: Long,
        zoneId: ZoneId,
    ): List<DailyListeningBucket> {
        val today = Instant.ofEpochMilli(nowMs).atZone(zoneId).toLocalDate()
        val startDate = today.minusDays((dayCount - 1).toLong())
        val byDate = events
            .groupBy { Instant.ofEpochMilli(it.playedAtMs).atZone(zoneId).toLocalDate() }

        return (0 until dayCount).map { offset ->
            val date = startDate.plusDays(offset.toLong())
            val dayEvents = byDate[date].orEmpty()
            val label = date.dayOfWeek.getDisplayName(TextStyle.NARROW, Locale.getDefault())
            DailyListeningBucket(
                dayLabel = label,
                durationMs = dayEvents.sumOf { it.durationListenedMs.coerceAtLeast(0L) },
                playCount = dayEvents.count { it.completed }.takeIf { it > 0 } ?: dayEvents.size,
            )
        }
    }
}

fun formatListeningDuration(durationMs: Long): String {
    val totalMinutes = (durationMs.coerceAtLeast(0L) / 60_000L)
    val hours = totalMinutes / 60L
    val minutes = totalMinutes % 60L
    return when {
        hours > 0L && minutes > 0L -> "${hours}h ${minutes}m"
        hours > 0L -> "${hours}h"
        totalMinutes > 0L -> "${totalMinutes}m"
        durationMs > 0L -> "<1m"
        else -> "0m"
    }
}
