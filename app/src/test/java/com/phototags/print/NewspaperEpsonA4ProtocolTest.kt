package com.phototags.print

import org.junit.Assert.*
import org.junit.Test
import java.nio.ByteBuffer

class NewspaperEpsonA4ProtocolTest {
    private data class Command(val name: String, val data: ByteArray)

    private fun commands(job: ByteArray, visit: (String, Int, Int) -> Unit) {
        var at = 0
        while (at + 10 <= job.size) {
            if (job[at] == 27.toByte() && job[at + 1].toInt().toChar() in "quajpd") {
                val length = (0..3).fold(0) { value, i -> value or ((job[at + 2 + i].toInt() and 255) shl (8 * i)) }
                require(length >= 0 && at.toLong() + 10 + length <= job.size)
                visit(String(job, at + 6, 4, Charsets.US_ASCII), at + 10, length)
                at += 10 + length
            } else at++
        }
    }

    @Test fun l3210A4RgbJobHasCompletePlainPaperRasterAndPositiveMargins() {
        val width = NewspaperEpsonA4Protocol.IMAGE_WIDTH
        val height = NewspaperEpsonA4Protocol.IMAGE_HEIGHT
        val row = ByteArray(width * 3) { (it % 251).toByte() }
        var requested = 0
        val job = NewspaperEpsonA4Protocol.createRgb { y -> assertEquals(requested++, y); row }
        var rows = 0
        val names = mutableListOf<String>()
        commands(job) { name, offset, size ->
            if (name != "dsnd") names += name
            when (name) {
                "setq" -> assertArrayEquals(byteArrayOf(0, 1, 0, 0, 0, 0, 0, 0, 0), job.copyOfRange(offset, offset + size))
                "setj" -> assertGeometry(job.copyOfRange(offset, offset + size))
                "dsnd" -> {
                    val data = ByteBuffer.wrap(job, offset, size)
                    assertEquals(0, data.short.toInt())
                    assertEquals(rows++, data.short.toInt())
                    assertEquals(0, data.get().toInt())
                    assertEquals(width * 3, data.short.toInt())
                    assertEquals(width * 3 + 7, size)
                    assertEquals(row.first(), data.get())
                    assertEquals(row.last(), job[offset + size - 1])
                }
                "jsnd", "sets" -> fail("RGB job must not contain JPEG/4R commands")
            }
        }
        assertEquals(height, requested)
        assertEquals(height, rows)
        assertEquals(listOf("endp", "endj"), names.takeLast(2))
    }

    @Test fun l18050A4JpegUsesCustomBorderedPageAndPreservesAllChunks() {
        val jpeg = ByteArray(150000) { (it % 251).toByte() }.apply { this[0] = -1; this[1] = -40 }
        val job = NewspaperEpsonA4Protocol.createJpeg(jpeg)
        var jpegOffset = 0
        val names = mutableListOf<String>()
        commands(job) { name, offset, size ->
            names += name
            when (name) {
                "setq" -> assertArrayEquals(byteArrayOf(0, 1, 0, 0, 0, 0, 2, 0, 0), job.copyOfRange(offset, offset + size))
                "setj" -> assertGeometry(job.copyOfRange(offset, offset + size))
                "sets" -> assertArrayEquals(byteArrayOf(99, 0, 43, 116, 0), job.copyOfRange(offset, offset + size))
                "jsnd" -> {
                    val length = ByteBuffer.wrap(job, offset, 2).short.toInt() and 65535
                    assertEquals(size - 2, length)
                    assertArrayEquals(jpeg.copyOfRange(jpegOffset, jpegOffset + length), job.copyOfRange(offset + 2, offset + size))
                    jpegOffset += length
                }
                "dsnd" -> fail("JPEG printer must not receive RGB rows")
            }
        }
        assertEquals(jpeg.size, jpegOffset)
        assertTrue(names.indexOf("setj") < names.indexOf("sets"))
        assertEquals(listOf("endp", "endj"), names.takeLast(2))
        assertTrue(job.toString(Charsets.ISO_8859_1).contains("ESCPRJ"))
    }

    private fun assertGeometry(bytes: ByteArray) {
        val b = ByteBuffer.wrap(bytes)
        assertEquals(2977, b.int)
        assertEquals(4210, b.int)
        assertEquals(42, b.short.toInt())
        assertEquals(42, b.short.toInt())
        assertEquals(2893, b.int)
        assertEquals(4126, b.int)
        assertEquals(0, b.get().toInt())
        assertEquals(0, b.get().toInt())
    }
}
