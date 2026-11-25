package com.phototags.camera

import android.annotation.SuppressLint
import android.app.Activity
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.BitmapFactory
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbDeviceConnection
import android.hardware.usb.UsbEndpoint
import android.hardware.usb.UsbInterface
import android.hardware.usb.UsbManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.widget.ImageView
import com.phototags.AppDebugLog
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

@SuppressLint("UnspecifiedRegisterReceiverFlag")
class CanonEosPtpCameraController(
    private val activity: Activity,
) {
    data class PreviewSize(val width: Int, val height: Int)

    enum class Profile(val displayName: String) {
        EOS_450D("Canon EOS 450D"),
        EOS_M50("Canon EOS M50"),
    }

    private val usbManager = activity.getSystemService(Context.USB_SERVICE) as UsbManager
    private val mainHandler = Handler(Looper.getMainLooper())
    private val executor = Executors.newSingleThreadExecutor()
    private val captureExecutor = Executors.newSingleThreadExecutor()
    private val lock = Any()
    private val running = AtomicBoolean(false)

    private var previewView: ImageView? = null
    private var latestJpeg: ByteArray? = null
    private var generation = 0L
    private var receiverRegistered = false
    private var onReady: ((PreviewSize) -> Unit)? = null
    private var onError: ((String) -> Unit)? = null
    private var activeProfile = Profile.EOS_450D

    private val permissionIntent: PendingIntent by lazy {
        PendingIntent.getBroadcast(
            activity,
            0,
            Intent(ACTION_USB_PERMISSION).setPackage(activity.packageName),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
        )
    }

    private val permissionReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action != ACTION_USB_PERMISSION) return
            val granted = intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false)
            val profile = synchronized(lock) { activeProfile }
            val device = currentCanonDevice(profile)
            if (!granted || device == null) {
                reportError("Canon EOS USB permission was not granted")
                return
            }
            val expectedGeneration = synchronized(lock) { generation }
            executor.execute { runPreviewLoop(device, expectedGeneration, profile) }
        }
    }

    fun start(
        view: ImageView,
        profile: Profile = Profile.EOS_450D,
        ready: (PreviewSize) -> Unit,
        error: (String) -> Unit,
    ) {
        val device = currentCanonDevice(profile)
        synchronized(lock) {
            generation += 1
            previewView = view
            latestJpeg = null
            onReady = ready
            onError = error
            activeProfile = profile
        }
        running.set(true)
        ensureReceiverRegistered()
        if (device == null) {
            reportError("No Canon EOS/PTP camera found. Connect the selected Canon EOS camera through USB OTG and turn it on.")
            return
        }
        AppDebugLog.log("CANON_PTP", "Selected ${profile.displayName}: ${device.deviceName}; permission=${usbManager.hasPermission(device)}")
        if (usbManager.hasPermission(device)) {
            val (expectedGeneration, selectedProfile) = synchronized(lock) { generation to activeProfile }
            executor.execute { runPreviewLoop(device, expectedGeneration, selectedProfile) }
        } else {
            usbManager.requestPermission(device, permissionIntent)
        }
    }

    fun captureJpeg(file: File, callback: (Result<File>) -> Unit) {
        val bytes = synchronized(lock) { latestJpeg }
        if (bytes == null) {
            callback(Result.failure(IllegalStateException("Canon EOS live-view frame is not ready yet")))
            return
        }
        captureExecutor.execute {
            val result = runCatching {
                file.parentFile?.mkdirs()
                FileOutputStream(file).use { it.write(bytes) }
                file
            }
            mainHandler.post { callback(result) }
        }
    }

    fun stop() {
        AppDebugLog.log("CANON_PTP", "Stopping Canon EOS preview")
        running.set(false)
        synchronized(lock) {
            generation += 1
            previewView = null
            latestJpeg = null
            onReady = null
            onError = null
        }
    }

    fun destroy() {
        stop()
        if (receiverRegistered) {
            runCatching { activity.unregisterReceiver(permissionReceiver) }
            receiverRegistered = false
        }
        executor.shutdownNow()
        captureExecutor.shutdownNow()
    }

    private fun runPreviewLoop(device: UsbDevice, expectedGeneration: Long, profile: Profile) {
        val resolvedDevice = currentCanonDevice(profile) ?: device
        if (profile == Profile.EOS_M50 && resolvedDevice.productId != EOS_M50_PRODUCT_ID) {
            reportError("Canon EOS M50 not found. Connect the M50 through USB OTG.")
            return
        }
        val path = findPtpPath(resolvedDevice)
        if (path == null) {
            reportError("Canon EOS/PTP endpoints were not found")
            return
        }
        val connection = usbManager.openDevice(resolvedDevice)
        if (connection == null) {
            reportError("Android could not open the Canon EOS USB device")
            return
        }
        val (usbInterface, bulkIn, bulkOut) = path
        var claimed = false
        try {
            if (!connection.claimInterface(usbInterface, true)) {
                reportError("Could not claim the Canon EOS/PTP USB interface")
                return
            }
            claimed = true
            val transport = PtpTransport(connection, bulkIn, bulkOut)
            val sessionId = if (profile == Profile.EOS_M50) 1 else newSessionId()
            val openResponse = transport.sendOperation(PTP_OC_OPEN_SESSION, intArrayOf(sessionId))
            if (openResponse.responseCode != PTP_RC_OK && openResponse.responseCode != PTP_RC_SESSION_ALREADY_OPEN) {
                reportError("Canon EOS PTP session did not open: 0x${openResponse.responseCode.hex4()}")
                return
            }
            val liveViewSetup = prepareLiveView(transport, profile)
            var readySent = false
            var frameAttempt = 0
            val startedAt = System.currentTimeMillis()
            while (running.get() && synchronized(lock) { generation == expectedGeneration && previewView != null }) {
                val viewfinderParams = liveViewSetup.viewfinderParamCandidates[
                    frameAttempt % liveViewSetup.viewfinderParamCandidates.size
                ]
                val frame = transport.sendOperation(PTP_OC_CANON_EOS_GET_VIEWFINDER_IMAGE, viewfinderParams)
                if (!readySent && frameAttempt < VIEWFINDER_DIAGNOSTIC_ATTEMPTS) {
                    AppDebugLog.log(
                        "CANON_PTP",
                        "${profile.displayName} GetViewfinderImage params=${viewfinderParams.hexList()}: " +
                            "0x${frame.responseCode.hex4()}, data=${frame.data.size}",
                    )
                }
                if (frame.responseCode == PTP_RC_OK && frame.data.isNotEmpty()) {
                    val jpeg = extractJpeg(frame.data)
                    if (jpeg != null) {
                        val bitmap = BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size)
                        if (bitmap != null) {
                            synchronized(lock) { latestJpeg = jpeg }
                            mainHandler.post {
                                synchronized(lock) { previewView }?.setImageBitmap(bitmap)
                            }
                            if (!readySent) {
                                readySent = true
                                mainHandler.post { synchronized(lock) { onReady }?.invoke(PreviewSize(bitmap.width, bitmap.height)) }
                            }
                        }
                    }
                }
                frameAttempt += 1
                if (!readySent && System.currentTimeMillis() - startedAt > VIEWFINDER_READY_TIMEOUT_MS) {
                    throw IllegalStateException("${profile.displayName} live view did not return a JPEG frame")
                }
                Thread.sleep(if (readySent) 180L else 250L)
            }
            runCatching { transport.sendOperation(PTP_OC_CANON_EOS_TERMINATE_VIEWFINDER) }
            runCatching { transport.sendOperation(PTP_OC_CLOSE_SESSION) }
        } catch (error: Throwable) {
            if (running.get()) reportError(error.message ?: "Canon EOS live view failed")
        } finally {
            if (claimed) runCatching { connection.releaseInterface(usbInterface) }
            connection.close()
        }
    }

    private fun prepareLiveView(transport: PtpTransport, profile: Profile): LiveViewSetup =
        when (profile) {
            Profile.EOS_450D -> prepareEos450dLiveView(transport)
            Profile.EOS_M50 -> prepareEosM50LiveView(transport)
        }

    private fun prepareEos450dLiveView(transport: PtpTransport): LiveViewSetup {
        transport.sendOperation(PTP_OC_CANON_EOS_SET_REMOTE_MODE, intArrayOf(1))
        transport.sendOperation(PTP_OC_CANON_EOS_SET_EVENT_MODE, intArrayOf(1))
        transport.sendOperationWithData(PTP_OC_CANON_EOS_SET_DEVICE_PROP_VALUE_EX, canonPropPayload(PTP_DPC_CANON_EOS_EVF_MODE, 1))
        transport.sendOperationWithData(PTP_OC_CANON_EOS_SET_DEVICE_PROP_VALUE_EX, canonPropPayload(PTP_DPC_CANON_EOS_EVF_OUTPUT_DEVICE, 2))
        transport.sendOperation(PTP_OC_CANON_EOS_KEEP_DEVICE_ON)
        repeat(2) { transport.sendOperation(PTP_OC_CANON_EOS_GET_EVENT) }
        Thread.sleep(700L)
        return LiveViewSetup(
            viewfinderParamCandidates = listOf(intArrayOf(0x00100000)),
        )
    }

    private fun prepareEosM50LiveView(transport: PtpTransport): LiveViewSetup {
        logResponse("Canon EOS M50 GetDeviceInfo before remote mode", transport.sendOperation(PTP_OC_GET_DEVICE_INFO))
            .requireOk("Canon EOS M50 device info")
        logResponse(
            "Canon EOS M50 SetRemoteMode",
            transport.sendOperation(PTP_OC_CANON_EOS_SET_REMOTE_MODE, intArrayOf(EOS_M_REMOTE_MODE)),
        ).requireOk("Canon EOS M50 remote mode")
        Thread.sleep(250L)
        logResponse("Canon EOS M50 GetDeviceInfo after remote mode", transport.sendOperation(PTP_OC_GET_DEVICE_INFO))
        logResponse(
            "Canon EOS M50 SetEventMode 1",
            transport.sendOperation(PTP_OC_CANON_EOS_SET_EVENT_MODE, intArrayOf(1)),
        ).requireOk("Canon EOS M50 event mode")
        repeat(2) { index ->
            logResponse("Canon EOS M50 GetEvent drain ${index + 1}", transport.sendOperation(PTP_OC_CANON_EOS_GET_EVENT))
        }
        Thread.sleep(250L)
        logResponse(
            "Canon EOS M50 SetEventMode 2",
            transport.sendOperation(PTP_OC_CANON_EOS_SET_EVENT_MODE, intArrayOf(2)),
        ).logIfNotOk("Canon EOS M50 live-view event mode")
        logResponse(
            "Canon EOS M50 EVF output mobile",
            transport.sendOperationWithData(
                PTP_OC_CANON_EOS_SET_DEVICE_PROP_VALUE_EX,
                canonPropPayload(PTP_DPC_CANON_EOS_EVF_OUTPUT_DEVICE, 0x8),
            ),
        ).logIfNotOk("Canon EOS M50 mobile EVF output")
        Thread.sleep(1000L)
        logResponse("Canon EOS M50 GetEvent after mobile output", transport.sendOperation(PTP_OC_CANON_EOS_GET_EVENT))
        logResponse(
            "Canon EOS M50 EVF mode 1",
            transport.sendOperationWithData(
                PTP_OC_CANON_EOS_SET_DEVICE_PROP_VALUE_EX,
                canonPropPayload(PTP_DPC_CANON_EOS_EVF_MODE, 1),
            ),
        ).logIfNotOk("Canon EOS M50 EVF mode")
        logResponse(
            "Canon EOS M50 EVF output PC",
            transport.sendOperationWithData(
                PTP_OC_CANON_EOS_SET_DEVICE_PROP_VALUE_EX,
                canonPropPayload(PTP_DPC_CANON_EOS_EVF_OUTPUT_DEVICE, EOS_EVF_OUTPUT_PC),
            ),
        ).logIfNotOk("Canon EOS M50 EVF output")
        logResponse(
            "Canon EOS M50 InitiateViewfinder",
            transport.sendOperation(PTP_OC_CANON_EOS_INITIATE_VIEWFINDER),
        ).logIfNotOk("Canon EOS M50 initiate viewfinder")
        logResponse("Canon EOS M50 KeepDeviceOn", transport.sendOperation(PTP_OC_CANON_EOS_KEEP_DEVICE_ON))
        repeat(2) { index ->
            logResponse("Canon EOS M50 GetEvent live drain ${index + 1}", transport.sendOperation(PTP_OC_CANON_EOS_GET_EVENT))
        }
        Thread.sleep(900L)
        return LiveViewSetup(
            viewfinderParamCandidates = listOf(
                intArrayOf(0x00200000, 0, 0),
                intArrayOf(0x00100000),
                intArrayOf(),
            ),
        )
    }

    private fun PtpResponse.requireOk(label: String) {
        if (responseCode != PTP_RC_OK) {
            throw IllegalStateException("$label failed: 0x${responseCode.hex4()}")
        }
    }

    private fun PtpResponse.logIfNotOk(label: String): PtpResponse {
        if (responseCode != PTP_RC_OK) {
            AppDebugLog.log("CANON_PTP", "$label returned 0x${responseCode.hex4()}; continuing live-view setup")
        }
        return this
    }

    private fun logResponse(label: String, response: PtpResponse): PtpResponse {
        AppDebugLog.log("CANON_PTP", "$label: 0x${response.responseCode.hex4()}, data=${response.data.size}")
        return response
    }

    private fun ensureReceiverRegistered() {
        if (receiverRegistered) return
        val filter = IntentFilter(ACTION_USB_PERMISSION)
        if (Build.VERSION.SDK_INT >= 33) {
            activity.registerReceiver(permissionReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("DEPRECATION")
            activity.registerReceiver(permissionReceiver, filter)
        }
        receiverRegistered = true
    }

    private fun currentCanonDevice(profile: Profile): UsbDevice? {
        val devices = usbManager.deviceList.values.toList()
        if (profile == Profile.EOS_M50) {
            return devices.firstOrNull { it.vendorId == CANON_VENDOR_ID && it.productId == EOS_M50_PRODUCT_ID && findPtpPath(it) != null }
        }
        devices.firstOrNull { it.vendorId == CANON_VENDOR_ID && findPtpPath(it) != null }?.let { return it }
        return devices.singleOrNull { findPtpPath(it) != null }
    }

    private fun findPtpPath(device: UsbDevice): PtpPath? {
        for (interfaceIndex in 0 until device.interfaceCount) {
            val usbInterface = device.getInterface(interfaceIndex)
            if (usbInterface.interfaceClass != UsbConstants.USB_CLASS_STILL_IMAGE) continue
            var bulkIn: UsbEndpoint? = null
            var bulkOut: UsbEndpoint? = null
            for (endpointIndex in 0 until usbInterface.endpointCount) {
                val endpoint = usbInterface.getEndpoint(endpointIndex)
                if (endpoint.type != UsbConstants.USB_ENDPOINT_XFER_BULK) continue
                if (endpoint.direction == UsbConstants.USB_DIR_IN) bulkIn = endpoint
                if (endpoint.direction == UsbConstants.USB_DIR_OUT) bulkOut = endpoint
            }
            if (bulkIn != null && bulkOut != null) return PtpPath(usbInterface, bulkIn, bulkOut)
        }
        return null
    }

    private fun reportError(message: String) {
        AppDebugLog.log("CANON_PTP ERROR", message)
        mainHandler.post { synchronized(lock) { onError }?.invoke(message) }
    }

    private fun newSessionId(): Int =
        ((System.currentTimeMillis() / 1000L).toInt() and 0x7FFFFFFF).coerceAtLeast(1)

    private fun canonPropPayload(propertyCode: Int, value: Int): ByteArray =
        ByteArray(12).apply {
            writeLe32(0, 12)
            writeLe32(4, propertyCode)
            writeLe32(8, value)
        }

    private fun extractJpeg(data: ByteArray): ByteArray? {
        val start = data.indexOfBytes(byteArrayOf(0xFF.toByte(), 0xD8.toByte()))
        val endMarker = data.lastIndexOfBytes(byteArrayOf(0xFF.toByte(), 0xD9.toByte()))
        if (start < 0 || endMarker < start) return null
        return data.copyOfRange(start, endMarker + 2)
    }

    private data class PtpPath(
        val usbInterface: UsbInterface,
        val bulkIn: UsbEndpoint,
        val bulkOut: UsbEndpoint,
    )

    private data class LiveViewSetup(
        val viewfinderParamCandidates: List<IntArray>,
    )

    private data class PtpResponse(
        val responseCode: Int,
        val data: ByteArray = ByteArray(0),
    )

    private class PtpTransport(
        private val connection: UsbDeviceConnection,
        private val bulkIn: UsbEndpoint,
        private val bulkOut: UsbEndpoint,
    ) {
        private var transactionId = 1

        fun sendOperation(code: Int, params: IntArray = intArrayOf()): PtpResponse {
            val currentTransactionId = if (code == PTP_OC_OPEN_SESSION) 0 else transactionId++
            val command = ByteArray(12 + params.size * 4)
            command.writeLe32(0, command.size)
            command.writeLe16(4, PTP_CONTAINER_COMMAND)
            command.writeLe16(6, code)
            command.writeLe32(8, currentTransactionId)
            params.forEachIndexed { index, param -> command.writeLe32(12 + index * 4, param) }
            val sent = connection.bulkTransfer(bulkOut, command, command.size, PTP_USB_TIMEOUT_MS)
            if (sent != command.size) return PtpResponse(PTP_RC_GENERAL_ERROR)

            var data = ByteArray(0)
            repeat(8) {
                val packet = readContainer() ?: return@repeat
                when (packet.type) {
                    PTP_CONTAINER_DATA -> if (packet.code == code) data += packet.payload
                    PTP_CONTAINER_RESPONSE -> return PtpResponse(packet.code, data)
                }
            }
            return PtpResponse(PTP_RC_INCOMPLETE_TRANSFER, data)
        }

        fun sendOperationWithData(code: Int, dataPayload: ByteArray): PtpResponse {
            val currentTransactionId = transactionId++
            val command = ByteArray(12)
            command.writeLe32(0, command.size)
            command.writeLe16(4, PTP_CONTAINER_COMMAND)
            command.writeLe16(6, code)
            command.writeLe32(8, currentTransactionId)
            if (connection.bulkTransfer(bulkOut, command, command.size, PTP_USB_TIMEOUT_MS) != command.size) {
                return PtpResponse(PTP_RC_GENERAL_ERROR)
            }

            val data = ByteArray(12 + dataPayload.size)
            data.writeLe32(0, data.size)
            data.writeLe16(4, PTP_CONTAINER_DATA)
            data.writeLe16(6, code)
            data.writeLe32(8, currentTransactionId)
            dataPayload.copyInto(data, 12)
            if (connection.bulkTransfer(bulkOut, data, data.size, PTP_USB_TIMEOUT_MS) != data.size) {
                return PtpResponse(PTP_RC_GENERAL_ERROR)
            }

            repeat(8) {
                val packet = readContainer() ?: return@repeat
                if (packet.type == PTP_CONTAINER_RESPONSE) return PtpResponse(packet.code)
            }
            return PtpResponse(PTP_RC_INCOMPLETE_TRANSFER)
        }

        private fun readContainer(): PtpPacket? {
            val buffer = ByteArray(PTP_READ_BUFFER_BYTES)
            val bytesRead = connection.bulkTransfer(bulkIn, buffer, buffer.size, PTP_USB_TIMEOUT_MS)
            if (bytesRead < 12) return null
            val declaredLength = buffer.readLe32(0)
            if (declaredLength < 12 || declaredLength > PTP_MAX_DATA_BYTES) return null
            val type = buffer.readLe16(4)
            val code = buffer.readLe16(6)
            val transaction = buffer.readLe32(8)
            if (declaredLength <= bytesRead) {
                return PtpPacket(type, code, transaction, buffer.copyOfRange(12, declaredLength))
            }
            val data = ByteArrayOutputStream(declaredLength)
            data.write(buffer, 0, bytesRead.coerceAtMost(declaredLength))
            while (data.size() < declaredLength) {
                val remaining = declaredLength - data.size()
                val chunk = ByteArray(remaining.coerceAtMost(PTP_READ_BUFFER_BYTES))
                val chunkBytesRead = connection.bulkTransfer(bulkIn, chunk, chunk.size, PTP_USB_TIMEOUT_MS)
                if (chunkBytesRead <= 0) return null
                data.write(chunk, 0, chunkBytesRead.coerceAtMost(remaining))
            }
            val container = data.toByteArray()
            return PtpPacket(type, code, transaction, container.copyOfRange(12, declaredLength))
        }
    }

    private data class PtpPacket(
        val type: Int,
        val code: Int,
        val transactionId: Int,
        val payload: ByteArray,
    )

    private companion object {
        const val ACTION_USB_PERMISSION = "com.phototags.CANON_EOS_USB_PERMISSION"
        const val CANON_VENDOR_ID = 0x04A9
        const val EOS_M50_PRODUCT_ID = 0x32D2
        const val PTP_USB_TIMEOUT_MS = 10000
        const val VIEWFINDER_READY_TIMEOUT_MS = 10_000L
        const val VIEWFINDER_DIAGNOSTIC_ATTEMPTS = 12
        const val PTP_READ_BUFFER_BYTES = 64 * 1024
        const val PTP_MAX_DATA_BYTES = 2 * 1024 * 1024
        const val PTP_CONTAINER_COMMAND = 1
        const val PTP_CONTAINER_DATA = 2
        const val PTP_CONTAINER_RESPONSE = 3
        const val PTP_OC_GET_DEVICE_INFO = 0x1001
        const val PTP_OC_OPEN_SESSION = 0x1002
        const val PTP_OC_CLOSE_SESSION = 0x1003
        const val PTP_OC_CANON_EOS_SET_DEVICE_PROP_VALUE_EX = 0x9110
        const val PTP_OC_CANON_EOS_SET_REMOTE_MODE = 0x9114
        const val PTP_OC_CANON_EOS_SET_EVENT_MODE = 0x9115
        const val PTP_OC_CANON_EOS_GET_EVENT = 0x9116
        const val PTP_OC_CANON_EOS_KEEP_DEVICE_ON = 0x911D
        const val PTP_OC_CANON_EOS_INITIATE_VIEWFINDER = 0x9151
        const val PTP_OC_CANON_EOS_TERMINATE_VIEWFINDER = 0x9152
        const val PTP_OC_CANON_EOS_GET_VIEWFINDER_IMAGE = 0x9153
        const val PTP_DPC_CANON_EOS_EVF_OUTPUT_DEVICE = 0xD1B0
        const val PTP_DPC_CANON_EOS_EVF_MODE = 0xD1B1
        const val EOS_M_REMOTE_MODE = 0x15
        const val EOS_EVF_OUTPUT_PC = 0x2
        const val PTP_RC_OK = 0x2001
        const val PTP_RC_GENERAL_ERROR = 0x2002
        const val PTP_RC_INCOMPLETE_TRANSFER = 0x2007
        const val PTP_RC_SESSION_ALREADY_OPEN = 0x201E
    }
}

private fun ByteArray.writeLe16(offset: Int, value: Int) {
    this[offset] = (value and 0xFF).toByte()
    this[offset + 1] = ((value ushr 8) and 0xFF).toByte()
}

private fun ByteArray.writeLe32(offset: Int, value: Int) {
    this[offset] = (value and 0xFF).toByte()
    this[offset + 1] = ((value ushr 8) and 0xFF).toByte()
    this[offset + 2] = ((value ushr 16) and 0xFF).toByte()
    this[offset + 3] = ((value ushr 24) and 0xFF).toByte()
}

private fun ByteArray.readLe16(offset: Int): Int =
    (this[offset].toInt() and 0xFF) or
        ((this[offset + 1].toInt() and 0xFF) shl 8)

private fun ByteArray.readLe32(offset: Int): Int =
    (this[offset].toInt() and 0xFF) or
        ((this[offset + 1].toInt() and 0xFF) shl 8) or
        ((this[offset + 2].toInt() and 0xFF) shl 16) or
        ((this[offset + 3].toInt() and 0xFF) shl 24)

private fun ByteArray.indexOfBytes(needle: ByteArray): Int {
    if (needle.isEmpty() || size < needle.size) return -1
    for (index in 0..(size - needle.size)) {
        var matched = true
        for (needleIndex in needle.indices) {
            if (this[index + needleIndex] != needle[needleIndex]) {
                matched = false
                break
            }
        }
        if (matched) return index
    }
    return -1
}

private fun ByteArray.lastIndexOfBytes(needle: ByteArray): Int {
    if (needle.isEmpty() || size < needle.size) return -1
    for (index in (size - needle.size) downTo 0) {
        var matched = true
        for (needleIndex in needle.indices) {
            if (this[index + needleIndex] != needle[needleIndex]) {
                matched = false
                break
            }
        }
        if (matched) return index
    }
    return -1
}

private fun Int.hex4(): String = toString(16).uppercase().padStart(4, '0')

private fun Int.hex8(): String = toString(16).uppercase().padStart(8, '0')

private fun IntArray.hexList(): String =
    joinToString(prefix = "[", postfix = "]") { "0x${it.hex8()}" }
