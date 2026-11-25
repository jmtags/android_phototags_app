package com.phototags.voucher

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.os.SystemClock
import android.util.Size
import android.view.MotionEvent
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.FrameLayout
import android.widget.TextView
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.core.UseCase
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import com.google.mlkit.vision.barcode.BarcodeScanner
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import com.phototags.AppDebugLog
import java.util.concurrent.TimeUnit
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/** A payment-only built-in camera preview. Never changes the photo camera preference
 * or calls unbindAll(), UVC, Canon PTP, printer drivers, or capture controllers. */
class VoucherScannerView(
    context: Context,
    private val owner: LifecycleOwner,
    private val requestPermission: () -> Unit,
    private val onVoucher: (String) -> String?,
) : FrameLayout(context) {
    private val previewView = PreviewView(context).apply {
        implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        scaleType = PreviewView.ScaleType.FILL_CENTER
        contentDescription = "Live voucher QR camera"
    }
    private val status = TextView(context).apply {
        text = "Starting voucher camera..."
        setTextColor(Color.WHITE)
        setBackgroundColor(0xCC111827.toInt())
        textSize = 16f
        gravity = Gravity.CENTER
        setPadding(dp(12), dp(8), dp(12), dp(8))
        accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
    }
    private val cameraButton = Button(context).apply {
        text = "Switch camera"
        isAllCaps = false
        contentDescription = "Switch voucher scanner between front and rear cameras"
        setOnClickListener {
            if (!hasPermission()) requestPermission()
            else { front = !front; startPreview() }
        }
    }
    private val scannerPreferences = context.getSharedPreferences("voucher_scanner", Context.MODE_PRIVATE)
    private var front = scannerPreferences.getBoolean("front_camera", false)
    private var camera: Camera? = null
    private var barcodeScanner: BarcodeScanner? = null
    private var loggedFrameError = false
    private val zoomButton = Button(context).apply {
        text = "Zoom 1x"
        isAllCaps = false
        contentDescription = "Change voucher scanner zoom"
        setOnClickListener {
            val current = camera ?: return@setOnClickListener
            val zoom = current.cameraInfo.zoomState.value ?: return@setOnClickListener
            val requested = when {
                zoom.zoomRatio < 1.4f -> 1.5f
                zoom.zoomRatio < 1.9f -> 2f
                else -> 1f
            }.coerceIn(zoom.minZoomRatio, zoom.maxZoomRatio)
            current.cameraControl.setZoomRatio(requested)
            text = "Zoom ${requested}x"
            focusAt(previewView.width / 2f, previewView.height / 2f)
        }
    }
    private val focusAgain = object : Runnable {
        override fun run() {
            if (camera == null || !isAttachedToWindow) return
            focusAt(previewView.width / 2f, previewView.height / 2f)
            postDelayed(this, 3000L)
        }
    }
    private var provider: ProcessCameraProvider? = null
    private var useCases = emptyArray<UseCase>()
    private var analysis: ImageAnalysis? = null
    private var executor: ExecutorService? = null
    @Volatile private var generation = 0
    private val deliveryPending = AtomicBoolean(false)

    init {
        setBackgroundColor(Color.BLACK)
        addView(previewView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        previewView.setOnTouchListener { view, event ->
            if (event.actionMasked == MotionEvent.ACTION_UP) {
                view.performClick()
                focusAt(event.x, event.y)
            }
            true
        }
        addView(object : View(context) {
            private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE; strokeWidth = dp(3).toFloat(); style = Paint.Style.STROKE
            }
            override fun onDraw(canvas: Canvas) {
                val side = minOf(width * 0.65f, height * 0.52f)
                val left = (width - side) / 2f
                val top = (height - side) / 2f
                canvas.drawRoundRect(left, top, left + side, top + side, dp(12).toFloat(), dp(12).toFloat(), paint)
            }
        }, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        addView(cameraButton, LayoutParams(LayoutParams.WRAP_CONTENT, dp(48), Gravity.TOP or Gravity.END).apply {
            topMargin = dp(8); marginEnd = dp(8)
        })
        addView(zoomButton, LayoutParams(LayoutParams.WRAP_CONTENT, dp(48), Gravity.TOP or Gravity.START).apply {
            topMargin = dp(8); marginStart = dp(8)
        })
        addView(status, LayoutParams(LayoutParams.MATCH_PARENT, dp(64), Gravity.BOTTOM))
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        startPreview()
    }

    override fun onDetachedFromWindow() {
        stopPreview()
        super.onDetachedFromWindow()
    }

    @androidx.annotation.OptIn(ExperimentalGetImage::class)
    fun startPreview() {
        stopPreview()
        if (!isAttachedToWindow) return
        if (!hasPermission()) {
            status.text = "Allow camera access to scan, or choose Type code."
            cameraButton.text = "Allow camera"
            return
        }
        cameraButton.text = "Switch camera"
        status.text = "Hold the voucher QR inside the frame"
        loggedFrameError = false
        val token = generation
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener({
            if (!isAttachedToWindow || token != generation) return@addListener
            try {
                val currentProvider = future.get()
                val preferred = if (front) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
                val fallback = if (front) CameraSelector.DEFAULT_BACK_CAMERA else CameraSelector.DEFAULT_FRONT_CAMERA
                val hasPreferred = currentProvider.hasCamera(preferred)
                val selector = if (hasPreferred) preferred else fallback
                if (!hasPreferred) front = !front
                check(currentProvider.hasCamera(selector)) { "No device camera available. Choose Type code." }
                scannerPreferences.edit().putBoolean("front_camera", front).apply()
                val rotation = display?.rotation ?: android.view.Surface.ROTATION_0
                val preview = Preview.Builder().setTargetRotation(rotation).build().also { it.surfaceProvider = previewView.surfaceProvider }
                val imageAnalysis = ImageAnalysis.Builder()
                    .setTargetRotation(rotation)
                    .setResolutionSelector(ResolutionSelector.Builder()
                        .setResolutionStrategy(ResolutionStrategy(Size(1280, 720), ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER))
                        .build())
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()
                val worker = Executors.newSingleThreadExecutor()
                executor = worker
                provider = currentProvider
                analysis = imageAnalysis
                useCases = arrayOf(preview, imageAnalysis)
                val gate = VoucherScanGate()
                val detector = BarcodeScanning.getClient(BarcodeScannerOptions.Builder()
                    .setBarcodeFormats(Barcode.FORMAT_QR_CODE).build())
                barcodeScanner = detector
                val mainExecutor = ContextCompat.getMainExecutor(context)
                var lastAnalysis = 0L
                var loggedFirstFrame = false
                fun active() = generation == token && isAttachedToWindow &&
                    owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
                fun deliver(code: String?) {
                    if (!active()) return
                    if (gate.observe(code, SystemClock.elapsedRealtime()) && code != null && deliveryPending.compareAndSet(false, true)) {
                        try { status.text = onVoucher(code) ?: "Voucher accepted" }
                        finally { deliveryPending.set(false) }
                    }
                }
                imageAnalysis.setAnalyzer(worker) { image ->
                    val lease = VoucherFrameLease { image.close() }
                    var asynchronous = false
                    try {
                        val now = SystemClock.elapsedRealtime()
                        if (generation == token && now - lastAnalysis >= 180L && !deliveryPending.get() &&
                            owner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                            lastAnalysis = now
                            if (!loggedFirstFrame) {
                                loggedFirstFrame = true
                                AppDebugLog.log("VOUCHER_SCAN", "First analysis frame ${image.width}x${image.height}; rotation=${image.imageInfo.rotationDegrees}; front=$front")
                            }
                            fun fallback() {
                                try {
                                    if (generation != token) return
                                    val plane = image.planes[0]
                                    val luma = VoucherQrDecoder.unpackY(plane.buffer, image.width, image.height, plane.rowStride, plane.pixelStride)
                                    val code = VoucherQrDecoder.decode(luma, image.width, image.height)
                                    post { deliver(code) }
                                } catch (error: Exception) { logFrameError(error) }
                                finally { lease.close() }
                            }
                            val mediaImage = image.image
                            if (mediaImage == null) {
                                fallback()
                            } else {
                                val input = InputImage.fromMediaImage(mediaImage, image.imageInfo.rotationDegrees)
                                detector.process(input).addOnCompleteListener(mainExecutor) { task ->
                                    var fallbackQueued = false
                                    try {
                                        if (!active()) return@addOnCompleteListener
                                        val code = if (task.isSuccessful) task.result.firstNotNullOfOrNull {
                                            it.rawValue?.takeIf { raw -> raw.isNotBlank() }
                                        } else null
                                        if (code != null) {
                                            deliver(code)
                                        } else {
                                            if (!task.isSuccessful) task.exception?.let(::logFrameError)
                                            // Keep the tested ZXing path as an independent fallback.
                                            worker.execute { fallback() }
                                            fallbackQueued = true
                                        }
                                    } catch (_: java.util.concurrent.RejectedExecutionException) {
                                        // The view was detached while detection was completing.
                                    } catch (error: Exception) { logFrameError(error) }
                                    finally { if (!fallbackQueued) lease.close() }
                                }
                                asynchronous = true
                            }
                        }
                    } catch (error: Exception) { logFrameError(error) }
                    finally { if (!asynchronous) lease.close() }
                }
                camera = currentProvider.bindToLifecycle(owner, selector, preview, imageAnalysis)
                val zoom = camera?.cameraInfo?.zoomState?.value
                zoomButton.text = "Zoom 1x"
                zoomButton.isEnabled = (zoom?.maxZoomRatio ?: 1f) > 1f
                status.text = "${if (front) "Front" else "Rear"} camera: hold the QR in the frame. Tap to focus."
                postDelayed(focusAgain, 700L)
                AppDebugLog.log("VOUCHER_SCAN", "Voucher scanner bound; front=$front; bundled ML Kit + ZXing fallback")
            } catch (error: Exception) {
                AppDebugLog.log("VOUCHER_SCAN", "Could not start voucher camera", error)
                stopPreview()
                status.text = "Camera unavailable. Try Switch camera or choose Type code."
            }
        }, ContextCompat.getMainExecutor(context))
    }

    private fun stopPreview() {
        generation++
        removeCallbacks(focusAgain)
        camera = null
        runCatching { barcodeScanner?.close() }
        barcodeScanner = null
        analysis?.clearAnalyzer()
        if (useCases.isNotEmpty()) runCatching { provider?.unbind(*useCases) }
        useCases = emptyArray()
        analysis = null
        provider = null
        executor?.shutdown()
        executor = null
        deliveryPending.set(false)
    }

    private fun focusAt(x: Float, y: Float) {
        val current = camera ?: return
        if (previewView.width == 0 || previewView.height == 0) return
        val point = previewView.meteringPointFactory.createPoint(x, y)
        val action = FocusMeteringAction.Builder(point, FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE)
            .setAutoCancelDuration(2, TimeUnit.SECONDS).build()
        if (current.cameraInfo.isFocusMeteringSupported(action)) {
            current.cameraControl.startFocusAndMetering(action)
        }
    }

    private fun logFrameError(error: Exception) {
        if (!loggedFrameError) {
            loggedFrameError = true
            AppDebugLog.log("VOUCHER_SCAN", "Voucher camera analysis failed", error)
            post { if (isAttachedToWindow) status.text = "Scanning needs a clearer view. Try focusing or Switch camera." }
        }
    }

    private fun hasPermission() = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
    private fun dp(value: Int) = (value * resources.displayMetrics.density + 0.5f).toInt()
}
