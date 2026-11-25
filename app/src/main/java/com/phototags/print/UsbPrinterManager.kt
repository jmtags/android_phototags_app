package com.phototags.print

import android.annotation.SuppressLint
import android.app.Activity
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.BitmapFactory
import android.graphics.Bitmap
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbEndpoint
import android.hardware.usb.UsbInterface
import android.hardware.usb.UsbManager
import android.os.Build
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.io.PushbackInputStream
import java.nio.charset.StandardCharsets
import java.util.ArrayDeque
import java.util.concurrent.Executors

@SuppressLint("UnspecifiedRegisterReceiverFlag")
class UsbPrinterManager(
    private val activity: Activity,
    private val driver: PrinterDriver,
    private val listener: (String) -> Unit,
) {
    private val usbManager = activity.getSystemService(Context.USB_SERVICE) as UsbManager
    private val g80UsbPhotoPreferences = activity.getSharedPreferences("g80_usb_photo_models", Context.MODE_PRIVATE)

    fun thermalPhotoIdentity(): ThermalUsbPhotoIdentity? = findThermalDevice()?.let { device ->
        ThermalUsbPhotoIdentity(device.vendorId, device.productId,
            safeUsbString { device.manufacturerName }, safeUsbString { device.productName })
    }

    private fun usbPhotoOverride(identity: ThermalUsbPhotoIdentity): Boolean? =
        if (g80UsbPhotoPreferences.contains(identity.preferenceKey)) {
            g80UsbPhotoPreferences.getBoolean(identity.preferenceKey, false)
        } else null

    fun g80UsbPhotoEnabled(): Boolean = thermalPhotoIdentity()?.let {
        it.usesG80Photo(ThermalEscPosJob.ESC_POS_80MM_PRINT_WIDTH_DOTS, usbPhotoOverride(it))
    } ?: false

    fun setG80UsbPhotoEnabled(enabled: Boolean) {
        val identity = thermalPhotoIdentity() ?: return
        g80UsbPhotoPreferences.edit().putBoolean(identity.preferenceKey, enabled).apply()
    }

    fun createThermalPhotoImageJob(
        bitmap: Bitmap,
        width: Int,
        threshold: Double,
        g80Tone: G80PhotoTone,
    ): ByteArray {
        val identity = thermalPhotoIdentity()
        return if (identity != null && identity.usesG80Photo(width, usbPhotoOverride(identity))) {
            G80PhotoImageJob.create(bitmap, width, g80Tone)
        } else {
            ThermalEscPosJob.createImageJob(bitmap, width, threshold)
        }
    }

    private var activeConnection: UsbPrinterConnection? = null
    @Volatile
    private var printWhenConnected = false
    @Volatile
    private var imageJobWhenConnected: CanonBjRaster3TestJob.ImageJob? = null
    @Volatile
    private var epsonProbeWhenConnected = false
    @Volatile
    private var pendingEpsonProbeModel: EpsonPrinterModel? = null
    @Volatile
    private var pendingEpsonJob: EpsonPrintJob? = null
    @Volatile
    private var pendingThermalJob: ThermalPrintJob? = null
    @Volatile
    private var pendingCanonPtpProbe = false
    @Volatile
    private var pendingCanonViewfinderProbe = false
    @Volatile
    private var pendingCanonM50IntegrationProbe = false
    @Volatile
    private var pendingCanonM50LiveViewProbe = false
    private val imageQueueLock = Any()
    // USB control transfers can take seconds. Never run Canon opening/status reads
    // in the Activity or permission receiver, which both run on Android's UI thread.
    private val canonExecutor = Executors.newSingleThreadExecutor()
    private val imageJobQueue = ArrayDeque<CanonBjRaster3TestJob.ImageJob>()
    private val epsonJobQueue = ArrayDeque<QueuedEpsonPrintJob>()
    @Volatile
    private var imagePrintInProgress = false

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

            val device = if (Build.VERSION.SDK_INT >= 33) {
                intent.getParcelableExtra(UsbManager.EXTRA_DEVICE, UsbDevice::class.java)
            } else {
                @Suppress("DEPRECATION")
                intent.getParcelableExtra(UsbManager.EXTRA_DEVICE)
            }

            if (device == null) {
                listener("USB permission result did not include a device.")
                failImagePrintQueue()
                return
            }

            if (intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false)) {
                try {
                listener("USB permission granted for ${device.deviceName}.")
                val pendingModel = pendingEpsonJob?.model ?: pendingEpsonProbeModel
                if ((epsonProbeWhenConnected || pendingEpsonJob != null) &&
                    pendingModel != null &&
                    supportsEpsonModel(device, pendingModel)
                ) {
                    epsonProbeWhenConnected = false
                    pendingEpsonProbeModel = null
                    openEpsonProbe(device, pendingModel)
                } else if (pendingThermalJob != null && supportsThermalDevice(device)) {
                    openThermalPrinter(device)
                } else if (pendingCanonM50IntegrationProbe && supportsPtpCameraDevice(device)) {
                    pendingCanonM50IntegrationProbe = false
                    openCanonEosM50IntegrationProbe(device)
                } else if (pendingCanonM50LiveViewProbe && supportsPtpCameraDevice(device)) {
                    pendingCanonM50LiveViewProbe = false
                    openCanonEosM50SetupVariantProbe(device)
                } else if (pendingCanonViewfinderProbe && supportsPtpCameraDevice(device)) {
                    pendingCanonViewfinderProbe = false
                    openCanonViewfinderFrameProbe(device)
                } else if (pendingCanonPtpProbe && supportsPtpCameraDevice(device)) {
                    pendingCanonPtpProbe = false
                    openCanonPtpProbe(device)
                } else {
                    openPrinter(device)
                }
                } catch (error: Exception) {
                    failImagePrintQueue()
                    listener("USB printer open failed: ${error.message}")
                }
            } else {
                printWhenConnected = false
                epsonProbeWhenConnected = false
                pendingEpsonProbeModel = null
                pendingEpsonJob?.observer?.complete(PrintSendResult.FAILED)
                pendingThermalJob?.observer?.complete(PrintSendResult.FAILED)
                pendingEpsonJob = null
                pendingThermalJob = null
                pendingCanonPtpProbe = false
                pendingCanonViewfinderProbe = false
                pendingCanonM50IntegrationProbe = false
                pendingCanonM50LiveViewProbe = false
                failImagePrintQueue()
                listener("USB permission denied for ${device.deviceName}.")
            }
        }
    }

    init {
        val filter = IntentFilter(ACTION_USB_PERMISSION)
        if (Build.VERSION.SDK_INT >= 33) {
            activity.registerReceiver(permissionReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("DEPRECATION")
            activity.registerReceiver(permissionReceiver, filter)
        }
    }

    fun describeAttachedDevices() {
        val devices = usbManager.deviceList.values.toList()
        if (devices.isEmpty()) {
            listener("No USB devices detected.")
            return
        }

        listener("Detected ${devices.size} USB device(s):")
        devices.forEach { device ->
            listener("")
            listener(describeDevice(device))
            listener("Supported by ${driver.displayName} probe: ${driver.supports(device)}")
        }
    }

    fun probeCanonDslrCamera() {
        val devices = usbManager.deviceList.values.toList()
        listener("=== Canon EOS / PTP USB probe ===")
        if (devices.isEmpty()) {
            listener("No USB devices detected. Connect the camera with USB OTG and turn it on.")
            return
        }

        val candidates = devices.filter { device ->
            isLikelyCanonCamera(device) ||
                hasInterfaceClass(device, UsbConstants.USB_CLASS_STILL_IMAGE) ||
                hasInterfaceClass(device, UsbConstants.USB_CLASS_VIDEO)
        }
        listener("Detected ${devices.size} USB device(s); likely camera/PTP device(s): ${candidates.size}.")
        devices.forEachIndexed { index, device ->
            listener("")
            listener("USB device ${index + 1}/${devices.size}")
            listener(describeDevice(device))
            listener("Permission granted: ${usbManager.hasPermission(device)}")
            listener("Probe result: ${cameraProbeSummary(device)}")
        }
        if (candidates.isEmpty()) {
            listener("No Canon/PTP/UVC camera signature found. If an EOS camera is connected, try PC connection mode, turn Wi-Fi/Bluetooth off, or reconnect USB OTG.")
        } else {
            listener("Camera probe complete. This only inspects USB descriptors; no capture command was sent.")
        }
    }

    fun requestAndOpenCanonPtpSessionProbe() {
        val device = findPtpCameraDevice()
        listener("=== Canon EOS / PTP session probe ===")
        if (device == null) {
            listener("No Canon/PTP camera found.")
            probeCanonDslrCamera()
            return
        }
        listener(describeDevice(device))
        pendingCanonPtpProbe = true
        pendingCanonViewfinderProbe = false
        pendingCanonM50IntegrationProbe = false
        pendingCanonM50LiveViewProbe = false
        printWhenConnected = false
        imageJobWhenConnected = null
        epsonProbeWhenConnected = false
        pendingEpsonProbeModel = null
        pendingEpsonJob = null
        pendingThermalJob = null
        if (usbManager.hasPermission(device)) {
            pendingCanonPtpProbe = false
            openCanonPtpProbe(device)
        } else {
            listener("Requesting USB permission for Canon/PTP camera.")
            usbManager.requestPermission(device, permissionIntent)
        }
    }

    fun requestCanonViewfinderFrameProbe() {
        val device = findPtpCameraDevice()
        listener("=== Canon EOS / PTP viewfinder frame probe ===")
        if (device == null) {
            listener("No Canon/PTP camera found.")
            probeCanonDslrCamera()
            return
        }
        listener("This probe asks the camera for one EOS viewfinder frame. It does not take a photo.")
        listener("If the camera returns no image, enable Live View shooting in the camera menu and press SET/DISP so Live View is active, then retry.")
        listener(describeDevice(device))
        pendingCanonViewfinderProbe = true
        pendingCanonPtpProbe = false
        pendingCanonM50IntegrationProbe = false
        pendingCanonM50LiveViewProbe = false
        printWhenConnected = false
        imageJobWhenConnected = null
        epsonProbeWhenConnected = false
        pendingEpsonProbeModel = null
        pendingEpsonJob = null
        pendingThermalJob = null
        if (usbManager.hasPermission(device)) {
            pendingCanonViewfinderProbe = false
            openCanonViewfinderFrameProbe(device)
        } else {
            listener("Requesting USB permission for Canon/PTP camera.")
            usbManager.requestPermission(device, permissionIntent)
        }
    }

    fun requestCanonEosM50IntegrationProbe() {
        val device = findPtpCameraDevice()
        listener("=== Canon EOS M50 safe capability probe ===")
        if (device == null) {
            listener("No Canon/PTP camera found.")
            listener("EOS M50 checklist: use a data-capable USB cable, set the camera to photo mode, disable Wi-Fi/Bluetooth/NFC, and choose PC/USB connection if the camera asks.")
            probeCanonDslrCamera()
            return
        }
        listener("This M50 probe is safe: it reads USB/PTP descriptors and capabilities only. No live-view, remote-control, or capture command is sent.")
        listener("Use Canon EOS M50 Live-View Probe to test preview frame capture.")
        listener("EOS M50 checklist: use photo mode, keep the camera awake, disable Wi-Fi/Bluetooth/NFC, and connect by USB OTG.")
        listener(describeDevice(device))
        pendingCanonM50IntegrationProbe = true
        pendingCanonM50LiveViewProbe = false
        pendingCanonPtpProbe = false
        pendingCanonViewfinderProbe = false
        printWhenConnected = false
        imageJobWhenConnected = null
        epsonProbeWhenConnected = false
        pendingEpsonProbeModel = null
        pendingEpsonJob = null
        pendingThermalJob = null
        if (usbManager.hasPermission(device)) {
            pendingCanonM50IntegrationProbe = false
            openCanonEosM50IntegrationProbe(device)
        } else {
            listener("Requesting USB permission for Canon EOS M50/PTP camera.")
            usbManager.requestPermission(device, permissionIntent)
        }
    }

    fun requestCanonEosM50LiveViewProbe() {
        val device = findPtpCameraDevice()
        listener("=== Canon EOS M50 live-view probe ===")
        listener("This probe sends the same remote/live-view setup needed for app preview, then tries to read one JPEG frame.")
        listener("If the camera shows Err 70, power-cycle the camera before trying again.")
        if (device == null) {
            listener("No Canon/PTP camera found.")
            listener("EOS M50 checklist: use photo mode, keep the camera awake, disable Wi-Fi/Bluetooth/NFC, and connect by USB OTG.")
            probeCanonDslrCamera()
            return
        }
        if (device.vendorId != CANON_VENDOR_ID || device.productId != 0x32D2) {
            listener("M50 live-view probe stopped: connected camera USB ID is not Canon 04A9:32D2.")
            return
        }
        listener(describeDevice(device))
        pendingCanonM50IntegrationProbe = false
        pendingCanonM50LiveViewProbe = true
        pendingCanonPtpProbe = false
        pendingCanonViewfinderProbe = false
        printWhenConnected = false
        imageJobWhenConnected = null
        epsonProbeWhenConnected = false
        pendingEpsonProbeModel = null
        pendingEpsonJob = null
        pendingThermalJob = null
        if (usbManager.hasPermission(device)) {
            pendingCanonM50LiveViewProbe = false
            openCanonEosM50SetupVariantProbe(device)
        } else {
            listener("Requesting USB permission for Canon EOS M50 live-view probe.")
            usbManager.requestPermission(device, permissionIntent)
        }
    }

    fun connectToFirstSupportedPrinter() {
        val device = usbManager.deviceList.values.firstOrNull(driver::supports)
        if (device == null) {
            listener("No supported Canon USB device found.")
            return
        }

        if (usbManager.hasPermission(device)) {
            openPrinter(device)
        } else {
            listener("Requesting USB permission for ${device.deviceName}.")
            usbManager.requestPermission(device, permissionIntent)
        }
    }

    fun connectAndPrintDirectTest() {
        if (imagePrintInProgress) {
            listener("Direct test unavailable while image jobs are printing.")
            return
        }
        val device = usbManager.deviceList.values.firstOrNull(driver::supports)
        if (device == null) {
            listener("No supported Canon G1010 USB device found.")
            return
        }

        imageJobWhenConnected = null
        printWhenConnected = true
        if (usbManager.hasPermission(device)) {
            openPrinter(device)
        } else {
            listener("Requesting USB permission for the Canon G1010.")
            usbManager.requestPermission(device, permissionIntent)
        }
    }

    fun connectAndPrintImage(sourceJob: CanonBjRaster3TestJob.ImageJob, observer: PrintJobObserver? = null) {
        val imageJob = sourceJob.copy(observer = observer)
        val validation = CanonBjRaster3TestJob.validateImageJob(imageJob)
        if (!validation.valid) {
            listener("Image print cancelled: ${validation.detail}.")
            observer?.complete(PrintSendResult.FAILED)
            return
        }

        val device = usbManager.deviceList.values.firstOrNull(driver::supports)
        if (device == null) {
            listener("No supported Canon G1010 USB device found.")
            observer?.complete(PrintSendResult.FAILED)
            return
        }

        printWhenConnected = false
        listener("Image job ready: ${validation.detail}.")
        listener("Job size: ${imageJob.bytes.size} byte(s).")
        val queuePosition = synchronized(imageQueueLock) {
            if (imagePrintInProgress) {
                imageJobQueue.addLast(imageJob)
                imageJobQueue.size
            } else {
                imagePrintInProgress = true
                imageJobWhenConnected = imageJob
                0
            }
        }
        if (queuePosition > 0) {
            listener("Image job queued at position ${queuePosition + 1}.")
            return
        }
        if (usbManager.hasPermission(device)) {
            openPrinter(device)
        } else {
            listener("Requesting USB permission for the Canon G1010.")
            usbManager.requestPermission(device, permissionIntent)
        }
    }

    fun probeEpsonL18050() {
        probeEpsonModel(EpsonPrinterModel.L18050)
    }

    fun probeEpsonL3210() {
        probeEpsonModel(EpsonPrinterModel.L3210)
    }

    fun probeEpsonL121() {
        probeEpsonModel(EpsonPrinterModel.L121)
    }

    private fun probeEpsonModel(model: EpsonPrinterModel) {
        if (imagePrintInProgress) {
            listener("Epson probe unavailable while image jobs are printing.")
            return
        }

        val device = findEpsonDevice(model)
        if (device == null) {
            listener("No ${model.displayName} USB device found.")
            listener("Expected: ${model.expectedLogText}")
            describeAttachedDevices()
            return
        }

        listener("")
        listener("=== ${model.displayName} USB probe ===")
        listener(describeDevice(device))
        val printerPath = findPrinterClassBulkPath(device) ?: findBulkPrinterPath(device)
        if (printerPath == null) {
            listener("Epson probe failed: no bulk OUT endpoint found.")
            return
        }
        listener("Selected interface for safe probe: id=${printerPath.first.id}, class=${printerPath.first.interfaceClass}, subclass=${printerPath.first.interfaceSubclass}, protocol=${printerPath.first.interfaceProtocol}")
        listener("Selected bulk OUT endpoint: address=${printerPath.second.address}, maxPacket=${printerPath.second.maxPacketSize}")
        listener("Selected bulk IN endpoint: ${printerPath.third?.let { "address=${it.address}, maxPacket=${it.maxPacketSize}" } ?: "none"}")

        printWhenConnected = false
        imageJobWhenConnected = null
        pendingEpsonJob = null
        pendingEpsonProbeModel = model
        epsonProbeWhenConnected = true
        if (usbManager.hasPermission(device)) {
            epsonProbeWhenConnected = false
            pendingEpsonProbeModel = null
            openEpsonProbe(device, model)
        } else {
            listener("Requesting USB permission for ${model.displayName}.")
            usbManager.requestPermission(device, permissionIntent)
        }
    }

    fun connectAndPrintEpsonTextTest() {
        connectAndPrintEpsonL18050TextTest()
    }

    fun connectAndPrintEpsonL18050TextTest() {
        connectAndRunEpsonJob(EpsonPrinterModel.L18050, EpsonPrintJob("text test", EpsonEscp2TestJob.createTextTest()))
    }

    fun connectAndPrintEpsonL3210TextTest() {
        connectAndRunEpsonJob(EpsonPrinterModel.L3210, EpsonPrintJob("text test", EpsonEscp2TestJob.createTextTest()))
    }

    fun connectAndPrintEpsonL121TextTest() {
        connectAndRunEpsonJob(EpsonPrinterModel.L121, EpsonPrintJob("text test", EpsonEscp2TestJob.createTextTest()))
    }

    fun connectAndPrintEpsonPictureTest() {
        connectAndPrintEpsonL18050PictureTest()
    }

    fun connectAndPrintEpsonL18050PictureTest() {
        connectAndRunEpsonJob(
            EpsonPrinterModel.L18050,
            EpsonPrintJob(
                displayName = "picture test",
                bytes = EpsonEscp2TestJob.createPictureTest(),
                detail = "Epson ESC/P-R JPEG image",
                tolerateWriteTimeouts = true,
            )
        )
    }

    fun connectAndPrintEpsonL18050BorderlessEdgeTest(borderless: Boolean) {
        connectAndRunEpsonJob(
            EpsonPrinterModel.L18050,
            EpsonPrintJob(
                displayName = "borderless edge test",
                bytes = EpsonEscp2TestJob.createL18050JpegBorderlessEdgeTest(borderless = borderless),
                detail = "4R ${if (borderless) "borderless" else "non-borderless"} Epson L18050 ESC/P-R JPEG edge coverage test",
                protocolLabel = "ESC/P-R JPEG direct USB image",
                tolerateWriteTimeouts = true,
            )
        )
    }

    fun connectAndPrintEpsonL3210PictureTest() {
        connectAndRunEpsonJob(
            EpsonPrinterModel.L3210,
            EpsonPrintJob(
                displayName = "picture test",
                bytes = EpsonEscp2TestJob.createL3210JpegPictureTest(),
                detail = "Epson L3210 standard ESC/P-R RGB picture test",
                tolerateWriteTimeouts = true,
                protocolLabel = "Standard ESC/P-R RGB direct USB image",
            )
        )
    }

    fun connectAndPrintEpsonL121PictureTest(
        mode: CanonBjRaster3TestJob.ImageMode,
        paperSize: CanonBjRaster3TestJob.PaperSize,
        mediaType: CanonBjRaster3TestJob.MediaType,
        photoPrintSpeed: CanonBjRaster3TestJob.PhotoPrintSpeed,
        colorBrightness: Int,
        colorVibrance: Int,
        colorContrast: Int,
    ) {
        connectAndRunEpsonJob(
            EpsonPrinterModel.L121,
            EpsonPrintJob(
                displayName = "picture test",
                bytes = EpsonEscp2TestJob.createEscp2BitImagePictureTest(
                    mode = mode,
                    paperSize = paperSize,
                    mediaType = mediaType,
                    photoPrintSpeed = photoPrintSpeed,
                    colorBrightness = colorBrightness,
                    colorVibrance = colorVibrance,
                    colorContrast = colorContrast,
                ),
                detail = "${paperSize.displayName}, ${mediaType.displayName}, ${mode.displayName}, " +
                    "${photoPrintSpeed.displayName}; brightness $colorBrightness, vibrance $colorVibrance, " +
                    "contrast $colorContrast; Epson L120 four-level banded raster image",
                protocolLabel = "ESC/P2 model-80 direct USB banded CMYK raster",
                tolerateWriteTimeouts = true,
                useEpsonRecovery = false,
            )
        )
    }

    fun connectAndPrintEpsonImageJob(job: ByteArray, detail: String) {
        connectAndPrintEpsonL18050ImageJob(job, detail)
    }

    fun connectAndPrintEpsonL18050ImageJob(job: ByteArray, detail: String, observer: PrintJobObserver? = null) {
        connectAndRunEpsonImageJob(EpsonPrinterModel.L18050, job, detail, observer)
    }

    fun connectAndPrintEpsonL3210ImageJob(job: ByteArray, detail: String, observer: PrintJobObserver? = null) {
        connectAndRunEpsonImageJob(EpsonPrinterModel.L3210, job, detail, observer)
    }

    fun connectAndPrintEpsonL121ImageJob(job: ByteArray, detail: String, observer: PrintJobObserver? = null) {
        connectAndRunEpsonImageJob(EpsonPrinterModel.L121, job, detail, observer)
    }

    private fun connectAndRunEpsonImageJob(model: EpsonPrinterModel, job: ByteArray, detail: String, observer: PrintJobObserver?) {
        connectAndRunEpsonJob(
            model,
            EpsonPrintJob(
                observer = observer,
                displayName = "photo image test",
                bytes = job,
                detail = detail,
                tolerateWriteTimeouts = true,
                protocolLabel = when (model) {
                    EpsonPrinterModel.L121 -> "ESC/P2 model-80 direct USB banded CMYK raster"
                    EpsonPrinterModel.L3210 -> "Standard ESC/P-R RGB direct USB image"
                    else -> "ESC/P-R direct USB raster"
                },
                useEpsonRecovery = model != EpsonPrinterModel.L121,
            )
        )
    }

    private fun connectAndRunEpsonJob(model: EpsonPrinterModel, testJob: EpsonPrintJob) {
        val preparedJob = testJob.copy(model = model)
        val queuePosition = synchronized(imageQueueLock) {
            if (imagePrintInProgress) {
                epsonJobQueue.addLast(QueuedEpsonPrintJob(model, preparedJob))
                imageJobQueue.size + epsonJobQueue.size
            } else {
                imagePrintInProgress = true
                0
            }
        }
        if (queuePosition > 0) {
            listener("Epson ${testJob.displayName} queued at position ${queuePosition + 1}.")
            return
        }
        startEpsonJobNow(model, preparedJob)
    }

    private fun startEpsonJobNow(model: EpsonPrinterModel, testJob: EpsonPrintJob) {
        val device = findEpsonDevice(model)
        if (device == null) {
            listener("No ${model.displayName} USB device found.")
            listener("Expected: ${model.expectedLogText}")
            describeAttachedDevices()
            testJob.observer?.complete(PrintSendResult.FAILED)
            completeImagePrintAndStartNext()
            return
        }

        listener("")
        listener("=== ${model.displayName} ${testJob.displayName} ===")
        listener(describeDevice(device))
        printWhenConnected = false
        imageJobWhenConnected = null
        epsonProbeWhenConnected = false
        pendingEpsonProbeModel = null
        pendingEpsonJob = testJob
        if (usbManager.hasPermission(device)) {
            openEpsonProbe(device, model)
        } else {
            listener("Requesting USB permission for ${model.displayName}.")
            activity.runOnUiThread {
                usbManager.requestPermission(device, permissionIntent)
            }
        }
    }

    fun probeDeliEs423() {
        val device = findThermalDevice()
        if (device == null) {
            listener("No Deli ES423 / ESC/POS USB thermal printer found.")
            listener("Expected: USB printer-class bulk OUT device, preferably with name containing Deli, ES423, POS, or thermal.")
            describeAttachedDevices()
            return
        }

        listener("")
        listener("=== Deli ES423 USB probe ===")
        listener(describeDevice(device))
        val printerPath = findPrinterClassBulkPath(device) ?: findBulkPrinterPath(device)
        if (printerPath == null) {
            listener("Deli ES423 probe failed: no bulk OUT endpoint found.")
            return
        }
        listener("Selected interface for thermal print: id=${printerPath.first.id}, class=${printerPath.first.interfaceClass}, subclass=${printerPath.first.interfaceSubclass}, protocol=${printerPath.first.interfaceProtocol}")
        listener("Selected bulk OUT endpoint: address=${printerPath.second.address}, maxPacket=${printerPath.second.maxPacketSize}")
        listener("Selected bulk IN endpoint: ${printerPath.third?.let { "address=${it.address}, maxPacket=${it.maxPacketSize}" } ?: "none"}")
    }

    fun connectAndPrintDeliEs423ImageJob(job: ByteArray, detail: String, observer: PrintJobObserver? = null) {
        if (imagePrintInProgress) {
            listener("Deli ES423 print unavailable while image jobs are printing.")
            observer?.complete(PrintSendResult.FAILED)
            return
        }
        val device = findThermalDevice()
        if (device == null) {
            listener("No Deli ES423 / ESC/POS USB thermal printer found.")
            describeAttachedDevices()
            observer?.complete(PrintSendResult.FAILED)
            return
        }

        listener("")
        listener("=== Deli ES423 thermal image print ===")
        listener(describeDevice(device))
        printWhenConnected = false
        imageJobWhenConnected = null
        epsonProbeWhenConnected = false
        pendingEpsonProbeModel = null
        pendingEpsonJob = null
        pendingThermalJob = ThermalPrintJob(bytes = job, detail = detail, observer = observer)
        imagePrintInProgress = true
        if (usbManager.hasPermission(device)) {
            openThermalPrinter(device)
        } else {
            listener("Requesting USB permission for Deli ES423.")
            usbManager.requestPermission(device, permissionIntent)
        }
    }

    fun connectAndPrintDeliEs423TextTest() {
        connectAndPrintDeliEs423ImageJob(
            ThermalEscPosJob.createTextTest(),
            "48mm ESC/POS text and black-bar diagnostic test",
        )
    }

    fun connectAndPrintDeliEs423PictureTest() {
        connectAndPrintDeliEs423ImageJob(
            ThermalEscPosJob.createPictureTest(),
            "48mm ESC/POS generated picture diagnostic test",
        )
    }

    fun close() {
        failImagePrintQueue()
        canonExecutor.shutdownNow()
        pendingThermalJob = null
        activeConnection?.close()
        activeConnection = null
        runCatching { activity.unregisterReceiver(permissionReceiver) }
    }

    fun readActivePrinterStatus() {
        val status = readPrinterPortStatus(activeConnection)
        if (status == null) {
            listener("USB Printer Class port status: unavailable")
        } else {
            listener("USB Printer Class port status: $status")
        }
    }

    fun readPrinterResponse() {
        val response = drainBulkIn(activeConnection, attempts = 12, timeoutMs = USB_BULK_READ_TIMEOUT_MS)
        if (response.isEmpty()) {
            listener("Bulk IN response: none")
            return
        }

        listener("Bulk IN response bytes: ${response.size}")
        listener("Bulk IN hex: ${response.take(MAX_RESPONSE_LOG_BYTES).toByteArray().toHexPreview()}")
        listener("Bulk IN ASCII preview: ${response.take(MAX_RESPONSE_LOG_BYTES).toByteArray().toAsciiPreview()}")
        logXmlResponse(response)
    }

    fun softResetPrinter() {
        val printerConnection = activeConnection
        if (printerConnection == null) {
            listener("Open the printer with Probe Canon G1010 before soft reset.")
            return
        }

        val result = printerConnection.connection.controlTransfer(
            USB_PRINTER_SOFT_RESET_REQUEST_TYPE,
            USB_PRINTER_SOFT_RESET,
            0,
            printerConnection.usbInterface.id,
            null,
            0,
            USB_CONTROL_TIMEOUT_MS,
        )
        listener("USB Printer Class soft reset result: $result")
        readActivePrinterStatus()
    }

    fun sendRaw(inputStream: InputStream) {
        val printerConnection = activeConnection
        if (printerConnection == null) {
            listener("Open the printer with Probe Canon G1010 before sending a raw file.")
            return
        }

        val inspectedInput = PushbackInputStream(inputStream, RAW_HEADER_BYTES)
        val header = ByteArray(RAW_HEADER_BYTES)
        val headerBytesRead = inspectedInput.read(header)
        if (headerBytesRead > 0) {
            inspectedInput.unread(header, 0, headerBytesRead)
        }

        val actualHeader = if (headerBytesRead > 0) header.copyOf(headerBytesRead) else ByteArray(0)
        listener("First bytes: ${actualHeader.toHexPreview()}")
        listener("ASCII preview: ${actualHeader.toAsciiPreview()}")

        val unsupportedReason = detectUnsupportedNormalFile(actualHeader)
        if (unsupportedReason != null) {
            listener("Raw send aborted: $unsupportedReason")
            listener("Use a captured Canon BJRaster3 .prn/.bin spool file, not JPG/PNG/PDF.")
            return
        }

        listener("Starting raw send. Only use a valid Canon BJRaster3 job file.")

        val buffer = ByteArray(RAW_CHUNK_SIZE)
        var totalBytes = 0L
        while (true) {
            val bytesRead = inspectedInput.read(buffer)
            if (bytesRead < 0) break
            if (bytesRead == 0) continue

            var offset = 0
            while (offset < bytesRead) {
                val bytesToWrite = minOf(bytesRead - offset, printerConnection.outEndpoint.maxPacketSize * 16)
                val written = printerConnection.connection.bulkTransfer(
                    printerConnection.outEndpoint,
                    buffer,
                    offset,
                    bytesToWrite,
                    USB_BULK_TIMEOUT_MS,
                )

                if (written <= 0) {
                    listener("Raw send stopped after $totalBytes byte(s); bulkTransfer returned $written.")
                    readActivePrinterStatus()
                    readPrinterResponse()
                    return
                }

                offset += written
                totalBytes += written
            }
        }

        listener("Raw send complete: $totalBytes byte(s).")
        readActivePrinterStatus()
        readPrinterResponse()
    }

    fun printTestPattern() {
        if (activeConnection == null) {
            listener("Connect the Canon G1010 before printing.")
            return
        }

        val job = CanonBjRaster3TestJob.create()
        val validation = CanonBjRaster3TestJob.validate(job)
        if (!validation.valid) {
            listener("Print cancelled because the generated BJRaster3 job failed validation.")
            return
        }

        printGeneratedJob(
            title = "Direct USB test print",
            detail = validation.detail,
            job = job,
        )
    }

    private fun printImageJob(imageJob: CanonBjRaster3TestJob.ImageJob): Boolean {
        val validation = CanonBjRaster3TestJob.validateImageJob(imageJob)
        if (!validation.valid) {
            listener("Image print cancelled: ${validation.detail}.")
            imageJob.observer?.complete(PrintSendResult.FAILED)
            return false
        }

        imageJob.observer?.started()
        val sent = printGeneratedJob(
            title = "Direct USB image print",
            detail = validation.detail,
            job = imageJob.bytes,
        )
        imageJob.observer?.complete(if (sent) PrintSendResult.SENT else PrintSendResult.UNKNOWN)
        return sent
    }

    private fun printGeneratedJob(title: String, detail: String, job: ByteArray): Boolean {
        if (activeConnection == null) {
            listener("Canon print failed: Connect the Canon G1010 before printing.")
            return false
        }

        listener("")
        listener(title)
        listener("Profile: $detail")
        listener("Job size: ${job.size} byte(s)")

        val resetResult = softResetActivePrinter()
        listener("USB printer reset: ${resetResult ?: "unavailable"}")
        Thread.sleep(SUITE_RESET_DELAY_MS)
        drainBulkIn(activeConnection, attempts = 12, timeoutMs = 100)

        listener("Sending one complete Canon G1000/G1010 job over USB OTG.")
        // Photo jobs can pause while the printer consumes raster data. Give the
        // Canon time to accept each chunk without resending an ambiguous timeout.
        if (!sendBytes(job, writeTimeoutMs = CANON_PHOTO_WRITE_TIMEOUT_MS)) return false
        Thread.sleep(SUITE_RASTER_DELAY_MS)
        drainAndLogPrinterResponse(label = "Printer response", attempts = 12, timeoutMs = USB_BULK_READ_TIMEOUT_MS)
        readActivePrinterStatus()
        listener("Print job complete.")
        return true
    }

    fun runOneShotTestSuite() {
        val printerConnection = activeConnection
        if (printerConnection == null) {
            listener("Open the printer with Probe Canon G1010 before running the test suite.")
            return
        }

        listener("")
        listener("=== One-shot Canon G1010 test suite ===")
        listener("This runs multiple command shapes with reset/drain between each test.")
        listener("If a page starts printing, let it finish; the suite may continue sending the next variant.")
        listener("")

        val results = mutableListOf<String>()
        CanonBjRaster3TestJob.suiteVariants.forEachIndexed { index, variant ->
            listener("--- Test ${variant.id}/${CanonBjRaster3TestJob.suiteVariants.size}: ${variant.title} ---")
            listener(variant.description)

            val resetResult = softResetActivePrinter()
            listener("Reset result: ${resetResult ?: "unavailable"}")
            Thread.sleep(SUITE_RESET_DELAY_MS)
            drainBulkIn(activeConnection, attempts = 12, timeoutMs = 100)

            if (variant.sendAsSingleStream) {
                val job = runCatching { CanonBjRaster3TestJob.createJob(variant) }.getOrElse { error ->
                    results += "${variant.id}: job generation failed"
                    listener("Result ${variant.id}: job generation failed: ${error.message ?: error.javaClass.simpleName}")
                    return@forEachIndexed
                }

                listener("Continuous job bytes: ${job.size}")
                val summary = sendSuitePhase("ContinuousJob", job, settleMs = SUITE_CONTINUOUS_DELAY_MS)
                val portStatus = readPrinterPortStatus(activeConnection) ?: "unavailable"
                val resultLine = buildString {
                    append("${variant.id}: ")
                    append("status=${summary.lastStatus ?: "unknown"}")
                    append(", job=${summary.lastJobProgress ?: "none"}")
                    append(", sheet=${summary.lastSheetStatus ?: "none"}")
                    append(", impression=${summary.lastImpressionNum ?: "none"}")
                    append(", responses=${summary.responses.joinToString("|").ifEmpty { "none" }}")
                    append(", port=$portStatus")
                }
                results += resultLine
                listener("Result $resultLine")
                listener("")
                if (index < CanonBjRaster3TestJob.suiteVariants.lastIndex) {
                    Thread.sleep(SUITE_BETWEEN_TESTS_DELAY_MS)
                }
                return@forEachIndexed
            }

            val startSummary = sendSuitePhase("StartJob", CanonBjRaster3TestJob.createStartJob())
            if (!startSummary.sent) {
                results += "${variant.id}: send failed at StartJob"
                listener("Result ${variant.id}: send failed at StartJob")
                return@forEachIndexed
            }

            val modeSummary = if (variant.sendModeShift) {
                sendSuitePhase("ModeShift", CanonBjRaster3TestJob.createModeShift())
            } else {
                listener("ModeShift: skipped")
                PrinterResponseSummary()
            }

            val rasterPayload = runCatching {
                CanonBjRaster3TestJob.createRasterPayload(variant.raster)
            }.getOrElse { error ->
                results += "${variant.id}: raster generation failed"
                listener("Result ${variant.id}: raster generation failed: ${error.message ?: error.javaClass.simpleName}")
                return@forEachIndexed
            }

            listener("Raster bytes: ${rasterPayload.size}")
            val rasterSummary = sendSuitePhase("Raster", rasterPayload, settleMs = SUITE_RASTER_DELAY_MS)
            val endSummary = sendSuitePhase("EndJob", CanonBjRaster3TestJob.createEndJob())
            val portStatus = readPrinterPortStatus(activeConnection) ?: "unavailable"

            val combined = startSummary + modeSummary + rasterSummary + endSummary
            val resultLine = buildString {
                append("${variant.id}: ")
                append("status=${combined.lastStatus ?: "unknown"}")
                append(", job=${combined.lastJobProgress ?: "none"}")
                append(", sheet=${combined.lastSheetStatus ?: "none"}")
                append(", impression=${combined.lastImpressionNum ?: "none"}")
                append(", responses=${combined.responses.joinToString("|").ifEmpty { "none" }}")
                append(", port=$portStatus")
            }
            results += resultLine
            listener("Result $resultLine")
            listener("")

            if (index < CanonBjRaster3TestJob.suiteVariants.lastIndex) {
                Thread.sleep(SUITE_BETWEEN_TESTS_DELAY_MS)
            }
        }

        listener("=== One-shot suite summary ===")
        results.forEach(listener)
        listener("Done. Please send only this summary if none of the tests printed.")
        readActivePrinterStatus()
    }

    private fun sendBytes(
        bytes: ByteArray,
        tolerateWriteTimeouts: Boolean = false,
        requestedChunkBytes: Int? = null,
        writeTimeoutMs: Int = USB_BULK_TIMEOUT_MS,
        expectedConnection: UsbPrinterConnection? = null,
    ): Boolean {
        val printerConnection = activeConnection
        if (expectedConnection != null && printerConnection !== expectedConnection) {
            listener("Epson print send cancelled because the selected connection changed.")
            return false
        }
        if (printerConnection == null) {
            listener("Open the printer with Probe Canon G1010 before printing.")
            return false
        }

        var totalBytes = 0
        var timeoutRetries = 0
        var nextProgressLog = EPSON_PROGRESS_LOG_BYTES
        while (totalBytes < bytes.size) {
            if (expectedConnection != null && activeConnection !== printerConnection) {
                listener("Epson print send stopped because the selected connection changed.")
                return false
            }
            val chunkBytes = requestedChunkBytes ?: (
                printerConnection.outEndpoint.maxPacketSize *
                    if (tolerateWriteTimeouts) EPSON_IMAGE_CHUNK_PACKETS else DEFAULT_CHUNK_PACKETS
                )
            val bytesToWrite = minOf(bytes.size - totalBytes, chunkBytes)
            val written = printerConnection.connection.bulkTransfer(
                printerConnection.outEndpoint,
                bytes,
                totalBytes,
                bytesToWrite,
                writeTimeoutMs,
            )

            if (written <= 0) {
                val retryLimit = if (totalBytes == 0) {
                    EPSON_IMAGE_INITIAL_WRITE_RETRY_LIMIT
                } else {
                    EPSON_IMAGE_WRITE_RETRY_LIMIT
                }
                if (tolerateWriteTimeouts && timeoutRetries < retryLimit) {
                    timeoutRetries++
                    if (timeoutRetries == 1 || timeoutRetries % 5 == 0 || totalBytes == 0) {
                        listener("Epson write paused after $totalBytes byte(s); retry $timeoutRetries/$retryLimit.")
                        if (expectedConnection != null) {
                            ensureTargetEpsonConnection(printerConnection)
                            listener("USB Printer Class port status: ${readPrinterPortStatus(printerConnection) ?: "unavailable"}")
                        } else {
                            readActivePrinterStatus()
                        }
                    }
                    Thread.sleep(EPSON_IMAGE_WRITE_RETRY_DELAY_MS)
                    continue
                }
                if (totalBytes == 0) {
                    listener("Epson write never started. Power-cycle the printer, unplug/replug USB OTG, then run only one Epson test.")
                }
                listener("Print send stopped after $totalBytes byte(s); bulkTransfer returned $written.")
                if (expectedConnection != null) {
                    ensureTargetEpsonConnection(printerConnection)
                    listener("USB Printer Class port status: ${readPrinterPortStatus(printerConnection) ?: "unavailable"}")
                    logTargetEpsonResponse(printerConnection, "Epson failed send response", 12, USB_BULK_READ_TIMEOUT_MS)
                } else {
                    readActivePrinterStatus()
                    readPrinterResponse()
                }
                return false
            }

            totalBytes += written
            timeoutRetries = 0
            if (tolerateWriteTimeouts && totalBytes >= nextProgressLog) {
                listener("Epson image send progress: $totalBytes/${bytes.size} byte(s).")
                nextProgressLog += EPSON_PROGRESS_LOG_BYTES
            }
        }

        listener("Print send complete: $totalBytes byte(s).")
        return true
    }

    private fun sendSuitePhase(
        phase: String,
        bytes: ByteArray,
        settleMs: Long = SUITE_PHASE_DELAY_MS,
    ): PrinterResponseSummary {
        val sent = sendBytesQuietly(bytes)
        if (!sent) return PrinterResponseSummary(sent = false)

        Thread.sleep(settleMs)
        val response = drainBulkIn(activeConnection, attempts = 8, timeoutMs = USB_BULK_READ_TIMEOUT_MS)
        val summary = summarizePrinterResponse(response)
        listener("$phase: sent ${bytes.size} byte(s); ${summary.toCompactLog()}")
        return summary.copy(sent = true)
    }

    private fun sendBytesQuietly(bytes: ByteArray): Boolean {
        val printerConnection = activeConnection
        if (printerConnection == null) return false

        var totalBytes = 0
        while (totalBytes < bytes.size) {
            val bytesToWrite = minOf(
                bytes.size - totalBytes,
                printerConnection.outEndpoint.maxPacketSize * 16,
            )
            val written = printerConnection.connection.bulkTransfer(
                printerConnection.outEndpoint,
                bytes,
                totalBytes,
                bytesToWrite,
                USB_BULK_TIMEOUT_MS,
            )

            if (written <= 0) {
                listener("Bulk send failed after $totalBytes byte(s); bulkTransfer returned $written.")
                return false
            }

            totalBytes += written
        }

        return true
    }

    private fun softResetActivePrinter(): Int? {
        val printerConnection = activeConnection ?: return null
        return printerConnection.connection.controlTransfer(
            USB_PRINTER_SOFT_RESET_REQUEST_TYPE,
            USB_PRINTER_SOFT_RESET,
            0,
            printerConnection.usbInterface.id,
            null,
            0,
            USB_CONTROL_TIMEOUT_MS,
        )
    }

    private fun drainBulkIn(
        printerConnection: UsbPrinterConnection?,
        attempts: Int,
        timeoutMs: Int,
    ): ByteArray {
        if (printerConnection?.inEndpoint == null) return ByteArray(0)

        val response = mutableListOf<Byte>()
        val buffer = ByteArray(512)
        repeat(attempts) {
            val bytesRead = printerConnection.connection.bulkTransfer(
                printerConnection.inEndpoint,
                buffer,
                buffer.size,
                timeoutMs,
            )
            if (bytesRead > 0) {
                for (index in 0 until bytesRead) {
                    response += buffer[index]
                }
            }
        }

        return response.toByteArray()
    }

    private fun drainAndLogPrinterResponse(label: String, attempts: Int, timeoutMs: Int) {
        val response = drainBulkIn(activeConnection, attempts = attempts, timeoutMs = timeoutMs)
        if (response.isEmpty()) {
            listener("$label: no bulk IN response")
            return
        }

        listener("$label: ${response.size} bulk IN byte(s)")
        listener("$label ASCII preview: ${response.take(MAX_RESPONSE_LOG_BYTES).toByteArray().toAsciiPreview()}")
        logXmlResponse(response)
    }

    private fun logXmlResponse(response: ByteArray) {
        val text = runCatching {
            String(response, StandardCharsets.UTF_8)
        }.getOrNull() ?: return

        if (!text.trimStart().startsWith("<?xml") && !text.contains("<cmd")) return

        listener("Bulk IN XML:")
        text.chunked(XML_LOG_CHUNK_SIZE).forEach { chunk ->
            listener(chunk.replace("\r", "\\r").replace("\n", "\\n"))
        }

        listener("Bulk IN XML summary:")
        listOf(
            "ivec:operation",
            "ivec:response",
            "ivec:result",
            "ivec:status",
            "ivec:detail",
            "ivec:jobID",
            "ivec:jobprogress",
            "ivec:sheet_status",
            "ivec:inputbin_logical_name",
            "ivec:jobname",
            "ivec:papersize",
            "ivec:papertype",
            "ivec:hostselected_papertype",
            "ivec:impression_num",
            "vcn:ijoperation",
            "vcn:ijstatus",
            "vcn:response",
            "vcn:result",
            "vcn:detail",
        ).forEach { tag ->
            extractTagValues(text, tag).forEach { value ->
                listener("  $tag=$value")
            }
        }

        Regex("""<([A-Za-z0-9_:-]*(?:code|Code|status|Status|error|Error)[A-Za-z0-9_:-]*)>(.*?)</\1>""")
            .findAll(text)
            .forEach { match ->
                listener("  ${match.groupValues[1]}=${match.groupValues[2].trim()}")
            }
    }

    private fun summarizePrinterResponse(response: ByteArray): PrinterResponseSummary {
        if (response.isEmpty()) return PrinterResponseSummary(bytes = 0)

        val text = runCatching { String(response, StandardCharsets.UTF_8) }.getOrNull().orEmpty()
        return PrinterResponseSummary(
            bytes = response.size,
            operations = extractTagValues(text, "ivec:operation").distinct(),
            responses = extractTagValues(text, "ivec:response").distinct(),
            responseDetails = extractTagValues(text, "ivec:response_detail").distinct(),
            statuses = extractTagValues(text, "ivec:status").distinct(),
            jobProgress = extractTagValues(text, "ivec:jobprogress").distinct(),
            sheetStatuses = extractTagValues(text, "ivec:sheet_status").distinct(),
            impressionNums = extractTagValues(text, "ivec:impression_num").distinct(),
        )
    }

    private fun extractTagValues(text: String, tag: String): List<String> {
        return Regex("""<$tag(?:\s[^>]*)?>(.*?)</$tag>""", RegexOption.DOT_MATCHES_ALL)
            .findAll(text)
            .map { match -> match.groupValues[1].trim() }
            .filter { it.isNotEmpty() }
            .toList()
    }

    private fun detectUnsupportedNormalFile(header: ByteArray): String? {
        if (header.size >= 3 &&
            header[0] == 0xFF.toByte() &&
            header[1] == 0xD8.toByte() &&
            header[2] == 0xFF.toByte()
        ) {
            return "selected file is a JPEG image."
        }

        if (header.size >= 8 &&
            header[0] == 0x89.toByte() &&
            header[1] == 0x50.toByte() &&
            header[2] == 0x4E.toByte() &&
            header[3] == 0x47.toByte()
        ) {
            return "selected file is a PNG image."
        }

        if (header.size >= 4 &&
            header[0] == 0x25.toByte() &&
            header[1] == 0x50.toByte() &&
            header[2] == 0x44.toByte() &&
            header[3] == 0x46.toByte()
        ) {
            return "selected file is a PDF document."
        }

        return null
    }

    private fun openPrinter(device: UsbDevice) {
        canonExecutor.execute {
            try {
                openCanonPrinter(device)
            } catch (error: Exception) {
                failImagePrintQueue()
                listener("Canon print failed: ${error.message ?: error.javaClass.simpleName}.")
            }
        }
    }

    private fun openCanonPrinter(device: UsbDevice) {
        activeConnection?.close()
        activeConnection = null

        val interfaceAndEndpoints = findPrinterClassBulkPath(device) ?: findBulkPrinterPath(device)
        if (interfaceAndEndpoints == null) {
            listener("Canon print failed: Could not find a bulk OUT endpoint on this USB device.")
            failImagePrintQueue()
            return
        }

        val connection = usbManager.openDevice(device)
        if (connection == null) {
            listener("Canon print failed: Android could not open the USB device.")
            failImagePrintQueue()
            return
        }

        val (usbInterface, outEndpoint, inEndpoint) = interfaceAndEndpoints
        if (!connection.claimInterface(usbInterface, true)) {
            connection.close()
            listener("Canon print failed: Could not claim USB interface ${usbInterface.id}.")
            failImagePrintQueue()
            return
        }

        activeConnection = UsbPrinterConnection(
            device = device,
            connection = connection,
            usbInterface = usbInterface,
            outEndpoint = outEndpoint,
            inEndpoint = inEndpoint,
        )

        listener("Opened ${driver.displayName}.")
        listener("Interface: id=${usbInterface.id}, class=${usbInterface.interfaceClass}, subclass=${usbInterface.interfaceSubclass}, protocol=${usbInterface.interfaceProtocol}")
        listener("Bulk OUT endpoint: address=${outEndpoint.address}, maxPacket=${outEndpoint.maxPacketSize}")
        if (inEndpoint != null) {
            listener("Bulk IN endpoint: address=${inEndpoint.address}, maxPacket=${inEndpoint.maxPacketSize}")
        } else {
            listener("No bulk IN endpoint found; status reads may not be available.")
        }
        listener("")
        listener("USB Printer Class device ID:")
        listener(readPrinterDeviceId(activeConnection) ?: "Unavailable")
        listener("")
        readActivePrinterStatus()
        listener("")
        listener("Direct BJRaster3 printing is ready.")

        val pendingImageJob = imageJobWhenConnected
        if (pendingImageJob != null) {
            imageJobWhenConnected = null
            startImagePrintWorker(pendingImageJob)
        } else if (printWhenConnected) {
            printWhenConnected = false
            Thread(::printTestPattern).start()
        }
    }

    private fun openEpsonProbe(device: UsbDevice, model: EpsonPrinterModel) {
        activeConnection?.close()
        activeConnection = null

        val pendingJob = pendingEpsonJob
        val targetPrint = EpsonLegacyUsbPolicy.isTargetPrint(model.name, pendingJob != null)
        val interfaceAndEndpoints = if (targetPrint) {
            findPrinterClassBulkPath(device)
        } else if (pendingJob?.preferVendorInterface == true) {
            findEpsonVendorBulkPath(device)
                ?: findPrinterClassBulkPath(device)
                ?: findBulkPrinterPath(device)
        } else {
            findPrinterClassBulkPath(device) ?: findBulkPrinterPath(device)
        }
        if (interfaceAndEndpoints == null) {
            listener(if (targetPrint) "Could not find a printer-class bulk OUT endpoint on ${model.displayName}." else "Could not find a bulk OUT endpoint on ${model.displayName}.")
            if (pendingJob != null) {
                pendingEpsonJob = null
                pendingJob.observer?.complete(PrintSendResult.FAILED)
                completeImagePrintAndStartNext()
            }
            return
        }

        val connection = usbManager.openDevice(device)
        if (connection == null) {
            listener("Android could not open the ${model.displayName} USB device.")
            if (pendingJob != null) {
                pendingEpsonJob = null
                pendingJob.observer?.complete(PrintSendResult.FAILED)
                completeImagePrintAndStartNext()
            }
            return
        }

        val (usbInterface, outEndpoint, inEndpoint) = interfaceAndEndpoints
        if (!connection.claimInterface(usbInterface, true)) {
            connection.close()
            listener("Could not claim Epson USB interface ${usbInterface.id}.")
            if (pendingJob != null) {
                pendingEpsonJob = null
                pendingJob.observer?.complete(PrintSendResult.FAILED)
                completeImagePrintAndStartNext()
            }
            return
        }

        val epsonConnection = UsbPrinterConnection(
            device = device,
            connection = connection,
            usbInterface = usbInterface,
            outEndpoint = outEndpoint,
            inEndpoint = inEndpoint,
        )
        activeConnection = epsonConnection

        listener("Opened ${model.displayName} for safe USB probe.")
        listener("Interface: id=${usbInterface.id}, class=${usbInterface.interfaceClass}, subclass=${usbInterface.interfaceSubclass}, protocol=${usbInterface.interfaceProtocol}")
        listener("Bulk OUT endpoint: address=${outEndpoint.address}, maxPacket=${outEndpoint.maxPacketSize}")
        if (inEndpoint != null) {
            listener("Bulk IN endpoint: address=${inEndpoint.address}, maxPacket=${inEndpoint.maxPacketSize}")
        } else {
            listener("No bulk IN endpoint found; status reads may not be available.")
        }
        listener("")
        if (targetPrint && pendingJob != null) {
            pendingEpsonJob = null
            startTargetEpsonPrintWorker(pendingJob, epsonConnection)
            return
        }
        val usingVendorImagePath = pendingJob?.preferVendorInterface == true &&
            usbInterface.interfaceClass == UsbConstants.USB_CLASS_VENDOR_SPEC
        if (usingVendorImagePath) {
            listener("Using Epson vendor bulk interface for image data.")
            listener("USB Printer Class device ID: skipped on vendor interface.")
            listener("USB Printer Class port status: skipped on vendor interface.")
        } else {
            listener("USB Printer Class device ID:")
            listener(readPrinterDeviceId(activeConnection) ?: "Unavailable")
            listener("")
            readActivePrinterStatus()
            listener("")
            drainAndLogPrinterResponse(label = "Epson bulk IN response", attempts = 4, timeoutMs = USB_BULK_READ_TIMEOUT_MS)
        }
        val testJob = pendingEpsonJob
        if (testJob == null) {
            listener("Epson probe complete. No print data was sent.")
        } else {
            pendingEpsonJob = null
            Thread {
                var result = PrintSendResult.UNKNOWN
                try {
                    testJob.observer?.started()
                    result = if (printEpsonTestJob(testJob)) PrintSendResult.SENT else PrintSendResult.UNKNOWN
                } catch (error: Exception) {
                    listener("Epson print failed: ${error.message}")
                } finally {
                    completeImagePrintAndStartNext()
                    testJob.observer?.complete(result)
                }
            }.start()
        }
    }

    private fun startTargetEpsonPrintWorker(testJob: EpsonPrintJob, printerConnection: UsbPrinterConnection) {
        Thread {
            var result = PrintSendResult.UNKNOWN
            try {
                if (activeConnection !== printerConnection) throw IllegalStateException("Selected Epson connection changed before diagnostics")
                listener("USB Printer Class device ID:")
                listener(readPrinterDeviceId(printerConnection) ?: "Unavailable")
                listener("")
                if (activeConnection !== printerConnection) throw IllegalStateException("Selected Epson connection changed during diagnostics")
                listener("USB Printer Class port status: ${readPrinterPortStatus(printerConnection) ?: "unavailable"}")
                listener("")
                if (activeConnection !== printerConnection) throw IllegalStateException("Selected Epson connection changed during diagnostics")
                val response = drainBulkIn(printerConnection, attempts = 4, timeoutMs = USB_BULK_READ_TIMEOUT_MS)
                if (response.isEmpty()) {
                    listener("Epson bulk IN response: no bulk IN response")
                } else {
                    listener("Epson bulk IN response: ${response.size} bulk IN byte(s)")
                    listener("Epson bulk IN response ASCII preview: ${response.take(MAX_RESPONSE_LOG_BYTES).toByteArray().toAsciiPreview()}")
                    logXmlResponse(response)
                }
                if (activeConnection !== printerConnection) throw IllegalStateException("Selected Epson connection changed before printing")
                testJob.observer?.started()
                result = if (printEpsonTestJob(testJob, printerConnection)) PrintSendResult.SENT else PrintSendResult.UNKNOWN
            } catch (error: Exception) {
                listener("Epson print failed: ${error.message}")
            } finally {
                completeImagePrintAndStartNext()
                testJob.observer?.complete(result)
            }
        }.start()
    }

    private fun openThermalPrinter(device: UsbDevice) {
        activeConnection?.close()
        activeConnection = null

        val interfaceAndEndpoints = findPrinterClassBulkPath(device) ?: findBulkPrinterPath(device)
        if (interfaceAndEndpoints == null) {
            listener("Could not find a bulk OUT endpoint on Deli ES423 / ESC/POS thermal printer.")
            pendingThermalJob?.observer?.complete(PrintSendResult.FAILED)
            pendingThermalJob = null
            completeImagePrintAndStartNext()
            return
        }

        val connection = usbManager.openDevice(device)
        if (connection == null) {
            listener("Android could not open the Deli ES423 USB device.")
            pendingThermalJob?.observer?.complete(PrintSendResult.FAILED)
            pendingThermalJob = null
            completeImagePrintAndStartNext()
            return
        }

        val (usbInterface, outEndpoint, inEndpoint) = interfaceAndEndpoints
        if (!connection.claimInterface(usbInterface, true)) {
            connection.close()
            listener("Could not claim Deli ES423 USB interface ${usbInterface.id}.")
            pendingThermalJob?.observer?.complete(PrintSendResult.FAILED)
            pendingThermalJob = null
            completeImagePrintAndStartNext()
            return
        }

        activeConnection = UsbPrinterConnection(
            device = device,
            connection = connection,
            usbInterface = usbInterface,
            outEndpoint = outEndpoint,
            inEndpoint = inEndpoint,
        )

        listener("Opened Deli ES423 / ESC/POS thermal printer.")
        listener("Interface: id=${usbInterface.id}, class=${usbInterface.interfaceClass}, subclass=${usbInterface.interfaceSubclass}, protocol=${usbInterface.interfaceProtocol}")
        listener("Bulk OUT endpoint: address=${outEndpoint.address}, maxPacket=${outEndpoint.maxPacketSize}")
        if (inEndpoint != null) {
            listener("Bulk IN endpoint: address=${inEndpoint.address}, maxPacket=${inEndpoint.maxPacketSize}")
        } else {
            listener("No bulk IN endpoint found; status reads may not be available.")
        }
        listener("")
        listener("USB Printer Class device ID:")
        listener(readPrinterDeviceId(activeConnection) ?: "Unavailable")
        listener("")
        readActivePrinterStatus()

        val job = pendingThermalJob
        if (job == null) {
            listener("Deli ES423 probe complete. No print data was sent.")
        } else {
            pendingThermalJob = null
            Thread {
                var result = PrintSendResult.UNKNOWN
                try {
                    job.observer?.started()
                    result = if (printThermalJob(job)) PrintSendResult.SENT else PrintSendResult.UNKNOWN
                } catch (error: Exception) {
                    listener("Thermal print failed: ${error.message}")
                } finally {
                    completeImagePrintAndStartNext()
                    job.observer?.complete(result)
                }
            }.start()
        }
    }

    private fun openCanonPtpProbe(device: UsbDevice) {
        val currentDevice = resolveCurrentUsbDevice(device)
        if (currentDevice == null) {
            listener("Canon/PTP camera is no longer attached; reconnect the USB cable and try again.")
            return
        }

        val path = findPtpCameraPath(currentDevice)
        if (path == null) {
            listener("Could not find a PTP still-image interface with bulk IN and bulk OUT endpoints.")
            return
        }

        listener("Opening Canon/PTP camera ${currentDevice.deviceName}; permission now=${usbManager.hasPermission(currentDevice)}.")
        val connection = usbManager.openDevice(currentDevice)
        if (connection == null) {
            listener("Android could not open the Canon/PTP USB device after permission.")
            listener("Close any app using the camera, unplug/replug USB OTG, turn the camera off/on, then retry Open Canon PTP Session Probe.")
            return
        }

        val (usbInterface, bulkIn, bulkOut, interruptIn) = path
        try {
            if (!connection.claimInterface(usbInterface, true)) {
                listener("Could not claim Canon/PTP interface ${usbInterface.id}.")
                return
            }

            listener("Opened Canon/PTP camera for safe session probe.")
            listener("Interface: id=${usbInterface.id}, class=${usbInterface.interfaceClass}, subclass=${usbInterface.interfaceSubclass}, protocol=${usbInterface.interfaceProtocol}")
            listener("Bulk OUT endpoint: address=${bulkOut.address}, maxPacket=${bulkOut.maxPacketSize}")
            listener("Bulk IN endpoint: address=${bulkIn.address}, maxPacket=${bulkIn.maxPacketSize}")
            listener("Interrupt IN endpoint: ${interruptIn?.let { "address=${it.address}, maxPacket=${it.maxPacketSize}" } ?: "none"}")
            val transport = PtpTransport(connection, bulkIn, bulkOut)
            var sessionOpened = false
            val openResponse = openCanonPtpSession(transport)
            sessionOpened = openResponse.responseCode == PTP_RC_OK ||
                openResponse.responseCode == PTP_RC_SESSION_ALREADY_OPEN
            if (openResponse.responseCode != PTP_RC_OK && openResponse.responseCode != PTP_RC_SESSION_ALREADY_OPEN) {
                listener("PTP session did not open; stopping before capability probe.")
                cleanupCanonPtpSession(transport, "after failed capability session open")
                return
            }

            val infoResponse = transport.sendOperation(PTP_OC_GET_DEVICE_INFO)
            listener("PTP GetDeviceInfo response: ${ptpResponseName(infoResponse.responseCode)} (0x${infoResponse.responseCode.hex4()})")
            val info = parsePtpDeviceInfo(infoResponse.data)
            if (info == null) {
                listener("Could not parse PTP DeviceInfo payload (${infoResponse.data.size} byte(s)).")
            } else {
                listener("Camera manufacturer: ${info.manufacturer.ifBlank { "unknown" }}")
                listener("Camera model: ${info.model.ifBlank { "unknown" }}")
                listener("Camera device version: ${info.deviceVersion.ifBlank { "unknown" }}")
                listener("Camera serial: ${info.serialNumber.ifBlank { "unknown" }}")
                listener("Supported PTP operations (${info.operationCodes.size}):")
                listener(info.operationCodes.take(60).joinToString(", ") { ptpOperationName(it) })
                val interesting = listOf(
                    PTP_OC_INITIATE_CAPTURE,
                    PTP_OC_CANON_EOS_SET_REMOTE_MODE,
                    PTP_OC_CANON_EOS_SET_EVENT_MODE,
                    PTP_OC_CANON_EOS_INITIATE_VIEWFINDER,
                    PTP_OC_CANON_EOS_TERMINATE_VIEWFINDER,
                    PTP_OC_CANON_EOS_REMOTE_RELEASE_ON,
                    PTP_OC_CANON_EOS_REMOTE_RELEASE_OFF,
                    PTP_OC_CANON_EOS_GET_VIEWFINDER_IMAGE,
                    PTP_OC_CANON_EOS_GET_EVENT,
                ).filter { it in info.operationCodes }
                listener("Interesting capture/live-view ops: ${interesting.ifEmpty { listOf<Int>() }.joinToString(", ") { ptpOperationName(it) }.ifBlank { "none advertised" }}")
            }
            if (sessionOpened) {
                cleanupCanonPtpSession(transport, "after capability probe")
            }
            listener("Canon/PTP session probe complete. No capture command was sent.")
        } finally {
            runCatching { connection.releaseInterface(usbInterface) }
            connection.close()
        }
    }

    private fun openCanonViewfinderFrameProbe(device: UsbDevice) {
        val currentDevice = resolveCurrentUsbDevice(device)
        if (currentDevice == null) {
            listener("Canon/PTP camera is no longer attached; reconnect the USB cable and try again.")
            return
        }

        val path = findPtpCameraPath(currentDevice)
        if (path == null) {
            listener("Could not find a PTP still-image interface with bulk IN and bulk OUT endpoints.")
            return
        }

        listener("Opening Canon/PTP camera ${currentDevice.deviceName}; permission now=${usbManager.hasPermission(currentDevice)}.")
        val connection = usbManager.openDevice(currentDevice)
        if (connection == null) {
            listener("Android could not open the Canon/PTP USB device after permission.")
            listener("Close any app using the camera, unplug/replug USB OTG, turn the camera off/on, then retry Canon Viewfinder Frame Probe.")
            return
        }

        val (usbInterface, bulkIn, bulkOut, _) = path
        try {
            if (!connection.claimInterface(usbInterface, true)) {
                listener("Could not claim Canon/PTP interface ${usbInterface.id}.")
                return
            }

            listener("Opened Canon/PTP camera for one-frame viewfinder probe.")
            val transport = PtpTransport(connection, bulkIn, bulkOut)
            var sessionOpened = false
            val openResponse = openCanonPtpSession(transport)
            sessionOpened = openResponse.responseCode == PTP_RC_OK ||
                openResponse.responseCode == PTP_RC_SESSION_ALREADY_OPEN
            if (openResponse.responseCode != PTP_RC_OK && openResponse.responseCode != PTP_RC_SESSION_ALREADY_OPEN) {
                listener("PTP session did not open; stopping before viewfinder probe.")
                cleanupCanonPtpSession(transport, "after failed viewfinder session open")
                return
            }

            prepareCanonLiveView(transport)
            drainCanonEvents(transport, "before viewfinder")
            val attempts = buildList {
                repeat(10) { add(intArrayOf(0x00100000)) }
                repeat(10) { add(intArrayOf(0x00200000, 0, 0)) }
                add(intArrayOf())
            }
            var savedFrame = false
            attempts.forEachIndexed { index, params ->
                if (savedFrame) return@forEachIndexed
                listener("GetViewfinderImage attempt ${index + 1}/${attempts.size}; params=${params.joinToString(prefix = "[", postfix = "]") { "0x${it.hex8()}" }}")
                val frameResponse = transport.sendOperation(
                    code = PTP_OC_CANON_EOS_GET_VIEWFINDER_IMAGE,
                    params = params,
                )
                listener("GetViewfinderImage response: ${ptpResponseName(frameResponse.responseCode)} (0x${frameResponse.responseCode.hex4()}), data=${frameResponse.data.size} byte(s)")
                if (frameResponse.data.isNotEmpty()) {
                    savedFrame = analyzeAndSaveCanonViewfinderFrame(frameResponse.data)
                }
                if (!savedFrame && (frameResponse.responseCode == PTP_RC_CANON_EOS_OBJECT_NOT_READY || frameResponse.responseCode == PTP_RC_DEVICE_BUSY)) {
                    Thread.sleep(250L)
                }
            }

            drainCanonEvents(transport, "after viewfinder")
            if (sessionOpened) {
                cleanupCanonPtpSession(transport, "after viewfinder probe")
            }
            if (savedFrame) {
                listener("Canon viewfinder frame probe complete. A preview JPEG was saved from the camera stream.")
            } else {
                listener("Canon viewfinder frame probe complete, but no decodable JPEG frame was returned.")
            }
        } finally {
            runCatching { connection.releaseInterface(usbInterface) }
            connection.close()
        }
    }

    private fun openCanonEosM50IntegrationProbe(device: UsbDevice) {
        listener("EOS M50 safe capability probe: opening one PTP session.")
        openCanonPtpProbe(device)
        listener("EOS M50 safe capability probe complete. This did not test preview frames.")
    }

    private fun openCanonEosM50SetupVariantProbe(device: UsbDevice) {
        val variants = listOf(
            CanonLiveViewSetupVariant(
                name = "EOS M50 libgphoto2 sequence",
                remoteModeParams = intArrayOf(0x15),
                eventModeParams = intArrayOf(1),
                secondEventModeParams = intArrayOf(2),
                evfModePayload = canonEosPropPayload(PTP_DPC_CANON_EOS_EVF_MODE, 1),
                evfOutputPayload = canonEosPropPayload(PTP_DPC_CANON_EOS_EVF_OUTPUT_DEVICE, 2),
                viewfinderParams = intArrayOf(0x00200000, 0, 0),
            ),
        )

        variants.forEachIndexed { index, variant ->
            listener("M50 setup variant ${index + 1}/${variants.size}: ${variant.name}")
            val savedFrame = openCanonLiveViewVariantProbe(findPtpCameraDevice() ?: device, variant)
            if (savedFrame) {
                listener("M50 setup variant '${variant.name}' returned a decodable live-view JPEG.")
                return
            }
            listener("M50 setup variant '${variant.name}' did not return a decodable JPEG.")
        }
    }

    private fun openCanonLiveViewVariantProbe(device: UsbDevice, variant: CanonLiveViewSetupVariant): Boolean {
        val currentDevice = resolveCurrentUsbDevice(device)
        if (currentDevice == null) {
            listener("Canon/PTP camera is no longer attached; reconnect the USB cable and try again.")
            return false
        }
        val path = findPtpCameraPath(currentDevice)
        if (path == null) {
            listener("Could not find a PTP still-image interface with bulk IN and bulk OUT endpoints.")
            return false
        }
        val connection = usbManager.openDevice(currentDevice)
        if (connection == null) {
            listener("Android could not open the Canon/PTP USB device for variant '${variant.name}'.")
            return false
        }
        val (usbInterface, bulkIn, bulkOut, _) = path
        try {
            if (!connection.claimInterface(usbInterface, true)) {
                listener("Could not claim Canon/PTP interface ${usbInterface.id} for variant '${variant.name}'.")
                return false
            }
            val transport = PtpTransport(connection, bulkIn, bulkOut)
            val openResponse = transport.sendOperation(PTP_OC_OPEN_SESSION, intArrayOf(1))
            listener("M50 OpenSession session=1: ${ptpResponseName(openResponse.responseCode)} (0x${openResponse.responseCode.hex4()})")
            if (openResponse.responseCode != PTP_RC_OK && openResponse.responseCode != PTP_RC_SESSION_ALREADY_OPEN) {
                listener("Variant '${variant.name}' session did not open.")
                return false
            }

            val infoResponse = sendCanonSetupOperation(transport, "GetDeviceInfo before remote mode", PTP_OC_GET_DEVICE_INFO)
            if (infoResponse.responseCode != PTP_RC_OK) return false

            val remoteResponse = sendCanonSetupOperation(transport, "SetRemoteMode", PTP_OC_CANON_EOS_SET_REMOTE_MODE, variant.remoteModeParams)
            if (remoteResponse.responseCode != PTP_RC_OK) {
                listener("Variant '${variant.name}' stopped because SetRemoteMode did not return OK. Power-cycle the camera if it shows an error.")
                return false
            }
            Thread.sleep(250L)
            if (sendCanonSetupOperation(transport, "GetDeviceInfo after remote mode", PTP_OC_GET_DEVICE_INFO).responseCode != PTP_RC_OK) return false
            if (sendCanonSetupOperation(transport, "SetEventMode", PTP_OC_CANON_EOS_SET_EVENT_MODE, variant.eventModeParams).responseCode != PTP_RC_OK) return false
            drainCanonEvents(transport, "after event mode 1")
            variant.secondEventModeParams?.let {
                Thread.sleep(250L)
                if (sendCanonSetupOperation(transport, "SetEventMode second", PTP_OC_CANON_EOS_SET_EVENT_MODE, it).responseCode != PTP_RC_OK) return false
                if (sendCanonSetupDataOperation(transport, "EVFOutputDevice mobile", PTP_OC_CANON_EOS_SET_DEVICE_PROP_VALUE_EX,
                        canonEosPropPayload(PTP_DPC_CANON_EOS_EVF_OUTPUT_DEVICE, 0x8)).responseCode != PTP_RC_OK) return false
                Thread.sleep(1000L)
                drainCanonEvents(transport, "after event mode 2")
            }
            variant.evfModePayload?.let {
                if (sendCanonSetupDataOperation(transport, "EVFMode", PTP_OC_CANON_EOS_SET_DEVICE_PROP_VALUE_EX, it).responseCode != PTP_RC_OK) return false
            }
            variant.evfOutputPayload?.let {
                if (sendCanonSetupDataOperation(transport, "EVFOutputDevice", PTP_OC_CANON_EOS_SET_DEVICE_PROP_VALUE_EX, it).responseCode != PTP_RC_OK) return false
            }
            if (variant.initiateViewfinder) {
                sendCanonSetupOperation(transport, "InitiateViewfinder", PTP_OC_CANON_EOS_INITIATE_VIEWFINDER)
            }
            sendCanonSetupOperation(transport, "KeepDeviceOn", PTP_OC_CANON_EOS_KEEP_DEVICE_ON)
            drainCanonEvents(transport, "variant ${variant.name}")
            Thread.sleep(700L)

            val frameResponse = transport.sendOperation(PTP_OC_CANON_EOS_GET_VIEWFINDER_IMAGE, variant.viewfinderParams)
            listener("Variant '${variant.name}' GetViewfinderImage: ${ptpResponseName(frameResponse.responseCode)} (0x${frameResponse.responseCode.hex4()}), data=${frameResponse.data.size} byte(s)")
            val savedFrame = frameResponse.data.isNotEmpty() && analyzeAndSaveCanonViewfinderFrame(frameResponse.data)
            runCatching { transport.sendOperation(PTP_OC_CANON_EOS_TERMINATE_VIEWFINDER) }
            cleanupCanonPtpSession(transport, "after variant ${variant.name}")
            return savedFrame
        } finally {
            runCatching { connection.releaseInterface(usbInterface) }
            connection.close()
        }
    }

    private fun sendCanonSetupOperation(
        transport: PtpTransport,
        label: String,
        code: Int,
        params: IntArray = intArrayOf(),
    ): PtpResponse {
        val response = transport.sendOperation(code, params)
        listener("Canon setup $label params=${params.joinToString(prefix = "[", postfix = "]") { "0x${it.hex8()}" }}: ${ptpResponseName(response.responseCode)} (0x${response.responseCode.hex4()}), source=${if (response.fromDevice) "camera" else "USB transport"}, data=${response.data.size} byte(s)")
        return response
    }

    private fun sendCanonSetupDataOperation(
        transport: PtpTransport,
        label: String,
        code: Int,
        data: ByteArray,
    ): PtpResponse {
        val response = transport.sendOperationWithData(code, data)
        listener("Canon setup $label data=${data.toHexPreview()}: ${ptpResponseName(response.responseCode)} (0x${response.responseCode.hex4()}), source=${if (response.fromDevice) "camera" else "USB transport"}, data=${response.data.size} byte(s)")
        return response
    }

    private fun prepareCanonLiveView(transport: PtpTransport) {
        val setupOps = listOf(
            "SetRemoteMode" to { transport.sendOperation(PTP_OC_CANON_EOS_SET_REMOTE_MODE, intArrayOf(1)) },
            "SetEventMode" to { transport.sendOperation(PTP_OC_CANON_EOS_SET_EVENT_MODE, intArrayOf(1)) },
            "EVFMode=1" to { transport.sendOperationWithData(PTP_OC_CANON_EOS_SET_DEVICE_PROP_VALUE_EX, canonEosPropPayload(PTP_DPC_CANON_EOS_EVF_MODE, 1)) },
            "EVFOutputDevice=PC" to { transport.sendOperationWithData(PTP_OC_CANON_EOS_SET_DEVICE_PROP_VALUE_EX, canonEosPropPayload(PTP_DPC_CANON_EOS_EVF_OUTPUT_DEVICE, 2)) },
            "KeepDeviceOn" to { transport.sendOperation(PTP_OC_CANON_EOS_KEEP_DEVICE_ON) },
        )
        setupOps.forEach { (label, runOperation) ->
            val response = runCatching { runOperation() }.getOrElse {
                listener("Canon live-view setup $label failed: ${it.message ?: it.javaClass.simpleName}")
                return@forEach
            }
            listener("Canon live-view setup $label: ${ptpResponseName(response.responseCode)} (0x${response.responseCode.hex4()}), data=${response.data.size} byte(s)")
        }
        Thread.sleep(1200L)
    }

    private fun canonEosPropPayload(propertyCode: Int, value: Int): ByteArray =
        ByteArray(12).apply {
            writeLe32(0, 12)
            writeLe32(4, propertyCode)
            writeLe32(8, value)
        }

    private fun openCanonPtpSession(transport: PtpTransport): PtpResponse {
        val sessionIds = intArrayOf(
            ((System.currentTimeMillis() / 1000L).toInt() and 0x7FFFFFFF).coerceAtLeast(1),
            1,
        ).distinct()
        var lastResponse = PtpResponse(PTP_RC_GENERAL_ERROR)
        sessionIds.forEachIndexed { index, sessionId ->
            val response = transport.sendOperation(
                code = PTP_OC_OPEN_SESSION,
                params = intArrayOf(sessionId),
            )
            lastResponse = response
            listener("PTP OpenSession attempt ${index + 1}/${sessionIds.size}, session=$sessionId: ${ptpResponseName(response.responseCode)} (0x${response.responseCode.hex4()})")
            if (response.responseCode == PTP_RC_OK || response.responseCode == PTP_RC_SESSION_ALREADY_OPEN) {
                return response
            }
            cleanupCanonPtpSession(transport, "between OpenSession attempts")
        }
        return lastResponse
    }

    private fun cleanupCanonPtpSession(transport: PtpTransport, label: String) {
        runCatching {
            val closeResponse = transport.sendOperation(PTP_OC_CLOSE_SESSION)
            listener("PTP CloseSession $label: ${ptpResponseName(closeResponse.responseCode)} (0x${closeResponse.responseCode.hex4()})")
        }.onFailure { error ->
            listener("PTP CloseSession $label failed: ${error.message ?: error.javaClass.simpleName}")
        }
    }

    private fun drainCanonEvents(transport: PtpTransport, label: String) {
        repeat(2) { index ->
            val response = transport.sendOperation(PTP_OC_CANON_EOS_GET_EVENT)
            listener("Canon GetEvent $label ${index + 1}: ${ptpResponseName(response.responseCode)} (0x${response.responseCode.hex4()}), data=${response.data.size} byte(s)")
            if (response.responseCode != PTP_RC_OK || response.data.isEmpty()) return
        }
    }

    private fun analyzeAndSaveCanonViewfinderFrame(data: ByteArray): Boolean {
        listener("Viewfinder data first bytes: ${data.take(32).toByteArray().toHexPreview()}")
        val jpegStart = data.indexOfBytes(byteArrayOf(0xFF.toByte(), 0xD8.toByte()))
        val jpegEndMarker = data.lastIndexOfBytes(byteArrayOf(0xFF.toByte(), 0xD9.toByte()))
        if (jpegStart < 0 || jpegEndMarker < jpegStart) {
            listener("No JPEG SOI/EOI markers found in viewfinder payload.")
            return false
        }

        val jpegEnd = jpegEndMarker + 2
        val jpegBytes = data.copyOfRange(jpegStart, jpegEnd)
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(jpegBytes, 0, jpegBytes.size, options)
        listener("Viewfinder JPEG: offset=$jpegStart, bytes=${jpegBytes.size}, dimensions=${options.outWidth}x${options.outHeight}")
        if (options.outWidth <= 0 || options.outHeight <= 0) {
            listener("JPEG markers were present, but Android could not decode the frame dimensions.")
            return false
        }

        val directory = File(activity.cacheDir, "canon_viewfinder").apply { mkdirs() }
        val file = File(directory, "canon_viewfinder_${System.currentTimeMillis()}.jpg")
        FileOutputStream(file).use { it.write(jpegBytes) }
        listener("Saved Canon viewfinder JPEG: ${file.absolutePath} (${file.length()} byte(s))")
        return true
    }

    private fun printThermalJob(job: ThermalPrintJob): Boolean {
        listener("")
        listener("Sending Deli ES423 ESC/POS raster image.")
        if (job.detail.isNotBlank()) listener("Profile: ${job.detail}")
        listener("Job size: ${job.bytes.size} byte(s).")
        val sent = sendBytes(job.bytes, tolerateWriteTimeouts = false, requestedChunkBytes = THERMAL_USB_CHUNK_BYTES)
        if (sent) {
            listener("Deli ES423 thermal print send complete.")
            drainAndLogPrinterResponse(label = "Deli ES423 response", attempts = 3, timeoutMs = USB_BULK_READ_TIMEOUT_MS)
        } else {
            listener("Deli ES423 thermal print failed before job completion.")
        }
        return sent
    }

    private fun printEpsonTestJob(testJob: EpsonPrintJob, targetConnection: UsbPrinterConnection? = null): Boolean {
        val protectedConnection = if (EpsonLegacyUsbPolicy.isTargetModel(testJob.model.name)) {
            targetConnection ?: throw IllegalStateException("Target Epson print has no captured connection")
        } else null
        if (protectedConnection != null) ensureTargetEpsonConnection(protectedConnection)
        listener("")
        listener("Sending Epson ${testJob.displayName}.")
        listener(when (testJob.model) {
            EpsonPrinterModel.L3210 -> "Epson direct USB driver: l3210-centered-escpr-rgb-v2"
            EpsonPrinterModel.L121 -> "Epson direct USB driver: l121-packbits-escp2-recovery-v1"
            else -> "Epson direct USB driver: v0.2.63-l3210-jpeg-printer-class"
        })
        listener(
            "Protocol: ${testJob.protocolLabel} over " +
                if (testJob.preferVendorInterface) "Epson vendor bulk OUT." else "USB printer-class bulk OUT."
        )
        if (testJob.detail.isNotBlank()) listener("Profile: ${testJob.detail}")
        listener("Job size: ${testJob.bytes.size} byte(s).")
        if (testJob.useEpsonRecovery) {
            if (protectedConnection != null) {
                recoverTargetEpsonPendingJob("before Epson ${testJob.displayName}", protectedConnection, testJob.model)
            } else {
                recoverEpsonPendingJob("before Epson ${testJob.displayName}")
            }
        } else {
            listener("Skipping Epson remote/ESC-P-R recovery for plain ESC/P2 ${testJob.displayName}.")
        }
        if (testJob.preferVendorInterface) {
            listener("Skipping USB printer-class soft reset for Epson image path.")
        } else if (protectedConnection != null) {
            ensureTargetEpsonConnection(protectedConnection)
            val resetResult = protectedConnection.connection.controlTransfer(
                USB_PRINTER_SOFT_RESET_REQUEST_TYPE, USB_PRINTER_SOFT_RESET, 0,
                protectedConnection.usbInterface.id, null, 0, USB_CONTROL_TIMEOUT_MS,
            )
            listener("USB printer reset: $resetResult")
            Thread.sleep(SUITE_RESET_DELAY_MS)
            ensureTargetEpsonConnection(protectedConnection)
            drainBulkIn(protectedConnection, attempts = 8, timeoutMs = 100)
        } else {
            val resetResult = softResetActivePrinter()
            listener("USB printer reset: ${resetResult ?: "unavailable"}")
            Thread.sleep(SUITE_RESET_DELAY_MS)
            drainBulkIn(activeConnection, attempts = 8, timeoutMs = 100)
        }
        if (protectedConnection != null) ensureTargetEpsonConnection(protectedConnection)
        val requestedChunkBytes = when (testJob.model) {
            EpsonPrinterModel.L121 -> EPSON_L121_USB_CHUNK_BYTES
            EpsonPrinterModel.L3210 -> EPSON_L3210_USB_CHUNK_BYTES
            else -> null
        }
        if (!sendBytes(
                testJob.bytes,
                tolerateWriteTimeouts = testJob.tolerateWriteTimeouts,
                requestedChunkBytes = requestedChunkBytes,
                expectedConnection = protectedConnection,
            )
        ) {
            listener("Epson ${testJob.displayName} failed before job completion; sending recovery commands.")
            if (protectedConnection != null) {
                recoverTargetEpsonPendingJob("after failed Epson ${testJob.displayName}", protectedConnection, testJob.model)
            } else {
                recoverEpsonPendingJob("after failed Epson ${testJob.displayName}")
            }
            listener("Epson ${testJob.displayName} failed. Power-cycle the printer only if recovery did not clear it.")
            return false
        }
        Thread.sleep(SUITE_RASTER_DELAY_MS)
        if (protectedConnection != null) {
            logTargetEpsonResponse(protectedConnection, "Epson test response", 8, USB_BULK_READ_TIMEOUT_MS)
            ensureTargetEpsonConnection(protectedConnection)
            listener("USB Printer Class port status: ${readPrinterPortStatus(protectedConnection) ?: "unavailable"}")
        } else {
            drainAndLogPrinterResponse(label = "Epson test response", attempts = 8, timeoutMs = USB_BULK_READ_TIMEOUT_MS)
            if (testJob.preferVendorInterface) {
                listener("USB Printer Class port status: skipped after vendor image send.")
            } else {
                readActivePrinterStatus()
            }
        }
        listener("Epson ${testJob.displayName} send complete.")
        return true
    }

    private fun ensureTargetEpsonConnection(printerConnection: UsbPrinterConnection) {
        if (activeConnection !== printerConnection) throw IllegalStateException("Selected Epson connection changed")
    }

    private fun logTargetEpsonResponse(printerConnection: UsbPrinterConnection, label: String, attempts: Int, timeoutMs: Int) {
        ensureTargetEpsonConnection(printerConnection)
        val response = drainBulkIn(printerConnection, attempts, timeoutMs)
        if (response.isEmpty()) {
            listener("$label: no bulk IN response")
        } else {
            listener("$label: ${response.size} bulk IN byte(s)")
            listener("$label ASCII preview: ${response.take(MAX_RESPONSE_LOG_BYTES).toByteArray().toAsciiPreview()}")
            logXmlResponse(response)
        }
    }

    private fun recoverTargetEpsonPendingJob(context: String, printerConnection: UsbPrinterConnection, model: EpsonPrinterModel) {
        if (activeConnection !== printerConnection) {
            listener("${model.displayName} recovery $context: skipped because the selected connection changed.")
            return
        }
        val isL121 = model == EpsonPrinterModel.L121
        listener("${model.displayName} recovery $context: sending ${if (isL121) "ESC/P2" else "ESC/P-R"} end/reset sequence.")
        val command = if (isL121) EpsonLegacyUsbPolicy.createL121RecoveryCommand() else EpsonEscp2TestJob.createRecoveryCommand()
        val sent = sendBytes(command, expectedConnection = printerConnection)
        listener("${model.displayName} recovery $context: ${if (sent) "sent" else "send failed"}.")
        Thread.sleep(EPSON_RECOVERY_DELAY_MS)
        if (activeConnection !== printerConnection) return
        val resetResult = printerConnection.connection.controlTransfer(
            USB_PRINTER_SOFT_RESET_REQUEST_TYPE, USB_PRINTER_SOFT_RESET, 0,
            printerConnection.usbInterface.id, null, 0, USB_CONTROL_TIMEOUT_MS,
        )
        listener("${model.displayName} recovery $context: USB printer reset $resetResult.")
        Thread.sleep(EPSON_RECOVERY_DELAY_MS)
        if (activeConnection !== printerConnection) return
        logTargetEpsonResponse(printerConnection, "${model.displayName} recovery response", 4, USB_BULK_READ_TIMEOUT_MS)
        if (activeConnection !== printerConnection) return
        listener("USB Printer Class port status: ${readPrinterPortStatus(printerConnection) ?: "unavailable"}")
    }

    private fun recoverEpsonPendingJob(context: String) {
        listener("Epson recovery $context: sending end/reset sequence.")
        val sent = sendBytesQuietly(EpsonEscp2TestJob.createRecoveryCommand())
        listener("Epson recovery $context: ${if (sent) "sent" else "send failed"}.")
        Thread.sleep(EPSON_RECOVERY_DELAY_MS)
        val resetResult = softResetActivePrinter()
        listener("Epson recovery $context: USB printer reset ${resetResult ?: "unavailable"}.")
        Thread.sleep(EPSON_RECOVERY_DELAY_MS)
        drainAndLogPrinterResponse(label = "Epson recovery response", attempts = 4, timeoutMs = USB_BULK_READ_TIMEOUT_MS)
        readActivePrinterStatus()
    }

    private fun startImagePrintWorker(firstJob: CanonBjRaster3TestJob.ImageJob) {
        canonExecutor.execute {
            var job: CanonBjRaster3TestJob.ImageJob? = firstJob
            try {
                while (job != null) {
                    if (!printImageJob(job)) {
                        failImagePrintQueue()
                        return@execute
                    }
                    job = synchronized(imageQueueLock) {
                        if (imageJobQueue.isNotEmpty()) imageJobQueue.removeFirst() else null
                    }
                    if (job != null) listener("Starting next queued image job.")
                }
            } catch (error: Exception) {
                job?.observer?.complete(PrintSendResult.UNKNOWN)
                failImagePrintQueue()
                listener("Canon print failed: ${error.message ?: error.javaClass.simpleName}.")
            } finally {
                completeImagePrintAndStartNext()
            }
        }
    }

    private fun completeImagePrintAndStartNext() {
        var nextCanonJob: CanonBjRaster3TestJob.ImageJob? = null
        var nextEpsonJob: QueuedEpsonPrintJob? = null
        synchronized(imageQueueLock) {
            if (imageJobQueue.isNotEmpty()) {
                nextCanonJob = imageJobQueue.removeFirst()
            } else if (epsonJobQueue.isNotEmpty()) {
                nextEpsonJob = epsonJobQueue.removeFirst()
            } else {
                imagePrintInProgress = false
            }
        }
        nextCanonJob?.let {
            listener("Starting next queued image job.")
            startImagePrintWorker(it)
            return
        }
        nextEpsonJob?.let {
            listener("Starting next queued Epson ${it.job.displayName}.")
            startEpsonJobNow(it.model, it.job)
        }
    }

    private fun failImagePrintQueue() {
        synchronized(imageQueueLock) {
            imageJobWhenConnected?.observer?.complete(PrintSendResult.FAILED)
            pendingEpsonJob?.observer?.complete(PrintSendResult.FAILED)
            pendingThermalJob?.observer?.complete(PrintSendResult.FAILED)
            imageJobQueue.forEach { it.observer?.complete(PrintSendResult.FAILED) }
            epsonJobQueue.forEach { it.job.observer?.complete(PrintSendResult.FAILED) }
            imageJobWhenConnected = null
            pendingEpsonJob = null
            pendingThermalJob = null
            imageJobQueue.clear()
            epsonJobQueue.clear()
            imagePrintInProgress = false
        }
    }

    private fun readPrinterDeviceId(printerConnection: UsbPrinterConnection?): String? {
        if (printerConnection == null) return null

        val buffer = ByteArray(4096)
        val bytesRead = printerConnection.connection.controlTransfer(
            USB_PRINTER_GET_DEVICE_ID_REQUEST_TYPE,
            USB_PRINTER_GET_DEVICE_ID,
            0,
            printerConnection.usbInterface.id,
            buffer,
            buffer.size,
            USB_CONTROL_TIMEOUT_MS,
        )

        if (bytesRead <= 2) return null

        val declaredLength = ((buffer[0].toInt() and 0xFF) shl 8) or (buffer[1].toInt() and 0xFF)
        val payloadEnd = bytesRead.coerceAtMost(declaredLength).coerceAtMost(buffer.size)
        if (payloadEnd <= 2) return null

        return String(buffer, 2, payloadEnd - 2, StandardCharsets.US_ASCII)
            .trim { it <= ' ' || it == '\u0000' }
            .ifEmpty { null }
    }

    private fun readPrinterPortStatus(printerConnection: UsbPrinterConnection?): String? {
        if (printerConnection == null) return null

        val buffer = ByteArray(1)
        val bytesRead = printerConnection.connection.controlTransfer(
            USB_PRINTER_GET_PORT_STATUS_REQUEST_TYPE,
            USB_PRINTER_GET_PORT_STATUS,
            0,
            printerConnection.usbInterface.id,
            buffer,
            buffer.size,
            USB_CONTROL_TIMEOUT_MS,
        )

        if (bytesRead != 1) return null

        val rawStatus = buffer[0].toInt() and 0xFF
        val selected = rawStatus and USB_PORT_STATUS_SELECTED != 0
        val notError = rawStatus and USB_PORT_STATUS_NOT_ERROR != 0
        val paperEmpty = rawStatus and USB_PORT_STATUS_PAPER_EMPTY != 0

        return "0x${rawStatus.hex2()} selected=$selected notError=$notError paperEmpty=$paperEmpty"
    }

    private fun findBulkPrinterPath(device: UsbDevice): Triple<UsbInterface, UsbEndpoint, UsbEndpoint?>? {
        for (interfaceIndex in 0 until device.interfaceCount) {
            val usbInterface = device.getInterface(interfaceIndex)
            var bulkOut: UsbEndpoint? = null
            var bulkIn: UsbEndpoint? = null

            for (endpointIndex in 0 until usbInterface.endpointCount) {
                val endpoint = usbInterface.getEndpoint(endpointIndex)
                if (endpoint.type != UsbConstants.USB_ENDPOINT_XFER_BULK) continue

                when (endpoint.direction) {
                    UsbConstants.USB_DIR_OUT -> bulkOut = endpoint
                    UsbConstants.USB_DIR_IN -> bulkIn = endpoint
                }
            }

            if (bulkOut != null) {
                return Triple(usbInterface, bulkOut, bulkIn)
            }
        }

        return null
    }

    private fun findPrinterClassBulkPath(device: UsbDevice): Triple<UsbInterface, UsbEndpoint, UsbEndpoint?>? {
        for (interfaceIndex in 0 until device.interfaceCount) {
            val usbInterface = device.getInterface(interfaceIndex)
            if (usbInterface.interfaceClass != UsbConstants.USB_CLASS_PRINTER) continue

            var bulkOut: UsbEndpoint? = null
            var bulkIn: UsbEndpoint? = null
            for (endpointIndex in 0 until usbInterface.endpointCount) {
                val endpoint = usbInterface.getEndpoint(endpointIndex)
                if (endpoint.type != UsbConstants.USB_ENDPOINT_XFER_BULK) continue
                when (endpoint.direction) {
                    UsbConstants.USB_DIR_OUT -> bulkOut = endpoint
                    UsbConstants.USB_DIR_IN -> bulkIn = endpoint
                }
            }
            if (bulkOut != null) return Triple(usbInterface, bulkOut, bulkIn)
        }
        return null
    }

    private fun findEpsonVendorBulkPath(device: UsbDevice): Triple<UsbInterface, UsbEndpoint, UsbEndpoint?>? {
        for (interfaceIndex in 0 until device.interfaceCount) {
            val usbInterface = device.getInterface(interfaceIndex)
            if (usbInterface.interfaceClass != UsbConstants.USB_CLASS_VENDOR_SPEC ||
                usbInterface.interfaceSubclass != EPSON_VENDOR_IMAGE_SUBCLASS ||
                usbInterface.interfaceProtocol != EPSON_VENDOR_IMAGE_PROTOCOL
            ) {
                continue
            }

            var bulkOut: UsbEndpoint? = null
            var bulkIn: UsbEndpoint? = null
            for (endpointIndex in 0 until usbInterface.endpointCount) {
                val endpoint = usbInterface.getEndpoint(endpointIndex)
                if (endpoint.type != UsbConstants.USB_ENDPOINT_XFER_BULK) continue
                when (endpoint.direction) {
                    UsbConstants.USB_DIR_OUT -> bulkOut = endpoint
                    UsbConstants.USB_DIR_IN -> bulkIn = endpoint
                }
            }
            if (bulkOut != null) return Triple(usbInterface, bulkOut, bulkIn)
        }
        return null
    }

    private fun findPtpCameraPath(device: UsbDevice): PtpCameraPath? {
        for (interfaceIndex in 0 until device.interfaceCount) {
            val usbInterface = device.getInterface(interfaceIndex)
            if (usbInterface.interfaceClass != UsbConstants.USB_CLASS_STILL_IMAGE) continue

            var bulkIn: UsbEndpoint? = null
            var bulkOut: UsbEndpoint? = null
            var interruptIn: UsbEndpoint? = null
            for (endpointIndex in 0 until usbInterface.endpointCount) {
                val endpoint = usbInterface.getEndpoint(endpointIndex)
                when {
                    endpoint.type == UsbConstants.USB_ENDPOINT_XFER_BULK &&
                        endpoint.direction == UsbConstants.USB_DIR_IN -> bulkIn = endpoint
                    endpoint.type == UsbConstants.USB_ENDPOINT_XFER_BULK &&
                        endpoint.direction == UsbConstants.USB_DIR_OUT -> bulkOut = endpoint
                    endpoint.type == UsbConstants.USB_ENDPOINT_XFER_INT &&
                        endpoint.direction == UsbConstants.USB_DIR_IN -> interruptIn = endpoint
                }
            }
            if (bulkIn != null && bulkOut != null) {
                return PtpCameraPath(usbInterface, bulkIn, bulkOut, interruptIn)
            }
        }
        return null
    }

    private fun findPtpCameraDevice(): UsbDevice? {
        val devices = usbManager.deviceList.values.toList()
        devices.firstOrNull { isLikelyCanonCamera(it) && findPtpCameraPath(it) != null }?.let { return it }
        val candidates = devices.filter { findPtpCameraPath(it) != null }
        return candidates.singleOrNull()
    }

    private fun supportsPtpCameraDevice(device: UsbDevice): Boolean =
        findPtpCameraPath(device) != null

    private fun resolveCurrentUsbDevice(device: UsbDevice): UsbDevice? {
        val devices = usbManager.deviceList.values
        devices.firstOrNull { it.deviceName == device.deviceName }?.let { return it }
        val matchingById = devices.filter {
            it.vendorId == device.vendorId &&
                it.productId == device.productId &&
                it.interfaceCount == device.interfaceCount
        }
        return matchingById.singleOrNull()
            ?: if (supportsPtpCameraDevice(device)) findPtpCameraDevice() else null
    }

    private fun findThermalDevice(): UsbDevice? {
        val devices = usbManager.deviceList.values.toList()
        devices.firstOrNull { supportsThermalDevice(it) && hasThermalNameHint(it) }?.let { return it }
        val candidates = devices.filter(::supportsThermalDevice)
        return candidates.singleOrNull()
    }

    private fun supportsThermalDevice(device: UsbDevice): Boolean {
        if (driver.supports(device)) return false
        if (device.vendorId == EPSON_VENDOR_ID) return false
        if (findPrinterClassBulkPath(device) != null) return true
        return hasThermalNameHint(device) && findBulkPrinterPath(device) != null
    }

    private fun hasThermalNameHint(device: UsbDevice): Boolean {
        val text = listOfNotNull(
            device.manufacturerName,
            device.productName,
            device.deviceName,
        ).joinToString(" ").lowercase()
        return listOf("deli", "es423", "pos", "thermal", "receipt").any { it in text }
    }

    private fun findEpsonDevice(model: EpsonPrinterModel): UsbDevice? {
        val devices = usbManager.deviceList.values.toList()
        val exactProductId = model.productId
        if (exactProductId != null) {
            devices.firstOrNull {
                it.vendorId == EPSON_VENDOR_ID && it.productId == exactProductId
            }?.let { return it }
        }

        devices.firstOrNull { supportsEpsonModel(it, model, allowSingleEpsonFallback = false) }?.let { return it }

        val epsonDevices = devices.filter { it.vendorId == EPSON_VENDOR_ID }
        if (model.allowSingleEpsonFallback && epsonDevices.size == 1) {
            listener("${model.displayName} exact USB ID not known yet; using the only attached Epson device for probing/testing.")
            return epsonDevices.first()
        }

        return null
    }

    private fun supportsEpsonModel(
        device: UsbDevice,
        model: EpsonPrinterModel,
        allowSingleEpsonFallback: Boolean = true,
    ): Boolean {
        if (device.vendorId != EPSON_VENDOR_ID) return false
        if (EpsonLegacyUsbPolicy.isTargetModel(model.name)) {
            return EpsonLegacyUsbPolicy.matches(
                model.name, device.vendorId, device.productId,
                safeUsbString { device.productName }, safeUsbString { device.manufacturerName },
                safeUsbString { device.serialNumber },
            )
        }
        if (model.productId != null && device.productId == model.productId) return true

        val productName = safeUsbString { device.productName }.lowercase()
        val manufacturerName = safeUsbString { device.manufacturerName }.lowercase()
        val serialNumber = safeUsbString { device.serialNumber }.lowercase()
        val knownName = model.nameHints.any { hint ->
            productName.contains(hint) || manufacturerName.contains(hint) || serialNumber.contains(hint)
        }
        if (knownName) return true

        return allowSingleEpsonFallback &&
            model.allowSingleEpsonFallback &&
            usbManager.deviceList.values.count { it.vendorId == EPSON_VENDOR_ID } == 1
    }

    private fun isLikelyCanonCamera(device: UsbDevice): Boolean {
        if (device.vendorId == CANON_VENDOR_ID) return true
        val productName = safeUsbString { device.productName }.lowercase()
        val manufacturerName = safeUsbString { device.manufacturerName }.lowercase()
        return "canon" in manufacturerName ||
            "canon" in productName ||
            "eos" in productName
    }

    private fun hasInterfaceClass(device: UsbDevice, usbClass: Int): Boolean =
        (0 until device.interfaceCount).any { index ->
            device.getInterface(index).interfaceClass == usbClass
        }

    private fun cameraProbeSummary(device: UsbDevice): String {
        val signatures = mutableListOf<String>()
        if (isLikelyCanonCamera(device)) signatures += "Canon/EOS-like vendor or name"
        if (device.deviceClass == UsbConstants.USB_CLASS_STILL_IMAGE ||
            hasInterfaceClass(device, UsbConstants.USB_CLASS_STILL_IMAGE)
        ) {
            signatures += "Still Image/PTP interface"
        }
        if (device.deviceClass == UsbConstants.USB_CLASS_VIDEO ||
            hasInterfaceClass(device, UsbConstants.USB_CLASS_VIDEO)
        ) {
            signatures += "UVC/video interface"
        }
        return signatures.ifEmpty { listOf("Not camera-like from descriptors") }.joinToString("; ")
    }

    private fun describeDevice(device: UsbDevice): String {
        val lines = mutableListOf<String>()
        lines += "Device: ${device.deviceName}"
        lines += "Vendor/Product: 0x${device.vendorId.hex4()}:0x${device.productId.hex4()}"
        lines += "Manufacturer/Product/Serial: ${safeUsbString { device.manufacturerName }} / ${safeUsbString { device.productName }} / ${safeUsbString { device.serialNumber }}"
        lines += "Class/Subclass/Protocol: ${device.deviceClass}/${device.deviceSubclass}/${device.deviceProtocol} (${usbClassName(device.deviceClass)})"
        lines += "Interfaces: ${device.interfaceCount}"

        for (interfaceIndex in 0 until device.interfaceCount) {
            val usbInterface = device.getInterface(interfaceIndex)
            lines += "  Interface[$interfaceIndex]: id=${usbInterface.id}, class=${usbInterface.interfaceClass} (${usbClassName(usbInterface.interfaceClass)}), subclass=${usbInterface.interfaceSubclass}, protocol=${usbInterface.interfaceProtocol}, endpoints=${usbInterface.endpointCount}"

            for (endpointIndex in 0 until usbInterface.endpointCount) {
                val endpoint = usbInterface.getEndpoint(endpointIndex)
                val direction = if (endpoint.direction == UsbConstants.USB_DIR_IN) "IN" else "OUT"
                lines += "    Endpoint[$endpointIndex]: $direction, type=${endpointTypeName(endpoint.type)}, address=${endpoint.address}, maxPacket=${endpoint.maxPacketSize}"
            }
        }

        return lines.joinToString("\n")
    }

    private fun usbClassName(value: Int): String = when (value) {
        UsbConstants.USB_CLASS_PER_INTERFACE -> "per-interface"
        UsbConstants.USB_CLASS_AUDIO -> "audio"
        UsbConstants.USB_CLASS_COMM -> "communications"
        UsbConstants.USB_CLASS_HID -> "HID"
        UsbConstants.USB_CLASS_PHYSICA -> "physical"
        UsbConstants.USB_CLASS_STILL_IMAGE -> "still-image/PTP"
        UsbConstants.USB_CLASS_PRINTER -> "printer"
        UsbConstants.USB_CLASS_MASS_STORAGE -> "mass-storage"
        UsbConstants.USB_CLASS_HUB -> "hub"
        UsbConstants.USB_CLASS_CDC_DATA -> "CDC-data"
        UsbConstants.USB_CLASS_CSCID -> "smart-card"
        UsbConstants.USB_CLASS_CONTENT_SEC -> "content-security"
        UsbConstants.USB_CLASS_VIDEO -> "video/UVC"
        UsbConstants.USB_CLASS_WIRELESS_CONTROLLER -> "wireless"
        UsbConstants.USB_CLASS_MISC -> "misc"
        UsbConstants.USB_CLASS_APP_SPEC -> "app-specific"
        UsbConstants.USB_CLASS_VENDOR_SPEC -> "vendor-specific"
        else -> "unknown"
    }

    private fun endpointTypeName(value: Int): String = when (value) {
        UsbConstants.USB_ENDPOINT_XFER_CONTROL -> "control"
        UsbConstants.USB_ENDPOINT_XFER_ISOC -> "isochronous"
        UsbConstants.USB_ENDPOINT_XFER_BULK -> "bulk"
        UsbConstants.USB_ENDPOINT_XFER_INT -> "interrupt"
        else -> "unknown($value)"
    }

    private fun parsePtpDeviceInfo(data: ByteArray): PtpDeviceInfo? {
        if (data.size < 12) return null
        return runCatching {
            val reader = PtpDataReader(data)
            reader.readUInt16()
            reader.readUInt32()
            reader.readUInt16()
            reader.readString()
            reader.readUInt16()
            val operations = reader.readUInt16Array()
            reader.readUInt16Array()
            reader.readUInt16Array()
            reader.readUInt16Array()
            reader.readUInt16Array()
            val manufacturer = reader.readString()
            val model = reader.readString()
            val deviceVersion = reader.readString()
            val serialNumber = reader.readString()
            PtpDeviceInfo(
                operationCodes = operations,
                manufacturer = manufacturer,
                model = model,
                deviceVersion = deviceVersion,
                serialNumber = serialNumber,
            )
        }.getOrNull()
    }

    private fun ptpOperationName(code: Int): String = when (code) {
        PTP_OC_GET_DEVICE_INFO -> "GetDeviceInfo(0x${code.hex4()})"
        PTP_OC_OPEN_SESSION -> "OpenSession(0x${code.hex4()})"
        PTP_OC_CLOSE_SESSION -> "CloseSession(0x${code.hex4()})"
        PTP_OC_GET_STORAGE_IDS -> "GetStorageIDs(0x${code.hex4()})"
        PTP_OC_GET_STORAGE_INFO -> "GetStorageInfo(0x${code.hex4()})"
        PTP_OC_GET_NUM_OBJECTS -> "GetNumObjects(0x${code.hex4()})"
        PTP_OC_GET_OBJECT_HANDLES -> "GetObjectHandles(0x${code.hex4()})"
        PTP_OC_GET_OBJECT_INFO -> "GetObjectInfo(0x${code.hex4()})"
        PTP_OC_GET_OBJECT -> "GetObject(0x${code.hex4()})"
        PTP_OC_INITIATE_CAPTURE -> "InitiateCapture(0x${code.hex4()})"
        PTP_OC_CANON_EOS_SET_DEVICE_PROP_VALUE_EX -> "Canon EOS SetDevicePropValueEx(0x${code.hex4()})"
        PTP_OC_CANON_EOS_SET_REMOTE_MODE -> "Canon EOS SetRemoteMode(0x${code.hex4()})"
        PTP_OC_CANON_EOS_SET_EVENT_MODE -> "Canon EOS SetEventMode(0x${code.hex4()})"
        PTP_OC_CANON_EOS_KEEP_DEVICE_ON -> "Canon EOS KeepDeviceOn(0x${code.hex4()})"
        PTP_OC_CANON_EOS_INITIATE_VIEWFINDER -> "Canon EOS InitiateViewfinder(0x${code.hex4()})"
        PTP_OC_CANON_EOS_TERMINATE_VIEWFINDER -> "Canon EOS TerminateViewfinder(0x${code.hex4()})"
        PTP_OC_CANON_EOS_REMOTE_RELEASE_ON -> "Canon EOS RemoteReleaseOn(0x${code.hex4()})"
        PTP_OC_CANON_EOS_REMOTE_RELEASE_OFF -> "Canon EOS RemoteReleaseOff(0x${code.hex4()})"
        PTP_OC_CANON_EOS_GET_VIEWFINDER_IMAGE -> "Canon EOS GetViewfinderImage(0x${code.hex4()})"
        PTP_OC_CANON_EOS_GET_EVENT -> "Canon EOS GetEvent(0x${code.hex4()})"
        else -> "0x${code.hex4()}"
    }

    private fun ptpResponseName(code: Int): String = when (code) {
        PTP_RC_OK -> "OK"
        PTP_RC_GENERAL_ERROR -> "GeneralError"
        PTP_RC_SESSION_NOT_OPEN -> "SessionNotOpen"
        PTP_RC_INVALID_TRANSACTION_ID -> "InvalidTransactionID"
        PTP_RC_OPERATION_NOT_SUPPORTED -> "OperationNotSupported"
        PTP_RC_PARAMETER_NOT_SUPPORTED -> "ParameterNotSupported"
        PTP_RC_INCOMPLETE_TRANSFER -> "IncompleteTransfer"
        PTP_RC_INVALID_STORAGE_ID -> "InvalidStorageID"
        PTP_RC_INVALID_OBJECT_HANDLE -> "InvalidObjectHandle"
        PTP_RC_DEVICE_BUSY -> "DeviceBusy"
        PTP_RC_INVALID_PARENT_OBJECT -> "InvalidParentObject"
        PTP_RC_INVALID_DEVICE_PROP_FORMAT -> "InvalidDevicePropFormat"
        PTP_RC_INVALID_DEVICE_PROP_VALUE -> "InvalidDevicePropValue"
        PTP_RC_INVALID_PARAMETER -> "InvalidParameter"
        PTP_RC_SESSION_ALREADY_OPEN -> "SessionAlreadyOpen"
        PTP_RC_CANON_EOS_OBJECT_NOT_READY -> "CanonObjectNotReady"
        else -> "0x${code.hex4()}"
    }

    private fun safeUsbString(readValue: () -> String?): String {
        return runCatching { readValue() }.getOrNull() ?: "unknown"
    }

    private fun Int.hex4(): String = toString(16).uppercase().padStart(4, '0')

    private fun Int.hex2(): String = toString(16).uppercase().padStart(2, '0')

    private fun ByteArray.toHexPreview(): String {
        if (isEmpty()) return "unavailable"
        return joinToString(" ") { byte -> (byte.toInt() and 0xFF).hex2() }
    }

    private fun ByteArray.toAsciiPreview(): String {
        if (isEmpty()) return "unavailable"
        return map { byte ->
            val value = byte.toInt() and 0xFF
            if (value in 32..126) value.toChar() else '.'
        }.joinToString("")
    }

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

    private fun Int.hex8(): String = toString(16).uppercase().padStart(8, '0')

    private companion object {
        const val ACTION_USB_PERMISSION = "com.phototags.USB_PERMISSION"
        const val CANON_VENDOR_ID = 0x04A9
        const val EPSON_VENDOR_ID = 0x04B8
        const val EPSON_L18050_PRODUCT_ID = 0x132F
        const val EPSON_L3210_PRODUCT_ID = 0x1188
        const val EPSON_VENDOR_IMAGE_SUBCLASS = 0xAA
        const val EPSON_VENDOR_IMAGE_PROTOCOL = 0x01
        const val USB_PRINTER_GET_DEVICE_ID_REQUEST_TYPE = 0xA1
        const val USB_PRINTER_GET_DEVICE_ID = 0
        const val USB_PRINTER_GET_PORT_STATUS_REQUEST_TYPE = 0xA1
        const val USB_PRINTER_GET_PORT_STATUS = 1
        const val USB_PRINTER_SOFT_RESET_REQUEST_TYPE = 0x21
        const val USB_PRINTER_SOFT_RESET = 2
        const val USB_PORT_STATUS_SELECTED = 0x10
        const val USB_PORT_STATUS_NOT_ERROR = 0x08
        const val USB_PORT_STATUS_PAPER_EMPTY = 0x20
        const val USB_CONTROL_TIMEOUT_MS = 2000
        const val USB_BULK_TIMEOUT_MS = 10000
        const val CANON_PHOTO_WRITE_TIMEOUT_MS = 60000
        const val USB_BULK_READ_TIMEOUT_MS = 500
        const val DEFAULT_CHUNK_PACKETS = 16
        const val EPSON_IMAGE_CHUNK_PACKETS = 4
        const val EPSON_L121_USB_CHUNK_BYTES = 16 * 1024
        const val EPSON_L3210_USB_CHUNK_BYTES = 16 * 1024
        const val EPSON_IMAGE_INITIAL_WRITE_RETRY_LIMIT = 3
        const val EPSON_IMAGE_WRITE_RETRY_LIMIT = 90
        const val EPSON_IMAGE_WRITE_RETRY_DELAY_MS = 1000L
        const val EPSON_PROGRESS_LOG_BYTES = 512 * 1024
        const val EPSON_RECOVERY_DELAY_MS = 700L
        const val THERMAL_USB_CHUNK_BYTES = 4096
        const val RAW_CHUNK_SIZE = 16 * 1024
        const val RAW_HEADER_BYTES = 32
        const val MAX_RESPONSE_LOG_BYTES = 512
        const val XML_LOG_CHUNK_SIZE = 500
        const val TEST_PHASE_DELAY_MS = 1000L
        const val SUITE_PHASE_DELAY_MS = 700L
        const val SUITE_RASTER_DELAY_MS = 1500L
        const val SUITE_CONTINUOUS_DELAY_MS = 3500L
        const val SUITE_RESET_DELAY_MS = 900L
        const val SUITE_BETWEEN_TESTS_DELAY_MS = 1200L
    }
}

private enum class EpsonPrinterModel(
    val displayName: String,
    val productId: Int?,
    val nameHints: List<String>,
    val allowSingleEpsonFallback: Boolean,
) {
    L18050(
        displayName = "Epson L18050",
        productId = 0x132F,
        nameHints = listOf("l18050"),
        allowSingleEpsonFallback = false,
    ),
    L3210(
        displayName = "Epson L3210",
        productId = 0x1188,
        nameHints = listOf("l3210", "l3210 series"),
        allowSingleEpsonFallback = false,
    ),
    L121(
        displayName = "Epson L121",
        productId = 0x005E,
        nameHints = listOf("l121", "l120", "l120 series"),
        allowSingleEpsonFallback = false,
    );

    val expectedLogText: String
        get() = if (productId == null) {
            "Epson vendor 0x04B8 with product/model name containing ${nameHints.joinToString()} or one attached Epson USB device"
        } else {
            "Vendor/Product: 0x${0x04B8.toString(16).uppercase().padStart(4, '0')}:0x${productId.toString(16).uppercase().padStart(4, '0')}"
        }
}

private data class EpsonPrintJob(
    val displayName: String,
    val bytes: ByteArray,
    val detail: String = "",
    val preferVendorInterface: Boolean = false,
    val tolerateWriteTimeouts: Boolean = false,
    val model: EpsonPrinterModel = EpsonPrinterModel.L18050,
    val protocolLabel: String = "ESC/P-R direct USB raster",
    val useEpsonRecovery: Boolean = true,
    val observer: PrintJobObserver? = null,
)

private data class QueuedEpsonPrintJob(
    val model: EpsonPrinterModel,
    val job: EpsonPrintJob,
)

private data class ThermalPrintJob(
    val bytes: ByteArray,
    val detail: String = "",
    val observer: PrintJobObserver? = null,
)

private const val PTP_USB_TIMEOUT_MS = 10000
private const val PTP_READ_BUFFER_BYTES = 64 * 1024
private const val PTP_MAX_DATA_BYTES = 2 * 1024 * 1024
private const val PTP_CONTAINER_COMMAND = 1
private const val PTP_CONTAINER_DATA = 2
private const val PTP_CONTAINER_RESPONSE = 3

private const val PTP_OC_GET_DEVICE_INFO = 0x1001
private const val PTP_OC_OPEN_SESSION = 0x1002
private const val PTP_OC_CLOSE_SESSION = 0x1003
private const val PTP_OC_GET_STORAGE_IDS = 0x1004
private const val PTP_OC_GET_STORAGE_INFO = 0x1005
private const val PTP_OC_GET_NUM_OBJECTS = 0x1006
private const val PTP_OC_GET_OBJECT_HANDLES = 0x1007
private const val PTP_OC_GET_OBJECT_INFO = 0x1008
private const val PTP_OC_GET_OBJECT = 0x1009
private const val PTP_OC_INITIATE_CAPTURE = 0x100E
private const val PTP_OC_CANON_EOS_SET_DEVICE_PROP_VALUE_EX = 0x9110
private const val PTP_OC_CANON_EOS_SET_REMOTE_MODE = 0x9114
private const val PTP_OC_CANON_EOS_SET_EVENT_MODE = 0x9115
private const val PTP_OC_CANON_EOS_GET_EVENT = 0x9116
private const val PTP_OC_CANON_EOS_KEEP_DEVICE_ON = 0x911D
private const val PTP_OC_CANON_EOS_INITIATE_VIEWFINDER = 0x9151
private const val PTP_OC_CANON_EOS_TERMINATE_VIEWFINDER = 0x9152
private const val PTP_OC_CANON_EOS_REMOTE_RELEASE_ON = 0x9128
private const val PTP_OC_CANON_EOS_REMOTE_RELEASE_OFF = 0x9129
private const val PTP_OC_CANON_EOS_GET_VIEWFINDER_IMAGE = 0x9153

private const val PTP_DPC_CANON_EOS_EVF_OUTPUT_DEVICE = 0xD1B0
private const val PTP_DPC_CANON_EOS_EVF_MODE = 0xD1B1

private const val PTP_RC_OK = 0x2001
private const val PTP_RC_GENERAL_ERROR = 0x2002
private const val PTP_RC_SESSION_NOT_OPEN = 0x2003
private const val PTP_RC_INVALID_TRANSACTION_ID = 0x2004
private const val PTP_RC_OPERATION_NOT_SUPPORTED = 0x2005
private const val PTP_RC_PARAMETER_NOT_SUPPORTED = 0x2006
private const val PTP_RC_INCOMPLETE_TRANSFER = 0x2007
private const val PTP_RC_INVALID_STORAGE_ID = 0x2008
private const val PTP_RC_INVALID_OBJECT_HANDLE = 0x2009
private const val PTP_RC_DEVICE_BUSY = 0x2019
private const val PTP_RC_INVALID_PARENT_OBJECT = 0x201A
private const val PTP_RC_INVALID_DEVICE_PROP_FORMAT = 0x201B
private const val PTP_RC_INVALID_DEVICE_PROP_VALUE = 0x201C
private const val PTP_RC_INVALID_PARAMETER = 0x201D
private const val PTP_RC_SESSION_ALREADY_OPEN = 0x201E
private const val PTP_RC_CANON_EOS_OBJECT_NOT_READY = 0xA102

private data class PtpCameraPath(
    val usbInterface: UsbInterface,
    val bulkIn: UsbEndpoint,
    val bulkOut: UsbEndpoint,
    val interruptIn: UsbEndpoint?,
)

private data class PtpResponse(
    val responseCode: Int,
    val data: ByteArray = ByteArray(0),
    val fromDevice: Boolean = true,
)

private data class PtpDeviceInfo(
    val operationCodes: List<Int>,
    val manufacturer: String,
    val model: String,
    val deviceVersion: String,
    val serialNumber: String,
)

private data class CanonLiveViewSetupVariant(
    val name: String,
    val remoteModeParams: IntArray,
    val eventModeParams: IntArray,
    val secondEventModeParams: IntArray? = null,
    val evfModePayload: ByteArray?,
    val evfOutputPayload: ByteArray?,
    val initiateViewfinder: Boolean = false,
    val viewfinderParams: IntArray,
)

private class PtpTransport(
    private val connection: android.hardware.usb.UsbDeviceConnection,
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
        params.forEachIndexed { index, param ->
            command.writeLe32(12 + index * 4, param)
        }
        val sent = connection.bulkTransfer(bulkOut, command, command.size, PTP_USB_TIMEOUT_MS)
        if (sent != command.size) {
            return PtpResponse(PTP_RC_GENERAL_ERROR, fromDevice = false)
        }

        var data = ByteArray(0)
        repeat(8) {
            val packet = readContainer() ?: return PtpResponse(PTP_RC_INCOMPLETE_TRANSFER, data, fromDevice = false)
            when (packet.type) {
                PTP_CONTAINER_DATA -> if (packet.code == code) data += packet.payload
                PTP_CONTAINER_RESPONSE -> return PtpResponse(packet.code, data)
            }
        }
        return PtpResponse(PTP_RC_INCOMPLETE_TRANSFER, data, fromDevice = false)
    }

    fun sendOperationWithData(
        code: Int,
        dataPayload: ByteArray,
        params: IntArray = intArrayOf(),
    ): PtpResponse {
        val currentTransactionId = transactionId++
        val command = ByteArray(12 + params.size * 4)
        command.writeLe32(0, command.size)
        command.writeLe16(4, PTP_CONTAINER_COMMAND)
        command.writeLe16(6, code)
        command.writeLe32(8, currentTransactionId)
        params.forEachIndexed { index, param ->
            command.writeLe32(12 + index * 4, param)
        }
        val commandSent = connection.bulkTransfer(bulkOut, command, command.size, PTP_USB_TIMEOUT_MS)
        if (commandSent != command.size) return PtpResponse(PTP_RC_GENERAL_ERROR)

        val data = ByteArray(12 + dataPayload.size)
        data.writeLe32(0, data.size)
        data.writeLe16(4, PTP_CONTAINER_DATA)
        data.writeLe16(6, code)
        data.writeLe32(8, currentTransactionId)
        dataPayload.copyInto(data, 12)
        val dataSent = connection.bulkTransfer(bulkOut, data, data.size, PTP_USB_TIMEOUT_MS)
        if (dataSent != data.size) return PtpResponse(PTP_RC_GENERAL_ERROR)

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
        if (declaredLength < 12 || declaredLength > PTP_MAX_DATA_BYTES) {
            val fallbackLength = bytesRead.coerceAtLeast(12)
            return PtpPacket(
                type = buffer.readLe16(4),
                code = buffer.readLe16(6),
                transactionId = buffer.readLe32(8),
                payload = buffer.copyOfRange(12, fallbackLength),
            )
        }
        val type = buffer.readLe16(4)
        val code = buffer.readLe16(6)
        val transaction = buffer.readLe32(8)
        if (declaredLength <= bytesRead) {
            return PtpPacket(
                type = type,
                code = code,
                transactionId = transaction,
                payload = buffer.copyOfRange(12, declaredLength),
            )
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
        val payload = container.copyOfRange(12, declaredLength)
        return PtpPacket(type, code, transaction, payload)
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

private data class PtpPacket(
    val type: Int,
    val code: Int,
    val transactionId: Int,
    val payload: ByteArray,
)

private class PtpDataReader(data: ByteArray) {
    private val input = DataInputStream(ByteArrayInputStream(data))

    fun readUInt16(): Int {
        val lo = input.readUnsignedByte()
        val hi = input.readUnsignedByte()
        return lo or (hi shl 8)
    }

    fun readUInt32(): Long {
        val b0 = input.readUnsignedByte().toLong()
        val b1 = input.readUnsignedByte().toLong()
        val b2 = input.readUnsignedByte().toLong()
        val b3 = input.readUnsignedByte().toLong()
        return b0 or (b1 shl 8) or (b2 shl 16) or (b3 shl 24)
    }

    fun readUInt16Array(): List<Int> {
        val count = readUInt32().toInt().coerceIn(0, 4096)
        return List(count) { readUInt16() }
    }

    fun readString(): String {
        val length = input.readUnsignedByte()
        if (length <= 0) return ""
        val bytes = ByteArray((length - 1) * 2)
        input.readFully(bytes)
        input.skipBytes(2)
        return String(bytes, Charsets.UTF_16LE).trimEnd('\u0000')
    }
}

private data class PrinterResponseSummary(
    val sent: Boolean = true,
    val bytes: Int = 0,
    val operations: List<String> = emptyList(),
    val responses: List<String> = emptyList(),
    val responseDetails: List<String> = emptyList(),
    val statuses: List<String> = emptyList(),
    val jobProgress: List<String> = emptyList(),
    val sheetStatuses: List<String> = emptyList(),
    val impressionNums: List<String> = emptyList(),
) {
    val lastStatus: String?
        get() = statuses.lastOrNull()

    val lastJobProgress: String?
        get() = jobProgress.lastOrNull()

    val lastSheetStatus: String?
        get() = sheetStatuses.lastOrNull()

    val lastImpressionNum: String?
        get() = impressionNums.lastOrNull()

    operator fun plus(other: PrinterResponseSummary): PrinterResponseSummary {
        return PrinterResponseSummary(
            sent = sent && other.sent,
            bytes = bytes + other.bytes,
            operations = (operations + other.operations).distinct(),
            responses = (responses + other.responses).distinct(),
            responseDetails = (responseDetails + other.responseDetails).distinct(),
            statuses = statuses + other.statuses,
            jobProgress = jobProgress + other.jobProgress,
            sheetStatuses = sheetStatuses + other.sheetStatuses,
            impressionNums = impressionNums + other.impressionNums,
        )
    }

    fun toCompactLog(): String {
        if (!sent) return "send failed"
        if (bytes == 0) return "no response"

        return buildString {
            append("response bytes=$bytes")
            if (operations.isNotEmpty()) append(", op=${operations.joinToString("|")}")
            if (responses.isNotEmpty()) append(", response=${responses.joinToString("|")}")
            if (responseDetails.isNotEmpty()) append(", detail=${responseDetails.joinToString("|")}")
            lastStatus?.let { append(", status=$it") }
            lastJobProgress?.let { append(", job=$it") }
            lastSheetStatus?.let { append(", sheet=$it") }
            lastImpressionNum?.let { append(", impression=$it") }
        }
    }
}
