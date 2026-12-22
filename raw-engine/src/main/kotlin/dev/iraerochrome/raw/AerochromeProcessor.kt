package dev.iraerochrome.raw

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Selective false-colour rendering for Ricoh GXR S10 infrared captures.
 *
 * The first pass used a mild global RGB matrix. This version targets the
 * yellow-green through green foliage hues specifically, moving them into the
 * red/magenta Aerochrome palette while leaving unrelated hues substantially
 * intact. It remains a display-referred emulation, not spectral reconstruction.
 */
object AerochromeProcessor {
    enum class CaptureProfile(val label: String) {
        FULL_SPECTRUM("Full spectrum · no external filter"),
        YELLOW_12("Tiffen Yellow 12"),
        FOTGA_IR_PASS("Fotga IR-pass")
    }

    private data class ProfileTuning(
        val greenStart: Float,
        val greenEnd: Float,
        val targetHue: Float,
        val saturationBoost: Float,
        val minimumSaturation: Float
    )

    private fun tuning(profile: CaptureProfile): ProfileTuning = when (profile) {
        CaptureProfile.FULL_SPECTRUM ->
            ProfileTuning(34f, 166f, 330f, 1.42f, 0.68f)
        CaptureProfile.YELLOW_12 ->
            ProfileTuning(26f, 154f, 334f, 1.35f, 0.64f)
        CaptureProfile.FOTGA_IR_PASS ->
            ProfileTuning(42f, 174f, 326f, 1.48f, 0.72f)
    }

    private data class Hsv(val h: Float, val s: Float, val v: Float)

    private fun rgbToHsv(r: Float, g: Float, b: Float): Hsv {
        val high = max(r, max(g, b))
        val low = min(r, min(g, b))
        val delta = high - low
        val hue = when {
            delta == 0f -> 0f
            high == r -> 60f * (((g - b) / delta) % 6f)
            high == g -> 60f * (((b - r) / delta) + 2f)
            else -> 60f * (((r - g) / delta) + 4f)
        }.let { if (it < 0f) it + 360f else it }
        return Hsv(hue, if (high == 0f) 0f else delta / high, high)
    }

    private fun hsvToRgb(hsv: Hsv): Triple<Float, Float, Float> {
        val h = ((hsv.h % 360f) + 360f) % 360f
        val c = hsv.v * hsv.s
        val x = c * (1f - abs((h / 60f) % 2f - 1f))
        val m = hsv.v - c
        val rgb = when {
            h < 60f -> Triple(c, x, 0f)
            h < 120f -> Triple(x, c, 0f)
            h < 180f -> Triple(0f, c, x)
            h < 240f -> Triple(0f, x, c)
            h < 300f -> Triple(x, 0f, c)
            else -> Triple(c, 0f, x)
        }
        return Triple(rgb.first + m, rgb.second + m, rgb.third + m)
    }

    private fun smoothstep(edge0: Float, edge1: Float, value: Float): Float {
        val t = ((value - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    private fun hueWeight(hue: Float, start: Float, end: Float): Float {
        val rising = smoothstep(start, start + 18f, hue)
        val falling = 1f - smoothstep(end - 18f, end, hue)
        return min(rising, falling)
    }

    private fun hueDistance(a: Float, b: Float): Float {
        val d = abs(a - b) % 360f
        return min(d, 360f - d)
    }

    /** Returns a new ARGB pixel array; source pixels are never modified. */
    fun apply(source: IntArray, profile: CaptureProfile, strength: Int): IntArray {
        val amount = strength.coerceIn(0, 100) / 100f
        if (amount == 0f) return source.copyOf()
        val p = tuning(profile)

        return IntArray(source.size) { index ->
            val pixel = source[index]
            val r = ((pixel ushr 16) and 0xff) / 255f
            val g = ((pixel ushr 8) and 0xff) / 255f
            val b = (pixel and 0xff) / 255f
            val hsv = rgbToHsv(r, g, b)

            // Suppress near-neutral pixels; only chromatic vegetation-like hues move.
            val chromaGate = smoothstep(0.10f, 0.30f, hsv.s)
            val vegetationMask = hueWeight(hsv.h, p.greenStart, p.greenEnd) * chromaGate
            val blend = (vegetationMask * amount).coerceIn(0f, 1f)

            val hueDelta = ((p.targetHue - hsv.h + 540f) % 360f) - 180f
            val shiftedHue = (hsv.h + hueDelta * blend + 360f) % 360f
            val boostedSaturation = min(1f, max(hsv.s, p.minimumSaturation) * p.saturationBoost)
            val outSaturation = hsv.s + (boostedSaturation - hsv.s) * blend
            val rgb = hsvToRgb(Hsv(shiftedHue, outSaturation, hsv.v))

            val a = pixel and -0x1000000
            a or ((rgb.first * 255f).roundToInt().coerceIn(0, 255) shl 16) or
                ((rgb.second * 255f).roundToInt().coerceIn(0, 255) shl 8) or
                (rgb.third * 255f).roundToInt().coerceIn(0, 255)
        }
    }
}
