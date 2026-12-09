package dev.imashk.sono.core.ui.screens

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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.window.core.layout.WindowSizeClass
import dev.imashk.sono.core.model.LibraryScanState
import dev.imashk.sono.core.ui.components.SonoFloatingBottomBar
import dev.imashk.sono.core.ui.components.SonoSearchBar
import dev.imashk.sono.core.ui.components.SonoTopLevelTab
import dev.imashk.sono.core.ui.components.TrackArtwork
import dev.imashk.sono.core.ui.components.TrackListRow
import dev.imashk.sono.core.ui.model.PlaybackUiState
import dev.imashk.sono.core.ui.model.SonoSampleData
import dev.imashk.sono.core.ui.model.SonoUiState
import dev.imashk.sono.core.ui.model.UiTrack
import dev.imashk.sono.core.ui.model.formatDuration
import dev.imashk.sono.core.ui.theme.LocalSonoBottomPadding
import dev.imashk.sono.core.ui.theme.SonoSpacing
import dev.imashk.sono.core.ui.theme.SonoTheme

@Composable
fun HomeScreen(
    uiState: SonoUiState,
    onSearchQueryChange: (String) -> Unit,
    onContinueCardClick: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onTrackClick: (Long) -> Unit,
    onRescanClick: () -> Unit,
    onChangeFolderClick: () -> Unit,
    modifier: Modifier = Modifier,
    onTrackLongClick: (Long) -> Unit = {},
    onOpenSettingsClick: () -> Unit = {},
) {
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val bottomClearance = LocalSonoBottomPadding.current
    val isMediumOrWider = currentWindowAdaptiveInfoV2().windowSizeClass.isWidthAtLeastBreakpoint(
        WindowSizeClass.WIDTH_DP_MEDIUM_LOWER_BOUND,
    )
    val horizontalMargin = if (isMediumOrWider) SonoSpacing.xl else SonoSpacing.lg

    val filteredTracks = remember(uiState.recentTracks, uiState.tracks, uiState.searchQuery) {
        val query = uiState.searchQuery.trim()
        if (query.isEmpty()) {
            uiState.recentTracks
        } else {
            uiState.tracks.filter { track ->
                track.title.contains(query, ignoreCase = true) ||
                    track.artist.contains(query, ignoreCase = true) ||
                    track.album.contains(query, ignoreCase = true)
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
            .imePadding(),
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
                SonoSearchBar(
                    query = uiState.searchQuery,
                    onQueryChange = onSearchQueryChange,
                )
                Spacer(modifier = Modifier.height(SonoSpacing.xl))
            }

            if (uiState.searchQuery.isBlank()) {
                item(key = "home_header") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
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
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = onRescanClick, enabled = !uiState.scanState.isScanning) {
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

                if (filteredTracks.isNotEmpty()) {
                    item(key = "recently_played_header") {
                        Text(
                            text = "Recently played",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.semantics { heading() },
                        )
                        Spacer(modifier = Modifier.height(SonoSpacing.md))
                    }
                }
            } else {
                item(key = "search_results_header") {
                    Text(
                        text = "Results",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.semantics { heading() },
                    )
                    Spacer(modifier = Modifier.height(SonoSpacing.md))
                }
            }

            if (filteredTracks.isEmpty() && uiState.searchQuery.isNotBlank()) {
                item(key = "empty_recent") {
                    Text(
                        text = "No matching tracks found.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = SonoSpacing.xl),
                    )
                }
            } else {
                items(
                    items = filteredTracks,
                    key = { it.id },
                ) { track ->
                    TrackListRow(
                        track = track,
                        isCurrentTrack = track.id == uiState.playback.currentTrack?.id,
                        onClick = { onTrackClick(track.id) },
                        onLongClick = { onTrackLongClick(track.id) },
                    )
                    Spacer(modifier = Modifier.height(SonoSpacing.xs))
                }
            }
        }
    }
}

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
                LinearProgressIndicator(
                    progress = {
                        (scanState.scannedCount.toFloat() / scanState.totalCount.toFloat())
                            .coerceIn(0f, 1f)
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(CircleShape),
                )
            } else {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(CircleShape),
                )
            }
        }
    }
}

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
                    shape = CircleShape,
                ) {
                    Text("Rescan")
                }
                OutlinedButton(
                    onClick = onChangeFolderClick,
                    shape = CircleShape,
                ) {
                    Text("Change folder")
                }
            }
        }
    }
}

@Composable
private fun ContinueListeningCard(
    track: UiTrack,
    playback: PlaybackUiState,
    onCardClick: () -> Unit,
    onResumeClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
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
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(modifier = Modifier.height(SonoSpacing.sm))
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.headlineSmall,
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
                    cornerRadius = 16.dp,
                    modifier = Modifier.size(116.dp),
                )
            }

            Spacer(modifier = Modifier.height(SonoSpacing.lg))

            LinearProgressIndicator(
                progress = { playback.progress.coerceIn(0f, 1f) },
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.18f),
                gapSize = 0.dp,
                drawStopIndicator = {},
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(CircleShape),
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
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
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
                        style = MaterialTheme.typography.labelLarge,
                    )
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
                onSearchQueryChange = {},
                onContinueCardClick = {},
                onTogglePlayPause = {},
                onTrackClick = {},
                onRescanClick = {},
                onChangeFolderClick = {},
            )
            SonoFloatingBottomBar(
                selectedTab = SonoTopLevelTab.Home,
                isPlaying = false,
                onTabSelected = {},
                onNowPlayingClick = {},
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
    }
}
