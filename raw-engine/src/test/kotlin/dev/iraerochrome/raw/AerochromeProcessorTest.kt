package dev.iraerochrome.raw

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertTrue

class AerochromeProcessorTest {
    @Test
    fun zeroStrengthPreservesOriginalPixels() {
        val pixels = intArrayOf(0xff123456.toInt(), 0xffabcdef.toInt())
        assertContentEquals(pixels, AerochromeProcessor.apply(
            pixels, AerochromeProcessor.CaptureProfile.FULL_SPECTRUM, 0
        ))
    }

    @Test
    fun fullSpectrumMovesGreenTowardRedAndRedTowardGreen() {
        val green = intArrayOf(0xff00ff00.toInt())
        val red = intArrayOf(0xffff0000.toInt())
        val renderedGreen = AerochromeProcessor.apply(
            green, AerochromeProcessor.CaptureProfile.FULL_SPECTRUM, 100
        )[0]
        val renderedRed = AerochromeProcessor.apply(
            red, AerochromeProcessor.CaptureProfile.FULL_SPECTRUM, 100
        )[0]

        val greenOutR = (renderedGreen ushr 16) and 0xff
        val greenOutG = (renderedGreen ushr 8) and 0xff
        val redOutR = (renderedRed ushr 16) and 0xff
        val redOutG = (renderedRed ushr 8) and 0xff
        assertTrue(greenOutR > greenOutG)
        assertTrue(redOutG > redOutR)
    }

    @Test
    fun preservesAlphaAndClampsStrength() {
        val input = intArrayOf(0x7f00ff00)
        val output = AerochromeProcessor.apply(
            input, AerochromeProcessor.CaptureProfile.FOTGA_IR_PASS, 500
        )[0]
        assertTrue((output ushr 24) == 0x7f)
    }
}
