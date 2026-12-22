package dev.iraerochrome.raw

/**
 * Decoder for the packed 12-bit CFA strip used by the current Ricoh GXR S10 samples.
 * Pixel pairs: p0 = b0 << 4 | b1 >> 4; p1 = (b1 & 0x0f) << 8 | b2.
 * The DNG container reader must supply a validated raw strip.
 */
object Packed12BitCfa {
    fun decode(strip: ByteArray, width: Int, height: Int): IntArray {
        require(width > 0 && height > 0) { "Invalid RAW dimensions" }
        require(width % 2 == 0) { "Packed 12-bit rows require an even width" }
        val expected = width.toLong() * height * 3L / 2L
        require(expected == strip.size.toLong()) {
            "Unexpected RAW strip size: expected $expected bytes, got ${strip.size}"
        }
        val pixels = IntArray(width * height)
        var src = 0
        var dst = 0
        while (src < strip.size) {
            val b0 = strip[src].toInt() and 0xff
            val b1 = strip[src + 1].toInt() and 0xff
            val b2 = strip[src + 2].toInt() and 0xff
            pixels[dst++] = (b0 shl 4) or (b1 ushr 4)
            pixels[dst++] = ((b1 and 0x0f) shl 8) or b2
            src += 3
        }
        return pixels
    }

    /** DNG CFA order, top-left to bottom-right: R, G / G, B. */
    val cfaRggb: IntArray = intArrayOf(0, 1, 1, 2)
}
