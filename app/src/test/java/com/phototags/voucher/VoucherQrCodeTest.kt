package com.phototags.voucher

import com.google.zxing.common.BitMatrix
import com.phototags.print.BluetoothPrintQuality
import com.phototags.print.BluetoothPrintTransfer
import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer

class VoucherQrCodeTest {
    @Test fun printedQrRecoversExactCodeOnBothPaperWidthsIncludingLegacy() {
        for (width in listOf(384, 576)) for (code in listOf("ABCD2345", "JM0001", "EVENT-019", "CAF\u00c9-2345")) {
            val image = VoucherQrCode.matrix(code, width)
            assertEquals(width, image.width)
            assertTrue(image.height >= 352)
            assertEquals(code, decode(image))
            assertEquals(code, decode(unpackPrintedBands(VoucherQrCode.printBytes(code, width), width)))
            // A generous white border surrounds the complete symbol.
            for (x in 0 until width) for (y in 0 until 16) assertFalse(image[x, y])
        }
    }

    @Test fun cameraDecoderReadsRotatedAndInvertedQr() {
        val qr = VoucherQrCode.matrix("ABCD2345", 384)
        var rotated = qr
        repeat(4) {
            assertEquals("ABCD2345", decode(rotated))
            val inverted = ByteArray(rotated.width * rotated.height) {
                if (rotated[it % rotated.width, it / rotated.width]) 255.toByte() else 0
            }
            assertEquals("ABCD2345", VoucherQrDecoder.decode(inverted, rotated.width, rotated.height))
            rotated = rotate(rotated)
        }
    }

    @Test fun paddedStridedCameraPlaneWithBufferOffsetStillDecodes() {
        val qr = VoucherQrCode.matrix("ABCD2345", 384)
        val stride = qr.width * 2 + 19
        val buffer = ByteBuffer.allocate(7 + stride * qr.height)
        for (y in 0 until qr.height) for (x in 0 until qr.width) {
            buffer.put(7 + y * stride + x * 2, if (qr[x, y]) 0 else 255.toByte())
        }
        buffer.position(7)
        val y = VoucherQrDecoder.unpackY(buffer, qr.width, qr.height, stride, 2)
        assertEquals(7, buffer.position())
        assertEquals("ABCD2345", VoucherQrDecoder.decode(y, qr.width, qr.height))
    }

    @Test fun blankCameraFramesAreNotPayments() {
        assertNull(VoucherQrDecoder.decode(ByteArray(640 * 480) { 255.toByte() }, 640, 480))
    }

    @Test(expected = IllegalArgumentException::class) fun rejectsTruncatedPlane() {
        VoucherQrDecoder.unpackY(ByteBuffer.allocate(10), 4, 4, 4, 1)
    }

    @Test fun bluetoothFastAndQualityPreservePrintedQrBytes() {
        val bytes = VoucherQrCode.printBytes("ABCD2345", 576)
        for (quality in BluetoothPrintQuality.entries) {
            val output = ByteArrayOutputStream()
            BluetoothPrintTransfer.send(bytes, quality,
                write = { offset, count -> output.write(bytes, offset, count) }, pause = {})
            assertArrayEquals(bytes, output.toByteArray())
            assertEquals("ABCD2345", decode(unpackPrintedBands(output.toByteArray(), 576)))
        }
    }

    private fun decode(image: BitMatrix): String? = VoucherQrDecoder.decode(
        ByteArray(image.width * image.height) { if (image[it % image.width, it / image.width]) 0 else 255.toByte() },
        image.width, image.height,
    )

    private fun rotate(image: BitMatrix): BitMatrix = BitMatrix(image.height, image.width).also { output ->
        for (y in 0 until image.height) for (x in 0 until image.width) if (image[x, y]) output.set(image.height - 1 - y, x)
    }

    // Decode the actual ESC * column bytes, not only the source QR artwork.
    private fun unpackPrintedBands(bytes: ByteArray, width: Int): BitMatrix {
        val bandLength = 5 + width * 3 + 1
        val bands = (bytes.size - 5) / bandLength
        assertEquals(3 + bands * bandLength + 2, bytes.size)
        val image = BitMatrix(width, bands * 24)
        var offset = 3
        for (band in 0 until bands) {
            assertEquals(0x1B, bytes[offset].toInt() and 255)
            assertEquals(0x2A, bytes[offset + 1].toInt() and 255)
            assertEquals(33, bytes[offset + 2].toInt() and 255)
            offset += 5
            for (x in 0 until width) for (slice in 0..2) {
                val value = bytes[offset++].toInt() and 255
                for (bit in 0..7) if ((value and (0x80 shr bit)) != 0) image.set(x, band * 24 + slice * 8 + bit)
            }
            assertEquals(0x0A, bytes[offset++].toInt() and 255)
        }
        return image
    }
}
