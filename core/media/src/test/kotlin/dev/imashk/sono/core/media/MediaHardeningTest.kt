package dev.imashk.sono.core.media

import androidx.media3.common.C
import androidx.media3.common.Player
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaHardeningTest {

    @Test
    fun `queue navigation respects repeatMode and shuffleModeEnabled`() {
        val queue = listOf(10L, 20L, 30L)

        // REPEAT_MODE_OFF at boundaries does not wrap
        val (prevAtStartOff, nextAtStartOff) = QueueNavigationHelper.resolveAdjacentTrackIds(
            queueIds = queue,
            previousIndex = C.INDEX_UNSET,
            nextIndex = 1,
            repeatMode = Player.REPEAT_MODE_OFF,
            shuffleEnabled = false,
        )
        assertNull(prevAtStartOff)
        assertEquals(20L, nextAtStartOff)

        val (prevAtEndOff, nextAtEndOff) = QueueNavigationHelper.resolveAdjacentTrackIds(
            queueIds = queue,
            previousIndex = 1,
            nextIndex = C.INDEX_UNSET,
            repeatMode = Player.REPEAT_MODE_OFF,
            shuffleEnabled = false,
        )
        assertEquals(20L, prevAtEndOff)
        assertNull(nextAtEndOff)

        // REPEAT_MODE_ALL wraps when indices are unset and shuffle is off
        val (prevWrap, nextWrap) = QueueNavigationHelper.resolveAdjacentTrackIds(
            queueIds = queue,
            previousIndex = C.INDEX_UNSET,
            nextIndex = C.INDEX_UNSET,
            repeatMode = Player.REPEAT_MODE_ALL,
            shuffleEnabled = false,
        )
        assertEquals(30L, prevWrap)
        assertEquals(10L, nextWrap)

        // Shuffle enabled does not blindly fall back to queue ends
        val (prevShuffle, nextShuffle) = QueueNavigationHelper.resolveAdjacentTrackIds(
            queueIds = queue,
            previousIndex = C.INDEX_UNSET,
            nextIndex = C.INDEX_UNSET,
            repeatMode = Player.REPEAT_MODE_ALL,
            shuffleEnabled = true,
        )
        assertNull(prevShuffle)
        assertNull(nextShuffle)
    }

    @Test
    fun `sleep timer and intents defaults are well-formed`() {
        val defaultTimer = SleepTimerState()
        assertFalse(defaultTimer.isActive)
        assertEquals(0L, defaultTimer.remainingMs)
        assertFalse(defaultTimer.stopAtEndOfTrack)

        val endOfTrackTimer = SleepTimerState(isActive = true, stopAtEndOfTrack = true)
        assertTrue(endOfTrackTimer.isActive)
        assertTrue(endOfTrackTimer.stopAtEndOfTrack)

        assertEquals("dev.imashk.sono.extra.OPEN_NOW_PLAYING", SonoIntents.EXTRA_OPEN_NOW_PLAYING)
    }
}
