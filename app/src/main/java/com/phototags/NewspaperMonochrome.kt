package com.phototags

import android.graphics.Bitmap
import android.graphics.ColorMatrixColorFilter
import kotlin.math.roundToInt

/** The same luminance weights are used for the live canvas and final newspaper pixels. */
internal object NewspaperMonochrome {
    private const val RED = 0.213f
    private const val GREEN = 0.715f
    private const val BLUE = 0.072f

    fun previewFilter() = ColorMatrixColorFilter(floatArrayOf(
        RED, GREEN, BLUE, 0f, 0f,
        RED, GREEN, BLUE, 0f, 0f,
        RED, GREEN, BLUE, 0f, 0f,
        0f, 0f, 0f, 1f, 0f,
    ))

    fun argb(pixel: Int): Int {
        val value = (((pixel ushr 16) and 255) * RED + ((pixel ushr 8) and 255) * GREEN +
            (pixel and 255) * BLUE).roundToInt().coerceIn(0, 255)
        return (pixel and -0x1000000) or (value shl 16) or (value shl 8) or value
    }

    /** Use a small strip buffer; avoid allocating a second full-resolution A4 bitmap. */
    fun applyTo(bitmap: Bitmap) {
        require(bitmap.isMutable)
        val pixels = IntArray(bitmap.width * minOf(32, bitmap.height))
        var top = 0
        while (top < bitmap.height) {
            val rows = minOf(32, bitmap.height - top)
            bitmap.getPixels(pixels, 0, bitmap.width, 0, top, bitmap.width, rows)
            for (index in 0 until bitmap.width * rows) pixels[index] = argb(pixels[index])
            bitmap.setPixels(pixels, 0, bitmap.width, 0, top, bitmap.width, rows)
            top += rows
        }
    }
}
