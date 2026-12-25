package dev.imashk.sono.core.ui.components

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilledTonalIconToggleButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import dev.imashk.sono.core.ui.model.UiTrack
import dev.imashk.sono.core.ui.screens.PlaylistNameDialog
import dev.imashk.sono.core.ui.theme.SonoMotion
import dev.imashk.sono.core.ui.theme.SonoSpacing
import kotlinx.coroutines.launch

private data class PendingQueueRemoval(
    val index: Int,
    val track: UiTrack,
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun QueueBottomSheet(
    queueTracks: List<UiTrack>,
    currentIndex: Int,
    shuffleEnabled: Boolean,
    repeatMode: Int,
    onDismiss: () -> Unit,
    onJumpToIndex: (Int) -> Unit,
    onMoveItem: (Int, Int) -> Unit,
    onRemoveItem: (Int) -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onClearQueue: () -> Unit = {},
    onSaveQueueAsPlaylist: (String) -> Unit = {},
    onTrackLongClick: ((Long) -> Unit)? = null,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
) {
    val sheetState = rememberBottomSheetState(
        initialValue = SheetValue.Hidden,
        enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
    )
    val coroutineScope = rememberCoroutineScope()
    val density = LocalDensity.current
    val defaultItemHeightPx = with(density) { 64.dp.toPx() }
    val itemSpacingPx = with(density) { 2.dp.toPx() }

    var showSaveDialog by remember { mutableStateOf(false) }
    var showClearConfirmDialog by remember { mutableStateOf(false) }
    var pendingRemoval by remember { mutableStateOf<PendingQueueRemoval?>(null) }

    val latestOnRemoveItem by rememberUpdatedState(onRemoveItem)
    DisposableEffect(Unit) {
        onDispose {
            pendingRemoval?.let { pending ->
                latestOnRemoveItem(pending.index)
                pendingRemoval = null
            }
        }
    }

    val visibleEntries = remember(queueTracks, pendingRemoval) {
        val hiddenIdx = pendingRemoval?.index
        queueTracks.mapIndexedNotNull { idx, track ->
            if (idx == hiddenIdx) null else idx to track
        }
    }

    val toggleShapes = IconButtonDefaults.toggleableShapes(
        shape = CircleShape,
        pressedShape = RoundedCornerShape(12.dp),
        checkedShape = RoundedCornerShape(14.dp),
    )
    val toggleColors = IconButtonDefaults.filledTonalIconToggleButtonColors(
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        checkedContainerColor = MaterialTheme.colorScheme.tertiaryContainer,
        checkedContentColor = MaterialTheme.colorScheme.onTertiaryContainer,
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = SonoSpacing.lg + 4.dp)
                    .padding(bottom = SonoSpacing.xl),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Playing queue",
                            style = MaterialTheme.typography.titleLargeEmphasized,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.semantics { heading() },
                        )
                        val count = visibleEntries.size
                        Text(
                            text = if (count == 1) "1 song" else "$count songs",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(SonoSpacing.xs),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        FilledTonalIconButton(
                            onClick = { showSaveDialog = true },
                            enabled = visibleEntries.isNotEmpty(),
                            shapes = IconButtonDefaults.shapes(
                                shape = CircleShape,
                                pressedShape = RoundedCornerShape(12.dp),
                            ),
                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            ),
                            modifier = Modifier.size(48.dp),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.PlaylistAdd,
                                contentDescription = "Save queue as .m3u playlist",
                            )
                        }
                        FilledTonalIconButton(
                            onClick = { showClearConfirmDialog = true },
                            enabled = visibleEntries.isNotEmpty(),
                            shapes = IconButtonDefaults.shapes(
                                shape = CircleShape,
                                pressedShape = RoundedCornerShape(12.dp),
                            ),
                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            ),
                            modifier = Modifier.size(48.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteSweep,
                                contentDescription = "Clear queue",
                            )
                        }
                        FilledTonalIconToggleButton(
                            checked = shuffleEnabled,
                            onCheckedChange = { onToggleShuffle() },
                            shapes = toggleShapes,
                            colors = toggleColors,
                            modifier = Modifier
                                .size(48.dp)
                                .semantics {
                                    stateDescription = if (shuffleEnabled) "Shuffle on" else "Shuffle off"
                                },
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Shuffle,
                                contentDescription = "Toggle shuffle",
                            )
                        }
                        FilledTonalIconToggleButton(
                            checked = repeatMode != 0,
                            onCheckedChange = { onCycleRepeat() },
                            shapes = toggleShapes,
                            colors = toggleColors,
                            modifier = Modifier
                                .size(48.dp)
                                .semantics {
                                    stateDescription = when (repeatMode) {
                                        1 -> "Repeat one"
                                        2 -> "Repeat all"
                                        else -> "Repeat off"
                                    }
                                },
                        ) {
                            Icon(
                                imageVector = if (repeatMode == 1) {
                                    Icons.Rounded.RepeatOne
                                } else {
                                    Icons.Rounded.Repeat
                                },
                                contentDescription = "Cycle repeat mode",
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(SonoSpacing.md))

                if (visibleEntries.isEmpty()) {
                    Text(
                        text = "Queue is empty.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = SonoSpacing.xl),
                    )
                } else {
                    val initialScrollIndex = remember(visibleEntries, currentIndex) {
                        visibleEntries.indexOfFirst { (origIdx, _) -> origIdx == currentIndex }
                            .coerceIn(0, (visibleEntries.size - 1).coerceAtLeast(0))
                    }
                    val listState = rememberLazyListState(
                        initialFirstVisibleItemIndex = initialScrollIndex,
                    )
                    LaunchedEffect(Unit) {
                        if (initialScrollIndex in visibleEntries.indices) {
                            listState.scrollToItem(initialScrollIndex)
                        }
                    }

                    val itemKeys = remember(visibleEntries) {
                        val counts = HashMap<Long, Int>(visibleEntries.size)
                        visibleEntries.map { (_, track) ->
                            val occurrence = counts.getOrDefault(track.id, 0)
                            counts[track.id] = occurrence + 1
                            "${track.id}#$occurrence"
                        }
                    }

                    LazyColumn(
                        state = listState,
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 420.dp),
                    ) {
                        itemsIndexed(
                            items = visibleEntries,
                            key = { visibleIdx, _ -> itemKeys[visibleIdx] },
                        ) { visibleIdx, (originalIndex, track) ->
                            val isCurrent = originalIndex == currentIndex
                            val latestOriginalIndex by rememberUpdatedState(originalIndex)
                            val latestTotalCount by rememberUpdatedState(queueTracks.size)
                            val latestOnMoveItem by rememberUpdatedState(onMoveItem)
                            var measuredItemHeightPx by remember { mutableFloatStateOf(defaultItemHeightPx) }
                            val latestItemStepPx by rememberUpdatedState(
                                (measuredItemHeightPx + itemSpacingPx).coerceAtLeast(1f),
                            )
                            var isDragging by remember { mutableStateOf(false) }
                            var dragOffsetY by remember { mutableFloatStateOf(0f) }
                            val dragScale by animateFloatAsState(
                                targetValue = if (isDragging) 1.02f else 1f,
                                animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
                                label = "queueDragScale",
                            )
                            val dragShadow by animateDpAsState(
                                targetValue = if (isDragging) 6.dp else 0.dp,
                                animationSpec = MaterialTheme.motionScheme.fastEffectsSpec(),
                                label = "queueDragShadow",
                            )

                            LaunchedEffect(isDragging) {
                                if (!isDragging && dragOffsetY != 0f) {
                                    animate(
                                        initialValue = dragOffsetY,
                                        targetValue = 0f,
                                        animationSpec = SonoMotion.spatialFast(),
                                    ) { value, _ ->
                                        dragOffsetY = value
                                    }
                                }
                            }

                            val reorderActions = buildList {
                                if (originalIndex > 0) {
                                    add(
                                        CustomAccessibilityAction("Move up") {
                                            onMoveItem(originalIndex, originalIndex - 1)
                                            true
                                        },
                                    )
                                }
                                if (originalIndex < queueTracks.lastIndex) {
                                    add(
                                        CustomAccessibilityAction("Move down") {
                                            onMoveItem(originalIndex, originalIndex + 1)
                                            true
                                        },
                                    )
                                }
                            }

                            val rowShape = segmentedListItemShape(
                                index = visibleIdx,
                                count = visibleEntries.size,
                            )
                            Surface(
                                shape = rowShape,
                                color = if (isCurrent) {
                                    MaterialTheme.colorScheme.secondaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerLow
                                },
                                shadowElevation = dragShadow,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 56.dp)
                                    .onSizeChanged { size ->
                                        if (size.height > 0) {
                                            measuredItemHeightPx = size.height.toFloat()
                                        }
                                    }
                                    .animateItem(placementSpec = SonoMotion.spatialFast())
                                    .zIndex(if (isDragging || dragOffsetY != 0f) 1f else 0f)
                                    .graphicsLayer {
                                        translationY = dragOffsetY
                                        scaleX = dragScale
                                        scaleY = dragScale
                                    }
                                    .clip(rowShape)
                                    .semantics {
                                        if (reorderActions.isNotEmpty()) {
                                            customActions = reorderActions
                                        }
                                    }
                                    .combinedClickable(
                                        onClick = { onJumpToIndex(originalIndex) },
                                        onLongClick = onTrackLongClick?.let { callback ->
                                            { callback(track.id) }
                                        },
                                    ),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = SonoSpacing.xs, horizontal = SonoSpacing.xs),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(48.dp)
                                            .pointerInput(Unit) {
                                                detectVerticalDragGestures(
                                                    onDragStart = { isDragging = true },
                                                    onDragEnd = { isDragging = false },
                                                    onDragCancel = { isDragging = false },
                                                    onVerticalDrag = { change, dragAmount ->
                                                        change.consume()
                                                        dragOffsetY += dragAmount
                                                        val current = latestOriginalIndex
                                                        val step = latestItemStepPx
                                                        if (dragOffsetY > step * 0.7f && current < latestTotalCount - 1) {
                                                            latestOnMoveItem(current, current + 1)
                                                            dragOffsetY -= step
                                                        } else if (dragOffsetY < -step * 0.7f && current > 0) {
                                                            latestOnMoveItem(current, current - 1)
                                                            dragOffsetY += step
                                                        }
                                                    },
                                                )
                                            },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.DragHandle,
                                            contentDescription = "Drag to reorder",
                                            tint = if (isCurrent) {
                                                MaterialTheme.colorScheme.onSecondaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                            modifier = Modifier.size(20.dp),
                                        )
                                    }

                                    TrackArtwork(
                                        palette = track.artworkPalette,
                                        artworkModel = track.artworkModel,
                                        contentDescription = "${track.title} artwork",
                                        cornerRadius = 10.dp,
                                        modifier = Modifier.size(44.dp),
                                    )
                                    Spacer(modifier = Modifier.width(SonoSpacing.md))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = track.title,
                                            style = if (isCurrent) {
                                                MaterialTheme.typography.titleSmallEmphasized
                                            } else {
                                                MaterialTheme.typography.titleSmall
                                            },
                                            color = if (isCurrent) {
                                                MaterialTheme.colorScheme.onSecondaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.onSurface
                                            },
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = track.artist,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (isCurrent) {
                                                MaterialTheme.colorScheme.onSecondaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }

                                    IconButton(
                                        onClick = {
                                            pendingRemoval?.let { prev ->
                                                onRemoveItem(prev.index)
                                            }
                                            val removal = PendingQueueRemoval(originalIndex, track)
                                            pendingRemoval = removal
                                            coroutineScope.launch {
                                                val result = snackbarHostState.showSnackbar(
                                                    message = "Removed \"${track.title}\" from queue",
                                                    actionLabel = "Undo",
                                                    duration = SnackbarDuration.Short,
                                                )
                                                if (pendingRemoval == removal) {
                                                    pendingRemoval = null
                                                    if (result != SnackbarResult.ActionPerformed) {
                                                        onRemoveItem(removal.index)
                                                    }
                                                }
                                            }
                                        },
                                        enabled = visibleEntries.size > 1,
                                        modifier = Modifier.size(48.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = "Remove from queue",
                                            tint = if (isCurrent) {
                                                MaterialTheme.colorScheme.onSecondaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = SonoSpacing.lg, vertical = SonoSpacing.md),
            )
        }
    }

    if (showSaveDialog) {
        PlaylistNameDialog(
            title = "Save queue as .m3u",
            confirmLabel = "Save",
            initialValue = "Queue",
            onDismiss = { showSaveDialog = false },
            onConfirm = { name ->
                showSaveDialog = false
                onSaveQueueAsPlaylist(name)
            },
        )
    }

    if (showClearConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showClearConfirmDialog = false },
            title = { Text("Clear playing queue?") },
            text = { Text("Playback will stop and all queued tracks will be removed.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearConfirmDialog = false
                        pendingRemoval = null
                        onClearQueue()
                        onDismiss()
                    },
                ) {
                    Text("Clear", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirmDialog = false }) {
                    Text("Cancel")
                }
            },
        )
    }
}
