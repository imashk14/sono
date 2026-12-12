package dev.imashk.sono.core.ui.model

import androidx.compose.runtime.Immutable
import dev.imashk.sono.core.model.ListeningEvent
import java.time.DayOfWeek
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

enum class DayPart(
    val label: String,
    val shortLabel: String,
    val hourRangeLabel: String,
) {
    MORNING(
        label = "Morning",
        shortLabel = "Morning",
        hourRangeLabel = "5 AM – 12 PM",
    ),
    AFTERNOON(
        label = "Afternoon",
        shortLabel = "Afternoon",
        hourRangeLabel = "12 PM – 5 PM",
    ),
    EVENING(
        label = "Evening",
        shortLabel = "Evening",
        hourRangeLabel = "5 PM – 10 PM",
    ),
    LATE_NIGHT(
        label = "Late Night",
        shortLabel = "Night",
        hourRangeLabel = "10 PM – 5 AM",
    );

    companion object {
        fun fromHour(hour: Int): DayPart = when (hour) {
            in 5..11 -> MORNING
            in 12..16 -> AFTERNOON
            in 17..21 -> EVENING
            else -> LATE_NIGHT
        }
    }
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
data class RankedGenreStat(
    val name: String,
    val playCount: Int,
    val totalDurationMs: Long,
    val percentage: Float,
)

@Immutable
data class RankedPlaylistStat(
    val playlistId: Long?,
    val name: String,
    val playCount: Int,
    val totalDurationMs: Long,
    val playlist: UiPlaylist?,
)

@Immutable
data class DayPartStat(
    val dayPart: DayPart,
    val totalDurationMs: Long,
    val playCount: Int,
    val share: Float,
)

@Immutable
data class HourlyListeningBucket(
    val hour: Int,
    val totalDurationMs: Long,
    val playCount: Int,
)

@Immutable
data class TimeOfDayPatterns(
    val dayParts: List<DayPartStat> = emptyList(),
    val hourlyBuckets: List<HourlyListeningBucket> = emptyList(),
    val peakDayPart: DayPart? = null,
    val peakDayOfWeek: DayOfWeek? = null,
    val peakSlotLabel: String? = null,
) {
    val hasData: Boolean
        get() = peakDayPart != null
}

@Immutable
data class AutoTimePlaylist(
    val slotKey: String,
    val title: String,
    val subtitle: String,
    val dayOfWeek: DayOfWeek?,
    val dayPart: DayPart,
    val isCurrentSlot: Boolean,
    val trackIds: List<Long>,
    val tracks: List<UiTrack>,
    val totalPlaysInSlot: Int,
    val totalDurationInSlotMs: Long,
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
    val topGenres: List<RankedGenreStat> = emptyList(),
    val topPlaylists: List<RankedPlaylistStat> = emptyList(),
    val timeOfDay: TimeOfDayPatterns = TimeOfDayPatterns(),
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
    private const val COMPLETION_BONUS_MS = 30_000L
    private const val MIN_DISTINCT_TRACKS_FOR_AUTO_MIX = 2
    private const val MAX_TRACKS_PER_AUTO_MIX = 25
    private const val MAX_SPECIFIC_AUTO_MIXES = 6
    private const val MAX_FALLBACK_AUTO_MIXES = 4

    fun computeSnapshot(
        events: List<ListeningEvent>,
        range: StatsTimeRange,
        tracksById: Map<Long, UiTrack>,
        albumsByKey: Map<String, UiAlbum>,
        artistsByName: Map<String, UiArtist>,
        playlistsById: Map<Long, UiPlaylist> = emptyMap(),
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

        val topGenres = computeTopGenres(
            events = filtered,
            tracksById = tracksById,
        )

        val topPlaylists = computeTopPlaylists(
            events = filtered,
            playlistsById = playlistsById,
        )

        val timeOfDay = computeTimeOfDayPatterns(
            events = filtered,
            zoneId = zoneId,
        )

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
            topGenres = topGenres,
            topPlaylists = topPlaylists,
            timeOfDay = timeOfDay,
        )
    }

    private class GenreAccumulator(
        var displayName: String,
        var totalDurationMs: Long = 0L,
        var completedPlays: Int = 0,
        var eventCount: Int = 0,
    )

    private fun computeTopGenres(
        events: List<ListeningEvent>,
        tracksById: Map<Long, UiTrack>,
    ): List<RankedGenreStat> {
        val byKey = LinkedHashMap<String, GenreAccumulator>()
        for (event in events) {
            val resolvedGenres = event.trackId?.let { tracksById[it] }?.genres?.takeIf { it.isNotEmpty() }
                ?: event.genres
            if (resolvedGenres.isEmpty()) continue

            val seenForEvent = HashSet<String>()
            val duration = event.durationListenedMs.coerceAtLeast(0L)
            for (rawGenre in resolvedGenres) {
                val trimmed = rawGenre.trim()
                if (trimmed.isEmpty()) continue
                val key = trimmed.lowercase(Locale.ROOT)
                if (!seenForEvent.add(key)) continue

                val acc = byKey.getOrPut(key) { GenreAccumulator(displayName = trimmed) }
                acc.totalDurationMs += duration
                acc.eventCount += 1
                if (event.completed) {
                    acc.completedPlays += 1
                }
            }
        }
        if (byKey.isEmpty()) return emptyList()

        val totalGenreDuration = byKey.values.sumOf { it.totalDurationMs }.coerceAtLeast(1L)
        return byKey.values
            .map { acc ->
                val plays = acc.completedPlays.takeIf { it > 0 } ?: acc.eventCount
                RankedGenreStat(
                    name = acc.displayName,
                    playCount = plays,
                    totalDurationMs = acc.totalDurationMs,
                    percentage = (acc.totalDurationMs.toFloat() / totalGenreDuration.toFloat()).coerceIn(0f, 1f),
                )
            }
            .sortedWith(
                compareByDescending<RankedGenreStat> { it.totalDurationMs }
                    .thenByDescending { it.playCount }
                    .thenBy(String.CASE_INSENSITIVE_ORDER) { it.name },
            )
            .take(6)
    }

    private fun computeTopPlaylists(
        events: List<ListeningEvent>,
        playlistsById: Map<Long, UiPlaylist>,
    ): List<RankedPlaylistStat> {
        val playlistEvents = events.filter { it.playlistId != null || !it.playlistName.isNullOrBlank() }
        if (playlistEvents.isEmpty()) return emptyList()

        return playlistEvents
            .groupBy { event ->
                event.playlistId?.let { "id:$it" }
                    ?: "name:${event.playlistName!!.trim().lowercase(Locale.ROOT)}"
            }
            .values
            .map { group ->
                val latest = group.maxBy { it.playedAtMs }
                val resolvedPlaylist = latest.playlistId?.let { playlistsById[it] }
                val plays = group.count { it.completed }.takeIf { it > 0 } ?: group.size
                val resolvedName = resolvedPlaylist?.name
                    ?: latest.playlistName?.trim()?.takeIf { it.isNotEmpty() }
                    ?: "Playlist"
                RankedPlaylistStat(
                    playlistId = resolvedPlaylist?.id ?: latest.playlistId,
                    name = resolvedName,
                    playCount = plays,
                    totalDurationMs = group.sumOf { it.durationListenedMs.coerceAtLeast(0L) },
                    playlist = resolvedPlaylist,
                )
            }
            .sortedWith(
                compareByDescending<RankedPlaylistStat> { it.totalDurationMs }
                    .thenByDescending { it.playCount }
                    .thenBy(String.CASE_INSENSITIVE_ORDER) { it.name },
            )
            .take(6)
    }

    private fun computeTimeOfDayPatterns(
        events: List<ListeningEvent>,
        zoneId: ZoneId,
    ): TimeOfDayPatterns {
        if (events.isEmpty()) return TimeOfDayPatterns()

        val hourDurations = LongArray(24)
        val hourCompleted = IntArray(24)
        val hourTotal = IntArray(24)

        val dayPartDurations = LongArray(DayPart.entries.size)
        val dayPartCompleted = IntArray(DayPart.entries.size)
        val dayPartTotal = IntArray(DayPart.entries.size)

        val slotDurations = HashMap<Pair<DayOfWeek, DayPart>, Long>()

        for (event in events) {
            val zoned = Instant.ofEpochMilli(event.playedAtMs).atZone(zoneId)
            val hour = zoned.hour
            val dayPart = DayPart.fromHour(hour)
            val duration = event.durationListenedMs.coerceAtLeast(0L)

            hourDurations[hour] += duration
            hourTotal[hour] += 1
            if (event.completed) {
                hourCompleted[hour] += 1
            }

            dayPartDurations[dayPart.ordinal] += duration
            dayPartTotal[dayPart.ordinal] += 1
            if (event.completed) {
                dayPartCompleted[dayPart.ordinal] += 1
            }

            val slot = zoned.dayOfWeek to dayPart
            slotDurations[slot] = (slotDurations[slot] ?: 0L) + duration
        }

        val totalDuration = dayPartDurations.sum()
        val totalEvents = dayPartTotal.sum()
        if (totalEvents == 0) return TimeOfDayPatterns()

        val hourlyBuckets = (0 until 24).map { hour ->
            val plays = hourCompleted[hour].takeIf { it > 0 } ?: hourTotal[hour]
            HourlyListeningBucket(
                hour = hour,
                totalDurationMs = hourDurations[hour],
                playCount = plays,
            )
        }

        val dayPartStats = DayPart.entries.map { part ->
            val dur = dayPartDurations[part.ordinal]
            val plays = dayPartCompleted[part.ordinal].takeIf { it > 0 } ?: dayPartTotal[part.ordinal]
            val share = if (totalDuration > 0L) {
                (dur.toFloat() / totalDuration.toFloat()).coerceIn(0f, 1f)
            } else {
                (dayPartTotal[part.ordinal].toFloat() / totalEvents.toFloat()).coerceIn(0f, 1f)
            }
            DayPartStat(
                dayPart = part,
                totalDurationMs = dur,
                playCount = plays,
                share = share,
            )
        }

        val peakDayPart = dayPartStats
            .maxWithOrNull(
                compareBy<DayPartStat> { it.totalDurationMs }
                    .thenBy { it.playCount },
            )
            ?.takeIf { it.totalDurationMs > 0L || it.playCount > 0 }
            ?.dayPart

        val peakSlot = slotDurations.entries
            .maxByOrNull { it.value }
            ?.key

        val peakSlotLabel = peakSlot?.let { (dayOfWeek, part) ->
            val dayName = dayOfWeek.getDisplayName(TextStyle.FULL, Locale.ENGLISH)
            val partPlural = when (part) {
                DayPart.MORNING -> "mornings"
                DayPart.AFTERNOON -> "afternoons"
                DayPart.EVENING -> "evenings"
                DayPart.LATE_NIGHT -> "late nights"
            }
            "$dayName $partPlural"
        }

        return TimeOfDayPatterns(
            dayParts = dayPartStats,
            hourlyBuckets = hourlyBuckets,
            peakDayPart = peakDayPart,
            peakDayOfWeek = peakSlot?.first,
            peakSlotLabel = peakSlotLabel,
        )
    }

    private class TrackSlotScore(
        val track: UiTrack,
        var weightedScore: Double = 0.0,
        var totalDurationMs: Long = 0L,
        var completedPlays: Int = 0,
        var eventCount: Int = 0,
        var latestPlayedAtMs: Long = 0L,
    )

    fun computeAutoTimePlaylists(
        events: List<ListeningEvent>,
        tracksById: Map<Long, UiTrack>,
        nowMs: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): List<AutoTimePlaylist> {
        if (events.isEmpty() || tracksById.isEmpty()) return emptyList()

        val nowZoned = Instant.ofEpochMilli(nowMs).atZone(zoneId)
        val currentDayOfWeek = nowZoned.dayOfWeek
        val currentDayPart = DayPart.fromHour(nowZoned.hour)

        val specificScores = HashMap<Pair<DayOfWeek, DayPart>, HashMap<Long, TrackSlotScore>>()
        val specificSlotStats = HashMap<Pair<DayOfWeek, DayPart>, LongArray>() // [0]=duration, [1]=plays

        val generalScores = HashMap<DayPart, HashMap<Long, TrackSlotScore>>()
        val generalSlotStats = HashMap<DayPart, LongArray>()

        for (event in events) {
            val trackId = event.trackId ?: continue
            val track = tracksById[trackId] ?: continue

            val zoned = Instant.ofEpochMilli(event.playedAtMs).atZone(zoneId)
            val dayOfWeek = zoned.dayOfWeek
            val dayPart = DayPart.fromHour(zoned.hour)

            val ageDays = ((nowMs - event.playedAtMs).coerceAtLeast(0L) / DAY_MS)
            val recencyWeight = when {
                ageDays <= 30L -> 1.5
                ageDays <= 90L -> 1.0
                else -> 0.7
            }
            val duration = event.durationListenedMs.coerceAtLeast(0L)
            val baseScore = duration.toDouble() + if (event.completed) COMPLETION_BONUS_MS.toDouble() else 0.0
            val weighted = baseScore * recencyWeight

            val specificKey = dayOfWeek to dayPart
            val specificTrackMap = specificScores.getOrPut(specificKey) { HashMap() }
            val specificEntry = specificTrackMap.getOrPut(trackId) { TrackSlotScore(track = track) }
            specificEntry.weightedScore += weighted
            specificEntry.totalDurationMs += duration
            specificEntry.eventCount += 1
            if (event.completed) specificEntry.completedPlays += 1
            if (event.playedAtMs > specificEntry.latestPlayedAtMs) {
                specificEntry.latestPlayedAtMs = event.playedAtMs
            }

            val specificAgg = specificSlotStats.getOrPut(specificKey) { LongArray(2) }
            specificAgg[0] += duration
            specificAgg[1] += if (event.completed) 1L else 0L

            val generalTrackMap = generalScores.getOrPut(dayPart) { HashMap() }
            val generalEntry = generalTrackMap.getOrPut(trackId) { TrackSlotScore(track = track) }
            generalEntry.weightedScore += weighted
            generalEntry.totalDurationMs += duration
            generalEntry.eventCount += 1
            if (event.completed) generalEntry.completedPlays += 1
            if (event.playedAtMs > generalEntry.latestPlayedAtMs) {
                generalEntry.latestPlayedAtMs = event.playedAtMs
            }

            val generalAgg = generalSlotStats.getOrPut(dayPart) { LongArray(2) }
            generalAgg[0] += duration
            generalAgg[1] += if (event.completed) 1L else 0L
        }

        val specificPlaylists = specificScores.entries
            .filter { (_, trackMap) -> trackMap.size >= MIN_DISTINCT_TRACKS_FOR_AUTO_MIX }
            .map { (slot, trackMap) ->
                val (dayOfWeek, dayPart) = slot
                val rankedTracks = rankTracksForSlot(trackMap.values)
                val stats = specificSlotStats[slot] ?: LongArray(2)
                val totalEventsInSlot = trackMap.values.sumOf { it.eventCount }
                val totalPlays = stats[1].toInt().takeIf { it > 0 } ?: totalEventsInSlot
                val dayName = dayOfWeek.getDisplayName(TextStyle.FULL, Locale.ENGLISH)
                val isCurrent = dayOfWeek == currentDayOfWeek && dayPart == currentDayPart
                AutoTimePlaylist(
                    slotKey = "${dayOfWeek.name}_${dayPart.name}",
                    title = "$dayName ${dayPart.label}",
                    subtitle = "${dayPart.hourRangeLabel} · Most played on ${dayName}s",
                    dayOfWeek = dayOfWeek,
                    dayPart = dayPart,
                    isCurrentSlot = isCurrent,
                    trackIds = rankedTracks.map { it.id },
                    tracks = rankedTracks,
                    totalPlaysInSlot = totalPlays,
                    totalDurationInSlotMs = stats[0],
                )
            }
            .sortedWith(
                compareByDescending<AutoTimePlaylist> { it.isCurrentSlot }
                    .thenByDescending { it.totalDurationInSlotMs }
                    .thenByDescending { it.totalPlaysInSlot },
            )
            .take(MAX_SPECIFIC_AUTO_MIXES)

        if (specificPlaylists.isNotEmpty()) {
            return specificPlaylists
        }

        return generalScores.entries
            .filter { (_, trackMap) -> trackMap.size >= MIN_DISTINCT_TRACKS_FOR_AUTO_MIX }
            .map { (dayPart, trackMap) ->
                val rankedTracks = rankTracksForSlot(trackMap.values)
                val stats = generalSlotStats[dayPart] ?: LongArray(2)
                val totalEventsInSlot = trackMap.values.sumOf { it.eventCount }
                val totalPlays = stats[1].toInt().takeIf { it > 0 } ?: totalEventsInSlot
                val isCurrent = dayPart == currentDayPart
                AutoTimePlaylist(
                    slotKey = "ANY_${dayPart.name}",
                    title = "${dayPart.label} Mix",
                    subtitle = "${dayPart.hourRangeLabel} · Based on your ${dayPart.label.lowercase(Locale.ROOT)} plays",
                    dayOfWeek = null,
                    dayPart = dayPart,
                    isCurrentSlot = isCurrent,
                    trackIds = rankedTracks.map { it.id },
                    tracks = rankedTracks,
                    totalPlaysInSlot = totalPlays,
                    totalDurationInSlotMs = stats[0],
                )
            }
            .sortedWith(
                compareByDescending<AutoTimePlaylist> { it.isCurrentSlot }
                    .thenByDescending { it.totalDurationInSlotMs }
                    .thenByDescending { it.totalPlaysInSlot },
            )
            .take(MAX_FALLBACK_AUTO_MIXES)
    }

    private fun rankTracksForSlot(entries: Collection<TrackSlotScore>): List<UiTrack> =
        entries
            .sortedWith(
                compareByDescending<TrackSlotScore> { it.weightedScore }
                    .thenByDescending { it.completedPlays.takeIf { c -> c > 0 } ?: it.eventCount }
                    .thenByDescending { it.latestPlayedAtMs }
                    .thenBy(String.CASE_INSENSITIVE_ORDER) { it.track.title },
            )
            .take(MAX_TRACKS_PER_AUTO_MIX)
            .map { it.track }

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
