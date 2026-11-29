package com.phototags

import android.content.res.Resources
import android.graphics.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt
import kotlin.math.cos
import kotlin.math.sin

internal object NewspaperComposer {
    fun compose(resources: Resources, photos: List<Bitmap>, count: Int,
                placements: List<ReceiptPhotoPlacement>, width: Int = NewspaperLayout.WIDTH,
                template: NewspaperTemplate = NewspaperTemplate.DAILY_MOMENT,
                zodiac: NewspaperZodiac? = null, brandingName: String? = null,
                customLayout: NewspaperAdminLayout? = null, includePhotos: Boolean = true): Bitmap {
        require(photos.size == count && count in template.frameCounts)
        require(customLayout == null || (customLayout.template == template && customLayout.count == count))
        val height = (width * NewspaperLayout.HEIGHT.toFloat() / NewspaperLayout.WIDTH).roundToInt()
        val output = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        try {
            val canvas = Canvas(output)
            canvas.drawColor(Color.WHITE)
            canvas.scale(width.toFloat() / NewspaperLayout.WIDTH, height.toFloat() / NewspaperLayout.HEIGHT)
            val date = SimpleDateFormat("MMMM d, yyyy", Locale.US).format(Date()).uppercase(Locale.US)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            val elements = customLayout?.elements(date, zodiac, brandingName)
                ?: NewspaperPageDesign.elements(template, count, date, zodiac, brandingName)
            for (element in elements) {
                paint.reset()
                paint.isAntiAlias = true
                paint.isFilterBitmap = true
                paint.color = Color.BLACK
                when (element) {
                    is NewspaperPageDesign.ZodiacIcon -> NewspaperZodiacDrawable(element.animal).apply {
                        val b = element.box
                        setBounds(b.left.toInt(), b.top.toInt(), b.right.toInt(), b.bottom.toInt())
                    }.draw(canvas)
                    is NewspaperPageDesign.Text -> drawText(canvas, paint, element)
                    is NewspaperPageDesign.Paragraph -> drawParagraph(canvas, paint, element)
                    is NewspaperPageDesign.Rule -> {
                        paint.strokeWidth = element.weight
                        canvas.drawLine(element.x, element.y, element.right, element.y, paint)
                    }
                    is NewspaperPageDesign.Border -> {
                        paint.style = Paint.Style.STROKE; paint.strokeWidth = element.weight
                        canvas.drawRect(element.box.rect(), paint)
                    }
                    is NewspaperPageDesign.Masthead -> {
                        val resource = when (element.template) {
                            NewspaperTemplate.FRONT_PAGE -> R.drawable.newspaper_front_page
                            NewspaperTemplate.WANTED -> R.drawable.newspaper_wanted
                            NewspaperTemplate.EVERYDAY_ICON -> R.drawable.newspaper_everyday_icon
                            else -> R.drawable.newspaper_daily_moment
                        }
                        val bitmap = BitmapFactory.decodeResource(resources, resource, BitmapFactory.Options().apply {
                            inScaled = false; inPreferredConfig = Bitmap.Config.RGB_565
                        }) ?: error("The newspaper masthead could not be opened")
                        try {
                            val c = element.crop
                            canvas.drawBitmap(bitmap, Rect(c.left.toInt(), c.top.toInt(), c.right.toInt(), c.bottom.toInt()),
                                element.box.rect(), paint)
                        } finally { bitmap.recycle() }
                    }
                    is NewspaperPageDesign.Photo -> {
                        if (!includePhotos) continue
                        val photo = photos[element.index]
                        val f = element.box
                        val bounds = ReceiptPhotoGeometry.bounds(photo.width, photo.height, f.width, f.height,
                            placements.getOrElse(element.index) { ReceiptPhotoPlacement() })
                        canvas.save()
                        canvas.clipRect(f.rect())
                        canvas.drawBitmap(photo, null, RectF(f.left + bounds.left, f.top + bounds.top,
                            f.left + bounds.left + bounds.width, f.top + bounds.top + bounds.height), paint)
                        canvas.restore()
                        paint.style = Paint.Style.STROKE; paint.strokeWidth = 5f
                        canvas.drawRect(f.left, f.top, f.right, f.bottom + NewspaperLayout.CAPTION_HEIGHT, paint)
                        canvas.drawLine(f.left, f.bottom, f.right, f.bottom, paint)
                        paint.style = Paint.Style.FILL
                        drawText(canvas, paint, NewspaperPageDesign.Text(element.caption, f.left + 18f,
                            f.bottom + 48f, f.width - 36f, 35f, NewspaperPageDesign.Font.SANS))
                    }
                    is NewspaperPageDesign.Star -> {
                        val path = Path()
                        repeat(10) { i ->
                            val angle = -Math.PI / 2 + i * Math.PI / 5
                            val radius = element.radius * if (i % 2 == 0) 1f else 0.43f
                            val x = element.x + cos(angle).toFloat() * radius
                            val y = element.y + sin(angle).toFloat() * radius
                            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                        }
                        path.close(); canvas.drawPath(path, paint)
                    }
                }
            }
            return output
        } catch (error: Throwable) { output.recycle(); throw error }
    }

    private fun font(font: NewspaperPageDesign.Font): Typeface = when (font) {
        NewspaperPageDesign.Font.BOLD -> Typeface.create("serif", Typeface.BOLD)
        NewspaperPageDesign.Font.ITALIC -> Typeface.create("serif", Typeface.ITALIC)
        NewspaperPageDesign.Font.SANS -> Typeface.create("sans-serif-medium", Typeface.NORMAL)
        else -> Typeface.create("serif", Typeface.NORMAL)
    }

    private fun drawText(canvas: Canvas, paint: Paint, text: NewspaperPageDesign.Text) {
        paint.typeface = font(text.font); paint.textSize = text.size
        val measured = paint.measureText(text.value)
        if (measured > text.width) paint.textSize *= text.width / measured
        paint.textAlign = if (text.centered) Paint.Align.CENTER else Paint.Align.LEFT
        canvas.drawText(text.value, if (text.centered) text.x + text.width / 2f else text.x, text.baseline, paint)
    }

    private fun drawParagraph(canvas: Canvas, paint: Paint, paragraph: NewspaperPageDesign.Paragraph) {
        val box = paragraph.box
        paint.typeface = font(NewspaperPageDesign.Font.SERIF)
        paint.textAlign = Paint.Align.LEFT
        var size = paragraph.size
        var lines: List<String>
        while (true) {
            paint.textSize = size
            lines = NewspaperTypesetting.wrap(paragraph.value, box.width) { paint.measureText(it) }
            if (lines.size * size * 1.32f <= box.height || size <= 18f) break
            size -= 1f
        }
        canvas.save()
        canvas.clipRect(box.rect())
        lines.forEachIndexed { i, line -> canvas.drawText(line, box.left, box.top + size + i * size * 1.32f, paint) }
        canvas.restore()
    }

    private fun NewspaperLayout.Frame.rect() = RectF(left, top, right, bottom)

    /** Fit the whole design inside the printer's image area without trimming the newspaper border. */
    fun fit(page: Bitmap, width: Int, height: Int, monochrome: Boolean = false): Bitmap {
        val output = Bitmap.createBitmap(width, height, Bitmap.Config.RGB_565)
        val canvas = Canvas(output)
        canvas.drawColor(Color.WHITE)
        val scale = minOf(width.toFloat() / page.width, height.toFloat() / page.height)
        val w = page.width * scale
        val h = page.height * scale
        canvas.drawBitmap(page, null, RectF((width - w) / 2, (height - h) / 2,
            (width + w) / 2, (height + h) / 2), Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                if (monochrome) colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(0f) })
            })
        return output
    }
}
