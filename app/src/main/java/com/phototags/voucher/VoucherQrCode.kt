package com.phototags.voucher

import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.common.BitMatrix
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import java.io.ByteArrayOutputStream

/** Voucher-only artwork: no photo tone, dithering, printer settings, feed or cut changes. */
object VoucherQrCode {
    fun matrix(code: String, printWidthDots: Int): BitMatrix {
        require(code.isNotBlank() && code.length <= 64)
        require(printWidthDots == 384 || printWidthDots == 576)
        val size = minOf(printWidthDots - 32, 384)
        val qr = QRCodeWriter().encode(code, BarcodeFormat.QR_CODE, size, size, mapOf(
            EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
            EncodeHintType.MARGIN to 4,
            EncodeHintType.CHARACTER_SET to "UTF-8",
        ))
        val result = BitMatrix(printWidthDots, qr.height)
        val left = (printWidthDots - qr.width) / 2
        for (y in 0 until qr.height) for (x in 0 until qr.width) {
            if (qr[x, y]) result.set(x + left, y)
        }
        return result
    }

    /** Same ESC * 24-dot image command already used by PhotoTags thermal printers. */
    fun printBytes(code: String, printWidthDots: Int): ByteArray {
        val image = matrix(code, printWidthDots)
        return ByteArrayOutputStream().use { out ->
            out.write(byteArrayOf(0x1B, 0x33, 24))
            for (top in 0 until image.height step 24) {
                out.write(byteArrayOf(0x1B, 0x2A, 33, (image.width and 255).toByte(), (image.width shr 8).toByte()))
                for (x in 0 until image.width) for (slice in 0..2) {
                    var value = 0
                    for (bit in 0..7) {
                        val y = top + slice * 8 + bit
                        if (y < image.height && image[x, y]) value = value or (0x80 shr bit)
                    }
                    out.write(value)
                }
                out.write(0x0A)
            }
            out.write(byteArrayOf(0x1B, 0x32))
            out.toByteArray()
        }
    }
}
