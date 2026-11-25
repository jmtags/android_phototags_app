package com.phototags.coin

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat
import java.io.IOException
import java.io.OutputStream
import java.nio.charset.StandardCharsets
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

enum class CoinConnectionState(val label: String) {
    BLUETOOTH_UNAVAILABLE("Bluetooth unavailable"),
    PERMISSION_REQUIRED("Permission required"),
    BLUETOOTH_DISABLED("Bluetooth disabled"),
    NOT_PAIRED("Not paired"),
    DISCONNECTED("Disconnected"),
    CONNECTING("Connecting"),
    CONNECTED("Connected"),
    CONNECTION_FAILED("Connection failed"),
    CONNECTION_LOST("Connection lost"),
}

data class PairedCoinDevice(
    val name: String,
    val address: String,
    val label: String,
    val isPhotoTagsCoin: Boolean,
)

sealed class BluetoothCoinEvent {
    data class StateChanged(val state: CoinConnectionState, val detail: String? = null) : BluetoothCoinEvent()
    data class ReceivedLine(val raw: String, val parsed: CoinReaderMessage) : BluetoothCoinEvent()
    data class CommandSent(val command: String) : BluetoothCoinEvent()
}

class BluetoothCoinReader(
    context: Context,
    private val onEvent: (BluetoothCoinEvent) -> Unit,
) {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val sppUuid = UUID.fromString(SPP_UUID)
    private val closed = AtomicBoolean(true)
    private val generation = AtomicInteger(0)
    private var socket: BluetoothSocket? = null
    private var outputStream: OutputStream? = null
    private var readerThread: Thread? = null

    val adapter: BluetoothAdapter?
        get() = (appContext.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter

    fun isBluetoothSupported(): Boolean = adapter != null

    fun isBluetoothEnabled(): Boolean =
        hasConnectPermission() && runCatching { adapter?.isEnabled == true }.getOrDefault(false)

    fun hasConnectPermission(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            ContextCompat.checkSelfPermission(appContext, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED

    @SuppressLint("MissingPermission")
    fun pairedDevices(): List<PairedCoinDevice> {
        val bluetoothAdapter = adapter ?: return emptyList()
        if (!hasConnectPermission() || !isBluetoothEnabled()) return emptyList()
        return runCatching { bluetoothAdapter.bondedDevices.toList() }.getOrDefault(emptyList())
            .map { device ->
                val name = runCatching { device.name }.getOrNull() ?: "Unnamed Bluetooth device"
                val address = runCatching { device.address }.getOrNull() ?: ""
                PairedCoinDevice(
                    name = name,
                    address = address,
                    label = buildDeviceLabel(name, address),
                    isPhotoTagsCoin = name == TARGET_DEVICE_NAME,
                )
            }
            .sortedWith(compareByDescending<PairedCoinDevice> { it.isPhotoTagsCoin }.thenBy { it.name }.thenBy { it.address })
    }

    fun statusFor(selectedAddress: String?): CoinConnectionState {
        val bluetoothAdapter = adapter ?: return CoinConnectionState.BLUETOOTH_UNAVAILABLE
        if (!hasConnectPermission()) return CoinConnectionState.PERMISSION_REQUIRED
        if (!isBluetoothEnabled()) return CoinConnectionState.BLUETOOTH_DISABLED
        val devices = pairedDevices()
        if (devices.none { it.isPhotoTagsCoin }) return CoinConnectionState.NOT_PAIRED
        if (selectedAddress == null || devices.none { it.address == selectedAddress && it.isPhotoTagsCoin }) {
            return CoinConnectionState.NOT_PAIRED
        }
        return CoinConnectionState.DISCONNECTED
    }

    @SuppressLint("MissingPermission")
    fun connect(address: String) {
        val bluetoothAdapter = adapter ?: run {
            emit(BluetoothCoinEvent.StateChanged(CoinConnectionState.BLUETOOTH_UNAVAILABLE))
            return
        }
        if (!hasConnectPermission()) {
            emit(BluetoothCoinEvent.StateChanged(CoinConnectionState.PERMISSION_REQUIRED))
            return
        }
        if (!isBluetoothEnabled()) {
            emit(BluetoothCoinEvent.StateChanged(CoinConnectionState.BLUETOOTH_DISABLED))
            return
        }
        val device = runCatching {
            bluetoothAdapter.bondedDevices.firstOrNull {
                runCatching { it.address }.getOrNull() == address &&
                    runCatching { it.name }.getOrNull() == TARGET_DEVICE_NAME
            }
        }.getOrNull()
        if (device == null) {
            emit(BluetoothCoinEvent.StateChanged(CoinConnectionState.NOT_PAIRED, "Pair PhotoTags-Coin in Android Bluetooth settings first."))
            return
        }

        disconnect(emitState = false)
        val connectionGeneration = generation.incrementAndGet()
        closed.set(false)
        emit(BluetoothCoinEvent.StateChanged(CoinConnectionState.CONNECTING))
        readerThread = Thread({ connectAndRead(bluetoothAdapter, device, connectionGeneration) }, "PhotoTagsCoinReader").apply {
            isDaemon = true
            start()
        }
    }

    fun sendCommand(command: String) {
        val normalized = when (command) {
            STATUS_COMMAND, RESET_COMMAND -> command
            else -> return
        }
        Thread({
            runCatching {
                val output = outputStream ?: throw IOException("Not connected")
                output.write((normalized + "\n").toByteArray(StandardCharsets.UTF_8))
                output.flush()
            }.onSuccess {
                emit(BluetoothCoinEvent.CommandSent(normalized))
            }.onFailure { error ->
                emit(BluetoothCoinEvent.StateChanged(CoinConnectionState.CONNECTION_LOST, error.message ?: "Command failed"))
                disconnect(emitState = false)
            }
        }, "PhotoTagsCoinCommand").apply {
            isDaemon = true
            start()
        }
    }

    fun disconnect(emitState: Boolean = true) {
        closed.set(true)
        generation.incrementAndGet()
        runCatching { outputStream?.close() }
        outputStream = null
        runCatching { socket?.close() }
        socket = null
        readerThread = null
        if (emitState) emit(BluetoothCoinEvent.StateChanged(CoinConnectionState.DISCONNECTED))
    }

    @SuppressLint("MissingPermission")
    private fun connectAndRead(bluetoothAdapter: BluetoothAdapter, device: BluetoothDevice, connectionGeneration: Int) {
        val decoder = NewlineMessageDecoder()
        try {
            val connectedSocket = device.createRfcommSocketToServiceRecord(sppUuid)
            socket = connectedSocket
            if (!isCurrent(connectionGeneration)) return
            connectedSocket.connect()
            if (!isCurrent(connectionGeneration)) return
            outputStream = connectedSocket.outputStream
            emitIfCurrent(connectionGeneration, BluetoothCoinEvent.StateChanged(CoinConnectionState.CONNECTED))

            val buffer = ByteArray(1024)
            val input = connectedSocket.inputStream
            while (isCurrent(connectionGeneration)) {
                val count = input.read(buffer)
                if (count < 0) break
                val chunk = String(buffer, 0, count, StandardCharsets.UTF_8)
                decoder.append(chunk).forEach { line ->
                    emitIfCurrent(connectionGeneration, BluetoothCoinEvent.ReceivedLine(line, CoinMessageParser.parse(line)))
                }
            }
            if (isCurrent(connectionGeneration)) {
                emitIfCurrent(connectionGeneration, BluetoothCoinEvent.StateChanged(CoinConnectionState.CONNECTION_LOST, "Input stream ended"))
            }
        } catch (error: Exception) {
            if (isCurrent(connectionGeneration)) {
                val state = if (outputStream == null) CoinConnectionState.CONNECTION_FAILED else CoinConnectionState.CONNECTION_LOST
                emitIfCurrent(connectionGeneration, BluetoothCoinEvent.StateChanged(state, error.message ?: error.javaClass.simpleName))
            }
        } finally {
            if (isCurrent(connectionGeneration)) disconnect(emitState = false)
        }
    }

    private fun isCurrent(connectionGeneration: Int): Boolean =
        !closed.get() && generation.get() == connectionGeneration

    private fun emitIfCurrent(connectionGeneration: Int, event: BluetoothCoinEvent) {
        if (isCurrent(connectionGeneration)) emit(event)
    }

    private fun emit(event: BluetoothCoinEvent) {
        mainHandler.post { onEvent(event) }
    }

    companion object {
        const val TARGET_DEVICE_NAME = "PhotoTags-Coin"
        const val STATUS_COMMAND = "STATUS"
        const val RESET_COMMAND = "RESET"
        private const val SPP_UUID = "00001101-0000-1000-8000-00805F9B34FB"

        fun buildDeviceLabel(name: String, address: String): String {
            val suffix = address.takeLast(5).replace(":", "")
            return if (suffix.isBlank()) name else "$name (...$suffix)"
        }
    }
}
