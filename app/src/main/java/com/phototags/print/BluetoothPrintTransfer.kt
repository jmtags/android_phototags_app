package com.phototags.print

enum class BluetoothPrintQuality(
    val displayName: String,
    val description: String,
    internal val chunkBytes: Int,
    internal val chunkDelayMs: Long,
    internal val bandDelayMs: Long,
    internal val drainDelayMs: Long,
) {
    QUALITY("Quality (slower)", "Complete image blocks with pauses after printing each block to preserve details", 256, 30, 80, 1000),
    FAST("Fast", "Faster delivery with pauses after complete image blocks", 512, 15, 60, 300),
}

/** Paces existing ESC/POS jobs without changing any image or command bytes. */
object BluetoothPrintTransfer {
    fun send(
        bytes: ByteArray,
        quality: BluetoothPrintQuality,
        write: (offset: Int, count: Int) -> Unit,
        pause: (milliseconds: Long) -> Unit,
    ) {
        val segments = imageSegments(bytes)
        var offset = 0
        for (segment in segments) {
            while (offset < segment.end) {
                val count = minOf(quality.chunkBytes, segment.end - offset)
                write(offset, count)
                offset += count
                // Do not starve the printer halfway through an image command.
                // The band is < 2 KB at the supported widths; pacing belongs after it.
                if (!segment.imageBand) pause(quality.chunkDelayMs)
            }
            if (segment.imageBand) pause(quality.bandDelayMs)
        }
    }

    private data class Segment(val end: Int, val imageBand: Boolean)

    // PhotoTags encodes pictures with ESC * followed by binary column data and LF.
    // Skip the entire payload: pixel bytes can themselves resemble command headers.
    private fun imageSegments(bytes: ByteArray): Sequence<Segment> = sequence {
        var cursor = 0
        var lastEnd = 0
        while (cursor + 4 < bytes.size) {
            if (bytes[cursor] == 0x1B.toByte() && bytes[cursor + 1] == 0x2A.toByte()) {
                val mode = bytes[cursor + 2].toInt() and 0xFF
                val bytesPerColumn = when (mode) {
                    0, 1 -> 1
                    32, 33 -> 3
                    else -> 0
                }
                val width = (bytes[cursor + 3].toInt() and 0xFF) or
                    ((bytes[cursor + 4].toInt() and 0xFF) shl 8)
                val dataEnd = cursor + 5 + width * bytesPerColumn
                if (bytesPerColumn > 0 && width > 0 && dataEnd <= bytes.size) {
                    val hasLineFeed = dataEnd < bytes.size && bytes[dataEnd] == 0x0A.toByte()
                    cursor = dataEnd + if (hasLineFeed) 1 else 0
                    if (hasLineFeed) {
                        yield(Segment(cursor, true))
                        lastEnd = cursor
                    }
                    continue
                }
            }
            cursor++
        }
        if (lastEnd < bytes.size) yield(Segment(bytes.size, false))
    }
}
