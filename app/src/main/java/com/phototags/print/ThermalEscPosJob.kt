package com.phototags.print

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import java.io.ByteArrayOutputStream

object ThermalEscPosJob {
    const val DELI_ES423_PRINT_WIDTH_DOTS = 384
    const val ESC_POS_80MM_PRINT_WIDTH_DOTS = 576
    const val DEFAULT_IMAGE_THRESHOLD = 148.0

    fun createTextTest(): ByteArray = ByteArrayOutputStream().use { output ->
        output.write(byteArrayOf(0x1B, 0x40))
        output.write(byteArrayOf(0x1B, 0x61, 0x01))
        output.write(byteArrayOf(0x1B, 0x45, 0x01))
        output.write("PHOTOTAGS\n".toByteArray(Charsets.US_ASCII))
        output.write(byteArrayOf(0x1B, 0x45, 0x00))
        output.write("Deli ES423 text test\n".toByteArray(Charsets.US_ASCII))
        output.write("------------------------\n".toByteArray(Charsets.US_ASCII))
        output.write("If you can read this,\n".toByteArray(Charsets.US_ASCII))
        output.write("USB ESC/POS text works.\n\n".toByteArray(Charsets.US_ASCII))
        output.write(byteArrayOf(0x1B, 0x61, 0x00))
        output.write("Black bar test:\n".toByteArray(Charsets.US_ASCII))
        output.write(createBlackBar())
        output.write(byteArrayOf(0x0A, 0x0A, 0x0A, 0x1D, 0x56, 0x42, 0x00))
        output.toByteArray()
    }

    fun createPictureTest(): ByteArray {
        val bitmap = Bitmap.createBitmap(DELI_ES423_PRINT_WIDTH_DOTS, 560, Bitmap.Config.ARGB_8888)
        return try {
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                textAlign = Paint.Align.CENTER
                typeface = android.graphics.Typeface.DEFAULT_BOLD
            }
            Canvas(bitmap).apply {
                drawColor(Color.WHITE)
                paint.color = Color.BLACK
                paint.textSize = 34f
                drawText("PHOTOTAGS", bitmap.width / 2f, 48f, paint)
                paint.textSize = 22f
                drawText("Deli ES423 Picture Test", bitmap.width / 2f, 82f, paint)

                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 4f
                drawRect(18f, 108f, bitmap.width - 18f, 392f, paint)

                paint.style = Paint.Style.FILL
                for (i in 0 until 10) {
                    val gray = 35 + i * 20
                    paint.color = Color.rgb(gray, gray, gray)
                    drawRect(32f + i * 32f, 124f, 62f + i * 32f, 180f, paint)
                }

                paint.color = Color.BLACK
                drawCircle(bitmap.width * 0.50f, 265f, 72f, paint)
                paint.color = Color.WHITE
                drawCircle(bitmap.width * 0.50f, 265f, 47f, paint)
                paint.color = Color.BLACK
                drawCircle(bitmap.width * 0.41f, 248f, 8f, paint)
                drawCircle(bitmap.width * 0.59f, 248f, 8f, paint)
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 5f
                drawArc(bitmap.width * 0.42f, 262f, bitmap.width * 0.58f, 322f, 20f, 140f, false, paint)

                paint.style = Paint.Style.FILL
                paint.color = Color.BLACK
                drawRect(48f, 420f, bitmap.width - 48f, 456f, paint)
                paint.color = Color.WHITE
                paint.textSize = 22f
                drawText("IMAGE OK", bitmap.width / 2f, 445f, paint)
                paint.color = Color.BLACK
                paint.textSize = 20f
                drawText("384-dot 48mm ESC/POS", bitmap.width / 2f, 500f, paint)
            }
            createImageJob(bitmap)
        } finally {
            bitmap.recycle()
        }
    }

    fun createImageJob(
        bitmap: Bitmap,
        printWidthDots: Int = DELI_ES423_PRINT_WIDTH_DOTS,
        threshold: Double = DEFAULT_IMAGE_THRESHOLD,
    ): ByteArray {
        val scaled = scaleToPrintWidth(bitmap, printWidthDots)
        val monochrome = ditherToMonochrome(scaled, threshold)
        return try {
            ByteArrayOutputStream().use { output ->
                output.write(byteArrayOf(0x1B, 0x40))
                output.write(byteArrayOf(0x1B, 0x61, 0x01))
                output.write(byteArrayOf(0x1B, 0x33, 24))
                writeBitImage(output, monochrome)
                output.write(byteArrayOf(0x1B, 0x32))
                output.write(byteArrayOf(0x0A, 0x0A, 0x0A, 0x1D, 0x56, 0x42, 0x00))
                output.toByteArray()
            }
        } finally {
            monochrome.recycle()
            if (scaled !== bitmap) scaled.recycle()
        }
    }

    private fun scaleToPrintWidth(bitmap: Bitmap, printWidthDots: Int): Bitmap {
        val targetWidth = printWidthDots.coerceAtLeast(64)
        val targetHeight = (bitmap.height * (targetWidth / bitmap.width.toFloat())).toInt().coerceAtLeast(1)
        val output = Bitmap.createBitmap(targetWidth, targetHeight, Bitmap.Config.ARGB_8888)
        Canvas(output).apply {
            drawColor(Color.WHITE)
            drawBitmap(bitmap, null, Rect(0, 0, targetWidth, targetHeight), Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
        }
        return output
    }

    private fun ditherToMonochrome(bitmap: Bitmap, threshold: Double): Bitmap {
        val width = bitmap.width
        val height = bitmap.height
        val output = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val currentErrors = DoubleArray(width + 2)
        val nextErrors = DoubleArray(width + 2)
        val pixels = IntArray(width)
        for (y in 0 until height) {
            bitmap.getPixels(pixels, 0, width, 0, y, width, 1)
            for (x in 0 until width) {
                val oldValue = (luma(pixels[x]) + currentErrors[x + 1]).coerceIn(0.0, 255.0)
                val newValue = if (oldValue < threshold) 0.0 else 255.0
                val error = oldValue - newValue
                val color = if (newValue == 0.0) Color.BLACK else Color.WHITE
                output.setPixel(x, y, color)
                currentErrors[x + 2] += error * 7.0 / 16.0
                nextErrors[x] += error * 3.0 / 16.0
                nextErrors[x + 1] += error * 5.0 / 16.0
                nextErrors[x + 2] += error * 1.0 / 16.0
            }
            java.util.Arrays.fill(currentErrors, 0.0)
            for (index in currentErrors.indices) {
                currentErrors[index] = nextErrors[index]
                nextErrors[index] = 0.0
            }
        }
        return output
    }

    private fun createBlackBar(): ByteArray {
        val bitmap = Bitmap.createBitmap(DELI_ES423_PRINT_WIDTH_DOTS, 48, Bitmap.Config.ARGB_8888)
        return try {
            Canvas(bitmap).apply {
                drawColor(Color.WHITE)
                drawRect(0f, 8f, bitmap.width.toFloat(), 40f, Paint().apply { color = Color.BLACK })
            }
            ByteArrayOutputStream().use { output ->
                output.write(byteArrayOf(0x1B, 0x33, 24))
                writeBitImage(output, bitmap)
                output.write(byteArrayOf(0x1B, 0x32))
                output.toByteArray()
            }
        } finally {
            bitmap.recycle()
        }
    }

    private fun writeBitImage(output: ByteArrayOutputStream, bitmap: Bitmap) {
        val width = bitmap.width
        val nL = width and 0xFF
        val nH = (width shr 8) and 0xFF
        val pixels = IntArray(width)
        var y = 0
        while (y < bitmap.height) {
            output.write(byteArrayOf(0x1B, 0x2A, 33, nL.toByte(), nH.toByte()))
            for (x in 0 until width) {
                for (band in 0 until 3) {
                    var value = 0
                    for (bit in 0 until 8) {
                        val py = y + band * 8 + bit
                        if (py < bitmap.height && isBlack(bitmap.getPixel(x, py))) {
                            value = value or (0x80 shr bit)
                        }
                    }
                    output.write(value)
                }
            }
            output.write(0x0A)
            y += 24
        }
    }

    @Suppress("unused")
    private fun rasterBytes(bitmap: Bitmap, bytesPerRow: Int): ByteArray {
        val output = ByteArray(bytesPerRow * bitmap.height)
        val pixels = IntArray(bitmap.width)
        for (y in 0 until bitmap.height) {
            bitmap.getPixels(pixels, 0, bitmap.width, 0, y, bitmap.width, 1)
            for (x in pixels.indices) {
                if (isBlack(pixels[x])) {
                    output[y * bytesPerRow + x / 8] = (output[y * bytesPerRow + x / 8].toInt() or (0x80 shr (x % 8))).toByte()
                }
            }
        }
        return output
    }

    private fun isBlack(color: Int): Boolean {
        return luma(color) < DEFAULT_IMAGE_THRESHOLD
    }

    private fun luma(color: Int): Int {
        val alpha = Color.alpha(color)
        if (alpha < 128) return 255
        val red = Color.red(color)
        val green = Color.green(color)
        val blue = Color.blue(color)
        return (red * 299 + green * 587 + blue * 114) / 1000
    }
}
