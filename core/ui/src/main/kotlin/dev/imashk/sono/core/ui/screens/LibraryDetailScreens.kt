package dev.imashk.sono.core.ui.screens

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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.window.core.layout.WindowSizeClass
import dev.imashk.sono.core.ui.components.TrackArtwork
import dev.imashk.sono.core.ui.components.TrackListRow
import dev.imashk.sono.core.ui.model.UiAlbum
import dev.imashk.sono.core.ui.model.UiArtist
import dev.imashk.sono.core.ui.model.UiTrack
import dev.imashk.sono.core.ui.model.formatDuration
import dev.imashk.sono.core.ui.theme.LocalSonoBottomPadding
import dev.imashk.sono.core.ui.theme.SonoSpacing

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
    onTrackLongClick: (Long) -> Unit = {},
) {
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val bottomClearance = LocalSonoBottomPadding.current
    val isMediumOrWider = currentWindowAdaptiveInfoV2().windowSizeClass.isWidthAtLeastBreakpoint(
        WindowSizeClass.WIDTH_DP_MEDIUM_LOWER_BOUND,
    )
    val horizontalMargin = if (isMediumOrWider) SonoSpacing.xl else SonoSpacing.lg

    val subtitle = buildString {
        append(album.artist)
        if (album.releaseYear > 0) {
            append(" · ${album.releaseYear}")
        }
        append(" · ")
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
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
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
                        items(
                            items = tracks,
                            key = { it.id },
                        ) { track ->
                            AlbumTrackRow(
                                track = track,
                                isCurrentTrack = track.id == currentTrackId,
                                onClick = { onTrackClick(track.id) },
                                onLongClick = { onTrackLongClick(track.id) },
                            )
                            Spacer(modifier = Modifier.height(SonoSpacing.xs))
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
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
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

                items(
                    items = tracks,
                    key = { it.id },
                ) { track ->
                    AlbumTrackRow(
                        track = track,
                        isCurrentTrack = track.id == currentTrackId,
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
    onTrackLongClick: (Long) -> Unit = {},
) {
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val navBarBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val bottomClearance = LocalSonoBottomPadding.current
    val isMediumOrWider = currentWindowAdaptiveInfoV2().windowSizeClass.isWidthAtLeastBreakpoint(
        WindowSizeClass.WIDTH_DP_MEDIUM_LOWER_BOUND,
    )
    val horizontalMargin = if (isMediumOrWider) SonoSpacing.xl else SonoSpacing.lg

    val albumCountLabel = if (artist.albumCount == 1) "1 album" else "${artist.albumCount} albums"
    val songCountLabel = if (tracks.size == 1) "1 song" else "${tracks.size} songs"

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
                DetailBackHeader(sectionLabel = "Artists", onBackClick = onBackClick)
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
                        TrackArtwork(
                            palette = artist.artworkPalette,
                            artworkModel = artist.artworkModel,
                            contentDescription = "${artist.name} artwork",
                            cornerRadius = 90.dp,
                            modifier = Modifier.size(180.dp),
                        )
                        Spacer(modifier = Modifier.height(SonoSpacing.lg))
                        Text(
                            text = artist.name,
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.semantics { heading() },
                        )
                        Spacer(modifier = Modifier.height(SonoSpacing.xs))
                        Text(
                            text = "$albumCountLabel · $songCountLabel",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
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
                        if (albums.isNotEmpty()) {
                            item(key = "artist_albums_header") {
                                Text(
                                    text = "Albums",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.semantics { heading() },
                                )
                                Spacer(modifier = Modifier.height(SonoSpacing.md))
                            }

                            item(key = "artist_albums_carousel") {
                                ArtistAlbumsRow(albums = albums, onAlbumClick = onAlbumClick)
                                Spacer(modifier = Modifier.height(SonoSpacing.xl))
                            }
                        }

                        if (tracks.isNotEmpty()) {
                            item(key = "artist_songs_header") {
                                Text(
                                    text = "Songs",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.semantics { heading() },
                                )
                                Spacer(modifier = Modifier.height(SonoSpacing.md))
                            }

                            items(
                                items = tracks,
                                key = { it.id },
                            ) { track ->
                                TrackListRow(
                                    track = track,
                                    isCurrentTrack = track.id == currentTrackId,
                                    onClick = { onTrackClick(track.id) },
                                    onLongClick = { onTrackLongClick(track.id) },
                                )
                                Spacer(modifier = Modifier.height(SonoSpacing.xs))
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
                    DetailBackHeader(
                        sectionLabel = "Artists",
                        onBackClick = onBackClick,
                    )
                    Spacer(modifier = Modifier.height(SonoSpacing.lg))
                }

                item(key = "artist_hero") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TrackArtwork(
                            palette = artist.artworkPalette,
                            artworkModel = artist.artworkModel,
                            contentDescription = "${artist.name} artwork",
                            cornerRadius = 50.dp,
                            modifier = Modifier.size(100.dp),
                        )
                        Spacer(modifier = Modifier.width(SonoSpacing.lg))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = artist.name,
                                style = MaterialTheme.typography.headlineSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.semantics { heading() },
                            )
                            Spacer(modifier = Modifier.height(SonoSpacing.xs))
                            Text(
                                text = "$albumCountLabel · $songCountLabel",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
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

                if (albums.isNotEmpty()) {
                    item(key = "artist_albums_header") {
                        Text(
                            text = "Albums",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.semantics { heading() },
                        )
                        Spacer(modifier = Modifier.height(SonoSpacing.md))
                    }

                    item(key = "artist_albums_carousel") {
                        ArtistAlbumsRow(albums = albums, onAlbumClick = onAlbumClick)
                        Spacer(modifier = Modifier.height(SonoSpacing.xl))
                    }
                }

                if (tracks.isNotEmpty()) {
                    item(key = "artist_songs_header") {
                        Text(
                            text = "Songs",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.semantics { heading() },
                        )
                        Spacer(modifier = Modifier.height(SonoSpacing.md))
                    }

                    items(
                        items = tracks,
                        key = { it.id },
                    ) { track ->
                        TrackListRow(
                            track = track,
                            isCurrentTrack = track.id == currentTrackId,
                            onClick = { onTrackClick(track.id) },
                            onLongClick = { onTrackLongClick(track.id) },
                        )
                        Spacer(modifier = Modifier.height(SonoSpacing.xs))
                    }
                }
            }
        }
    }
}

@Composable
private fun ArtistAlbumsRow(
    albums: List<UiAlbum>,
    onAlbumClick: (String) -> Unit,
) {
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(SonoSpacing.md),
    ) {
        items(
            items = albums,
            key = { it.albumKey },
        ) { album ->
            Column(
                modifier = Modifier
                    .width(136.dp)
                    .clip(MaterialTheme.shapes.large)
                    .clickable { onAlbumClick(album.albumKey) }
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
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (album.releaseYear > 0) {
                    Text(
                        text = album.releaseYear.toString(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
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
            text = sectionLabel,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun PlayAndShuffleRow(
    enabled: Boolean,
    onPlayAllClick: () -> Unit,
    onShuffleClick: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(SonoSpacing.md),
    ) {
        Button(
            onClick = onPlayAllClick,
            enabled = enabled,
            shape = CircleShape,
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ),
            modifier = Modifier.weight(1f),
        ) {
            Icon(
                imageVector = Icons.Rounded.PlayArrow,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text("Play")
        }

        OutlinedButton(
            onClick = onShuffleClick,
            enabled = enabled,
            shape = CircleShape,
            modifier = Modifier.weight(1f),
        ) {
            Icon(
                imageVector = Icons.Rounded.Shuffle,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text("Shuffle")
        }
    }
}

@Composable
private fun AlbumTrackRow(
    track: UiTrack,
    isCurrentTrack: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 56.dp)
            .clip(MaterialTheme.shapes.medium)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick,
            )
            .padding(vertical = SonoSpacing.sm, horizontal = SonoSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = if (track.trackNumber > 0) track.trackNumber.toString() else "–",
            style = MaterialTheme.typography.titleSmall,
            color = if (isCurrentTrack) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            textAlign = TextAlign.Center,
            modifier = Modifier.width(30.dp),
        )
        Spacer(modifier = Modifier.width(SonoSpacing.sm + 2.dp))
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = track.title,
                style = MaterialTheme.typography.titleMedium,
                color = if (isCurrentTrack) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = track.artist,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(modifier = Modifier.width(SonoSpacing.md))
        Text(
            text = formatDuration(track.durationMs),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
