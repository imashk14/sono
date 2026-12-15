package dev.imashk.sono.core.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.outlined.PauseCircle
import androidx.compose.material.icons.outlined.PlayCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.PermanentDrawerSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.Morph
import dev.imashk.sono.core.ui.model.UiTrack
import dev.imashk.sono.core.ui.model.formatDuration
import dev.imashk.sono.core.ui.theme.SonoSpacing
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.hypot

enum class SonoTopLevelTab(
    val label: String,
    val icon: ImageVector,
) {
    Home("Home", Icons.Rounded.Home),
    Songs("Songs", Icons.Rounded.MusicNote),
    Playlists("Playlists", Icons.AutoMirrored.Rounded.PlaylistPlay),
}

/**
 * Shared pinned top search container used across Home, Songs, and Playlists so the search
 * pill stays anchored at the exact same coordinates and transitions tonally when content scrolls.
 */
@Composable
fun SonoPinnedSearchHeader(
    isScrolled: Boolean,
    horizontalPadding: Dp,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val containerColor by animateColorAsState(
        targetValue = if (isScrolled) {
            MaterialTheme.colorScheme.surfaceContainerLow
        } else {
            MaterialTheme.colorScheme.surface
        },
        animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
        label = "pinnedSearchHeaderContainer",
    )

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(containerColor),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .widthIn(max = SonoSpacing.maxContentWidth)
                .fillMaxWidth()
                .padding(
                    start = horizontalPadding,
                    end = horizontalPadding,
                    top = statusBarTop + SonoSpacing.md,
                    bottom = SonoSpacing.sm,
                ),
        ) {
            content()
        }
    }
}

@Composable
fun SonoSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "Search",
    focusRequester: FocusRequester? = null,
    isElevated: Boolean = false,
) {
    val focusManager = LocalFocusManager.current
    var isFocused by remember { mutableStateOf(false) }

    val pillContainerColor by animateColorAsState(
        targetValue = when {
            isFocused || isElevated -> MaterialTheme.colorScheme.surfaceContainerHighest
            else -> MaterialTheme.colorScheme.surfaceContainerHigh
        },
        animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
        label = "searchBarPillColor",
    )
    val leadingIconTint by animateColorAsState(
        targetValue = if (isFocused || query.isNotEmpty()) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
        label = "searchBarIconTint",
    )

    Surface(
        shape = CircleShape,
        color = pillContainerColor,
        modifier = modifier
            .fillMaxWidth()
            .height(56.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier.size(48.dp),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = null,
                    tint = leadingIconTint,
                )
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = if (query.isEmpty()) 16.dp else 0.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(
                        color = MaterialTheme.colorScheme.onSurface,
                    ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(
                        onSearch = { focusManager.clearFocus() },
                    ),
                    decorationBox = { innerTextField ->
                        Box(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            if (query.isEmpty()) {
                                Text(
                                    text = placeholder,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            innerTextField()
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(
                            if (focusRequester != null) {
                                Modifier.focusRequester(focusRequester)
                            } else {
                                Modifier
                            },
                        )
                        .onFocusChanged { isFocused = it.isFocused }
                        .semantics { contentDescription = placeholder },
                )
            }

            AnimatedVisibility(
                visible = query.isNotEmpty(),
                enter = fadeIn(MaterialTheme.motionScheme.fastEffectsSpec()) +
                    scaleIn(initialScale = 0.8f, animationSpec = MaterialTheme.motionScheme.fastSpatialSpec()),
                exit = fadeOut(MaterialTheme.motionScheme.fastEffectsSpec()) +
                    scaleOut(targetScale = 0.8f, animationSpec = MaterialTheme.motionScheme.fastSpatialSpec()),
            ) {
                IconButton(
                    onClick = { onQueryChange("") },
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Clear search",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
fun SonoSearchBarButton(
    query: String,
    onClick: () -> Unit,
    onClearClick: () -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "Search",
    isElevated: Boolean = false,
) {
    val pillContainerColor by animateColorAsState(
        targetValue = if (isElevated) {
            MaterialTheme.colorScheme.surfaceContainerHighest
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
        label = "searchBarButtonPillColor",
    )
    val leadingIconTint by animateColorAsState(
        targetValue = if (query.isNotEmpty()) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
        label = "searchBarButtonIconTint",
    )

    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = pillContainerColor,
        modifier = modifier
            .fillMaxWidth()
            .height(56.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier.size(48.dp),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = null,
                    tint = leadingIconTint,
                )
            }

            Text(
                text = query.ifEmpty { placeholder },
                style = MaterialTheme.typography.bodyLarge,
                color = if (query.isEmpty()) {
                    MaterialTheme.colorScheme.onSurfaceVariant
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .padding(end = if (query.isEmpty()) 16.dp else 0.dp),
            )

            AnimatedVisibility(
                visible = query.isNotEmpty(),
                enter = fadeIn(MaterialTheme.motionScheme.fastEffectsSpec()) +
                    scaleIn(initialScale = 0.8f, animationSpec = MaterialTheme.motionScheme.fastSpatialSpec()),
                exit = fadeOut(MaterialTheme.motionScheme.fastEffectsSpec()) +
                    scaleOut(targetScale = 0.8f, animationSpec = MaterialTheme.motionScheme.fastSpatialSpec()),
            ) {
                IconButton(
                    onClick = onClearClick,
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Clear search",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
fun TrackListRow(
    track: UiTrack,
    isCurrentTrack: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
    showMoreButton: Boolean = onLongClick != null,
    isPlaying: Boolean = false,
    containerShape: Shape = MaterialTheme.shapes.medium,
    containerColor: Color = Color.Transparent,
) {
    val resolvedContainerColor by animateColorAsState(
        targetValue = if (isCurrentTrack) {
            MaterialTheme.colorScheme.secondaryContainer
        } else {
            containerColor
        },
        animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
        label = "trackRowContainer",
    )
    val titleColor = if (isCurrentTrack) {
        MaterialTheme.colorScheme.onSecondaryContainer
    } else {
        MaterialTheme.colorScheme.onSurface
    }
    val secondaryColor = if (isCurrentTrack) {
        MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f)
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    val horizontalPadding = if (isCurrentTrack || containerColor != Color.Transparent) {
        SonoSpacing.md
    } else {
        SonoSpacing.xs
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 56.dp)
            .clip(containerShape)
            .background(resolvedContainerColor)
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick,
            )
            .padding(vertical = SonoSpacing.xs + 2.dp, horizontal = horizontalPadding),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TrackArtwork(
            palette = track.artworkPalette,
            artworkModel = track.artworkModel,
            contentDescription = "${track.title} artwork",
            cornerRadius = 12.dp,
            modifier = Modifier.size(50.dp),
        )
        Spacer(modifier = Modifier.width(SonoSpacing.md + 2.dp))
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
                color = titleColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = track.artist,
                style = MaterialTheme.typography.bodyMedium,
                color = secondaryColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (isCurrentTrack) {
            Spacer(modifier = Modifier.width(SonoSpacing.sm))
            NowPlayingEqualizerBadge(
                isPlaying = isPlaying,
                barColor = MaterialTheme.colorScheme.onSecondaryContainer,
            )
        }
        Spacer(modifier = Modifier.width(SonoSpacing.md))
        Text(
            text = formatDuration(track.durationMs),
            style = MaterialTheme.typography.bodySmall,
            color = secondaryColor,
        )
        if (showMoreButton && onLongClick != null) {
            IconButton(
                onClick = onLongClick,
                modifier = Modifier.size(48.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.MoreVert,
                    contentDescription = "Track options",
                    tint = secondaryColor,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SonoFloatingBottomBar(
    selectedTab: SonoTopLevelTab,
    isPlaying: Boolean,
    onTabSelected: (SonoTopLevelTab) -> Unit,
    onNowPlayingClick: () -> Unit,
    modifier: Modifier = Modifier,
    currentTrack: UiTrack? = null,
    onTogglePlayPause: () -> Unit = {},
    onSkipPrevious: () -> Unit = {},
    onSkipNext: () -> Unit = {},
) {
    val spatialSpec = MaterialTheme.motionScheme.fastSpatialSpec<Float>()
    val effectsSpec = MaterialTheme.motionScheme.fastEffectsSpec<Color>()

    Row(
        modifier = modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = SonoSpacing.lg, vertical = SonoSpacing.md),
        horizontalArrangement = Arrangement.spacedBy(SonoSpacing.sm + 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Floating pill navigation bar
        Surface(
            modifier = Modifier
                .weight(1f)
                .height(62.dp),
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            shadowElevation = 3.dp,
        ) {
            val tabs = SonoTopLevelTab.entries
            val selectionFractions = tabs.map { tab ->
                animateFloatAsState(
                    targetValue = if (tab == selectedTab) 1f else 0f,
                    animationSpec = spatialSpec,
                    label = "navPillSelection_${tab.name}",
                )
            }

            NavPillTabsLayout(
                selectionFractions = selectionFractions,
                itemSpacing = SonoSpacing.xs,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = SonoSpacing.xs + 2.dp, vertical = SonoSpacing.xs + 2.dp),
            ) {
                tabs.forEach { tab ->
                    val isSelected = tab == selectedTab
                    val containerColor by animateColorAsState(
                        targetValue = if (isSelected) {
                            MaterialTheme.colorScheme.secondaryContainer
                        } else {
                            Color.Transparent
                        },
                        animationSpec = effectsSpec,
                        label = "navPillContainer",
                    )
                    val contentColor by animateColorAsState(
                        targetValue = if (isSelected) {
                            MaterialTheme.colorScheme.onSecondaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        animationSpec = effectsSpec,
                        label = "navPillContent",
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxHeight()
                            .defaultMinSize(minHeight = 48.dp)
                            .clip(CircleShape)
                            .background(containerColor)
                            .semantics {
                                selected = isSelected
                            }
                            .clickable(
                                role = Role.Tab,
                                onClick = { onTabSelected(tab) },
                            )
                            .padding(horizontal = SonoSpacing.xs + 2.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = tab.icon,
                            contentDescription = null,
                            tint = contentColor,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(SonoSpacing.xs))
                        Text(
                            text = tab.label,
                            style = if (isSelected) {
                                MaterialTheme.typography.labelLargeEmphasized
                            } else {
                                MaterialTheme.typography.labelLarge
                            },
                            color = contentColor,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }

        // Adjacent expressive morphing Now Playing trigger
        NowPlayingOrbTrigger(
            currentTrack = currentTrack,
            isPlaying = isPlaying,
            onClick = onNowPlayingClick,
            onTogglePlayPause = onTogglePlayPause,
            onSkipPrevious = onSkipPrevious,
            onSkipNext = onSkipNext,
            modifier = Modifier.size(62.dp),
        )
    }
}

@Composable
private fun NavPillTabsLayout(
    selectionFractions: List<State<Float>>,
    itemSpacing: Dp,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Layout(
        content = content,
        modifier = modifier,
    ) { measurables, constraints ->
        if (measurables.isEmpty()) {
            return@Layout layout(constraints.minWidth, constraints.minHeight) {}
        }

        val count = measurables.size
        val spacingPx = itemSpacing.roundToPx()
        val totalSpacing = spacingPx * (count - 1)
        val height = if (constraints.hasBoundedHeight) {
            constraints.maxHeight
        } else {
            measurables.maxOf { it.maxIntrinsicHeight(Constraints.Infinity) }
                .coerceAtLeast(constraints.minHeight)
        }
        val preferredWidths = IntArray(count) { i ->
            measurables[i].maxIntrinsicWidth(height)
        }
        val totalWidth = if (constraints.hasBoundedWidth) {
            constraints.maxWidth
        } else {
            (preferredWidths.sum() + totalSpacing).coerceAtLeast(constraints.minWidth)
        }
        val availableWidth = (totalWidth - totalSpacing).coerceAtLeast(0)
        val fractions = FloatArray(count) { i ->
            selectionFractions.getOrNull(i)?.value ?: 0f
        }
        val tabWidths = distributeNavPillTabWidths(
            preferredWidths = preferredWidths,
            selectionFractions = fractions,
            availableWidth = availableWidth,
        )
        val placeables = measurables.mapIndexed { index, measurable ->
            measurable.measure(Constraints.fixed(width = tabWidths[index], height = height))
        }

        layout(width = totalWidth, height = height) {
            var x = 0
            placeables.forEach { placeable ->
                placeable.placeRelative(x = x, y = 0)
                x += placeable.width + spacingPx
            }
        }
    }
}

internal fun distributeNavPillTabWidths(
    preferredWidths: IntArray,
    selectionFractions: FloatArray,
    availableWidth: Int,
): IntArray {
    if (preferredWidths.isEmpty()) return IntArray(0)

    val count = preferredWidths.size
    val clampedAvailable = availableWidth.coerceAtLeast(0)
    val sanitizedPreferred = IntArray(count) { preferredWidths[it].coerceAtLeast(0) }
    val totalPreferred = sanitizedPreferred.sum()

    if (totalPreferred == 0) {
        val base = clampedAvailable / count
        val remainder = clampedAvailable % count
        return IntArray(count) { i -> base + if (i < remainder) 1 else 0 }
    }

    if (clampedAvailable >= totalPreferred) {
        val surplus = clampedAvailable - totalPreferred
        val weights = FloatArray(count) { i ->
            1f + 0.45f * selectionFractions.getOrElse(i) { 0f }.coerceIn(0f, 1f)
        }
        val totalWeight = weights.sum().coerceAtLeast(0.001f)
        val extras = IntArray(count) { i ->
            (surplus * (weights[i] / totalWeight)).toInt()
        }
        var remainder = surplus - extras.sum()
        val order = (0 until count).sortedByDescending { weights[it] }
        var idx = 0
        while (remainder > 0) {
            extras[order[idx % count]] += 1
            remainder -= 1
            idx += 1
        }
        return IntArray(count) { i -> sanitizedPreferred[i] + extras[i] }
    }

    val result = IntArray(count) { i ->
        ((clampedAvailable.toLong() * sanitizedPreferred[i]) / totalPreferred).toInt()
    }
    var remainder = clampedAvailable - result.sum()
    val order = (0 until count).sortedByDescending { sanitizedPreferred[it] }
    var idx = 0
    while (remainder > 0) {
        result[order[idx % count]] += 1
        remainder -= 1
        idx += 1
    }
    return result
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SonoNavigationRail(
    selectedTab: SonoTopLevelTab,
    isPlaying: Boolean,
    onTabSelected: (SonoTopLevelTab) -> Unit,
    onNowPlayingClick: () -> Unit,
    modifier: Modifier = Modifier,
    currentTrack: UiTrack? = null,
    onTogglePlayPause: () -> Unit = {},
) {
    NavigationRail(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        header = {
            Spacer(modifier = Modifier.height(SonoSpacing.sm))
            NowPlayingOrbTrigger(
                currentTrack = currentTrack,
                isPlaying = isPlaying,
                onClick = onNowPlayingClick,
                onTogglePlayPause = onTogglePlayPause,
                modifier = Modifier.size(56.dp),
            )
        },
    ) {
        Spacer(modifier = Modifier.height(SonoSpacing.lg))
        SonoTopLevelTab.entries.forEach { tab ->
            NavigationRailItem(
                selected = tab == selectedTab,
                onClick = { onTabSelected(tab) },
                icon = {
                    Icon(
                        imageVector = tab.icon,
                        contentDescription = tab.label,
                    )
                },
                label = {
                    Text(
                        text = tab.label,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun NowPlayingOrbTrigger(
    currentTrack: UiTrack?,
    isPlaying: Boolean,
    onClick: () -> Unit,
    onTogglePlayPause: () -> Unit = {},
    onSkipPrevious: () -> Unit = {},
    onSkipNext: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val morph = remember {
        Morph(start = MaterialShapes.Square, end = MaterialShapes.Cookie9Sided)
    }
    val morphProgress by animateFloatAsState(
        targetValue = if (isPlaying) 1f else 0f,
        animationSpec = MaterialTheme.motionScheme.defaultSpatialSpec(),
        label = "nowPlayingTriggerMorph",
    )
    val maskRotation = if (isPlaying) {
        val transition = rememberInfiniteTransition(label = "nowPlayingTriggerRotate")
        val animatedRotation by transition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 18_000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "nowPlayingTriggerAngle",
        )
        animatedRotation
    } else {
        0f
    }

    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val coroutineScope = rememberCoroutineScope()
    val dragOffsetX = remember { Animatable(0f) }
    val pressScale = remember { Animatable(1f) }
    val holdProgress = remember { Animatable(0f) }
    val snapBackSpec = MaterialTheme.motionScheme.fastSpatialSpec<Float>()
    val snapBackSpecState = rememberUpdatedState(snapBackSpec)
    val hasTrackState = rememberUpdatedState(currentTrack != null)
    val onClickState = rememberUpdatedState(onClick)
    val onTogglePlayPauseState = rememberUpdatedState(onTogglePlayPause)
    val onSkipPreviousState = rememberUpdatedState(onSkipPrevious)
    val onSkipNextState = rememberUpdatedState(onSkipNext)
    val maxDragPx = with(density) { 18.dp.toPx() }
    val distanceThresholdPx = with(density) { 11.dp.toPx() }
    val minFlingDragPx = with(density) { 4.dp.toPx() }
    val flingVelocityThresholdPx = with(density) { 260.dp.toPx() }
    val holdRingColor = MaterialTheme.colorScheme.primary

    Box(
        modifier = modifier
            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            .graphicsLayer {
                translationX = dragOffsetX.value
                scaleX = pressScale.value
                scaleY = pressScale.value
            }
            .pointerInput(Unit) {
                val velocityTracker = VelocityTracker()
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val horizontalSlopPx = viewConfiguration.touchSlop * 0.5f
                    var totalDx = 0f
                    var totalDy = 0f
                    var totalDistance = 0f
                    var isDragging = false
                    var longPressTriggered = false
                    var runningOffset = dragOffsetX.value

                    val holdJob: Job? = if (hasTrackState.value) {
                        coroutineScope.launch {
                            delay(100)
                            val scaleJob = launch {
                                pressScale.animateTo(0.86f, animationSpec = tween(320))
                            }
                            holdProgress.animateTo(
                                targetValue = 1f,
                                animationSpec = tween(durationMillis = 320, easing = LinearEasing),
                            )
                            scaleJob.cancel()
                            longPressTriggered = true
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onTogglePlayPauseState.value.invoke()
                            holdProgress.snapTo(0f)
                            pressScale.animateTo(1f, animationSpec = snapBackSpecState.value)
                        }
                    } else {
                        null
                    }

                    var pointerUp = false
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (change.changedToUpIgnoreConsumed()) {
                            if (isDragging || longPressTriggered) {
                                change.consume()
                            }
                            pointerUp = true
                            break
                        }

                        val delta = change.positionChange()
                        if (!isDragging && !longPressTriggered) {
                            totalDx += delta.x
                            totalDy += delta.y
                            totalDistance = hypot(totalDx, totalDy)
                            if (
                                hasTrackState.value &&
                                abs(totalDx) >= horizontalSlopPx &&
                                abs(totalDx) >= abs(totalDy) * 0.75f
                            ) {
                                isDragging = true
                                holdJob?.cancel()
                                velocityTracker.resetTracking()
                                change.consume()
                                velocityTracker.addPosition(change.uptimeMillis, change.position)
                                runningOffset = (runningOffset + totalDx).coerceIn(-maxDragPx, maxDragPx)
                                coroutineScope.launch {
                                    holdProgress.snapTo(0f)
                                    pressScale.snapTo(1f)
                                    dragOffsetX.snapTo(runningOffset)
                                }
                            } else if (totalDistance > viewConfiguration.touchSlop) {
                                holdJob?.cancel()
                                coroutineScope.launch {
                                    holdProgress.snapTo(0f)
                                    pressScale.animateTo(1f, animationSpec = snapBackSpecState.value)
                                }
                            }
                        } else if (isDragging) {
                            change.consume()
                            velocityTracker.addPosition(change.uptimeMillis, change.position)
                            runningOffset = (runningOffset + delta.x).coerceIn(-maxDragPx, maxDragPx)
                            coroutineScope.launch {
                                dragOffsetX.snapTo(runningOffset)
                            }
                        }
                    }

                    holdJob?.cancel()
                    coroutineScope.launch {
                        holdProgress.snapTo(0f)
                        if (pressScale.value != 1f) {
                            pressScale.animateTo(1f, animationSpec = snapBackSpecState.value)
                        }
                    }

                    if (isDragging) {
                        if (hasTrackState.value) {
                            val velocityX = velocityTracker.calculateVelocity().x
                            when {
                                runningOffset <= -distanceThresholdPx ||
                                    (runningOffset <= -minFlingDragPx && velocityX <= -flingVelocityThresholdPx) -> {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSkipNextState.value.invoke()
                                }

                                runningOffset >= distanceThresholdPx ||
                                    (runningOffset >= minFlingDragPx && velocityX >= flingVelocityThresholdPx) -> {
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSkipPreviousState.value.invoke()
                                }
                            }
                        }
                        coroutineScope.launch {
                            dragOffsetX.animateTo(0f, animationSpec = snapBackSpecState.value)
                        }
                    } else if (pointerUp && !longPressTriggered && totalDistance <= viewConfiguration.touchSlop) {
                        onClickState.value.invoke()
                    }
                }
            }
            .semantics {
                role = Role.Button
                contentDescription = if (currentTrack != null) {
                    "Open Now Playing. Hold to ${if (isPlaying) "pause" else "play"}"
                } else {
                    "Open Now Playing"
                }
                onClick(label = "Open Now Playing") {
                    onClickState.value.invoke()
                    true
                }
                if (currentTrack != null) {
                    onLongClick(label = if (isPlaying) "Pause" else "Play") {
                        onTogglePlayPauseState.value.invoke()
                        true
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    shape = MorphingPolygonShape(
                        morph = morph,
                        progress = morphProgress,
                        rotationDegrees = maskRotation,
                    )
                    clip = true
                    shadowElevation = 3.dp.toPx()
                }
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            if (currentTrack != null) {
                TrackArtwork(
                    palette = currentTrack.artworkPalette,
                    artworkModel = currentTrack.artworkModel,
                    contentDescription = null,
                    cornerRadius = 0.dp,
                    retainPreviousArtwork = true,
                    modifier = Modifier.fillMaxSize(),
                )
                AnimatedVisibility(
                    visible = !isPlaying,
                    enter = fadeIn(animationSpec = MaterialTheme.motionScheme.fastEffectsSpec()),
                    exit = fadeOut(animationSpec = MaterialTheme.motionScheme.fastEffectsSpec()),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.Black.copy(alpha = 0.28f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.92f),
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(28.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Pause,
                                    contentDescription = "Paused",
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                    }
                }
            } else {
                Icon(
                    imageVector = if (isPlaying) {
                        Icons.Outlined.PauseCircle
                    } else {
                        Icons.Outlined.PlayCircle
                    },
                    contentDescription = "Now playing",
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(26.dp),
                )
            }
        }

        AnimatedVisibility(
            visible = currentTrack != null && isPlaying,
            enter = fadeIn(animationSpec = MaterialTheme.motionScheme.fastEffectsSpec()) +
                scaleIn(animationSpec = MaterialTheme.motionScheme.fastSpatialSpec()),
            exit = fadeOut(animationSpec = MaterialTheme.motionScheme.fastEffectsSpec()) +
                scaleOut(animationSpec = MaterialTheme.motionScheme.fastSpatialSpec()),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .offset(x = 2.dp, y = 2.dp),
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.surface),
                shadowElevation = 2.dp,
                modifier = Modifier.size(22.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    NowPlayingEqualizerBadge(
                        isPlaying = true,
                        barColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(11.dp),
                    )
                }
            }
        }

        if (holdProgress.value > 0.01f) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val strokeWidth = 3.dp.toPx()
                drawArc(
                    color = holdRingColor,
                    startAngle = -90f,
                    sweepAngle = 360f * holdProgress.value,
                    useCenter = false,
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
                )
            }
        }
    }
}

@Composable
fun SonoNavigationDrawerContent(
    selectedTab: SonoTopLevelTab,
    isPlaying: Boolean,
    onTabSelected: (SonoTopLevelTab) -> Unit,
    onNowPlayingClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    PermanentDrawerSheet(
        modifier = modifier.width(260.dp),
        drawerContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Spacer(modifier = Modifier.height(SonoSpacing.xl))
        Text(
            text = "Sono",
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = SonoSpacing.xl, vertical = SonoSpacing.sm),
        )
        Spacer(modifier = Modifier.height(SonoSpacing.sm))
        SonoTopLevelTab.entries.forEach { tab ->
            NavigationDrawerItem(
                label = {
                    Text(
                        text = tab.label,
                        style = MaterialTheme.typography.labelLarge,
                    )
                },
                icon = {
                    Icon(
                        imageVector = tab.icon,
                        contentDescription = null,
                    )
                },
                selected = tab == selectedTab,
                onClick = { onTabSelected(tab) },
                modifier = Modifier.padding(horizontal = SonoSpacing.md, vertical = 2.dp),
            )
        }
        Spacer(modifier = Modifier.height(SonoSpacing.lg))
        NavigationDrawerItem(
            label = {
                Text(
                    text = if (isPlaying) "Now Playing (Playing)" else "Now Playing",
                    style = MaterialTheme.typography.labelLarge,
                )
            },
            icon = {
                Icon(
                    imageVector = if (isPlaying) {
                        Icons.Outlined.PauseCircle
                    } else {
                        Icons.Outlined.PlayCircle
                    },
                    contentDescription = null,
                )
            },
            selected = false,
            onClick = onNowPlayingClick,
            modifier = Modifier.padding(horizontal = SonoSpacing.md),
        )
    }
}
