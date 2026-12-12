package dev.imashk.sono.core.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Done
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicOff
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.window.core.layout.WindowSizeClass
import dev.imashk.sono.core.ui.components.PlaylistGeometricPlaceholder
import dev.imashk.sono.core.ui.components.SonoFloatingBottomBar
import dev.imashk.sono.core.ui.components.SonoPinnedSearchHeader
import dev.imashk.sono.core.ui.components.SonoSearchBar
import dev.imashk.sono.core.ui.components.SonoTopLevelTab
import dev.imashk.sono.core.ui.components.TrackArtwork
import dev.imashk.sono.core.ui.components.TrackListRow
import dev.imashk.sono.core.ui.components.segmentedListItemShape
import dev.imashk.sono.core.ui.model.AutoTimePlaylist
import dev.imashk.sono.core.ui.model.OrbitalArtworkPalette
import dev.imashk.sono.core.ui.model.SonoArtworkPalettes
import dev.imashk.sono.core.ui.model.SonoSampleData
import dev.imashk.sono.core.ui.model.SonoUiState
import dev.imashk.sono.core.ui.model.UiPlaylist
import dev.imashk.sono.core.ui.model.UiPlaylistEntry
import dev.imashk.sono.core.ui.model.UiTrack
import dev.imashk.sono.core.ui.theme.LocalSonoBottomPadding
import dev.imashk.sono.core.ui.theme.SonoMotion
import dev.imashk.sono.core.ui.theme.SonoSpacing
import dev.imashk.sono.core.ui.theme.SonoTheme

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PlaylistsScreen(
    uiState: SonoUiState,
    onSearchQueryChange: (String) -> Unit,
    onPlaylistClick: (Long) -> Unit,
    modifier: Modifier = Modifier,
    onPlayPlaylist: (Long) -> Unit = {},
    onCreatePlaylist: (String) -> Unit = {},
    onRefreshPlaylists: () -> Unit = {},
    onDismissConflict: (String) -> Unit = {},
    onKeepConflict: (String) -> Unit = {},
    onAutoPlaylistClick: (String) -> Unit = {},
    onPlayAutoPlaylist: (String) -> Unit = {},
) {
    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val bottomClearance = LocalSonoBottomPadding.current
    val isMediumOrWider = currentWindowAdaptiveInfoV2().windowSizeClass.isWidthAtLeastBreakpoint(
        WindowSizeClass.WIDTH_DP_MEDIUM_LOWER_BOUND,
    )
    val horizontalMargin = if (isMediumOrWider) SonoSpacing.xl else SonoSpacing.lg

    val gridState = rememberLazyGridState()
    val isScrolled by remember {
        derivedStateOf { gridState.canScrollBackward }
    }

    var showCreateDialog by remember { mutableStateOf(false) }
    var showConflictSheet by remember { mutableStateOf(false) }

    val filteredAutoPlaylists = remember(uiState.autoTimePlaylists, uiState.searchQuery) {
        val query = uiState.searchQuery.trim()
        if (query.isEmpty()) {
            uiState.autoTimePlaylists
        } else {
            uiState.autoTimePlaylists.filter { mix ->
                mix.title.contains(query, ignoreCase = true) ||
                    mix.dayPart.label.contains(query, ignoreCase = true)
            }
        }
    }

    val filteredPlaylists = remember(uiState.playlists, uiState.searchQuery) {
        val query = uiState.searchQuery.trim()
        if (query.isEmpty()) {
            uiState.playlists
        } else {
            uiState.playlists.filter { playlist ->
                playlist.name.contains(query, ignoreCase = true)
            }
        }
    }

    val headerSubtitle = remember(uiState.playlists) {
        if (uiState.playlists.isEmpty()) {
            "Curated mixes synced as .m3u"
        } else {
            val count = uiState.playlists.size
            val totalSongs = uiState.playlists.sumOf { it.trackIds.size }
            val playlistLabel = if (count == 1) "1 playlist" else "$count playlists"
            val songsLabel = if (totalSongs == 1) "1 song" else "$totalSongs songs"
            "$playlistLabel · $songsLabel"
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
            .imePadding(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        SonoPinnedSearchHeader(
            isScrolled = isScrolled,
            horizontalPadding = horizontalMargin,
        ) {
            SonoSearchBar(
                query = uiState.searchQuery,
                onQueryChange = onSearchQueryChange,
                placeholder = "Search playlists",
                isElevated = isScrolled,
            )
        }

        LazyVerticalGrid(
            state = gridState,
            columns = GridCells.Adaptive(minSize = 160.dp),
            modifier = Modifier
                .widthIn(max = SonoSpacing.maxContentWidth)
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(
                start = horizontalMargin,
                end = horizontalMargin,
                top = SonoSpacing.sm,
                bottom = navBarBottom + bottomClearance,
            ),
            horizontalArrangement = Arrangement.spacedBy(SonoSpacing.md),
            verticalArrangement = Arrangement.spacedBy(SonoSpacing.md),
        ) {
            item(
                key = "playlists_header",
                span = { GridItemSpan(maxLineSpan) },
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = SonoSpacing.xs),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = SonoSpacing.sm),
                    ) {
                        Text(
                            text = "Playlists",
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
                        FilledTonalIconButton(
                            onClick = onRefreshPlaylists,
                            shapes = IconButtonDefaults.shapes(
                                shape = CircleShape,
                                pressedShape = RoundedCornerShape(12.dp),
                            ),
                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            ),
                            modifier = Modifier.size(44.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "Sync playlists",
                                modifier = Modifier.size(20.dp),
                            )
                        }

                        Button(
                            onClick = { showCreateDialog = true },
                            shapes = ButtonDefaults.shapes(),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            ),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                            modifier = Modifier.heightIn(min = 44.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "New",
                                style = MaterialTheme.typography.labelLargeEmphasized,
                            )
                        }
                    }
                }
            }

            if (uiState.scanState.conflictFiles.isNotEmpty()) {
                item(
                    key = "conflict_banner",
                    span = { GridItemSpan(maxLineSpan) },
                ) {
                    SyncConflictBanner(
                        conflictFiles = uiState.scanState.conflictFiles,
                        onBannerClick = { showConflictSheet = true },
                        onRefreshClick = onRefreshPlaylists,
                    )
                }
            }

            if (filteredAutoPlaylists.isNotEmpty()) {
                item(
                    key = "auto_playlists_section",
                    span = { GridItemSpan(maxLineSpan) },
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = SonoSpacing.xs),
                    ) {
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
                                text = "Made for your routine",
                                style = MaterialTheme.typography.titleLargeEmphasized,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.semantics { heading() },
                            )
                        }
                        Spacer(modifier = Modifier.height(SonoSpacing.sm))
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(SonoSpacing.md),
                        ) {
                            items(
                                items = filteredAutoPlaylists,
                                key = { it.slotKey },
                            ) { mix ->
                                AutoTimePlaylistCard(
                                    mix = mix,
                                    onClick = { onAutoPlaylistClick(mix.slotKey) },
                                    onPlayClick = { onPlayAutoPlaylist(mix.slotKey) },
                                )
                            }
                        }
                    }
                }

                if (filteredPlaylists.isNotEmpty() || uiState.searchQuery.isBlank()) {
                    item(
                        key = "user_playlists_heading",
                        span = { GridItemSpan(maxLineSpan) },
                    ) {
                        Text(
                            text = "Your playlists",
                            style = MaterialTheme.typography.titleLargeEmphasized,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier
                                .padding(top = SonoSpacing.xs)
                                .semantics { heading() },
                        )
                    }
                }
            }

            if (filteredPlaylists.isEmpty()) {
                if (uiState.searchQuery.isNotBlank()) {
                    if (filteredAutoPlaylists.isEmpty()) {
                        item(
                            key = "empty_playlists",
                            span = { GridItemSpan(maxLineSpan) },
                        ) {
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = MaterialTheme.shapes.extraLarge,
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(SonoSpacing.xl),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    Text(
                                        text = "No matching playlists",
                                        style = MaterialTheme.typography.titleMediumEmphasized,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Spacer(modifier = Modifier.height(SonoSpacing.xs))
                                    Text(
                                        text = "Try a different search term or create a new playlist.",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center,
                                    )
                                }
                            }
                        }
                    }
                } else {
                    item(
                        key = "empty_playlists",
                        span = { GridItemSpan(maxLineSpan) },
                    ) {
                        val emblemShape = MaterialShapes.Cookie9Sided.toShape()
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.extraLarge,
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(SonoSpacing.xl),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Surface(
                                    shape = emblemShape,
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    modifier = Modifier.size(64.dp),
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.PlaylistPlay,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.size(30.dp),
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(SonoSpacing.lg))
                                Text(
                                    text = "No playlists yet",
                                    style = MaterialTheme.typography.headlineSmallEmphasized,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    textAlign = TextAlign.Center,
                                )
                                Spacer(modifier = Modifier.height(SonoSpacing.xs))
                                Text(
                                    text = "Create a .m3u playlist or sync existing ones from your Music folder.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                )
                                Spacer(modifier = Modifier.height(SonoSpacing.lg))
                                Row(horizontalArrangement = Arrangement.spacedBy(SonoSpacing.sm)) {
                                    Button(
                                        onClick = { showCreateDialog = true },
                                        shapes = ButtonDefaults.shapes(),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Add,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "Create playlist",
                                            style = MaterialTheme.typography.labelLargeEmphasized,
                                        )
                                    }
                                    FilledTonalButton(
                                        onClick = onRefreshPlaylists,
                                        shapes = ButtonDefaults.shapes(),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Refresh,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = "Sync",
                                            style = MaterialTheme.typography.labelLargeEmphasized,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                items(
                    items = filteredPlaylists,
                    key = { it.id },
                ) { playlist ->
                    PlaylistGridCard(
                        playlist = playlist,
                        onClick = { onPlaylistClick(playlist.id) },
                        onPlayClick = { onPlayPlaylist(playlist.id) },
                    )
                }
            }
        }
    }

    if (showCreateDialog) {
        PlaylistNameDialog(
            title = "New playlist",
            confirmLabel = "Create",
            initialValue = "",
            onDismiss = { showCreateDialog = false },
            onConfirm = { name ->
                showCreateDialog = false
                onCreatePlaylist(name)
            },
        )
    }

    if (showConflictSheet && uiState.scanState.conflictFiles.isNotEmpty()) {
        SyncConflictResolutionSheet(
            conflictFiles = uiState.scanState.conflictFiles,
            onDismissSheet = { showConflictSheet = false },
            onKeepCurrent = onDismissConflict,
            onUseConflict = onKeepConflict,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SyncConflictResolutionSheet(
    conflictFiles: List<String>,
    onDismissSheet: () -> Unit,
    onKeepCurrent: (String) -> Unit,
    onUseConflict: (String) -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismissSheet) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = SonoSpacing.xl)
                .padding(bottom = SonoSpacing.xl),
        ) {
            Text(
                text = "Resolve Syncthing conflicts",
                style = MaterialTheme.typography.titleLargeEmphasized,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.semantics { heading() },
            )
            Spacer(modifier = Modifier.height(SonoSpacing.xs))
            Text(
                text = "Choose whether to keep your current playlist or restore the conflict copy.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(SonoSpacing.lg))

            conflictFiles.forEach { fileName ->
                Surface(
                    shape = MaterialTheme.shapes.largeIncreased,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(SonoSpacing.lg)) {
                        Text(
                            text = fileName,
                            style = MaterialTheme.typography.titleSmallEmphasized,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Spacer(modifier = Modifier.height(SonoSpacing.md))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(SonoSpacing.sm),
                        ) {
                            OutlinedButton(
                                onClick = { onKeepCurrent(fileName) },
                                shapes = ButtonDefaults.shapes(),
                                modifier = Modifier.weight(1f),
                            ) {
                                Text("Keep current")
                            }
                            Button(
                                onClick = { onUseConflict(fileName) },
                                shapes = ButtonDefaults.shapes(),
                                modifier = Modifier.weight(1f),
                            ) {
                                Text("Use conflict")
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(SonoSpacing.md))
            }
        }
    }
}

@Composable
private fun SyncConflictBanner(
    conflictFiles: List<String>,
    onBannerClick: () -> Unit,
    onRefreshClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.largeIncreased)
            .clickable(onClick = onBannerClick),
        shape = MaterialTheme.shapes.largeIncreased,
        color = MaterialTheme.colorScheme.errorContainer,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = SonoSpacing.lg, vertical = SonoSpacing.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Rounded.WarningAmber,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.size(20.dp),
            )
            Spacer(modifier = Modifier.width(SonoSpacing.md))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Syncthing conflict detected — tap to resolve",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                )
                Text(
                    text = conflictFiles.joinToString(", "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(onClick = onRefreshClick) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = "Re-check playlists",
                    tint = MaterialTheme.colorScheme.onErrorContainer,
                )
            }
        }
    }
}

private data class PlaylistArtworkTile(
    val model: Any?,
    val palette: OrbitalArtworkPalette,
)

private fun formatPlaylistTotalDuration(totalMs: Long): String {
    if (totalMs <= 0L) return ""
    val totalMinutes = (totalMs / 60_000L).toInt()
    if (totalMinutes < 1) return "< 1 min"
    val hours = totalMinutes / 60
    val minutes = totalMinutes % 60
    return if (hours > 0) {
        if (minutes > 0) "${hours}h ${minutes}m" else "${hours}h"
    } else {
        "$totalMinutes min"
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun AutoTimePlaylistCard(
    mix: AutoTimePlaylist,
    onClick: () -> Unit,
    onPlayClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val cardScale by animateFloatAsState(
        targetValue = if (isPressed) 0.97f else 1f,
        animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "autoPlaylistCardScale",
    )
    val songCountLabel = if (mix.tracks.size == 1) "1 song" else "${mix.tracks.size} songs"

    Surface(
        onClick = onClick,
        interactionSource = interactionSource,
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier
            .width(172.dp)
            .graphicsLayer {
                scaleX = cardScale
                scaleY = cardScale
            },
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(140.dp),
            ) {
                AutoTimePlaylistArtwork(
                    tracks = mix.tracks,
                    contentDescription = "${mix.title} cover",
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            brush = Brush.verticalGradient(
                                0.45f to Color.Transparent,
                                1.0f to Color.Black.copy(alpha = 0.36f),
                            ),
                        ),
                )
                Surface(
                    shape = CircleShape,
                    color = if (mix.isCurrentSlot) {
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.94f)
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.90f)
                    },
                    contentColor = if (mix.isCurrentSlot) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(10.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = mix.dayPart.icon(),
                            contentDescription = null,
                            modifier = Modifier.size(12.dp),
                        )
                        Text(
                            text = if (mix.isCurrentSlot) "Right now" else mix.dayPart.shortLabel,
                            style = MaterialTheme.typography.labelSmallEmphasized,
                        )
                    }
                }
                if (mix.tracks.isNotEmpty()) {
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
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(10.dp)
                            .size(38.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = "Play ${mix.title}",
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
            ) {
                Text(
                    text = mix.title,
                    style = MaterialTheme.typography.titleMediumEmphasized,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "$songCountLabel · ${mix.dayPart.hourRangeLabel}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun PlaylistGridCard(
    playlist: UiPlaylist,
    onClick: () -> Unit,
    onPlayClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val cardScale by animateFloatAsState(
        targetValue = if (isPressed) 0.97f else 1f,
        animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "playlistCardScale",
    )

    val mosaicTiles = remember(playlist.entries, playlist.artworkModel) {
        val uniqueFromEntries = playlist.entries
            .mapNotNull { entry ->
                val track = entry.track ?: return@mapNotNull null
                val model = track.artworkModel ?: return@mapNotNull null
                PlaylistArtworkTile(model = model, palette = track.artworkPalette)
            }
            .distinctBy { it.model }
            .take(4)

        when {
            uniqueFromEntries.size >= 4 -> uniqueFromEntries
            uniqueFromEntries.isNotEmpty() -> listOf(uniqueFromEntries.first())
            playlist.artworkModel != null -> listOf(
                PlaylistArtworkTile(
                    model = playlist.artworkModel,
                    palette = SonoArtworkPalettes.MidnightSignal,
                ),
            )
            else -> emptyList()
        }
    }

    val songCount = playlist.trackIds.size
    val countBadgeText = when (songCount) {
        0 -> "Empty"
        1 -> "1 song"
        else -> "$songCount songs"
    }
    val totalDurationMs = remember(playlist.entries) {
        playlist.entries.sumOf { it.track?.durationMs ?: 0L }
    }
    val footerSubtitle = remember(songCount, totalDurationMs, playlist.unresolvedCount) {
        val durationText = formatPlaylistTotalDuration(totalDurationMs)
        buildString {
            when {
                durationText.isNotEmpty() -> append(durationText)
                songCount == 0 -> append("Add songs to start")
                else -> append(countBadgeText)
            }
            if (playlist.unresolvedCount > 0) {
                if (isNotEmpty()) append(" · ")
                append("${playlist.unresolvedCount} missing")
            }
        }
    }

    Surface(
        onClick = onClick,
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
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f),
            ) {
                when {
                    mosaicTiles.size >= 4 -> {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                TrackArtwork(
                                    palette = mosaicTiles[0].palette,
                                    artworkModel = mosaicTiles[0].model,
                                    contentDescription = null,
                                    cornerRadius = 0.dp,
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight(),
                                )
                                TrackArtwork(
                                    palette = mosaicTiles[1].palette,
                                    artworkModel = mosaicTiles[1].model,
                                    contentDescription = null,
                                    cornerRadius = 0.dp,
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight(),
                                )
                            }
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                TrackArtwork(
                                    palette = mosaicTiles[2].palette,
                                    artworkModel = mosaicTiles[2].model,
                                    contentDescription = null,
                                    cornerRadius = 0.dp,
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight(),
                                )
                                TrackArtwork(
                                    palette = mosaicTiles[3].palette,
                                    artworkModel = mosaicTiles[3].model,
                                    contentDescription = null,
                                    cornerRadius = 0.dp,
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight(),
                                )
                            }
                        }
                    }

                    mosaicTiles.size == 1 -> {
                        TrackArtwork(
                            palette = mosaicTiles[0].palette,
                            artworkModel = mosaicTiles[0].model,
                            contentDescription = "${playlist.name} cover",
                            cornerRadius = 0.dp,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }

                    else -> {
                        PlaylistGeometricPlaceholder(
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }

                if (mosaicTiles.isNotEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                brush = Brush.verticalGradient(
                                    0.45f to Color.Transparent,
                                    1.0f to Color.Black.copy(alpha = 0.36f),
                                ),
                            ),
                    )
                }

                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.90f),
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(10.dp),
                ) {
                    Text(
                        text = countBadgeText,
                        style = MaterialTheme.typography.labelSmallEmphasized,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }

                if (songCount > 0) {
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
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(10.dp)
                            .size(40.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = "Play ${playlist.name}",
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
            ) {
                Text(
                    text = playlist.name,
                    style = MaterialTheme.typography.titleMediumEmphasized,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = footerSubtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PlaylistDetailScreen(
    playlist: UiPlaylist,
    availableTracks: List<UiTrack>,
    currentTrackId: Long?,
    onBackClick: () -> Unit,
    onPlayAllClick: () -> Unit,
    onTrackClick: (Long) -> Unit,
    modifier: Modifier = Modifier,
    isPlaying: Boolean = false,
    onAddTrack: (Long) -> Unit = {},
    onRemoveEntry: (Long, Int) -> Unit = { _, _ -> },
    onMoveEntry: (Int, Int) -> Unit = { _, _ -> },
    onRenamePlaylist: (String) -> Unit = {},
    onDeletePlaylist: () -> Unit = {},
) {
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val bottomClearance = LocalSonoBottomPadding.current
    val isMediumOrWider = currentWindowAdaptiveInfoV2().windowSizeClass.isWidthAtLeastBreakpoint(
        WindowSizeClass.WIDTH_DP_MEDIUM_LOWER_BOUND,
    )
    val horizontalMargin = if (isMediumOrWider) SonoSpacing.xl else SonoSpacing.lg

    var isEditMode by remember(playlist.id) { mutableStateOf(false) }
    var showMenu by remember { mutableStateOf(false) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var showAddTracksSheet by remember { mutableStateOf(false) }

    val entryKeys = remember(playlist.entries) {
        val counts = HashMap<Long, Int>(playlist.entries.size)
        playlist.entries.map { entry ->
            val occurrence = counts.getOrDefault(entry.entryId, 0)
            counts[entry.entryId] = occurrence + 1
            "${entry.entryId}#$occurrence"
        }
    }

    val resolvedTrackCount = playlist.trackIds.size
    val subtitleText = buildString {
        append(if (resolvedTrackCount == 1) "1 song" else "$resolvedTrackCount songs")
        if (playlist.unresolvedCount > 0) {
            append(" · ${playlist.unresolvedCount} unavailable")
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface),
        contentAlignment = Alignment.TopCenter,
    ) {
        if (isMediumOrWider) {
            Column(
                modifier = Modifier
                    .widthIn(max = SonoSpacing.maxContentWidth)
                    .fillMaxSize()
                    .padding(horizontal = horizontalMargin),
            ) {
                Spacer(modifier = Modifier.height(statusBarTop + SonoSpacing.md))
                PlaylistDetailTopBar(
                    hasEntries = playlist.entries.isNotEmpty(),
                    isEditMode = isEditMode,
                    showMenu = showMenu,
                    onBackClick = onBackClick,
                    onAddClick = { showAddTracksSheet = true },
                    onToggleEditMode = { isEditMode = !isEditMode },
                    onOpenMenu = { showMenu = true },
                    onDismissMenu = { showMenu = false },
                    onRenameClick = {
                        showMenu = false
                        showRenameDialog = true
                    },
                    onDeleteClick = {
                        showMenu = false
                        showDeleteDialog = true
                    },
                )
                Spacer(modifier = Modifier.height(SonoSpacing.lg))

                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(SonoSpacing.xl),
                ) {
                    Column(
                        modifier = Modifier
                            .width(280.dp)
                            .padding(bottom = navBarBottom + bottomClearance),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(220.dp)
                                .clip(MaterialTheme.shapes.extraLarge),
                        ) {
                            if (playlist.artworkModel != null) {
                                TrackArtwork(
                                    palette = playlist.entries.firstNotNullOfOrNull { it.track?.artworkPalette }
                                        ?: SonoArtworkPalettes.MidnightSignal,
                                    artworkModel = playlist.artworkModel,
                                    contentDescription = "${playlist.name} artwork",
                                    cornerRadius = 28.dp,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            } else {
                                PlaylistGeometricPlaceholder(modifier = Modifier.fillMaxSize())
                            }
                        }
                        Spacer(modifier = Modifier.height(SonoSpacing.lg))
                        Text(
                            text = playlist.name,
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.semantics { heading() },
                        )
                        Spacer(modifier = Modifier.height(SonoSpacing.xs))
                        Text(
                            text = subtitleText,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(modifier = Modifier.height(SonoSpacing.lg))
                        Button(
                            onClick = onPlayAllClick,
                            enabled = resolvedTrackCount > 0,
                            shapes = ButtonDefaults.shapes(),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                            ),
                            contentPadding = PaddingValues(horizontal = 24.dp),
                            modifier = Modifier.heightIn(min = ButtonDefaults.MediumContainerHeight),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Play",
                                style = MaterialTheme.typography.labelLargeEmphasized,
                            )
                        }
                    }

                    LazyColumn(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        contentPadding = PaddingValues(bottom = navBarBottom + bottomClearance),
                    ) {
                        if (playlist.entries.isEmpty()) {
                            item(key = "empty_playlist_entries") {
                                Text(
                                    text = "This playlist is empty. Tap + to add songs.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(vertical = SonoSpacing.xl),
                                )
                            }
                        } else {
                            itemsIndexed(
                                items = playlist.entries,
                                key = { index, _ -> entryKeys[index] },
                            ) { index, entry ->
                                PlaylistEntryRow(
                                    entry = entry,
                                    index = index,
                                    totalCount = playlist.entries.size,
                                    isEditMode = isEditMode,
                                    isCurrentTrack = entry.track?.id != null && entry.track.id == currentTrackId,
                                    isPlaying = isPlaying,
                                    onPlayTrack = { entry.track?.let { onTrackClick(it.id) } },
                                    onMoveUp = { onMoveEntry(index, index - 1) },
                                    onMoveDown = { onMoveEntry(index, index + 1) },
                                    onRemove = { onRemoveEntry(entry.entryId, index) },
                                    modifier = Modifier
                                        .animateItem(placementSpec = SonoMotion.spatialFast())
                                        .padding(bottom = if (index < playlist.entries.lastIndex) 2.dp else 0.dp),
                                )
                            }
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = horizontalMargin,
                    end = horizontalMargin,
                    top = statusBarTop + SonoSpacing.md,
                    bottom = navBarBottom + bottomClearance,
                ),
            ) {
                item(key = "detail_top_bar") {
                    PlaylistDetailTopBar(
                        hasEntries = playlist.entries.isNotEmpty(),
                        isEditMode = isEditMode,
                        showMenu = showMenu,
                        onBackClick = onBackClick,
                        onAddClick = { showAddTracksSheet = true },
                        onToggleEditMode = { isEditMode = !isEditMode },
                        onOpenMenu = { showMenu = true },
                        onDismissMenu = { showMenu = false },
                        onRenameClick = {
                            showMenu = false
                            showRenameDialog = true
                        },
                        onDeleteClick = {
                            showMenu = false
                            showDeleteDialog = true
                        },
                    )
                    Spacer(modifier = Modifier.height(SonoSpacing.lg))
                }

                item(key = "detail_hero") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(112.dp)
                                .clip(MaterialTheme.shapes.extraLarge),
                        ) {
                            if (playlist.artworkModel != null) {
                                TrackArtwork(
                                    palette = playlist.entries.firstNotNullOfOrNull { it.track?.artworkPalette }
                                        ?: SonoArtworkPalettes.MidnightSignal,
                                    artworkModel = playlist.artworkModel,
                                    contentDescription = "${playlist.name} artwork",
                                    cornerRadius = 24.dp,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            } else {
                                PlaylistGeometricPlaceholder(modifier = Modifier.fillMaxSize())
                            }
                        }
                        Spacer(modifier = Modifier.width(SonoSpacing.lg))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = playlist.name,
                                style = MaterialTheme.typography.headlineSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.semantics { heading() },
                            )
                            Spacer(modifier = Modifier.height(SonoSpacing.xs))
                            Text(
                                text = subtitleText,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(modifier = Modifier.height(SonoSpacing.md))
                            Button(
                                onClick = onPlayAllClick,
                                enabled = resolvedTrackCount > 0,
                                shapes = ButtonDefaults.shapes(),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary,
                                ),
                                contentPadding = PaddingValues(horizontal = 24.dp),
                                modifier = Modifier.heightIn(min = ButtonDefaults.MediumContainerHeight),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PlayArrow,
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp),
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Play",
                                    style = MaterialTheme.typography.labelLargeEmphasized,
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(SonoSpacing.xl))
                }

                if (playlist.entries.isEmpty()) {
                    item(key = "empty_playlist_entries") {
                        Text(
                            text = "This playlist is empty. Tap + to add songs.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = SonoSpacing.xl),
                        )
                    }
                } else {
                    itemsIndexed(
                        items = playlist.entries,
                        key = { index, _ -> entryKeys[index] },
                    ) { index, entry ->
                        PlaylistEntryRow(
                            entry = entry,
                            index = index,
                            totalCount = playlist.entries.size,
                            isEditMode = isEditMode,
                            isCurrentTrack = entry.track?.id != null && entry.track.id == currentTrackId,
                            isPlaying = isPlaying,
                            onPlayTrack = { entry.track?.let { onTrackClick(it.id) } },
                            onMoveUp = { onMoveEntry(index, index - 1) },
                            onMoveDown = { onMoveEntry(index, index + 1) },
                            onRemove = { onRemoveEntry(entry.entryId, index) },
                            modifier = Modifier
                                .animateItem(placementSpec = SonoMotion.spatialFast())
                                .padding(bottom = if (index < playlist.entries.lastIndex) 2.dp else 0.dp),
                        )
                    }
                }
            }
        }
    }

    if (showRenameDialog) {
        PlaylistNameDialog(
            title = "Rename playlist",
            confirmLabel = "Save",
            initialValue = playlist.name,
            onDismiss = { showRenameDialog = false },
            onConfirm = { newName ->
                showRenameDialog = false
                onRenamePlaylist(newName)
            },
        )
    }

    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text("Delete \"${playlist.name}\"?") },
            text = {
                Text("This removes the .m3u playlist file from your Music folder.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteDialog = false
                        onDeletePlaylist()
                    },
                ) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) {
                    Text("Cancel")
                }
            },
        )
    }

    if (showAddTracksSheet) {
        ModalBottomSheet(
            onDismissRequest = { showAddTracksSheet = false },
        ) {
            AddTracksToPlaylistSheetContent(
                tracks = availableTracks,
                existingTrackIds = playlist.trackIds.toSet(),
                onTrackSelected = { trackId ->
                    onAddTrack(trackId)
                },
            )
        }
    }
}

@Composable
private fun PlaylistDetailTopBar(
    hasEntries: Boolean,
    isEditMode: Boolean,
    showMenu: Boolean,
    onBackClick: () -> Unit,
    onAddClick: () -> Unit,
    onToggleEditMode: () -> Unit,
    onOpenMenu: () -> Unit,
    onDismissMenu: () -> Unit,
    onRenameClick: () -> Unit,
    onDeleteClick: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            onClick = onBackClick,
            modifier = Modifier.size(48.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                    tint = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
        Spacer(modifier = Modifier.width(SonoSpacing.md))
        Text(
            text = "Playlists",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )

        IconButton(onClick = onAddClick) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.PlaylistAdd,
                contentDescription = "Add songs",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        if (hasEntries) {
            IconButton(onClick = onToggleEditMode) {
                Icon(
                    imageVector = if (isEditMode) Icons.Rounded.Done else Icons.Rounded.Edit,
                    contentDescription = if (isEditMode) "Done editing" else "Edit playlist order",
                    tint = if (isEditMode) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
        }

        Box {
            IconButton(onClick = onOpenMenu) {
                Icon(
                    imageVector = Icons.Rounded.MoreVert,
                    contentDescription = "More options",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            DropdownMenu(
                expanded = showMenu,
                onDismissRequest = onDismissMenu,
            ) {
                DropdownMenuItem(
                    text = { Text("Rename") },
                    onClick = onRenameClick,
                )
                DropdownMenuItem(
                    text = { Text("Delete") },
                    onClick = onDeleteClick,
                )
            }
        }
    }
}

@Composable
private fun PlaylistEntryRow(
    entry: UiPlaylistEntry,
    index: Int,
    totalCount: Int,
    isEditMode: Boolean,
    isCurrentTrack: Boolean,
    isPlaying: Boolean,
    onPlayTrack: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val rowShape = segmentedListItemShape(index = index, count = totalCount)
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(modifier = Modifier.weight(1f)) {
            if (entry.track != null) {
                TrackListRow(
                    track = entry.track,
                    isCurrentTrack = isCurrentTrack,
                    isPlaying = isPlaying,
                    onClick = onPlayTrack,
                    containerShape = rowShape,
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                )
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(rowShape)
                        .background(MaterialTheme.colorScheme.surfaceContainerLow)
                        .padding(vertical = SonoSpacing.xs + 2.dp, horizontal = SonoSpacing.md),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.size(50.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.MusicOff,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(SonoSpacing.md + 2.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = entry.title,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "Unavailable · ${entry.relativePath}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }

        if (isEditMode) {
            IconButton(
                onClick = onMoveUp,
                enabled = index > 0,
            ) {
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowUp,
                    contentDescription = "Move up",
                )
            }
            IconButton(
                onClick = onMoveDown,
                enabled = index < totalCount - 1,
            ) {
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowDown,
                    contentDescription = "Move down",
                )
            }
            IconButton(onClick = onRemove) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Remove from playlist",
                )
            }
        }
    }
}

@Composable
private fun AddTracksToPlaylistSheetContent(
    tracks: List<UiTrack>,
    existingTrackIds: Set<Long>,
    onTrackSelected: (Long) -> Unit,
) {
    var query by remember { mutableStateOf("") }
    val filtered = remember(tracks, query) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            tracks
        } else {
            tracks.filter { track ->
                track.title.contains(trimmed, ignoreCase = true) ||
                    track.artist.contains(trimmed, ignoreCase = true)
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = SonoSpacing.lg + 4.dp)
            .padding(bottom = SonoSpacing.xl),
    ) {
        Text(
            text = "Add songs",
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.semantics { heading() },
        )
        Spacer(modifier = Modifier.height(SonoSpacing.md))
        SonoSearchBar(
            query = query,
            onQueryChange = { query = it },
            placeholder = "Filter songs",
        )
        Spacer(modifier = Modifier.height(SonoSpacing.md))
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 360.dp),
        ) {
            items(
                items = filtered,
                key = { it.id },
            ) { track ->
                val alreadyAdded = track.id in existingTrackIds
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(modifier = Modifier.weight(1f)) {
                        TrackListRow(
                            track = track,
                            isCurrentTrack = false,
                            onClick = {
                                if (!alreadyAdded) {
                                    onTrackSelected(track.id)
                                }
                            },
                        )
                    }
                    if (alreadyAdded) {
                        Icon(
                            imageVector = Icons.Rounded.Done,
                            contentDescription = "Already in playlist",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(end = SonoSpacing.sm),
                        )
                    } else {
                        IconButton(onClick = { onTrackSelected(track.id) }) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = "Add to playlist",
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PlaylistNameDialog(
    title: String,
    confirmLabel: String,
    initialValue: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var text by remember(initialValue) { mutableStateOf(initialValue) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                singleLine = true,
                label = { Text("Playlist name") },
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(text.trim()) },
                enabled = text.isNotBlank(),
            ) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )
}

@Preview(showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun PlaylistsScreenPreview() {
    SonoTheme {
        Box(modifier = Modifier.fillMaxSize()) {
            PlaylistsScreen(
                uiState = SonoSampleData.initialState,
                onSearchQueryChange = {},
                onPlaylistClick = {},
            )
            SonoFloatingBottomBar(
                selectedTab = SonoTopLevelTab.Playlists,
                isPlaying = false,
                currentTrack = SonoSampleData.initialState.playback.currentTrack,
                onTabSelected = {},
                onNowPlayingClick = {},
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
    }
}
