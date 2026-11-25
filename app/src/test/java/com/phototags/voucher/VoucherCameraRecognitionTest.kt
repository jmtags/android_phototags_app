package com.phototags.voucher

import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

class VoucherCameraRecognitionTest {
    @Test fun faintThermalQrInCameraFrameStillDecodes() {
        // All three gray ranges were missed by the 0.2.100 decoder.
        for ((black, white) in listOf(110 to 122, 100 to 120, 110 to 140)) {
            assertEquals("ABCD2345", VoucherQrDecoder.decode(cameraFrame(black, white), 640, 480))
        }
    }

    @Test fun mirroredDeviceCameraFrameStillDecodes() {
        val frame = cameraFrame(110, 122)
        val mirrored = ByteArray(frame.size) { index -> frame[(index / 640) * 640 + 639 - index % 640] }
        assertEquals("ABCD2345", VoucherQrDecoder.decode(mirrored, 640, 480))
    }

    @Test fun emptyLowLightCameraFrameDoesNotBecomeVoucher() {
        assertNull(VoucherQrDecoder.decode(ByteArray(640 * 480) { 110 }, 640, 480))
    }

    @Test fun asynchronousFrameReleaseRemainsExactlyOnceDuringTeardown() {
        val releases = AtomicInteger()
        val lease = VoucherFrameLease { releases.incrementAndGet() }
        val workers = Executors.newFixedThreadPool(4)
        repeat(20) { workers.execute { lease.close() } }
        workers.shutdown()
        assertTrue(workers.awaitTermination(5, TimeUnit.SECONDS))
        assertEquals(1, releases.get())
    }

    @Test fun failedDecodeAndCompletionDoNotDoubleCloseFrame() {
        var releases = 0
        val lease = VoucherFrameLease { releases++ }
        try { throw IllegalStateException("decode cancelled") }
        catch (_: IllegalStateException) { lease.close() }
        finally { lease.close() }
        assertEquals(1, releases)
    }

    private fun cameraFrame(black: Int, white: Int): ByteArray {
        val qr = QRCodeWriter().encode("ABCD2345", BarcodeFormat.QR_CODE, 116, 116)
        val frame = ByteArray(640 * 480) { white.toByte() }
        val left = (640 - qr.width) / 2
        val top = (480 - qr.height) / 2
        for (y in 0 until qr.height) for (x in 0 until qr.width) {
            frame[(top + y) * 640 + left + x] = (if (qr[x, y]) black else white).toByte()
        }
        return frame
    }
}
