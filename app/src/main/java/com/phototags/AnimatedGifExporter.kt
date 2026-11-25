package com.phototags

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import com.squareup.gifencoder.GifEncoder
import com.squareup.gifencoder.ImageOptions
import com.squareup.gifencoder.NearestColorDitherer
import java.io.ByteArrayOutputStream
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

object AnimatedGifExporter {
    fun encode(
        sourceFrames: List<Bitmap>,
        maxEdge: Int,
        frameDelayMs: Long,
    ): ByteArray {
        require(sourceFrames.size >= 2) { "Animated GIF requires at least two frames." }
        val first = sourceFrames.first()
        val scale = minOf(1f, maxEdge.toFloat() / maxOf(first.width, first.height))
        val width = (first.width * scale).roundToInt().coerceAtLeast(2)
        val height = (first.height * scale).roundToInt().coerceAtLeast(2)
        val options = ImageOptions().apply {
            setDelay(frameDelayMs, TimeUnit.MILLISECONDS)
            setDitherer(NearestColorDitherer.INSTANCE)
        }

        return ByteArrayOutputStream().use { output ->
            val encoder = GifEncoder(output, width, height, 0)
            sourceFrames.forEach { source ->
                val frame = centerCrop(source, width, height)
                try {
                    encoder.addImage(frame.toGifRgbData(), width, options)
                } finally {
                    frame.recycle()
                }
            }
            encoder.finishEncoding()
            output.toByteArray()
        }
    }

    private fun centerCrop(source: Bitmap, width: Int, height: Int): Bitmap {
        val sourceAspect = source.width.toFloat() / source.height
        val targetAspect = width.toFloat() / height
        val sourceRect = if (sourceAspect > targetAspect) {
            val cropWidth = (source.height * targetAspect).roundToInt()
            val left = (source.width - cropWidth) / 2
            Rect(left, 0, left + cropWidth, source.height)
        } else {
            val cropHeight = (source.width / targetAspect).roundToInt()
            val top = (source.height - cropHeight) / 2
            Rect(0, top, source.width, top + cropHeight)
        }
        return Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also { output ->
            Canvas(output).apply {
                drawColor(Color.WHITE)
                drawBitmap(
                    source,
                    sourceRect,
                    RectF(0f, 0f, width.toFloat(), height.toFloat()),
                    Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG),
                )
            }
        }
    }

    private fun Bitmap.toGifRgbData(): IntArray {
        val pixels = IntArray(width * height)
        getPixels(pixels, 0, width, 0, 0, width, height)
        return stripAlpha(pixels)
    }

    internal fun stripAlpha(pixels: IntArray): IntArray =
        IntArray(pixels.size) { index -> pixels[index] and 0x00FFFFFF }
}
