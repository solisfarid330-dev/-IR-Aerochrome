package dev.iraerochrome.raw

import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * White-balance and RGB channel-mixer controls for display-referred image data.
 * Matrix values are percentages; each output row mixes source R, G and B.
 */
object AerochromeProcessor {
    fun apply(
        source: IntArray,
        temperatureKelvin: Int,
        tint: Int,
        channelMix: IntArray,
        whiteBalanceEnabled: Boolean = true
    ): IntArray {
        require(channelMix.size == 9) { "Channel mixer requires nine values." }
        val temp = temperatureKelvin.coerceIn(2000, 10000)
        val tintValue = tint.coerceIn(-100, 100) / 100f
        val gains = if (whiteBalanceEnabled) whiteBalanceGains(temp, tintValue) else floatArrayOf(1f, 1f, 1f)
        val matrix = channelMix.map { it.coerceIn(-200, 200) / 100f }

        return IntArray(source.size) { index ->
            val pixel = source[index]
            val r = ((pixel ushr 16) and 0xff) / 255f * gains[0]
            val g = ((pixel ushr 8) and 0xff) / 255f * gains[1]
            val b = (pixel and 0xff) / 255f * gains[2]

            val outR = (matrix[0] * r + matrix[1] * g + matrix[2] * b).coerceIn(0f, 1f)
            val outG = (matrix[3] * r + matrix[4] * g + matrix[5] * b).coerceIn(0f, 1f)
            val outB = (matrix[6] * r + matrix[7] * g + matrix[8] * b).coerceIn(0f, 1f)
            (pixel and -0x1000000) or
                (outR.times(255f).roundToInt().shl(16)) or
                (outG.times(255f).roundToInt().shl(8)) or
                outB.times(255f).roundToInt()
        }
    }

    /**
     * Approximate Kelvin/tint correction applied to the decoded preview.
     * This is a practical grading control, not a replacement for changing
     * LibRaw's sensor-domain white-balance multipliers before demosaicing.
     */
    private fun whiteBalanceGains(kelvin: Int, tint: Float): FloatArray {
        val t = kelvin / 100f
        val red: Float
        val green: Float
        val blue: Float
        if (t <= 66f) {
            red = 1f
            green = (0.39008158 * kotlin.math.ln(t.toDouble()) - 0.63184144).toFloat()
            blue = if (t <= 19f) 0f else
                (0.54320679 * kotlin.math.ln((t - 10f).toDouble()) - 1.19625409).toFloat()
        } else {
            red = (1.2929362 * (t - 60f).toDouble().pow(-0.13320476)).toFloat()
            green = (1.1298909 * (t - 60f).toDouble().pow(-0.07551485)).toFloat()
            blue = 1f
        }
        val safe = floatArrayOf(red, green, blue).map { it.coerceIn(0.15f, 1f) }
        val baseline = floatArrayOf(1f, 0.9313454f, 0.8715508f)
        return floatArrayOf(
            (safe[0] / baseline[0]).coerceIn(0.25f, 2f),
            (safe[1] / baseline[1] * (1f + tint * 0.22f)).coerceIn(0.25f, 2f),
            (safe[2] / baseline[2]).coerceIn(0.25f, 2f)
        )
    }

    private fun Double.pow(power: Double): Double = kotlin.math.exp(power * kotlin.math.ln(this))
}
