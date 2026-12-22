package dev.iraerochrome.raw

import kotlin.math.roundToInt

/**
 * First-pass Aerochrome-inspired false-colour rendering.
 *
 * This is a display-referred channel mix applied after LibRaw's camera-aware
 * DNG rendering. It is intentionally editable and does not pretend to recover
 * spectral bands that a Bayer sensor did not record.
 */
object AerochromeProcessor {
    enum class CaptureProfile(val label: String) {
        FULL_SPECTRUM("Full spectrum · no external filter"),
        YELLOW_12("Tiffen Yellow 12"),
        FOTGA_IR_PASS("Fotga IR-pass")
    }

    private data class Matrix(
        val rr: Float, val rg: Float, val rb: Float,
        val gr: Float, val gg: Float, val gb: Float,
        val br: Float, val bg: Float, val bb: Float
    )

    private fun matrix(profile: CaptureProfile): Matrix = when (profile) {
        // Green foliage is moved toward Aerochrome red; red tones move toward green.
        CaptureProfile.FULL_SPECTRUM -> Matrix(
            0.10f, 1.00f, 0.04f,
            0.92f, 0.08f, 0.02f,
            0.03f, 0.18f, 0.79f
        )
        CaptureProfile.YELLOW_12 -> Matrix(
            0.04f, 1.02f, 0.02f,
            0.80f, 0.18f, 0.02f,
            0.02f, 0.12f, 0.86f
        )
        CaptureProfile.FOTGA_IR_PASS -> Matrix(
            0.18f, 0.92f, 0.05f,
            0.86f, 0.12f, 0.02f,
            0.06f, 0.20f, 0.74f
        )
    }

    /** Returns a new ARGB pixel array; source pixels are never modified. */
    fun apply(
        source: IntArray,
        profile: CaptureProfile,
        strength: Int
    ): IntArray {
        val amount = strength.coerceIn(0, 100) / 100f
        if (amount == 0f) return source.copyOf()
        val m = matrix(profile)
        return IntArray(source.size) { index ->
            val pixel = source[index]
            val r = ((pixel ushr 16) and 0xff) / 255f
            val g = ((pixel ushr 8) and 0xff) / 255f
            val b = (pixel and 0xff) / 255f

            val mixedR = (m.rr * r + m.rg * g + m.rb * b).coerceIn(0f, 1f)
            val mixedG = (m.gr * r + m.gg * g + m.gb * b).coerceIn(0f, 1f)
            val mixedB = (m.br * r + m.bg * g + m.bb * b).coerceIn(0f, 1f)

            val outR = (r + (mixedR - r) * amount).coerceIn(0f, 1f)
            val outG = (g + (mixedG - g) * amount).coerceIn(0f, 1f)
            val outB = (b + (mixedB - b) * amount).coerceIn(0f, 1f)
            val a = pixel and -0x1000000
            a or
                (outR * 255f).roundToInt().coerceIn(0, 255) shl 16 or
                (outG * 255f).roundToInt().coerceIn(0, 255) shl 8 or
                (outB * 255f).roundToInt().coerceIn(0, 255)
        }
    }
}
