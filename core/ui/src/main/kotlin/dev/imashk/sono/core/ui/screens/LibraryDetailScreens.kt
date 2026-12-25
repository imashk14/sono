package dev.imashk.sono.core.ui.screens

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.compose.material3.carousel.HorizontalMultiBrowseCarousel
import androidx.compose.material3.carousel.rememberCarouselState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.window.core.layout.WindowSizeClass
import dev.imashk.sono.core.model.ArtistInfo
import dev.imashk.sono.core.model.ArtistInfoStatus
import dev.imashk.sono.core.ui.R
import dev.imashk.sono.core.ui.components.NowPlayingEqualizerBadge
import dev.imashk.sono.core.ui.components.TrackArtwork
import dev.imashk.sono.core.ui.components.TrackListRow
import dev.imashk.sono.core.ui.components.segmentedListItemShape
import dev.imashk.sono.core.ui.model.UiAlbum
import dev.imashk.sono.core.ui.model.UiArtist
import dev.imashk.sono.core.ui.model.UiTrack
import dev.imashk.sono.core.ui.model.formatDuration
import dev.imashk.sono.core.ui.theme.LocalSonoBottomPadding
import dev.imashk.sono.core.ui.theme.SonoSpacing
import java.io.File
import java.util.Locale

@Composable
fun AlbumDetailScreen(
    album: UiAlbum,
    tracks: List<UiTrack>,
    currentTrackId: Long?,
    onBackClick: () -> Unit,
    onPlayAllClick: () -> Unit,
    onShuffleClick: () -> Unit,
    onTrackClick: (Long) -> Unit,
    modifier: Modifier = Modifier,
    isPlaying: Boolean = false,
    onTrackLongClick: (Long) -> Unit = {},
    onArtistClick: (() -> Unit)? = null,
) {
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val bottomClearance = LocalSonoBottomPadding.current
    val isMediumOrWider = currentWindowAdaptiveInfoV2().windowSizeClass.isWidthAtLeastBreakpoint(
        WindowSizeClass.WIDTH_DP_MEDIUM_LOWER_BOUND,
    )
    val horizontalMargin = if (isMediumOrWider) SonoSpacing.xl else SonoSpacing.lg

    val metaSubtitle = buildString {
        if (album.releaseYear > 0) {
            append(album.releaseYear)
            append(" · ")
        }
        append(if (tracks.size == 1) "1 song" else "${tracks.size} songs")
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
                DetailBackHeader(sectionLabel = "Albums", onBackClick = onBackClick)
                Spacer(modifier = Modifier.height(SonoSpacing.lg))

                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(SonoSpacing.xl),
                ) {
                    Column(
                        modifier = Modifier
                            .width(280.dp)
                            .fillMaxHeight()
                            .verticalScroll(rememberScrollState())
                            .padding(bottom = navBarBottom + bottomClearance),
                    ) {
                        TrackArtwork(
                            palette = album.artworkPalette,
                            artworkModel = album.artworkModel,
                            contentDescription = "${album.title} cover",
                            cornerRadius = 24.dp,
                            modifier = Modifier.size(220.dp),
                        )
                        Spacer(modifier = Modifier.height(SonoSpacing.lg))
                        Text(
                            text = album.title,
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.semantics { heading() },
                        )
                        Spacer(modifier = Modifier.height(SonoSpacing.xs))
                        AlbumArtistHeaderLink(
                            artistName = album.artist,
                            onArtistClick = onArtistClick,
                        )
                        Text(
                            text = metaSubtitle,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(modifier = Modifier.height(SonoSpacing.lg))
                        PlayAndShuffleRow(
                            enabled = tracks.isNotEmpty(),
                            onPlayAllClick = onPlayAllClick,
                            onShuffleClick = onShuffleClick,
                        )
                    }

                    LazyColumn(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        contentPadding = PaddingValues(bottom = navBarBottom + bottomClearance),
                    ) {
                        itemsIndexed(
                            items = tracks,
                            key = { _, track -> track.id },
                        ) { index, track ->
                            AlbumTrackRow(
                                track = track,
                                index = index,
                                totalCount = tracks.size,
                                isCurrentTrack = track.id == currentTrackId,
                                isPlaying = isPlaying,
                                onClick = { onTrackClick(track.id) },
                                onLongClick = { onTrackLongClick(track.id) },
                            )
                            if (index < tracks.lastIndex) {
                                Spacer(modifier = Modifier.height(2.dp))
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
                item(key = "album_top_bar") {
                    DetailBackHeader(
                        sectionLabel = "Albums",
                        onBackClick = onBackClick,
                    )
                    Spacer(modifier = Modifier.height(SonoSpacing.lg))
                }

                item(key = "album_hero") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TrackArtwork(
                            palette = album.artworkPalette,
                            artworkModel = album.artworkModel,
                            contentDescription = "${album.title} cover",
                            cornerRadius = 24.dp,
                            modifier = Modifier.size(124.dp),
                        )
                        Spacer(modifier = Modifier.width(SonoSpacing.lg))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = album.title,
                                style = MaterialTheme.typography.headlineSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.semantics { heading() },
                            )
                            Spacer(modifier = Modifier.height(SonoSpacing.xs))
                            AlbumArtistHeaderLink(
                                artistName = album.artist,
                                onArtistClick = onArtistClick,
                            )
                            Text(
                                text = metaSubtitle,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(SonoSpacing.lg))
                    PlayAndShuffleRow(
                        enabled = tracks.isNotEmpty(),
                        onPlayAllClick = onPlayAllClick,
                        onShuffleClick = onShuffleClick,
                    )
                    Spacer(modifier = Modifier.height(SonoSpacing.xl))
                }

                itemsIndexed(
                    items = tracks,
                    key = { _, track -> track.id },
                ) { index, track ->
                    AlbumTrackRow(
                        track = track,
                        index = index,
                        totalCount = tracks.size,
                        isCurrentTrack = track.id == currentTrackId,
                        isPlaying = isPlaying,
                        onClick = { onTrackClick(track.id) },
                        onLongClick = { onTrackLongClick(track.id) },
                    )
                    if (index < tracks.lastIndex) {
                        Spacer(modifier = Modifier.height(2.dp))
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun AlbumArtistHeaderLink(
    artistName: String,
    onArtistClick: (() -> Unit)?,
) {
    if (onArtistClick != null) {
        val goToArtistLabel = stringResource(R.string.sono_cd_go_to_artist)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .clickable(
                    role = Role.Button,
                    onClickLabel = goToArtistLabel,
                    onClick = onArtistClick,
                )
                .padding(vertical = 2.dp),
        ) {
            Text(
                text = artistName,
                style = MaterialTheme.typography.titleSmallEmphasized,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            Spacer(modifier = Modifier.width(2.dp))
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp),
            )
        }
    } else {
        Text(
            text = artistName,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
fun ArtistDetailScreen(
    artist: UiArtist,
    albums: List<UiAlbum>,
    tracks: List<UiTrack>,
    currentTrackId: Long?,
    onBackClick: () -> Unit,
    onPlayAllClick: () -> Unit,
    onShuffleClick: () -> Unit,
    onAlbumClick: (String) -> Unit,
    onTrackClick: (Long) -> Unit,
    modifier: Modifier = Modifier,
    isPlaying: Boolean = false,
    onTrackLongClick: (Long) -> Unit = {},
    artistInfo: ArtistInfo? = null,
    isArtistInfoLoading: Boolean = false,
    autoFetchArtistInfo: Boolean = false,
    localPlayCount: Int? = null,
    onRequestArtistInfoIfNeeded: () -> Unit = {},
    onFetchArtistInfo: (Boolean) -> Unit = {},
) {
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val bottomClearance = LocalSonoBottomPadding.current
    val isMediumOrWider = currentWindowAdaptiveInfoV2().windowSizeClass.isWidthAtLeastBreakpoint(
        WindowSizeClass.WIDTH_DP_MEDIUM_LOWER_BOUND,
    )
    val horizontalMargin = if (isMediumOrWider) SonoSpacing.xl else SonoSpacing.lg
    val uriHandler = LocalUriHandler.current

    LaunchedEffect(artist.name, autoFetchArtistInfo) {
        if (autoFetchArtistInfo) {
            onRequestArtistInfoIfNeeded()
        }
    }

    val albumCountLabel = if (artist.albumCount == 1) "1 album" else "${artist.albumCount} albums"
    val songCountLabel = if (tracks.size == 1) "1 song" else "${tracks.size} songs"
    val totalDurationMs = remember(tracks) { tracks.sumOf { it.durationMs.coerceAtLeast(0L) } }
    val sortedAlbums = remember(albums) {
        albums.sortedWith(
            compareByDescending<UiAlbum> { it.releaseYear }
                .thenBy { it.title.lowercase(Locale.ROOT) },
        )
    }

    val portraitModel = remember(artistInfo?.imageFilePath, artist.imageFilePath, artist.artworkModel) {
        artistInfo?.imageFilePath?.let(::File)
            ?: artist.imageFilePath?.let(::File)
            ?: artist.artworkModel
    }

    val remoteSubtitle = remember(artistInfo) {
        if (artistInfo?.status == ArtistInfoStatus.FOUND) {
            listOfNotNull(
                artistInfo.artistType?.takeIf { it.isNotBlank() },
                artistInfo.origin?.takeIf { it.isNotBlank() },
                artistInfo.activeYears?.takeIf { it.isNotBlank() },
            ).joinToString(" · ")
        } else {
            ""
        }
    }
    val heroSubtitle = remoteSubtitle.ifBlank { "$albumCountLabel · $songCountLabel" }

    val infoChips = remember(artistInfo, albumCountLabel, songCountLabel, totalDurationMs, localPlayCount, tracks) {
        buildArtistInfoChips(
            artistInfo = artistInfo,
            albumCountLabel = albumCountLabel,
            songCountLabel = songCountLabel,
            totalDurationMs = totalDurationMs,
            localPlayCount = localPlayCount,
            tracks = tracks,
        )
    }

    val hasFetchedInfo = artistInfo?.status == ArtistInfoStatus.FOUND ||
        artistInfo?.status == ArtistInfoStatus.NOT_FOUND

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
                ArtistDetailTopBar(
                    onBackClick = onBackClick,
                    isLoading = isArtistInfoLoading,
                    hasFetchedInfo = hasFetchedInfo,
                    onFetchOrRefreshClick = { onFetchArtistInfo(hasFetchedInfo) },
                )
                Spacer(modifier = Modifier.height(SonoSpacing.lg))

                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(SonoSpacing.xl),
                ) {
                    Column(
                        modifier = Modifier
                            .width(320.dp)
                            .fillMaxHeight()
                            .verticalScroll(rememberScrollState())
                            .padding(bottom = navBarBottom + bottomClearance),
                    ) {
                        TrackArtwork(
                            palette = artist.artworkPalette,
                            artworkModel = portraitModel,
                            contentDescription = "${artist.name} portrait",
                            cornerRadius = 999.dp,
                            modifier = Modifier
                                .size(148.dp)
                                .clip(CircleShape),
                        )
                        Spacer(modifier = Modifier.height(SonoSpacing.lg))
                        Text(
                            text = artist.name,
                            style = MaterialTheme.typography.headlineSmallEmphasized,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.semantics { heading() },
                        )
                        Spacer(modifier = Modifier.height(SonoSpacing.xs))
                        Text(
                            text = heroSubtitle,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(modifier = Modifier.height(SonoSpacing.lg))
                        PlayAndShuffleRow(
                            enabled = tracks.isNotEmpty(),
                            onPlayAllClick = onPlayAllClick,
                            onShuffleClick = onShuffleClick,
                        )
                        if (infoChips.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(SonoSpacing.lg))
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(SonoSpacing.xs),
                                verticalArrangement = Arrangement.spacedBy(SonoSpacing.xs),
                            ) {
                                infoChips.forEach { label ->
                                    ArtistInfoChip(label = label)
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(SonoSpacing.lg))
                        ArtistAboutCard(
                            artistName = artist.name,
                            artistInfo = artistInfo,
                            isLoading = isArtistInfoLoading,
                            onFetchClick = { forceRefresh -> onFetchArtistInfo(forceRefresh) },
                            onOpenWikipedia = { url -> uriHandler.openUri(url) },
                        )
                    }

                    LazyColumn(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        contentPadding = PaddingValues(bottom = navBarBottom + bottomClearance),
                    ) {
                        if (sortedAlbums.isNotEmpty()) {
                            item(key = "artist_albums_header") {
                                Text(
                                    text = "Albums",
                                    style = MaterialTheme.typography.titleLargeEmphasized,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.semantics { heading() },
                                )
                                Spacer(modifier = Modifier.height(SonoSpacing.md))
                            }

                            item(key = "artist_albums_carousel") {
                                ArtistAlbumsRow(albums = sortedAlbums, onAlbumClick = onAlbumClick)
                                Spacer(modifier = Modifier.height(SonoSpacing.xl))
                            }
                        }

                        if (tracks.isNotEmpty()) {
                            item(key = "artist_songs_header") {
                                Text(
                                    text = "Songs",
                                    style = MaterialTheme.typography.titleLargeEmphasized,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.semantics { heading() },
                                )
                                Spacer(modifier = Modifier.height(SonoSpacing.md))
                            }

                            itemsIndexed(
                                items = tracks,
                                key = { _, track -> track.id },
                            ) { index, track ->
                                TrackListRow(
                                    track = track,
                                    isCurrentTrack = track.id == currentTrackId,
                                    isPlaying = isPlaying,
                                    onClick = { onTrackClick(track.id) },
                                    onLongClick = { onTrackLongClick(track.id) },
                                    containerShape = segmentedListItemShape(
                                        index = index,
                                        count = tracks.size,
                                    ),
                                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                                )
                                if (index < tracks.lastIndex) {
                                    Spacer(modifier = Modifier.height(2.dp))
                                }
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
                item(key = "artist_top_bar") {
                    ArtistDetailTopBar(
                        onBackClick = onBackClick,
                        isLoading = isArtistInfoLoading,
                        hasFetchedInfo = hasFetchedInfo,
                        onFetchOrRefreshClick = { onFetchArtistInfo(hasFetchedInfo) },
                    )
                    Spacer(modifier = Modifier.height(SonoSpacing.lg))
                }

                item(key = "artist_hero") {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        TrackArtwork(
                            palette = artist.artworkPalette,
                            artworkModel = portraitModel,
                            contentDescription = "${artist.name} portrait",
                            cornerRadius = 999.dp,
                            modifier = Modifier
                                .size(160.dp)
                                .clip(CircleShape),
                        )
                        Spacer(modifier = Modifier.height(SonoSpacing.lg))
                        Text(
                            text = artist.name,
                            style = MaterialTheme.typography.headlineLargeEmphasized,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.semantics { heading() },
                        )
                        Spacer(modifier = Modifier.height(SonoSpacing.xs))
                        Text(
                            text = heroSubtitle,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                        )
                    }
                    Spacer(modifier = Modifier.height(SonoSpacing.lg))
                    PlayAndShuffleRow(
                        enabled = tracks.isNotEmpty(),
                        onPlayAllClick = onPlayAllClick,
                        onShuffleClick = onShuffleClick,
                    )
                    Spacer(modifier = Modifier.height(SonoSpacing.lg))
                }

                if (infoChips.isNotEmpty()) {
                    item(key = "artist_info_chips") {
                        LazyRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(SonoSpacing.xs),
                        ) {
                            items(
                                items = infoChips,
                                key = { it },
                            ) { label ->
                                ArtistInfoChip(label = label)
                            }
                        }
                        Spacer(modifier = Modifier.height(SonoSpacing.lg))
                    }
                }

                item(key = "artist_about_card") {
                    ArtistAboutCard(
                        artistName = artist.name,
                        artistInfo = artistInfo,
                        isLoading = isArtistInfoLoading,
                        onFetchClick = { forceRefresh -> onFetchArtistInfo(forceRefresh) },
                        onOpenWikipedia = { url -> uriHandler.openUri(url) },
                    )
                    Spacer(modifier = Modifier.height(SonoSpacing.xl))
                }

                if (sortedAlbums.isNotEmpty()) {
                    item(key = "artist_albums_header") {
                        Text(
                            text = "Albums",
                            style = MaterialTheme.typography.titleLargeEmphasized,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.semantics { heading() },
                        )
                        Spacer(modifier = Modifier.height(SonoSpacing.md))
                    }

                    item(key = "artist_albums_carousel") {
                        ArtistAlbumsRow(albums = sortedAlbums, onAlbumClick = onAlbumClick)
                        Spacer(modifier = Modifier.height(SonoSpacing.xl))
                    }
                }

                if (tracks.isNotEmpty()) {
                    item(key = "artist_songs_header") {
                        Text(
                            text = "Songs",
                            style = MaterialTheme.typography.titleLargeEmphasized,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.semantics { heading() },
                        )
                        Spacer(modifier = Modifier.height(SonoSpacing.md))
                    }

                    itemsIndexed(
                        items = tracks,
                        key = { _, track -> track.id },
                    ) { index, track ->
                        TrackListRow(
                            track = track,
                            isCurrentTrack = track.id == currentTrackId,
                            isPlaying = isPlaying,
                            onClick = { onTrackClick(track.id) },
                            onLongClick = { onTrackLongClick(track.id) },
                            containerShape = segmentedListItemShape(
                                index = index,
                                count = tracks.size,
                            ),
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        )
                        if (index < tracks.lastIndex) {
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
private fun ArtistDetailTopBar(
    onBackClick: () -> Unit,
    isLoading: Boolean,
    hasFetchedInfo: Boolean,
    onFetchOrRefreshClick: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        DetailBackHeader(
            sectionLabel = "Artists",
            onBackClick = onBackClick,
            modifier = Modifier.weight(1f),
        )
        FilledTonalIconButton(
            onClick = onFetchOrRefreshClick,
            enabled = !isLoading,
            modifier = Modifier.size(48.dp),
        ) {
            if (isLoading) {
                LoadingIndicator(modifier = Modifier.size(22.dp))
            } else {
                Icon(
                    imageVector = if (hasFetchedInfo) Icons.Rounded.Refresh else Icons.Rounded.AutoAwesome,
                    contentDescription = if (hasFetchedInfo) "Refresh artist info" else "Fetch artist info",
                )
            }
        }
    }
}

@Composable
private fun ArtistInfoChip(
    label: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        modifier = modifier,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ArtistAboutCard(
    artistName: String,
    artistInfo: ArtistInfo?,
    isLoading: Boolean,
    onFetchClick: (forceRefresh: Boolean) -> Unit,
    onOpenWikipedia: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var isExpanded by remember(artistName) { mutableStateOf(false) }
    var canExpand by remember(artistName, artistInfo?.bio) { mutableStateOf(false) }

    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = modifier
            .fillMaxWidth()
            .animateContentSize(MaterialTheme.motionScheme.defaultSpatialSpec()),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(SonoSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(SonoSpacing.sm),
        ) {
            Text(
                text = "About",
                style = MaterialTheme.typography.titleSmallEmphasized,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.semantics { heading() },
            )

            when {
                isLoading -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(SonoSpacing.md),
                        modifier = Modifier.padding(vertical = SonoSpacing.xs),
                    ) {
                        LoadingIndicator(modifier = Modifier.size(28.dp))
                        Text(
                            text = "Looking up artist info…",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                !artistInfo?.bio.isNullOrBlank() -> {
                    val bio = artistInfo.bio.orEmpty()
                    Text(
                        text = bio,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = if (isExpanded) Int.MAX_VALUE else 3,
                        overflow = TextOverflow.Ellipsis,
                        onTextLayout = { result ->
                            if (!isExpanded) {
                                canExpand = result.hasVisualOverflow
                            }
                        },
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (canExpand || isExpanded) {
                            TextButton(
                                onClick = { isExpanded = !isExpanded },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                            ) {
                                Text(text = if (isExpanded) "Show less" else "Read more")
                            }
                        } else {
                            Spacer(modifier = Modifier.width(1.dp))
                        }

                        artistInfo.wikipediaUrl?.let { url ->
                            FilledTonalButton(
                                onClick = { onOpenWikipedia(url) },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            ) {
                                Text(
                                    text = "Open on Wikipedia",
                                    style = MaterialTheme.typography.labelMedium,
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                    }
                    Text(
                        text = if (artistInfo.mbid != null) "Wikipedia · MusicBrainz" else "Wikipedia",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
                    )
                }

                artistInfo?.status == ArtistInfoStatus.FOUND -> {
                    val hasMbDetails = artistInfo.mbid != null ||
                        artistInfo.artistType != null ||
                        artistInfo.origin != null ||
                        artistInfo.activeYears != null ||
                        artistInfo.genres.isNotEmpty()
                    Text(
                        text = if (hasMbDetails) {
                            "No biography available for $artistName. Basic details were loaded from MusicBrainz."
                        } else {
                            "No biography available for $artistName."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    artistInfo.wikipediaUrl?.let { url ->
                        FilledTonalButton(
                            onClick = { onOpenWikipedia(url) },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        ) {
                            Text(
                                text = "Open on Wikipedia",
                                style = MaterialTheme.typography.labelMedium,
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }

                artistInfo?.status == ArtistInfoStatus.NOT_FOUND -> {
                    Text(
                        text = "No biography found for $artistName.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    FilledTonalButton(onClick = { onFetchClick(true) }) {
                        Text("Try again")
                    }
                }

                artistInfo?.status == ArtistInfoStatus.ERROR -> {
                    Text(
                        text = "Could not load artist info. Check your connection and try again.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    FilledTonalButton(onClick = { onFetchClick(true) }) {
                        Text("Retry")
                    }
                }

                else -> {
                    Text(
                        text = "Fetch biography, portrait, and genres from MusicBrainz, Wikipedia, and Deezer.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    FilledTonalButton(onClick = { onFetchClick(false) }) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Fetch artist info")
                    }
                }
            }
        }
    }
}

private fun buildArtistInfoChips(
    artistInfo: ArtistInfo?,
    albumCountLabel: String,
    songCountLabel: String,
    totalDurationMs: Long,
    localPlayCount: Int?,
    tracks: List<UiTrack>,
): List<String> {
    val chips = LinkedHashSet<String>()
    if (artistInfo?.status == ArtistInfoStatus.FOUND) {
        artistInfo.artistType?.trim()?.takeIf { it.isNotEmpty() }?.let(chips::add)
        artistInfo.origin?.trim()?.takeIf { it.isNotEmpty() }?.let(chips::add)
        artistInfo.activeYears?.trim()?.takeIf { it.isNotEmpty() }?.let(chips::add)
    }
    chips.add(albumCountLabel)
    chips.add(songCountLabel)
    if (totalDurationMs > 0L) {
        chips.add(formatRuntimeChip(totalDurationMs))
    }
    if (localPlayCount != null && localPlayCount > 0) {
        chips.add(if (localPlayCount == 1) "1 play" else "$localPlayCount plays")
    }
    val seenGenres = chips.mapTo(HashSet()) { it.lowercase(Locale.ROOT) }
    val mergedGenres = (artistInfo?.genres.orEmpty() + tracks.flatMap { it.genres })
        .asSequence()
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .filter { seenGenres.add(it.lowercase(Locale.ROOT)) }
        .take(6)
    chips.addAll(mergedGenres)
    return chips.toList()
}

private fun formatRuntimeChip(totalDurationMs: Long): String {
    val totalMinutes = (totalDurationMs / 60_000L).coerceAtLeast(1L)
    val hours = totalMinutes / 60L
    val minutes = totalMinutes % 60L
    return if (hours > 0L) {
        "${hours}h ${minutes}m"
    } else {
        "${minutes}m"
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ArtistAlbumsRow(
    albums: List<UiAlbum>,
    onAlbumClick: (String) -> Unit,
) {
    val carouselState = rememberCarouselState { albums.size }
    HorizontalMultiBrowseCarousel(
        state = carouselState,
        preferredItemWidth = 148.dp,
        itemSpacing = SonoSpacing.sm,
        modifier = Modifier.fillMaxWidth(),
    ) { index ->
        val album = albums[index]
        Box(
            modifier = Modifier
                .height(164.dp)
                .maskClip(MaterialTheme.shapes.extraLarge)
                .clickable { onAlbumClick(album.albumKey) },
        ) {
            TrackArtwork(
                palette = album.artworkPalette,
                artworkModel = album.artworkModel,
                contentDescription = "${album.title} cover",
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
                if (album.releaseYear > 0) {
                    Text(
                        text = album.releaseYear.toString(),
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.82f),
                    )
                }
            }
        }
    }
}

@Composable
private fun DetailBackHeader(
    sectionLabel: String,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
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
            text = sectionLabel,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun PlayAndShuffleRow(
    enabled: Boolean,
    onPlayAllClick: () -> Unit,
    onShuffleClick: () -> Unit,
) {
    val buttonHeight = ButtonDefaults.MediumContainerHeight
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(SonoSpacing.md),
    ) {
        Button(
            onClick = onPlayAllClick,
            enabled = enabled,
            shapes = ButtonDefaults.shapes(),
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ),
            contentPadding = PaddingValues(horizontal = 20.dp),
            modifier = Modifier
                .weight(1.35f)
                .heightIn(min = buttonHeight),
        ) {
            Icon(
                imageVector = Icons.Rounded.PlayArrow,
                contentDescription = null,
                modifier = Modifier.size(20.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "Play",
                style = MaterialTheme.typography.titleMediumEmphasized,
            )
        }

        FilledTonalButton(
            onClick = onShuffleClick,
            enabled = enabled,
            shapes = ButtonDefaults.shapes(),
            colors = ButtonDefaults.filledTonalButtonColors(
                containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
            ),
            contentPadding = PaddingValues(horizontal = 16.dp),
            modifier = Modifier
                .weight(1f)
                .heightIn(min = buttonHeight),
        ) {
            Icon(
                imageVector = Icons.Rounded.Shuffle,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "Shuffle",
                style = MaterialTheme.typography.labelLargeEmphasized,
            )
        }
    }
}

@Composable
private fun AlbumTrackRow(
    track: UiTrack,
    index: Int,
    totalCount: Int,
    isCurrentTrack: Boolean,
    isPlaying: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val rowShape = segmentedListItemShape(index = index, count = totalCount)
    val containerColor = if (isCurrentTrack) {
        MaterialTheme.colorScheme.secondaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainerLow
    }
    val primaryTextColor = if (isCurrentTrack) {
        MaterialTheme.colorScheme.onSecondaryContainer
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    val secondaryTextColor = if (isCurrentTrack) {
        MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f)
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 56.dp)
            .clip(rowShape)
            .background(containerColor)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick,
            )
            .padding(vertical = SonoSpacing.sm, horizontal = SonoSpacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (isCurrentTrack) {
            Box(
                modifier = Modifier.width(30.dp),
                contentAlignment = Alignment.Center,
            ) {
                NowPlayingEqualizerBadge(
                    isPlaying = isPlaying,
                    barColor = MaterialTheme.colorScheme.onSecondaryContainer,
                )
            }
        } else {
            Text(
                text = if (track.trackNumber > 0) track.trackNumber.toString() else "–",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.width(30.dp),
            )
        }
        Spacer(modifier = Modifier.width(SonoSpacing.sm + 2.dp))
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = track.title,
                style = if (isCurrentTrack) {
                    MaterialTheme.typography.titleMediumEmphasized
                } else {
                    MaterialTheme.typography.titleMedium
                },
                color = primaryTextColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = track.artist,
                style = MaterialTheme.typography.bodyMedium,
                color = secondaryTextColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(modifier = Modifier.width(SonoSpacing.md))
        Text(
            text = formatDuration(track.durationMs),
            style = MaterialTheme.typography.bodySmall,
            color = secondaryTextColor,
        )
    }
}
