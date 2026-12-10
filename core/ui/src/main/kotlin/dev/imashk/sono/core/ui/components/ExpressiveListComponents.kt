package dev.imashk.sono.core.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.toPath
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.center
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.Morph
import dev.imashk.sono.core.ui.theme.SonoMotion

/**
 * Computes Material 3 Expressive segmented list item corner radii.
 * - Single item (`count <= 1`): rounded on all four corners (`outerCorner`).
 * - First item (`index == 0`): rounded top (`outerCorner`), tight bottom (`innerCorner`).
 * - Middle items: tight corners (`innerCorner`) all around.
 * - Last item (`index == count - 1`): tight top (`innerCorner`), rounded bottom (`outerCorner`).
 */
fun segmentedListItemShape(
    index: Int,
    count: Int,
    outerCorner: Dp = 20.dp,
    innerCorner: Dp = 4.dp,
): RoundedCornerShape {
    if (count <= 1) {
        return RoundedCornerShape(outerCorner)
    }
    return when {
        index <= 0 -> RoundedCornerShape(
            topStart = outerCorner,
            topEnd = outerCorner,
            bottomStart = innerCorner,
            bottomEnd = innerCorner,
        )
        index >= count - 1 -> RoundedCornerShape(
            topStart = innerCorner,
            topEnd = innerCorner,
            bottomStart = outerCorner,
            bottomEnd = outerCorner,
        )
        else -> RoundedCornerShape(innerCorner)
    }
}

/**
 * Compact 3-bar audio equalizer badge indicating the currently playing track.
 */
@Composable
fun NowPlayingEqualizerBadge(
    isPlaying: Boolean,
    modifier: Modifier = Modifier,
    barColor: Color = MaterialTheme.colorScheme.onSecondaryContainer,
) {
    val activeWeight by animateFloatAsState(
        targetValue = if (isPlaying) 1f else 0f,
        animationSpec = SonoMotion.effectsDefault(),
        label = "eqActiveWeight",
    )

    val phase = if (isPlaying || activeWeight > 0.01f) {
        val transition = rememberInfiniteTransition(label = "eqBars")
        val animatedPhase by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 820, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "eqPhase",
        )
        animatedPhase
    } else {
        0f
    }

    Canvas(modifier = modifier.size(width = 16.dp, height = 16.dp)) {
        val barCount = 3
        val spacing = size.width * 0.16f
        val barWidth = (size.width - spacing * (barCount - 1)) / barCount
        val corner = CornerRadius(barWidth / 2f, barWidth / 2f)

        val f1 = 0.28f + 0.68f * phase
        val f2 = 0.92f - 0.56f * phase
        val f3 = 0.42f + 0.54f * (1f - kotlin.math.abs(phase * 2f - 1f))

        val pausedFractions = floatArrayOf(0.36f, 0.58f, 0.42f)
        val liveFractions = floatArrayOf(f1, f2, f3)

        for (i in 0 until barCount) {
            val fraction = pausedFractions[i] + (liveFractions[i] - pausedFractions[i]) * activeWeight
            val barHeight = (size.height * fraction).coerceAtLeast(barWidth)
            val left = i * (barWidth + spacing)
            val top = size.height - barHeight
            drawRoundRect(
                color = barColor,
                topLeft = Offset(left, top),
                size = Size(barWidth, barHeight),
                cornerRadius = corner,
            )
        }
    }
}

/**
 * [Shape] backed by an animated [androidx.graphics.shapes.Morph] with optional mask rotation
 * around the bounds center, keeping inner content (such as album artwork) upright.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
internal data class MorphingPolygonShape(
    private val morph: Morph,
    private val progress: Float,
    private val rotationDegrees: Float = 0f,
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val path = Path()
        morph.toPath(progress = progress.coerceIn(0f, 1f), path = path)
        val scaleMatrix = Matrix().apply { scale(x = size.width, y = size.height) }
        path.transform(scaleMatrix)
        path.translate(size.center - path.getBounds().center)
        if (rotationDegrees != 0f) {
            val rotateMatrix = Matrix().apply {
                translate(size.center.x, size.center.y)
                rotateZ(rotationDegrees)
                translate(-size.center.x, -size.center.y)
            }
            path.transform(rotateMatrix)
        }
        return Outline.Generic(path)
    }
}
