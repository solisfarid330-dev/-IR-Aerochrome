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
    fun saturatedGreenBecomesStrongMagentaRed() {
        val green = intArrayOf(0xff00ff00.toInt())
        val output = AerochromeProcessor.apply(
            green, AerochromeProcessor.CaptureProfile.FULL_SPECTRUM, 100
        )[0]
        val r = (output ushr 16) and 0xff
        val g = (output ushr 8) and 0xff
        val b = output and 0xff
        assertTrue(r > 240, "foliage red channel should be strong")
        assertTrue(b > 100, "foliage should gain a magenta component")
        assertTrue(r > g * 3, "foliage should no longer look green")
    }

    @Test
    fun neutralAndUnrelatedRedAndBlueRemainStable() {
        val pixels = intArrayOf(
            0xff808080.toInt(),
            0xffff0000.toInt(),
            0xff0000ff.toInt()
        )
        val output = AerochromeProcessor.apply(
            pixels, AerochromeProcessor.CaptureProfile.FULL_SPECTRUM, 100
        )
        assertContentEquals(pixels, output)
    }

    @Test
    fun yellowGreenVegetationIsAlsoTargeted() {
        val yellowGreen = intArrayOf(0xff80c020.toInt())
        val output = AerochromeProcessor.apply(
            yellowGreen, AerochromeProcessor.CaptureProfile.YELLOW_12, 100
        )[0]
        val r = (output ushr 16) and 0xff
        val g = (output ushr 8) and 0xff
        assertTrue(r > g, "yellow-green foliage should shift toward red")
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
