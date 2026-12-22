package dev.imashk.sono.core.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.CastConnected
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.WavyProgressIndicatorDefaults
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.compose.material3.carousel.HorizontalMultiBrowseCarousel
import androidx.compose.material3.carousel.rememberCarouselState
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import androidx.window.core.layout.WindowSizeClass
import dev.imashk.sono.core.media.cast.CastState
import dev.imashk.sono.core.model.LibraryScanState
import dev.imashk.sono.core.ui.R
import dev.imashk.sono.core.ui.components.SonoFloatingBottomBar
import dev.imashk.sono.core.ui.components.SonoPinnedSearchHeader
import dev.imashk.sono.core.ui.components.SonoSearchBarButton
import dev.imashk.sono.core.ui.components.SonoTopLevelTab
import dev.imashk.sono.core.ui.components.TrackArtwork
import dev.imashk.sono.core.ui.components.TrackListRow
import dev.imashk.sono.core.ui.components.prefetchExtractedArtworkColors
import dev.imashk.sono.core.ui.components.prefetchTrackArtwork
import dev.imashk.sono.core.ui.components.rememberExtractedArtworkColors
import dev.imashk.sono.core.ui.components.segmentedListItemShape
import dev.imashk.sono.core.ui.model.AutoTimePlaylist
import dev.imashk.sono.core.ui.model.HomeListeningSummary
import dev.imashk.sono.core.ui.model.PlaybackUiState
import dev.imashk.sono.core.ui.model.SonoSampleData
import dev.imashk.sono.core.ui.model.SonoUiState
import dev.imashk.sono.core.ui.model.UiAlbum
import dev.imashk.sono.core.ui.model.UiTrack
import dev.imashk.sono.core.ui.model.formatDuration
import dev.imashk.sono.core.ui.model.formatListeningDuration
import dev.imashk.sono.core.ui.theme.LocalSonoBottomPadding
import dev.imashk.sono.core.ui.theme.SonoMotion
import dev.imashk.sono.core.ui.theme.SonoSpacing
import dev.imashk.sono.core.ui.theme.SonoTheme
import dev.imashk.sono.core.ui.theme.rememberAlbumColorScheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs
import kotlin.time.Duration.Companion.milliseconds

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun HomeScreen(
    uiState: SonoUiState,
    onSearchClick: () -> Unit,
    onClearSearch: () -> Unit,
    onContinueCardClick: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onTrackClick: (Long) -> Unit,
    onRescanClick: () -> Unit,
    onChangeFolderClick: () -> Unit,
    modifier: Modifier = Modifier,
    onSkipPrevious: () -> Unit = {},
    onSkipNext: () -> Unit = {},
    onShuffleAll: () -> Unit = {},
    onSeeAllAlbums: () -> Unit = {},
    onOpenPlaylists: () -> Unit = {},
    onOpenListeningStats: () -> Unit = {},
    onOpenAutoPlaylist: (String) -> Unit = {},
    onPlayAutoPlaylist: (String) -> Unit = {},
    onTrackLongClick: (Long) -> Unit = {},
    onOpenSettingsClick: () -> Unit = {},
    onAlbumClick: (String) -> Unit = {},
    castState: CastState = CastState(),
    onOpenCastClick: () -> Unit = {},
) {
    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val bottomClearance = LocalSonoBottomPadding.current
    val isMediumOrWider = currentWindowAdaptiveInfoV2().windowSizeClass.isWidthAtLeastBreakpoint(
        WindowSizeClass.WIDTH_DP_MEDIUM_LOWER_BOUND,
    )
    val horizontalMargin = if (isMediumOrWider) SonoSpacing.xl else SonoSpacing.lg

    val listState = rememberLazyListState()
    val isScrolled by remember {
        derivedStateOf { listState.canScrollBackward }
    }

    val pullToRefreshState = rememberPullToRefreshState()
    var isPullRefreshing by remember { mutableStateOf(false) }
    var sawScanStartForPull by remember { mutableStateOf(false) }
    LaunchedEffect(uiState.scanState.isScanning, isPullRefreshing) {
        if (!isPullRefreshing) {
            sawScanStartForPull = false
        } else if (uiState.scanState.isScanning) {
            sawScanStartForPull = true
        } else if (sawScanStartForPull) {
            isPullRefreshing = false
            sawScanStartForPull = false
        } else {
            // If scan finished instantaneously before recomposition observed isScanning = true.
            kotlinx.coroutines.delay(450L)
            if (!uiState.scanState.isScanning) {
                isPullRefreshing = false
            }
        }
    }

    val headerSubtitle = remember(uiState.tracks.size, uiState.albums.size) {
        if (uiState.tracks.isEmpty()) {
            "Pick up where you left off."
        } else {
            val songCount = if (uiState.tracks.size == 1) "1 song" else "${uiState.tracks.size} songs"
            val albumCount = if (uiState.albums.size == 1) "1 album" else "${uiState.albums.size} albums"
            "$songCount · $albumCount"
        }
    }

    val settingsActionShapes = IconButtonDefaults.shapes(
        shape = CircleShape,
        pressedShape = RoundedCornerShape(12.dp),
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        SonoPinnedSearchHeader(
            isScrolled = isScrolled,
            horizontalPadding = horizontalMargin,
        ) {
            SonoSearchBarButton(
                query = uiState.searchQueryFor(SonoTopLevelTab.Home),
                onClick = onSearchClick,
                onClearClick = onClearSearch,
                placeholder = "Search music",
                isElevated = isScrolled,
            )
        }

        PullToRefreshBox(
            isRefreshing = isPullRefreshing,
            onRefresh = {
                isPullRefreshing = true
                sawScanStartForPull = false
                onRescanClick()
            },
            state = pullToRefreshState,
            indicator = {
                PullToRefreshDefaults.LoadingIndicator(
                    state = pullToRefreshState,
                    isRefreshing = isPullRefreshing,
                    modifier = Modifier.align(Alignment.TopCenter),
                )
            },
            modifier = Modifier
                .widthIn(max = SonoSpacing.maxContentWidth)
                .weight(1f)
                .fillMaxWidth(),
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = horizontalMargin,
                    end = horizontalMargin,
                    top = SonoSpacing.sm,
                    bottom = navBarBottom + bottomClearance,
                ),
            ) {
                item(key = "home_header") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = SonoSpacing.sm),
                        ) {
                            Text(
                                text = "Home",
                                style = MaterialTheme.typography.headlineLargeEmphasized,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.semantics { heading() },
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = headerSubtitle,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(SonoSpacing.xs),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            val isCastActive = castState.isCasting || castState.isConnecting
                            val castContentDescription = when {
                                castState.isCasting -> stringResource(
                                    R.string.sono_cd_cast_connected,
                                    castState.connectedDeviceName ?: stringResource(R.string.sono_cd_cast),
                                )
                                castState.isConnecting -> stringResource(
                                    R.string.sono_cd_cast_connecting,
                                    castState.connectedDeviceName ?: stringResource(R.string.sono_cd_cast),
                                )
                                else -> stringResource(R.string.sono_cd_cast)
                            }
                            FilledTonalIconButton(
                                onClick = onOpenCastClick,
                                shapes = settingsActionShapes,
                                colors = IconButtonDefaults.filledTonalIconButtonColors(
                                    containerColor = if (isCastActive) {
                                        MaterialTheme.colorScheme.primaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.surfaceContainerLow
                                    },
                                    contentColor = if (isCastActive) {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                ),
                                modifier = Modifier.size(48.dp),
                            ) {
                                Icon(
                                    imageVector = if (isCastActive) {
                                        Icons.Rounded.CastConnected
                                    } else {
                                        Icons.Rounded.Cast
                                    },
                                    contentDescription = castContentDescription,
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                            FilledTonalIconButton(
                                onClick = onOpenSettingsClick,
                                shapes = settingsActionShapes,
                                colors = IconButtonDefaults.filledTonalIconButtonColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                ),
                                modifier = Modifier.size(48.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Settings,
                                    contentDescription = stringResource(R.string.sono_cd_settings),
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(SonoSpacing.lg))
                }

                val showScanBanner = uiState.scanState.isScanning &&
                    (!uiState.scanState.isAutomatic || uiState.scanState.totalCount > 0)
                if (showScanBanner) {
                    item(key = "scan_banner") {
                        ScanStatusBanner(scanState = uiState.scanState)
                        Spacer(modifier = Modifier.height(SonoSpacing.lg))
                    }
                } else if (
                    uiState.tracks.isNotEmpty() &&
                    (uiState.scanState.requiresPermissionRegrant || uiState.scanState.errorMessage != null)
                ) {
                    item(key = "scan_error_banner") {
                        ScanErrorBanner(
                            errorMessage = uiState.scanState.errorMessage,
                            requiresPermissionRegrant = uiState.scanState.requiresPermissionRegrant,
                            onRescanClick = onRescanClick,
                            onChangeFolderClick = onChangeFolderClick,
                        )
                        Spacer(modifier = Modifier.height(SonoSpacing.lg))
                    }
                }

                val currentTrack = uiState.playback.currentTrack
                if (currentTrack != null) {
                    item(key = "continue_listening") {
                        ContinueListeningCard(
                            track = currentTrack,
                            playback = uiState.playback,
                            onCardClick = onContinueCardClick,
                            onResumeClick = onTogglePlayPause,
                            onSkipPreviousClick = onSkipPrevious,
                            onSkipNextClick = onSkipNext,
                        )
                        Spacer(modifier = Modifier.height(SonoSpacing.md))
                    }
                } else if (!uiState.scanState.isScanning && uiState.tracks.isEmpty()) {
                    item(key = "empty_library_card") {
                        EmptyLibraryCard(
                            errorMessage = uiState.scanState.errorMessage,
                            requiresPermissionRegrant = uiState.scanState.requiresPermissionRegrant,
                            onRescanClick = onRescanClick,
                            onChangeFolderClick = onChangeFolderClick,
                        )
                        Spacer(modifier = Modifier.height(SonoSpacing.xl))
                    }
                }

                if (uiState.tracks.isNotEmpty()) {
                    val showListeningStatsCard = uiState.listeningPreferences.trackListeningStats
                    item(key = "quick_actions") {
                        HomeQuickActionsRow(
                            playlistCount = uiState.playlists.size,
                            onShuffleAll = onShuffleAll,
                            onOpenPlaylists = onOpenPlaylists,
                        )
                        Spacer(modifier = Modifier.height(if (showListeningStatsCard) SonoSpacing.md else SonoSpacing.xl))
                    }

                    if (showListeningStatsCard) {
                        item(key = "listening_stats_teaser") {
                            HomeListeningStatsCard(
                                summary = uiState.homeListeningSummary,
                                onClick = onOpenListeningStats,
                            )
                            Spacer(modifier = Modifier.height(SonoSpacing.xl))
                        }
                    }
                }

                val currentMix = uiState.autoTimePlaylists.firstOrNull { it.isCurrentSlot }
                if (currentMix != null) {
                    item(key = "home_routine_mix") {
                        HomeRoutineMixCard(
                            mix = currentMix,
                            onClick = { onOpenAutoPlaylist(currentMix.slotKey) },
                            onPlayClick = { onPlayAutoPlaylist(currentMix.slotKey) },
                        )
                        Spacer(modifier = Modifier.height(SonoSpacing.xl))
                    }
                }

                if (uiState.albums.isNotEmpty()) {
                    item(key = "albums_carousel_header") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Albums",
                                style = MaterialTheme.typography.titleLargeEmphasized,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.semantics { heading() },
                            )
                            TextButton(
                                onClick = onSeeAllAlbums,
                                shapes = ButtonDefaults.shapes(),
                            ) {
                                Text(
                                    text = "See all",
                                    style = MaterialTheme.typography.labelLargeEmphasized,
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(SonoSpacing.sm))
                    }

                    item(key = "albums_carousel") {
                        HomeAlbumsCarousel(
                            albums = uiState.albums,
                            onAlbumClick = onAlbumClick,
                        )
                        Spacer(modifier = Modifier.height(SonoSpacing.xl))
                    }
                }

                if (uiState.recentTracks.isNotEmpty()) {
                    item(key = "recently_played_header") {
                        Text(
                            text = "Recently played",
                            style = MaterialTheme.typography.titleLargeEmphasized,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.semantics { heading() },
                        )
                        Spacer(modifier = Modifier.height(SonoSpacing.md))
                    }

                    itemsIndexed(
                        items = uiState.recentTracks,
                        key = { _, track -> track.id },
                    ) { index, track ->
                        TrackListRow(
                            track = track,
                            isCurrentTrack = track.id == uiState.playback.currentTrack?.id,
                            isPlaying = uiState.playback.isPlaying,
                            onClick = { onTrackClick(track.id) },
                            onLongClick = { onTrackLongClick(track.id) },
                            containerShape = segmentedListItemShape(
                                index = index,
                                count = uiState.recentTracks.size,
                            ),
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        )
                        if (index < uiState.recentTracks.lastIndex) {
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
private fun HomeListeningStatsCard(
    summary: HomeListeningSummary,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cardShape = RoundedCornerShape(26.dp)
    val emblemShape = MaterialShapes.Cookie9Sided.toShape()

    Surface(
        shape = cardShape,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier
            .fillMaxWidth()
            .clip(cardShape)
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = SonoSpacing.lg, vertical = SonoSpacing.md + 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SonoSpacing.md),
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = if (summary.hasData) {
                            "Your listening · ${summary.periodLabel}"
                        } else {
                            "Your listening"
                        },
                        style = MaterialTheme.typography.labelLargeEmphasized,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp),
                    )
                }

                if (summary.hasData) {
                    Text(
                        text = formatListeningDuration(summary.totalDurationMs),
                        style = MaterialTheme.typography.headlineMediumEmphasized,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    val subtitle = buildString {
                        append(if (summary.playCount == 1) "1 play" else "${summary.playCount} plays")
                        if (summary.currentStreakDays > 0) {
                            append(" · ${summary.currentStreakDays}d streak")
                        }
                        summary.topArtistName?.let { artist ->
                            append(" · $artist")
                        }
                    }
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                } else {
                    Text(
                        text = "Listening stats",
                        style = MaterialTheme.typography.titleLargeEmphasized,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "Play songs to track listening time, streaks, and top artists",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            if (summary.hasData) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(54.dp)
                            .clip(emblemShape)
                            .background(MaterialTheme.colorScheme.secondaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (summary.topArtworkModel != null) {
                            TrackArtwork(
                                palette = summary.topArtworkPalette,
                                artworkModel = summary.topArtworkModel,
                                contentDescription = null,
                                cornerRadius = 0.dp,
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.BarChart,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.size(24.dp),
                            )
                        }
                    }
                    Row(
                        modifier = Modifier
                            .width(56.dp)
                            .height(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                        verticalAlignment = Alignment.Bottom,
                    ) {
                        summary.dailyBars.take(7).forEach { value ->
                            val heightFraction = if (value > 0f) value.coerceIn(0.22f, 1f) else 0.16f
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight(heightFraction)
                                    .clip(CircleShape)
                                    .background(
                                        if (value > 0f) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.surfaceContainerHighest
                                        },
                                    ),
                            )
                        }
                    }
                }
            } else {
                Box(
                    modifier = Modifier
                        .size(56.dp)
                        .clip(emblemShape)
                        .background(MaterialTheme.colorScheme.secondaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.BarChart,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.size(26.dp),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun HomeRoutineMixCard(
    mix: AutoTimePlaylist,
    onClick: () -> Unit,
    onPlayClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cardShape = RoundedCornerShape(24.dp)
    val songCountLabel = if (mix.tracks.size == 1) "1 song" else "${mix.tracks.size} songs"

    Surface(
        shape = cardShape,
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        modifier = modifier
            .fillMaxWidth()
            .clip(cardShape)
            .clickable(onClick = onClick),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = SonoSpacing.md, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SonoSpacing.md),
        ) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(RoundedCornerShape(14.dp)),
            ) {
                AutoTimePlaylistArtwork(
                    tracks = mix.tracks,
                    contentDescription = "${mix.title} artwork",
                )
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = "Right now · Auto mix",
                        style = MaterialTheme.typography.labelMediumEmphasized,
                        color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f),
                    )
                }
                Text(
                    text = mix.title,
                    style = MaterialTheme.typography.titleMediumEmphasized,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "$songCountLabel · ${mix.dayPart.hourRangeLabel}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.78f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            FilledIconButton(
                onClick = onPlayClick,
                shapes = IconButtonDefaults.shapes(
                    shape = CircleShape,
                    pressedShape = RoundedCornerShape(12.dp),
                ),
                colors = IconButtonDefaults.filledIconButtonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
                modifier = Modifier.size(48.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = "Play ${mix.title}",
                    modifier = Modifier.size(22.dp),
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun HomeQuickActionsRow(
    playlistCount: Int,
    onShuffleAll: () -> Unit,
    onOpenPlaylists: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(SonoSpacing.sm),
    ) {
        FilledTonalButton(
            onClick = onShuffleAll,
            shapes = ButtonDefaults.shapes(),
            colors = ButtonDefaults.filledTonalButtonColors(
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            ),
            contentPadding = PaddingValues(horizontal = SonoSpacing.md, vertical = 12.dp),
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 52.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.Shuffle,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "Shuffle all",
                style = MaterialTheme.typography.labelLargeEmphasized,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        FilledTonalButton(
            onClick = onOpenPlaylists,
            shapes = ButtonDefaults.shapes(),
            colors = ButtonDefaults.filledTonalButtonColors(
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            ),
            contentPadding = PaddingValues(horizontal = SonoSpacing.md, vertical = 12.dp),
            modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 52.dp),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.PlaylistPlay,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (playlistCount > 0) "Playlists ($playlistCount)" else "Playlists",
                    style = MaterialTheme.typography.labelLargeEmphasized,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun HomeAlbumsCarousel(
    albums: List<UiAlbum>,
    onAlbumClick: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val carouselState = rememberCarouselState { albums.size }
    HorizontalMultiBrowseCarousel(
        state = carouselState,
        preferredItemWidth = 160.dp,
        itemSpacing = SonoSpacing.sm,
        modifier = modifier.fillMaxWidth(),
    ) { index ->
        val album = albums[index]
        Box(
            modifier = Modifier
                .height(176.dp)
                .maskClip(MaterialTheme.shapes.extraLarge)
                .clickable { onAlbumClick(album.albumKey) },
        ) {
            TrackArtwork(
                palette = album.artworkPalette,
                artworkModel = album.artworkModel,
                contentDescription = "${album.title} by ${album.artist}",
                cornerRadius = 0.dp,
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        brush = Brush.verticalGradient(
                            0.35f to Color.Transparent,
                            1.0f to Color.Black.copy(alpha = 0.80f),
                        ),
                    ),
            )
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(horizontal = SonoSpacing.md, vertical = SonoSpacing.md),
            ) {
                Text(
                    text = album.title,
                    style = MaterialTheme.typography.titleSmallEmphasized,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = album.artist,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.84f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ScanStatusBanner(
    scanState: LibraryScanState,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.largeIncreased,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = SonoSpacing.lg, vertical = SonoSpacing.md),
        ) {
            val label = if (scanState.totalCount > 0) {
                "Scanning library (${scanState.scannedCount}/${scanState.totalCount})…"
            } else {
                "Scanning music folder…"
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelLargeEmphasized,
                color = MaterialTheme.colorScheme.primary,
            )
            Spacer(modifier = Modifier.height(SonoSpacing.sm))
            if (scanState.totalCount > 0) {
                LinearWavyProgressIndicator(
                    progress = {
                        (scanState.scannedCount.toFloat() / scanState.totalCount.toFloat())
                            .coerceIn(0f, 1f)
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                LinearWavyProgressIndicator(
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ScanErrorBanner(
    errorMessage: String?,
    requiresPermissionRegrant: Boolean,
    onRescanClick: () -> Unit,
    onChangeFolderClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(SonoSpacing.lg),
        ) {
            Text(
                text = if (requiresPermissionRegrant) {
                    "Music folder access expired"
                } else {
                    "Library scan issue"
                },
                style = MaterialTheme.typography.titleMediumEmphasized,
            )
            Spacer(modifier = Modifier.height(SonoSpacing.xs))
            Text(
                text = errorMessage ?: if (requiresPermissionRegrant) {
                    "Re-grant access to your Music folder to keep scanning tracks and playlists."
                } else {
                    "Could not scan your Music folder."
                },
                style = MaterialTheme.typography.bodySmall,
            )
            Spacer(modifier = Modifier.height(SonoSpacing.md))
            Row(horizontalArrangement = Arrangement.spacedBy(SonoSpacing.sm)) {
                if (requiresPermissionRegrant) {
                    Button(
                        onClick = onChangeFolderClick,
                        shapes = ButtonDefaults.shapes(),
                    ) {
                        Text("Re-grant folder access")
                    }
                } else {
                    Button(
                        onClick = onRescanClick,
                        shapes = ButtonDefaults.shapes(),
                    ) {
                        Text("Retry scan")
                    }
                    FilledTonalButton(
                        onClick = onChangeFolderClick,
                        shapes = ButtonDefaults.shapes(),
                    ) {
                        Text("Change folder")
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun EmptyLibraryCard(
    errorMessage: String?,
    requiresPermissionRegrant: Boolean = false,
    onRescanClick: () -> Unit,
    onChangeFolderClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(SonoSpacing.lg + 4.dp),
        ) {
            Text(
                text = when {
                    requiresPermissionRegrant -> "Music folder access expired"
                    errorMessage != null -> "Unable to scan folder"
                    else -> "No tracks found"
                },
                style = MaterialTheme.typography.titleLargeEmphasized,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(modifier = Modifier.height(SonoSpacing.xs))
            Text(
                text = errorMessage
                    ?: "No supported audio files (.flac, .mp3, .m4a, .aac, .ogg, .opus, .wav, .aiff, .wv) were found in the selected Music folder.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(SonoSpacing.lg))
            Row(horizontalArrangement = Arrangement.spacedBy(SonoSpacing.md)) {
                if (requiresPermissionRegrant) {
                    Button(
                        onClick = onChangeFolderClick,
                        shapes = ButtonDefaults.shapes(),
                    ) {
                        Text("Re-grant folder access")
                    }
                } else {
                    Button(
                        onClick = onRescanClick,
                        shapes = ButtonDefaults.shapes(),
                    ) {
                        Text("Rescan")
                    }
                    FilledTonalButton(
                        onClick = onChangeFolderClick,
                        shapes = ButtonDefaults.shapes(),
                    ) {
                        Text("Change folder")
                    }
                }
            }
        }
    }
}

private data class ActiveContinueCardCommit(
    val outgoingTrack: UiTrack,
    val incomingTrack: UiTrack?,
    val direction: TrackTransitionDirection,
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ContinueListeningCard(
    track: UiTrack,
    playback: PlaybackUiState,
    onCardClick: () -> Unit,
    onResumeClick: () -> Unit,
    onSkipPreviousClick: () -> Unit,
    onSkipNextClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val isInspection = LocalInspectionMode.current
    LaunchedEffect(
        track.id,
        playback.previousTrack?.artworkModel,
        playback.nextTrack?.artworkModel,
        isInspection,
    ) {
        if (isInspection) return@LaunchedEffect
        listOfNotNull(playback.previousTrack, playback.nextTrack).forEach { neighbor ->
            prefetchTrackArtwork(context = context, artworkModel = neighbor.artworkModel)
            prefetchExtractedArtworkColors(
                context = context,
                artworkModel = neighbor.artworkModel,
                fallback = neighbor.artworkPalette,
            )
        }
    }

    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val coroutineScope = rememberCoroutineScope()
    val viewConfig = LocalViewConfiguration.current
    val flingVelocityThresholdPx = with(density) { 180.dp.toPx() }
        .coerceAtLeast(viewConfig.minimumFlingVelocity * 0.6f)
    val cardGapPx = with(density) { SonoSpacing.md.toPx() }

    var stageWidthPx by remember { mutableFloatStateOf(0f) }
    val dragOffsetX = remember { Animatable(0f) }
    var activeCommit by remember { mutableStateOf<ActiveContinueCardCommit?>(null) }
    var commitJob by remember { mutableStateOf<Job?>(null) }

    val spatialSpring = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
    val spatialSpringState = rememberUpdatedState(spatialSpring)
    val activeCommitState = rememberUpdatedState(activeCommit)
    val currentTrackState = rememberUpdatedState(track)
    val previousTrackState = rememberUpdatedState(playback.previousTrack)
    val nextTrackState = rememberUpdatedState(playback.nextTrack)
    val canSwipePrevious = playback.previousTrack != null
    val canSwipeNext = playback.nextTrack != null
    val canSwipePreviousState = rememberUpdatedState(canSwipePrevious)
    val canSwipeNextState = rememberUpdatedState(canSwipeNext)
    val onSkipPreviousState = rememberUpdatedState(onSkipPreviousClick)
    val onSkipNextState = rememberUpdatedState(onSkipNextClick)

    val travelDistance = (stageWidthPx + cardGapPx).coerceAtLeast(1f)
    val offsetX = dragOffsetX.value
    val progress = (abs(offsetX) / travelDistance).coerceIn(0f, 1f)

    val displayedCenterTrack = activeCommit?.outgoingTrack ?: track
    val peekingTrack = when {
        activeCommit != null -> activeCommit?.incomingTrack
        offsetX < -0.5f && canSwipeNext -> playback.nextTrack
        offsetX > 0.5f && canSwipePrevious -> playback.previousTrack
        else -> null
    }
    val peekingEyebrow = when {
        activeCommit != null -> if (playback.isPlaying) "NOW PLAYING" else "CONTINUE LISTENING"
        offsetX < -0.5f -> "UP NEXT"
        else -> "PREVIOUS"
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .onSizeChanged { size ->
                stageWidthPx = size.width.toFloat()
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    if (activeCommitState.value != null) {
                        commitJob?.cancel()
                        commitJob = null
                        activeCommit = null
                        coroutineScope.launch { dragOffsetX.snapTo(0f) }
                    }

                    val velocityTracker = VelocityTracker()
                    var crossedThreshold = false
                    var totalDx = 0f
                    var totalDy = 0f
                    var lockedHorizontal = false
                    var runningOffset = if (activeCommitState.value != null) 0f else dragOffsetX.value
                    val horizontalSlopPx = viewConfiguration.touchSlop * 0.5f

                    fun applyHorizontalDelta(deltaX: Float, uptimeMillis: Long, position: androidx.compose.ui.geometry.Offset) {
                        velocityTracker.addPosition(uptimeMillis, position)
                        val width = stageWidthPx.coerceAtLeast(1f)
                        val maxTravel = width + cardGapPx
                        val projected = runningOffset + deltaX
                        val isAllowedDirection = when {
                            projected < 0f -> canSwipeNextState.value
                            projected > 0f -> canSwipePreviousState.value
                            else -> true
                        }
                        val resistance = if (isAllowedDirection) 1f else 0.24f
                        runningOffset = (runningOffset + deltaX * resistance)
                            .coerceIn(-maxTravel, maxTravel)

                        val thresholdPx = width * 0.12f
                        val nowPastThreshold = isAllowedDirection && abs(runningOffset) >= thresholdPx
                        if (nowPastThreshold && !crossedThreshold) {
                            crossedThreshold = true
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        } else if (!nowPastThreshold && crossedThreshold) {
                            crossedThreshold = false
                        }

                        coroutineScope.launch {
                            dragOffsetX.snapTo(runningOffset)
                        }
                    }

                    var pointerUp = false
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (change.changedToUpIgnoreConsumed()) {
                            if (lockedHorizontal) {
                                change.consume()
                            }
                            pointerUp = true
                            break
                        }

                        val delta = change.positionChange()
                        if (!lockedHorizontal) {
                            totalDx += delta.x
                            totalDy += delta.y
                            if (abs(totalDx) >= horizontalSlopPx && abs(totalDx) >= abs(totalDy) * 0.75f) {
                                lockedHorizontal = true
                                coroutineScope.launch { dragOffsetX.stop() }
                                velocityTracker.resetTracking()
                                change.consume()
                                applyHorizontalDelta(totalDx, change.uptimeMillis, change.position)
                            } else if (abs(totalDy) > viewConfiguration.touchSlop && abs(totalDy) > abs(totalDx)) {
                                break
                            }
                        } else {
                            change.consume()
                            if (delta.x != 0f) {
                                applyHorizontalDelta(delta.x, change.uptimeMillis, change.position)
                            } else {
                                velocityTracker.addPosition(change.uptimeMillis, change.position)
                            }
                        }
                    }

                    if (!lockedHorizontal || activeCommitState.value != null) return@awaitEachGesture

                    val velocityX = velocityTracker.calculateVelocity().x
                    if (!pointerUp) {
                        coroutineScope.launch {
                            dragOffsetX.animateTo(0f, animationSpec = spatialSpringState.value)
                        }
                        return@awaitEachGesture
                    }

                    val outgoing = currentTrackState.value
                    val decision = evaluateSwipeSkip(
                        offsetX = runningOffset,
                        velocityX = velocityX,
                        stageWidthPx = stageWidthPx,
                        flingVelocityThresholdPx = flingVelocityThresholdPx,
                        canSwipePrevious = canSwipePreviousState.value,
                        canSwipeNext = canSwipeNextState.value,
                        distanceFraction = 0.12f,
                        minFlingDragFraction = 0.02f,
                    )
                    if (decision == TrackTransitionDirection.None) {
                        coroutineScope.launch {
                            dragOffsetX.animateTo(
                                targetValue = 0f,
                                initialVelocity = velocityX * 0.35f,
                                animationSpec = spatialSpringState.value,
                            )
                        }
                        return@awaitEachGesture
                    }

                    if (!crossedThreshold) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    }

                    val incoming = when (decision) {
                        TrackTransitionDirection.Next -> nextTrackState.value
                        TrackTransitionDirection.Previous -> previousTrackState.value
                        TrackTransitionDirection.None -> null
                    }
                    val targetOffset = if (decision == TrackTransitionDirection.Next) {
                        -(stageWidthPx + cardGapPx)
                    } else {
                        stageWidthPx + cardGapPx
                    }

                    activeCommit = ActiveContinueCardCommit(
                        outgoingTrack = outgoing,
                        incomingTrack = incoming,
                        direction = decision,
                    )

                    if (decision == TrackTransitionDirection.Next) {
                        onSkipNextState.value()
                    } else {
                        onSkipPreviousState.value()
                    }

                    commitJob = coroutineScope.launch {
                        try {
                            dragOffsetX.animateTo(
                                targetValue = targetOffset,
                                initialVelocity = velocityX,
                                animationSpec = tween(
                                    durationMillis = 160,
                                    easing = SonoMotion.EmphasizedDecelerateEasing,
                                ),
                            )
                            if (incoming == null || currentTrackState.value.id == incoming.id) {
                                dragOffsetX.snapTo(0f)
                                activeCommit = null
                            } else {
                                val switched = withTimeoutOrNull(180.milliseconds) {
                                    snapshotFlow { currentTrackState.value.id }
                                        .first { it == incoming.id }
                                } != null
                                if (switched) {
                                    dragOffsetX.snapTo(0f)
                                    activeCommit = null
                                } else {
                                    activeCommit = null
                                    dragOffsetX.animateTo(0f, animationSpec = spatialSpringState.value)
                                }
                            }
                        } catch (e: CancellationException) {
                            dragOffsetX.snapTo(0f)
                            activeCommit = null
                            throw e
                        } finally {
                            commitJob = null
                        }
                    }
                }
            },
    ) {
        if (peekingTrack != null) {
            val incomingTranslationX = if (offsetX < 0f) {
                offsetX + travelDistance
            } else {
                offsetX - travelDistance
            }
            val incomingScale = lerp(0.94f, 1f, progress)
            val incomingAlpha = lerp(0.72f, 1f, progress)
            ContinueListeningCardSurface(
                track = peekingTrack,
                eyebrow = peekingEyebrow,
                isPlaying = false,
                progress = 0f,
                positionMs = 0L,
                isPreview = true,
                onCardClick = {},
                onResumeClick = {},
                onSkipNextClick = {},
                modifier = Modifier.graphicsLayer {
                    translationX = incomingTranslationX
                    scaleX = incomingScale
                    scaleY = incomingScale
                    alpha = incomingAlpha
                },
            )
        }

        val centerScale = lerp(1f, 0.94f, progress)
        val centerAlpha = lerp(1f, 0.72f, progress)
        ContinueListeningCardSurface(
            track = displayedCenterTrack,
            eyebrow = if (playback.isPlaying && activeCommit == null) "NOW PLAYING" else "CONTINUE LISTENING",
            isPlaying = playback.isPlaying && activeCommit == null,
            progress = if (activeCommit == null) playback.progress else 0f,
            positionMs = if (activeCommit == null) playback.positionMs else 0L,
            isPreview = activeCommit != null,
            onCardClick = onCardClick,
            onResumeClick = onResumeClick,
            onSkipNextClick = onSkipNextClick,
            modifier = Modifier.graphicsLayer {
                translationX = offsetX
                scaleX = centerScale
                scaleY = centerScale
                alpha = centerAlpha
            },
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ContinueListeningCardSurface(
    track: UiTrack,
    eyebrow: String,
    isPlaying: Boolean,
    progress: Float,
    positionMs: Long,
    isPreview: Boolean,
    onCardClick: () -> Unit,
    onResumeClick: () -> Unit,
    onSkipNextClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val extractedColors = rememberExtractedArtworkColors(
        artworkModel = track.artworkModel,
        fallback = track.artworkPalette,
    )
    val albumScheme = rememberAlbumColorScheme(seedColor = extractedColors.seedColor)
    val waveAmplitude by animateFloatAsState(
        targetValue = if (isPlaying) 1f else 0f,
        animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec(),
        label = "continueCardWaveAmplitude",
    )
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val cardScale by animateFloatAsState(
        targetValue = if (isPressed && !isPreview) 0.985f else 1f,
        animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "continueCardPressScale",
    )

    MaterialTheme(colorScheme = albumScheme) {
        val tonalWash = Brush.linearGradient(
            colors = listOf(
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.34f),
                MaterialTheme.colorScheme.surfaceContainerLow,
            ),
        )

        Surface(
            onClick = onCardClick,
            enabled = !isPreview,
            interactionSource = interactionSource,
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = modifier
                .fillMaxWidth()
                .graphicsLayer {
                    scaleX = cardScale
                    scaleY = cardScale
                },
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(tonalWash)
                    .padding(SonoSpacing.lg + 4.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = SonoSpacing.lg),
                    ) {
                        Text(
                            text = eyebrow,
                            style = MaterialTheme.typography.labelSmallEmphasized,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(modifier = Modifier.height(SonoSpacing.sm))
                        Text(
                            text = track.title,
                            style = MaterialTheme.typography.headlineSmallEmphasized,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(modifier = Modifier.height(SonoSpacing.xs))
                        Text(
                            text = track.artist,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    TrackArtwork(
                        palette = track.artworkPalette,
                        artworkModel = track.artworkModel,
                        contentDescription = "${track.title} artwork",
                        cornerRadius = 20.dp,
                        retainPreviousArtwork = !isPreview,
                        modifier = Modifier.size(112.dp),
                    )
                }

                Spacer(modifier = Modifier.height(SonoSpacing.lg))

                LinearWavyProgressIndicator(
                    progress = { progress.coerceIn(0f, 1f) },
                    color = MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.18f),
                    amplitude = { waveAmplitude },
                    wavelength = WavyProgressIndicatorDefaults.LinearDeterminateWavelength,
                    waveSpeed = WavyProgressIndicatorDefaults.LinearDeterminateWavelength,
                    modifier = Modifier.fillMaxWidth(),
                )

                Spacer(modifier = Modifier.height(SonoSpacing.md))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "${formatDuration(positionMs)} / ${formatDuration(track.durationMs)}",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontFeatureSettings = "tnum",
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(SonoSpacing.xs),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Button(
                            onClick = onResumeClick,
                            enabled = !isPreview,
                            shapes = ButtonDefaults.shapes(),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                            ),
                            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
                            modifier = Modifier.heightIn(min = 44.dp),
                        ) {
                            Icon(
                                imageVector = if (isPlaying) {
                                    Icons.Rounded.Pause
                                } else {
                                    Icons.Rounded.PlayArrow
                                },
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (isPlaying) "Pause" else "Resume",
                                style = MaterialTheme.typography.labelLargeEmphasized,
                            )
                        }

                        FilledTonalIconButton(
                            onClick = onSkipNextClick,
                            enabled = !isPreview,
                            shapes = IconButtonDefaults.shapes(
                                shape = CircleShape,
                                pressedShape = RoundedCornerShape(14.dp),
                            ),
                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            ),
                            modifier = Modifier.size(48.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SkipNext,
                                contentDescription = "Next track",
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Preview(showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun HomeScreenPreview() {
    SonoTheme {
        Box(modifier = Modifier.fillMaxSize()) {
            HomeScreen(
                uiState = SonoSampleData.initialState,
                onSearchClick = {},
                onClearSearch = {},
                onContinueCardClick = {},
                onTogglePlayPause = {},
                onTrackClick = {},
                onRescanClick = {},
                onChangeFolderClick = {},
            )
            SonoFloatingBottomBar(
                selectedTab = SonoTopLevelTab.Home,
                isPlaying = false,
                currentTrack = SonoSampleData.initialState.playback.currentTrack,
                onTabSelected = {},
                onNowPlayingClick = {},
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
    }
}
