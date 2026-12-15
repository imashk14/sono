package dev.imashk.sono

import android.content.Intent
import dev.imashk.sono.widget.WidgetBitmapUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppWidgetAndIntentTest {

    @Test
    fun `computeScaledDimensions caps oversized bitmaps at 256px preserving aspect ratio`() {
        val (w1, h1) = WidgetBitmapUtils.computeScaledDimensions(width = 1024, height = 512)
        assertEquals(256, w1)
        assertEquals(128, h1)

        val (w2, h2) = WidgetBitmapUtils.computeScaledDimensions(width = 600, height = 1200)
        assertEquals(128, w2)
        assertEquals(256, h2)

        val (w3, h3) = WidgetBitmapUtils.computeScaledDimensions(width = 300, height = 300)
        assertEquals(256, w3)
        assertEquals(256, h3)
    }

    @Test
    fun `computeScaledDimensions does not upscale small bitmaps and guards invalid bounds`() {
        val (wSmall, hSmall) = WidgetBitmapUtils.computeScaledDimensions(width = 120, height = 80)
        assertEquals(120, wSmall)
        assertEquals(80, hSmall)

        val (wInvalid, hInvalid) = WidgetBitmapUtils.computeScaledDimensions(width = 0, height = -10)
        assertEquals(1, wInvalid)
        assertEquals(1, hInvalid)
    }

    @Test
    fun `MainIntentParser handles null, ACTION_VIEW, and EXTRA_OPEN_NOW_PLAYING`() {
        val nullParsed = MainIntentParser.parse(null)
        assertFalse(nullParsed.openNowPlaying)
        assertNull(nullParsed.externalAudioUri)

        val viewResult = MainIntentParser.parseFields(
            action = Intent.ACTION_VIEW,
            dataString = "content://media/external/audio/media/42",
            openNowPlayingExtra = false,
        )
        assertFalse(viewResult.openNowPlaying)
        assertEquals("content://media/external/audio/media/42", viewResult.externalAudioUriString)

        val nonViewResult = MainIntentParser.parseFields(
            action = Intent.ACTION_MAIN,
            dataString = "content://media/external/audio/media/42",
            openNowPlayingExtra = true,
        )
        assertTrue(nonViewResult.openNowPlaying)
        assertNull(nonViewResult.externalAudioUriString)
    }
}
