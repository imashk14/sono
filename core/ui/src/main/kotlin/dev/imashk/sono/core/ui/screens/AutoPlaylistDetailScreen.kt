package dev.imashk.sono.core.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.NightsStay
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.window.core.layout.WindowSizeClass
import dev.imashk.sono.core.ui.components.PlaylistGeometricPlaceholder
import dev.imashk.sono.core.ui.components.TrackArtwork
import dev.imashk.sono.core.ui.components.TrackListRow
import dev.imashk.sono.core.ui.components.segmentedListItemShape
import dev.imashk.sono.core.ui.model.AutoTimePlaylist
import dev.imashk.sono.core.ui.model.DayPart
import dev.imashk.sono.core.ui.model.OrbitalArtworkPalette
import dev.imashk.sono.core.ui.model.UiTrack
import dev.imashk.sono.core.ui.model.formatListeningDuration
import dev.imashk.sono.core.ui.theme.LocalSonoBottomPadding
import dev.imashk.sono.core.ui.theme.SonoSpacing

internal fun DayPart.icon(): ImageVector = when (this) {
    DayPart.MORNING -> Icons.Rounded.WbSunny
    DayPart.AFTERNOON -> Icons.Rounded.LightMode
    DayPart.EVENING -> Icons.Rounded.NightsStay
    DayPart.LATE_NIGHT -> Icons.Rounded.Bedtime
}

private data class MixArtworkTile(
    val model: Any?,
    val palette: OrbitalArtworkPalette,
)

@Composable
internal fun AutoTimePlaylistArtwork(
    tracks: List<UiTrack>,
    contentDescription: String?,
    modifier: Modifier = Modifier,
) {
    val mosaicTiles = remember(tracks) {
        val unique = tracks
            .mapNotNull { track ->
                val model = track.artworkModel ?: return@mapNotNull null
                MixArtworkTile(model = model, palette = track.artworkPalette)
            }
            .distinctBy { it.model }
            .take(4)

        when {
            unique.size >= 4 -> unique
            unique.isNotEmpty() -> listOf(unique.first())
            else -> emptyList()
        }
    }

    when {
        mosaicTiles.size >= 4 -> {
            Column(
                modifier = modifier.fillMaxSize(),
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
                contentDescription = contentDescription,
                cornerRadius = 0.dp,
                modifier = modifier.fillMaxSize(),
            )
        }

        else -> {
            PlaylistGeometricPlaceholder(modifier = modifier.fillMaxSize())
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AutoPlaylistDetailScreen(
    mix: AutoTimePlaylist,
    currentTrackId: Long?,
    isPlaying: Boolean,
    onBackClick: () -> Unit,
    onPlayAllClick: () -> Unit,
    onShuffleClick: () -> Unit,
    onSaveAsM3uClick: () -> Unit,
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

    val totalDurationMs = remember(mix.tracks) {
        mix.tracks.sumOf { it.durationMs.coerceAtLeast(0L) }
    }
    val songCountLabel = if (mix.tracks.size == 1) "1 song" else "${mix.tracks.size} songs"
    val metaSubtitle = remember(mix.subtitle, songCountLabel, totalDurationMs) {
        buildString {
            append(mix.subtitle)
            append(" · ")
            append(songCountLabel)
            if (totalDurationMs > 0L) {
                append(" · ")
                append(formatListeningDuration(totalDurationMs))
            }
        }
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
            item(key = "auto_playlist_top_bar") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FilledTonalIconButton(
                        onClick = onBackClick,
                        shapes = backButtonShapes,
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                        ),
                        modifier = Modifier.size(44.dp),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back",
                        )
                    }

                    FilledTonalButton(
                        onClick = onSaveAsM3uClick,
                        enabled = mix.tracks.isNotEmpty(),
                        shapes = ButtonDefaults.shapes(),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = MaterialTheme.colorScheme.secondaryContainer,
                            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                        ),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                        modifier = Modifier.heightIn(min = 42.dp),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.PlaylistAdd,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Save as .m3u",
                            style = MaterialTheme.typography.labelLargeEmphasized,
                        )
                    }
                }
                Spacer(modifier = Modifier.height(SonoSpacing.lg))
            }

            item(key = "auto_playlist_hero") {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        modifier = Modifier
                            .size(if (isMediumOrWider) 220.dp else 196.dp)
                            .clip(RoundedCornerShape(28.dp)),
                    ) {
                        AutoTimePlaylistArtwork(
                            tracks = mix.tracks,
                            contentDescription = "${mix.title} artwork",
                        )
                    }

                    Spacer(modifier = Modifier.height(SonoSpacing.lg))

                    Surface(
                        shape = CircleShape,
                        color = if (mix.isCurrentSlot) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        },
                        contentColor = if (mix.isCurrentSlot) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = if (mix.isCurrentSlot) Icons.Rounded.AutoAwesome else mix.dayPart.icon(),
                                contentDescription = null,
                                modifier = Modifier.size(15.dp),
                            )
                            Text(
                                text = if (mix.isCurrentSlot) {
                                    "Right now · ${mix.dayPart.label}"
                                } else {
                                    mix.dayPart.label
                                },
                                style = MaterialTheme.typography.labelMediumEmphasized,
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(SonoSpacing.sm))

                    Text(
                        text = mix.title,
                        style = MaterialTheme.typography.headlineMediumEmphasized,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.semantics { heading() },
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = metaSubtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    Spacer(modifier = Modifier.height(SonoSpacing.lg))

                    val buttonHeight = ButtonDefaults.MediumContainerHeight
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(SonoSpacing.md),
                    ) {
                        Button(
                            onClick = onPlayAllClick,
                            enabled = mix.tracks.isNotEmpty(),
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
                            enabled = mix.tracks.isNotEmpty(),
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

                    Spacer(modifier = Modifier.height(SonoSpacing.xl))
                }
            }

            itemsIndexed(
                items = mix.tracks,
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
                        count = mix.tracks.size,
                    ),
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                )
                if (index < mix.tracks.lastIndex) {
                    Spacer(modifier = Modifier.height(2.dp))
                }
            }
        }
    }
}
