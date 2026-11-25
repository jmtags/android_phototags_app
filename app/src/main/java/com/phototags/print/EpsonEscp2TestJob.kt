package com.phototags.print

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets
import kotlin.math.pow
import kotlin.math.roundToInt

object EpsonEscp2TestJob {
    data class Placement(
        val xOffsetInches: Float = 0f,
        val yOffsetInches: Float = 0f,
    ) {
        fun xOffsetDots(dpi: Int): Int = (xOffsetInches * dpi).roundToInt()

        fun yOffsetDots(dpi: Int): Int = (yOffsetInches * dpi).roundToInt()
    }

    fun createTextTest(): ByteArray = ByteArrayOutputStream().apply {
        write(byteArrayOf(ESC, '@'.code.toByte()))
        write(byteArrayOf(ESC, '2'.code.toByte()))
        writeAscii("PhotoTags Epson L18050 USB text test\r\n")
        writeAscii("If you can read this, ESC/P2 text printing works.\r\n")
        writeAscii("Next test: Epson picture pattern.\r\n")
        writeAscii("\r\n\r\n")
        write(FF.toInt())
    }.toByteArray()

    fun createPictureTest(): ByteArray {
        val bitmap = Bitmap.createBitmap(576, 384, Bitmap.Config.ARGB_8888)
        Canvas(bitmap).apply {
            drawColor(Color.WHITE)
            val paint = Paint().apply {
                color = Color.BLACK
                textSize = 34f
                typeface = android.graphics.Typeface.DEFAULT_BOLD
            }
            drawText("PhotoTags", 36f, 64f, paint)
            paint.textSize = 22f
            paint.typeface = android.graphics.Typeface.DEFAULT
            drawText("Epson L18050 raster picture test", 36f, 104f, paint)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 5f
            drawRect(36f, 136f, 540f, 334f, paint)
            drawCircle(154f, 235f, 70f, paint)
            drawLine(260f, 170f, 500f, 300f, paint)
            drawLine(500f, 170f, 260f, 300f, paint)
            paint.style = Paint.Style.FILL
            for (i in 0 until 8) {
                val shade = 40 + i * 24
                paint.color = Color.rgb(shade, shade, shade)
                drawRect(42f + i * 60f, 346f, 92f + i * 60f, 376f, paint)
            }
        }
        return try {
            createEscprJpegImageJob(bitmap, "admin-test", EPSON_QUALITY_HIGH)
        } finally {
            bitmap.recycle()
        }
    }

    fun createL3210JpegPictureTest(): ByteArray {
        val bitmap = Bitmap.createBitmap(480, 320, Bitmap.Config.ARGB_8888)
        Canvas(bitmap).apply {
            drawColor(Color.WHITE)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.BLACK
                textSize = 34f
                typeface = android.graphics.Typeface.DEFAULT_BOLD
            }
            drawText("PhotoTags", 34f, 58f, paint)
            paint.textSize = 20f
            paint.typeface = android.graphics.Typeface.DEFAULT
            drawText("Epson L3210 RGB image test", 34f, 92f, paint)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 5f
            drawRect(34f, 120f, 446f, 262f, paint)
            paint.style = Paint.Style.FILL
            paint.color = Color.rgb(235, 44, 82)
            drawCircle(116f, 192f, 44f, paint)
            paint.color = Color.rgb(26, 160, 94)
            drawRect(190f, 148f, 282f, 236f, paint)
            paint.color = Color.rgb(46, 104, 230)
            drawLine(332f, 150f, 420f, 238f, paint)
            paint.strokeWidth = 12f
            drawLine(420f, 150f, 332f, 238f, paint)
            paint.strokeWidth = 1f
            paint.color = Color.BLACK
            drawText("If this is an image, RGB ESC/P-R works.", 34f, 298f, paint)
        }
        return try {
            createL3210RasterJob(bitmap, EPSON_QUALITY_HIGH, borderless = true)
        } finally {
            bitmap.recycle()
        }
    }

    fun createL3210ImageJob(
        bitmap: Bitmap,
        label: String = "",
        photoPrintSpeed: CanonBjRaster3TestJob.PhotoPrintSpeed = CanonBjRaster3TestJob.DEFAULT_PHOTO_PRINT_SPEED,
        placement: Placement = Placement(),
        borderless: Boolean = true,
    ): ByteArray {
        // Saved downloads retain landscape orientation; fresh print pages are
        // already rotated into the portrait paper feed by the composer.
        val portrait = if (bitmap.width > bitmap.height) Bitmap.createBitmap(
            bitmap, 0, 0, bitmap.width, bitmap.height,
            android.graphics.Matrix().apply { postRotate(90f) }, true,
        ) else bitmap
        return try {
            createL3210RasterJob(portrait, epsonEscprQuality(photoPrintSpeed), borderless, placement)
        } finally {
            if (portrait !== bitmap) portrait.recycle()
        }
    }

    private fun createL3210RasterJob(
        bitmap: Bitmap,
        quality: Byte,
        borderless: Boolean,
        placement: Placement = Placement(),
    ): ByteArray {
        val profile = EpsonL3210RasterJob.profile(quality.toInt(), borderless)
        val destination = EpsonL3210PagePlacement.place(
            sourceWidth = bitmap.width,
            sourceHeight = bitmap.height,
            pageWidthDots = profile.pageWidthDots,
            pageHeightDots = profile.pageHeightDots,
            dpi = profile.dpi,
            margins = EpsonL3210PagePlacement.Margins(
                profile.marginDots.toDouble(), profile.marginDots.toDouble(),
                profile.marginDots.toDouble(), profile.marginDots.toDouble(),
            ),
            xOffsetInches = placement.xOffsetInches.toDouble(),
            yOffsetInches = placement.yOffsetInches.toDouble(),
        )
        // Render small bands instead of allocating an entire 720-DPI ARGB page.
        val bandHeight = 32
        val band = Bitmap.createBitmap(profile.imageWidth, bandHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(band)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        val pixels = IntArray(profile.imageWidth)
        return try {
            EpsonL3210RasterJob.create(quality = quality.toInt(), borderless = borderless) { y ->
                val bandY = y % bandHeight
                if (bandY == 0) {
                    canvas.drawColor(Color.WHITE)
                    val top = destination.top - profile.marginDots - y
                    val left = destination.left - profile.marginDots
                    canvas.drawBitmap(bitmap, null, RectF(
                        left.toFloat(), top.toFloat(),
                        (left + destination.width).toFloat(), (top + destination.height).toFloat(),
                    ), paint)
                }
                band.getPixels(pixels, 0, profile.imageWidth, 0, bandY, profile.imageWidth, 1)
                ByteArray(profile.imageWidth * 3).apply {
                    for (x in pixels.indices) {
                        val pixel = pixels[x]
                        val alpha = Color.alpha(pixel)
                        this[x * 3] = blendWithWhite(Color.red(pixel), alpha).toByte()
                        this[x * 3 + 1] = blendWithWhite(Color.green(pixel), alpha).toByte()
                        this[x * 3 + 2] = blendWithWhite(Color.blue(pixel), alpha).toByte()
                    }
                }
            }
        } finally {
            band.recycle()
        }
    }

    fun createEscprRgbBorderlessEdgeTest(
        label: String = "borderless-edge-test",
        borderless: Boolean = true,
    ): ByteArray {
        val bitmap = Bitmap.createBitmap(EPSON_4X6_WIDTH_DOTS, EPSON_4X6_HEIGHT_DOTS, Bitmap.Config.ARGB_8888)
        Canvas(bitmap).apply {
            drawColor(Color.rgb(245, 70, 72))
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
            }
            paint.color = Color.rgb(34, 110, 245)
            drawRect(0f, 0f, width.toFloat(), 220f, paint)
            paint.color = Color.rgb(26, 180, 118)
            drawRect(0f, (height - 220).toFloat(), width.toFloat(), height.toFloat(), paint)
            paint.color = Color.rgb(250, 207, 56)
            drawRect(0f, 0f, 220f, height.toFloat(), paint)
            paint.color = Color.rgb(30, 30, 34)
            drawRect((width - 220).toFloat(), 0f, width.toFloat(), height.toFloat(), paint)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 22f
            paint.color = Color.BLACK
            drawRect(11f, 11f, width - 11f, height - 11f, paint)
            paint.style = Paint.Style.FILL
            paint.textSize = 74f
            paint.typeface = android.graphics.Typeface.DEFAULT_BOLD
            paint.color = Color.WHITE
            drawText("4R BORDERLESS EDGE TEST", 280f, height / 2f - 40f, paint)
            paint.textSize = 44f
            drawText(if (borderless) "Borderless ON" else "Borderless OFF", 480f, height / 2f + 35f, paint)
        }
        return try {
            createEscprRgbImageJob(
                bitmap = bitmap,
                label = label,
                photoPrintSpeed = CanonBjRaster3TestJob.PhotoPrintSpeed.BEST,
                placement = Placement(),
                borderless = borderless,
            )
        } finally {
            bitmap.recycle()
        }
    }

    fun createL18050JpegBorderlessEdgeTest(
        label: String = "l18050-jpeg-borderless-edge-test",
        borderless: Boolean = true,
    ): ByteArray {
        val pageBitmap = Bitmap.createBitmap(EPSON_PHOTO_WIDTH_DOTS, EPSON_PHOTO_HEIGHT_DOTS, Bitmap.Config.ARGB_8888)
        Canvas(pageBitmap).apply {
            drawColor(Color.rgb(245, 70, 72))
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
            }
            paint.color = Color.rgb(34, 110, 245)
            drawRect(0f, 0f, width.toFloat(), 110f, paint)
            paint.color = Color.rgb(26, 180, 118)
            drawRect(0f, (height - 110).toFloat(), width.toFloat(), height.toFloat(), paint)
            paint.color = Color.rgb(250, 207, 56)
            drawRect(0f, 0f, 110f, height.toFloat(), paint)
            paint.color = Color.rgb(30, 30, 34)
            drawRect((width - 110).toFloat(), 0f, width.toFloat(), height.toFloat(), paint)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 12f
            paint.color = Color.BLACK
            drawRect(6f, 6f, width - 6f, height - 6f, paint)
            paint.style = Paint.Style.FILL
            paint.textSize = 38f
            paint.typeface = android.graphics.Typeface.DEFAULT_BOLD
            paint.color = Color.WHITE
            drawText("4R EDGE TEST", 220f, height / 2f - 25f, paint)
            paint.textSize = 25f
            drawText(if (borderless) "Borderless ON" else "Borderless OFF", 260f, height / 2f + 25f, paint)
        }
        val transferBitmap = createL18050JpegTransferBitmap(pageBitmap, borderless)
        return try {
            createEscprJpegImageJob(transferBitmap, label, EPSON_QUALITY_HIGH, borderless)
        } finally {
            if (transferBitmap !== pageBitmap) transferBitmap.recycle()
            pageBitmap.recycle()
        }
    }

    fun createL18050RgbImageJob(
        bitmap: Bitmap,
        label: String = "",
        photoPrintSpeed: CanonBjRaster3TestJob.PhotoPrintSpeed = CanonBjRaster3TestJob.DEFAULT_PHOTO_PRINT_SPEED,
        placement: Placement = Placement(),
        borderless: Boolean = true,
    ): ByteArray = createEscprRgbImageJob(
        bitmap = bitmap,
        label = label,
        photoPrintSpeed = photoPrintSpeed,
        placement = placement,
        borderless = borderless,
    )

    fun createEscp2BitImagePictureTest(
        mode: CanonBjRaster3TestJob.ImageMode = CanonBjRaster3TestJob.ImageMode.COLOR,
        paperSize: CanonBjRaster3TestJob.PaperSize = CanonBjRaster3TestJob.PaperSize.PHOTO_4R,
        mediaType: CanonBjRaster3TestJob.MediaType = CanonBjRaster3TestJob.MediaType.GLOSSY_PHOTO,
        photoPrintSpeed: CanonBjRaster3TestJob.PhotoPrintSpeed = CanonBjRaster3TestJob.DEFAULT_PHOTO_PRINT_SPEED,
        colorBrightness: Int = CanonBjRaster3TestJob.DEFAULT_COLOR_BRIGHTNESS,
        colorVibrance: Int = CanonBjRaster3TestJob.DEFAULT_COLOR_VIBRANCE,
        colorContrast: Int = CanonBjRaster3TestJob.DEFAULT_COLOR_CONTRAST,
    ): ByteArray {
        val bitmap = Bitmap.createBitmap(360, 240, Bitmap.Config.ARGB_8888)
        Canvas(bitmap).apply {
            drawColor(Color.WHITE)
            val paint = Paint().apply {
                color = Color.BLACK
                textSize = 28f
                typeface = android.graphics.Typeface.DEFAULT_BOLD
            }
            drawText("PhotoTags", 28f, 48f, paint)
            paint.textSize = 18f
            paint.typeface = android.graphics.Typeface.DEFAULT
            drawText("Epson L121 ESC/P2 image test", 28f, 78f, paint)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 4f
            drawRect(28f, 100f, 332f, 208f, paint)
            drawCircle(102f, 154f, 36f, paint)
            drawLine(170f, 116f, 304f, 192f, paint)
            drawLine(304f, 116f, 170f, 192f, paint)
            paint.style = Paint.Style.FILL
            paint.color = Color.RED
            drawRect(32f, 218f, 116f, 238f, paint)
            paint.color = Color.GREEN
            drawRect(138f, 218f, 222f, 238f, paint)
            paint.color = Color.BLUE
            drawRect(244f, 218f, 328f, 238f, paint)
        }
        return try {
            createEscp2BitImageJob(
                bitmap,
                mode = mode,
                paperSize = paperSize,
                mediaType = mediaType,
                photoPrintSpeed = photoPrintSpeed,
                colorBrightness = colorBrightness,
                colorVibrance = colorVibrance,
                colorContrast = colorContrast,
                targetWidthDots = 360,
                maxHeightDots = 720,
            )
        } finally {
            bitmap.recycle()
        }
    }

    fun createRecoveryCommand(): ByteArray = ByteArrayOutputStream().apply {
        write(ESCPR_END_PAGE)
        write(ESCPR_END_JOB)
        write(INIT_PRINTER)
        write(ENTER_REMOTE_MODE)
        write(REMOTE_JOB_END)
        write(EXIT_REMOTE_MODE)
        write(INIT_PRINTER)
    }.toByteArray()

    fun createMonochromeImageJob(
        bitmap: Bitmap,
        label: String = "",
        photoPrintSpeed: CanonBjRaster3TestJob.PhotoPrintSpeed = CanonBjRaster3TestJob.DEFAULT_PHOTO_PRINT_SPEED,
        placement: Placement = Placement(),
        borderless: Boolean = true,
    ): ByteArray {
        val pageBitmap = placeBitmapOnEpsonPage(
            bitmap = bitmap,
            targetWidth = EPSON_PHOTO_WIDTH_DOTS,
            targetHeight = EPSON_PHOTO_HEIGHT_DOTS,
            targetDpi = EPSON_L18050_JPEG_DPI,
            placement = placement,
        )
        val transferBitmap = createL18050JpegTransferBitmap(pageBitmap, borderless)
        return try {
            createEscprJpegImageJob(transferBitmap, label, epsonEscprQuality(photoPrintSpeed), borderless)
        } finally {
            if (transferBitmap !== pageBitmap) transferBitmap.recycle()
            pageBitmap.recycle()
        }
    }

    fun createEscprRgbImageJob(
        bitmap: Bitmap,
        label: String = "",
        photoPrintSpeed: CanonBjRaster3TestJob.PhotoPrintSpeed = CanonBjRaster3TestJob.DEFAULT_PHOTO_PRINT_SPEED,
        placement: Placement = Placement(),
        borderless: Boolean = true,
    ): ByteArray {
        val targetWidth = EPSON_4X6_WIDTH_DOTS
        val targetHeight = EPSON_4X6_HEIGHT_DOTS
        val scaled = placeBitmapOnEpsonPage(
            bitmap = bitmap,
            targetWidth = targetWidth,
            targetHeight = targetHeight,
            targetDpi = EPSON_ESCPR_DPI,
            placement = placement.copy(xOffsetInches = 0f, yOffsetInches = 0f),
        )
        return try {
            val xOffsetDots = placement.xOffsetDots(EPSON_ESCPR_DPI)
            val yOffsetDots = placement.yOffsetDots(EPSON_ESCPR_DPI)
            createEscprRgbImageJob(
                bitmap = scaled,
                label = label,
                quality = epsonEscprQuality(photoPrintSpeed),
                pageWidthDots = EPSON_4X6_WIDTH_DOTS,
                pageHeightDots = EPSON_4X6_HEIGHT_DOTS,
                xOffsetDots = xOffsetDots,
                yOffsetDots = yOffsetDots,
                borderless = borderless,
            )
        } finally {
            scaled.recycle()
        }
    }

    private fun placeBitmapOnEpsonPage(
        bitmap: Bitmap,
        targetWidth: Int,
        targetHeight: Int,
        targetDpi: Int,
        placement: Placement,
    ): Bitmap {
        val output = Bitmap.createBitmap(targetWidth, targetHeight, Bitmap.Config.ARGB_8888)
        Canvas(output).apply {
            drawColor(Color.WHITE)
            val baseScale = maxOf(
                targetWidth.toFloat() / bitmap.width,
                targetHeight.toFloat() / bitmap.height,
            )
            val drawWidth = bitmap.width * baseScale
            val drawHeight = bitmap.height * baseScale
            val xOffsetDots = placement.xOffsetInches * targetDpi
            val yOffsetDots = placement.yOffsetInches * targetDpi
            val left = (targetWidth - drawWidth) / 2f + xOffsetDots
            val top = (targetHeight - drawHeight) / 2f + yOffsetDots
            drawClampedBitmapBleed(bitmap, RectF(left, top, left + drawWidth, top + drawHeight))
            drawBitmap(
                bitmap,
                null,
                RectF(left, top, left + drawWidth, top + drawHeight),
                Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG),
            )
        }
        return output
    }

    private fun Canvas.drawClampedBitmapBleed(bitmap: Bitmap, destination: RectF) {
        if (destination.left > 0f) {
            drawBitmap(
                bitmap,
                Rect(0, 0, 1, bitmap.height),
                RectF(0f, maxOf(0f, destination.top), destination.left, minOf(height.toFloat(), destination.bottom)),
                Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG),
            )
        }
        if (destination.right < width) {
            drawBitmap(
                bitmap,
                Rect(bitmap.width - 1, 0, bitmap.width, bitmap.height),
                RectF(destination.right, maxOf(0f, destination.top), width.toFloat(), minOf(height.toFloat(), destination.bottom)),
                Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG),
            )
        }
        if (destination.top > 0f) {
            drawBitmap(
                bitmap,
                Rect(0, 0, bitmap.width, 1),
                RectF(0f, 0f, width.toFloat(), destination.top),
                Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG),
            )
        }
        if (destination.bottom < height) {
            drawBitmap(
                bitmap,
                Rect(0, bitmap.height - 1, bitmap.width, bitmap.height),
                RectF(0f, destination.bottom, width.toFloat(), height.toFloat()),
                Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG),
            )
        }
    }

    private fun createL18050JpegTransferBitmap(pageBitmap: Bitmap, borderless: Boolean): Bitmap {
        if (!borderless) return pageBitmap

        // Epson JPEG firmware fits standard-size input inside its own fixed box. Fill
        // the larger borderless transfer area so its unavoidable crop lands in bleed.
        val output = Bitmap.createBitmap(
            EPSON_PHOTO_BORDERLESS_WIDTH_DOTS,
            EPSON_PHOTO_BORDERLESS_HEIGHT_DOTS,
            Bitmap.Config.ARGB_8888,
        )
        val coverScale = maxOf(
            output.width.toFloat() / pageBitmap.width,
            output.height.toFloat() / pageBitmap.height,
        )
        val drawWidth = pageBitmap.width * coverScale
        val drawHeight = pageBitmap.height * coverScale
        val destination = RectF(
            (output.width - drawWidth) / 2f,
            (output.height - drawHeight) / 2f,
            (output.width + drawWidth) / 2f,
            (output.height + drawHeight) / 2f,
        )
        Canvas(output).apply {
            drawBitmap(pageBitmap, null, destination, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
        }
        return output
    }

    private fun epsonEscprQuality(photoPrintSpeed: CanonBjRaster3TestJob.PhotoPrintSpeed): Byte =
        when (photoPrintSpeed) {
            CanonBjRaster3TestJob.PhotoPrintSpeed.FAST -> EPSON_QUALITY_DRAFT
            CanonBjRaster3TestJob.PhotoPrintSpeed.BALANCED -> EPSON_QUALITY_NORMAL
            CanonBjRaster3TestJob.PhotoPrintSpeed.BEST -> EPSON_QUALITY_HIGH
        }

    fun createEscp2BitImageJob(
        bitmap: Bitmap,
        mode: CanonBjRaster3TestJob.ImageMode = CanonBjRaster3TestJob.ImageMode.COLOR,
        paperSize: CanonBjRaster3TestJob.PaperSize = CanonBjRaster3TestJob.PaperSize.PHOTO_4R,
        mediaType: CanonBjRaster3TestJob.MediaType = CanonBjRaster3TestJob.MediaType.GLOSSY_PHOTO,
        photoPrintSpeed: CanonBjRaster3TestJob.PhotoPrintSpeed = CanonBjRaster3TestJob.DEFAULT_PHOTO_PRINT_SPEED,
        colorBrightness: Int = CanonBjRaster3TestJob.DEFAULT_COLOR_BRIGHTNESS,
        colorVibrance: Int = CanonBjRaster3TestJob.DEFAULT_COLOR_VIBRANCE,
        colorContrast: Int = CanonBjRaster3TestJob.DEFAULT_COLOR_CONTRAST,
        targetWidthDots: Int? = null,
        maxHeightDots: Int? = null,
        placement: Placement = Placement(),
    ): ByteArray {
        val pageWidthDots = paperSize.paperWidthPoints * EPSON_L120_DPI / 72
        val pageHeightDots = paperSize.paperHeightPoints * EPSON_L120_DPI / 72
        val printableWidthDots = targetWidthDots ?: paperSize.rasterWidthDots(EPSON_L120_DPI)
        val printableHeightDots = maxHeightDots ?: paperSize.rasterHeightDots(EPSON_L120_DPI)
        val widthDots = (printableWidthDots / 8 * 8).coerceAtLeast(8)
        val heightDots = printableHeightDots.coerceAtLeast(8)
        val scaled = placeBitmapOnEpsonPage(
            bitmap = bitmap,
            targetWidth = widthDots,
            targetHeight = heightDots,
            targetDpi = EPSON_L120_DPI,
            placement = placement,
        )
        return try {
            createEscp2TransferRasterImageBytes(
                bitmap = scaled,
                mode = mode,
                mediaType = mediaType,
                photoPrintSpeed = photoPrintSpeed,
                colorBrightness = colorBrightness,
                colorVibrance = colorVibrance,
                colorContrast = colorContrast,
                pageWidthDots = pageWidthDots,
                pageHeightDots = pageHeightDots,
            )
        } finally {
            scaled.recycle()
        }
    }

    private fun createEscp2TransferRasterImageBytes(
        bitmap: Bitmap,
        mode: CanonBjRaster3TestJob.ImageMode,
        mediaType: CanonBjRaster3TestJob.MediaType,
        photoPrintSpeed: CanonBjRaster3TestJob.PhotoPrintSpeed,
        colorBrightness: Int,
        colorVibrance: Int,
        colorContrast: Int,
        pageWidthDots: Int,
        pageHeightDots: Int,
    ): ByteArray = ByteArrayOutputStream().apply {
        val widthDots = bitmap.width
        val heightRows = bitmap.height
        val pixels = IntArray(widthDots)
        val gammaLut = createGammaLut(colorBrightness)
        val qualityProfile = createL121QualityProfile(mediaType, photoPrintSpeed)

        // Epson L120/L121 is Gutenprint model 80. Its packet-mode exit,
        // resolution units, two-bit dots, and CMYK planes must match that model.
        write(ESCPR_EXIT_PACKET_MODE)
        write(INIT_PRINTER)
        write(ENTER_REMOTE_MODE)
        write(remotePlainCommand("PM", byteArrayOf(0x00, 0x00)))
        write(remotePlainCommand("SN", byteArrayOf(0x00, 0x00, qualityProfile.feedSequence.toByte())))
        write(EXIT_REMOTE_MODE)
        write(bytes(0x1B, '('.code, 'G'.code, 0x01, 0x00, 0x01))
        write(bytes(
            0x1B,
            '('.code,
            'U'.code,
            0x05,
            0x00,
            EPSON_L120_UNIT_360,
            EPSON_L120_UNIT_360,
            EPSON_L120_UNIT_360,
            EPSON_ESCP2_UNIT and 0xFF,
            (EPSON_ESCP2_UNIT shr 8) and 0xFF,
        ))
        write(bytes(0x1B, '('.code, 'K'.code, 0x02, 0x00, 0x00, 0x02))
        write(bytes(0x1B, '('.code, 'i'.code, 0x01, 0x00, 0x00))
        write(bytes(0x1B, 'U'.code, if (qualityProfile.unidirectional) 0x01 else 0x00))
        write(bytes(0x1B, '('.code, 'e'.code, 0x02, 0x00, 0x00, EPSON_L120_DOT_SIZE))
        write(bytes(0x1B, '('.code, 'D'.code, 0x04, 0x00, 0x40, 0x38, 0x50, 0x28))
        writeEscp2UInt32Command('C', pageHeightDots)
        val maxHeadOffset = if (mode == CanonBjRaster3TestJob.ImageMode.COLOR) {
            EPSON_L120_MAX_HEAD_OFFSET_ROWS
        } else {
            0
        }
        // Model 80 defines a -240 row initial offset so the staggered color
        // banks can register at the top without shrinking the page artwork.
        writeEscp2PairUInt32Command('c', -maxHeadOffset, pageHeightDots)
        writeEscp2PairUInt32Command('S', pageWidthDots, pageHeightDots)

        val horizontalPosition = ((pageWidthDots - widthDots) / 2).coerceAtLeast(0)
        val verticalPosition = ((pageHeightDots - heightRows) / 2).coerceAtLeast(0)
        if (verticalPosition > 0) writeEscp2UInt32Command('v', verticalPosition)
        val colorPlanes = if (mode == CanonBjRaster3TestJob.ImageMode.COLOR) {
            EPSON_L120_COLOR_PLANES
        } else {
            EPSON_L120_BLACK_PLANE
        }
        val rasterWidthBytes = (widthDots + 7) / 8 * EPSON_L120_BITS_PER_DOT
        var previousPassBase = 0
        var firstPass = true
        val finalPassBase = heightRows + maxHeadOffset
        for (passBase in createL120PassStarts(finalPassBase)) {
            if (!firstPass) writeEscp2UInt32Command('v', passBase - previousPassBase)
            firstPass = false
            previousPassBase = passBase
            for ((colorCode, component) in colorPlanes) {
                val compressed = ByteArrayOutputStream()
                var hasInk = false
                for (nozzle in 0 until EPSON_L120_COMMAND_NOZZLES) {
                    val activeNozzles = if (passBase == 1) {
                        EPSON_L120_TOP_ODD_NOZZLES
                    } else {
                        EPSON_L120_ACTIVE_NOZZLES
                    }
                    val isActiveNozzle = nozzle < activeNozzles
                    val sourceY = passBase + nozzle * EPSON_L120_NOZZLE_SEPARATION_ROWS -
                        component.headOffsetRows
                    val raster = if (isActiveNozzle && sourceY in 0 until heightRows) {
                        bitmap.getPixels(pixels, 0, widthDots, 0, sourceY, widthDots, 1)
                        createEscp2TwoBitPlane(
                            pixels = pixels,
                            y = sourceY,
                            component = component,
                            mode = mode,
                            qualityProfile = qualityProfile,
                            gammaLut = gammaLut,
                            colorVibrance = colorVibrance,
                            colorContrast = colorContrast,
                        )
                    } else {
                        ByteArray(rasterWidthBytes)
                    }
                    if (raster.any { it.toInt() != 0 }) hasInk = true
                    compressed.write(packBits(foldEscp2TwoBitPlane(raster, widthDots)))
                }
                if (!hasInk) continue

                writeEscp2UInt32Command('$', horizontalPosition)
                write(bytes(
                    0x1B,
                    'i'.code,
                    colorCode,
                    ESCP2_RASTER_TIFF,
                    EPSON_L120_BITS_PER_DOT,
                    rasterWidthBytes and 0xFF,
                    (rasterWidthBytes shr 8) and 0xFF,
                    EPSON_L120_COMMAND_NOZZLES and 0xFF,
                    (EPSON_L120_COMMAND_NOZZLES shr 8) and 0xFF,
                ))
                write(compressed.toByteArray())
                write(CR.toInt())
            }
        }

        write(FF.toInt())
        write(INIT_PRINTER)
        write(ENTER_REMOTE_MODE)
        write(remotePlainCommand("LD", ByteArray(0)))
        write(remotePlainCommand("JE", byteArrayOf(0x00)))
        write(EXIT_REMOTE_MODE)
    }.toByteArray()

    private fun createL120PassStarts(finalPassBase: Int): List<Int> = buildList {
        if (finalPassBase <= 0) return@buildList
        add(0)
        if (finalPassBase > 1) add(1)
        var passBase = EPSON_L120_ACTIVE_NOZZLES
        while (passBase < finalPassBase) {
            add(passBase)
            passBase += EPSON_L120_ACTIVE_NOZZLES
        }
    }

    private fun createEscp2TwoBitPlane(
        pixels: IntArray,
        y: Int,
        component: EpsonL120ColorComponent,
        mode: CanonBjRaster3TestJob.ImageMode,
        qualityProfile: EpsonL120QualityProfile,
        gammaLut: IntArray,
        colorVibrance: Int,
        colorContrast: Int,
    ): ByteArray {
        val rowBytes = (pixels.size + 7) / 8
        val raster = ByteArray(rowBytes * EPSON_L120_BITS_PER_DOT)
        for (x in pixels.indices) {
            val pixel = pixels[x]
            val alpha = Color.alpha(pixel)
            val sourceRed = blendWithWhite(Color.red(pixel), alpha)
            val sourceGreen = blendWithWhite(Color.green(pixel), alpha)
            val sourceBlue = blendWithWhite(Color.blue(pixel), alpha)
            val corrected = correctPhotoRgb(
                sourceRed,
                sourceGreen,
                sourceBlue,
                gammaLut,
                colorVibrance,
                colorContrast,
            )
            val red = corrected ushr 16 and 0xFF
            val green = corrected ushr 8 and 0xFF
            val blue = corrected and 0xFF
            val cyan = 255 - red
            val magenta = 255 - green
            val yellow = 255 - blue
            val rawCoverage = if (mode == CanonBjRaster3TestJob.ImageMode.BLACK_AND_WHITE) {
                255 - ((red * 299 + green * 587 + blue * 114) / 1000)
            } else {
                val black = (minOf(cyan, magenta, yellow) * qualityProfile.gcrPercent) / 100
                when (component) {
                    EpsonL120ColorComponent.BLACK -> black
                    EpsonL120ColorComponent.CYAN -> (cyan - black).coerceAtLeast(0)
                    EpsonL120ColorComponent.MAGENTA -> (magenta - black).coerceAtLeast(0)
                    EpsonL120ColorComponent.YELLOW -> (yellow - black).coerceAtLeast(0)
                }
            }
            val coverage = (rawCoverage * qualityProfile.inkDensity).roundToInt().coerceIn(0, 255)
            val level = quantizeTwoBitDot(coverage, x, y)
            if (level == 0) continue

            val byteIndex = x / 8
            val bit = 1 shl (7 - (x and 7))
            if (level and 0x01 != 0) {
                raster[byteIndex] = (raster[byteIndex].toInt() or bit).toByte()
            }
            if (level and 0x02 != 0) {
                raster[rowBytes + byteIndex] = (raster[rowBytes + byteIndex].toInt() or bit).toByte()
            }
        }
        return raster
    }

    private fun foldEscp2TwoBitPlane(planar: ByteArray, widthDots: Int): ByteArray {
        val singlePlaneBytes = (widthDots + 7) / 8
        require(planar.size == singlePlaneBytes * EPSON_L120_BITS_PER_DOT)
        val folded = ByteArray(planar.size)
        for (index in 0 until singlePlaneBytes) {
            val lowBits = planar[index].toInt() and 0xFF
            val highBits = planar[singlePlaneBytes + index].toInt() and 0xFF
            folded[index * 2] = (
                ((lowBits and 0x80) ushr 1) or
                    ((lowBits and 0x40) ushr 2) or
                    ((lowBits and 0x20) ushr 3) or
                    ((lowBits and 0x10) ushr 4) or
                    (highBits and 0x80) or
                    ((highBits and 0x40) ushr 1) or
                    ((highBits and 0x20) ushr 2) or
                    ((highBits and 0x10) ushr 3)
                ).toByte()
            folded[index * 2 + 1] = (
                ((lowBits and 0x08) shl 3) or
                    ((lowBits and 0x04) shl 2) or
                    ((lowBits and 0x02) shl 1) or
                    (lowBits and 0x01) or
                    ((highBits and 0x08) shl 4) or
                    ((highBits and 0x04) shl 3) or
                    ((highBits and 0x02) shl 2) or
                    ((highBits and 0x01) shl 1)
                ).toByte()
        }
        return folded
    }

    private fun quantizeTwoBitDot(coverage: Int, x: Int, y: Int): Int {
        if (coverage <= 0) return 0
        if (coverage >= 255) return 3

        val lowerLevel: Int
        val upperLevel: Int
        if (coverage < EPSON_L120_SMALL_DOT_DENSITY) {
            lowerLevel = 0
            upperLevel = 1
        } else {
            lowerLevel = 1
            upperLevel = 3
        }
        val lowerDensity = if (lowerLevel == 0) 0 else EPSON_L120_SMALL_DOT_DENSITY
        val upperDensity = if (upperLevel == 1) EPSON_L120_SMALL_DOT_DENSITY else 255
        val fraction = (coverage - lowerDensity) * 64 / (upperDensity - lowerDensity)
        val threshold = EPSON_L120_BAYER_8X8[(y and 7) * 8 + (x and 7)]
        return if (fraction > threshold) upperLevel else lowerLevel
    }

    private fun createL121QualityProfile(
        mediaType: CanonBjRaster3TestJob.MediaType,
        photoPrintSpeed: CanonBjRaster3TestJob.PhotoPrintSpeed,
    ): EpsonL120QualityProfile {
        val mediaDensity = when (mediaType) {
            CanonBjRaster3TestJob.MediaType.GLOSSY_PHOTO -> 0.92
            CanonBjRaster3TestJob.MediaType.MATTE_PHOTO -> 0.88
            CanonBjRaster3TestJob.MediaType.PLAIN -> 0.72
        }
        val speedDensity = when (photoPrintSpeed) {
            CanonBjRaster3TestJob.PhotoPrintSpeed.FAST -> 0.90
            CanonBjRaster3TestJob.PhotoPrintSpeed.BALANCED -> 0.97
            CanonBjRaster3TestJob.PhotoPrintSpeed.BEST -> 1.0
        }
        val feedSequence = when (mediaType) {
            CanonBjRaster3TestJob.MediaType.PLAIN -> EPSON_L120_FEED_PLAIN
            CanonBjRaster3TestJob.MediaType.GLOSSY_PHOTO -> EPSON_L120_FEED_GLOSSY
            CanonBjRaster3TestJob.MediaType.MATTE_PHOTO -> EPSON_L120_FEED_PHOTO
        }
        val gcrPercent = when (mediaType) {
            CanonBjRaster3TestJob.MediaType.GLOSSY_PHOTO -> 35
            CanonBjRaster3TestJob.MediaType.MATTE_PHOTO -> 45
            CanonBjRaster3TestJob.MediaType.PLAIN -> 70
        }
        return EpsonL120QualityProfile(
            inkDensity = mediaDensity * speedDensity,
            gcrPercent = gcrPercent,
            feedSequence = feedSequence,
            unidirectional = photoPrintSpeed == CanonBjRaster3TestJob.PhotoPrintSpeed.BEST,
        )
    }

    private fun correctPhotoRgb(
        red: Int,
        green: Int,
        blue: Int,
        gammaLut: IntArray,
        vibrance: Int,
        contrast: Int,
    ): Int {
        val contrastFactor = 1.0 + contrast / 100.0
        val brightRed = applyContrast(gammaLut[red], contrastFactor)
        val brightGreen = applyContrast(gammaLut[green], contrastFactor)
        val brightBlue = applyContrast(gammaLut[blue], contrastFactor)
        val luminance = (77 * brightRed + 150 * brightGreen + 29 * brightBlue) / 256.0
        val chroma = maxOf(brightRed, brightGreen, brightBlue) - minOf(brightRed, brightGreen, brightBlue)
        val saturation = 1.0 + vibrance / 100.0 * (1.0 - 0.5 * chroma / 255.0)
        val outputRed = (luminance + (brightRed - luminance) * saturation).roundToInt().coerceIn(0, 255)
        val outputGreen = (luminance + (brightGreen - luminance) * saturation).roundToInt().coerceIn(0, 255)
        val outputBlue = (luminance + (brightBlue - luminance) * saturation).roundToInt().coerceIn(0, 255)
        return outputRed shl 16 or (outputGreen shl 8) or outputBlue
    }

    private fun applyContrast(value: Int, factor: Double): Int =
        (EPSON_L120_CONTRAST_PIVOT + (value - EPSON_L120_CONTRAST_PIVOT) * factor)
            .roundToInt()
            .coerceIn(0, 255)

    private fun createGammaLut(brightness: Int): IntArray {
        val exponent = 1.0 - brightness / 100.0
        return IntArray(256) { value ->
            (255.0 * (value / 255.0).pow(exponent)).roundToInt().coerceIn(0, 255)
        }
    }

    private fun packBits(input: ByteArray): ByteArray = EpsonL121RasterCodec.encodePackBits(input)

    private fun createEscp2RasterGraphicsBytes(bitmap: Bitmap): ByteArray = ByteArrayOutputStream().apply {
        val widthDots = bitmap.width
        val heightDots = bitmap.height
        val rowBytes = (widthDots + 7) / 8
        val pixels = IntArray(widthDots)
        val row = ByteArray(rowBytes)

        write(INIT_PRINTER)
        write(bytes(0x1B, '('.code, 'U'.code, 0x01, 0x00, ESCP2_RASTER_UNIT))

        for (y in 0 until heightDots) {
            bitmap.getPixels(pixels, 0, widthDots, 0, y, widthDots, 1)
            row.fill(0)
            for (x in 0 until widthDots) {
                if (shouldPrintEscp2Pixel(pixels[x], x, y)) {
                    row[x / 8] = (row[x / 8].toInt() or (1 shl (7 - (x % 8)))).toByte()
                }
            }

            write(bytes(
                0x1B,
                '.'.code,
                ESCP2_RASTER_UNCOMPRESSED,
                ESCP2_RASTER_DENSITY_360_DPI,
                ESCP2_RASTER_DENSITY_360_DPI,
                0x01,
            ))
            write(widthDots and 0xFF)
            write((widthDots shr 8) and 0xFF)
            write(row, 0, rowBytes)
        }

        write(FF.toInt())
        write(INIT_PRINTER)
    }.toByteArray()

    private fun createEscp2BitImageBytes(bitmap: Bitmap): ByteArray = ByteArrayOutputStream().apply {
        val widthDots = bitmap.width
        val heightDots = bitmap.height
        val pixels = IntArray(widthDots * ESCP2_BAND_HEIGHT)

        write(INIT_PRINTER)
        write(bytes(0x1B, 'U'.code, 0x01))
        write(bytes(0x1B, '3'.code, ESCP2_BAND_HEIGHT))

        for (bandTop in 0 until heightDots step ESCP2_BAND_HEIGHT) {
            val bandHeight = minOf(ESCP2_BAND_HEIGHT, heightDots - bandTop)
            bitmap.getPixels(pixels, 0, widthDots, 0, bandTop, widthDots, bandHeight)
            write(bytes(0x1B, '*'.code, ESCP2_BIT_IMAGE_24_PIN_DOUBLE_DENSITY))
            write(widthDots and 0xFF)
            write((widthDots shr 8) and 0xFF)

            for (x in 0 until widthDots) {
                for (byteIndex in 0 until 3) {
                    var columnByte = 0
                    for (bitIndex in 0 until 8) {
                        val yInBand = byteIndex * 8 + bitIndex
                        if (yInBand >= bandHeight) continue
                        val pixel = pixels[yInBand * widthDots + x]
                        if (shouldPrintEscp2Pixel(pixel, x, bandTop + yInBand)) {
                            columnByte = columnByte or (1 shl (7 - bitIndex))
                        }
                    }
                    write(columnByte)
                }
            }

            write(CR.toInt())
            write(bytes(0x1B, 'J'.code, ESCP2_BAND_HEIGHT))
        }

        write(bytes(0x1B, '2'.code))
        write(FF.toInt())
        write(INIT_PRINTER)
    }.toByteArray()

    private fun shouldPrintEscp2Pixel(pixel: Int, x: Int, y: Int): Boolean {
        val alpha = Color.alpha(pixel)
        if (alpha < 96) return false

        val red = Color.red(pixel)
        val green = Color.green(pixel)
        val blue = Color.blue(pixel)
        val luminance = (red * 299 + green * 587 + blue * 114) / 1000
        val threshold = 150 + (((x * 13 + y * 29) and 0x3F) - 32)
        return luminance < threshold
    }

    private fun createEscprJpegImageJob(
        bitmap: Bitmap,
        label: String,
        quality: Byte,
        borderless: Boolean = true,
    ): ByteArray = ByteArrayOutputStream().apply {
        val jpegBytes = ByteArrayOutputStream().use { jpeg ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, EPSON_JPEG_QUALITY, jpeg)
            jpeg.toByteArray()
        }
        write(ESCPR_EXIT_PACKET_MODE)
        write(INIT_PRINTER)
        write(ENTER_REMOTE_MODE)
        write(REMOTE_JOB_START)
        write(REMOTE_JOB_HEADER)
        write(REMOTE_HOST_DEVICE)
        write(REMOTE_PAPER_REAR)
        write(REMOTE_QUIET_MODE_OFF_1)
        write(REMOTE_QUIET_MODE_OFF_2)
        write(EXIT_REMOTE_MODE)
        write(ESCPR_MODE_JPEG)
        writeEscprCommand('q', "setq", byteArrayOf(
            EPSON_MEDIA_PREMIUM_GLOSSY_PHOTO,
            quality,
            EPSON_COLOR_MODE_COLOR,
            0x00,
            0x00,
            0x00,
            EPSON_COLOR_PLANE_JPEG,
            0x00,
            0x00,
        ))
        writeEscprCommand('a', "seta", byteArrayOf(
            EPSON_COLOR_MODE_COLOR,
            EPSON_APF_NONE,
            0x00,
            EPSON_REDEYE_NONE,
        ))
        writeEscprCommand('q', "seti", ByteArray(10))
        if (borderless) {
            writeEscprJobCommand(
                pageWidthDots = EPSON_4X6_WIDTH_DOTS,
                pageHeightDots = EPSON_4X6_HEIGHT_DOTS,
                imageWidth = EPSON_4X6_BORDERLESS_WIDTH_DOTS,
                imageHeight = EPSON_4X6_BORDERLESS_HEIGHT_DOTS,
                xOffsetDots = -EPSON_4X6_BORDERLESS_LEFT_BLEED_DOTS,
                yOffsetDots = -EPSON_4X6_BORDERLESS_TOP_BLEED_DOTS,
            )
            writeEscprCommand('j', "sets", settings4rCustomBorderless())
        } else {
            writeEscprCommand('j', "sets", settings4r(borderless = false))
        }
        write(ESCPR_START_PAGE)
        writeEscprJpegChunks(jpegBytes)
        write(ESCPR_END_PAGE)
        write(ESCPR_END_JOB)
        write(INIT_PRINTER)
        write(ENTER_REMOTE_MODE)
        write(REMOTE_JOB_END)
        write(EXIT_REMOTE_MODE)
    }.toByteArray()

    private fun createEscprRgbImageJob(
        bitmap: Bitmap,
        label: String,
        quality: Byte,
        pageWidthDots: Int,
        pageHeightDots: Int,
        xOffsetDots: Int,
        yOffsetDots: Int,
        borderless: Boolean,
    ): ByteArray = ByteArrayOutputStream().apply {
        write(ESCPR_EXIT_PACKET_MODE)
        write(INIT_PRINTER)
        write(ENTER_REMOTE_MODE)
        write(REMOTE_JOB_START)
        write(REMOTE_JOB_HEADER)
        write(REMOTE_HOST_DEVICE)
        write(REMOTE_PAPER_REAR)
        write(REMOTE_QUIET_MODE_OFF_1)
        write(REMOTE_QUIET_MODE_OFF_2)
        write(EXIT_REMOTE_MODE)
        write(ESCPR_MODE)
        writeEscprCommand('q', "setq", byteArrayOf(
            EPSON_MEDIA_PREMIUM_GLOSSY_PHOTO,
            quality,
            EPSON_COLOR_MODE_COLOR,
            0x00,
            0x00,
            0x00,
            EPSON_COLOR_PLANE_RGB,
            0x00,
            0x00,
        ))
        writeEscprCommand('q', "seti", ByteArray(10))
        writeEscprCommand('j', "sets", settings4r(borderless))
        writeEscprCommand('u', "chku", byteArrayOf(0x01, 0x01))
        writeEscprJobCommand(pageWidthDots, pageHeightDots, bitmap.width, bitmap.height, xOffsetDots, yOffsetDots)
        write(ESCPR_START_PAGE)
        writeRgbRows(bitmap, xOffsetDots, yOffsetDots)
        write(ESCPR_END_PAGE)
        write(ESCPR_END_JOB)
        write(INIT_PRINTER)
        write(ENTER_REMOTE_MODE)
        write(REMOTE_JOB_END)
        write(EXIT_REMOTE_MODE)
    }.toByteArray()

    private fun ByteArrayOutputStream.writeRgbRows(bitmap: Bitmap, xOffsetDots: Int, yOffsetDots: Int) {
        val width = bitmap.width
        val pixels = IntArray(width)
        for (y in 0 until bitmap.height) {
            bitmap.getPixels(pixels, 0, width, 0, y, width, 1)
            val row = ByteArray(width * 3)
            for (x in 0 until width) {
                val pixel = pixels[x]
                val offset = x * 3
                val alpha = Color.alpha(pixel)
                if (alpha < 255) {
                    row[offset] = blendWithWhite(Color.red(pixel), alpha).toByte()
                    row[offset + 1] = blendWithWhite(Color.green(pixel), alpha).toByte()
                    row[offset + 2] = blendWithWhite(Color.blue(pixel), alpha).toByte()
                } else {
                    row[offset] = Color.red(pixel).toByte()
                    row[offset + 1] = Color.green(pixel).toByte()
                    row[offset + 2] = Color.blue(pixel).toByte()
                }
            }
            writeEscprRasterRow(xOffsetDots, yOffsetDots + y, row, EPSON_COMP_NONE)
        }
    }

    private fun blendWithWhite(channel: Int, alpha: Int): Int {
        return ((channel * alpha) + (255 * (255 - alpha))) / 255
    }

    private fun ByteArrayOutputStream.writeEscprJobCommand(
        pageWidthDots: Int,
        pageHeightDots: Int,
        imageWidth: Int,
        imageHeight: Int,
        xOffsetDots: Int,
        yOffsetDots: Int,
    ) {
        val params = ByteArrayOutputStream().apply {
            writeBigEndianInt(pageWidthDots)
            writeBigEndianInt(pageHeightDots)
            writeBigEndianShort(yOffsetDots)
            writeBigEndianShort(xOffsetDots)
            writeBigEndianInt(imageWidth)
            writeBigEndianInt(imageHeight)
            write(0x00)
            write(0x00)
        }.toByteArray()
        writeEscprCommand('j', "setj", params)
    }

    private fun settings4r(borderless: Boolean): ByteArray = byteArrayOf(
        EPSON_MEDIA_SIZE_4X6,
        if (borderless) EPSON_LAYOUT_BORDERLESS else EPSON_LAYOUT_NORMAL,
        0x00,
        0x00,
        0x00,
    )

    private fun settings4rCustomBorderless(): ByteArray = byteArrayOf(
        EPSON_MEDIA_SIZE_CUSTOM,
        EPSON_LAYOUT_BORDERLESS,
        0x00,
        0x00,
        0x00,
    )

    private fun runLengthEncode(row: ByteArray, bytesPerPixel: Int): CompressedRasterRow {
        val encoded = ByteArrayOutputStream(row.size)
        var pixelIndex = 0
        val pixelCount = row.size / bytesPerPixel

        while (pixelIndex < pixelCount) {
            if (pixelIndex + 1 < pixelCount &&
                samePixel(row, pixelIndex, pixelIndex + 1, bytesPerPixel)
            ) {
                var repeatCount = 2
                while (pixelIndex + repeatCount < pixelCount &&
                    repeatCount < 0x81 &&
                    samePixel(row, pixelIndex + repeatCount - 1, pixelIndex + repeatCount, bytesPerPixel)
                ) {
                    repeatCount++
                }

                encoded.write(0xFF - repeatCount + 2)
                val sourceOffset = pixelIndex * bytesPerPixel
                encoded.write(row, sourceOffset, bytesPerPixel)
                pixelIndex += repeatCount
            } else {
                var copyCount = 1
                while (pixelIndex + copyCount + 1 < pixelCount &&
                    copyCount < 0x80 &&
                    !samePixel(row, pixelIndex + copyCount, pixelIndex + copyCount + 1, bytesPerPixel)
                ) {
                    copyCount++
                }

                encoded.write(copyCount - 1)
                encoded.write(row, pixelIndex * bytesPerPixel, copyCount * bytesPerPixel)
                pixelIndex += copyCount
            }

            if (encoded.size() > row.size) {
                return CompressedRasterRow(row, EPSON_COMP_NONE)
            }
        }

        return CompressedRasterRow(encoded.toByteArray(), EPSON_COMP_RLE)
    }

    private fun samePixel(row: ByteArray, firstPixel: Int, secondPixel: Int, bytesPerPixel: Int): Boolean {
        val firstOffset = firstPixel * bytesPerPixel
        val secondOffset = secondPixel * bytesPerPixel
        for (index in 0 until bytesPerPixel) {
            if (row[firstOffset + index] != row[secondOffset + index]) return false
        }
        return true
    }

    private fun ByteArrayOutputStream.writeEscprRasterRow(
        xOffset: Int,
        yOffset: Int,
        row: ByteArray,
        compressionMode: Byte,
    ) {
        val params = ByteArrayOutputStream().apply {
            writeBigEndianShort(xOffset)
            writeBigEndianShort(yOffset)
            write(compressionMode.toInt())
            writeBigEndianShort(row.size)
            write(row)
        }.toByteArray()
        writeEscprCommand('d', "dsnd", params)
    }

    private fun ByteArrayOutputStream.writeEscprJpegChunks(jpegBytes: ByteArray) {
        var offset = 0
        while (offset < jpegBytes.size) {
            val chunkSize = minOf(EPSON_JPEG_CHUNK_SIZE_MAX, jpegBytes.size - offset)
            write(ESC.toInt())
            write('d'.code)
            writeLittleEndianInt(EPSON_SEND_JPEG_HEADER_LENGTH + chunkSize)
            writeAscii("jsnd")
            writeBigEndianShort(chunkSize)
            write(jpegBytes, offset, chunkSize)
            offset += chunkSize
        }
    }

    private fun ByteArrayOutputStream.writeEscprCommand(commandClass: Char, commandName: String, params: ByteArray) {
        require(commandName.length == 4)
        write(ESC.toInt())
        write(commandClass.code)
        writeLittleEndianInt(params.size)
        writeAscii(commandName)
        write(params)
    }

    private fun ByteArrayOutputStream.writeAscii(text: String) {
        write(text.toByteArray(StandardCharsets.US_ASCII))
    }

    private fun ByteArrayOutputStream.writeLittleEndianInt(value: Int) {
        write(value and 0xFF)
        write((value shr 8) and 0xFF)
        write((value shr 16) and 0xFF)
        write((value shr 24) and 0xFF)
    }

    private fun ByteArrayOutputStream.writeBigEndianShort(value: Int) {
        write((value shr 8) and 0xFF)
        write(value and 0xFF)
    }

    private fun ByteArrayOutputStream.writeBigEndianInt(value: Int) {
        write((value shr 24) and 0xFF)
        write((value shr 16) and 0xFF)
        write((value shr 8) and 0xFF)
        write(value and 0xFF)
    }

    private fun ByteArrayOutputStream.writeEscp2UInt32Command(command: Char, value: Int) {
        write(bytes(0x1B, '('.code, command.code, 0x04, 0x00))
        write(value and 0xFF)
        write((value shr 8) and 0xFF)
        write((value shr 16) and 0xFF)
        write((value shr 24) and 0xFF)
    }

    private fun ByteArrayOutputStream.writeEscp2PairUInt32Command(command: Char, first: Int, second: Int) {
        write(bytes(0x1B, '('.code, command.code, 0x08, 0x00))
        write(first and 0xFF)
        write((first shr 8) and 0xFF)
        write((first shr 16) and 0xFF)
        write((first shr 24) and 0xFF)
        write(second and 0xFF)
        write((second shr 8) and 0xFF)
        write((second shr 16) and 0xFF)
        write((second shr 24) and 0xFF)
    }

    private fun remoteCommand(command: String, payload: ByteArray): ByteArray {
        require(command.length == 2)
        return ByteArrayOutputStream().apply {
            write(command.toByteArray(StandardCharsets.US_ASCII))
            val commandLength = payload.size + 1
            write(commandLength and 0xFF)
            write((commandLength shr 8) and 0xFF)
            write(0x00)
            write(payload)
        }.toByteArray()
    }

    private fun remotePlainCommand(command: String, payload: ByteArray): ByteArray {
        require(command.length == 2)
        return ByteArrayOutputStream().apply {
            write(command.toByteArray(StandardCharsets.US_ASCII))
            write(payload.size and 0xFF)
            write((payload.size shr 8) and 0xFF)
            write(payload)
        }.toByteArray()
    }

    private fun bytes(vararg values: Int): ByteArray = values.map { it.toByte() }.toByteArray()

    private const val ESC = 0x1B.toByte()
    private const val CR = 0x0D.toByte()
    private const val FF = 0x0C.toByte()
    private const val ESCP2_RASTER_UNCOMPRESSED = 0
    private const val ESCP2_RASTER_DENSITY_360_DPI = 10
    private const val ESCP2_RASTER_UNIT = 10
    private const val ESCP2_RASTER_TIFF = 1
    private const val EPSON_ESCP2_UNIT = 2880
    private const val EPSON_L120_UNIT_360 = 8
    private const val EPSON_L120_DOT_SIZE = 16
    private const val EPSON_L120_BITS_PER_DOT = 2
    private const val EPSON_L120_DPI = 360
    private const val EPSON_L120_ACTIVE_NOZZLES = 59
    private const val EPSON_L120_COMMAND_NOZZLES = 60
    private const val EPSON_L120_TOP_ODD_NOZZLES = 29
    private const val EPSON_L120_NOZZLE_SEPARATION_ROWS = 2
    private const val EPSON_L120_MAX_HEAD_OFFSET_ROWS = 240
    private const val EPSON_L120_SMALL_DOT_DENSITY = 71
    private const val EPSON_L120_FEED_PLAIN = 1
    private const val EPSON_L120_FEED_GLOSSY = 6
    private const val EPSON_L120_FEED_PHOTO = 8
    private const val EPSON_L120_CONTRAST_PIVOT = 112.0
    private const val ESCP2_BAND_HEIGHT = 24
    private const val ESCP2_BIT_IMAGE_24_PIN_DOUBLE_DENSITY = 33
    private const val EPSON_4X6_WIDTH_DOTS = 1440
    private const val EPSON_4X6_HEIGHT_DOTS = 2160
    private const val EPSON_4X6_BORDERLESS_LEFT_BLEED_DOTS = 36
    private const val EPSON_4X6_BORDERLESS_TOP_BLEED_DOTS = 42
    private const val EPSON_4X6_BORDERLESS_WIDTH_DOTS = 1512
    private const val EPSON_4X6_BORDERLESS_HEIGHT_DOTS = 2272
    private const val EPSON_ESCPR_DPI = 360
    private const val EPSON_L18050_JPEG_DPI = 180
    private const val EPSON_PHOTO_WIDTH_DOTS = 720
    private const val EPSON_PHOTO_HEIGHT_DOTS = 1080
    private const val EPSON_PHOTO_BORDERLESS_WIDTH_DOTS = 756
    private const val EPSON_PHOTO_BORDERLESS_HEIGHT_DOTS = 1136
    private const val EPSON_MEDIA_PREMIUM_GLOSSY_PHOTO = 0x0B.toByte()
    private const val EPSON_QUALITY_DRAFT = 0x00.toByte()
    private const val EPSON_QUALITY_NORMAL = 0x01.toByte()
    private const val EPSON_QUALITY_HIGH = 0x02.toByte()
    private const val EPSON_COLOR_MODE_COLOR = 0x00.toByte()
    private const val EPSON_COLOR_PLANE_RGB = 0x00.toByte()
    private const val EPSON_COLOR_PLANE_JPEG = 0x02.toByte()
    private const val EPSON_COMP_NONE = 0x00.toByte()
    private const val EPSON_COMP_RLE = 0x01.toByte()
    private const val EPSON_MEDIA_SIZE_4X6 = 0x0A.toByte()
    private const val EPSON_MEDIA_SIZE_CUSTOM = 0x63.toByte()
    private const val EPSON_LAYOUT_NORMAL = 0x00.toByte()
    private const val EPSON_LAYOUT_BORDERLESS = 0x01.toByte()
    private const val EPSON_APF_NONE = 0x00.toByte()
    private const val EPSON_REDEYE_NONE = 0x00.toByte()
    private const val EPSON_JPEG_QUALITY = 92
    private const val EPSON_JPEG_CHUNK_SIZE_MAX = 64 * 1024 - 1
    private const val EPSON_SEND_JPEG_HEADER_LENGTH = 2
    private val ESCPR_EXIT_PACKET_MODE = bytes(
        0x00, 0x00, 0x00, 0x1B, 0x01, 0x40, 0x45, 0x4A, 0x4C, 0x20,
        0x31, 0x32, 0x38, 0x34, 0x2E, 0x34, 0x0A, 0x40, 0x45, 0x4A,
        0x4C, 0x20, 0x20, 0x20, 0x20, 0x20, 0x0A,
    )
    private val INIT_PRINTER = bytes(0x1B, 0x40)
    private val ENTER_REMOTE_MODE = bytes(0x1B, 0x28, 0x52, 0x08, 0x00, 0x00) +
        "REMOTE1".toByteArray(StandardCharsets.US_ASCII)
    private val EXIT_REMOTE_MODE = byteArrayOf(ESC, 0x00, 0x00, 0x00)
    private val REMOTE_JOB_START = remoteCommand("JS", byteArrayOf(0x00, 0x00, 0x00))
    private val REMOTE_JOB_HEADER = remoteCommand(
        "JH",
        byteArrayOf(0x00, 0x00, 0x00, 0x00, 0x00) + "ESCPRLib".toByteArray(StandardCharsets.US_ASCII)
    )
    private val REMOTE_HOST_DEVICE = remoteCommand("HD", byteArrayOf(0x03, 0xFF.toByte()))
    private val REMOTE_PAPER_REAR = remoteCommand("PP", byteArrayOf(0x01, 0x00))
    private val REMOTE_QUIET_MODE_OFF_1 = remoteCommand("US", byteArrayOf(0x05, 0x00))
    private val REMOTE_QUIET_MODE_OFF_2 = remoteCommand("US", byteArrayOf(0x08, 0x00))
    private val REMOTE_JOB_END = remoteCommand("JE", ByteArray(0))
    private val ESCPR_MODE = bytes(0x1B, 0x28, 0x52, 0x06, 0x00, 0x00) +
        "ESCPR".toByteArray(StandardCharsets.US_ASCII)
    private val ESCPR_MODE_JPEG = bytes(0x1B, 0x28, 0x52, 0x07, 0x00, 0x00) +
        "ESCPRJ".toByteArray(StandardCharsets.US_ASCII)
    private val ESCPR_START_PAGE = bytes(0x1B, 'p'.code, 0x00, 0x00, 0x00, 0x00) +
        "sttp".toByteArray(StandardCharsets.US_ASCII)
    private val ESCPR_END_PAGE = bytes(0x1B, 'p'.code, 0x01, 0x00, 0x00, 0x00) +
        "endp".toByteArray(StandardCharsets.US_ASCII) + byteArrayOf(0x00)
    private val ESCPR_END_JOB = bytes(0x1B, 'j'.code, 0x00, 0x00, 0x00, 0x00) +
        "endj".toByteArray(StandardCharsets.US_ASCII)

    private val EPSON_L120_COLOR_PLANES = arrayOf(
        0 to EpsonL120ColorComponent.BLACK,
        2 to EpsonL120ColorComponent.CYAN,
        1 to EpsonL120ColorComponent.MAGENTA,
        4 to EpsonL120ColorComponent.YELLOW,
    )
    private val EPSON_L120_BLACK_PLANE = arrayOf(
        0 to EpsonL120ColorComponent.BLACK,
    )
    private val EPSON_L120_BAYER_8X8 = intArrayOf(
        0, 48, 12, 60, 3, 51, 15, 63,
        32, 16, 44, 28, 35, 19, 47, 31,
        8, 56, 4, 52, 11, 59, 7, 55,
        40, 24, 36, 20, 43, 27, 39, 23,
        2, 50, 14, 62, 1, 49, 13, 61,
        34, 18, 46, 30, 33, 17, 45, 29,
        10, 58, 6, 54, 9, 57, 5, 53,
        42, 26, 38, 22, 41, 25, 37, 21,
    )
}

private data class EpsonL120QualityProfile(
    val inkDensity: Double,
    val gcrPercent: Int,
    val feedSequence: Int,
    val unidirectional: Boolean,
)

private enum class EpsonL120ColorComponent(val headOffsetRows: Int) {
    BLACK(0),
    CYAN(0),
    MAGENTA(120),
    YELLOW(240),
}

private data class CompressedRasterRow(
    val data: ByteArray,
    val compressionMode: Byte,
)
