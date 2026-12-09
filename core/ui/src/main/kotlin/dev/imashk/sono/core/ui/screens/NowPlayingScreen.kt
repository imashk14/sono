package dev.imashk.sono.core.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.window.core.layout.WindowSizeClass
import dev.imashk.sono.core.ui.components.TrackArtwork
import dev.imashk.sono.core.ui.components.rememberExtractedArtworkColors
import dev.imashk.sono.core.ui.model.LyricsUiState
import dev.imashk.sono.core.ui.model.PlaybackUiState
import dev.imashk.sono.core.ui.model.SonoArtworkPalettes
import dev.imashk.sono.core.ui.model.SonoSampleData
import dev.imashk.sono.core.ui.model.UiTrack
import dev.imashk.sono.core.ui.model.formatDuration
import dev.imashk.sono.core.ui.theme.SonoMotion
import dev.imashk.sono.core.ui.theme.SonoSpacing
import dev.imashk.sono.core.ui.theme.SonoTheme

@Composable
fun NowPlayingScreen(
    playback: PlaybackUiState,
    isFavorite: Boolean,
    onBackClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipPrevious: () -> Unit,
    onSkipNext: () -> Unit,
    modifier: Modifier = Modifier,
    lyrics: LyricsUiState = LyricsUiState(),
    onRequestLyrics: (Long) -> Unit = {},
    onToggleShuffle: () -> Unit = {},
    onCycleRepeat: () -> Unit = {},
    onOpenQueue: () -> Unit = {},
    onAddToPlaylist: () -> Unit = {},
) {
    val track = playback.currentTrack
    val palette = track?.artworkPalette ?: SonoArtworkPalettes.MidnightSignal
    val extractedColors = rememberExtractedArtworkColors(
        artworkModel = track?.artworkModel,
        fallback = palette,
    )
    val surfaceColor = MaterialTheme.colorScheme.surface
    val ambientGlow by animateColorAsState(
        targetValue = extractedColors.ambientGlow,
        animationSpec = SonoMotion.ambientColor(),
        label = "nowPlayingAmbientGlow",
    )
    val radialAccent by animateColorAsState(
        targetValue = extractedColors.radialAccent,
        animationSpec = SonoMotion.ambientColor(),
        label = "nowPlayingRadialAccent",
    )
    val midBackdropColor = lerp(surfaceColor, ambientGlow, 0.36f)
    val softTopWash = lerp(surfaceColor, ambientGlow, 0.14f)

    var showLyrics by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(track?.id, showLyrics) {
        if (showLyrics && track != null && lyrics.trackId != track.id && !lyrics.isLoading) {
            onRequestLyrics(track.id)
        }
    }

    var isScrubbing by remember(track?.id) { mutableStateOf(false) }
    var scrubProgress by remember(track?.id) { mutableFloatStateOf(playback.progress) }
    val activeProgress = if (isScrubbing) scrubProgress else playback.progress
    val durationMs = track?.durationMs ?: 0L
    val displayedPositionMs = if (isScrubbing) {
        (scrubProgress * durationMs).toLong()
    } else {
        playback.positionMs
    }

    val playButtonCorner by animateDpAsState(
        targetValue = if (playback.isPlaying) 24.dp else 36.dp,
        animationSpec = SonoMotion.spatialDefault(),
        label = "playButtonCorner",
    )

    val adaptiveInfo = currentWindowAdaptiveInfoV2()
    val isTabletop = adaptiveInfo.windowPosture.isTabletop
    val isMediumWidth = adaptiveInfo.windowSizeClass.isWidthAtLeastBreakpoint(
        WindowSizeClass.WIDTH_DP_MEDIUM_LOWER_BOUND,
    )

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(
                brush = Brush.verticalGradient(
                    0.0f to surfaceColor,
                    0.16f to softTopWash,
                    0.56f to midBackdropColor,
                    0.82f to lerp(surfaceColor, ambientGlow, 0.22f),
                    1.0f to surfaceColor,
                ),
            )
            .drawBehind {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            radialAccent.copy(alpha = 0.22f),
                            Color.Transparent,
                        ),
                        center = Offset(size.width * 0.5f, size.height * 0.52f),
                        radius = size.width * 0.65f,
                    ),
                    center = Offset(size.width * 0.5f, size.height * 0.52f),
                    radius = size.width * 0.65f,
                )
            },
        contentAlignment = Alignment.TopCenter,
    ) {
        val useSideBySide = !isTabletop &&
            (isMediumWidth || (maxWidth > maxHeight && maxWidth >= 560.dp))
        val horizontalPadding = SonoSpacing.xl

        Column(
            modifier = Modifier
                .widthIn(max = SonoSpacing.maxContentWidth)
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = horizontalPadding),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(modifier = Modifier.height(SonoSpacing.sm))

            NowPlayingTopBar(
                showLyrics = showLyrics,
                hasTrack = track != null,
                isFavorite = isFavorite,
                onBackClick = onBackClick,
                onToggleFavorite = onToggleFavorite,
            )

            if (useSideBySide) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(vertical = SonoSpacing.lg),
                    horizontalArrangement = Arrangement.spacedBy(SonoSpacing.xxl),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        contentAlignment = Alignment.Center,
                    ) {
                        NowPlayingArtworkOrLyrics(
                            showLyrics = showLyrics,
                            lyrics = lyrics,
                            displayedPositionMs = displayedPositionMs,
                            track = track,
                            palette = palette,
                            onSeekTo = onSeekTo,
                            modifier = Modifier
                                .fillMaxHeight()
                                .aspectRatio(1f, matchHeightConstraintsFirst = true),
                        )
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.Center,
                    ) {
                        NowPlayingTrackAndControls(
                            track = track,
                            playback = playback,
                            showLyrics = showLyrics,
                            activeProgress = activeProgress,
                            displayedPositionMs = displayedPositionMs,
                            durationMs = durationMs,
                            playButtonCorner = playButtonCorner,
                            onScrubChange = { value ->
                                isScrubbing = true
                                scrubProgress = value
                            },
                            onScrubFinished = {
                                onSeekTo((scrubProgress * durationMs).toLong())
                                isScrubbing = false
                            },
                            onSkipPrevious = onSkipPrevious,
                            onTogglePlayPause = onTogglePlayPause,
                            onSkipNext = onSkipNext,
                            onToggleShuffle = onToggleShuffle,
                            onToggleLyrics = { showLyrics = !showLyrics },
                            onAddToPlaylist = onAddToPlaylist,
                            onOpenQueue = onOpenQueue,
                            onCycleRepeat = onCycleRepeat,
                        )
                    }
                }
            } else if (isTabletop) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(vertical = SonoSpacing.md),
                        contentAlignment = Alignment.Center,
                    ) {
                        NowPlayingArtworkOrLyrics(
                            showLyrics = showLyrics,
                            lyrics = lyrics,
                            displayedPositionMs = displayedPositionMs,
                            track = track,
                            palette = palette,
                            onSeekTo = onSeekTo,
                            modifier = Modifier
                                .fillMaxHeight()
                                .aspectRatio(1f, matchHeightConstraintsFirst = true),
                        )
                    }
                    Spacer(modifier = Modifier.height(SonoSpacing.xl))
                    NowPlayingTrackAndControls(
                        track = track,
                        playback = playback,
                        showLyrics = showLyrics,
                        activeProgress = activeProgress,
                        displayedPositionMs = displayedPositionMs,
                        durationMs = durationMs,
                        playButtonCorner = playButtonCorner,
                        onScrubChange = { value ->
                            isScrubbing = true
                            scrubProgress = value
                        },
                        onScrubFinished = {
                            onSeekTo((scrubProgress * durationMs).toLong())
                            isScrubbing = false
                        },
                        onSkipPrevious = onSkipPrevious,
                        onTogglePlayPause = onTogglePlayPause,
                        onSkipNext = onSkipNext,
                        onToggleShuffle = onToggleShuffle,
                        onToggleLyrics = { showLyrics = !showLyrics },
                        onAddToPlaylist = onAddToPlaylist,
                        onOpenQueue = onOpenQueue,
                        onCycleRepeat = onCycleRepeat,
                    )
                    Spacer(modifier = Modifier.height(SonoSpacing.lg))
                }
            } else {
                Spacer(modifier = Modifier.height(SonoSpacing.lg))

                Box(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .fillMaxWidth()
                        .padding(horizontal = SonoSpacing.xs),
                    contentAlignment = Alignment.Center,
                ) {
                    NowPlayingArtworkOrLyrics(
                        showLyrics = showLyrics,
                        lyrics = lyrics,
                        displayedPositionMs = displayedPositionMs,
                        track = track,
                        palette = palette,
                        onSeekTo = onSeekTo,
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(1f),
                    )
                }

                Spacer(modifier = Modifier.weight(1f))

                NowPlayingTrackAndControls(
                    track = track,
                    playback = playback,
                    showLyrics = showLyrics,
                    activeProgress = activeProgress,
                    displayedPositionMs = displayedPositionMs,
                    durationMs = durationMs,
                    playButtonCorner = playButtonCorner,
                    onScrubChange = { value ->
                        isScrubbing = true
                        scrubProgress = value
                    },
                    onScrubFinished = {
                        onSeekTo((scrubProgress * durationMs).toLong())
                        isScrubbing = false
                    },
                    onSkipPrevious = onSkipPrevious,
                    onTogglePlayPause = onTogglePlayPause,
                    onSkipNext = onSkipNext,
                    onToggleShuffle = onToggleShuffle,
                    onToggleLyrics = { showLyrics = !showLyrics },
                    onAddToPlaylist = onAddToPlaylist,
                    onOpenQueue = onOpenQueue,
                    onCycleRepeat = onCycleRepeat,
                )

                Spacer(modifier = Modifier.height(SonoSpacing.md))
            }
        }
    }
}

@Composable
private fun NowPlayingTopBar(
    showLyrics: Boolean,
    hasTrack: Boolean,
    isFavorite: Boolean,
    onBackClick: () -> Unit,
    onToggleFavorite: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.92f),
            onClick = onBackClick,
            modifier = Modifier.size(48.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(22.dp),
                )
            }
        }

        Text(
            text = if (showLyrics) "Lyrics" else "Now playing",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )

        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.92f),
            onClick = onToggleFavorite,
            enabled = hasTrack,
            modifier = Modifier.size(48.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = if (isFavorite) {
                        Icons.Rounded.Favorite
                    } else {
                        Icons.Rounded.FavoriteBorder
                    },
                    contentDescription = if (isFavorite) {
                        "Remove from favorites"
                    } else {
                        "Add to favorites"
                    },
                    tint = if (isFavorite) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    modifier = Modifier.size(22.dp),
                )
            }
        }
    }
}

@Composable
private fun NowPlayingArtworkOrLyrics(
    showLyrics: Boolean,
    lyrics: LyricsUiState,
    displayedPositionMs: Long,
    track: UiTrack?,
    palette: dev.imashk.sono.core.ui.model.OrbitalArtworkPalette,
    onSeekTo: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    AnimatedContent(
        targetState = showLyrics,
        transitionSpec = {
            (
                fadeIn(
                    tween(220, delayMillis = 50, easing = SonoMotion.EmphasizedDecelerateEasing),
                ) + scaleIn(
                    initialScale = 0.96f,
                    animationSpec = tween(260, easing = SonoMotion.EmphasizedDecelerateEasing),
                )
            ) togetherWith (
                fadeOut(
                    tween(140, easing = SonoMotion.EmphasizedAccelerateEasing),
                ) + scaleOut(
                    targetScale = 0.98f,
                    animationSpec = tween(140, easing = SonoMotion.EmphasizedAccelerateEasing),
                )
            )
        },
        label = "artworkOrLyrics",
        modifier = modifier,
    ) { lyricsVisible ->
        if (lyricsVisible) {
            LyricsPanel(
                lyrics = lyrics,
                positionMs = displayedPositionMs,
                onSeekTo = onSeekTo,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            TrackArtwork(
                palette = palette,
                artworkModel = track?.artworkModel,
                contentDescription = track?.let { "${it.title} album art" },
                cornerRadius = 28.dp,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NowPlayingTrackAndControls(
    track: UiTrack?,
    playback: PlaybackUiState,
    showLyrics: Boolean,
    activeProgress: Float,
    displayedPositionMs: Long,
    durationMs: Long,
    playButtonCorner: Dp,
    onScrubChange: (Float) -> Unit,
    onScrubFinished: () -> Unit,
    onSkipPrevious: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipNext: () -> Unit,
    onToggleShuffle: () -> Unit,
    onToggleLyrics: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onOpenQueue: () -> Unit,
    onCycleRepeat: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = SonoSpacing.xs),
    ) {
        Text(
            text = track?.title ?: "Nothing playing",
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.height(SonoSpacing.xs))
        Text(
            text = track?.artist ?: "Select a song to start listening",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }

    Spacer(modifier = Modifier.height(SonoSpacing.sm))

    val interactionSource = remember { MutableInteractionSource() }
    Slider(
        value = activeProgress,
        enabled = track != null && durationMs > 0L,
        onValueChange = onScrubChange,
        onValueChangeFinished = onScrubFinished,
        interactionSource = interactionSource,
        colors = SliderDefaults.colors(
            thumbColor = MaterialTheme.colorScheme.primary,
            activeTrackColor = MaterialTheme.colorScheme.primary,
            inactiveTrackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.20f),
        ),
        thumb = {
            Box(
                modifier = Modifier
                    .size(16.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary),
            )
        },
        track = { sliderState ->
            val fraction = (
                (sliderState.value - sliderState.valueRange.start) /
                    (sliderState.valueRange.endInclusive - sliderState.valueRange.start)
                ).coerceIn(0f, 1f)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.20f)),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(fraction)
                        .fillMaxHeight()
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary),
                )
            }
        },
        modifier = Modifier.fillMaxWidth(),
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = SonoSpacing.xs),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = formatDuration(displayedPositionMs),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = formatDuration(durationMs),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }

    Spacer(modifier = Modifier.height(SonoSpacing.md))

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            onClick = onSkipPrevious,
            enabled = track != null,
            modifier = Modifier.size(56.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Rounded.SkipPrevious,
                    contentDescription = "Previous track",
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(26.dp),
                )
            }
        }

        Surface(
            shape = RoundedCornerShape(playButtonCorner),
            color = MaterialTheme.colorScheme.primary,
            onClick = onTogglePlayPause,
            enabled = track != null,
            modifier = Modifier.size(76.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = if (playback.isPlaying) {
                        Icons.Rounded.Pause
                    } else {
                        Icons.Rounded.PlayArrow
                    },
                    contentDescription = if (playback.isPlaying) "Pause" else "Play",
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(34.dp),
                )
            }
        }

        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            onClick = onSkipNext,
            enabled = track != null,
            modifier = Modifier.size(56.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Rounded.SkipNext,
                    contentDescription = "Next track",
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(26.dp),
                )
            }
        }
    }

    Spacer(modifier = Modifier.height(SonoSpacing.md))

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onToggleShuffle, enabled = track != null) {
            Icon(
                imageVector = Icons.Rounded.Shuffle,
                contentDescription = "Toggle shuffle",
                tint = if (playback.shuffleEnabled) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
        }

        IconButton(
            onClick = onToggleLyrics,
            enabled = track != null,
        ) {
            Icon(
                imageVector = Icons.Rounded.Lyrics,
                contentDescription = if (showLyrics) "Show album art" else "Show lyrics",
                tint = if (showLyrics) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
        }

        IconButton(onClick = onAddToPlaylist, enabled = track != null) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.PlaylistAdd,
                contentDescription = "Add to playlist",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        IconButton(onClick = onOpenQueue, enabled = track != null) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                contentDescription = "Open playing queue",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        IconButton(onClick = onCycleRepeat, enabled = track != null) {
            Icon(
                imageVector = if (playback.repeatMode == 1) {
                    Icons.Rounded.RepeatOne
                } else {
                    Icons.Rounded.Repeat
                },
                contentDescription = "Cycle repeat mode",
                tint = if (playback.repeatMode != 0) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
        }
    }
}

@Composable
private fun LyricsPanel(
    lyrics: LyricsUiState,
    positionMs: Long,
    onSeekTo: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState()
    val activeIndex = remember(lyrics.lines, lyrics.isSynced, positionMs) {
        if (!lyrics.isSynced || lyrics.lines.isEmpty()) {
            -1
        } else {
            var active = -1
            for (i in lyrics.lines.indices) {
                val ts = lyrics.lines[i].timestampMs ?: continue
                if (ts <= positionMs) active = i else break
            }
            active
        }
    }

    LaunchedEffect(activeIndex) {
        if (activeIndex >= 0) {
            listState.animateScrollToItem((activeIndex - 2).coerceAtLeast(0))
        }
    }

    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.92f),
        modifier = modifier,
    ) {
        when {
            lyrics.isLoading -> {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                    CircularProgressIndicator(modifier = Modifier.size(28.dp))
                }
            }

            lyrics.lines.isEmpty() -> {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(SonoSpacing.xl),
                ) {
                    Text(
                        text = "No .lrc sidecar or embedded lyrics found for this song.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            }

            else -> {
                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(horizontal = SonoSpacing.xl, vertical = SonoSpacing.xl),
                    verticalArrangement = Arrangement.spacedBy(SonoSpacing.md),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    itemsIndexed(
                        items = lyrics.lines,
                        key = { index, line -> "${index}_${line.timestampMs}" },
                    ) { index, line ->
                        val isActive = lyrics.isSynced && index == activeIndex
                        val targetColor = when {
                            !lyrics.isSynced -> MaterialTheme.colorScheme.onSurface
                            isActive -> MaterialTheme.colorScheme.primary
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        }
                        val color by animateColorAsState(
                            targetValue = targetColor,
                            animationSpec = SonoMotion.effectsDefault(),
                            label = "lyricLineColor",
                        )

                        Text(
                            text = line.text,
                            style = if (isActive) {
                                MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                            } else {
                                MaterialTheme.typography.titleMedium
                            },
                            color = color,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(MaterialTheme.shapes.small)
                                .then(
                                    if (line.timestampMs != null) {
                                        Modifier.clickable { onSeekTo(line.timestampMs) }
                                    } else {
                                        Modifier
                                    },
                                )
                                .padding(vertical = 2.dp),
                        )
                    }
                }
            }
        }
    }
}

@Preview(showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun NowPlayingScreenPreview() {
    SonoTheme {
        NowPlayingScreen(
            playback = SonoSampleData.initialState.playback.copy(isPlaying = true),
            isFavorite = false,
            onBackClick = {},
            onToggleFavorite = {},
            onSeekTo = {},
            onTogglePlayPause = {},
            onSkipPrevious = {},
            onSkipNext = {},
        )
    }
}
