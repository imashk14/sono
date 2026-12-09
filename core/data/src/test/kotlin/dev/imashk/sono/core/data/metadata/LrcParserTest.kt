package dev.imashk.sono.core.data.metadata

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LrcParserTest {

    @Test
    fun `parses synced lrc timestamps, multi-timestamps, and offset`() {
        val raw = """
            [ti:Midnight Signal]
            [ar:Nova Lines]
            [offset:500]
            [00:01.00]First line
            [00:05.50][00:20.00]Chorus line
            [00:10.250]Third line
        """.trimIndent()

        val parsed = LrcParser.parse(raw)
        assertNotNull(parsed)
        parsed!!
        assertTrue(parsed.isSynced)
        assertEquals(4, parsed.lines.size)
        assertEquals(1_500L, parsed.lines[0].timestampMs)
        assertEquals("First line", parsed.lines[0].text)
        assertEquals(6_000L, parsed.lines[1].timestampMs)
        assertEquals("Chorus line", parsed.lines[1].text)
        assertEquals(10_750L, parsed.lines[2].timestampMs)
        assertEquals(20_500L, parsed.lines[3].timestampMs)
    }

    @Test
    fun `activeLineIndex tracks playback position`() {
        val lines = listOf(
            LyricLine(1_000L, "One"),
            LyricLine(5_000L, "Two"),
            LyricLine(10_000L, "Three"),
        )
        assertEquals(-1, LrcParser.activeLineIndex(lines, 500L))
        assertEquals(0, LrcParser.activeLineIndex(lines, 1_000L))
        assertEquals(1, LrcParser.activeLineIndex(lines, 7_500L))
        assertEquals(2, LrcParser.activeLineIndex(lines, 15_000L))
    }

    @Test
    fun `falls back to unsynced plain lyrics and returns null for empty text`() {
        val plain = LrcParser.parse("Line one\n\nLine two")
        assertNotNull(plain)
        assertFalse(plain!!.isSynced)
        assertEquals(listOf("Line one", "Line two"), plain.lines.map { it.text })

        assertNull(LrcParser.parse("  \n\t "))
    }
}
