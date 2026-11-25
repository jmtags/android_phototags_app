package com.phototags.print

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EpsonL3210RasterJobTest {
    @Test fun standard4rGeometryDoesNotUseL18050JpegOrOverscan() {
        val row = ByteArray(1440 * 3)
        val job = EpsonL3210RasterJob.create { row }
        val commands = parse(job)
        assertTrue(job.toString(Charsets.ISO_8859_1).contains("ESCPR"))
        assertFalse(job.toString(Charsets.ISO_8859_1).contains("ESCPRJ"))
        assertFalse(commands.any { it.name == "jsnd" })
        assertFalse(commands.any { it.name == "sets" }) // JPEG layout command is not part of RGB jobs.
        val geometry = commands.single { it.name == "setj" }.payload
        assertEquals(1440, bigInt(geometry, 0))
        assertEquals(2160, bigInt(geometry, 4))
        assertEquals(0, bigShort(geometry, 8))
        assertEquals(0, bigShort(geometry, 10))
        assertEquals(1440, bigInt(geometry, 12))
        assertEquals(2160, bigInt(geometry, 16))
        assertEquals(2160, commands.count { it.name == "dsnd" })
        assertEquals(360, EpsonL3210RasterJob.DPI)
    }

    @Test fun rawRowsPreserveRgbPixelsCoordinatesAndDeclaredLengths() {
        val rows = listOf(byteArrayOf(-1, 0, 0, 0, -1, 0), byteArrayOf(0, 0, -1, 12, 34, 56))
        val job = EpsonL3210RasterJob.create(imageWidth = 2, imageHeight = 2, xOffsetDots = 18, yOffsetDots = 36) { rows[it] }
        val commands = parse(job)
        val geometry = commands.single { it.name == "setj" }.payload
        assertEquals(36, bigShort(geometry, 8))
        assertEquals(18, bigShort(geometry, 10))
        val raster = commands.filter { it.name == "dsnd" }
        for ((y, command) in raster.withIndex()) {
            assertEquals('d', command.type)
            assertEquals(13, command.payload.size)
            assertEquals(0, bigShort(command.payload, 0))
            assertEquals(y, bigShort(command.payload, 2))
            assertEquals(0, command.payload[4].toInt())
            assertEquals(6, bigShort(command.payload, 5))
            assertArrayEquals(rows[y], command.payload.copyOfRange(7, command.payload.size))
        }
    }

    @Test fun selectedLayoutAndQualityRemainInStandardProfile() {
        for (borderless in listOf(false, true)) for (quality in 0..2) {
            val commands = parse(EpsonL3210RasterJob.create(imageWidth = 1, imageHeight = 1, quality = quality, borderless = borderless) { byteArrayOf(1, 2, 3) })
            assertFalse(commands.any { it.name == "sets" })
            val dpi = if (quality == 2) 720 else 360
            val margin = if (borderless) 0 else 42 * dpi / 360
            val geometry = commands.single { it.name == "setj" }.payload
            assertEquals(4 * dpi, bigInt(geometry, 0))
            assertEquals(6 * dpi, bigInt(geometry, 4))
            assertEquals(margin, bigShort(geometry, 8))
            assertEquals(margin, bigShort(geometry, 10))
            assertEquals(if (quality == 2) 1 else 0, geometry[20].toInt())
            val qualityPayload = commands.single { it.name == "setq" }.payload
            assertEquals(quality, qualityPayload[1].toInt())
            assertEquals(0, qualityPayload[6].toInt()) // RGB, not JPEG plane.
            assertEquals(0, bigShort(commands.single { it.name == "dsnd" }.payload, 0))
        }
    }

    @Test fun highQualityAndBorderedProfilesHaveConsistentFullPageRasterDimensions() {
        val normal = EpsonL3210RasterJob.profile(1, true)
        val high = EpsonL3210RasterJob.profile(2, true)
        assertEquals(360, normal.dpi)
        assertEquals(720, high.dpi)
        assertEquals(normal.imageWidth * 2, high.imageWidth)
        assertEquals(normal.imageHeight * 2, high.imageHeight)
        val bordered = EpsonL3210RasterJob.profile(2, false)
        assertEquals(84, bordered.marginDots)
        assertEquals(2712, bordered.imageWidth)
        assertEquals(4152, bordered.imageHeight)
        assertEquals(1, bordered.resolutionCode)
    }

    @Test fun rasterCannotExtendPastThePrintableViewport() {
        org.junit.Assert.assertThrows(IllegalArgumentException::class.java) {
            EpsonL3210RasterJob.create(borderless = false, imageWidth = 1440, imageHeight = 1) { ByteArray(4320) }
        }
        org.junit.Assert.assertThrows(IllegalArgumentException::class.java) {
            EpsonL3210RasterJob.create(imageWidth = 1440, imageHeight = 1, xOffsetDots = 1) { ByteArray(4320) }
        }
    }

    @Test fun completeHighQualityJobIncludesAll4320RowsWithoutTruncation() {
        val row = ByteArray(2880 * 3) { (it % 251).toByte() }
        var requestedRows = 0
        val job = EpsonL3210RasterJob.create(quality = 2) { y ->
            assertEquals(requestedRows++, y)
            row
        }
        assertEquals(4320, requestedRows)
        val commands = parse(job)
        val raster = commands.filter { it.name == "dsnd" }
        assertEquals(4320, raster.size)
        assertEquals(4319, bigShort(raster.last().payload, 2))
        assertEquals(row.size, bigShort(raster.last().payload, 5))
        assertArrayEquals(row, raster.last().payload.copyOfRange(7, row.size + 7))
        assertEquals(listOf("endp", "endj"), commands.takeLast(2).map { it.name })
    }

    @Test fun completePageAndJobTerminatorsPrecedeRemoteJobEnd() {
        val job = EpsonL3210RasterJob.create(imageWidth = 1, imageHeight = 1) { byteArrayOf(1, 2, 3) }
        val commands = parse(job)
        assertEquals(listOf("sttp", "dsnd", "endp", "endj"), commands.map { it.name }.takeLast(4))
        assertArrayEquals(byteArrayOf(0), commands.single { it.name == "endp" }.payload)
        assertTrue(commands.last().payload.isEmpty())
        val tail = byteArrayOf(0x1B, 0x40, 0x1B, 0x28, 0x52, 8, 0, 0) +
            "REMOTE1JE".toByteArray(Charsets.US_ASCII) + byteArrayOf(1, 0, 0, 0x1B, 0, 0, 0)
        assertArrayEquals(tail, job.takeLast(tail.size).toByteArray())
    }

    @Test fun invalidRgbRowCannotProduceAnIncompleteFramedJob() {
        var rejected = false
        try {
            EpsonL3210RasterJob.create(imageWidth = 2, imageHeight = 1) { byteArrayOf(1, 2, 3) }
        } catch (_: IllegalArgumentException) {
            rejected = true
        }
        assertTrue(rejected)
    }

    private fun parse(job: ByteArray): List<Command> {
        val mode = byteArrayOf(0x1B, 0x28, 0x52, 6, 0, 0) + "ESCPR".toByteArray(Charsets.US_ASCII)
        val start = (0..job.size - mode.size).first { offset -> mode.indices.all { job[offset + it] == mode[it] } }
        var offset = start + mode.size
        val commands = mutableListOf<Command>()
        while (offset < job.size) {
            assertEquals(0x1B, job[offset].toInt() and 255)
            val type = (job[offset + 1].toInt() and 255).toChar()
            val size = (0..3).sumOf { (job[offset + 2 + it].toInt() and 255) shl (it * 8) }
            val name = job.copyOfRange(offset + 6, offset + 10).toString(Charsets.US_ASCII)
            assertTrue(size >= 0 && offset + 10 + size <= job.size)
            commands += Command(type, name, job.copyOfRange(offset + 10, offset + 10 + size))
            offset += 10 + size
            if (name == "endj") break
        }
        return commands
    }

    private fun bigShort(bytes: ByteArray, offset: Int): Int =
        ((bytes[offset].toInt() and 255) shl 8) or (bytes[offset + 1].toInt() and 255)

    private fun bigInt(bytes: ByteArray, offset: Int): Int =
        (0..3).fold(0) { value, index -> (value shl 8) or (bytes[offset + index].toInt() and 255) }

    private data class Command(val type: Char, val name: String, val payload: ByteArray)
}
