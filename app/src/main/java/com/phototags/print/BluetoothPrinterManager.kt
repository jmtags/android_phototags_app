package com.phototags.print

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat
import java.io.IOException
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean

data class PairedPrinter(val name: String, val address: String) {
    val label: String get() = "$name ($address)"
}

/** Bluetooth Classic SPP printing, with an isolated continuous stream for VOZY G80. */
class BluetoothPrinterManager(context: Context, private val listener: (String) -> Unit) {
    private val appContext = context.applicationContext
    private val adapter get() = (appContext.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter
    private val handler = Handler(Looper.getMainLooper())
    private val busy = AtomicBoolean(false)
    @Volatile private var closed = false
    @Volatile private var socket: BluetoothSocket? = null
    private val g80Preferences = appContext.getSharedPreferences("g80_bluetooth_photo", Context.MODE_PRIVATE)

    var g80PhotoTone: G80PhotoTone
        get() = G80PhotoTone.entries.firstOrNull { it.name == g80Preferences.getString("tone", null) } ?: G80PhotoTone.LIGHT
        set(value) { g80Preferences.edit().putString("tone", value.name).apply() }

    fun isG80(address: String?): Boolean = pairedDevices().any {
        it.address == address && VozyG80BluetoothTransfer.matches(it.name)
    }

    fun createImageJob(
        address: String?,
        bitmap: Bitmap,
        printWidth: Int,
        threshold: Double = ThermalEscPosJob.DEFAULT_IMAGE_THRESHOLD,
    ): ByteArray = if (isG80(address)) {
        G80PhotoImageJob.create(bitmap, printWidth, g80PhotoTone)
    } else {
        ThermalEscPosJob.createImageJob(bitmap, printWidth, threshold)
    }

    fun hasPermission(): Boolean = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
        ContextCompat.checkSelfPermission(appContext, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED

    @SuppressLint("MissingPermission")
    fun availabilityError(): String? = when {
        adapter == null -> "Bluetooth is unavailable on this device."
        !hasPermission() -> "Allow Nearby devices permission in printer settings."
        adapter?.isEnabled != true -> "Turn on Bluetooth in Android settings."
        else -> null
    }

    @SuppressLint("MissingPermission")
    fun pairedDevices(): List<PairedPrinter> {
        if (availabilityError() != null) return emptyList()
        return runCatching {
            adapter?.bondedDevices.orEmpty()
                .filter { it.type != BluetoothDevice.DEVICE_TYPE_LE }
                .map { PairedPrinter(it.name ?: "Unnamed printer", it.address) }
                .sortedWith(compareByDescending<PairedPrinter> {
                    it.name.contains("G80", true) || it.name.contains("VOZY", true)
                }.thenBy { it.name }.thenBy { it.address })
        }.getOrDefault(emptyList())
    }

    @SuppressLint("MissingPermission")
    fun print(address: String?, bytes: ByteArray, detail: String, quality: BluetoothPrintQuality = BluetoothPrintQuality.QUALITY, observer: PrintJobObserver? = null) {
        if (closed) { observer?.complete(PrintSendResult.FAILED); return }
        if (!busy.compareAndSet(false, true)) {
            observer?.complete(PrintSendResult.FAILED)
            listener("Bluetooth thermal print busy: wait for the current print to finish before printing again.")
            return
        }
        Thread({
            var currentSocket: BluetoothSocket? = null
            var bytesStarted = false
            var result = PrintSendResult.FAILED
            val timedOut = AtomicBoolean(false)
            val timeout = Runnable {
                timedOut.set(true)
                runCatching { currentSocket?.close() }
            }
            try {
                availabilityError()?.let { throw IOException(it) }
                val device = adapter?.bondedDevices?.firstOrNull { it.address == address }
                    ?: throw IOException("Pair the printer in Android Bluetooth settings, then select it in PhotoTags.")
                val g80Continuous = VozyG80BluetoothTransfer.matches(device.name)
                if (closed) return@Thread
                listener("Bluetooth thermal connecting: ${device.name ?: device.address}. $detail")
                listener(if (g80Continuous) "Bluetooth image: VOZY G80 continuous stream; ${bytes.size} bytes; no image-band pauses."
                    else "Bluetooth transfer: ${quality.displayName}; ${quality.chunkBytes}-byte chunks; pauses after complete image bands.")
                val connectedSocket = device.createRfcommSocketToServiceRecord(SPP_UUID)
                currentSocket = connectedSocket
                socket = connectedSocket
                if (closed) return@Thread
                handler.postDelayed(timeout, 20_000L)
                connectedSocket.connect()
                handler.removeCallbacks(timeout)
                if (timedOut.get()) throw IOException("Connection timed out.")
                val output = connectedSocket.outputStream
                observer?.started()
                val writeBlock: (Int, Int) -> Unit = { offset, count ->
                    if (closed) throw IOException("Printing cancelled.")
                    handler.postDelayed(timeout, 30_000L)
                    bytesStarted = true
                    output.write(bytes, offset, count)
                    output.flush()
                    handler.removeCallbacks(timeout)
                    if (timedOut.get()) throw IOException("Sending timed out.")
                }
                if (g80Continuous) {
                    if (closed) throw IOException("Printing cancelled.")
                    handler.postDelayed(timeout, VozyG80BluetoothTransfer.writeTimeoutMs(bytes.size))
                    bytesStarted = true
                    VozyG80BluetoothTransfer.send(bytes, output, quality.drainDelayMs, onWritten = {
                        handler.removeCallbacks(timeout)
                        if (timedOut.get()) throw IOException("Sending timed out.")
                        result = PrintSendResult.SENT
                    }, pause = { Thread.sleep(it) })
                } else {
                    BluetoothPrintTransfer.send(bytes, quality, write = writeBlock, pause = { Thread.sleep(it) })
                }
                result = PrintSendResult.SENT
                if (!g80Continuous) Thread.sleep(quality.drainDelayMs)
                if (!closed) listener("Bluetooth thermal print send complete. ${bytes.size} bytes sent.")
            } catch (error: Exception) {
                if (result != PrintSendResult.SENT && bytesStarted) result = PrintSendResult.UNKNOWN
                if (!closed) {
                    val warning = if (bytesStarted) " Output may be partial; check the paper before retrying." else ""
                    listener("Bluetooth thermal print failed: ${if (timedOut.get()) "Connection or send timed out." else error.message ?: error.javaClass.simpleName}$warning")
                }
            } finally {
                handler.removeCallbacks(timeout)
                runCatching { currentSocket?.close() }
                socket = null
                busy.set(false)
                observer?.complete(result)
            }
        }, "PhotoTagsBluetoothPrinter").apply { isDaemon = true; start() }
    }

    fun close() {
        closed = true
        runCatching { socket?.close() }
    }

    companion object {
        private val SPP_UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")
    }
}
