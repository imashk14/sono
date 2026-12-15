package dev.imashk.sono.core.ui

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import dev.imashk.sono.core.ui.coil.TrackCoverRequest
import dev.imashk.sono.core.ui.components.PlaylistCoverCatalog
import dev.imashk.sono.core.ui.components.distributeNavPillTabWidths
import dev.imashk.sono.core.ui.components.resolvePlaylistArtworkTiles
import dev.imashk.sono.core.ui.components.resolveTrackArtworkTiles
import dev.imashk.sono.core.ui.components.segmentedListItemShape
import dev.imashk.sono.core.ui.model.SonoArtworkPalettes
import dev.imashk.sono.core.ui.model.UiPlaylist
import dev.imashk.sono.core.ui.model.UiPlaylistEntry
import dev.imashk.sono.core.ui.model.UiTrack
import dev.imashk.sono.core.ui.model.formatDuration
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

    @Test
    fun `PlaylistCoverCatalog exposes unique keys, safe fallbacks, and accessible static contrasts`() {
        assertEquals(16, PlaylistCoverCatalog.icons.size)
        assertEquals(
            PlaylistCoverCatalog.icons.size,
            PlaylistCoverCatalog.icons.map { it.key }.distinct().size,
        )
        assertEquals(8, PlaylistCoverCatalog.colorStyles.size)
        assertEquals(
            PlaylistCoverCatalog.colorStyles.size,
            PlaylistCoverCatalog.colorStyles.map { it.key }.distinct().size,
        )

        assertEquals(
            PlaylistCoverCatalog.icons.first().key,
            PlaylistCoverCatalog.resolveIcon("non_existent_icon").key,
        )
        assertEquals(
            PlaylistCoverCatalog.colorStyles.first().key,
            PlaylistCoverCatalog.resolveColorStyleSpec("non_existent_color").key,
        )

        for (style in PlaylistCoverCatalog.colorStyles) {
            val pair = PlaylistCoverCatalog.resolveStaticColors(style.key) ?: continue
            assertTrue(
                "Expected >= 4.5 contrast for ${style.key}",
                contrastRatio(pair.first, pair.second) >= 4.5,
            )
        }
    }

    @Test
    fun `resolvePlaylistArtworkTiles returns four tiles when four distinct artworks exist and single fallback otherwise`() {
        fun entry(id: Long, model: Any?): UiPlaylistEntry = UiPlaylistEntry(
            entryId = id,
            position = id.toInt(),
            title = "Track $id",
            relativePath = "track_$id.flac",
            track = UiTrack(
                id = id,
                title = "Track $id",
                artist = "Artist",
                album = "Album $id",
                durationMs = 180_000L,
                artworkPalette = SonoArtworkPalettes.MidnightSignal,
                artworkModel = model,
            ),
        )

        val fourDistinct = UiPlaylist(
            id = 1L,
            name = "Four",
            trackIds = listOf(1L, 2L, 3L, 4L, 5L),
            entries = listOf(
                entry(1L, "art1"),
                entry(2L, "art2"),
                entry(3L, "art3"),
                entry(4L, "art4"),
                entry(5L, "art5"),
            ),
            artworkModel = "art1",
        )
        assertEquals(listOf("art1", "art2", "art3", "art4"), resolvePlaylistArtworkTiles(fourDistinct).map { it.model })

        val twoDistinct = UiPlaylist(
            id = 2L,
            name = "Two",
            trackIds = listOf(1L, 2L),
            entries = listOf(entry(1L, "art1"), entry(2L, "art2")),
            artworkModel = "art1",
        )
        assertEquals(listOf("art1"), resolvePlaylistArtworkTiles(twoDistinct).map { it.model })

        val modelFallbackOnly = UiPlaylist(
            id = 3L,
            name = "Fallback",
            trackIds = emptyList(),
            entries = emptyList(),
            artworkModel = "fallback_art",
        )
        assertEquals(listOf("fallback_art"), resolvePlaylistArtworkTiles(modelFallbackOnly).map { it.model })

        val empty = UiPlaylist(id = 4L, name = "Empty", trackIds = emptyList())
        assertTrue(resolvePlaylistArtworkTiles(empty).isEmpty())
    }

    @Test
    fun `resolveTrackArtworkTiles deduplicates same-album TrackCoverRequests for mosaics`() {
        fun track(id: Long, album: String) = UiTrack(
            id = id,
            title = "Track $id",
            artist = "Artist $id",
            album = album,
            durationMs = 180_000L,
            artworkPalette = SonoArtworkPalettes.MidnightSignal,
            artworkModel = TrackCoverRequest(
                documentUri = "content://track/$id",
                hasEmbeddedArt = true,
                folderArtUri = null,
            ),
        )

        val threeTracksFromOneAlbumAndOneOther = listOf(
            track(1L, "Hamilton"),
            track(2L, "Hamilton"),
            track(3L, "hamilton "),
            track(4L, "Other Album"),
        )
        // Only 2 distinct albums -> collapses to 1 cover instead of repeating Hamilton 3 times
        val collapsed = resolveTrackArtworkTiles(threeTracksFromOneAlbumAndOneOther)
        assertEquals(1, collapsed.size)
        assertEquals("content://track/1", (collapsed.first().model as TrackCoverRequest).documentUri)

        val fourDistinctAlbums = threeTracksFromOneAlbumAndOneOther + listOf(
            track(5L, "Third Album"),
            track(6L, "Fourth Album"),
        )
        val mosaic = resolveTrackArtworkTiles(fourDistinctAlbums)
        assertEquals(
            listOf("content://track/1", "content://track/4", "content://track/5", "content://track/6"),
            mosaic.map { (it.model as TrackCoverRequest).documentUri },
        )
    }

    @Test
    fun `formatDuration formats sub-hour and hour-plus durations`() {
        assertEquals("0:00", formatDuration(0L))
        assertEquals("3:42", formatDuration(222_000L))
        assertEquals("1:00:00", formatDuration(3_600_000L))
        assertEquals("1:02:05", formatDuration(3_725_000L))
    }

    private fun contrastRatio(first: Color, second: Color): Double {
        val l1 = first.luminance().toDouble()
        val l2 = second.luminance().toDouble()
        return (max(l1, l2) + 0.05) / (min(l1, l2) + 0.05)
    }
}
