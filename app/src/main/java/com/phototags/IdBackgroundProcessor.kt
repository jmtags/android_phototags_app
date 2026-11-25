package com.phototags

import android.graphics.Bitmap
import android.graphics.Color
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.segmentation.Segmentation
import com.google.mlkit.vision.segmentation.selfie.SelfieSegmenterOptions
import kotlin.math.roundToInt

object IdBackgroundProcessor {
    enum class Background(val displayName: String, val description: String, val color: Int?) {
        ORIGINAL("Original", "Keep the photo exactly as captured", null),
        WHITE("White", "Remove the background and replace it with clean white", Color.WHITE),
        BLUE("Blue", "Remove the background and use an ID-photo blue", Color.rgb(74, 144, 226)),
    }

    fun replaceBackground(source: Bitmap, background: Background): Bitmap {
        val backgroundColor = background.color
            ?: return source.copy(Bitmap.Config.ARGB_8888, false)
        val options = SelfieSegmenterOptions.Builder()
            .setDetectorMode(SelfieSegmenterOptions.SINGLE_IMAGE_MODE)
            .build()
        val segmenter = Segmentation.getClient(options)
        return try {
            val mask = Tasks.await(segmenter.process(InputImage.fromBitmap(source, 0)))
            require(mask.width == source.width && mask.height == source.height) {
                "The background mask did not match the portrait size."
            }
            composite(source, mask.buffer.asFloatBuffer(), backgroundColor)
        } finally {
            segmenter.close()
        }
    }

    private fun composite(
        source: Bitmap,
        confidenceMask: java.nio.FloatBuffer,
        backgroundColor: Int,
    ): Bitmap {
        val pixelCount = source.width * source.height
        val sourcePixels = IntArray(pixelCount)
        val outputPixels = IntArray(pixelCount)
        source.getPixels(sourcePixels, 0, source.width, 0, 0, source.width, source.height)
        confidenceMask.rewind()
        val mask = FloatArray(pixelCount) { confidenceMask.get().coerceIn(0f, 1f) }
        val softenedMask = softenMask(mask, source.width, source.height, EDGE_SOFTEN_RADIUS)
        val featheredMask = softenMask(softenedMask, source.width, source.height, EDGE_FEATHER_RADIUS)

        val backgroundRed = Color.red(backgroundColor)
        val backgroundGreen = Color.green(backgroundColor)
        val backgroundBlue = Color.blue(backgroundColor)
        repeat(pixelCount) { index ->
            val foreground = refinedForeground(mask[index], softenedMask[index], featheredMask[index])
            val sourceColor = sourcePixels[index]
            val edgeAmount = edgeAmount(foreground)
            val red = blend(cleanEdgeColor(Color.red(sourceColor), backgroundRed, edgeAmount), backgroundRed, foreground)
            val green = blend(cleanEdgeColor(Color.green(sourceColor), backgroundGreen, edgeAmount), backgroundGreen, foreground)
            val blue = blend(cleanEdgeColor(Color.blue(sourceColor), backgroundBlue, edgeAmount), backgroundBlue, foreground)
            outputPixels[index] = Color.rgb(red, green, blue)
        }

        return Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888).apply {
            setPixels(outputPixels, 0, source.width, 0, 0, source.width, source.height)
        }
    }

    private fun softenMask(mask: FloatArray, width: Int, height: Int, radius: Int): FloatArray {
        val horizontal = FloatArray(mask.size)
        val output = FloatArray(mask.size)
        repeat(height) { y ->
            val row = y * width
            repeat(width) { x ->
                var total = 0f
                var count = 0
                for (offset in -radius..radius) {
                    val sampleX = x + offset
                    if (sampleX in 0 until width) {
                        total += mask[row + sampleX]
                        count++
                    }
                }
                horizontal[row + x] = total / count.coerceAtLeast(1)
            }
        }
        repeat(height) { y ->
            repeat(width) { x ->
                var total = 0f
                var count = 0
                for (offset in -radius..radius) {
                    val sampleY = y + offset
                    if (sampleY in 0 until height) {
                        total += horizontal[sampleY * width + x]
                        count++
                    }
                }
                output[y * width + x] = total / count.coerceAtLeast(1)
            }
        }
        return output
    }

    private fun refinedForeground(raw: Float, softened: Float, feathered: Float): Float {
        if (raw >= SOLID_FOREGROUND_THRESHOLD) return 1f
        if (raw <= SOLID_BACKGROUND_THRESHOLD) return 0f
        val transition = smoothStep(TRANSITION_LOW, TRANSITION_HIGH, 1f - kotlin.math.abs(raw * 2f - 1f))
        val edgeSoftened = (softened * EDGE_MASK_WEIGHT + feathered * FEATHER_MASK_WEIGHT).coerceIn(0f, 1f)
        val mixed = (raw * (RAW_MASK_WEIGHT * (1f - transition)) + edgeSoftened * (1f - RAW_MASK_WEIGHT * (1f - transition))).coerceIn(0f, 1f)
        return smoothStep(EDGE_LOW_CUTOFF, EDGE_HIGH_CUTOFF, mixed)
    }

    private fun edgeAmount(foreground: Float): Float =
        smoothStep(0.12f, 0.96f, 1f - kotlin.math.abs(foreground * 2f - 1f))

    private fun cleanEdgeColor(foreground: Int, background: Int, edgeAmount: Float): Int {
        val cleanup = EDGE_COLOR_CLEANUP_STRENGTH * edgeAmount
        return (foreground * (1f - cleanup) + background * cleanup).roundToInt().coerceIn(0, 255)
    }

    private fun smoothStep(edgeLow: Float, edgeHigh: Float, value: Float): Float {
        val normalized = ((value - edgeLow) / (edgeHigh - edgeLow)).coerceIn(0f, 1f)
        return normalized * normalized * (3f - 2f * normalized)
    }

    private fun blend(foreground: Int, background: Int, amount: Float): Int =
        (foreground * amount + background * (1f - amount)).roundToInt().coerceIn(0, 255)

    private const val EDGE_SOFTEN_RADIUS = 2
    private const val EDGE_FEATHER_RADIUS = 2
    private const val RAW_MASK_WEIGHT = 0.28f
    private const val EDGE_MASK_WEIGHT = 0.58f
    private const val FEATHER_MASK_WEIGHT = 0.42f
    private const val EDGE_COLOR_CLEANUP_STRENGTH = 0.18f
    private const val SOLID_FOREGROUND_THRESHOLD = 0.94f
    private const val SOLID_BACKGROUND_THRESHOLD = 0.04f
    private const val TRANSITION_LOW = 0.10f
    private const val TRANSITION_HIGH = 0.78f
    private const val EDGE_LOW_CUTOFF = 0.14f
    private const val EDGE_HIGH_CUTOFF = 0.90f
}
