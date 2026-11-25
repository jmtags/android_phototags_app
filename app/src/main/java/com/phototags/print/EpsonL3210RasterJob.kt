package com.phototags.print

import java.io.ByteArrayOutputStream

/** Standard RGB ESC/P-R profile for L3210; no L18050 JPEG or overscan commands. */
internal object EpsonL3210RasterJob {
    const val DPI = 360
    const val PAGE_WIDTH_DOTS = 1440
    const val PAGE_HEIGHT_DOTS = 2160

    data class Profile(val dpi: Int, val marginDots: Int) {
        val pageWidthDots: Int get() = 4 * dpi
        val pageHeightDots: Int get() = 6 * dpi
        val imageWidth: Int get() = pageWidthDots - 2 * marginDots
        val imageHeight: Int get() = pageHeightDots - 2 * marginDots
        val resolutionCode: Int get() = if (dpi == 720) 1 else 0
    }

    fun profile(quality: Int, borderless: Boolean): Profile {
        require(quality in 0..2)
        // Epson's 202101w Premium Glossy High resource uses 720 x 720 input.
        // Keep the existing 360-DPI Fast/Balanced path independent of High.
        val dpi = if (quality == 2) 720 else DPI
        return Profile(dpi, if (borderless) 0 else 42 * dpi / DPI)
    }

    fun create(
        quality: Int = 1,
        borderless: Boolean = true,
        imageWidth: Int = profile(quality, borderless).imageWidth,
        imageHeight: Int = profile(quality, borderless).imageHeight,
        xOffsetDots: Int = 0,
        yOffsetDots: Int = 0,
        rgbRow: (Int) -> ByteArray,
    ): ByteArray {
        val profile = profile(quality, borderless)
        require(imageWidth in 1..profile.imageWidth && imageHeight in 1..profile.imageHeight)
        require(xOffsetDots >= 0 && xOffsetDots + imageWidth <= profile.imageWidth)
        require(yOffsetDots >= 0 && yOffsetDots + imageHeight <= profile.imageHeight)
        val header = ByteArrayOutputStream().apply {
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
            write(STANDARD_MODE)
            command('q', "setq", bytes(0x0B, quality, 0, 0, 0, 0, 0, 0, 0))
            command('q', "seti", ByteArray(10))
            command('u', "chku", bytes(1, 1))
            val geometry = ByteArrayOutputStream().apply {
                bigInt(profile.pageWidthDots)
                bigInt(profile.pageHeightDots)
                bigShort(profile.marginDots + yOffsetDots)
                bigShort(profile.marginDots + xOffsetDots)
                bigInt(imageWidth)
                bigInt(imageHeight)
                write(bytes(profile.resolutionCode, 0))
            }.toByteArray()
            command('j', "setj", geometry)
            command('p', "sttp", ByteArray(0))
        }.toByteArray()
        val trailer = ByteArrayOutputStream().apply {
            command('p', "endp", bytes(0))
            command('j', "endj", ByteArray(0))
            write(INIT)
            write(REMOTE_MODE)
            remote("JE", ByteArray(0))
            write(EXIT_REMOTE_MODE)
        }.toByteArray()
        // Return one exact-sized job buffer, avoiding another ~37 MB copy at High.
        return ExactJobBuffer(header.size + imageHeight * (imageWidth * 3 + 17) + trailer.size).apply {
            write(header)
            for (y in 0 until imageHeight) {
                val row = rgbRow(y)
                require(row.size == imageWidth * 3) { "L3210 RGB row must contain exactly three bytes per pixel" }
                commandHeader('d', "dsnd", row.size + 7)
                // Raster coordinates are relative to the setj image origin.
                bigShort(0)
                bigShort(y)
                write(0) // Uncompressed RGB.
                bigShort(row.size)
                write(row)
            }
            write(trailer)
        }.complete()
    }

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
            check(count == buf.size) { "L3210 job length does not match its allocated buffer" }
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
