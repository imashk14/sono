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

    @Test
    fun `parses enhanced lrc word timestamps with trailing end tag and offset`() {
        val raw = """
            [offset:200]
            [00:10.00]<00:10.00>Hold <00:10.50>the <00:10.80>line<00:11.40>
            [00:12.00]Stay <00:12.40>awake
        """.trimIndent()

        val parsed = LrcParser.parse(raw)
        assertNotNull(parsed)
        parsed!!
        assertTrue(parsed.isSynced)
        assertEquals(2, parsed.lines.size)

        val first = parsed.lines[0]
        assertEquals(10_200L, first.timestampMs)
        assertEquals("Hold the line", first.text)
        assertEquals(3, first.words.size)
        assertEquals(LyricWord(10_200L, 10_700L, "Hold "), first.words[0])
        assertEquals(LyricWord(10_700L, 11_000L, "the "), first.words[1])
        assertEquals(LyricWord(11_000L, 11_600L, "line"), first.words[2])

        val second = parsed.lines[1]
        assertEquals(12_200L, second.timestampMs)
        assertEquals("Stay awake", second.text)
        assertEquals(2, second.words.size)
        assertEquals(LyricWord(12_200L, 12_600L, "Stay "), second.words[0])
        assertEquals(LyricWord(12_600L, null, "awake"), second.words[1])
    }

    @Test
    fun `parses inline bracket word timestamps`() {
        val raw = "[00:02.00]Hello [00:02.50]world [00:03.10]now"
        val parsed = LrcParser.parse(raw)
        assertNotNull(parsed)
        parsed!!
        assertEquals(1, parsed.lines.size)
        val line = parsed.lines[0]
        assertEquals(2_000L, line.timestampMs)
        assertEquals("Hello world now", line.text)
        assertEquals(3, line.words.size)
        assertEquals(LyricWord(2_000L, 2_500L, "Hello "), line.words[0])
        assertEquals(LyricWord(2_500L, 3_100L, "world "), line.words[1])
        assertEquals(LyricWord(3_100L, null, "now"), line.words[2])
    }
}
