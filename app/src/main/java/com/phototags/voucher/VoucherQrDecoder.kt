package com.phototags.voucher

import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.LuminanceSource
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.ReaderException
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.common.GlobalHistogramBinarizer
import com.google.zxing.qrcode.QRCodeReader
import java.nio.ByteBuffer

object VoucherQrDecoder {
    /** Camera Y planes can have padding and a buffer position that is not zero. */
    fun unpackY(buffer: ByteBuffer, width: Int, height: Int, rowStride: Int, pixelStride: Int): ByteArray {
        require(width > 0 && height > 0 && pixelStride > 0)
        require(rowStride >= (width - 1) * pixelStride + 1)
        val source = buffer.duplicate()
        val start = source.position()
        require(start.toLong() + (height - 1L) * rowStride + (width - 1L) * pixelStride < source.limit())
        return ByteArray(width * height) { index ->
            source.get(start + (index / width) * rowStride + (index % width) * pixelStride)
        }
    }

    fun decode(luma: ByteArray, width: Int, height: Int): String? {
        val source = PlanarYUVLuminanceSource(luma, width, height, 0, 0, width, height, false)
        read(source)?.let { return it }
        // Isolate the central scanning area from a busy receipt/background.
        val side = (minOf(width, height) * 0.8f).toInt().coerceAtLeast(1)
        val center = source.crop((width - side) / 2, (height - side) / 2, side, side)
        read(center)?.let { return it }
        // Thermal paper under poor light can occupy only a small gray range.
        for (candidate in listOf(source, center)) {
            stretchContrast(candidate)?.let { enhanced -> read(enhanced)?.let { return it } }
        }
        return null
    }

    private fun read(source: LuminanceSource): String? {
        val reader = QRCodeReader()
        val hints = mapOf(DecodeHintType.TRY_HARDER to true)
        for (candidate in listOf(source, source.invert())) {
            for (binarizer in listOf(HybridBinarizer(candidate), GlobalHistogramBinarizer(candidate))) {
                try {
                    return reader.decode(BinaryBitmap(binarizer), hints).text
                } catch (_: ReaderException) {
                    // Normal camera frames usually contain no QR code.
                } finally {
                    reader.reset()
                }
            }
        }
        return null
    }

    private fun stretchContrast(source: LuminanceSource): LuminanceSource? {
        val pixels = source.matrix
        val histogram = IntArray(256)
        pixels.forEach { histogram[it.toInt() and 255]++ }
        val threshold = (pixels.size / 100).coerceAtLeast(1)
        var low = 0
        var high = 255
        var count = 0
        while (low < 255 && count + histogram[low] < threshold) count += histogram[low++]
        count = 0
        while (high > low && count + histogram[high] < threshold) count += histogram[high--]
        val span = high - low
        if (span < 8 || span >= 220) return null
        val enhanced = ByteArray(pixels.size) { index ->
            (((pixels[index].toInt() and 255) - low) * 255 / span).coerceIn(0, 255).toByte()
        }
        return PlanarYUVLuminanceSource(enhanced, source.width, source.height, 0, 0, source.width, source.height, false)
    }
}
