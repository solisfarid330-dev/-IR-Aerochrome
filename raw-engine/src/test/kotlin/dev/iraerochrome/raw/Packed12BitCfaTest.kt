package dev.iraerochrome.raw

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertFailsWith

class Packed12BitCfaTest {
    @Test
    fun decodesTwoPackedPixels() {
        // 0x123 and 0xABC packed as 12-bit big-endian pixel pairs.
        val strip = byteArrayOf(0x12, 0x3a, 0xbc.toByte())
        assertContentEquals(intArrayOf(0x123, 0xabc), Packed12BitCfa.decode(strip, 2, 1))
    }

    @Test
    fun rejectsIncorrectStripLength() {
        assertFailsWith<IllegalArgumentException> {
            Packed12BitCfa.decode(byteArrayOf(0x00, 0x00), 2, 1)
        }
    }

    @Test
    fun rejectsOddRowWidth() {
        assertFailsWith<IllegalArgumentException> {
            Packed12BitCfa.decode(ByteArray(3), 1, 2)
        }
    }
}
