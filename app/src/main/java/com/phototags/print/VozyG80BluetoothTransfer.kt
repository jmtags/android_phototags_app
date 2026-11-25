package com.phototags.print

import java.io.OutputStream
import java.util.Locale

/** Preserve the working USB job; let Android's RFCOMM stream handle flow control. */
internal object VozyG80BluetoothTransfer {
    fun matches(name: String?): Boolean =
        Regex("(^|[^A-Z0-9])(?:VOZY[ _-]*)?G80([^A-Z0-9]|$)")
            .containsMatchIn(name.orEmpty().uppercase(Locale.ROOT))

    // A whole receipt/copy batch can block longer than one old 256-byte write.
    // Allow 30 seconds plus a conservative 8 KB/s budget; never retry a partial job.
    fun writeTimeoutMs(byteCount: Int): Long = 30_000L + byteCount.coerceAtLeast(0).toLong() / 8L

    // DantSu DeviceConnection.send waits data.length / 16 ms AFTER write + flush.
    fun drainDelayMs(byteCount: Int, minimumDrainMs: Long): Long =
        minimumDrainMs.coerceAtLeast(0L) + byteCount.coerceAtLeast(0).toLong() / 16L

    fun send(
        bytes: ByteArray,
        output: OutputStream,
        minimumDrainMs: Long,
        onWritten: () -> Unit,
        pause: (Long) -> Unit,
    ) {
        if (bytes.isEmpty()) return
        // Do not reinterpret ESC/POS commands, split by image rows, or sleep during delivery.
        output.write(bytes)
        output.flush()
        onWritten()
        val drainMs = drainDelayMs(bytes.size, minimumDrainMs)
        if (drainMs > 0) pause(drainMs)
    }
}
