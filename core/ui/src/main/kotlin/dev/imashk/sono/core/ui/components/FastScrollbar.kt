package dev.imashk.sono.core.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import dev.imashk.sono.core.ui.theme.SonoMotion
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
fun FastScrollbar(
    listState: LazyListState,
    itemCount: Int,
    headerItemCount: Int,
    labelForIndex: (Int) -> String,
    modifier: Modifier = Modifier,
) {
    if (itemCount < 15) return
    val canScroll by remember(listState) {
        derivedStateOf { listState.canScrollForward || listState.canScrollBackward }
    }
    if (!canScroll && !listState.isScrollInProgress) return

    val scope = rememberCoroutineScope()
    val density = LocalDensity.current

    var isDragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }

    val activeFraction by remember(listState, itemCount, headerItemCount) {
        derivedStateOf {
            if (isDragging) {
                dragFraction
            } else if (!listState.canScrollForward && listState.canScrollBackward) {
                1f
            } else {
                val visible = (listState.firstVisibleItemIndex - headerItemCount).coerceAtLeast(0)
                val visibleCount = listState.layoutInfo.visibleItemsInfo.size.coerceAtLeast(1)
                val maxScrollIndex = (itemCount - visibleCount).coerceAtLeast(1)
                (visible.toFloat() / maxScrollIndex.toFloat()).coerceIn(0f, 1f)
            }
        }
    }

    val currentIndex = ((activeFraction * (itemCount - 1)).roundToInt())
        .coerceIn(0, (itemCount - 1).coerceAtLeast(0))
    val currentLabel = labelForIndex(currentIndex)

    BoxWithConstraints(
        modifier = modifier
            .fillMaxHeight()
            .width(48.dp)
            .padding(vertical = 12.dp),
    ) {
        val thumbHeightPx = with(density) { 44.dp.toPx() }
        val trackHeightPx = (constraints.maxHeight.toFloat() - thumbHeightPx).coerceAtLeast(1f)
        val thumbOffsetY = (activeFraction * trackHeightPx).roundToInt()

        Box(
            modifier = Modifier
                .fillMaxHeight()
                .width(48.dp)
                .pointerInput(itemCount, headerItemCount, trackHeightPx) {
                    detectVerticalDragGestures(
                        onDragStart = { offset ->
                            isDragging = true
                            val fraction = ((offset.y - thumbHeightPx / 2f) / trackHeightPx)
                                .coerceIn(0f, 1f)
                            dragFraction = fraction
                            val target = (fraction * (itemCount - 1)).roundToInt() + headerItemCount
                            scope.launch { listState.scrollToItem(target.coerceAtLeast(0)) }
                        },
                        onVerticalDrag = { change, _ ->
                            change.consume()
                            val fraction = ((change.position.y - thumbHeightPx / 2f) / trackHeightPx)
                                .coerceIn(0f, 1f)
                            dragFraction = fraction
                            val target = (fraction * (itemCount - 1)).roundToInt() + headerItemCount
                            scope.launch { listState.scrollToItem(target.coerceAtLeast(0)) }
                        },
                        onDragEnd = { isDragging = false },
                        onDragCancel = { isDragging = false },
                    )
                },
        ) {
            val thumbWidth by animateDpAsState(
                targetValue = if (isDragging) 8.dp else 5.dp,
                animationSpec = SonoMotion.spatialFast(),
                label = "fastScrollbarThumbWidth",
            )
            val thumbColor by animateColorAsState(
                targetValue = if (isDragging) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.42f)
                },
                animationSpec = SonoMotion.effectsDefault(),
                label = "fastScrollbarThumbColor",
            )
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(end = 4.dp)
                    .offset { IntOffset(x = 0, y = thumbOffsetY) }
                    .size(width = thumbWidth, height = 44.dp)
                    .clip(CircleShape)
                    .background(thumbColor),
            )
        }

        AnimatedVisibility(
            visible = isDragging && currentLabel.isNotEmpty(),
            enter = fadeIn(
                tween(150, easing = SonoMotion.EmphasizedDecelerateEasing),
            ) + scaleIn(
                initialScale = 0.75f,
                animationSpec = SonoMotion.spatialFast(),
            ),
            exit = fadeOut(
                tween(120, easing = SonoMotion.EmphasizedAccelerateEasing),
            ) + scaleOut(
                targetScale = 0.75f,
                animationSpec = tween(120, easing = SonoMotion.EmphasizedAccelerateEasing),
            ),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .offset {
                    IntOffset(
                        x = with(density) { (-42).dp.roundToPx() },
                        y = (thumbOffsetY - with(density) { 6.dp.roundToPx() }).coerceAtLeast(0),
                    )
                },
        ) {
            Surface(
                shape = RoundedCornerShape(
                    topStart = 24.dp,
                    topEnd = 24.dp,
                    bottomStart = 24.dp,
                    bottomEnd = 6.dp,
                ),
                color = MaterialTheme.colorScheme.primary,
                shadowElevation = 4.dp,
                modifier = Modifier.size(46.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = currentLabel,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                }
            }
        }
    }
}
