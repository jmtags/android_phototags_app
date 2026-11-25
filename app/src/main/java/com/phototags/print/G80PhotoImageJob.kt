package com.phototags.print

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect

internal object G80PhotoImageJob {
    fun create(bitmap: Bitmap, printWidth: Int, tone: G80PhotoTone): ByteArray {
        val width = printWidth.coerceIn(64, 576)
        val height = (bitmap.height * (width / bitmap.width.toFloat())).toInt().coerceAtLeast(1)
        require(height <= 65535) { "The receipt is too long for a single G80 raster image." }
        val scaled = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        return try {
            Canvas(scaled).apply {
                drawColor(Color.WHITE)
                drawBitmap(bitmap, null, Rect(0, 0, width, height), Paint(Paint.FILTER_BITMAP_FLAG))
            }
            val pixels = IntArray(width * height)
            scaled.getPixels(pixels, 0, width, 0, 0, width, height)
            G80PhotoRaster.encode(pixels, width, height, tone)
        } finally {
            scaled.recycle()
        }
    }
}
