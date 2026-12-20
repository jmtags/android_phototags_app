package com.phototags

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import com.phototags.print.CanonBjRaster3TestJob
import kotlin.math.floor
import kotlin.math.roundToInt

object PhotoLayoutComposer {
    enum class PrintOrientation(val displayName: String, val description: String) {
        PORTRAIT("Portrait", "Tall page layout"),
        LANDSCAPE("Landscape", "Wide page layout rotated for printing"),
    }

    enum class BoothTemplate(val displayName: String, val description: String) {
        DOUBLE_STRIP("Double strip", "Two matching strips with all four photos"),
        STORY_ROWS("Story rows", "Four full-width moments stacked vertically"),
        SPOTLIGHT("Spotlight grid", "Four portraits in a clean feature grid"),
        CANDY_POP("Candy pop", "Bright pastel frames with playful sticker dots"),
        SWEET_HEARTS("Sweet hearts", "Soft pink photo-card style with heart accents"),
        PARTY_BURST("Party burst", "Electric party frame with bold color corners"),
        FLORAL_GARDEN_4R("Floral garden 4R", "Daisy and leaf 4-photo landscape frame"),
        BIRTHDAY_PARTY_4R("Birthday party 4R", "Balloons, confetti, and cake 4-photo frame"),
        STARRY_NIGHT_4R("Starry night 4R", "Moon and stars 4-photo landscape frame"),
        TROPICAL_SUMMER_4R("Tropical summer 4R", "Bright beach and hibiscus 4-photo frame"),
        DISCO_PARTY_4R("Disco party 4R", "Retro dance floor 4-photo landscape frame"),
        SWEET_LOVE_4R("Sweet love 4R", "Pink hearts and ribbon 4-photo frame"),
        RETRO_POP_4R("Retro pop 4R", "Bold colorful pop-art 4-photo frame"),
        SEA_GLASS_4R("Sea glass 4R", "Beach glass and shells with angled photo frames"),
        LUXE_BLACK_4R("Luxe black 4R", "Black, gold, and emerald event collage"),
        POP_BLOCKS_4R("Pop blocks 4R", "Bold geometric tilted photo collage"),
        ZEN_MOUNTAINS_4R("Zen mountains 4R", "Soft ink landscape collage"),
        SCRAPBOOK_4R("Scrapbook 4R", "Paper craft instant photo collage"),
        CHROME_BUBBLES_4R("Chrome bubbles 4R", "Glossy chrome and bubble frame collage"),
        MODERN_BOTANICAL_4R("Modern botanical 4R", "Minimal botanical 4-photo frame"),
        CHRISTMAS_RUSTIC_4R("Christmas rustic 4R", "Warm wood holiday collage"),
        MYSTIC_MOON_4R("Mystic moon 4R", "Moonlit celestial collage"),
        RETRO_CHRISTMAS_FILM_4R("Retro Christmas film 4R", "Vintage holiday film collage"),
        WINTER_VILLAGE_4R("Winter village 4R", "Snowy village holiday collage"),
        CUTE_HALLOWEEN_4R("Cute Halloween 4R", "Bright candy Halloween collage"),
        GOTHIC_MOON_4R("Gothic moon 4R", "Dark gothic moon collage"),
        NEON_HALLOWEEN_4R("Neon Halloween 4R", "Glowing neon Halloween collage"),
        AUTUMN_PUMPKIN_4R("Autumn pumpkin 4R", "Cozy pumpkin harvest collage"),
        CANDY_CHRISTMAS_4R("Candy Christmas 4R", "Sweet candy holiday collage"),
        ELEGANT_HOLIDAY_4R("Elegant holiday 4R", "Black and gold holiday collage"),
        CUSTOM("Admin template", "Use the uploaded admin background and adjustable photo frames"),
    }

    data class PhotoFrame(
        val left: Float,
        val top: Float,
        val width: Float,
        val height: Float,
        val rotationDegrees: Float = 0f,
    )

    data class BoothPhotoRegion(val photoIndex: Int, val bounds: RectF, val rotationDegrees: Float = 0f)

    /** Photo hit areas in the same unrotated page coordinates used when drawing the layout. */
    fun photoboothPhotoRegions(template: BoothTemplate, width: Int, height: Int, dpi: Int,
                               customTemplate: CustomBoothTemplate? = null): List<BoothPhotoRegion> {
        val margin = (dpi * 0.08f).roundToInt().coerceAtLeast(4)
        val gap = (dpi * 0.06f).roundToInt().coerceAtLeast(3)
        val left = margin; val top = margin; val right = width - margin; val bottom = height - margin
        fun region(index: Int, rect: Rect, card: Boolean = false, rotation: Float = 0f): BoothPhotoRegion {
            val inner = Rect(rect)
            if (card) {
                val inset = (rect.width().coerceAtMost(rect.height()) * 0.035f).roundToInt().coerceAtLeast(4)
                inner.inset(inset, inset)
            }
            return BoothPhotoRegion(index, RectF(inner), rotation)
        }
        val imageFrames = imageTemplateFrames(template)
        if (imageFrames != null || template == BoothTemplate.CUSTOM) {
            val frames = customTemplate?.frames?.take(PHOTOBOOTH_IMAGE_COUNT)
                ?.takeIf { it.size == PHOTOBOOTH_IMAGE_COUNT }
                ?: imageFrames ?: CustomBoothTemplate.defaultFrames()
            return frames.mapIndexed { index, frame ->
                region(index, Rect((frame.left * width).roundToInt(), (frame.top * height).roundToInt(),
                    ((frame.left + frame.width) * width).roundToInt(),
                    ((frame.top + frame.height) * height).roundToInt()), template == BoothTemplate.CUSTOM, frame.rotationDegrees)
            }
        }
        if (template == BoothTemplate.DOUBLE_STRIP) {
            val stripWidth = (right - left - gap) / 2
            val cellHeight = (bottom - top - gap * 3) / 4
            return (0..1).flatMap { strip -> (0..3).map { index ->
                val x = left + strip * (stripWidth + gap); val y = top + index * (cellHeight + gap)
                region(index, Rect(x, y, x + stripWidth, y + cellHeight))
            } }
        }
        if (template == BoothTemplate.STORY_ROWS || template == BoothTemplate.SWEET_HEARTS) {
            val cellHeight = (bottom - top - gap * 3) / 4
            val inset = if (template == BoothTemplate.SWEET_HEARTS) gap / 2 else 0
            return (0..3).map { index ->
                val y = top + index * (cellHeight + gap)
                region(index, Rect(left + inset, y, right - inset, y + cellHeight), template == BoothTemplate.SWEET_HEARTS)
            }
        }
        val halfWidth = (right - left - gap) / 2
        val halfHeight = (bottom - top - gap) / 2
        val card = template == BoothTemplate.CANDY_POP || template == BoothTemplate.PARTY_BURST
        return listOf(
            region(0, Rect(left, top, left + halfWidth, top + halfHeight), card),
            region(1, Rect(left + halfWidth + gap, top, right, top + halfHeight), card),
            region(2, Rect(left, top + halfHeight + gap, left + halfWidth, bottom), card),
            region(3, Rect(left + halfWidth + gap, top + halfHeight + gap, right, bottom), card),
        )
    }

    data class BackgroundPlacement(
        val centerX: Float,
        val centerY: Float,
        val scale: Float,
    ) {
        companion object {
            fun default(): BackgroundPlacement = BackgroundPlacement(0.5f, 0.5f, 1f)
        }
    }

    data class ImagePlacement(
        val centerX: Float,
        val centerY: Float,
        val scale: Float,
    ) {
        companion object {
            fun default(): ImagePlacement = ImagePlacement(0.5f, 0.5f, 1f)
        }
    }

    data class CustomBoothTemplate(
        val background: Bitmap?,
        val frames: List<PhotoFrame>,
        val backgroundPlacement: BackgroundPlacement = BackgroundPlacement.default(),
        val backgroundInFront: Boolean = false,
    ) {
        companion object {
            fun defaultFrames(): List<PhotoFrame> = listOf(
                PhotoFrame(0.08f, 0.08f, 0.40f, 0.38f),
                PhotoFrame(0.52f, 0.08f, 0.40f, 0.38f),
                PhotoFrame(0.08f, 0.54f, 0.40f, 0.38f),
                PhotoFrame(0.52f, 0.54f, 0.40f, 0.38f),
            )
        }
    }

    enum class IdLayout(val displayName: String, val description: String) {
        TWO_BY_TWO("2 x 2 inches", "Four 2 x 2 format portraits with cut guides"),
        ONE_BY_ONE("1 x 1 inch", "Compact ID portraits with cut guides"),
        MIXED("Mixed sheet", "2 x 2 and 1 x 1 portraits on one page"),
    }

    fun composePhotobooth(
        images: List<Bitmap>,
        paperSize: CanonBjRaster3TestJob.PaperSize,
        template: BoothTemplate,
        dpi: Int,
        customTemplate: CustomBoothTemplate? = null,
        orientation: PrintOrientation = PrintOrientation.PORTRAIT,
        prepareForPrinter: Boolean = true,
        photoPlacements: List<ReceiptPhotoPlacement> = emptyList(),
    ): Bitmap {
        require(images.size == PHOTOBOOTH_IMAGE_COUNT)
        val effectiveOrientation = if (imageTemplateFrames(template) != null) PrintOrientation.LANDSCAPE else orientation
        val page = createPage(paperSize, dpi, effectiveOrientation)
        val canvas = Canvas(page)
        val margin = (dpi * 0.08f).roundToInt().coerceAtLeast(4)
        val gap = (dpi * 0.06f).roundToInt().coerceAtLeast(3)
        val left = margin
        val top = margin
        val right = page.width - margin
        val bottom = page.height - margin

        when (template) {
            BoothTemplate.DOUBLE_STRIP -> {
                val stripWidth = (right - left - gap) / 2
                val cellHeight = (bottom - top - gap * 3) / 4
                repeat(2) { strip ->
                    val stripLeft = left + strip * (stripWidth + gap)
                    images.forEachIndexed { index, image ->
                        val cellTop = top + index * (cellHeight + gap)
                        drawCenterCrop(canvas, image, Rect(stripLeft, cellTop, stripLeft + stripWidth, cellTop + cellHeight), photoPlacement = photoPlacements.getOrElse(index) { ReceiptPhotoPlacement() })
                    }
                }
            }

            BoothTemplate.STORY_ROWS -> {
                val cellHeight = (bottom - top - gap * 3) / 4
                images.forEachIndexed { index, image ->
                    val cellTop = top + index * (cellHeight + gap)
                    drawCenterCrop(canvas, image, Rect(left, cellTop, right, cellTop + cellHeight), photoPlacement = photoPlacements.getOrElse(index) { ReceiptPhotoPlacement() })
                }
            }

            BoothTemplate.SPOTLIGHT -> {
                val topHeight = (bottom - top - gap) / 2
                val halfWidth = (right - left - gap) / 2
                drawCenterCrop(canvas, images[0], Rect(left, top, left + halfWidth, top + topHeight), photoPlacement = photoPlacements.getOrElse(0) { ReceiptPhotoPlacement() })
                drawCenterCrop(canvas, images[1], Rect(left + halfWidth + gap, top, right, top + topHeight), photoPlacement = photoPlacements.getOrElse(1) { ReceiptPhotoPlacement() })
                drawCenterCrop(canvas, images[2], Rect(left, top + topHeight + gap, left + halfWidth, bottom), photoPlacement = photoPlacements.getOrElse(2) { ReceiptPhotoPlacement() })
                drawCenterCrop(canvas, images[3], Rect(left + halfWidth + gap, top + topHeight + gap, right, bottom), photoPlacement = photoPlacements.getOrElse(3) { ReceiptPhotoPlacement() })
            }

            BoothTemplate.CANDY_POP -> drawCandyPop(canvas, images, left, top, right, bottom, gap, photoPlacements)

            BoothTemplate.SWEET_HEARTS -> drawSweetHearts(canvas, images, left, top, right, bottom, gap, photoPlacements)

            BoothTemplate.PARTY_BURST -> drawPartyBurst(canvas, images, left, top, right, bottom, gap, photoPlacements)

            BoothTemplate.FLORAL_GARDEN_4R,
            BoothTemplate.BIRTHDAY_PARTY_4R,
            BoothTemplate.STARRY_NIGHT_4R,
            BoothTemplate.TROPICAL_SUMMER_4R,
            BoothTemplate.DISCO_PARTY_4R,
            BoothTemplate.SWEET_LOVE_4R,
            BoothTemplate.RETRO_POP_4R,
            BoothTemplate.SEA_GLASS_4R,
            BoothTemplate.LUXE_BLACK_4R,
            BoothTemplate.POP_BLOCKS_4R,
            BoothTemplate.ZEN_MOUNTAINS_4R,
            BoothTemplate.SCRAPBOOK_4R,
            BoothTemplate.CHROME_BUBBLES_4R,
            BoothTemplate.MODERN_BOTANICAL_4R,
            BoothTemplate.CHRISTMAS_RUSTIC_4R,
            BoothTemplate.MYSTIC_MOON_4R,
            BoothTemplate.RETRO_CHRISTMAS_FILM_4R,
            BoothTemplate.WINTER_VILLAGE_4R,
            BoothTemplate.CUTE_HALLOWEEN_4R,
            BoothTemplate.GOTHIC_MOON_4R,
            BoothTemplate.NEON_HALLOWEEN_4R,
            BoothTemplate.AUTUMN_PUMPKIN_4R,
            BoothTemplate.CANDY_CHRISTMAS_4R,
            BoothTemplate.ELEGANT_HOLIDAY_4R -> drawImageTemplate(canvas, images, customTemplate, template, photoPlacements)

            BoothTemplate.CUSTOM -> drawCustomTemplate(canvas, images, customTemplate, photoPlacements)
        }
        return if (prepareForPrinter) prepareForPrinter(page, paperSize, dpi, effectiveOrientation) else page
    }

    fun imageTemplateFrames(template: BoothTemplate): List<PhotoFrame>? = when (template) {
        BoothTemplate.FLORAL_GARDEN_4R -> listOf(
            PhotoFrame(0.0488f, 0.0605f, 0.4310f, 0.3984f),
            PhotoFrame(0.5202f, 0.0605f, 0.4310f, 0.4004f),
            PhotoFrame(0.0469f, 0.5293f, 0.4329f, 0.3975f),
            PhotoFrame(0.5202f, 0.5293f, 0.4310f, 0.3975f),
        )
        BoothTemplate.BIRTHDAY_PARTY_4R -> listOf(
            PhotoFrame(0.0827f, 0.0820f, 0.4004f, 0.3789f),
            PhotoFrame(0.5163f, 0.0820f, 0.4010f, 0.3779f),
            PhotoFrame(0.0827f, 0.4961f, 0.4010f, 0.3770f),
            PhotoFrame(0.5169f, 0.4961f, 0.4004f, 0.3770f),
        )
        BoothTemplate.STARRY_NIGHT_4R -> listOf(
            PhotoFrame(0.1061f, 0.0967f, 0.3724f, 0.3682f),
            PhotoFrame(0.5215f, 0.0967f, 0.3737f, 0.3682f),
            PhotoFrame(0.1061f, 0.5195f, 0.3724f, 0.3672f),
            PhotoFrame(0.5215f, 0.5195f, 0.3737f, 0.3682f),
        )
        BoothTemplate.TROPICAL_SUMMER_4R -> listOf(
            PhotoFrame(0.0846f, 0.1113f, 0.4010f, 0.3594f),
            PhotoFrame(0.5143f, 0.1113f, 0.4023f, 0.3594f),
            PhotoFrame(0.0846f, 0.5078f, 0.4004f, 0.3438f),
            PhotoFrame(0.5137f, 0.5078f, 0.4030f, 0.3438f),
        )
        BoothTemplate.DISCO_PARTY_4R -> listOf(
            PhotoFrame(0.0775f, 0.0811f, 0.3913f, 0.3730f),
            PhotoFrame(0.5312f, 0.0811f, 0.3919f, 0.3730f),
            PhotoFrame(0.0775f, 0.5146f, 0.3913f, 0.3721f),
            PhotoFrame(0.5312f, 0.5146f, 0.3919f, 0.3721f),
        )
        BoothTemplate.SWEET_LOVE_4R -> listOf(
            PhotoFrame(0.0951f, 0.1074f, 0.3926f, 0.3398f),
            PhotoFrame(0.5124f, 0.1074f, 0.3926f, 0.3398f),
            PhotoFrame(0.0951f, 0.4834f, 0.3926f, 0.3398f),
            PhotoFrame(0.5124f, 0.4834f, 0.3926f, 0.3398f),
        )
        BoothTemplate.RETRO_POP_4R -> listOf(
            PhotoFrame(0.1120f, 0.1055f, 0.3678f, 0.3418f),
            PhotoFrame(0.5215f, 0.1055f, 0.3665f, 0.3418f),
            PhotoFrame(0.1120f, 0.5049f, 0.3678f, 0.3418f),
            PhotoFrame(0.5215f, 0.5049f, 0.3665f, 0.3418f),
        )
        BoothTemplate.SEA_GLASS_4R -> listOf(
            PhotoFrame(0.0469f, 0.0566f, 0.3568f, 0.3545f, -7f),
            PhotoFrame(0.6992f, 0.1064f, 0.2051f, 0.2939f, 5f),
            PhotoFrame(0.2956f, 0.3906f, 0.2122f, 0.4912f),
            PhotoFrame(0.5651f, 0.5146f, 0.3926f, 0.3730f, 5f),
        )
        BoothTemplate.LUXE_BLACK_4R -> listOf(
            PhotoFrame(0.0671f, 0.0586f, 0.1829f, 0.3730f),
            PhotoFrame(0.2962f, 0.1338f, 0.5332f, 0.4717f),
            PhotoFrame(0.0671f, 0.4785f, 0.1829f, 0.3809f),
            PhotoFrame(0.7884f, 0.6602f, 0.1602f, 0.2441f),
        )
        BoothTemplate.POP_BLOCKS_4R -> listOf(
            PhotoFrame(0.3333f, 0.0625f, 0.5020f, 0.4316f, 3f),
            PhotoFrame(0.0495f, 0.1172f, 0.2331f, 0.7666f, -2f),
            PhotoFrame(0.3809f, 0.5381f, 0.2044f, 0.3066f, 3f),
            PhotoFrame(0.6322f, 0.6631f, 0.3301f, 0.1514f),
        )
        BoothTemplate.ZEN_MOUNTAINS_4R -> listOf(
            PhotoFrame(0.1348f, 0.0771f, 0.2012f, 0.2920f, -1f),
            PhotoFrame(0.5905f, 0.0928f, 0.1693f, 0.5127f),
            PhotoFrame(0.7852f, 0.2627f, 0.1751f, 0.4521f, -2f),
            PhotoFrame(0.0482f, 0.4561f, 0.5000f, 0.4492f),
        )
        BoothTemplate.SCRAPBOOK_4R -> listOf(
            PhotoFrame(0.0488f, 0.1191f, 0.3984f, 0.6484f, -5f),
            PhotoFrame(0.5143f, 0.1055f, 0.2116f, 0.3145f, 5f),
            PhotoFrame(0.4967f, 0.5420f, 0.1966f, 0.3027f, -5f),
            PhotoFrame(0.7220f, 0.4180f, 0.2454f, 0.4463f, 5f),
        )
        BoothTemplate.CHROME_BUBBLES_4R -> listOf(
            PhotoFrame(0.0625f, 0.0840f, 0.5579f, 0.3408f),
            PhotoFrame(0.6745f, 0.1074f, 0.2715f, 0.7031f),
            PhotoFrame(0.0879f, 0.5273f, 0.2402f, 0.3340f, -10f),
            PhotoFrame(0.3822f, 0.5225f, 0.2363f, 0.3320f, 10f),
        )
        BoothTemplate.MODERN_BOTANICAL_4R -> listOf(
            PhotoFrame(0.1016f, 0.0918f, 0.5189f, 0.4824f),
            PhotoFrame(0.6556f, 0.0830f, 0.2435f, 0.5029f),
            PhotoFrame(0.1764f, 0.6143f, 0.3223f, 0.2754f),
            PhotoFrame(0.5423f, 0.6328f, 0.2826f, 0.2656f),
        )
        BoothTemplate.CHRISTMAS_RUSTIC_4R -> listOf(
            PhotoFrame(0.1094f, 0.0977f, 0.5078f, 0.3984f),
            PhotoFrame(0.6823f, 0.1289f, 0.2474f, 0.5547f),
            PhotoFrame(0.0469f, 0.6094f, 0.2630f, 0.2383f),
            PhotoFrame(0.3646f, 0.6016f, 0.2630f, 0.2422f),
        )
        BoothTemplate.MYSTIC_MOON_4R -> listOf(
            PhotoFrame(0.0859f, 0.1172f, 0.3411f, 0.7773f),
            PhotoFrame(0.5026f, 0.0430f, 0.2969f, 0.2266f),
            PhotoFrame(0.5026f, 0.3281f, 0.2969f, 0.2227f),
            PhotoFrame(0.4609f, 0.6133f, 0.4193f, 0.2891f),
        )
        BoothTemplate.RETRO_CHRISTMAS_FILM_4R -> listOf(
            PhotoFrame(0.1458f, 0.1367f, 0.3438f, 0.2852f, 2f),
            PhotoFrame(0.5156f, 0.0781f, 0.3047f, 0.2891f, -3f),
            PhotoFrame(0.1719f, 0.4844f, 0.3021f, 0.3633f, -5f),
            PhotoFrame(0.5599f, 0.4570f, 0.3125f, 0.3711f, 5f),
        )
        BoothTemplate.WINTER_VILLAGE_4R -> listOf(
            PhotoFrame(0.0443f, 0.1133f, 0.1719f, 0.3984f),
            PhotoFrame(0.2708f, 0.0781f, 0.4531f, 0.3711f),
            PhotoFrame(0.2604f, 0.5156f, 0.4583f, 0.3711f),
            PhotoFrame(0.7760f, 0.5039f, 0.1693f, 0.3867f),
        )
        BoothTemplate.CUTE_HALLOWEEN_4R -> listOf(
            PhotoFrame(0.0495f, 0.1406f, 0.4010f, 0.5898f, -7f),
            PhotoFrame(0.4844f, 0.0430f, 0.2656f, 0.3555f, 5f),
            PhotoFrame(0.4844f, 0.5000f, 0.2083f, 0.3125f, -5f),
            PhotoFrame(0.7318f, 0.4453f, 0.2422f, 0.3242f, 6f),
        )
        BoothTemplate.GOTHIC_MOON_4R -> listOf(
            PhotoFrame(0.0573f, 0.0703f, 0.1510f, 0.3633f),
            PhotoFrame(0.2839f, 0.2305f, 0.4896f, 0.4336f),
            PhotoFrame(0.0703f, 0.5156f, 0.1510f, 0.3555f),
            PhotoFrame(0.7708f, 0.6133f, 0.1719f, 0.2617f),
        )
        BoothTemplate.NEON_HALLOWEEN_4R -> listOf(
            PhotoFrame(0.0833f, 0.1641f, 0.5417f, 0.2656f),
            PhotoFrame(0.6927f, 0.1836f, 0.2396f, 0.5664f),
            PhotoFrame(0.1068f, 0.5391f, 0.2135f, 0.3164f),
            PhotoFrame(0.4010f, 0.5391f, 0.2109f, 0.3164f),
        )
        BoothTemplate.AUTUMN_PUMPKIN_4R -> listOf(
            PhotoFrame(0.0521f, 0.0781f, 0.3229f, 0.3203f),
            PhotoFrame(0.4036f, 0.2070f, 0.2240f, 0.5430f),
            PhotoFrame(0.6823f, 0.1289f, 0.1927f, 0.2852f),
            PhotoFrame(0.6589f, 0.5273f, 0.3047f, 0.3047f),
        )
        BoothTemplate.CANDY_CHRISTMAS_4R -> listOf(
            PhotoFrame(0.1068f, 0.0586f, 0.3620f, 0.3984f, -7f),
            PhotoFrame(0.5495f, 0.0938f, 0.3411f, 0.3594f, 5f),
            PhotoFrame(0.1068f, 0.4805f, 0.3646f, 0.4141f, -7f),
            PhotoFrame(0.5495f, 0.5430f, 0.3438f, 0.3398f, -3f),
        )
        BoothTemplate.ELEGANT_HOLIDAY_4R -> listOf(
            PhotoFrame(0.0547f, 0.0703f, 0.1667f, 0.3789f),
            PhotoFrame(0.2656f, 0.1836f, 0.5052f, 0.4844f),
            PhotoFrame(0.0547f, 0.5000f, 0.1667f, 0.3789f),
            PhotoFrame(0.8047f, 0.6055f, 0.1641f, 0.2500f),
        )
        else -> null
    }

    fun effectivePhotoboothOrientation(
        template: BoothTemplate,
        requestedOrientation: PrintOrientation,
    ): PrintOrientation = if (imageTemplateFrames(template) != null) PrintOrientation.LANDSCAPE else requestedOrientation

    fun composeIdSheet(
        image: Bitmap,
        paperSize: CanonBjRaster3TestJob.PaperSize,
        layout: IdLayout,
        dpi: Int,
        imagePlacement: ImagePlacement = ImagePlacement.default(),
        orientation: PrintOrientation = PrintOrientation.PORTRAIT,
        prepareForPrinter: Boolean = true,
    ): Bitmap {
        val page = createPage(paperSize, dpi, orientation)
        val canvas = Canvas(page)
        val margin = (dpi * 0.04f).roundToInt().coerceAtLeast(2)
        val gap = (dpi * 0.03f).roundToInt().coerceAtLeast(2)
        when (layout) {
            IdLayout.TWO_BY_TWO -> drawTwoByTwoSheet(canvas, image, dpi, margin, gap, imagePlacement)
            IdLayout.ONE_BY_ONE -> drawIdGrid(canvas, image, dpi, dpi, margin, gap, imagePlacement)
            IdLayout.MIXED -> drawMixedIdSheet(canvas, image, dpi, margin, gap, imagePlacement)
        }
        return if (prepareForPrinter) prepareForPrinter(page, paperSize, dpi, orientation) else page
    }

    private fun createPage(
        paperSize: CanonBjRaster3TestJob.PaperSize,
        dpi: Int,
        orientation: PrintOrientation,
    ): Bitmap {
        val portraitWidth = paperSize.rasterWidthDots(dpi)
        val portraitHeight = paperSize.rasterHeightDots(dpi)
        val width = if (orientation == PrintOrientation.LANDSCAPE) portraitHeight else portraitWidth
        val height = if (orientation == PrintOrientation.LANDSCAPE) portraitWidth else portraitHeight
        return Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.WHITE) }
    }

    private fun prepareForPrinter(
        page: Bitmap,
        paperSize: CanonBjRaster3TestJob.PaperSize,
        dpi: Int,
        orientation: PrintOrientation,
    ): Bitmap {
        if (orientation == PrintOrientation.PORTRAIT) return page
        val output = Bitmap.createBitmap(
            paperSize.rasterWidthDots(dpi),
            paperSize.rasterHeightDots(dpi),
            Bitmap.Config.ARGB_8888,
        ).apply { eraseColor(Color.WHITE) }
        Canvas(output).apply {
            translate(output.width.toFloat(), 0f)
            rotate(90f)
            drawBitmap(page, 0f, 0f, IMAGE_PAINT)
        }
        page.recycle()
        return output
    }

    private fun drawIdGrid(
        canvas: Canvas,
        image: Bitmap,
        tileWidth: Int,
        tileHeight: Int,
        margin: Int,
        gap: Int,
        imagePlacement: ImagePlacement,
    ) {
        val availableWidth = canvas.width - margin * 2
        val availableHeight = canvas.height - margin * 2
        val columns = floor((availableWidth + gap).toDouble() / (tileWidth + gap)).toInt().coerceAtLeast(1)
        val rows = floor((availableHeight + gap).toDouble() / (tileHeight + gap)).toInt().coerceAtLeast(1)
        val usedWidth = columns * tileWidth + (columns - 1) * gap
        val usedHeight = rows * tileHeight + (rows - 1) * gap
        val startX = (canvas.width - usedWidth) / 2
        val startY = (canvas.height - usedHeight) / 2
        repeat(rows) { row ->
            repeat(columns) { column ->
                val left = startX + column * (tileWidth + gap)
                val top = startY + row * (tileHeight + gap)
                drawIdPhoto(canvas, image, Rect(left, top, left + tileWidth, top + tileHeight), imagePlacement)
            }
        }
    }

    private fun drawTwoByTwoSheet(
        canvas: Canvas,
        image: Bitmap,
        dpi: Int,
        margin: Int,
        gap: Int,
        imagePlacement: ImagePlacement,
    ) {
        val columns = if (canvas.width >= canvas.height) 3 else 2
        val rows = if (canvas.width >= canvas.height) 2 else 3
        val tileSize = minOf(
            dpi * 2,
            (canvas.width - margin * 2 - gap * (columns - 1)) / columns,
            (canvas.height - margin * 2 - gap * (rows - 1)) / rows,
        )
        val usedWidth = columns * tileSize + (columns - 1) * gap
        val usedHeight = rows * tileSize + (rows - 1) * gap
        val startX = (canvas.width - usedWidth) / 2
        val startY = (canvas.height - usedHeight) / 2
        repeat(rows) { row ->
            repeat(columns) { column ->
                val left = startX + column * (tileSize + gap)
                val top = startY + row * (tileSize + gap)
                drawIdPhoto(canvas, image, Rect(left, top, left + tileSize, top + tileSize), imagePlacement)
            }
        }
    }

    private fun drawMixedIdSheet(
        canvas: Canvas,
        image: Bitmap,
        dpi: Int,
        margin: Int,
        gap: Int,
        imagePlacement: ImagePlacement,
    ) {
        val largeNatural = dpi * 2
        val smallNatural = dpi
        if (canvas.height >= canvas.width) {
            val naturalWidth = maxOf(largeNatural * 2 + gap, smallNatural * 4 + gap * 3)
            val naturalHeight = largeNatural * 2 + smallNatural * 2 + gap * 3
            val scale = minOf(
                1f,
                (canvas.width - margin * 2).toFloat() / naturalWidth,
                (canvas.height - margin * 2).toFloat() / naturalHeight,
            )
            val large = (largeNatural * scale).roundToInt()
            val small = (smallNatural * scale).roundToInt()
            val scaledGap = (gap * scale).roundToInt().coerceAtLeast(1)
            val largeWidth = large * 2 + scaledGap
            val smallWidth = small * 4 + scaledGap * 3
            val usedHeight = large * 2 + small * 2 + scaledGap * 3
            val startY = (canvas.height - usedHeight) / 2
            val largeStartX = (canvas.width - largeWidth) / 2
            repeat(2) { row ->
                repeat(2) { column ->
                    val left = largeStartX + column * (large + scaledGap)
                    val top = startY + row * (large + scaledGap)
                    drawIdPhoto(canvas, image, Rect(left, top, left + large, top + large), imagePlacement)
                }
            }
            val smallStartX = (canvas.width - smallWidth) / 2
            val smallStartY = startY + large * 2 + scaledGap * 2
            repeat(2) { row ->
                repeat(4) { column ->
                    val left = smallStartX + column * (small + scaledGap)
                    val top = smallStartY + row * (small + scaledGap)
                    drawIdPhoto(canvas, image, Rect(left, top, left + small, top + small), imagePlacement)
                }
            }
        } else {
            val naturalWidth = largeNatural * 2 + smallNatural * 2 + gap * 3
            val naturalHeight = maxOf(largeNatural * 2 + gap, smallNatural * 4 + gap * 3)
            val scale = minOf(
                1f,
                (canvas.width - margin * 2).toFloat() / naturalWidth,
                (canvas.height - margin * 2).toFloat() / naturalHeight,
            )
            val large = (largeNatural * scale).roundToInt()
            val small = (smallNatural * scale).roundToInt()
            val scaledGap = (gap * scale).roundToInt().coerceAtLeast(1)
            val largeHeight = large * 2 + scaledGap
            val smallHeight = small * 4 + scaledGap * 3
            val usedWidth = large * 2 + small * 2 + scaledGap * 3
            val startX = (canvas.width - usedWidth) / 2
            val largeStartY = (canvas.height - largeHeight) / 2
            repeat(2) { row ->
                repeat(2) { column ->
                    val left = startX + column * (large + scaledGap)
                    val top = largeStartY + row * (large + scaledGap)
                    drawIdPhoto(canvas, image, Rect(left, top, left + large, top + large), imagePlacement)
                }
            }
            val smallStartX = startX + large * 2 + scaledGap * 2
            val smallStartY = (canvas.height - smallHeight) / 2
            repeat(4) { row ->
                repeat(2) { column ->
                    val left = smallStartX + column * (small + scaledGap)
                    val top = smallStartY + row * (small + scaledGap)
                    drawIdPhoto(canvas, image, Rect(left, top, left + small, top + small), imagePlacement)
                }
            }
        }
    }

    private fun drawIdPhoto(canvas: Canvas, image: Bitmap, destination: Rect, imagePlacement: ImagePlacement) {
        drawCenterCrop(canvas, image, destination, imagePlacement)
        canvas.drawRect(destination, CUT_GUIDE_PAINT)
    }

    private fun drawCandyPop(canvas: Canvas, images: List<Bitmap>, left: Int, top: Int, right: Int, bottom: Int, gap: Int, placements: List<ReceiptPhotoPlacement>) {
        canvas.drawColor(Color.rgb(255, 244, 249))
        drawConfetti(canvas, Color.rgb(255, 107, 139), Color.rgb(44, 204, 211), Color.rgb(255, 205, 64))
        val photoWidth = (right - left - gap) / 2
        val photoHeight = (bottom - top - gap) / 2
        drawPhotoCard(canvas, images[0], Rect(left, top, left + photoWidth, top + photoHeight), Color.WHITE, Color.rgb(255, 117, 171), photoPlacement = placements.getOrElse(0) { ReceiptPhotoPlacement() })
        drawPhotoCard(canvas, images[1], Rect(left + photoWidth + gap, top, right, top + photoHeight), Color.WHITE, Color.rgb(44, 204, 211), photoPlacement = placements.getOrElse(1) { ReceiptPhotoPlacement() })
        drawPhotoCard(canvas, images[2], Rect(left, top + photoHeight + gap, left + photoWidth, bottom), Color.WHITE, Color.rgb(255, 205, 64), photoPlacement = placements.getOrElse(2) { ReceiptPhotoPlacement() })
        drawPhotoCard(canvas, images[3], Rect(left + photoWidth + gap, top + photoHeight + gap, right, bottom), Color.WHITE, Color.rgb(111, 107, 255), photoPlacement = placements.getOrElse(3) { ReceiptPhotoPlacement() })
        drawBubble(canvas, (left + right) / 2, (top + bottom) / 2, "CUTE", Color.rgb(255, 117, 171))
    }

    private fun drawSweetHearts(canvas: Canvas, images: List<Bitmap>, left: Int, top: Int, right: Int, bottom: Int, gap: Int, placements: List<ReceiptPhotoPlacement>) {
        canvas.drawColor(Color.rgb(255, 239, 244))
        val cellHeight = (bottom - top - gap * 3) / 4
        images.forEachIndexed { index, image ->
            val cellTop = top + index * (cellHeight + gap)
            val inset = gap / 2
            drawPhotoCard(
                canvas,
                image,
                Rect(left + inset, cellTop, right - inset, cellTop + cellHeight),
                Color.WHITE,
                Color.rgb(246, 92, 136),
                photoPlacement = placements.getOrElse(index) { ReceiptPhotoPlacement() },
            )
        }
        drawHeart(canvas, left + gap * 2, top + gap * 2, gap * 2, Color.rgb(246, 92, 136))
        drawHeart(canvas, right - gap * 3, bottom - gap * 3, gap * 2, Color.rgb(111, 107, 255))
        drawBubble(canvas, (left + right) / 2, bottom - gap * 2, "PHOTO LOVE", Color.rgb(246, 92, 136))
    }

    private fun drawPartyBurst(canvas: Canvas, images: List<Bitmap>, left: Int, top: Int, right: Int, bottom: Int, gap: Int, placements: List<ReceiptPhotoPlacement>) {
        canvas.drawColor(Color.rgb(248, 252, 255))
        val corner = (right - left) / 4
        BURST_PAINT.color = Color.rgb(53, 104, 255)
        canvas.drawRect(0f, 0f, corner.toFloat(), corner.toFloat(), BURST_PAINT)
        BURST_PAINT.color = Color.rgb(16, 167, 121)
        canvas.drawRect((canvas.width - corner).toFloat(), (canvas.height - corner).toFloat(), canvas.width.toFloat(), canvas.height.toFloat(), BURST_PAINT)
        BURST_PAINT.color = Color.rgb(255, 205, 64)
        canvas.drawCircle((right - gap).toFloat(), (top + gap).toFloat(), (gap * 2).toFloat(), BURST_PAINT)
        val topHeight = (bottom - top - gap) / 2
        val halfWidth = (right - left - gap) / 2
        drawPhotoCard(canvas, images[0], Rect(left, top, left + halfWidth, top + topHeight), Color.WHITE, Color.rgb(53, 104, 255), photoPlacement = placements.getOrElse(0) { ReceiptPhotoPlacement() })
        drawPhotoCard(canvas, images[1], Rect(left + halfWidth + gap, top, right, top + topHeight), Color.WHITE, Color.rgb(240, 68, 120), photoPlacement = placements.getOrElse(1) { ReceiptPhotoPlacement() })
        drawPhotoCard(canvas, images[2], Rect(left, top + topHeight + gap, left + halfWidth, bottom), Color.WHITE, Color.rgb(16, 167, 121), photoPlacement = placements.getOrElse(2) { ReceiptPhotoPlacement() })
        drawPhotoCard(canvas, images[3], Rect(left + halfWidth + gap, top + topHeight + gap, right, bottom), Color.WHITE, Color.rgb(255, 205, 64), photoPlacement = placements.getOrElse(3) { ReceiptPhotoPlacement() })
    }

    private fun drawCustomTemplate(canvas: Canvas, images: List<Bitmap>, customTemplate: CustomBoothTemplate?, placements: List<ReceiptPhotoPlacement>) {
        val background = customTemplate?.background
        if (background == null || customTemplate.backgroundInFront) {
            canvas.drawColor(Color.rgb(248, 252, 255))
        } else {
            drawBackground(canvas, background, customTemplate.backgroundPlacement)
        }
        val frames = customTemplate?.frames?.take(PHOTOBOOTH_IMAGE_COUNT)
            ?.takeIf { it.size == PHOTOBOOTH_IMAGE_COUNT }
            ?: CustomBoothTemplate.defaultFrames()
        frames.forEachIndexed { index, frame ->
            val destination = Rect(
                (frame.left * canvas.width).roundToInt(),
                (frame.top * canvas.height).roundToInt(),
                ((frame.left + frame.width) * canvas.width).roundToInt(),
                ((frame.top + frame.height) * canvas.height).roundToInt(),
            )
            drawPhotoCard(
                canvas,
                images[index],
                destination,
                Color.WHITE,
                Color.WHITE,
                rotationDegrees = frame.rotationDegrees,
                photoPlacement = placements.getOrElse(index) { ReceiptPhotoPlacement() },
            )
        }
        if (background != null && customTemplate.backgroundInFront) {
            drawBackground(canvas, background, customTemplate.backgroundPlacement)
        }
    }

    private fun drawImageTemplate(
        canvas: Canvas,
        images: List<Bitmap>,
        customTemplate: CustomBoothTemplate?,
        template: BoothTemplate,
        placements: List<ReceiptPhotoPlacement>,
    ) {
        val background = customTemplate?.background
        if (background == null) {
            canvas.drawColor(Color.WHITE)
        } else {
            canvas.drawBitmap(background, null, Rect(0, 0, canvas.width, canvas.height), IMAGE_PAINT)
        }
        val frames = customTemplate?.frames?.take(PHOTOBOOTH_IMAGE_COUNT)
            ?.takeIf { it.size == PHOTOBOOTH_IMAGE_COUNT }
            ?: imageTemplateFrames(template)
            ?: CustomBoothTemplate.defaultFrames()
        frames.forEachIndexed { index, frame ->
            val destination = Rect(
                (frame.left * canvas.width).roundToInt(),
                (frame.top * canvas.height).roundToInt(),
                ((frame.left + frame.width) * canvas.width).roundToInt(),
                ((frame.top + frame.height) * canvas.height).roundToInt(),
            )
            drawCenterCrop(canvas, images[index], destination, rotationDegrees = frame.rotationDegrees, photoPlacement = placements.getOrElse(index) { ReceiptPhotoPlacement() })
        }
    }

    private fun drawBackground(canvas: Canvas, image: Bitmap, placement: BackgroundPlacement) {
        val canvasRatio = canvas.width.toFloat() / canvas.height
        val imageRatio = image.width.toFloat() / image.height
        val baseWidth: Float
        val baseHeight: Float
        if (imageRatio > canvasRatio) {
            baseHeight = canvas.height.toFloat()
            baseWidth = baseHeight * imageRatio
        } else {
            baseWidth = canvas.width.toFloat()
            baseHeight = baseWidth / imageRatio
        }
        val width = baseWidth * placement.scale.coerceIn(0.25f, 3f)
        val height = baseHeight * placement.scale.coerceIn(0.25f, 3f)
        val centerX = placement.centerX * canvas.width
        val centerY = placement.centerY * canvas.height
        canvas.drawBitmap(
            image,
            null,
            RectF(centerX - width / 2f, centerY - height / 2f, centerX + width / 2f, centerY + height / 2f),
            IMAGE_PAINT,
        )
    }

    private fun drawPhotoCard(
        canvas: Canvas,
        image: Bitmap,
        destination: Rect,
        fillColor: Int,
        strokeColor: Int,
        rotationDegrees: Float = 0f,
        photoPlacement: ReceiptPhotoPlacement = ReceiptPhotoPlacement(),
    ) {
        val saved = canvas.save()
        if (rotationDegrees != 0f) {
            canvas.rotate(rotationDegrees, destination.exactCenterX(), destination.exactCenterY())
        }
        val outer = RectF(destination)
        CARD_PAINT.color = fillColor
        CARD_STROKE_PAINT.color = strokeColor
        val radius = destination.width().coerceAtMost(destination.height()) * 0.035f
        canvas.drawRoundRect(outer, radius, radius, CARD_PAINT)
        canvas.drawRoundRect(outer, radius, radius, CARD_STROKE_PAINT)
        val inset = (destination.width().coerceAtMost(destination.height()) * 0.035f).roundToInt().coerceAtLeast(4)
        drawCenterCrop(
            canvas,
            image,
            Rect(destination.left + inset, destination.top + inset, destination.right - inset, destination.bottom - inset),
            photoPlacement = photoPlacement,
        )
        canvas.restoreToCount(saved)
    }

    private fun drawConfetti(canvas: Canvas, first: Int, second: Int, third: Int) {
        val colors = intArrayOf(first, second, third)
        val radius = (canvas.width.coerceAtMost(canvas.height) * 0.012f).coerceAtLeast(3f)
        repeat(28) { index ->
            CONFETTI_PAINT.color = colors[index % colors.size]
            val x = ((index * 47) % canvas.width).toFloat()
            val y = ((index * 83) % canvas.height).toFloat()
            canvas.drawCircle(x, y, radius + (index % 3), CONFETTI_PAINT)
        }
    }

    private fun drawBubble(canvas: Canvas, centerX: Int, centerY: Int, label: String, color: Int) {
        val textWidth = BUBBLE_TEXT_PAINT.measureText(label)
        val padX = textWidth * 0.28f
        val padY = BUBBLE_TEXT_PAINT.textSize * 0.55f
        val bubble = RectF(centerX - textWidth / 2 - padX, centerY - padY, centerX + textWidth / 2 + padX, centerY + padY)
        BUBBLE_PAINT.color = color
        canvas.drawRoundRect(bubble, bubble.height() / 2, bubble.height() / 2, BUBBLE_PAINT)
        canvas.drawText(label, centerX.toFloat(), centerY + BUBBLE_TEXT_PAINT.textSize * 0.34f, BUBBLE_TEXT_PAINT)
    }

    private fun drawHeart(canvas: Canvas, centerX: Int, centerY: Int, size: Int, color: Int) {
        val half = size / 2f
        val path = Path().apply {
            moveTo(centerX.toFloat(), centerY + half)
            cubicTo(centerX - size.toFloat(), centerY - half * 0.15f, centerX - half, centerY - half, centerX.toFloat(), centerY - half * 0.25f)
            cubicTo(centerX + half, centerY - half, centerX + size.toFloat(), centerY - half * 0.15f, centerX.toFloat(), centerY + half)
            close()
        }
        HEART_PAINT.color = color
        canvas.drawPath(path, HEART_PAINT)
    }

    private fun drawCenterCrop(
        canvas: Canvas,
        image: Bitmap,
        destination: Rect,
        placement: ImagePlacement = ImagePlacement.default(),
        rotationDegrees: Float = 0f,
        photoPlacement: ReceiptPhotoPlacement = ReceiptPhotoPlacement(),
    ) {
        if (destination.width() <= 0 || destination.height() <= 0 || image.width <= 0 || image.height <= 0) return
        if (photoPlacement != ReceiptPhotoPlacement()) {
            val bounds = ReceiptPhotoGeometry.bounds(image.width, image.height, destination.width().toFloat(), destination.height().toFloat(), photoPlacement)
            val saved = canvas.save()
            if (rotationDegrees != 0f) canvas.rotate(rotationDegrees, destination.exactCenterX(), destination.exactCenterY())
            canvas.clipRect(destination)
            canvas.drawBitmap(image, null, RectF(destination.left + bounds.left, destination.top + bounds.top,
                destination.left + bounds.left + bounds.width, destination.top + bounds.top + bounds.height), IMAGE_PAINT)
            canvas.restoreToCount(saved)
            return
        }
        val destinationRatio = destination.width().toFloat() / destination.height()
        val sourceRatio = image.width.toFloat() / image.height
        val baseWidth: Float
        val baseHeight: Float
        if (sourceRatio > destinationRatio) {
            baseWidth = image.height * destinationRatio
            baseHeight = image.height.toFloat()
        } else {
            baseWidth = image.width.toFloat()
            baseHeight = image.width / destinationRatio
        }
        val zoom = placement.scale.coerceIn(1f, 3f)
        val sourceWidth = (baseWidth / zoom).roundToInt().coerceIn(1, image.width)
        val sourceHeight = (baseHeight / zoom).roundToInt().coerceIn(1, image.height)
        val centerX = placement.centerX.coerceIn(0f, 1f) * image.width
        val centerY = placement.centerY.coerceIn(0f, 1f) * image.height
        val left = (centerX - sourceWidth / 2f).roundToInt().coerceIn(0, image.width - sourceWidth)
        val top = (centerY - sourceHeight / 2f).roundToInt().coerceIn(0, image.height - sourceHeight)
        val source = Rect(left, top, left + sourceWidth, top + sourceHeight)
        val saved = if (rotationDegrees != 0f) {
            canvas.save().also {
                canvas.rotate(rotationDegrees, destination.exactCenterX(), destination.exactCenterY())
                canvas.clipRect(destination)
            }
        } else {
            -1
        }
        canvas.drawBitmap(image, source, destination, IMAGE_PAINT)
        if (saved >= 0) canvas.restoreToCount(saved)
    }

    private val IMAGE_PAINT = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val CARD_PAINT = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val CARD_STROKE_PAINT = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 4f
    }
    private val CONFETTI_PAINT = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val BURST_PAINT = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val HEART_PAINT = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val BUBBLE_PAINT = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val BUBBLE_TEXT_PAINT = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textAlign = Paint.Align.CENTER
        textSize = 34f
        typeface = android.graphics.Typeface.create("sans-serif-black", android.graphics.Typeface.NORMAL)
    }
    private val CUT_GUIDE_PAINT = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(185, 190, 200)
        style = Paint.Style.STROKE
        strokeWidth = 1f
    }

    private const val PHOTOBOOTH_IMAGE_COUNT = 4
}
