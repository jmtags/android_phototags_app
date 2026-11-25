package com.phototags.print

import android.graphics.*
import java.io.ByteArrayOutputStream
import com.phototags.NewspaperComposer
import com.phototags.AppDebugLog

/** Dedicated A4 output; existing Epson photo profiles are never used or modified. */
internal object NewspaperEpsonA4Job {
    fun create(page: Bitmap, jpeg: Boolean, monochrome: Boolean): ByteArray {
        AppDebugLog.log("PRINT", "Newspaper A4 driver v1: plain paper, 360 DPI, ${if (jpeg) "JPEG" else "RGB"}, 3 mm margins")
        val width = NewspaperEpsonA4Protocol.IMAGE_WIDTH
        val height = NewspaperEpsonA4Protocol.IMAGE_HEIGHT
        if (jpeg) {
            val fitted = NewspaperComposer.fit(page, width, height, monochrome)
            try {
                val data = ByteArrayOutputStream().use {
                    check(fitted.compress(Bitmap.CompressFormat.JPEG, 94, it))
                    it.toByteArray()
                }
                return NewspaperEpsonA4Protocol.createJpeg(data)
            } finally { fitted.recycle() }
        }
        // Render 32 rows at a time instead of allocating another full A4 raster bitmap.
        val band = Bitmap.createBitmap(width, 32, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(band)
        val paint = Paint(Paint.FILTER_BITMAP_FLAG).apply {
            if (monochrome) colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(0f) })
        }
        val scale = minOf(width.toFloat() / page.width, height.toFloat() / page.height)
        val left = (width - page.width * scale) / 2f
        val top = (height - page.height * scale) / 2f
        val pixels = IntArray(width)
        val row = ByteArray(width * 3)
        var bandStart = -1
        try {
            return NewspaperEpsonA4Protocol.createRgb { y ->
                val start = y / 32 * 32
                if (start != bandStart) {
                    bandStart = start
                    canvas.drawColor(Color.WHITE)
                    canvas.drawBitmap(page, null, RectF(left, top - start, left + page.width * scale,
                        top - start + page.height * scale), paint)
                }
                band.getPixels(pixels, 0, width, 0, y - start, width, 1)
                pixels.forEachIndexed { x, color ->
                    row[x * 3] = (color ushr 16).toByte()
                    row[x * 3 + 1] = (color ushr 8).toByte()
                    row[x * 3 + 2] = color.toByte()
                }
                row
            }
        } finally { band.recycle() }
    }
}
