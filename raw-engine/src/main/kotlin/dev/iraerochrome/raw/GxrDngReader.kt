package dev.iraerochrome.raw

import kotlin.math.roundToInt

/**
 * Minimal, defensive TIFF/DNG reader for the Ricoh GXR S10 samples.
 *
 * Initial support is deliberately narrow: big-endian TIFF, uncompressed,
 * single-plane 12-bit CFA data stored in strips. It extracts sensor samples;
 * it does not yet demosaic or apply DNG color matrices.
 */
object GxrDngReader {
    data class RawImage(
        val width: Int,
        val height: Int,
        val bitsPerSample: Int,
        val compression: Int,
        val cfaPattern: IntArray,
        val blackLevel: Int,
        val whiteLevel: Int,
        val pixels: IntArray
    )

    private data class Entry(val type: Int, val count: Long, val valueField: Int)
    private data class Ifd(val entries: Map<Int, Entry>, val nextIfd: Long)

    private const val TAG_WIDTH = 256
    private const val TAG_HEIGHT = 257
    private const val TAG_BITS = 258
    private const val TAG_COMPRESSION = 259
    private const val TAG_PHOTOMETRIC = 262
    private const val TAG_STRIP_OFFSETS = 273
    private const val TAG_SAMPLES = 277
    private const val TAG_ROWS_PER_STRIP = 278
    private const val TAG_STRIP_COUNTS = 279
    private const val TAG_SUB_IFDS = 330
    private const val TAG_CFA_REPEAT = 33421
    private const val TAG_CFA_PATTERN = 33422
    private const val TAG_BLACK_LEVEL = 50714
    private const val TAG_WHITE_LEVEL = 50717
    private const val PHOTOMETRIC_CFA = 32803

    fun read(bytes: ByteArray): RawImage {
        require(bytes.size >= 8) { "File is too short to be a TIFF/DNG" }
        require(bytes[0] == 'M'.code.toByte() && bytes[1] == 'M'.code.toByte()) {
            "Only big-endian TIFF is supported by the initial GXR reader"
        }
        require(u16(bytes, 2) == 42) { "Invalid TIFF magic number" }

        val firstIfd = u32(bytes, 4)
        val main = readIfd(bytes, firstIfd)
        val candidates = mutableListOf<Ifd>()
        candidates += main
        val subIfdEntry = main.entries[TAG_SUB_IFDS]
        if (subIfdEntry != null) {
            values(bytes, subIfdEntry).forEach { offset ->
                if (offset != 0L) candidates += readIfd(bytes, offset)
            }
        }

        val raw = candidates.firstOrNull {
            scalar(bytes, it, TAG_PHOTOMETRIC, -1) == PHOTOMETRIC_CFA.toLong()
        } ?: throw IllegalArgumentException("No CFA RAW image IFD found")

        val width = requiredInt(bytes, raw, TAG_WIDTH)
        val height = requiredInt(bytes, raw, TAG_HEIGHT)
        val bits = requiredInt(bytes, raw, TAG_BITS)
        val compression = scalar(bytes, raw, TAG_COMPRESSION, 1L).toInt()
        val samples = scalar(bytes, raw, TAG_SAMPLES, 1L).toInt()
        require(width > 0 && height > 0) { "Invalid RAW dimensions" }
        require(bits == 12) { "Unsupported GXR RAW bit depth: $bits" }
        require(compression == 1) { "Unsupported RAW compression: $compression" }
        require(samples == 1) { "Only single-plane CFA RAW is supported" }

        val repeat = raw.entries[TAG_CFA_REPEAT]
            ?: throw IllegalArgumentException("Missing CFA repeat dimensions")
        require(values(bytes, repeat).take(2) == listOf(2L, 2L)) {
            "Only a 2x2 CFA pattern is supported"
        }
        val cfa = raw.entries[TAG_CFA_PATTERN]
            ?.let { values(bytes, it).map { v -> v.toInt() }.toIntArray() }
            ?: throw IllegalArgumentException("Missing CFA pattern")
        require(cfa.size == 4) { "Expected four CFA pattern entries" }

        val offsets = raw.entries[TAG_STRIP_OFFSETS]
            ?.let { values(bytes, it) } ?: throw IllegalArgumentException("Missing strip offsets")
        val counts = raw.entries[TAG_STRIP_COUNTS]
            ?.let { values(bytes, it) } ?: throw IllegalArgumentException("Missing strip byte counts")
        require(offsets.isNotEmpty() && offsets.size == counts.size) {
            "Strip offset/count arrays do not match"
        }

        val rowsPerStrip = scalar(bytes, raw, TAG_ROWS_PER_STRIP, height.toLong())
            .coerceAtLeast(1L).coerceAtMost(height.toLong()).toInt()
        val packed = ByteArray(width * height * 3 / 2)
        var dest = 0
        var rowsCopied = 0
        for (i in offsets.indices) {
            val rows = minOf(rowsPerStrip, height - rowsCopied)
            require(rows > 0) { "More strips than image rows" }
            val expected = width.toLong() * rows * 3L / 2L
            require(counts[i] == expected) {
                "Unexpected strip $i size: expected $expected bytes, got ${counts[i]}"
            }
            val start = offsets[i]
            val end = start + counts[i]
            require(start >= 0 && end <= bytes.size.toLong()) { "RAW strip $i is outside the file" }
            val length = counts[i].toInt()
            bytes.copyInto(packed, dest, start.toInt(), start.toInt() + length)
            dest += length
            rowsCopied += rows
        }
        require(rowsCopied == height && dest == packed.size) {
            "RAW strips cover $rowsCopied of $height rows"
        }

        val pixels = Packed12BitCfa.decode(packed, width, height)
        val black = raw.entries[TAG_BLACK_LEVEL]?.let { values(bytes, it).firstOrNull()?.toInt() } ?: 0
        val white = raw.entries[TAG_WHITE_LEVEL]?.let { values(bytes, it).firstOrNull()?.toInt() } ?: 4095
        require(black >= 0 && white > black) { "Invalid DNG black/white levels" }

        return RawImage(width, height, bits, compression, cfa, black, white, pixels)
    }

    private fun readIfd(b: ByteArray, offset: Long): Ifd {
        require(offset >= 8 && offset + 2 <= b.size) { "IFD offset outside file" }
        val count = u16(b, offset.toInt())
        val start = offset.toInt() + 2
        require(start.toLong() + count * 12L + 4L <= b.size) { "Truncated IFD" }
        val entries = LinkedHashMap<Int, Entry>()
        repeat(count) { i ->
            val p = start + i * 12
            val tag = u16(b, p)
            entries[tag] = Entry(u16(b, p + 2), u32(b, p + 4), p + 8)
        }
        return Ifd(entries, u32(b, start + count * 12))
    }

    private fun scalar(b: ByteArray, ifd: Ifd, tag: Int, default: Long): Long =
        ifd.entries[tag]?.let { values(b, it).firstOrNull() } ?: default

    private fun requiredInt(b: ByteArray, ifd: Ifd, tag: Int): Int {
        val value = scalar(b, ifd, tag, -1)
        require(value in 1..Int.MAX_VALUE.toLong()) { "Missing or invalid TIFF tag $tag" }
        return value.toInt()
    }

    private fun values(b: ByteArray, e: Entry): List<Long> {
        val unit = when (e.type) {
            1, 2, 6, 7 -> 1
            3, 8 -> 2
            4, 9 -> 4
            5, 10 -> 8
            else -> throw IllegalArgumentException("Unsupported TIFF field type ${e.type}")
        }
        require(e.count <= Int.MAX_VALUE) { "TIFF field is too large" }
        val total = e.count * unit
        val p = if (total <= 4) e.valueField else u32(b, e.valueField).toInt()
        require(p >= 0 && p.toLong() + total <= b.size) { "TIFF field points outside file" }
        return List(e.count.toInt()) { i ->
            val at = p + i * unit
            when (e.type) {
                5 -> {
                    val numerator = u32(b, at)
                    val denominator = u32(b, at + 4)
                    require(denominator != 0L) { "TIFF rational has a zero denominator" }
                    (numerator.toDouble() / denominator.toDouble()).roundToInt().toLong()
                }
                10 -> {
                    val numerator = s32(b, at)
                    val denominator = s32(b, at + 4)
                    require(denominator != 0) { "TIFF signed rational has a zero denominator" }
                    (numerator.toDouble() / denominator.toDouble()).roundToInt().toLong()
                }
                else -> when (unit) {
                    1 -> b[at].toInt() and 0xff
                    2 -> u16(b, at)
                    else -> u32(b, at)
                }.toLong()
            }
        }
    }

    private fun s32(b: ByteArray, p: Int): Int = u32(b, p).toInt()

    private fun u16(b: ByteArray, p: Int): Int {
        require(p >= 0 && p + 2 <= b.size) { "Unexpected end of TIFF data" }
        return ((b[p].toInt() and 0xff) shl 8) or (b[p + 1].toInt() and 0xff)
    }

    private fun u32(b: ByteArray, p: Int): Long {
        require(p >= 0 && p + 4 <= b.size) { "Unexpected end of TIFF data" }
        return ((b[p].toLong() and 0xff) shl 24) or
            ((b[p + 1].toLong() and 0xff) shl 16) or
            ((b[p + 2].toLong() and 0xff) shl 8) or
            (b[p + 3].toLong() and 0xff)
    }
}
