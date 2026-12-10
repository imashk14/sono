package dev.imashk.sono.core.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.displayCutoutPadding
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.GraphicEq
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
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilledTonalIconToggleButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.compose.material3.adaptive.separatingHorizontalHingeBounds
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.window.core.layout.WindowSizeClass
import dev.imashk.sono.core.ui.components.MediaSquigglySlider
import dev.imashk.sono.core.ui.components.TrackArtwork
import dev.imashk.sono.core.ui.components.rememberExtractedArtworkColors
import dev.imashk.sono.core.ui.model.AudioQualityUi
import dev.imashk.sono.core.ui.model.LyricsUiState
import dev.imashk.sono.core.ui.model.OrbitalArtworkPalette
import dev.imashk.sono.core.ui.model.PlaybackUiState
import dev.imashk.sono.core.ui.model.SonoArtworkPalettes
import dev.imashk.sono.core.ui.model.SonoSampleData
import dev.imashk.sono.core.ui.model.UiTrack
import dev.imashk.sono.core.ui.model.formatDuration
import dev.imashk.sono.core.ui.model.formattedDetails
import dev.imashk.sono.core.ui.theme.SonoMotion
import dev.imashk.sono.core.ui.theme.SonoSpacing
import dev.imashk.sono.core.ui.theme.SonoTheme
import kotlin.math.abs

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

    BackHandler(enabled = showLyrics) {
        showLyrics = false
    }

    LaunchedEffect(track?.id) {
        if (track != null && lyrics.trackId != track.id) {
            onRequestLyrics(track.id)
        }
    }

    val hasTrackLyrics = track != null &&
        lyrics.trackId == track.id &&
        !lyrics.isLoading &&
        lyrics.lines.isNotEmpty()

    var isScrubbing by remember(track?.id) { mutableStateOf(false) }
    var scrubProgress by remember(track?.id) { mutableFloatStateOf(playback.progress) }
    val activeProgress = if (isScrubbing) scrubProgress else playback.progress
    val durationMs = track?.durationMs ?: 0L
    val displayedPositionMs = rememberSmoothPositionMs(
        positionMs = playback.positionMs,
        durationMs = durationMs,
        isPlaying = playback.isPlaying,
        isScrubbing = isScrubbing,
        scrubProgress = scrubProgress,
        trackId = track?.id,
        animateFrames = hasTrackLyrics && lyrics.isSynced,
    )

    val adaptiveInfo = currentWindowAdaptiveInfoV2()
    val isTabletop = adaptiveInfo.windowPosture.isTabletop
    val isMediumWidth = adaptiveInfo.windowSizeClass.isWidthAtLeastBreakpoint(
        WindowSizeClass.WIDTH_DP_MEDIUM_LOWER_BOUND,
    )
    val hingeSpacer = with(LocalDensity.current) {
        val hingeHeightPx = adaptiveInfo.windowPosture.separatingHorizontalHingeBounds
            .firstOrNull()
            ?.height
            ?: 0f
        maxOf(hingeHeightPx.toDp() + SonoSpacing.md, SonoSpacing.xl)
    }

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
        val compactVertical = maxHeight < 480.dp
        val horizontalPadding = SonoSpacing.xl

        Column(
            modifier = Modifier
                .widthIn(max = SonoSpacing.maxContentWidth)
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .displayCutoutPadding()
                .padding(horizontal = horizontalPadding),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(modifier = Modifier.height(if (compactVertical) SonoSpacing.xs else SonoSpacing.sm))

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
                        .padding(vertical = if (compactVertical) SonoSpacing.sm else SonoSpacing.lg),
                    horizontalArrangement = Arrangement.spacedBy(SonoSpacing.xxl),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    NowPlayingVisualStage(
                        showLyrics = showLyrics,
                        hasTrackLyrics = hasTrackLyrics,
                        lyrics = lyrics,
                        displayedPositionMs = displayedPositionMs,
                        durationMs = durationMs,
                        track = track,
                        palette = palette,
                        onSeekTo = onSeekTo,
                        onExpandLyrics = { showLyrics = true },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                    )

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.Center,
                    ) {
                        NowPlayingTrackAndControls(
                            track = track,
                            playback = playback,
                            showLyrics = showLyrics,
                            isScrubbing = isScrubbing,
                            activeProgress = activeProgress,
                            displayedPositionMs = displayedPositionMs,
                            durationMs = durationMs,
                            compactVertical = compactVertical,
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
                    NowPlayingVisualStage(
                        showLyrics = showLyrics,
                        hasTrackLyrics = hasTrackLyrics,
                        lyrics = lyrics,
                        displayedPositionMs = displayedPositionMs,
                        durationMs = durationMs,
                        track = track,
                        palette = palette,
                        onSeekTo = onSeekTo,
                        onExpandLyrics = { showLyrics = true },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(vertical = SonoSpacing.md),
                    )
                    Spacer(modifier = Modifier.height(hingeSpacer))
                    NowPlayingTrackAndControls(
                        track = track,
                        playback = playback,
                        showLyrics = showLyrics,
                        isScrubbing = isScrubbing,
                        activeProgress = activeProgress,
                        displayedPositionMs = displayedPositionMs,
                        durationMs = durationMs,
                        compactVertical = compactVertical,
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
                Spacer(modifier = Modifier.height(SonoSpacing.md))

                NowPlayingVisualStage(
                    showLyrics = showLyrics,
                    hasTrackLyrics = hasTrackLyrics,
                    lyrics = lyrics,
                    displayedPositionMs = displayedPositionMs,
                    durationMs = durationMs,
                    track = track,
                    palette = palette,
                    onSeekTo = onSeekTo,
                    onExpandLyrics = { showLyrics = true },
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                )

                Spacer(modifier = Modifier.height(SonoSpacing.md))

                NowPlayingTrackAndControls(
                    track = track,
                    playback = playback,
                    showLyrics = showLyrics,
                    isScrubbing = isScrubbing,
                    activeProgress = activeProgress,
                    displayedPositionMs = displayedPositionMs,
                    durationMs = durationMs,
                    compactVertical = compactVertical,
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
private fun rememberSmoothPositionMs(
    positionMs: Long,
    durationMs: Long,
    isPlaying: Boolean,
    isScrubbing: Boolean,
    scrubProgress: Float,
    trackId: Long?,
    animateFrames: Boolean,
): Long {
    if (isScrubbing) {
        return (scrubProgress * durationMs).toLong().coerceIn(0L, durationMs.coerceAtLeast(0L))
    }
    if (!isPlaying || !animateFrames) {
        return positionMs
    }

    var smoothPositionMs by remember(trackId) { mutableLongStateOf(positionMs) }
    var anchorPositionMs by remember(trackId) { mutableLongStateOf(positionMs) }
    var anchorFrameTimeMs by remember(trackId) { mutableLongStateOf(-1L) }

    LaunchedEffect(trackId, positionMs) {
        val drift = positionMs - smoothPositionMs
        if (abs(drift) >= 150L || drift >= 0L) {
            anchorPositionMs = positionMs
            anchorFrameTimeMs = -1L
            smoothPositionMs = positionMs
        }
    }

    LaunchedEffect(trackId) {
        while (true) {
            withFrameMillis { frameTimeMs ->
                if (anchorFrameTimeMs < 0L) {
                    anchorFrameTimeMs = frameTimeMs
                }
                val elapsed = (frameTimeMs - anchorFrameTimeMs).coerceAtLeast(0L)
                val maxPos = if (durationMs > 0L) durationMs else Long.MAX_VALUE
                smoothPositionMs = (anchorPositionMs + elapsed).coerceIn(0L, maxPos)
            }
        }
    }

    return smoothPositionMs
}

@Composable
private fun NowPlayingTopBar(
    showLyrics: Boolean,
    hasTrack: Boolean,
    isFavorite: Boolean,
    onBackClick: () -> Unit,
    onToggleFavorite: () -> Unit,
) {
    val favoriteScale by animateFloatAsState(
        targetValue = if (isFavorite) 1.08f else 1f,
        animationSpec = SonoMotion.spatialFast(),
        label = "favoriteIconScale",
    )

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ActionIconTooltip(label = "Back") {
            FilledTonalIconButton(
                onClick = onBackClick,
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                ),
                modifier = Modifier.size(48.dp),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                    modifier = Modifier.size(22.dp),
                )
            }
        }

        Text(
            text = if (showLyrics) "Lyrics" else "Now playing",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )

        ActionIconTooltip(
            label = if (isFavorite) "Remove from favorites" else "Add to favorites",
        ) {
            FilledTonalIconToggleButton(
                checked = isFavorite,
                onCheckedChange = { onToggleFavorite() },
                enabled = hasTrack,
                colors = IconButtonDefaults.filledTonalIconToggleButtonColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    checkedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                    checkedContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                ),
                modifier = Modifier
                    .size(48.dp)
                    .semantics {
                        stateDescription = if (isFavorite) "Favorited" else "Not favorited"
                    },
            ) {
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
                    modifier = Modifier
                        .size(22.dp)
                        .scale(favoriteScale),
                )
            }
        }
    }
}

@Composable
private fun NowPlayingVisualStage(
    showLyrics: Boolean,
    hasTrackLyrics: Boolean,
    lyrics: LyricsUiState,
    displayedPositionMs: Long,
    durationMs: Long,
    track: UiTrack?,
    palette: OrbitalArtworkPalette,
    onSeekTo: (Long) -> Unit,
    onExpandLyrics: () -> Unit,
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
                trackDurationMs = durationMs,
                onSeekTo = onSeekTo,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .animateContentSize(animationSpec = SonoMotion.spatialDefault()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .padding(horizontal = SonoSpacing.xs),
                    contentAlignment = Alignment.Center,
                ) {
                    TrackArtwork(
                        palette = palette,
                        artworkModel = track?.artworkModel,
                        contentDescription = track?.let { "${it.title} album art" },
                        cornerRadius = 28.dp,
                        modifier = Modifier.aspectRatio(1f),
                    )
                }

                if (hasTrackLyrics) {
                    Spacer(modifier = Modifier.height(SonoSpacing.lg))
                    ThreeLineLyricsPreview(
                        lyrics = lyrics,
                        positionMs = displayedPositionMs,
                        trackDurationMs = durationMs,
                        onClick = onExpandLyrics,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

@Composable
private fun ThreeLineLyricsPreview(
    lyrics: LyricsUiState,
    positionMs: Long,
    trackDurationMs: Long,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val activeIndex = remember(lyrics.lines, lyrics.isSynced, positionMs) {
        LyricsWordSync.activeLineIndex(
            lines = lyrics.lines,
            isSynced = lyrics.isSynced,
            positionMs = positionMs,
        )
    }
    val mutedColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.74f)
    val highlightedColor = MaterialTheme.colorScheme.primary
    val upcomingWordColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.68f)

    Column(
        modifier = modifier
            .clip(MaterialTheme.shapes.large)
            .clickable(
                role = Role.Button,
                onClickLabel = "Open full lyrics",
                onClick = onClick,
            )
            .padding(horizontal = SonoSpacing.xs, vertical = SonoSpacing.xs),
        horizontalAlignment = Alignment.Start,
    ) {
        if (!lyrics.isSynced) {
            val previewLines = lyrics.lines.take(3)
            previewLines.forEachIndexed { index, line ->
                val isLead = index == 0
                Text(
                    text = line.text,
                    style = if (isLead) {
                        MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
                    } else {
                        MaterialTheme.typography.bodyMedium
                    },
                    color = if (isLead) MaterialTheme.colorScheme.onSurface else mutedColor,
                    textAlign = TextAlign.Start,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (index < previewLines.lastIndex) {
                    Spacer(modifier = Modifier.height(SonoSpacing.xs))
                }
            }
        } else {
            AnimatedContent(
                targetState = activeIndex,
                transitionSpec = {
                    (
                        fadeIn(tween(220, easing = SonoMotion.EmphasizedDecelerateEasing)) +
                            slideInVertically(
                                tween(240, easing = SonoMotion.EmphasizedDecelerateEasing),
                            ) { it / 4 }
                    ) togetherWith (
                        fadeOut(tween(140, easing = SonoMotion.EmphasizedAccelerateEasing)) +
                            slideOutVertically(
                                tween(160, easing = SonoMotion.EmphasizedAccelerateEasing),
                            ) { -it / 4 }
                    )
                },
                label = "threeLineLyrics",
            ) { currentIdx ->
                val pastLine = if (currentIdx > 0) lyrics.lines.getOrNull(currentIdx - 1) else null
                val currentLine = if (currentIdx >= 0) lyrics.lines.getOrNull(currentIdx) else null
                val futureLine = lyrics.lines.getOrNull(currentIdx + 1)
                val nextTimestampMs = futureLine?.timestampMs

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.Start,
                    verticalArrangement = Arrangement.spacedBy(SonoSpacing.xs),
                ) {
                    Text(
                        text = pastLine?.text ?: " ",
                        style = MaterialTheme.typography.bodyMedium,
                        color = mutedColor,
                        textAlign = TextAlign.Start,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    if (currentLine != null) {
                        val timedSpans = remember(currentLine, nextTimestampMs, trackDurationMs) {
                            LyricsWordSync.resolveTimedWords(
                                line = currentLine,
                                nextLineTimestampMs = nextTimestampMs,
                                trackDurationMs = trackDurationMs,
                            )
                        }
                        val annotated = buildWordSyncedAnnotatedString(
                            spans = timedSpans,
                            fallbackText = currentLine.text,
                            positionMs = positionMs,
                            highlightedColor = highlightedColor,
                            upcomingColor = upcomingWordColor,
                        )
                        Text(
                            text = annotated,
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Bold,
                            ),
                            textAlign = TextAlign.Start,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    } else {
                        Text(
                            text = "• • •",
                            style = MaterialTheme.typography.titleMedium,
                            color = mutedColor,
                            textAlign = TextAlign.Start,
                            maxLines = 1,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    Text(
                        text = futureLine?.text ?: " ",
                        style = MaterialTheme.typography.bodyMedium,
                        color = mutedColor,
                        textAlign = TextAlign.Start,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

@Composable
private fun SoundQualityBadge(
    audioQuality: AudioQualityUi,
    modifier: Modifier = Modifier,
) {
    val label = audioQuality.formattedDetails()
    if (label.isBlank()) return

    val containerColor = if (audioQuality.isLossless) {
        MaterialTheme.colorScheme.secondaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val contentColor = if (audioQuality.isLossless) {
        MaterialTheme.colorScheme.onSecondaryContainer
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    Surface(
        shape = MaterialTheme.shapes.small,
        color = containerColor,
        contentColor = contentColor,
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (audioQuality.isLossless) {
                Icon(
                    imageVector = Icons.Rounded.GraphicEq,
                    contentDescription = null,
                    modifier = Modifier.size(14.dp),
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontFeatureSettings = "tnum",
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun NowPlayingTrackAndControls(
    track: UiTrack?,
    playback: PlaybackUiState,
    showLyrics: Boolean,
    isScrubbing: Boolean,
    activeProgress: Float,
    displayedPositionMs: Long,
    durationMs: Long,
    compactVertical: Boolean,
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
    val playInteractionSource = remember { MutableInteractionSource() }
    val isPlayPressed by playInteractionSource.collectIsPressedAsState()
    val targetPlayCorner = when {
        isPlayPressed -> 18.dp
        playback.isPlaying -> 24.dp
        else -> 38.dp
    }
    val playButtonCorner by animateDpAsState(
        targetValue = targetPlayCorner,
        animationSpec = if (isPlayPressed) SonoMotion.spatialFast() else SonoMotion.spatialDefault(),
        label = "playButtonCorner",
    )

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
            modifier = Modifier.basicMarquee(),
        )
        Spacer(modifier = Modifier.height(SonoSpacing.xs))
        Text(
            text = track?.artist ?: "Select a song to start listening",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        val audioQuality = playback.audioQuality
        if (audioQuality != null && audioQuality.hasDetails) {
            Spacer(modifier = Modifier.height(if (compactVertical) SonoSpacing.xs else SonoSpacing.sm))
            SoundQualityBadge(audioQuality = audioQuality)
        }
    }

    Spacer(modifier = Modifier.height(if (compactVertical) SonoSpacing.xs else SonoSpacing.sm))

    val sliderStateDescription = if (durationMs > 0L) {
        "${formatDuration(displayedPositionMs)} of ${formatDuration(durationMs)}"
    } else {
        "No track loaded"
    }
    MediaSquigglySlider(
        value = activeProgress,
        enabled = track != null && durationMs > 0L,
        isPlaying = playback.isPlaying,
        isScrubbing = isScrubbing,
        onValueChange = onScrubChange,
        onValueChangeFinished = onScrubFinished,
        stateDescriptionText = sliderStateDescription,
        modifier = Modifier.fillMaxWidth(),
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = SonoSpacing.xs),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        val timerStyle = MaterialTheme.typography.labelMedium.copy(
            fontFeatureSettings = "tnum",
        )
        Text(
            text = formatDuration(displayedPositionMs),
            style = timerStyle,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = formatDuration(durationMs),
            style = timerStyle,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }

    Spacer(modifier = Modifier.height(if (compactVertical) SonoSpacing.sm else SonoSpacing.md))

    val skipWidth = if (compactVertical) 56.dp else 64.dp
    val skipHeight = if (compactVertical) 48.dp else 56.dp
    val playSize = if (compactVertical) 64.dp else 76.dp
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(SonoSpacing.lg, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FilledTonalIconButton(
            onClick = onSkipPrevious,
            enabled = track != null,
            shape = CircleShape,
            colors = IconButtonDefaults.filledTonalIconButtonColors(
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            ),
            modifier = Modifier.size(width = skipWidth, height = skipHeight),
        ) {
            Icon(
                imageVector = Icons.Rounded.SkipPrevious,
                contentDescription = "Previous track",
                modifier = Modifier.size(26.dp),
            )
        }

        FilledIconButton(
            onClick = onTogglePlayPause,
            enabled = track != null,
            shape = RoundedCornerShape(playButtonCorner),
            interactionSource = playInteractionSource,
            colors = IconButtonDefaults.filledIconButtonColors(
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ),
            modifier = Modifier.size(playSize),
        ) {
            AnimatedContent(
                targetState = playback.isPlaying,
                transitionSpec = {
                    (
                        fadeIn(tween(150)) + scaleIn(
                            initialScale = 0.8f,
                            animationSpec = SonoMotion.spatialFast(),
                        )
                    ) togetherWith (
                        fadeOut(tween(100)) + scaleOut(targetScale = 0.8f)
                    )
                },
                label = "playPauseIcon",
            ) { isPlaying ->
                Icon(
                    imageVector = if (isPlaying) {
                        Icons.Rounded.Pause
                    } else {
                        Icons.Rounded.PlayArrow
                    },
                    contentDescription = if (isPlaying) "Pause" else "Play",
                    modifier = Modifier.size(if (compactVertical) 30.dp else 34.dp),
                )
            }
        }

        FilledTonalIconButton(
            onClick = onSkipNext,
            enabled = track != null,
            shape = CircleShape,
            colors = IconButtonDefaults.filledTonalIconButtonColors(
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            ),
            modifier = Modifier.size(width = skipWidth, height = skipHeight),
        ) {
            Icon(
                imageVector = Icons.Rounded.SkipNext,
                contentDescription = "Next track",
                modifier = Modifier.size(26.dp),
            )
        }
    }

    Spacer(modifier = Modifier.height(if (compactVertical) SonoSpacing.sm else SonoSpacing.md))

    val repeatLabel = when (playback.repeatMode) {
        1 -> "Repeat one"
        2 -> "Repeat all"
        else -> "Repeat off"
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ActionIconTooltip(label = if (playback.shuffleEnabled) "Shuffle on" else "Shuffle off") {
            FilledTonalIconToggleButton(
                checked = playback.shuffleEnabled,
                onCheckedChange = { onToggleShuffle() },
                enabled = track != null,
                colors = IconButtonDefaults.filledTonalIconToggleButtonColors(
                    containerColor = Color.Transparent,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    disabledContainerColor = Color.Transparent,
                    checkedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                    checkedContentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                ),
                modifier = Modifier.semantics {
                    stateDescription = if (playback.shuffleEnabled) "Shuffle on" else "Shuffle off"
                },
            ) {
                Icon(
                    imageVector = Icons.Rounded.Shuffle,
                    contentDescription = "Shuffle",
                )
            }
        }

        ActionIconTooltip(label = if (showLyrics) "Show album art" else "Show lyrics") {
            FilledTonalIconToggleButton(
                checked = showLyrics,
                onCheckedChange = { onToggleLyrics() },
                enabled = track != null,
                colors = IconButtonDefaults.filledTonalIconToggleButtonColors(
                    containerColor = Color.Transparent,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    disabledContainerColor = Color.Transparent,
                    checkedContainerColor = MaterialTheme.colorScheme.secondaryContainer,
                    checkedContentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                ),
                modifier = Modifier.semantics {
                    stateDescription = if (showLyrics) "Lyrics shown" else "Lyrics hidden"
                },
            ) {
                Icon(
                    imageVector = Icons.Rounded.Lyrics,
                    contentDescription = if (showLyrics) "Show album art" else "Show lyrics",
                )
            }
        }

        ActionIconTooltip(label = "Add to playlist") {
            IconButton(
                onClick = onAddToPlaylist,
                enabled = track != null,
                colors = IconButtonDefaults.iconButtonColors(
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.PlaylistAdd,
                    contentDescription = "Add to playlist",
                )
            }
        }

        ActionIconTooltip(label = "Playing queue") {
            IconButton(
                onClick = onOpenQueue,
                enabled = track != null,
                colors = IconButtonDefaults.iconButtonColors(
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                    contentDescription = "Open playing queue",
                )
            }
        }

        ActionIconTooltip(label = repeatLabel) {
            val repeatActive = playback.repeatMode != 0
            FilledTonalIconButton(
                onClick = onCycleRepeat,
                enabled = track != null,
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = if (repeatActive) {
                        MaterialTheme.colorScheme.secondaryContainer
                    } else {
                        Color.Transparent
                    },
                    contentColor = if (repeatActive) {
                        MaterialTheme.colorScheme.onSecondaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    disabledContainerColor = Color.Transparent,
                ),
                modifier = Modifier.semantics {
                    stateDescription = repeatLabel
                },
            ) {
                Icon(
                    imageVector = if (playback.repeatMode == 1) {
                        Icons.Rounded.RepeatOne
                    } else {
                        Icons.Rounded.Repeat
                    },
                    contentDescription = repeatLabel,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ActionIconTooltip(
    label: String,
    content: @Composable () -> Unit,
) {
    TooltipBox(
        positionProvider = TooltipDefaults.rememberTooltipPositionProvider(
            positioning = TooltipAnchorPosition.Above,
        ),
        tooltip = {
            PlainTooltip {
                Text(text = label)
            }
        },
        state = rememberTooltipState(),
        content = content,
    )
}

@Composable
private fun LyricsPanel(
    lyrics: LyricsUiState,
    positionMs: Long,
    trackDurationMs: Long,
    onSeekTo: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState()
    val activeIndex = remember(lyrics.lines, lyrics.isSynced, positionMs) {
        LyricsWordSync.activeLineIndex(
            lines = lyrics.lines,
            isSynced = lyrics.isSynced,
            positionMs = positionMs,
        )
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
                val highlightedColor = MaterialTheme.colorScheme.primary
                val upcomingWordColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.68f)
                val density = LocalDensity.current

                BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                    val centerOffsetPx = remember(maxHeight, density) {
                        with(density) { -(maxHeight * 0.30f).roundToPx() }
                    }

                    LaunchedEffect(activeIndex, centerOffsetPx) {
                        if (activeIndex >= 0) {
                            listState.animateScrollToItem(
                                index = activeIndex,
                                scrollOffset = centerOffsetPx,
                            )
                        }
                    }

                    LazyColumn(
                        state = listState,
                        contentPadding = PaddingValues(horizontal = SonoSpacing.xl, vertical = SonoSpacing.xl),
                        verticalArrangement = Arrangement.spacedBy(SonoSpacing.md),
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                            .drawWithContent {
                                drawContent()
                                drawRect(
                                    brush = Brush.verticalGradient(
                                        0.0f to Color.Transparent,
                                        0.07f to Color.Black,
                                        0.93f to Color.Black,
                                        1.0f to Color.Transparent,
                                    ),
                                    blendMode = BlendMode.DstIn,
                                )
                            },
                    ) {
                        itemsIndexed(
                            items = lyrics.lines,
                            key = { index, line -> "${index}_${line.timestampMs}" },
                        ) { index, line ->
                            val isActive = lyrics.isSynced && index == activeIndex
                            val targetColor = when {
                                !lyrics.isSynced -> MaterialTheme.colorScheme.onSurface
                                isActive -> highlightedColor
                                else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f)
                            }
                            val color by animateColorAsState(
                                targetValue = targetColor,
                                animationSpec = SonoMotion.effectsDefault(),
                                label = "lyricLineColor",
                            )
                            val rowModifier = Modifier
                                .fillMaxWidth()
                                .clip(MaterialTheme.shapes.small)
                                .then(
                                    if (line.timestampMs != null) {
                                        Modifier.clickable(
                                            onClickLabel = "Seek to lyric",
                                            onClick = { onSeekTo(line.timestampMs) },
                                        )
                                    } else {
                                        Modifier
                                    },
                                )
                                .padding(vertical = 2.dp)

                            if (isActive) {
                                val nextTimestampMs = lyrics.lines.getOrNull(index + 1)?.timestampMs
                                val timedSpans = remember(line, nextTimestampMs, trackDurationMs) {
                                    LyricsWordSync.resolveTimedWords(
                                        line = line,
                                        nextLineTimestampMs = nextTimestampMs,
                                        trackDurationMs = trackDurationMs,
                                    )
                                }
                                Text(
                                    text = buildWordSyncedAnnotatedString(
                                        spans = timedSpans,
                                        fallbackText = line.text,
                                        positionMs = positionMs,
                                        highlightedColor = highlightedColor,
                                        upcomingColor = upcomingWordColor,
                                    ),
                                    style = MaterialTheme.typography.titleLarge.copy(
                                        fontWeight = FontWeight.Bold,
                                    ),
                                    modifier = rowModifier,
                                )
                            } else {
                                Text(
                                    text = line.text,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = color,
                                    modifier = rowModifier,
                                )
                            }
                        }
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
            lyrics = SonoSampleData.sampleSyncedLyrics,
            onBackClick = {},
            onToggleFavorite = {},
            onSeekTo = {},
            onTogglePlayPause = {},
            onSkipPrevious = {},
            onSkipNext = {},
        )
    }
}

@Preview(showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun NowPlayingScreenDarkPreview() {
    SonoTheme(darkTheme = true, dynamicColor = false) {
        NowPlayingScreen(
            playback = SonoSampleData.initialState.playback.copy(
                isPlaying = true,
                shuffleEnabled = true,
                repeatMode = 2,
            ),
            isFavorite = true,
            lyrics = SonoSampleData.sampleSyncedLyrics,
            onBackClick = {},
            onToggleFavorite = {},
            onSeekTo = {},
            onTogglePlayPause = {},
            onSkipPrevious = {},
            onSkipNext = {},
        )
    }
}

@Preview(showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun NowPlayingScreenNoLyricsPreview() {
    SonoTheme {
        NowPlayingScreen(
            playback = SonoSampleData.initialState.playback.copy(
                currentTrack = SonoSampleData.tracks[1],
                isPlaying = false,
                audioQuality = AudioQualityUi(
                    isLossless = false,
                    bitrateKbps = 320,
                    sampleRateHz = 44_100,
                    formatLabel = "MP3",
                ),
            ),
            isFavorite = true,
            lyrics = LyricsUiState(trackId = 2L, lines = emptyList()),
            onBackClick = {},
            onToggleFavorite = {},
            onSeekTo = {},
            onTogglePlayPause = {},
            onSkipPrevious = {},
            onSkipNext = {},
        )
    }
}

@Preview(showBackground = true, widthDp = 844, heightDp = 390)
@Composable
private fun NowPlayingScreenLandscapePreview() {
    SonoTheme {
        NowPlayingScreen(
            playback = SonoSampleData.initialState.playback.copy(isPlaying = true),
            isFavorite = false,
            lyrics = SonoSampleData.sampleSyncedLyrics,
            onBackClick = {},
            onToggleFavorite = {},
            onSeekTo = {},
            onTogglePlayPause = {},
            onSkipPrevious = {},
            onSkipNext = {},
        )
    }
}
