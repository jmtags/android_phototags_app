package com.phototags.print

import java.io.ByteArrayOutputStream

/** A4 plain-paper ESC/P-R profile, used exclusively by Newspaper Booth. */
internal object NewspaperEpsonA4Protocol {
    const val DPI = 360
    const val PAGE_WIDTH = 2977 // ceil(210 mm at 360 DPI)
    const val PAGE_HEIGHT = 4210 // ceil(297 mm at 360 DPI)
    const val MARGIN = 42 // 3 mm
    const val IMAGE_WIDTH = PAGE_WIDTH - 2 * MARGIN
    const val IMAGE_HEIGHT = PAGE_HEIGHT - 2 * MARGIN

    fun createRgb(rgbRow: (Int) -> ByteArray): ByteArray {
        val header = header(jpeg = false)
        val trailer = trailer()
        return ExactJobBuffer(header.size + IMAGE_HEIGHT * (IMAGE_WIDTH * 3 + 17) + trailer.size).apply {
            write(header)
            for (y in 0 until IMAGE_HEIGHT) {
                val row = rgbRow(y)
                require(row.size == IMAGE_WIDTH * 3)
                commandHeader('d', "dsnd", row.size + 7)
                bigShort(0)
                bigShort(y)
                write(0)
                bigShort(row.size)
                write(row)
            }
            write(trailer)
        }.complete()
    }

    fun createJpeg(jpeg: ByteArray): ByteArray {
        require(jpeg.size >= 2 && jpeg[0] == 0xff.toByte() && jpeg[1] == 0xd8.toByte())
        return ByteArrayOutputStream().apply {
            write(header(jpeg = true))
            var offset = 0
            while (offset < jpeg.size) {
                val size = minOf(65535, jpeg.size - offset)
                commandHeader('d', "jsnd", size + 2)
                bigShort(size)
                write(jpeg, offset, size)
                offset += size
            }
            write(trailer())
        }.toByteArray()
    }

    private fun header(jpeg: Boolean): ByteArray = ByteArrayOutputStream().apply {
        write(EXIT_PACKET_MODE)
        write(INIT)
        write(REMOTE_MODE)
        remote("JS", bytes(0, 0, 0))
        remote("JH", bytes(0, 0, 0, 0, 0) + "ESCPRLib".toByteArray(Charsets.US_ASCII))
        remote("HD", bytes(3, 255))
        remote("PP", bytes(1, 0))
        remote("US", bytes(5, 0))
        remote("US", bytes(8, 0))
        write(EXIT_REMOTE_MODE)
        if (jpeg) write(bytes(0x1B, 0x28, 0x52, 7, 0, 0) + "ESCPRJ".toByteArray(Charsets.US_ASCII))
        else write(STANDARD_MODE)
        command('q', "setq", bytes(0, 1, 0, 0, 0, 0, if (jpeg) 2 else 0, 0, 0))
        if (jpeg) command('a', "seta", ByteArray(4))
        command('q', "seti", ByteArray(10))
        if (!jpeg) command('u', "chku", bytes(1, 1))
        val geometry = ByteArrayOutputStream().apply {
            bigInt(PAGE_WIDTH)
            bigInt(PAGE_HEIGHT)
            bigShort(MARGIN)
            bigShort(MARGIN)
            bigInt(IMAGE_WIDTH)
            bigInt(IMAGE_HEIGHT)
            write(bytes(0, 0)) // 360 DPI, bidirectional, no 4R overscan.
        }.toByteArray()
        command('j', "setj", geometry)
        if (jpeg) command('j', "sets", bytes(99, 0, 43, 116, 0))
        command('p', "sttp", ByteArray(0))
    }.toByteArray()

    private fun trailer(): ByteArray = ByteArrayOutputStream().apply {
        command('p', "endp", bytes(0))
        command('j', "endj", ByteArray(0))
        write(INIT)
        write(REMOTE_MODE)
        remote("JE", ByteArray(0))
        write(EXIT_REMOTE_MODE)
    }.toByteArray()

    private fun ByteArrayOutputStream.command(type: Char, name: String, payload: ByteArray) {
        commandHeader(type, name, payload.size)
        write(payload)
    }

    private fun ByteArrayOutputStream.commandHeader(type: Char, name: String, payloadSize: Int) {
        write(0x1B)
        write(type.code)
        for (shift in 0..24 step 8) write(payloadSize ushr shift and 255)
        write(name.toByteArray(Charsets.US_ASCII))
    }

    private class ExactJobBuffer(capacity: Int) : ByteArrayOutputStream(capacity) {
        fun complete(): ByteArray {
            check(count == buf.size) { "Newspaper A4 job length does not match its allocated buffer" }
            return buf
        }
    }

    private fun ByteArrayOutputStream.remote(name: String, payload: ByteArray) {
        write(name.toByteArray(Charsets.US_ASCII))
        write((payload.size + 1) and 255)
        write((payload.size + 1) ushr 8 and 255)
        write(0)
        write(payload)
    }

    private fun ByteArrayOutputStream.bigShort(value: Int) {
        write(value ushr 8 and 255)
        write(value and 255)
    }

    private fun ByteArrayOutputStream.bigInt(value: Int) {
        for (shift in 24 downTo 0 step 8) write(value ushr shift and 255)
    }

    private fun bytes(vararg values: Int): ByteArray = values.map { it.toByte() }.toByteArray()

    private val EXIT_PACKET_MODE = bytes(
        0, 0, 0, 0x1B, 1, 0x40, 0x45, 0x4A, 0x4C, 0x20,
        0x31, 0x32, 0x38, 0x34, 0x2E, 0x34, 0x0A, 0x40, 0x45, 0x4A,
        0x4C, 0x20, 0x20, 0x20, 0x20, 0x20, 0x0A,
    )
    private val INIT = bytes(0x1B, 0x40)
    private val REMOTE_MODE = bytes(0x1B, 0x28, 0x52, 8, 0, 0) + "REMOTE1".toByteArray(Charsets.US_ASCII)
    private val EXIT_REMOTE_MODE = bytes(0x1B, 0, 0, 0)
    private val STANDARD_MODE = bytes(0x1B, 0x28, 0x52, 6, 0, 0) + "ESCPR".toByteArray(Charsets.US_ASCII)
}
