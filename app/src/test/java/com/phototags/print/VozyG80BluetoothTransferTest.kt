package com.phototags.print

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.OutputStream
import org.junit.Assert.*
import org.junit.Test

class VozyG80BluetoothTransferTest {
    private class RecordedStream : OutputStream() {
        val events = mutableListOf<String>()
        val data = ByteArrayOutputStream()
        var original: ByteArray? = null
        var failWrite = false
        var failFlush = false
        override fun write(value: Int) { throw AssertionError("No per-byte application writes") }
        override fun write(bytes: ByteArray) {
            original = bytes
            events += "write"
            if (failWrite) throw IOException("Disconnected")
            data.write(bytes)
        }
        override fun flush() {
            events += "flush"
            if (failFlush) throw IOException("Flush failed")
        }
    }

    // A long ESC * USB-format image with white/black/dither rows and embedded command bytes.
    private fun usbImage(width: Int, bands: Int = 80): ByteArray = ByteArrayOutputStream().use { out ->
        out.write(byteArrayOf(27, 64, 27, 97, 1, 27, 51, 24))
        repeat(bands) { band ->
            out.write(byteArrayOf(27, 42, 33, (width and 255).toByte(), (width shr 8).toByte()))
            out.write(ByteArray(width * 3) { x -> ((x * 31 + band * 17) and 255).toByte() })
            out.write(10)
        }
        out.write(byteArrayOf(27, 50, 10, 10, 10, 29, 86, 66, 0))
        out.toByteArray()
    }

    private fun transmit(bytes: ByteArray, quality: BluetoothPrintQuality): RecordedStream {
        val stream = RecordedStream()
        VozyG80BluetoothTransfer.send(bytes, stream, quality.drainDelayMs,
            onWritten = { stream.events += "submitted" }, pause = { stream.events += "drain:$it" })
        return stream
    }

    @Test fun longImageIsByteIdenticalToUsbAndHasNoPeriodicDeliveryPauses() {
        for (quality in BluetoothPrintQuality.entries) {
            val usb = usbImage(576)
            val stream = transmit(usb, quality)
            assertSame(usb, stream.original)
            assertArrayEquals(usb, stream.data.toByteArray())
            assertEquals(listOf("write", "flush", "submitted", "drain:${quality.drainDelayMs + usb.size / 16}"), stream.events)
        }
    }

    @Test fun copiesKeepEveryOriginalResetFeedCutAndPixelByte() {
        val copy = usbImage(576)
        val batch = copy + copy + copy
        val stream = transmit(batch, BluetoothPrintQuality.QUALITY)
        assertArrayEquals(batch, stream.data.toByteArray())
        assertEquals(1, stream.events.count { it == "write" })
    }

    @Test fun allWidthsAndTextFollowTheKnownWorkingUsbFormatWithoutConversion() {
        for (usb in listOf(usbImage(384), usbImage(576), "PHOTOTAGS VOUCHER\nABC123\n".toByteArray())) {
            assertArrayEquals(usb, transmit(usb, BluetoothPrintQuality.QUALITY).data.toByteArray())
        }
    }

    @Test fun qualityAndFastUseExactlyTheSameUsbBytes() {
        val usb = usbImage(576)
        val quality = transmit(usb, BluetoothPrintQuality.QUALITY)
        val fast = transmit(usb, BluetoothPrintQuality.FAST)
        assertArrayEquals(quality.data.toByteArray(), fast.data.toByteArray())
        assertEquals(quality.events.take(3), fast.events.take(3))
    }

    @Test fun modelMatchingDoesNotCaptureOtherPrinters() {
        for (name in listOf("Vozy g80", "G80", "VOZYG80", "G80-BT", "VOZY_G80")) assertTrue(VozyG80BluetoothTransfer.matches(name))
        for (name in listOf(null, "Printer", "G800", "VOZY G800", "G80S", "Deli ES423", "Epson")) assertFalse(VozyG80BluetoothTransfer.matches(name))
    }

    @Test fun writeFailureDoesNotFlushSubmitWaitOrRetry() {
        val stream = RecordedStream().apply { failWrite = true }
        assertThrows(IOException::class.java) {
            VozyG80BluetoothTransfer.send(usbImage(576), stream, 1000,
                onWritten = { fail("Must not submit") }, pause = { fail("Must not wait") })
        }
        assertEquals(listOf("write"), stream.events)
    }

    @Test fun flushFailureDoesNotSubmitOrRetry() {
        val stream = RecordedStream().apply { failFlush = true }
        assertThrows(IOException::class.java) {
            VozyG80BluetoothTransfer.send(usbImage(576), stream, 1000,
                onWritten = { fail("Must not submit") }, pause = { fail("Must not wait") })
        }
        assertEquals(listOf("write", "flush"), stream.events)
    }

    @Test fun drainInterruptionOccursOnlyAfterTheJobHasBeenSubmitted() {
        val stream = RecordedStream()
        var submitted = false
        assertThrows(InterruptedException::class.java) {
            VozyG80BluetoothTransfer.send(usbImage(576), stream, 1000,
                onWritten = { submitted = true }, pause = { throw InterruptedException() })
        }
        assertTrue(submitted)
        assertEquals(listOf("write", "flush"), stream.events)
    }

    @Test fun emptyPayloadDoesNotWriteFlushOrDelay() {
        assertTrue(transmit(byteArrayOf(), BluetoothPrintQuality.QUALITY).events.isEmpty())
    }

    @Test fun largeCopyBatchesHaveSizeAwareWriteDeadlineAndPostSendDrain() {
        assertEquals(30_000L, VozyG80BluetoothTransfer.writeTimeoutMs(0))
        assertEquals(155_000L, VozyG80BluetoothTransfer.writeTimeoutMs(1_000_000))
        assertEquals(63_500L, VozyG80BluetoothTransfer.drainDelayMs(1_000_000, 1000))
        assertTrue(VozyG80BluetoothTransfer.writeTimeoutMs(Int.MAX_VALUE) > 0)
        assertTrue(VozyG80BluetoothTransfer.drainDelayMs(Int.MAX_VALUE, 1000) > 0)
    }
}
