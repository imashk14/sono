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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Add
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
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.window.core.layout.WindowSizeClass
import coil3.compose.AsyncImage
import dev.imashk.sono.core.ui.components.PlaylistGeometricPlaceholder
import dev.imashk.sono.core.ui.components.SonoFloatingBottomBar
import dev.imashk.sono.core.ui.components.SonoSearchBar
import dev.imashk.sono.core.ui.components.SonoTopLevelTab
import dev.imashk.sono.core.ui.components.TrackArtwork
import dev.imashk.sono.core.ui.components.TrackListRow
import dev.imashk.sono.core.ui.components.segmentedListItemShape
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

@Composable
fun PlaylistsScreen(
    uiState: SonoUiState,
    onSearchQueryChange: (String) -> Unit,
    onPlaylistClick: (Long) -> Unit,
    modifier: Modifier = Modifier,
    onCreatePlaylist: (String) -> Unit = {},
    onRefreshPlaylists: () -> Unit = {},
    onDismissConflict: (String) -> Unit = {},
    onKeepConflict: (String) -> Unit = {},
) {
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val bottomClearance = LocalSonoBottomPadding.current
    val isMediumOrWider = currentWindowAdaptiveInfoV2().windowSizeClass.isWidthAtLeastBreakpoint(
        WindowSizeClass.WIDTH_DP_MEDIUM_LOWER_BOUND,
    )
    val horizontalMargin = if (isMediumOrWider) SonoSpacing.xl else SonoSpacing.lg

    var showCreateDialog by remember { mutableStateOf(false) }
    var showConflictSheet by remember { mutableStateOf(false) }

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

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
            .imePadding(),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 156.dp),
            modifier = Modifier
                .widthIn(max = SonoSpacing.maxContentWidth)
                .fillMaxSize(),
            contentPadding = PaddingValues(
                start = horizontalMargin,
                end = horizontalMargin,
                top = statusBarTop + SonoSpacing.md,
                bottom = navBarBottom + bottomClearance,
            ),
            horizontalArrangement = Arrangement.spacedBy(SonoSpacing.md),
            verticalArrangement = Arrangement.spacedBy(SonoSpacing.lg),
        ) {
            item(
                key = "search_bar",
                span = { GridItemSpan(maxLineSpan) },
            ) {
                @OptIn(ExperimentalMaterial3ExpressiveApi::class)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(SonoSpacing.md),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SonoSearchBar(
                        query = uiState.searchQuery,
                        onQueryChange = onSearchQueryChange,
                        modifier = Modifier.weight(1f),
                    )
                    FilledTonalIconButton(
                        onClick = { showCreateDialog = true },
                        shapes = IconButtonDefaults.shapes(
                            shape = RoundedCornerShape(18.dp),
                            pressedShape = RoundedCornerShape(12.dp),
                        ),
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        ),
                        modifier = Modifier.size(56.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = "Create playlist",
                        )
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

            if (filteredPlaylists.isEmpty()) {
                item(
                    key = "empty_playlists",
                    span = { GridItemSpan(maxLineSpan) },
                ) {
                    if (uiState.searchQuery.isNotBlank()) {
                        Text(
                            text = "No matching playlists found.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = SonoSpacing.xl),
                        )
                    } else {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.extraLarge,
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(SonoSpacing.lg + 4.dp),
                            ) {
                                Text(
                                    text = "No playlists yet",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Spacer(modifier = Modifier.height(SonoSpacing.xs))
                                Text(
                                    text = "Create a .m3u playlist or sync existing ones into the root of your Music folder.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Spacer(modifier = Modifier.height(SonoSpacing.lg))
                                Row(horizontalArrangement = Arrangement.spacedBy(SonoSpacing.md)) {
                                    Button(
                                        onClick = { showCreateDialog = true },
                                        shape = CircleShape,
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Add,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Create playlist")
                                    }
                                    OutlinedButton(
                                        onClick = onRefreshPlaylists,
                                        shape = CircleShape,
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Refresh,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Sync")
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

@OptIn(ExperimentalMaterial3Api::class)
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
                style = MaterialTheme.typography.titleLarge,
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
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(SonoSpacing.lg)) {
                        Text(
                            text = fileName,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Spacer(modifier = Modifier.height(SonoSpacing.md))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(SonoSpacing.sm),
                        ) {
                            OutlinedButton(
                                onClick = { onKeepCurrent(fileName) },
                                shape = CircleShape,
                                modifier = Modifier.weight(1f),
                            ) {
                                Text("Keep current")
                            }
                            Button(
                                onClick = { onUseConflict(fileName) },
                                shape = CircleShape,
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
            .clip(MaterialTheme.shapes.large)
            .clickable(onClick = onBannerClick),
        shape = MaterialTheme.shapes.large,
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

@Composable
private fun PlaylistGridCard(
    playlist: UiPlaylist,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = MaterialTheme.shapes.extraLarge
    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .clip(shape)
            .clickable(onClick = onClick),
    ) {
        PlaylistGeometricPlaceholder(
            modifier = Modifier.fillMaxSize(),
        )

        if (playlist.artworkModel != null) {
            AsyncImage(
                model = playlist.artworkModel,
                contentDescription = "${playlist.name} cover",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        brush = Brush.verticalGradient(
                            0.0f to Color.Transparent,
                            0.35f to Color.Transparent,
                            1.0f to Color.Black.copy(alpha = 0.80f),
                        ),
                    ),
            )
            Text(
                text = playlist.name,
                style = MaterialTheme.typography.titleMedium,
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(horizontal = SonoSpacing.lg, vertical = SonoSpacing.md + 2.dp),
            )
        } else {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.94f),
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth(),
            ) {
                Text(
                    text = playlist.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = SonoSpacing.lg, vertical = SonoSpacing.md),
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
