package com.phototags.print

import java.io.ByteArrayOutputStream
import kotlin.random.Random
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EpsonL121RasterCodecTest {
    @Test fun twoByteRunAtLiteralLimitDoesNotEmitNoOpHeader() {
        val input = ByteArray(129) { if (it < 127) it.toByte() else 200.toByte() }
        val encoded = EpsonL121RasterCodec.encodePackBits(input)

        assertEquals(127, encoded.first().toInt() and 255)
        assertRoundTrip(input, encoded)

        // The old encoder emitted 0x80 followed by all 129 literal bytes.
        // A printer interprets 0x80 as a no-op and loses raster framing.
        val malformedOriginal = byteArrayOf(0x80.toByte()) + input
        var rejected = false
        try {
            decodeRow(malformedOriginal, 0, input.size)
        } catch (_: IllegalArgumentException) {
            rejected = true
        }
        assertTrue("Independent decoder must reject the original malformed stream", rejected)
    }

    @Test fun literalsAndPairsAtPacketBoundariesRoundTrip() {
        assertRoundTrip(ByteArray(0))
        for (length in listOf(1, 2, 126, 127, 128, 129, 255, 256, 257, 720)) {
            assertRoundTrip(ByteArray(length) { (it % 251).toByte() })
        }
        for (prefix in 125..129) {
            val input = ByteArray(prefix) { (it % 100).toByte() } +
                byteArrayOf(200.toByte(), 200.toByte()) +
                ByteArray(17) { (it + 10).toByte() }
            assertRoundTrip(input)
        }
    }

    @Test fun repeatedRunsSplitAtTiffMaximumLength() {
        for (length in listOf(1, 2, 3, 126, 127, 128, 129, 255, 256, 257, 720)) {
            for (value in listOf(0, 127, 128, 255)) {
                assertRoundTrip(ByteArray(length) { value.toByte() })
            }
        }
    }

    @Test fun deterministicRandomRasterRowsRoundTrip() {
        val random = Random(121)
        for (width in listOf(2, 90, 180, 360, 720, 1440)) {
            repeat(40) {
                val row = random.nextBytes(width)
                // Variable-dot planes also contain short repeated areas.
                for (offset in 0 until row.size - 1 step 23) row[offset + 1] = row[offset]
                assertRoundTrip(row)
            }
        }
    }

    @Test fun sixtyNozzleRowsRetainSeparateRasterBoundaries() {
        val random = Random(360)
        for (rowWidth in listOf(90, 360, 720)) {
            val rows = List(60) { nozzle ->
                when (nozzle % 4) {
                    0 -> ByteArray(rowWidth)
                    1 -> ByteArray(rowWidth) { 255.toByte() }
                    2 -> ByteArray(rowWidth) { (it % 127).toByte() }.apply {
                        if (size > 128) { this[127] = 200.toByte(); this[128] = 200.toByte() }
                    }
                    else -> random.nextBytes(rowWidth)
                }
            }
            val band = ByteArrayOutputStream().apply {
                rows.forEach { write(EpsonL121RasterCodec.encodePackBits(it)) }
            }.toByteArray()
            var offset = 0
            for (row in rows) {
                val decoded = decodeRow(band, offset, rowWidth)
                assertArrayEquals(row, decoded.bytes)
                offset = decoded.nextOffset
            }
            assertEquals("All 60 rows must consume the complete band", band.size, offset)
        }
    }

    private fun assertRoundTrip(input: ByteArray, encoded: ByteArray = EpsonL121RasterCodec.encodePackBits(input)) {
        val decoded = decodeRow(encoded, 0, input.size)
        assertArrayEquals(input, decoded.bytes)
        assertEquals("No packet bytes may remain after a row", encoded.size, decoded.nextOffset)
    }

    /** Independent TIFF decoder: headers 0..127 copy, -127..-1 repeat, -128 skips. */
    private fun decodeRow(encoded: ByteArray, start: Int, width: Int): DecodedRow {
        val output = ByteArrayOutputStream(width)
        var offset = start
        while (output.size() < width) {
            require(offset < encoded.size) { "Truncated TIFF row" }
            val header = encoded[offset++].toInt()
            when {
                header >= 0 -> {
                    val count = header + 1
                    require(offset + count <= encoded.size) { "Truncated TIFF literal" }
                    require(output.size() + count <= width) { "Literal crosses raster row" }
                    output.write(encoded, offset, count)
                    offset += count
                }
                header != -128 -> {
                    val count = 1 - header
                    require(offset < encoded.size) { "Truncated TIFF repeat" }
                    require(output.size() + count <= width) { "Repeat crosses raster row" }
                    repeat(count) { output.write(encoded[offset].toInt() and 255) }
                    offset += 1
                }
            }
        }
        return DecodedRow(output.toByteArray(), offset)
    }

    private data class DecodedRow(val bytes: ByteArray, val nextOffset: Int)
}
