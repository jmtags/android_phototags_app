package com.phototags.print

import android.graphics.Bitmap
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Produces the Canon BJRaster3 stream used by the PIXMA G1000 family.
 * The G1010 is a regional member of this family and uses the same USB language.
 */
object CanonBjRaster3TestJob {
    enum class ImageMode(val displayName: String) {
        BLACK_AND_WHITE("Black & White"),
        COLOR("Color"),
    }

    enum class MediaType(
        val displayName: String,
        val description: String,
        val colorCode: Int,
        val trayCode: Int,
        val pageCode: Int,
        val baseDensity: Double,
    ) {
        GLOSSY_PHOTO("Glossy photo paper", "Best color and detail", 0x05, 0x05, 0x44, 0.78),
        MATTE_PHOTO("Matte photo paper", "Photo-quality matte media", 0x0A, 0x10, 0x1C, 0.78),
        PLAIN("Plain paper", "Lower ink for document paper", 0x00, 0x00, 0x00, 1.0),
    }

    enum class PhotoPrintSpeed(val displayName: String, val description: String) {
        FAST("Fast Photo", "Faster matte/glossy output with lighter raster detail"),
        BALANCED("Balanced Photo", "Good photo color with less data than best quality"),
        BEST("High Photo", "Highest photo detail, slowest printer movement"),
    }

    enum class PaperSize(
        val displayName: String,
        val dimensions: String,
        val canonCode: Int,
        val paperWidthPoints: Int,
        val paperHeightPoints: Int,
    ) {
        PHOTO_4R("4R", "4 x 6 in", 0x34, 288, 432),
        A5("A5", "148 x 210 mm", 0x01, 420, 595),
        A4("A4", "210 x 297 mm", 0x03, 595, 842),
        ;

        val printableWidthPoints: Int = paperWidthPoints - 20
        val printableHeightPoints: Int = paperHeightPoints - 24
        fun rasterWidthDots(dpi: Int): Int = printableWidthPoints * dpi / 72
        fun rasterHeightDots(dpi: Int): Int =
            (printableHeightPoints * dpi / 72 / IMAGE_LINES_PER_BLOCK) * IMAGE_LINES_PER_BLOCK

        val rasterWidthDots: Int = rasterWidthDots(IMAGE_DPI)
        val rasterHeightDots: Int = rasterHeightDots(IMAGE_DPI)
    }

    data class Variant(
        val id: String,
        val title: String,
        val description: String,
        val sendModeShift: Boolean = true,
        val sendAsSingleStream: Boolean = true,
        val raster: RasterOptions,
    )

    data class RasterOptions(
        val widthDots: Int = 2395,
        val heightDots: Int = 600,
        val dpi: Int = 300,
        val linesPerBlock: Int = 8,
        val topPoints: Int = 72,
    ) {
        val bytesPerLine: Int = (widthDots + 7) / 8
    }

    data class Validation(
        val valid: Boolean,
        val detail: String,
        val rasterBlocks: Int,
    )

    data class ImageJob(
        val bytes: ByteArray,
        val mode: ImageMode,
        val paperSize: PaperSize,
        val mediaType: MediaType,
        val channels: String,
        val dpi: Int,
        val bitsPerPixel: Int,
        val colorBrightness: Int,
        val colorVibrance: Int,
        val colorContrast: Int,
        val photoPrintSpeed: PhotoPrintSpeed,
        val sourceWidth: Int,
        val sourceHeight: Int,
        val printedWidth: Int,
        val printedHeight: Int,
        val rasterBlocks: Int,
        val observer: PrintJobObserver? = null,
    )

    private const val JOB_ID = "00000001"

    // A4 in Gutenprint's Canon driver: 595 x 842 pt with 10/10/9/15 pt borders.
    private const val PAGE_WIDTH_POINTS = 575
    private const val PAGE_HEIGHT_POINTS = 818
    private const val PAPER_WIDTH_POINTS = 595
    private const val PAPER_HEIGHT_POINTS = 842
    private const val BORDER_LEFT_POINTS = 10
    private const val BORDER_TOP_POINTS = 9
    private const val GEOMETRY_UNIT = 600
    private const val IMAGE_DPI = 300
    private const val IMAGE_LINES_PER_BLOCK = 8

    private data class PrintProfile(
        val dpi: Int,
        val channels: String,
        val bitsPerPixel: Int,
        val quality: Int,
        val photoMode: Boolean,
    )

    private const val START_JOB_XML =
        "<?xml version=\"1.0\" encoding=\"utf-8\" ?><cmd xmlns:ivec=\"http://www.canon.com/ns/cmd/2008/07/common/\"><ivec:contents><ivec:operation>StartJob</ivec:operation><ivec:param_set servicetype=\"print\"><ivec:jobID>$JOB_ID</ivec:jobID><ivec:bidi>0</ivec:bidi></ivec:param_set></ivec:contents></cmd>"

    private const val MODE_SHIFT_XML =
        "<?xml version=\"1.0\" encoding=\"utf-8\" ?><cmd xmlns:ivec=\"http://www.canon.com/ns/cmd/2008/07/common/\" xmlns:vcn=\"http://www.canon.com/ns/cmd/2008/07/canon/\"><ivec:contents><ivec:operation>VendorCmd</ivec:operation><ivec:param_set servicetype=\"print\"><vcn:ijoperation>ModeShift</vcn:ijoperation><vcn:ijmode>1</vcn:ijmode><ivec:jobID>$JOB_ID</ivec:jobID></ivec:param_set></ivec:contents></cmd>"

    private const val END_JOB_XML =
        "<?xml version=\"1.0\" encoding=\"utf-8\" ?><cmd xmlns:ivec=\"http://www.canon.com/ns/cmd/2008/07/common/\"><ivec:contents><ivec:operation>EndJob</ivec:operation><ivec:param_set servicetype=\"print\"><ivec:jobID>$JOB_ID</ivec:jobID></ivec:param_set></ivec:contents></cmd>"

    val suiteVariants: List<Variant> = listOf(
        Variant(
            id = "G1010",
            title = "G1010 A4 direct USB",
            description = "Exact G1000-family A4 plain-paper setup at 300 dpi.",
            raster = RasterOptions(),
        ),
    )

    fun create(): ByteArray = createJob(suiteVariants.single())

    fun createStartJob(): ByteArray = START_JOB_XML.toByteArray(StandardCharsets.US_ASCII)

    fun createModeShift(): ByteArray = MODE_SHIFT_XML.toByteArray(StandardCharsets.US_ASCII)

    fun createEndJob(): ByteArray = END_JOB_XML.toByteArray(StandardCharsets.US_ASCII)

    fun createJob(variant: Variant): ByteArray = ByteArrayOutputStream().apply {
        write(createStartJob())
        if (variant.sendModeShift) write(createModeShift())
        write(createRasterPayload(variant.raster))
        write(createEndJob())
    }.toByteArray()

    fun createRasterPayload(): ByteArray = createRasterPayload(suiteVariants.single().raster)

    fun createRasterPayload(options: RasterOptions): ByteArray {
        require(options.widthDots > 0 && options.heightDots > 0)
        require(options.dpi == 300) { "The validated G1010 test mode is 300 dpi." }
        require(options.linesPerBlock == 8) { "The G1000 family uses 8-line raster blocks." }

        return ByteArrayOutputStream().apply {
            writeRasterSetup(options.dpi, options.linesPerBlock, options.topPoints)

            for (blockStart in 0 until options.heightDots step options.linesPerBlock) {
                val compressedBlock = ByteArrayOutputStream()
                repeat(options.linesPerBlock) { lineInBlock ->
                    val y = blockStart + lineInBlock
                    val line = if (y < options.heightDots) {
                        createPatternLine(y, options)
                    } else {
                        createWhiteLine(options.widthDots)
                    }
                    compressedBlock.write(packBits(line))
                    compressedBlock.write(0x80)
                }
                canonCommand(0x1B, 0x28, 0x46, compressedBlock.toByteArray())
            }

            writeRasterEnd()
        }.toByteArray()
    }

    fun createImageJob(
        bitmap: Bitmap,
        mode: ImageMode = ImageMode.BLACK_AND_WHITE,
        paperSize: PaperSize = PaperSize.A4,
        mediaType: MediaType = MediaType.GLOSSY_PHOTO,
        colorBrightness: Int = DEFAULT_COLOR_BRIGHTNESS,
        colorVibrance: Int = DEFAULT_COLOR_VIBRANCE,
        colorContrast: Int = DEFAULT_COLOR_CONTRAST,
        photoPrintSpeed: PhotoPrintSpeed = DEFAULT_PHOTO_PRINT_SPEED,
    ): ImageJob {
        require(bitmap.width > 0 && bitmap.height > 0) { "The selected image is empty." }
        require(colorBrightness in MIN_COLOR_BRIGHTNESS..MAX_COLOR_BRIGHTNESS)
        require(colorVibrance in MIN_COLOR_VIBRANCE..MAX_COLOR_VIBRANCE)
        require(colorContrast in MIN_COLOR_CONTRAST..MAX_COLOR_CONTRAST)

        val profile = printProfile(mode, mediaType, photoPrintSpeed)
        val effectiveMedia = if (mode == ImageMode.BLACK_AND_WHITE) MediaType.PLAIN else mediaType
        val imageWidthDots = paperSize.rasterWidthDots(profile.dpi)
        val imageHeightDots = paperSize.rasterHeightDots(profile.dpi)

        val scale = minOf(
            imageWidthDots.toDouble() / bitmap.width,
            imageHeightDots.toDouble() / bitmap.height,
        )
        val printedWidth = (bitmap.width * scale).roundToInt().coerceIn(1, imageWidthDots)
        val printedHeight = (bitmap.height * scale).roundToInt().coerceIn(1, imageHeightDots)
        // Keep the render bitmap near 300 dpi. The 600 dpi photo screen then samples it
        // into native four-level dots without allocating an A4-sized 130 MB bitmap.
        val renderScale = minOf(
            paperSize.rasterWidthDots(IMAGE_DPI).toDouble() / bitmap.width,
            paperSize.rasterHeightDots(IMAGE_DPI).toDouble() / bitmap.height,
        )
        val renderWidth = (bitmap.width * renderScale).roundToInt().coerceAtLeast(1)
        val renderHeight = (bitmap.height * renderScale).roundToInt().coerceAtLeast(1)
        val scaled = if (bitmap.width == renderWidth && bitmap.height == renderHeight) {
            bitmap
        } else {
            Bitmap.createScaledBitmap(bitmap, renderWidth, renderHeight, true)
        }

        try {
            val left = (imageWidthDots - printedWidth) / 2
            val top = (imageHeightDots - printedHeight) / 2
            val rowPixels = IntArray(renderWidth)
            val rasterBlocks = imageHeightDots / IMAGE_LINES_PER_BLOCK
            val channelCount = profile.channels.length
            val diffusion = ErrorDiffusionState(printedWidth, channelCount)
            val photoGammaLut = if (profile.photoMode) createGammaLut(colorBrightness) else null

            val bytes = ByteArrayOutputStream().apply {
                write(createStartJob())
                write(createModeShift())
                write(createImageSetup(mode, paperSize, effectiveMedia, photoPrintSpeed))

                for (blockStart in 0 until imageHeightDots step IMAGE_LINES_PER_BLOCK) {
                    val compressedBlocks = Array(channelCount) { ByteArrayOutputStream() }
                    repeat(IMAGE_LINES_PER_BLOCK) { lineInBlock ->
                        val pageY = blockStart + lineInBlock
                        val imageY = pageY - top
                        val lines = Array(channelCount) {
                            ByteArray((imageWidthDots * profile.bitsPerPixel + 7) / 8)
                        }

                        if (imageY in 0 until printedHeight) {
                            val renderY = imageY * renderHeight / printedHeight
                            scaled.getPixels(rowPixels, 0, renderWidth, 0, renderY, renderWidth, 1)
                            ditherImageRow(
                                lines = lines,
                                pixels = rowPixels,
                                outputWidth = printedWidth,
                                left = left,
                                mode = mode,
                                mediaType = effectiveMedia,
                                profile = profile,
                                photoGammaLut = photoGammaLut,
                                colorVibrance = colorVibrance,
                                colorContrast = colorContrast,
                                diffusion = diffusion,
                            )
                        }

                        lines.forEachIndexed { channel, line ->
                            if (line.any { it != 0.toByte() }) {
                                compressedBlocks[channel].write(packBits(line))
                            }
                            compressedBlocks[channel].write(0x80)
                        }
                    }
                    compressedBlocks.forEach { compressedBlock ->
                        canonCommand(0x1B, 0x28, 0x46, compressedBlock.toByteArray())
                    }
                }

                writeRasterEnd()
                write(createEndJob())
            }.toByteArray()

            return ImageJob(
                bytes = bytes,
                mode = mode,
                paperSize = paperSize,
                mediaType = effectiveMedia,
                channels = profile.channels,
                dpi = profile.dpi,
                bitsPerPixel = profile.bitsPerPixel,
                colorBrightness = colorBrightness,
                colorVibrance = colorVibrance,
                colorContrast = colorContrast,
                photoPrintSpeed = photoPrintSpeed,
                sourceWidth = bitmap.width,
                sourceHeight = bitmap.height,
                printedWidth = printedWidth,
                printedHeight = printedHeight,
                rasterBlocks = rasterBlocks,
            )
        } finally {
            if (scaled !== bitmap) scaled.recycle()
        }
    }

    fun validate(job: ByteArray): Validation {
        val required = listOf(
            "StartJob".toByteArray(StandardCharsets.US_ASCII),
            byteArrayOf(0x1B, 0x28, 0x74, 0x18, 0x00),
            byteArrayOf(0x1B, 0x28, 0x50, 0x09, 0x00, 0x00, 0x03, 0x00, 0x00, 0x01, 0x00, 0x01, 0x00, 0xFF.toByte()),
            byteArrayOf(0x1B, 0x28, 0x6C, 0x03, 0x00, 0x34, 0x00, 0x00),
            // The first white line must decompress to 2395 one-bits plus zero padding.
            byteArrayOf(
                0x1B, 0x28, 0x46, 0x48, 0x00,
                0x81.toByte(), 0xFF.toByte(), 0x81.toByte(), 0xFF.toByte(),
                0xD6.toByte(), 0xFF.toByte(), 0x00, 0xE0.toByte(), 0x80.toByte(),
            ),
            "EndJob".toByteArray(StandardCharsets.US_ASCII),
        )
        val missing = required.indexOfFirst { marker -> job.indexOf(marker) < 0 }
        val blocks = job.countOccurrences(byteArrayOf(0x1B, 0x28, 0x46))
        val valid = missing < 0 && blocks > 0 && job.size < 0x100000
        val detail = when {
            missing >= 0 -> "missing required G1010 marker ${missing + 1}"
            blocks == 0 -> "no raster blocks"
            job.size >= 0x100000 -> "unexpectedly large test job"
            else -> "G1000 profile, A4 plain, 300 dpi, K channel, $blocks raster blocks"
        }
        return Validation(valid, detail, blocks)
    }

    fun validateImageJob(imageJob: ImageJob): Validation {
        val supportedProfile = printProfile(imageJob.mode, imageJob.mediaType, imageJob.photoPrintSpeed)
        val supported = imageJob.dpi == supportedProfile.dpi &&
            imageJob.bitsPerPixel == supportedProfile.bitsPerPixel && imageJob.channels == supportedProfile.channels &&
            (imageJob.mode != ImageMode.BLACK_AND_WHITE || imageJob.mediaType == MediaType.PLAIN)
        val channelBytes = imageJob.channels.toByteArray(StandardCharsets.US_ASCII)
        val channelMarker = byteArrayOf(
            0x1B,
            0x28,
            0x4C,
            channelBytes.size.toByte(),
            0x00,
            *channelBytes,
        )
        val required = listOf(
            "StartJob".toByteArray(StandardCharsets.US_ASCII),
            byteArrayOf(0x1B, 0x28, 0x74, 0x18, 0x00),
            byteArrayOf(
                0x1B,
                0x28,
                0x50,
                0x09,
                0x00,
                0x00,
                imageJob.paperSize.canonCode.toByte(),
            ),
            channelMarker,
            "EndJob".toByteArray(StandardCharsets.US_ASCII),
        )
        val missing = required.indexOfFirst { marker -> imageJob.bytes.indexOf(marker) < 0 }
        val blocks = imageJob.bytes.countOccurrences(byteArrayOf(0x1B, 0x28, 0x46))
        val expectedBlocks = imageJob.rasterBlocks * imageJob.channels.length
        val maxJobBytes = 48 * 1024 * 1024
        val valid = supported && missing < 0 && blocks >= expectedBlocks && imageJob.bytes.size <= maxJobBytes
        val detail = when {
            !supported -> "unsupported G1010 paper, resolution or ink-channel combination"
            missing >= 0 -> "missing required image marker ${missing + 1}"
            blocks < expectedBlocks -> "incomplete image raster blocks"
            imageJob.bytes.size > maxJobBytes -> "image job is unexpectedly large"
            else -> "${imageJob.paperSize.displayName} ${imageJob.mediaType.displayName}, ${imageJob.photoPrintSpeed.displayName}, ${imageJob.dpi} dpi ${imageJob.bitsPerPixel}-bit ${imageJob.channels}, brightness ${imageJob.colorBrightness}, vibrance ${imageJob.colorVibrance}, contrast ${imageJob.colorContrast}, ${imageJob.printedWidth}x${imageJob.printedHeight} dots"
        }
        return Validation(valid, detail, blocks)
    }

    private fun resolutionPayload(dpi: Int): ByteArray = byteArrayOf(
        ((dpi shr 8) and 0xFF).toByte(),
        (dpi and 0xFF).toByte(),
        ((dpi shr 8) and 0xFF).toByte(),
        (dpi and 0xFF).toByte(),
    )

    private fun printProfile(
        mode: ImageMode,
        mediaType: MediaType,
        photoPrintSpeed: PhotoPrintSpeed = DEFAULT_PHOTO_PRINT_SPEED,
    ): PrintProfile = when {
        mode == ImageMode.BLACK_AND_WHITE -> PrintProfile(300, "K", 1, 1, false)
        mediaType == MediaType.PLAIN -> PrintProfile(300, "CMYK", 1, 1, false)
        // G1000 photo media has 600 dpi CMY modes only. The former 300 dpi
        // Fast/Balanced combinations were plain-paper/photo-mode hybrids.
        photoPrintSpeed != PhotoPrintSpeed.BEST -> PrintProfile(600, "CMY", 2, 2, true)
        else -> PrintProfile(600, "CMY", 2, 3, true)
    }

    /** Shared by production photo jobs and protocol regression checks. */
    internal fun createImageSetup(
        mode: ImageMode,
        paperSize: PaperSize,
        mediaType: MediaType,
        photoPrintSpeed: PhotoPrintSpeed,
    ): ByteArray {
        val effectiveMedia = if (mode == ImageMode.BLACK_AND_WHITE) MediaType.PLAIN else mediaType
        val profile = printProfile(mode, effectiveMedia, photoPrintSpeed)
        return ByteArrayOutputStream().apply {
            writeRasterSetup(profile.dpi, IMAGE_LINES_PER_BLOCK, 0, mode, paperSize, effectiveMedia, profile)
        }.toByteArray()
    }

    private fun g1000ImagePayload(profile: PrintProfile): ByteArray = ByteArray(24).apply {
        this[0] = 0x80.toByte()
        this[1] = if (profile.photoMode) 0x80.toByte() else 0x00
        this[2] = 0x01
        if (profile.photoMode) {
            for (slot in 1..3) {
                this[3 + slot * 3] = 0x02
                this[5 + slot * 3] = 0x04
            }
        } else {
            for (slot in 0 until 4) {
                this[3 + slot * 3] = 0x01
                this[5 + slot * 3] = 0x02
            }
        }
    }

    private fun g1000MarginsPayload(paperSize: PaperSize): ByteArray = ByteArrayOutputStream().apply {
        val printableWidth = (paperSize.printableWidthPoints + 1) * 5 / 6
        val printableLength = (paperSize.printableHeightPoints + 1) * 5 / 6
        val areaRight = BORDER_LEFT_POINTS * GEOMETRY_UNIT / 72
        val areaTop = BORDER_TOP_POINTS * GEOMETRY_UNIT / 72
        val areaWidth = paperSize.printableWidthPoints * GEOMETRY_UNIT / 72
        val areaLength = paperSize.printableHeightPoints * GEOMETRY_UNIT / 72
        val paperWidth = paperSize.paperWidthPoints * GEOMETRY_UNIT / 72
        val paperLength = paperSize.paperHeightPoints * GEOMETRY_UNIT / 72

        writeBe16(printableLength)
        writeBe16(0)
        writeBe16(printableWidth)
        writeBe16(0)
        writeBe32(0)
        writeBe16(GEOMETRY_UNIT)
        writeBe32(areaRight)
        writeBe32(areaTop)
        writeBe32(areaWidth)
        writeBe32(areaLength)
        writeBe32(0)
        writeBe32(0)
        writeBe32(paperWidth)
        writeBe32(paperLength)
    }.toByteArray()

    private fun g1000PaperPayload(paperSize: PaperSize, mediaType: MediaType): ByteArray = byteArrayOf(
        0x00,
        paperSize.canonCode.toByte(),
        0x00,
        mediaType.pageCode.toByte(),
        0x01,
        0x00,
        0x01,
        0x00,
        0xFF.toByte(),
    )

    private fun createPatternLine(y: Int, options: RasterOptions): ByteArray {
        // Canon raster polarity is zero for deposited ink and one for white paper.
        val line = createWhiteLine(options.widthDots)
        val margin = options.widthDots / 10
        val bar = (options.dpi / 10).coerceAtLeast(24)
        val bandTops = intArrayOf(40, 220, 400)

        bandTops.forEach { top ->
            if (y in top until top + bar) clearRange(line, margin, options.widthDots - margin - 1)
        }
        if (y in bandTops.first() until bandTops.last() + bar) {
            clearRange(line, margin, margin + bar)
            clearRange(line, options.widthDots / 2, options.widthDots / 2 + bar)
            clearRange(line, options.widthDots - margin - bar, options.widthDots - margin - 1)
        }
        return line
    }

    private fun ByteArrayOutputStream.writeRasterSetup(
        dpi: Int,
        linesPerBlock: Int,
        topPoints: Int,
        mode: ImageMode = ImageMode.BLACK_AND_WHITE,
        paperSize: PaperSize = PaperSize.A4,
        mediaType: MediaType = MediaType.PLAIN,
        profile: PrintProfile = printProfile(mode, mediaType),
    ) {
        // G1000 capability profile: STD0 + px + P + I + v + XML.
        canonCommand(0x1B, 0x5B, 0x4B, byteArrayOf(0x00, 0x0F))
        canonCommand(0x1B, 0x28, 0x62, byteArrayOf(0x01))
        canonCommand(0x1B, 0x28, 0x71, byteArrayOf(0x01))
        canonCommand(0x1B, 0x28, 0x64, resolutionPayload(dpi))
        canonCommand(0x1B, 0x28, 0x74, g1000ImagePayload(profile))
        val colorMode = if (mode == ImageMode.COLOR) 0x30 else 0x31
        canonCommand(
            0x1B,
            0x28,
            0x63,
            byteArrayOf(colorMode.toByte(), mediaType.colorCode.toByte(), profile.quality.toByte()),
        )
        canonCommand(0x1B, 0x28, 0x70, g1000MarginsPayload(paperSize))
        canonCommand(0x1B, 0x28, 0x50, g1000PaperPayload(paperSize, mediaType))
        canonCommand(0x1B, 0x28, 0x6C, byteArrayOf(0x34, mediaType.trayCode.toByte(), 0x00))
        canonCommand(0x1B, 0x28, 0x76, byteArrayOf(0x00))
        canonCommand(0x1B, 0x28, 0x49, byteArrayOf(0x01))
        canonCommand(0x1B, 0x28, 0x4A, byteArrayOf(linesPerBlock.toByte()))
        canonCommand(0x1B, 0x28, 0x4C, profile.channels.toByteArray(StandardCharsets.US_ASCII))

        val topBlocks = topPoints * dpi / 72 / linesPerBlock
        if (topBlocks > 0) {
            canonCommand(
                0x1B,
                0x28,
                0x65,
                byteArrayOf(((topBlocks shr 8) and 0xFF).toByte(), (topBlocks and 0xFF).toByte()),
            )
        }
    }

    private fun ByteArrayOutputStream.writeRasterEnd() {
        write(0x0C)
        canonCommand(0x1B, 0x28, 0x62, byteArrayOf(0x00))
        write(byteArrayOf(0x1B, 0x40))
    }

    private fun createWhiteLine(widthDots: Int): ByteArray {
        val line = ByteArray((widthDots + 7) / 8) { 0xFF.toByte() }
        val usedBitsInLastByte = widthDots % 8
        if (usedBitsInLastByte != 0) {
            line[line.lastIndex] = (0xFF shl (8 - usedBitsInLastByte)).toByte()
        }
        return line
    }

    private fun ditherImageRow(
        lines: Array<ByteArray>,
        pixels: IntArray,
        outputWidth: Int,
        left: Int,
        mode: ImageMode,
        mediaType: MediaType,
        profile: PrintProfile,
        photoGammaLut: IntArray?,
        colorVibrance: Int,
        colorContrast: Int,
        diffusion: ErrorDiffusionState,
    ) {
        val range = if (diffusion.leftToRight) 0 until outputWidth else outputWidth - 1 downTo 0
        for (imageX in range) {
            val color = pixels[imageX * pixels.size / outputWidth]
            val alpha = color ushr 24 and 0xFF
            var red = ((color ushr 16 and 0xFF) * alpha + 255 * (255 - alpha)) / 255
            var green = ((color ushr 8 and 0xFF) * alpha + 255 * (255 - alpha)) / 255
            var blue = ((color and 0xFF) * alpha + 255 * (255 - alpha)) / 255
            val pageX = left + imageX

            if (mode == ImageMode.BLACK_AND_WHITE) {
                val luminance = (77 * red + 150 * green + 29 * blue) shr 8
                diffuseInkPixel(lines[0], pageX, imageX, 0, 255 - luminance, profile.bitsPerPixel, diffusion)
            } else if (profile.photoMode) {
                val corrected = correctPhotoRgb(
                    red,
                    green,
                    blue,
                    requireNotNull(photoGammaLut),
                    colorVibrance,
                    colorContrast,
                )
                red = corrected ushr 16 and 0xFF
                green = corrected ushr 8 and 0xFF
                blue = corrected and 0xFF
                val density = mediaType.baseDensity
                diffuseInkPixel(lines[0], pageX, imageX, 0, ((255 - red) * density).roundToInt(), 2, diffusion)
                diffuseInkPixel(lines[1], pageX, imageX, 1, ((255 - green) * density).roundToInt(), 2, diffusion)
                diffuseInkPixel(lines[2], pageX, imageX, 2, ((255 - blue) * density).roundToInt(), 2, diffusion)
            } else {
                var cyan = 255 - red
                var magenta = 255 - green
                var yellow = 255 - blue
                val black = minOf(cyan, magenta, yellow)
                cyan -= black
                magenta -= black
                yellow -= black

                diffuseInkPixel(lines[0], pageX, imageX, 0, cyan, 1, diffusion)
                diffuseInkPixel(lines[1], pageX, imageX, 1, magenta, 1, diffusion)
                diffuseInkPixel(lines[2], pageX, imageX, 2, yellow, 1, diffusion)
                diffuseInkPixel(lines[3], pageX, imageX, 3, black, 1, diffusion)
            }
        }
        diffusion.advanceRow()
    }

    private fun diffuseInkPixel(
        line: ByteArray,
        pageX: Int,
        imageX: Int,
        channel: Int,
        inkLevel: Int,
        bitsPerPixel: Int,
        diffusion: ErrorDiffusionState,
    ) {
        val adjusted = (inkLevel + diffusion.current[channel][imageX]).coerceIn(0.0, 255.0)
        val level = if (bitsPerPixel == 1) {
            if (adjusted >= 128.0) 1 else 0
        } else {
            when {
                adjusted < 57.5 -> 0
                adjusted < 144.0 -> 1
                adjusted < 214.0 -> 2
                else -> 3
            }
        }
        val printed = if (bitsPerPixel == 1) level * 255.0 else DOT_DENSITIES[level]
        setPackedPixel(line, pageX, bitsPerPixel, level)

        val error = adjusted - printed
        if (diffusion.leftToRight) {
            if (imageX + 1 < diffusion.width) diffusion.current[channel][imageX + 1] += error * 7.0 / 16.0
            if (imageX > 0) diffusion.next[channel][imageX - 1] += error * 3.0 / 16.0
            diffusion.next[channel][imageX] += error * 5.0 / 16.0
            if (imageX + 1 < diffusion.width) diffusion.next[channel][imageX + 1] += error / 16.0
        } else {
            if (imageX > 0) diffusion.current[channel][imageX - 1] += error * 7.0 / 16.0
            if (imageX + 1 < diffusion.width) diffusion.next[channel][imageX + 1] += error * 3.0 / 16.0
            diffusion.next[channel][imageX] += error * 5.0 / 16.0
            if (imageX > 0) diffusion.next[channel][imageX - 1] += error / 16.0
        }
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
        val vibranceStrength = vibrance / 100.0
        val saturation = 1.0 + vibranceStrength * (1.0 - 0.5 * chroma / 255.0)

        val outputRed = (luminance + (brightRed - luminance) * saturation).roundToInt().coerceIn(0, 255)
        val outputGreen = (luminance + (brightGreen - luminance) * saturation).roundToInt().coerceIn(0, 255)
        val outputBlue = (luminance + (brightBlue - luminance) * saturation).roundToInt().coerceIn(0, 255)
        return outputRed shl 16 or (outputGreen shl 8) or outputBlue
    }

    private fun applyContrast(value: Int, factor: Double): Int =
        (PHOTO_CONTRAST_PIVOT + (value - PHOTO_CONTRAST_PIVOT) * factor).roundToInt().coerceIn(0, 255)

    private fun createGammaLut(brightness: Int): IntArray {
        val exponent = 1.0 - brightness / 100.0
        return IntArray(256) { value ->
            (255.0 * (value / 255.0).pow(exponent)).roundToInt().coerceIn(0, 255)
        }
    }

    private fun setPackedPixel(line: ByteArray, pixel: Int, bitsPerPixel: Int, level: Int) {
        if (level == 0) return
        if (bitsPerPixel == 1) {
            val byteIndex = pixel / 8
            val bitIndex = 7 - pixel % 8
            line[byteIndex] = (line[byteIndex].toInt() or (1 shl bitIndex)).toByte()
        } else {
            val byteIndex = pixel / 4
            val shift = (3 - pixel % 4) * 2
            line[byteIndex] = (line[byteIndex].toInt() or (level shl shift)).toByte()
        }
    }

    private class ErrorDiffusionState(val width: Int, channels: Int) {
        var current = Array(channels) { DoubleArray(width) }
        var next = Array(channels) { DoubleArray(width) }
        var leftToRight = true

        fun advanceRow() {
            val oldCurrent = current
            current = next
            next = oldCurrent
            next.forEach { it.fill(0.0) }
            leftToRight = !leftToRight
        }
    }

    private val DOT_DENSITIES = doubleArrayOf(0.0, 0.45 * 255.0, 0.68 * 255.0, 255.0)

    const val MIN_COLOR_BRIGHTNESS = -20
    const val MAX_COLOR_BRIGHTNESS = 40
    const val DEFAULT_COLOR_BRIGHTNESS = 22
    const val MIN_COLOR_VIBRANCE = 0
    const val MAX_COLOR_VIBRANCE = 35
    const val DEFAULT_COLOR_VIBRANCE = 24
    const val MIN_COLOR_CONTRAST = -10
    const val MAX_COLOR_CONTRAST = 20
    const val DEFAULT_COLOR_CONTRAST = 4
    val DEFAULT_PHOTO_PRINT_SPEED = PhotoPrintSpeed.BALANCED
    private const val PHOTO_CONTRAST_PIVOT = 112.0

    private fun clearRange(line: ByteArray, startPixel: Int, endPixel: Int) {
        for (pixel in startPixel..endPixel) {
            val byteIndex = pixel / 8
            val bitIndex = 7 - pixel % 8
            line[byteIndex] = (line[byteIndex].toInt() and (1 shl bitIndex).inv()).toByte()
        }
    }

    private fun packBits(input: ByteArray): ByteArray {
        val output = ByteArrayOutputStream()
        var index = 0
        while (index < input.size) {
            var runLength = 1
            while (index + runLength < input.size && runLength < 128 && input[index] == input[index + runLength]) {
                runLength++
            }

            if (runLength >= 3) {
                output.write(257 - runLength)
                output.write(input[index].toInt() and 0xFF)
                index += runLength
                continue
            }

            val literalStart = index
            index += runLength
            while (index < input.size && index - literalStart < 128) {
                runLength = 1
                while (index + runLength < input.size && runLength < 128 && input[index] == input[index + runLength]) {
                    runLength++
                }
                if (runLength >= 3 || index - literalStart + runLength > 128) break
                index += runLength
            }
            val literalLength = index - literalStart
            output.write(literalLength - 1)
            output.write(input, literalStart, literalLength)
        }
        return output.toByteArray()
    }

    private fun ByteArrayOutputStream.canonCommand(prefix0: Int, prefix1: Int, command: Int, payload: ByteArray) {
        write(prefix0)
        write(prefix1)
        write(command)
        writeLe16(payload.size)
        write(payload)
    }

    private fun ByteArrayOutputStream.writeLe16(value: Int) {
        write(value and 0xFF)
        write((value shr 8) and 0xFF)
    }

    private fun ByteArrayOutputStream.writeBe16(value: Int) {
        write((value shr 8) and 0xFF)
        write(value and 0xFF)
    }

    private fun ByteArrayOutputStream.writeBe32(value: Int) {
        write((value shr 24) and 0xFF)
        write((value shr 16) and 0xFF)
        write((value shr 8) and 0xFF)
        write(value and 0xFF)
    }

    private fun ByteArray.indexOf(marker: ByteArray, startAt: Int = 0): Int {
        if (marker.isEmpty()) return startAt.coerceAtMost(size)
        for (start in startAt..size - marker.size) {
            var matches = true
            for (index in marker.indices) {
                if (this[start + index] != marker[index]) {
                    matches = false
                    break
                }
            }
            if (matches) return start
        }
        return -1
    }

    private fun ByteArray.countOccurrences(marker: ByteArray): Int {
        var count = 0
        var offset = 0
        while (offset <= size - marker.size) {
            val found = indexOf(marker, offset)
            if (found < 0) break
            count++
            offset = found + marker.size
        }
        return count
    }
}
