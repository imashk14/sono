package dev.imashk.sono.core.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.window.core.layout.WindowSizeClass
import dev.imashk.sono.core.ui.components.PlaylistArtworkContent
import dev.imashk.sono.core.ui.components.TrackArtwork
import dev.imashk.sono.core.ui.components.segmentedListItemShape
import dev.imashk.sono.core.ui.model.AutoTimePlaylist
import dev.imashk.sono.core.ui.model.DailyListeningBucket
import dev.imashk.sono.core.ui.model.DayPartStat
import dev.imashk.sono.core.ui.model.HourlyListeningBucket
import dev.imashk.sono.core.ui.model.ListeningStatsCalculator
import dev.imashk.sono.core.ui.model.ListeningStatsSnapshot
import dev.imashk.sono.core.ui.model.RankedAlbumStat
import dev.imashk.sono.core.ui.model.RankedArtistStat
import dev.imashk.sono.core.ui.model.RankedGenreStat
import dev.imashk.sono.core.ui.model.RankedPlaylistStat
import dev.imashk.sono.core.ui.model.RankedTrackStat
import dev.imashk.sono.core.ui.model.SonoArtworkPalettes
import dev.imashk.sono.core.ui.model.SonoUiState
import dev.imashk.sono.core.ui.model.StatsTimeRange
import dev.imashk.sono.core.ui.model.TimeOfDayPatterns
import dev.imashk.sono.core.ui.model.formatListeningDuration
import dev.imashk.sono.core.ui.theme.LocalSonoBottomPadding
import dev.imashk.sono.core.ui.theme.SonoSpacing
import java.io.File
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ListeningStatsScreen(
    uiState: SonoUiState,
    onBackClick: () -> Unit,
    onTrackClick: (Long) -> Unit,
    onAlbumClick: (String) -> Unit,
    onArtistClick: (String) -> Unit,
    modifier: Modifier = Modifier,
    onTrackLongClick: (Long) -> Unit = {},
    onPlaylistClick: (Long) -> Unit = {},
    onAutoPlaylistClick: (String) -> Unit = {},
    onPlayAutoPlaylist: (String) -> Unit = {},
    onGenreClick: (String) -> Unit = {},
) {
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val bottomClearance = LocalSonoBottomPadding.current
    val isMediumOrWider = currentWindowAdaptiveInfoV2().windowSizeClass.isWidthAtLeastBreakpoint(
        WindowSizeClass.WIDTH_DP_MEDIUM_LOWER_BOUND,
    )
    val horizontalMargin = if (isMediumOrWider) SonoSpacing.xl else SonoSpacing.lg

    var selectedRange by rememberSaveable { mutableStateOf(StatsTimeRange.WEEK) }

    val tracksById = remember(uiState.tracks) { uiState.tracks.associateBy { it.id } }
    val albumsByKey = remember(uiState.albums) { uiState.albums.associateBy { it.albumKey } }
    val artistsByName = remember(uiState.artists) { uiState.artists.associateBy { it.name } }
    val playlistsById = remember(uiState.playlists) { uiState.playlists.associateBy { it.id } }

    val snapshot = remember(
        uiState.listeningEvents,
        selectedRange,
        tracksById,
        albumsByKey,
        artistsByName,
        playlistsById,
    ) {
        ListeningStatsCalculator.computeSnapshot(
            events = uiState.listeningEvents,
            range = selectedRange,
            tracksById = tracksById,
            albumsByKey = albumsByKey,
            artistsByName = artistsByName,
            playlistsById = playlistsById,
        )
    }

    val backButtonShapes = IconButtonDefaults.shapes(
        shape = CircleShape,
        pressedShape = RoundedCornerShape(12.dp),
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = SonoSpacing.maxContentWidth)
                .fillMaxSize(),
            contentPadding = PaddingValues(
                start = horizontalMargin,
                end = horizontalMargin,
                top = statusBarTop + SonoSpacing.md,
                bottom = navBarBottom + bottomClearance,
            ),
        ) {
            item(key = "stats_header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(SonoSpacing.sm),
                ) {
                    FilledTonalIconButton(
                        onClick = onBackClick,
                        shapes = backButtonShapes,
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                        ),
                        modifier = Modifier.size(48.dp),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back",
                        )
                    }
                    Text(
                        text = "Listening stats",
                        style = MaterialTheme.typography.headlineMediumEmphasized,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.semantics { heading() },
                    )
                }
                Spacer(modifier = Modifier.height(SonoSpacing.lg))
            }

            item(key = "range_selector") {
                StatsRangeToggleGroup(
                    selectedRange = selectedRange,
                    onRangeSelected = { selectedRange = it },
                )
                Spacer(modifier = Modifier.height(SonoSpacing.lg))
            }

            if (!snapshot.hasData) {
                item(key = "empty_stats") {
                    EmptyStatsCard(range = selectedRange)
                }
            } else {
                item(key = "hero_bento") {
                    StatsHeroBentoSection(
                        snapshot = snapshot,
                        onArtistClick = onArtistClick,
                    )
                    Spacer(modifier = Modifier.height(SonoSpacing.xl))
                }

                if (snapshot.timeOfDay.hasData) {
                    item(key = "time_of_day_patterns") {
                        TimeOfDayPatternsCard(timeOfDay = snapshot.timeOfDay)
                        Spacer(modifier = Modifier.height(SonoSpacing.xl))
                    }
                }

                if (uiState.autoTimePlaylists.isNotEmpty()) {
                    item(key = "time_of_day_mixes_header") {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp),
                            )
                            Text(
                                text = "Time-of-day mixes",
                                style = MaterialTheme.typography.titleLargeEmphasized,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.semantics { heading() },
                            )
                        }
                        Spacer(modifier = Modifier.height(SonoSpacing.md))
                    }

                    item(key = "time_of_day_mixes_row") {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(SonoSpacing.md),
                        ) {
                            items(
                                items = uiState.autoTimePlaylists,
                                key = { it.slotKey },
                            ) { mix ->
                                StatsAutoMixCard(
                                    mix = mix,
                                    onClick = { onAutoPlaylistClick(mix.slotKey) },
                                    onPlayClick = { onPlayAutoPlaylist(mix.slotKey) },
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(SonoSpacing.xl))
                    }
                }

                if (snapshot.topGenres.isNotEmpty()) {
                    item(key = "top_genres_header") {
                        Text(
                            text = "Top genres",
                            style = MaterialTheme.typography.titleLargeEmphasized,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.semantics { heading() },
                        )
                        Spacer(modifier = Modifier.height(SonoSpacing.md))
                    }

                    val maxGenreDuration = snapshot.topGenres.maxOf { it.totalDurationMs }.coerceAtLeast(1L)
                    itemsIndexed(
                        items = snapshot.topGenres,
                        key = { _, item -> "genre_${item.name}" },
                    ) { index, genreStat ->
                        RankedGenreRow(
                            rank = index + 1,
                            stat = genreStat,
                            fraction = (genreStat.totalDurationMs.toFloat() / maxGenreDuration.toFloat())
                                .coerceIn(0.08f, 1f),
                            shape = segmentedListItemShape(index, snapshot.topGenres.size),
                            onClick = { onGenreClick(genreStat.name) },
                        )
                        if (index < snapshot.topGenres.lastIndex) {
                            Spacer(modifier = Modifier.height(2.dp))
                        }
                    }

                    item(key = "top_genres_spacer") {
                        Spacer(modifier = Modifier.height(SonoSpacing.xl))
                    }
                }

                if (snapshot.topPlaylists.isNotEmpty()) {
                    item(key = "top_playlists_header") {
                        Text(
                            text = "Top playlists",
                            style = MaterialTheme.typography.titleLargeEmphasized,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.semantics { heading() },
                        )
                        Spacer(modifier = Modifier.height(SonoSpacing.md))
                    }

                    val maxPlaylistDuration = snapshot.topPlaylists.maxOf { it.totalDurationMs }.coerceAtLeast(1L)
                    itemsIndexed(
                        items = snapshot.topPlaylists,
                        key = { _, item -> "playlist_${item.playlistId ?: item.name}" },
                    ) { index, playlistStat ->
                        RankedPlaylistRow(
                            rank = index + 1,
                            stat = playlistStat,
                            fraction = (playlistStat.totalDurationMs.toFloat() / maxPlaylistDuration.toFloat())
                                .coerceIn(0.08f, 1f),
                            shape = segmentedListItemShape(index, snapshot.topPlaylists.size),
                            onClick = {
                                playlistStat.playlist?.id?.let(onPlaylistClick)
                            },
                        )
                        if (index < snapshot.topPlaylists.lastIndex) {
                            Spacer(modifier = Modifier.height(2.dp))
                        }
                    }

                    item(key = "top_playlists_spacer") {
                        Spacer(modifier = Modifier.height(SonoSpacing.xl))
                    }
                }

                if (snapshot.topArtists.isNotEmpty()) {
                    item(key = "top_artists_header") {
                        Text(
                            text = "Top artists",
                            style = MaterialTheme.typography.titleLargeEmphasized,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.semantics { heading() },
                        )
                        Spacer(modifier = Modifier.height(SonoSpacing.md))
                    }

                    val maxArtistDuration = snapshot.topArtists.maxOf { it.totalDurationMs }.coerceAtLeast(1L)
                    itemsIndexed(
                        items = snapshot.topArtists,
                        key = { _, item -> "artist_${item.name}" },
                    ) { index, artistStat ->
                        RankedArtistRow(
                            rank = index + 1,
                            stat = artistStat,
                            fraction = (artistStat.totalDurationMs.toFloat() / maxArtistDuration.toFloat())
                                .coerceIn(0.08f, 1f),
                            shape = segmentedListItemShape(index, snapshot.topArtists.size),
                            onClick = {
                                if (artistStat.artist != null) {
                                    onArtistClick(artistStat.artist.name)
                                }
                            },
                        )
                        if (index < snapshot.topArtists.lastIndex) {
                            Spacer(modifier = Modifier.height(2.dp))
                        }
                    }

                    item(key = "top_artists_spacer") {
                        Spacer(modifier = Modifier.height(SonoSpacing.xl))
                    }
                }

                if (snapshot.topAlbums.isNotEmpty()) {
                    item(key = "top_albums_header") {
                        Text(
                            text = "Top albums",
                            style = MaterialTheme.typography.titleLargeEmphasized,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.semantics { heading() },
                        )
                        Spacer(modifier = Modifier.height(SonoSpacing.md))
                    }

                    val maxAlbumDuration = snapshot.topAlbums.maxOf { it.totalDurationMs }.coerceAtLeast(1L)
                    itemsIndexed(
                        items = snapshot.topAlbums,
                        key = { _, item -> "album_${item.albumKey}" },
                    ) { index, albumStat ->
                        RankedAlbumRow(
                            rank = index + 1,
                            stat = albumStat,
                            fraction = (albumStat.totalDurationMs.toFloat() / maxAlbumDuration.toFloat())
                                .coerceIn(0.08f, 1f),
                            shape = segmentedListItemShape(index, snapshot.topAlbums.size),
                            onClick = {
                                if (albumStat.album != null) {
                                    onAlbumClick(albumStat.album.albumKey)
                                }
                            },
                        )
                        if (index < snapshot.topAlbums.lastIndex) {
                            Spacer(modifier = Modifier.height(2.dp))
                        }
                    }

                    item(key = "top_albums_spacer") {
                        Spacer(modifier = Modifier.height(SonoSpacing.xl))
                    }
                }

                if (snapshot.topTracks.isNotEmpty()) {
                    item(key = "top_tracks_header") {
                        Text(
                            text = "Top songs",
                            style = MaterialTheme.typography.titleLargeEmphasized,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.semantics { heading() },
                        )
                        Spacer(modifier = Modifier.height(SonoSpacing.md))
                    }

                    val maxTrackPlays = snapshot.topTracks.maxOf { it.playCount }.coerceAtLeast(1)
                    itemsIndexed(
                        items = snapshot.topTracks,
                        key = { _, item -> "track_${item.trackId ?: item.title}_${item.albumKey}" },
                    ) { index, trackStat ->
                        RankedTrackRow(
                            rank = index + 1,
                            stat = trackStat,
                            fraction = (trackStat.playCount.toFloat() / maxTrackPlays.toFloat())
                                .coerceIn(0.08f, 1f),
                            shape = segmentedListItemShape(index, snapshot.topTracks.size),
                            onClick = {
                                trackStat.track?.id?.let(onTrackClick)
                            },
                            onLongClick = trackStat.track?.id?.let { id ->
                                { onTrackLongClick(id) }
                            },
                        )
                        if (index < snapshot.topTracks.lastIndex) {
                            Spacer(modifier = Modifier.height(2.dp))
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun StatsRangeToggleGroup(
    selectedRange: StatsTimeRange,
    onRangeSelected: (StatsTimeRange) -> Unit,
    modifier: Modifier = Modifier,
) {
    val ranges = StatsTimeRange.entries
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ranges.forEachIndexed { index, range ->
            val selected = range == selectedRange
            val shapes = when (index) {
                0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                ranges.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
            }
            ToggleButton(
                checked = selected,
                onCheckedChange = { onRangeSelected(range) },
                shapes = shapes,
                colors = ToggleButtonDefaults.colors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    checkedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                    checkedContentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                ),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                modifier = Modifier
                    .weight(1f)
                    .semantics { role = Role.RadioButton },
            ) {
                Text(
                    text = range.label,
                    style = if (selected) {
                        MaterialTheme.typography.labelLargeEmphasized
                    } else {
                        MaterialTheme.typography.labelLarge
                    },
                    maxLines = 1,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun StatsHeroBentoSection(
    snapshot: ListeningStatsSnapshot,
    onArtistClick: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val playsLabel = if (snapshot.totalPlays == 1) "1 play" else "${snapshot.totalPlays} plays"
    val songsLabel = if (snapshot.uniqueTracksCount == 1) "1 song" else "${snapshot.uniqueTracksCount} songs"
    val artistsLabel = if (snapshot.uniqueArtistsCount == 1) "1 artist" else "${snapshot.uniqueArtistsCount} artists"

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(SonoSpacing.sm),
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(SonoSpacing.lg),
            ) {
                Text(
                    text = "Time listened · ${snapshot.range.label}",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = formatListeningDuration(snapshot.totalDurationMs),
                    style = MaterialTheme.typography.displayMediumEmphasized,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "$playsLabel · $songsLabel · $artistsLabel",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.82f),
                )

                if (snapshot.dailyActivity.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(SonoSpacing.lg))
                    WeeklyActivityBars(
                        buckets = snapshot.dailyActivity,
                        barColor = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.12f),
                        labelColor = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.72f),
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(SonoSpacing.sm),
        ) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = 128.dp),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(SonoSpacing.md),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.LocalFireDepartment,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = "Streak",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f),
                        )
                    }
                    Spacer(modifier = Modifier.height(SonoSpacing.md))
                    Text(
                        text = if (snapshot.currentStreakDays == 1) {
                            "1 day"
                        } else {
                            "${snapshot.currentStreakDays} days"
                        },
                        style = MaterialTheme.typography.headlineMediumEmphasized,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                    Text(
                        text = if (snapshot.currentStreakDays > 0) "Active streak" else "Listen today",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.78f),
                    )
                }
            }

            val topArtist = snapshot.topArtists.firstOrNull()
            val emblemShape = MaterialShapes.Cookie9Sided.toShape()
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.tertiaryContainer,
                contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                modifier = Modifier
                    .weight(1.25f)
                    .defaultMinSize(minHeight = 128.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .clickable(enabled = topArtist?.artist != null) {
                        topArtist?.artist?.name?.let(onArtistClick)
                    },
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(SonoSpacing.md),
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = "#1 Artist",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.8f),
                            )
                            if (topArtist?.artist != null) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.72f),
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                        if (topArtist != null) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(emblemShape)
                                    .background(MaterialTheme.colorScheme.tertiary.copy(alpha = 0.2f)),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (topArtist.artist != null) {
                                    val portraitModel = remember(
                                        topArtist.artist.imageFilePath,
                                        topArtist.artist.artworkModel,
                                    ) {
                                        topArtist.artist.imageFilePath?.let(::File)
                                            ?: topArtist.artist.artworkModel
                                    }
                                    TrackArtwork(
                                        palette = topArtist.artist.artworkPalette,
                                        artworkModel = portraitModel,
                                        contentDescription = null,
                                        cornerRadius = 0.dp,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Rounded.Person,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(SonoSpacing.sm))
                    Text(
                        text = topArtist?.name ?: "—",
                        style = MaterialTheme.typography.titleLargeEmphasized,
                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = topArtist?.let {
                            val plays = if (it.playCount == 1) "1 play" else "${it.playCount} plays"
                            "$plays · ${formatListeningDuration(it.totalDurationMs)}"
                        } ?: "No plays yet",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.78f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun WeeklyActivityBars(
    buckets: List<DailyListeningBucket>,
    barColor: Color,
    trackColor: Color,
    labelColor: Color,
    modifier: Modifier = Modifier,
) {
    val maxDuration = buckets.maxOfOrNull { it.durationMs }?.coerceAtLeast(1L) ?: 1L
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(92.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        buckets.forEach { bucket ->
            val targetFraction = if (bucket.durationMs > 0L) {
                (bucket.durationMs.toFloat() / maxDuration.toFloat()).coerceIn(0.14f, 1f)
            } else {
                0.08f
            }
            val animatedFraction by animateFloatAsState(
                targetValue = targetFraction,
                animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
                label = "dailyActivityBar",
            )
            val minutesLabel = when {
                bucket.durationMs >= 60_000L -> "${bucket.durationMs / 60_000L}m"
                bucket.durationMs > 0L -> "<1m"
                else -> ""
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Bottom,
            ) {
                Text(
                    text = minutesLabel,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFeatureSettings = "tnum",
                    ),
                    color = labelColor,
                    maxLines = 1,
                    softWrap = false,
                )
                Spacer(modifier = Modifier.height(4.dp))
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .fillMaxHeight(animatedFraction)
                            .clip(CircleShape)
                            .background(if (bucket.durationMs > 0L) barColor else trackColor),
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = bucket.dayLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = labelColor,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun RankedArtistRow(
    rank: Int,
    stat: RankedArtistStat,
    fraction: Float,
    shape: androidx.compose.ui.graphics.Shape,
    onClick: () -> Unit,
) {
    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .clickable(enabled = stat.artist != null, onClick = onClick),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = SonoSpacing.md, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SonoSpacing.md),
        ) {
            Text(
                text = "$rank",
                style = MaterialTheme.typography.titleMediumEmphasized,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.width(22.dp),
                textAlign = TextAlign.Center,
            )
            val portraitModel = remember(stat.artist?.imageFilePath, stat.artist?.artworkModel) {
                stat.artist?.imageFilePath?.let(::File) ?: stat.artist?.artworkModel
            }
            TrackArtwork(
                palette = stat.artist?.artworkPalette ?: SonoArtworkPalettes.forKey(stat.name),
                artworkModel = portraitModel,
                contentDescription = "${stat.name} artwork",
                cornerRadius = 999.dp,
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape),
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stat.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(modifier = Modifier.width(SonoSpacing.sm))
                    Text(
                        text = formatListeningDuration(stat.totalDurationMs),
                        style = MaterialTheme.typography.labelMediumEmphasized,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                ProportionalStatBar(fraction = fraction)
                Text(
                    text = if (stat.playCount == 1) "1 play" else "${stat.playCount} plays",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (stat.artist != null) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun RankedAlbumRow(
    rank: Int,
    stat: RankedAlbumStat,
    fraction: Float,
    shape: androidx.compose.ui.graphics.Shape,
    onClick: () -> Unit,
) {
    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .clickable(enabled = stat.album != null, onClick = onClick),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = SonoSpacing.md, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SonoSpacing.md),
        ) {
            Text(
                text = "$rank",
                style = MaterialTheme.typography.titleMediumEmphasized,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.width(22.dp),
                textAlign = TextAlign.Center,
            )
            TrackArtwork(
                palette = stat.album?.artworkPalette ?: SonoArtworkPalettes.forKey(stat.albumKey),
                artworkModel = stat.album?.artworkModel,
                contentDescription = "${stat.title} artwork",
                cornerRadius = 12.dp,
                modifier = Modifier.size(46.dp),
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stat.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(modifier = Modifier.width(SonoSpacing.sm))
                    Text(
                        text = formatListeningDuration(stat.totalDurationMs),
                        style = MaterialTheme.typography.labelMediumEmphasized,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                ProportionalStatBar(fraction = fraction)
                Text(
                    text = "${stat.artist} · ${if (stat.playCount == 1) "1 play" else "${stat.playCount} plays"}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (stat.album != null) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun RankedTrackRow(
    rank: Int,
    stat: RankedTrackStat,
    fraction: Float,
    shape: androidx.compose.ui.graphics.Shape,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
) {
    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .combinedClickable(
                enabled = stat.track != null,
                onClick = onClick,
                onLongClick = onLongClick,
            ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = SonoSpacing.md, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SonoSpacing.md),
        ) {
            Text(
                text = "$rank",
                style = MaterialTheme.typography.titleMediumEmphasized,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.width(22.dp),
                textAlign = TextAlign.Center,
            )
            TrackArtwork(
                palette = stat.track?.artworkPalette ?: SonoArtworkPalettes.forKey(stat.title),
                artworkModel = stat.track?.artworkModel,
                contentDescription = "${stat.title} artwork",
                cornerRadius = 12.dp,
                modifier = Modifier.size(46.dp),
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stat.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(modifier = Modifier.width(SonoSpacing.sm))
                    Text(
                        text = if (stat.playCount == 1) "1 play" else "${stat.playCount} plays",
                        style = MaterialTheme.typography.labelMediumEmphasized,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                ProportionalStatBar(fraction = fraction)
                Text(
                    text = "${stat.artist} · ${formatListeningDuration(stat.totalDurationMs)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (onLongClick != null && stat.track != null) {
                IconButton(
                    onClick = onLongClick,
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MoreVert,
                        contentDescription = "Track options",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun TimeOfDayPatternsCard(
    timeOfDay: TimeOfDayPatterns,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(SonoSpacing.lg),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Schedule,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        text = "When you listen",
                        style = MaterialTheme.typography.titleLargeEmphasized,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.semantics { heading() },
                    )
                }

                timeOfDay.peakDayPart?.let { peak ->
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Icon(
                                imageVector = peak.icon(),
                                contentDescription = null,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = peak.shortLabel,
                                style = MaterialTheme.typography.labelMediumEmphasized,
                            )
                        }
                    }
                }
            }

            timeOfDay.peakSlotLabel?.let { slotLabel ->
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Most active $slotLabel",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (timeOfDay.hourlyBuckets.isNotEmpty()) {
                Spacer(modifier = Modifier.height(SonoSpacing.lg))
                HourlyRhythmChart(buckets = timeOfDay.hourlyBuckets)
            }

            if (timeOfDay.dayParts.size >= 4) {
                Spacer(modifier = Modifier.height(SonoSpacing.lg))
                Column(verticalArrangement = Arrangement.spacedBy(SonoSpacing.sm)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(SonoSpacing.sm),
                    ) {
                        DayPartTile(
                            stat = timeOfDay.dayParts[0],
                            isPeak = timeOfDay.dayParts[0].dayPart == timeOfDay.peakDayPart,
                            modifier = Modifier.weight(1f),
                        )
                        DayPartTile(
                            stat = timeOfDay.dayParts[1],
                            isPeak = timeOfDay.dayParts[1].dayPart == timeOfDay.peakDayPart,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(SonoSpacing.sm),
                    ) {
                        DayPartTile(
                            stat = timeOfDay.dayParts[2],
                            isPeak = timeOfDay.dayParts[2].dayPart == timeOfDay.peakDayPart,
                            modifier = Modifier.weight(1f),
                        )
                        DayPartTile(
                            stat = timeOfDay.dayParts[3],
                            isPeak = timeOfDay.dayParts[3].dayPart == timeOfDay.peakDayPart,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun HourlyRhythmChart(
    buckets: List<HourlyListeningBucket>,
    modifier: Modifier = Modifier,
) {
    val maxDuration = buckets.maxOfOrNull { it.totalDurationMs }?.coerceAtLeast(1L) ?: 1L
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            buckets.forEach { bucket ->
                val targetFraction = if (bucket.totalDurationMs > 0L) {
                    (bucket.totalDurationMs.toFloat() / maxDuration.toFloat()).coerceIn(0.14f, 1f)
                } else {
                    0.08f
                }
                val animatedFraction by animateFloatAsState(
                    targetValue = targetFraction,
                    animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
                    label = "hourlyBar_${bucket.hour}",
                )
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .fillMaxHeight(animatedFraction)
                            .clip(CircleShape)
                            .background(
                                if (bucket.totalDurationMs > 0L) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerHighest
                                },
                            ),
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            listOf("12a", "6a", "12p", "6p").forEach { tick ->
                Text(
                    text = tick,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun DayPartTile(
    stat: DayPartStat,
    isPeak: Boolean,
    modifier: Modifier = Modifier,
) {
    val containerColor = if (isPeak) {
        MaterialTheme.colorScheme.secondaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val contentColor = if (isPeak) {
        MaterialTheme.colorScheme.onSecondaryContainer
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    val secondaryColor = if (isPeak) {
        MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.78f)
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = containerColor,
        contentColor = contentColor,
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = stat.dayPart.icon(),
                    contentDescription = null,
                    tint = if (isPeak) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = "${(stat.share * 100f).roundToInt()}%",
                    style = MaterialTheme.typography.labelMediumEmphasized,
                    color = secondaryColor,
                )
            }
            Text(
                text = stat.dayPart.label,
                style = MaterialTheme.typography.titleSmallEmphasized,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = formatListeningDuration(stat.totalDurationMs),
                style = MaterialTheme.typography.bodySmall,
                color = secondaryColor,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun StatsAutoMixCard(
    mix: AutoTimePlaylist,
    onClick: () -> Unit,
    onPlayClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(24.dp)
    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier
            .width(164.dp)
            .clip(shape)
            .clickable(onClick = onClick),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f),
            ) {
                AutoTimePlaylistArtwork(
                    tracks = mix.tracks,
                    contentDescription = "${mix.title} artwork",
                )
                if (mix.isCurrentSlot) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.94f),
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(8.dp),
                    ) {
                        Text(
                            text = "Right now",
                            style = MaterialTheme.typography.labelSmallEmphasized,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                }
                FilledIconButton(
                    onClick = onPlayClick,
                    shapes = IconButtonDefaults.shapes(
                        shape = CircleShape,
                        pressedShape = RoundedCornerShape(12.dp),
                    ),
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    ),
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(6.dp)
                        .size(48.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = "Play ${mix.title}",
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
            ) {
                Text(
                    text = mix.title,
                    style = MaterialTheme.typography.titleSmallEmphasized,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = if (mix.tracks.size == 1) "1 song" else "${mix.tracks.size} songs",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun RankedGenreRow(
    rank: Int,
    stat: RankedGenreStat,
    fraction: Float,
    shape: androidx.compose.ui.graphics.Shape,
    onClick: () -> Unit,
) {
    val emblemShape = MaterialShapes.Cookie9Sided.toShape()
    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = SonoSpacing.md, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SonoSpacing.md),
        ) {
            Text(
                text = "$rank",
                style = MaterialTheme.typography.titleMediumEmphasized,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.width(22.dp),
                textAlign = TextAlign.Center,
            )
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(emblemShape)
                    .background(MaterialTheme.colorScheme.secondaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.MusicNote,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.size(20.dp),
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stat.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(modifier = Modifier.width(SonoSpacing.sm))
                    Text(
                        text = "${(stat.percentage * 100f).roundToInt()}% · ${formatListeningDuration(stat.totalDurationMs)}",
                        style = MaterialTheme.typography.labelMediumEmphasized,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                ProportionalStatBar(fraction = fraction)
                Text(
                    text = if (stat.playCount == 1) "1 play" else "${stat.playCount} plays",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun RankedPlaylistRow(
    rank: Int,
    stat: RankedPlaylistStat,
    fraction: Float,
    shape: androidx.compose.ui.graphics.Shape,
    onClick: () -> Unit,
) {
    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .clickable(enabled = stat.playlist != null, onClick = onClick),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = SonoSpacing.md, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SonoSpacing.md),
        ) {
            Text(
                text = "$rank",
                style = MaterialTheme.typography.titleMediumEmphasized,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.width(22.dp),
                textAlign = TextAlign.Center,
            )
            val playlist = stat.playlist
            if (playlist != null) {
                PlaylistArtworkContent(
                    playlist = playlist,
                    contentDescription = "${stat.name} artwork",
                    mosaicGap = 1.dp,
                    modifier = Modifier
                        .size(46.dp)
                        .clip(RoundedCornerShape(12.dp)),
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.tertiaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.PlaylistPlay,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onTertiaryContainer,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stat.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(modifier = Modifier.width(SonoSpacing.sm))
                    Text(
                        text = formatListeningDuration(stat.totalDurationMs),
                        style = MaterialTheme.typography.labelMediumEmphasized,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                ProportionalStatBar(fraction = fraction)
                Text(
                    text = if (stat.playCount == 1) "1 play" else "${stat.playCount} plays",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (stat.playlist != null) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@Composable
private fun ProportionalStatBar(
    fraction: Float,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(6.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(fraction.coerceIn(0f, 1f))
                .fillMaxHeight()
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primary),
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun EmptyStatsCard(
    range: StatsTimeRange,
    modifier: Modifier = Modifier,
) {
    val emblemShape = MaterialShapes.Sunny.toShape()
    Surface(
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = SonoSpacing.xl, vertical = 40.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(emblemShape)
                    .background(MaterialTheme.colorScheme.secondaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.BarChart,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.size(32.dp),
                )
            }
            Spacer(modifier = Modifier.height(SonoSpacing.lg))
            Text(
                text = "No listening stats yet",
                style = MaterialTheme.typography.titleLargeEmphasized,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
            Spacer(modifier = Modifier.height(SonoSpacing.xs))
            Text(
                text = "Play songs in Sono to see your listening time, streaks, and top artists for ${range.label.lowercase()}.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}
