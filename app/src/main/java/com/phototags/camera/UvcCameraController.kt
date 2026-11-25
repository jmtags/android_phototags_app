package com.phototags.camera

import android.content.Context
import android.graphics.ImageFormat
import android.graphics.Rect
import android.graphics.SurfaceTexture
import android.graphics.YuvImage
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import android.os.Handler
import android.os.Looper
import android.view.TextureView
import com.phototags.AppDebugLog
import com.serenegiant.usb.IFrameCallback
import com.serenegiant.usb.USBMonitor
import com.serenegiant.usb.UVCCamera
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

class UvcCameraController(
    context: Context,
) : USBMonitor.OnDeviceConnectListener {
    data class PreviewSize(val width: Int, val height: Int)

    private val appContext = context.applicationContext
    private val usbManager = appContext.getSystemService(Context.USB_SERVICE) as UsbManager
    private val mainHandler = Handler(Looper.getMainLooper())
    private val cameraExecutor = Executors.newSingleThreadExecutor()
    private val monitor = USBMonitor(appContext, this)
    private val lock = Any()

    private var camera: UVCCamera? = null
    private var targetDevice: UsbDevice? = null
    private var previewView: TextureView? = null
    private var previewSize: PreviewSize? = null
    private var onReady: ((PreviewSize) -> Unit)? = null
    private var onError: ((String) -> Unit)? = null
    private var generation = 0L
    private var monitorRegistered = false
    private var capturePending = AtomicBoolean(false)

    fun start(
        view: TextureView,
        ready: (PreviewSize) -> Unit,
        error: (String) -> Unit,
    ) {
        AppDebugLog.log("UVC", "Controller start requested; texture available=${view.isAvailable}")
        val startGeneration: Long
        synchronized(lock) {
            generation += 1
            startGeneration = generation
            targetDevice = null
            previewView = view
            previewSize = null
            onReady = ready
            onError = error
        }
        closeCameraAsync()
        ensureMonitorRegistered()

        view.surfaceTextureListener = object : TextureView.SurfaceTextureListener {
            override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) {
                AppDebugLog.log("UVC", "Preview texture available: ${width}x${height}")
                requestFirstCamera(startGeneration)
            }

            override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) = Unit

            override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
                stop()
                return true
            }

            override fun onSurfaceTextureUpdated(surface: SurfaceTexture) = Unit
        }
        if (view.isAvailable) requestFirstCamera(startGeneration)
    }

    fun stop() {
        AppDebugLog.log("UVC", "Controller stop requested")
        synchronized(lock) {
            generation += 1
            targetDevice = null
            previewView?.surfaceTextureListener = null
            previewView = null
            previewSize = null
            onReady = null
            onError = null
            capturePending.set(false)
        }
        closeCameraAsync()
    }

    fun destroy() {
        AppDebugLog.log("UVC", "Controller destroy requested")
        val closing = synchronized(lock) {
            generation += 1
            targetDevice = null
            previewView?.surfaceTextureListener = null
            previewView = null
            previewSize = null
            onReady = null
            onError = null
            capturePending.set(false)
            camera.also { camera = null }
        }
        runCatching { closing?.destroy() }
        runCatching { monitor.destroy() }
        monitorRegistered = false
        cameraExecutor.shutdownNow()
    }

    fun captureJpeg(file: File, callback: (Result<File>) -> Unit) {
        AppDebugLog.log("UVC", "captureJpeg requested")
        val activeCamera: UVCCamera
        val activeSize: PreviewSize
        synchronized(lock) {
            activeCamera = camera ?: run {
                callback(Result.failure(IllegalStateException("USB webcam is not ready")))
                return
            }
            activeSize = previewSize ?: run {
                callback(Result.failure(IllegalStateException("USB webcam preview size is unavailable")))
                return
            }
            if (!capturePending.compareAndSet(false, true)) {
                callback(Result.failure(IllegalStateException("USB webcam capture is already in progress")))
                return
            }
        }

        val completed = AtomicBoolean(false)
        val timeout = Runnable {
            if (completed.compareAndSet(false, true)) {
                capturePending.set(false)
                cameraExecutor.execute { runCatching { activeCamera.setFrameCallback(null, 0) } }
                callbackOnMain(callback, Result.failure(IllegalStateException("USB webcam did not return a frame")))
            }
        }
        mainHandler.postDelayed(timeout, CAPTURE_TIMEOUT_MS)

        cameraExecutor.execute {
            runCatching {
                activeCamera.setFrameCallback(IFrameCallback { frame ->
                    if (!completed.compareAndSet(false, true)) return@IFrameCallback
                    val bytes = frame.copyBytes()
                    AppDebugLog.log("UVC", "Capture frame received: ${bytes.size} bytes")
                    mainHandler.removeCallbacks(timeout)
                    cameraExecutor.execute {
                        runCatching { activeCamera.setFrameCallback(null, 0) }
                        val result = runCatching {
                            val correctedBytes = convertCameraFrameToNv21(
                                bytes,
                                activeSize.width,
                                activeSize.height,
                            )
                            file.parentFile?.mkdirs()
                            FileOutputStream(file).use { output ->
                                val image = YuvImage(
                                    correctedBytes,
                                    ImageFormat.NV21,
                                    activeSize.width,
                                    activeSize.height,
                                    null,
                                )
                                check(image.compressToJpeg(Rect(0, 0, activeSize.width, activeSize.height), JPEG_QUALITY, output)) {
                                    "USB webcam JPEG compression failed"
                                }
                            }
                            file
                        }
                        capturePending.set(false)
                        result.onSuccess { AppDebugLog.log("UVC", "JPEG compression complete: ${it.length()} bytes") }
                            .onFailure { AppDebugLog.log("UVC ERROR", "JPEG compression failed", it) }
                        callbackOnMain(callback, result)
                    }
                }, UVCCamera.PIXEL_FORMAT_NV21)
            }.onFailure { error ->
                AppDebugLog.log("UVC ERROR", "Could not install frame callback", error)
                if (completed.compareAndSet(false, true)) {
                    mainHandler.removeCallbacks(timeout)
                    capturePending.set(false)
                    callbackOnMain(callback, Result.failure(error))
                }
            }
        }
    }

    fun describeAttachedCameras(): String {
        val devices = attachedCameras()
        if (devices.isEmpty()) {
            return "No UVC USB webcam found. Connect a UVC-compatible Logitech camera through USB OTG."
        }
        return buildString {
            append("Detected ${devices.size} UVC USB webcam(s):\n")
            devices.forEachIndexed { deviceIndex, device ->
                if (deviceIndex > 0) append('\n')
                append("Device: ${device.deviceName}\n")
                append("Vendor/Product: 0x${device.vendorId.toString(16).padStart(4, '0').uppercase()}")
                append(":0x${device.productId.toString(16).padStart(4, '0').uppercase()}\n")
                append("Manufacturer/Product: ${safeName { device.manufacturerName }} / ${safeName { device.productName }}\n")
                append("USB permission: ${usbManager.hasPermission(device)}\n")
                append("Interfaces: ${device.interfaceCount}\n")
                repeat(device.interfaceCount) { index ->
                    val usbInterface = device.getInterface(index)
                    append("  Interface[$index]: class=${usbInterface.interfaceClass}, ")
                    append("subclass=${usbInterface.interfaceSubclass}, protocol=${usbInterface.interfaceProtocol}, ")
                    append("endpoints=${usbInterface.endpointCount}\n")
                }
            }
        }.trimEnd()
    }

    fun hasAttachedCamera(): Boolean = attachedCameras().isNotEmpty()

    override fun onAttach(device: UsbDevice) {
        if (!isUvcDevice(device)) return
        AppDebugLog.log("UVC", "USB webcam attached: ${deviceId(device)}")
        val shouldRequest = synchronized(lock) {
            previewView?.isAvailable == true && targetDevice == null
        }
        if (shouldRequest) requestDevice(device)
    }

    override fun onConnect(device: UsbDevice, ctrlBlock: USBMonitor.UsbControlBlock, createNew: Boolean) {
        AppDebugLog.log("UVC", "USB permission connection opened: ${deviceId(device)}; createNew=$createNew")
        val connectionGeneration = synchronized(lock) {
            if (targetDevice?.deviceName != device.deviceName || previewView?.isAvailable != true) return
            generation
        }
        cameraExecutor.execute { openCamera(device, ctrlBlock, connectionGeneration) }
    }

    override fun onDisconnect(device: UsbDevice, ctrlBlock: USBMonitor.UsbControlBlock) {
        AppDebugLog.log("UVC", "USB webcam disconnected: ${deviceId(device)}")
        val disconnected = synchronized(lock) { targetDevice?.deviceName == device.deviceName }
        if (disconnected) {
            closeCameraAsync()
            reportError("USB webcam disconnected")
        }
    }

    override fun onDettach(device: UsbDevice) {
        AppDebugLog.log("UVC", "USB webcam detached: ${deviceId(device)}")
        val detached = synchronized(lock) { targetDevice?.deviceName == device.deviceName }
        if (detached) reportError("USB webcam disconnected")
    }

    override fun onCancel(device: UsbDevice) {
        AppDebugLog.log("UVC", "USB permission canceled: ${deviceId(device)}")
        val canceled = synchronized(lock) { targetDevice?.deviceName == device.deviceName }
        if (canceled) reportError("USB webcam permission was not granted")
    }

    private fun ensureMonitorRegistered() {
        if (monitorRegistered) return
        AppDebugLog.log("UVC", "Registering USB monitor")
        runCatching { monitor.register() }
            .onSuccess {
                monitorRegistered = true
                AppDebugLog.log("UVC", "USB monitor registered")
            }
            .onFailure {
                AppDebugLog.log("UVC ERROR", "USB monitor registration failed", it)
                reportError(it.message ?: "USB webcam monitor could not start")
            }
    }

    private fun requestFirstCamera(expectedGeneration: Long) {
        val active = synchronized(lock) { generation == expectedGeneration && previewView?.isAvailable == true }
        if (!active) return
        val device = usbManager.deviceList.values.firstOrNull(::isUvcDevice)
        if (device == null) {
            reportError("No UVC USB webcam found. Connect the Logitech webcam through USB OTG.")
            return
        }
        AppDebugLog.log("UVC", "Selected attached webcam: ${deviceId(device)}")
        requestDevice(device)
    }

    private fun requestDevice(device: UsbDevice) {
        synchronized(lock) {
            if (targetDevice?.deviceName == device.deviceName) return
            targetDevice = device
        }
        AppDebugLog.log("UVC", "Requesting USB permission: ${deviceId(device)}; alreadyGranted=${usbManager.hasPermission(device)}")
        if (monitor.requestPermission(device)) {
            synchronized(lock) { targetDevice = null }
            reportError("USB webcam permission could not be requested")
        }
    }

    private fun openCamera(
        device: UsbDevice,
        ctrlBlock: USBMonitor.UsbControlBlock,
        expectedGeneration: Long,
    ) {
        val texture = synchronized(lock) {
            if (generation != expectedGeneration || targetDevice?.deviceName != device.deviceName) return
            previewView?.surfaceTexture
        } ?: return

        AppDebugLog.log("UVC", "Creating native UVCCamera instance")
        val openedCamera = runCatching { UVCCamera() }.getOrElse { error ->
            AppDebugLog.log("UVC ERROR", "Native UVCCamera construction failed", error)
            reportError("USB webcam driver could not load: ${error.message ?: error.javaClass.simpleName}")
            return
        }
        AppDebugLog.log("UVC", "Native UVCCamera instance created")
        val result = runCatching {
            AppDebugLog.log("UVC", "Calling native camera.open")
            openedCamera.open(ctrlBlock)
            AppDebugLog.log("UVC", "Native camera.open completed")
            val selectedSize = configureBestPreview(openedCamera)
            AppDebugLog.log("UVC", "Preview configured: ${selectedSize.width}x${selectedSize.height}")
            texture.setDefaultBufferSize(selectedSize.width, selectedSize.height)
            AppDebugLog.log("UVC", "Calling setPreviewTexture")
            openedCamera.setPreviewTexture(texture)
            AppDebugLog.log("UVC", "Calling startPreview")
            openedCamera.startPreview()
            AppDebugLog.log("UVC", "startPreview completed")
            selectedSize
        }
        result.onSuccess { selectedSize ->
            val accepted = synchronized(lock) {
                if (generation != expectedGeneration || targetDevice?.deviceName != device.deviceName) {
                    false
                } else {
                    runCatching { camera?.destroy() }
                    camera = openedCamera
                    previewSize = selectedSize
                    true
                }
            }
            if (accepted) {
                AppDebugLog.log("UVC", "USB webcam accepted and ready")
                mainHandler.post {
                    synchronized(lock) { onReady }?.invoke(selectedSize)
                }
            } else {
                runCatching { openedCamera.destroy() }
            }
        }.onFailure { error ->
            AppDebugLog.log("UVC ERROR", "USB webcam preview startup failed", error)
            runCatching { openedCamera.destroy() }
            reportError(error.message ?: "USB webcam preview could not start")
        }
    }

    private fun configureBestPreview(camera: UVCCamera): PreviewSize {
        val mjpegSizes = runCatching { camera.supportedSizeList }
            .getOrDefault(emptyList())
            .filter { it.width > 0 && it.height > 0 }
            .sortedWith(compareByDescending<com.serenegiant.usb.Size> { preferredArea(it.width, it.height) }
                .thenByDescending { it.width * it.height })
        AppDebugLog.log(
            "UVC",
            "Advertised preview sizes: ${mjpegSizes.take(20).joinToString { "${it.width}x${it.height}" }}",
        )

        mjpegSizes.forEach { size ->
            if (runCatching { camera.setPreviewSize(size.width, size.height, UVCCamera.FRAME_FORMAT_MJPEG) }.isSuccess) {
                AppDebugLog.log("UVC", "Selected MJPEG preview: ${size.width}x${size.height}")
                return PreviewSize(size.width, size.height)
            }
        }

        val fallbackSizes = listOf(
            PreviewSize(1280, 720),
            PreviewSize(640, 480),
        )
        fallbackSizes.forEach { size ->
            for (format in intArrayOf(UVCCamera.FRAME_FORMAT_MJPEG, UVCCamera.FRAME_FORMAT_YUYV)) {
                if (runCatching { camera.setPreviewSize(size.width, size.height, format) }.isSuccess) return size
            }
        }
        throw IllegalStateException("The USB webcam does not provide a supported preview format")
    }

    private fun preferredArea(width: Int, height: Int): Int {
        val area = width * height
        return if (width <= MAX_PREVIEW_WIDTH && height <= MAX_PREVIEW_HEIGHT) area else -area
    }

    private fun closeCameraAsync() {
        cameraExecutor.execute {
            val closing = synchronized(lock) {
                val value = camera
                camera = null
                previewSize = null
                value
            }
            runCatching { closing?.destroy() }
        }
    }

    private fun reportError(message: String) {
        AppDebugLog.log("UVC ERROR", message)
        mainHandler.post {
            synchronized(lock) { onError }?.invoke(message)
        }
    }

    private fun <T> callbackOnMain(callback: (Result<T>) -> Unit, result: Result<T>) {
        mainHandler.post { callback(result) }
    }

    private fun isUvcDevice(device: UsbDevice): Boolean {
        if (device.deviceClass == UsbConstants.USB_CLASS_VIDEO) return true
        return (0 until device.interfaceCount).any {
            device.getInterface(it).interfaceClass == UsbConstants.USB_CLASS_VIDEO
        }
    }

    private fun attachedCameras(): List<UsbDevice> = usbManager.deviceList.values.filter(::isUvcDevice)

    private fun deviceId(device: UsbDevice): String =
        "${device.deviceName} 0x${device.vendorId.toString(16).padStart(4, '0')}:" +
            "0x${device.productId.toString(16).padStart(4, '0')}"

    private fun safeName(value: () -> String?): String = runCatching(value).getOrNull().orEmpty().ifBlank { "unknown" }

    private fun ByteBuffer.copyBytes(): ByteArray {
        val source = duplicate()
        source.rewind()
        return ByteArray(source.remaining()).also(source::get)
    }

    private fun convertCameraFrameToNv21(bytes: ByteArray, width: Int, height: Int): ByteArray {
        val expectedSize = width * height * 3 / 2
        require(bytes.size >= expectedSize) {
            "USB webcam returned ${bytes.size} bytes; expected at least $expectedSize"
        }
        val output = bytes.copyOf(expectedSize)
        val chromaStart = width * height
        var index = chromaStart
        while (index + 1 < output.size) {
            val u = output[index]
            output[index] = output[index + 1]
            output[index + 1] = u
            index += 2
        }
        return output
    }

    private companion object {
        const val MAX_PREVIEW_WIDTH = 1920
        const val MAX_PREVIEW_HEIGHT = 1080
        const val JPEG_QUALITY = 95
        const val CAPTURE_TIMEOUT_MS = 5_000L
    }
}
