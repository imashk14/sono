package dev.imashk.sono.core.ui.components

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconToggleButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import dev.imashk.sono.core.ui.model.UiTrack
import dev.imashk.sono.core.ui.theme.SonoMotion
import dev.imashk.sono.core.ui.theme.SonoSpacing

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
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val density = LocalDensity.current
    val itemHeightPx = with(density) { 64.dp.toPx() }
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
                Column {
                    Text(
                        text = "Playing queue",
                        style = MaterialTheme.typography.titleLargeEmphasized,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.semantics { heading() },
                    )
                    Text(
                        text = if (queueTracks.size == 1) "1 song" else "${queueTracks.size} songs",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(SonoSpacing.xs),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FilledTonalIconToggleButton(
                        checked = shuffleEnabled,
                        onCheckedChange = { onToggleShuffle() },
                        shapes = toggleShapes,
                        colors = toggleColors,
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

            if (queueTracks.isEmpty()) {
                Text(
                    text = "Queue is empty.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = SonoSpacing.xl),
                )
            } else {
                val itemKeys = remember(queueTracks) {
                    val counts = HashMap<Long, Int>(queueTracks.size)
                    queueTracks.map { track ->
                        val occurrence = counts.getOrDefault(track.id, 0)
                        counts[track.id] = occurrence + 1
                        "${track.id}#$occurrence"
                    }
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp),
                ) {
                    itemsIndexed(
                        items = queueTracks,
                        key = { index, _ -> itemKeys[index] },
                    ) { index, track ->
                        val itemKey = itemKeys[index]
                        val isCurrent = index == currentIndex
                        val latestIndex by rememberUpdatedState(index)
                        val latestCount by rememberUpdatedState(queueTracks.size)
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
                            if (index > 0) {
                                add(
                                    CustomAccessibilityAction("Move up") {
                                        onMoveItem(index, index - 1)
                                        true
                                    },
                                )
                            }
                            if (index < queueTracks.lastIndex) {
                                add(
                                    CustomAccessibilityAction("Move down") {
                                        onMoveItem(index, index + 1)
                                        true
                                    },
                                )
                            }
                        }

                        val rowShape = segmentedListItemShape(
                            index = index,
                            count = queueTracks.size,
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
                                .clickable { onJumpToIndex(index) },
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
                                        .pointerInput(itemKey, itemHeightPx) {
                                            detectVerticalDragGestures(
                                                onDragStart = { isDragging = true },
                                                onDragEnd = { isDragging = false },
                                                onDragCancel = { isDragging = false },
                                                onVerticalDrag = { change, dragAmount ->
                                                    change.consume()
                                                    dragOffsetY += dragAmount
                                                    val current = latestIndex
                                                    if (dragOffsetY > itemHeightPx * 0.7f && current < latestCount - 1) {
                                                        onMoveItem(current, current + 1)
                                                        dragOffsetY -= itemHeightPx
                                                    } else if (dragOffsetY < -itemHeightPx * 0.7f && current > 0) {
                                                        onMoveItem(current, current - 1)
                                                        dragOffsetY += itemHeightPx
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
                                    onClick = { onRemoveItem(index) },
                                    enabled = queueTracks.size > 1,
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
                        if (index < queueTracks.lastIndex) {
                            Spacer(modifier = Modifier.height(2.dp))
                        }
                    }
                }
            }
        }
    }
}
