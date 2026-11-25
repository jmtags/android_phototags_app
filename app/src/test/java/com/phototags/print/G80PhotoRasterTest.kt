package com.phototags.print

import org.junit.Assert.*
import org.junit.Test

class G80PhotoRasterTest {
    private fun gray(value: Int): Int = (0xFF000000.toInt() or (value shl 16) or (value shl 8) or value)
    private fun payload(job: ByteArray) = job.copyOfRange(13, job.size - 9)
    private fun dots(bytes: ByteArray): Int = bytes.sumOf { Integer.bitCount(it.toInt() and 255) }

    @Test fun wholeImageHasOneFullHeightRasterAndNoInsertedStripLineFeeds() {
        val width = 576
        val height = 1383
        val job = G80PhotoRaster.encode(IntArray(width * height) { gray(180) }, width, height, G80PhotoTone.LIGHT)
        assertArrayEquals(byteArrayOf(27, 64, 27, 97, 1), job.copyOfRange(0, 5))
        assertArrayEquals(byteArrayOf(29, 118, 48, 0, 72, 0, 103, 5), job.copyOfRange(5, 13))
        assertEquals(13 + 72 * height + 9, job.size)
        assertArrayEquals(byteArrayOf(27, 50, 10, 10, 10, 29, 86, 66, 0), job.takeLast(9).toByteArray())
    }

    @Test fun pureBlackAndWhiteTemplatePixelsStayExactInEveryTone() {
        val width = 120
        val height = 49
        val pixels = IntArray(width * height) { if ((it % width) % 7 < 3) gray(0) else gray(255) }
        for (tone in G80PhotoTone.entries) {
            val raster = payload(G80PhotoRaster.encode(pixels, width, height, tone))
            for (y in 0 until height) for (x in 0 until width) {
                assertEquals(pixels[y * width + x] == gray(0), (raster[y * 15 + x / 8].toInt() and (128 shr (x % 8))) != 0)
            }
        }
    }

    @Test fun lighterTonesReduceMidtoneInkInsteadOfCrushingShadows() {
        for (level in listOf(24, 48, 96, 128, 180, 220)) {
            val pixels = IntArray(128 * 128) { gray(level) }
            val densities = G80PhotoTone.entries.map { dots(payload(G80PhotoRaster.encode(pixels, 128, 128, it))) }
            assertTrue("gray $level: $densities", densities[0] > densities[1] && densities[1] > densities[2])
        }
    }

    @Test fun naturalErrorDiffusionPreservesAverageGray() {
        for (level in listOf(32, 64, 128, 192, 224)) {
            val count = dots(payload(G80PhotoRaster.encode(IntArray(128 * 128) { gray(level) }, 128, 128, G80PhotoTone.NATURAL)))
            assertEquals(1.0 - level / 255.0, count / (128.0 * 128.0), 0.015)
        }
    }

    @Test fun grayRampRemainsOrderedAfterToneCorrection() {
        val count = (16..240 step 16).map { level ->
            dots(payload(G80PhotoRaster.encode(IntArray(64 * 64) { gray(level) }, 64, 64, G80PhotoTone.LIGHT)))
        }
        assertTrue(count.zipWithNext().all { (dark, light) -> dark > light })
    }

    @Test fun transparentPixelsCompositeOntoWhite() {
        val transparent = G80PhotoRaster.encode(IntArray(64 * 40), 64, 40, G80PhotoTone.LIGHT)
        assertEquals(0, dots(payload(transparent)))
        val translucent = G80PhotoRaster.encode(IntArray(64 * 40) { 0x80000000.toInt() }, 64, 40, G80PhotoTone.NATURAL)
        assertEquals(0.5, dots(payload(translucent)) / 2560.0, 0.02)
    }

    @Test fun nonByteAlignedWidthPadsRightEdgeWithWhiteDots() {
        val result = payload(G80PhotoRaster.encode(IntArray(9 * 25) { gray(0) }, 9, 25, G80PhotoTone.LIGHT))
        assertEquals(50, result.size)
        for (y in 0 until 25) {
            assertEquals(255, result[y * 2].toInt() and 255)
            assertEquals(128, result[y * 2 + 1].toInt() and 255)
        }
    }

    @Test fun invalidSizesFailBeforeEncoding() {
        assertThrows(IllegalArgumentException::class.java) { G80PhotoRaster.encode(intArrayOf(), 0, 1, G80PhotoTone.LIGHT) }
        assertThrows(IllegalArgumentException::class.java) { G80PhotoRaster.encode(intArrayOf(0), 577, 1, G80PhotoTone.LIGHT) }
        assertThrows(IllegalArgumentException::class.java) { G80PhotoRaster.encode(intArrayOf(0), 1, 65536, G80PhotoTone.LIGHT) }
        assertThrows(IllegalArgumentException::class.java) { G80PhotoRaster.encode(intArrayOf(0), 64, 2, G80PhotoTone.LIGHT) }
    }

    @Test fun generatedImageUsesContinuousSenderWithoutChangingAnyPixelBytes() {
        val image = G80PhotoRaster.encode(IntArray(576 * 500) { gray((it * 31) % 256) }, 576, 500, G80PhotoTone.LIGHT)
        val out = java.io.ByteArrayOutputStream()
        val events = mutableListOf<String>()
        VozyG80BluetoothTransfer.send(image, object : java.io.OutputStream() {
            override fun write(b: Int) { fail("No per-byte writes") }
            override fun write(b: ByteArray) { events += "write"; out.write(b) }
            override fun flush() { events += "flush" }
        }, 1000, onWritten = { events += "submitted" }, pause = { events += "drain" })
        assertArrayEquals(image, out.toByteArray())
        assertEquals(listOf("write", "flush", "submitted", "drain"), events)
    }
}
