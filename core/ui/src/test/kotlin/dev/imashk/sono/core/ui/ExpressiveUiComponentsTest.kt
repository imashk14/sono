package dev.imashk.sono.core.ui

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import dev.imashk.sono.core.ui.components.distributeNavPillTabWidths
import dev.imashk.sono.core.ui.components.segmentedListItemShape
import dev.imashk.sono.core.ui.screens.TrackTransitionDirection
import dev.imashk.sono.core.ui.screens.evaluateSwipeSkip
import dev.imashk.sono.core.ui.screens.resolveTrackTransitionDirection
import dev.imashk.sono.core.ui.theme.computeAlbumColorScheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.max
import kotlin.math.min

class ExpressiveUiComponentsTest {

    private val density = Density(density = 1f)
    private val boxSize = Size(200f, 80f)

    @Test
    fun `segmentedListItemShape computes correct corner radii for single and grouped items`() {
        val single = segmentedListItemShape(index = 0, count = 1, outerCorner = 20.dp, innerCorner = 4.dp)
        assertEquals(20f, single.topStart.toPx(boxSize, density), 0.01f)
        assertEquals(20f, single.topEnd.toPx(boxSize, density), 0.01f)
        assertEquals(20f, single.bottomStart.toPx(boxSize, density), 0.01f)
        assertEquals(20f, single.bottomEnd.toPx(boxSize, density), 0.01f)

        val first = segmentedListItemShape(index = 0, count = 3, outerCorner = 20.dp, innerCorner = 4.dp)
        assertEquals(20f, first.topStart.toPx(boxSize, density), 0.01f)
        assertEquals(20f, first.topEnd.toPx(boxSize, density), 0.01f)
        assertEquals(4f, first.bottomStart.toPx(boxSize, density), 0.01f)
        assertEquals(4f, first.bottomEnd.toPx(boxSize, density), 0.01f)

        val middle = segmentedListItemShape(index = 1, count = 3, outerCorner = 20.dp, innerCorner = 4.dp)
        assertEquals(4f, middle.topStart.toPx(boxSize, density), 0.01f)
        assertEquals(4f, middle.topEnd.toPx(boxSize, density), 0.01f)
        assertEquals(4f, middle.bottomStart.toPx(boxSize, density), 0.01f)
        assertEquals(4f, middle.bottomEnd.toPx(boxSize, density), 0.01f)

        val last = segmentedListItemShape(index = 2, count = 3, outerCorner = 20.dp, innerCorner = 4.dp)
        assertEquals(4f, last.topStart.toPx(boxSize, density), 0.01f)
        assertEquals(4f, last.topEnd.toPx(boxSize, density), 0.01f)
        assertEquals(20f, last.bottomStart.toPx(boxSize, density), 0.01f)
        assertEquals(20f, last.bottomEnd.toPx(boxSize, density), 0.01f)
    }

    @Test
    fun `computeAlbumColorScheme meets contrast ratios and preserves amoled black`() {
        val seeds = listOf(
            Color(0xFFFFD54F), // bright yellow
            Color(0xFF3949AB), // deep indigo
            Color(0xFFE53935), // coral red
            Color(0xFF26A69A), // mint teal
        )

        for (seed in seeds) {
            for (isDark in listOf(false, true)) {
                val scheme = computeAlbumColorScheme(
                    seedColor = seed,
                    isDark = isDark,
                    isAmoled = false,
                )
                assertTrue(
                    "Expected >= 4.5 contrast for primary/onPrimary (seed=$seed, dark=$isDark)",
                    contrastRatio(scheme.primary, scheme.onPrimary) >= 4.5,
                )
                assertTrue(
                    "Expected >= 4.5 contrast for surface/onSurface (seed=$seed, dark=$isDark)",
                    contrastRatio(scheme.surface, scheme.onSurface) >= 4.5,
                )
                assertTrue(
                    "Expected >= 3.0 contrast for secondaryContainer (seed=$seed, dark=$isDark)",
                    contrastRatio(scheme.secondaryContainer, scheme.onSecondaryContainer) >= 3.0,
                )
                assertTrue(
                    "Expected >= 3.0 contrast for tertiaryContainer (seed=$seed, dark=$isDark)",
                    contrastRatio(scheme.tertiaryContainer, scheme.onTertiaryContainer) >= 3.0,
                )
            }
        }

        val amoled = computeAlbumColorScheme(
            seedColor = Color(0xFF3949AB),
            isDark = true,
            isAmoled = true,
        )
        assertEquals(Color.Black, amoled.surface)
        assertEquals(Color.Black, amoled.background)
        assertEquals(Color.Black, amoled.surfaceContainerLowest)
        assertTrue(contrastRatio(amoled.surface, amoled.onSurface) >= 4.5)
    }

    @Test
    fun `resolveTrackTransitionDirection prioritizes explicit action and handles wrap-around`() {
        assertEquals(
            TrackTransitionDirection.Previous,
            resolveTrackTransitionDirection(
                pendingDirection = TrackTransitionDirection.Previous,
                previousIndex = 1,
                currentIndex = 4,
                queueSize = 5,
            ),
        )
        assertEquals(
            TrackTransitionDirection.Next,
            resolveTrackTransitionDirection(
                pendingDirection = null,
                previousIndex = 1,
                currentIndex = 2,
                queueSize = 5,
            ),
        )
        assertEquals(
            TrackTransitionDirection.Previous,
            resolveTrackTransitionDirection(
                pendingDirection = null,
                previousIndex = 2,
                currentIndex = 1,
                queueSize = 5,
            ),
        )
        assertEquals(
            TrackTransitionDirection.Next,
            resolveTrackTransitionDirection(
                pendingDirection = null,
                previousIndex = 4,
                currentIndex = 0,
                queueSize = 5,
            ),
        )
        assertEquals(
            TrackTransitionDirection.Previous,
            resolveTrackTransitionDirection(
                pendingDirection = null,
                previousIndex = 0,
                currentIndex = 4,
                queueSize = 5,
            ),
        )
    }

    @Test
    fun `evaluateSwipeSkip respects distance threshold, fling velocity, and availability`() {
        val width = 1000f
        val flingThreshold = 1000f

        assertEquals(
            TrackTransitionDirection.Next,
            evaluateSwipeSkip(
                offsetX = -250f,
                velocityX = 0f,
                stageWidthPx = width,
                flingVelocityThresholdPx = flingThreshold,
                canSwipePrevious = true,
                canSwipeNext = true,
            ),
        )
        assertEquals(
            TrackTransitionDirection.Previous,
            evaluateSwipeSkip(
                offsetX = 250f,
                velocityX = 0f,
                stageWidthPx = width,
                flingVelocityThresholdPx = flingThreshold,
                canSwipePrevious = true,
                canSwipeNext = true,
            ),
        )
        assertEquals(
            TrackTransitionDirection.Next,
            evaluateSwipeSkip(
                offsetX = -60f,
                velocityX = -1400f,
                stageWidthPx = width,
                flingVelocityThresholdPx = flingThreshold,
                canSwipePrevious = true,
                canSwipeNext = true,
            ),
        )
        assertEquals(
            TrackTransitionDirection.None,
            evaluateSwipeSkip(
                offsetX = -100f,
                velocityX = -200f,
                stageWidthPx = width,
                flingVelocityThresholdPx = flingThreshold,
                canSwipePrevious = true,
                canSwipeNext = true,
            ),
        )
        assertEquals(
            TrackTransitionDirection.None,
            evaluateSwipeSkip(
                offsetX = -350f,
                velocityX = -1500f,
                stageWidthPx = width,
                flingVelocityThresholdPx = flingThreshold,
                canSwipePrevious = true,
                canSwipeNext = false,
            ),
        )
    }

    @Test
    fun `distributeNavPillTabWidths preserves intrinsic tab widths and prioritizes selected tab surplus`() {
        val preferred = intArrayOf(68, 72, 96)
        val widths = distributeNavPillTabWidths(
            preferredWidths = preferred,
            selectionFractions = floatArrayOf(1f, 0f, 0f),
            availableWidth = 288,
        )

        assertEquals(288, widths.sum())
        for (i in preferred.indices) {
            assertTrue("Tab $i width ${widths[i]} < preferred ${preferred[i]}", widths[i] >= preferred[i])
        }
        assertTrue((widths[0] - preferred[0]) > (widths[1] - preferred[1]))
        assertTrue((widths[0] - preferred[0]) > (widths[2] - preferred[2]))

        val cramped = distributeNavPillTabWidths(
            preferredWidths = preferred,
            selectionFractions = floatArrayOf(1f, 0f, 0f),
            availableWidth = 180,
        )

        assertEquals(180, cramped.sum())
        assertTrue(cramped.all { it > 0 })
        assertTrue(cramped[2] > cramped[1])
        assertTrue(cramped[1] >= cramped[0])
    }

    private fun contrastRatio(first: Color, second: Color): Double {
        val l1 = first.luminance().toDouble()
        val l2 = second.luminance().toDouble()
        return (max(l1, l2) + 0.05) / (min(l1, l2) + 0.05)
    }
}
