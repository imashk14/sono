package dev.imashk.sono.core.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.WavyProgressIndicatorDefaults
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.compose.material3.carousel.HorizontalMultiBrowseCarousel
import androidx.compose.material3.carousel.rememberCarouselState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.window.core.layout.WindowSizeClass
import dev.imashk.sono.core.model.LibraryScanState
import dev.imashk.sono.core.ui.components.SonoFloatingBottomBar
import dev.imashk.sono.core.ui.components.SonoSearchBarButton
import dev.imashk.sono.core.ui.components.SonoTopLevelTab
import dev.imashk.sono.core.ui.components.TrackArtwork
import dev.imashk.sono.core.ui.components.TrackListRow
import dev.imashk.sono.core.ui.components.rememberExtractedArtworkColors
import dev.imashk.sono.core.ui.components.segmentedListItemShape
import dev.imashk.sono.core.ui.model.PlaybackUiState
import dev.imashk.sono.core.ui.model.SonoSampleData
import dev.imashk.sono.core.ui.model.SonoUiState
import dev.imashk.sono.core.ui.model.UiAlbum
import dev.imashk.sono.core.ui.model.UiTrack
import dev.imashk.sono.core.ui.model.formatDuration
import dev.imashk.sono.core.ui.theme.LocalSonoBottomPadding
import dev.imashk.sono.core.ui.theme.SonoSpacing
import dev.imashk.sono.core.ui.theme.SonoTheme
import dev.imashk.sono.core.ui.theme.rememberAlbumColorScheme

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
    onTrackLongClick: (Long) -> Unit = {},
    onOpenSettingsClick: () -> Unit = {},
    onAlbumClick: (String) -> Unit = {},
) {
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val bottomClearance = LocalSonoBottomPadding.current
    val isMediumOrWider = currentWindowAdaptiveInfoV2().windowSizeClass.isWidthAtLeastBreakpoint(
        WindowSizeClass.WIDTH_DP_MEDIUM_LOWER_BOUND,
    )
    val horizontalMargin = if (isMediumOrWider) SonoSpacing.xl else SonoSpacing.lg

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface),
        contentAlignment = Alignment.TopCenter,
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
            item(key = "search_bar") {
                SonoSearchBarButton(
                    query = uiState.searchQuery,
                    onClick = onSearchClick,
                    onClearClick = onClearSearch,
                )
                Spacer(modifier = Modifier.height(SonoSpacing.xl))
            }

            item(key = "home_header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top,
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = SonoSpacing.sm),
                    ) {
                        Text(
                            text = "Home",
                            style = MaterialTheme.typography.headlineLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.semantics { heading() },
                        )
                        Spacer(modifier = Modifier.height(SonoSpacing.xs))
                        Text(
                            text = "Pick up where you left off.",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = SonoSpacing.xs),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            IconButton(
                                onClick = onRescanClick,
                                enabled = !uiState.scanState.isScanning,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = "Rescan library",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            IconButton(onClick = onChangeFolderClick) {
                                Icon(
                                    imageVector = Icons.Rounded.FolderOpen,
                                    contentDescription = "Change music folder",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            IconButton(onClick = onOpenSettingsClick) {
                                Icon(
                                    imageVector = Icons.Rounded.Tune,
                                    contentDescription = "Appearance and settings",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(SonoSpacing.lg))
            }

            if (uiState.scanState.isScanning) {
                item(key = "scan_banner") {
                    ScanStatusBanner(scanState = uiState.scanState)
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
                    )
                    Spacer(modifier = Modifier.height(SonoSpacing.xl))
                }
            } else if (!uiState.scanState.isScanning) {
                item(key = "empty_library_card") {
                    EmptyLibraryCard(
                        errorMessage = uiState.scanState.errorMessage,
                        onRescanClick = onRescanClick,
                        onChangeFolderClick = onChangeFolderClick,
                    )
                    Spacer(modifier = Modifier.height(SonoSpacing.xl))
                }
            }

            if (uiState.albums.isNotEmpty()) {
                item(key = "albums_carousel_header") {
                    Text(
                        text = "Albums",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.semantics { heading() },
                    )
                    Spacer(modifier = Modifier.height(SonoSpacing.md))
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
                        style = MaterialTheme.typography.titleLarge,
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
        preferredItemWidth = 156.dp,
        itemSpacing = SonoSpacing.sm,
        modifier = modifier.fillMaxWidth(),
    ) { index ->
        val album = albums[index]
        Box(
            modifier = Modifier
                .height(172.dp)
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
                            1.0f to Color.Black.copy(alpha = 0.78f),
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
                    color = Color.White.copy(alpha = 0.82f),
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
        shape = MaterialTheme.shapes.large,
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
                style = MaterialTheme.typography.labelLarge,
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
private fun EmptyLibraryCard(
    errorMessage: String?,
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
                text = if (errorMessage != null) "Unable to scan folder" else "No tracks found",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(modifier = Modifier.height(SonoSpacing.xs))
            Text(
                text = errorMessage
                    ?: "No .flac or .mp3 files were found in the selected Music folder.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(SonoSpacing.lg))
            Row(horizontalArrangement = Arrangement.spacedBy(SonoSpacing.md)) {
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

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ContinueListeningCard(
    track: UiTrack,
    playback: PlaybackUiState,
    onCardClick: () -> Unit,
    onResumeClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val extractedColors = rememberExtractedArtworkColors(
        artworkModel = track.artworkModel,
        fallback = track.artworkPalette,
    )
    val albumScheme = rememberAlbumColorScheme(seedColor = extractedColors.seedColor)
    val waveAmplitude by animateFloatAsState(
        targetValue = if (playback.isPlaying) 1f else 0f,
        animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec(),
        label = "continueCardWaveAmplitude",
    )

    MaterialTheme(colorScheme = albumScheme) {
        Surface(
            modifier = modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.extraLarge)
                .clickable(onClick = onCardClick),
            shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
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
                            text = "CONTINUE LISTENING",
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
                        cornerRadius = 18.dp,
                        modifier = Modifier.size(116.dp),
                    )
                }

                Spacer(modifier = Modifier.height(SonoSpacing.lg))

                LinearWavyProgressIndicator(
                    progress = { playback.progress.coerceIn(0f, 1f) },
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
                        text = "${formatDuration(playback.positionMs)} of ${formatDuration(track.durationMs)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    Button(
                        onClick = onResumeClick,
                        shapes = ButtonDefaults.shapes(),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
                        modifier = Modifier.heightIn(min = 44.dp),
                    ) {
                        Icon(
                            imageVector = if (playback.isPlaying) {
                                Icons.Rounded.Pause
                            } else {
                                Icons.Rounded.PlayArrow
                            },
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (playback.isPlaying) "Pause" else "Resume",
                            style = MaterialTheme.typography.labelLargeEmphasized,
                        )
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
