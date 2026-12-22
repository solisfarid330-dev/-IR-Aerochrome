package dev.iraerochrome.raw

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals

class GxrDngReaderTest {
    @Test
    fun readsMinimalBigEndianUncompressedCfaDng() {
        // A tiny synthetic TIFF with one 2x1, packed-12-bit RGGB RAW strip.
        val bytes = ByteArray(8 + 2 + 12 * 12 + 4 + 3)
        bytes[0] = 'M'.code.toByte()
        bytes[1] = 'M'.code.toByte()
        put16(bytes, 2, 42)
        put32(bytes, 4, 8)
        put16(bytes, 8, 12)

        val entries = listOf(
            Triple(256, 3, 2 shl 16),       // width
            Triple(257, 3, 1 shl 16),       // height
            Triple(258, 3, 12 shl 16),      // bits per sample
            Triple(259, 3, 1 shl 16),       // uncompressed
            Triple(262, 3, 32803 shl 16),   // CFA
            Triple(273, 4, 8 + 2 + 12 * 12 + 4), // strip offset
            Triple(277, 3, 1 shl 16),       // samples per pixel
            Triple(278, 3, 1 shl 16),       // rows per strip
            Triple(279, 4, 3),       // strip byte count
            Triple(33421, 3, 0x00020002), // CFA repeat 2x2
            Triple(33422, 1, 0x00010102), // CFA pattern R,G,G,B
            Triple(50717, 3, 4095 shl 16)   // white level
        )
        entries.forEachIndexed { index, (tag, type, value) ->
            val p = 10 + index * 12
            put16(bytes, p, tag)
            put16(bytes, p + 2, type)
            put32(bytes, p + 4, if (tag == 33421) 2 else if (tag == 33422) 4 else 1)
            put32(bytes, p + 8, value.toLong())
        }
        val stripStart = 8 + 2 + 12 * 12 + 4
        put32(bytes, 10 + 5 * 12 + 8, stripStart.toLong())
        put32(bytes, 8 + 2 + 12 * 12, 0)
        // 0x123 and 0xABC packed as 12-bit values.
        bytes[stripStart] = 0x12
        bytes[stripStart + 1] = 0x3a
        bytes[stripStart + 2] = 0xbc.toByte()

        val raw = GxrDngReader.read(bytes)
        assertEquals(2, raw.width)
        assertEquals(1, raw.height)
        assertEquals(12, raw.bitsPerSample)
        assertEquals(4095, raw.whiteLevel)
        assertContentEquals(intArrayOf(0, 1, 1, 2), raw.cfaPattern)
        assertContentEquals(intArrayOf(0x123, 0xabc), raw.pixels)
    }

    @Test
    fun readsAllRepositoryGxrSamples() {
        val samples = listOf(
            Triple("R0014846.DNG", 3672, 2748),
            Triple("R0014834.DNG", 3672, 2748),
            Triple("R0013371.DNG", 2760, 2748)
        )
        for ((filename, expectedWidth, expectedHeight) in samples) {
            val sample = java.io.File("../samples/$filename")
            assertEquals(true, sample.isFile, "Repository sample must be present in CI checkout: $filename")
            val raw = GxrDngReader.read(sample.readBytes())
            assertEquals(expectedWidth, raw.width, filename)
            assertEquals(expectedHeight, raw.height, filename)
            assertEquals(12, raw.bitsPerSample, filename)
            assertEquals(expectedWidth * expectedHeight, raw.pixels.size, filename)
            assertContentEquals(intArrayOf(0, 1, 1, 2), raw.cfaPattern, filename)
        }
    }

    private fun put16(b: ByteArray, p: Int, v: Int) {
        b[p] = (v ushr 8).toByte()
        b[p + 1] = v.toByte()
    }

    private fun put32(b: ByteArray, p: Int, v: Long) {
        b[p] = (v ushr 24).toByte()
        b[p + 1] = (v ushr 16).toByte()
        b[p + 2] = (v ushr 8).toByte()
        b[p + 3] = v.toByte()
    }
}
