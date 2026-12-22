package dev.iraerochrome.raw

import android.graphics.Bitmap

/** Kotlin boundary around the native LibRaw decoder. */
object LibRawDecoder {
    init { System.loadLibrary("iraerochrome") }

    /** Decode a local DNG into an ARGB_8888 bitmap, or return null on failure. */
    external fun nativeDecodeToBitmap(path: String): Bitmap?
}
