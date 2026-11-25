package com.phototags.print

import java.io.ByteArrayOutputStream
import java.io.IOException
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BluetoothPrintTransferTest {
    private data class Result(val bytes: ByteArray, val counts: List<Int>, val pauses: List<Pair<Int, Long>>)

    private fun transfer(bytes: ByteArray, quality: BluetoothPrintQuality): Result {
        val output = ByteArrayOutputStream()
        val counts = mutableListOf<Int>()
        val pauses = mutableListOf<Pair<Int, Long>>()
        BluetoothPrintTransfer.send(bytes, quality, write = { offset, count ->
            counts.add(count)
            output.write(bytes, offset, count)
        }, pause = { pauses.add(output.size() to it) })
        return Result(output.toByteArray(), counts, pauses)
    }

    private fun band(width: Int, data: ByteArray = ByteArray(width * 3) { (it % 256).toByte() }): ByteArray =
        byteArrayOf(0x1B, 0x2A, 33, (width and 255).toByte(), (width shr 8).toByte()) + data + byteArrayOf(0x0A)

    @Test
    fun qualityPreservesCompleteImageJobsAndPausesOnlyAfterBands() {
        val prefix = byteArrayOf(0x1B, 0x40, 0x1B, 0x61, 1)
        val image = band(576)
        val ending = byteArrayOf(0x1B, 0x32, 0x0A, 0x1D, 0x56, 0x42, 0)
        val job = prefix + image + image + ending
        val result = transfer(job, BluetoothPrintQuality.QUALITY)

        assertArrayEquals(job, result.bytes)
        assertTrue(result.counts.all { it in 1..256 })
        assertEquals(listOf(prefix.size + image.size, prefix.size + image.size * 2),
            result.pauses.filter { it.second == 80L }.map { it.first })
    }

    @Test
    fun qualityDoesNotPauseInsideImagePayload() {
        val job = byteArrayOf(0x1B, 0x40) + band(576) + band(576)
        val result = transfer(job, BluetoothPrintQuality.QUALITY)
        assertEquals(listOf(2 + 1734, 2 + 1734 * 2), result.pauses.map { it.first })
        assertTrue(result.pauses.all { it.second == 80L })
        assertArrayEquals(job, result.bytes)
    }

    @Test
    fun commandLikePixelBytesDoNotCreateFalseBandBoundaries() {
        val pixels = ByteArray(96)
        val fakeBand = band(1)
        fakeBand.copyInto(pixels, 10)
        val job = band(32, pixels)
        val result = transfer(job, BluetoothPrintQuality.QUALITY)

        assertArrayEquals(job, result.bytes)
        assertEquals(listOf(job.size to 80L), result.pauses.filter { it.second == 80L })
    }

    @Test
    fun repeatedCopiesKeepAllResetsFeedsAndCuts() {
        val job = byteArrayOf(0x1B, 0x40) + band(384) + byteArrayOf(0x1D, 0x56, 0x42, 0)
        val batch = job + job + job
        val result = transfer(batch, BluetoothPrintQuality.QUALITY)

        assertArrayEquals(batch, result.bytes)
        assertEquals(3, result.pauses.count { it.second == 80L })
    }

    @Test
    fun textAndTruncatedCommandsAreSentWithoutChangingTheirBytes() {
        val jobs = listOf(
            "PHOTOTAGS VOUCHER\nABC123\n\n".toByteArray() + byteArrayOf(0x1D, 0x56, 0x42, 0),
            byteArrayOf(0x1B, 0x2A),
            byteArrayOf(0x1B, 0x2A, 33, 0xFF.toByte(), 0xFF.toByte()) + ByteArray(20),
            byteArrayOf(0x1B, 0x2A, 33, 0, 0, 0x0A),
            byteArrayOf(0x1B, 0x2A, 99, 1, 0, 0x0A),
        )
        jobs.forEach { job ->
            val result = transfer(job, BluetoothPrintQuality.QUALITY)
            assertArrayEquals(job, result.bytes)
            assertTrue(result.pauses.none { it.second == 80L })
        }
    }

    @Test
    fun fastImagesKeepTheirBytesButPauseOnlyAfterCompleteBands() {
        val job = band(576)
        val result = transfer(job, BluetoothPrintQuality.FAST)

        assertArrayEquals(job, result.bytes)
        assertEquals(listOf(512, 512, 512, job.size - 1536), result.counts)
        assertEquals(listOf(job.size to 60L), result.pauses)
    }

    @Test
    fun fastTextKeepsTheOriginalTransferSizeAndTiming() {
        val job = ByteArray(1200) { 65 }
        val result = transfer(job, BluetoothPrintQuality.FAST)
        assertArrayEquals(job, result.bytes)
        assertEquals(listOf(512, 512, 176), result.counts)
        assertTrue(result.pauses.all { it.second == 15L })
    }

    @Test
    fun emptyJobDoesNotWriteOrPause() {
        BluetoothPrintQuality.entries.forEach { quality ->
            val result = transfer(byteArrayOf(), quality)
            assertTrue(result.counts.isEmpty())
            assertTrue(result.pauses.isEmpty())
        }
    }

    @Test
    fun writeFailureStopsSendingWithoutRetry() {
        val job = band(576)
        var calls = 0
        try {
            BluetoothPrintTransfer.send(job, BluetoothPrintQuality.QUALITY,
                write = { _, _ ->
                    calls++
                    if (calls == 2) throw IOException("Disconnected")
                }, pause = {})
            throw AssertionError("The write failure should propagate")
        } catch (error: IOException) {
            assertEquals("Disconnected", error.message)
            assertEquals(2, calls)
        }
    }
}
