package com.phototags.print

import java.io.ByteArrayOutputStream
import kotlin.math.pow

enum class G80PhotoTone(val displayName: String, val gamma: Double) {
    NATURAL("Natural", 1.0),
    LIGHT("Lighter photos", 1.5),
    LIGHTER("Lightest photos", 2.0),
}

/** G80-only host-side tone correction and native raster encoding. No printer heat commands. */
internal object G80PhotoRaster {
    fun encode(pixels: IntArray, width: Int, height: Int, tone: G80PhotoTone): ByteArray {
        require(width in 1..576 && height in 1..65535)
        require(pixels.size.toLong() == width.toLong() * height)
        val bytesPerRow = (width + 7) / 8
        val raster = ByteArray(bytesPerRow * height)
        val lookup = DoubleArray(256) { 255.0 * (it / 255.0).pow(1.0 / tone.gamma) }
        var errors = DoubleArray(width + 2)
        var nextErrors = DoubleArray(width + 2)
        for (y in 0 until height) {
            val direction = if (y % 2 == 0) 1 else -1
            var x = if (direction == 1) 0 else width - 1
            repeat(width) {
                val color = pixels[y * width + x]
                val alpha = (color ushr 24) and 255
                val gray = (((color ushr 16) and 255) * 299 + ((color ushr 8) and 255) * 587 + (color and 255) * 114) / 1000
                val composited = (gray * alpha + 255 * (255 - alpha) + 127) / 255
                val adjusted = lookup[composited]
                val value = (adjusted + errors[x + 1]).coerceIn(0.0, 255.0)
                // Keep pure template ink/paper exact; diffuse errors only through gray pixels.
                val black = composited == 0 || (composited != 255 && value < 127.5)
                if (black) {
                    val index = y * bytesPerRow + x / 8
                    raster[index] = (raster[index].toInt() or (128 shr (x % 8))).toByte()
                }
                val error = if (composited == 0 || composited == 255) 0.0 else value - if (black) 0.0 else 255.0
                errors[x + direction + 1] += error * 7.0 / 16.0
                nextErrors[x - direction + 1] += error * 3.0 / 16.0
                nextErrors[x + 1] += error * 5.0 / 16.0
                nextErrors[x + direction + 1] += error / 16.0
                x += direction
            }
            val old = errors
            errors = nextErrors
            nextErrors = old
            nextErrors.fill(0.0)
        }
        return ByteArrayOutputStream(raster.size + 22).use { out ->
            out.write(byteArrayOf(27, 64, 27, 97, 1))
            // One full-height image. No 24-row ESC * / LF boundaries or per-band sleep.
            out.write(byteArrayOf(29, 118, 48, 0, (bytesPerRow and 255).toByte(), (bytesPerRow shr 8).toByte(),
                (height and 255).toByte(), (height shr 8).toByte()))
            out.write(raster)
            out.write(byteArrayOf(27, 50, 10, 10, 10, 29, 86, 66, 0))
            out.toByteArray()
        }
    }
}
