package dev.imashk.sono.core.data.preferences

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TrackIdListCodecTest {

    @Test
    fun `encode formats track ids as comma-separated list`() {
        assertEquals("", TrackIdListCodec.encode(emptyList()))
        assertEquals("7", TrackIdListCodec.encode(listOf(7L)))
        assertEquals("4,12,99", TrackIdListCodec.encode(listOf(4L, 12L, 99L)))
    }

    @Test
    fun `decode handles null blank whitespace and invalid tokens`() {
        assertTrue(TrackIdListCodec.decode(null).isEmpty())
        assertTrue(TrackIdListCodec.decode("").isEmpty())
        assertTrue(TrackIdListCodec.decode("   ").isEmpty())
        assertEquals(
            listOf(10L, 25L, 3L),
            TrackIdListCodec.decode(" 10, abc , 25, , 3 "),
        )
    }
}
