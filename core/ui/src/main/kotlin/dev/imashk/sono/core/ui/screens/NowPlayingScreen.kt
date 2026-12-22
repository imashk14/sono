package dev.imashk.sono.core.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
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
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.CastConnected
import androidx.compose.material.icons.rounded.CloseFullscreen
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroup
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilledTonalIconToggleButton
import androidx.compose.material3.FloatingToolbarDefaults
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.compose.material3.adaptive.separatingHorizontalHingeBounds
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import androidx.window.core.layout.WindowSizeClass
import dev.imashk.sono.core.media.BitPerfectAudioStatus
import dev.imashk.sono.core.media.SleepTimerState
import dev.imashk.sono.core.media.cast.CastState
import dev.imashk.sono.core.model.PlaybackQueueSource
import dev.imashk.sono.core.model.PlaybackQueueSourceType
import dev.imashk.sono.core.ui.R
import dev.imashk.sono.core.ui.components.MediaSquigglySlider
import dev.imashk.sono.core.ui.components.TrackArtwork
import dev.imashk.sono.core.ui.components.prefetchExtractedArtworkColors
import dev.imashk.sono.core.ui.components.prefetchTrackArtwork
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
import dev.imashk.sono.core.ui.theme.LocalSonoThemeConfig
import dev.imashk.sono.core.ui.theme.SonoMotion
import dev.imashk.sono.core.ui.theme.SonoSpacing
import dev.imashk.sono.core.ui.theme.SonoTheme
import dev.imashk.sono.core.ui.theme.rememberAlbumColorScheme
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.milliseconds

internal enum class TrackTransitionDirection(val sign: Int) {
    Next(1),
    Previous(-1),
    None(0),
}

internal fun resolveTrackTransitionDirection(
    pendingDirection: TrackTransitionDirection?,
    previousIndex: Int,
    currentIndex: Int,
    queueSize: Int,
): TrackTransitionDirection {
    if (pendingDirection != null && pendingDirection != TrackTransitionDirection.None) {
        return pendingDirection
    }
    if (queueSize > 1) {
        if (previousIndex == queueSize - 1 && currentIndex == 0) {
            return TrackTransitionDirection.Next
        }
        if (previousIndex == 0 && currentIndex == queueSize - 1) {
            return TrackTransitionDirection.Previous
        }
    }
    return when {
        currentIndex > previousIndex -> TrackTransitionDirection.Next
        currentIndex < previousIndex -> TrackTransitionDirection.Previous
        else -> TrackTransitionDirection.Next
    }
}

internal fun evaluateSwipeSkip(
    offsetX: Float,
    velocityX: Float,
    stageWidthPx: Float,
    flingVelocityThresholdPx: Float,
    canSwipePrevious: Boolean,
    canSwipeNext: Boolean,
    distanceFraction: Float = 0.22f,
    minFlingDragFraction: Float = 0.04f,
): TrackTransitionDirection {
    if (stageWidthPx <= 0f) return TrackTransitionDirection.None
    val distanceThresholdPx = stageWidthPx * distanceFraction
    val minFlingDragPx = stageWidthPx * minFlingDragFraction
    return when {
        canSwipeNext && (
            offsetX <= -distanceThresholdPx ||
                (offsetX <= -minFlingDragPx && velocityX <= -flingVelocityThresholdPx)
            ) -> TrackTransitionDirection.Next

        canSwipePrevious && (
            offsetX >= distanceThresholdPx ||
                (offsetX >= minFlingDragPx && velocityX >= flingVelocityThresholdPx)
            ) -> TrackTransitionDirection.Previous

        else -> TrackTransitionDirection.None
    }
}

private data class ActiveSwipeCommit(
    val outgoingTrack: UiTrack,
    val incomingTrack: UiTrack?,
    val direction: TrackTransitionDirection,
)

@Composable
fun NowPlayingScreen(
    playback: PlaybackUiState,
    onBackClick: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipPrevious: () -> Unit,
    onSkipNext: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenTrackInfo: () -> Unit = {},
    onSwipePrevious: () -> Unit = onSkipPrevious,
    lyrics: LyricsUiState = LyricsUiState(),
    onRequestLyrics: (Long) -> Unit = {},
    onFetchLyrics: (Long) -> Unit = {},
    onToggleShuffle: () -> Unit = {},
    onCycleRepeat: () -> Unit = {},
    onOpenQueue: () -> Unit = {},
    onAddToPlaylist: () -> Unit = {},
    onSetSleepTimer: (Long) -> Unit = {},
    onSetSleepTimerEndOfTrack: () -> Unit = {},
    onCancelSleepTimer: () -> Unit = {},
    onArtistClick: (() -> Unit)? = null,
    onAlbumClick: (() -> Unit)? = null,
    onSourceClick: (() -> Unit)? = null,
    castState: CastState = CastState(),
    onOpenCastClick: () -> Unit = {},
) {
    val track = playback.currentTrack
    val palette = track?.artworkPalette ?: SonoArtworkPalettes.MidnightSignal
    val extractedColors = rememberExtractedArtworkColors(
        artworkModel = track?.artworkModel,
        fallback = palette,
    )
    val albumColorScheme = rememberAlbumColorScheme(seedColor = extractedColors.seedColor)

    val context = LocalContext.current
    val isInspection = LocalInspectionMode.current

    // Prefetch adjacent queue artworks and extracted palettes so swipes and next/prev
    // transitions hit Coil's memory cache on frame 0 with zero placeholder flash.
    LaunchedEffect(
        playback.currentTrack?.id,
        playback.previousTrack?.artworkModel,
        playback.nextTrack?.artworkModel,
        isInspection,
    ) {
        if (isInspection) return@LaunchedEffect
        val neighbors = listOfNotNull(playback.previousTrack, playback.nextTrack)
        neighbors.forEach { neighbor ->
            prefetchTrackArtwork(context = context, artworkModel = neighbor.artworkModel)
        }
        neighbors.forEach { neighbor ->
            prefetchExtractedArtworkColors(
                context = context,
                artworkModel = neighbor.artworkModel,
                fallback = neighbor.artworkPalette,
            )
        }
    }

    var transitionDirection by remember { mutableStateOf(TrackTransitionDirection.None) }
    var pendingDirection by remember { mutableStateOf<TrackTransitionDirection?>(null) }
    var lastObservedTrackId by remember { mutableStateOf(track?.id) }
    var lastObservedQueueIndex by remember { mutableIntStateOf(playback.currentQueueIndex) }

    val currentTrackId = track?.id
    LaunchedEffect(currentTrackId, playback.currentQueueIndex) {
        if (currentTrackId != lastObservedTrackId) {
            transitionDirection = resolveTrackTransitionDirection(
                pendingDirection = pendingDirection,
                previousIndex = lastObservedQueueIndex,
                currentIndex = playback.currentQueueIndex,
                queueSize = playback.queueTrackIds.size,
            )
            pendingDirection = null
            lastObservedTrackId = currentTrackId
            lastObservedQueueIndex = playback.currentQueueIndex
        } else if (playback.currentQueueIndex != lastObservedQueueIndex) {
            lastObservedQueueIndex = playback.currentQueueIndex
        }
    }

    LaunchedEffect(pendingDirection) {
        if (pendingDirection != null) {
            delay(650.milliseconds)
            pendingDirection = null
        }
    }

    val handleSkipPrevious = {
        pendingDirection = TrackTransitionDirection.Previous
        onSkipPrevious()
    }
    val handleSwipePrevious = {
        pendingDirection = TrackTransitionDirection.Previous
        onSwipePrevious()
    }
    val handleSkipNext = {
        pendingDirection = TrackTransitionDirection.Next
        onSkipNext()
    }

    val canSwipeNext = track != null &&
        (playback.nextTrack != null || playback.queueTrackIds.size > 1)
    val canSwipePrevious = track != null &&
        (playback.previousTrack != null || playback.queueTrackIds.size > 1)

    var showLyrics by rememberSaveable { mutableStateOf(false) }
    var showSleepTimerSheet by rememberSaveable { mutableStateOf(false) }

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
    val smoothPositionState = rememberSmoothPositionState(
        positionMs = playback.positionMs,
        durationMs = durationMs,
        isPlaying = playback.isPlaying,
        isScrubbing = isScrubbing,
        scrubProgress = scrubProgress,
        trackId = track?.id,
        animateFrames = hasTrackLyrics && lyrics.isSynced,
    )
    val positionMsProvider = remember(smoothPositionState) {
        { smoothPositionState.value }
    }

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

    val isDark = LocalSonoThemeConfig.current.isDark

    MaterialTheme(colorScheme = albumColorScheme) {
        val surfaceColor = MaterialTheme.colorScheme.surface

        BoxWithConstraints(
            modifier = modifier
                .fillMaxSize()
                .clipToBounds()
                .background(surfaceColor),
            contentAlignment = Alignment.TopCenter,
        ) {
            val useSideBySide = !isTabletop &&
                (isMediumWidth || (maxWidth > maxHeight && maxWidth >= 560.dp))
            val compactVertical = maxHeight < 480.dp
            val horizontalPadding = SonoSpacing.xl

            NowPlayingArtworkBackdrop(
                track = track,
                palette = palette,
                surfaceColor = surfaceColor,
                isDark = isDark,
                useSideBySide = useSideBySide,
                maxWidth = maxWidth,
                maxHeight = maxHeight,
                modifier = Modifier.fillMaxSize(),
            )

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
                    queueSource = playback.queueSource,
                    onBackClick = onBackClick,
                    onOpenTrackInfo = onOpenTrackInfo,
                    onSourceClick = onSourceClick,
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
                            isPlaying = playback.isPlaying,
                            lyrics = lyrics,
                            positionMsProvider = positionMsProvider,
                            durationMs = durationMs,
                            track = track,
                            previousTrack = playback.previousTrack,
                            nextTrack = playback.nextTrack,
                            palette = palette,
                            canSwipePrevious = canSwipePrevious,
                            canSwipeNext = canSwipeNext,
                            transitionDirection = transitionDirection,
                            onSwipePrevious = handleSwipePrevious,
                            onSwipeNext = handleSkipNext,
                            onSeekTo = onSeekTo,
                            onExpandLyrics = { showLyrics = true },
                            onCollapseLyrics = { showLyrics = false },
                            onFetchLyrics = { track?.id?.let(onFetchLyrics) },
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
                                transitionDirection = transitionDirection,
                                isScrubbing = isScrubbing,
                                activeProgress = activeProgress,
                                positionMsProvider = positionMsProvider,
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
                                onSkipPrevious = handleSkipPrevious,
                                onTogglePlayPause = onTogglePlayPause,
                                onSkipNext = handleSkipNext,
                                onToggleShuffle = onToggleShuffle,
                                onAddToPlaylist = onAddToPlaylist,
                                onOpenQueue = onOpenQueue,
                                onOpenSleepTimer = { showSleepTimerSheet = true },
                                onCycleRepeat = onCycleRepeat,
                                onArtistClick = onArtistClick,
                                onAlbumClick = onAlbumClick,
                                castState = castState,
                                onOpenCastClick = onOpenCastClick,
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
                            isPlaying = playback.isPlaying,
                            lyrics = lyrics,
                            positionMsProvider = positionMsProvider,
                            durationMs = durationMs,
                            track = track,
                            previousTrack = playback.previousTrack,
                            nextTrack = playback.nextTrack,
                            palette = palette,
                            canSwipePrevious = canSwipePrevious,
                            canSwipeNext = canSwipeNext,
                            transitionDirection = transitionDirection,
                            onSwipePrevious = handleSwipePrevious,
                            onSwipeNext = handleSkipNext,
                            onSeekTo = onSeekTo,
                            onExpandLyrics = { showLyrics = true },
                            onCollapseLyrics = { showLyrics = false },
                            onFetchLyrics = { track?.id?.let(onFetchLyrics) },
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .padding(vertical = SonoSpacing.md),
                        )
                        Spacer(modifier = Modifier.height(hingeSpacer))
                        NowPlayingTrackAndControls(
                            track = track,
                            playback = playback,
                            transitionDirection = transitionDirection,
                            isScrubbing = isScrubbing,
                            activeProgress = activeProgress,
                            positionMsProvider = positionMsProvider,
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
                            onSkipPrevious = handleSkipPrevious,
                            onTogglePlayPause = onTogglePlayPause,
                            onSkipNext = handleSkipNext,
                            onToggleShuffle = onToggleShuffle,
                            onAddToPlaylist = onAddToPlaylist,
                            onOpenQueue = onOpenQueue,
                            onOpenSleepTimer = { showSleepTimerSheet = true },
                            onCycleRepeat = onCycleRepeat,
                            onArtistClick = onArtistClick,
                            onAlbumClick = onAlbumClick,
                            castState = castState,
                            onOpenCastClick = onOpenCastClick,
                        )
                        Spacer(modifier = Modifier.height(SonoSpacing.lg))
                    }
                } else {
                    Spacer(modifier = Modifier.height(SonoSpacing.md))

                    NowPlayingVisualStage(
                        showLyrics = showLyrics,
                        hasTrackLyrics = hasTrackLyrics,
                        isPlaying = playback.isPlaying,
                        lyrics = lyrics,
                        positionMsProvider = positionMsProvider,
                        durationMs = durationMs,
                        track = track,
                        previousTrack = playback.previousTrack,
                        nextTrack = playback.nextTrack,
                        palette = palette,
                        canSwipePrevious = canSwipePrevious,
                        canSwipeNext = canSwipeNext,
                        transitionDirection = transitionDirection,
                        onSwipePrevious = handleSwipePrevious,
                        onSwipeNext = handleSkipNext,
                        onSeekTo = onSeekTo,
                        onExpandLyrics = { showLyrics = true },
                        onCollapseLyrics = { showLyrics = false },
                        onFetchLyrics = { track?.id?.let(onFetchLyrics) },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                    )

                    Spacer(modifier = Modifier.height(SonoSpacing.md))

                    NowPlayingTrackAndControls(
                        track = track,
                        playback = playback,
                        transitionDirection = transitionDirection,
                        isScrubbing = isScrubbing,
                        activeProgress = activeProgress,
                        positionMsProvider = positionMsProvider,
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
                        onSkipPrevious = handleSkipPrevious,
                        onTogglePlayPause = onTogglePlayPause,
                        onSkipNext = handleSkipNext,
                        onToggleShuffle = onToggleShuffle,
                        onAddToPlaylist = onAddToPlaylist,
                        onOpenQueue = onOpenQueue,
                        onOpenSleepTimer = { showSleepTimerSheet = true },
                        onCycleRepeat = onCycleRepeat,
                        onArtistClick = onArtistClick,
                        onAlbumClick = onAlbumClick,
                        castState = castState,
                        onOpenCastClick = onOpenCastClick,
                    )

                    Spacer(modifier = Modifier.height(SonoSpacing.md))
                }
            }
        }

        if (showSleepTimerSheet) {
            SleepTimerBottomSheet(
                sleepTimer = playback.sleepTimer,
                onSelectDuration = { duration ->
                    onSetSleepTimer(duration)
                    showSleepTimerSheet = false
                },
                onSelectEndOfTrack = {
                    onSetSleepTimerEndOfTrack()
                    showSleepTimerSheet = false
                },
                onCancelTimer = {
                    onCancelSleepTimer()
                    showSleepTimerSheet = false
                },
                onDismiss = { showSleepTimerSheet = false },
            )
        }
    }
}

@Composable
private fun NowPlayingArtworkBackdrop(
    track: UiTrack?,
    palette: OrbitalArtworkPalette,
    surfaceColor: Color,
    isDark: Boolean,
    useSideBySide: Boolean,
    maxWidth: Dp,
    maxHeight: Dp,
    modifier: Modifier = Modifier,
) {
    Box(modifier = modifier) {
        Crossfade(
            targetState = palette to track?.artworkModel,
            animationSpec = MaterialTheme.motionScheme.slowEffectsSpec(),
            label = "nowPlayingBackdropArt",
        ) { (artPalette, artModel) ->
            // Blur the full-screen canvas (surfaceColor + artwork) rather than the smaller artwork
            // node alone so alpha compositing and RenderNode bounds never create a mid-screen cutoff.
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .blur(
                        radius = if (useSideBySide) 80.dp else 92.dp,
                        edgeTreatment = BlurredEdgeTreatment.Rectangle,
                    )
                    .background(surfaceColor),
            ) {
                if (useSideBySide) {
                    val backdropExtent = minOf(maxHeight * 1.15f, maxWidth * 0.56f)
                    TrackArtwork(
                        palette = artPalette,
                        artworkModel = artModel,
                        contentDescription = null,
                        cornerRadius = 0.dp,
                        loadingContainerColor = Color.Transparent,
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .offset(x = -backdropExtent * 0.08f)
                            .requiredSize(backdropExtent)
                            .graphicsLayer {
                                alpha = if (isDark) 0.88f else 0.70f
                            },
                    )
                } else {
                    val backdropSize = minOf(
                        maxWidth * 1.24f,
                        maxHeight * 0.62f,
                        SonoSpacing.maxContentWidth,
                    )
                    TrackArtwork(
                        palette = artPalette,
                        artworkModel = artModel,
                        contentDescription = null,
                        cornerRadius = 0.dp,
                        loadingContainerColor = Color.Transparent,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .offset(y = (-24).dp)
                            .requiredSize(backdropSize)
                            .graphicsLayer {
                                alpha = if (isDark) 0.90f else 0.72f
                            },
                    )
                }
            }
        }

        if (useSideBySide) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        brush = Brush.horizontalGradient(
                            0.00f to surfaceColor.copy(alpha = if (isDark) 0.14f else 0.34f),
                            0.32f to surfaceColor.copy(alpha = if (isDark) 0.18f else 0.42f),
                            0.56f to surfaceColor.copy(alpha = 0.82f),
                            0.74f to surfaceColor,
                            1.00f to surfaceColor,
                        ),
                    )
                    .background(
                        brush = Brush.verticalGradient(
                            0.00f to surfaceColor.copy(alpha = if (isDark) 0.48f else 0.42f),
                            0.22f to Color.Transparent,
                            0.78f to Color.Transparent,
                            1.00f to surfaceColor.copy(alpha = 0.84f),
                        ),
                    ),
            )
        } else {
            val verticalScrim = if (isDark) {
                Brush.verticalGradient(
                    0.00f to surfaceColor.copy(alpha = 0.52f),
                    0.22f to surfaceColor.copy(alpha = 0.16f),
                    0.46f to surfaceColor.copy(alpha = 0.28f),
                    0.60f to surfaceColor.copy(alpha = 0.68f),
                    0.76f to surfaceColor.copy(alpha = 0.92f),
                    0.90f to surfaceColor,
                    1.00f to surfaceColor,
                )
            } else {
                Brush.verticalGradient(
                    0.00f to surfaceColor.copy(alpha = 0.42f),
                    0.25f to surfaceColor.copy(alpha = 0.26f),
                    0.46f to surfaceColor.copy(alpha = 0.46f),
                    0.60f to surfaceColor.copy(alpha = 0.80f),
                    0.78f to surfaceColor.copy(alpha = 0.96f),
                    0.90f to surfaceColor,
                    1.00f to surfaceColor,
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(brush = verticalScrim),
            )
        }
    }
}

@Composable
private fun rememberSmoothPositionState(
    positionMs: Long,
    durationMs: Long,
    isPlaying: Boolean,
    isScrubbing: Boolean,
    scrubProgress: Float,
    trackId: Long?,
    animateFrames: Boolean,
): State<Long> {
    val state = remember(trackId) { mutableLongStateOf(positionMs) }
    if (isScrubbing) {
        state.longValue = (scrubProgress * durationMs).toLong().coerceIn(0L, durationMs.coerceAtLeast(0L))
        return state
    }
    if (!isPlaying || !animateFrames) {
        state.longValue = positionMs
        return state
    }

    var anchorPositionMs by remember(trackId) { mutableLongStateOf(positionMs) }
    var anchorFrameTimeMs by remember(trackId) { mutableLongStateOf(-1L) }

    LaunchedEffect(trackId, positionMs) {
        val drift = positionMs - state.longValue
        if (abs(drift) >= 150L || drift >= 0L) {
            anchorPositionMs = positionMs
            anchorFrameTimeMs = -1L
            state.longValue = positionMs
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
                state.longValue = (anchorPositionMs + elapsed).coerceIn(0L, maxPos)
            }
        }
    }

    return state
}

internal fun queueSourceHeaderSubtitle(
    source: PlaybackQueueSource?,
    typeLabel: String,
): String? {
    val cleanName = source?.name?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    return "$typeLabel · $cleanName"
}

internal fun defaultQueueSourceTypeLabel(type: PlaybackQueueSourceType): String = when (type) {
    PlaybackQueueSourceType.LIBRARY -> "Library"
    PlaybackQueueSourceType.PLAYLIST -> "Playlist"
    PlaybackQueueSourceType.ALBUM -> "Album"
    PlaybackQueueSourceType.ARTIST -> "Artist"
    PlaybackQueueSourceType.MIX -> "Mix"
    PlaybackQueueSourceType.FOLDER -> "Folder"
    PlaybackQueueSourceType.EXTERNAL -> "External"
}

@Composable
private fun PlaybackQueueSourceType.localizedLabel(): String = when (this) {
    PlaybackQueueSourceType.LIBRARY -> stringResource(R.string.queue_source_library)
    PlaybackQueueSourceType.PLAYLIST -> stringResource(R.string.queue_source_playlist)
    PlaybackQueueSourceType.ALBUM -> stringResource(R.string.queue_source_album)
    PlaybackQueueSourceType.ARTIST -> stringResource(R.string.queue_source_artist)
    PlaybackQueueSourceType.MIX -> stringResource(R.string.queue_source_mix)
    PlaybackQueueSourceType.FOLDER -> stringResource(R.string.queue_source_folder)
    PlaybackQueueSourceType.EXTERNAL -> stringResource(R.string.queue_source_external)
}

@Composable
private fun NowPlayingTopBar(
    showLyrics: Boolean,
    hasTrack: Boolean,
    queueSource: PlaybackQueueSource?,
    onBackClick: () -> Unit,
    onOpenTrackInfo: () -> Unit,
    onSourceClick: (() -> Unit)? = null,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ActionIconTooltip(label = "Back") {
            FilledTonalIconButton(
                onClick = onBackClick,
                shapes = IconButtonDefaults.shapes(
                    shape = CircleShape,
                    pressedShape = RoundedCornerShape(14.dp),
                ),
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

        val sourceName = queueSource?.name?.trim()?.takeIf { it.isNotEmpty() }
        if (queueSource != null && sourceName != null) {
            val topLine = if (showLyrics) {
                stringResource(R.string.now_playing_lyrics_title)
            } else {
                stringResource(R.string.now_playing_from_format, queueSource.type.localizedLabel())
            }
            val sourceClickLabel = stringResource(R.string.sono_cd_open_source)
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = SonoSpacing.sm)
                    .clip(RoundedCornerShape(12.dp))
                    .then(
                        if (onSourceClick != null) {
                            Modifier.clickable(
                                role = Role.Button,
                                onClickLabel = sourceClickLabel,
                                onClick = onSourceClick,
                            )
                        } else {
                            Modifier
                        },
                    )
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = topLine,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.78f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = sourceName,
                    style = MaterialTheme.typography.titleSmallEmphasized,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        } else {
            Text(
                text = if (showLyrics) {
                    stringResource(R.string.now_playing_lyrics_title)
                } else {
                    stringResource(R.string.now_playing_title)
                },
                style = MaterialTheme.typography.titleMediumEmphasized,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = SonoSpacing.sm),
            )
        }

        ActionIconTooltip(label = "Track info") {
            FilledTonalIconButton(
                onClick = onOpenTrackInfo,
                enabled = hasTrack,
                shapes = IconButtonDefaults.shapes(
                    shape = CircleShape,
                    pressedShape = RoundedCornerShape(14.dp),
                ),
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                ),
                modifier = Modifier.size(48.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Info,
                    contentDescription = "Track info",
                    modifier = Modifier.size(22.dp),
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun NowPlayingVisualStage(
    showLyrics: Boolean,
    hasTrackLyrics: Boolean,
    isPlaying: Boolean,
    lyrics: LyricsUiState,
    positionMsProvider: () -> Long,
    durationMs: Long,
    track: UiTrack?,
    previousTrack: UiTrack?,
    nextTrack: UiTrack?,
    palette: OrbitalArtworkPalette,
    canSwipePrevious: Boolean,
    canSwipeNext: Boolean,
    transitionDirection: TrackTransitionDirection,
    onSwipePrevious: () -> Unit,
    onSwipeNext: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onExpandLyrics: () -> Unit,
    onCollapseLyrics: () -> Unit = {},
    onFetchLyrics: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val artworkScale by animateFloatAsState(
        targetValue = if (isPlaying) 1.0f else 0.92f,
        animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
        label = "nowPlayingArtworkScale",
    )
    val artworkCorner by animateDpAsState(
        targetValue = if (isPlaying) 28.dp else 22.dp,
        animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
        label = "nowPlayingArtworkCorner",
    )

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
                positionMsProvider = positionMsProvider,
                trackDurationMs = durationMs,
                onSeekTo = onSeekTo,
                onCollapseLyrics = onCollapseLyrics,
                onFetchLyrics = onFetchLyrics,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .animateContentSize(animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                SwipeableTrackArtwork(
                    track = track,
                    previousTrack = previousTrack,
                    nextTrack = nextTrack,
                    palette = palette,
                    canSwipePrevious = canSwipePrevious,
                    canSwipeNext = canSwipeNext,
                    transitionDirection = transitionDirection,
                    artworkScale = artworkScale,
                    artworkCorner = artworkCorner,
                    onSwipePrevious = onSwipePrevious,
                    onSwipeNext = onSwipeNext,
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .padding(horizontal = SonoSpacing.xs)
                        .aspectRatio(1f),
                )

                if (hasTrackLyrics) {
                    Spacer(modifier = Modifier.height(SonoSpacing.lg))
                    ThreeLineLyricsPreview(
                        lyrics = lyrics,
                        positionMsProvider = positionMsProvider,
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
private fun SwipeableTrackArtwork(
    track: UiTrack?,
    previousTrack: UiTrack?,
    nextTrack: UiTrack?,
    palette: OrbitalArtworkPalette,
    canSwipePrevious: Boolean,
    canSwipeNext: Boolean,
    transitionDirection: TrackTransitionDirection,
    artworkScale: Float,
    artworkCorner: Dp,
    onSwipePrevious: () -> Unit,
    onSwipeNext: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dragOffsetX = remember { Animatable(0f) }
    var stageWidthPx by remember { mutableFloatStateOf(0f) }
    var activeCommit by remember { mutableStateOf<ActiveSwipeCommit?>(null) }
    var suppressNextAnimatedTrackId by remember { mutableStateOf<Long?>(null) }
    var commitJob by remember { mutableStateOf<Job?>(null) }

    val coroutineScope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val cardGapPx = with(density) { SonoSpacing.lg.toPx() }
    val flingVelocityThresholdPx = with(density) { 420.dp.toPx() }

    val spatialFloatSpec = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
    val fastSpatialFloatSpec = MaterialTheme.motionScheme.fastSpatialSpec<Float>()
    val spatialIntOffsetSpec = MaterialTheme.motionScheme.defaultSpatialSpec<IntOffset>()
    val fastSpatialIntOffsetSpec = MaterialTheme.motionScheme.fastSpatialSpec<IntOffset>()
    val effectsSpec = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
    val fastEffectsSpec = MaterialTheme.motionScheme.fastEffectsSpec<Float>()

    val currentTrackState = rememberUpdatedState(track)
    val previousTrackState = rememberUpdatedState(previousTrack)
    val nextTrackState = rememberUpdatedState(nextTrack)
    val canSwipePreviousState = rememberUpdatedState(canSwipePrevious)
    val canSwipeNextState = rememberUpdatedState(canSwipeNext)
    val onSwipePreviousState = rememberUpdatedState(onSwipePrevious)
    val onSwipeNextState = rememberUpdatedState(onSwipeNext)
    val spatialSpringState = rememberUpdatedState(spatialFloatSpec)
    val fastSpatialSpringState = rememberUpdatedState(fastSpatialFloatSpec)

    LaunchedEffect(activeCommit, track?.id) {
        if (activeCommit == null && track?.id != null && track.id == suppressNextAnimatedTrackId) {
            withFrameMillis { }
            suppressNextAnimatedTrackId = null
        }
    }

    val travelDistance = (stageWidthPx + cardGapPx).coerceAtLeast(1f)
    val offsetX = dragOffsetX.value
    val progress = (abs(offsetX) / travelDistance).coerceIn(0f, 1f)
    val centerScale = artworkScale * lerp(1f, 0.88f, progress)
    val centerTilt = (offsetX / travelDistance).coerceIn(-1f, 1f) * 3.5f
    val centerAlpha = lerp(1f, 0.48f, progress)

    val displayedCenterTrack = activeCommit?.outgoingTrack ?: track
    val peekingTrack = when {
        activeCommit != null -> activeCommit?.incomingTrack
        offsetX < -0.5f && canSwipeNext -> nextTrack
        offsetX > 0.5f && canSwipePrevious -> previousTrack
        else -> null
    }

    Box(
        modifier = modifier
            .onSizeChanged { size ->
                stageWidthPx = size.width.toFloat()
            }
            .pointerInput(Unit) {
                var velocityTracker = VelocityTracker()
                var crossedThreshold = false

                detectHorizontalDragGestures(
                    onDragStart = {
                        if (activeCommit != null || currentTrackState.value == null) return@detectHorizontalDragGestures
                        velocityTracker = VelocityTracker()
                        crossedThreshold = false
                        commitJob?.cancel()
                        commitJob = null
                        coroutineScope.launch { dragOffsetX.stop() }
                    },
                    onHorizontalDrag = { change, dragAmount ->
                        if (activeCommit != null || currentTrackState.value == null) return@detectHorizontalDragGestures
                        change.consume()
                        velocityTracker.addPosition(change.uptimeMillis, change.position)

                        val width = stageWidthPx.coerceAtLeast(1f)
                        val maxTravel = width + cardGapPx
                        val currentOffset = dragOffsetX.value
                        val projected = currentOffset + dragAmount
                        val isAllowedDirection = when {
                            projected < 0f -> canSwipeNextState.value
                            projected > 0f -> canSwipePreviousState.value
                            else -> true
                        }
                        val resistance = if (isAllowedDirection) 1f else 0.24f
                        val nextOffset = (currentOffset + dragAmount * resistance)
                            .coerceIn(-maxTravel, maxTravel)

                        val thresholdPx = width * 0.22f
                        val nowPastThreshold = isAllowedDirection && abs(nextOffset) >= thresholdPx
                        if (nowPastThreshold && !crossedThreshold) {
                            crossedThreshold = true
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        } else if (!nowPastThreshold && crossedThreshold) {
                            crossedThreshold = false
                        }

                        coroutineScope.launch {
                            dragOffsetX.snapTo(nextOffset)
                        }
                    },
                    onDragCancel = {
                        if (activeCommit != null) return@detectHorizontalDragGestures
                        coroutineScope.launch {
                            dragOffsetX.animateTo(
                                targetValue = 0f,
                                animationSpec = spatialSpringState.value,
                            )
                        }
                    },
                    onDragEnd = {
                        if (activeCommit != null) return@detectHorizontalDragGestures
                        val outgoing = currentTrackState.value ?: return@detectHorizontalDragGestures
                        val velocityX = velocityTracker.calculateVelocity().x
                        val decision = evaluateSwipeSkip(
                            offsetX = dragOffsetX.value,
                            velocityX = velocityX,
                            stageWidthPx = stageWidthPx,
                            flingVelocityThresholdPx = flingVelocityThresholdPx,
                            canSwipePrevious = canSwipePreviousState.value,
                            canSwipeNext = canSwipeNextState.value,
                        )
                        if (decision == TrackTransitionDirection.None) {
                            coroutineScope.launch {
                                dragOffsetX.animateTo(
                                    targetValue = 0f,
                                    initialVelocity = velocityX * 0.35f,
                                    animationSpec = spatialSpringState.value,
                                )
                            }
                            return@detectHorizontalDragGestures
                        }

                        if (!crossedThreshold) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }

                        val incoming = when (decision) {
                            TrackTransitionDirection.Next -> nextTrackState.value
                            TrackTransitionDirection.Previous -> previousTrackState.value
                            TrackTransitionDirection.None -> null
                        }
                        val targetOffset = if (decision == TrackTransitionDirection.Next) {
                            -(stageWidthPx + cardGapPx)
                        } else {
                            stageWidthPx + cardGapPx
                        }

                        activeCommit = ActiveSwipeCommit(
                            outgoingTrack = outgoing,
                            incomingTrack = incoming,
                            direction = decision,
                        )
                        suppressNextAnimatedTrackId = incoming?.id

                        if (decision == TrackTransitionDirection.Next) {
                            onSwipeNextState.value()
                        } else {
                            onSwipePreviousState.value()
                        }

                        commitJob = coroutineScope.launch {
                            try {
                                dragOffsetX.animateTo(
                                    targetValue = targetOffset,
                                    initialVelocity = velocityX,
                                    animationSpec = tween(
                                        durationMillis = 160,
                                        easing = SonoMotion.EmphasizedDecelerateEasing,
                                    ),
                                )
                                if (incoming == null || currentTrackState.value?.id == incoming.id) {
                                    dragOffsetX.snapTo(0f)
                                    activeCommit = null
                                } else {
                                    val switchedToIncoming = withTimeoutOrNull(180.milliseconds) {
                                        snapshotFlow { currentTrackState.value?.id }
                                            .first { it == incoming.id }
                                    } != null
                                    if (switchedToIncoming) {
                                        dragOffsetX.snapTo(0f)
                                        activeCommit = null
                                    } else {
                                        suppressNextAnimatedTrackId = null
                                        activeCommit = null
                                        dragOffsetX.animateTo(
                                            targetValue = 0f,
                                            animationSpec = spatialSpringState.value,
                                        )
                                    }
                                }
                            } catch (e: kotlinx.coroutines.CancellationException) {
                                dragOffsetX.snapTo(0f)
                                activeCommit = null
                                throw e
                            } finally {
                                commitJob = null
                            }
                        }
                    },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        if (peekingTrack != null && abs(offsetX) > 0.5f) {
            val peekSide = if (offsetX < 0f) 1f else -1f
            val peekTranslationX = offsetX + peekSide * travelDistance
            val peekScale = artworkScale * lerp(0.86f, 1.0f, progress)
            val peekTilt = (1f - progress) * peekSide * 2.5f
            val peekAlpha = lerp(0.32f, 1.0f, progress)

            key(peekingTrack.id) {
                TrackArtwork(
                    palette = peekingTrack.artworkPalette,
                    artworkModel = peekingTrack.artworkModel,
                    contentDescription = null,
                    cornerRadius = artworkCorner,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            translationX = peekTranslationX
                            scaleX = peekScale
                            scaleY = peekScale
                            rotationZ = peekTilt
                            alpha = peekAlpha
                        },
                )
            }
        }

        AnimatedContent(
            targetState = displayedCenterTrack,
            contentKey = { it?.id },
            transitionSpec = {
                val skipAnimation = targetState?.id != null &&
                    targetState?.id == suppressNextAnimatedTrackId
                val dir = transitionDirection.sign
                when {
                    skipAnimation -> EnterTransition.None togetherWith ExitTransition.None
                    dir == 0 -> fadeIn(effectsSpec) togetherWith fadeOut(fastEffectsSpec)
                    else -> (
                        slideInHorizontally(animationSpec = spatialIntOffsetSpec) { width ->
                            (width * 0.28f * dir).roundToInt()
                        } + scaleIn(
                            initialScale = 0.88f,
                            animationSpec = spatialFloatSpec,
                        ) + fadeIn(animationSpec = effectsSpec)
                    ) togetherWith (
                        slideOutHorizontally(animationSpec = fastSpatialIntOffsetSpec) { width ->
                            (-width * 0.24f * dir).roundToInt()
                        } + scaleOut(
                            targetScale = 0.90f,
                            animationSpec = fastSpatialFloatSpec,
                        ) + fadeOut(animationSpec = fastEffectsSpec)
                    )
                } using SizeTransform(clip = false)
            },
            label = "nowPlayingArtworkTrack",
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    translationX = offsetX
                    scaleX = centerScale
                    scaleY = centerScale
                    rotationZ = centerTilt
                    alpha = centerAlpha
                },
        ) { animatedTrack ->
            TrackArtwork(
                palette = animatedTrack?.artworkPalette ?: palette,
                artworkModel = animatedTrack?.artworkModel,
                contentDescription = animatedTrack?.let { "${it.title} album art" },
                cornerRadius = artworkCorner,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ThreeLineLyricsPreview(
    lyrics: LyricsUiState,
    positionMsProvider: () -> Long,
    trackDurationMs: Long,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val positionMs = positionMsProvider()
    val activeIndex = remember(lyrics.lines, lyrics.isSynced, positionMs) {
        LyricsWordSync.activeLineIndex(
            lines = lyrics.lines,
            isSynced = lyrics.isSynced,
            positionMs = positionMs,
        )
    }
    val cardInteraction = remember { MutableInteractionSource() }
    val isPressed by cardInteraction.collectIsPressedAsState()
    val cardScale by animateFloatAsState(
        targetValue = if (isPressed) 0.985f else 1f,
        animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "lyricsPreviewScale",
    )
    val mutedColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.74f)
    val highlightedColor = MaterialTheme.colorScheme.primary
    val upcomingWordColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.68f)

    Surface(
        onClick = onClick,
        interactionSource = cardInteraction,
        shape = MaterialTheme.shapes.largeIncreased,
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.62f),
        modifier = modifier
            .graphicsLayer {
                scaleX = cardScale
                scaleY = cardScale
            }
            .semantics {
                role = Role.Button
                onClick(label = "Open full lyrics", action = null)
            },
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = SonoSpacing.lg, vertical = SonoSpacing.md),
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
                            modifier = Modifier
                                .fillMaxWidth()
                                .then(if (index == 0) Modifier.padding(end = 22.dp) else Modifier),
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
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(end = 22.dp),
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
            Icon(
                imageVector = Icons.Rounded.OpenInFull,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = SonoSpacing.sm, end = SonoSpacing.sm)
                    .size(16.dp),
            )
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
private fun CastStatusPill(
    isCasting: Boolean,
    isConnecting: Boolean,
    deviceName: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isActive = isCasting || isConnecting
    val resolvedName = deviceName ?: stringResource(R.string.sono_cd_cast)
    val label = when {
        isCasting -> stringResource(R.string.cast_pill_casting, resolvedName)
        isConnecting -> stringResource(R.string.cast_pill_connecting, resolvedName)
        else -> stringResource(R.string.sono_cd_cast)
    }
    val containerColor = if (isActive) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val contentColor = if (isActive) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = containerColor,
        contentColor = contentColor,
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = if (isActive) {
                    Icons.Rounded.CastConnected
                } else {
                    Icons.Rounded.Cast
                },
                contentDescription = null,
                modifier = Modifier.size(14.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMediumEmphasized,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
private fun NowPlayingTrackAndControls(
    track: UiTrack?,
    playback: PlaybackUiState,
    transitionDirection: TrackTransitionDirection,
    isScrubbing: Boolean,
    activeProgress: Float,
    positionMsProvider: () -> Long,
    durationMs: Long,
    compactVertical: Boolean,
    onScrubChange: (Float) -> Unit,
    onScrubFinished: () -> Unit,
    onSkipPrevious: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipNext: () -> Unit,
    onToggleShuffle: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onOpenQueue: () -> Unit,
    onOpenSleepTimer: () -> Unit,
    onCycleRepeat: () -> Unit,
    onArtistClick: (() -> Unit)? = null,
    onAlbumClick: (() -> Unit)? = null,
    castState: CastState = CastState(),
    onOpenCastClick: () -> Unit = {},
) {
    val prevInteractionSource = remember { MutableInteractionSource() }
    val playInteractionSource = remember { MutableInteractionSource() }
    val nextInteractionSource = remember { MutableInteractionSource() }
    val playRestingCorner by animateDpAsState(
        targetValue = if (playback.isPlaying) 24.dp else 36.dp,
        animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
        label = "playRestingCorner",
    )
    val metadataSpatialOffsetSpec = MaterialTheme.motionScheme.defaultSpatialSpec<IntOffset>()
    val metadataFastSpatialOffsetSpec = MaterialTheme.motionScheme.fastSpatialSpec<IntOffset>()
    val metadataEffectsSpec = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
    val metadataFastEffectsSpec = MaterialTheme.motionScheme.fastEffectsSpec<Float>()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = SonoSpacing.xs)
            .animateContentSize(animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec()),
    ) {
        AnimatedContent(
            targetState = track,
            contentKey = { it?.id },
            transitionSpec = {
                val dir = transitionDirection.sign
                if (dir == 0) {
                    fadeIn(metadataEffectsSpec) togetherWith fadeOut(metadataFastEffectsSpec)
                } else {
                    (
                        slideInHorizontally(animationSpec = metadataSpatialOffsetSpec) { width ->
                            (width * 0.14f * dir).roundToInt()
                        } + fadeIn(animationSpec = metadataEffectsSpec)
                    ) togetherWith (
                        slideOutHorizontally(animationSpec = metadataFastSpatialOffsetSpec) { width ->
                            (-width * 0.12f * dir).roundToInt()
                        } + fadeOut(animationSpec = metadataFastEffectsSpec)
                    )
                } using SizeTransform(clip = false)
            },
            label = "nowPlayingTrackMetadata",
            modifier = Modifier.fillMaxWidth(),
        ) { animatedTrack ->
            val goToAlbumLabel = stringResource(R.string.sono_cd_go_to_album)
            val goToArtistLabel = stringResource(R.string.sono_cd_go_to_artist)
            Column(modifier = Modifier.fillMaxWidth()) {
                val canOpenAlbum = animatedTrack != null && onAlbumClick != null
                Text(
                    text = animatedTrack?.title ?: "Nothing playing",
                    style = MaterialTheme.typography.headlineMediumEmphasized,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .then(
                            if (canOpenAlbum) {
                                Modifier.clickable(
                                    role = Role.Button,
                                    onClickLabel = goToAlbumLabel,
                                    onClick = onAlbumClick,
                                )
                            } else {
                                Modifier
                            },
                        )
                        .basicMarquee(),
                )
                Spacer(modifier = Modifier.height(SonoSpacing.xs))
                if (animatedTrack != null && onArtistClick != null) {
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
                            text = animatedTrack.artist,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        Spacer(modifier = Modifier.width(2.dp))
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                } else {
                    Text(
                        text = animatedTrack?.artist ?: "Select a song to start listening",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        val audioQuality = playback.audioQuality?.takeIf { it.hasDetails }
        val bitPerfectStatus = playback.bitPerfectStatus
        val showCastPill = castState.isCasting || castState.isConnecting
        val activeCastPill = if (showCastPill) {
            Triple(castState.isCasting, castState.isConnecting, castState.connectedDeviceName)
        } else {
            null
        }
        AnimatedContent(
            targetState = Triple(audioQuality, bitPerfectStatus, activeCastPill),
            transitionSpec = {
                fadeIn(metadataEffectsSpec) togetherWith fadeOut(metadataFastEffectsSpec)
            },
            label = "nowPlayingAudioQuality",
        ) { (quality, usbStatus, activeCast) ->
            if (quality != null || usbStatus !is BitPerfectAudioStatus.Inactive || activeCast != null) {
                FlowRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = if (compactVertical) SonoSpacing.xs else SonoSpacing.sm),
                    horizontalArrangement = Arrangement.spacedBy(SonoSpacing.xs),
                    verticalArrangement = Arrangement.spacedBy(SonoSpacing.xs),
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    if (activeCast != null) {
                        CastStatusPill(
                            isCasting = activeCast.first,
                            isConnecting = activeCast.second,
                            deviceName = activeCast.third,
                            onClick = onOpenCastClick,
                        )
                    }
                    if (quality != null) {
                        SoundQualityBadge(audioQuality = quality)
                    }
                    if (usbStatus !is BitPerfectAudioStatus.Inactive) {
                        BitPerfectBadge(status = usbStatus)
                    }
                }
            }
        }
    }

    Spacer(modifier = Modifier.height(if (compactVertical) SonoSpacing.xs else SonoSpacing.sm))

    PlaybackTimerAndSliderSection(
        hasTrack = track != null,
        isPlaying = playback.isPlaying,
        isScrubbing = isScrubbing,
        activeProgress = activeProgress,
        positionMsProvider = positionMsProvider,
        durationMs = durationMs,
        onScrubChange = onScrubChange,
        onScrubFinished = onScrubFinished,
    )

    Spacer(modifier = Modifier.height(if (compactVertical) SonoSpacing.sm else SonoSpacing.md))

    val skipWidth = if (compactVertical) 56.dp else 64.dp
    val skipHeight = if (compactVertical) 48.dp else 56.dp
    val playWidth = if (compactVertical) 72.dp else 88.dp
    val playHeight = if (compactVertical) 58.dp else 72.dp
    val skipShapes = IconButtonDefaults.shapes(
        shape = CircleShape,
        pressedShape = RoundedCornerShape(16.dp),
    )

    ButtonGroup(
        overflowIndicator = {},
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(SonoSpacing.md, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        customItem(
            buttonGroupContent = {
                FilledTonalIconButton(
                    onClick = onSkipPrevious,
                    enabled = track != null,
                    shapes = skipShapes,
                    interactionSource = prevInteractionSource,
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    ),
                    modifier = Modifier
                        .size(width = skipWidth, height = skipHeight)
                        .animateWidth(prevInteractionSource, compressionLimit = 8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SkipPrevious,
                        contentDescription = "Previous track",
                        modifier = Modifier.size(26.dp),
                    )
                }
            },
            menuContent = {},
        )

        customItem(
            buttonGroupContent = {
                FilledIconButton(
                    onClick = onTogglePlayPause,
                    enabled = track != null,
                    shapes = IconButtonDefaults.shapes(
                        shape = RoundedCornerShape(playRestingCorner),
                        pressedShape = RoundedCornerShape(16.dp),
                    ),
                    interactionSource = playInteractionSource,
                    colors = IconButtonDefaults.filledIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                    modifier = Modifier
                        .size(width = playWidth, height = playHeight)
                        .animateWidth(playInteractionSource, compressionLimit = 12.dp),
                ) {
                    val playPauseScaleSpec = MaterialTheme.motionScheme.fastSpatialSpec<Float>()
                    AnimatedContent(
                        targetState = playback.isPlaying,
                        transitionSpec = {
                            (
                                fadeIn(tween(150)) + scaleIn(
                                    initialScale = 0.8f,
                                    animationSpec = playPauseScaleSpec,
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
            },
            menuContent = {},
        )

        customItem(
            buttonGroupContent = {
                FilledTonalIconButton(
                    onClick = onSkipNext,
                    enabled = track != null,
                    shapes = skipShapes,
                    interactionSource = nextInteractionSource,
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    ),
                    modifier = Modifier
                        .size(width = skipWidth, height = skipHeight)
                        .animateWidth(nextInteractionSource, compressionLimit = 8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SkipNext,
                        contentDescription = "Next track",
                        modifier = Modifier.size(26.dp),
                    )
                }
            },
            menuContent = {},
        )
    }

    Spacer(modifier = Modifier.height(if (compactVertical) SonoSpacing.sm else SonoSpacing.md))

    val repeatLabel = when (playback.repeatMode) {
        1 -> "Repeat one"
        2 -> "Repeat all"
        else -> "Repeat off"
    }
    val utilityToggleShapes = IconButtonDefaults.toggleableShapes(
        shape = CircleShape,
        pressedShape = RoundedCornerShape(12.dp),
        checkedShape = RoundedCornerShape(14.dp),
    )
    val utilityButtonShapes = IconButtonDefaults.shapes(
        shape = CircleShape,
        pressedShape = RoundedCornerShape(12.dp),
    )
    val utilityToggleColors = IconButtonDefaults.filledTonalIconToggleButtonColors(
        containerColor = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        disabledContainerColor = Color.Transparent,
        checkedContainerColor = MaterialTheme.colorScheme.tertiaryContainer,
        checkedContentColor = MaterialTheme.colorScheme.onTertiaryContainer,
    )

    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center,
    ) {
        HorizontalFloatingToolbar(
            expanded = true,
            colors = FloatingToolbarDefaults.standardFloatingToolbarColors(
                toolbarContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            ),
            shape = CircleShape,
            expandedShadowElevation = 0.dp,
            contentPadding = PaddingValues(horizontal = SonoSpacing.xs + 2.dp, vertical = SonoSpacing.xs),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(SonoSpacing.xs),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ActionIconTooltip(label = if (playback.shuffleEnabled) "Shuffle on" else "Shuffle off") {
                    FilledTonalIconToggleButton(
                        checked = playback.shuffleEnabled,
                        onCheckedChange = { onToggleShuffle() },
                        enabled = track != null,
                        shapes = utilityToggleShapes,
                        colors = utilityToggleColors,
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

                val isCastActive = castState.isCasting || castState.isConnecting
                val castLabel = when {
                    castState.isCasting -> stringResource(
                        R.string.sono_cd_cast_connected,
                        castState.connectedDeviceName ?: stringResource(R.string.sono_cd_cast),
                    )
                    castState.isConnecting -> stringResource(
                        R.string.sono_cd_cast_connecting,
                        castState.connectedDeviceName ?: stringResource(R.string.sono_cd_cast),
                    )
                    else -> stringResource(R.string.sono_cd_cast)
                }
                ActionIconTooltip(label = castLabel) {
                    FilledTonalIconToggleButton(
                        checked = isCastActive,
                        onCheckedChange = { onOpenCastClick() },
                        shapes = utilityToggleShapes,
                        colors = utilityToggleColors,
                        modifier = Modifier.semantics {
                            stateDescription = castLabel
                        },
                    ) {
                        Icon(
                            imageVector = if (isCastActive) {
                                Icons.Rounded.CastConnected
                            } else {
                                Icons.Rounded.Cast
                            },
                            contentDescription = castLabel,
                        )
                    }
                }

                ActionIconTooltip(label = "Add to playlist") {
                    IconButton(
                        onClick = onAddToPlaylist,
                        enabled = track != null,
                        shapes = utilityButtonShapes,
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
                        shapes = utilityButtonShapes,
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

                ActionIconTooltip(
                    label = when {
                        playback.sleepTimer.stopAtEndOfTrack -> "Sleep timer: end of track"
                        playback.sleepTimer.isActive -> "Sleep timer: ${formatDuration(playback.sleepTimer.remainingMs)}"
                        else -> "Sleep timer"
                    },
                ) {
                    FilledTonalIconToggleButton(
                        checked = playback.sleepTimer.isActive,
                        onCheckedChange = { onOpenSleepTimer() },
                        shapes = utilityToggleShapes,
                        colors = utilityToggleColors,
                        modifier = Modifier
                            .size(48.dp)
                            .semantics {
                                stateDescription = if (playback.sleepTimer.isActive) {
                                    "Sleep timer active"
                                } else {
                                    "Sleep timer off"
                                }
                            },
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Bedtime,
                            contentDescription = "Sleep timer",
                        )
                    }
                }

                ActionIconTooltip(label = repeatLabel) {
                    val repeatActive = playback.repeatMode != 0
                    FilledTonalIconToggleButton(
                        checked = repeatActive,
                        onCheckedChange = { onCycleRepeat() },
                        enabled = track != null,
                        shapes = utilityToggleShapes,
                        colors = utilityToggleColors,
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

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun LyricsPanel(
    lyrics: LyricsUiState,
    positionMsProvider: () -> Long,
    trackDurationMs: Long,
    onSeekTo: (Long) -> Unit,
    onCollapseLyrics: () -> Unit = {},
    onFetchLyrics: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val positionMs = positionMsProvider()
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
        Box(modifier = Modifier.fillMaxSize()) {
            when {
            lyrics.isLoading -> {
                Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
                    LoadingIndicator(modifier = Modifier.size(44.dp))
                }
            }

            lyrics.lines.isEmpty() -> {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(SonoSpacing.xl),
                ) {
                    Text(
                        text = lyrics.statusMessage
                            ?: "No .lrc sidecar or embedded lyrics found for this song.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(modifier = Modifier.height(SonoSpacing.lg))
                    FilledTonalButton(
                        onClick = onFetchLyrics,
                        shapes = ButtonDefaults.shapes(),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CloudDownload,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(SonoSpacing.sm))
                        Text(
                            text = "Fetch lyrics",
                            style = MaterialTheme.typography.labelLargeEmphasized,
                        )
                    }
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
                                else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.68f)
                            }
                            val color by animateColorAsState(
                                targetValue = targetColor,
                                animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
                                label = "lyricLineColor",
                            )
                            val lineScale by animateFloatAsState(
                                targetValue = if (isActive) 1.04f else 1.0f,
                                animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
                                label = "lyricLineScale",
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
                                .padding(vertical = 2.dp, horizontal = SonoSpacing.xs)
                                .graphicsLayer {
                                    scaleX = lineScale
                                    scaleY = lineScale
                                    transformOrigin = TransformOrigin(0f, 0.5f)
                                }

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
                                    style = MaterialTheme.typography.titleLarge,
                                    modifier = rowModifier,
                                )
                            } else {
                                Text(
                                    text = line.text,
                                    style = MaterialTheme.typography.titleLarge,
                                    color = color,
                                    modifier = rowModifier,
                                )
                            }
                        }
                    }
                }
            }
            }
            IconButton(
                onClick = onCollapseLyrics,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(SonoSpacing.xs),
            ) {
                Icon(
                    imageVector = Icons.Rounded.CloseFullscreen,
                    contentDescription = "Show album art",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@Composable
private fun PlaybackTimerAndSliderSection(
    hasTrack: Boolean,
    isPlaying: Boolean,
    isScrubbing: Boolean,
    activeProgress: Float,
    positionMsProvider: () -> Long,
    durationMs: Long,
    onScrubChange: (Float) -> Unit,
    onScrubFinished: () -> Unit,
) {
    val displayedPositionMs = positionMsProvider()
    val sliderStateDescription = if (durationMs > 0L) {
        "${formatDuration(displayedPositionMs)} of ${formatDuration(durationMs)}"
    } else {
        "No track loaded"
    }
    MediaSquigglySlider(
        value = activeProgress,
        enabled = hasTrack && durationMs > 0L,
        isPlaying = isPlaying,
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
}

@Composable
private fun BitPerfectBadge(
    status: BitPerfectAudioStatus,
    modifier: Modifier = Modifier,
) {
    val (label, containerColor, contentColor) = when (status) {
        BitPerfectAudioStatus.Inactive -> return
        is BitPerfectAudioStatus.Active -> {
            val khz = if (status.sampleRateHz % 1000 == 0) {
                "${status.sampleRateHz / 1000} kHz"
            } else {
                "${status.sampleRateHz / 1000.0} kHz"
            }
            Triple(
                "Bit-Perfect · $khz/${status.bitDepth}-bit",
                MaterialTheme.colorScheme.primaryContainer,
                MaterialTheme.colorScheme.onPrimaryContainer,
            )
        }
        is BitPerfectAudioStatus.Fallback -> Triple(
            "USB Fallback · ${status.reason}",
            MaterialTheme.colorScheme.surfaceContainerHigh,
            MaterialTheme.colorScheme.onSurfaceVariant,
        )
        BitPerfectAudioStatus.UnsupportedAndroidVersion -> Triple(
            "USB Bit-Perfect requires Android 14+",
            MaterialTheme.colorScheme.surfaceContainerHigh,
            MaterialTheme.colorScheme.onSurfaceVariant,
        )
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
            Icon(
                imageVector = Icons.Rounded.Usb,
                contentDescription = null,
                modifier = Modifier.size(14.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun SleepTimerBottomSheet(
    sleepTimer: SleepTimerState,
    onSelectDuration: (Long) -> Unit,
    onSelectEndOfTrack: () -> Unit,
    onCancelTimer: () -> Unit,
    onDismiss: () -> Unit,
) {
    val presets = listOf(
        15 to 15 * 60_000L,
        30 to 30 * 60_000L,
        45 to 45 * 60_000L,
        60 to 60 * 60_000L,
    )
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = SonoSpacing.lg)
                .padding(bottom = SonoSpacing.xl),
            verticalArrangement = Arrangement.spacedBy(SonoSpacing.xs),
        ) {
            Text(
                text = "Sleep timer",
                style = MaterialTheme.typography.titleMediumEmphasized,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(horizontal = SonoSpacing.sm),
            )
            if (sleepTimer.isActive) {
                Text(
                    text = if (sleepTimer.stopAtEndOfTrack) {
                        "Stopping at end of current track"
                    } else {
                        "${formatDuration(sleepTimer.remainingMs)} remaining"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(horizontal = SonoSpacing.sm),
                )
            }
            Spacer(modifier = Modifier.height(SonoSpacing.xs))
            presets.forEach { (minutes, durationMs) ->
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.medium)
                        .clickable { onSelectDuration(durationMs) },
                ) {
                    ListItem(
                        headlineContent = { Text("$minutes minutes") },
                        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                    )
                }
            }
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.medium)
                    .clickable(onClick = onSelectEndOfTrack),
            ) {
                ListItem(
                    headlineContent = { Text("End of current track") },
                    colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                )
            }
            if (sleepTimer.isActive) {
                Spacer(modifier = Modifier.height(SonoSpacing.xs))
                TextButton(
                    onClick = onCancelTimer,
                    modifier = Modifier.align(Alignment.End),
                ) {
                    Text("Cancel timer")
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
            lyrics = SonoSampleData.sampleSyncedLyrics,
            onBackClick = {},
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
            lyrics = SonoSampleData.sampleSyncedLyrics,
            onBackClick = {},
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
            lyrics = LyricsUiState(trackId = 2L, lines = emptyList()),
            onBackClick = {},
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
            lyrics = SonoSampleData.sampleSyncedLyrics,
            onBackClick = {},
            onSeekTo = {},
            onTogglePlayPause = {},
            onSkipPrevious = {},
            onSkipNext = {},
        )
    }
}
