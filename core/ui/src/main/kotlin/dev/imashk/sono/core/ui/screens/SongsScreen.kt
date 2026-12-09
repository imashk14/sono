package dev.imashk.sono.core.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.defaultMinSize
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DriveFileMove
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.Done
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.window.core.layout.WindowSizeClass
import dev.imashk.sono.core.data.preferences.SongSortOrder
import dev.imashk.sono.core.ui.components.FastScrollbar
import dev.imashk.sono.core.ui.components.SonoFloatingBottomBar
import dev.imashk.sono.core.ui.components.SonoSearchBar
import dev.imashk.sono.core.ui.components.SonoTopLevelTab
import dev.imashk.sono.core.ui.components.TrackArtwork
import dev.imashk.sono.core.ui.components.TrackListRow
import dev.imashk.sono.core.ui.model.LibraryGrouping
import dev.imashk.sono.core.ui.model.LibrarySection
import dev.imashk.sono.core.ui.model.SonoSampleData
import dev.imashk.sono.core.ui.model.SonoUiState
import dev.imashk.sono.core.ui.model.UiAlbum
import dev.imashk.sono.core.ui.model.UiArtist
import dev.imashk.sono.core.ui.model.UiFolder
import dev.imashk.sono.core.ui.theme.LocalSonoBottomPadding
import dev.imashk.sono.core.ui.theme.SonoSpacing
import dev.imashk.sono.core.ui.theme.SonoTheme

@Composable
fun SongsScreen(
    uiState: SonoUiState,
    onSearchQueryChange: (String) -> Unit,
    onTrackClick: (Long) -> Unit,
    modifier: Modifier = Modifier,
    searchFocusRequestId: Int = 0,
    onSearchFocusRequestHandled: (Int) -> Unit = {},
    onTrackLongClick: (Long) -> Unit = {},
    onAlbumClick: (String) -> Unit = {},
    onArtistClick: (String) -> Unit = {},
    onSortOrderChange: (SongSortOrder) -> Unit = {},
    onFolderTrackClick: (List<Long>, Long) -> Unit = { _, trackId -> onTrackClick(trackId) },
) {
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val bottomClearance = LocalSonoBottomPadding.current
    val isMediumOrWider = currentWindowAdaptiveInfoV2().windowSizeClass.isWidthAtLeastBreakpoint(
        WindowSizeClass.WIDTH_DP_MEDIUM_LOWER_BOUND,
    )
    val horizontalMargin = if (isMediumOrWider) SonoSpacing.xl else SonoSpacing.lg

    var selectedSection by rememberSaveable { mutableStateOf(LibrarySection.SONGS) }
    var currentFolderPath by rememberSaveable { mutableStateOf("") }
    var showSortMenu by remember { mutableStateOf(false) }

    val searchFocusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current
    val currentOnSearchFocusRequestHandled by rememberUpdatedState(onSearchFocusRequestHandled)

    LaunchedEffect(searchFocusRequestId) {
        if (searchFocusRequestId > 0) {
            searchFocusRequester.requestFocus()
            keyboardController?.show()
            currentOnSearchFocusRequestHandled(searchFocusRequestId)
        }
    }

    BackHandler(
        enabled = selectedSection == LibrarySection.FOLDERS && currentFolderPath.isNotEmpty(),
    ) {
        currentFolderPath = currentFolderPath.substringBeforeLast('/', "")
    }

    val query = uiState.searchQuery.trim()
    val filteredTracks = remember(uiState.tracks, query) {
        if (query.isEmpty()) {
            uiState.tracks
        } else {
            uiState.tracks.filter { track ->
                track.title.contains(query, ignoreCase = true) ||
                    track.artist.contains(query, ignoreCase = true) ||
                    track.album.contains(query, ignoreCase = true)
            }
        }
    }

    val filteredAlbums = remember(uiState.albums, query) {
        if (query.isEmpty()) {
            uiState.albums
        } else {
            uiState.albums.filter { album ->
                album.title.contains(query, ignoreCase = true) ||
                    album.artist.contains(query, ignoreCase = true)
            }
        }
    }

    val filteredArtists = remember(uiState.artists, query) {
        if (query.isEmpty()) {
            uiState.artists
        } else {
            uiState.artists.filter { artist ->
                artist.name.contains(query, ignoreCase = true)
            }
        }
    }

    val folderListing = remember(uiState.tracks, currentFolderPath) {
        LibraryGrouping.listFolderContents(uiState.tracks, currentFolderPath)
    }

    val filteredFolderTracks = remember(folderListing.tracks, uiState.tracks, query) {
        if (query.isEmpty()) {
            folderListing.tracks
        } else {
            uiState.tracks.filter { track ->
                track.title.contains(query, ignoreCase = true) ||
                    track.artist.contains(query, ignoreCase = true) ||
                    track.folderPath.contains(query, ignoreCase = true)
            }
        }
    }

    val filteredSubfolders = remember(folderListing.subfolders, query) {
        if (query.isEmpty()) {
            folderListing.subfolders
        } else {
            folderListing.subfolders.filter { folder ->
                folder.name.contains(query, ignoreCase = true) ||
                    folder.path.contains(query, ignoreCase = true)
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
        Column(
            modifier = Modifier
                .widthIn(max = SonoSpacing.maxContentWidth)
                .fillMaxSize(),
        ) {
            Spacer(modifier = Modifier.height(statusBarTop + SonoSpacing.md))

            SonoSearchBar(
                query = uiState.searchQuery,
                onQueryChange = onSearchQueryChange,
                focusRequester = searchFocusRequester,
                modifier = Modifier.padding(horizontal = horizontalMargin),
            )

            Spacer(modifier = Modifier.height(SonoSpacing.sm))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = horizontalMargin, end = horizontalMargin - SonoSpacing.sm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LazyRow(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(SonoSpacing.sm),
                ) {
                    items(
                        items = LibrarySection.entries,
                        key = { it.name },
                    ) { section ->
                        val selected = section == selectedSection
                        FilterChip(
                            selected = selected,
                            onClick = { selectedSection = section },
                            label = {
                                Text(
                                    text = section.label,
                                    style = MaterialTheme.typography.labelLarge,
                                )
                            },
                            shape = CircleShape,
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onSecondaryContainer,
                            ),
                        )
                    }
                }

                if (selectedSection == LibrarySection.SONGS) {
                    Box {
                        IconButton(onClick = { showSortMenu = true }) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Sort,
                                contentDescription = "Sort songs",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        DropdownMenu(
                            expanded = showSortMenu,
                            onDismissRequest = { showSortMenu = false },
                        ) {
                            SongSortOrder.entries.forEach { order ->
                                DropdownMenuItem(
                                    text = { Text(order.label) },
                                    trailingIcon = {
                                        if (order == uiState.songSortOrder) {
                                            Icon(
                                                imageVector = Icons.Rounded.Done,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                            )
                                        }
                                    },
                                    onClick = {
                                        showSortMenu = false
                                        onSortOrderChange(order)
                                    },
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(SonoSpacing.xs))

            Box(modifier = Modifier.weight(1f)) {
                val bottomPadding = navBarBottom + bottomClearance

                when (selectedSection) {
                    LibrarySection.SONGS -> {
                        val listState = rememberLazyListState()
                        if (filteredTracks.isEmpty()) {
                            EmptySectionMessage(
                                message = when {
                                    uiState.scanState.isScanning -> "Scanning your music library…"
                                    query.isNotBlank() -> "No matching songs found."
                                    else -> "No songs found in the selected Music folder."
                                },
                            )
                        } else {
                            LazyColumn(
                                state = listState,
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(
                                    start = horizontalMargin,
                                    end = horizontalMargin,
                                    top = SonoSpacing.sm,
                                    bottom = bottomPadding,
                                ),
                            ) {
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
                                    Spacer(modifier = Modifier.height(SonoSpacing.sm))
                                }
                            }

                            FastScrollbar(
                                listState = listState,
                                itemCount = filteredTracks.size,
                                headerItemCount = 0,
                                labelForIndex = { idx ->
                                    val track = filteredTracks.getOrNull(idx) ?: return@FastScrollbar ""
                                    when (uiState.songSortOrder) {
                                        SongSortOrder.TITLE_ASC -> LibraryGrouping.sectionLetter(track.title)
                                        SongSortOrder.ARTIST_ASC -> LibraryGrouping.sectionLetter(track.artist)
                                        SongSortOrder.ALBUM_ASC -> LibraryGrouping.sectionLetter(track.album)
                                        SongSortOrder.YEAR_DESC -> track.releaseYear.takeIf { it > 0 }?.toString() ?: "#"
                                        SongSortOrder.RECENTLY_MODIFIED -> ""
                                    }
                                },
                                modifier = Modifier
                                    .align(Alignment.CenterEnd)
                                    .padding(bottom = bottomPadding),
                            )
                        }
                    }

                    LibrarySection.ALBUMS -> {
                        if (filteredAlbums.isEmpty()) {
                            EmptySectionMessage(
                                message = if (query.isNotBlank()) "No matching albums found." else "No albums found.",
                            )
                        } else {
                            LazyVerticalGrid(
                                columns = GridCells.Adaptive(minSize = 156.dp),
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(
                                    start = horizontalMargin,
                                    end = horizontalMargin,
                                    top = SonoSpacing.sm,
                                    bottom = bottomPadding,
                                ),
                                horizontalArrangement = Arrangement.spacedBy(SonoSpacing.md),
                                verticalArrangement = Arrangement.spacedBy(SonoSpacing.lg),
                            ) {
                                items(
                                    items = filteredAlbums,
                                    key = { it.albumKey },
                                ) { album ->
                                    AlbumGridCard(
                                        album = album,
                                        onClick = { onAlbumClick(album.albumKey) },
                                    )
                                }
                            }
                        }
                    }

                    LibrarySection.ARTISTS -> {
                        val listState = rememberLazyListState()
                        if (filteredArtists.isEmpty()) {
                            EmptySectionMessage(
                                message = if (query.isNotBlank()) "No matching artists found." else "No artists found.",
                            )
                        } else {
                            LazyColumn(
                                state = listState,
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(
                                    start = horizontalMargin,
                                    end = horizontalMargin,
                                    top = SonoSpacing.sm,
                                    bottom = bottomPadding,
                                ),
                            ) {
                                items(
                                    items = filteredArtists,
                                    key = { it.name },
                                ) { artist ->
                                    ArtistListRow(
                                        artist = artist,
                                        onClick = { onArtistClick(artist.name) },
                                    )
                                    Spacer(modifier = Modifier.height(SonoSpacing.sm))
                                }
                            }

                            FastScrollbar(
                                listState = listState,
                                itemCount = filteredArtists.size,
                                headerItemCount = 0,
                                labelForIndex = { idx ->
                                    filteredArtists.getOrNull(idx)?.let {
                                        LibraryGrouping.sectionLetter(it.name)
                                    } ?: ""
                                },
                                modifier = Modifier
                                    .align(Alignment.CenterEnd)
                                    .padding(bottom = bottomPadding),
                            )
                        }
                    }

                    LibrarySection.FOLDERS -> {
                        val folderQueueIds = remember(filteredFolderTracks) {
                            filteredFolderTracks.map { it.id }
                        }
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(
                                start = horizontalMargin,
                                end = horizontalMargin,
                                top = SonoSpacing.sm,
                                bottom = bottomPadding,
                            ),
                        ) {
                            if (currentFolderPath.isNotEmpty() && query.isEmpty()) {
                                item(key = "folder_parent") {
                                    Surface(
                                        shape = MaterialTheme.shapes.medium,
                                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                                        onClick = {
                                            currentFolderPath = currentFolderPath.substringBeforeLast('/', "")
                                        },
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .defaultMinSize(minHeight = 56.dp)
                                                .padding(horizontal = SonoSpacing.md, vertical = SonoSpacing.md),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Icon(
                                                imageVector = Icons.AutoMirrored.Rounded.DriveFileMove,
                                                contentDescription = "Parent folder",
                                                tint = MaterialTheme.colorScheme.primary,
                                            )
                                            Spacer(modifier = Modifier.width(SonoSpacing.md))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = "..",
                                                    style = MaterialTheme.typography.titleMedium,
                                                    color = MaterialTheme.colorScheme.onSurface,
                                                )
                                                Text(
                                                    text = currentFolderPath,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(SonoSpacing.md))
                                }
                            }

                            if (filteredSubfolders.isEmpty() && filteredFolderTracks.isEmpty()) {
                                item(key = "empty_folder") {
                                    EmptySectionMessage(
                                        message = if (query.isNotBlank()) "No matching folders or tracks." else "This folder is empty.",
                                    )
                                }
                            } else {
                                items(
                                    items = filteredSubfolders,
                                    key = { "folder_${it.path}" },
                                ) { folder ->
                                    FolderRow(
                                        folder = folder,
                                        onClick = { currentFolderPath = folder.path },
                                    )
                                    Spacer(modifier = Modifier.height(SonoSpacing.sm))
                                }

                                items(
                                    items = filteredFolderTracks,
                                    key = { it.id },
                                ) { track ->
                                    TrackListRow(
                                        track = track,
                                        isCurrentTrack = track.id == uiState.playback.currentTrack?.id,
                                        onClick = { onFolderTrackClick(folderQueueIds, track.id) },
                                        onLongClick = { onTrackLongClick(track.id) },
                                    )
                                    Spacer(modifier = Modifier.height(SonoSpacing.sm))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptySectionMessage(
    message: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text = message,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.padding(horizontal = SonoSpacing.lg, vertical = SonoSpacing.xl),
    )
}

@Composable
private fun AlbumGridCard(
    album: UiAlbum,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .clickable(onClick = onClick)
            .padding(bottom = SonoSpacing.xs),
    ) {
        TrackArtwork(
            palette = album.artworkPalette,
            artworkModel = album.artworkModel,
            contentDescription = "${album.title} cover",
            cornerRadius = 16.dp,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f),
        )
        Spacer(modifier = Modifier.height(SonoSpacing.sm))
        Text(
            text = album.title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = album.artist,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun ArtistListRow(
    artist: UiArtist,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val albumLabel = if (artist.albumCount == 1) "1 album" else "${artist.albumCount} albums"
    val songLabel = if (artist.trackIds.size == 1) "1 song" else "${artist.trackIds.size} songs"

    Row(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 56.dp)
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
            .padding(vertical = SonoSpacing.xs + 2.dp, horizontal = SonoSpacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TrackArtwork(
            palette = artist.artworkPalette,
            artworkModel = artist.artworkModel,
            contentDescription = "${artist.name} artwork",
            cornerRadius = 25.dp,
            modifier = Modifier.size(50.dp),
        )
        Spacer(modifier = Modifier.width(SonoSpacing.md + 2.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = artist.name,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "$albumLabel · $songLabel",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun FolderRow(
    folder: UiFolder,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val subtitle = buildString {
        if (folder.subfolderCount > 0) {
            append(if (folder.subfolderCount == 1) "1 folder" else "${folder.subfolderCount} folders")
            append(" · ")
        }
        append(if (folder.trackCount == 1) "1 song" else "${folder.trackCount} songs")
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 56.dp)
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
            .padding(vertical = SonoSpacing.xs + 2.dp, horizontal = SonoSpacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.secondaryContainer,
            modifier = Modifier.size(50.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Rounded.Folder,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.size(24.dp),
                )
            }
        }
        Spacer(modifier = Modifier.width(SonoSpacing.md + 2.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = folder.name,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Preview(showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun SongsScreenPreview() {
    SonoTheme {
        Box(modifier = Modifier.fillMaxSize()) {
            SongsScreen(
                uiState = SonoSampleData.initialState,
                onSearchQueryChange = {},
                onTrackClick = {},
            )
            SonoFloatingBottomBar(
                selectedTab = SonoTopLevelTab.Songs,
                isPlaying = false,
                onTabSelected = {},
                onNowPlayingClick = {},
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
    }
}
