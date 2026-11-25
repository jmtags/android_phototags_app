package com.phototags.print

import java.io.ByteArrayOutputStream

/** TIFF PackBits for the L120/L121 two-bit ESC/P2 raster path. */
internal object EpsonL121RasterCodec {
    fun encodePackBits(input: ByteArray): ByteArray = ByteArrayOutputStream(input.size).apply {
        var index = 0
        while (index < input.size) {
            var runLength = repeatedLength(input, index)
            if (runLength >= 3) {
                write(257 - runLength)
                write(input[index].toInt() and 0xFF)
                index += runLength
                continue
            }

            val literalStart = index
            index += runLength
            while (index < input.size && index - literalStart < 128) {
                runLength = repeatedLength(input, index)
                if (runLength >= 3) break
                // A two-byte run can start at literal byte 128. Keep the
                // second byte for the next packet so 0x80 never becomes a
                // literal header (TIFF defines it as a no-op).
                index += minOf(runLength, 128 - (index - literalStart))
            }
            val literalLength = index - literalStart
            write(literalLength - 1)
            write(input, literalStart, literalLength)
        }
    }.toByteArray()

    private fun repeatedLength(input: ByteArray, start: Int): Int {
        var length = 1
        while (start + length < input.size && length < 128 && input[start + length] == input[start]) {
            length += 1
        }
        return length
    }
}
