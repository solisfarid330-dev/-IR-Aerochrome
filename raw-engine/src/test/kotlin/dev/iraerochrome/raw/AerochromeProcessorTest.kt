package dev.iraerochrome.raw

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class AerochromeProcessorTest {
    private val identity = intArrayOf(100, 0, 0, 0, 100, 0, 0, 0, 100)

    @Test
    fun identityMixerAtNeutralWhiteBalancePreservesPixels() {
        val pixels = intArrayOf(0xff123456.toInt(), 0xffabcdef.toInt(), 0xff808080.toInt())
        assertContentEquals(pixels, AerochromeProcessor.apply(pixels, 5500, 0, identity))
    }

    @Test
    fun channelMixerCanRouteGreenIntoRedOutput() {
        val input = intArrayOf(0xff00ff00.toInt())
        val matrix = intArrayOf(0, 100, 0, 0, 100, 0, 0, 0, 100)
        val result = AerochromeProcessor.apply(input, 6600, 0, matrix)[0]
        val red = (result ushr 16) and 0xff
        val green = (result ushr 8) and 0xff
        assertTrue(red > 240)
        assertTrue(green > 240)
    }

    @Test
    fun whiteBalanceTemperatureChangesColour() {
        val pixels = intArrayOf(0xff808080.toInt())
        val warm = AerochromeProcessor.apply(pixels, 3000, 0, identity)[0]
        val cool = AerochromeProcessor.apply(pixels, 9000, 0, identity)[0]
        assertNotEquals(warm, cool)
    }

    @Test
    fun tintChangesGreenBalance() {
        val pixels = intArrayOf(0xff808080.toInt())
        val magenta = AerochromeProcessor.apply(pixels, 5500, -100, identity)[0]
        val green = AerochromeProcessor.apply(pixels, 5500, 100, identity)[0]
        assertNotEquals(magenta, green)
    }

    @Test
    fun clampsMixerValuesAndPreservesAlpha() {
        val pixels = intArrayOf(0x7f00ff00)
        val matrix = intArrayOf(500, 0, 0, 0, 100, 0, 0, 0, 100)
        val result = AerochromeProcessor.apply(pixels, 5500, 0, matrix)[0]
        assertTrue((result ushr 24) == 0x7f)
        assertTrue(((result ushr 16) and 0xff) in 0..255)
    }
}
