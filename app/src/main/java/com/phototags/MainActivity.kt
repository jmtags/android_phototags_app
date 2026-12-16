package com.phototags

import com.phototags.payments.*
import com.phototags.voucher.VoucherCodes
import com.phototags.voucher.VoucherCode
import com.phototags.voucher.VoucherRedemption
import com.phototags.voucher.VoucherQrCode
import com.phototags.voucher.VoucherScannerView
import com.phototags.print.PrintFailureRecovery

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PathMeasure
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.AnimatedImageDrawable
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.RippleDrawable
import android.graphics.drawable.StateListDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.CountDownTimer
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.provider.Settings
import android.text.Editable
import android.text.InputFilter
import android.text.InputType
import android.text.Layout
import android.text.StaticLayout
import android.text.TextUtils
import android.text.TextWatcher
import android.text.TextPaint
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.TextureView
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.RadioButton
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import android.animation.ValueAnimator
import android.view.animation.LinearInterpolator
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.MultiFormatWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import com.phototags.camera.CanonEosPtpCameraController
import com.phototags.camera.UvcCameraController
import com.phototags.coin.BluetoothCoinEvent
import com.phototags.coin.BluetoothCoinReader
import com.phototags.coin.CoinConnectionState
import com.phototags.coin.CoinReaderMessage
import com.phototags.coin.PairedCoinDevice
import com.phototags.print.CanonBjRaster3TestJob
import com.phototags.print.PrintJobObserver
import com.phototags.print.PrintSendResult
import com.phototags.print.CanonG1010Driver
import com.phototags.print.NewspaperEpsonA4Job
import com.phototags.print.EpsonEscp2TestJob
import com.phototags.print.ThermalEscPosJob
import com.phototags.print.BluetoothPrinterManager
import com.phototags.print.BluetoothPrintQuality
import com.phototags.print.UsbPrinterManager
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.LocalDate
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.concurrent.Executors
import java.util.concurrent.Future
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

@SuppressLint("SetTextI18n")
class MainActivity : ComponentActivity() {
    private enum class CameraSource(val displayName: String, val description: String) {
        ANDROID_CAMERA("Android Camera", "Use the device front camera, with rear camera fallback"),
        USB_WEBCAM("USB Webcam", "Use a UVC-compatible Logitech camera connected through USB OTG"),
        CANON_EOS_450D("Canon EOS 450D", "Use Canon EOS live-view frames over USB PTP"),
        CANON_EOS_M50("Canon EOS M50", "Use EOS M-series live-view frames over USB PTP"),
    }

    private enum class ActivePrinter(val displayName: String, val description: String) {
        CANON_G1010("Canon PIXMA G1010", "Full USB photo printing"),
        EPSON_L18050("Epson L18050", "Print final Photobooth and ID Photo output over USB OTG"),
        EPSON_L3210("Epson L3210", "Direct USB Epson EcoTank L3210 printing"),
        EPSON_L121("Epson L121", "Experimental direct USB Epson L-series printing"),
        DELI_ES423("Deli ES423 Thermal", "ESC/POS thermal printing on 48mm paper"),
        ESC_POS_80MM("VOZY G80 / ESC/POS 80mm", "USB or Bluetooth ESC/POS thermal printing on 80mm paper"),
    }

    private enum class AdminTab(val displayName: String) {
        SESSION("Session"),
        LICENSE("License"),
        DASHBOARD("Dashboard"),
        PAYMENTS("Payments"),
        BRANDING("Branding"),
        LAYOUT("Photobooth Layout"),
        RECEIPT_LAYOUT("Receipt Layout"),
        NEWSPAPER_LAYOUT("Newspaper Layout"),
        PRINT("Print"),
        COIN_READER("Coin Reader"),
        SECURITY("Security"),
        TOOLS("Tools"),
    }

    private enum class ScreenState {
        KIOSK,
        MODE_SELECTION,
        CAMERA,
        PAYMENT_METHOD,
        COIN_PAYMENT,
        QR_PAYMENT,
        VOUCHER_PAYMENT,
        PRINTING,
        THANK_YOU,
        SAVED_PHOTOS,
    }

    private enum class CoinPaymentTarget {
        START_PHOTOBOOTH,
        START_ID_PHOTO,
        START_RECEIPTBOOTH,
        START_NEWSPAPER,
    }

    private enum class TemplateEditTarget(val displayName: String) {
        FRAMES("Photo Frames"),
        BACKGROUND("Background"),
    }

    private enum class PhotoboothDecorMode {
        SIGNATURE,
        STICKERS,
    }

    private enum class ReceiptboothTemplate(
        val displayName: String,
        val description: String,
        val photoCount: Int,
        val subtitle: String,
        val previewResId: Int,
    ) {
        ONE_SHOT("1 Shot", "One shot, one memory", 1, "ONE SHOT - ONE MEMORY", R.drawable.receipt_58mm_1_shot),
        TWO_SHOTS("2 Shots", "Two stacked receipt moments", 2, "TWO MOMENTS", R.drawable.receipt_58mm_2_shots),
        THREE_SHOTS("3 Shots", "One feature photo with two supporting frames", 3, "THREE GOOD TIMES", R.drawable.receipt_58mm_3_shots),
        FOUR_SHOTS("4 Shots", "Four frame receipt story", 4, "FOUR FRAME STORY", R.drawable.receipt_58mm_4_shots),
    }

    private enum class ReceiptboothDesignTemplate(
        val displayName: String,
        val description: String,
        val drawableResId: Int,
        val photoLeft: Float,
        val photoTop: Float,
        val photoRight: Float,
        val photoBottom: Float,
    ) {
        SUPER_SNAP("Super Snap", "Comic cover", R.drawable.receipt_design_super_snap, 0.112f, 0.328f, 0.888f, 0.802f),
        SNAP_HERO("Snap Hero", "Hero card", R.drawable.receipt_design_snap_hero, 0.079f, 0.163f, 0.925f, 0.563f),
        PHOTOTAGS_TIMES("PhotoTags Times", "Front page", R.drawable.receipt_design_phototags_times, 0.052f, 0.379f, 0.950f, 0.708f),
        WANTED("Wanted", "Old West poster", R.drawable.receipt_design_wanted, 0.073f, 0.263f, 0.927f, 0.731f),
        FASHION("Fashion", "Magazine cover", R.drawable.receipt_design_fashion, 0.058f, 0.242f, 0.943f, 0.760f),
        IRON_THRONE("Iron Throne", "Royal fantasy poster", R.drawable.receipt_design_iron_throne, 0.052f, 0.176f, 0.948f, 0.705f),
        STAR_JEDI("Star Jedi", "Galactic adventure", R.drawable.receipt_design_star_jedi, 0.041f, 0.203f, 0.959f, 0.640f),
        HUNTERS_GUILD("Hunter's Guild", "Fantasy quest poster", R.drawable.receipt_design_hunters_guild, 0.040f, 0.210f, 0.960f, 0.642f),
        CAPTAIN_SNAP("Captain Snap", "Pirate wanted poster", R.drawable.receipt_design_captain_snap, 0.055f, 0.218f, 0.945f, 0.694f),
        WIZARDING_WORLD("Wizarding World", "Magic keepsake", R.drawable.receipt_design_wizarding_world, 0.050f, 0.209f, 0.950f, 0.669f),
        I_WANT_YOU("I Want You", "Recruitment poster", R.drawable.receipt_design_i_want_you, 0.036f, 0.185f, 0.964f, 0.758f),
        VOTE_FOR_ME("Vote For Me", "Campaign poster", R.drawable.receipt_design_vote_for_me, 0.041f, 0.286f, 0.959f, 0.766f),
    }

    private enum class ReceiptTemplateTextStyle {
        SANS_BOLD,
        SERIF_BOLD,
        MONO_BOLD,
    }

    private data class ReceiptTemplateTextField(
        val id: String,
        val label: String,
        val defaultText: String,
        val left: Float,
        val top: Float,
        val right: Float,
        val bottom: Float,
        val maxLines: Int = 2,
        val style: ReceiptTemplateTextStyle = ReceiptTemplateTextStyle.SANS_BOLD,
    )

    private enum class ReceiptboothFilter(
        val displayName: String,
        val description: String,
    ) {
        ORIGINAL("Original", "No photo filter"),
        CLASSIC("Classic", "Crisp thermal dots"),
        SOFT("Soft", "Smoother faces"),
        COMIC("Comic", "Bold traced edges"),
        IMAGEMAGICK("ImageMagick", "High contrast dither"),
    }

    private enum class PhotoboothStickerGroup(val displayName: String, val description: String) {
        CUTE_STICKERS("Cute stickers", "Original cute image stickers"),
        CUTE_HATS("Cute hats", "Glossy party hats, crowns, and headpieces"),
        CUTE_WIGS("Cute wigs", "Glossy wigs and playful hair props"),
        CUTE_GREETINGS("Cute greetings", "Word stickers for friends, love, Halloween, and New Year"),
        MENTAL_HEALTH("Mental health stickers", "Positive affirmation and mental health word stickers"),
        CUTE_EYE_STICKERS("Cute eye stikers", "Playful eyewear and expressive eye stickers"),
        HALLOWEEN_STICKERS("Halloween Stickers", "Cute cats, ghosts, pumpkins, and Halloween characters"),
        FUNNY_FACES("Funny Faces", "Emoji-style faces and funny expressions"),
        HEARTS("Hearts", "Love, hearts, and sweet words"),
        FLOWERS("Flowers", "Flower symbols and bright words"),
        PARTY("Party", "Party symbols and celebration words"),
        KIOSK_WOW("Kiosk Wow", "Bold photobooth words"),
        WACKY_WORDS("Wacky Words", "Playful comic-style words"),
    }

    private enum class PhotoDownloadStatus {
        IDLE,
        UPLOADING,
        READY,
        FAILED,
    }

    private data class PhotoboothSignatureStroke(
        val color: Int,
        val widthFraction: Float,
        val points: List<Pair<Float, Float>>,
        val isEraser: Boolean = false,
    )

    private data class PhotoboothSticker(
        val text: String,
        val color: Int,
        val drawableResId: Int? = null,
        val centerX: Float,
        val centerY: Float,
        val sizeFraction: Float,
        val rotationDegrees: Float,
    )

    private data class PhotoboothImageStickerOption(
        val label: String,
        val drawableResId: Int,
    )

    private data class PhotoDownloadState(
        val status: PhotoDownloadStatus = PhotoDownloadStatus.IDLE,
        val code: String = "",
        val qrUrl: String = "",
        val expiresAt: String = "",
        val gifAvailable: Boolean = false,
        val error: String = "",
    )

    private data class SessionBitmaps(
        val printBitmap: Bitmap,
        val downloadBitmap: Bitmap?,
    )

    private data class AppUpdateInfo(
        val versionCode: Long,
        val versionName: String,
        val apkUrl: String,
        val message: String,
    )

    private data class LicenseState(
        val status: String = "unknown",
        val licensed: Boolean = false,
        val licenseId: String? = null,
        val plan: String? = null,
        val expiresAt: String? = null,
        val trialStartedAt: String? = null,
        val trialEndsAt: String? = null,
        val serverTime: String? = null,
        val message: String = "",
    )

    private data class BusinessPairingState(
        val status: String = "not_paired",
        val businessId: String = "",
        val businessName: String = "",
        val paymentEnabled: Boolean = false,
        val qrphEnabled: Boolean = false,
        val pairedAt: String = "",
        val message: String = "",
    )

    private data class TransactionRecord(
        val transactionId: String,
        val timestampMillis: Long,
        val mode: String,
        val paymentMethod: String,
        val status: String,
        val amountCentavos: Int,
        val voucherCode: String?,
        val printsUsed: Int,
        val note: String,
        val syncStatus: String = TRANSACTION_SYNC_PENDING,
        val syncedAtMillis: Long? = null,
        val syncAttempts: Int = 0,
        val lastSyncError: String = "",
        val copiesRequested: Int? = null,
        val printStatus: String? = null,
        val businessId: String? = null,
        val deviceId: String? = null,
    )

    private data class TransactionSummary(
        val paidTotalCentavos: Int,
        val completedCount: Int,
        val coinCount: Int,
        val voucherCount: Int,
        val failedVoucherCount: Int,
        val receiptPrints: Int,
        val reprintBatches: Int,
        val reprintCopies: Int,
        val reprintAttention: Int,
    )

    private class TransactionLogDatabase(context: Context) :
        SQLiteOpenHelper(context, TRANSACTION_DB_NAME, null, TRANSACTION_DB_VERSION) {

        override fun onCreate(db: SQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE transactions (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    transaction_id TEXT NOT NULL UNIQUE,
                    timestamp_millis INTEGER NOT NULL,
                    mode TEXT NOT NULL,
                    payment_method TEXT NOT NULL,
                    status TEXT NOT NULL,
                    amount_centavos INTEGER NOT NULL,
                    voucher_code TEXT,
                    prints_used INTEGER NOT NULL,
                    note TEXT NOT NULL,
                    sync_status TEXT NOT NULL DEFAULT 'pending',
                    synced_at_millis INTEGER,
                    sync_attempts INTEGER NOT NULL DEFAULT 0,
                    last_sync_error TEXT NOT NULL DEFAULT '',
                    copies_requested INTEGER,
                    print_status TEXT,
                    business_id TEXT,
                    device_id TEXT
                )
                """.trimIndent(),
            )
            createReprintJournal(db)
            db.execSQL("CREATE INDEX idx_transactions_timestamp ON transactions(timestamp_millis)")
            db.execSQL("CREATE INDEX idx_transactions_status ON transactions(status)")
            db.execSQL("CREATE INDEX idx_transactions_sync_status ON transactions(sync_status)")
        }

        override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
            if (oldVersion < 2) {
                db.execSQL("ALTER TABLE transactions ADD COLUMN transaction_id TEXT")
                db.execSQL("ALTER TABLE transactions ADD COLUMN sync_status TEXT NOT NULL DEFAULT 'pending'")
                db.execSQL("ALTER TABLE transactions ADD COLUMN synced_at_millis INTEGER")
                db.execSQL("ALTER TABLE transactions ADD COLUMN sync_attempts INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE transactions ADD COLUMN last_sync_error TEXT NOT NULL DEFAULT ''")
                db.rawQuery("SELECT id FROM transactions WHERE transaction_id IS NULL OR transaction_id = ''", null).use { cursor ->
                    while (cursor.moveToNext()) {
                        val id = cursor.getLong(0)
                        db.update(
                            "transactions",
                            ContentValues().apply { put("transaction_id", "legacy-$id") },
                            "id = ?",
                            arrayOf(id.toString()),
                        )
                    }
                }
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS idx_transactions_transaction_id ON transactions(transaction_id)")
                db.execSQL("CREATE INDEX IF NOT EXISTS idx_transactions_sync_status ON transactions(sync_status)")
            }
            if (oldVersion < 3) {
                db.execSQL("ALTER TABLE transactions ADD COLUMN copies_requested INTEGER")
                db.execSQL("ALTER TABLE transactions ADD COLUMN print_status TEXT")
                db.execSQL("ALTER TABLE transactions ADD COLUMN business_id TEXT")
                db.execSQL("ALTER TABLE transactions ADD COLUMN device_id TEXT")
                createReprintJournal(db)
            }
        }

        private fun createReprintJournal(db: SQLiteDatabase) {
            db.execSQL("""CREATE TABLE IF NOT EXISTS reprint_batches (
                batch_id TEXT PRIMARY KEY, business_id TEXT NOT NULL, device_id TEXT NOT NULL, created_at INTEGER NOT NULL,
                job_states TEXT NOT NULL, finalized INTEGER NOT NULL DEFAULT 0)""")
        }

        @Synchronized fun beginReprint(batchId: String, copies: Int, businessId: String, deviceId: String) {
            require(copies in 1..MAX_REPRINT_COPIES)
            writableDatabase.insertOrThrow("reprint_batches", null, ContentValues().apply {
                put("batch_id", batchId)
                put("business_id", businessId)
                put("device_id", deviceId)
                put("created_at", System.currentTimeMillis())
                put("job_states", JSONArray(List(copies) { "queued" }).toString())
            })
        }

        fun markReprintSending(batchId: String, index: Int) {
            val finalized = updateReprint(batchId) { states ->
                check(states[index] == "queued") { "Reprint job is not queued" }
                states[index] = "sending"
            }
            check(finalized == null) { "Reprint batch already finalized; refusing another send" }
        }

        fun finishReprintJob(batchId: String, index: Int, result: PrintSendResult): ReprintTracking.Summary? =
            updateReprint(batchId) { states ->
                if (states[index] in listOf("queued", "sending")) {
                    states[index] = when (result) {
                        PrintSendResult.SENT -> "sent"
                        PrintSendResult.FAILED -> "failed"
                        PrintSendResult.UNKNOWN -> "unknown"
                    }
                    // Copies are dispatched serially. On failure, the remaining
                    // queued jobs are cancelled without sending more physical data.
                    if (result != PrintSendResult.SENT) states.indices.forEach {
                        if (states[it] == "queued") states[it] = "failed"
                    }
                }
            }

        fun recoverReprints() {
            val ids = buildList {
                readableDatabase.rawQuery("SELECT batch_id FROM reprint_batches WHERE finalized = 0", null).use { cursor ->
                    while (cursor.moveToNext()) add(cursor.getString(0))
                }
            }
            ids.forEach { id -> updateReprint(id) { states ->
                states.indices.forEach { if (states[it] in listOf("queued", "sending")) states[it] = "unknown" }
            } }
        }

        @Synchronized private fun updateReprint(batchId: String, mutate: (MutableList<String>) -> Unit): ReprintTracking.Summary? {
            val db = writableDatabase
            db.beginTransaction()
            try {
                var states: MutableList<String>? = null
                var businessId = ""
                var deviceId = ""
                var finalized = false
                db.rawQuery("SELECT business_id, job_states, finalized, device_id FROM reprint_batches WHERE batch_id = ?", arrayOf(batchId)).use { cursor ->
                    check(cursor.moveToFirst()) { "Missing reprint batch" }
                    businessId = cursor.getString(0)
                    deviceId = cursor.getString(3)
                    val array = JSONArray(cursor.getString(1))
                    states = MutableList(array.length()) { array.getString(it) }
                    finalized = cursor.getInt(2) != 0
                }
                val jobs = requireNotNull(states)
                if (!finalized) {
                    mutate(jobs)
                    val summary = ReprintTracking.summary(jobs)
                    if (summary != null) {
                        // Transaction and journal finalization commit atomically.
                        insert(TransactionRecord(transactionId = batchId, timestampMillis = System.currentTimeMillis(),
                            mode = "Reprint", paymentMethod = "none", status = summary.transactionStatus,
                            amountCentavos = 0, voucherCode = null, printsUsed = summary.copiesSent,
                            note = "Saved-photo reprint; complete data sent, physical output unconfirmed",
                            copiesRequested = summary.copiesRequested, printStatus = summary.printStatus, businessId = businessId, deviceId = deviceId),
                            requireSuccess = true)
                    }
                    db.update("reprint_batches", ContentValues().apply {
                        put("job_states", JSONArray(jobs).toString())
                        put("finalized", if (summary != null) 1 else 0)
                    }, "batch_id = ?", arrayOf(batchId))
                    db.setTransactionSuccessful()
                    return summary
                }
                db.setTransactionSuccessful()
                return ReprintTracking.summary(jobs)
            } finally {
                db.endTransaction()
            }
        }

        fun insert(record: TransactionRecord, requireSuccess: Boolean = false) {
            val inserted = writableDatabase.insert(
                "transactions",
                null,
                ContentValues().apply {
                    put("timestamp_millis", record.timestampMillis)
                    put("transaction_id", record.transactionId)
                    put("mode", record.mode)
                    put("payment_method", record.paymentMethod)
                    put("status", record.status)
                    put("amount_centavos", record.amountCentavos)
                    put("voucher_code", record.voucherCode)
                    put("prints_used", record.printsUsed)
                    put("note", record.note)
                    put("sync_status", record.syncStatus)
                    put("synced_at_millis", record.syncedAtMillis)
                    put("sync_attempts", record.syncAttempts)
                    put("last_sync_error", record.lastSyncError)
                    put("copies_requested", record.copiesRequested)
                    put("print_status", record.printStatus)
                    put("business_id", record.businessId)
                    put("device_id", record.deviceId)
                },
            )
            check(!requireSuccess || inserted != -1L) { "Could not durably record the transaction" }
        }

        fun summarySince(startMillis: Long): TransactionSummary {
            var paidTotal = 0
            var completed = 0
            var coin = 0
            var voucher = 0
            var failedVoucher = 0
            var receiptPrints = 0
            var reprintBatches = 0
            var reprintCopies = 0
            var reprintAttention = 0
            readableDatabase.rawQuery(
                """
                SELECT payment_method, status, amount_centavos, mode, prints_used, print_status
                FROM transactions
                WHERE timestamp_millis >= ?
                """.trimIndent(),
                arrayOf(startMillis.toString()),
            ).use { cursor ->
                while (cursor.moveToNext()) {
                    val method = cursor.getString(0)
                    val status = cursor.getString(1)
                    val amount = cursor.getInt(2)
                    val mode = cursor.getString(3)
                    val prints = cursor.getInt(4)
                    if (mode == "Reprint") {
                        reprintBatches++
                        reprintCopies += prints.coerceAtLeast(0)
                        if (cursor.getString(5) != "submitted") reprintAttention++
                    }
                    if (status == TRANSACTION_STATUS_COMPLETED) {
                        if (mode != "Reprint" || amount > 0) completed += 1
                        paidTotal += amount
                        if (method == TRANSACTION_METHOD_COIN) coin += 1
                        if (method == TRANSACTION_METHOD_VOUCHER) voucher += 1
                        if (mode == KioskMode.RECEIPTBOOTH.displayName) receiptPrints += prints.coerceAtLeast(0)
                    } else if (method == TRANSACTION_METHOD_VOUCHER) {
                        failedVoucher += 1
                    }
                }
            }
            return TransactionSummary(paidTotal, completed, coin, voucher, failedVoucher, receiptPrints, reprintBatches, reprintCopies, reprintAttention)
        }

        fun recent(limit: Int): List<TransactionRecord> {
            val safeLimit = limit.coerceIn(1, 100)
            return buildList {
                readableDatabase.rawQuery(
                    """
                    SELECT transaction_id, timestamp_millis, mode, payment_method, status, amount_centavos, voucher_code, prints_used, note,
                        sync_status, synced_at_millis, sync_attempts, last_sync_error, copies_requested, print_status, business_id, device_id
                    FROM transactions
                    ORDER BY timestamp_millis DESC
                    LIMIT ?
                    """.trimIndent(),
                    arrayOf(safeLimit.toString()),
                ).use { cursor ->
                    while (cursor.moveToNext()) {
                        add(
                            TransactionRecord(
                                transactionId = cursor.getString(0),
                                timestampMillis = cursor.getLong(1),
                                mode = cursor.getString(2),
                                paymentMethod = cursor.getString(3),
                                status = cursor.getString(4),
                                amountCentavos = cursor.getInt(5),
                                voucherCode = cursor.getString(6),
                                printsUsed = cursor.getInt(7),
                                note = cursor.getString(8),
                                syncStatus = cursor.getString(9),
                                syncedAtMillis = if (cursor.isNull(10)) null else cursor.getLong(10),
                                syncAttempts = cursor.getInt(11),
                                lastSyncError = cursor.getString(12),
                                copiesRequested = if (cursor.isNull(13)) null else cursor.getInt(13),
                                printStatus = cursor.getString(14),
                                businessId = cursor.getString(15),
                                deviceId = cursor.getString(16),
                            ),
                        )
                    }
                }
            }
        }

        fun pendingSync(limit: Int, businessId: String, deviceId: String): List<TransactionRecord> {
            val safeLimit = limit.coerceIn(1, 100)
            return buildList {
                readableDatabase.rawQuery(
                    """
                    SELECT transaction_id, timestamp_millis, mode, payment_method, status, amount_centavos, voucher_code, prints_used, note,
                        sync_status, synced_at_millis, sync_attempts, last_sync_error, copies_requested, print_status, business_id, device_id
                    FROM transactions
                    WHERE sync_status != ? AND (mode != 'Reprint' OR (business_id = ? AND device_id = ?))
                    ORDER BY CASE WHEN sync_status = 'pending' THEN 0 ELSE 1 END,
                        sync_attempts ASC, timestamp_millis ASC
                    LIMIT ?
                    """.trimIndent(),
                    arrayOf(TRANSACTION_SYNC_SYNCED, businessId, deviceId, safeLimit.toString()),
                ).use { cursor ->
                    while (cursor.moveToNext()) {
                        add(
                            TransactionRecord(
                                transactionId = cursor.getString(0),
                                timestampMillis = cursor.getLong(1),
                                mode = cursor.getString(2),
                                paymentMethod = cursor.getString(3),
                                status = cursor.getString(4),
                                amountCentavos = cursor.getInt(5),
                                voucherCode = cursor.getString(6),
                                printsUsed = cursor.getInt(7),
                                note = cursor.getString(8),
                                syncStatus = cursor.getString(9),
                                syncedAtMillis = if (cursor.isNull(10)) null else cursor.getLong(10),
                                syncAttempts = cursor.getInt(11),
                                lastSyncError = cursor.getString(12),
                                copiesRequested = if (cursor.isNull(13)) null else cursor.getInt(13),
                                printStatus = cursor.getString(14),
                                businessId = cursor.getString(15),
                                deviceId = cursor.getString(16),
                            ),
                        )
                    }
                }
            }
        }

        fun pendingSyncCount(): Int =
            readableDatabase.rawQuery(
                "SELECT COUNT(*) FROM transactions WHERE sync_status != ?",
                arrayOf(TRANSACTION_SYNC_SYNCED),
            ).use { cursor ->
                if (cursor.moveToFirst()) cursor.getInt(0) else 0
            }

        fun markSynced(transactionIds: Collection<String>, syncedAtMillis: Long) {
            if (transactionIds.isEmpty()) return
            val db = writableDatabase
            db.beginTransaction()
            try {
                transactionIds.forEach { transactionId ->
                    db.update(
                        "transactions",
                        ContentValues().apply {
                            put("sync_status", TRANSACTION_SYNC_SYNCED)
                            put("synced_at_millis", syncedAtMillis)
                            put("last_sync_error", "")
                        },
                        "transaction_id = ?",
                        arrayOf(transactionId),
                    )
                }
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
        }

        fun markSyncFailed(transactionIds: Collection<String>, error: String) {
            if (transactionIds.isEmpty()) return
            val db = writableDatabase
            db.beginTransaction()
            try {
                transactionIds.forEach { transactionId ->
                    db.execSQL(
                        """
                        UPDATE transactions
                        SET sync_status = ?, sync_attempts = sync_attempts + 1, last_sync_error = ?
                        WHERE transaction_id = ?
                        """.trimIndent(),
                        arrayOf(TRANSACTION_SYNC_FAILED, error.take(180), transactionId),
                    )
                }
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
        }
    }

    private data class LocalPhoto(
        val uri: Uri,
        val fileName: String,
        val dateFolder: String,
        val dateAddedSeconds: Long,
    )

    private data class LocalPhotoFolder(
        val name: String,
        val photoCount: Int,
        val newestDateAddedSeconds: Long,
    )

    private data class PrintSettings(
        val newspaperAdminLayout: NewspaperAdminLayout,
        val savedBoothThemes: List<SavedBoothTheme>,
        val kioskMode: KioskMode,
        val activePrinter: ActivePrinter,
        val thermalBluetoothEnabled: Boolean,
        val bluetoothPrinterAddress: String?,
        val bluetoothPrintQuality: BluetoothPrintQuality,
        val imageMode: CanonBjRaster3TestJob.ImageMode,
        val paperSize: CanonBjRaster3TestJob.PaperSize,
        val mediaType: CanonBjRaster3TestJob.MediaType,
        val photoPrintSpeed: CanonBjRaster3TestJob.PhotoPrintSpeed,
        val epsonHorizontalOffsetHundredths: Int,
        val epsonVerticalOffsetHundredths: Int,
        val epsonBorderlessEnabled: Boolean,
        val colorBrightness: Int,
        val colorVibrance: Int,
        val colorContrast: Int,
        val cameraSource: CameraSource,
        val cameraTimerSeconds: Int,
        val boothMirrorMode: Boolean,
        val sessionRetakeRetryLimit: Int,
        val boothDecorPageEnabled: Boolean,
        val showMainReprintButton: Boolean,
        val showAdminButtonOnMainPage: Boolean,
        val showHeaderOnMainPage: Boolean,
        val requireAdminPin: Boolean,
        val idPhotoShowGallerySelect: Boolean,
        val landingBusinessName: String,
        val receiptboothUseBrandingName: Boolean,
        val newspaperUseBrandingName: Boolean,
        val landingTagline: String,
        val landingBusinessNameColor: Int,
        val landingTaglineColor: Int,
        val landingBackgroundUri: String?,
        val landingBackgroundOverlayPercent: Int,
        val landingLogoUri: String?,
        val photoboothAutoPrint: Boolean,
        val photoboothLockAdminTemplate: Boolean,
        val photoboothSigningEnabled: Boolean,
        val photoboothDownloadQrEnabled: Boolean,
        val visibleBoothTemplates: Set<PhotoLayoutComposer.BoothTemplate>,
        val visiblePhotoboothStickerGroups: Set<PhotoboothStickerGroup>,
        val sessionOrientation: PhotoLayoutComposer.PrintOrientation,
        val printOrientation: PhotoLayoutComposer.PrintOrientation,
        val boothTemplate: PhotoLayoutComposer.BoothTemplate,
        val customTemplateBackgroundUri: String?,
        val customTemplateBackgroundTemplate: PhotoLayoutComposer.BoothTemplate?,
        val customTemplateFrames: List<PhotoLayoutComposer.PhotoFrame>,
        val customTemplateBackgroundPlacement: PhotoLayoutComposer.BackgroundPlacement,
        val customTemplateBackgroundInFront: Boolean,
        val customTemplateStickers: List<PhotoboothSticker>,
        val receiptboothTemplate: ReceiptboothTemplate,
        val receiptboothLockAdminTemplate: Boolean,
        val receiptboothCustomBackgroundUri: String?,
        val receiptboothCustomBackgroundDesign: ReceiptboothDesignTemplate?,
        val receiptboothCustomFrames: List<PhotoLayoutComposer.PhotoFrame>,
        val receiptboothCustomBackgroundPlacement: PhotoLayoutComposer.BackgroundPlacement,
        val receiptboothCustomBackgroundInFront: Boolean,
        val receiptboothCustomStickers: List<PhotoboothSticker>,
        val receiptboothCustomTextColor: Int,
        val receiptboothTemplateTextOverrides: Map<String, String>,
        val receiptboothMaxPrintCopies: Int,
        val receiptPrintBrightness: Int,
        val receiptPrintDarkness: Int,
    )

    private data class ModeMenuSettingsSnapshot(
        val visibleModes: Set<KioskMode>,
        val printerProfiles: Map<KioskMode, ModePrinterSettings>,
        val newspaperDefaultTemplate: NewspaperTemplate,
    )

    private data class ReceiptboothLayoutSnapshot(
        val backgroundUri: String?,
        val backgroundDesign: ReceiptboothDesignTemplate?,
        val frames: List<PhotoLayoutComposer.PhotoFrame>,
        val backgroundPlacement: PhotoLayoutComposer.BackgroundPlacement,
        val backgroundInFront: Boolean,
        val stickers: List<PhotoboothSticker>,
        val textColor: Int,
        val templateTextOverrides: Map<String, String>,
        val selectedFrame: Int,
        val selectedStickerIndex: Int,
        val editTarget: TemplateEditTarget,
    )

    private data class SessionPrintRequest(
        val kioskMode: KioskMode,
        val thermalBluetoothEnabled: Boolean,
        val bluetoothPrinterAddress: String?,
        val bluetoothPrintQuality: BluetoothPrintQuality,
        val boothImageUris: List<Uri>,
        val selectedImageUri: Uri?,
        val boothTemplate: PhotoLayoutComposer.BoothTemplate,
        val customBoothTemplateBackgroundUri: String?,
        val customBoothTemplateBackgroundTemplate: PhotoLayoutComposer.BoothTemplate?,
        val customBoothTemplateFrames: List<PhotoLayoutComposer.PhotoFrame>,
        val customBoothTemplateBackgroundPlacement: PhotoLayoutComposer.BackgroundPlacement,
        val customBoothTemplateBackgroundInFront: Boolean,
        val customBoothTemplateStickers: List<PhotoboothSticker>,
        val idLayout: PhotoLayoutComposer.IdLayout,
        val idBackground: IdBackgroundProcessor.Background,
        val idPhotoPlacement: PhotoLayoutComposer.ImagePlacement,
        val imageMode: CanonBjRaster3TestJob.ImageMode,
        val paperSize: CanonBjRaster3TestJob.PaperSize,
        val printOrientation: PhotoLayoutComposer.PrintOrientation,
        val mediaType: CanonBjRaster3TestJob.MediaType,
        val photoPrintSpeed: CanonBjRaster3TestJob.PhotoPrintSpeed,
        val epsonHorizontalOffsetHundredths: Int,
        val epsonVerticalOffsetHundredths: Int,
        val epsonBorderlessEnabled: Boolean,
        val photoboothSignatureStrokes: List<PhotoboothSignatureStroke>,
        val photoboothStickers: List<PhotoboothSticker>,
        val receiptboothTemplate: ReceiptboothTemplate,
        val receiptboothPrintCopies: Int,
        val receiptboothPhotoPlacements: List<ReceiptPhotoPlacement>,
        val receiptboothUseAdminTemplate: Boolean,
        val receiptboothCustomBackgroundUri: String?,
        val receiptboothCustomBackgroundDesign: ReceiptboothDesignTemplate?,
        val receiptboothCustomFrames: List<PhotoLayoutComposer.PhotoFrame>,
        val receiptboothCustomBackgroundPlacement: PhotoLayoutComposer.BackgroundPlacement,
        val receiptboothCustomBackgroundInFront: Boolean,
        val receiptboothCustomStickers: List<PhotoboothSticker>,
        val receiptboothDesignTemplate: ReceiptboothDesignTemplate,
        val receiptboothTemplateTextOverrides: Map<String, String>,
        val receiptboothBrandName: String?,
        val receiptboothFilter: ReceiptboothFilter,
        val receiptPrintBrightness: Int,
        val receiptPrintDarkness: Int,
        val colorBrightness: Int,
        val colorVibrance: Int,
        val colorContrast: Int,
        val activePrinter: ActivePrinter,
        val newspaperFrameCount: Int,
        val newspaperTemplate: NewspaperTemplate,
        val newspaperZodiac: NewspaperZodiac?,
        val newspaperBrandName: String?,
        val newspaperCustomLayout: NewspaperAdminLayout?,
    )

    private lateinit var printerManager: UsbPrinterManager
    private lateinit var bluetoothPrinterManager: BluetoothPrinterManager
    private var thermalBluetoothEnabled = false
    private var bluetoothPrinterAddress: String? = null
    private var bluetoothPrintQuality = BluetoothPrintQuality.QUALITY
    private var printerSettingsChanged: (() -> Unit)? = null
    private val printerBluetoothPermissionLauncher = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        val onChanged = printerSettingsChanged ?: { refreshAdminScreen() }
        printerSettingsChanged = null
        if (granted) showBluetoothPrinterPicker(onChanged)
        else showStatusMessage("Nearby devices permission is required for Bluetooth printing", true)
    }
    private lateinit var usbCameraController: UvcCameraController
    private lateinit var canonEosCameraController: CanonEosPtpCameraController
    private lateinit var printerStatusDot: View
    private lateinit var printerStatusText: TextView
    private lateinit var headerBarView: View
    private lateinit var headerAccentView: View
    private lateinit var headerVisibilityHoldZone: View
    private lateinit var headerTitleText: TextView
    private lateinit var headerModeText: TextView
    private lateinit var coinCreditBalanceText: TextView
    private lateinit var stepLabel: TextView
    private lateinit var stepTitle: TextView
    private lateinit var stepProgressOne: View
    private lateinit var stepProgressTwo: View
    private lateinit var stepBarView: View
    private lateinit var stepContainer: FrameLayout
    private lateinit var footerView: View
    private lateinit var backButton: Button
    private lateinit var nextButton: Button
    private lateinit var nextButtonColumn: LinearLayout
    private lateinit var nextButtonFrame: FrameLayout
    private lateinit var receiptPrintCopiesControl: View
    private lateinit var receiptPrintCopiesText: TextView
    private lateinit var progress: ProgressBar
    private lateinit var adminButton: Button
    private lateinit var reprintButton: Button
    private var reprintInitializingOverlay: View? = null
    private val adminRevealHandler = Handler(Looper.getMainLooper())
    private var adminRevealRunnable: Runnable? = null
    private var adminButtonRevealed = false
    private val headerVisibilityHandler = Handler(Looper.getMainLooper())
    private var headerVisibilityRunnable: Runnable? = null
    private var kioskHeaderRevealed = false

    private var selectedImageUri: Uri? = null
    private var selectedImageName = ""
    private var previewBitmap: Bitmap? = null
    private var idBackgroundPreviewBitmap: Bitmap? = null
    private val boothImageUris = mutableListOf<Uri>()
    private val boothPreviewBitmaps = mutableListOf<Bitmap>()
    private val templatePreviewCache = mutableMapOf<String, Bitmap>()
    private val stickerBitmapCache = mutableMapOf<Int, Bitmap>()
    private var layoutPreviewBitmap: Bitmap? = null
    private var currentStep = 0
    private var isBusy = false
    private var kioskMode = KioskMode.RECEIPTBOOTH
    private var visibleCustomerModes = KioskModeMenu.modes.toSet()
    private val modePrinterProfiles = mutableMapOf<KioskMode, ModePrinterSettings>()
    private var activePrinter = ActivePrinter.CANON_G1010
    private var boothTemplate = PhotoLayoutComposer.BoothTemplate.DOUBLE_STRIP
    private var customTemplateBackgroundUri: String? = null
    private var savedBoothThemes = emptyList<SavedBoothTheme>()
    private val editingThemeIds = mutableMapOf<SavedBoothTheme.Mode, String>()
    private val selectedThemeIds = mutableMapOf<SavedBoothTheme.Mode, String>()
    private val themeSessionDrafts = mutableMapOf<SavedBoothTheme.Mode, Map<String, String>>()
    private val savedThemePages = mutableMapOf<SavedBoothTheme.Mode, Int>()
    private var themeLibraryReadError = false
    private var customTemplateBackgroundTemplate: PhotoLayoutComposer.BoothTemplate? = null
    private var customTemplateFrames = PhotoLayoutComposer.CustomBoothTemplate.defaultFrames()
    private var customTemplateBackgroundPlacement = PhotoLayoutComposer.BackgroundPlacement.default()
    private var customTemplateBackgroundInFront = false
    private val customTemplateStickers = mutableListOf<PhotoboothSticker>()
    private var selectedCustomTemplateStickerIndex = -1
    private var selectedCustomTemplateFrame = 0
    private var templateEditTarget = TemplateEditTarget.FRAMES
    private var idLayout = PhotoLayoutComposer.IdLayout.TWO_BY_TWO
    private var idBackground = IdBackgroundProcessor.Background.ORIGINAL
    private var idPhotoPlacement = PhotoLayoutComposer.ImagePlacement.default()
    private var receiptboothTemplate = ReceiptboothTemplate.ONE_SHOT
    private var receiptboothPrintCopies = 1
    private val receiptboothPhotoPlacements = mutableListOf<ReceiptPhotoPlacement>()
    private var receiptboothMaxPrintCopies = MAX_REPRINT_COPIES
    private var receiptPrintBrightness = DEFAULT_RECEIPT_PRINT_BRIGHTNESS
    private var receiptPrintDarkness = DEFAULT_RECEIPT_PRINT_DARKNESS
    private var receiptboothLockAdminTemplate = false
    private var receiptboothCustomBackgroundUri: String? = null
    private var receiptboothCustomBackgroundDesign: ReceiptboothDesignTemplate? = null
    private var receiptboothCustomFrames = defaultReceiptboothCustomFrames(1)
    private var receiptboothCustomBackgroundPlacement = PhotoLayoutComposer.BackgroundPlacement.default()
    private var receiptboothCustomBackgroundInFront = false
    private val receiptboothCustomStickers = mutableListOf<PhotoboothSticker>()
    private var receiptboothCustomTextColor = Color.BLACK
    private val receiptboothTemplateTextOverrides = mutableMapOf<String, String>()
    private var selectedReceiptboothCustomFrame = 0
    private var selectedReceiptboothCustomStickerIndex = -1
    private var receiptboothTemplateEditTarget = TemplateEditTarget.FRAMES
    private val receiptboothUndoStack = mutableListOf<ReceiptboothLayoutSnapshot>()
    private val receiptboothRedoStack = mutableListOf<ReceiptboothLayoutSnapshot>()
    private var receiptboothDesignTemplate = ReceiptboothDesignTemplate.SUPER_SNAP
    private var receiptboothFilter = ReceiptboothFilter.CLASSIC
    private var imageMode = CanonBjRaster3TestJob.ImageMode.COLOR
    private var paperSize = CanonBjRaster3TestJob.PaperSize.PHOTO_4R
    private var sessionOrientation = PhotoLayoutComposer.PrintOrientation.PORTRAIT
    private var printOrientation = PhotoLayoutComposer.PrintOrientation.PORTRAIT
    private var mediaType = CanonBjRaster3TestJob.MediaType.GLOSSY_PHOTO
    private var photoPrintSpeed = CanonBjRaster3TestJob.DEFAULT_PHOTO_PRINT_SPEED
    private var epsonHorizontalOffsetHundredths = DEFAULT_EPSON_HORIZONTAL_OFFSET_HUNDREDTHS
    private var epsonVerticalOffsetHundredths = DEFAULT_EPSON_VERTICAL_OFFSET_HUNDREDTHS
    private var epsonBorderlessEnabled = DEFAULT_EPSON_BORDERLESS_ENABLED
    private var colorBrightness = CanonBjRaster3TestJob.DEFAULT_COLOR_BRIGHTNESS
    private var colorVibrance = CanonBjRaster3TestJob.DEFAULT_COLOR_VIBRANCE
    private var colorContrast = CanonBjRaster3TestJob.DEFAULT_COLOR_CONTRAST
    private var boothMirrorMode = false
    private var receiptCameraMirrorMode = false
    private var cameraSource = CameraSource.ANDROID_CAMERA
    private var cameraTimerSeconds = DEFAULT_CAMERA_TIMER_SECONDS
    private var sessionRetakeRetryLimit = DEFAULT_SESSION_RETAKE_RETRY_LIMIT
    private var boothDecorPageEnabled = true
    private var sessionRetakeRetriesUsed = 0
    private var showMainReprintButton = false
    private var showAdminButtonOnMainPage = false
    private var showHeaderOnMainPage = false
    private var requireAdminPin = false
    private var idPhotoShowGallerySelect = true
    private var landingBusinessName = ""
    private var receiptboothUseBrandingName = false
    private var newspaperUseBrandingName = false
    private var landingTagline = ""
    private var landingBusinessNameColor = DEFAULT_LANDING_BUSINESS_NAME_COLOR
    private var landingTaglineColor = DEFAULT_LANDING_TAGLINE_COLOR
    private var landingBackgroundUri: String? = null
    private var landingBackgroundOverlayPercent = DEFAULT_LANDING_BACKGROUND_OVERLAY_PERCENT
    private var landingLogoUri: String? = null
    private var photoboothAutoPrint = false
    private var photoboothLockAdminTemplate = false
    private var photoboothSigningEnabled = false
    private var photoboothDownloadQrEnabled = true
    private var visibleBoothTemplates: Set<PhotoLayoutComposer.BoothTemplate> = PhotoLayoutComposer.BoothTemplate.entries.toSet()
    private var photoboothSignaturePenColor = Color.WHITE
    private var newspaperTemplate = NewspaperTemplate.DAILY_MOMENT
    private var newspaperAdminLayout = NewspaperAdminLayout.create()
    private var newspaperSelectedLayout: NewspaperAdminLayout? = null
    private var newspaperLayoutTextExpanded = false
    private var newspaperDefaultTemplate = NewspaperTemplate.DAILY_MOMENT
    private var newspaperFrameCount = 4
    // Retain only the sign for this session. Birth dates never enter app state or print requests.
    private var newspaperZodiac: NewspaperZodiac? = null
    private var newspaperBirthDateDialog: AlertDialog? = null
    private var newspaperSessionImageMode: CanonBjRaster3TestJob.ImageMode? = null
    private var newspaperStickerGroup: PhotoboothStickerGroup? = null
    private var newspaperSignaturePenColor = Color.BLACK
    private var receiptboothSignaturePenColor = Color.BLACK
    private var photoboothPenColor: Int
        get() = when (kioskMode) {
            KioskMode.NEWSPAPER -> newspaperSignaturePenColor
            KioskMode.RECEIPTBOOTH -> receiptboothSignaturePenColor
            else -> photoboothSignaturePenColor
        }
        set(value) {
            if (kioskMode == KioskMode.NEWSPAPER) newspaperSignaturePenColor = value
            else if (kioskMode == KioskMode.RECEIPTBOOTH) receiptboothSignaturePenColor = value
            else photoboothSignaturePenColor = value
        }
    private var photoboothEraserEnabled = false
    private var photoboothDecorMode = PhotoboothDecorMode.STICKERS
    private var selectedPhotoboothStickerIndex = -1
    private var photoboothDecorScrollY = 0
    private var photoboothStickerCarouselX = 0
    private var receiptboothStickerCarouselX = 0
    private var receiptboothDesignSelectorScrollY = 0
    private var photoboothPortraitCuteIconsExpanded = false
    private val photoboothSignatureStrokes = mutableListOf<PhotoboothSignatureStroke>()
    private val photoboothSignatureRedoStrokes = mutableListOf<PhotoboothSignatureStroke>()
    private val photoboothStickers = mutableListOf<PhotoboothSticker>()
    private var visiblePhotoboothStickerGroups: Set<PhotoboothStickerGroup> = PhotoboothStickerGroup.entries.toSet()
    private var isAdmin = false
    private var adminSnapshot: PrintSettings? = null
    private var adminModeMenuSnapshot: ModeMenuSettingsSnapshot? = null
    private var adminTab = AdminTab.SESSION
    private var adminScrollY = 0
    private var adminTabsExpanded = false
    private var adminLayoutPhotoboothTemplatesExpanded = false
    private var adminLayoutVisibleTemplatesExpanded = false
    private var adminLayoutVisibleIconGroupsExpanded = false
    private var photoboothTemplateScrollY = 0
    private var photoboothTemplateCarouselX = 0
    private var photoboothPortraitTemplatesExpanded = false
    private var receiptboothTemplateScrollY = 0
    private var receiptboothPortraitTemplatesExpanded = false
    private var screenState = ScreenState.KIOSK
    private var cameraProvider: ProcessCameraProvider? = null
    private var imageCapture: ImageCapture? = null
    private var cameraCountdown: CountDownTimer? = null
    private var liveCameraCaptureInProgress = false
    private var liveCameraLastCaptureUri: Uri? = null
    private var liveCameraLastPreviewBitmap: Bitmap? = null
    private var liveCameraStatusText: TextView? = null
    private var liveCameraCapturePreview: ImageView? = null
    private var photoboothSequenceTimer: CountDownTimer? = null
    private var thankYouCountdown: CountDownTimer? = null
    private var printingDisplayTimer: CountDownTimer? = null
    private var photoboothAutoPrintTimer: CountDownTimer? = null
    private var awaitingPhotoPrint = false
    private var printJobSubmitted = false
    private var sessionPrintFailed = false
    private var photoDownloadState = PhotoDownloadState()
    private var photoDownloadQrBitmap: Bitmap? = null
    private var photoDownloadGeneration = 0L
    private var localGalleryFolder: String? = null
    private var localGallerySelectedPhoto: LocalPhoto? = null
    private var activeReprintBatchId: String? = null
    private var localGalleryReprintCopies = 1
    private var appUpdateDialogShown = false
    private var licenseKey = ""
    private var licenseState = LicenseState()
    private var licenseBusy = false
    private var licenseActivationPolling = false
    private var licenseActivationPollDeadlineMs = 0L
    private var licenseActivationOpenedBrowser = false
    private var lastLicenseRefreshMs = 0L
    private var licensePaywallDialog: AlertDialog? = null
    private val licensePollHandler = Handler(Looper.getMainLooper())
    private val licensePollRunnable = object : Runnable {
        override fun run() {
            pollPaidLicenseActivation()
        }
    }
    private lateinit var transactionDatabase: TransactionLogDatabase
    private var businessPairingState = BusinessPairingState()
    private var businessPairingBusy = false
    private val qrExecutor = Executors.newSingleThreadExecutor()
    private val qrHandler = Handler(Looper.getMainLooper())
    private val qrToken by lazy { DevicePaymentToken(this) }
    private val qrCore by lazy {
        QrPaymentCore(QrJobStore(File(noBackupFilesDir, "qr-payment-journal")),
            QrPaymentApi(LICENSE_BASE_URL) { qrToken.load(businessPairingState.businessId, licenseDeviceId()) })
    }
    private var qrLocalEnabled = false
    private var qrJournalReady = false
    private var qrTesting = false
    private var qrSettings: QrSettings? = null
    private var qrSettingsError = "Refresh payment setup to check availability"
    private var qrLastRefreshSuccess = 0L
    private var qrRefreshAttempt = 0L
    private var qrSetupBusy = false
    private val qrSetupCallbacks = mutableListOf<(Boolean) -> Unit>()
    private var qrAccountGeneration = 0
    private var qrForeground = false
    private var qrActiveId: String? = null
    private var qrFulfillmentId: String? = null
    private var qrCreating = false
    private var qrRequestBusy = false
    private var qrCurrentJob: QrJob? = null
    private var qrImageBitmap: Bitmap? = null
    private var qrMessage = ""
    private var qrFailureCount = 0
    private var qrReviewJobs: List<QrJob> = emptyList()
    private val qrPollRunnable = Runnable { pollQrPayment() }
    private var photoboothPrintPriceCentavos = DEFAULT_PHOTOBOOTH_PRICE_CENTAVOS
    private var idPhotoPrintPriceCentavos = DEFAULT_ID_PHOTO_PRICE_CENTAVOS
    private var reprintPriceCentavos = DEFAULT_REPRINT_PRICE_CENTAVOS
    private var receiptboothPricePerPrintCentavos = DEFAULT_RECEIPTBOOTH_PRICE_CENTAVOS
    private var newspaperPrintPriceCentavos = DEFAULT_NEWSPAPER_PRICE_CENTAVOS
    private var allowFreePrintingWhenUnpaired = true
    private var coinReaderPaymentEnabled = false
    private var voucherPaymentEnabled = false
    private var voucherPaymentAmountLabelVisible = true
    private val voucherCodes = mutableListOf<VoucherCode>()
    private var voucherManualEntry = false
    private var voucherCodeDraft = ""
    private var voucherPermissionRequested = false
    private var voucherScannerView: VoucherScannerView? = null
    private var voucherPrintPreparing = false
    private var toolsTabUnlocked = false
    private var phototagsHeaderTapCount = 0
    private val logBuffer = StringBuilder()
    private lateinit var coinReader: BluetoothCoinReader
    private var coinSelectedDeviceAddress: String? = null
    private var coinConnectionState = CoinConnectionState.DISCONNECTED
    private var coinLastRawMessage = "None"
    private var coinParsedValue: Int? = null
    private var coinEsp32Total: Int? = null
    private var coinLocalTestTotal = 0
    private var coinValidEventCount = 0
    private var coinDiagnosticError = "None"
    private var coinAutoConnectEnabled = false
    private var coinPermissionRequestConnectAfterGrant = false
    private var coinPermissionRequestShownThisSession = false
    private var coinPaymentTarget: CoinPaymentTarget? = null
    private var coinPaymentRequiredCentavos = 0
    private var coinPaymentPaidCentavos = 0
    private var coinPaymentCompleting = false
    private var coinCreditBalanceCentavos = 0
    private var currentSessionCoinPaymentCentavos = 0
    private var currentSessionVoucherPaid = false
    private var voucherExitWarningVisible = false
    private var voucherCountdownResume: (() -> Unit)? = null
    private var transactionSyncBusy = false
    private var transactionSyncLastMessage = ""
    private var transactionSyncLastAttemptMs = 0L
    private val transactionSyncHandler = Handler(Looper.getMainLooper())
    private val transactionSyncRetry = Runnable { syncPendingTransactions(force = true) }
    private val coinDiagnosticLog = ArrayDeque<String>()
    private var coinDialog: AlertDialog? = null
    private var coinDialogBody: LinearLayout? = null
    private val printPreparationExecutor = Executors.newSingleThreadExecutor()
    private val gifPreparationExecutor = Executors.newSingleThreadExecutor()
    private val photoDownloadExecutor = Executors.newSingleThreadExecutor()
    private val appUpdateExecutor = Executors.newSingleThreadExecutor()
    private val licenseExecutor = Executors.newSingleThreadExecutor()
    private val galleryLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@registerForActivityResult
        runCatching {
            contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        selectPhoto(uri, displayName(uri))
    }
    private val customTemplateBackgroundLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@registerForActivityResult
        runCatching {
            contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        customTemplateBackgroundUri = uri.toString()
        customTemplateBackgroundTemplate = null
        boothTemplate = PhotoLayoutComposer.BoothTemplate.CUSTOM
        refreshAdminScreen()
        showStatusMessage("Custom photobooth background selected", false)
    }
    private val receiptboothBackgroundLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@registerForActivityResult
        runCatching {
            contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        receiptboothCustomBackgroundUri = uri.toString()
        receiptboothCustomBackgroundDesign = null
        receiptboothLockAdminTemplate = true
        refreshAdminScreen()
        showStatusMessage("Custom receiptbooth background selected", false)
    }
    private val landingBackgroundLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@registerForActivityResult
        runCatching {
            contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        landingBackgroundUri = uri.toString()
        refreshAdminScreen()
        showStatusMessage("Landing background selected", false)
    }
    private val landingLogoLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@registerForActivityResult
        runCatching {
            contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        landingLogoUri = uri.toString()
        refreshAdminScreen()
        showStatusMessage("Landing logo selected", false)
    }
    private val voucherCameraPermissionLauncher = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        if (screenState == ScreenState.VOUCHER_PAYMENT && !voucherManualEntry) voucherScannerView?.startPreview()
    }
    private val cameraPermissionLauncher = registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        AppDebugLog.log("CAMERA", "Runtime camera permission result: granted=$granted; source=${cameraSource.displayName}")
        if (granted) {
            showCameraScreen()
        } else {
            showStatusMessage("Camera permission is required for the selected camera", true)
        }
    }
    private val bluetoothPermissionLauncher = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { results ->
        val granted = requiredBluetoothPermissions().all { results[it] == true || ContextCompat.checkSelfPermission(this, it) == PackageManager.PERMISSION_GRANTED }
        addCoinLog(if (granted) "Bluetooth permission granted" else "Bluetooth permission denied")
        updateCoinBaseState()
        if (granted && coinPermissionRequestConnectAfterGrant) {
            coinPermissionRequestConnectAfterGrant = false
            selectSingleCoinReaderIfAvailable()
            if (coinCanConnect()) {
                connectCoinReader()
            } else {
                refreshCoinReaderUi()
            }
        } else if (granted && coinAutoConnectEnabled) {
            runCoinAutoConnect(requestPermissionIfNeeded = false)
        } else {
            coinPermissionRequestConnectAfterGrant = false
            refreshCoinReaderUi()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AppDebugLog.initialize(this)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = handleKioskBack()
        })
        deleteExpiredCaptureFiles()
        transactionDatabase = TransactionLogDatabase(this)
        transactionDatabase.recoverReprints()
        loadPrintSettings()
        ensureAdminSecurityInitialized()
        loadLicenseSettings()
        loadBusinessPaymentSettings()
        qrLocalEnabled = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).getBoolean("qrph_device_enabled", false)
        executeQrWork {
            runCatching { qrCore.recover() }.onSuccess { jobs -> runOnUiThread { qrReviewJobs = jobs; qrJournalReady = true } }
                .onFailure { runOnUiThread { qrSettingsError = "Payment journal unavailable. Admin review required." } }
        }
        AppDebugLog.log("SETTINGS", "Camera source: ${cameraSource.displayName}; mode: ${kioskMode.displayName}")
        applyAppOrientation()
        printerManager = UsbPrinterManager(this, CanonG1010Driver(), ::handlePrinterMessage)
        bluetoothPrinterManager = BluetoothPrinterManager(this, ::handlePrinterMessage)
        usbCameraController = UvcCameraController(this)
        canonEosCameraController = CanonEosPtpCameraController(this)
        coinReader = BluetoothCoinReader(this, ::handleCoinReaderEvent)
        updateCoinBaseState()
        setContentView(buildKioskView())
        enterImmersiveMode()
        if (hasAcceptedPolicies()) {
            startKioskAfterPolicyGate()
        } else {
            showPolicyConsentDialog()
        }
    }

    private fun startKioskAfterPolicyGate() {
        showStep(0)
        updatePrinterStatus("Looking for ${activePrinter.displayName}", STATUS_WAITING)
        if (activePrinter.isEpson() || activePrinter.isThermal()) {
            probeActiveEpsonPrinter()
        } else {
            printerManager.describeAttachedDevices()
        }
        checkForAppUpdate()
        refreshLicenseFromServer()
        handleActivationDeepLink(intent)
    }

    private fun ActivePrinter.isEpson(): Boolean =
        this == ActivePrinter.EPSON_L18050 || this == ActivePrinter.EPSON_L3210 || this == ActivePrinter.EPSON_L121

    private fun ActivePrinter.usesEpson4rPhotoPath(): Boolean =
        this == ActivePrinter.EPSON_L18050 || this == ActivePrinter.EPSON_L3210

    private fun ActivePrinter.isThermal(): Boolean =
        this == ActivePrinter.DELI_ES423 || this == ActivePrinter.ESC_POS_80MM

    private fun ActivePrinter.thermalPrintWidthDots(): Int = when (this) {
        ActivePrinter.ESC_POS_80MM -> ThermalEscPosJob.ESC_POS_80MM_PRINT_WIDTH_DOTS
        else -> ThermalEscPosJob.DELI_ES423_PRINT_WIDTH_DOTS
    }

    private fun ActivePrinter.thermalPaperLabel(): String = when (this) {
        ActivePrinter.ESC_POS_80MM -> "80mm"
        else -> "48mm"
    }

    private fun handlePhototagsHeaderTap() {
        if (toolsTabUnlocked) return
        phototagsHeaderTapCount += 1
        if (phototagsHeaderTapCount >= TOOLS_TAB_UNLOCK_TAPS) {
            toolsTabUnlocked = true
            phototagsHeaderTapCount = 0
            showStatusMessage("Tools unlocked", false)
            if (isAdmin) refreshAdminScreen()
        }
    }

    private fun probeActiveEpsonPrinter() {
        if (activePrinter.isThermal() && thermalBluetoothEnabled) {
            val error = bluetoothPrinterManager.availabilityError()
            val selected = bluetoothPrinterManager.pairedDevices().firstOrNull { it.address == bluetoothPrinterAddress }
            updatePrinterStatus(error ?: selected?.let { "Bluetooth printer: ${it.name}" } ?: "Select a paired Bluetooth printer",
                if (error == null && selected != null) STATUS_WAITING else STATUS_ERROR)
            return
        }
        when (activePrinter) {
            ActivePrinter.EPSON_L18050 -> printerManager.probeEpsonL18050()
            ActivePrinter.EPSON_L3210 -> printerManager.probeEpsonL3210()
            ActivePrinter.EPSON_L121 -> printerManager.probeEpsonL121()
            ActivePrinter.DELI_ES423 -> printerManager.probeDeliEs423()
            ActivePrinter.ESC_POS_80MM -> printerManager.probeDeliEs423()
            ActivePrinter.CANON_G1010 -> printerManager.describeAttachedDevices()
        }
    }

    private fun applyPrinterDefaults() {
        if (kioskMode == KioskMode.NEWSPAPER) {
            paperSize = CanonBjRaster3TestJob.PaperSize.A4
            mediaType = CanonBjRaster3TestJob.MediaType.PLAIN
            printOrientation = PhotoLayoutComposer.PrintOrientation.PORTRAIT
            photoPrintSpeed = CanonBjRaster3TestJob.PhotoPrintSpeed.BALANCED
            epsonBorderlessEnabled = false
            boothDecorPageEnabled = true
            thermalBluetoothEnabled = false
        }
        if ((kioskMode == KioskMode.PHOTOBOOTH || kioskMode == KioskMode.ID_PHOTO) &&
            activePrinter.usesEpson4rPhotoPath()
        ) {
            paperSize = CanonBjRaster3TestJob.PaperSize.PHOTO_4R
        }
    }

    private fun effectivePhotoPaperSize(): CanonBjRaster3TestJob.PaperSize =
        if ((kioskMode == KioskMode.PHOTOBOOTH || kioskMode == KioskMode.ID_PHOTO) &&
            activePrinter.usesEpson4rPhotoPath()
        ) {
            CanonBjRaster3TestJob.PaperSize.PHOTO_4R
        } else {
            paperSize
        }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) enterImmersiveMode()
    }

    override fun onResume() {
        super.onResume()
        qrForeground = true
        refreshQrPaymentSetup(force = false)
        if (qrActiveId != null) { renderQrPaymentScreen(); pollQrPayment() } else reconcileQrReviewJobs()
        if (licenseActivationOpenedBrowser && licenseActivationPolling) {
            pollPaidLicenseActivation()
        } else {
            refreshUnlicensedDeviceOnResume()
        }
        syncPendingTransactions()
        updateCoinBaseState()
        if (isAdmin && adminTab == AdminTab.COIN_READER) {
            runCoinAutoConnect(requestPermissionIfNeeded = false)
        } else {
            refreshCoinReaderDialog()
        }
    }

    override fun onPause() {
        qrForeground = false
        qrHandler.removeCallbacksAndMessages(null)
        super.onPause()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (hasAcceptedPolicies()) {
            handleActivationDeepLink(intent)
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        setContentView(buildKioskView())
        enterImmersiveMode()
        if (!hasAcceptedPolicies()) {
            showPolicyConsentDialog()
            return
        }
        when {
            qrActiveId != null || qrCreating -> renderQrPaymentScreen()
            isAdmin -> showAdminScreen(preserveSnapshot = true)
            screenState == ScreenState.MODE_SELECTION -> showModeSelectionScreen()
            screenState == ScreenState.CAMERA -> showCameraScreen()
            screenState == ScreenState.PAYMENT_METHOD -> showPaymentMethodScreen(
                target = checkNotNull(coinPaymentTarget),
                requiredCentavos = coinPaymentRequiredCentavos,
                resetPayment = false,
            )
            screenState == ScreenState.COIN_PAYMENT -> showCoinPaymentScreen(
                target = checkNotNull(coinPaymentTarget),
                requiredCentavos = coinPaymentRequiredCentavos,
                resetPayment = false,
            )
            screenState == ScreenState.VOUCHER_PAYMENT -> showVoucherPaymentScreen(
                target = checkNotNull(coinPaymentTarget),
                requiredCentavos = coinPaymentRequiredCentavos,
                resetPayment = false,
            )
            screenState == ScreenState.PRINTING -> showPrintingScreen()
            screenState == ScreenState.THANK_YOU -> showThankYouScreen()
            screenState == ScreenState.SAVED_PHOTOS -> showSavedPhotosScreen(localGalleryFolder, localGallerySelectedPhoto)
            else -> showStep(currentStep.coerceAtMost(lastStepForMode()))
        }
    }

    private fun handleKioskBack() {
        if (screenState == ScreenState.QR_PAYMENT) { cancelQrPayment(); return }
        when {
            screenState == ScreenState.CAMERA -> closeCameraScreen()
            screenState == ScreenState.PAYMENT_METHOD ||
                screenState == ScreenState.COIN_PAYMENT ||
                screenState == ScreenState.VOUCHER_PAYMENT -> cancelCoinPayment()
            screenState == ScreenState.PRINTING -> Unit
            screenState == ScreenState.THANK_YOU -> startNewSession()
            screenState == ScreenState.SAVED_PHOTOS -> handleSavedPhotosBack()
            isAdmin -> closeAdmin(save = true)
            screenState == ScreenState.MODE_SELECTION -> showStep(LANDING_STEP)
            currentStep > 0 -> handlePaidCoinSessionBackOrRun { showStep(previousStepForCurrentMode()) }
            else -> Unit
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_UP &&
            screenState == ScreenState.KIOSK &&
            kioskMode == KioskMode.LIVE_CAMERA &&
            currentStep == PHOTO_STEP
        ) {
            val captureKey = when (event.keyCode) {
                KeyEvent.KEYCODE_CAMERA,
                KeyEvent.KEYCODE_VOLUME_UP,
                KeyEvent.KEYCODE_VOLUME_DOWN,
                KeyEvent.KEYCODE_ENTER,
                KeyEvent.KEYCODE_DPAD_CENTER,
                KeyEvent.KEYCODE_SPACE -> true
                else -> false
            }
            if (captureKey) {
                captureLiveCameraPhoto()
                return true
            }
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onDestroy() {
        qrHandler.removeCallbacksAndMessages(null)
        qrExecutor.shutdown()
        qrImageBitmap?.recycle()
        AppDebugLog.log("APP", "MainActivity onDestroy")
        adminRevealRunnable?.let(adminRevealHandler::removeCallbacks)
        adminRevealRunnable = null
        adminButtonRevealed = false
        headerVisibilityRunnable?.let(headerVisibilityHandler::removeCallbacks)
        headerVisibilityRunnable = null
        stopCameraSession()
        if (::coinReader.isInitialized) coinReader.disconnect(emitState = false)
        photoboothSequenceTimer?.cancel()
        thankYouCountdown?.cancel()
        printingDisplayTimer?.cancel()
        photoboothAutoPrintTimer?.cancel()
        licensePollHandler.removeCallbacks(licensePollRunnable)
        printerManager.close()
        bluetoothPrinterManager.close()
        usbCameraController.destroy()
        canonEosCameraController.destroy()
        printPreparationExecutor.shutdownNow()
        gifPreparationExecutor.shutdownNow()
        photoDownloadExecutor.shutdownNow()
        appUpdateExecutor.shutdownNow()
        transactionSyncHandler.removeCallbacks(transactionSyncRetry)
        licenseExecutor.shutdownNow()
        clearSessionPhotos()
        stickerBitmapCache.values.forEach { it.recycle() }
        stickerBitmapCache.clear()
        super.onDestroy()
    }

    private fun buildKioskView(): View {
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(COLOR_BACKGROUND)
            headerBarView = buildHeader()
            addView(headerBarView)
            headerAccentView = View(this@MainActivity).apply {
                background = GradientDrawable(
                    GradientDrawable.Orientation.LEFT_RIGHT,
                    intArrayOf(COLOR_CAMERA, COLOR_ACCENT, COLOR_PRINT),
                )
            }
            addView(headerAccentView, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(4)))
            stepBarView = buildStepBar()
            addView(stepBarView)
            addView(FrameLayout(this@MainActivity).apply {
                stepContainer = FrameLayout(this@MainActivity)
                addView(stepContainer, FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT,
                ))
                footerView = buildFooter()
                addView(footerView, FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    Gravity.BOTTOM,
                ))
            }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
        }
        headerVisibilityHoldZone = View(this).apply {
            isClickable = true
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            setBackgroundColor(Color.TRANSPARENT)
            elevation = dp(20).toFloat()
            installHeaderVisibilityPress(this)
        }
        return FrameLayout(this).apply {
            setBackgroundColor(COLOR_BACKGROUND)
            addView(content, FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT,
            ))
            addView(headerVisibilityHoldZone, FrameLayout.LayoutParams(dp(76), dp(76), Gravity.TOP or Gravity.END))
            coinCreditBalanceText = TextView(this@MainActivity).apply {
                textSize = 13f
                setTextColor(Color.WHITE)
                typeface = Typeface.DEFAULT_BOLD
                includeFontPadding = false
                gravity = Gravity.CENTER
                setPadding(dp(12), dp(8), dp(12), dp(8))
                background = roundedDrawable(COLOR_PRINT, 8, Color.argb(120, 255, 255, 255))
                elevation = dp(18).toFloat()
                visibility = View.GONE
            }
            addView(coinCreditBalanceText, FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.TOP or Gravity.END,
            ).apply {
                topMargin = dp(10)
                rightMargin = dp(10)
            })
            post { updateHeaderVisibility() }
        }
    }

    private fun buildHeader(): View {
        headerTitleText = TextView(this).apply {
            text = "PhotoTags"
            textSize = 22f
            setTextColor(Color.WHITE)
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
            includeFontPadding = false
            setOnClickListener { handlePhototagsHeaderTap() }
        }
        headerModeText = TextView(this).apply {
            text = kioskMode.displayName
            textSize = 11f
            setTextColor(COLOR_HEADER_TEXT)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            includeFontPadding = false
            setPadding(0, dp(3), 0, 0)
        }
        adminButton = Button(this).apply {
            text = "Admin"
            styleSecondaryButton(this, COLOR_ACCENT)
            textSize = 12f
            setPadding(dp(9), 0, dp(9), 0)
            setCompoundDrawablesWithIntrinsicBounds(android.R.drawable.ic_menu_manage, 0, 0, 0)
            compoundDrawableTintList = ColorStateList.valueOf(COLOR_ACCENT)
            compoundDrawablePadding = dp(6)
            visibility = View.GONE
            setOnClickListener { openAdminFromButton() }
        }
        reprintButton = Button(this).apply {
            text = "+"
            contentDescription = "Open saved photos"
            styleSecondaryButton(this, COLOR_PRINT)
            textSize = 24f
            typeface = Typeface.DEFAULT_BOLD
            setPadding(0, 0, 0, dp(2))
            visibility = View.GONE
            setOnClickListener { showSavedPhotosScreen() }
        }
        printerStatusDot = View(this).apply { background = circleDrawable(STATUS_WAITING) }
        printerStatusText = TextView(this).apply {
            textSize = 12f
            setTextColor(COLOR_HEADER_TEXT)
            maxWidth = dp(132)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        val status = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(11), dp(8), dp(11), dp(8))
            background = roundedDrawable(COLOR_HEADER_PANEL, 8)
            addView(printerStatusDot, LinearLayout.LayoutParams(dp(9), dp(9)).apply { marginEnd = dp(7) })
            addView(printerStatusText)
        }
        installAdminRevealPress(headerModeText)
        installAdminRevealPress(status)
        return LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(18), dp(13), dp(18), dp(13))
            setBackgroundColor(COLOR_HEADER)
            elevation = dp(2).toFloat()
            addView(LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.VERTICAL
                addView(headerTitleText)
                addView(headerModeText)
            }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            addView(reprintButton, LinearLayout.LayoutParams(dp(46), dp(40)).apply { marginEnd = dp(8) })
            addView(adminButton, LinearLayout.LayoutParams(dp(96), dp(40)).apply { marginEnd = dp(8) })
            addView(status)
        }
    }

    private fun installAdminRevealPress(view: View) {
        view.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    adminRevealRunnable?.let(adminRevealHandler::removeCallbacks)
                    adminRevealRunnable = Runnable {
                        if (showAdminButtonOnMainPage) {
                            showStatusMessage("Admin button is already visible", false)
                        } else {
                            adminButtonRevealed = !adminButtonRevealed
                            updateAdminButtonVisibility()
                            showStatusMessage(if (adminButtonRevealed) "Admin button shown" else "Admin button hidden", false)
                        }
                    }
                    adminRevealHandler.postDelayed(checkNotNull(adminRevealRunnable), ADMIN_REVEAL_PRESS_MS)
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    adminRevealRunnable?.let(adminRevealHandler::removeCallbacks)
                    adminRevealRunnable = null
                }
            }
            true
        }
    }

    private fun installHeaderVisibilityPress(view: View) {
        view.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    headerVisibilityRunnable?.let(headerVisibilityHandler::removeCallbacks)
                    headerVisibilityRunnable = Runnable {
                        if (canToggleKioskHeader()) {
                            kioskHeaderRevealed = !kioskHeaderRevealed
                            adminButtonRevealed = kioskHeaderRevealed
                            updateHeaderVisibility()
                            updateAdminButtonVisibility()
                            showStatusMessage(
                                if (kioskHeaderRevealed) {
                                    "Header and Admin button shown"
                                } else {
                                    "Hidden main-page controls restored"
                                },
                                false,
                            )
                        }
                    }
                    headerVisibilityHandler.postDelayed(checkNotNull(headerVisibilityRunnable), HEADER_VISIBILITY_PRESS_MS)
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    headerVisibilityRunnable?.let(headerVisibilityHandler::removeCallbacks)
                    headerVisibilityRunnable = null
                }
            }
            true
        }
    }

    private fun canToggleKioskHeader(): Boolean = false

    private fun updateHeaderVisibility() {
        if (!::headerBarView.isInitialized || !::headerAccentView.isInitialized) return
        val headerHiddenForBoothCamera =
            screenState == ScreenState.CAMERA &&
                (kioskMode == KioskMode.PHOTOBOOTH || kioskMode == KioskMode.RECEIPTBOOTH || kioskMode == KioskMode.NEWSPAPER)
        val headerHiddenBySetting = !showHeaderOnMainPage &&
            !isAdmin &&
            screenState == ScreenState.KIOSK &&
            currentStep == LANDING_STEP
        val headerVisible = !headerHiddenForBoothCamera && (!headerHiddenBySetting || kioskHeaderRevealed)
        headerBarView.visibility = if (headerVisible) View.VISIBLE else View.GONE
        headerAccentView.visibility = if (headerVisible) View.VISIBLE else View.GONE
        if (::headerVisibilityHoldZone.isInitialized) {
            headerVisibilityHoldZone.visibility = if (canToggleKioskHeader()) View.VISIBLE else View.GONE
        }
        updateCoinCreditBalanceUi()
    }

    private fun updateAdminButtonVisibility() {
        if (!::adminButton.isInitialized) return
        if (::reprintButton.isInitialized) {
            reprintButton.visibility = if (
                isAdmin ||
                (showMainReprintButton &&
                    screenState == ScreenState.KIOSK &&
                    currentStep == LANDING_STEP &&
                    !isAdmin)
            ) {
                View.VISIBLE
            } else {
                View.GONE
            }
        }
        adminButton.visibility = if (
            (showAdminButtonOnMainPage || adminButtonRevealed) &&
            screenState == ScreenState.KIOSK &&
            currentStep == LANDING_STEP &&
            !isAdmin
        ) {
            View.VISIBLE
        } else {
            View.GONE
        }
    }

    private fun hideHeaderActionButtons() {
        if (::adminButton.isInitialized) adminButton.visibility = View.GONE
        if (::reprintButton.isInitialized) reprintButton.visibility = View.GONE
        updateHeaderVisibility()
    }

    private fun openAdminFromButton() {
        if (requireAdminPin) {
            showAdminPinDialog()
        } else if (!isBusy && !isAdmin) {
            showAdminScreen()
        }
    }

    private fun buildStepBar(): View {
        stepLabel = TextView(this).apply {
            textSize = 11f
            setTextColor(COLOR_ACCENT)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            includeFontPadding = false
        }
        stepTitle = TextView(this).apply {
            textSize = 23f
            setTextColor(COLOR_TEXT)
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
            includeFontPadding = false
            setPadding(0, dp(5), 0, 0)
        }
        stepProgressOne = View(this).apply { background = roundedDrawable(COLOR_BORDER, 2) }
        stepProgressTwo = View(this).apply { background = roundedDrawable(COLOR_BORDER, 2) }
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(22), dp(17), dp(22), dp(13))
            setBackgroundColor(COLOR_SURFACE)
            addView(stepLabel)
            addView(stepTitle)
            addView(LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                addView(stepProgressOne, LinearLayout.LayoutParams(0, dp(4), 1f).apply { marginEnd = dp(4) })
                addView(stepProgressTwo, LinearLayout.LayoutParams(0, dp(4), 1f).apply { marginStart = dp(4) })
            }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(4)).apply {
                topMargin = dp(13)
            })
        }
    }

    private fun buildFooter(): View {
        backButton = Button(this).apply {
            text = "Back"
            styleSecondaryButton(this, COLOR_MUTED)
            setOnClickListener {
                when {
                    screenState == ScreenState.CAMERA -> closeCameraScreen()
                    isAdmin -> closeAdmin(save = true)
                    isBoothRetryStep() -> retryBoothCapture()
                    else -> handlePaidCoinSessionBackOrRun { showStep(previousStepForCurrentMode()) }
                }
            }
        }
        nextButton = Button(this).apply {
            textSize = 16f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            isAllCaps = false
            includeFontPadding = false
            letterSpacing = 0f
            minWidth = 0
            minHeight = 0
            setPadding(dp(18), 0, dp(18), 0)
            setTextColor(Color.WHITE)
            background = primaryButtonBackground()
            elevation = dp(4).toFloat()
            setOnClickListener {
                when {
                    isAdmin -> saveAdminSettingsInPlace()
                    kioskMode == KioskMode.NEWSPAPER && currentStep == PHOTO_STEP -> startNewspaperSession()
                    kioskMode == KioskMode.RECEIPTBOOTH && currentStep == RECEIPT_TEMPLATE_STEP -> {
                        startReceiptboothSession()
                    }
                    currentStep == lastStepForMode() -> printSelectedPhoto()
                    shouldSkipPhotoboothTemplateStep() && currentStep == PHOTO_STEP -> showStep(PHOTOBOOTH_SIGN_STEP)
                    else -> showStep(currentStep + 1)
                }
            }
        }
        progress = ProgressBar(this).apply { visibility = View.GONE }
        receiptPrintCopiesControl = buildReceiptPrintCopiesControl()
        nextButtonFrame = FrameLayout(this).apply {
            addView(nextButton, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, dp(54)))
            addView(progress, FrameLayout.LayoutParams(dp(28), dp(28), Gravity.CENTER))
        }
        nextButtonColumn = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END
            addView(receiptPrintCopiesControl, LinearLayout.LayoutParams(dp(168), dp(54)).apply {
                marginEnd = dp(8)
            })
            addView(nextButtonFrame, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(54),
            ))
        }
        return LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(dp(22), dp(12), dp(22), dp(16))
            gravity = Gravity.BOTTOM
            setBackgroundColor(Color.TRANSPARENT)
            elevation = 0f
            addView(backButton, LinearLayout.LayoutParams(dp(104), dp(54)).apply { marginEnd = dp(10) })
            addView(nextButtonColumn, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        }
    }

    private fun buildReceiptPrintCopiesControl(): View = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER
        visibility = View.GONE
        fun countButton(label: String, action: () -> Unit): Button = Button(this@MainActivity).apply {
            text = label
            textSize = 20f
            typeface = Typeface.DEFAULT_BOLD
            isAllCaps = false
            includeFontPadding = false
            minWidth = 0
            minHeight = 0
            setPadding(0, 0, 0, 0)
            setTextColor(Color.WHITE)
            background = premiumButtonBackground(
                fillColor = Color.argb(178, 0, 0, 0),
                strokeColor = Color.argb(110, 255, 255, 255),
                rippleColor = COLOR_RIPPLE_LIGHT,
            )
            elevation = 0f
            setOnClickListener {
                action()
                updateReceiptPrintCopiesControl()
            }
        }
        addView(countButton("-") {
            receiptboothPrintCopies = (receiptboothPrintCopies - 1).coerceAtLeast(1)
        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f))
        receiptPrintCopiesText = TextView(this@MainActivity).apply {
            textSize = 12f
            setTextColor(Color.WHITE)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            includeFontPadding = false
            maxLines = 2
            setLineSpacing(0f, 0.92f)
            background = roundedDrawable(Color.argb(178, 0, 0, 0), 8, Color.argb(110, 255, 255, 255))
        }
        addView(receiptPrintCopiesText, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1.55f).apply {
            marginStart = dp(4)
            marginEnd = dp(4)
        })
        addView(countButton("+") {
            receiptboothPrintCopies = (receiptboothPrintCopies + 1).coerceAtMost(receiptboothMaxPrintCopies)
        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f))
    }

    private fun updateReceiptPrintCopiesControl() {
        if (!::receiptPrintCopiesControl.isInitialized || !::receiptPrintCopiesText.isInitialized) return
        val paymentEnabled = licenseState.licensed && (coinReaderPaymentEnabled || voucherPaymentEnabled || qrLocalEnabled)
        val paidStepOneSelector = paymentEnabled && currentStep == RECEIPT_TEMPLATE_STEP
        val manualStepTwoSelector = !paymentEnabled && currentStep == RECEIPT_DECOR_STEP
        val visible = !isAdmin &&
            screenState == ScreenState.KIOSK &&
            kioskMode == KioskMode.RECEIPTBOOTH &&
            (paidStepOneSelector || manualStepTwoSelector)
        receiptboothPrintCopies = receiptboothPrintCopies.coerceIn(1, receiptboothMaxPrintCopies)
        val printLabel = if (receiptboothPrintCopies == 1) "1 print" else "${receiptboothPrintCopies} prints"
        val totalPrice = formatPhpCentavos(receiptboothSessionPriceCentavos())
        receiptPrintCopiesText.text = if (paymentEnabled) "$printLabel\n$totalPrice" else printLabel
        receiptPrintCopiesText.contentDescription = if (paymentEnabled) {
            "$printLabel, ${formatPhpCentavos(receiptboothPricePerPrintCentavos)} per print, total $totalPrice"
        } else {
            printLabel
        }
        receiptPrintCopiesControl.visibility = if (visible) View.VISIBLE else View.GONE
    }

    private fun showStep(index: Int) {
        val finalStep = lastStepForMode()
        if (isBusy || index !in 0..finalStep) return
        if (kioskMode == KioskMode.PHOTOBOOTH && index == PHOTO_STEP) {
            startPhotoboothCameraSequence()
            return
        }
        if (shouldSkipPhotoboothTemplateStep() && index == REVIEW_STEP) {
            showStep(PHOTOBOOTH_SIGN_STEP)
            return
        }
        if (kioskMode == KioskMode.PHOTOBOOTH && index == REVIEW_STEP && photoboothLockAdminTemplate) {
            if (boothDecorPageEnabled && photoboothSigningEnabled) {
                showStep(PHOTOBOOTH_SIGN_STEP)
            } else {
                currentStep = REVIEW_STEP
                printSelectedPhoto()
            }
            return
        }
        if ((kioskMode == KioskMode.PHOTOBOOTH && currentStep == PHOTOBOOTH_SIGN_STEP) ||
            (kioskMode == KioskMode.RECEIPTBOOTH && currentStep == RECEIPT_DECOR_STEP) ||
            (kioskMode == KioskMode.NEWSPAPER && currentStep == REVIEW_STEP)
        ) {
            photoboothDecorScrollY = currentPhotoboothDecorScrollView()?.scrollY ?: photoboothDecorScrollY
        }
        stopSpecialScreenEffects()
        if (!(kioskMode == KioskMode.LIVE_CAMERA && index == PHOTO_STEP)) {
            canonEosCameraController.stop()
        }
        screenState = ScreenState.KIOSK
        isAdmin = false
        currentStep = index
        updateStepProgress(index)
        val titles = when (kioskMode) {
            KioskMode.PHOTOBOOTH -> if (shouldSkipPhotoboothTemplateStep()) {
                arrayOf("", "Take four photos", "Choose your template", "Decorate your photo")
            } else if (boothDecorPageEnabled && photoboothSigningEnabled) {
                arrayOf("", "Take four photos", "Choose your template", "Sign your photo")
            } else {
                arrayOf("", "Take four photos", "Choose your template")
            }
            KioskMode.ID_PHOTO -> arrayOf("", "Choose your portrait", "Choose your ID layout", "Adjust face position")
            KioskMode.RECEIPTBOOTH -> if (boothDecorPageEnabled) {
                arrayOf("", if (receiptboothLockAdminTemplate) "Ready to take photos" else "Choose receipt and prints", "Decorate your receipt")
            } else {
                arrayOf("", if (receiptboothLockAdminTemplate) "Ready to take photos" else "Choose receipt and prints")
            }
            KioskMode.NEWSPAPER -> arrayOf("", "Choose your newspaper template", "Sign and decorate your newspaper")
            KioskMode.LIVE_CAMERA -> arrayOf("", "Live camera")
        }
        stepBarView.visibility = View.GONE
        if (index != LANDING_STEP) {
            headerTitleText.text = "STEP $index OF $finalStep"
            headerModeText.text = titles[index]
            stepLabel.text = "STEP $index OF $finalStep"
            stepTitle.text = titles[index]
            if (kioskMode == KioskMode.PHOTOBOOTH && index == PHOTOBOOTH_SIGN_STEP) {
                setPhotoboothVisibleStepHeader(PHOTOBOOTH_EDIT_VISIBLE_STEP, "Edit template and decorate")
            }
        } else {
            headerTitleText.text = "PhotoTags"
            headerModeText.text = kioskMode.displayName
        }
        updateAdminButtonVisibility()
        updateHeaderVisibility()
        stepContainer.removeAllViews()
        val content = when {
            index == LANDING_STEP -> buildLandingScreen()
            kioskMode == KioskMode.RECEIPTBOOTH && index == RECEIPT_TEMPLATE_STEP -> buildReceiptboothTemplateScreen()
            kioskMode == KioskMode.RECEIPTBOOTH && index == RECEIPT_DECOR_STEP -> buildReceiptboothDecorateScreen()
            kioskMode == KioskMode.NEWSPAPER && index == PHOTO_STEP -> buildNewspaperTemplateScreen()
            kioskMode == KioskMode.NEWSPAPER && index == REVIEW_STEP -> buildNewspaperDecorateScreen()
            index == PHOTO_STEP -> buildPhotoScreen()
            kioskMode == KioskMode.PHOTOBOOTH && index == PHOTOBOOTH_SIGN_STEP -> buildPhotoboothSignatureScreen()
            index == ID_FACE_STEP -> buildIdFacePositionScreen()
            else -> buildReviewScreen()
        }
        stepContainer.addView(content)
        updateFooter()
        schedulePhotoboothAutoPrintIfNeeded()
    }

    private fun photoboothVisibleFinalStep(): Int =
        if (photoboothDownloadQrEnabled) PHOTOBOOTH_QR_VISIBLE_STEP else PHOTOBOOTH_PRINT_VISIBLE_STEP

    private fun setPhotoboothVisibleStepHeader(step: Int, title: String) {
        val finalStep = photoboothVisibleFinalStep()
        val label = "STEP $step OF $finalStep"
        headerTitleText.text = label
        headerModeText.text = title
        stepLabel.text = label
        stepTitle.text = title
    }

    private fun showAdminScreen(preserveSnapshot: Boolean = false) {
        if (screenState == ScreenState.QR_PAYMENT) { cancelQrPayment(); return }
        if (isBusy) return
        if (!isAdmin && !preserveSnapshot) {
            restoreCustomerThemes(preserveNewspaperSelection = true)
            editingThemeIds.clear()
            adminSnapshot = capturePrintSettings()
            adminModeMenuSnapshot = captureModeMenuSettings()
        }
        if (!isAdmin) {
            adminTab = AdminTab.SESSION
            adminScrollY = 0
            adminTabsExpanded = false
        }
        isAdmin = true
        stepBarView.visibility = View.GONE
        updateStepProgress(LANDING_STEP)
        headerTitleText.text = "PhotoTags"
        headerModeText.text = "Admin"
        stepLabel.text = "ADMIN"
        stepTitle.text = "Settings"
        updateAdminButtonVisibility()
        updateHeaderVisibility()
        attachAdminScreen(restoreScroll = preserveSnapshot)
        updateFooter()
    }

    private fun updateStepProgress(step: Int) {
        stepProgressOne.background = roundedDrawable(
            when {
                step > PHOTO_STEP -> COLOR_PRINT
                step == PHOTO_STEP -> COLOR_ACCENT
                else -> COLOR_BORDER
            },
            2,
        )
        stepProgressTwo.background = roundedDrawable(
            if (step >= REVIEW_STEP) COLOR_ACCENT else COLOR_BORDER,
            2,
        )
    }

    private fun refreshAdminScreen() {
        if (!isAdmin) return
        adminScrollY = currentAdminScrollView()?.scrollY ?: adminScrollY
        attachAdminScreen(restoreScroll = true)
        updateFooter()
    }

    private fun selectAdminTab(tab: AdminTab) {
        if (tab == AdminTab.PAYMENTS) refreshQrPaymentSetup(force = true)
        if (!isAdmin) return
        if ((tab == AdminTab.PAYMENTS || tab == AdminTab.DASHBOARD) && !licenseState.licensed) {
            showStatusMessage("License required for payments and dashboard", true)
            adminTab = AdminTab.LICENSE
            adminScrollY = 0
            adminTabsExpanded = false
            attachAdminScreen(restoreScroll = false)
            updateFooter()
            return
        }
        if (adminTab == tab) {
            adminTabsExpanded = false
            attachAdminScreen(restoreScroll = true)
            updateFooter()
            return
        }
        adminTab = tab
        adminScrollY = 0
        adminTabsExpanded = false
        attachAdminScreen(restoreScroll = false)
        updateFooter()
        if (tab == AdminTab.COIN_READER) {
            runCoinAutoConnect(requestPermissionIfNeeded = true)
        }
    }

    private fun attachAdminScreen(restoreScroll: Boolean) {
        stepContainer.removeAllViews()
        val screen = buildAdminScreen()
        stepContainer.addView(screen)
        if (restoreScroll) {
            currentAdminScrollView()?.post {
                currentAdminScrollView()?.scrollTo(0, adminScrollY)
            }
        }
    }

    private fun currentAdminScrollView(): ScrollView? =
        stepContainer.getChildAt(0)?.findViewWithTag(ADMIN_SCROLL_TAG)

    private fun currentPhotoboothDecorScrollView(): ScrollView? =
        stepContainer.getChildAt(0)?.findViewWithTag(PHOTOBOOTH_DECOR_SCROLL_TAG)

    private fun saveAdminSettingsInPlace(showFeedback: Boolean = true, refreshScreen: Boolean = true) {
        val modeChanged = adminSnapshot?.kioskMode != kioskMode
        val orientationChanged = adminSnapshot?.sessionOrientation != sessionOrientation
        val printerChanged = adminSnapshot?.activePrinter != activePrinter
        savePrintSettings()
        if (modeChanged) {
            clearSessionPhotos()
            currentStep = LANDING_STEP
        }
        if (modeChanged || orientationChanged) {
            applyAppOrientation()
        }
        if (printerChanged) {
            updatePrinterStatus("Looking for ${activePrinter.displayName}", STATUS_WAITING)
            if (activePrinter.isEpson() || activePrinter.isThermal()) {
                probeActiveEpsonPrinter()
            } else {
                printerManager.describeAttachedDevices()
            }
        }
        adminSnapshot = capturePrintSettings()
        adminModeMenuSnapshot = captureModeMenuSettings()
        if (showFeedback) {
            showStatusMessage("Admin settings saved", false)
            Toast.makeText(this, "Settings saved successfully", Toast.LENGTH_SHORT).show()
        }
        if (refreshScreen) refreshAdminScreen()
    }

    private fun ensureAdminSecurityInitialized() {
        val preferences = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (preferences.getString(PREF_ADMIN_PIN_HASH, null) == null) {
            val recoveryCode = generateAdminRecoveryCode()
            preferences.edit()
                .putString(PREF_ADMIN_PIN_HASH, hashAdminSecret(DEFAULT_ADMIN_PIN))
                .putString(PREF_ADMIN_RECOVERY_HASH, hashAdminSecret(recoveryCode))
                .putString(PREF_ADMIN_RECOVERY_PENDING_CODE, recoveryCode)
                .apply()
        } else if (preferences.getString(PREF_ADMIN_RECOVERY_HASH, null) == null) {
            val recoveryCode = generateAdminRecoveryCode()
            preferences.edit()
                .putString(PREF_ADMIN_RECOVERY_HASH, hashAdminSecret(recoveryCode))
                .putString(PREF_ADMIN_RECOVERY_PENDING_CODE, recoveryCode)
                .apply()
        }
    }

    private fun showAdminPinDialog() {
        if (isBusy || isAdmin) return
        ensureAdminSecurityInitialized()
        val dialog = AlertDialog.Builder(this).create()
        var pin = ""
        val dotViews = mutableListOf<View>()
        lateinit var errorText: TextView

        fun refreshPinDisplay(message: String? = null) {
            dotViews.forEachIndexed { index, dot ->
                dot.background = circleDrawable(if (index < pin.length) COLOR_ACCENT else COLOR_HEADER_BORDER)
            }
            errorText.text = message.orEmpty()
            errorText.visibility = if (message.isNullOrBlank()) View.INVISIBLE else View.VISIBLE
        }

        fun tryUnlock() {
            when {
                pin.length != ADMIN_PIN_LENGTH -> refreshPinDisplay("Enter all 6 digits")
                verifyAdminPin(pin) -> {
                    dialog.dismiss()
                    showAdminScreen()
                    showPendingAdminRecoveryCodeIfNeeded()
                }
                else -> {
                    pin = ""
                    refreshPinDisplay("Incorrect PIN")
                }
            }
        }

        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(22), dp(22), dp(22), dp(18))
            background = roundedDrawable(COLOR_SURFACE, 14, COLOR_HEADER_BORDER)
            addView(ImageView(this@MainActivity).apply {
                setImageResource(android.R.drawable.ic_lock_lock)
                setColorFilter(Color.WHITE)
                background = roundedDrawable(COLOR_ACCENT, 999)
                setPadding(dp(12), dp(12), dp(12), dp(12))
            }, LinearLayout.LayoutParams(dp(54), dp(54)).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                bottomMargin = dp(14)
            })
            addView(TextView(this@MainActivity).apply {
                text = "Admin Unlock"
                textSize = 24f
                setTextColor(COLOR_TEXT)
                typeface = Typeface.create("sans-serif", Typeface.BOLD)
                gravity = Gravity.CENTER
                includeFontPadding = false
            }, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ))
            addView(TextView(this@MainActivity).apply {
                text = "Enter your 6-digit PIN"
                textSize = 13f
                setTextColor(COLOR_MUTED)
                gravity = Gravity.CENTER
                includeFontPadding = false
                setPadding(0, dp(7), 0, dp(18))
            }, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ))
            addView(LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
                repeat(ADMIN_PIN_LENGTH) { index ->
                    val dot = View(this@MainActivity).apply {
                        background = circleDrawable(COLOR_HEADER_BORDER)
                    }
                    dotViews += dot
                    addView(dot, LinearLayout.LayoutParams(dp(15), dp(15)).apply {
                        if (index > 0) marginStart = dp(10)
                    })
                }
            }, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(24),
            ).apply {
                bottomMargin = dp(8)
            })
            errorText = TextView(this@MainActivity).apply {
                textSize = 12f
                setTextColor(STATUS_ERROR)
                gravity = Gravity.CENTER
                includeFontPadding = false
                visibility = View.INVISIBLE
            }
            addView(errorText, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(20),
            ).apply {
                bottomMargin = dp(8)
            })
            addView(adminPinNumberPad(
                onDigit = { digit ->
                    if (pin.length < ADMIN_PIN_LENGTH) {
                        pin += digit
                        refreshPinDisplay()
                        if (pin.length == ADMIN_PIN_LENGTH) tryUnlock()
                    }
                },
                onDelete = {
                    if (pin.isNotEmpty()) {
                        pin = pin.dropLast(1)
                        refreshPinDisplay()
                    }
                },
                onClear = {
                    pin = ""
                    refreshPinDisplay()
                },
            ))
            addView(LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                addView(TextView(this@MainActivity).apply {
                    text = "Forgot PIN?"
                    textSize = 13f
                    setTextColor(COLOR_ACCENT)
                    typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                    gravity = Gravity.CENTER
                    includeFontPadding = false
                    setOnClickListener {
                        dialog.dismiss()
                        showForgotAdminPinDialog()
                    }
                }, LinearLayout.LayoutParams(0, dp(44), 1f))
                addView(TextView(this@MainActivity).apply {
                    text = "Cancel"
                    textSize = 13f
                    setTextColor(COLOR_MUTED)
                    typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                    gravity = Gravity.CENTER
                    includeFontPadding = false
                    setOnClickListener { dialog.dismiss() }
                }, LinearLayout.LayoutParams(0, dp(44), 1f))
            }, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply {
                topMargin = dp(8)
            })
        }

        dialog.setView(panel)
        dialog.setOnShowListener {
            dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            dialog.window?.setDimAmount(0.58f)
            dialog.window?.setLayout(
                (resources.displayMetrics.widthPixels - dp(44)).coerceAtMost(dp(390)),
                WindowManager.LayoutParams.WRAP_CONTENT,
            )
            refreshPinDisplay()
        }
        dialog.show()
    }

    private fun adminPinNumberPad(
        onDigit: (String) -> Unit,
        onDelete: () -> Unit,
        onClear: () -> Unit,
    ): View = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        val rows = listOf(
            listOf("1", "2", "3"),
            listOf("4", "5", "6"),
            listOf("7", "8", "9"),
            listOf("CLEAR", "0", "DEL"),
        )
        rows.forEachIndexed { rowIndex, rowItems ->
            addView(LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                rowItems.forEachIndexed { columnIndex, label ->
                    addView(adminPinPadKey(label) {
                        when (label) {
                            "CLEAR" -> onClear()
                            "DEL" -> onDelete()
                            else -> onDigit(label)
                        }
                    }, LinearLayout.LayoutParams(0, dp(58), 1f).apply {
                        if (columnIndex > 0) marginStart = dp(7)
                        if (columnIndex < rowItems.lastIndex) marginEnd = dp(7)
                    })
                }
            }, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(58),
            ).apply {
                if (rowIndex > 0) topMargin = dp(8)
            })
        }
    }

    private fun adminPinPadKey(label: String, onClick: () -> Unit): TextView =
        TextView(this).apply {
            text = label
            contentDescription = when (label) {
                "DEL" -> "Delete digit"
                "CLEAR" -> "Clear PIN"
                else -> "PIN digit $label"
            }
            textSize = if (label.length == 1) 22f else 11f
            setTextColor(if (label.length == 1) COLOR_TEXT else COLOR_MUTED)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            gravity = Gravity.CENTER
            includeFontPadding = false
            background = premiumButtonBackground(
                fillColor = COLOR_PANEL,
                strokeColor = COLOR_HEADER_BORDER,
                rippleColor = COLOR_RIPPLE_DARK,
            )
            isClickable = true
            isFocusable = true
            setOnClickListener { onClick() }
        }

    private fun showForgotAdminPinDialog() {
        ensureAdminSecurityInitialized()
        val recoveryInput = EditText(this).apply {
            hint = "PT-XXXX-XXXX"
            isSingleLine = true
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS
            filters = arrayOf(InputFilter.LengthFilter(16))
            setPadding(dp(18), dp(10), dp(18), dp(10))
        }
        val dialog = AlertDialog.Builder(this)
            .setTitle("Reset Admin PIN")
            .setMessage("Enter the recovery code saved when the admin PIN was created or changed.")
            .setView(recoveryInput)
            .setPositiveButton("Continue", null)
            .setNegativeButton("Cancel", null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                if (verifyAdminRecoveryCode(recoveryInput.text.toString())) {
                    dialog.dismiss()
                    showSetAdminPinDialog("Create New Admin PIN", "Enter a new 6-digit admin PIN.")
                } else {
                    recoveryInput.error = "Invalid recovery code"
                }
            }
        }
        dialog.show()
    }

    private fun showChangeAdminPinDialog() {
        showSetAdminPinDialog("Change Admin PIN", "Enter a new 6-digit admin PIN.")
    }

    private fun showSetAdminPinDialog(title: String, message: String) {
        val pinInput = adminPinInput("New PIN")
        val confirmInput = adminPinInput("Confirm PIN")
        val inputs = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(4), 0, dp(4), 0)
            addView(pinInput)
            addView(confirmInput, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply { topMargin = dp(10) })
        }
        val dialog = AlertDialog.Builder(this)
            .setTitle(title)
            .setMessage(message)
            .setView(inputs)
            .setPositiveButton("Save", null)
            .setNegativeButton("Cancel", null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val pin = pinInput.text.toString()
                val confirmation = confirmInput.text.toString()
                when {
                    pin.length != ADMIN_PIN_LENGTH -> pinInput.error = "Enter 6 digits"
                    pin != confirmation -> confirmInput.error = "PINs do not match"
                    else -> {
                        val recoveryCode = saveAdminPin(pin)
                        dialog.dismiss()
                        showAdminRecoveryCodeDialog(recoveryCode)
                        showStatusMessage("Admin PIN updated", false)
                    }
                }
            }
        }
        dialog.show()
    }

    private fun adminPinInput(label: String): EditText =
        EditText(this).apply {
            hint = label
            isSingleLine = true
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
            filters = arrayOf(InputFilter.LengthFilter(ADMIN_PIN_LENGTH))
            setPadding(dp(18), dp(10), dp(18), dp(10))
        }

    private fun verifyAdminPin(pin: String): Boolean =
        pin.length == ADMIN_PIN_LENGTH &&
            hashAdminSecret(pin) == getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getString(PREF_ADMIN_PIN_HASH, null)

    private fun verifyAdminRecoveryCode(code: String): Boolean {
        val normalized = normalizeAdminRecoveryCode(code)
        return normalized.isNotBlank() &&
            hashAdminSecret(normalized) == getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .getString(PREF_ADMIN_RECOVERY_HASH, null)
    }

    private fun saveAdminPin(pin: String): String {
        val recoveryCode = generateAdminRecoveryCode()
        getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putString(PREF_ADMIN_PIN_HASH, hashAdminSecret(pin))
            .putString(PREF_ADMIN_RECOVERY_HASH, hashAdminSecret(recoveryCode))
            .putString(PREF_ADMIN_RECOVERY_PENDING_CODE, recoveryCode)
            .apply()
        return recoveryCode
    }

    private fun showPendingAdminRecoveryCodeIfNeeded() {
        val recoveryCode = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(PREF_ADMIN_RECOVERY_PENDING_CODE, null)
            ?: return
        stepContainer.post { showAdminRecoveryCodeDialog(recoveryCode) }
    }

    private fun showAdminRecoveryCodeDialog(recoveryCode: String) {
        AlertDialog.Builder(this)
            .setTitle("Admin Recovery Code")
            .setMessage("Save this recovery code. It can reset the admin PIN if the PIN is forgotten.\n\n$recoveryCode")
            .setPositiveButton("I Saved It") { _, _ ->
                getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
                    .remove(PREF_ADMIN_RECOVERY_PENDING_CODE)
                    .apply()
            }
            .show()
    }

    private fun normalizeAdminRecoveryCode(code: String): String =
        code.trim().uppercase(Locale.US).replace(" ", "")

    private fun generateAdminRecoveryCode(): String {
        val alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        val random = SecureRandom()
        fun group(): String = CharArray(4) { alphabet[random.nextInt(alphabet.length)] }.concatToString()
        return "PT-${group()}-${group()}"
    }

    private fun hashAdminSecret(value: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest("$ADMIN_SECURITY_SALT:$value".toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { byte -> "%02x".format(byte) }
    }

    private fun closeAdmin(save: Boolean) {
        val modeChanged = adminSnapshot?.kioskMode != kioskMode
        val orientationChanged = adminSnapshot?.sessionOrientation != sessionOrientation
        val printerChanged = adminSnapshot?.activePrinter != activePrinter
        if (save) {
            savePrintSettings()
        } else {
            adminSnapshot?.let(::applyPrintSettings)
            adminModeMenuSnapshot?.let { settings ->
                visibleCustomerModes = settings.visibleModes
                modePrinterProfiles.clear()
                modePrinterProfiles.putAll(settings.printerProfiles)
                newspaperDefaultTemplate = settings.newspaperDefaultTemplate
            }
        }
        adminSnapshot = null
        adminModeMenuSnapshot = null
        isAdmin = false
        adminScrollY = 0
        if (save && (modeChanged || orientationChanged)) {
            applyAppOrientation()
        }
        if (save && modeChanged) {
            clearSessionPhotos()
            showStep(LANDING_STEP)
        } else {
            showStep(currentStep.coerceAtMost(lastStepForMode()))
        }
        if (save && printerChanged) {
            updatePrinterStatus("Looking for ${activePrinter.displayName}", STATUS_WAITING)
            if (activePrinter.isEpson() || activePrinter.isThermal()) {
                probeActiveEpsonPrinter()
            } else {
                printerManager.describeAttachedDevices()
            }
        }
    }

    private fun capturePrintSettings() = PrintSettings(
        newspaperAdminLayout = newspaperAdminLayout,
        savedBoothThemes = savedBoothThemes.toList(),
        kioskMode = kioskMode,
        activePrinter = activePrinter,
        thermalBluetoothEnabled = thermalBluetoothEnabled,
        bluetoothPrinterAddress = bluetoothPrinterAddress,
        bluetoothPrintQuality = bluetoothPrintQuality,
        imageMode = imageMode,
        paperSize = paperSize,
        mediaType = mediaType,
        photoPrintSpeed = photoPrintSpeed,
        epsonHorizontalOffsetHundredths = epsonHorizontalOffsetHundredths,
        epsonVerticalOffsetHundredths = epsonVerticalOffsetHundredths,
        epsonBorderlessEnabled = epsonBorderlessEnabled,
        colorBrightness = colorBrightness,
        colorVibrance = colorVibrance,
        colorContrast = colorContrast,
        cameraSource = cameraSource,
        cameraTimerSeconds = cameraTimerSeconds,
        boothMirrorMode = boothMirrorMode,
        sessionRetakeRetryLimit = sessionRetakeRetryLimit,
        boothDecorPageEnabled = boothDecorPageEnabled,
        showMainReprintButton = showMainReprintButton,
        showAdminButtonOnMainPage = showAdminButtonOnMainPage,
        showHeaderOnMainPage = showHeaderOnMainPage,
        requireAdminPin = requireAdminPin,
        idPhotoShowGallerySelect = idPhotoShowGallerySelect,
        landingBusinessName = landingBusinessName,
        receiptboothUseBrandingName = receiptboothUseBrandingName,
        newspaperUseBrandingName = newspaperUseBrandingName,
        landingTagline = landingTagline,
        landingBusinessNameColor = landingBusinessNameColor,
        landingTaglineColor = landingTaglineColor,
        landingBackgroundUri = landingBackgroundUri,
        landingBackgroundOverlayPercent = landingBackgroundOverlayPercent,
        landingLogoUri = landingLogoUri,
        photoboothAutoPrint = photoboothAutoPrint,
        photoboothLockAdminTemplate = photoboothLockAdminTemplate,
        photoboothSigningEnabled = photoboothSigningEnabled,
        photoboothDownloadQrEnabled = photoboothDownloadQrEnabled,
        visibleBoothTemplates = visibleBoothTemplates,
        visiblePhotoboothStickerGroups = visiblePhotoboothStickerGroups,
        sessionOrientation = sessionOrientation,
        printOrientation = printOrientation,
        boothTemplate = boothTemplate,
        customTemplateBackgroundUri = customTemplateBackgroundUri,
        customTemplateBackgroundTemplate = customTemplateBackgroundTemplate,
        customTemplateFrames = customTemplateFrames,
        customTemplateBackgroundPlacement = customTemplateBackgroundPlacement,
        customTemplateBackgroundInFront = customTemplateBackgroundInFront,
        customTemplateStickers = customTemplateStickers.toList(),
        receiptboothTemplate = receiptboothTemplate,
        receiptboothLockAdminTemplate = receiptboothLockAdminTemplate,
        receiptboothCustomBackgroundUri = receiptboothCustomBackgroundUri,
        receiptboothCustomBackgroundDesign = receiptboothCustomBackgroundDesign,
        receiptboothCustomFrames = receiptboothCustomFrames,
        receiptboothCustomBackgroundPlacement = receiptboothCustomBackgroundPlacement,
        receiptboothCustomBackgroundInFront = receiptboothCustomBackgroundInFront,
        receiptboothCustomStickers = receiptboothCustomStickers.toList(),
        receiptboothCustomTextColor = receiptboothCustomTextColor,
        receiptboothTemplateTextOverrides = receiptboothTemplateTextOverrides.toMap(),
        receiptboothMaxPrintCopies = receiptboothMaxPrintCopies,
        receiptPrintBrightness = receiptPrintBrightness,
        receiptPrintDarkness = receiptPrintDarkness,
    )

    private fun applyPrintSettings(settings: PrintSettings) {
        newspaperAdminLayout = settings.newspaperAdminLayout
        savedBoothThemes = settings.savedBoothThemes.toList()
        kioskMode = settings.kioskMode
        activePrinter = settings.activePrinter
        thermalBluetoothEnabled = settings.thermalBluetoothEnabled
        bluetoothPrinterAddress = settings.bluetoothPrinterAddress
        bluetoothPrintQuality = settings.bluetoothPrintQuality
        imageMode = settings.imageMode
        paperSize = settings.paperSize
        mediaType = settings.mediaType
        photoPrintSpeed = settings.photoPrintSpeed
        epsonHorizontalOffsetHundredths = settings.epsonHorizontalOffsetHundredths.coerceIn(
            MIN_EPSON_OFFSET_HUNDREDTHS,
            MAX_EPSON_OFFSET_HUNDREDTHS,
        )
        epsonVerticalOffsetHundredths = settings.epsonVerticalOffsetHundredths.coerceIn(
            MIN_EPSON_OFFSET_HUNDREDTHS,
            MAX_EPSON_OFFSET_HUNDREDTHS,
        )
        epsonBorderlessEnabled = settings.epsonBorderlessEnabled
        colorBrightness = settings.colorBrightness
        colorVibrance = settings.colorVibrance
        colorContrast = settings.colorContrast
        cameraSource = settings.cameraSource
        cameraTimerSeconds = settings.cameraTimerSeconds
        boothMirrorMode = settings.boothMirrorMode
        sessionRetakeRetryLimit = settings.sessionRetakeRetryLimit.coerceIn(0, MAX_SESSION_RETAKE_RETRIES)
        boothDecorPageEnabled = settings.boothDecorPageEnabled
        showMainReprintButton = settings.showMainReprintButton
        showAdminButtonOnMainPage = false
        showHeaderOnMainPage = false
        requireAdminPin = settings.requireAdminPin
        idPhotoShowGallerySelect = settings.idPhotoShowGallerySelect
        landingBusinessName = settings.landingBusinessName
        receiptboothUseBrandingName = settings.receiptboothUseBrandingName
        newspaperUseBrandingName = settings.newspaperUseBrandingName
        landingTagline = settings.landingTagline
        landingBusinessNameColor = settings.landingBusinessNameColor
        landingTaglineColor = settings.landingTaglineColor
        landingBackgroundUri = settings.landingBackgroundUri
        landingBackgroundOverlayPercent = settings.landingBackgroundOverlayPercent.coerceIn(
            MIN_LANDING_BACKGROUND_OVERLAY_PERCENT,
            MAX_LANDING_BACKGROUND_OVERLAY_PERCENT,
        )
        landingLogoUri = settings.landingLogoUri
        photoboothAutoPrint = settings.photoboothAutoPrint
        photoboothLockAdminTemplate = settings.photoboothLockAdminTemplate
        photoboothSigningEnabled = settings.photoboothSigningEnabled
        photoboothDownloadQrEnabled = settings.photoboothDownloadQrEnabled
        visibleBoothTemplates = settings.visibleBoothTemplates
        visiblePhotoboothStickerGroups = settings.visiblePhotoboothStickerGroups
        sessionOrientation = settings.sessionOrientation
        printOrientation = settings.printOrientation
        boothTemplate = settings.boothTemplate
        customTemplateBackgroundUri = settings.customTemplateBackgroundUri
        customTemplateBackgroundTemplate = settings.customTemplateBackgroundTemplate
        customTemplateFrames = settings.customTemplateFrames
        customTemplateBackgroundPlacement = settings.customTemplateBackgroundPlacement
        customTemplateBackgroundInFront = settings.customTemplateBackgroundInFront
        customTemplateStickers.clear()
        customTemplateStickers += settings.customTemplateStickers
        receiptboothTemplate = settings.receiptboothTemplate
        receiptboothLockAdminTemplate = settings.receiptboothLockAdminTemplate
        receiptboothCustomBackgroundUri = settings.receiptboothCustomBackgroundUri
        receiptboothCustomBackgroundDesign = settings.receiptboothCustomBackgroundDesign
        receiptboothCustomFrames = settings.receiptboothCustomFrames
        receiptboothCustomBackgroundPlacement = settings.receiptboothCustomBackgroundPlacement
        receiptboothCustomBackgroundInFront = settings.receiptboothCustomBackgroundInFront
        receiptboothCustomStickers.clear()
        receiptboothCustomStickers += settings.receiptboothCustomStickers
        receiptboothCustomTextColor = settings.receiptboothCustomTextColor
        receiptboothTemplateTextOverrides.clear()
        receiptboothTemplateTextOverrides += settings.receiptboothTemplateTextOverrides
        receiptboothMaxPrintCopies = settings.receiptboothMaxPrintCopies.coerceIn(1, MAX_REPRINT_COPIES)
        receiptPrintBrightness = settings.receiptPrintBrightness.coerceIn(
            MIN_RECEIPT_PRINT_BRIGHTNESS,
            MAX_RECEIPT_PRINT_BRIGHTNESS,
        )
        receiptPrintDarkness = settings.receiptPrintDarkness.coerceIn(
            MIN_RECEIPT_PRINT_DARKNESS,
            MAX_RECEIPT_PRINT_DARKNESS,
        )
        receiptboothPrintCopies = receiptboothPrintCopies.coerceIn(1, receiptboothMaxPrintCopies)
        selectedCustomTemplateStickerIndex = selectedCustomTemplateStickerIndex.coerceIn(-1, customTemplateStickers.lastIndex)
        selectedCustomTemplateFrame = selectedCustomTemplateFrame.coerceIn(0, customTemplateFrames.lastIndex)
        selectedReceiptboothCustomStickerIndex = selectedReceiptboothCustomStickerIndex.coerceIn(-1, receiptboothCustomStickers.lastIndex)
        selectedReceiptboothCustomFrame = selectedReceiptboothCustomFrame.coerceIn(0, receiptboothCustomFrames.lastIndex)
        applyPrinterDefaults()
        applyAppOrientation()
    }

    private fun captureModeMenuSettings() = ModeMenuSettingsSnapshot(
        visibleModes = visibleCustomerModes.toSet(),
        printerProfiles = modePrinterProfiles.toMap(),
        newspaperDefaultTemplate = newspaperDefaultTemplate,
    )

    private fun captureModePrinterSettings() = ModePrinterSettings(
        activePrinter = activePrinter.name,
        thermalBluetoothEnabled = thermalBluetoothEnabled,
        bluetoothPrinterAddress = bluetoothPrinterAddress,
        bluetoothPrintQuality = bluetoothPrintQuality.name,
        imageMode = imageMode.name,
        paperSize = paperSize.name,
        mediaType = mediaType.name,
        photoPrintSpeed = photoPrintSpeed.name,
        epsonHorizontalOffsetHundredths = epsonHorizontalOffsetHundredths,
        epsonVerticalOffsetHundredths = epsonVerticalOffsetHundredths,
        epsonBorderlessEnabled = epsonBorderlessEnabled,
        colorBrightness = colorBrightness,
        colorVibrance = colorVibrance,
        colorContrast = colorContrast,
        printOrientation = printOrientation.name,
        boothDecorPageEnabled = boothDecorPageEnabled,
        sessionRetakeRetryLimit = sessionRetakeRetryLimit,
    )

    private fun applyModePrinterSettings(settings: ModePrinterSettings) {
        activePrinter = ActivePrinter.entries.firstOrNull { it.name == settings.activePrinter } ?: activePrinter
        thermalBluetoothEnabled = settings.thermalBluetoothEnabled
        bluetoothPrinterAddress = settings.bluetoothPrinterAddress
        bluetoothPrintQuality = BluetoothPrintQuality.entries.firstOrNull { it.name == settings.bluetoothPrintQuality } ?: bluetoothPrintQuality
        imageMode = CanonBjRaster3TestJob.ImageMode.entries.firstOrNull { it.name == settings.imageMode } ?: imageMode
        paperSize = CanonBjRaster3TestJob.PaperSize.entries.firstOrNull { it.name == settings.paperSize } ?: paperSize
        mediaType = CanonBjRaster3TestJob.MediaType.entries.firstOrNull { it.name == settings.mediaType } ?: mediaType
        photoPrintSpeed = CanonBjRaster3TestJob.PhotoPrintSpeed.entries.firstOrNull { it.name == settings.photoPrintSpeed } ?: photoPrintSpeed
        epsonHorizontalOffsetHundredths = settings.epsonHorizontalOffsetHundredths.coerceIn(MIN_EPSON_OFFSET_HUNDREDTHS, MAX_EPSON_OFFSET_HUNDREDTHS)
        epsonVerticalOffsetHundredths = settings.epsonVerticalOffsetHundredths.coerceIn(MIN_EPSON_OFFSET_HUNDREDTHS, MAX_EPSON_OFFSET_HUNDREDTHS)
        epsonBorderlessEnabled = settings.epsonBorderlessEnabled
        colorBrightness = settings.colorBrightness.coerceIn(CanonBjRaster3TestJob.MIN_COLOR_BRIGHTNESS, CanonBjRaster3TestJob.MAX_COLOR_BRIGHTNESS)
        colorVibrance = settings.colorVibrance.coerceIn(CanonBjRaster3TestJob.MIN_COLOR_VIBRANCE, CanonBjRaster3TestJob.MAX_COLOR_VIBRANCE)
        colorContrast = settings.colorContrast.coerceIn(CanonBjRaster3TestJob.MIN_COLOR_CONTRAST, CanonBjRaster3TestJob.MAX_COLOR_CONTRAST)
        printOrientation = PhotoLayoutComposer.PrintOrientation.entries.firstOrNull { it.name == settings.printOrientation } ?: printOrientation
        boothDecorPageEnabled = settings.boothDecorPageEnabled
        sessionRetakeRetryLimit = settings.sessionRetakeRetryLimit.coerceIn(0, MAX_SESSION_RETAKE_RETRIES)
    }

    private fun switchConfiguredMode(mode: KioskMode) {
        if (mode == kioskMode) return
        restoreCustomerThemes()
        modePrinterProfiles[kioskMode] = captureModePrinterSettings()
        kioskMode = mode
        modePrinterProfiles[mode]?.let(::applyModePrinterSettings)
        applyPrinterDefaults()
    }

    private fun loadModeMenuSettings(preferences: android.content.SharedPreferences) {
        newspaperDefaultTemplate = NewspaperTemplate.restore(preferences.getString(PREF_NEWSPAPER_DEFAULT_TEMPLATE, null))
        visibleCustomerModes = KioskModeMenu.restore(
            preferences.getStringSet(PREF_VISIBLE_CUSTOMER_MODES, null), kioskMode,
        )
        // Seed every mode from the existing configuration; never choose a different device on upgrade.
        val legacy = captureModePrinterSettings()
        val stored = runCatching { JSONObject(preferences.getString(PREF_MODE_PRINTER_PROFILES, "{}").orEmpty()) }
            .getOrElse { JSONObject() }
        modePrinterProfiles.clear()
        KioskMode.entries.forEach { mode ->
            val defaults = if (mode == KioskMode.NEWSPAPER) legacy.copy(
                activePrinter = if (activePrinter.isThermal()) ActivePrinter.CANON_G1010.name else legacy.activePrinter,
                thermalBluetoothEnabled = false, paperSize = "A4", mediaType = "PLAIN",
                printOrientation = "PORTRAIT", photoPrintSpeed = "BALANCED", epsonBorderlessEnabled = false,
                epsonHorizontalOffsetHundredths = 0, epsonVerticalOffsetHundredths = 0,
                colorBrightness = 0, colorVibrance = 0, colorContrast = 0, boothDecorPageEnabled = true,
            ) else legacy
            modePrinterProfiles[mode] = ModePrinterSettings.decode(stored.optString(mode.name, ""), defaults)
        }
        applyModePrinterSettings(modePrinterProfiles.getValue(kioskMode))
        applyPrinterDefaults()
    }

    private fun loadPrintSettings() {
        val preferences = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        newspaperAdminLayout = runCatching {
            val saved = SavedBoothThemes.decode(preferences.getString("newspaper_admin_layout_v1", null)).singleOrNull()
            if (saved == null) NewspaperAdminLayout.create() else NewspaperAdminLayout.fromFields(saved.layout)
        }.getOrElse { NewspaperAdminLayout.create() }
        savedBoothThemes = runCatching {
            SavedBoothThemes.decode(preferences.getString("saved_booth_themes_v1", null))
        }.getOrElse {
            themeLibraryReadError = true
            emptyList()
        }
        kioskMode = KioskMode.entries.firstOrNull {
            it.name == preferences.getString(PREF_KIOSK_MODE, null)
        } ?: kioskMode
        activePrinter = ActivePrinter.entries.firstOrNull {
            it.name == preferences.getString(PREF_ACTIVE_PRINTER, null)
        } ?: activePrinter
        thermalBluetoothEnabled = preferences.getBoolean("thermal_bluetooth_enabled", false)
        bluetoothPrinterAddress = preferences.getString("bluetooth_printer_address", null)
        bluetoothPrintQuality = BluetoothPrintQuality.entries.firstOrNull {
            it.name == preferences.getString("bluetooth_print_quality", null)
        } ?: BluetoothPrintQuality.QUALITY
        imageMode = CanonBjRaster3TestJob.ImageMode.entries.firstOrNull {
            it.name == preferences.getString(PREF_IMAGE_MODE, null)
        } ?: imageMode
        paperSize = CanonBjRaster3TestJob.PaperSize.entries.firstOrNull {
            it.name == preferences.getString(PREF_PAPER_SIZE, null)
        } ?: paperSize
        printOrientation = PhotoLayoutComposer.PrintOrientation.entries.firstOrNull {
            it.name == preferences.getString(PREF_PRINT_ORIENTATION, null)
        } ?: printOrientation
        sessionOrientation = PhotoLayoutComposer.PrintOrientation.entries.firstOrNull {
            it.name == preferences.getString(PREF_SESSION_ORIENTATION, null)
        } ?: printOrientation
        mediaType = CanonBjRaster3TestJob.MediaType.entries.firstOrNull {
            it.name == preferences.getString(PREF_MEDIA_TYPE, null)
        } ?: mediaType
        photoPrintSpeed = CanonBjRaster3TestJob.PhotoPrintSpeed.entries.firstOrNull {
            it.name == preferences.getString(PREF_PHOTO_PRINT_SPEED, null)
        } ?: photoPrintSpeed
        epsonHorizontalOffsetHundredths = preferences.getInt(PREF_EPSON_HORIZONTAL_OFFSET_HUNDREDTHS, epsonHorizontalOffsetHundredths)
            .coerceIn(MIN_EPSON_OFFSET_HUNDREDTHS, MAX_EPSON_OFFSET_HUNDREDTHS)
        epsonVerticalOffsetHundredths = preferences.getInt(PREF_EPSON_VERTICAL_OFFSET_HUNDREDTHS, epsonVerticalOffsetHundredths)
            .coerceIn(MIN_EPSON_OFFSET_HUNDREDTHS, MAX_EPSON_OFFSET_HUNDREDTHS)
        epsonBorderlessEnabled = preferences.getBoolean(PREF_EPSON_BORDERLESS_ENABLED, epsonBorderlessEnabled)
        colorBrightness = preferences.getInt(PREF_BRIGHTNESS, colorBrightness).coerceIn(
            CanonBjRaster3TestJob.MIN_COLOR_BRIGHTNESS,
            CanonBjRaster3TestJob.MAX_COLOR_BRIGHTNESS,
        )
        colorVibrance = preferences.getInt(PREF_VIBRANCE, colorVibrance).coerceIn(
            CanonBjRaster3TestJob.MIN_COLOR_VIBRANCE,
            CanonBjRaster3TestJob.MAX_COLOR_VIBRANCE,
        )
        colorContrast = preferences.getInt(PREF_CONTRAST, colorContrast).coerceIn(
            CanonBjRaster3TestJob.MIN_COLOR_CONTRAST,
            CanonBjRaster3TestJob.MAX_COLOR_CONTRAST,
        )
        cameraSource = CameraSource.entries.firstOrNull {
            it.name == preferences.getString(PREF_CAMERA_SOURCE, null)
        } ?: cameraSource
        boothMirrorMode = preferences.getBoolean(PREF_BOOTH_MIRROR_MODE, false)
        cameraTimerSeconds = preferences.getInt(PREF_CAMERA_TIMER, cameraTimerSeconds)
            .takeIf { it in CAMERA_TIMER_OPTIONS }
            ?: DEFAULT_CAMERA_TIMER_SECONDS
        sessionRetakeRetryLimit = preferences.getInt(PREF_SESSION_RETAKE_RETRY_LIMIT, sessionRetakeRetryLimit)
            .coerceIn(0, MAX_SESSION_RETAKE_RETRIES)
        boothDecorPageEnabled = preferences.getBoolean(PREF_BOOTH_DECOR_PAGE_ENABLED, boothDecorPageEnabled)
        showMainReprintButton = preferences.getBoolean(PREF_SHOW_MAIN_REPRINT_BUTTON, showMainReprintButton)
        showAdminButtonOnMainPage = false
        showHeaderOnMainPage = false
        requireAdminPin = preferences.getBoolean(PREF_REQUIRE_ADMIN_PIN, requireAdminPin)
        idPhotoShowGallerySelect = preferences.getBoolean(PREF_ID_PHOTO_SHOW_GALLERY_SELECT, idPhotoShowGallerySelect)
        landingBusinessName = preferences.getString(PREF_LANDING_BUSINESS_NAME, landingBusinessName).orEmpty()
        receiptboothUseBrandingName = preferences.getBoolean(PREF_RECEIPTBOOTH_USE_BRANDING_NAME, false)
        newspaperUseBrandingName = preferences.getBoolean(PREF_NEWSPAPER_USE_BRANDING_NAME, false)
        landingTagline = preferences.getString(PREF_LANDING_TAGLINE, landingTagline).orEmpty()
        landingBusinessNameColor = preferences.getInt(PREF_LANDING_BUSINESS_NAME_COLOR, landingBusinessNameColor)
        landingTaglineColor = preferences.getInt(PREF_LANDING_TAGLINE_COLOR, landingTaglineColor)
        landingBackgroundUri = preferences.getString(PREF_LANDING_BACKGROUND, null)
        landingBackgroundOverlayPercent = preferences.getInt(
            PREF_LANDING_BACKGROUND_OVERLAY_PERCENT,
            landingBackgroundOverlayPercent,
        ).coerceIn(MIN_LANDING_BACKGROUND_OVERLAY_PERCENT, MAX_LANDING_BACKGROUND_OVERLAY_PERCENT)
        landingLogoUri = preferences.getString(PREF_LANDING_LOGO, null)
        photoboothAutoPrint = preferences.getBoolean(PREF_PHOTOBOOTH_AUTO_PRINT, photoboothAutoPrint)
        photoboothLockAdminTemplate = preferences.getBoolean(PREF_PHOTOBOOTH_LOCK_ADMIN_TEMPLATE, photoboothLockAdminTemplate)
        photoboothSigningEnabled = preferences.getBoolean(PREF_PHOTOBOOTH_SIGNING_ENABLED, photoboothSigningEnabled)
        photoboothDownloadQrEnabled = preferences.getBoolean(PREF_PHOTOBOOTH_DOWNLOAD_QR_ENABLED, photoboothDownloadQrEnabled)
        visibleBoothTemplates = loadVisibleBoothTemplates(preferences.getString(PREF_VISIBLE_BOOTH_TEMPLATES, null))
        visiblePhotoboothStickerGroups = loadVisiblePhotoboothStickerGroups(preferences.getString(PREF_VISIBLE_PHOTOBOOTH_STICKER_GROUPS, null))
        if (!preferences.getBoolean(PREF_HALLOWEEN_STICKERS_INTRODUCED, false)) {
            visiblePhotoboothStickerGroups = visiblePhotoboothStickerGroups + PhotoboothStickerGroup.HALLOWEEN_STICKERS
            preferences.edit()
                .putString(PREF_VISIBLE_PHOTOBOOTH_STICKER_GROUPS, encodeVisiblePhotoboothStickerGroups(visiblePhotoboothStickerGroups))
                .putBoolean(PREF_HALLOWEEN_STICKERS_INTRODUCED, true)
                .apply()
        }
        if (!preferences.getBoolean(PREF_CUTE_EYE_STICKERS_INTRODUCED, false)) {
            visiblePhotoboothStickerGroups = visiblePhotoboothStickerGroups + PhotoboothStickerGroup.CUTE_EYE_STICKERS
            preferences.edit()
                .putString(PREF_VISIBLE_PHOTOBOOTH_STICKER_GROUPS, encodeVisiblePhotoboothStickerGroups(visiblePhotoboothStickerGroups))
                .putBoolean(PREF_CUTE_EYE_STICKERS_INTRODUCED, true)
                .apply()
        }
        boothTemplate = PhotoLayoutComposer.BoothTemplate.entries.firstOrNull {
            it.name == preferences.getString(PREF_BOOTH_TEMPLATE, null)
        } ?: boothTemplate
        if (boothTemplate !in visibleBoothTemplates) {
            boothTemplate = visibleCustomerBoothTemplates().first()
        }
        if (photoboothLockAdminTemplate) boothTemplate = PhotoLayoutComposer.BoothTemplate.CUSTOM
        customTemplateBackgroundUri = preferences.getString(PREF_CUSTOM_TEMPLATE_BACKGROUND, null)
        customTemplateBackgroundTemplate = PhotoLayoutComposer.BoothTemplate.entries.firstOrNull {
            it.name == preferences.getString(PREF_CUSTOM_TEMPLATE_BACKGROUND_TEMPLATE, null)
        }?.takeIf { bundledBoothTemplateResourceId(it) != null }
        if (customTemplateBackgroundTemplate != null && customTemplateBackgroundUri == null) {
            printOrientation = PhotoLayoutComposer.PrintOrientation.LANDSCAPE
        }
        customTemplateFrames = loadCustomTemplateFrames(preferences.getString(PREF_CUSTOM_TEMPLATE_FRAMES, null))
        customTemplateBackgroundPlacement = loadBackgroundPlacement(preferences.getString(PREF_CUSTOM_TEMPLATE_BACKGROUND_PLACEMENT, null))
        customTemplateBackgroundInFront = preferences.getBoolean(PREF_CUSTOM_TEMPLATE_BACKGROUND_IN_FRONT, customTemplateBackgroundInFront)
        customTemplateStickers.clear()
        customTemplateStickers += loadPhotoboothStickers(preferences.getString(PREF_CUSTOM_TEMPLATE_STICKERS, null))
        receiptboothTemplate = ReceiptboothTemplate.entries.firstOrNull {
            it.name == preferences.getString(PREF_RECEIPTBOOTH_TEMPLATE, null)
        } ?: receiptboothTemplate
        receiptboothLockAdminTemplate = preferences.getBoolean(PREF_RECEIPTBOOTH_LOCK_ADMIN_TEMPLATE, receiptboothLockAdminTemplate)
        receiptboothCustomBackgroundUri = preferences.getString(PREF_RECEIPTBOOTH_CUSTOM_BACKGROUND, null)
        receiptboothCustomBackgroundDesign = ReceiptboothDesignTemplate.entries.firstOrNull {
            it.name == preferences.getString(PREF_RECEIPTBOOTH_CUSTOM_BACKGROUND_DESIGN, null)
        }
        receiptboothCustomFrames = loadReceiptboothCustomFrames(preferences.getString(PREF_RECEIPTBOOTH_CUSTOM_FRAMES, null))
        receiptboothCustomBackgroundPlacement = loadBackgroundPlacement(preferences.getString(PREF_RECEIPTBOOTH_CUSTOM_BACKGROUND_PLACEMENT, null))
        receiptboothCustomBackgroundInFront = preferences.getBoolean(PREF_RECEIPTBOOTH_CUSTOM_BACKGROUND_IN_FRONT, receiptboothCustomBackgroundInFront)
        receiptboothCustomStickers.clear()
        receiptboothCustomStickers += loadPhotoboothStickers(preferences.getString(PREF_RECEIPTBOOTH_CUSTOM_STICKERS, null))
        receiptboothCustomTextColor = preferences.getInt(PREF_RECEIPTBOOTH_CUSTOM_TEXT_COLOR, receiptboothCustomTextColor)
        receiptboothTemplateTextOverrides.clear()
        receiptboothTemplateTextOverrides += loadReceiptTemplateTextOverrides(
            preferences.getString(PREF_RECEIPTBOOTH_TEMPLATE_TEXT_OVERRIDES, null),
        )
        receiptboothMaxPrintCopies = preferences.getInt(PREF_RECEIPTBOOTH_MAX_PRINT_COPIES, receiptboothMaxPrintCopies)
            .coerceIn(1, MAX_REPRINT_COPIES)
        receiptPrintBrightness = preferences.getInt(PREF_RECEIPT_PRINT_BRIGHTNESS, receiptPrintBrightness)
            .coerceIn(MIN_RECEIPT_PRINT_BRIGHTNESS, MAX_RECEIPT_PRINT_BRIGHTNESS)
        receiptPrintDarkness = preferences.getInt(PREF_RECEIPT_PRINT_DARKNESS, receiptPrintDarkness)
            .coerceIn(MIN_RECEIPT_PRINT_DARKNESS, MAX_RECEIPT_PRINT_DARKNESS)
        coinAutoConnectEnabled = preferences.getBoolean(PREF_COIN_AUTO_CONNECT, coinAutoConnectEnabled)
        receiptboothPrintCopies = receiptboothPrintCopies.coerceIn(1, receiptboothMaxPrintCopies)
        selectedCustomTemplateStickerIndex = -1
        selectedReceiptboothCustomStickerIndex = -1
        selectedReceiptboothCustomFrame = selectedReceiptboothCustomFrame.coerceIn(0, receiptboothCustomFrames.lastIndex)
        applyPrinterDefaults()
        loadModeMenuSettings(preferences)
    }

    private fun savePrintSettings() {
        // Session theme choices must never overwrite the Admin working layout.
        val sessionLayouts = themeSessionDrafts.keys.associateWith { captureThemeLayout(it) }
        themeSessionDrafts.forEach { (mode, layout) -> applyThemeLayout(mode, layout) }
        try {
            persistPrintSettings()
        } finally {
            sessionLayouts.forEach { (mode, layout) -> applyThemeLayout(mode, layout) }
        }
    }

    private fun persistPrintSettings() {
        applyPrinterDefaults()
        modePrinterProfiles[kioskMode] = captureModePrinterSettings()
        getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putString(PREF_NEWSPAPER_DEFAULT_TEMPLATE, newspaperDefaultTemplate.name)
            .putString("newspaper_admin_layout_v1", SavedBoothThemes.encode(listOf(SavedBoothTheme(
                "newspaper-working", "Newspaper working layout", "", SavedBoothTheme.Mode.NEWSPAPER,
                layout = newspaperAdminLayout.toFields(),
            ))))
            .putString(PREF_KIOSK_MODE, kioskMode.name)
            .putStringSet(PREF_VISIBLE_CUSTOMER_MODES, visibleCustomerModes.map { it.name }.toSet())
            .putString(PREF_MODE_PRINTER_PROFILES, JSONObject().apply {
                modePrinterProfiles.forEach { (mode, profile) -> put(mode.name, profile.encode()) }
            }.toString())
            .putString(PREF_ACTIVE_PRINTER, activePrinter.name)
            .putBoolean("thermal_bluetooth_enabled", thermalBluetoothEnabled)
            .putString("bluetooth_printer_address", bluetoothPrinterAddress)
            .putString("bluetooth_print_quality", bluetoothPrintQuality.name)
            .putString(PREF_IMAGE_MODE, imageMode.name)
            .putString(PREF_PAPER_SIZE, paperSize.name)
            .putString(PREF_SESSION_ORIENTATION, sessionOrientation.name)
            .putString(PREF_PRINT_ORIENTATION, printOrientation.name)
            .putString(PREF_MEDIA_TYPE, mediaType.name)
            .putString(PREF_PHOTO_PRINT_SPEED, photoPrintSpeed.name)
            .putInt(PREF_EPSON_HORIZONTAL_OFFSET_HUNDREDTHS, epsonHorizontalOffsetHundredths)
            .putInt(PREF_EPSON_VERTICAL_OFFSET_HUNDREDTHS, epsonVerticalOffsetHundredths)
            .putBoolean(PREF_EPSON_BORDERLESS_ENABLED, epsonBorderlessEnabled)
            .putInt(PREF_BRIGHTNESS, colorBrightness)
            .putInt(PREF_VIBRANCE, colorVibrance)
            .putInt(PREF_CONTRAST, colorContrast)
            .putString(PREF_CAMERA_SOURCE, cameraSource.name)
            .putBoolean(PREF_BOOTH_MIRROR_MODE, boothMirrorMode)
            .putInt(PREF_CAMERA_TIMER, cameraTimerSeconds)
            .putInt(PREF_SESSION_RETAKE_RETRY_LIMIT, sessionRetakeRetryLimit)
            .putBoolean(PREF_BOOTH_DECOR_PAGE_ENABLED, boothDecorPageEnabled)
            .putBoolean(PREF_SHOW_MAIN_REPRINT_BUTTON, showMainReprintButton)
            .putBoolean(PREF_SHOW_ADMIN_BUTTON_ON_MAIN_PAGE, false)
            .putBoolean(PREF_SHOW_HEADER_ON_MAIN_PAGE, false)
            .putBoolean(PREF_REQUIRE_ADMIN_PIN, requireAdminPin)
            .putBoolean(PREF_ID_PHOTO_SHOW_GALLERY_SELECT, idPhotoShowGallerySelect)
            .putString(PREF_LANDING_BUSINESS_NAME, landingBusinessName)
            .putBoolean(PREF_RECEIPTBOOTH_USE_BRANDING_NAME, receiptboothUseBrandingName)
            .putBoolean(PREF_NEWSPAPER_USE_BRANDING_NAME, newspaperUseBrandingName)
            .putString(PREF_LANDING_TAGLINE, landingTagline)
            .putInt(PREF_LANDING_BUSINESS_NAME_COLOR, landingBusinessNameColor)
            .putInt(PREF_LANDING_TAGLINE_COLOR, landingTaglineColor)
            .putString(PREF_LANDING_BACKGROUND, landingBackgroundUri)
            .putInt(PREF_LANDING_BACKGROUND_OVERLAY_PERCENT, landingBackgroundOverlayPercent)
            .putString(PREF_LANDING_LOGO, landingLogoUri)
            .putBoolean(PREF_PHOTOBOOTH_AUTO_PRINT, photoboothAutoPrint)
            .putBoolean(PREF_PHOTOBOOTH_LOCK_ADMIN_TEMPLATE, photoboothLockAdminTemplate)
            .putBoolean(PREF_PHOTOBOOTH_SIGNING_ENABLED, photoboothSigningEnabled)
            .putBoolean(PREF_PHOTOBOOTH_DOWNLOAD_QR_ENABLED, photoboothDownloadQrEnabled)
            .putString(PREF_VISIBLE_BOOTH_TEMPLATES, encodeVisibleBoothTemplates(visibleBoothTemplates))
            .putString(PREF_VISIBLE_PHOTOBOOTH_STICKER_GROUPS, encodeVisiblePhotoboothStickerGroups(visiblePhotoboothStickerGroups))
            .putString(PREF_BOOTH_TEMPLATE, boothTemplate.name)
            .putString(PREF_CUSTOM_TEMPLATE_BACKGROUND, customTemplateBackgroundUri)
            .putString(PREF_CUSTOM_TEMPLATE_BACKGROUND_TEMPLATE, customTemplateBackgroundTemplate?.name)
            .putString(PREF_CUSTOM_TEMPLATE_FRAMES, encodeCustomTemplateFrames(customTemplateFrames))
            .putString(PREF_CUSTOM_TEMPLATE_BACKGROUND_PLACEMENT, encodeBackgroundPlacement(customTemplateBackgroundPlacement))
            .putBoolean(PREF_CUSTOM_TEMPLATE_BACKGROUND_IN_FRONT, customTemplateBackgroundInFront)
            .putString(PREF_CUSTOM_TEMPLATE_STICKERS, encodePhotoboothStickers(customTemplateStickers))
            .putString(PREF_RECEIPTBOOTH_TEMPLATE, receiptboothTemplate.name)
            .putBoolean(PREF_RECEIPTBOOTH_LOCK_ADMIN_TEMPLATE, receiptboothLockAdminTemplate)
            .putString(PREF_RECEIPTBOOTH_CUSTOM_BACKGROUND, receiptboothCustomBackgroundUri)
            .putString(PREF_RECEIPTBOOTH_CUSTOM_BACKGROUND_DESIGN, receiptboothCustomBackgroundDesign?.name)
            .putString(PREF_RECEIPTBOOTH_CUSTOM_FRAMES, encodeCustomTemplateFrames(receiptboothCustomFrames))
            .putString(PREF_RECEIPTBOOTH_CUSTOM_BACKGROUND_PLACEMENT, encodeBackgroundPlacement(receiptboothCustomBackgroundPlacement))
            .putBoolean(PREF_RECEIPTBOOTH_CUSTOM_BACKGROUND_IN_FRONT, receiptboothCustomBackgroundInFront)
            .putString(PREF_RECEIPTBOOTH_CUSTOM_STICKERS, encodePhotoboothStickers(receiptboothCustomStickers))
            .putInt(PREF_RECEIPTBOOTH_CUSTOM_TEXT_COLOR, receiptboothCustomTextColor)
            .putString(PREF_RECEIPTBOOTH_TEMPLATE_TEXT_OVERRIDES, encodeReceiptTemplateTextOverrides(receiptboothTemplateTextOverrides))
            .putInt(PREF_RECEIPTBOOTH_MAX_PRINT_COPIES, receiptboothMaxPrintCopies)
            .putInt(PREF_RECEIPT_PRINT_BRIGHTNESS, receiptPrintBrightness)
            .putInt(PREF_RECEIPT_PRINT_DARKNESS, receiptPrintDarkness)
            .putBoolean(PREF_COIN_AUTO_CONNECT, coinAutoConnectEnabled)
            .apply()
        if (!themeLibraryReadError) {
            getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
                .putString("saved_booth_themes_v1", SavedBoothThemes.encode(savedBoothThemes)).apply()
        }
    }

    private fun loadLicenseSettings() {
        val preferences = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        licenseKey = preferences.getString(PREF_LICENSE_KEY, "").orEmpty()
        licenseState = normalizeLicenseState(LicenseState(
            status = preferences.getString(PREF_LICENSE_STATUS, "unknown").orEmpty().ifBlank { "unknown" },
            licensed = preferences.getBoolean(PREF_LICENSED, false),
            licenseId = preferences.getString(PREF_LICENSE_ID, null),
            plan = preferences.getString(PREF_LICENSE_PLAN, null),
            expiresAt = preferences.getString(PREF_LICENSE_EXPIRES_AT, null),
            trialStartedAt = preferences.getString(PREF_LICENSE_TRIAL_STARTED_AT, null),
            trialEndsAt = preferences.getString(PREF_LICENSE_TRIAL_ENDS_AT, null),
            serverTime = preferences.getString(PREF_LICENSE_SERVER_TIME, null),
        ))
    }

    private fun saveLicenseKey(value: String) {
        licenseKey = value.trim().uppercase(Locale.US)
        getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putString(PREF_LICENSE_KEY, licenseKey)
            .apply()
    }

    private fun saveLicenseState(state: LicenseState) {
        AppDebugLog.log(
            "LICENSE",
            "Saving license state; stableDeviceId=${licenseDeviceId()}; status=${state.status}; licensed=${state.licensed}; plan=${state.plan.orEmpty()}; expiresAt=${state.expiresAt.orEmpty()}; serverTime=${state.serverTime.orEmpty()}",
        )
        getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putString(PREF_LICENSE_STATUS, state.status)
            .putBoolean(PREF_LICENSED, state.licensed)
            .putString(PREF_LICENSE_ID, state.licenseId)
            .putString(PREF_LICENSE_PLAN, state.plan)
            .putString(PREF_LICENSE_EXPIRES_AT, state.expiresAt)
            .putString(PREF_LICENSE_TRIAL_STARTED_AT, state.trialStartedAt)
            .putString(PREF_LICENSE_TRIAL_ENDS_AT, state.trialEndsAt)
            .putString(PREF_LICENSE_SERVER_TIME, state.serverTime)
            .apply()
    }

    private fun loadBusinessPaymentSettings() {
        val preferences = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        businessPairingState = BusinessPairingState(
            status = preferences.getString(PREF_BUSINESS_PAIR_STATUS, "not_paired").orEmpty().ifBlank { "not_paired" },
            businessId = preferences.getString(PREF_BUSINESS_ID, "").orEmpty(),
            businessName = preferences.getString(PREF_BUSINESS_NAME, "").orEmpty(),
            paymentEnabled = preferences.getBoolean(PREF_BUSINESS_PAYMENT_ENABLED, false),
            qrphEnabled = preferences.getBoolean(PREF_BUSINESS_QRPH_ENABLED, false),
            pairedAt = preferences.getString(PREF_BUSINESS_PAIRED_AT, "").orEmpty(),
        )
        photoboothPrintPriceCentavos = preferences.getInt(PREF_PHOTOBOOTH_PRINT_PRICE_CENTAVOS, DEFAULT_PHOTOBOOTH_PRICE_CENTAVOS)
            .coerceIn(MIN_PAYMENT_CENTAVOS, MAX_PAYMENT_CENTAVOS)
        idPhotoPrintPriceCentavos = preferences.getInt(PREF_ID_PHOTO_PRINT_PRICE_CENTAVOS, DEFAULT_ID_PHOTO_PRICE_CENTAVOS)
            .coerceIn(MIN_PAYMENT_CENTAVOS, MAX_PAYMENT_CENTAVOS)
        reprintPriceCentavos = preferences.getInt(PREF_REPRINT_PRICE_CENTAVOS, DEFAULT_REPRINT_PRICE_CENTAVOS)
            .coerceIn(MIN_PAYMENT_CENTAVOS, MAX_PAYMENT_CENTAVOS)
        val legacyReceiptboothOneShotPrice = preferences.getInt(
            "${PREF_RECEIPTBOOTH_TEMPLATE_PRICE_PREFIX}${ReceiptboothTemplate.ONE_SHOT.name.lowercase(Locale.US)}",
            DEFAULT_RECEIPTBOOTH_PRICE_CENTAVOS,
        )
        receiptboothPricePerPrintCentavos = preferences.getInt(
            PREF_RECEIPTBOOTH_PRINT_PRICE_CENTAVOS,
            legacyReceiptboothOneShotPrice,
        ).coerceIn(MIN_PAYMENT_CENTAVOS, MAX_PAYMENT_CENTAVOS)
        newspaperPrintPriceCentavos = preferences.getInt(PREF_NEWSPAPER_PRINT_PRICE_CENTAVOS, DEFAULT_NEWSPAPER_PRICE_CENTAVOS)
            .coerceIn(MIN_PAYMENT_CENTAVOS, MAX_PAYMENT_CENTAVOS)
        allowFreePrintingWhenUnpaired = preferences.getBoolean(PREF_ALLOW_FREE_PRINTING_WHEN_UNPAIRED, allowFreePrintingWhenUnpaired)
        coinReaderPaymentEnabled = preferences.getBoolean(PREF_COIN_READER_PAYMENT_ENABLED, coinReaderPaymentEnabled)
        coinCreditBalanceCentavos = preferences.getInt(PREF_COIN_CREDIT_BALANCE_CENTAVOS, coinCreditBalanceCentavos)
            .coerceIn(0, MAX_PAYMENT_CENTAVOS)
        voucherPaymentEnabled = preferences.getBoolean(PREF_VOUCHER_PAYMENT_ENABLED, voucherPaymentEnabled)
        voucherPaymentAmountLabelVisible = preferences.getBoolean(
            PREF_VOUCHER_PAYMENT_AMOUNT_LABEL_VISIBLE,
            voucherPaymentAmountLabelVisible,
        )
        voucherCodes.clear()
        voucherCodes += decodeVoucherCodes(preferences.getString(PREF_VOUCHER_CODES, null))
    }

    private fun saveBusinessPaymentSettings() {
        getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putString(PREF_BUSINESS_PAIR_STATUS, businessPairingState.status)
            .putString(PREF_BUSINESS_ID, businessPairingState.businessId)
            .putString(PREF_BUSINESS_NAME, businessPairingState.businessName)
            .putBoolean(PREF_BUSINESS_PAYMENT_ENABLED, businessPairingState.paymentEnabled)
            .putBoolean(PREF_BUSINESS_QRPH_ENABLED, businessPairingState.qrphEnabled)
            .putString(PREF_BUSINESS_PAIRED_AT, businessPairingState.pairedAt)
            .putInt(PREF_PHOTOBOOTH_PRINT_PRICE_CENTAVOS, photoboothPrintPriceCentavos)
            .putInt(PREF_ID_PHOTO_PRINT_PRICE_CENTAVOS, idPhotoPrintPriceCentavos)
            .putInt(PREF_REPRINT_PRICE_CENTAVOS, reprintPriceCentavos)
            .putInt(PREF_RECEIPTBOOTH_PRINT_PRICE_CENTAVOS, receiptboothPricePerPrintCentavos)
            .putInt(PREF_NEWSPAPER_PRINT_PRICE_CENTAVOS, newspaperPrintPriceCentavos)
            .putBoolean(PREF_ALLOW_FREE_PRINTING_WHEN_UNPAIRED, allowFreePrintingWhenUnpaired)
            .putBoolean(PREF_COIN_READER_PAYMENT_ENABLED, coinReaderPaymentEnabled)
            .putInt(PREF_COIN_CREDIT_BALANCE_CENTAVOS, coinCreditBalanceCentavos)
            .putBoolean(PREF_VOUCHER_PAYMENT_ENABLED, voucherPaymentEnabled)
            .putBoolean(PREF_VOUCHER_PAYMENT_AMOUNT_LABEL_VISIBLE, voucherPaymentAmountLabelVisible)
            .putString(PREF_VOUCHER_CODES, encodeVoucherCodes(voucherCodes))
            .apply()
    }

    private fun decodeVoucherCodes(raw: String?): List<VoucherCode> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList {
                for (index in 0 until array.length()) {
                    val item = array.optJSONObject(index) ?: continue
                    val code = normalizeVoucherCode(item.optString("code"))
                    val remaining = item.optInt("remainingPrints", 0).coerceAtLeast(0)
                    val eventName = item.optString("eventName").trim()
                    val expiresAt = item.optString("expiresAt").trim()
                    if (code.isNotBlank() && remaining > 0) {
                        add(VoucherCode(code, remaining, eventName, expiresAt, VoucherCode.restoreMode(item.optString("mode"))))
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun encodeVoucherCodes(codes: List<VoucherCode>): String =
        JSONArray().apply {
            codes.filter { it.code.isNotBlank() && it.remainingPrints > 0 }
                .forEach { voucher ->
                    put(JSONObject().apply {
                        put("code", voucher.code)
                        put("remainingPrints", voucher.remainingPrints)
                        put("eventName", voucher.eventName)
                        put("expiresAt", voucher.expiresAt)
                        put("mode", voucher.mode?.name ?: JSONObject.NULL)
                    })
                }
        }.toString()

    private fun screenScroll(content: View): View = ScrollView(this).apply {
        isFillViewport = true
        addView(content)
    }

    private fun screenColumn(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        val horizontalPadding = if (isLandscapeUi()) dp(40) else dp(20)
        setPadding(horizontalPadding, 0, horizontalPadding, dp(96))
    }

    private fun isLandscapeUi(): Boolean =
        resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

    private fun landingBackgroundOverlayAlpha(): Int =
        (landingBackgroundOverlayPercent.coerceIn(
            MIN_LANDING_BACKGROUND_OVERLAY_PERCENT,
            MAX_LANDING_BACKGROUND_OVERLAY_PERCENT,
        ) * 255 / 100).coerceIn(0, 255)

    private fun applyAppOrientation() {
        requestedOrientation = when (sessionOrientation) {
            PhotoLayoutComposer.PrintOrientation.PORTRAIT -> ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
            PhotoLayoutComposer.PrintOrientation.LANDSCAPE -> ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
        }
    }

    private fun buildLandingScreen(): View {
        val displayName = landingBusinessName.ifBlank { "PhotoTags" }
        val hasCustomLandingLogo = !landingLogoUri.isNullOrBlank()
        val landingLogoSize = if (hasCustomLandingLogo) {
            if (isLandscapeUi()) dp(128) else dp(142)
        } else {
            if (isLandscapeUi()) dp(184) else dp(196)
        }
        val customerModeMenu = kioskMode != KioskMode.LIVE_CAMERA && KioskModeMenu.options(visibleCustomerModes).size > 1
        val landingMode = if (kioskMode == KioskMode.LIVE_CAMERA) kioskMode
            else KioskModeMenu.options(visibleCustomerModes).singleOrNull() ?: kioskMode
        val displayTagline = landingTagline.ifBlank {
            if (customerModeMenu) "Choose your experience. Make a keepsake." else when (landingMode) {
                KioskMode.PHOTOBOOTH -> "Four photos. One brilliant keepsake."
                KioskMode.ID_PHOTO -> "Clean, correctly sized ID photos in minutes."
                KioskMode.RECEIPTBOOTH -> "One photo. One cute thermal receipt."
                KioskMode.NEWSPAPER -> "Your memory, front page news."
                KioskMode.LIVE_CAMERA -> "Live Canon camera. Save every shot."
            }
        }
        val startButton = Button(this).apply {
            text = "START"
            styleLandingStartText(this)
            setOnClickListener { beginNewSession() }
        }
        val adminLockButton = ImageView(this).apply {
            contentDescription = "Open admin settings"
            setImageResource(android.R.drawable.ic_lock_lock)
            setColorFilter(Color.WHITE)
            scaleType = ImageView.ScaleType.CENTER
            setPadding(dp(10), dp(10), dp(10), dp(10))
            background = roundedDrawable(Color.argb(96, 0, 0, 0), 999, Color.argb(95, 255, 255, 255))
            elevation = dp(3).toFloat()
            isClickable = true
            isFocusable = true
            setOnClickListener { openAdminFromButton() }
        }
        val brandStack = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            addView(ImageView(this@MainActivity).apply {
                scaleType = ImageView.ScaleType.FIT_CENTER
                contentDescription = displayName
                setBackgroundColor(Color.TRANSPARENT)
                if (!setImageUriSafely(landingLogoUri, animate = true)) {
                    setAnimatedImageResource(R.drawable.taggy_phototags_5sec)
                }
            }, LinearLayout.LayoutParams(landingLogoSize, landingLogoSize))
            addView(TextView(this@MainActivity).apply {
                text = if (kioskMode == KioskMode.LIVE_CAMERA) kioskMode.displayName
                else KioskModeMenu.options(visibleCustomerModes).joinToString(" | ") { it.displayName }
                textSize = 12f
                setTextColor(if (kioskMode == KioskMode.PHOTOBOOTH || kioskMode == KioskMode.LIVE_CAMERA) COLOR_CAMERA else if (kioskMode == KioskMode.RECEIPTBOOTH) COLOR_PRINT else COLOR_ACCENT_LIGHT)
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                gravity = Gravity.CENTER
                includeFontPadding = false
                background = roundedDrawable(COLOR_HEADER_PANEL, 6, COLOR_HEADER_BORDER)
                setPadding(dp(14), dp(7), dp(14), dp(7))
            }, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply { topMargin = dp(22) })
            addView(TextView(this@MainActivity).apply {
                text = displayName
                textSize = if (isLandscapeUi()) 46f else 40f
                setTextColor(landingBusinessNameColor)
                typeface = Typeface.create("sans-serif", Typeface.BOLD)
                gravity = Gravity.CENTER
                includeFontPadding = false
                setPadding(0, dp(14), 0, 0)
            }, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ))
            addView(TextView(this@MainActivity).apply {
                text = displayTagline
                textSize = 17f
                setTextColor(landingTaglineColor)
                gravity = Gravity.CENTER
                setPadding(dp(12), dp(9), dp(12), if (isLandscapeUi()) 0 else dp(34))
            })
        }
        val center = LinearLayout(this).apply {
            orientation = if (isLandscapeUi()) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(28), dp(24), dp(28), dp(28))
            addView(brandStack, LinearLayout.LayoutParams(
                if (isLandscapeUi()) 0 else LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
                if (isLandscapeUi()) 1f else 0f,
            ))
            if (isLandscapeUi()) {
                addView(View(this@MainActivity), LinearLayout.LayoutParams(dp(30), 1))
            }
            addView(startButton, LinearLayout.LayoutParams(
                if (isLandscapeUi()) dp(360) else (resources.displayMetrics.widthPixels - dp(56)).coerceAtMost(dp(520)),
                if (isLandscapeUi()) dp(92) else dp(74),
            ).apply {
                if (isLandscapeUi()) marginStart = dp(10)
            })
        }
        return FrameLayout(this).apply {
            setBackgroundColor(COLOR_HEADER)
            landingBackgroundUri?.let { uriValue ->
                addView(ImageView(this@MainActivity).apply {
                    scaleType = ImageView.ScaleType.CENTER_CROP
                    setBackgroundColor(Color.TRANSPARENT)
                    setImageUriSafely(uriValue, animate = true)
                }, FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT,
                ))
                addView(View(this@MainActivity).apply {
                    setBackgroundColor(Color.argb(landingBackgroundOverlayAlpha(), 0, 0, 0))
                }, FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT,
                ))
            }
            addView(center, FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT,
            ))
            addView(adminLockButton, FrameLayout.LayoutParams(dp(42), dp(42), Gravity.TOP or Gravity.END).apply {
                topMargin = dp(16)
                marginEnd = dp(16)
            })
            addView(View(this@MainActivity).apply {
                background = GradientDrawable(
                    GradientDrawable.Orientation.LEFT_RIGHT,
                    intArrayOf(COLOR_CAMERA, COLOR_ACCENT, COLOR_PRINT),
                )
            }, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, dp(6), Gravity.BOTTOM))
        }
    }

    private fun buildPhotoScreen(): View = when (kioskMode) {
        KioskMode.PHOTOBOOTH -> buildPhotoboothCaptureScreen()
        KioskMode.ID_PHOTO -> buildIdPhotoScreen()
        KioskMode.NEWSPAPER -> buildNewspaperTemplateScreen()
        KioskMode.RECEIPTBOOTH -> buildReceiptboothPhotoScreen()
        KioskMode.LIVE_CAMERA -> buildLiveCameraModeScreen()
    }

    private fun buildLiveCameraModeScreen(): View {
        stopCameraSession()
        if (!isCanonEosCameraSource()) {
            cameraSource = CameraSource.CANON_EOS_450D
        }
        val selectedCanonSource = cameraSource
        headerTitleText.text = "LIVE CAMERA"
        headerModeText.text = selectedCanonSource.displayName
        stepLabel.text = "LIVE CAMERA"
        stepTitle.text = "Tap Capture or press the camera button"
        liveCameraCaptureInProgress = false

        val preview = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            setBackgroundColor(Color.BLACK)
            contentDescription = "${selectedCanonSource.displayName} live camera preview"
        }
        liveCameraStatusText = TextView(this).apply {
            text = "Starting ${selectedCanonSource.displayName} live view"
            textSize = 14f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(dp(16), dp(10), dp(16), dp(10))
            background = roundedDrawable(Color.argb(160, 0, 0, 0), 6)
        }
        val captureButton = Button(this).apply {
            text = "Capture"
            styleLandingStartButton(this)
            setOnClickListener { captureLiveCameraPhoto() }
        }
        val backToMenuButton = Button(this).apply {
            text = "Back to menu"
            styleCameraCancelButton(this)
            setOnClickListener { leaveLiveCameraMode() }
        }
        liveCameraCapturePreview = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            setBackgroundColor(Color.argb(180, 0, 0, 0))
            background = roundedDrawable(Color.argb(210, 0, 0, 0), 8, Color.WHITE)
            contentDescription = "Latest saved live camera photo"
            visibility = if (liveCameraLastPreviewBitmap == null) View.GONE else View.VISIBLE
            liveCameraLastPreviewBitmap?.let { setImageBitmap(it) }
            setOnClickListener { showSavedPhotosScreen() }
        }

        val frame = FrameLayout(this).apply {
            setBackgroundColor(Color.BLACK)
            addView(preview, FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT,
            ))
            addView(liveCameraStatusText, FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.TOP or Gravity.CENTER_HORIZONTAL,
            ).apply {
                topMargin = dp(72)
            })
            addView(backToMenuButton, FrameLayout.LayoutParams(
                if (isLandscapeUi()) dp(148) else dp(138),
                dp(48),
                Gravity.TOP or Gravity.START,
            ).apply {
                leftMargin = dp(16)
                topMargin = dp(16)
            })
            addView(captureButton, FrameLayout.LayoutParams(
                if (isLandscapeUi()) dp(220) else dp(190),
                dp(64),
                Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL,
            ).apply {
                bottomMargin = dp(24)
            })
            addView(liveCameraCapturePreview, FrameLayout.LayoutParams(
                dp(96),
                dp(72),
                Gravity.BOTTOM or Gravity.END,
            ).apply {
                rightMargin = dp(22)
                bottomMargin = dp(20)
            })
        }

        canonEosCameraController.start(
            view = preview,
            profile = canonEosProfileForCameraSource(selectedCanonSource),
            ready = { size ->
                if (screenState != ScreenState.KIOSK || kioskMode != KioskMode.LIVE_CAMERA || currentStep != PHOTO_STEP || cameraSource != selectedCanonSource) return@start
                liveCameraStatusText?.text = "Live ${size.width}x${size.height}"
            },
            error = { message ->
                if (screenState != ScreenState.KIOSK || kioskMode != KioskMode.LIVE_CAMERA || currentStep != PHOTO_STEP || cameraSource != selectedCanonSource) return@start
                liveCameraStatusText?.text = message
                showStatusMessage(message, true)
            },
        )
        return frame
    }

    private fun leaveLiveCameraMode() {
        stopCameraSession()
        liveCameraCaptureInProgress = false
        liveCameraStatusText = null
        liveCameraCapturePreview = null
        screenState = ScreenState.KIOSK
        showStep(LANDING_STEP)
    }

    private fun captureLiveCameraPhoto() {
        if (liveCameraCaptureInProgress) return
        liveCameraCaptureInProgress = true
        liveCameraStatusText?.text = "Saving photo"
        val directory = File(cacheDir, "captures").apply { mkdirs() }
        val file = File(directory, "phototags_live_${System.currentTimeMillis()}.jpg")
        canonEosCameraController.captureJpeg(file) { result ->
            liveCameraCaptureInProgress = false
            result.onSuccess { savedFile ->
                val saved = runCatching {
                    val bytes = savedFile.readBytes()
                    val uri = savePhotoLocally(bytes)
                    liveCameraLastCaptureUri = uri
                    liveCameraLastPreviewBitmap?.recycle()
                    liveCameraLastPreviewBitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                    liveCameraCapturePreview?.apply {
                        liveCameraLastPreviewBitmap?.let { setImageBitmap(it) }
                        visibility = View.VISIBLE
                    }
                    uri
                }
                saved.onSuccess {
                    liveCameraStatusText?.text = "Saved photo"
                    showStatusMessage("Live camera photo saved", false)
                }.onFailure { error ->
                    liveCameraStatusText?.text = "Save failed"
                    showStatusMessage(error.message ?: "Could not save live camera photo", true)
                }
            }.onFailure { error ->
                liveCameraStatusText?.text = "Capture failed"
                showStatusMessage(error.message ?: "The Canon EOS photo could not be captured", true)
            }
        }
    }

    private fun buildReceiptboothTemplateScreen(): View {
        // A locked template is already selected by Admin. Do not render a template
        // section or an empty receipt preview before any photos have been captured.
        if (receiptboothLockAdminTemplate) {
            return ScrollView(this).apply {
                isFillViewport = true
                addView(screenColumn().apply {
                    gravity = Gravity.CENTER
                    addView(TextView(this@MainActivity).apply {
                        text = "Ready to take photos"
                        textSize = 27f
                        setTextColor(COLOR_TEXT)
                        typeface = Typeface.DEFAULT_BOLD
                        gravity = Gravity.CENTER
                    })
                    addView(optionDescription("Tap Start Camera to begin."))
                }, FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                ))
            }
        }
        var selectedPreview: View? = null
        val controls = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(savedThemeMenu(SavedBoothTheme.Mode.RECEIPTBOOTH, RECEIPT_TEMPLATE_STEP))
            addView(sectionHint("RECEIPT TEMPLATE"))
            addView(receiptboothTemplateMenu(onSelectionChanged = {
                selectedPreview?.findViewWithTag<TextView>("receipt-template-title")?.text = receiptboothTemplate.displayName
                selectedPreview?.findViewWithTag<ImageView>("receipt-template-image")?.setImageResource(receiptboothTemplate.previewResId)
            }))
        }
        if (isLandscapeUi()) {
            return LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
                setPadding(dp(42), dp(18), dp(42), dp(22))
                setBackgroundColor(COLOR_HEADER)
                addView(LinearLayout(this@MainActivity).apply {
                    orientation = LinearLayout.VERTICAL
                    background = roundedDrawable(COLOR_HEADER_PANEL, 8, COLOR_HEADER_BORDER)
                    setPadding(dp(22), dp(18), dp(22), dp(22))
                    addView(TextView(this@MainActivity).apply {
                        text = "Choose your receipt"
                        textSize = 27f
                        setTextColor(Color.WHITE)
                        typeface = Typeface.DEFAULT_BOLD
                        includeFontPadding = false
                        setPadding(0, 0, 0, dp(8))
                    })
                    addView(ScrollView(this@MainActivity).apply {
                        isFillViewport = false
                        setOnScrollChangeListener { _, _, scrollY, _, _ ->
                            receiptboothTemplateScrollY = scrollY
                        }
                        addView(controls)
                        post { scrollTo(0, receiptboothTemplateScrollY) }
                    }, LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        0,
                        1f,
                    ))
                }, LinearLayout.LayoutParams(
                    0,
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    0.92f,
                ).apply {
                    marginEnd = dp(18)
                })
                addView(receiptboothSelectedTemplatePreview().also { selectedPreview = it }, LinearLayout.LayoutParams(
                    0,
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    1.08f,
                ))
            }
        }
        return ScrollView(this).apply {
            isFillViewport = true
            addView(screenColumn().apply {
                gravity = Gravity.CENTER
                addView(controls)
            }, FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
            ))
            setOnScrollChangeListener { _, _, scrollY, _, _ ->
                receiptboothTemplateScrollY = scrollY
            }
            post { scrollTo(0, receiptboothTemplateScrollY) }
        }
    }

    private fun receiptboothAdminTemplatePreview(imageHeight: Int): View = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER
        background = roundedDrawable(if (isLandscapeUi()) COLOR_HEADER_PANEL else COLOR_SURFACE, 8, if (isLandscapeUi()) COLOR_HEADER_BORDER else COLOR_BORDER)
        setPadding(dp(18), dp(16), dp(18), dp(18))
        addView(TextView(this@MainActivity).apply {
            text = "Admin Receipt Template"
            textSize = if (isLandscapeUi()) 25f else 22f
            setTextColor(if (isLandscapeUi()) Color.WHITE else COLOR_TEXT)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            includeFontPadding = false
            setPadding(0, 0, 0, dp(12))
        }, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT,
        ))
        val previewBitmap = composeCustomReceiptboothBitmap(
            photos = emptyList(),
            backgroundUri = receiptboothCustomBackgroundUri,
            backgroundDesign = receiptboothCustomBackgroundDesign,
            frames = receiptboothCustomFrames,
            backgroundPlacement = receiptboothCustomBackgroundPlacement,
            backgroundInFront = receiptboothCustomBackgroundInFront,
            adminStickers = receiptboothCustomStickers,
            includeDecorations = false,
            strokes = emptyList(),
            stickers = emptyList(),
        )
        addView(FrameLayout(this@MainActivity).apply {
            background = roundedDrawable(Color.WHITE, 6)
            setPadding(dp(8), dp(8), dp(8), dp(8))
            addView(ImageView(this@MainActivity).apply {
                scaleType = ImageView.ScaleType.FIT_CENTER
                setImageBitmap(previewBitmap)
                contentDescription = "Admin receipt template"
                addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
                    override fun onViewAttachedToWindow(v: View) = Unit
                    override fun onViewDetachedFromWindow(v: View) {
                        if (!previewBitmap.isRecycled) previewBitmap.recycle()
                    }
                })
            }, FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT,
            ))
        }, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            if (imageHeight == LinearLayout.LayoutParams.MATCH_PARENT) 0 else imageHeight,
            if (imageHeight == LinearLayout.LayoutParams.MATCH_PARENT) 1f else 0f,
        ))
    }

    private fun receiptboothSelectedTemplatePreview(): View = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER
        background = roundedDrawable(if (isLandscapeUi()) COLOR_HEADER_PANEL else COLOR_SURFACE, 8, if (isLandscapeUi()) COLOR_HEADER_BORDER else COLOR_BORDER)
        setPadding(dp(18), dp(16), dp(18), dp(18))
        addView(TextView(this@MainActivity).apply {
            tag = "receipt-template-title"
            text = savedBoothThemes.firstOrNull { it.id == selectedThemeIds[SavedBoothTheme.Mode.RECEIPTBOOTH] }?.label
                ?: receiptboothTemplate.displayName
            textSize = if (isLandscapeUi()) 25f else 22f
            setTextColor(if (isLandscapeUi()) Color.WHITE else COLOR_TEXT)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            includeFontPadding = false
            setPadding(0, 0, 0, dp(12))
        }, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT,
        ))
        addView(FrameLayout(this@MainActivity).apply {
            background = roundedDrawable(Color.WHITE, 6)
            setPadding(dp(8), dp(8), dp(8), dp(8))
            addView(ImageView(this@MainActivity).apply {
                tag = "receipt-template-image"
                scaleType = ImageView.ScaleType.FIT_CENTER
                adjustViewBounds = false
                val selectedTheme = savedBoothThemes.firstOrNull { it.id == selectedThemeIds[SavedBoothTheme.Mode.RECEIPTBOOTH] }
                if (selectedTheme == null) setImageResource(receiptboothTemplate.previewResId)
                else setOwnedThemePreview(this, selectedTheme)
                contentDescription = "Selected receipt template"
            }, FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT,
            ))
        }, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            0,
            1f,
        ))
    }

    private fun buildReceiptboothPhotoScreen(): View {
        val hasPhoto = boothPreviewBitmaps.isNotEmpty()
        if (isLandscapeUi()) {
            val root = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
                setPadding(dp(42), dp(18), dp(42), dp(22))
                setBackgroundColor(COLOR_HEADER)
            }
            val stage = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                background = roundedDrawable(COLOR_HEADER_PANEL, 8, COLOR_HEADER_BORDER)
                setPadding(dp(28), dp(22), dp(28), dp(24))
                addView(TextView(this@MainActivity).apply {
                    text = "Receiptbooth"
                    textSize = 14f
                    setTextColor(COLOR_CAMERA)
                    typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                    includeFontPadding = false
                    letterSpacing = 0.04f
                    gravity = Gravity.CENTER
                })
                addView(TextView(this@MainActivity).apply {
                    text = if (hasPhoto) "Ready to decorate" else "Take your receipt photos"
                    textSize = 42f
                    setTextColor(Color.WHITE)
                    typeface = Typeface.create("sans-serif", Typeface.BOLD)
                    gravity = Gravity.CENTER
                    includeFontPadding = false
                    setPadding(0, dp(12), 0, dp(10))
                })
                addView(TextView(this@MainActivity).apply {
                    text = "Use the same live camera flow, then turn your photos into a 58mm thermal keepsake."
                    textSize = 16f
                    setTextColor(COLOR_HEADER_TEXT)
                    gravity = Gravity.CENTER
                    setPadding(dp(10), 0, dp(10), dp(24))
                })
                addView(Button(this@MainActivity).apply {
                    text = if (hasPhoto) "Retake Photos" else "Take Photos"
                    styleActionButton(this, COLOR_CAMERA)
                    textSize = 21f
                    setCompoundDrawablesWithIntrinsicBounds(android.R.drawable.ic_menu_camera, 0, 0, 0)
                    compoundDrawableTintList = ColorStateList.valueOf(Color.WHITE)
                    compoundDrawablePadding = dp(14)
                    setOnClickListener { startReceiptboothCameraSequence() }
                }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(86)).apply {
                    topMargin = dp(6)
                })
            }
            val rail = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(dp(18), 0, 0, 0)
                addView(receiptboothPhotoTile(), LinearLayout.LayoutParams(dp(190), 0, 1f))
            }
            root.addView(stage, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f).apply {
                marginEnd = dp(20)
            })
            root.addView(rail, LinearLayout.LayoutParams(dp(220), LinearLayout.LayoutParams.MATCH_PARENT))
            return root
        }
        val column = screenColumn().apply {
            gravity = Gravity.CENTER
            orientation = LinearLayout.VERTICAL
        }
        val copyPane = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            addView(TextView(this@MainActivity).apply {
                text = if (hasPhoto) "Your photos are ready" else "Take receipt photos"
                textSize = 26f
                setTextColor(COLOR_TEXT)
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                setPadding(dp(8), dp(8), dp(8), dp(8))
            })
            addView(TextView(this@MainActivity).apply {
                val count = receiptboothActiveFrameCount()
                text = "This template needs $count photo${if (count == 1) "" else "s"}."
                textSize = 15f
                setTextColor(COLOR_MUTED)
                gravity = Gravity.CENTER
                setPadding(dp(20), 0, dp(20), dp(22))
            })
        }
        val actionPane = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            addView(Button(this@MainActivity).apply {
                text = if (hasPhoto) "Retake Photos" else "Take Receipt Photos"
                styleActionButton(this, COLOR_CAMERA)
                textSize = 19f
                setCompoundDrawablesWithIntrinsicBounds(android.R.drawable.ic_menu_camera, 0, 0, 0)
                compoundDrawableTintList = ColorStateList.valueOf(Color.WHITE)
                compoundDrawablePadding = dp(14)
                setOnClickListener { startReceiptboothCameraSequence() }
            }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(72)))
        }
        column.addView(copyPane)
        column.addView(receiptboothPhotoTile(), LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(210)).apply {
            bottomMargin = dp(22)
        })
        column.addView(actionPane, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        return screenScroll(column)
    }

    private fun buildIdPhotoScreen(): View {
        val column = screenColumn().apply {
            gravity = Gravity.CENTER
            orientation = if (isLandscapeUi()) LinearLayout.HORIZONTAL else LinearLayout.VERTICAL
        }
        val copyPane = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
        }
        copyPane.addView(TextView(this).apply {
            text = "How would you like to begin?"
            textSize = 24f
            setTextColor(COLOR_TEXT)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setPadding(dp(8), dp(8), dp(8), dp(8))
        })
        copyPane.addView(TextView(this).apply {
            text = if (idPhotoShowGallerySelect) {
                "Take a fresh selfie or choose a photo already on this device."
            } else {
                "Take a fresh selfie using the guided camera."
            }
            textSize = 15f
            setTextColor(COLOR_MUTED)
            gravity = Gravity.CENTER
            setPadding(dp(20), 0, dp(20), if (isLandscapeUi()) dp(10) else dp(28))
        })
        val actionPane = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
        }
        actionPane.addView(Button(this).apply {
            text = "Take a Picture"
            styleActionButton(this, COLOR_CAMERA)
            textSize = 19f
            setCompoundDrawablesWithIntrinsicBounds(android.R.drawable.ic_menu_camera, 0, 0, 0)
            compoundDrawableTintList = ColorStateList.valueOf(Color.WHITE)
            compoundDrawablePadding = dp(14)
            setOnClickListener { takePhoto() }
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(86)).apply {
            bottomMargin = dp(14)
        })
        if (idPhotoShowGallerySelect) {
            actionPane.addView(Button(this).apply {
                text = "Select a Photo"
                styleActionButton(this, COLOR_ACCENT)
                textSize = 19f
                setCompoundDrawablesWithIntrinsicBounds(android.R.drawable.ic_menu_gallery, 0, 0, 0)
                compoundDrawableTintList = ColorStateList.valueOf(Color.WHITE)
                compoundDrawablePadding = dp(14)
                setOnClickListener { openGallery() }
            }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(86)))
        }
        if (selectedImageUri != null) {
            actionPane.addView(TextView(this).apply {
                text = "Current photo: $selectedImageName"
                textSize = 13f
                setTextColor(COLOR_MUTED)
                gravity = Gravity.CENTER
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                setPadding(dp(12), dp(20), dp(12), 0)
            })
        }
        if (isLandscapeUi()) {
            column.addView(copyPane, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.9f).apply {
                marginEnd = dp(18)
            })
            column.addView(actionPane, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.1f).apply {
                marginStart = dp(18)
            })
        } else {
            column.addView(copyPane)
            column.addView(actionPane, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        }
        return screenScroll(column)
    }

    private fun showSavedPhotosScreen(folder: String? = null, selectedPhoto: LocalPhoto? = null) {
        stopSpecialScreenEffects()
        screenState = ScreenState.SAVED_PHOTOS
        isAdmin = false
        currentStep = LANDING_STEP
        localGalleryFolder = folder
        localGallerySelectedPhoto = selectedPhoto
        hideHeaderActionButtons()
        stepBarView.visibility = View.GONE
        footerView.visibility = View.GONE
        headerTitleText.text = when {
            selectedPhoto != null -> "Saved Photo"
            folder != null -> folder
            else -> "Saved Photos"
        }
        headerModeText.text = when {
            selectedPhoto != null -> "Reprint or review"
            folder != null -> "PhotoTags local gallery"
            else -> "Folders by date"
        }
        stepContainer.removeAllViews()
        stepContainer.addView(buildSavedPhotosScreen(), FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT,
        ))
        updateFooter()
    }

    private fun handleSavedPhotosBack() {
        when {
            localGallerySelectedPhoto != null -> showSavedPhotosScreen(localGalleryFolder, null)
            localGalleryFolder != null -> showSavedPhotosScreen(null, null)
            else -> showStep(LANDING_STEP)
        }
    }

    private fun buildSavedPhotosScreen(): View = when {
        localGallerySelectedPhoto != null -> buildSavedPhotoDetailScreen(checkNotNull(localGallerySelectedPhoto))
        localGalleryFolder != null -> buildSavedFolderScreen(checkNotNull(localGalleryFolder))
        else -> buildSavedFolderListScreen()
    }

    private fun buildSavedFolderListScreen(): View {
        val folders = queryLocalPhotoFolders()
        val column = screenColumn()
        column.addView(savedGalleryBackButton("Back") { showStep(LANDING_STEP) })
        column.addView(sectionHint("SAVED PHOTO FOLDERS"))
        if (folders.isEmpty()) {
            column.addView(optionDescription("No saved photobooth photos yet. Finished sessions will appear here by date."))
        } else {
            val columns = if (isLandscapeUi()) 4 else 2
            folders.chunked(columns).forEachIndexed { rowIndex, rowFolders ->
                column.addView(LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    rowFolders.forEachIndexed { index, folder ->
                        addView(savedFolderTile(folder), LinearLayout.LayoutParams(0, dp(164), 1f).apply {
                            if (index > 0) marginStart = dp(6)
                            if (index < rowFolders.lastIndex) marginEnd = dp(6)
                        })
                    }
                    repeat(columns - rowFolders.size) {
                        addView(View(this@MainActivity), LinearLayout.LayoutParams(0, dp(164), 1f).apply {
                            marginStart = dp(6)
                        })
                    }
                }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(164)).apply {
                    if (rowIndex > 0) topMargin = dp(8)
                })
            }
        }
        return screenScroll(column)
    }

    private fun buildSavedFolderScreen(folder: String): View {
        val photos = queryLocalPhotos(folder)
        val column = screenColumn()
        column.addView(savedGalleryBackButton("Back") { showSavedPhotosScreen(null, null) })
        column.addView(sectionHint("PHOTOS IN $folder"))
        if (photos.isEmpty()) {
            column.addView(optionDescription("No photos were found in this folder."))
        } else {
            photos.chunked(if (isLandscapeUi()) 4 else 2).forEachIndexed { rowIndex, rowItems ->
                column.addView(LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    rowItems.forEachIndexed { index, photo ->
                        addView(localPhotoTile(photo), LinearLayout.LayoutParams(0, dp(168), 1f).apply {
                            if (index > 0) marginStart = dp(6)
                            if (index < rowItems.lastIndex) marginEnd = dp(6)
                        })
                    }
                    repeat((if (isLandscapeUi()) 4 else 2) - rowItems.size) {
                        addView(View(this@MainActivity), LinearLayout.LayoutParams(0, dp(168), 1f).apply {
                            marginStart = dp(6)
                        })
                    }
                }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(168)).apply {
                    if (rowIndex > 0) topMargin = dp(8)
                })
            }
        }
        return screenScroll(column)
    }

    private fun localPhotoTile(photo: LocalPhoto): View = FrameLayout(this).apply {
        background = roundedDrawable(COLOR_PREVIEW, 8, COLOR_BORDER)
        setPadding(dp(3), dp(3), dp(3), dp(3))
        addView(ImageView(this@MainActivity).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            setImageURI(photo.uri)
            contentDescription = photo.fileName
        }, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT,
        ))
        addView(TextView(this@MainActivity).apply {
            text = photo.fileName
            textSize = 11f
            setTextColor(Color.WHITE)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            background = roundedDrawable(Color.argb(178, 0, 0, 0), 6)
            setPadding(dp(8), dp(5), dp(8), dp(5))
        }, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.WRAP_CONTENT,
            Gravity.BOTTOM,
        ))
        setOnClickListener {
            localGalleryReprintCopies = 1
            showSavedPhotosScreen(photo.dateFolder, photo)
        }
    }

    private fun buildSavedPhotoDetailScreen(photo: LocalPhoto): View {
        val column = screenColumn().apply {
            gravity = Gravity.CENTER_HORIZONTAL
        }
        column.addView(savedGalleryBackButton("Back") { showSavedPhotosScreen(photo.dateFolder, null) })
        column.addView(previewPanel(null, if (isLandscapeUi()) dp(280) else dp(250)) { imageView ->
            imageView.setImageURI(photo.uri)
            imageView.contentDescription = photo.fileName
        })
        column.addView(sectionHint("REPRINT COPIES"))
        column.addView(copyCountControl(), LinearLayout.LayoutParams(dp(226), LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            gravity = Gravity.CENTER_HORIZONTAL
        })
        column.addView(Button(this).apply {
            text = "Reprint"
            styleActionButton(this, COLOR_PRINT)
            setOnClickListener { reprintSavedPhoto(photo, localGalleryReprintCopies) }
        }, LinearLayout.LayoutParams(dp(178), dp(52)).apply {
            gravity = Gravity.CENTER_HORIZONTAL
            topMargin = dp(12)
        })
        column.addView(Button(this).apply {
            text = "Delete photo"
            styleSecondaryButton(this, STATUS_ERROR)
            setCompoundDrawablesWithIntrinsicBounds(android.R.drawable.ic_menu_delete, 0, 0, 0)
            compoundDrawablePadding = dp(6)
            setOnClickListener { confirmDeleteSavedPhoto(photo) }
        }, LinearLayout.LayoutParams(dp(178), dp(48)).apply {
            gravity = Gravity.CENTER_HORIZONTAL
            topMargin = dp(10)
        })
        return screenScroll(column)
    }

    private fun copyCountControl(): View = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER
        setPadding(dp(4), dp(4), dp(4), dp(4))
        background = roundedDrawable(COLOR_PANEL, 8)
        addView(Button(this@MainActivity).apply {
            text = "-"
            styleSecondaryButton(this, COLOR_ACCENT)
            textSize = 22f
            setOnClickListener {
                localGalleryReprintCopies = (localGalleryReprintCopies - 1).coerceAtLeast(1)
                showSavedPhotosScreen(localGalleryFolder, localGallerySelectedPhoto)
            }
        }, LinearLayout.LayoutParams(dp(64), dp(54)).apply { marginEnd = dp(8) })
        addView(TextView(this@MainActivity).apply {
            text = localGalleryReprintCopies.toString()
            textSize = 22f
            setTextColor(COLOR_TEXT)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            includeFontPadding = false
        }, LinearLayout.LayoutParams(dp(62), dp(54)))
        addView(Button(this@MainActivity).apply {
            text = "+"
            styleSecondaryButton(this, COLOR_ACCENT)
            textSize = 22f
            setOnClickListener {
                localGalleryReprintCopies = (localGalleryReprintCopies + 1).coerceAtMost(MAX_REPRINT_COPIES)
                showSavedPhotosScreen(localGalleryFolder, localGallerySelectedPhoto)
            }
        }, LinearLayout.LayoutParams(dp(64), dp(54)).apply { marginStart = dp(8) })
    }

    private fun queryLocalPhotoFolders(): List<LocalPhotoFolder> {
        val photos = queryLocalPhotos(folder = null)
        return photos.groupBy { it.dateFolder }
            .map { (folder, items) ->
                LocalPhotoFolder(
                    name = folder,
                    photoCount = items.size,
                    newestDateAddedSeconds = items.maxOfOrNull { it.dateAddedSeconds } ?: 0L,
                )
            }
            .sortedByDescending { it.newestDateAddedSeconds }
    }

    private fun queryLocalPhotos(folder: String?): List<LocalPhoto> {
        val projection = mutableListOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.DISPLAY_NAME,
            MediaStore.Images.Media.DATE_ADDED,
        )
        val hasRelativePath = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
        if (hasRelativePath) {
            projection += MediaStore.Images.Media.RELATIVE_PATH
        } else {
            @Suppress("DEPRECATION")
            projection += MediaStore.Images.Media.DATA
        }
        val basePath = "${Environment.DIRECTORY_PICTURES}/PhotoTags/"
        val selection: String?
        val selectionArgs: Array<String>?
        if (hasRelativePath) {
            selection = if (folder == null) {
                "${MediaStore.Images.Media.RELATIVE_PATH} LIKE ?"
            } else {
                "${MediaStore.Images.Media.RELATIVE_PATH} = ?"
            }
            selectionArgs = arrayOf(if (folder == null) "$basePath%" else "$basePath$folder/")
        } else {
            @Suppress("DEPRECATION")
            val dataColumn = MediaStore.Images.Media.DATA
            val publicPictures = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES).absolutePath
            val legacyPath = "$publicPictures${File.separator}PhotoTags${File.separator}"
            selection = if (folder == null) "$dataColumn LIKE ?" else "$dataColumn LIKE ?"
            selectionArgs = arrayOf(if (folder == null) "$legacyPath%" else "$legacyPath$folder${File.separator}%")
        }
        val photos = mutableListOf<LocalPhoto>()
        contentResolver.query(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            projection.toTypedArray(),
            selection,
            selectionArgs,
            "${MediaStore.Images.Media.DATE_ADDED} DESC",
        )?.use { cursor ->
            val idIndex = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
            val nameIndex = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DISPLAY_NAME)
            val dateIndex = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_ADDED)
            val pathIndex = cursor.getColumnIndexOrThrow(
                if (hasRelativePath) {
                    MediaStore.Images.Media.RELATIVE_PATH
                } else {
                    @Suppress("DEPRECATION")
                    MediaStore.Images.Media.DATA
                },
            )
            while (cursor.moveToNext()) {
                val id = cursor.getLong(idIndex)
                val fileName = cursor.getString(nameIndex) ?: "PhotoTags photo"
                val dateAdded = cursor.getLong(dateIndex)
                val path = cursor.getString(pathIndex).orEmpty()
                val dateFolder = if (hasRelativePath) {
                    path.trimEnd('/').substringAfterLast('/', missingDelimiterValue = LOCAL_PHOTO_DATE_FORMAT.format(Date(dateAdded * 1000L)))
                } else {
                    File(path).parentFile?.name ?: LOCAL_PHOTO_DATE_FORMAT.format(Date(dateAdded * 1000L))
                }
                photos += LocalPhoto(
                    uri = ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id),
                    fileName = fileName,
                    dateFolder = dateFolder,
                    dateAddedSeconds = dateAdded,
                )
            }
        }
        return photos
    }

    private fun confirmDeleteSavedPhoto(photo: LocalPhoto) {
        if (isBusy) return
        AlertDialog.Builder(this)
            .setTitle("Delete saved photo?")
            .setMessage("This will remove ${photo.fileName} from the saved photo gallery.")
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Delete") { _, _ -> deleteSavedPhoto(photo) }
            .show()
    }

    private fun deleteSavedPhoto(photo: LocalPhoto) {
        runCatching {
            contentResolver.delete(photo.uri, null, null)
        }.onSuccess { deletedRows ->
            if (deletedRows > 0) {
                AppDebugLog.log("GALLERY", "Deleted saved photo uri=${photo.uri}; fileName=${photo.fileName}")
                showStatusMessage("Deleted saved photo", false)
                localGallerySelectedPhoto = null
                localGalleryReprintCopies = 1
                showSavedPhotosScreen(photo.dateFolder, null)
            } else {
                AppDebugLog.log("GALLERY", "Delete saved photo affected no rows; uri=${photo.uri}; fileName=${photo.fileName}")
                showStatusMessage("Could not delete saved photo", true)
            }
        }.onFailure { error ->
            AppDebugLog.log("GALLERY", "Delete saved photo failed: ${error.message}")
            showStatusMessage(error.message ?: "Could not delete saved photo", true)
        }
    }

    private fun reprintSavedPhoto(photo: LocalPhoto, copies: Int) {
        if (isBusy || activeReprintBatchId != null) return
        if (!ensureLicensedOrTrialAccess("reprint saved photos")) return
        val safeCopies = copies.coerceIn(1, MAX_REPRINT_COPIES)
        val batchId = UUID.randomUUID().toString()
        val settings = capturePrintSettings()
        try {
            transactionDatabase.beginReprint(batchId, safeCopies,
                businessPairingState.businessId.takeIf { businessPairingState.status == "paired" }.orEmpty(), licenseDeviceId())
        } catch (error: Exception) {
            Toast.makeText(this, "Could not record reprint. No print was sent.", Toast.LENGTH_LONG).show()
            AppDebugLog.log("REPRINT", "Could not create durable batch", error)
            return
        }
        activeReprintBatchId = batchId
        setBusy(true, "Preparing")
        showStatusMessage("Initializing reprint...", false)
        showReprintInitializingOverlay()
        Handler(Looper.getMainLooper()).postDelayed({
            if (isDestroyed || isFinishing) return@postDelayed
            hideReprintInitializingOverlay()
            prepareSavedPhotoReprint(photo, safeCopies, batchId, settings, 0)
        }, REPRINT_INITIALIZING_ANIMATION_MS)
    }

    private fun prepareSavedPhotoReprint(photo: LocalPhoto, copies: Int, batchId: String, settings: PrintSettings, index: Int) {
        val observer = PrintJobObserver(
            onStarted = { transactionDatabase.markReprintSending(batchId, index) },
            onResult = { result -> runOnUiThread {
                try {
                    val summary = transactionDatabase.finishReprintJob(batchId, index, result)
                    if (summary != null) {
                        activeReprintBatchId = null
                        setBusy(false)
                        updatePrinterStatus("Reprint: ${summary.copiesSent}/${summary.copiesRequested} sent (${summary.printStatus})",
                            if (summary.printStatus == "submitted") STATUS_READY else STATUS_ERROR)
                        syncPendingTransactions(force = true)
                        if (isAdmin && adminTab == AdminTab.DASHBOARD) refreshAdminScreen()
                    } else if (result == PrintSendResult.SENT && activeReprintBatchId == batchId) {
                        prepareSavedPhotoReprint(photo, copies, batchId, settings, index + 1)
                    }
                } catch (error: Exception) {
                    activeReprintBatchId = null
                    setBusy(false)
                    AppDebugLog.log("REPRINT", "Could not finalize batch; retained for restart recovery", error)
                    Toast.makeText(this, "Reprint result needs review. Tracking will recover on restart.", Toast.LENGTH_LONG).show()
                }
            } },
        )
        printPreparationExecutor.execute {
            try {
                if (isDestroyed || isFinishing) {
                    observer.complete(PrintSendResult.UNKNOWN)
                    return@execute
                }
                val source = decodeBitmap(photo.uri, COMPOSITION_SOURCE_MAX_SIZE, COMPOSITION_SOURCE_MAX_SIZE)
                    ?: throw IllegalArgumentException("The saved photo could not be opened.")
                try { printSavedPhotoBitmap(source, 1, settings, observer) }
                finally { source.recycle() }
            } catch (error: Exception) {
                AppDebugLog.log("REPRINT", "Could not prepare reprint job", error)
                observer.complete(PrintSendResult.FAILED)
            }
        }
    }

    private fun showReprintInitializingOverlay() {
        hideReprintInitializingOverlay()
        val overlay = FrameLayout(this).apply {
            setBackgroundColor(Color.argb(86, 0, 0, 0))
            isClickable = true
            isFocusable = true
            addView(brandedPrintLoadingCard(), FrameLayout.LayoutParams(dp(210), dp(210), Gravity.CENTER))
        }
        reprintInitializingOverlay = overlay
        stepContainer.addView(overlay, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT,
        ))
    }

    private fun hideReprintInitializingOverlay() {
        reprintInitializingOverlay?.let { overlay ->
            (overlay.parent as? FrameLayout)?.removeView(overlay)
        }
        reprintInitializingOverlay = null
    }

    private fun brandedPrintLoadingCard(): View =
        FrameLayout(this).apply {
            background = roundedDrawable(Color.argb(210, 255, 255, 255), 8)
            setPadding(dp(18), dp(18), dp(18), dp(18))
            addView(CirclingLightFrameView(this@MainActivity), FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT,
            ))
            addView(ImageView(this@MainActivity).apply {
                scaleType = ImageView.ScaleType.FIT_CENTER
                contentDescription = "Print initializing"
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    val drawable = ImageDecoder.decodeDrawable(
                        ImageDecoder.createSource(resources, R.drawable.phototags_print_loading_transparent),
                    )
                    setImageDrawable(drawable)
                    (drawable as? AnimatedImageDrawable)?.start()
                } else {
                    setImageResource(R.drawable.phototags_print_loading_transparent)
                }
            }, FrameLayout.LayoutParams(dp(164), dp(164), Gravity.CENTER))
        }

    private inner class CirclingLightFrameView(context: Context) : View(context) {
        private val frameRect = RectF()
        private val framePath = Path()
        private val pathMeasure = PathMeasure()
        private val segmentPath = Path()
        private var progress = 0f
        private var animator: ValueAnimator? = null

        private val basePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = dp(2).toFloat()
            color = Color.argb(70, Color.red(COLOR_ACCENT), Color.green(COLOR_ACCENT), Color.blue(COLOR_ACCENT))
        }
        private val lightPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            strokeWidth = dp(4).toFloat()
        }
        private val trailPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            strokeWidth = dp(3).toFloat()
        }

        init {
            setLayerType(LAYER_TYPE_SOFTWARE, null)
        }

        override fun onAttachedToWindow() {
            super.onAttachedToWindow()
            animator = ValueAnimator.ofFloat(0f, 1f).apply {
                duration = 1_350L
                repeatCount = ValueAnimator.INFINITE
                interpolator = LinearInterpolator()
                addUpdateListener {
                    progress = it.animatedValue as Float
                    invalidate()
                }
                start()
            }
        }

        override fun onDetachedFromWindow() {
            animator?.cancel()
            animator = null
            super.onDetachedFromWindow()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            if (width <= 0 || height <= 0) return
            val inset = dp(7).toFloat()
            val radius = dp(13).toFloat()
            frameRect.set(inset, inset, width - inset, height - inset)
            framePath.reset()
            framePath.addRoundRect(frameRect, radius, radius, Path.Direction.CW)
            canvas.drawRoundRect(frameRect, radius, radius, basePaint)
            pathMeasure.setPath(framePath, false)
            val length = pathMeasure.length
            if (length <= 0f) return
            val head = length * progress
            drawLightSegment(canvas, head - length * 0.17f, head - length * 0.06f, COLOR_ACCENT, 120, length, trailPaint)
            drawLightSegment(canvas, head - length * 0.08f, head + length * 0.05f, COLOR_CAMERA, 185, length, trailPaint)
            drawLightSegment(canvas, head, head + length * 0.17f, COLOR_PRINT, 255, length, lightPaint)
        }

        private fun drawLightSegment(
            canvas: Canvas,
            rawStart: Float,
            rawEnd: Float,
            color: Int,
            alpha: Int,
            length: Float,
            paint: Paint,
        ) {
            val start = wrapDistance(rawStart, length)
            val end = wrapDistance(rawEnd, length)
            paint.color = Color.argb(alpha, Color.red(color), Color.green(color), Color.blue(color))
            paint.setShadowLayer(dp(8).toFloat(), 0f, 0f, paint.color)
            if (rawEnd - rawStart >= length) {
                canvas.drawPath(framePath, paint)
                return
            }
            if (start <= end) {
                drawMeasuredSegment(canvas, start, end, paint)
            } else {
                drawMeasuredSegment(canvas, start, length, paint)
                drawMeasuredSegment(canvas, 0f, end, paint)
            }
        }

        private fun drawMeasuredSegment(canvas: Canvas, start: Float, end: Float, paint: Paint) {
            segmentPath.reset()
            pathMeasure.getSegment(start, end, segmentPath, true)
            canvas.drawPath(segmentPath, paint)
        }

        private fun wrapDistance(value: Float, length: Float): Float {
            var wrapped = value % length
            if (wrapped < 0f) wrapped += length
            return wrapped
        }
    }

    private fun dispatchReprintJob(observer: PrintJobObserver, send: () -> Unit) {
        runOnUiThread {
            if (isDestroyed || isFinishing) { observer.complete(PrintSendResult.UNKNOWN); return@runOnUiThread }
            try { send() }
            catch (error: Exception) {
                AppDebugLog.log("REPRINT", "Printer dispatch failed", error)
                observer.complete(PrintSendResult.UNKNOWN)
            }
        }
    }

    private fun printSavedPhotoBitmap(bitmap: Bitmap, copies: Int, settings: PrintSettings, observer: PrintJobObserver) {
        if (settings.kioskMode == KioskMode.NEWSPAPER) {
            printNewspaperPage(bitmap, settings.activePrinter, settings.imageMode,
                settings.colorBrightness, settings.colorVibrance, settings.colorContrast, observer)
            return
        }
        if (settings.activePrinter.isThermal()) {
            val thermalJob = repeatThermalJob(
                createThermalImageJob(bitmap, settings.activePrinter.thermalPrintWidthDots(),
                    settings.thermalBluetoothEnabled, settings.bluetoothPrinterAddress), copies,
            )
            dispatchReprintJob(observer) {
                val detail = "${settings.activePrinter.thermalPaperLabel()} ESC/POS saved photo reprint, copy batch $copies"
                printThermalJob(thermalJob, detail, settings.thermalBluetoothEnabled, settings.bluetoothPrinterAddress, settings.bluetoothPrintQuality, observer)
            }
            return
        }
        if (settings.activePrinter.isEpson()) {
            val effectivePaperSize = if ((settings.kioskMode == KioskMode.PHOTOBOOTH || settings.kioskMode == KioskMode.ID_PHOTO) && settings.activePrinter.usesEpson4rPhotoPath()) CanonBjRaster3TestJob.PaperSize.PHOTO_4R else settings.paperSize
            val epsonPlacement = EpsonEscp2TestJob.Placement(
                xOffsetInches = settings.epsonHorizontalOffsetHundredths / 100f,
                yOffsetInches = settings.epsonVerticalOffsetHundredths / 100f,
            )
            val epsonLayoutLabel = if (settings.epsonBorderlessEnabled) "borderless" else "non-borderless"
            val epsonJob = when (settings.activePrinter) {
                ActivePrinter.EPSON_L18050 -> EpsonEscp2TestJob.createMonochromeImageJob(
                    bitmap,
                    photoPrintSpeed = settings.photoPrintSpeed,
                    placement = epsonPlacement,
                    borderless = settings.epsonBorderlessEnabled,
                )
                ActivePrinter.EPSON_L3210 -> EpsonEscp2TestJob.createL3210ImageJob(
                    bitmap,
                    photoPrintSpeed = settings.photoPrintSpeed,
                    placement = epsonPlacement,
                    borderless = settings.epsonBorderlessEnabled,
                )
                ActivePrinter.EPSON_L121 -> EpsonEscp2TestJob.createEscp2BitImageJob(
                    bitmap = bitmap,
                    mode = settings.imageMode,
                    paperSize = effectivePaperSize,
                    mediaType = settings.mediaType,
                    photoPrintSpeed = settings.photoPrintSpeed,
                    colorBrightness = settings.colorBrightness,
                    colorVibrance = settings.colorVibrance,
                    colorContrast = settings.colorContrast,
                    placement = epsonPlacement,
                )
                ActivePrinter.CANON_G1010, ActivePrinter.DELI_ES423, ActivePrinter.ESC_POS_80MM -> ByteArray(0)
            }
            dispatchReprintJob(observer) {
                val detail = "${effectivePaperSize.displayName} $epsonLayoutLabel saved photo reprint, copy batch $copies"
                when (settings.activePrinter) {
                    ActivePrinter.EPSON_L18050 -> printerManager.connectAndPrintEpsonL18050ImageJob(epsonJob, detail, observer)
                    ActivePrinter.EPSON_L3210 -> printerManager.connectAndPrintEpsonL3210ImageJob(epsonJob, detail, observer)
                    ActivePrinter.EPSON_L121 -> printerManager.connectAndPrintEpsonL121ImageJob(epsonJob, detail, observer)
                    ActivePrinter.CANON_G1010, ActivePrinter.DELI_ES423, ActivePrinter.ESC_POS_80MM -> Unit
                }
            }
        } else {
            val imageJob = CanonBjRaster3TestJob.createImageJob(
                bitmap,
                settings.imageMode,
                settings.paperSize,
                settings.mediaType,
                settings.colorBrightness,
                settings.colorVibrance,
                settings.colorContrast,
                settings.photoPrintSpeed,
            )
            val validation = CanonBjRaster3TestJob.validateImageJob(imageJob)
            if (!validation.valid) throw IllegalStateException(validation.detail)
            dispatchReprintJob(observer) {
                printerManager.connectAndPrintImage(imageJob, observer)
            }
        }
    }

    private fun buildPhotoboothCaptureScreen(): View {
        val captured = boothImageUris.size
        if (isLandscapeUi()) return buildPhotoboothLandscapeCaptureScreen(captured)
        val column = screenColumn().apply {
            gravity = Gravity.CENTER
            orientation = LinearLayout.VERTICAL
        }
        val copyPane = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
        }
        copyPane.addView(TextView(this).apply {
            text = if (captured < PHOTOBOOTH_PHOTO_COUNT) {
                "Photo ${captured + 1} of $PHOTOBOOTH_PHOTO_COUNT"
            } else {
                "Your four photos are ready"
            }
            textSize = 26f
            setTextColor(COLOR_TEXT)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setPadding(dp(8), dp(8), dp(8), dp(8))
        })
        copyPane.addView(TextView(this).apply {
            text = "Tap once. PhotoTags will count down and capture all four photos automatically."
            textSize = 15f
            setTextColor(COLOR_MUTED)
            gravity = Gravity.CENTER
            setPadding(dp(20), 0, dp(20), dp(22))
        })

        val thumbnails = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        repeat(PHOTOBOOTH_PHOTO_COUNT) { index ->
            val frame = FrameLayout(this).apply {
                background = roundedDrawable(
                    if (index < boothPreviewBitmaps.size) COLOR_PREVIEW else COLOR_PANEL,
                    8,
                    if (index < boothPreviewBitmaps.size) COLOR_PRINT else COLOR_BORDER,
                )
                if (index < boothPreviewBitmaps.size) {
                    addView(ImageView(this@MainActivity).apply {
                        scaleType = ImageView.ScaleType.CENTER_CROP
                        setImageBitmap(boothPreviewBitmaps[index])
                        contentDescription = "Photobooth photo ${index + 1}"
                    }, FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT,
                        FrameLayout.LayoutParams.MATCH_PARENT,
                    ))
                } else {
                    addView(TextView(this@MainActivity).apply {
                        text = (index + 1).toString()
                        textSize = 24f
                        setTextColor(COLOR_MUTED)
                        typeface = Typeface.DEFAULT_BOLD
                        gravity = Gravity.CENTER
                    }, FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT,
                        FrameLayout.LayoutParams.MATCH_PARENT,
                    ))
                }
            }
            thumbnails.addView(frame, LinearLayout.LayoutParams(0, dp(118), 1f).apply {
                if (index > 0) marginStart = dp(6)
                if (index < PHOTOBOOTH_PHOTO_COUNT - 1) marginEnd = dp(6)
            })
        }
        val actionPane = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
        }
        if (captured < PHOTOBOOTH_PHOTO_COUNT) {
            actionPane.addView(Button(this).apply {
                text = if (captured == 0) "Start 4-Photo Sequence" else "Continue Photo Sequence"
                styleActionButton(this, COLOR_CAMERA)
                textSize = 19f
                setCompoundDrawablesWithIntrinsicBounds(android.R.drawable.ic_menu_camera, 0, 0, 0)
                compoundDrawableTintList = ColorStateList.valueOf(Color.WHITE)
                compoundDrawablePadding = dp(14)
                setOnClickListener { takePhoto() }
            }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(72)))
        }
        if (captured > 0) {
            actionPane.addView(Button(this).apply {
                text = "Restart Photos"
                styleSecondaryButton(this, COLOR_MUTED)
                setOnClickListener {
                    clearBoothPhotos()
                    showStep(PHOTO_STEP)
                }
            }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(52)).apply {
                topMargin = dp(12)
            })
        }
        column.addView(copyPane)
        column.addView(thumbnails, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(118)).apply {
            bottomMargin = dp(22)
        })
        column.addView(actionPane, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        return screenScroll(column)
    }

    private fun buildPhotoboothLandscapeCaptureScreen(captured: Int): View {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(dp(42), dp(18), dp(42), dp(22))
            setBackgroundColor(COLOR_HEADER)
        }
        val stage = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            background = roundedDrawable(COLOR_HEADER_PANEL, 8, COLOR_HEADER_BORDER)
            setPadding(dp(28), dp(22), dp(28), dp(24))
            addView(TextView(this@MainActivity).apply {
                text = "Photobooth"
                textSize = 14f
                setTextColor(COLOR_CAMERA)
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                includeFontPadding = false
                letterSpacing = 0.04f
                gravity = Gravity.CENTER
            })
            addView(TextView(this@MainActivity).apply {
                text = if (captured < PHOTOBOOTH_PHOTO_COUNT) {
                    "Photo ${captured + 1} of $PHOTOBOOTH_PHOTO_COUNT"
                } else {
                    "Ready for your layout"
                }
                textSize = 42f
                setTextColor(Color.WHITE)
                typeface = Typeface.create("sans-serif", Typeface.BOLD)
                gravity = Gravity.CENTER
                includeFontPadding = false
                setPadding(0, dp(12), 0, dp(10))
            })
            addView(TextView(this@MainActivity).apply {
                text = "Tap once and let PhotoTags capture all four moments automatically."
                textSize = 16f
                setTextColor(COLOR_HEADER_TEXT)
                gravity = Gravity.CENTER
                setPadding(dp(10), 0, dp(10), dp(24))
            })
            if (captured < PHOTOBOOTH_PHOTO_COUNT) {
                addView(Button(this@MainActivity).apply {
                    text = if (captured == 0) "Start Session" else "Continue Session"
                    styleActionButton(this, COLOR_CAMERA)
                    textSize = 21f
                    setCompoundDrawablesWithIntrinsicBounds(android.R.drawable.ic_menu_camera, 0, 0, 0)
                    compoundDrawableTintList = ColorStateList.valueOf(Color.WHITE)
                    compoundDrawablePadding = dp(14)
                    setOnClickListener { takePhoto() }
                }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(86)).apply {
                    topMargin = dp(6)
                })
            }
            if (captured > 0) {
                addView(Button(this@MainActivity).apply {
                    text = "Restart Photos"
                    styleSecondaryButton(this, COLOR_HEADER_TEXT)
                    setOnClickListener {
                        clearBoothPhotos()
                        showStep(PHOTO_STEP)
                    }
                }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(54)).apply {
                    topMargin = dp(14)
                })
            }
        }
        val rail = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(18), 0, 0, 0)
        }
        repeat(PHOTOBOOTH_PHOTO_COUNT) { index ->
            rail.addView(FrameLayout(this).apply {
                background = roundedDrawable(
                    if (index < boothPreviewBitmaps.size) COLOR_PREVIEW else COLOR_HEADER_PANEL,
                    8,
                    if (index < boothPreviewBitmaps.size) COLOR_PRINT else COLOR_HEADER_BORDER,
                )
                if (index < boothPreviewBitmaps.size) {
                    addView(ImageView(this@MainActivity).apply {
                        scaleType = ImageView.ScaleType.CENTER_CROP
                        setImageBitmap(boothPreviewBitmaps[index])
                        contentDescription = "Photobooth photo ${index + 1}"
                    }, FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT,
                        FrameLayout.LayoutParams.MATCH_PARENT,
                    ))
                } else {
                    addView(TextView(this@MainActivity).apply {
                        text = "${index + 1}"
                        textSize = 28f
                        setTextColor(if (index == captured) COLOR_CAMERA else COLOR_HEADER_TEXT)
                        typeface = Typeface.DEFAULT_BOLD
                        gravity = Gravity.CENTER
                    }, FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT,
                        FrameLayout.LayoutParams.MATCH_PARENT,
                    ))
                }
            }, LinearLayout.LayoutParams(dp(132), 0, 1f).apply {
                if (index > 0) topMargin = dp(8)
                if (index < PHOTOBOOTH_PHOTO_COUNT - 1) bottomMargin = dp(8)
            })
        }
        root.addView(stage, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f).apply {
            marginEnd = dp(20)
        })
        root.addView(rail, LinearLayout.LayoutParams(dp(160), LinearLayout.LayoutParams.MATCH_PARENT))
        return root
    }

    private fun buildAdminScreen(): View {
        val availableTabs = AdminTab.entries.filter { tab ->
            when (tab) {
                AdminTab.TOOLS -> toolsTabUnlocked
                AdminTab.PAYMENTS,
                AdminTab.DASHBOARD -> licenseState.licensed
                else -> true
            }
        }
        if (adminTab !in availableTabs) adminTab = AdminTab.SESSION

        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val horizontalPadding = if (isLandscapeUi()) dp(40) else dp(20)
            addView(adminGearRow(), LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply {
                setMargins(horizontalPadding, dp(12), horizontalPadding, if (adminTabsExpanded) dp(6) else dp(4))
            })
            if (adminTabsExpanded) {
                addView(adminTabSelector(availableTabs), LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                ).apply {
                    setMargins(horizontalPadding, 0, horizontalPadding, dp(8))
                })
            }
            val content = when (adminTab) {
                AdminTab.SESSION -> buildAdminSessionPanel()
                AdminTab.LICENSE -> buildAdminLicensePanel()
                AdminTab.DASHBOARD -> buildAdminDashboardPanel()
                AdminTab.PAYMENTS -> buildAdminPaymentsPanel()
                AdminTab.BRANDING -> buildAdminBrandingPanel()
                AdminTab.LAYOUT -> buildAdminLayoutPanel()
                AdminTab.RECEIPT_LAYOUT -> buildAdminReceiptLayoutPanel()
                AdminTab.NEWSPAPER_LAYOUT -> buildAdminNewspaperLayoutPanel()
                AdminTab.PRINT -> buildAdminPrintPanel()
                AdminTab.COIN_READER -> buildAdminCoinReaderPanel()
                AdminTab.SECURITY -> buildAdminSecurityPanel()
                AdminTab.TOOLS -> buildAdminToolsPanel()
            }
            addView(ScrollView(this@MainActivity).apply {
                tag = ADMIN_SCROLL_TAG
                isFillViewport = true
                addView(content)
            }, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f,
            ))
        }
    }

    private fun buildAdminSecurityPanel(): View = screenColumn().apply {
        orientation = LinearLayout.VERTICAL
        addView(sectionHint("ADMIN SECURITY"))
        addView(switchRow(
            "Require Admin PIN",
            "Ask for the 6-digit Admin PIN before opening settings",
            requireAdminPin,
        ) { enabled ->
            requireAdminPin = enabled
            if (enabled) ensureAdminSecurityInitialized()
            refreshAdminScreen()
        })
        addView(actionRow(
            "Change Admin PIN",
            if (requireAdminPin) {
                "Set a new 6-digit PIN and generate a fresh recovery code"
            } else {
                "Turn on Require Admin PIN to use PIN protection"
            },
        ) {
            if (requireAdminPin) {
                showChangeAdminPinDialog()
            } else {
                showStatusMessage("Require Admin PIN is off", false)
            }
        })
    }

    private fun buildAdminSessionPanel(): View {
        val column = screenColumn()
        column.addView(sectionHint("CUSTOMER MODE MENU"))
        column.addView(optionDescription("Choose which modes appear after Start. One enabled mode opens directly. Keep at least one mode enabled."))
        KioskModeMenu.modes.forEach { mode ->
            column.addView(switchRow(mode.displayName, "Show ${mode.displayName} in the customer menu", mode in visibleCustomerModes) { enabled ->
                val updated = KioskModeMenu.toggle(visibleCustomerModes, mode, enabled)
                if (updated == null) Toast.makeText(this, "Keep at least one customer mode enabled", Toast.LENGTH_SHORT).show()
                else visibleCustomerModes = updated
                refreshAdminScreen()
            })
        }
        column.addView(sectionHint("CONFIGURE MODE"))
        column.addView(optionDescription("Select a mode to configure its printer and session settings. Camera selection and camera timer are shared. Live Camera remains a separate Admin-selected workflow."))
        KioskMode.entries.forEach { mode ->
            column.addView(selectionRow(mode.displayName, mode.description, kioskMode == mode) {
                selectKioskModeFromAdmin(mode)
            })
        }

        column.addView(sectionHint("SESSION ORIENTATION"))
        column.addView(optionDescription("Controls the kiosk screen layout only. Print output uses the Print tab orientation."))
        column.addView(orientationModeSelector(
            selectedOrientation = sessionOrientation,
            selectedColor = COLOR_ACCENT,
        ) { orientation ->
            if (sessionOrientation != orientation) {
                sessionOrientation = orientation
                refreshAdminScreen()
            }
        })

        column.addView(sectionHint("CAMERA SOURCE"))
        CameraSource.entries.forEach { source ->
            column.addView(selectionRow(source.displayName, source.description, cameraSource == source) {
                cameraSource = source
                refreshAdminScreen()
            })
        }

        column.addView(switchRow(
            "Mirror mode",
            "Mirror the camera preview and captured photos in Photobooth and Receiptbooth",
            boothMirrorMode,
        ) { enabled ->
            boothMirrorMode = enabled
        })

        column.addView(sectionHint("CAMERA TIMER"))
        CAMERA_TIMER_OPTIONS.forEach { seconds ->
            column.addView(selectionRow(
                "$seconds seconds",
                "Automatic camera countdown",
                cameraTimerSeconds == seconds,
            ) {
                cameraTimerSeconds = seconds
                refreshAdminScreen()
            })
        }
        column.addView(sectionHint("RETAKE RETRIES"))
        column.addView(segmentedControl(
            options = SESSION_RETAKE_RETRY_OPTIONS.toList(),
            selected = sessionRetakeRetryLimit,
            label = { retries -> if (retries == 0) "Off" else retries.toString() },
        ) { retries ->
            sessionRetakeRetryLimit = retries.coerceIn(0, MAX_SESSION_RETAKE_RETRIES)
            refreshAdminScreen()
        })
        column.addView(TextView(this).apply {
            text = "Maximum retakes allowed from the Photobooth and Receiptbooth decorate screens."
            textSize = 13f
            setTextColor(COLOR_MUTED)
            setPadding(dp(2), dp(8), dp(2), dp(12))
        })
        column.addView(sectionHint("SIGN / DECORATE PAGE"))
        if (kioskMode == KioskMode.NEWSPAPER) {
            column.addView(optionDescription("Newspaper Booth always includes signature and cute icons before printing."))
        } else column.addView(switchRow(
            "Show sign or decorate page",
            "When off, Photobooth and Receiptbooth skip decoration and continue to printing",
            boothDecorPageEnabled,
        ) { enabled ->
            boothDecorPageEnabled = enabled
            if (!enabled) clearBoothDecorations()
            refreshAdminScreen()
        })
        column.addView(sectionHint("REPRINT ACCESS"))
        column.addView(switchRow(
            "Show reprint button on main page",
            "Display the + saved-photo reprint button on the customer landing screen",
            showMainReprintButton,
        ) { enabled ->
            showMainReprintButton = enabled
            updateAdminButtonVisibility()
            refreshAdminScreen()
        })
        column.addView(sectionHint("ONLINE DOWNLOADS"))
        if (kioskMode == KioskMode.NEWSPAPER) {
            column.addView(optionDescription("Newspaper Booth always offers a download QR after printing. Internet is needed to upload the finished page."))
        } else column.addView(switchRow(
            "Upload download QR",
            "Upload finished photos and show a QR code for phone downloads",
            photoboothDownloadQrEnabled,
        ) { enabled ->
            photoboothDownloadQrEnabled = enabled
            if (!enabled) resetPhotoDownloadState()
            refreshAdminScreen()
        })

        if (kioskMode == KioskMode.PHOTOBOOTH) {
            column.addView(sectionHint("PHOTOBOOTH OPTIONS"))
            column.addView(switchRow(
                "Auto print after preview",
                "Show the finished layout for 5 seconds, then print automatically",
                photoboothAutoPrint,
            ) { enabled ->
                photoboothAutoPrint = enabled
                refreshAdminScreen()
            })
            if (boothDecorPageEnabled) {
                column.addView(switchRow(
                    "Allow signature step",
                    "Let customers write or sign on the final photobooth layout before printing",
                    photoboothSigningEnabled,
                ) { enabled ->
                    photoboothSigningEnabled = enabled
                    if (!enabled) clearBoothDecorations()
                    refreshAdminScreen()
                })
            }
        }

        if (kioskMode == KioskMode.ID_PHOTO) {
            column.addView(sectionHint("ID PHOTO OPTIONS"))
            column.addView(switchRow(
                "Show Select Photo",
                "Allow customers to choose an existing device photo",
                idPhotoShowGallerySelect,
            ) { enabled ->
                idPhotoShowGallerySelect = enabled
                refreshAdminScreen()
            })
        }

        column.addView(sectionHint("POLICIES"))
        column.addView(actionRow(
            "View Privacy Policy",
            "Read the current PhotoTags privacy policy",
        ) {
            showPolicyDialog("PhotoTags Privacy Policy", PRIVACY_POLICY_TEXT)
        })
        column.addView(actionRow(
            "View Use Policy",
            "Read the current PhotoTags use policy",
        ) {
            showPolicyDialog("PhotoTags Use Policy", USE_POLICY_TEXT)
        })
        return column
    }

    private fun selectKioskModeFromAdmin(mode: KioskMode) {
        switchConfiguredMode(mode)
        if (mode == KioskMode.LIVE_CAMERA && !isCanonEosCameraSource()) {
            cameraSource = CameraSource.CANON_EOS_450D
        }
        applyPrinterDefaults()
        if (mode in QUICK_SETUP_MODES) saveQuickSetupSettings()
        refreshAdminScreen()
        if (mode in QUICK_SETUP_MODES) {
            stepContainer.post { showQuickSetupWizard(mode) }
        }
    }

    private data class QuickSetupTemplateSections(
        var templatesExpanded: Boolean = false,
        var visibleTemplatesExpanded: Boolean = false,
        var iconGroupsExpanded: Boolean = false,
    )

    private fun saveQuickSetupSettings() {
        saveBusinessPaymentSettings()
        // Update the Admin snapshot too, so Cancel cannot restore pre-autosave values.
        saveAdminSettingsInPlace(showFeedback = false, refreshScreen = false)
    }

    private fun showQuickSetupWizard(mode: KioskMode) {
        if (!isAdmin) return
        val dialog = AlertDialog.Builder(this).create()
        var wizardStep = 0
        var renderedStep = -1
        val templateSections = QuickSetupTemplateSections()
        lateinit var stepDots: LinearLayout
        lateinit var titleText: TextView
        lateinit var subtitleText: TextView
        lateinit var contentHost: FrameLayout
        lateinit var previousButton: TextView
        lateinit var nextButton: TextView

        fun renderStep() {
            val scrollY = if (renderedStep == wizardStep) {
                (contentHost.getChildAt(0) as? ScrollView)?.scrollY ?: 0
            } else 0
            stepDots.removeAllViews()
            repeat(QUICK_SETUP_STEP_COUNT) { index ->
                stepDots.addView(View(this).apply {
                    background = roundedDrawable(
                        if (index <= wizardStep) COLOR_ACCENT else COLOR_HEADER_BORDER,
                        999,
                    )
                }, LinearLayout.LayoutParams(if (index == wizardStep) dp(26) else dp(9), dp(9)).apply {
                    if (index > 0) marginStart = dp(7)
                })
            }

            val title = when (wizardStep) {
                0 -> "Camera"
                1 -> "Printer"
                2 -> "Template and Retry"
                else -> if (mode == KioskMode.NEWSPAPER) "Payment and Session" else "Payment"
            }
            titleText.text = "$title Setup"
            subtitleText.text = when (wizardStep) {
                0 -> "Camera and timer · Saves automatically"
                1 -> "Printer · Saves automatically"
                2 -> "Template and retries · Saves automatically"
                else -> if (mode == KioskMode.NEWSPAPER) "Payment, menu and downloads · Saves automatically" else "Payment · Saves automatically"
            }

            contentHost.removeAllViews()
            contentHost.addView(when (wizardStep) {
                0 -> quickSetupCameraStep { saveQuickSetupSettings(); renderStep() }
                1 -> if (mode == KioskMode.NEWSPAPER) {
                    quickSetupNewspaperPrinterStep { saveQuickSetupSettings(); renderStep() }
                } else quickSetupPrinterStep { saveQuickSetupSettings(); renderStep() }
                2 -> quickSetupTemplateRetryStep(mode, templateSections) { saveQuickSetupSettings(); renderStep() }
                else -> if (mode == KioskMode.NEWSPAPER) {
                    quickSetupNewspaperSessionStep { saveQuickSetupSettings(); renderStep() }
                } else quickSetupPaymentStep { saveQuickSetupSettings(); renderStep() }
            })
            renderedStep = wizardStep
            (contentHost.getChildAt(0) as? ScrollView)?.let { scroll ->
                scroll.post { scroll.scrollTo(0, scrollY) }
            }

            previousButton.alpha = if (wizardStep == 0) 0.42f else 1f
            previousButton.isEnabled = wizardStep > 0
            nextButton.text = if (wizardStep == QUICK_SETUP_STEP_COUNT - 1) "Done" else "Next"
        }

        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(22), dp(20), dp(22), dp(18))
            background = roundedDrawable(COLOR_SURFACE, 14, COLOR_HEADER_BORDER)
            addView(LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                addView(LinearLayout(this@MainActivity).apply {
                    orientation = LinearLayout.VERTICAL
                    addView(TextView(this@MainActivity).apply {
                        text = "${mode.displayName} Quick Setup"
                        textSize = 20f
                        setTextColor(COLOR_TEXT)
                        typeface = Typeface.create("sans-serif", Typeface.BOLD)
                        includeFontPadding = false
                    })
                }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                addView(TextView(this@MainActivity).apply {
                    text = "Exit"
                    textSize = 13f
                    setTextColor(COLOR_MUTED)
                    typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                    gravity = Gravity.CENTER
                    includeFontPadding = false
                    setOnClickListener {
                        dialog.dismiss()
                    }
                }, LinearLayout.LayoutParams(dp(58), dp(42)))
            })
            stepDots = LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
                setPadding(0, dp(16), 0, dp(14))
            }
            addView(stepDots, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ))
            titleText = TextView(this@MainActivity).apply {
                textSize = 17f
                setTextColor(COLOR_TEXT)
                typeface = Typeface.create("sans-serif", Typeface.BOLD)
                gravity = Gravity.CENTER
                includeFontPadding = false
            }
            addView(titleText)
            subtitleText = TextView(this@MainActivity).apply {
                textSize = 12f
                setTextColor(COLOR_MUTED)
                gravity = Gravity.CENTER
                includeFontPadding = false
                setPadding(dp(6), dp(5), dp(6), dp(12))
            }
            addView(subtitleText)
            contentHost = FrameLayout(this@MainActivity)
            addView(contentHost, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f,
            ))
            addView(LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                previousButton = quickSetupNavButton("Previous", false) {
                    if (wizardStep > 0) {
                        wizardStep -= 1
                        renderStep()
                    }
                }
                nextButton = quickSetupNavButton("Next", true) {
                    if (wizardStep < QUICK_SETUP_STEP_COUNT - 1) {
                        wizardStep += 1
                        renderStep()
                    } else {
                        saveQuickSetupSettings()
                        dialog.dismiss()
                        showStatusMessage("${mode.displayName} quick setup saved", false)
                    }
                }
                addView(previousButton, LinearLayout.LayoutParams(0, dp(48), 1f).apply {
                    marginEnd = dp(7)
                })
                addView(nextButton, LinearLayout.LayoutParams(0, dp(48), 1f).apply {
                    marginStart = dp(7)
                })
            }, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply {
                topMargin = dp(16)
            })
        }

        dialog.setView(panel)
        dialog.setOnDismissListener {
            if (isAdmin && !isFinishing && !isDestroyed) refreshAdminScreen()
        }
        dialog.setOnShowListener {
            dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            dialog.window?.setDimAmount(0.62f)
            dialog.window?.setLayout(
                (resources.displayMetrics.widthPixels - dp(34)).coerceAtMost(dp(560)),
                (resources.displayMetrics.heightPixels - dp(70)).coerceAtMost(dp(720)),
            )
            renderStep()
        }
        dialog.show()
    }

    private fun quickSetupCameraStep(onChanged: () -> Unit): View = screenScroll(quickSetupScrollColumn().apply {
        addView(quickSetupSectionLabel("Camera source"))
        CameraSource.entries.forEach { source ->
            addView(quickSetupChoiceRow(
                title = source.displayName,
                selected = cameraSource == source,
            ) {
                cameraSource = source
                onChanged()
            })
        }
        addView(quickSetupSectionLabel("Camera timer"))
        addView(quickSetupSegmentRow(
            options = CAMERA_TIMER_OPTIONS.toList(),
            selected = cameraTimerSeconds,
            label = { "$it sec" },
        ) { seconds ->
            cameraTimerSeconds = seconds
            onChanged()
        })
    })

    private fun quickSetupPrinterStep(onChanged: () -> Unit): View = screenScroll(quickSetupScrollColumn().apply {
        addView(quickSetupSectionLabel("Printer"))
        ActivePrinter.entries.forEach { printer ->
            addView(quickSetupChoiceRow(
                title = printer.displayName,
                selected = activePrinter == printer,
            ) {
                activePrinter = printer
                applyPrinterDefaults()
                onChanged()
            })
        }
        if (activePrinter.isThermal()) addView(buildThermalConnectionPanel(onChanged))
    })

    private fun quickSetupNewspaperPrinterStep(onChanged: () -> Unit): View = screenScroll(quickSetupScrollColumn().apply {
        addView(quickSetupSectionLabel("A4 printer"))
        addView(quickSetupInfoCard("A4 bond paper", "Portrait · Plain paper · With margins. Load A4 bond paper in the selected printer."))
        ActivePrinter.entries.filterNot { it.isThermal() }.forEach { printer ->
            addView(quickSetupChoiceRow(printer.displayName, printer.description, activePrinter == printer) {
                activePrinter = printer
                applyPrinterDefaults()
                updatePrinterStatus("Printer: ${printer.displayName}", STATUS_WAITING)
                onChanged()
            })
        }
        addView(quickSetupSectionLabel("Photo color"))
        CanonBjRaster3TestJob.ImageMode.entries.forEach { mode ->
            addView(quickSetupChoiceRow(mode.displayName, selected = imageMode == mode) {
                imageMode = mode
                onChanged()
            })
        }
        addView(optionDescription("Printer and color settings are saved for Newspaper Booth. An A4 test print is available in Admin > Print."))
    })

    private fun quickSetupNewspaperSessionStep(onChanged: () -> Unit): View = screenScroll(quickSetupScrollColumn().apply {
        addView(quickSetupSectionLabel("Payment"))
        addView(paymentPriceInputRow(
            title = "Newspaper Booth A4 print",
            subtitle = "One A4 page with 1 to 4 shots; one voucher print credit",
            valueCentavos = newspaperPrintPriceCentavos,
        ) { value ->
            newspaperPrintPriceCentavos = value
            saveBusinessPaymentSettings()
        })
        addView(switchRow("Accept coin reader payments", "Use the shared coin payment setting", coinReaderPaymentEnabled) { enabled ->
            coinReaderPaymentEnabled = enabled
            if (!enabled) receiptboothPrintCopies = 1
            onChanged()
        })
        addView(switchRow("Accept voucher codes", "Use the shared voucher payment setting", voucherPaymentEnabled) { enabled ->
            voucherPaymentEnabled = enabled
            onChanged()
        })
        addView(quickSetupInfoCard("QR Ph payments", "${if (qrLocalEnabled) "Enabled" else "Disabled"} on this device. Business pairing and QR Ph setup are managed in Admin > Payments. Payment methods are shared across booth modes; this A4 price is separate."))
        addView(quickSetupSectionLabel("Customer menu"))
        addView(switchRow(
            "Show Newspaper Booth after Start",
            "Let customers choose Newspaper Booth in the mode menu",
            KioskMode.NEWSPAPER in visibleCustomerModes,
        ) { enabled ->
            val updated = KioskModeMenu.toggle(visibleCustomerModes, KioskMode.NEWSPAPER, enabled)
            if (updated == null) Toast.makeText(this@MainActivity, "Keep at least one customer mode enabled", Toast.LENGTH_SHORT).show()
            else visibleCustomerModes = updated
            onChanged()
        })
        addView(quickSetupInfoCard("Session flow", "Choose a template and frames → Payment when enabled → Take photos → Signature and cute icons → A4 print → Download QR."))
        addView(quickSetupInfoCard("Downloads", "The download QR is always offered after printing. Internet is needed to upload the finished newspaper. A local copy is saved in Pictures/PhotoTags."))
        addView(quickSetupInfoCard("Free sessions", "Set the A4 price to zero or turn off payment methods for free sessions. With payments enabled, customers pay once per A4 page, regardless of shot count."))
    })

    private fun quickSetupTemplateRetryStep(
        mode: KioskMode,
        sections: QuickSetupTemplateSections,
        onChanged: () -> Unit,
    ): View = screenScroll(quickSetupScrollColumn().apply {
        addView(quickSetupSectionLabel("Admin template"))
        when (mode) {
            KioskMode.NEWSPAPER -> {
                addView(quickSetupInfoCard("Default newspaper template", "Choose the design selected at the start of a new session. Customers can choose another design before capture."))
                addView(newspaperTemplateChoices(newspaperDefaultTemplate) { template ->
                    newspaperDefaultTemplate = template
                    onChanged()
                })
                addView(quickSetupInfoCard(newspaperDefaultTemplate.displayName, newspaperDefaultTemplate.description))
            }
            KioskMode.PHOTOBOOTH -> addView(switchRow(
                "Lock admin template",
                "Use admin template",
                photoboothLockAdminTemplate,
            ) { enabled ->
                photoboothLockAdminTemplate = enabled
                if (enabled) boothTemplate = PhotoLayoutComposer.BoothTemplate.CUSTOM
                onChanged()
            })
            KioskMode.RECEIPTBOOTH -> addView(switchRow(
                "Lock admin receipt template",
                "Use admin receipt layout",
                receiptboothLockAdminTemplate,
            ) { enabled ->
                receiptboothLockAdminTemplate = enabled
                onChanged()
            })
            else -> addView(quickSetupInfoCard(
                "ID Photo",
                "No template lock needed.",
            ))
        }
        addView(quickSetupSectionLabel("Retake retries"))
        addView(quickSetupSegmentRow(
            options = SESSION_RETAKE_RETRY_OPTIONS.toList(),
            selected = sessionRetakeRetryLimit,
            label = { retries -> if (retries == 0) "Off" else retries.toString() },
        ) { retries ->
            sessionRetakeRetryLimit = retries.coerceIn(0, MAX_SESSION_RETAKE_RETRIES)
            onChanged()
        })
        if (mode == KioskMode.PHOTOBOOTH) {
            addView(collapsibleAdminSectionHeader("PHOTOBOOTH TEMPLATE", sections.templatesExpanded) {
                sections.templatesExpanded = !sections.templatesExpanded
                onChanged()
            })
            if (sections.templatesExpanded) {
                if (photoboothLockAdminTemplate) {
                    addView(optionDescription("Admin template lock is on. Turn it off above to use a built-in Photobooth template."))
                }
                PhotoLayoutComposer.BoothTemplate.entries.forEach { template ->
                    addView(quickSetupChoiceRow(template.displayName, template.description, boothTemplate == template) {
                        boothTemplate = template
                        onChanged()
                    })
                }
            }
            addView(collapsibleAdminSectionHeader("VISIBLE IN PHOTOBOOTH MODE", sections.visibleTemplatesExpanded) {
                sections.visibleTemplatesExpanded = !sections.visibleTemplatesExpanded
                onChanged()
            })
            if (sections.visibleTemplatesExpanded) {
                addView(optionDescription("Choose which templates customers can pick during a photobooth session."))
                PhotoLayoutComposer.BoothTemplate.entries.forEach { template ->
                    addView(checkboxRow(template.displayName, template.description, template in visibleBoothTemplates) { checked ->
                        updateVisibleBoothTemplate(template, checked)
                        onChanged()
                    })
                }
            }
        }
        if (mode == KioskMode.PHOTOBOOTH || mode == KioskMode.RECEIPTBOOTH || mode == KioskMode.NEWSPAPER) {
            addView(collapsibleAdminSectionHeader("VISIBLE CUTE ICON GROUPS", sections.iconGroupsExpanded) {
                sections.iconGroupsExpanded = !sections.iconGroupsExpanded
                onChanged()
            })
            if (sections.iconGroupsExpanded) {
                addView(optionDescription(if (mode == KioskMode.NEWSPAPER)
                    "Choose which Cute Icons groups customers can use. These groups are shared with Photobooth and Receiptbooth."
                else "Choose which Cute Icons groups customers can use. These groups are shared by Photobooth and Receiptbooth."))
                PhotoboothStickerGroup.entries.forEach { group ->
                    addView(checkboxRow(group.displayName, group.description, group in visiblePhotoboothStickerGroups) { checked ->
                        updateVisiblePhotoboothStickerGroup(group, checked)
                        onChanged()
                    })
                }
            }
        }
    })

    private fun quickSetupPaymentStep(onChanged: () -> Unit): View = screenScroll(quickSetupScrollColumn().apply {
        addView(quickSetupSectionLabel("Payment"))
        addView(switchRow(
            "Accept coin reader payments",
            "Require payment before start",
            coinReaderPaymentEnabled,
        ) { enabled ->
            coinReaderPaymentEnabled = enabled
            if (!enabled) receiptboothPrintCopies = 1
            saveBusinessPaymentSettings()
            onChanged()
        })
        addView(switchRow(
            "Accept voucher codes",
            "Let customers scan or type a prepaid voucher instead of coins",
            voucherPaymentEnabled,
        ) { enabled ->
            voucherPaymentEnabled = enabled
            saveBusinessPaymentSettings()
            onChanged()
        })
        addView(switchRow(
            "Show voucher amount label",
            "Display the payment amount and print count on the voucher code screen",
            voucherPaymentAmountLabelVisible,
        ) { enabled ->
            voucherPaymentAmountLabelVisible = enabled
            saveBusinessPaymentSettings()
            onChanged()
        })
        addView(quickSetupInfoCard(
            "Status",
            when {
                coinReaderPaymentEnabled && voucherPaymentEnabled -> "Coins and vouchers enabled"
                coinReaderPaymentEnabled -> "Coin payments enabled"
                voucherPaymentEnabled -> "Voucher payments enabled"
                else -> "Payment off"
            },
        ))
    })

    private fun quickSetupScrollColumn(): LinearLayout =
        LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(2), 0, dp(2), 0)
        }

    private fun quickSetupSectionLabel(value: String): TextView =
        TextView(this).apply {
            text = value.uppercase(Locale.US)
            textSize = 11f
            setTextColor(COLOR_ACCENT)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            includeFontPadding = false
            setPadding(dp(2), dp(10), 0, dp(8))
        }

    private fun quickSetupChoiceRow(title: String, subtitle: String? = null, selected: Boolean, onClick: () -> Unit): View =
        LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(11), dp(12), dp(11))
            background = interactiveSurfaceBackground(
                fillColor = if (selected) COLOR_SELECTED_SURFACE else COLOR_PANEL,
                strokeColor = if (selected) COLOR_ACCENT else COLOR_HEADER_BORDER,
            )
            addView(LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.VERTICAL
                addView(TextView(this@MainActivity).apply {
                    text = title
                    textSize = 14f
                    setTextColor(COLOR_TEXT)
                    typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                    includeFontPadding = false
                })
                if (!subtitle.isNullOrBlank()) {
                    addView(TextView(this@MainActivity).apply {
                        text = subtitle
                        textSize = 12f
                        setTextColor(COLOR_MUTED)
                        includeFontPadding = false
                        setPadding(0, dp(4), 0, 0)
                    })
                }
            }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            addView(TextView(this@MainActivity).apply {
                text = if (selected) "ON" else ""
                textSize = 18f
                setTextColor(COLOR_ACCENT)
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
            }, LinearLayout.LayoutParams(dp(34), dp(34)))
            setOnClickListener { onClick() }
        }.also { view ->
            view.layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply {
                bottomMargin = dp(8)
            }
        }

    private fun <T> quickSetupSegmentRow(
        options: List<T>,
        selected: T,
        label: (T) -> String,
        onSelected: (T) -> Unit,
    ): View = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        setPadding(dp(4), dp(4), dp(4), dp(4))
        background = roundedDrawable(COLOR_PANEL, 8, COLOR_HEADER_BORDER)
        options.forEachIndexed { index, option ->
            val isSelected = option == selected
            addView(TextView(this@MainActivity).apply {
                text = label(option)
                textSize = 13f
                setTextColor(if (isSelected) Color.WHITE else COLOR_TEXT)
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                gravity = Gravity.CENTER
                includeFontPadding = false
                background = premiumButtonBackground(
                    fillColor = if (isSelected) COLOR_ACCENT else COLOR_SURFACE,
                    strokeColor = if (isSelected) COLOR_ACCENT else COLOR_HEADER_BORDER,
                    rippleColor = if (isSelected) COLOR_RIPPLE_LIGHT else COLOR_RIPPLE_DARK,
                )
                setOnClickListener { onSelected(option) }
            }, LinearLayout.LayoutParams(0, dp(46), 1f).apply {
                if (index > 0) marginStart = dp(4)
            })
        }
    }.also { view ->
        view.layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT,
        ).apply {
            bottomMargin = dp(8)
        }
    }

    private fun quickSetupInfoCard(title: String, body: String): View =
        LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(12))
            background = roundedDrawable(COLOR_PANEL, 8, COLOR_HEADER_BORDER)
            addView(TextView(this@MainActivity).apply {
                text = title
                textSize = 14f
                setTextColor(COLOR_TEXT)
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                includeFontPadding = false
            })
            addView(TextView(this@MainActivity).apply {
                text = body
                textSize = 12f
                setTextColor(COLOR_MUTED)
                includeFontPadding = false
                setPadding(0, dp(5), 0, 0)
            })
        }.also { view ->
            view.layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply {
                bottomMargin = dp(8)
            }
        }

    private fun quickSetupNavButton(label: String, primary: Boolean, onClick: () -> Unit): TextView =
        TextView(this).apply {
            text = label
            textSize = 14f
            setTextColor(if (primary) Color.WHITE else COLOR_ACCENT)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            gravity = Gravity.CENTER
            includeFontPadding = false
            background = premiumButtonBackground(
                fillColor = if (primary) COLOR_ACCENT else COLOR_SURFACE,
                strokeColor = COLOR_ACCENT,
                rippleColor = if (primary) COLOR_RIPPLE_LIGHT else COLOR_RIPPLE_DARK,
            )
            isClickable = true
            isFocusable = true
            setOnClickListener { onClick() }
        }

    private fun buildAdminLicensePanel(): View {
        val column = screenColumn()
        column.addView(sectionHint("LICENSE"))
        column.addView(licenseSettingsPanel())
        return column
    }

    private fun buildAdminDashboardPanel(): View {
        if (!licenseState.licensed) return licenseOnlyAdminPanel("Dashboard")
        val summary = transactionDatabase.summarySince(startOfTodayMillis())
        val recent = transactionDatabase.recent(20)
        val pendingSyncCount = transactionDatabase.pendingSyncCount()
        return screenColumn().apply {
            addView(sectionHint("TODAY"))
            addView(transactionMetricRow(
                "Sales",
                formatPhpCentavos(summary.paidTotalCentavos),
                "Completed paid sessions today",
                COLOR_PRINT,
            ))
            addView(transactionMetricRow(
                "Transactions",
                summary.completedCount.toString(),
                "${summary.coinCount} coin / ${summary.voucherCount} voucher",
                COLOR_ACCENT,
            ))
            addView(transactionMetricRow(
                "Receipt prints",
                summary.receiptPrints.toString(),
                "Receiptbooth prints covered by completed payments",
                COLOR_CAMERA,
            ))
            addView(transactionMetricRow(
                "Failed vouchers",
                summary.failedVoucherCount.toString(),
                "Invalid, expired, or insufficient voucher attempts",
                if (summary.failedVoucherCount > 0) STATUS_ERROR else COLOR_MUTED,
            ))
            addView(transactionMetricRow("Reprint batches", summary.reprintBatches.toString(), "Saved-photo reprint attempts today", COLOR_CAMERA))
            addView(transactionMetricRow("Reprint copies sent", summary.reprintCopies.toString(), "Complete data sent; physical output is not confirmed", COLOR_PRINT))
            addView(transactionMetricRow("Reprints needing review", summary.reprintAttention.toString(), "Failed, partial or unknown send outcomes", STATUS_WAITING))
            addView(sectionHint("PORTAL SYNC"))
            addView(transactionMetricRow(
                "Pending upload",
                pendingSyncCount.toString(),
                transactionSyncStatusText(),
                if (pendingSyncCount > 0) STATUS_WAITING else COLOR_PRINT,
            ))
            addView(Button(this@MainActivity).apply {
                text = if (transactionSyncBusy) "Syncing..." else "Sync Now"
                styleActionButton(this, COLOR_ACCENT)
                isEnabled = !transactionSyncBusy
                alpha = if (isEnabled) 1f else 0.55f
                setOnClickListener { syncPendingTransactions(force = true) }
            }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(52)).apply {
                bottomMargin = dp(10)
            })
            addView(sectionHint("RECENT TRANSACTIONS"))
            if (recent.isEmpty()) {
                addView(optionDescription("No local transactions recorded yet."))
            } else {
                recent.forEach { record -> addView(transactionRecordRow(record)) }
            }
        }
    }

    private fun licenseOnlyAdminPanel(featureName: String): View =
        screenColumn().apply {
            addView(sectionHint(featureName.uppercase(Locale.US)))
            addView(optionDescription("A licensed PhotoTags app is required to access $featureName."))
        }

    private fun transactionMetricRow(title: String, value: String, subtitle: String, color: Int): View =
        LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(14))
            background = roundedDrawable(COLOR_SURFACE, 8, COLOR_BORDER)
            addView(LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.VERTICAL
                addView(TextView(this@MainActivity).apply {
                    text = title
                    textSize = 15f
                    setTextColor(COLOR_MUTED)
                    includeFontPadding = false
                })
                addView(TextView(this@MainActivity).apply {
                    text = subtitle
                    textSize = 12f
                    setTextColor(COLOR_MUTED)
                    includeFontPadding = false
                    setPadding(0, dp(5), 0, 0)
                })
            }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            addView(TextView(this@MainActivity).apply {
                text = value
                textSize = 24f
                setTextColor(color)
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.END
                includeFontPadding = false
            })
        }.also { view ->
            view.layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply { bottomMargin = dp(8) }
        }

    private fun transactionRecordRow(record: TransactionRecord): View =
        LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(12), dp(16), dp(12))
            background = roundedDrawable(COLOR_SURFACE, 8, COLOR_BORDER)
            addView(LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                addView(TextView(this@MainActivity).apply {
                    text = "${record.mode} - ${record.paymentMethod.uppercase(Locale.US)}"
                    textSize = 15f
                    setTextColor(COLOR_TEXT)
                    typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                    includeFontPadding = false
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                addView(TextView(this@MainActivity).apply {
                    text = if (record.status == TRANSACTION_STATUS_COMPLETED) {
                        formatPhpCentavos(record.amountCentavos)
                    } else {
                        record.status.uppercase(Locale.US)
                    }
                    textSize = 15f
                    setTextColor(if (record.status == TRANSACTION_STATUS_COMPLETED) COLOR_PRINT else STATUS_ERROR)
                    typeface = Typeface.DEFAULT_BOLD
                    includeFontPadding = false
                })
            })
            addView(TextView(this@MainActivity).apply {
                text = buildString {
                    append(formatTransactionTime(record.timestampMillis))
                    if (!record.voucherCode.isNullOrBlank()) append(" - ${record.voucherCode}")
                    if (record.copiesRequested != null) append(" - ${record.printsUsed}/${record.copiesRequested} copies sent - ${record.printStatus}")
                    else if (record.printsUsed > 0) append(" - ${record.printsUsed} print${if (record.printsUsed == 1) "" else "s"}")
                    append(" - ${record.syncStatus}")
                    if (record.mode == "Reprint" && record.businessId.isNullOrBlank()) append(" - Local only: recorded without business pairing")
                    if (record.note.isNotBlank()) append(" - ${record.note}")
                }
                textSize = 12f
                setTextColor(COLOR_MUTED)
                includeFontPadding = false
                setPadding(0, dp(7), 0, 0)
            })
        }.also { view ->
            view.layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply { bottomMargin = dp(8) }
        }

    private fun buildAdminBrandingPanel(): View {
        val column = screenColumn()
        column.addView(sectionHint("LANDING PAGE BRANDING"))
        column.addView(textInputRow(
            "Business name",
            "Shown as the main landing page name",
            landingBusinessName,
        ) { value ->
            landingBusinessName = value.trim()
        })
        column.addView(textInputRow(
            "Tagline",
            "Shown below the business name on the landing page",
            landingTagline,
        ) { value ->
            landingTagline = value.trim()
        })
        column.addView(sectionHint("RECEIPT BOOTH TEMPLATES"))
        column.addView(switchRow(
            "Use business name on receipt templates",
            "Replace PhotoTags labels and credits with the Business name above, keeping each template's text style. A blank name keeps the original wording.",
            receiptboothUseBrandingName,
        ) { enabled -> receiptboothUseBrandingName = enabled })
        column.addView(sectionHint("NEWSPAPER BOOTH TEMPLATES"))
        column.addView(switchRow(
            "Use business name on newspaper templates",
            "Replace PhotoTags mastheads, labels and credits with the Business name above, keeping the newspaper text style. A blank name keeps the original wording.",
            newspaperUseBrandingName,
        ) { enabled -> newspaperUseBrandingName = enabled })
        column.addView(sectionHint("LANDING TEXT COLORS"))
        column.addView(landingTextColorSelector(
            title = "Business name color",
            selectedColor = landingBusinessNameColor,
        ) { color ->
            landingBusinessNameColor = color
            refreshAdminScreen()
        })
        column.addView(landingTextColorSelector(
            title = "Tagline color",
            selectedColor = landingTaglineColor,
        ) { color ->
            landingTaglineColor = color
            refreshAdminScreen()
        })
        column.addView(sectionHint("LANDING BACKGROUND"))
        column.addView(brandingImageRow(
            title = "Background image",
            subtitle = landingBackgroundUri?.let { displayName(Uri.parse(it)) } ?: "Use the default dark landing background",
            hasImage = landingBackgroundUri != null,
            onSet = {
                landingBackgroundLauncher.launch(arrayOf("image/*"))
            },
            onRemove = {
                landingBackgroundUri = null
                refreshAdminScreen()
            },
        ))
        column.addView(percentAdjustmentControl(
            label = "Dark overlay",
            value = landingBackgroundOverlayPercent,
            min = MIN_LANDING_BACKGROUND_OVERLAY_PERCENT,
            max = MAX_LANDING_BACKGROUND_OVERLAY_PERCENT,
        ) { value ->
            landingBackgroundOverlayPercent = value.coerceIn(
                MIN_LANDING_BACKGROUND_OVERLAY_PERCENT,
                MAX_LANDING_BACKGROUND_OVERLAY_PERCENT,
            )
        })
        column.addView(sectionHint("LANDING LOGO"))
        column.addView(brandingImageRow(
            title = "Logo",
            subtitle = landingLogoUri?.let { displayName(Uri.parse(it)) } ?: "Use the default animated Taggy logo",
            hasImage = landingLogoUri != null,
            onSet = {
                landingLogoLauncher.launch(arrayOf("image/*"))
            },
            onRemove = {
                landingLogoUri = null
                refreshAdminScreen()
            },
        ))
        return column
    }

    private fun buildAdminPaymentsPanel(): View {
        if (!licenseState.licensed) return licenseOnlyAdminPanel("Payments")
        val column = screenColumn()
        column.addView(sectionHint("BUSINESS ACCOUNT"))
        column.addView(businessPairingPanel())
        column.addView(buildQrPaymentAdminSection())
        column.addView(sectionHint("PAYMENT PRICES"))
        column.addView(paymentPriceInputRow(
            title = "Photobooth print",
            subtitle = "Price charged before photobooth printing",
            valueCentavos = photoboothPrintPriceCentavos,
        ) { value ->
            photoboothPrintPriceCentavos = value
            saveBusinessPaymentSettings()
        })
        column.addView(paymentPriceInputRow(
            title = "ID photo print",
            subtitle = "Price charged before ID photo printing",
            valueCentavos = idPhotoPrintPriceCentavos,
        ) { value ->
            idPhotoPrintPriceCentavos = value
            saveBusinessPaymentSettings()
        })
        column.addView(paymentPriceInputRow(
            title = "Saved photo reprint",
            subtitle = "Price charged before reprinting a saved photo",
            valueCentavos = reprintPriceCentavos,
        ) { value ->
            reprintPriceCentavos = value
            saveBusinessPaymentSettings()
        })
        column.addView(sectionHint("RECEIPTBOOTH PRINT PRICE"))
        column.addView(paymentPriceInputRow(
            title = "Receiptbooth price per print",
            subtitle = "Each physical receipt print is charged at this price",
            valueCentavos = receiptboothPricePerPrintCentavos,
        ) { value ->
            receiptboothPricePerPrintCentavos = value
            saveBusinessPaymentSettings()
        })
        column.addView(paymentPriceInputRow(
            title = "Newspaper Booth A4 print",
            subtitle = "One A4 newspaper print, with 1 to 4 shots, charged before capture",
            valueCentavos = newspaperPrintPriceCentavos,
        ) { value ->
            newspaperPrintPriceCentavos = value
            saveBusinessPaymentSettings()
        })
        column.addView(sectionHint("PAYMENT BEHAVIOR"))
        column.addView(switchRow(
            "Accept coin reader payments",
            "Require PhotoTags-Coin payment before starting Photobooth, ID Photo, Receiptbooth, or Newspaper Booth sessions",
            coinReaderPaymentEnabled,
        ) { enabled ->
            coinReaderPaymentEnabled = enabled
            if (!enabled) receiptboothPrintCopies = 1
            saveBusinessPaymentSettings()
            refreshAdminScreen()
        })
        column.addView(switchRow(
            "Accept voucher codes",
            "Let customers scan or type a prepaid voucher instead of coins",
            voucherPaymentEnabled,
        ) { enabled ->
            voucherPaymentEnabled = enabled
            saveBusinessPaymentSettings()
            refreshAdminScreen()
        })
        column.addView(switchRow(
            "Show voucher amount label",
            "Display the payment amount and print count on the voucher code screen",
            voucherPaymentAmountLabelVisible,
        ) { enabled ->
            voucherPaymentAmountLabelVisible = enabled
            saveBusinessPaymentSettings()
        })
        column.addView(sectionHint("VOUCHERS"))
        column.addView(Button(this).apply {
            text = "Create Voucher Batch"
            styleActionButton(this, COLOR_ACCENT)
            setOnClickListener { showCreateVoucherBatchDialog() }
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(52)).apply {
            bottomMargin = dp(10)
        })
        if (voucherCodes.isEmpty()) {
            column.addView(optionDescription("No active vouchers"))
        } else {
            voucherCodes.sortedBy { it.code }.forEach { voucher ->
                column.addView(voucherAdminRow(voucher))
            }
        }
        column.addView(switchRow(
            "Allow free printing when not paired",
            "Keeps early-access devices usable until payment gating is fully enabled",
            allowFreePrintingWhenUnpaired,
        ) { enabled ->
            allowFreePrintingWhenUnpaired = enabled
            saveBusinessPaymentSettings()
        })
        return column
    }

    private fun buildAdminLayoutPanel(): View {
        val column = screenColumn()
        column.addView(collapsibleAdminSectionHeader(
            title = "PHOTOBOOTH TEMPLATE",
            expanded = adminLayoutPhotoboothTemplatesExpanded,
        ) {
            adminLayoutPhotoboothTemplatesExpanded = !adminLayoutPhotoboothTemplatesExpanded
            refreshAdminScreen()
        })
        if (adminLayoutPhotoboothTemplatesExpanded) {
            PhotoLayoutComposer.BoothTemplate.entries.forEach { template ->
                column.addView(selectionRow(template.displayName, template.description, boothTemplate == template) {
                    boothTemplate = template
                    refreshAdminScreen()
                })
            }
        }
        column.addView(collapsibleAdminSectionHeader(
            title = "VISIBLE IN PHOTOBOOTH MODE",
            expanded = adminLayoutVisibleTemplatesExpanded,
        ) {
            adminLayoutVisibleTemplatesExpanded = !adminLayoutVisibleTemplatesExpanded
            refreshAdminScreen()
        })
        if (adminLayoutVisibleTemplatesExpanded) {
            column.addView(optionDescription("Choose which templates customers can pick during a photobooth session."))
            PhotoLayoutComposer.BoothTemplate.entries.forEach { template ->
                column.addView(checkboxRow(
                    template.displayName,
                    template.description,
                    template in visibleBoothTemplates,
                ) { checked ->
                    updateVisibleBoothTemplate(template, checked)
                    refreshAdminScreen()
                })
            }
        }
        column.addView(collapsibleAdminSectionHeader(
            title = "VISIBLE CUTE ICON GROUPS",
            expanded = adminLayoutVisibleIconGroupsExpanded,
        ) {
            adminLayoutVisibleIconGroupsExpanded = !adminLayoutVisibleIconGroupsExpanded
            refreshAdminScreen()
        })
        if (adminLayoutVisibleIconGroupsExpanded) {
            column.addView(optionDescription("Choose which sticker groups customers can use in the Cute Icons tab."))
            PhotoboothStickerGroup.entries.forEach { group ->
                column.addView(checkboxRow(
                    group.displayName,
                    group.description,
                    group in visiblePhotoboothStickerGroups,
                ) { checked ->
                    updateVisiblePhotoboothStickerGroup(group, checked)
                    refreshAdminScreen()
                })
            }
        }
        column.addView(sectionHint("CUSTOMER TEMPLATE ACCESS"))
        column.addView(switchRow(
            "Lock to Admin template",
            "Customers only see the configured Admin template layout",
            photoboothLockAdminTemplate,
        ) { enabled ->
            photoboothLockAdminTemplate = enabled
            if (enabled) boothTemplate = PhotoLayoutComposer.BoothTemplate.CUSTOM
            refreshAdminScreen()
        })
        column.addView(buildCustomTemplateAdminPanel())
        return column
    }

    private fun buildAdminNewspaperLayoutPanel(): View = screenColumn().apply {
        addView(sectionHint("A4 NEWSPAPER LAYOUT"))
        addView(optionDescription("Start from a newspaper design, choose 1 to 4 photos, arrange the photo windows, and edit its wording. The zodiac, date, and signature areas stay in place."))
        addView(buildSavedThemeAdminPanel(SavedBoothTheme.Mode.NEWSPAPER))
        addView(sectionHint("STARTING DESIGN"))
        addView(newspaperTemplateChoices(newspaperAdminLayout.template) { template ->
            newspaperAdminLayout = NewspaperAdminLayout.create(template, newspaperAdminLayout.count)
            refreshAdminScreen()
        })
        addView(sectionHint("PHOTO FRAMES"))
        addView(segmentedControl((1..4).toList(), newspaperAdminLayout.count, label = { "$it" }) { count ->
            newspaperAdminLayout = newspaperAdminLayout.withCount(count)
            refreshAdminScreen()
        })
        val layout = newspaperAdminLayout
        val page = createNewspaperSample(layout.count, 800, layout.template, customLayout = layout, includePhotos = false)
        val editor = NewspaperLayoutEditorView(this@MainActivity, page, layout, COLOR_CAMERA, newspaperBrandName()) { changed ->
            // A drag must preserve wording entered since this editor view was built.
            newspaperAdminLayout = newspaperAdminLayout.copy(frames = changed.frames)
        }
        addView(editor, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(600)).apply {
            topMargin = dp(10); bottomMargin = dp(10)
        })
        addView(optionDescription("Drag a photo window to move it. Drag its lower-right corner to resize. Frames cannot overlap each other, the story columns, or the zodiac and signature area."))
        addView(Button(this@MainActivity).apply {
            text = "Reset photo positions"
            styleSecondaryButton(this, COLOR_ACCENT)
            setOnClickListener {
                newspaperAdminLayout = newspaperAdminLayout.copy(frames = NewspaperLayout.frames(
                    newspaperAdminLayout.count, newspaperAdminLayout.template))
                refreshAdminScreen()
            }
        })
        addView(collapsibleAdminSectionHeader("NEWSPAPER WORDING", newspaperLayoutTextExpanded) {
            newspaperLayoutTextExpanded = !newspaperLayoutTextExpanded
            refreshAdminScreen()
        })
        if (newspaperLayoutTextExpanded) {
            addView(optionDescription("Edit titles, captions and story columns. Blank wording removes that line. Text changes are saved with the layout; Update preview refreshes the page above."))
            layout.fields().forEach { field ->
                addView(TextView(this@MainActivity).apply {
                    text = field.label
                    textSize = 13f
                    setTextColor(COLOR_MUTED)
                    setPadding(0, dp(10), 0, dp(5))
                })
                addView(EditText(this@MainActivity).apply {
                    setText(layout.wording[field.key] ?: field.original)
                    textSize = 14f
                    setTextColor(COLOR_TEXT)
                    setSingleLine(!field.multiline)
                    if (field.multiline) { minLines = 3; maxLines = 8 }
                    filters = arrayOf(InputFilter.LengthFilter(field.maxLength))
                    background = roundedDrawable(COLOR_PANEL, 8, COLOR_BORDER)
                    setPadding(dp(12), dp(9), dp(12), dp(9))
                    addTextChangedListener(object : TextWatcher {
                        override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
                        override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
                        override fun afterTextChanged(s: Editable?) {
                            newspaperAdminLayout = newspaperAdminLayout.withText(field.key, s?.toString().orEmpty())
                        }
                    })
                })
            }
            addView(Button(this@MainActivity).apply {
                text = "Update preview"
                styleSecondaryButton(this, COLOR_ACCENT)
                setOnClickListener { refreshAdminScreen() }
            })
        }
        addView(Button(this@MainActivity).apply {
            text = "Preview finished A4 layout"
            styleActionButton(this, COLOR_PRINT)
            setOnClickListener {
                val current = newspaperAdminLayout
                val sample = createNewspaperSample(current.count, 1000, current.template, customLayout = current)
                val image = ImageView(this@MainActivity).apply {
                    setImageBitmap(sample)
                    scaleType = ImageView.ScaleType.FIT_CENTER
                    adjustViewBounds = true
                    contentDescription = "Finished A4 newspaper layout preview"
                }
                AlertDialog.Builder(this@MainActivity).setTitle("A4 newspaper preview")
                    .setView(ScrollView(this@MainActivity).apply { addView(image) })
                    .setPositiveButton("Close", null).create().apply {
                        setOnDismissListener { image.setImageDrawable(null); sample.recycle() }
                        show()
                    }
            }
        })
        if (kioskMode == KioskMode.NEWSPAPER) addView(Button(this@MainActivity).apply {
            text = "Print this A4 layout"
            styleSecondaryButton(this, COLOR_ACCENT)
            setOnClickListener { printNewspaperAdminTest(newspaperAdminLayout) }
        })
    }

    private fun buildAdminReceiptLayoutPanel(): View {
        val column = screenColumn()
        column.addView(buildSavedThemeAdminPanel(SavedBoothTheme.Mode.RECEIPTBOOTH))
        column.addView(sectionHint("RECEIPTBOOTH ADMIN TEMPLATE"))
        column.addView(optionDescription("Design the receiptbooth template used when Lock to admin template is enabled. Drag frames to move or resize them; switch to Background to move the uploaded picture, stickers, and text."))
        column.addView(switchRow(
            "Lock to admin template",
            "Customers will use this receipt layout instead of choosing one of the built-in receipt templates",
            receiptboothLockAdminTemplate,
        ) { enabled ->
            receiptboothLockAdminTemplate = enabled
            refreshAdminScreen()
        })
        column.addView(sectionHint("PRINT COPIES"))
        column.addView(optionDescription("Maximum number of receipt copies customers can choose per session."))
        column.addView(segmentedControl(
            options = (1..MAX_REPRINT_COPIES).toList(),
            selected = receiptboothMaxPrintCopies,
            label = { "$it" },
        ) { maxCopies ->
            receiptboothMaxPrintCopies = maxCopies
            receiptboothPrintCopies = receiptboothPrintCopies.coerceIn(1, receiptboothMaxPrintCopies)
            refreshAdminScreen()
        })
        column.addView(sectionHint("PRINT TONE"))
        column.addView(optionDescription("Tune receipt photo output for dark or faint thermal printers. Applies to built-in receipt templates and the admin receipt template."))
        column.addView(adjustmentControl(
            label = "Receipt brightness",
            min = MIN_RECEIPT_PRINT_BRIGHTNESS,
            max = MAX_RECEIPT_PRINT_BRIGHTNESS,
            value = receiptPrintBrightness,
            onChange = { receiptPrintBrightness = it },
        ))
        column.addView(adjustmentControl(
            label = "Receipt darkness",
            min = MIN_RECEIPT_PRINT_DARKNESS,
            max = MAX_RECEIPT_PRINT_DARKNESS,
            value = receiptPrintDarkness,
            onChange = { receiptPrintDarkness = it },
        ))
        column.addView(sectionHint("TEMPLATE BACKGROUND"))
        column.addView(optionDescription("Start with one of the five customer receipt designs, or upload your own picture. The loaded photo frames remain movable and resizable."))
        column.addView(Button(this).apply {
            text = "Choose Built-in Template"
            styleActionButton(this, COLOR_PRINT)
            setCompoundDrawablesWithIntrinsicBounds(android.R.drawable.ic_menu_gallery, 0, 0, 0)
            compoundDrawablePadding = dp(8)
            setOnClickListener { showExistingReceiptTemplateBackgroundDialog() }
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(52)).apply {
            bottomMargin = dp(10)
        })
        column.addView(LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(Button(this@MainActivity).apply {
                text = "Upload Picture"
                styleActionButton(this, COLOR_CAMERA)
                setOnClickListener {
                    receiptboothLockAdminTemplate = true
                    receiptboothBackgroundLauncher.launch(arrayOf("image/*"))
                }
            }, LinearLayout.LayoutParams(0, dp(52), 1f).apply { marginEnd = dp(6) })
            addView(Button(this@MainActivity).apply {
                text = "Remove"
                styleSecondaryButton(this, COLOR_MUTED)
                isEnabled = receiptboothCustomBackgroundUri != null || receiptboothCustomBackgroundDesign != null
                setOnClickListener {
                    rememberReceiptboothLayoutEdit()
                    receiptboothCustomBackgroundUri = null
                    receiptboothCustomBackgroundDesign = null
                    refreshAdminScreen()
                }
            }, LinearLayout.LayoutParams(0, dp(52), 1f).apply { marginStart = dp(6) })
        })
        column.addView(TextView(this).apply {
            text = receiptboothCustomBackgroundDesign?.let { "Using ${it.displayName}" }
                ?: receiptboothCustomBackgroundUri?.let { displayName(Uri.parse(it)) }
                ?: "No receipt background selected yet"
            textSize = 13f
            setTextColor(COLOR_MUTED)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            gravity = Gravity.CENTER
            setPadding(dp(8), dp(10), dp(8), dp(12))
        })
        column.addView(sectionHint("FRAMES"))
        column.addView(segmentedControl(
            options = (1..MAX_RECEIPTBOOTH_CUSTOM_FRAMES).toList(),
            selected = receiptboothCustomFrames.size.coerceIn(1, MAX_RECEIPTBOOTH_CUSTOM_FRAMES),
            label = { "$it" },
        ) { count ->
            receiptboothLockAdminTemplate = true
            rememberReceiptboothLayoutEdit()
            setReceiptboothCustomFrameCount(count)
            refreshAdminScreen()
        })
        column.addView(LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(Button(this@MainActivity).apply {
                text = "Reset Frames"
                styleSecondaryButton(this, COLOR_ACCENT)
                setOnClickListener {
                    rememberReceiptboothLayoutEdit()
                    receiptboothCustomFrames = receiptboothCustomBackgroundDesign?.let { design ->
                        receiptboothDesignCustomFrames(design, receiptboothCustomFrames.size)
                    } ?: defaultReceiptboothCustomFrames(receiptboothCustomFrames.size)
                    selectedReceiptboothCustomFrame = 0
                    refreshAdminScreen()
                }
            }, LinearLayout.LayoutParams(0, dp(48), 1f))
        })
        column.addView(sectionHint("BACKGROUND LAYER"))
        column.addView(segmentedControl(
            options = if (receiptboothCustomBackgroundDesign != null) listOf(false) else listOf(false, true),
            selected = receiptboothCustomBackgroundInFront && receiptboothCustomBackgroundDesign == null,
            label = { inFront -> if (inFront) "In front" else "Behind photos" },
        ) { inFront ->
            rememberReceiptboothLayoutEdit()
            receiptboothCustomBackgroundInFront = inFront && receiptboothCustomBackgroundDesign == null
            refreshAdminScreen()
        })
        if (receiptboothCustomBackgroundDesign != null) {
            column.addView(optionDescription("Built-in receipt artwork stays behind the editable photo frames."))
        }
        column.addView(sectionHint("EDIT TARGET"))
        column.addView(segmentedControl(
            options = if (receiptboothCustomBackgroundDesign != null) {
                listOf(TemplateEditTarget.FRAMES)
            } else {
                TemplateEditTarget.entries
            },
            selected = if (receiptboothCustomBackgroundDesign != null) {
                TemplateEditTarget.FRAMES
            } else {
                receiptboothTemplateEditTarget
            },
            label = { it.displayName },
        ) { target ->
            receiptboothTemplateEditTarget = target
            refreshAdminScreen()
        })
        column.addView(segmentedControl(
            options = receiptboothCustomFrames.indices.toList().ifEmpty { listOf(0) },
            selected = selectedReceiptboothCustomFrame.coerceIn(0, receiptboothCustomFrames.lastIndex),
            label = { "Frame ${it + 1}" },
        ) { index ->
            selectedReceiptboothCustomFrame = index
            refreshAdminScreen()
        })

        val editorBackground = decodeReceiptboothCustomBackground()
        val editorView = CustomTemplateEditorView(
            context = this,
            backgroundBitmap = editorBackground,
            sampleBitmaps = createTemplateSampleBitmaps().take(receiptboothCustomFrames.size),
            pageAspectRatio = activePrinter.thermalPrintWidthDots().toFloat() /
                receiptboothCustomCanvasHeight(activePrinter.thermalPrintWidthDots()),
            receiptGuideTopOffset = receiptboothBodyTopOffset(activePrinter.thermalPrintWidthDots()),
            showReceiptPrintGuide = receiptboothCustomBackgroundDesign == null,
        ).apply {
            setEditorState(
                frames = receiptboothCustomFrames,
                selectedFrame = selectedReceiptboothCustomFrame,
                backgroundPlacement = if (receiptboothCustomBackgroundDesign != null) {
                    PhotoLayoutComposer.BackgroundPlacement.default()
                } else {
                    receiptboothCustomBackgroundPlacement
                },
                backgroundInFront = receiptboothCustomBackgroundInFront && receiptboothCustomBackgroundDesign == null,
                stickers = receiptboothCustomStickers,
                selectedStickerIndex = selectedReceiptboothCustomStickerIndex,
                editTarget = if (receiptboothCustomBackgroundDesign != null) {
                    TemplateEditTarget.FRAMES
                } else {
                    receiptboothTemplateEditTarget
                },
                printOrientation = PhotoLayoutComposer.PrintOrientation.PORTRAIT,
                onFrameSelected = { selectedReceiptboothCustomFrame = it },
                onFramesChanged = {
                    receiptboothLockAdminTemplate = true
                    rememberReceiptboothLayoutEdit()
                    receiptboothCustomFrames = it
                },
                onBackgroundChanged = {
                    if (receiptboothCustomBackgroundDesign != null) return@setEditorState
                    receiptboothLockAdminTemplate = true
                    rememberReceiptboothLayoutEdit()
                    receiptboothCustomBackgroundPlacement = it
                },
                onStickersChanged = { stickers, selectedIndex ->
                    receiptboothLockAdminTemplate = true
                    rememberReceiptboothLayoutEdit()
                    receiptboothCustomStickers.clear()
                    receiptboothCustomStickers += stickers
                    selectedReceiptboothCustomStickerIndex = selectedIndex
                },
            )
        }
        column.addView(FrameLayout(this).apply {
            addView(editorView, FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT,
            ))
            addView(LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                addView(editorOverlayButton("Undo", "Undo receipt layout edit") {
                    undoReceiptboothLayoutEdit()
                }.apply {
                    isEnabled = receiptboothUndoStack.isNotEmpty()
                    alpha = if (isEnabled) 1f else 0.45f
                }, LinearLayout.LayoutParams(dp(58), dp(40)).apply { marginEnd = dp(6) })
                addView(editorOverlayButton("Redo", "Redo receipt layout edit") {
                    redoReceiptboothLayoutEdit()
                }.apply {
                    isEnabled = receiptboothRedoStack.isNotEmpty()
                    alpha = if (isEnabled) 1f else 0.45f
                }, LinearLayout.LayoutParams(dp(58), dp(40)))
            }, FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.TOP or Gravity.END,
            ).apply {
                topMargin = dp(10)
                marginEnd = dp(10)
            })
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(520)).apply {
            topMargin = dp(12)
            bottomMargin = dp(12)
        })
        receiptboothCustomBackgroundDesign?.let { design ->
            column.addView(buildReceiptboothTemplateTextPanel(design))
        }
        column.addView(buildReceiptboothAdminDecorPanel())
        return column
    }

    private fun buildReceiptboothTemplateTextPanel(design: ReceiptboothDesignTemplate): View =
        LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(sectionHint("TEMPLATE TEXT"))
            addView(optionDescription("Edit the main wording printed in ${design.displayName}. Apply Text refreshes the preview; Save keeps your edits. Leave a field empty to remove that line."))
            val textEdits = ReceiptTemplateTextEdits(receiptboothTemplateTextOverrides, ::rememberReceiptboothLayoutEdit)
            receiptTemplateTextFields(design).forEach { field ->
                addView(TextView(this@MainActivity).apply {
                    text = field.label
                    textSize = 13f
                    setTextColor(COLOR_MUTED)
                    typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                    includeFontPadding = false
                    setPadding(0, dp(10), 0, dp(6))
                })
                val input = EditText(this@MainActivity).apply {
                    setText(receiptboothTemplateTextOverrides[receiptTemplateTextKey(design, field)] ?: field.defaultText)
                    textSize = 14f
                    setTextColor(COLOR_TEXT)
                    setHintTextColor(COLOR_MUTED)
                    inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_SENTENCES or InputType.TYPE_TEXT_FLAG_MULTI_LINE
                    setSingleLine(false)
                    minLines = 1
                    maxLines = field.maxLines.coerceAtLeast(2)
                    filters = arrayOf(InputFilter.LengthFilter(140))
                    gravity = Gravity.CENTER_VERTICAL
                    background = roundedDrawable(COLOR_PANEL, 8, COLOR_BORDER)
                    setPadding(dp(12), dp(9), dp(12), dp(9))
                    addTextChangedListener(object : TextWatcher {
                        override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
                        override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
                        override fun afterTextChanged(s: Editable?) {
                            if (!isAttachedToWindow) return
                            if (textEdits.update(receiptTemplateTextKey(design, field), field.defaultText, s)) {
                                receiptboothLockAdminTemplate = true
                            }
                        }
                    })
                }
                addView(input, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
            }
            addView(LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                addView(Button(this@MainActivity).apply {
                    text = "Apply Text"
                    styleActionButton(this, COLOR_PRINT)
                    setOnClickListener {
                        receiptboothLockAdminTemplate = true
                        refreshAdminScreen()
                    }
                }, LinearLayout.LayoutParams(0, dp(50), 1f).apply { marginEnd = dp(6) })
                addView(Button(this@MainActivity).apply {
                    text = "Reset Text"
                    styleSecondaryButton(this, COLOR_MUTED)
                    setOnClickListener {
                        rememberReceiptboothLayoutEdit()
                        receiptTemplateTextFields(design).forEach { field ->
                            receiptboothTemplateTextOverrides.remove(receiptTemplateTextKey(design, field))
                        }
                        refreshAdminScreen()
                    }
                }, LinearLayout.LayoutParams(0, dp(50), 1f).apply { marginStart = dp(6) })
            }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(12)
                bottomMargin = dp(12)
            })
        }


    private fun buildAdminPrintPanel(): View {
        if (kioskMode == KioskMode.NEWSPAPER) return buildNewspaperPrintPanel()
        val column = screenColumn()
        column.addView(optionDescription("Printer settings for ${kioskMode.displayName}. Other modes keep their own saved printer settings."))
        column.addView(sectionHint("ACTIVE PRINTER"))
        ActivePrinter.entries.forEach { printer ->
            column.addView(selectionRow(printer.displayName, printer.description, activePrinter == printer) {
                activePrinter = printer
                applyPrinterDefaults()
                updatePrinterStatus("Looking for ${printer.displayName}", STATUS_WAITING)
                refreshAdminScreen()
            })
        }
        if (activePrinter.isThermal()) column.addView(buildThermalConnectionPanel { refreshAdminScreen() })
        column.addView(sectionHint("PRINT MODE"))
        CanonBjRaster3TestJob.ImageMode.entries.forEach { mode ->
            column.addView(selectionRow(
                mode.displayName,
                if (mode == CanonBjRaster3TestJob.ImageMode.COLOR) "Vibrant photo color" else "Single black-ink output",
                imageMode == mode,
            ) {
                imageMode = mode
                refreshAdminScreen()
            })
        }

        column.addView(sectionHint("PAPER SIZE"))
        CanonBjRaster3TestJob.PaperSize.entries.forEach { size ->
            column.addView(selectionRow(size.displayName, size.dimensions, paperSize == size) {
                paperSize = size
                refreshAdminScreen()
            })
        }

        column.addView(sectionHint("PRINT ORIENTATION"))
        column.addView(optionDescription("Controls the printed page only. It no longer rotates the kiosk UI."))
        column.addView(orientationModeSelector(
            selectedOrientation = printOrientation,
            selectedColor = COLOR_PRINT,
        ) { orientation ->
            if (printOrientation != orientation) {
                printOrientation = orientation
                refreshAdminScreen()
            }
        })

        if (activePrinter.isEpson()) {
            column.addView(sectionHint("EPSON PAPER FIT"))
            column.addView(optionDescription(if (activePrinter == ActivePrinter.EPSON_L3210)
                "The complete layout is centered at its intended size. Set X/Y offsets to 0 for centered output; adjust only for calibration."
            else "The image automatically fills the selected Epson paper. X/Y offset adjusts the centered crop."))
            column.addView(switchRow(
                title = "Borderless 4R print",
                subtitle = "On sends Epson 4R borderless mode. Off sends Epson 4R normal layout.",
                checked = epsonBorderlessEnabled,
            ) { checked ->
                epsonBorderlessEnabled = checked
                refreshAdminScreen()
            })
            column.addView(inchOffsetAdjustmentControl(
                label = "Horizontal offset",
                valueHundredths = epsonHorizontalOffsetHundredths,
            ) { value ->
                epsonHorizontalOffsetHundredths = value.coerceIn(
                    MIN_EPSON_OFFSET_HUNDREDTHS,
                    MAX_EPSON_OFFSET_HUNDREDTHS,
                )
            })
            column.addView(inchOffsetAdjustmentControl(
                label = "Vertical offset",
                valueHundredths = epsonVerticalOffsetHundredths,
            ) { value ->
                epsonVerticalOffsetHundredths = value.coerceIn(
                    MIN_EPSON_OFFSET_HUNDREDTHS,
                    MAX_EPSON_OFFSET_HUNDREDTHS,
                )
            })
        }

        if (imageMode == CanonBjRaster3TestJob.ImageMode.COLOR) {
            column.addView(sectionHint("PAPER TYPE"))
            CanonBjRaster3TestJob.MediaType.entries.forEach { media ->
                column.addView(selectionRow(media.displayName, media.description, mediaType == media) {
                    mediaType = media
                    refreshAdminScreen()
                })
            }
            if (mediaType != CanonBjRaster3TestJob.MediaType.PLAIN) {
                column.addView(sectionHint("PHOTO PRINT SPEED"))
                CanonBjRaster3TestJob.PhotoPrintSpeed.entries.forEach { speed ->
                    column.addView(selectionRow(speed.displayName, speed.description, photoPrintSpeed == speed) {
                        photoPrintSpeed = speed
                        refreshAdminScreen()
                    })
                }
            }
            column.addView(sectionHint("COLOR ADJUSTMENT"))
            column.addView(adjustmentControl(
                label = "Brightness",
                min = CanonBjRaster3TestJob.MIN_COLOR_BRIGHTNESS,
                max = CanonBjRaster3TestJob.MAX_COLOR_BRIGHTNESS,
                value = colorBrightness,
                onChange = { colorBrightness = it },
            ))
            column.addView(adjustmentControl(
                label = "Vibrance",
                min = CanonBjRaster3TestJob.MIN_COLOR_VIBRANCE,
                max = CanonBjRaster3TestJob.MAX_COLOR_VIBRANCE,
                value = colorVibrance,
                onChange = { colorVibrance = it },
            ))
            column.addView(adjustmentControl(
                label = "Contrast",
                min = CanonBjRaster3TestJob.MIN_COLOR_CONTRAST,
                max = CanonBjRaster3TestJob.MAX_COLOR_CONTRAST,
                value = colorContrast,
                onChange = { colorContrast = it },
            ))
        }
        return column
    }

    private fun buildAdminCoinReaderPanel(): View {
        updateCoinBaseState()
        return screenColumn().apply {
            addView(sectionHint("COIN READER"))
            addView(switchRow(
                "Auto request permission and connect",
                "When this Admin tab opens, request Bluetooth permission if needed and connect to PhotoTags-Coin",
                coinAutoConnectEnabled,
            ) { enabled ->
                coinAutoConnectEnabled = enabled
                savePrintSettings()
                if (enabled) {
                    runCoinAutoConnect(requestPermissionIfNeeded = true)
                } else {
                    addCoinLog("Auto connect disabled")
                    refreshAdminScreen()
                }
            })
            populateCoinReaderContent(this, includeSettings = false)
        }
    }

    private fun buildAdminToolsPanel(): View {
        val column = screenColumn()
        column.addView(sectionHint("APP DEBUGGING"))
        column.addView(actionRow(
            "Show App Debug Logs",
            "View, copy, or clear the latest app and USB webcam activity",
        ) {
            showAppDebugLogs()
        })
        column.addView(sectionHint("PRINTER LOGS"))
        column.addView(actionRow(
            "Show Printer Logs",
            "Open USB printer detection and status logs",
        ) {
            showPrinterTools()
        })
        column.addView(sectionHint("CAMERA TOOLS"))
        column.addView(actionRow(
            "Probe USB Webcam",
            "Detect UVC-compatible Logitech cameras connected through USB OTG",
        ) {
            showUsbCameraProbeDialog()
        })
        column.addView(actionRow(
            "Probe Canon EOS / PTP Camera",
            "Inspect connected Canon EOS USB descriptors without sending capture commands",
        ) {
            printerManager.probeCanonDslrCamera()
            showPrinterTools()
        })
        column.addView(actionRow(
            "Open Canon PTP Session Probe",
            "Request USB permission and read safe camera capability details",
        ) {
            printerManager.requestAndOpenCanonPtpSessionProbe()
            showPrinterTools()
        })
        column.addView(actionRow(
            "Canon Viewfinder Frame Probe",
            "Request one EOS live-view frame over PTP and save it if the camera returns JPEG data",
        ) {
            printerManager.requestCanonViewfinderFrameProbe()
            showPrinterTools()
        })
        column.addView(actionRow(
            "Canon EOS M50 Safe Probe",
            "Check EOS M50 USB/PTP capabilities only; this does not test preview",
        ) {
            printerManager.requestCanonEosM50IntegrationProbe()
            showPrinterTools()
        })
        column.addView(actionRow(
            "Canon EOS M50 Live-View Probe",
            "Test the M50 remote/live-view setup and report whether a JPEG frame is returned",
        ) {
            printerManager.requestCanonEosM50LiveViewProbe()
            showPrinterTools()
        })
        column.addView(sectionHint("BLUETOOTH TOOLS"))
        column.addView(actionRow(
            "Bluetooth Coin Reader Test",
            "Connect to the paired PhotoTags-Coin ESP32 and inspect test coin messages",
        ) {
            showBluetoothCoinReaderTest()
        })
        column.addView(sectionHint("USB PROBES"))
        column.addView(actionRow(
            "Probe Epson L18050",
            "Detect the Epson over USB OTG and read safe status details",
        ) {
            printerManager.probeEpsonL18050()
            showPrinterTools()
        })
        column.addView(actionRow(
            "Probe Epson L121",
            "Detect the Epson L121 over USB OTG and read safe status details",
        ) {
            printerManager.probeEpsonL121()
            showPrinterTools()
        })
        column.addView(actionRow(
            "Probe Epson L3210",
            "Detect the Epson L3210 over USB OTG and read safe status details",
        ) {
            printerManager.probeEpsonL3210()
            showPrinterTools()
        })
        column.addView(actionRow(
            "Probe ESC/POS Thermal",
            "Detect a USB ESC/POS thermal receipt printer over OTG",
        ) {
            printerManager.probeDeliEs423()
            showPrinterTools()
        })
        column.addView(actionRow(
            "Refresh Printer Status",
            "Read selected USB printer-class status without sending print data",
        ) {
            probeActiveEpsonPrinter()
            showPrinterTools()
        })
        column.addView(sectionHint("PRINT TESTS"))
        column.addView(actionRow(
            "Print Canon Test Pattern",
            "Send a small known Canon G1010 test page",
        ) {
            printerManager.connectAndPrintDirectTest()
            showPrinterTools()
        })
        column.addView(actionRow(
            "Print Epson L18050 Text Test",
            "Send a small ESC/P2 text page to the Epson L18050",
        ) {
            printerManager.connectAndPrintEpsonL18050TextTest()
            showPrinterTools()
        })
        column.addView(actionRow(
            "Print Epson L18050 Picture Test",
            "Send a small ESC/P-R JPEG picture pattern to the Epson L18050",
        ) {
            printerManager.connectAndPrintEpsonL18050PictureTest()
            showPrinterTools()
        })
        column.addView(actionRow(
            "Print Epson L18050 Edge Test",
            "Run this by itself after power-cycling the printer; sends a 4R colored-edge borderless diagnostic",
        ) {
            printerManager.connectAndPrintEpsonL18050BorderlessEdgeTest(epsonBorderlessEnabled)
            showPrinterTools()
        })
        column.addView(actionRow(
            "Print Epson L121 Text Test",
            "Send a small ESC/P2 text page to the Epson L121",
        ) {
            printerManager.connectAndPrintEpsonL121TextTest()
            showPrinterTools()
        })
        column.addView(actionRow(
            "Print Epson L121 Picture Test",
            "Send a picture pattern using the current print settings to the Epson L121",
        ) {
            printerManager.connectAndPrintEpsonL121PictureTest(
                mode = imageMode,
                paperSize = paperSize,
                mediaType = mediaType,
                photoPrintSpeed = photoPrintSpeed,
                colorBrightness = colorBrightness,
                colorVibrance = colorVibrance,
                colorContrast = colorContrast,
            )
            showPrinterTools()
        })
        column.addView(actionRow(
            "Print Epson L3210 Text Test",
            "Send a small ESC/P2 text page to the Epson L3210",
        ) {
            printerManager.connectAndPrintEpsonL3210TextTest()
            showPrinterTools()
        })
        column.addView(actionRow(
            "Print Epson L3210 Picture Test",
            "Send a standard ESC/P-R RGB picture pattern to the Epson L3210",
        ) {
            printerManager.connectAndPrintEpsonL3210PictureTest()
            showPrinterTools()
        })
        column.addView(actionRow(
            "Print Deli ES423 Text Test",
            "Send plain ESC/POS text plus a black bar to verify thermal printing",
        ) {
            printerManager.connectAndPrintDeliEs423TextTest()
            showPrinterTools()
        })
        column.addView(actionRow(
            "Print Deli ES423 Picture Test",
            "Send a generated 48mm thermal picture pattern",
        ) {
            printerManager.connectAndPrintDeliEs423PictureTest()
            showPrinterTools()
        })
        column.addView(actionRow(
            "Print 80mm Thermal Picture Test",
            "Send a generated 80mm ESC/POS picture pattern",
        ) {
            val bitmap = Bitmap.createBitmap(ThermalEscPosJob.ESC_POS_80MM_PRINT_WIDTH_DOTS, 560, Bitmap.Config.ARGB_8888)
            try {
                Canvas(bitmap).apply {
                    drawColor(Color.WHITE)
                    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = Color.BLACK
                        textAlign = Paint.Align.CENTER
                        typeface = Typeface.DEFAULT_BOLD
                        textSize = 36f
                    }
                    drawText("PHOTOTAGS", bitmap.width / 2f, 58f, paint)
                    paint.textSize = 24f
                    drawText("80mm ESC/POS Test", bitmap.width / 2f, 96f, paint)
                    paint.style = Paint.Style.STROKE
                    paint.strokeWidth = 5f
                    drawRect(32f, 128f, bitmap.width - 32f, 410f, paint)
                    paint.style = Paint.Style.FILL
                    drawRect(60f, 442f, bitmap.width - 60f, 480f, paint)
                    paint.color = Color.WHITE
                    paint.textSize = 22f
                    drawText("IMAGE OK", bitmap.width / 2f, 468f, paint)
                }
                printThermalJob(
                    createThermalImageJob(bitmap, ThermalEscPosJob.ESC_POS_80MM_PRINT_WIDTH_DOTS,
                        thermalBluetoothEnabled, bluetoothPrinterAddress),
                    "80mm ESC/POS generated picture diagnostic test",
                )
            } finally {
                bitmap.recycle()
            }
            showPrinterTools()
        })
        return column
    }

    private fun captureThemeLayout(mode: SavedBoothTheme.Mode): Map<String, String> =
        if (mode == SavedBoothTheme.Mode.NEWSPAPER) newspaperAdminLayout.toFields()
        else if (mode == SavedBoothTheme.Mode.PHOTOBOOTH) mapOf(
            "background" to customTemplateBackgroundUri.orEmpty(),
            "design" to customTemplateBackgroundTemplate?.name.orEmpty(),
            "frames" to encodeCustomTemplateFrames(customTemplateFrames),
            "placement" to encodeBackgroundPlacement(customTemplateBackgroundPlacement),
            "front" to customTemplateBackgroundInFront.toString(),
            "stickers" to encodePhotoboothStickers(customTemplateStickers),
            "template" to boothTemplate.name,
        ) else mapOf(
            "background" to receiptboothCustomBackgroundUri.orEmpty(),
            "design" to receiptboothCustomBackgroundDesign?.name.orEmpty(),
            "frames" to encodeCustomTemplateFrames(receiptboothCustomFrames),
            "placement" to encodeBackgroundPlacement(receiptboothCustomBackgroundPlacement),
            "front" to receiptboothCustomBackgroundInFront.toString(),
            "stickers" to encodePhotoboothStickers(receiptboothCustomStickers),
            "textColor" to receiptboothCustomTextColor.toString(),
            "text" to encodeReceiptTemplateTextOverrides(receiptboothTemplateTextOverrides),
        )

    private fun applyThemeLayout(mode: SavedBoothTheme.Mode, layout: Map<String, String>) {
        if (mode == SavedBoothTheme.Mode.NEWSPAPER) {
            newspaperAdminLayout = NewspaperAdminLayout.fromFields(layout)
            return
        }
        if (mode == SavedBoothTheme.Mode.PHOTOBOOTH) {
            customTemplateBackgroundUri = layout["background"]?.takeIf { it.isNotBlank() }
            customTemplateBackgroundTemplate = PhotoLayoutComposer.BoothTemplate.entries.firstOrNull { it.name == layout["design"] }
            customTemplateFrames = loadCustomTemplateFrames(layout["frames"])
            customTemplateBackgroundPlacement = loadBackgroundPlacement(layout["placement"])
            customTemplateBackgroundInFront = layout["front"].toBoolean()
            customTemplateStickers.clear()
            customTemplateStickers += loadPhotoboothStickers(layout["stickers"])
            boothTemplate = PhotoLayoutComposer.BoothTemplate.entries.firstOrNull { it.name == layout["template"] }
                ?: PhotoLayoutComposer.BoothTemplate.CUSTOM
        } else {
            receiptboothCustomBackgroundUri = layout["background"]?.takeIf { it.isNotBlank() }
            receiptboothCustomBackgroundDesign = ReceiptboothDesignTemplate.entries.firstOrNull { it.name == layout["design"] }
            receiptboothCustomFrames = loadReceiptboothCustomFrames(layout["frames"])
            receiptboothCustomBackgroundPlacement = loadBackgroundPlacement(layout["placement"])
            receiptboothCustomBackgroundInFront = layout["front"].toBoolean()
            receiptboothCustomStickers.clear()
            receiptboothCustomStickers += loadPhotoboothStickers(layout["stickers"])
            receiptboothCustomTextColor = layout["textColor"]?.toIntOrNull() ?: Color.BLACK
            receiptboothTemplateTextOverrides.clear()
            receiptboothTemplateTextOverrides += loadReceiptTemplateTextOverrides(layout["text"])
        }
    }

    private fun restoreCustomerTheme(mode: SavedBoothTheme.Mode) {
        if (mode == SavedBoothTheme.Mode.NEWSPAPER) newspaperSelectedLayout = null
        themeSessionDrafts.remove(mode)?.let { applyThemeLayout(mode, it) }
        selectedThemeIds.remove(mode)
    }

    private fun restoreCustomerThemes(preserveNewspaperSelection: Boolean = false) =
        SavedBoothTheme.Mode.entries
            .filterNot { preserveNewspaperSelection && it == SavedBoothTheme.Mode.NEWSPAPER }
            .forEach(::restoreCustomerTheme)

    private fun receiptboothUsesCustomTemplate() = receiptboothLockAdminTemplate ||
        selectedThemeIds.containsKey(SavedBoothTheme.Mode.RECEIPTBOOTH)

    private fun clearThemeDecorations() {
        photoboothSignatureStrokes.clear()
        photoboothSignatureRedoStrokes.clear()
        photoboothStickers.clear()
        selectedPhotoboothStickerIndex = -1
    }

    private fun chooseSavedTheme(theme: SavedBoothTheme, targetStep: Int) {
        if (theme.mode == SavedBoothTheme.Mode.NEWSPAPER) {
            val layout = runCatching { NewspaperAdminLayout.fromFields(theme.layout) }.getOrElse {
                showStatusMessage("This newspaper layout could not be opened. Choose another template.", true)
                return
            }
            if (selectedThemeIds[theme.mode] != theme.id) {
                newspaperSelectedLayout = layout
                newspaperTemplate = layout.template
                newspaperFrameCount = layout.count
                selectedThemeIds[theme.mode] = theme.id
                clearBoothPhotos()
                clearThemeDecorations()
            }
            showStep(targetStep)
            return
        }
        if (selectedThemeIds[theme.mode] != theme.id) {
            themeSessionDrafts.putIfAbsent(theme.mode, captureThemeLayout(theme.mode))
            applyThemeLayout(theme.mode, theme.layout)
            selectedThemeIds[theme.mode] = theme.id
            if (theme.mode == SavedBoothTheme.Mode.PHOTOBOOTH) boothTemplate = PhotoLayoutComposer.BoothTemplate.CUSTOM
            clearThemeDecorations()
            if (theme.mode == SavedBoothTheme.Mode.RECEIPTBOOTH) {
                clearBoothPhotos()
                selectedImageUri = null
                selectedImageName = ""
                previewBitmap?.recycle()
                previewBitmap = null
            }
        }
        showStep(targetStep)
    }

    private fun buildSavedThemeAdminPanel(mode: SavedBoothTheme.Mode): View = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        addView(sectionHint("SAVED EVENT TEMPLATES"))
        addView(optionDescription(if (mode == SavedBoothTheme.Mode.NEWSPAPER)
            "Customize a newspaper design below, then save it as a named template. Visible layouts appear in the customer selection. Save Admin settings to keep your changes."
            else "Create a layout below, then save it as a named template. Turn off Lock to Admin template to let customers choose saved themes. Changes are kept when you save Admin settings."))
        if (themeLibraryReadError) {
            addView(optionDescription("The saved library could not be read. It has been kept on this device. Other settings can still be saved."))
            return@apply
        }
        fun action(label: String, run: () -> Unit) = Button(this@MainActivity).apply {
            text = label
            styleSecondaryButton(this, COLOR_ACCENT)
            setOnClickListener { run() }
        }
        addView(action(if (mode == SavedBoothTheme.Mode.NEWSPAPER) "New newspaper layout" else "New blank template") {
            editingThemeIds.remove(mode)
            applyThemeLayout(mode, emptyMap())
            if (mode == SavedBoothTheme.Mode.RECEIPTBOOTH) {
                receiptboothUndoStack.clear()
                receiptboothRedoStack.clear()
            }
            refreshAdminScreen()
        })
        addView(action("Save as new template") { showSaveThemeDialog(mode, null) })
        val editing = savedBoothThemes.firstOrNull { it.mode == mode && it.id == editingThemeIds[mode] }
        if (editing != null) addView(action("Update ${editing.name}") { showSaveThemeDialog(mode, editing) })
        savedBoothThemes.filter { it.mode == mode }.forEach { theme ->
            addView(checkboxRow(theme.label, if (theme.id == editing?.id) "Editing this template" else "Show in customer theme selection", theme.visible) { visible ->
                savedBoothThemes = SavedBoothThemes.upsert(savedBoothThemes, theme.copy(visible = visible))
                refreshAdminScreen()
            })
            addView(LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                addView(action("Edit") {
                    applyThemeLayout(mode, theme.layout)
                    if (mode == SavedBoothTheme.Mode.PHOTOBOOTH) {
                        boothTemplate = PhotoLayoutComposer.BoothTemplate.CUSTOM
                        selectedCustomTemplateFrame = 0
                        selectedCustomTemplateStickerIndex = -1
                    } else if (mode == SavedBoothTheme.Mode.RECEIPTBOOTH) {
                        selectedReceiptboothCustomFrame = 0
                        selectedReceiptboothCustomStickerIndex = -1
                        receiptboothUndoStack.clear()
                        receiptboothRedoStack.clear()
                    }
                    editingThemeIds[mode] = theme.id
                    refreshAdminScreen()
                }, LinearLayout.LayoutParams(0, dp(48), 1f))
                addView(action("Delete") {
                    AlertDialog.Builder(this@MainActivity).setTitle("Delete ${theme.name}?")
                        .setMessage("Remove this saved theme from the selection? Your current editor layout will be kept.")
                        .setNegativeButton("Cancel", null)
                        .setPositiveButton("Delete") { _, _ ->
                            savedBoothThemes = savedBoothThemes.filterNot { it.id == theme.id }
                            if (editingThemeIds[mode] == theme.id) editingThemeIds.remove(mode)
                            refreshAdminScreen()
                        }.show()
                }, LinearLayout.LayoutParams(0, dp(48), 1f))
            })
        }
    }

    private fun showSaveThemeDialog(mode: SavedBoothTheme.Mode, existing: SavedBoothTheme?) {
        val name = EditText(this).apply {
            hint = "Template name"
            setText(existing?.name.orEmpty())
            setSingleLine(true)
            filters = arrayOf(InputFilter.LengthFilter(80))
        }
        val event = EditText(this).apply {
            hint = "Event name (optional)"
            setText(existing?.event.orEmpty())
            setSingleLine(true)
            filters = arrayOf(InputFilter.LengthFilter(80))
        }
        val fields = screenColumn().apply { addView(name); addView(event) }
        val dialog = AlertDialog.Builder(this).setTitle(if (existing == null) "Save new template" else "Update template")
            .setView(fields).setNegativeButton("Cancel", null).setPositiveButton("Save", null).create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                if (name.text.toString().isBlank()) { name.error = "Enter a template name"; return@setOnClickListener }
                runCatching {
                    val layout = captureThemeLayout(mode).toMutableMap()
                    if (mode == SavedBoothTheme.Mode.PHOTOBOOTH) layout["template"] = PhotoLayoutComposer.BoothTemplate.CUSTOM.name
                    // Copy uploaded artwork into app storage so a theme survives removal of the source file.
                    layout["background"]?.takeIf { it.isNotBlank() }?.let { source ->
                        val directory = File(filesDir, "saved-theme-artwork").apply { mkdirs() }
                        val uri = Uri.parse(source)
                        val owned = uri.scheme == "file" && uri.path?.let { File(it).canonicalFile.parentFile == directory.canonicalFile } == true
                        if (!owned) {
                            val file = File(directory, "${java.util.UUID.randomUUID()}.image")
                            try {
                                contentResolver.openInputStream(uri).use { input ->
                                    requireNotNull(input) { "Cannot open the background image" }
                                    file.outputStream().use { output -> input.copyTo(output) }
                                }
                                layout["background"] = Uri.fromFile(file).toString()
                            } catch (error: Exception) { file.delete(); throw error }
                        }
                    }
                    val theme = SavedBoothTheme(existing?.id ?: java.util.UUID.randomUUID().toString(),
                        name.text.toString().trim(), event.text.toString().trim(), mode, existing?.visible ?: true, layout)
                    val next = SavedBoothThemes.upsert(savedBoothThemes, theme)
                    SavedBoothThemes.encode(next) // Validate before changing the draft library.
                    applyThemeLayout(mode, layout)
                    savedBoothThemes = next
                    editingThemeIds[mode] = theme.id
                    dialog.dismiss()
                    refreshAdminScreen()
                    Toast.makeText(this, "Template added. Save Admin settings to keep it.", Toast.LENGTH_SHORT).show()
                }.onFailure { name.error = "Could not save the template. Check the background image and device storage." }
            }
        }
        dialog.show()
    }

    private fun savedThemeThumbnail(theme: SavedBoothTheme): Bitmap? {
        if (theme.mode == SavedBoothTheme.Mode.NEWSPAPER) return runCatching {
            val layout = NewspaperAdminLayout.fromFields(theme.layout)
            createNewspaperSample(layout.count, 160, layout.template, customLayout = layout)
        }.getOrNull()
        val previous = captureThemeLayout(theme.mode)
        return try {
            applyThemeLayout(theme.mode, theme.layout)
            if (theme.mode == SavedBoothTheme.Mode.PHOTOBOOTH) {
                val original = templatePreviewBitmap(PhotoLayoutComposer.BoothTemplate.CUSTOM)
                val scaled = Bitmap.createScaledBitmap(original, 160,
                    (160f * original.height / original.width).roundToInt().coerceAtLeast(1), true)
                if (scaled !== original) original.recycle()
                scaled
            } else {
                val photos = List(receiptboothCustomFrames.size) { index ->
                    Bitmap.createBitmap(80, 100, Bitmap.Config.ARGB_8888).apply {
                        eraseColor(intArrayOf(0xffd9e5f2.toInt(), 0xfff1d8df.toInt())[index % 2])
                    }
                }
                try {
                    composeCustomReceiptboothBitmap(photos = photos, photoPlacements = emptyList(),
                        filter = ReceiptboothFilter.ORIGINAL, printWidthDots = 160,
                        backgroundUri = receiptboothCustomBackgroundUri, backgroundDesign = receiptboothCustomBackgroundDesign,
                        frames = receiptboothCustomFrames, backgroundPlacement = receiptboothCustomBackgroundPlacement,
                        backgroundInFront = receiptboothCustomBackgroundInFront, adminStickers = receiptboothCustomStickers,
                        includeDecorations = false, strokes = emptyList(), stickers = emptyList())
                } finally { photos.forEach { it.recycle() } }
            }
        } catch (_: Exception) { null }
        finally { applyThemeLayout(theme.mode, previous) }
    }

    private fun savedThemeMenu(mode: SavedBoothTheme.Mode, targetStep: Int): View = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        val choices = SavedBoothThemes.choices(savedBoothThemes, mode)
        if (choices.isEmpty()) return@apply
        addView(sectionHint("EVENT TEMPLATES"))
        val pageCount = (choices.size + 5) / 6
        val page = (savedThemePages[mode] ?: 0).coerceIn(0, pageCount - 1)
        choices.drop(page * 6).take(6).chunked(2).forEach { pair ->
            addView(LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                pair.forEach { theme ->
                    val selected = selectedThemeIds[mode] == theme.id
                    addView(LinearLayout(this@MainActivity).apply {
                        orientation = LinearLayout.VERTICAL
                        gravity = Gravity.CENTER
                        setPadding(dp(5), dp(5), dp(5), dp(5))
                        background = premiumButtonBackground(if (selected) COLOR_PRINT else COLOR_SURFACE,
                            if (selected) COLOR_PRINT else COLOR_BORDER, COLOR_RIPPLE_DARK)
                        addView(ImageView(this@MainActivity).apply {
                            scaleType = ImageView.ScaleType.FIT_CENTER
                            setOwnedThemePreview(this, theme)
                            contentDescription = "${theme.name} preview"
                        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
                        addView(TextView(this@MainActivity).apply {
                            text = theme.label
                            gravity = Gravity.CENTER
                            textSize = 12f
                            maxLines = 2
                            ellipsize = TextUtils.TruncateAt.END
                            setTextColor(if (selected) Color.WHITE else COLOR_TEXT)
                        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(38)))
                        contentDescription = theme.label
                        isFocusable = true
                        setOnClickListener { chooseSavedTheme(theme, targetStep) }
                    }, LinearLayout.LayoutParams(0, dp(150), 1f).apply { setMargins(dp(3), dp(4), dp(3), dp(4)) })
                }
                if (pair.size == 1) addView(View(this@MainActivity), LinearLayout.LayoutParams(0, dp(150), 1f))
            })
        }
        if (pageCount > 1) addView(LinearLayout(this@MainActivity).apply {
            orientation = LinearLayout.HORIZONTAL
            fun pageButton(label: String, destination: Int) = Button(this@MainActivity).apply {
                text = label
                styleSecondaryButton(this, COLOR_ACCENT)
                isEnabled = destination in 0 until pageCount
                setOnClickListener { savedThemePages[mode] = destination; showStep(targetStep) }
            }
            addView(pageButton("Previous", page - 1), LinearLayout.LayoutParams(0, dp(48), 1f))
            addView(TextView(this@MainActivity).apply {
                text = "${page + 1} / $pageCount"
                gravity = Gravity.CENTER
                setTextColor(COLOR_MUTED)
            }, LinearLayout.LayoutParams(dp(64), dp(48)))
            addView(pageButton("Next", page + 1), LinearLayout.LayoutParams(0, dp(48), 1f))
        })
    }

    private fun setOwnedThemePreview(view: ImageView, theme: SavedBoothTheme) {
        val bitmap = savedThemeThumbnail(theme)
        view.setImageBitmap(bitmap)
        view.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: View) = Unit
            override fun onViewDetachedFromWindow(v: View) {
                view.setImageDrawable(null)
                bitmap?.takeUnless { it.isRecycled }?.recycle()
            }
        })
    }

    private fun buildCustomTemplateAdminPanel(): View {
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(4), 0, dp(8))
        }
        column.addView(buildSavedThemeAdminPanel(SavedBoothTheme.Mode.PHOTOBOOTH))
        column.addView(optionDescription("Upload a background, position the four photo windows, and rotate each frame used by the Admin template."))
        column.addView(LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(Button(this@MainActivity).apply {
                text = "Upload Background"
                styleActionButton(this, COLOR_CAMERA)
                setOnClickListener {
                    boothTemplate = PhotoLayoutComposer.BoothTemplate.CUSTOM
                    customTemplateBackgroundTemplate = null
                    customTemplateBackgroundLauncher.launch(arrayOf("image/*"))
                }
            }, LinearLayout.LayoutParams(0, dp(52), 1f).apply { marginEnd = dp(6) })
            addView(Button(this@MainActivity).apply {
                text = "Reset Frames"
                styleSecondaryButton(this, COLOR_ACCENT)
                setOnClickListener {
                    boothTemplate = PhotoLayoutComposer.BoothTemplate.CUSTOM
                    customTemplateFrames = PhotoLayoutComposer.CustomBoothTemplate.defaultFrames()
                    selectedCustomTemplateFrame = 0
                    refreshAdminScreen()
                }
            }, LinearLayout.LayoutParams(0, dp(52), 1f).apply { marginStart = dp(6) })
        })
        column.addView(TextView(this).apply {
            text = customTemplateBackgroundUri?.let { displayName(Uri.parse(it)) }
                ?: customTemplateBackgroundTemplate?.let { "Using ${it.displayName}" }
                ?: "No background uploaded yet"
            textSize = 13f
            setTextColor(COLOR_MUTED)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            gravity = Gravity.CENTER
            setPadding(dp(8), dp(10), dp(8), dp(12))
        })
        column.addView(sectionHint("CUSTOM FRAME ARRANGEMENT"))
        column.addView(optionDescription("Drag frames to move or resize them. Use the rotation control or twist with two fingers to rotate the selected frame."))
        column.addView(sectionHint("BACKGROUND LAYER"))
        column.addView(segmentedControl(
            options = listOf(false, true),
            selected = customTemplateBackgroundInFront,
            label = { inFront -> if (inFront) "In front" else "Behind photos" },
        ) { inFront ->
            boothTemplate = PhotoLayoutComposer.BoothTemplate.CUSTOM
            customTemplateBackgroundInFront = inFront
            refreshAdminScreen()
        })
        column.addView(optionDescription("Use In front for transparent PNG/GIF overlays so photos remain visible through transparent areas."))
        column.addView(sectionHint("EDIT TARGET"))
        column.addView(segmentedControl(
            options = TemplateEditTarget.entries,
            selected = templateEditTarget,
            label = { it.displayName },
        ) { target ->
            templateEditTarget = target
            refreshAdminScreen()
        })
        column.addView(segmentedControl(
            options = listOf(0, 1, 2, 3),
            selected = selectedCustomTemplateFrame,
            label = { "Frame ${it + 1}" },
        ) { index ->
            boothTemplate = PhotoLayoutComposer.BoothTemplate.CUSTOM
            selectedCustomTemplateFrame = index
            refreshAdminScreen()
        })

        var rotationSeekBar: SeekBar? = null
        var rotationValueView: TextView? = null
        val editorBackground = decodeCustomTemplateBackground(PREVIEW_LAYOUT_DPI)
        val editorView = CustomTemplateEditorView(
            context = this,
            backgroundBitmap = editorBackground,
            sampleBitmaps = createTemplateSampleBitmaps(),
            pageAspectRatio = templatePageAspectRatio(),
            frameRotationEnabled = true,
        ).apply {
            setEditorState(
                frames = customTemplateFrames,
                selectedFrame = selectedCustomTemplateFrame,
                backgroundPlacement = customTemplateBackgroundPlacement,
                backgroundInFront = customTemplateBackgroundInFront,
                stickers = customTemplateStickers,
                selectedStickerIndex = selectedCustomTemplateStickerIndex,
                editTarget = templateEditTarget,
                printOrientation = printOrientation,
                onFrameSelected = { index ->
                    selectedCustomTemplateFrame = index
                    val rotation = customTemplateFrames[index].rotationDegrees.roundToInt().coerceIn(-180, 180)
                    rotationValueView?.text = "${signedValue(rotation)} deg"
                    rotationSeekBar?.progress = rotation + 180
                },
                onFramesChanged = {
                    boothTemplate = PhotoLayoutComposer.BoothTemplate.CUSTOM
                    customTemplateFrames = it
                    val rotation = customTemplateFrames[selectedCustomTemplateFrame]
                        .rotationDegrees
                        .roundToInt()
                        .coerceIn(-180, 180)
                    rotationValueView?.text = "${signedValue(rotation)} deg"
                    rotationSeekBar?.progress = rotation + 180
                },
                onBackgroundChanged = {
                    boothTemplate = PhotoLayoutComposer.BoothTemplate.CUSTOM
                    customTemplateBackgroundPlacement = it
                },
                onStickersChanged = { stickers, selectedIndex ->
                    boothTemplate = PhotoLayoutComposer.BoothTemplate.CUSTOM
                    customTemplateStickers.clear()
                    customTemplateStickers += stickers
                    selectedCustomTemplateStickerIndex = selectedIndex
                },
            )
        }
        val selectedRotation = customTemplateFrames
            .getOrNull(selectedCustomTemplateFrame)
            ?.rotationDegrees
            ?.roundToInt()
            ?.coerceIn(-180, 180)
            ?: 0
        val rotationValue = TextView(this).apply {
            text = "${signedValue(selectedRotation)} deg"
            textSize = 14f
            setTextColor(COLOR_ACCENT)
            typeface = Typeface.DEFAULT_BOLD
        }
        val rotationSlider = SeekBar(this).apply {
            max = 360
            progress = selectedRotation + 180
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                    val rotation = progress - 180
                    rotationValue.text = "${signedValue(rotation)} deg"
                    if (!fromUser || selectedCustomTemplateFrame !in customTemplateFrames.indices) return
                    boothTemplate = PhotoLayoutComposer.BoothTemplate.CUSTOM
                    customTemplateFrames = customTemplateFrames.toMutableList().also { frames ->
                        frames[selectedCustomTemplateFrame] = frames[selectedCustomTemplateFrame].copy(
                            rotationDegrees = rotation.toFloat(),
                        )
                    }
                    editorView.updateFrames(customTemplateFrames, selectedCustomTemplateFrame)
                }

                override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
                override fun onStopTrackingTouch(seekBar: SeekBar?) = Unit
            })
        }
        rotationSeekBar = rotationSlider
        rotationValueView = rotationValue
        column.addView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(8), 0, dp(4))
            addView(LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                addView(TextView(this@MainActivity).apply {
                    text = "Frame rotation"
                    textSize = 15f
                    setTextColor(COLOR_TEXT)
                    typeface = Typeface.DEFAULT_BOLD
                }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                addView(rotationValue)
            })
            addView(rotationSlider, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(46)))
        })
        column.addView(FrameLayout(this).apply {
            addView(editorView, FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT,
            ))
            addView(LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                addView(editorOverlayButton("▦", "Choose existing template background") {
                    showExistingTemplateBackgroundDialog()
                }, LinearLayout.LayoutParams(dp(40), dp(40)).apply { marginEnd = dp(6) })
                addView(editorOverlayButton("✦", "Add background decoration") {
                    showBackgroundDecorationsDialog()
                }, LinearLayout.LayoutParams(dp(40), dp(40)))
            }, FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.TOP or Gravity.END,
            ).apply {
                topMargin = dp(10)
                marginEnd = dp(10)
            })
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(360)).apply {
            topMargin = dp(12)
            bottomMargin = dp(10)
        })

        return column
    }

    private fun buildReceiptboothAdminDecorPanel(): View = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        addView(sectionHint("STICKERS AND TEXT"))
        addView(LinearLayout(this@MainActivity).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(Button(this@MainActivity).apply {
                text = "Clear Stickers/Text"
                styleSecondaryButton(this, COLOR_CAMERA)
                isEnabled = receiptboothCustomStickers.isNotEmpty()
                setOnClickListener {
                    rememberReceiptboothLayoutEdit()
                    receiptboothCustomStickers.clear()
                    selectedReceiptboothCustomStickerIndex = -1
                    refreshAdminScreen()
                }
            }, LinearLayout.LayoutParams(0, dp(46), 1f))
        })
        val textInput = EditText(this@MainActivity).apply {
            hint = "Add text"
            textSize = 15f
            setSingleLine(true)
            maxLines = 1
            setTextColor(COLOR_TEXT)
            setHintTextColor(COLOR_MUTED)
            background = roundedDrawable(COLOR_PANEL, 8, COLOR_BORDER)
            setPadding(dp(12), 0, dp(12), 0)
        }
        addView(segmentedControl(
            options = RECEIPT_TEXT_COLORS.toList(),
            selected = receiptboothCustomTextColor,
            label = { color -> receiptTextColorLabel(color) },
        ) { color ->
            rememberReceiptboothLayoutEdit()
            receiptboothCustomTextColor = color
            refreshAdminScreen()
        })
        addView(LinearLayout(this@MainActivity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(textInput, LinearLayout.LayoutParams(0, dp(50), 1f).apply { marginEnd = dp(8) })
            addView(Button(this@MainActivity).apply {
                text = "Add"
                styleActionButton(this, COLOR_ACCENT)
                setOnClickListener {
                    val value = textInput.text?.toString()?.trim().orEmpty()
                    if (value.isBlank()) return@setOnClickListener
                    rememberReceiptboothLayoutEdit()
                    receiptboothCustomStickers += PhotoboothSticker(
                        text = value,
                        color = receiptboothCustomTextColor,
                        centerX = 0.5f,
                        centerY = 0.5f,
                        sizeFraction = 0.10f,
                        rotationDegrees = 0f,
                    )
                    selectedReceiptboothCustomStickerIndex = receiptboothCustomStickers.lastIndex
                    receiptboothTemplateEditTarget = TemplateEditTarget.BACKGROUND
                    receiptboothLockAdminTemplate = true
                    refreshAdminScreen()
                }
            }, LinearLayout.LayoutParams(dp(84), dp(50)))
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(10)
            bottomMargin = dp(10)
        })
        addView(Button(this@MainActivity).apply {
            text = "Add Cute Icons"
            styleSecondaryButton(this, COLOR_ACCENT)
            setOnClickListener { showReceiptboothCuteIconsDialog() }
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(50)))
    }

    private fun showReceiptboothCuteIconsDialog() {
        val dialog = AlertDialog.Builder(this)
            .setTitle("Receipt Cute Icons")
            .setNegativeButton("Cancel", null)
            .create()
        val content = ScrollView(this).apply {
            setPadding(dp(14), dp(8), dp(14), dp(12))
            addView(receiptboothCuteIconPalette {
                dialog.dismiss()
            })
        }
        dialog.setView(content)
        dialog.show()
    }

    private fun receiptboothCuteIconPalette(onSelection: () -> Unit = {}): View = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        val groups = listOf(
            PhotoboothStickerGroup.CUTE_STICKERS to CUTE_STICKER_OPTIONS,
            PhotoboothStickerGroup.HALLOWEEN_STICKERS to HALLOWEEN_STICKER_OPTIONS,
            PhotoboothStickerGroup.CUTE_EYE_STICKERS to CUTE_EYE_STICKER_OPTIONS,
        )
        groups.forEach { (group, stickers) ->
            addView(sectionHint(group.displayName))
            stickers.chunked(5).forEach { rowItems ->
                addView(LinearLayout(this@MainActivity).apply {
                    orientation = LinearLayout.HORIZONTAL
                    rowItems.forEachIndexed { index, sticker ->
                        addView(ImageView(this@MainActivity).apply {
                            contentDescription = sticker.label
                            setImageResource(sticker.drawableResId)
                            background = roundedDrawable(COLOR_SURFACE, 8, COLOR_BORDER)
                            setPadding(dp(6), dp(6), dp(6), dp(6))
                            scaleType = ImageView.ScaleType.FIT_CENTER
                            setOnClickListener {
                                rememberReceiptboothLayoutEdit()
                                receiptboothCustomStickers += PhotoboothSticker(
                                    text = sticker.label,
                                    color = Color.WHITE,
                                    drawableResId = sticker.drawableResId,
                                    centerX = 0.5f,
                                    centerY = 0.5f,
                                    sizeFraction = 0.18f,
                                    rotationDegrees = 0f,
                                )
                                selectedReceiptboothCustomStickerIndex = receiptboothCustomStickers.lastIndex
                                receiptboothTemplateEditTarget = TemplateEditTarget.BACKGROUND
                                receiptboothLockAdminTemplate = true
                                onSelection()
                                refreshAdminScreen()
                            }
                        }, LinearLayout.LayoutParams(0, dp(60), 1f).apply {
                            if (index > 0) marginStart = dp(4)
                            if (index < rowItems.lastIndex) marginEnd = dp(4)
                        })
                    }
                    repeat(5 - rowItems.size) {
                        addView(View(this@MainActivity), LinearLayout.LayoutParams(0, dp(60), 1f))
                    }
                }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(60)).apply {
                    topMargin = dp(5)
                })
            }
        }
    }

    private fun setReceiptboothCustomFrameCount(count: Int) {
        val safeCount = count.coerceIn(1, MAX_RECEIPTBOOTH_CUSTOM_FRAMES)
        receiptboothCustomFrames = receiptboothCustomBackgroundDesign?.let { design ->
            receiptboothDesignCustomFrames(design, safeCount)
        } ?: defaultReceiptboothCustomFrames(safeCount)
        selectedReceiptboothCustomFrame = selectedReceiptboothCustomFrame.coerceIn(0, receiptboothCustomFrames.lastIndex)
    }

    private fun receiptboothDesignCustomFrames(
        design: ReceiptboothDesignTemplate,
        count: Int,
    ): List<PhotoLayoutComposer.PhotoFrame> {
        val pageWidth = 1_000
        val pageHeight = (pageWidth * RECEIPT_DESIGN_HEIGHT.toFloat() / RECEIPT_DESIGN_WIDTH).roundToInt()
        val photoArea = RectF(
            design.photoLeft * pageWidth,
            design.photoTop * pageHeight,
            design.photoRight * pageWidth,
            design.photoBottom * pageHeight,
        )
        return receiptboothDesignPhotoSlots(count, photoArea, pageWidth).map { rect ->
            PhotoLayoutComposer.PhotoFrame(
                left = rect.left / pageWidth,
                top = rect.top / pageHeight,
                width = rect.width() / pageWidth,
                height = rect.height() / pageHeight,
            )
        }
    }

    private fun receiptTemplateTextFields(design: ReceiptboothDesignTemplate): List<ReceiptTemplateTextField> =
        when (design) {
            ReceiptboothDesignTemplate.SUPER_SNAP -> listOf(
                ReceiptTemplateTextField("tagline", "Hero tagline", "EVERY HERO HAS A MOMENT", 0.20f, 0.270f, 0.82f, 0.315f, 2),
                ReceiptTemplateTextField("feature", "Feature headline", "THE RISE OF A NEW ICON", 0.045f, 0.795f, 0.955f, 0.892f, 3),
                ReceiptTemplateTextField("starring", "Starring line", "STARRING: YOU", 0.285f, 0.885f, 0.755f, 0.925f, 2),
                ReceiptTemplateTextField("inside", "Inside caption", "INSIDE: ONE UNFORGETTABLE MOMENT", 0.060f, 0.925f, 0.720f, 0.960f, 2),
            )
            ReceiptboothDesignTemplate.SNAP_HERO -> listOf(
                ReceiptTemplateTextField("title", "Card title", "SNAP HERO", 0.105f, 0.047f, 0.755f, 0.125f, 2),
                ReceiptTemplateTextField("skill_one", "First skill", "SMILE BURST", 0.320f, 0.607f, 0.735f, 0.654f, 2),
                ReceiptTemplateTextField("skill_two", "Second skill", "PERFECT POSE", 0.320f, 0.694f, 0.765f, 0.744f, 2),
                ReceiptTemplateTextField("footer", "Card footer", "YOUR MOMENT. YOUR SUPERPOWER.", 0.135f, 0.912f, 0.660f, 0.951f, 2, ReceiptTemplateTextStyle.MONO_BOLD),
            )
            ReceiptboothDesignTemplate.PHOTOTAGS_TIMES -> listOf(
                ReceiptTemplateTextField("masthead", "Newspaper name", "THE PHOTOTAGS TIMES", 0.055f, 0.020f, 0.950f, 0.084f, 2, ReceiptTemplateTextStyle.SERIF_BOLD),
                ReceiptTemplateTextField("headline", "Main headline", "LOCAL STAR\nSTEALS THE SPOTLIGHT", 0.045f, 0.123f, 0.955f, 0.334f, 4, ReceiptTemplateTextStyle.SERIF_BOLD),
                ReceiptTemplateTextField("subtitle", "Headline subtitle", "One photo. A front-page moment.", 0.052f, 0.337f, 0.948f, 0.374f, 2, ReceiptTemplateTextStyle.SERIF_BOLD),
                ReceiptTemplateTextField("footer", "Bottom headline", "YOU MADE THE FRONT PAGE!", 0.055f, 0.909f, 0.945f, 0.958f, 2, ReceiptTemplateTextStyle.SERIF_BOLD),
            )
            ReceiptboothDesignTemplate.WANTED -> listOf(
                ReceiptTemplateTextField("title", "Poster title", "WANTED", 0.060f, 0.064f, 0.940f, 0.195f, 2, ReceiptTemplateTextStyle.SERIF_BOLD),
                ReceiptTemplateTextField("subtitle", "Wanted reason", "FOR LOOKING THIS GOOD", 0.075f, 0.204f, 0.925f, 0.255f, 2, ReceiptTemplateTextStyle.SERIF_BOLD),
                ReceiptTemplateTextField("verdict", "Verdict", "DEAD OR FABULOUS", 0.065f, 0.737f, 0.935f, 0.817f, 2, ReceiptTemplateTextStyle.SERIF_BOLD),
                ReceiptTemplateTextField("reward", "Reward", "REWARD $10,000", 0.065f, 0.820f, 0.935f, 0.895f, 2, ReceiptTemplateTextStyle.SERIF_BOLD),
            )
            ReceiptboothDesignTemplate.FASHION -> listOf(
                ReceiptTemplateTextField("masthead", "Magazine name", "PHOTOTAGS", 0.060f, 0.025f, 0.940f, 0.148f, 2, ReceiptTemplateTextStyle.SERIF_BOLD),
                ReceiptTemplateTextField("cover_line", "Cover line", "YOUR MOMENT. YOUR COVER.", 0.330f, 0.182f, 0.665f, 0.232f, 3, ReceiptTemplateTextStyle.SERIF_BOLD),
                ReceiptTemplateTextField("headline", "Main headline", "THE EVERYDAY\nICON", 0.070f, 0.764f, 0.930f, 0.910f, 3, ReceiptTemplateTextStyle.SERIF_BOLD),
                ReceiptTemplateTextField("footer", "Footer caption", "ONE FRAME. A WHOLE STORY.\nPRINTED WITH PHOTOTAGS", 0.065f, 0.925f, 0.650f, 0.980f, 3, ReceiptTemplateTextStyle.SERIF_BOLD),
            )
            ReceiptboothDesignTemplate.IRON_THRONE -> listOf(
                ReceiptTemplateTextField("brand", "Top brand", "PHOTOTAGS", 0.250f, 0.008f, 0.750f, 0.030f, 1, ReceiptTemplateTextStyle.SERIF_BOLD),
                ReceiptTemplateTextField("title", "Main title", "GAME OF\nTHRONES", 0.215f, 0.042f, 0.785f, 0.125f, 2, ReceiptTemplateTextStyle.SERIF_BOLD),
                ReceiptTemplateTextField("subtitle", "Subtitle", "CLAIM YOUR THRONE", 0.170f, 0.132f, 0.830f, 0.158f, 1, ReceiptTemplateTextStyle.SERIF_BOLD),
                ReceiptTemplateTextField("headline", "Main headline", "QUEEN OF THE MOMENT", 0.030f, 0.717f, 0.970f, 0.770f, 2, ReceiptTemplateTextStyle.SERIF_BOLD),
                ReceiptTemplateTextField("banner", "Banner text", "LONG MAY YOU REIGN", 0.185f, 0.782f, 0.815f, 0.812f, 1, ReceiptTemplateTextStyle.SERIF_BOLD),
                ReceiptTemplateTextField("footer", "Footer", "WINTER IS COMING.\nMEMORIES ARE FOREVER.", 0.185f, 0.930f, 0.815f, 0.962f, 2, ReceiptTemplateTextStyle.SERIF_BOLD),
                ReceiptTemplateTextField("credit", "Credit", "CAPTURED BY PHOTOTAGS", 0.240f, 0.980f, 0.760f, 0.994f, 1, ReceiptTemplateTextStyle.SERIF_BOLD),
            )
            ReceiptboothDesignTemplate.STAR_JEDI -> listOf(
                ReceiptTemplateTextField("brand", "Top brand", "PHOTOTAGS", 0.300f, 0.010f, 0.700f, 0.030f, 1),
                ReceiptTemplateTextField("title", "Main title", "STAR\nWARS", 0.160f, 0.050f, 0.840f, 0.145f, 2),
                ReceiptTemplateTextField("subtitle", "Subtitle", "A GALACTIC PHOTO ADVENTURE", 0.120f, 0.165f, 0.880f, 0.190f, 1, ReceiptTemplateTextStyle.MONO_BOLD),
                ReceiptTemplateTextField("headline", "Main headline", "THE FORCE IS STRONG\nWITH THIS ONE", 0.035f, 0.657f, 0.965f, 0.755f, 2),
                ReceiptTemplateTextField("banner", "Banner text", "JEDI IN TRAINING", 0.210f, 0.775f, 0.790f, 0.805f, 1, ReceiptTemplateTextStyle.MONO_BOLD),
                ReceiptTemplateTextField("footer", "Footer", "MAY THE FORCE BE WITH YOU", 0.070f, 0.931f, 0.930f, 0.970f, 1),
            )
            ReceiptboothDesignTemplate.HUNTERS_GUILD -> listOf(
                ReceiptTemplateTextField("brand", "Top brand", "PHOTOTAGS", 0.285f, 0.008f, 0.715f, 0.030f, 1, ReceiptTemplateTextStyle.SERIF_BOLD),
                ReceiptTemplateTextField("title", "Main title", "HUNTER'S\nGUILD", 0.185f, 0.030f, 0.815f, 0.130f, 2, ReceiptTemplateTextStyle.SERIF_BOLD),
                ReceiptTemplateTextField("quest", "Quest line", "QUEST ACCEPTED", 0.185f, 0.150f, 0.815f, 0.180f, 1, ReceiptTemplateTextStyle.SERIF_BOLD),
                ReceiptTemplateTextField("headline", "Main headline", "MASTER OF THE HUNT", 0.070f, 0.650f, 0.930f, 0.705f, 1, ReceiptTemplateTextStyle.SERIF_BOLD),
                ReceiptTemplateTextField("mission", "Mission", "MISSION: CAPTURE THE MOMENT", 0.150f, 0.722f, 0.850f, 0.750f, 1, ReceiptTemplateTextStyle.SERIF_BOLD),
                ReceiptTemplateTextField("quest_type", "Quest type", "QUEST TYPE:   PHOTO HUNT", 0.200f, 0.770f, 0.800f, 0.794f, 1, ReceiptTemplateTextStyle.SERIF_BOLD),
                ReceiptTemplateTextField("reward", "Reward", "REWARD:   EPIC MEMORIES", 0.200f, 0.810f, 0.800f, 0.834f, 1, ReceiptTemplateTextStyle.SERIF_BOLD),
                ReceiptTemplateTextField("footer", "Footer", "HUNT. SNAP. REPEAT.", 0.155f, 0.940f, 0.845f, 0.970f, 1, ReceiptTemplateTextStyle.SERIF_BOLD),
            )
            ReceiptboothDesignTemplate.CAPTAIN_SNAP -> listOf(
                ReceiptTemplateTextField("title", "Poster title", "WANTED", 0.050f, 0.040f, 0.950f, 0.165f, 1, ReceiptTemplateTextStyle.SERIF_BOLD),
                ReceiptTemplateTextField("subtitle", "Subtitle", "DEAD OR ALIVE", 0.180f, 0.173f, 0.820f, 0.215f, 1, ReceiptTemplateTextStyle.SERIF_BOLD),
                ReceiptTemplateTextField("name", "Name", "CAPTAIN SNAP", 0.055f, 0.705f, 0.945f, 0.775f, 1, ReceiptTemplateTextStyle.SERIF_BOLD),
                ReceiptTemplateTextField("reward", "Reward", "$1,000,000,000", 0.070f, 0.790f, 0.930f, 0.860f, 1, ReceiptTemplateTextStyle.SERIF_BOLD),
                ReceiptTemplateTextField("crew", "Crew", "PHOTOTAGS PIRATE CREW", 0.210f, 0.870f, 0.790f, 0.895f, 1, ReceiptTemplateTextStyle.SERIF_BOLD),
                ReceiptTemplateTextField("footer", "Footer", "MARINE", 0.230f, 0.925f, 0.770f, 0.968f, 1, ReceiptTemplateTextStyle.SERIF_BOLD),
            )
            ReceiptboothDesignTemplate.WIZARDING_WORLD -> listOf(
                ReceiptTemplateTextField("brand", "Top brand", "PHOTOTAGS", 0.240f, 0.010f, 0.760f, 0.032f, 1, ReceiptTemplateTextStyle.SERIF_BOLD),
                ReceiptTemplateTextField("title", "Main title", "THE\nWIZARDING\nWORLD", 0.255f, 0.040f, 0.745f, 0.155f, 3, ReceiptTemplateTextStyle.SERIF_BOLD),
                ReceiptTemplateTextField("subtitle", "Subtitle", "HOGWARTS  CLASS OF MAGIC", 0.180f, 0.170f, 0.820f, 0.195f, 1, ReceiptTemplateTextStyle.SERIF_BOLD),
                ReceiptTemplateTextField("headline", "Main headline", "MAGIC LOOKS GOOD ON YOU", 0.065f, 0.686f, 0.935f, 0.735f, 1, ReceiptTemplateTextStyle.SERIF_BOLD),
                ReceiptTemplateTextField("banner", "Banner text", "MISCHIEF MANAGED", 0.245f, 0.756f, 0.755f, 0.786f, 1, ReceiptTemplateTextStyle.SERIF_BOLD),
                ReceiptTemplateTextField("platform", "Ticket title", "PLATFORM 9 3/4", 0.230f, 0.920f, 0.770f, 0.952f, 1, ReceiptTemplateTextStyle.SERIF_BOLD),
                ReceiptTemplateTextField("ticket", "Ticket subtitle", "ADMIT ONE WIZARD", 0.275f, 0.958f, 0.725f, 0.980f, 1, ReceiptTemplateTextStyle.SERIF_BOLD),
            )
            ReceiptboothDesignTemplate.I_WANT_YOU -> listOf(
                ReceiptTemplateTextField("brand", "Top brand", "PHOTOTAGS", 0.315f, 0.024f, 0.685f, 0.050f, 1),
                ReceiptTemplateTextField("title", "Main title", "I WANT YOU!", 0.035f, 0.060f, 0.965f, 0.145f, 1, ReceiptTemplateTextStyle.SERIF_BOLD),
                ReceiptTemplateTextField("headline", "Callout", "FOR THE PHOTO!", 0.040f, 0.773f, 0.960f, 0.848f, 1, ReceiptTemplateTextStyle.SERIF_BOLD),
                ReceiptTemplateTextField("banner", "Banner text", "REPORT FOR SNAP DUTY", 0.075f, 0.868f, 0.925f, 0.905f, 1, ReceiptTemplateTextStyle.SERIF_BOLD),
                ReceiptTemplateTextField("mission", "Mission", "MISSION: MAKE MEMORIES", 0.220f, 0.930f, 0.780f, 0.955f, 1, ReceiptTemplateTextStyle.MONO_BOLD),
                ReceiptTemplateTextField("credit", "Credit", "CAPTURED BY PHOTOTAGS", 0.275f, 0.963f, 0.725f, 0.982f, 1, ReceiptTemplateTextStyle.MONO_BOLD),
            )
            ReceiptboothDesignTemplate.VOTE_FOR_ME -> listOf(
                ReceiptTemplateTextField("brand", "Top brand", "PHOTOTAGS", 0.305f, 0.012f, 0.695f, 0.040f, 1),
                ReceiptTemplateTextField("title", "Main title", "VOTE\nFOR ME!", 0.035f, 0.050f, 0.965f, 0.235f, 2, ReceiptTemplateTextStyle.SERIF_BOLD),
                ReceiptTemplateTextField("name", "Candidate name", "JUAN DELA CRUZ", 0.040f, 0.780f, 0.960f, 0.842f, 1, ReceiptTemplateTextStyle.SERIF_BOLD),
                ReceiptTemplateTextField("banner", "Banner text", "YOUR NEXT FAVORITE", 0.160f, 0.862f, 0.840f, 0.895f, 1),
                ReceiptTemplateTextField("slogan", "Slogan", "MORE SMILES. MORE MEMORIES.", 0.045f, 0.912f, 0.955f, 0.948f, 1),
                ReceiptTemplateTextField("footer", "Footer", "CAMPAIGN FOR GOOD VIBES", 0.250f, 0.966f, 0.750f, 0.982f, 1, ReceiptTemplateTextStyle.MONO_BOLD),
            )
        }

    private fun receiptTemplateTextKey(design: ReceiptboothDesignTemplate, field: ReceiptTemplateTextField): String =
        "${design.name}:${field.id}"

    private fun receiptboothCustomCanvasHeight(
        width: Int,
        design: ReceiptboothDesignTemplate? = receiptboothCustomBackgroundDesign,
    ): Int = if (design != null) {
        (width * RECEIPT_DESIGN_HEIGHT.toFloat() / RECEIPT_DESIGN_WIDTH).roundToInt()
    } else {
        RECEIPTBOOTH_CANVAS_HEIGHT
    }

    private fun receiptboothLayoutSnapshot(): ReceiptboothLayoutSnapshot =
        ReceiptboothLayoutSnapshot(
            backgroundUri = receiptboothCustomBackgroundUri,
            backgroundDesign = receiptboothCustomBackgroundDesign,
            frames = receiptboothCustomFrames.toList(),
            backgroundPlacement = receiptboothCustomBackgroundPlacement,
            backgroundInFront = receiptboothCustomBackgroundInFront,
            stickers = receiptboothCustomStickers.toList(),
            textColor = receiptboothCustomTextColor,
            templateTextOverrides = receiptboothTemplateTextOverrides.toMap(),
            selectedFrame = selectedReceiptboothCustomFrame,
            selectedStickerIndex = selectedReceiptboothCustomStickerIndex,
            editTarget = receiptboothTemplateEditTarget,
        )

    private fun rememberReceiptboothLayoutEdit() {
        receiptboothUndoStack += receiptboothLayoutSnapshot()
        if (receiptboothUndoStack.size > RECEIPTBOOTH_UNDO_LIMIT) {
            receiptboothUndoStack.removeAt(0)
        }
        receiptboothRedoStack.clear()
    }

    private fun restoreReceiptboothLayout(snapshot: ReceiptboothLayoutSnapshot) {
        receiptboothCustomBackgroundUri = snapshot.backgroundUri
        receiptboothCustomBackgroundDesign = snapshot.backgroundDesign
        receiptboothCustomFrames = snapshot.frames.ifEmpty { defaultReceiptboothCustomFrames(1) }
        receiptboothCustomBackgroundPlacement = snapshot.backgroundPlacement
        receiptboothCustomBackgroundInFront = snapshot.backgroundInFront
        receiptboothCustomStickers.clear()
        receiptboothCustomStickers += snapshot.stickers
        receiptboothCustomTextColor = snapshot.textColor
        receiptboothTemplateTextOverrides.clear()
        receiptboothTemplateTextOverrides += snapshot.templateTextOverrides
        selectedReceiptboothCustomFrame = snapshot.selectedFrame.coerceIn(0, receiptboothCustomFrames.lastIndex)
        selectedReceiptboothCustomStickerIndex = snapshot.selectedStickerIndex.coerceIn(-1, receiptboothCustomStickers.lastIndex)
        receiptboothTemplateEditTarget = snapshot.editTarget
    }

    private fun undoReceiptboothLayoutEdit() {
        val snapshot = receiptboothUndoStack.removeLastOrNull() ?: return
        receiptboothRedoStack += receiptboothLayoutSnapshot()
        restoreReceiptboothLayout(snapshot)
        refreshAdminScreen()
    }

    private fun redoReceiptboothLayoutEdit() {
        val snapshot = receiptboothRedoStack.removeLastOrNull() ?: return
        receiptboothUndoStack += receiptboothLayoutSnapshot()
        restoreReceiptboothLayout(snapshot)
        refreshAdminScreen()
    }

    private fun decodeReceiptboothCustomBackground(): Bitmap? {
        receiptboothCustomBackgroundDesign?.let { design ->
            return decodeReceiptboothDesignBackground(design, receiptboothTemplateTextOverrides)
        }
        val uri = receiptboothCustomBackgroundUri?.let(Uri::parse) ?: return null
        return runCatching {
            decodeBitmap(uri, activePrinter.thermalPrintWidthDots(), RECEIPTBOOTH_CANVAS_HEIGHT)
        }.getOrNull()
    }

    private fun decodeReceiptboothDesignBackground(
        design: ReceiptboothDesignTemplate,
        textOverrides: Map<String, String>,
        brandingName: String? = receiptboothBrandName(),
    ): Bitmap? {
        val source = BitmapFactory.decodeResource(resources, design.drawableResId) ?: return null
        val bitmap = source.copy(Bitmap.Config.ARGB_8888, true)
        source.recycle()
        val canvas = Canvas(bitmap)
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.WHITE
        }
        canvas.drawRect(
            design.photoLeft * bitmap.width,
            design.photoTop * bitmap.height,
            design.photoRight * bitmap.width,
            design.photoBottom * bitmap.height,
            fillPaint,
        )
        receiptTemplateTextFields(design).forEach { field ->
            val value = textOverrides[receiptTemplateTextKey(design, field)] ?: field.defaultText
            val region = if (value == field.defaultText && ReceiptTemplateBranding.text(value, brandingName) != value) {
                ReceiptTemplateBranding.regions[design.name]?.firstOrNull { it.fieldId == field.id }
            } else null
            val rect = RectF(
                (region?.left ?: field.left) * bitmap.width,
                (region?.top ?: field.top) * bitmap.height,
                (region?.right ?: field.right) * bitmap.width,
                (region?.bottom ?: field.bottom) * bitmap.height,
            )
            canvas.drawRect(rect, fillPaint)
            val sourceText = region?.original ?: value
            val branded = ReceiptTemplateBranding.text(sourceText, brandingName)
            val renderField = if (region != null) field.copy(maxLines = 1) else field
            drawReceiptTemplateText(canvas, rect, branded, renderField, clipToBounds = branded != sourceText)
        }
        drawReceiptTemplateBranding(canvas, design, brandingName,
            receiptTemplateTextFields(design).map { it.id }.toSet())
        return bitmap
    }

    private fun receiptboothBrandName(): String? =
        ReceiptTemplateBranding.companyName(receiptboothUseBrandingName, landingBusinessName)

    private fun drawReceiptTemplateBranding(
        canvas: Canvas,
        design: ReceiptboothDesignTemplate,
        brandingName: String?,
        coveredFields: Set<String> = emptySet(),
    ) {
        if (brandingName.isNullOrBlank()) return
        val fill = Paint().apply { color = Color.WHITE }
        ReceiptTemplateBranding.regions[design.name].orEmpty().forEach { region ->
            if (region.fieldId in coveredFields) return@forEach
            val rect = RectF(region.left * canvas.width, region.top * canvas.height,
                region.right * canvas.width, region.bottom * canvas.height)
            val field = ReceiptTemplateTextField(region.fieldId, "Brand", region.original,
                region.left, region.top, region.right, region.bottom, 1,
                ReceiptTemplateTextStyle.valueOf(region.style.name))
            canvas.drawRect(rect, fill)
            drawReceiptTemplateText(canvas, rect, ReceiptTemplateBranding.text(region.original, brandingName),
                field, clipToBounds = true)
        }
    }

    private fun decodeReceiptboothBrandedArtwork(design: ReceiptboothDesignTemplate, brandingName: String?): Bitmap? {
        val bitmap = BitmapFactory.decodeResource(resources, design.drawableResId, BitmapFactory.Options().apply {
            inMutable = !brandingName.isNullOrBlank()
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }) ?: return null
        if (!brandingName.isNullOrBlank()) drawReceiptTemplateBranding(Canvas(bitmap), design, brandingName)
        return bitmap
    }

    private fun setReceiptboothDesignThumbnail(view: ImageView, design: ReceiptboothDesignTemplate) {
        val name = receiptboothBrandName()
        if (name == null) { view.setImageResource(design.drawableResId); return }
        val artwork = decodeReceiptboothBrandedArtwork(design, name) ?: return
        val width = minOf(240, artwork.width)
        val thumbnail = Bitmap.createScaledBitmap(artwork, width,
            (artwork.height * width.toFloat() / artwork.width).roundToInt(), true)
        if (thumbnail !== artwork) artwork.recycle()
        view.setImageBitmap(thumbnail)
    }

    private fun drawReceiptTemplateText(
        canvas: Canvas,
        rect: RectF,
        value: String,
        field: ReceiptTemplateTextField,
        clipToBounds: Boolean = false,
    ) {
        if (value.isEmpty() || rect.width() <= 1f || rect.height() <= 1f) return
        val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textAlign = Paint.Align.LEFT
            typeface = when (field.style) {
                ReceiptTemplateTextStyle.SANS_BOLD -> Typeface.create("sans-serif-condensed", Typeface.BOLD)
                ReceiptTemplateTextStyle.SERIF_BOLD -> Typeface.create(Typeface.SERIF, Typeface.BOLD)
                ReceiptTemplateTextStyle.MONO_BOLD -> Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            }
        }
        val width = rect.width().roundToInt().coerceAtLeast(1)
        val minimumSize = if (clipToBounds) 0.5f else 6f
        var textSize = (rect.height() * if (field.maxLines == 1) 0.72f else 0.58f).coerceAtLeast(minimumSize)
        var layout: StaticLayout
        while (true) {
            textPaint.textSize = textSize
            layout = StaticLayout.Builder.obtain(value, 0, value.length, textPaint, width)
                .setAlignment(Layout.Alignment.ALIGN_CENTER)
                .setIncludePad(false)
                .setMaxLines(field.maxLines)
                .build()
            val complete = layout.lineCount > 0 && layout.getLineEnd(layout.lineCount - 1) >= value.length
            val fitsWidth = !clipToBounds || (0 until layout.lineCount).all { layout.getLineWidth(it) <= rect.width() }
            if ((complete && fitsWidth && layout.height <= rect.height()) || textSize <= minimumSize) break
            textSize = if (clipToBounds) (textSize - 1f).coerceAtLeast(minimumSize) else textSize - 1f
        }
        val saveCount = canvas.save()
        if (clipToBounds) canvas.clipRect(rect)
        canvas.translate(rect.left, rect.top + ((rect.height() - layout.height) / 2f).coerceAtLeast(0f))
        layout.draw(canvas)
        canvas.restoreToCount(saveCount)
    }

    private fun percentAdjustmentControl(
        label: String,
        value: Int,
        min: Int,
        max: Int,
        onChange: (Int) -> Unit,
    ): View {
        val valueView = TextView(this).apply {
            text = "$value%"
            textSize = 14f
            setTextColor(COLOR_ACCENT)
            typeface = Typeface.DEFAULT_BOLD
        }
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(4), 0, dp(6))
            addView(LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                addView(TextView(this@MainActivity).apply {
                    text = label
                    textSize = 15f
                    setTextColor(COLOR_TEXT)
                    typeface = Typeface.DEFAULT_BOLD
                }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                addView(valueView)
            })
            addView(SeekBar(this@MainActivity).apply {
                this.max = max - min
                progress = value.coerceIn(min, max) - min
                setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                        val adjusted = progress + min
                        valueView.text = "$adjusted%"
                        if (fromUser) onChange(adjusted)
                    }

                    override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
                    override fun onStopTrackingTouch(seekBar: SeekBar?) = refreshAdminScreen()
                })
            }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(42)))
        }
    }

    private fun inchOffsetAdjustmentControl(
        label: String,
        valueHundredths: Int,
        onChange: (Int) -> Unit,
    ): View {
        val safeValue = valueHundredths.coerceIn(MIN_EPSON_OFFSET_HUNDREDTHS, MAX_EPSON_OFFSET_HUNDREDTHS)
        val valueView = TextView(this).apply {
            text = signedInches(safeValue)
            textSize = 14f
            setTextColor(COLOR_ACCENT)
            typeface = Typeface.DEFAULT_BOLD
        }
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(4), 0, dp(6))
            addView(LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                addView(TextView(this@MainActivity).apply {
                    text = label
                    textSize = 15f
                    setTextColor(COLOR_TEXT)
                    typeface = Typeface.DEFAULT_BOLD
                }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                addView(valueView)
            })
            addView(SeekBar(this@MainActivity).apply {
                max = MAX_EPSON_OFFSET_HUNDREDTHS - MIN_EPSON_OFFSET_HUNDREDTHS
                progress = safeValue - MIN_EPSON_OFFSET_HUNDREDTHS
                setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                        val adjusted = progress + MIN_EPSON_OFFSET_HUNDREDTHS
                        valueView.text = signedInches(adjusted)
                        if (fromUser) onChange(adjusted)
                    }

                    override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
                    override fun onStopTrackingTouch(seekBar: SeekBar?) = refreshAdminScreen()
                })
            }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(42)))
        }
    }

    private fun landingTextColorSelector(
        title: String,
        selectedColor: Int,
        onSelected: (Int) -> Unit,
    ): View = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(17), dp(14), dp(17), dp(16))
        background = roundedDrawable(COLOR_SURFACE, 8, COLOR_BORDER)
        addView(TextView(this@MainActivity).apply {
            text = title
            textSize = 16f
            setTextColor(COLOR_TEXT)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            includeFontPadding = false
        })
        addView(LinearLayout(this@MainActivity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(0, dp(12), 0, 0)
            LANDING_TEXT_COLORS.forEachIndexed { index, color ->
                addView(landingTextColorSwatch(color, selectedColor == color) {
                    onSelected(color)
                }, LinearLayout.LayoutParams(0, dp(56), 1f).apply {
                    if (index > 0) marginStart = dp(4)
                    if (index < LANDING_TEXT_COLORS.lastIndex) marginEnd = dp(4)
                })
            }
        })
    }.also { view ->
        view.layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = dp(10)
        }
    }

    private fun landingTextColorSwatch(color: Int, selected: Boolean, onClick: () -> Unit): View =
        LinearLayout(this).apply {
            gravity = Gravity.CENTER
            contentDescription = landingTextColorLabel(color)
            background = premiumButtonBackground(
                fillColor = if (selected) COLOR_SELECTED_SURFACE else COLOR_PANEL,
                strokeColor = if (selected) COLOR_ACCENT else COLOR_BORDER,
                rippleColor = COLOR_RIPPLE_DARK,
            )
            addView(View(this@MainActivity).apply {
                background = roundedDrawable(color, 999, if (color == Color.WHITE) COLOR_BORDER else null)
            }, LinearLayout.LayoutParams(dp(30), dp(30)))
            setOnClickListener { onClick() }
        }

    private fun landingTextColorLabel(color: Int): String = when (color) {
        Color.WHITE -> "White"
        Color.BLACK -> "Black"
        DEFAULT_LANDING_TAGLINE_COLOR -> "Soft Gray"
        COLOR_ACCENT_LIGHT -> "Blue"
        COLOR_CAMERA -> "Pink"
        COLOR_PRINT -> "Green"
        COLOR_ACCENT -> "Deep Blue"
        else -> "Custom"
    }

    private fun editorOverlayButton(label: String, description: String, onClick: () -> Unit): TextView =
        TextView(this).apply {
            text = label
            contentDescription = description
            textSize = 19f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            background = roundedDrawable(Color.argb(118, 0, 0, 0), 999, Color.argb(96, 255, 255, 255))
            elevation = dp(4).toFloat()
            setOnClickListener { onClick() }
        }

    private fun showExistingTemplateBackgroundDialog() {
        val dialog = AlertDialog.Builder(this)
            .setTitle("Existing Template Background")
            .setNegativeButton("Cancel", null)
            .create()
        val content = ScrollView(this).apply {
            setPadding(dp(14), dp(8), dp(14), dp(12))
            addView(adminExistingTemplateBackgroundMenu {
                dialog.dismiss()
            })
        }
        dialog.setView(content)
        dialog.show()
    }

    private fun showExistingReceiptTemplateBackgroundDialog() {
        val dialog = AlertDialog.Builder(this)
            .setTitle("Built-in Receipt Template")
            .setNegativeButton("Cancel", null)
            .create()
        val content = ScrollView(this).apply {
            setPadding(dp(14), dp(8), dp(14), dp(12))
            addView(adminExistingReceiptTemplateBackgroundMenu {
                dialog.dismiss()
            })
        }
        dialog.setView(content)
        dialog.show()
    }

    private fun adminExistingReceiptTemplateBackgroundMenu(onSelection: () -> Unit = {}): View =
        LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            ReceiptboothDesignTemplate.entries.chunked(2).forEachIndexed { rowIndex, rowItems ->
                addView(LinearLayout(this@MainActivity).apply {
                    orientation = LinearLayout.HORIZONTAL
                    rowItems.forEachIndexed { columnIndex, design ->
                        val selected = receiptboothCustomBackgroundDesign == design && receiptboothCustomBackgroundUri == null
                        addView(LinearLayout(this@MainActivity).apply {
                            orientation = LinearLayout.VERTICAL
                            gravity = Gravity.CENTER
                            setPadding(dp(5), dp(5), dp(5), dp(5))
                            background = premiumButtonBackground(
                                fillColor = if (selected) COLOR_PRINT else COLOR_SURFACE,
                                strokeColor = if (selected) COLOR_PRINT else COLOR_BORDER,
                                rippleColor = if (selected) COLOR_RIPPLE_LIGHT else COLOR_RIPPLE_DARK,
                            )
                            addView(ImageView(this@MainActivity).apply {
                                scaleType = ImageView.ScaleType.FIT_CENTER
                                setReceiptboothDesignThumbnail(this, design)
                                contentDescription = design.displayName
                            }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
                            addView(TextView(this@MainActivity).apply {
                                text = design.displayName
                                textSize = 12f
                                setTextColor(if (selected) Color.WHITE else COLOR_TEXT)
                                gravity = Gravity.CENTER
                                maxLines = 1
                                ellipsize = TextUtils.TruncateAt.END
                                includeFontPadding = false
                                setPadding(dp(4), dp(5), dp(4), 0)
                            }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(24)))
                            setOnClickListener {
                                rememberReceiptboothLayoutEdit()
                                receiptboothLockAdminTemplate = true
                                receiptboothCustomBackgroundUri = null
                                receiptboothCustomBackgroundDesign = design
                                receiptboothCustomBackgroundPlacement = PhotoLayoutComposer.BackgroundPlacement.default()
                                receiptboothCustomBackgroundInFront = false
                                receiptboothCustomFrames = receiptboothDesignCustomFrames(
                                    design,
                                    receiptboothCustomFrames.size.coerceIn(1, MAX_RECEIPTBOOTH_CUSTOM_FRAMES),
                                )
                                selectedReceiptboothCustomFrame = 0
                                receiptboothTemplateEditTarget = TemplateEditTarget.FRAMES
                                onSelection()
                                refreshAdminScreen()
                            }
                        }, LinearLayout.LayoutParams(0, dp(190), 1f).apply {
                            if (columnIndex > 0) marginStart = dp(6)
                            if (columnIndex < rowItems.lastIndex) marginEnd = dp(6)
                        })
                    }
                    if (rowItems.size == 1) {
                        addView(View(this@MainActivity), LinearLayout.LayoutParams(0, dp(190), 1f).apply {
                            marginStart = dp(6)
                        })
                    }
                }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(190)).apply {
                    if (rowIndex > 0) topMargin = dp(8)
                })
            }
        }

    private fun showBackgroundDecorationsDialog() {
        val dialog = AlertDialog.Builder(this)
            .setTitle("Background Decorations")
            .setNegativeButton("Cancel", null)
            .create()
        val content = ScrollView(this).apply {
            setPadding(dp(14), dp(8), dp(14), dp(12))
            addView(adminBackgroundDecorationPalette {
                dialog.dismiss()
            })
        }
        dialog.setView(content)
        dialog.show()
    }

    private fun adminExistingTemplateBackgroundMenu(onSelection: () -> Unit = {}): View {
        val templates = PhotoLayoutComposer.BoothTemplate.entries.filter {
            it != PhotoLayoutComposer.BoothTemplate.CUSTOM && bundledBoothTemplateResourceId(it) != null
        }
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            templates.chunked(2).forEachIndexed { rowIndex, rowItems ->
                addView(LinearLayout(this@MainActivity).apply {
                    orientation = LinearLayout.HORIZONTAL
                    rowItems.forEachIndexed { columnIndex, template ->
                        val selected = customTemplateBackgroundTemplate == template && customTemplateBackgroundUri == null
                        addView(LinearLayout(this@MainActivity).apply {
                            orientation = LinearLayout.VERTICAL
                            gravity = Gravity.CENTER
                            setPadding(dp(5), dp(5), dp(5), dp(5))
                            background = premiumButtonBackground(
                                fillColor = if (selected) COLOR_PRINT else COLOR_SURFACE,
                                strokeColor = if (selected) COLOR_PRINT else COLOR_BORDER,
                                rippleColor = if (selected) COLOR_RIPPLE_LIGHT else COLOR_RIPPLE_DARK,
                            )
                            addView(ImageView(this@MainActivity).apply {
                                scaleType = ImageView.ScaleType.CENTER_CROP
                                bundledBoothTemplateResourceId(template)?.let { setImageResource(it) }
                            }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
                            addView(TextView(this@MainActivity).apply {
                                text = template.displayName
                                textSize = 12f
                                setTextColor(if (selected) Color.WHITE else COLOR_TEXT)
                                gravity = Gravity.CENTER
                                maxLines = 1
                                ellipsize = TextUtils.TruncateAt.END
                                includeFontPadding = false
                                setPadding(dp(4), dp(5), dp(4), 0)
                            }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(24)))
                            setOnClickListener {
                                boothTemplate = PhotoLayoutComposer.BoothTemplate.CUSTOM
                                customTemplateBackgroundUri = null
                                customTemplateBackgroundTemplate = template
                                customTemplateBackgroundInFront = false
                                printOrientation = PhotoLayoutComposer.PrintOrientation.LANDSCAPE
                                PhotoLayoutComposer.imageTemplateFrames(template)?.let { frames ->
                                    customTemplateFrames = frames
                                    selectedCustomTemplateFrame = 0
                                }
                                onSelection()
                                refreshAdminScreen()
                            }
                        }, LinearLayout.LayoutParams(0, dp(116), 1f).apply {
                            if (columnIndex > 0) marginStart = dp(6)
                            if (columnIndex < rowItems.lastIndex) marginEnd = dp(6)
                        })
                    }
                    if (rowItems.size == 1) {
                        addView(View(this@MainActivity), LinearLayout.LayoutParams(0, dp(116), 1f).apply { marginStart = dp(6) })
                    }
                }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(116)).apply {
                    if (rowIndex > 0) topMargin = dp(8)
                })
            }
        }
    }

    private fun adminBackgroundDecorationPalette(onSelection: () -> Unit = {}): View = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        addView(LinearLayout(this@MainActivity).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(Button(this@MainActivity).apply {
                text = "Clear Decorations"
                styleSecondaryButton(this, COLOR_CAMERA)
                isEnabled = customTemplateStickers.isNotEmpty()
                setOnClickListener {
                    customTemplateStickers.clear()
                    selectedCustomTemplateStickerIndex = -1
                    onSelection()
                    refreshAdminScreen()
                }
            }, LinearLayout.LayoutParams(0, dp(46), 1f))
        })

        fun addHeader(group: PhotoboothStickerGroup) {
            addView(TextView(this@MainActivity).apply {
                text = group.displayName.uppercase(Locale.US)
                textSize = 11f
                setTextColor(COLOR_MUTED)
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                includeFontPadding = false
                setPadding(0, dp(12), 0, dp(6))
            })
        }

        fun addImages(group: PhotoboothStickerGroup, stickers: List<PhotoboothImageStickerOption>) {
            if (group !in visiblePhotoboothStickerGroups) return
            addHeader(group)
            stickers.chunked(5).forEach { rowItems ->
                addView(LinearLayout(this@MainActivity).apply {
                    orientation = LinearLayout.HORIZONTAL
                    rowItems.forEachIndexed { index, sticker ->
                        addView(ImageView(this@MainActivity).apply {
                            contentDescription = sticker.label
                            setImageResource(sticker.drawableResId)
                            background = roundedDrawable(COLOR_SURFACE, 8, COLOR_BORDER)
                            setPadding(dp(6), dp(6), dp(6), dp(6))
                            scaleType = ImageView.ScaleType.FIT_CENTER
                            setOnClickListener {
                                customTemplateStickers += PhotoboothSticker(
                                    text = sticker.label,
                                    color = Color.WHITE,
                                    drawableResId = sticker.drawableResId,
                                    centerX = 0.5f,
                                    centerY = 0.5f,
                                    sizeFraction = 0.18f,
                                    rotationDegrees = 0f,
                                )
                                selectedCustomTemplateStickerIndex = customTemplateStickers.lastIndex
                                templateEditTarget = TemplateEditTarget.BACKGROUND
                                onSelection()
                                refreshAdminScreen()
                            }
                        }, LinearLayout.LayoutParams(0, dp(58), 1f).apply {
                            if (index > 0) marginStart = dp(4)
                            if (index < rowItems.lastIndex) marginEnd = dp(4)
                        })
                    }
                    repeat(5 - rowItems.size) {
                        addView(View(this@MainActivity), LinearLayout.LayoutParams(0, dp(58), 1f))
                    }
                }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(58)).apply { topMargin = dp(4) })
            }
        }

        fun addWords(group: PhotoboothStickerGroup, stickers: List<String>) {
            if (group !in visiblePhotoboothStickerGroups) return
            addHeader(group)
            stickers.chunked(4).forEach { rowItems ->
                addView(LinearLayout(this@MainActivity).apply {
                    orientation = LinearLayout.HORIZONTAL
                    rowItems.forEachIndexed { index, sticker ->
                        val color = stickerColorFor(sticker)
                        addView(Button(this@MainActivity).apply {
                            text = sticker
                            isAllCaps = false
                            textSize = 11f
                            setTextColor(Color.WHITE)
                            background = premiumButtonBackground(color)
                            minWidth = 0
                            minHeight = 0
                            setPadding(dp(3), 0, dp(3), 0)
                            setOnClickListener {
                                customTemplateStickers += PhotoboothSticker(
                                    text = sticker,
                                    color = color,
                                    centerX = 0.5f,
                                    centerY = 0.5f,
                                    sizeFraction = 0.10f,
                                    rotationDegrees = 0f,
                                )
                                selectedCustomTemplateStickerIndex = customTemplateStickers.lastIndex
                                templateEditTarget = TemplateEditTarget.BACKGROUND
                                onSelection()
                                refreshAdminScreen()
                            }
                        }, LinearLayout.LayoutParams(0, dp(42), 1f).apply {
                            if (index > 0) marginStart = dp(4)
                            if (index < rowItems.lastIndex) marginEnd = dp(4)
                        })
                    }
                    repeat(4 - rowItems.size) {
                        addView(View(this@MainActivity), LinearLayout.LayoutParams(0, dp(42), 1f))
                    }
                }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(42)).apply { topMargin = dp(4) })
            }
        }

        addImages(PhotoboothStickerGroup.CUTE_STICKERS, CUTE_STICKER_OPTIONS)
        addImages(PhotoboothStickerGroup.CUTE_HATS, HAT_STICKER_OPTIONS)
        addImages(PhotoboothStickerGroup.CUTE_WIGS, WIG_STICKER_OPTIONS)
        addImages(PhotoboothStickerGroup.CUTE_GREETINGS, CUTE_GREETING_STICKER_OPTIONS)
        addImages(PhotoboothStickerGroup.MENTAL_HEALTH, MENTAL_HEALTH_STICKER_OPTIONS)
        addImages(PhotoboothStickerGroup.HALLOWEEN_STICKERS, HALLOWEEN_STICKER_OPTIONS)
        addImages(PhotoboothStickerGroup.CUTE_EYE_STICKERS, CUTE_EYE_STICKER_OPTIONS)
        SIGNATURE_STICKER_GROUPS.forEach { (group, stickers) -> addWords(group, stickers) }
    }

    private fun adjustmentControl(
        label: String,
        min: Int,
        max: Int,
        value: Int,
        onChange: (Int) -> Unit,
    ): View {
        val valueView = TextView(this).apply {
            text = signedValue(value)
            textSize = 14f
            setTextColor(COLOR_ACCENT)
            typeface = Typeface.DEFAULT_BOLD
        }
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(4), 0, dp(8))
            addView(LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                addView(TextView(this@MainActivity).apply {
                    text = label
                    textSize = 15f
                    setTextColor(COLOR_TEXT)
                    typeface = Typeface.DEFAULT_BOLD
                }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                addView(valueView)
            })
            addView(SeekBar(this@MainActivity).apply {
                this.max = max - min
                progress = value - min
                setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                        val adjusted = progress + min
                        onChange(adjusted)
                        valueView.text = signedValue(adjusted)
                    }

                    override fun onStartTrackingTouch(seekBar: SeekBar?) = Unit
                    override fun onStopTrackingTouch(seekBar: SeekBar?) = Unit
                })
            }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(46)))
        }
    }

    private fun buildReviewScreen(): View = when (kioskMode) {
        KioskMode.PHOTOBOOTH -> buildPhotoboothReviewScreen()
        KioskMode.ID_PHOTO -> buildIdReviewScreen()
        KioskMode.NEWSPAPER -> buildNewspaperDecorateScreen()
        KioskMode.RECEIPTBOOTH -> buildReceiptboothDecorateScreen()
        KioskMode.LIVE_CAMERA -> buildLiveCameraModeScreen()
    }

    private fun buildPhotoboothReviewScreen(): View {
        val column = screenColumn()
        val controls = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        val effectiveBoothTemplate = if (photoboothLockAdminTemplate) {
            PhotoLayoutComposer.BoothTemplate.CUSTOM
        } else {
            boothTemplate
        }
        if (photoboothLockAdminTemplate) {
            controls.addView(sectionHint("PHOTOBOOTH TEMPLATE"))
            controls.addView(optionDescription("The admin template is locked for this session."))
        } else {
            val availableTemplates = visibleCustomerBoothTemplates()
            controls.addView(sectionHint("PHOTOBOOTH TEMPLATE"))
            val shownTemplates = if (!isLandscapeUi() && !photoboothPortraitTemplatesExpanded) {
                availableTemplates.take(PORTRAIT_TEMPLATE_COLLAPSED_COUNT)
            } else {
                availableTemplates
            }
            controls.addView(photoboothLandscapeTemplateMenu(shownTemplates) {
                if (!isLandscapeUi()) {
                    photoboothPortraitTemplatesExpanded = false
                    photoboothTemplateScrollY = 0
                }
            })
            if (!isLandscapeUi() && availableTemplates.size > PORTRAIT_TEMPLATE_COLLAPSED_COUNT) {
                controls.addView(showMoreRow(
                    label = if (photoboothPortraitTemplatesExpanded) "Show less" else "Show more",
                ) {
                    photoboothPortraitTemplatesExpanded = !photoboothPortraitTemplatesExpanded
                    photoboothTemplateScrollY = 0
                    showStep(REVIEW_STEP)
                })
            }
        }
        layoutPreviewBitmap?.recycle()
        layoutPreviewBitmap = if (boothPreviewBitmaps.size == PHOTOBOOTH_PHOTO_COUNT) {
            val customTemplate = buildCustomBoothTemplate(PREVIEW_LAYOUT_DPI, template = effectiveBoothTemplate)
            try {
                PhotoLayoutComposer.composePhotobooth(
                    boothPreviewBitmaps,
                    paperSize,
                    effectiveBoothTemplate,
                    PREVIEW_LAYOUT_DPI,
                    customTemplate,
                    printOrientation,
                    prepareForPrinter = false,
                )
            } finally {
                customTemplate?.background?.recycle()
            }
        } else {
            null
        }
        if (isLandscapeUi()) {
            val root = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(42), dp(18), dp(42), dp(22))
                setBackgroundColor(COLOR_HEADER)
            }
            val sidePanel = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                background = roundedDrawable(COLOR_HEADER_PANEL, 8, COLOR_HEADER_BORDER)
                setPadding(dp(22), dp(18), dp(22), dp(22))
                addView(TextView(this@MainActivity).apply {
                    text = "Choose your look"
                    textSize = 27f
                    setTextColor(Color.WHITE)
                    typeface = Typeface.DEFAULT_BOLD
                    includeFontPadding = false
                    setPadding(0, 0, 0, dp(8))
                })
                addView(ScrollView(this@MainActivity).apply {
                    isFillViewport = false
                    setOnScrollChangeListener { _, _, scrollY, _, _ ->
                        photoboothTemplateScrollY = scrollY
                    }
                    addView(controls)
                    post { scrollTo(0, photoboothTemplateScrollY) }
                }, LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    0,
                    1f,
                ))
            }
            root.addView(sidePanel, LinearLayout.LayoutParams(
                if (photoboothLockAdminTemplate) LinearLayout.LayoutParams.MATCH_PARENT else 0,
                LinearLayout.LayoutParams.MATCH_PARENT,
                if (photoboothLockAdminTemplate) 0f else 0.86f,
            ).apply {
                if (!photoboothLockAdminTemplate) marginEnd = dp(20)
            })
            if (!photoboothLockAdminTemplate) {
                val previewStage = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER
                    background = roundedDrawable(COLOR_SURFACE, 8, COLOR_BORDER)
                    setPadding(dp(16), dp(16), dp(16), dp(16))
                    addView(previewPanel(layoutPreviewBitmap, dp(410)))
                }
                root.addView(previewStage, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1.14f))
            }
            return root
        } else {
            column.addView(controls)
            if (!photoboothLockAdminTemplate) {
                column.addView(LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    addView(previewPanel(layoutPreviewBitmap, dp(340)))
                })
            }
        }
        return screenScroll(column).apply {
            setOnScrollChangeListener { _, _, scrollY, _, _ ->
                photoboothTemplateScrollY = scrollY
            }
            post { scrollTo(0, photoboothTemplateScrollY) }
        }
    }

    private fun showNewspaperBirthDatePicker(onContinue: () -> Unit) {
        if (newspaperBirthDateDialog?.isShowing == true) return
        val dialog = NewspaperBirthDateDialog.create(
            this,
            NewspaperBirthDateDialog.Colors(COLOR_SURFACE, COLOR_TEXT, COLOR_MUTED, COLOR_ACCENT, COLOR_BORDER),
            onBirthDate = { date ->
                if (kioskMode == KioskMode.NEWSPAPER && screenState == ScreenState.KIOSK) {
                    // Retain only the animal; the disposable dialog clears its date controls.
                    val animal = NewspaperOutlook.animalForBirthDate(date)
                    if (animal == null) {
                        AlertDialog.Builder(this)
                            .setTitle("Choose your zodiac animal")
                            .setMessage("Automatic matching supports birth dates from 1901 to 2100. Choose your animal or skip.")
                            .setPositiveButton("Choose animal") { _, _ -> showNewspaperAnimalPicker(onContinue) }
                            .setNegativeButton("Skip") { _, _ -> newspaperZodiac = null; onContinue() }
                            .show()
                    } else {
                        newspaperZodiac = animal
                        onContinue()
                    }
                }
            },
            onSkip = {
                if (kioskMode == KioskMode.NEWSPAPER && screenState == ScreenState.KIOSK) {
                    newspaperZodiac = null
                    onContinue()
                }
            },
            onDismiss = { dismissed ->
                if (newspaperBirthDateDialog === dismissed) newspaperBirthDateDialog = null
            },
        )
        newspaperBirthDateDialog = dialog
        dialog.show()
    }

    private fun showNewspaperAnimalPicker(onContinue: () -> Unit) {
        AlertDialog.Builder(this)
            .setTitle("Choose your Chinese zodiac animal")
            .setSingleChoiceItems(NewspaperZodiac.entries.map { it.displayName }.toTypedArray(), newspaperZodiac?.ordinal ?: -1) { dialog, index ->
                newspaperZodiac = NewspaperZodiac.entries[index]
                dialog.dismiss()
                onContinue()
            }
            .setNegativeButton("Skip") { _, _ -> newspaperZodiac = null; onContinue() }
            .show()
    }

    private fun buildNewspaperTemplateScreen(): View {
        val column = screenColumn()
        column.addView(savedThemeMenu(SavedBoothTheme.Mode.NEWSPAPER, PHOTO_STEP))
        column.addView(sectionHint("CHOOSE YOUR NEWSPAPER TEMPLATE"))
        column.addView(newspaperTemplateChoices(newspaperTemplate, showSelected = newspaperSelectedLayout == null) { template ->
            restoreCustomerTheme(SavedBoothTheme.Mode.NEWSPAPER)
            newspaperTemplate = template
            newspaperFrameCount = template.defaultFrameCount
            clearBoothPhotos()
            showStep(PHOTO_STEP)
        })
        if (shouldUsePaymentGate()) {
            column.addView(optionDescription("A4 print: ${formatPhpCentavos(newspaperPrintPriceCentavos)}"))
        }
        if (newspaperSelectedLayout == null && newspaperTemplate.frameCounts.size > 1) {
            column.addView(segmentedControl(newspaperTemplate.frameCounts, newspaperFrameCount,
                label = { count -> "$count ${if (count == 1) "frame" else "frames"}" }) { count ->
                newspaperFrameCount = count
                clearBoothPhotos()
                showStep(PHOTO_STEP)
            })
        }
        layoutPreviewBitmap?.recycle()
        layoutPreviewBitmap = createNewspaperSample(newspaperFrameCount, 800, newspaperTemplate, customLayout = newspaperSelectedLayout)
        column.addView(ImageView(this).apply {
            setImageBitmap(layoutPreviewBitmap)
            scaleType = ImageView.ScaleType.FIT_CENTER
            contentDescription = "${newspaperTemplate.displayName} A4 preview, $newspaperFrameCount photo frames"
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(if (isLandscapeUi()) 450 else 570)))
        return screenScroll(column)
    }

    private fun newspaperTemplateChoices(selected: NewspaperTemplate, showSelected: Boolean = true, onSelected: (NewspaperTemplate) -> Unit): View =
        HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = true
            addView(LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                NewspaperTemplate.entries.forEach { template ->
                    addView(LinearLayout(this@MainActivity).apply {
                        orientation = LinearLayout.VERTICAL
                        setPadding(dp(8), dp(8), dp(8), dp(8))
                        background = roundedDrawable(if (showSelected && selected == template) COLOR_SELECTED_SURFACE else COLOR_PANEL, 8,
                            if (showSelected && selected == template) COLOR_ACCENT else COLOR_BORDER)
                        isSelected = showSelected && selected == template
                        contentDescription = "${template.displayName}, ${template.description}${if (showSelected && selected == template) ", selected" else ""}"
                        val sample = createNewspaperSample(template.defaultFrameCount, 300, template)
                        addView(object : ImageView(this@MainActivity) {
                            override fun onDetachedFromWindow() {
                                setImageDrawable(null)
                                sample.recycle()
                                super.onDetachedFromWindow()
                            }
                        }.apply {
                            setImageBitmap(sample)
                            scaleType = ImageView.ScaleType.FIT_CENTER
                        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(166)))
                        addView(TextView(this@MainActivity).apply {
                            text = template.displayName
                            setTextColor(COLOR_TEXT)
                            textSize = 13f
                            typeface = Typeface.DEFAULT_BOLD
                            gravity = Gravity.CENTER
                            setPadding(0, dp(8), 0, dp(4))
                        })
                        setOnClickListener { onSelected(template) }
                    }, LinearLayout.LayoutParams(dp(156), LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(8) })
                }
            })
            post { scrollTo(NewspaperTemplate.entries.indexOf(selected) * dp(164), 0) }
        }

    private fun newspaperBrandName(): String? =
        TemplateBrandingText.companyName(newspaperUseBrandingName, landingBusinessName)

    private fun createNewspaperSample(count: Int, width: Int, template: NewspaperTemplate = NewspaperTemplate.DAILY_MOMENT,
                                      zodiac: NewspaperZodiac? = null, brandingName: String? = newspaperBrandName(),
                                      customLayout: NewspaperAdminLayout? = null, includePhotos: Boolean = true): Bitmap {
        val placeholders = (1..count).map { index ->
            Bitmap.createBitmap(400, 400, Bitmap.Config.ARGB_8888).apply {
                eraseColor(Color.rgb(234, 230, 222))
                Canvas(this).drawText("PHOTO $index", 200f, 210f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.DKGRAY; textSize = 35f; textAlign = Paint.Align.CENTER
                    typeface = Typeface.DEFAULT_BOLD
                })
            }
        }
        try { return NewspaperComposer.compose(resources, placeholders, count, emptyList(), width, template, zodiac, brandingName, customLayout, includePhotos) }
        finally { placeholders.forEach(Bitmap::recycle) }
    }

    private fun startNewspaperSession() {
        if (!ensureLicensedOrTrialAccess("start Newspaper Booth")) return
        if (activePrinter.isThermal()) {
            showStatusMessage("Newspaper Booth needs an A4 printer. Select one in Admin > Print.", true)
            return
        }
        showNewspaperBirthDatePicker { continueNewspaperSession() }
    }

    private fun continueNewspaperSession() {
        if (kioskMode != KioskMode.NEWSPAPER || screenState != ScreenState.KIOSK || currentStep != PHOTO_STEP) return
        applyPrinterDefaults()
        currentStep = PHOTO_STEP
        if (shouldUsePaymentGate()) {
            showPaymentGateScreen(CoinPaymentTarget.START_NEWSPAPER, currentCoinPaymentPriceCentavos())
        } else {
            startPhotoboothCameraSequence()
        }
    }

    private fun addNewspaperPhoto(uri: Uri) {
        if (boothImageUris.size >= newspaperFrameCount) return
        setBusy(true, "Loading")
        Thread {
            val result = runCatching { decodeBitmap(uri, PREVIEW_MAX_WIDTH, PREVIEW_MAX_HEIGHT)
                ?: error("This newspaper photo could not be opened") }
            runOnUiThread {
                setBusy(false)
                result.onSuccess { bitmap ->
                    boothImageUris += uri
                    boothPreviewBitmaps += bitmap
                    selectedImageUri = uri
                    selectedImageName = "Newspaper photo ${boothImageUris.size}"
                    if (boothImageUris.size == newspaperFrameCount) showStep(REVIEW_STEP)
                    else showPhotoboothIntermission()
                }.onFailure { error ->
                    showStatusMessage(error.message ?: "Could not open newspaper photo", true)
                    showStep(PHOTO_STEP)
                }
            }
        }.start()
    }

    private fun newspaperPhotoImageMode(): CanonBjRaster3TestJob.ImageMode = newspaperSessionImageMode ?: imageMode

    private fun newspaperStickerGroupDropdown(): View {
        val groups = PhotoboothStickerGroup.entries.filter { it in visiblePhotoboothStickerGroups }
        val selected = newspaperStickerGroup?.takeIf { it in groups } ?: groups.firstOrNull()
        newspaperStickerGroup = selected
        return TextView(this).apply {
            text = selected?.displayName ?: "Cute icons"
            textSize = 12f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setTextColor(COLOR_TEXT)
            gravity = Gravity.CENTER_VERTICAL
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setPadding(dp(8), 0, dp(8), 0)
            setCompoundDrawablesRelativeWithIntrinsicBounds(0, 0, R.drawable.ic_newspaper_group_dropdown, 0)
            compoundDrawablePadding = dp(4)
            background = premiumButtonBackground(COLOR_SURFACE, COLOR_BORDER, COLOR_RIPPLE_DARK)
            contentDescription = "Cute icon group: ${selected?.displayName ?: "none enabled"}. Choose group"
            tooltipText = "Choose cute icon group"
            isClickable = groups.isNotEmpty()
            isFocusable = groups.isNotEmpty()
            isEnabled = groups.isNotEmpty()
            setOnClickListener { anchor ->
                android.widget.PopupMenu(this@MainActivity, anchor).apply {
                    groups.forEachIndexed { index, group ->
                        menu.add(0, index, index, group.displayName).apply {
                            isCheckable = true
                            isChecked = group == selected
                        }
                    }
                    setOnMenuItemClickListener { item ->
                        newspaperStickerGroup = groups[item.itemId]
                        photoboothStickerCarouselX = 0
                        photoboothDecorScrollY = currentPhotoboothDecorScrollView()?.scrollY ?: photoboothDecorScrollY
                        showStep(REVIEW_STEP)
                        true
                    }
                    show()
                }
            }
        }
    }

    private fun newspaperStickerPalette(group: PhotoboothStickerGroup): View {
        val images = when (group) {
            PhotoboothStickerGroup.CUTE_STICKERS -> CUTE_STICKER_OPTIONS
            PhotoboothStickerGroup.CUTE_HATS -> HAT_STICKER_OPTIONS
            PhotoboothStickerGroup.CUTE_WIGS -> WIG_STICKER_OPTIONS
            PhotoboothStickerGroup.CUTE_GREETINGS -> CUTE_GREETING_STICKER_OPTIONS
            PhotoboothStickerGroup.MENTAL_HEALTH -> MENTAL_HEALTH_STICKER_OPTIONS
            PhotoboothStickerGroup.CUTE_EYE_STICKERS -> CUTE_EYE_STICKER_OPTIONS
            PhotoboothStickerGroup.HALLOWEEN_STICKERS -> HALLOWEEN_STICKER_OPTIONS
            else -> emptyList()
        }
        if (images.isNotEmpty()) return signatureImageStickerCarousel(images)
        val words = SIGNATURE_STICKER_GROUPS.firstOrNull { it.first == group }?.second.orEmpty()
        return HorizontalScrollView(this).apply carousel@ {
            isHorizontalScrollBarEnabled = false
            setOnScrollChangeListener { _, x, _, _, _ -> photoboothStickerCarouselX = x }
            addView(LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                words.forEach { word ->
                    val color = stickerColorFor(word)
                    addView(Button(this@MainActivity).apply {
                        text = word
                        styleStickerButton(this, color)
                        setOnClickListener {
                            photoboothStickerCarouselX = this@carousel.scrollX
                            photoboothStickers += PhotoboothSticker(word, color,
                                centerX = 0.5f, centerY = 0.5f, sizeFraction = 0.12f, rotationDegrees = 0f)
                            selectedPhotoboothStickerIndex = photoboothStickers.lastIndex
                            photoboothDecorScrollY = currentPhotoboothDecorScrollView()?.scrollY ?: photoboothDecorScrollY
                            showStep(REVIEW_STEP)
                        }
                    }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, dp(54)).apply { marginEnd = dp(6) })
                }
            }, FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.MATCH_PARENT))
            post { scrollTo(photoboothStickerCarouselX, 0) }
        }
    }

    private fun buildNewspaperDecorateScreen(): View {
        layoutPreviewBitmap?.recycle()
        val brandingName = newspaperBrandName()
        val customLayout = newspaperSelectedLayout
        var rendered: Bitmap? = null
        val renderPhotos: (List<ReceiptPhotoPlacement>) -> Bitmap = { placements ->
            NewspaperComposer.compose(resources, boothPreviewBitmaps, newspaperFrameCount, placements, 800, newspaperTemplate, newspaperZodiac, brandingName, customLayout).also {
                rendered?.recycle()
                rendered = it
            }
        }
        layoutPreviewBitmap = renderPhotos(receiptboothPhotoPlacements.toList())
        val preview = requireNotNull(layoutPreviewBitmap)
        val editor = PhotoboothSignatureView(this, preview,
            fitBitmapHeight = !isLandscapeUi(),
            monochromePreview = newspaperPhotoImageMode() == CanonBjRaster3TestJob.ImageMode.BLACK_AND_WHITE).apply {
            contentDescription = "Newspaper signature, cute icons and photo positioning editor"
            receiptPhotoFrames = (customLayout?.frames ?: NewspaperLayout.frames(newspaperFrameCount, newspaperTemplate)).map { frame ->
                RectF(frame.left * preview.width / NewspaperLayout.WIDTH, frame.top * preview.height / NewspaperLayout.HEIGHT,
                    frame.right * preview.width / NewspaperLayout.WIDTH, frame.bottom * preview.height / NewspaperLayout.HEIGHT)
            }
            renderReceiptPhotos = renderPhotos
            setEditorState(photoboothSignatureStrokes, photoboothStickers, photoboothPenColor,
                photoboothEraserEnabled, photoboothDecorMode, selectedPhotoboothStickerIndex,
                onStrokeAdded = { stroke -> photoboothSignatureStrokes += stroke; photoboothSignatureRedoStrokes.clear() },
                onStickersChanged = { stickers, selectedIndex ->
                    photoboothStickers.clear(); photoboothStickers += stickers
                    selectedPhotoboothStickerIndex = selectedIndex
                })
        }
        val tools = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL or Gravity.CENTER_HORIZONTAL
                addView(signatureDecorTabs(iconOnly = true), LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT))
                val monochrome = newspaperPhotoImageMode() == CanonBjRaster3TestJob.ImageMode.BLACK_AND_WHITE
                addView(signatureActionIcon(R.drawable.ic_receipt_photo_tone,
                    if (monochrome) "Switch photos to color" else "Switch photos to black and white",
                    monochrome, COLOR_TEXT).apply {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        stateDescription = if (monochrome) "Black and white" else "Color"
                    }
                    setOnClickListener {
                        newspaperSessionImageMode = if (monochrome) CanonBjRaster3TestJob.ImageMode.COLOR
                            else CanonBjRaster3TestJob.ImageMode.BLACK_AND_WHITE
                        photoboothDecorScrollY = currentPhotoboothDecorScrollView()?.scrollY ?: photoboothDecorScrollY
                        showStep(REVIEW_STEP)
                    }
                }, LinearLayout.LayoutParams(dp(48), dp(48)).apply { marginStart = dp(4) })
                addView(newspaperStickerGroupDropdown().apply {
                    visibility = if (photoboothDecorMode == PhotoboothDecorMode.STICKERS) View.VISIBLE else View.GONE
                }, LinearLayout.LayoutParams(0, dp(48), 1f).apply { marginStart = dp(8) })
            })
            addView(LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
                visibility = if (photoboothDecorMode == PhotoboothDecorMode.SIGNATURE) View.VISIBLE else View.GONE
                setPadding(dp(8), dp(8), dp(8), dp(8))
                clipChildren = false
                clipToPadding = false
                SIGNATURE_COLORS.forEachIndexed { index, color ->
                    val selected = !photoboothEraserEnabled && photoboothPenColor == color
                    addView(signatureColorSwatch(color, SIGNATURE_COLOR_LABELS[index], selected, circular = true), LinearLayout.LayoutParams(dp(48), dp(48)).apply {
                        if (index > 0) marginStart = dp(12)
                    })
                }
            })
            addView(LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
                visibility = if (photoboothDecorMode == PhotoboothDecorMode.SIGNATURE) View.VISIBLE else View.GONE
                setPadding(dp(8), dp(10), dp(8), dp(8))
                clipChildren = false
                clipToPadding = false
                addView(signatureActionIcon(R.drawable.ic_receipt_erase, "Erase", photoboothEraserEnabled, COLOR_CAMERA).apply {
                    setOnClickListener {
                        photoboothEraserEnabled = true
                        showStep(REVIEW_STEP)
                    }
                }, LinearLayout.LayoutParams(dp(48), dp(48)))
                addView(signatureActionIcon(R.drawable.ic_receipt_undo, "Undo", false, COLOR_TEXT).apply {
                    isEnabled = photoboothSignatureStrokes.isNotEmpty()
                    setOnClickListener {
                        photoboothSignatureStrokes.removeLastOrNull()?.let { photoboothSignatureRedoStrokes += it }
                        showStep(REVIEW_STEP)
                    }
                }, LinearLayout.LayoutParams(dp(48), dp(48)).apply { marginStart = dp(8) })
                addView(signatureActionIcon(R.drawable.ic_receipt_redo, "Redo", false, COLOR_TEXT).apply {
                    isEnabled = photoboothSignatureRedoStrokes.isNotEmpty()
                    setOnClickListener {
                        photoboothSignatureRedoStrokes.removeLastOrNull()?.let { photoboothSignatureStrokes += it }
                        showStep(REVIEW_STEP)
                    }
                }, LinearLayout.LayoutParams(dp(48), dp(48)).apply { marginStart = dp(8) })
                addView(signatureActionIcon(R.drawable.ic_receipt_clear, "Clear", false, COLOR_MUTED).apply {
                    setOnClickListener {
                        photoboothSignatureStrokes.clear()
                        photoboothSignatureRedoStrokes.clear()
                        showStep(REVIEW_STEP)
                    }
                }, LinearLayout.LayoutParams(dp(48), dp(48)).apply { marginStart = dp(8) })
            })
            if (photoboothDecorMode == PhotoboothDecorMode.STICKERS) {
                val group = newspaperStickerGroup
                if (group == null) {
                    addView(optionDescription("No cute icon groups are enabled."))
                } else {
                    addView(newspaperStickerPalette(group), LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, dp(70)))
                }
            }
        }
        return if (isLandscapeUi()) {
            LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(dp(20), dp(12), dp(20), dp(12))
                addView(editor, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1.2f))
                addView(ScrollView(this@MainActivity).apply {
                    tag = PHOTOBOOTH_DECOR_SCROLL_TAG
                    addView(tools)
                    post { scrollTo(0, photoboothDecorScrollY) }
                    setOnScrollChangeListener { _, _, y, _, _ -> photoboothDecorScrollY = y }
                }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 0.8f).apply { marginStart = dp(14) })
            }
        } else {
            screenScroll(screenColumn().apply {
                addView(tools, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(4) })
                addView(editor, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT))
            }).apply {
                tag = PHOTOBOOTH_DECOR_SCROLL_TAG
                post { scrollTo(0, photoboothDecorScrollY) }
                setOnScrollChangeListener { _, _, y, _, _ -> photoboothDecorScrollY = y }
            }
        }
    }

    private fun buildNewspaperPrintPanel(): View {
        val column = screenColumn()
        column.addView(sectionHint("NEWSPAPER BOOTH · A4 BOND PAPER"))
        column.addView(optionDescription("Full A4 portrait layouts on plain paper, with safe print margins. Every design supports 1–4 shots, signature / cute icons, and download QR. Set the A4 price and payment methods in Admin > Payments."))
        ActivePrinter.entries.filterNot { it.isThermal() }.forEach { printer ->
            column.addView(selectionRow(printer.displayName, printer.description, activePrinter == printer) {
                activePrinter = printer
                applyPrinterDefaults()
                updatePrinterStatus("Printer: ${printer.displayName}", STATUS_WAITING)
                refreshAdminScreen()
            })
        }
        column.addView(sectionHint("PHOTO COLOR"))
        CanonBjRaster3TestJob.ImageMode.entries.forEach { mode ->
            column.addView(selectionRow(mode.displayName, "A4 plain-paper output", imageMode == mode) {
                imageMode = mode; refreshAdminScreen()
            })
        }
        column.addView(Button(this).apply {
            text = "Print A4 Newspaper Test"
            styleActionButton(this, COLOR_PRINT)
            setOnClickListener { printNewspaperAdminTest() }
        })
        column.addView(optionDescription("Load A4 bond paper before the test. Download QR needs internet; the printed page is also saved in Pictures/PhotoTags."))
        return column
    }

    private fun printNewspaperAdminTest(customLayout: NewspaperAdminLayout? = null) {
        if (isBusy || !ensureLicensedOrTrialAccess("print an A4 newspaper test")) return
        val settings = capturePrintSettings()
        val template = customLayout?.template ?: newspaperDefaultTemplate
        setBusy(true, "Preparing A4")
        printPreparationExecutor.execute {
            var page: Bitmap? = null
            try {
                page = createNewspaperSample(customLayout?.count ?: template.defaultFrameCount, NewspaperLayout.WIDTH, template,
                    brandingName = TemplateBrandingText.companyName(settings.newspaperUseBrandingName, settings.landingBusinessName),
                    customLayout = customLayout)
                val observer = PrintJobObserver(
                    onStarted = { runOnUiThread { updatePrinterStatus("Sending A4 newspaper test", STATUS_WAITING) } },
                    onResult = { result -> runOnUiThread {
                        setBusy(false)
                        updatePrinterStatus("A4 newspaper test: $result", if (result == PrintSendResult.SENT) STATUS_WAITING else STATUS_ERROR)
                    } },
                )
                printSavedPhotoBitmap(requireNotNull(page), 1, settings, observer)
            } catch (error: Throwable) { runOnUiThread {
                setBusy(false); showStatusMessage(error.message ?: "Could not prepare A4 test", true)
            } } finally { page?.recycle() }
        }
    }

    private fun printNewspaperPage(page: Bitmap, printer: ActivePrinter, mode: CanonBjRaster3TestJob.ImageMode,
                                   brightness: Int, vibrance: Int, contrast: Int, observer: PrintJobObserver? = null) {
        require(!printer.isThermal()) { "Newspaper Booth requires an A4 printer" }
        val paper = CanonBjRaster3TestJob.PaperSize.A4
        val media = CanonBjRaster3TestJob.MediaType.PLAIN
        val speed = CanonBjRaster3TestJob.PhotoPrintSpeed.BALANCED
        if (printer.isEpson()) {
            val job = when (printer) {
                ActivePrinter.EPSON_L3210 -> NewspaperEpsonA4Job.create(page, jpeg = false, monochrome = mode == CanonBjRaster3TestJob.ImageMode.BLACK_AND_WHITE)
                ActivePrinter.EPSON_L18050 -> NewspaperEpsonA4Job.create(page, jpeg = true, monochrome = mode == CanonBjRaster3TestJob.ImageMode.BLACK_AND_WHITE)
                ActivePrinter.EPSON_L121 -> {
                    val fitted = NewspaperComposer.fit(page, paper.rasterWidthDots(PRINT_LAYOUT_DPI), paper.rasterHeightDots(PRINT_LAYOUT_DPI))
                    try { EpsonEscp2TestJob.createEscp2BitImageJob(fitted, mode, paper, media, speed,
                        brightness, vibrance, contrast, placement = EpsonEscp2TestJob.Placement()) }
                    finally { fitted.recycle() }
                }
                else -> error("Unsupported A4 printer")
            }
            val send = {
                if (observer == null) markSessionPrintSubmitted()
                val detail = "Newspaper Booth A4 plain-paper portrait, with margins"
                when (printer) {
                    ActivePrinter.EPSON_L3210 -> printerManager.connectAndPrintEpsonL3210ImageJob(job, detail, observer)
                    ActivePrinter.EPSON_L18050 -> printerManager.connectAndPrintEpsonL18050ImageJob(job, detail, observer)
                    ActivePrinter.EPSON_L121 -> printerManager.connectAndPrintEpsonL121ImageJob(job, detail, observer)
                    else -> Unit
                }
            }
            if (observer != null) dispatchReprintJob(observer, send) else runOnUiThread { send() }
        } else {
            val fitted = NewspaperComposer.fit(page, paper.rasterWidthDots(PRINT_LAYOUT_DPI), paper.rasterHeightDots(PRINT_LAYOUT_DPI))
            val job = try { CanonBjRaster3TestJob.createImageJob(fitted, mode, paper, media, brightness, vibrance, contrast, speed) }
                finally { fitted.recycle() }
            val validation = CanonBjRaster3TestJob.validateImageJob(job)
            check(validation.valid) { validation.detail }
            val send = {
                if (observer == null) markSessionPrintSubmitted()
                printerManager.connectAndPrintImage(job, observer)
            }
            if (observer != null) dispatchReprintJob(observer, send) else runOnUiThread { send() }
        }
    }

    private fun buildReceiptboothDecorateScreen(): View {
        layoutPreviewBitmap?.recycle()
        // Filters are independent of placement. Reuse their pixels during gestures.
        val previewPhotos = boothPreviewBitmaps.map { applyReceiptboothFilter(it, receiptboothFilter) }
        val ownedPreviewPhotos = previewPhotos.filterIndexed { index, bitmap -> bitmap !== boothPreviewBitmaps[index] }
        val renderPhotos: (List<ReceiptPhotoPlacement>) -> Bitmap = { placements ->
            if (receiptboothUsesCustomTemplate()) {
            composeCustomReceiptboothBitmap(
                photos = previewPhotos,
                photoPlacements = placements,
                printWidthDots = 320,
                backgroundUri = receiptboothCustomBackgroundUri,
                backgroundDesign = receiptboothCustomBackgroundDesign,
                frames = receiptboothCustomFrames,
                backgroundPlacement = receiptboothCustomBackgroundPlacement,
                backgroundInFront = receiptboothCustomBackgroundInFront,
                adminStickers = receiptboothCustomStickers,
                filter = ReceiptboothFilter.ORIGINAL,
                includeDecorations = false,
                strokes = emptyList(),
                stickers = emptyList(),
            )
        } else {
            composeReceiptboothBitmap(
                photos = previewPhotos,
                photoPlacements = placements,
                printWidthDots = 320,
                template = receiptboothTemplate,
                design = receiptboothDesignTemplate,
                filter = ReceiptboothFilter.ORIGINAL,
                includeDecorations = false,
            )
        }
        }
        layoutPreviewBitmap = renderPhotos(receiptboothPhotoPlacements.toList())
        val preview = requireNotNull(layoutPreviewBitmap)
        val photoFrames = if (receiptboothUsesCustomTemplate()) {
            receiptboothCustomFrames.map { receiptboothFrameToRect(it, preview.width, preview.height) }
        } else {
            val design = receiptboothDesignTemplate
            receiptboothDesignPhotoSlots(receiptboothTemplate.photoCount,
                RectF(design.photoLeft * preview.width, design.photoTop * preview.height,
                    design.photoRight * preview.width, design.photoBottom * preview.height), preview.width)
        }.take(boothPreviewBitmaps.size)
        val editor = PhotoboothSignatureView(this, layoutPreviewBitmap).apply {
            receiptPhotoFrames = photoFrames
            renderReceiptPhotos = renderPhotos
            releaseReceiptPhotos = {
                ownedPreviewPhotos.forEach { if (!it.isRecycled) it.recycle() }
            }
            setEditorState(
                strokes = photoboothSignatureStrokes,
                stickers = photoboothStickers,
                penColor = photoboothPenColor,
                eraserEnabled = photoboothEraserEnabled,
                decorMode = photoboothDecorMode,
                selectedStickerIndex = selectedPhotoboothStickerIndex,
                onStrokeAdded = { stroke ->
                    photoboothSignatureStrokes += stroke
                    photoboothSignatureRedoStrokes.clear()
                },
                onStickersChanged = { stickers, selectedIndex ->
                    photoboothStickers.clear()
                    photoboothStickers += stickers
                    selectedPhotoboothStickerIndex = selectedIndex
                },
            )
        }
        val toneControl = receiptboothPhotoStyleToggle()
        val receiptWidth = preview.width.toFloat()
        val receiptHeight = preview.height.toFloat()
        val editorStage = object : FrameLayout(this) {
            override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
                super.onLayout(changed, left, top, right, bottom)
                val availableWidth = (editor.width - editor.paddingLeft - editor.paddingRight).toFloat()
                val availableHeight = (editor.height - editor.paddingTop - editor.paddingBottom).toFloat()
                if (availableWidth <= 0f || availableHeight <= 0f) return
                val scale = minOf(availableWidth / receiptWidth, availableHeight / receiptHeight)
                val imageRight = editor.left + editor.paddingLeft + (availableWidth + receiptWidth * scale) / 2f
                val imageTop = editor.top + editor.paddingTop + (availableHeight - receiptHeight * scale) / 2f
                val iconLeft = (imageRight - toneControl.measuredWidth - dp(8)).roundToInt()
                    .coerceIn(0, (width - toneControl.measuredWidth).coerceAtLeast(0))
                val iconTop = (imageTop + dp(8)).roundToInt()
                    .coerceIn(0, (height - toneControl.measuredHeight).coerceAtLeast(0))
                toneControl.layout(iconLeft, iconTop, iconLeft + toneControl.measuredWidth, iconTop + toneControl.measuredHeight)
            }
        }.apply {
            addView(editor, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
            addView(toneControl, FrameLayout.LayoutParams(dp(48), dp(48), Gravity.TOP or Gravity.END))
        }
        val tools = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(optionDescription("Drag a photo to move it. Pinch to zoom. Use Signature to draw."))
            addView(signatureDecorTabs(iconOnly = true), LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(10)
            })
            addView(LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
                visibility = if (photoboothDecorMode == PhotoboothDecorMode.SIGNATURE) View.VISIBLE else View.GONE
                setPadding(dp(8), dp(8), dp(8), dp(8))
                clipChildren = false
                clipToPadding = false
                SIGNATURE_COLORS.forEachIndexed { index, color ->
                    val selected = !photoboothEraserEnabled && photoboothPenColor == color
                    addView(signatureColorSwatch(color, SIGNATURE_COLOR_LABELS[index], selected, circular = true), LinearLayout.LayoutParams(dp(48), dp(48)).apply {
                        if (index > 0) marginStart = dp(12)
                    })
                }
            })
            addView(LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
                visibility = if (photoboothDecorMode == PhotoboothDecorMode.SIGNATURE) View.VISIBLE else View.GONE
                setPadding(dp(8), dp(10), dp(8), dp(8))
                clipChildren = false
                clipToPadding = false
                addView(signatureActionIcon(R.drawable.ic_receipt_erase, "Erase", photoboothEraserEnabled, COLOR_CAMERA).apply {
                    setOnClickListener {
                        photoboothEraserEnabled = true
                        showStep(RECEIPT_DECOR_STEP)
                    }
                }, LinearLayout.LayoutParams(dp(48), dp(48)))
                addView(signatureActionIcon(R.drawable.ic_receipt_undo, "Undo", false, COLOR_TEXT).apply {
                    isEnabled = photoboothSignatureStrokes.isNotEmpty()
                    setOnClickListener {
                        photoboothSignatureStrokes.removeLastOrNull()?.let { photoboothSignatureRedoStrokes += it }
                        showStep(RECEIPT_DECOR_STEP)
                    }
                }, LinearLayout.LayoutParams(dp(48), dp(48)).apply { marginStart = dp(8) })
                addView(signatureActionIcon(R.drawable.ic_receipt_redo, "Redo", false, COLOR_TEXT).apply {
                    isEnabled = photoboothSignatureRedoStrokes.isNotEmpty()
                    setOnClickListener {
                        photoboothSignatureRedoStrokes.removeLastOrNull()?.let { photoboothSignatureStrokes += it }
                        showStep(RECEIPT_DECOR_STEP)
                    }
                }, LinearLayout.LayoutParams(dp(48), dp(48)).apply { marginStart = dp(8) })
                addView(signatureActionIcon(R.drawable.ic_receipt_clear, "Clear", false, COLOR_MUTED).apply {
                    setOnClickListener {
                        photoboothSignatureStrokes.clear()
                        photoboothSignatureRedoStrokes.clear()
                        showStep(RECEIPT_DECOR_STEP)
                    }
                }, LinearLayout.LayoutParams(dp(48), dp(48)).apply { marginStart = dp(8) })
            })
            addView(LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.VERTICAL
                visibility = if (photoboothDecorMode == PhotoboothDecorMode.STICKERS) View.VISIBLE else View.GONE
                var hasVisibleStickerGroup = false
                fun addStickerGroupHeader(group: PhotoboothStickerGroup) {
                    addView(TextView(this@MainActivity).apply {
                        text = group.displayName
                        textSize = 12f
                        setTextColor(if (isLandscapeUi()) COLOR_HEADER_TEXT else COLOR_MUTED)
                        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                        includeFontPadding = false
                        setPadding(0, if (hasVisibleStickerGroup) dp(12) else 0, 0, dp(7))
                    })
                }
                fun addImageStickerGroup(group: PhotoboothStickerGroup, stickers: List<PhotoboothImageStickerOption>) {
                    if (group !in visiblePhotoboothStickerGroups) return
                    addStickerGroupHeader(group)
                    stickers.chunked(if (isLandscapeUi()) 4 else 5).forEach { rowItems ->
                        addView(signatureImageStickerRow(rowItems), LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT,
                            dp(68),
                        ).apply {
                            bottomMargin = dp(6)
                        })
                    }
                    hasVisibleStickerGroup = true
                }
                fun addWordStickerGroup(group: PhotoboothStickerGroup, stickers: List<String>) {
                    if (group !in visiblePhotoboothStickerGroups) return
                    addStickerGroupHeader(group)
                    stickers.chunked(if (isLandscapeUi()) 4 else 6).forEach { rowItems ->
                        addView(signatureStickerRow(rowItems), LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT,
                            dp(54),
                        ).apply {
                            bottomMargin = dp(6)
                        })
                    }
                    hasVisibleStickerGroup = true
                }
                if (!isLandscapeUi()) {
                    val portraitStickers = visiblePortraitImageStickers()
                    if (portraitStickers.isNotEmpty()) {
                        addView(TextView(this@MainActivity).apply {
                            text = "Cute Icons"
                            textSize = 12f
                            setTextColor(COLOR_MUTED)
                            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                            includeFontPadding = false
                            setPadding(0, 0, 0, dp(7))
                        })
                        addView(signatureImageStickerCarousel(portraitStickers), LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT,
                            dp(78),
                        ).apply {
                            bottomMargin = dp(8)
                        })
                        hasVisibleStickerGroup = true
                    }
                } else {
                    addImageStickerGroup(PhotoboothStickerGroup.CUTE_STICKERS, CUTE_STICKER_OPTIONS)
                    addImageStickerGroup(PhotoboothStickerGroup.CUTE_HATS, HAT_STICKER_OPTIONS)
                    addImageStickerGroup(PhotoboothStickerGroup.CUTE_WIGS, WIG_STICKER_OPTIONS)
                    addImageStickerGroup(PhotoboothStickerGroup.CUTE_GREETINGS, CUTE_GREETING_STICKER_OPTIONS)
                    addImageStickerGroup(PhotoboothStickerGroup.MENTAL_HEALTH, MENTAL_HEALTH_STICKER_OPTIONS)
                    addImageStickerGroup(PhotoboothStickerGroup.HALLOWEEN_STICKERS, HALLOWEEN_STICKER_OPTIONS)
                    addImageStickerGroup(PhotoboothStickerGroup.CUTE_EYE_STICKERS, CUTE_EYE_STICKER_OPTIONS)
                    SIGNATURE_STICKER_GROUPS.forEach { group ->
                        addWordStickerGroup(group.first, group.second)
                    }
                }
                if (!hasVisibleStickerGroup) {
                    addView(optionDescription("No sticker groups are enabled. Turn on at least one group in Admin Layout."))
                }
            })
        }
        return if (isLandscapeUi()) {
            LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setBackgroundColor(COLOR_HEADER)
                setPadding(dp(34), dp(18), dp(34), dp(22))
                if (!receiptboothUsesCustomTemplate()) {
                    addView(receiptboothDesignSelector(vertical = true), LinearLayout.LayoutParams(dp(118), LinearLayout.LayoutParams.MATCH_PARENT).apply {
                        marginEnd = dp(16)
                    })
                }
                addView(editorStage, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1.25f).apply {
                    marginEnd = dp(18)
                })
                addView(ScrollView(this@MainActivity).apply {
                    tag = PHOTOBOOTH_DECOR_SCROLL_TAG
                    isFillViewport = false
                    background = roundedDrawable(COLOR_HEADER_PANEL, 8, COLOR_HEADER_BORDER)
                    addView(LinearLayout(this@MainActivity).apply {
                        orientation = LinearLayout.VERTICAL
                        setPadding(dp(18), dp(18), dp(18), dp(18))
                        addView(TextView(this@MainActivity).apply {
                            text = "Decorate"
                            textSize = 25f
                            setTextColor(Color.WHITE)
                            typeface = Typeface.DEFAULT_BOLD
                            includeFontPadding = false
                            setPadding(0, 0, 0, dp(12))
                        })
                        addView(tools)
                    })
                    setOnScrollChangeListener { _, _, scrollY, _, _ ->
                        photoboothDecorScrollY = scrollY
                    }
                    post { scrollTo(0, photoboothDecorScrollY) }
                }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 0.75f))
            }
        } else {
            val portraitContent = screenScroll(screenColumn().apply {
                addView(sectionHint("SIGN OR DECORATE"))
                addView(tools, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = dp(14)
                })
                val editorSize = receiptboothPortraitEditorSize(layoutPreviewBitmap)
                addView(LinearLayout(this@MainActivity).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    if (!receiptboothUsesCustomTemplate()) {
                        addView(receiptboothDesignSelector(vertical = true), LinearLayout.LayoutParams(
                            dp(96),
                            LinearLayout.LayoutParams.MATCH_PARENT,
                        ).apply {
                            marginEnd = dp(10)
                        })
                    }
                    addView(editorStage, LinearLayout.LayoutParams(
                        0,
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        1f,
                    ))
                }, LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    editorSize.second,
                ).apply {
                    bottomMargin = dp(88)
                })
            }).apply {
                tag = PHOTOBOOTH_DECOR_SCROLL_TAG
                setOnScrollChangeListener { _, _, scrollY, _, _ -> photoboothDecorScrollY = scrollY }
                post { scrollTo(0, photoboothDecorScrollY) }
            }
            portraitContent
        }
    }

    private fun buildPhotoboothSignatureScreen(): View {
        val effectiveBoothTemplate = if (photoboothLockAdminTemplate) {
            PhotoLayoutComposer.BoothTemplate.CUSTOM
        } else {
            boothTemplate
        }
        layoutPreviewBitmap?.recycle()
        layoutPreviewBitmap = if (boothPreviewBitmaps.size == PHOTOBOOTH_PHOTO_COUNT) {
            val customTemplate = buildCustomBoothTemplate(PREVIEW_LAYOUT_DPI, template = effectiveBoothTemplate)
            try {
                PhotoLayoutComposer.composePhotobooth(
                    boothPreviewBitmaps,
                    paperSize,
                    effectiveBoothTemplate,
                    PREVIEW_LAYOUT_DPI,
                    customTemplate,
                    printOrientation,
                    prepareForPrinter = false,
                )
            } finally {
                customTemplate?.background?.recycle()
            }
        } else {
            null
        }
        val editor = PhotoboothSignatureView(this, layoutPreviewBitmap).apply {
            setEditorState(
                strokes = photoboothSignatureStrokes,
                stickers = photoboothStickers,
                penColor = photoboothPenColor,
                eraserEnabled = photoboothEraserEnabled,
                decorMode = photoboothDecorMode,
                selectedStickerIndex = selectedPhotoboothStickerIndex,
                onStrokeAdded = { stroke ->
                    photoboothSignatureStrokes += stroke
                    photoboothSignatureRedoStrokes.clear()
                },
                onStickersChanged = { stickers, selectedIndex ->
                    photoboothStickers.clear()
                    photoboothStickers += stickers
                    selectedPhotoboothStickerIndex = selectedIndex
                },
            )
        }
        val tools = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(signatureDecorTabs(), LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(10)
            })
            addView(LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
                visibility = if (photoboothDecorMode == PhotoboothDecorMode.SIGNATURE) View.VISIBLE else View.GONE
                SIGNATURE_COLORS.forEachIndexed { index, color ->
                    val selected = !photoboothEraserEnabled && photoboothPenColor == color
                    addView(signatureColorSwatch(color, SIGNATURE_COLOR_LABELS[index], selected), LinearLayout.LayoutParams(0, dp(52), 1f).apply {
                        if (index > 0) marginStart = dp(5)
                        if (index < SIGNATURE_COLORS.lastIndex) marginEnd = dp(5)
                    })
                }
            })
            addView(LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
                setPadding(0, dp(10), 0, 0)
                visibility = if (photoboothDecorMode == PhotoboothDecorMode.SIGNATURE) View.VISIBLE else View.GONE
                addView(signatureActionButton("Erase", photoboothEraserEnabled, COLOR_CAMERA).apply {
                    setOnClickListener {
                        photoboothEraserEnabled = true
                        showStep(PHOTOBOOTH_SIGN_STEP)
                    }
                }, LinearLayout.LayoutParams(0, dp(54), 1f).apply {
                    marginEnd = dp(5)
                })
                addView(signatureActionButton("Undo", false, COLOR_TEXT).apply {
                    isEnabled = photoboothSignatureStrokes.isNotEmpty()
                    setOnClickListener {
                        photoboothSignatureStrokes.removeLastOrNull()?.let { photoboothSignatureRedoStrokes += it }
                        showStep(PHOTOBOOTH_SIGN_STEP)
                    }
                }, LinearLayout.LayoutParams(0, dp(54), 1f).apply {
                    marginStart = dp(5)
                    marginEnd = dp(5)
                })
                addView(signatureActionButton("Redo", false, COLOR_TEXT).apply {
                    isEnabled = photoboothSignatureRedoStrokes.isNotEmpty()
                    setOnClickListener {
                        photoboothSignatureRedoStrokes.removeLastOrNull()?.let { photoboothSignatureStrokes += it }
                        showStep(PHOTOBOOTH_SIGN_STEP)
                    }
                }, LinearLayout.LayoutParams(0, dp(54), 1f).apply {
                    marginStart = dp(5)
                    marginEnd = dp(5)
                })
                addView(signatureActionButton("Clear", false, COLOR_MUTED).apply {
                    setOnClickListener {
                        photoboothSignatureStrokes.clear()
                        photoboothSignatureRedoStrokes.clear()
                        showStep(PHOTOBOOTH_SIGN_STEP)
                    }
                }, LinearLayout.LayoutParams(0, dp(54), 1f).apply {
                    marginStart = dp(5)
                })
            })
            addView(LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.VERTICAL
                visibility = if (photoboothDecorMode == PhotoboothDecorMode.STICKERS) View.VISIBLE else View.GONE
                var hasVisibleStickerGroup = false
                fun addStickerGroupHeader(group: PhotoboothStickerGroup) {
                    addView(TextView(this@MainActivity).apply {
                        text = group.displayName
                        textSize = 12f
                        setTextColor(if (isLandscapeUi()) COLOR_HEADER_TEXT else COLOR_MUTED)
                        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                        includeFontPadding = false
                        setPadding(0, if (hasVisibleStickerGroup) dp(12) else 0, 0, dp(7))
                    })
                }
                fun addImageStickerGroup(group: PhotoboothStickerGroup, stickers: List<PhotoboothImageStickerOption>) {
                    if (group !in visiblePhotoboothStickerGroups) return
                    addStickerGroupHeader(group)
                    stickers.chunked(if (isLandscapeUi()) 4 else 5).forEach { rowItems ->
                        addView(signatureImageStickerRow(rowItems), LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT,
                            dp(68),
                        ).apply {
                            bottomMargin = dp(6)
                        })
                    }
                    hasVisibleStickerGroup = true
                }
                fun addWordStickerGroup(group: PhotoboothStickerGroup, stickers: List<String>) {
                    if (group !in visiblePhotoboothStickerGroups) return
                    addStickerGroupHeader(group)
                    stickers.chunked(if (isLandscapeUi()) 4 else 6).forEach { rowItems ->
                        addView(signatureStickerRow(rowItems), LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT,
                            dp(54),
                        ).apply {
                            bottomMargin = dp(6)
                        })
                    }
                    hasVisibleStickerGroup = true
                }
                if (!isLandscapeUi()) {
                    val portraitStickers = visiblePortraitImageStickers()
                    if (portraitStickers.isNotEmpty()) {
                        addView(TextView(this@MainActivity).apply {
                            text = "Cute Icons"
                            textSize = 12f
                            setTextColor(COLOR_MUTED)
                            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                            includeFontPadding = false
                            setPadding(0, 0, 0, dp(7))
                        })
                        addView(signatureImageStickerCarousel(portraitStickers), LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT,
                            dp(78),
                        ).apply {
                            bottomMargin = dp(8)
                        })
                        hasVisibleStickerGroup = true
                    }
                } else {
                    addImageStickerGroup(PhotoboothStickerGroup.CUTE_STICKERS, CUTE_STICKER_OPTIONS)
                    addImageStickerGroup(PhotoboothStickerGroup.CUTE_HATS, HAT_STICKER_OPTIONS)
                    addImageStickerGroup(PhotoboothStickerGroup.CUTE_WIGS, WIG_STICKER_OPTIONS)
                    addImageStickerGroup(PhotoboothStickerGroup.CUTE_GREETINGS, CUTE_GREETING_STICKER_OPTIONS)
                    addImageStickerGroup(PhotoboothStickerGroup.MENTAL_HEALTH, MENTAL_HEALTH_STICKER_OPTIONS)
                    addImageStickerGroup(PhotoboothStickerGroup.HALLOWEEN_STICKERS, HALLOWEEN_STICKER_OPTIONS)
                    addImageStickerGroup(PhotoboothStickerGroup.CUTE_EYE_STICKERS, CUTE_EYE_STICKER_OPTIONS)
                    SIGNATURE_STICKER_GROUPS.forEach { group ->
                        addWordStickerGroup(group.first, group.second)
                    }
                }
                if (!hasVisibleStickerGroup) {
                    addView(optionDescription("No sticker groups are enabled. Turn on at least one group in Admin Layout."))
                }
            })
        }
        return if (isLandscapeUi()) {
            LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setBackgroundColor(COLOR_HEADER)
                setPadding(dp(34), dp(18), dp(34), dp(22))
                addView(editor, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1.25f).apply {
                    marginEnd = dp(18)
                })
                addView(LinearLayout(this@MainActivity).apply {
                    orientation = LinearLayout.VERTICAL
                    addView(ScrollView(this@MainActivity).apply {
                        tag = PHOTOBOOTH_DECOR_SCROLL_TAG
                        isFillViewport = false
                        background = roundedDrawable(COLOR_HEADER_PANEL, 8, COLOR_HEADER_BORDER)
                        addView(LinearLayout(this@MainActivity).apply {
                            orientation = LinearLayout.VERTICAL
                            setPadding(dp(18), dp(18), dp(18), dp(18))
                            addView(TextView(this@MainActivity).apply {
                                text = "Decorate"
                                textSize = 22f
                                setTextColor(Color.WHITE)
                                typeface = Typeface.DEFAULT_BOLD
                                includeFontPadding = false
                                setPadding(0, 0, 0, dp(10))
                            })
                            addView(tools)
                        })
                        setOnScrollChangeListener { _, _, scrollY, _, _ ->
                            photoboothDecorScrollY = scrollY
                        }
                        post { scrollTo(0, photoboothDecorScrollY) }
                    }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f).apply {
                        bottomMargin = dp(12)
                    })
                    addView(ScrollView(this@MainActivity).apply {
                        isFillViewport = false
                        background = roundedDrawable(COLOR_HEADER_PANEL, 8, COLOR_HEADER_BORDER)
                        addView(LinearLayout(this@MainActivity).apply {
                            orientation = LinearLayout.VERTICAL
                            setPadding(dp(18), dp(18), dp(18), dp(18))
                            addView(TextView(this@MainActivity).apply {
                                text = "Template"
                                textSize = 22f
                                setTextColor(Color.WHITE)
                                typeface = Typeface.DEFAULT_BOLD
                                includeFontPadding = false
                                setPadding(0, 0, 0, dp(10))
                            })
                            if (photoboothLockAdminTemplate) {
                                addView(optionDescription("The admin template is locked for this session."))
                            } else {
                                addView(photoboothLandscapeTemplateMenu(
                                    templates = visibleCustomerBoothTemplates(),
                                    targetStep = PHOTOBOOTH_SIGN_STEP,
                                ))
                            }
                        })
                        setOnScrollChangeListener { _, _, scrollY, _, _ ->
                            photoboothTemplateScrollY = scrollY
                        }
                        post { scrollTo(0, photoboothTemplateScrollY) }
                    }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
                }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 0.75f))
            }
        } else {
            screenScroll(screenColumn().apply {
                addView(sectionHint("SIGN OR DECORATE"))
                addView(tools, LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                ).apply {
                    bottomMargin = dp(14)
                })
                val editorSize = photoboothPortraitEditorSize(layoutPreviewBitmap)
                addView(editor, LinearLayout.LayoutParams(
                    editorSize.first,
                    editorSize.second,
                ).apply {
                    gravity = Gravity.CENTER_HORIZONTAL
                    bottomMargin = dp(14)
                })
                addView(sectionHint("PHOTOBOOTH TEMPLATE"))
                if (photoboothLockAdminTemplate) {
                    addView(optionDescription("The admin template is locked for this session."))
                } else {
                    addView(savedThemeMenu(SavedBoothTheme.Mode.PHOTOBOOTH, PHOTOBOOTH_SIGN_STEP))
                    addView(photoboothTemplateCarousel(), LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        dp(132),
                    ).apply {
                        bottomMargin = dp(10)
                    })
                }
            }).apply {
                tag = PHOTOBOOTH_DECOR_SCROLL_TAG
                setOnScrollChangeListener { _, _, scrollY, _, _ ->
                    photoboothDecorScrollY = scrollY
                }
                post { scrollTo(0, photoboothDecorScrollY) }
            }
        }
    }

    private fun receiptboothPhotoStyleToggle(): View {
        val original = receiptboothFilter == ReceiptboothFilter.ORIGINAL
        return android.widget.ImageButton(this).apply {
            setImageResource(R.drawable.ic_receipt_photo_tone)
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            setPadding(dp(12), dp(12), dp(12), dp(12))
            imageTintList = ColorStateList.valueOf(if (original) COLOR_TEXT else Color.WHITE)
            background = RippleDrawable(
                ColorStateList.valueOf(if (original) COLOR_RIPPLE_DARK else COLOR_RIPPLE_LIGHT),
                roundedDrawable(if (original) Color.WHITE else COLOR_PRINT, 999,
                    if (original) COLOR_BORDER else COLOR_PRINT),
                roundedDrawable(Color.WHITE, 999),
            )
            elevation = dp(6).toFloat()
            isSelected = !original
            contentDescription = if (original) "Switch photos to black and white" else "Switch photos to original"
            tooltipText = if (original) "Black and white" else "Original photo"
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                stateDescription = if (original) "Original photo" else "Black and white"
            }
            setOnClickListener {
                receiptboothFilter = if (receiptboothFilter == ReceiptboothFilter.ORIGINAL) {
                    ReceiptboothFilter.CLASSIC
                } else {
                    ReceiptboothFilter.ORIGINAL
                }
                showStep(RECEIPT_DECOR_STEP)
            }
        }
    }

    private fun photoboothPortraitEditorSize(bitmap: Bitmap?): Pair<Int, Int> {
        val availableWidth = (resources.displayMetrics.widthPixels - dp(40)).coerceAtLeast(dp(220))
        val maxHeight = minOf((resources.displayMetrics.heightPixels * 0.42f).roundToInt(), dp(360))
            .coerceAtLeast(dp(220))
        val ratio = bitmap?.let {
            if (it.width > 0 && it.height > 0) it.width.toFloat() / it.height else null
        } ?: return availableWidth to dp(320)

        var width = availableWidth
        var height = (width / ratio).roundToInt()
        if (height > maxHeight) {
            height = maxHeight
            width = (height * ratio).roundToInt().coerceAtMost(availableWidth)
        }
        return width.coerceAtLeast(dp(160)) to height.coerceAtLeast(dp(190))
    }

    private fun receiptboothPortraitEditorSize(bitmap: Bitmap?): Pair<Int, Int> {
        val availableWidth = (resources.displayMetrics.widthPixels - dp(40)).coerceAtLeast(dp(220))
        val maxHeight = minOf((resources.displayMetrics.heightPixels * 0.54f).roundToInt(), dp(560))
            .coerceAtLeast(dp(360))
        val ratio = bitmap?.let {
            if (it.width > 0 && it.height > 0) it.width.toFloat() / it.height else null
        } ?: return availableWidth to dp(460)

        var width = availableWidth
        var height = (width / ratio).roundToInt()
        if (height > maxHeight) {
            height = maxHeight
            width = (height * ratio).roundToInt().coerceAtMost(availableWidth)
        }
        return width.coerceAtLeast(dp(190)) to height.coerceAtLeast(dp(360))
    }

    private fun signatureDecorTabs(iconOnly: Boolean = false): View = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        if (iconOnly) {
            gravity = Gravity.CENTER
            setPadding(dp(8), dp(8), dp(8), dp(8))
            clipChildren = false
            clipToPadding = false
        } else {
            setPadding(dp(4), dp(4), dp(4), dp(4))
            background = roundedDrawable(if (isLandscapeUi()) COLOR_HEADER else COLOR_PANEL, 8, COLOR_HEADER_BORDER)
        }
        listOf(
            PhotoboothDecorMode.STICKERS to "Cute Icons",
            PhotoboothDecorMode.SIGNATURE to "Signature",
        ).forEachIndexed { index, option ->
            val selected = photoboothDecorMode == option.first
            val tab: View = if (iconOnly) {
                signatureActionIcon(
                    if (option.first == PhotoboothDecorMode.STICKERS) R.drawable.ic_receipt_stickers else R.drawable.ic_receipt_signature,
                    option.second,
                    selected,
                    COLOR_TEXT,
                )
            } else Button(this@MainActivity).apply {
                text = option.second
                isAllCaps = false
                textSize = 15f
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                includeFontPadding = false
                letterSpacing = 0f
                minWidth = 0
                minHeight = 0
                setPadding(dp(8), 0, dp(8), 0)
                setTextColor(if (selected) Color.WHITE else if (isLandscapeUi()) COLOR_HEADER_TEXT else COLOR_TEXT)
                background = premiumButtonBackground(
                    fillColor = if (selected) COLOR_ACCENT else Color.TRANSPARENT,
                    strokeColor = null,
                    rippleColor = COLOR_RIPPLE_DARK,
                )
                elevation = if (selected) dp(2).toFloat() else 0f
            }
            addView(tab.apply {
                isSelected = selected
                setOnClickListener {
                    photoboothDecorMode = option.first
                    photoboothEraserEnabled = false
                    showStep(decorStepForCurrentMode())
                }
            }, (if (iconOnly) LinearLayout.LayoutParams(dp(48), dp(48))
                else LinearLayout.LayoutParams(0, dp(50), 1f)).apply {
                if (index > 0) marginStart = dp(if (iconOnly) 12 else 4)
            })
        }
    }

    private fun signatureColorSwatch(color: Int, label: String, selected: Boolean, circular: Boolean = false): View = LinearLayout(this).apply {
        gravity = Gravity.CENTER
        orientation = LinearLayout.VERTICAL
        contentDescription = label
        isSelected = selected
        if (circular) tooltipText = label
        background = if (circular) receiptCircularToolBackground(selected) else premiumButtonBackground(
            fillColor = if (selected) COLOR_SELECTED_SURFACE else if (isLandscapeUi()) COLOR_HEADER_PANEL else COLOR_SURFACE,
            strokeColor = if (selected) COLOR_ACCENT else COLOR_BORDER,
            rippleColor = COLOR_RIPPLE_DARK,
        )
        if (circular) elevation = dp(6).toFloat()
        addView(View(this@MainActivity).apply {
            background = roundedDrawable(color, 999, if (color == Color.WHITE) COLOR_BORDER else null)
        }, LinearLayout.LayoutParams(dp(28), dp(28)))
        setOnClickListener {
            photoboothPenColor = color
            photoboothEraserEnabled = false
            showStep(decorStepForCurrentMode())
        }
    }

    private fun receiptboothDesignSelector(vertical: Boolean): View {
        val list = LinearLayout(this).apply {
            orientation = if (vertical) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
            ReceiptboothDesignTemplate.entries.forEachIndexed { index, design ->
                val selected = receiptboothDesignTemplate == design
                addView(receiptboothDesignCard(design, selected), if (vertical) {
                    LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        if (isLandscapeUi()) dp(142) else dp(128),
                    ).apply {
                        if (index > 0) topMargin = dp(8)
                    }
                } else {
                    LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f).apply {
                        if (index > 0) marginStart = dp(8)
                    }
                })
            }
        }
        return if (vertical) {
            ScrollView(this).apply {
                isFillViewport = false
                isVerticalScrollBarEnabled = true
                isNestedScrollingEnabled = true
                overScrollMode = View.OVER_SCROLL_IF_CONTENT_SCROLLS
                addView(list, FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                ))
                setOnScrollChangeListener { _, _, scrollY, _, _ ->
                    receiptboothDesignSelectorScrollY = scrollY
                }
                setOnTouchListener { view, event ->
                    when (event.actionMasked) {
                        MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE ->
                            view.parent?.requestDisallowInterceptTouchEvent(true)
                        MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL ->
                            view.parent?.requestDisallowInterceptTouchEvent(false)
                    }
                    false
                }
                post { scrollTo(0, receiptboothDesignSelectorScrollY) }
            }
        } else {
            list
        }
    }

    private fun receiptboothDesignCard(design: ReceiptboothDesignTemplate, selected: Boolean): View = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER
        setPadding(dp(7), dp(7), dp(7), dp(7))
        background = premiumButtonBackground(
            fillColor = if (selected) COLOR_SELECTED_SURFACE else if (isLandscapeUi()) COLOR_HEADER_PANEL else COLOR_SURFACE,
            strokeColor = if (selected) COLOR_ACCENT else COLOR_BORDER,
            rippleColor = COLOR_RIPPLE_DARK,
        )
        addView(ImageView(this@MainActivity).apply {
            setReceiptboothDesignThumbnail(this, design)
            scaleType = ImageView.ScaleType.FIT_CENTER
            background = roundedDrawable(Color.WHITE, 5, COLOR_BORDER)
            clipToOutline = false
            contentDescription = "${design.displayName} receipt design"
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f).apply {
            bottomMargin = dp(if (isLandscapeUi()) 6 else 4)
        })
        addView(TextView(this@MainActivity).apply {
            text = design.displayName
            textSize = if (isLandscapeUi()) 12f else 10f
            includeFontPadding = false
            gravity = Gravity.CENTER
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setTextColor(if (selected) COLOR_ACCENT else if (isLandscapeUi()) COLOR_HEADER_TEXT else COLOR_TEXT)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        addView(TextView(this@MainActivity).apply {
            text = design.description
            textSize = if (isLandscapeUi()) 9f else 8f
            includeFontPadding = false
            gravity = Gravity.CENTER
            setTextColor(if (isLandscapeUi()) COLOR_HEADER_TEXT else COLOR_MUTED)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(3)
        })
        setOnClickListener {
            receiptboothDesignTemplate = design
            showStep(RECEIPT_DECOR_STEP)
        }
    }

    private fun receiptCircularToolBackground(selected: Boolean): RippleDrawable = RippleDrawable(
        ColorStateList.valueOf(if (selected) COLOR_RIPPLE_LIGHT else COLOR_RIPPLE_DARK),
        roundedDrawable(if (selected) COLOR_PRINT else Color.WHITE, 999,
            if (selected) COLOR_PRINT else COLOR_BORDER),
        roundedDrawable(Color.WHITE, 999),
    )

    private fun signatureActionIcon(iconRes: Int, label: String, selected: Boolean, color: Int): ImageButton =
        ImageButton(this).apply {
            setImageResource(iconRes)
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            setPadding(dp(12), dp(12), dp(12), dp(12))
            contentDescription = label
            tooltipText = label
            isSelected = selected
            imageTintList = android.content.res.ColorStateList(
                arrayOf(intArrayOf(-android.R.attr.state_enabled), intArrayOf()),
                intArrayOf(COLOR_MUTED, if (selected) Color.WHITE else color),
            )
            background = receiptCircularToolBackground(selected)
            elevation = dp(6).toFloat()
        }

    private fun signatureActionButton(label: String, selected: Boolean, color: Int): Button =
        Button(this).apply {
            text = label
            styleSignatureToolButton(this, selected, color)
        }

    private fun showMoreRow(label: String, action: () -> Unit): View =
        Button(this).apply {
            text = label
            styleSecondaryButton(this, COLOR_ACCENT)
            isAllCaps = false
            setOnClickListener { action() }
        }.also { view ->
            view.layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(48),
            ).apply {
                topMargin = dp(4)
                bottomMargin = dp(8)
            }
        }

    private fun visiblePortraitImageStickers(): List<PhotoboothImageStickerOption> = buildList {
        if (PhotoboothStickerGroup.CUTE_STICKERS in visiblePhotoboothStickerGroups) addAll(CUTE_STICKER_OPTIONS)
        if (PhotoboothStickerGroup.CUTE_HATS in visiblePhotoboothStickerGroups) addAll(HAT_STICKER_OPTIONS)
        if (PhotoboothStickerGroup.CUTE_WIGS in visiblePhotoboothStickerGroups) addAll(WIG_STICKER_OPTIONS)
        if (PhotoboothStickerGroup.CUTE_GREETINGS in visiblePhotoboothStickerGroups) addAll(CUTE_GREETING_STICKER_OPTIONS)
        if (PhotoboothStickerGroup.MENTAL_HEALTH in visiblePhotoboothStickerGroups) addAll(MENTAL_HEALTH_STICKER_OPTIONS)
        if (PhotoboothStickerGroup.HALLOWEEN_STICKERS in visiblePhotoboothStickerGroups) addAll(HALLOWEEN_STICKER_OPTIONS)
        if (PhotoboothStickerGroup.CUTE_EYE_STICKERS in visiblePhotoboothStickerGroups) addAll(CUTE_EYE_STICKER_OPTIONS)
    }

    private fun signatureImageStickerCarousel(stickers: List<PhotoboothImageStickerOption>): View =
        HorizontalScrollView(this).apply carousel@ {
            val isReceiptboothCarousel = kioskMode == KioskMode.RECEIPTBOOTH
            isHorizontalScrollBarEnabled = false
            isSmoothScrollingEnabled = true
            setOnScrollChangeListener { _, scrollX, _, _, _ ->
                if (isReceiptboothCarousel) {
                    receiptboothStickerCarouselX = scrollX
                } else {
                    photoboothStickerCarouselX = scrollX
                }
            }
            addView(LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(0, 0, dp(4), 0)
                stickers.forEachIndexed { index, sticker ->
                    addView(FrameLayout(this@MainActivity).apply {
                        contentDescription = sticker.label
                        background = premiumButtonBackground(
                            fillColor = COLOR_SURFACE,
                            strokeColor = COLOR_BORDER,
                            rippleColor = COLOR_RIPPLE_DARK,
                        )
                        setPadding(dp(6), dp(6), dp(6), dp(6))
                        addView(ImageView(this@MainActivity).apply {
                            setImageResource(sticker.drawableResId)
                            scaleType = ImageView.ScaleType.FIT_CENTER
                            adjustViewBounds = false
                        }, FrameLayout.LayoutParams(
                            FrameLayout.LayoutParams.MATCH_PARENT,
                            FrameLayout.LayoutParams.MATCH_PARENT,
                            Gravity.CENTER,
                        ))
                        setOnClickListener {
                            if (isReceiptboothCarousel) {
                                receiptboothStickerCarouselX = this@carousel.scrollX
                            } else {
                                photoboothStickerCarouselX = this@carousel.scrollX
                            }
                            photoboothDecorMode = PhotoboothDecorMode.STICKERS
                            photoboothStickers += PhotoboothSticker(
                                text = sticker.label,
                                color = Color.WHITE,
                                drawableResId = sticker.drawableResId,
                                centerX = 0.5f,
                                centerY = 0.5f,
                                sizeFraction = 0.18f,
                                rotationDegrees = 0f,
                            )
                            selectedPhotoboothStickerIndex = photoboothStickers.lastIndex
                            photoboothDecorScrollY = currentPhotoboothDecorScrollView()?.scrollY
                                ?: photoboothDecorScrollY
                            showStep(decorStepForCurrentMode())
                        }
                    }, LinearLayout.LayoutParams(dp(70), LinearLayout.LayoutParams.MATCH_PARENT).apply {
                        if (index > 0) marginStart = dp(6)
                    })
                }
            }, FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.MATCH_PARENT,
            ))
            post {
                scrollTo(
                    if (isReceiptboothCarousel) receiptboothStickerCarouselX else photoboothStickerCarouselX,
                    0,
                )
            }
        }

    private fun signatureImageStickerRow(stickers: List<PhotoboothImageStickerOption>): View = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER
        stickers.forEachIndexed { index, sticker ->
            addView(FrameLayout(this@MainActivity).apply {
                contentDescription = sticker.label
                background = premiumButtonBackground(
                    fillColor = COLOR_SURFACE,
                    strokeColor = COLOR_BORDER,
                    rippleColor = COLOR_RIPPLE_DARK,
                )
                setPadding(dp(6), dp(6), dp(6), dp(6))
                addView(ImageView(this@MainActivity).apply {
                    setImageResource(sticker.drawableResId)
                    scaleType = ImageView.ScaleType.FIT_CENTER
                    adjustViewBounds = false
                }, FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    Gravity.CENTER,
                ))
                setOnClickListener {
                    photoboothDecorMode = PhotoboothDecorMode.STICKERS
                    photoboothStickers += PhotoboothSticker(
                        text = sticker.label,
                        color = Color.WHITE,
                        drawableResId = sticker.drawableResId,
                        centerX = 0.5f,
                        centerY = 0.5f,
                        sizeFraction = 0.18f,
                        rotationDegrees = 0f,
                    )
                    selectedPhotoboothStickerIndex = photoboothStickers.lastIndex
                    if (!isLandscapeUi()) {
                        photoboothPortraitCuteIconsExpanded = false
                        photoboothDecorScrollY = 0
                    }
                    showStep(decorStepForCurrentMode())
                }
            }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f).apply {
                if (index > 0) marginStart = dp(4)
                if (index < stickers.lastIndex) marginEnd = dp(4)
            })
        }
        if (stickers.size < if (isLandscapeUi()) 4 else 5) {
            repeat((if (isLandscapeUi()) 4 else 5) - stickers.size) {
                addView(View(this@MainActivity), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f).apply {
                    marginStart = dp(4)
                })
            }
        }
    }

    private fun signatureStickerRow(stickers: List<String>): View = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER
        stickers.forEachIndexed { index, sticker ->
            val stickerColor = stickerColorFor(sticker)
            addView(Button(this@MainActivity).apply {
                text = sticker
                styleStickerButton(this, stickerColor)
                setOnClickListener {
                    photoboothDecorMode = PhotoboothDecorMode.STICKERS
                    photoboothStickers += PhotoboothSticker(
                        text = sticker,
                        color = stickerColor,
                        centerX = 0.5f,
                        centerY = 0.5f,
                        sizeFraction = 0.12f,
                        rotationDegrees = 0f,
                    )
                    selectedPhotoboothStickerIndex = photoboothStickers.lastIndex
                    if (!isLandscapeUi()) {
                        photoboothPortraitCuteIconsExpanded = false
                        photoboothDecorScrollY = 0
                    }
                    showStep(decorStepForCurrentMode())
                }
            }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f).apply {
                if (index > 0) marginStart = dp(4)
                if (index < stickers.lastIndex) marginEnd = dp(4)
            })
        }
        if (stickers.size < if (isLandscapeUi()) 4 else 6) {
            repeat((if (isLandscapeUi()) 4 else 6) - stickers.size) {
                addView(View(this@MainActivity), LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f).apply {
                    marginStart = dp(4)
                })
            }
        }
    }

    private fun stickerColorFor(sticker: String): Int {
        val index = kotlin.math.abs(sticker.hashCode()) % SIGNATURE_STICKER_COLORS.size
        return SIGNATURE_STICKER_COLORS[index]
    }

    private fun buildIdReviewScreen(): View {
        val column = screenColumn()
        val controls = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        controls.addView(sectionHint("ID PHOTO LAYOUT"))
        controls.addView(segmentedControl(
            options = PhotoLayoutComposer.IdLayout.entries,
            selected = idLayout,
            label = { it.displayName },
        ) { layout ->
                idLayout = layout
                showStep(REVIEW_STEP)
        })
        controls.addView(optionDescription(idLayout.description))
        controls.addView(sectionHint("PHOTO BACKGROUND"))
        controls.addView(segmentedControl(
            options = IdBackgroundProcessor.Background.entries,
            selected = idBackground,
            label = { it.displayName },
        ) { background ->
            if (!isBusy) selectIdBackground(background)
        })
        controls.addView(optionDescription(idBackground.description))
        layoutPreviewBitmap?.recycle()
        val portraitPreview = when (idBackground) {
            IdBackgroundProcessor.Background.ORIGINAL -> previewBitmap
            else -> idBackgroundPreviewBitmap ?: previewBitmap
        }
        layoutPreviewBitmap = portraitPreview?.let { bitmap ->
            PhotoLayoutComposer.composeIdSheet(
                image = bitmap,
                paperSize = paperSize,
                layout = idLayout,
                dpi = PREVIEW_LAYOUT_DPI,
                imagePlacement = idPhotoPlacement,
                orientation = printOrientation,
                prepareForPrinter = false,
            )
        }
        val preview = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            addView(previewPanel(layoutPreviewBitmap, if (isLandscapeUi()) dp(380) else dp(340)))
        }
        if (isLandscapeUi()) {
            column.orientation = LinearLayout.HORIZONTAL
            column.gravity = Gravity.CENTER_VERTICAL
            column.addView(controls, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(18)
            })
            column.addView(preview, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = dp(18)
            })
        } else {
            column.addView(controls)
            column.addView(preview)
        }
        return screenScroll(column)
    }

    private fun buildIdFacePositionScreen(): View {
        val column = screenColumn()
        val editorPane = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        val previewPane = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        val portraitPreview = when (idBackground) {
            IdBackgroundProcessor.Background.ORIGINAL -> previewBitmap
            else -> idBackgroundPreviewBitmap ?: previewBitmap
        }
        var previewImageView: ImageView? = null
        fun refreshPrintPreview() {
            val source = portraitPreview ?: return
            if (screenState != ScreenState.KIOSK || currentStep != ID_FACE_STEP || isBusy) return
            val oldPreview = layoutPreviewBitmap
            val nextPreview = PhotoLayoutComposer.composeIdSheet(
                image = source,
                paperSize = paperSize,
                layout = idLayout,
                dpi = PREVIEW_LAYOUT_DPI,
                imagePlacement = idPhotoPlacement,
                orientation = printOrientation,
                prepareForPrinter = false,
            )
            layoutPreviewBitmap = nextPreview
            previewImageView?.setImageBitmap(nextPreview)
            if (oldPreview != null && oldPreview !== nextPreview && !oldPreview.isRecycled) {
                previewImageView?.post {
                    if (!oldPreview.isRecycled) oldPreview.recycle()
                }
            }
        }
        editorPane.addView(sectionHint("FACE POSITION"))
        if (portraitPreview == null) {
            editorPane.addView(optionDescription("Choose or capture an ID portrait first."))
        } else {
            editorPane.addView(IdPhotoAdjustmentView(this, portraitPreview).apply {
                setEditorState(
                    placement = idPhotoPlacement,
                    onPlacementChanged = { placement ->
                        idPhotoPlacement = placement
                    },
                    onPlacementFinished = {
                        stepContainer.post {
                            refreshPrintPreview()
                        }
                    },
                )
            }, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                if (isLandscapeUi()) dp(390) else dp(360),
            ).apply {
                bottomMargin = dp(14)
            })
        }
        layoutPreviewBitmap?.recycle()
        layoutPreviewBitmap = portraitPreview?.let { bitmap ->
            PhotoLayoutComposer.composeIdSheet(
                image = bitmap,
                paperSize = paperSize,
                layout = idLayout,
                dpi = PREVIEW_LAYOUT_DPI,
                imagePlacement = idPhotoPlacement,
                orientation = printOrientation,
                prepareForPrinter = false,
            )
        }
        previewPane.addView(sectionHint("PRINT PREVIEW"))
        previewPane.addView(previewPanel(layoutPreviewBitmap, if (isLandscapeUi()) dp(390) else dp(340)) { imageView ->
            previewImageView = imageView
        })
        if (isLandscapeUi()) {
            column.orientation = LinearLayout.HORIZONTAL
            column.gravity = Gravity.CENTER_VERTICAL
            column.addView(editorPane, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(18)
            })
            column.addView(previewPane, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = dp(18)
            })
        } else {
            column.addView(editorPane)
            column.addView(previewPane)
        }
        return screenScroll(column)
    }

    private fun previewPanel(bitmap: Bitmap?, height: Int, onImageViewReady: ((ImageView) -> Unit)? = null): View = FrameLayout(this).apply {
        background = roundedDrawable(COLOR_PREVIEW, 8, COLOR_BORDER)
        setPadding(dp(3), dp(3), dp(3), dp(3))
        addView(ImageView(this@MainActivity).apply {
            scaleType = ImageView.ScaleType.FIT_CENTER
            contentDescription = "Photo preview"
            bitmap?.let { setImageBitmap(it) }
            onImageViewReady?.invoke(this)
        }, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, height))
    }

    private fun sectionHint(textValue: String): View = TextView(this).apply {
        text = textValue
        textSize = 12f
        setTextColor(COLOR_ACCENT)
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        includeFontPadding = false
        setPadding(dp(2), dp(20), 0, dp(11))
    }

    private fun collapsibleAdminSectionHeader(title: String, expanded: Boolean, onClick: () -> Unit): View =
        LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(12), dp(12), dp(12))
            background = interactiveSurfaceBackground(COLOR_SURFACE, COLOR_BORDER)
            addView(TextView(this@MainActivity).apply {
                text = title
                textSize = 12f
                setTextColor(COLOR_ACCENT)
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                includeFontPadding = false
            }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            addView(TextView(this@MainActivity).apply {
                text = if (expanded) "Hide" else "Show"
                textSize = 13f
                setTextColor(COLOR_MUTED)
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                includeFontPadding = false
            })
            setOnClickListener { onClick() }
        }.also { view ->
            view.layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(10)
                bottomMargin = dp(8)
            }
        }

    private fun optionDescription(value: String): View = TextView(this).apply {
        text = value
        textSize = 13f
        setTextColor(COLOR_MUTED)
        gravity = Gravity.CENTER
        includeFontPadding = false
        setPadding(dp(12), dp(11), dp(12), dp(14))
    }

    private fun adminGearRow(): View = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.END or Gravity.CENTER_VERTICAL
        addView(TextView(this@MainActivity).apply {
            text = adminTab.displayName
            textSize = 13f
            setTextColor(COLOR_MUTED)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            gravity = Gravity.CENTER_VERTICAL
            includeFontPadding = false
        }, LinearLayout.LayoutParams(0, dp(44), 1f).apply {
            marginEnd = dp(10)
        })
        addView(Button(this@MainActivity).apply {
            text = ""
            contentDescription = if (adminTabsExpanded) "Hide admin sections" else "Show admin sections"
            minWidth = 0
            minHeight = 0
            setPadding(0, 0, 0, 0)
            setCompoundDrawablesWithIntrinsicBounds(android.R.drawable.ic_menu_manage, 0, 0, 0)
            compoundDrawableTintList = ColorStateList.valueOf(COLOR_ACCENT)
            background = premiumButtonBackground(
                fillColor = COLOR_SURFACE,
                strokeColor = COLOR_BORDER,
                rippleColor = COLOR_RIPPLE_DARK,
            )
            setOnClickListener {
                adminTabsExpanded = !adminTabsExpanded
                adminScrollY = 0
                attachAdminScreen(restoreScroll = false)
                updateFooter()
            }
        }, LinearLayout.LayoutParams(dp(44), dp(44)))
    }

    private fun adminTabSelector(tabs: List<AdminTab>): View {
        if (isLandscapeUi() || tabs.size <= 3) {
            return segmentedControl(
                options = tabs,
                selected = adminTab,
                label = { it.displayName },
                onSelected = ::selectAdminTab,
            )
        }
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            tabs.chunked(2).forEachIndexed { rowIndex, rowTabs ->
                addView(segmentedControl(
                    options = rowTabs,
                    selected = adminTab,
                    label = { it.displayName },
                    onSelected = ::selectAdminTab,
                ), LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                ).apply {
                    if (rowIndex > 0) topMargin = dp(6)
                })
            }
        }
    }

    private fun <T> segmentedControl(
        options: List<T>,
        selected: T,
        label: (T) -> String,
        onSelected: (T) -> Unit,
    ): View = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        setPadding(dp(4), dp(4), dp(4), dp(4))
        background = roundedDrawable(COLOR_PANEL, 8)
        options.forEachIndexed { index, option ->
            addView(Button(this@MainActivity).apply {
                text = label(option)
                isAllCaps = false
                textSize = 12f
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                includeFontPadding = false
                letterSpacing = 0f
                maxLines = 2
                minWidth = 0
                minHeight = 0
                setPadding(dp(6), 0, dp(6), 0)
                setTextColor(if (option == selected) Color.WHITE else COLOR_TEXT)
                background = premiumButtonBackground(
                    fillColor = if (option == selected) COLOR_ACCENT else COLOR_PANEL,
                    rippleColor = if (option == selected) COLOR_RIPPLE_LIGHT else COLOR_RIPPLE_DARK,
                )
                elevation = if (option == selected) dp(2).toFloat() else 0f
                setOnClickListener { onSelected(option) }
            }, LinearLayout.LayoutParams(0, dp(54), 1f).apply {
                if (index > 0) marginStart = dp(2)
                if (index < options.lastIndex) marginEnd = dp(2)
            })
        }
    }

    private fun receiptboothTemplateMenu(
        templates: List<ReceiptboothTemplate> = ReceiptboothTemplate.entries,
        onSelectionChanged: () -> Unit = {},
    ): View = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        val cardHeight = if (isLandscapeUi()) dp(272) else dp(420)
        val cards = mutableListOf<LinearLayout>()
        val titles = mutableListOf<TextView>()
        val initialIndex = templates.indexOf(receiptboothTemplate).coerceAtLeast(0)
        val carousel = ReceiptTemplateCarousel(
            this@MainActivity,
            if (isLandscapeUi()) dp(190) else dp(250),
            dp(14),
            initialIndex,
        )
        templates.forEachIndexed { index, template ->
            val card = LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                setPadding(dp(8), dp(8), dp(8), dp(8))
                elevation = dp(2).toFloat()
                contentDescription = "${template.displayName}, template ${index + 1} of ${templates.size}"
                addView(ImageView(this@MainActivity).apply {
                    scaleType = ImageView.ScaleType.FIT_CENTER
                    setImageResource(template.previewResId)
                    background = roundedDrawable(Color.WHITE, 6)
                    importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
                addView(TextView(this@MainActivity).apply {
                    text = template.displayName
                    textSize = 15f
                    typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                    gravity = Gravity.CENTER
                    includeFontPadding = false
                    setPadding(0, dp(8), 0, 0)
                    titles += this
                }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(34)))
                setOnClickListener {
                    if (selectedThemeIds.containsKey(SavedBoothTheme.Mode.RECEIPTBOOTH)) carousel.onSelected?.invoke(index)
                    else carousel.select(index)
                }
            }
            cards += card
            carousel.track.addView(card, LinearLayout.LayoutParams(dp(190), cardHeight))
        }
        addView(carousel, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, cardHeight + dp(8)))
        val navigation = LinearLayout(this@MainActivity).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        fun arrow(iconResId: Int, description: String, direction: Int) = android.widget.ImageButton(this@MainActivity).apply {
            setImageResource(iconResId)
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            setPadding(dp(12), dp(12), dp(12), dp(12))
            imageTintList = android.content.res.ColorStateList.valueOf(if (isLandscapeUi()) Color.WHITE else COLOR_TEXT)
            background = premiumButtonBackground(
                fillColor = if (isLandscapeUi()) COLOR_HEADER_PANEL else COLOR_SURFACE,
                strokeColor = if (isLandscapeUi()) COLOR_HEADER_BORDER else COLOR_BORDER,
                rippleColor = COLOR_RIPPLE_DARK,
            )
            contentDescription = description
            setOnClickListener { carousel.select(carousel.selectedIndex + direction) }
        }
        val previous = arrow(R.drawable.ic_receipt_chevron_left, "Previous receipt template", -1)
        val next = arrow(R.drawable.ic_receipt_chevron_right, "Next receipt template", 1)
        val position = TextView(this@MainActivity).apply {
            textSize = 13f
            gravity = Gravity.CENTER
            setTextColor(if (isLandscapeUi()) Color.WHITE else COLOR_TEXT)
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        navigation.addView(previous, LinearLayout.LayoutParams(dp(48), dp(48)))
        navigation.addView(position, LinearLayout.LayoutParams(dp(100), dp(48)))
        navigation.addView(next, LinearLayout.LayoutParams(dp(48), dp(48)))
        addView(navigation, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(56)))
        fun refreshSelection(index: Int) {
            cards.forEachIndexed { cardIndex, card ->
                val selected = cardIndex == index && selectedThemeIds[SavedBoothTheme.Mode.RECEIPTBOOTH] == null
                card.isSelected = selected
                card.background = premiumButtonBackground(
                    fillColor = if (selected) COLOR_PRINT else COLOR_SURFACE,
                    strokeColor = if (selected) COLOR_PRINT else COLOR_BORDER,
                    rippleColor = if (selected) COLOR_RIPPLE_LIGHT else COLOR_RIPPLE_DARK,
                )
                titles[cardIndex].setTextColor(if (selected) Color.WHITE else COLOR_TEXT)
            }
            position.text = "${index + 1}  /  ${templates.size}"
            previous.isEnabled = index > 0
            previous.alpha = if (previous.isEnabled) 1f else 0.3f
            next.isEnabled = index < templates.lastIndex
            next.alpha = if (next.isEnabled) 1f else 0.3f
        }
        carousel.onSelected = selection@ { index ->
            val template = templates[index]
            if (selectedThemeIds.containsKey(SavedBoothTheme.Mode.RECEIPTBOOTH)) {
                restoreCustomerTheme(SavedBoothTheme.Mode.RECEIPTBOOTH)
                receiptboothTemplate = template
                clearThemeDecorations()
                clearBoothPhotos()
                selectedImageUri = null
                selectedImageName = ""
                previewBitmap?.recycle()
                previewBitmap = null
                showStep(RECEIPT_TEMPLATE_STEP)
                return@selection
            }
            if (receiptboothTemplate != template) {
                val scrollY = receiptboothTemplateScrollY
                photoboothSignatureStrokes.clear()
                photoboothSignatureRedoStrokes.clear()
                photoboothStickers.clear()
                clearBoothPhotos()
                receiptboothTemplateScrollY = scrollY
                selectedImageUri = null
                selectedImageName = ""
                previewBitmap?.recycle()
                previewBitmap = null
                selectedPhotoboothStickerIndex = -1
                receiptboothTemplate = template
                onSelectionChanged()
                updateFooter()
            }
            refreshSelection(index)
        }
        refreshSelection(initialIndex)
    }

    private fun receiptboothPhotoTile(): View = FrameLayout(this).apply {
        val hasPhoto = boothPreviewBitmaps.isNotEmpty()
        background = roundedDrawable(
            if (hasPhoto) COLOR_PREVIEW else if (isLandscapeUi()) COLOR_HEADER_PANEL else COLOR_PANEL,
            8,
            if (hasPhoto) COLOR_PRINT else if (isLandscapeUi()) COLOR_HEADER_BORDER else COLOR_BORDER,
        )
        if (hasPhoto) {
            addView(ImageView(this@MainActivity).apply {
                scaleType = ImageView.ScaleType.CENTER_CROP
                setImageBitmap(boothPreviewBitmaps.last())
                contentDescription = "Receiptbooth photo"
            }, FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT,
            ))
        } else {
            addView(TextView(this@MainActivity).apply {
                text = "1"
                textSize = 28f
                setTextColor(if (isLandscapeUi()) COLOR_CAMERA else COLOR_MUTED)
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
            }, FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT,
            ))
        }
    }

    private fun photoboothLandscapeTemplateMenu(
        templates: List<PhotoLayoutComposer.BoothTemplate> = visibleCustomerBoothTemplates(),
        targetStep: Int = REVIEW_STEP,
        onTemplateSelected: () -> Unit = {},
    ): View {
        val rows = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }
        templates.chunked(2).forEachIndexed { rowIndex, rowItems ->
            rows.addView(LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                rowItems.forEachIndexed { columnIndex, template ->
                    val selected = boothTemplate == template && selectedThemeIds[SavedBoothTheme.Mode.PHOTOBOOTH] == null
                    addView(LinearLayout(this@MainActivity).apply {
                        orientation = LinearLayout.VERTICAL
                        gravity = Gravity.CENTER
                        setPadding(dp(5), dp(5), dp(5), dp(5))
                        background = premiumButtonBackground(
                            fillColor = if (selected) COLOR_PRINT else COLOR_SURFACE,
                            strokeColor = if (selected) COLOR_PRINT else COLOR_BORDER,
                            rippleColor = if (selected) COLOR_RIPPLE_LIGHT else COLOR_RIPPLE_DARK,
                        )
                        elevation = if (selected) dp(3).toFloat() else 0f
                        addView(FrameLayout(this@MainActivity).apply {
                            background = roundedDrawable(Color.WHITE, 6)
                            addView(ImageView(this@MainActivity).apply {
                                scaleType = ImageView.ScaleType.CENTER_CROP
                                bundledBoothTemplateResourceId(template)?.let { resourceId ->
                                    setImageResource(resourceId)
                                } ?: setImageBitmap(customerBoothTemplatePreview(template))
                            }, FrameLayout.LayoutParams(
                                FrameLayout.LayoutParams.MATCH_PARENT,
                                FrameLayout.LayoutParams.MATCH_PARENT,
                            ))
                        }, LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT,
                            0,
                            1f,
                        ))
                        addView(TextView(this@MainActivity).apply {
                            text = template.displayName
                            textSize = 13f
                            setTextColor(if (selected) Color.WHITE else COLOR_TEXT)
                            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                            gravity = Gravity.CENTER
                            includeFontPadding = false
                            maxLines = 1
                            ellipsize = TextUtils.TruncateAt.END
                            setPadding(dp(3), dp(6), dp(3), dp(2))
                        }, LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT,
                            dp(25),
                        ))
                        setOnClickListener {
                            if (boothTemplate != template || selectedThemeIds.containsKey(SavedBoothTheme.Mode.PHOTOBOOTH)) {
                                photoboothSignatureStrokes.clear()
                                photoboothSignatureRedoStrokes.clear()
                                photoboothStickers.clear()
                                selectedPhotoboothStickerIndex = -1
                            }
                            restoreCustomerTheme(SavedBoothTheme.Mode.PHOTOBOOTH)
                            boothTemplate = template
                            onTemplateSelected()
                            showStep(targetStep)
                        }
                    }, LinearLayout.LayoutParams(0, dp(124), 1f).apply {
                        if (columnIndex > 0) marginStart = dp(7)
                        if (columnIndex < rowItems.lastIndex) marginEnd = dp(7)
                    })
                }
                if (rowItems.size == 1) {
                    addView(View(this@MainActivity), LinearLayout.LayoutParams(0, dp(124), 1f).apply {
                        marginStart = dp(7)
                    })
                }
            }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(124)).apply {
                if (rowIndex > 0) topMargin = dp(8)
            })
        }
        rows.addView(savedThemeMenu(SavedBoothTheme.Mode.PHOTOBOOTH, targetStep))
        return rows
    }

    private fun photoboothTemplateCarousel(
        templates: List<PhotoLayoutComposer.BoothTemplate> = visibleCustomerBoothTemplates(),
        targetStep: Int = PHOTOBOOTH_SIGN_STEP,
    ): View = HorizontalScrollView(this).apply carousel@ {
        isHorizontalScrollBarEnabled = false
        setOnScrollChangeListener { _, scrollX, _, _, _ ->
            photoboothTemplateCarouselX = scrollX
        }
        addView(LinearLayout(this@MainActivity).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 0, dp(4), 0)
            templates.forEachIndexed { index, template ->
                val selected = boothTemplate == template && selectedThemeIds[SavedBoothTheme.Mode.PHOTOBOOTH] == null
                addView(LinearLayout(this@MainActivity).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER
                    setPadding(dp(5), dp(5), dp(5), dp(5))
                    background = premiumButtonBackground(
                        fillColor = if (selected) COLOR_PRINT else COLOR_SURFACE,
                        strokeColor = if (selected) COLOR_PRINT else COLOR_BORDER,
                        rippleColor = if (selected) COLOR_RIPPLE_LIGHT else COLOR_RIPPLE_DARK,
                    )
                    elevation = if (selected) dp(3).toFloat() else 0f
                    addView(FrameLayout(this@MainActivity).apply {
                        background = roundedDrawable(Color.WHITE, 6)
                        addView(ImageView(this@MainActivity).apply {
                            scaleType = ImageView.ScaleType.CENTER_CROP
                            bundledBoothTemplateResourceId(template)?.let { resourceId ->
                                setImageResource(resourceId)
                            } ?: setImageBitmap(customerBoothTemplatePreview(template))
                        }, FrameLayout.LayoutParams(
                            FrameLayout.LayoutParams.MATCH_PARENT,
                            FrameLayout.LayoutParams.MATCH_PARENT,
                        ))
                    }, LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        0,
                        1f,
                    ))
                    addView(TextView(this@MainActivity).apply {
                        text = template.displayName
                        textSize = 12f
                        setTextColor(if (selected) Color.WHITE else COLOR_TEXT)
                        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                        gravity = Gravity.CENTER
                        includeFontPadding = false
                        maxLines = 1
                        ellipsize = TextUtils.TruncateAt.END
                        setPadding(dp(3), dp(5), dp(3), 0)
                    }, LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        dp(23),
                    ))
                    setOnClickListener {
                        if (boothTemplate != template || selectedThemeIds.containsKey(SavedBoothTheme.Mode.PHOTOBOOTH)) {
                            photoboothSignatureStrokes.clear()
                            photoboothSignatureRedoStrokes.clear()
                            photoboothStickers.clear()
                            selectedPhotoboothStickerIndex = -1
                        }
                        restoreCustomerTheme(SavedBoothTheme.Mode.PHOTOBOOTH)
                        boothTemplate = template
                        photoboothTemplateCarouselX = this@carousel.scrollX
                        showStep(targetStep)
                    }
                }, LinearLayout.LayoutParams(dp(132), LinearLayout.LayoutParams.MATCH_PARENT).apply {
                    if (index > 0) marginStart = dp(8)
                })
            }
        }, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.WRAP_CONTENT,
            FrameLayout.LayoutParams.MATCH_PARENT,
        ))
        post { scrollTo(photoboothTemplateCarouselX, 0) }
    }

    private fun customerBoothTemplatePreview(template: PhotoLayoutComposer.BoothTemplate): Bitmap {
        val draft = themeSessionDrafts[SavedBoothTheme.Mode.PHOTOBOOTH]
        if (template != PhotoLayoutComposer.BoothTemplate.CUSTOM || draft == null) return templatePreviewBitmap(template)
        val selected = captureThemeLayout(SavedBoothTheme.Mode.PHOTOBOOTH)
        return try {
            applyThemeLayout(SavedBoothTheme.Mode.PHOTOBOOTH, draft)
            templatePreviewBitmap(template)
        } finally { applyThemeLayout(SavedBoothTheme.Mode.PHOTOBOOTH, selected) }
    }

    private fun visibleCustomerBoothTemplates(): List<PhotoLayoutComposer.BoothTemplate> =
        PhotoLayoutComposer.BoothTemplate.entries.filter { it in visibleBoothTemplates }
            .ifEmpty { listOf(PhotoLayoutComposer.BoothTemplate.DOUBLE_STRIP) }

    private fun updateVisibleBoothTemplate(template: PhotoLayoutComposer.BoothTemplate, checked: Boolean) {
        val next = visibleBoothTemplates.toMutableSet()
        if (checked) {
            next += template
        } else if (next.size > 1) {
            next -= template
        } else {
            showStatusMessage("At least one photobooth template must stay visible", true)
        }
        visibleBoothTemplates = next
        if (boothTemplate !in visibleBoothTemplates) {
            boothTemplate = visibleCustomerBoothTemplates().first()
            photoboothTemplateScrollY = 0
        }
    }

    private fun updateVisiblePhotoboothStickerGroup(group: PhotoboothStickerGroup, checked: Boolean) {
        val next = visiblePhotoboothStickerGroups.toMutableSet()
        if (checked) {
            next += group
        } else if (next.size > 1) {
            next -= group
        } else {
            showStatusMessage("At least one Cute Icons group must stay visible", true)
        }
        visiblePhotoboothStickerGroups = next
    }

    private fun orientationModeSelector(
        selectedOrientation: PhotoLayoutComposer.PrintOrientation,
        selectedColor: Int,
        onSelected: (PhotoLayoutComposer.PrintOrientation) -> Unit,
    ): View = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        setPadding(dp(4), dp(4), dp(4), dp(4))
        background = roundedDrawable(COLOR_PANEL, 8)
        PhotoLayoutComposer.PrintOrientation.entries.forEachIndexed { index, orientation ->
            val selected = selectedOrientation == orientation
            addView(Button(this@MainActivity).apply {
                text = orientation.displayName
                isAllCaps = false
                textSize = 15f
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                includeFontPadding = false
                letterSpacing = 0f
                minWidth = 0
                minHeight = 0
                setPadding(dp(12), 0, dp(12), 0)
                setTextColor(if (selected) Color.WHITE else COLOR_TEXT)
                setCompoundDrawablesWithIntrinsicBounds(
                    if (orientation == PhotoLayoutComposer.PrintOrientation.PORTRAIT) android.R.drawable.ic_menu_upload else android.R.drawable.ic_menu_crop,
                    0,
                    0,
                    0,
                )
                compoundDrawableTintList = ColorStateList.valueOf(if (selected) Color.WHITE else COLOR_ACCENT)
                compoundDrawablePadding = dp(10)
                background = premiumButtonBackground(
                    fillColor = if (selected) selectedColor else COLOR_SURFACE,
                    strokeColor = if (selected) selectedColor else COLOR_BORDER,
                    rippleColor = if (selected) COLOR_RIPPLE_LIGHT else COLOR_RIPPLE_DARK,
                )
                elevation = if (selected) dp(3).toFloat() else 0f
                setOnClickListener { onSelected(orientation) }
            }, LinearLayout.LayoutParams(0, dp(68), 1f).apply {
                if (index > 0) marginStart = dp(4)
                if (index < PhotoLayoutComposer.PrintOrientation.entries.lastIndex) marginEnd = dp(4)
            })
        }
    }

    private fun selectionRow(title: String, subtitle: String, selected: Boolean, action: () -> Unit): View {
        val check = RadioButton(this).apply {
            isChecked = selected
            isClickable = false
            isFocusable = false
            buttonTintList = ColorStateList(
                arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
                intArrayOf(COLOR_ACCENT, COLOR_MUTED),
            )
        }
        return LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(17), dp(14), dp(13), dp(14))
            background = interactiveSurfaceBackground(
                fillColor = if (selected) COLOR_SELECTED_SURFACE else COLOR_SURFACE,
                strokeColor = if (selected) COLOR_ACCENT else COLOR_BORDER,
            )
            elevation = if (selected) dp(2).toFloat() else 0f
            addView(LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.VERTICAL
                addView(TextView(this@MainActivity).apply {
                    text = title
                    textSize = 16f
                    setTextColor(COLOR_TEXT)
                    typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                    includeFontPadding = false
                })
                addView(TextView(this@MainActivity).apply {
                    text = subtitle
                    textSize = 13f
                    setTextColor(COLOR_MUTED)
                    includeFontPadding = false
                    setPadding(0, dp(5), 0, 0)
                })
            }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            addView(check, LinearLayout.LayoutParams(dp(40), dp(40)))
            setOnClickListener { action() }
        }.also { view ->
            view.layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(10)
            }
        }
    }

    private fun checkboxRow(title: String, subtitle: String, checked: Boolean, action: (Boolean) -> Unit): View {
        val check = CheckBox(this).apply {
            isChecked = checked
            buttonTintList = ColorStateList(
                arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
                intArrayOf(COLOR_ACCENT, COLOR_MUTED),
            )
        }
        return LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(17), dp(14), dp(13), dp(14))
            background = interactiveSurfaceBackground(
                fillColor = if (checked) COLOR_SELECTED_SURFACE else COLOR_SURFACE,
                strokeColor = if (checked) COLOR_ACCENT else COLOR_BORDER,
            )
            addView(LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.VERTICAL
                addView(TextView(this@MainActivity).apply {
                    text = title
                    textSize = 16f
                    setTextColor(COLOR_TEXT)
                    typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                    includeFontPadding = false
                })
                addView(TextView(this@MainActivity).apply {
                    text = subtitle
                    textSize = 13f
                    setTextColor(COLOR_MUTED)
                    includeFontPadding = false
                    setPadding(0, dp(5), 0, 0)
                })
            }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            addView(check, LinearLayout.LayoutParams(dp(44), dp(44)))
            setOnClickListener { action(!checked) }
            check.setOnClickListener { action(check.isChecked) }
        }.also { view ->
            view.layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(10)
            }
        }
    }

    private fun switchRow(
        title: String,
        subtitle: String,
        checked: Boolean,
        enabled: Boolean = true,
        action: (Boolean) -> Unit,
    ): View {
        val toggle = Switch(this).apply {
            isChecked = checked
            isEnabled = enabled
            buttonTintList = ColorStateList(
                arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
                intArrayOf(COLOR_ACCENT, COLOR_MUTED),
            )
        }
        return LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            isEnabled = enabled
            alpha = if (enabled) 1f else 0.62f
            setPadding(dp(17), dp(14), dp(13), dp(14))
            background = interactiveSurfaceBackground(
                fillColor = if (checked) COLOR_SELECTED_SURFACE else COLOR_SURFACE,
                strokeColor = if (checked) COLOR_ACCENT else COLOR_BORDER,
            )
            addView(LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.VERTICAL
                addView(TextView(this@MainActivity).apply {
                    text = title
                    textSize = 16f
                    setTextColor(COLOR_TEXT)
                    typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                    includeFontPadding = false
                })
                addView(TextView(this@MainActivity).apply {
                    text = subtitle
                    textSize = 13f
                    setTextColor(COLOR_MUTED)
                    includeFontPadding = false
                    setPadding(0, dp(5), 0, 0)
                })
            }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            addView(toggle, LinearLayout.LayoutParams(dp(58), dp(42)))
            setOnClickListener {
                if (!enabled) return@setOnClickListener
                val next = !toggle.isChecked
                toggle.isChecked = next
                action(next)
            }
            toggle.setOnClickListener {
                if (enabled) action(toggle.isChecked)
            }
        }.also { view ->
            view.layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(10)
            }
        }
    }

    private fun textInputRow(title: String, subtitle: String, value: String, action: (String) -> Unit): View =
        LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(17), dp(14), dp(17), dp(16))
            background = interactiveSurfaceBackground(COLOR_SURFACE, COLOR_BORDER)
            addView(TextView(this@MainActivity).apply {
                text = title
                textSize = 16f
                setTextColor(COLOR_TEXT)
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                includeFontPadding = false
            })
            addView(TextView(this@MainActivity).apply {
                text = subtitle
                textSize = 13f
                setTextColor(COLOR_MUTED)
                includeFontPadding = false
                setPadding(0, dp(5), 0, dp(10))
            })
            addView(EditText(this@MainActivity).apply {
                setText(value)
                textSize = 16f
                setSingleLine(true)
                maxLines = 1
                setSelectAllOnFocus(true)
                setTextColor(COLOR_TEXT)
                setHintTextColor(COLOR_MUTED)
                hint = "PhotoTags"
                background = roundedDrawable(COLOR_PANEL, 8, COLOR_BORDER)
                setPadding(dp(12), 0, dp(12), 0)
                addTextChangedListener(object : TextWatcher {
                    override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
                    override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
                    override fun afterTextChanged(s: Editable?) {
                        action(s?.toString().orEmpty())
                    }
                })
            }, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(52),
            ))
        }.also { view ->
            view.layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(10)
            }
        }

    private fun businessPairingPanel(): View =
        LinearLayout(this).apply {
            val licenseActive = licenseState.licensed
            orientation = LinearLayout.VERTICAL
            setPadding(dp(17), dp(14), dp(17), dp(16))
            background = interactiveSurfaceBackground(COLOR_SURFACE, COLOR_BORDER)

            addView(TextView(this@MainActivity).apply {
                text = "Business dashboard"
                textSize = 16f
                setTextColor(COLOR_TEXT)
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                includeFontPadding = false
            })
            addView(TextView(this@MainActivity).apply {
                text = if (licenseActive) {
                    businessPairingSummaryText()
                } else {
                    "Activate this device license before using the business dashboard."
                }
                textSize = 13f
                setTextColor(if (!licenseActive) STATUS_WAITING else if (businessPairingState.status == "paired") COLOR_MUTED else STATUS_WAITING)
                includeFontPadding = false
                setPadding(0, dp(5), 0, dp(10))
            })
            val input = EditText(this@MainActivity).apply {
                hint = "123456"
                textSize = 18f
                setSingleLine(true)
                maxLines = 1
                setSelectAllOnFocus(true)
                inputType = InputType.TYPE_CLASS_NUMBER
                isEnabled = licenseActive && !businessPairingBusy
                alpha = if (isEnabled) 1f else 0.45f
                setTextColor(COLOR_TEXT)
                setHintTextColor(COLOR_MUTED)
                background = roundedDrawable(COLOR_PANEL, 8, COLOR_BORDER)
                setPadding(dp(12), 0, dp(12), 0)
            }
            addView(input, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(52),
            ).apply {
                bottomMargin = dp(10)
            })
            addView(LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                addView(Button(this@MainActivity).apply {
                    text = if (businessPairingBusy) "Pairing..." else if (businessPairingState.status == "paired") "Re-pair" else "Pair Device"
                    styleActionButton(this, COLOR_CAMERA)
                    textSize = 14f
                    isEnabled = licenseActive && !businessPairingBusy
                    alpha = if (isEnabled) 1f else 0.45f
                    setOnClickListener { pairBusinessDevice(input.text?.toString().orEmpty()) }
                }, LinearLayout.LayoutParams(0, dp(48), 1f).apply { marginEnd = dp(6) })
                addView(Button(this@MainActivity).apply {
                    text = "Clear"
                    styleSecondaryButton(this, COLOR_ACCENT)
                    isEnabled = licenseActive && !businessPairingBusy && businessPairingState.status == "paired"
                    alpha = if (isEnabled) 1f else 0.45f
                    setOnClickListener { clearBusinessPairing() }
                }, LinearLayout.LayoutParams(0, dp(48), 1f).apply { marginStart = dp(6) })
            })
        }.also { view ->
            view.layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(10)
            }
        }

    private fun paymentPriceInputRow(title: String, subtitle: String, valueCentavos: Int, action: (Int) -> Unit): View =
        LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(17), dp(14), dp(17), dp(16))
            background = interactiveSurfaceBackground(COLOR_SURFACE, COLOR_BORDER)
            addView(TextView(this@MainActivity).apply {
                text = title
                textSize = 16f
                setTextColor(COLOR_TEXT)
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                includeFontPadding = false
            })
            addView(TextView(this@MainActivity).apply {
                text = "$subtitle. Current: ${formatPhpCentavos(valueCentavos)}"
                textSize = 13f
                setTextColor(COLOR_MUTED)
                includeFontPadding = false
                setPadding(0, dp(5), 0, dp(10))
            })
            addView(EditText(this@MainActivity).apply {
                setText((valueCentavos / 100).toString())
                hint = "150"
                textSize = 16f
                setSingleLine(true)
                maxLines = 1
                setSelectAllOnFocus(true)
                inputType = InputType.TYPE_CLASS_NUMBER
                setTextColor(COLOR_TEXT)
                setHintTextColor(COLOR_MUTED)
                background = roundedDrawable(COLOR_PANEL, 8, COLOR_BORDER)
                setPadding(dp(12), 0, dp(12), 0)
                addTextChangedListener(object : TextWatcher {
                    override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
                    override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
                    override fun afterTextChanged(s: Editable?) {
                        val pesos = s?.toString()?.toIntOrNull() ?: return
                        action((pesos * 100).coerceIn(MIN_PAYMENT_CENTAVOS, MAX_PAYMENT_CENTAVOS))
                    }
                })
            }, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(52),
            ))
        }.also { view ->
            view.layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(10)
            }
        }

    private fun showCreateVoucherBatchDialog() {
        var selectedMode: KioskMode? = null
        val modeButton = Button(this).apply {
            text = "Choose booth mode (required)"
            isAllCaps = false
            setOnClickListener {
                AlertDialog.Builder(this@MainActivity)
                    .setTitle("Voucher booth mode")
                    .setSingleChoiceItems(KioskModeMenu.modes.map { it.displayName }.toTypedArray(),
                        KioskModeMenu.modes.indexOf(selectedMode)) { picker, which ->
                        selectedMode = KioskModeMenu.modes[which]
                        text = "Mode: ${selectedMode?.displayName}"
                        error = null
                        picker.dismiss()
                    }
                    .setNegativeButton("Cancel", null)
                    .show()
            }
        }
        val eventInput = voucherTextInput("Event name")
        val quantityInput = voucherNumberInput("Number of vouchers (1-$MAX_VOUCHER_BATCH_SIZE)")
        val printsInput = voucherNumberInput("Prints per voucher")
        val expirationInput = voucherTextInput("Expiration YYYY-MM-DD, optional")

        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(4), 0, dp(4), 0)
            addView(modeButton, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(52)))
            addView(optionDescription("This batch can only be used in the selected booth mode."))
            listOf(eventInput, quantityInput, printsInput, expirationInput).forEachIndexed { index, input ->
                addView(input, LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    dp(52),
                ).apply {
                    if (index > 0) topMargin = dp(9)
                })
            }
        }
        val dialog = AlertDialog.Builder(this)
            .setTitle("Create Voucher Batch")
            .setMessage("Select one booth mode for this batch. Each voucher gets a unique random 8-character code and a large QR code.")
            .setView(ScrollView(this).apply { addView(content) })
            .setPositiveButton("Create", null)
            .setNegativeButton("Cancel", null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val quantity = quantityInput.text?.toString()?.toIntOrNull() ?: 0
                val prints = printsInput.text?.toString()?.toIntOrNull() ?: 0
                val eventName = eventInput.text?.toString()?.trim().orEmpty()
                val expiration = expirationInput.text?.toString()?.trim().orEmpty()
                val mode = selectedMode
                when {
                    mode == null -> modeButton.error = "Choose a booth mode"
                    quantity !in 1..MAX_VOUCHER_BATCH_SIZE -> quantityInput.error = "Enter 1-$MAX_VOUCHER_BATCH_SIZE vouchers"
                    prints !in 1..MAX_VOUCHER_PRINTS -> printsInput.error = "Enter 1-$MAX_VOUCHER_PRINTS prints"
                    expiration.isNotBlank() && parseVoucherExpirationMillis(expiration) == null ->
                        expirationInput.error = "Use YYYY-MM-DD"
                    else -> {
                        val created = runCatching { createVoucherBatch(quantity, prints, eventName, expiration, mode) }
                            .getOrElse {
                                quantityInput.error = "Could not generate codes. Try again."
                                return@setOnClickListener
                            }
                        voucherPaymentEnabled = true
                        saveBusinessPaymentSettings()
                        dialog.dismiss()
                        refreshAdminScreen()
                        askPrintVoucherBatch(created)
                    }
                }
            }
        }
        dialog.show()
    }

    private fun voucherTextInput(label: String): EditText =
        EditText(this).apply {
            hint = label
            isSingleLine = true
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS
            filters = arrayOf(InputFilter.LengthFilter(32))
            setPadding(dp(18), dp(10), dp(18), dp(10))
        }

    private fun voucherNumberInput(label: String): EditText =
        EditText(this).apply {
            hint = label
            isSingleLine = true
            inputType = InputType.TYPE_CLASS_NUMBER
            filters = arrayOf(InputFilter.LengthFilter(4))
            setPadding(dp(18), dp(10), dp(18), dp(10))
        }

    private fun createVoucherBatch(
        quantity: Int,
        prints: Int,
        eventName: String,
        expiration: String,
        mode: KioskMode,
    ): List<VoucherCode> {
        require(mode in KioskModeMenu.modes)
        val created = VoucherCodes.generate(quantity, voucherCodes.map { it.code }).map { code ->
            VoucherCode(code, prints.coerceIn(1, MAX_VOUCHER_PRINTS), eventName, expiration, mode)
        }
        voucherCodes += created
        return created
    }

    private fun voucherAdminRow(voucher: VoucherCode): View =
        LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(17), dp(13), dp(13), dp(13))
            background = interactiveSurfaceBackground(COLOR_SURFACE, COLOR_BORDER)
            addView(LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.VERTICAL
                addView(TextView(this@MainActivity).apply {
                    text = "${voucher.code} - ${voucher.modeLabel}"
                    textSize = 16f
                    setTextColor(COLOR_TEXT)
                    typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                    includeFontPadding = false
                })
                addView(TextView(this@MainActivity).apply {
                    text = buildString {
                        append("${voucher.remainingPrints} print${if (voucher.remainingPrints == 1) "" else "s"} left")
                        if (voucher.eventName.isNotBlank()) append(" - ${voucher.eventName}")
                        if (voucher.expiresAt.isNotBlank()) append(" - Exp ${voucher.expiresAt}")
                    }
                    textSize = 13f
                    setTextColor(COLOR_MUTED)
                    includeFontPadding = false
                    setPadding(0, dp(5), 0, 0)
                })
            }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            if (voucher.mode == null) addView(Button(this@MainActivity).apply {
                text = "Assign mode"
                isAllCaps = false
                textSize = 12f
                setOnClickListener { showAssignVoucherModeDialog(voucher.code) }
            }, LinearLayout.LayoutParams(dp(112), LinearLayout.LayoutParams.WRAP_CONTENT))
            addView(TextView(this@MainActivity).apply {
                text = "Delete"
                textSize = 13f
                setTextColor(STATUS_ERROR)
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                gravity = Gravity.CENTER
                includeFontPadding = false
                setOnClickListener {
                    voucherCodes.removeAll { it.code == voucher.code }
                    saveBusinessPaymentSettings()
                    refreshAdminScreen()
                }
            }, LinearLayout.LayoutParams(dp(72), dp(42)))
        }.also { view ->
            view.layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply {
                bottomMargin = dp(10)
            }
        }

    private fun showAssignVoucherModeDialog(code: String) {
        AlertDialog.Builder(this)
            .setTitle("Assign mode: $code")
            .setItems(KioskModeMenu.modes.map { it.displayName }.toTypedArray()) { _, which ->
                val mode = KioskModeMenu.modes[which]
                AlertDialog.Builder(this)
                    .setTitle("Assign ${mode.displayName}?")
                    .setMessage("Voucher $code will only work in ${mode.displayName}. Its remaining credits and expiration are preserved.")
                    .setNegativeButton("Cancel", null)
                    .setPositiveButton("Assign") { _, _ ->
                        val index = voucherCodes.indexOfFirst { it.code == code }
                        if (index >= 0 && voucherCodes[index].mode == null) {
                            voucherCodes[index] = voucherCodes[index].copy(mode = mode)
                            saveBusinessPaymentSettings()
                            refreshAdminScreen()
                        }
                    }.show()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun askPrintVoucherBatch(vouchers: List<VoucherCode>) {
        AlertDialog.Builder(this)
            .setTitle("${vouchers.size} vouchers created")
            .setMessage("Mode: ${vouchers.firstOrNull()?.modeLabel.orEmpty()}. Print voucher slips now?")
            .setPositiveButton("Print") { _, _ -> printVoucherBatch(vouchers) }
            .setNegativeButton("Skip", null)
            .show()
    }

    private fun printVoucherBatch(vouchers: List<VoucherCode>) {
        if (!activePrinter.isThermal()) {
            showStatusMessage("Select a thermal printer to print vouchers", true)
            return
        }
        if (voucherPrintPreparing) return
        voucherPrintPreparing = true
        val selectedPrinter = activePrinter
        val useBluetooth = thermalBluetoothEnabled
        val address = bluetoothPrinterAddress
        val quality = bluetoothPrintQuality
        showStatusMessage("Preparing voucher slips", false)
        printPreparationExecutor.execute {
            val result = runCatching { createVoucherPrintJob(vouchers, selectedPrinter.thermalPrintWidthDots()) }
            runOnUiThread {
                voucherPrintPreparing = false
                if (isDestroyed) return@runOnUiThread
                result.onSuccess { job ->
                    if (activePrinter != selectedPrinter || thermalBluetoothEnabled != useBluetooth || bluetoothPrinterAddress != address) {
                        showStatusMessage("Printer selection changed. Print the vouchers again.", true)
                        return@onSuccess
                    }
                    printThermalJob(job, "${selectedPrinter.thermalPaperLabel()} ESC/POS voucher batch x${vouchers.size}",
                        useBluetooth = useBluetooth, bluetoothAddress = address, bluetoothQuality = quality)
                    showStatusMessage("Printing voucher slips", false)
                }.onFailure { showStatusMessage("Could not prepare voucher slips", true) }
            }
        }
    }

    private fun createVoucherPrintJob(vouchers: List<VoucherCode>, printWidthDots: Int): ByteArray =
        ByteArrayOutputStream().use { output ->
            output.write(byteArrayOf(0x1B, 0x40))
            vouchers.forEachIndexed { index, voucher ->
                output.write(byteArrayOf(0x1B, 0x61, 0x01))
                output.write(byteArrayOf(0x1B, 0x45, 0x01))
                output.writeEscPosLine("PHOTOTAGS VOUCHER")
                output.writeEscPosLine(voucher.modeLabel.uppercase(Locale.US))
                output.write(byteArrayOf(0x1B, 0x45, 0x00))
                output.writeEscPosLine("------------------------")
                if (voucher.eventName.isNotBlank()) {
                    output.writeEscPosLine(voucher.eventName)
                    output.writeEscPosLine("------------------------")
                }
                output.write(byteArrayOf(0x1D, 0x21, 0x11))
                output.writeEscPosLine(voucher.code)
                output.write(byteArrayOf(0x1D, 0x21, 0x00))
                output.writeEscPosLine("")
                output.writeEscPosLine("${voucher.remainingPrints} print${if (voucher.remainingPrints == 1) "" else "s"}")
                if (voucher.expiresAt.isNotBlank()) {
                    output.writeEscPosLine("Expires: ${voucher.expiresAt}")
                }
                output.writeEscPosLine("")
                output.write(VoucherQrCode.printBytes(voucher.code, printWidthDots))
                output.writeEscPosLine("Scan this QR or type the")
                output.writeEscPosLine("code at the PhotoTags booth.")
                output.writeEscPosLine("")
                output.writeEscPosLine("------------------------")
                output.writeEscPosLine("")
                output.writeEscPosLine("")
                output.write(byteArrayOf(0x1D, 0x56, 0x42, 0x00))
                if (index < vouchers.lastIndex) {
                    output.write(byteArrayOf(0x1B, 0x40))
                }
            }
            output.toByteArray()
        }

    private fun ByteArrayOutputStream.writeEscPosLine(value: String) {
        val ascii = value.map { if (it.code in 32..126) it else '?' }.joinToString("")
        write(ascii.toByteArray(Charsets.US_ASCII))
        write(0x0A)
    }

    private fun licenseSettingsPanel(): View =
        LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(17), dp(14), dp(17), dp(16))
            background = interactiveSurfaceBackground(COLOR_SURFACE, COLOR_BORDER)

            addView(TextView(this@MainActivity).apply {
                text = "PhotoTags Pro"
                textSize = 16f
                setTextColor(COLOR_TEXT)
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                includeFontPadding = false
            })
            addView(TextView(this@MainActivity).apply {
                text = licenseSummaryText()
                textSize = 13f
                setTextColor(if (licenseState.status == "blocked" || licenseState.status == "trial_expired") STATUS_ERROR else COLOR_MUTED)
                includeFontPadding = false
                setPadding(0, dp(5), 0, dp(10))
            })
            val input = EditText(this@MainActivity).apply {
                setText(licenseKey)
                hint = "PT-PRO-EXAMPLE"
                textSize = 16f
                setSingleLine(true)
                maxLines = 1
                setSelectAllOnFocus(true)
                isEnabled = !licenseBusy
                setTextColor(COLOR_TEXT)
                setHintTextColor(COLOR_MUTED)
                background = roundedDrawable(COLOR_PANEL, 8, COLOR_BORDER)
                setPadding(dp(12), 0, dp(12), 0)
            }
            addView(input, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(52),
            ).apply {
                bottomMargin = dp(10)
            })
            addView(LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                addView(Button(this@MainActivity).apply {
                    text = when {
                        licenseBusy -> "Working..."
                        licenseState.licensed -> "License Active"
                        else -> "Activate Key"
                    }
                    styleActionButton(this, COLOR_CAMERA)
                    textSize = 14f
                    isEnabled = !licenseBusy && !licenseState.licensed
                    setOnClickListener { activateLicenseKey(input.text?.toString().orEmpty()) }
                }, LinearLayout.LayoutParams(0, dp(48), 1f).apply { marginEnd = dp(6) })
                addView(Button(this@MainActivity).apply {
                    text = "Check License"
                    styleSecondaryButton(this, COLOR_ACCENT)
                    isEnabled = !licenseBusy
                    setOnClickListener {
                        saveLicenseKey(input.text?.toString().orEmpty())
                        refreshLicenseFromServer(forceCheck = true)
                    }
                }, LinearLayout.LayoutParams(0, dp(48), 1f).apply { marginStart = dp(6) })
            })
            addView(Button(this@MainActivity).apply {
                text = when {
                    licenseState.licensed -> "License Active"
                    licenseActivationPolling -> "Waiting for Payment..."
                    else -> "Activate License"
                }
                styleActionButton(this, COLOR_PRINT)
                textSize = 14f
                isEnabled = !licenseBusy && !licenseState.licensed
                setOnClickListener { openPaidLicenseActivation() }
            }, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(48),
            ).apply {
                topMargin = dp(10)
            })
        }.also { view ->
            view.layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(10)
            }
        }

    private fun licenseSummaryText(): String {
        val parts = mutableListOf<String>()
        val statusText = when {
            licenseBusy -> "Checking license"
            licenseState.licensed -> "Licensed${licenseState.plan?.let { " - $it" }.orEmpty()}"
            licenseState.status != "unknown" -> licenseStatusMessage(licenseState.status)
            else -> "Not checked yet"
        }
        parts += statusText
        licenseState.trialEndsAt?.let { parts += "Trial ends: $it" }
        licenseState.expiresAt?.let { parts += "Expires: $it" }
        parts += "Device: ${licenseDeviceId()}"
        if (licenseState.message.isNotBlank() && licenseState.message != statusText) parts += licenseState.message
        return parts.joinToString("\n")
    }

    private fun brandingImageRow(
        title: String,
        subtitle: String,
        hasImage: Boolean,
        onSet: () -> Unit,
        onRemove: () -> Unit,
    ): View = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(17), dp(14), dp(17), dp(16))
        background = interactiveSurfaceBackground(COLOR_SURFACE, COLOR_BORDER)
        addView(TextView(this@MainActivity).apply {
            text = title
            textSize = 16f
            setTextColor(COLOR_TEXT)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            includeFontPadding = false
        })
        addView(TextView(this@MainActivity).apply {
            text = subtitle
            textSize = 13f
            setTextColor(COLOR_MUTED)
            includeFontPadding = false
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            setPadding(0, dp(5), 0, dp(12))
        })
        addView(LinearLayout(this@MainActivity).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(Button(this@MainActivity).apply {
                text = "Choose"
                styleActionButton(this, COLOR_CAMERA)
                textSize = 14f
                setOnClickListener { onSet() }
            }, LinearLayout.LayoutParams(0, dp(48), 1f).apply { marginEnd = dp(6) })
            addView(Button(this@MainActivity).apply {
                text = "Remove"
                styleSecondaryButton(this, COLOR_ACCENT)
                isEnabled = hasImage
                alpha = if (hasImage) 1f else 0.45f
                setOnClickListener { if (hasImage) onRemove() }
            }, LinearLayout.LayoutParams(0, dp(48), 1f).apply { marginStart = dp(6) })
        })
    }.also { view ->
        view.layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = dp(10)
        }
    }

    private fun actionRow(title: String, subtitle: String, action: () -> Unit): View =
        LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(17), dp(14), dp(13), dp(14))
            background = interactiveSurfaceBackground(COLOR_SURFACE, COLOR_BORDER)
            addView(LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.VERTICAL
                addView(TextView(this@MainActivity).apply {
                    text = title
                    textSize = 16f
                    setTextColor(COLOR_TEXT)
                    typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                    includeFontPadding = false
                })
                addView(TextView(this@MainActivity).apply {
                    text = subtitle
                    textSize = 13f
                    setTextColor(COLOR_MUTED)
                    includeFontPadding = false
                    setPadding(0, dp(5), 0, 0)
                })
            }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            addView(TextView(this@MainActivity).apply {
                text = "View"
                textSize = 14f
                setTextColor(COLOR_ACCENT)
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                gravity = Gravity.CENTER
            }, LinearLayout.LayoutParams(dp(70), dp(40)))
            setOnClickListener { action() }
        }.also { view ->
            view.layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(10)
            }
        }

    private fun savedGalleryBackButton(label: String, action: () -> Unit): View =
        LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.START
            addView(Button(this@MainActivity).apply {
                text = label
                styleGalleryGlassButton(this)
                setCompoundDrawablesWithIntrinsicBounds(android.R.drawable.ic_media_previous, 0, 0, 0)
                compoundDrawableTintList = ColorStateList.valueOf(Color.WHITE)
                compoundDrawablePadding = dp(5)
                setOnClickListener { action() }
            }, LinearLayout.LayoutParams(dp(96), dp(42)))
        }.also { view ->
            view.layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(12)
            }
        }

    private fun savedFolderTile(folder: LocalPhotoFolder): View =
        FrameLayout(this).apply {
            val newestPhoto = queryLocalPhotos(folder.name).firstOrNull()
            background = premiumButtonBackground(
                fillColor = COLOR_PREVIEW,
                strokeColor = COLOR_BORDER,
                rippleColor = COLOR_RIPPLE_DARK,
            )
            setPadding(dp(3), dp(3), dp(3), dp(3))
            addView(ImageView(this@MainActivity).apply {
                scaleType = ImageView.ScaleType.CENTER_CROP
                contentDescription = folder.name
                if (newestPhoto != null) {
                    setImageURI(newestPhoto.uri)
                } else {
                    setImageResource(android.R.drawable.ic_menu_gallery)
                    setColorFilter(COLOR_MUTED)
                    setBackgroundColor(COLOR_PANEL)
                    setPadding(dp(36), dp(36), dp(36), dp(36))
                }
            }, FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT,
            ))
            addView(LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(9), dp(7), dp(9), dp(7))
                background = roundedDrawable(Color.argb(190, 0, 0, 0), 6)
                addView(TextView(this@MainActivity).apply {
                    text = folder.name
                    textSize = 13f
                    setTextColor(Color.WHITE)
                    typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                    includeFontPadding = false
                })
                addView(TextView(this@MainActivity).apply {
                    text = "${folder.photoCount} photo${if (folder.photoCount == 1) "" else "s"}"
                    textSize = 11f
                    setTextColor(COLOR_HEADER_TEXT)
                    maxLines = 1
                    includeFontPadding = false
                    setPadding(0, dp(3), 0, 0)
                })
            }, FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM,
            ))
            setOnClickListener { showSavedPhotosScreen(folder.name, null) }
        }

    private fun summaryRow(label: String, value: String): View = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(14), dp(12), dp(14), dp(12))
        background = roundedDrawable(COLOR_PANEL, 8)
        addView(TextView(this@MainActivity).apply {
            text = label
            textSize = 14f
            setTextColor(COLOR_MUTED)
        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        addView(TextView(this@MainActivity).apply {
            text = value
            textSize = 14f
            setTextColor(COLOR_TEXT)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        })
    }.also { it.layoutParams = LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(8) } }

    private fun updateFooter() {
        if (::receiptPrintCopiesControl.isInitialized) receiptPrintCopiesControl.visibility = View.GONE
        if (isAdmin) {
            footerView.visibility = View.VISIBLE
            styleDefaultFooter()
            nextButton.visibility = View.VISIBLE
            backButton.visibility = View.VISIBLE
            backButton.text = "Close"
            backButton.isEnabled = true
            backButton.alpha = 1f
            nextButton.text = "Save Settings"
            nextButton.isEnabled = !isBusy
            return
        }
        if (screenState == ScreenState.CAMERA) {
            val photoboothCamera = kioskMode == KioskMode.PHOTOBOOTH || kioskMode == KioskMode.RECEIPTBOOTH || kioskMode == KioskMode.NEWSPAPER
            footerView.visibility = if (photoboothCamera) View.GONE else View.VISIBLE
            backButton.visibility = if (photoboothCamera) View.GONE else View.VISIBLE
            backButton.text = "Cancel"
            backButton.isEnabled = true
            backButton.alpha = 1f
            nextButton.visibility = View.GONE
            progress.visibility = View.GONE
            return
        }
        if (screenState == ScreenState.KIOSK && kioskMode == KioskMode.LIVE_CAMERA && currentStep == PHOTO_STEP) {
            footerView.visibility = View.GONE
            backButton.visibility = View.GONE
            nextButton.visibility = View.GONE
            progress.visibility = View.GONE
            return
        }
        if (screenState == ScreenState.PAYMENT_METHOD ||
            screenState == ScreenState.MODE_SELECTION ||
            screenState == ScreenState.QR_PAYMENT ||
            screenState == ScreenState.COIN_PAYMENT ||
            screenState == ScreenState.VOUCHER_PAYMENT ||
            screenState == ScreenState.PRINTING ||
            screenState == ScreenState.THANK_YOU ||
            screenState == ScreenState.SAVED_PHOTOS
        ) {
            footerView.visibility = View.GONE
            backButton.visibility = View.GONE
            nextButton.visibility = View.GONE
            progress.visibility = View.GONE
            return
        }
        if (currentStep == LANDING_STEP) {
            footerView.visibility = View.GONE
            return
        }
        footerView.visibility = View.VISIBLE
        if (kioskMode == KioskMode.PHOTOBOOTH || kioskMode == KioskMode.RECEIPTBOOTH || kioskMode == KioskMode.NEWSPAPER) {
            stylePhotoboothFooter()
        } else {
            styleDefaultFooter()
        }
        updateReceiptPrintCopiesControl()
        updateNextButtonLayoutAndStyle()
        nextButton.visibility = View.VISIBLE
        backButton.visibility = View.VISIBLE
        val retryStep = isBoothRetryStep()
        backButton.text = if (retryStep) retryButtonLabel() else "Back"
        backButton.isEnabled = !retryStep || canRetryBoothCapture()
        backButton.alpha = if (backButton.isEnabled) 1f else 0.45f
        val ready = sessionReadyForReview()
        val needsPhoto = currentStep == PHOTO_STEP
        nextButton.visibility = if (needsPhoto && !ready && kioskMode != KioskMode.RECEIPTBOOTH && kioskMode != KioskMode.NEWSPAPER) View.GONE else View.VISIBLE
        nextButton.isEnabled = !isBusy && (ready || currentStep == RECEIPT_TEMPLATE_STEP)
        nextButton.text = when {
            kioskMode == KioskMode.NEWSPAPER -> if (currentStep == PHOTO_STEP) "Start Camera" else "Print Newspaper"
            kioskMode == KioskMode.RECEIPTBOOTH && currentStep == RECEIPT_TEMPLATE_STEP -> "Start Camera"
            kioskMode == KioskMode.RECEIPTBOOTH && currentStep == RECEIPT_DECOR_STEP -> "Print Receipt"
            currentStep == lastStepForMode() -> "Print Photo"
            kioskMode == KioskMode.PHOTOBOOTH && boothDecorPageEnabled && photoboothSigningEnabled && currentStep == REVIEW_STEP -> "Sign Photo"
            shouldSkipPhotoboothTemplateStep() && currentStep == PHOTO_STEP -> "Decorate Photo"
            kioskMode == KioskMode.PHOTOBOOTH -> "Choose Template"
            currentStep == PHOTO_STEP -> "Use Current Photo"
            else -> "Adjust Face"
        }
    }

    private fun updateNextButtonLayoutAndStyle() {
        if (!::nextButtonFrame.isInitialized || !::nextButtonColumn.isInitialized) return
        val compactReceiptAction = kioskMode == KioskMode.RECEIPTBOOTH &&
            (currentStep == RECEIPT_TEMPLATE_STEP || currentStep == RECEIPT_DECOR_STEP)
        val showReceiptCopies = ::receiptPrintCopiesControl.isInitialized &&
            receiptPrintCopiesControl.visibility == View.VISIBLE
        val stackReceiptCopies = showReceiptCopies && !isLandscapeUi()
        nextButtonColumn.orientation = if (stackReceiptCopies) LinearLayout.VERTICAL else LinearLayout.HORIZONTAL
        nextButtonColumn.gravity = if (compactReceiptAction) Gravity.END else Gravity.CENTER
        if (::receiptPrintCopiesControl.isInitialized) {
            receiptPrintCopiesControl.layoutParams = (receiptPrintCopiesControl.layoutParams as LinearLayout.LayoutParams).apply {
                width = dp(184)
                height = if (stackReceiptCopies) dp(48) else dp(54)
                marginEnd = if (showReceiptCopies && !stackReceiptCopies) dp(8) else 0
                bottomMargin = if (stackReceiptCopies) dp(8) else 0
            }
        }
        nextButtonFrame.layoutParams = (nextButtonFrame.layoutParams as LinearLayout.LayoutParams).apply {
            width = if (compactReceiptAction) dp(168) else LinearLayout.LayoutParams.MATCH_PARENT
            height = dp(54)
        }
        if (compactReceiptAction) {
            styleReceiptFooterActionButton(nextButton)
        } else {
            nextButton.setCompoundDrawablesWithIntrinsicBounds(0, 0, 0, 0)
            nextButton.compoundDrawableTintList = null
            nextButton.textSize = 16f
            nextButton.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            nextButton.includeFontPadding = false
            nextButton.letterSpacing = 0f
            nextButton.minWidth = 0
            nextButton.minHeight = 0
            nextButton.setPadding(dp(18), 0, dp(18), 0)
            nextButton.setTextColor(Color.WHITE)
            nextButton.background = primaryButtonBackground()
            nextButton.elevation = dp(4).toFloat()
        }
    }

    private fun sessionReadyForReview(): Boolean = when (kioskMode) {
        KioskMode.PHOTOBOOTH -> boothImageUris.size == PHOTOBOOTH_PHOTO_COUNT
        KioskMode.ID_PHOTO -> selectedImageUri != null
        KioskMode.RECEIPTBOOTH -> boothImageUris.size == receiptboothActiveFrameCount()
        KioskMode.NEWSPAPER -> boothImageUris.size == newspaperFrameCount
        KioskMode.LIVE_CAMERA -> false
    }

    private fun lastStepForMode(): Int = when (kioskMode) {
        KioskMode.PHOTOBOOTH -> if (boothDecorPageEnabled && (shouldUseLandscapePhotoboothDecorStep() || photoboothSigningEnabled)) {
            PHOTOBOOTH_SIGN_STEP
        } else {
            REVIEW_STEP
        }
        KioskMode.ID_PHOTO -> ID_FACE_STEP
        KioskMode.RECEIPTBOOTH -> if (boothDecorPageEnabled) RECEIPT_DECOR_STEP else RECEIPT_TEMPLATE_STEP
        KioskMode.NEWSPAPER -> REVIEW_STEP
        KioskMode.LIVE_CAMERA -> PHOTO_STEP
    }

    private fun shouldUseLandscapePhotoboothDecorStep(): Boolean =
        kioskMode == KioskMode.PHOTOBOOTH &&
            boothDecorPageEnabled &&
            !photoboothLockAdminTemplate

    private fun shouldSkipPhotoboothTemplateStep(): Boolean =
        shouldUseLandscapePhotoboothDecorStep()

    private fun isBoothRetryStep(): Boolean =
        screenState == ScreenState.KIOSK &&
            boothDecorPageEnabled &&
            ((kioskMode == KioskMode.PHOTOBOOTH && currentStep == PHOTOBOOTH_SIGN_STEP) ||
                (kioskMode == KioskMode.RECEIPTBOOTH && currentStep == RECEIPT_DECOR_STEP) ||
            (kioskMode == KioskMode.NEWSPAPER && currentStep == REVIEW_STEP))

    private fun canRetryBoothCapture(): Boolean =
        sessionRetakeRetriesUsed < sessionRetakeRetryLimit

    private fun remainingBoothRetries(): Int =
        (sessionRetakeRetryLimit - sessionRetakeRetriesUsed).coerceAtLeast(0)

    private fun retryButtonLabel(): String =
        "Retry (${remainingBoothRetries()} left)"

    private fun previousStepForCurrentMode(): Int =
        if ((kioskMode == KioskMode.PHOTOBOOTH ||
                (kioskMode == KioskMode.RECEIPTBOOTH && receiptboothLockAdminTemplate)) &&
            currentStep > LANDING_STEP) {
            LANDING_STEP
        } else {
            currentStep - 1
        }

    private fun decorStepForCurrentMode(): Int = when (kioskMode) {
        KioskMode.NEWSPAPER -> REVIEW_STEP
        KioskMode.RECEIPTBOOTH -> RECEIPT_DECOR_STEP
        else -> PHOTOBOOTH_SIGN_STEP
    }

    private fun schedulePhotoboothAutoPrintIfNeeded() {
        photoboothAutoPrintTimer?.cancel()
        photoboothAutoPrintTimer = null
        if (!photoboothAutoPrint ||
            kioskMode != KioskMode.PHOTOBOOTH ||
            photoboothSigningEnabled ||
            currentStep != REVIEW_STEP ||
            screenState != ScreenState.KIOSK ||
            isAdmin ||
            isBusy ||
            !sessionReadyForReview()
        ) return

        photoboothAutoPrintTimer = object : CountDownTimer(PHOTOBOOTH_AUTO_PRINT_DELAY_MS, 200L) {
            override fun onTick(millisUntilFinished: Long) {
                val seconds = ((millisUntilFinished + 999L) / 1_000L).coerceAtLeast(1L)
                nextButton.visibility = View.VISIBLE
                nextButton.isEnabled = true
                nextButton.text = "Auto Print in ${seconds}s"
            }

            override fun onFinish() {
                photoboothAutoPrintTimer = null
                if (photoboothAutoPrint &&
                    kioskMode == KioskMode.PHOTOBOOTH &&
                    currentStep == REVIEW_STEP &&
                    screenState == ScreenState.KIOSK &&
                    !isBusy &&
                    sessionReadyForReview()
                ) {
                    printSelectedPhoto()
                }
            }
        }.start()
    }

    private fun openGallery() {
        galleryLauncher.launch(arrayOf("image/*"))
    }

    private fun boothCaptureTargetCount(): Int = when (kioskMode) {
        KioskMode.NEWSPAPER -> newspaperFrameCount
        KioskMode.RECEIPTBOOTH -> receiptboothActiveFrameCount()
        else -> PHOTOBOOTH_PHOTO_COUNT
    }

    private fun receiptboothActiveFrameCount(): Int =
        if (receiptboothUsesCustomTemplate()) {
            receiptboothCustomFrames.size.coerceIn(1, MAX_RECEIPTBOOTH_CUSTOM_FRAMES)
        } else {
            receiptboothTemplate.photoCount
        }

    private fun receiptboothReturnStep(): Int =
        if (receiptboothLockAdminTemplate) LANDING_STEP else RECEIPT_TEMPLATE_STEP

    private fun startReceiptboothSession() {
        if (!ensureLicensedOrTrialAccess("start receiptbooth")) return
        // Keep the internal step for pricing/capture without rendering its selector.
        currentStep = RECEIPT_TEMPLATE_STEP
        if (shouldUsePaymentGate()) {
            showPaymentGateScreen(CoinPaymentTarget.START_RECEIPTBOOTH, currentCoinPaymentPriceCentavos())
        } else {
            startReceiptboothCameraSequence()
        }
    }

    private fun startReceiptboothCameraSequence() {
        receiptCameraMirrorMode = boothMirrorMode
        clearBoothPhotos()
        selectedImageUri = null
        selectedImageName = ""
        previewBitmap?.recycle()
        previewBitmap = null
        takePhoto()
    }

    private fun startPhotoboothCameraSequence() {
        clearBoothPhotos()
        selectedImageUri = null
        selectedImageName = ""
        previewBitmap?.recycle()
        previewBitmap = null
        takePhoto()
    }

    private fun retryBoothCapture() {
        if (!isBoothRetryStep()) return
        if (!canRetryBoothCapture()) {
            showStatusMessage("No retries left for this session", true)
            updateFooter()
            return
        }
        sessionRetakeRetriesUsed += 1
        AppDebugLog.log(
            "SESSION",
            "Retry capture ${sessionRetakeRetriesUsed}/${sessionRetakeRetryLimit} in ${kioskMode.displayName}",
        )
        when (kioskMode) {
            KioskMode.NEWSPAPER -> startPhotoboothCameraSequence()
            KioskMode.PHOTOBOOTH -> startPhotoboothCameraSequence()
            KioskMode.RECEIPTBOOTH -> startReceiptboothCameraSequence()
            KioskMode.ID_PHOTO -> Unit
            KioskMode.LIVE_CAMERA -> Unit
        }
    }

    private fun takePhoto() {
        if (isCanonEosCameraSource()) {
            AppDebugLog.log("CAMERA", "Photo requested with ${cameraSource.displayName}; using USB PTP permission")
            showCameraScreen()
            return
        }
        val hasCameraPermission = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.CAMERA,
        ) == PackageManager.PERMISSION_GRANTED
        AppDebugLog.log(
            "CAMERA",
            "Photo requested with ${cameraSource.displayName}; runtime permission=$hasCameraPermission",
        )
        if (hasCameraPermission) {
            showCameraScreen()
        } else {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    private fun isCanonEosCameraSource(source: CameraSource = cameraSource): Boolean =
        source == CameraSource.CANON_EOS_450D || source == CameraSource.CANON_EOS_M50

    private fun canonEosProfileForCameraSource(source: CameraSource = cameraSource): CanonEosPtpCameraController.Profile =
        when (source) {
            CameraSource.CANON_EOS_M50 -> CanonEosPtpCameraController.Profile.EOS_M50
            else -> CanonEosPtpCameraController.Profile.EOS_450D
        }

    private fun showCameraScreen() {
        AppDebugLog.log("CAMERA", "Opening ${cameraSource.displayName} in ${kioskMode.displayName} mode")
        val isBoothCamera = kioskMode == KioskMode.PHOTOBOOTH || kioskMode == KioskMode.RECEIPTBOOTH || kioskMode == KioskMode.NEWSPAPER
        val targetPhotoCount = boothCaptureTargetCount()
        stopSpecialScreenEffects()
        screenState = ScreenState.CAMERA
        isAdmin = false
        hideHeaderActionButtons()
        stepBarView.visibility = View.GONE
        updateStepProgress(PHOTO_STEP)
        if (kioskMode == KioskMode.PHOTOBOOTH) {
            setPhotoboothVisibleStepHeader(PHOTOBOOTH_CAPTURE_VISIBLE_STEP, "Take photos")
        } else {
            headerTitleText.text = when (cameraSource) {
                CameraSource.USB_WEBCAM -> "USB WEBCAM"
                CameraSource.CANON_EOS_450D,
                CameraSource.CANON_EOS_M50 -> "CANON EOS"
                CameraSource.ANDROID_CAMERA -> "FRONT CAMERA"
            }
            headerModeText.text = if (isBoothCamera) {
                "Photo ${boothImageUris.size + 1} of $targetPhotoCount"
            } else {
                "Get ready to shine"
            }
            stepLabel.text = headerTitleText.text
            stepTitle.text = headerModeText.text
        }

        val androidPreviewView = if (cameraSource == CameraSource.ANDROID_CAMERA) {
            PreviewView(this).apply {
                implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                scaleType = PreviewView.ScaleType.FILL_CENTER
                setBackgroundColor(Color.BLACK)
            }
        } else {
            null
        }
        val usbPreviewView = if (cameraSource == CameraSource.USB_WEBCAM) {
            TextureView(this).apply {
                scaleX = -1f
            }
        } else {
            null
        }
        val canonPreviewView = if (isCanonEosCameraSource()) {
            ImageView(this).apply {
                scaleType = ImageView.ScaleType.CENTER_CROP
                setBackgroundColor(Color.BLACK)
            }
        } else {
            null
        }
        val previewView: View = androidPreviewView ?: usbPreviewView ?: checkNotNull(canonPreviewView)
        var androidFrontCamera = true
        fun updateReceiptMirrorPreview() {
            if (kioskMode != KioskMode.RECEIPTBOOTH) return
            previewView.scaleX = if (androidPreviewView != null && androidFrontCamera) {
                if (receiptCameraMirrorMode) 1f else -1f
            } else {
                if (receiptCameraMirrorMode) -1f else 1f
            }
        }
        if (kioskMode == KioskMode.RECEIPTBOOTH) {
            updateReceiptMirrorPreview()
        } else if (boothMirrorMode && kioskMode == KioskMode.PHOTOBOOTH && canonPreviewView != null) {
            canonPreviewView.scaleX = -1f
        }
        val countdownView = TextView(this).apply {
            text = cameraTimerSeconds.toString()
            textSize = 72f
            setTextColor(Color.WHITE)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setShadowLayer(12f, 0f, dp(2).toFloat(), Color.BLACK)
        }
        val cameraFrame = FrameLayout(this).apply {
            background = if (isBoothCamera) {
                roundedDrawable(Color.BLACK, 0)
            } else {
                roundedDrawable(Color.BLACK, 8, COLOR_CAMERA)
            }
            addView(previewView, FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT,
            ))
            if (kioskMode == KioskMode.ID_PHOTO) {
                addView(IdPhotoSilhouetteGuideView(this@MainActivity), FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT,
                ))
            }
            addView(countdownView, FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT,
            ))
            if (isBoothCamera) {
                addView(Button(this@MainActivity).apply {
                    text = "Cancel"
                    styleCameraCancelButton(this)
                    setOnClickListener { closeCameraScreen() }
                }, FrameLayout.LayoutParams(
                    dp(118),
                    dp(48),
                    Gravity.BOTTOM or Gravity.START,
                ).apply {
                    leftMargin = dp(16)
                    bottomMargin = if (isLandscapeUi()) dp(16) else dp(112)
                })
            }
            if (kioskMode == KioskMode.RECEIPTBOOTH) {
                addView(ImageButton(this@MainActivity).apply {
                    setImageResource(R.drawable.ic_receipt_mirror)
                    scaleType = ImageView.ScaleType.CENTER_INSIDE
                    setPadding(dp(12), dp(12), dp(12), dp(12))
                    elevation = dp(6).toFloat()
                    fun updateButton() {
                        val enabled = receiptCameraMirrorMode
                        imageTintList = ColorStateList.valueOf(if (enabled) Color.WHITE else COLOR_TEXT)
                        background = RippleDrawable(
                            ColorStateList.valueOf(if (enabled) COLOR_RIPPLE_LIGHT else COLOR_RIPPLE_DARK),
                            roundedDrawable(if (enabled) COLOR_PRINT else Color.WHITE, 999,
                                if (enabled) COLOR_PRINT else COLOR_BORDER),
                            roundedDrawable(Color.WHITE, 999),
                        )
                        isSelected = enabled
                        contentDescription = if (enabled) "Turn mirror mode off" else "Turn mirror mode on"
                        tooltipText = contentDescription
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                            stateDescription = if (enabled) "Mirror mode on" else "Mirror mode off"
                        }
                    }
                    updateButton()
                    setOnClickListener {
                        receiptCameraMirrorMode = !receiptCameraMirrorMode
                        updateReceiptMirrorPreview()
                        updateButton()
                    }
                }, FrameLayout.LayoutParams(dp(52), dp(52), Gravity.TOP or Gravity.START).apply {
                    leftMargin = dp(16)
                    topMargin = dp(16)
                })
            }
            if (isBoothCamera && !isLandscapeUi()) {
                addView(buildCameraPhotoStrip(), FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    dp(88),
                    Gravity.BOTTOM,
                ).apply {
                    leftMargin = dp(12)
                    rightMargin = dp(12)
                    bottomMargin = dp(12)
                })
            }
            if (isBoothCamera) {
                addView(TextView(this@MainActivity).apply {
                    text = "Photo ${boothImageUris.size + 1} of $targetPhotoCount"
                    textSize = 18f
                    setTextColor(Color.WHITE)
                    typeface = Typeface.DEFAULT_BOLD
                    gravity = Gravity.CENTER
                    background = roundedDrawable(Color.argb(180, 0, 0, 0), 8, Color.argb(70, 255, 255, 255))
                    setPadding(dp(18), dp(10), dp(18), dp(10))
                }, FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    Gravity.TOP or Gravity.CENTER_HORIZONTAL,
                ).apply {
                    topMargin = dp(18)
                })
            }
            if (isBoothCamera && isLandscapeUi()) {
                addView(buildCameraPhotoRail(), FrameLayout.LayoutParams(
                    dp(124),
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    Gravity.END,
                ).apply {
                    topMargin = dp(78)
                    rightMargin = dp(12)
                    bottomMargin = dp(12)
                })
            }
        }
        val content: View = if (isBoothCamera) {
            cameraFrame
        } else {
            screenColumn().apply {
                addView(cameraFrame, LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    0,
                    1f,
                ))
                addView(TextView(this@MainActivity).apply {
                    text = "The photo is taken automatically when the timer reaches zero"
                    textSize = 14f
                    setTextColor(COLOR_MUTED)
                    gravity = Gravity.CENTER
                    setPadding(dp(8), dp(14), dp(8), 0)
                })
            }
        }
        stepContainer.removeAllViews()
        stepContainer.addView(content, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT,
        ))
        updateFooter()
        if (androidPreviewView != null) {
            bindFrontCamera(androidPreviewView, countdownView) { isFront ->
                androidFrontCamera = isFront
                updateReceiptMirrorPreview()
            }
        } else if (usbPreviewView != null) {
            bindUsbCamera(usbPreviewView, countdownView)
        } else {
            bindCanonEosCamera(checkNotNull(canonPreviewView), countdownView)
        }
    }

    private fun buildCameraPhotoStrip(): View {
        val targetPhotoCount = boothCaptureTargetCount()
        return LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(dp(8), dp(8), dp(8), dp(8))
            background = roundedDrawable(Color.argb(188, 0, 0, 0), 8, Color.argb(80, 255, 255, 255))
            repeat(targetPhotoCount) { index ->
                addView(FrameLayout(this@MainActivity).apply {
                    background = roundedDrawable(
                        if (index < boothPreviewBitmaps.size) COLOR_PREVIEW else Color.argb(120, 255, 255, 255),
                        8,
                        if (index < boothPreviewBitmaps.size) COLOR_PRINT else Color.argb(150, 255, 255, 255),
                    )
                    if (index < boothPreviewBitmaps.size) {
                        addView(ImageView(this@MainActivity).apply {
                            scaleType = ImageView.ScaleType.CENTER_CROP
                            setImageBitmap(boothPreviewBitmaps[index])
                            contentDescription = "Captured photobooth photo ${index + 1}"
                        }, FrameLayout.LayoutParams(
                            FrameLayout.LayoutParams.MATCH_PARENT,
                            FrameLayout.LayoutParams.MATCH_PARENT,
                        ))
                    } else {
                        addView(TextView(this@MainActivity).apply {
                            text = (index + 1).toString()
                            textSize = 18f
                            setTextColor(Color.WHITE)
                            typeface = Typeface.DEFAULT_BOLD
                            gravity = Gravity.CENTER
                            alpha = 0.72f
                        }, FrameLayout.LayoutParams(
                            FrameLayout.LayoutParams.MATCH_PARENT,
                            FrameLayout.LayoutParams.MATCH_PARENT,
                        ))
                    }
                }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f).apply {
                    if (index > 0) marginStart = dp(6)
                    if (index < targetPhotoCount - 1) marginEnd = dp(6)
                })
            }
        }
    }

    private fun buildCameraPhotoRail(): View {
        val targetPhotoCount = boothCaptureTargetCount()
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(10), dp(12), dp(10), dp(12))
            background = roundedDrawable(Color.argb(220, 12, 14, 18), 8, Color.argb(82, 255, 255, 255))
            repeat(targetPhotoCount) { index ->
                addView(FrameLayout(this@MainActivity).apply {
                    background = roundedDrawable(
                        if (index < boothPreviewBitmaps.size) COLOR_PREVIEW else Color.argb(120, 255, 255, 255),
                        8,
                        if (index < boothPreviewBitmaps.size) COLOR_PRINT else if (index == boothImageUris.size) COLOR_CAMERA else Color.argb(150, 255, 255, 255),
                    )
                    if (index < boothPreviewBitmaps.size) {
                        addView(ImageView(this@MainActivity).apply {
                            scaleType = ImageView.ScaleType.CENTER_CROP
                            setImageBitmap(boothPreviewBitmaps[index])
                            contentDescription = "Captured photobooth photo ${index + 1}"
                        }, FrameLayout.LayoutParams(
                            FrameLayout.LayoutParams.MATCH_PARENT,
                            FrameLayout.LayoutParams.MATCH_PARENT,
                        ))
                    } else {
                        addView(TextView(this@MainActivity).apply {
                            text = (index + 1).toString()
                            textSize = 22f
                            setTextColor(Color.WHITE)
                            typeface = Typeface.DEFAULT_BOLD
                            gravity = Gravity.CENTER
                            alpha = if (index == boothImageUris.size) 1f else 0.62f
                        }, FrameLayout.LayoutParams(
                            FrameLayout.LayoutParams.MATCH_PARENT,
                            FrameLayout.LayoutParams.MATCH_PARENT,
                        ))
                    }
                }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f).apply {
                    if (index > 0) topMargin = dp(7)
                    if (index < targetPhotoCount - 1) bottomMargin = dp(7)
                })
            }
        }
    }

    private fun drawPhotoboothDecorations(
        bitmap: Bitmap,
        strokes: List<PhotoboothSignatureStroke>,
        stickers: List<PhotoboothSticker>,
    ) {
        if (strokes.isEmpty() && stickers.isEmpty()) return
        val canvas = Canvas(bitmap)
        drawPhotoboothStickers(canvas, RectF(0f, 0f, bitmap.width.toFloat(), bitmap.height.toFloat()), stickers, selectedIndex = -1)
        if (strokes.isEmpty()) return
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        val saved = canvas.saveLayer(0f, 0f, bitmap.width.toFloat(), bitmap.height.toFloat(), null)
        strokes.forEach { stroke ->
            if (stroke.points.size < 2) return@forEach
            paint.color = stroke.color
            paint.xfermode = if (stroke.isEraser) PorterDuffXfermode(PorterDuff.Mode.CLEAR) else null
            paint.strokeWidth = (stroke.widthFraction * minOf(bitmap.width, bitmap.height)).coerceAtLeast(2f)
            val path = Path()
            stroke.points.forEachIndexed { index, point ->
                val x = point.first * bitmap.width
                val y = point.second * bitmap.height
                if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            canvas.drawPath(path, paint)
        }
        paint.xfermode = null
        canvas.restoreToCount(saved)
    }

    private fun composeReceiptboothBitmap(
        photos: List<Bitmap>,
        photoPlacements: List<ReceiptPhotoPlacement> = receiptboothPhotoPlacements.toList(),
        template: ReceiptboothTemplate,
        design: ReceiptboothDesignTemplate = receiptboothDesignTemplate,
        filter: ReceiptboothFilter = ReceiptboothFilter.CLASSIC,
        printBrightness: Int = receiptPrintBrightness,
        printDarkness: Int = receiptPrintDarkness,
        brandingName: String? = receiptboothBrandName(),
        includeDecorations: Boolean,
        printWidthDots: Int = activePrinter.thermalPrintWidthDots(),
        strokes: List<PhotoboothSignatureStroke> = photoboothSignatureStrokes,
        stickers: List<PhotoboothSticker> = photoboothStickers,
    ): Bitmap {
        val width = printWidthDots
        val designBitmap = requireNotNull(decodeReceiptboothBrandedArtwork(design, brandingName)) {
            "Could not load ${design.displayName} receipt design."
        }
        val height = (width * designBitmap.height.toFloat() / designBitmap.width).roundToInt()
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textAlign = Paint.Align.CENTER
            typeface = Typeface.DEFAULT_BOLD
        }
        try {
            canvas.drawColor(Color.WHITE)
            canvas.drawBitmap(
                designBitmap,
                Rect(0, 0, designBitmap.width, designBitmap.height),
                Rect(0, 0, width, height),
                paint,
            )
        } finally {
            designBitmap.recycle()
        }
        val photoArea = RectF(
            design.photoLeft * width,
            design.photoTop * height,
            design.photoRight * width,
            design.photoBottom * height,
        )
        paint.style = Paint.Style.FILL
        paint.color = Color.WHITE
        canvas.drawRect(photoArea, paint)
        receiptboothDesignPhotoSlots(template.photoCount, photoArea, width).forEachIndexed { index, slot ->
            drawReceiptDesignFrame(
                canvas = canvas,
                innerRect = slot,
                photoNumber = index + 1,
                photo = photos.getOrNull(index),
                photoPlacement = photoPlacements.getOrElse(index) { ReceiptPhotoPlacement() },
                paint = paint,
                textPaint = textPaint,
                filter = filter,
                printBrightness = printBrightness,
                printDarkness = printDarkness,
            )
        }
        if (includeDecorations) {
            drawPhotoboothDecorations(bitmap, strokes, stickers)
        }
        return bitmap
    }

    private fun receiptboothDesignPhotoSlots(photoCount: Int, photoArea: RectF, pageWidth: Int): List<RectF> {
        val inset = (pageWidth * 0.006f).coerceAtLeast(2f)
        val gap = (pageWidth * 0.018f).coerceAtLeast(5f)
        val area = RectF(photoArea).apply { inset(inset, inset) }
        val middleX = area.centerX()
        val middleY = area.centerY()
        return when (photoCount.coerceIn(1, 4)) {
            1 -> listOf(area)
            2 -> listOf(
                RectF(area.left, area.top, area.right, middleY - gap / 2f),
                RectF(area.left, middleY + gap / 2f, area.right, area.bottom),
            )
            3 -> {
                val splitY = area.top + area.height() * 0.56f
                listOf(
                    RectF(area.left, area.top, area.right, splitY - gap / 2f),
                    RectF(area.left, splitY + gap / 2f, middleX - gap / 2f, area.bottom),
                    RectF(middleX + gap / 2f, splitY + gap / 2f, area.right, area.bottom),
                )
            }
            else -> listOf(
                RectF(area.left, area.top, middleX - gap / 2f, middleY - gap / 2f),
                RectF(middleX + gap / 2f, area.top, area.right, middleY - gap / 2f),
                RectF(area.left, middleY + gap / 2f, middleX - gap / 2f, area.bottom),
                RectF(middleX + gap / 2f, middleY + gap / 2f, area.right, area.bottom),
            )
        }
    }

    private fun drawReceiptDesignFrame(
        canvas: Canvas,
        innerRect: RectF,
        photoNumber: Int,
        photo: Bitmap?,
        photoPlacement: ReceiptPhotoPlacement = ReceiptPhotoPlacement(),
        paint: Paint,
        textPaint: Paint,
        filter: ReceiptboothFilter,
        printBrightness: Int,
        printDarkness: Int,
    ) {
        drawReceiptPhoto(canvas, photo, innerRect, paint, filter, printBrightness, printDarkness, photoPlacement)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = (canvas.width * 0.006f).coerceAtLeast(2f)
        paint.color = Color.BLACK
        paint.pathEffect = null
        canvas.drawRect(innerRect, paint)
        if (photo == null) {
            textPaint.color = Color.BLACK
            textPaint.textAlign = Paint.Align.CENTER
            textPaint.typeface = Typeface.DEFAULT_BOLD
            textPaint.textSize = (innerRect.width() * 0.12f).coerceIn(13f, 22f)
            canvas.drawText("PHOTO $photoNumber", innerRect.centerX(), innerRect.centerY(), textPaint)
        }
    }

    private fun composeCustomReceiptboothBitmap(
        photos: List<Bitmap>,
        photoPlacements: List<ReceiptPhotoPlacement> = receiptboothPhotoPlacements.toList(),
        backgroundUri: String?,
        backgroundDesign: ReceiptboothDesignTemplate?,
        frames: List<PhotoLayoutComposer.PhotoFrame>,
        backgroundPlacement: PhotoLayoutComposer.BackgroundPlacement,
        backgroundInFront: Boolean,
        adminStickers: List<PhotoboothSticker>,
        templateTextOverrides: Map<String, String> = receiptboothTemplateTextOverrides,
        filter: ReceiptboothFilter = receiptboothFilter,
        printBrightness: Int = receiptPrintBrightness,
        printDarkness: Int = receiptPrintDarkness,
        brandingName: String? = receiptboothBrandName(),
        includeDecorations: Boolean,
        printWidthDots: Int = activePrinter.thermalPrintWidthDots(),
        strokes: List<PhotoboothSignatureStroke>,
        stickers: List<PhotoboothSticker>,
    ): Bitmap {
        val width = printWidthDots
        val height = receiptboothCustomCanvasHeight(width, backgroundDesign)
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textAlign = Paint.Align.CENTER
            typeface = Typeface.DEFAULT_BOLD
        }
        canvas.drawColor(Color.WHITE)
        val background = backgroundDesign?.let { decodeReceiptboothDesignBackground(it, templateTextOverrides, brandingName) }
            ?: backgroundUri?.let { runCatching { decodeBitmap(Uri.parse(it), width, height) }.getOrNull() }
        val effectiveBackgroundInFront = backgroundInFront && backgroundDesign == null
        val effectiveBackgroundPlacement = if (backgroundDesign != null) {
            PhotoLayoutComposer.BackgroundPlacement.default()
        } else {
            backgroundPlacement
        }
        try {
            if (!effectiveBackgroundInFront) {
                drawReceiptboothAdminLayer(
                    canvas,
                    background,
                    effectiveBackgroundPlacement,
                    adminStickers,
                    backgroundDesign,
                )
            }
            frames.forEachIndexed { index, frame ->
                val frameRect = receiptboothFrameToRect(frame, width, height)
                if (backgroundDesign != null) {
                    drawReceiptDesignFrame(
                        canvas = canvas,
                        innerRect = frameRect,
                        photoNumber = index + 1,
                        photo = photos.getOrNull(index),
                        photoPlacement = photoPlacements.getOrElse(index) { ReceiptPhotoPlacement() },
                        paint = paint,
                        textPaint = textPaint,
                        filter = filter,
                        printBrightness = printBrightness,
                        printDarkness = printDarkness,
                    )
                } else {
                    drawReceiptFrame(
                        canvas = canvas,
                        innerRect = frameRect,
                        photoNumber = index + 1,
                        photo = photos.getOrNull(index),
                        photoPlacement = photoPlacements.getOrElse(index) { ReceiptPhotoPlacement() },
                        paint = paint,
                        textPaint = textPaint,
                        filter = filter,
                        printBrightness = printBrightness,
                        printDarkness = printDarkness,
                    )
                }
            }
            if (effectiveBackgroundInFront) {
                drawReceiptboothAdminLayer(canvas, background, effectiveBackgroundPlacement, adminStickers, null)
            }
        } finally {
            background?.recycle()
        }
        if (includeDecorations) {
            drawPhotoboothDecorations(bitmap, strokes, stickers)
        }
        return bitmap
    }

    private fun drawReceiptboothAdminLayer(
        canvas: Canvas,
        background: Bitmap?,
        placement: PhotoLayoutComposer.BackgroundPlacement,
        stickers: List<PhotoboothSticker>,
        backgroundDesign: ReceiptboothDesignTemplate?,
    ) {
        background?.let { drawPlacedTemplateBackground(canvas, it, placement) }
        backgroundDesign?.let { design ->
            val photoArea = RectF(
                design.photoLeft * canvas.width,
                design.photoTop * canvas.height,
                design.photoRight * canvas.width,
                design.photoBottom * canvas.height,
            )
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.FILL
                color = Color.WHITE
            }
            canvas.drawRect(photoArea, paint)
        }
        drawPhotoboothStickers(canvas, RectF(0f, 0f, canvas.width.toFloat(), canvas.height.toFloat()), stickers, selectedIndex = -1)
    }

    private fun drawReceiptTemplateHeader(
        canvas: Canvas,
        width: Int,
        template: ReceiptboothTemplate,
        textPaint: Paint,
        topOffset: Float = 0f,
    ) {
        val businessName = landingBusinessName.ifBlank { "PHOTOTAGS" }.uppercase(Locale.US)
        textPaint.color = Color.BLACK
        textPaint.textAlign = Paint.Align.CENTER
        textPaint.typeface = Typeface.create("sans-serif", Typeface.BOLD)
        textPaint.textSize = 36f
        canvas.drawText(businessName.take(12), width / 2f, 52f + topOffset, textPaint)
        textPaint.textSize = 15f
        canvas.drawText(template.subtitle, width / 2f, 78f + topOffset, textPaint)
        textPaint.typeface = Typeface.create("monospace", Typeface.BOLD)
        textPaint.textSize = 16f
        canvas.drawText("------------------------------", width / 2f, 101f + topOffset, textPaint)
        textPaint.typeface = Typeface.create("monospace", Typeface.NORMAL)
        textPaint.textSize = 12f
        textPaint.textAlign = Paint.Align.LEFT
        canvas.drawText("DATE ${SimpleDateFormat("MM.dd.yyyy", Locale.US).format(Date())}", 30f, 121f + topOffset, textPaint)
        textPaint.textAlign = Paint.Align.RIGHT
        canvas.drawText("NO. 0001", width - 30f, 121f + topOffset, textPaint)
        textPaint.textAlign = Paint.Align.CENTER
    }

    private fun receiptPhotoSlots(
        template: ReceiptboothTemplate,
        width: Int = ThermalEscPosJob.DELI_ES423_PRINT_WIDTH_DOTS,
        topOffset: Float = 0f,
    ): List<RectF> {
        val scaleX = width / ThermalEscPosJob.DELI_ES423_PRINT_WIDTH_DOTS.toFloat()
        fun slot(left: Float, top: Float, right: Float, bottom: Float) =
            RectF(left * scaleX, top + topOffset, right * scaleX, bottom + topOffset)
        return when (template) {
            ReceiptboothTemplate.ONE_SHOT -> listOf(slot(34f, 155f, 350f, 585f))
            ReceiptboothTemplate.TWO_SHOTS -> listOf(
                slot(34f, 155f, 350f, 433f),
                slot(34f, 477f, 350f, 753f),
            )
            ReceiptboothTemplate.THREE_SHOTS -> listOf(
                slot(34f, 155f, 350f, 444f),
                slot(34f, 486f, 174f, 814f),
                slot(210f, 486f, 350f, 814f),
            )
            ReceiptboothTemplate.FOUR_SHOTS -> listOf(
                slot(34f, 155f, 174f, 464f),
                slot(210f, 155f, 350f, 464f),
                slot(34f, 506f, 174f, 814f),
                slot(210f, 506f, 350f, 814f),
            )
        }
    }

    private fun receiptboothHeaderTopOffset(width: Int): Float =
        if (width >= ThermalEscPosJob.ESC_POS_80MM_PRINT_WIDTH_DOTS) -18f else 0f

    private fun receiptboothBodyTopOffset(width: Int): Float =
        if (width >= ThermalEscPosJob.ESC_POS_80MM_PRINT_WIDTH_DOTS) -32f else 0f

    private fun defaultReceiptboothCustomFrames(count: Int): List<PhotoLayoutComposer.PhotoFrame> {
        val template = when (count.coerceIn(1, MAX_RECEIPTBOOTH_CUSTOM_FRAMES)) {
            1 -> ReceiptboothTemplate.ONE_SHOT
            2 -> ReceiptboothTemplate.TWO_SHOTS
            3 -> ReceiptboothTemplate.THREE_SHOTS
            else -> ReceiptboothTemplate.FOUR_SHOTS
        }
        val pageWidthDots = activePrinter.thermalPrintWidthDots()
        val pageWidth = pageWidthDots.toFloat()
        val pageHeight = RECEIPTBOOTH_CANVAS_HEIGHT.toFloat()
        return receiptPhotoSlots(template, pageWidthDots, receiptboothBodyTopOffset(pageWidthDots)).map { rect ->
            PhotoLayoutComposer.PhotoFrame(
                left = rect.left / pageWidth,
                top = rect.top / pageHeight,
                width = rect.width() / pageWidth,
                height = rect.height() / pageHeight,
            )
        }
    }

    private fun receiptboothFrameToRect(frame: PhotoLayoutComposer.PhotoFrame, width: Int, height: Int): RectF =
        RectF(
            frame.left * width,
            frame.top * height,
            (frame.left + frame.width) * width,
            (frame.top + frame.height) * height,
        )

    private fun drawReceiptFrame(
        canvas: Canvas,
        innerRect: RectF,
        photoNumber: Int,
        photo: Bitmap?,
        photoPlacement: ReceiptPhotoPlacement = ReceiptPhotoPlacement(),
        paint: Paint,
        textPaint: Paint,
        filter: ReceiptboothFilter,
        printBrightness: Int = receiptPrintBrightness,
        printDarkness: Int = receiptPrintDarkness,
    ) {
        val outerRect = RectF(innerRect.left - 11f, innerRect.top - 11f, innerRect.right + 11f, innerRect.bottom + 11f)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 5f
        paint.color = Color.BLACK
        paint.pathEffect = null
        canvas.drawRoundRect(outerRect, 9f, 9f, paint)
        drawReceiptPhoto(canvas, photo, innerRect, paint, filter, printBrightness, printDarkness, photoPlacement)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 2f
        paint.color = Color.BLACK
        if (photo == null) {
            paint.pathEffect = android.graphics.DashPathEffect(floatArrayOf(8f, 7f), 0f)
            canvas.drawRect(innerRect, paint)
            paint.pathEffect = null
            textPaint.color = Color.BLACK
            textPaint.textAlign = Paint.Align.CENTER
            textPaint.typeface = Typeface.DEFAULT_BOLD
            textPaint.textSize = if (innerRect.width() < 170f) 20f else 21f
            canvas.drawText("PHOTO $photoNumber", innerRect.centerX(), innerRect.centerY() - 4f, textPaint)
            textPaint.typeface = Typeface.create("sans-serif", Typeface.NORMAL)
            textPaint.textSize = 9f
            canvas.drawText("PLACE IMAGE HERE", innerRect.centerX(), innerRect.centerY() + 23f, textPaint)
        }
    }

    private fun drawReceiptTemplateFooter(canvas: Canvas, width: Int, height: Int, textPaint: Paint, paint: Paint) {
        textPaint.color = Color.BLACK
        textPaint.textAlign = Paint.Align.CENTER
        textPaint.typeface = Typeface.create("monospace", Typeface.BOLD)
        textPaint.textSize = 16f
        canvas.drawText("------------------------------", width / 2f, 959f, textPaint)
        textPaint.typeface = Typeface.DEFAULT_BOLD
        textPaint.textSize = 21f
        canvas.drawText("KEEP THE GOOD TIMES", width / 2f, 993f, textPaint)
        textPaint.typeface = Typeface.create("monospace", Typeface.NORMAL)
        textPaint.textSize = 11f
        canvas.drawText("CAPTURE  *  CREATE  *  PRINT", width / 2f, 1019f, textPaint)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 3f
        paint.color = Color.BLACK
        paint.pathEffect = null
        val path = Path().apply {
            moveTo(0f, height - 12f)
            var x = 0f
            var up = false
            while (x <= width + 16f) {
                x += 12f
                lineTo(x, if (up) height - 12f else height - 1f)
                up = !up
            }
        }
        canvas.drawPath(path, paint)
    }

    private fun drawReceiptPhoto(
        canvas: Canvas,
        photo: Bitmap?,
        destination: RectF,
        paint: Paint,
        filter: ReceiptboothFilter,
        printBrightness: Int = receiptPrintBrightness,
        printDarkness: Int = receiptPrintDarkness,
        placement: ReceiptPhotoPlacement = ReceiptPhotoPlacement(),
    ) {
        paint.style = Paint.Style.FILL
        paint.color = Color.WHITE
        canvas.drawRect(destination, paint)
        if (photo == null) return
        val styledPhoto = applyReceiptboothFilter(photo, filter, printBrightness, printDarkness)
        val bounds = ReceiptPhotoGeometry.bounds(styledPhoto.width, styledPhoto.height,
            destination.width(), destination.height(), placement)
        val positioned = RectF(destination.left + bounds.left, destination.top + bounds.top,
            destination.left + bounds.left + bounds.width, destination.top + bounds.top + bounds.height)
        val saved = canvas.save()
        canvas.clipRect(destination)
        canvas.drawBitmap(styledPhoto, null, positioned, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG))
        canvas.restoreToCount(saved)
        if (styledPhoto !== photo) styledPhoto.recycle()
    }

    private fun applyReceiptboothFilter(
        source: Bitmap,
        filter: ReceiptboothFilter,
        printBrightness: Int = receiptPrintBrightness,
        printDarkness: Int = receiptPrintDarkness,
    ): Bitmap =
        when (filter) {
            ReceiptboothFilter.ORIGINAL -> source
            ReceiptboothFilter.CLASSIC -> clearReceiptPhotoBitmap(source, printBrightness, printDarkness)
            ReceiptboothFilter.SOFT -> softReceiptBitmap(source, printBrightness)
            ReceiptboothFilter.COMIC -> ditherReceiptBitmap(
                source,
                contrast = 1.34f,
                brightness = printBrightness - DEFAULT_RECEIPT_PRINT_BRIGHTNESS,
                threshold = receiptDitherThreshold(printDarkness),
                ordered = true,
                edgeBoost = true,
            )
            ReceiptboothFilter.IMAGEMAGICK -> imageMagickReceiptBitmap(source, printBrightness, printDarkness)
        }

    private fun clearReceiptPhotoBitmap(source: Bitmap, printBrightness: Int, printDarkness: Int): Bitmap {
        val width = source.width
        val height = source.height
        val pixels = IntArray(width * height)
        source.getPixels(pixels, 0, width, 0, 0, width, height)
        val brightness = (printBrightness - DEFAULT_RECEIPT_PRINT_BRIGHTNESS) / 2
        val contrast = 1.04f + (printDarkness.coerceIn(0, MAX_RECEIPT_PRINT_DARKNESS) / 600f)
        for (index in pixels.indices) {
            val gray = adjustedReceiptGray(pixels[index], contrast = contrast, brightness = brightness)
            pixels[index] = Color.rgb(gray, gray, gray)
        }
        return Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)
    }

    private fun softReceiptBitmap(source: Bitmap, printBrightness: Int): Bitmap {
        val width = source.width
        val height = source.height
        val pixels = IntArray(width * height)
        source.getPixels(pixels, 0, width, 0, 0, width, height)
        for (index in pixels.indices) {
            val gray = adjustedReceiptGray(pixels[index], contrast = 1.08f, brightness = printBrightness - 8)
            val band = (gray / 43) * 43
            pixels[index] = Color.rgb(band, band, band)
        }
        return Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)
    }

    private fun ditherReceiptBitmap(
        source: Bitmap,
        contrast: Float,
        brightness: Int,
        threshold: Float,
        ordered: Boolean,
        edgeBoost: Boolean,
    ): Bitmap {
        val width = source.width
        val height = source.height
        val pixels = IntArray(width * height)
        source.getPixels(pixels, 0, width, 0, 0, width, height)
        val gray = FloatArray(pixels.size)
        for (index in pixels.indices) {
            gray[index] = adjustedReceiptGray(pixels[index], contrast, brightness).toFloat()
        }
        if (edgeBoost) boostReceiptEdges(gray, width, height)
        return if (ordered) {
            orderedReceiptDither(gray, width, height, threshold)
        } else {
            floydSteinbergReceiptDither(gray, width, height, threshold)
        }
    }

    private fun imageMagickReceiptBitmap(source: Bitmap, printBrightness: Int, printDarkness: Int): Bitmap {
        val width = source.width
        val height = source.height
        val pixels = IntArray(width * height)
        source.getPixels(pixels, 0, width, 0, 0, width, height)
        val histogram = IntArray(256)
        val gray = FloatArray(pixels.size)
        for (index in pixels.indices) {
            val value = adjustedReceiptGray(pixels[index], contrast = 1.18f, brightness = printBrightness - 12)
            gray[index] = value.toFloat()
            histogram[value] += 1
        }
        val clipCount = (pixels.size * 0.02f).roundToInt()
        var low = 0
        var runningLow = 0
        while (low < histogram.lastIndex && runningLow + histogram[low] < clipCount) {
            runningLow += histogram[low]
            low += 1
        }
        var high = histogram.lastIndex
        var runningHigh = 0
        while (high > low && runningHigh + histogram[high] < clipCount) {
            runningHigh += histogram[high]
            high -= 1
        }
        val range = (high - low).coerceAtLeast(1).toFloat()
        for (index in gray.indices) {
            val normalized = ((gray[index] - low) * 255f / range).coerceIn(0f, 255f)
            gray[index] = ((normalized / 32f).roundToInt() * 32f).coerceIn(0f, 255f)
        }
        boostReceiptEdges(gray, width, height)
        return floydSteinbergReceiptDither(gray, width, height, receiptDitherThreshold(printDarkness))
    }

    private fun receiptDitherThreshold(printDarkness: Int): Float =
        (RECEIPT_DITHER_THRESHOLD + printDarkness).coerceIn(90f, 205f)

    private fun receiptThermalThreshold(printDarkness: Int): Double =
        (ThermalEscPosJob.DEFAULT_IMAGE_THRESHOLD + printDarkness).coerceIn(90.0, 220.0)

    private fun adjustedReceiptGray(pixel: Int, contrast: Float, brightness: Int): Int {
        val luminance = (Color.red(pixel) * 0.299f + Color.green(pixel) * 0.587f + Color.blue(pixel) * 0.114f)
        return ((luminance - 128f) * contrast + 128f + brightness).roundToInt().coerceIn(0, 255)
    }

    private fun boostReceiptEdges(gray: FloatArray, width: Int, height: Int) {
        val original = gray.copyOf()
        for (y in 1 until height - 1) {
            for (x in 1 until width - 1) {
                val index = y * width + x
                val horizontal = kotlin.math.abs(original[index - 1] - original[index + 1])
                val vertical = kotlin.math.abs(original[index - width] - original[index + width])
                gray[index] = (original[index] - (horizontal + vertical) * 0.36f).coerceIn(0f, 255f)
            }
        }
    }

    private fun floydSteinbergReceiptDither(gray: FloatArray, width: Int, height: Int, threshold: Float): Bitmap {
        val values = gray.copyOf()
        val output = IntArray(width * height)
        for (y in 0 until height) {
            for (x in 0 until width) {
                val index = y * width + x
                val oldValue = values[index].coerceIn(0f, 255f)
                val newValue = if (oldValue < threshold) 0f else 255f
                val error = oldValue - newValue
                output[index] = if (newValue == 0f) Color.BLACK else Color.WHITE
                fun spread(dx: Int, dy: Int, amount: Float) {
                    val nx = x + dx
                    val ny = y + dy
                    if (nx in 0 until width && ny in 0 until height) {
                        val target = ny * width + nx
                        values[target] = (values[target] + error * amount).coerceIn(0f, 255f)
                    }
                }
                spread(1, 0, 7f / 16f)
                spread(-1, 1, 3f / 16f)
                spread(0, 1, 5f / 16f)
                spread(1, 1, 1f / 16f)
            }
        }
        return Bitmap.createBitmap(output, width, height, Bitmap.Config.ARGB_8888)
    }

    private fun orderedReceiptDither(gray: FloatArray, width: Int, height: Int, threshold: Float): Bitmap {
        val matrix = intArrayOf(
            0, 8, 2, 10,
            12, 4, 14, 6,
            3, 11, 1, 9,
            15, 7, 13, 5,
        )
        val output = IntArray(width * height)
        for (y in 0 until height) {
            for (x in 0 until width) {
                val localThreshold = threshold - 42f + matrix[(y and 3) * 4 + (x and 3)] * 7f
                output[y * width + x] = if (gray[y * width + x] < localThreshold) Color.BLACK else Color.WHITE
            }
        }
        return Bitmap.createBitmap(output, width, height, Bitmap.Config.ARGB_8888)
    }

    private fun prepareDecoratedPageForPrinter(
        page: Bitmap,
        paperSize: CanonBjRaster3TestJob.PaperSize,
        dpi: Int,
        orientation: PhotoLayoutComposer.PrintOrientation,
    ): Bitmap {
        if (orientation == PhotoLayoutComposer.PrintOrientation.PORTRAIT) return page
        val output = Bitmap.createBitmap(
            paperSize.rasterWidthDots(dpi),
            paperSize.rasterHeightDots(dpi),
            Bitmap.Config.ARGB_8888,
        ).apply { eraseColor(Color.WHITE) }
        Canvas(output).apply {
            translate(output.width.toFloat(), 0f)
            rotate(90f)
            drawBitmap(page, 0f, 0f, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
        }
        page.recycle()
        return output
    }

    private fun drawPhotoboothStickers(
        canvas: Canvas,
        imageRect: RectF,
        stickers: List<PhotoboothSticker>,
        selectedIndex: Int,
    ) {
        if (stickers.isEmpty() || imageRect.isEmpty) return
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textAlign = Paint.Align.CENTER
            typeface = Typeface.DEFAULT_BOLD
            setShadowLayer(5f, 0f, 3f, Color.argb(130, 0, 0, 0))
        }
        val outlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_ACCENT
            style = Paint.Style.STROKE
            strokeWidth = dp(2).toFloat()
        }
        val deleteFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.FILL
        }
        val deleteStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_CAMERA
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeWidth = dp(2).toFloat()
        }
        val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)
        stickers.forEachIndexed { index, sticker ->
            val centerX = imageRect.left + sticker.centerX * imageRect.width()
            val centerY = imageRect.top + sticker.centerY * imageRect.height()
            val size = (sticker.sizeFraction * minOf(imageRect.width(), imageRect.height())).coerceAtLeast(dp(18).toFloat())
            textPaint.color = sticker.color
            textPaint.textSize = size
            val imageBitmap = sticker.drawableResId?.let { stickerBitmap(it) }
            val stickerBounds = if (imageBitmap != null) {
                val aspect = imageBitmap.width.toFloat() / imageBitmap.height.toFloat()
                val drawWidth: Float
                val drawHeight: Float
                if (aspect >= 1f) {
                    drawWidth = size
                    drawHeight = size / aspect
                } else {
                    drawWidth = size * aspect
                    drawHeight = size
                }
                RectF(
                    centerX - drawWidth / 2f,
                    centerY - drawHeight / 2f,
                    centerX + drawWidth / 2f,
                    centerY + drawHeight / 2f,
                )
            } else {
                val bounds = Rect()
                textPaint.getTextBounds(sticker.text, 0, sticker.text.length, bounds)
                RectF(
                    centerX - bounds.width() / 2f,
                    centerY - size / 2f,
                    centerX + bounds.width() / 2f,
                    centerY + size / 2f,
                )
            }
            canvas.save()
            canvas.rotate(sticker.rotationDegrees, centerX, centerY)
            if (index == selectedIndex) {
                val padding = size * 0.22f
                canvas.drawRoundRect(
                    stickerBounds.left - padding,
                    stickerBounds.top - padding,
                    stickerBounds.right + padding,
                    stickerBounds.bottom + padding,
                    dp(8).toFloat(),
                    dp(8).toFloat(),
                    outlinePaint,
                )
                val buttonRadius = dp(11).toFloat()
                val buttonCenterX = stickerBounds.right + padding
                val buttonCenterY = stickerBounds.top - padding
                canvas.drawCircle(buttonCenterX, buttonCenterY, buttonRadius, deleteFillPaint)
                canvas.drawCircle(buttonCenterX, buttonCenterY, buttonRadius, deleteStrokePaint)
                val xInset = buttonRadius * 0.42f
                canvas.drawLine(
                    buttonCenterX - xInset,
                    buttonCenterY - xInset,
                    buttonCenterX + xInset,
                    buttonCenterY + xInset,
                    deleteStrokePaint,
                )
                canvas.drawLine(
                    buttonCenterX + xInset,
                    buttonCenterY - xInset,
                    buttonCenterX - xInset,
                    buttonCenterY + xInset,
                    deleteStrokePaint,
                )
            }
            if (imageBitmap != null) {
                canvas.drawBitmap(imageBitmap, null, stickerBounds, bitmapPaint)
            } else {
                canvas.drawText(sticker.text, centerX, centerY - (textPaint.descent() + textPaint.ascent()) / 2f, textPaint)
            }
            canvas.restore()
        }
    }

    @Synchronized
    private fun stickerBitmap(resourceId: Int): Bitmap? =
        stickerBitmapCache[resourceId] ?: BitmapFactory.decodeResource(resources, resourceId)?.also {
            stickerBitmapCache[resourceId] = it
        }

    private fun bindFrontCamera(previewView: PreviewView, countdownView: TextView, onFacingSelected: (Boolean) -> Unit) {
        val providerFuture = ProcessCameraProvider.getInstance(this)
        providerFuture.addListener({
            if (screenState != ScreenState.CAMERA) return@addListener
            runCatching {
                val provider = providerFuture.get()
                cameraProvider = provider
                provider.unbindAll()
                val selector = if (provider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA)) {
                    CameraSelector.DEFAULT_FRONT_CAMERA
                } else {
                    CameraSelector.DEFAULT_BACK_CAMERA
                }
                onFacingSelected(selector == CameraSelector.DEFAULT_FRONT_CAMERA)
                if (boothMirrorMode && kioskMode == KioskMode.PHOTOBOOTH &&
                    selector == CameraSelector.DEFAULT_BACK_CAMERA) {
                    previewView.scaleX = -1f
                }
                val preview = Preview.Builder().build().also {
                    it.surfaceProvider = previewView.surfaceProvider
                }
                val capture = ImageCapture.Builder()
                    .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
                    .build()
                imageCapture = capture
                provider.bindToLifecycle(this, selector, preview, capture)
                previewView.postDelayed({
                    if (screenState == ScreenState.CAMERA && imageCapture === capture) {
                        startCameraCountdown(countdownView) { captureCameraPhoto(previewView) }
                    }
                }, CAMERA_PREVIEW_WARMUP_MS)
            }.onFailure { error ->
                closeCameraScreen()
                showStatusMessage(error.message ?: "The camera could not be started", true)
            }
        }, ContextCompat.getMainExecutor(this))
    }

    private fun bindUsbCamera(previewView: TextureView, countdownView: TextView) {
        AppDebugLog.log("UVC", "Binding USB webcam to live preview")
        var activePreviewSize: UvcCameraController.PreviewSize? = null
        previewView.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
            activePreviewSize?.let { configureUsbPreviewTransform(previewView, it) }
        }
        usbCameraController.start(
            view = previewView,
            ready = { size ->
                if (screenState != ScreenState.CAMERA || cameraSource != CameraSource.USB_WEBCAM) return@start
                AppDebugLog.log("UVC", "Live preview ready at ${size.width}x${size.height}")
                activePreviewSize = size
                configureUsbPreviewTransform(previewView, size)
                previewView.postDelayed({
                    if (screenState == ScreenState.CAMERA && cameraSource == CameraSource.USB_WEBCAM) {
                        startCameraCountdown(countdownView, ::captureUsbCameraPhoto)
                    }
                }, CAMERA_PREVIEW_WARMUP_MS)
            },
            error = { message ->
                if (screenState != ScreenState.CAMERA || cameraSource != CameraSource.USB_WEBCAM) return@start
                AppDebugLog.log("UVC ERROR", message)
                closeCameraScreen()
                showStatusMessage(message, true)
            },
        )
    }

    private fun bindCanonEosCamera(previewView: ImageView, countdownView: TextView) {
        val expectedSource = cameraSource
        AppDebugLog.log("CANON_PTP", "Binding ${expectedSource.displayName} to live preview")
        canonEosCameraController.start(
            view = previewView,
            profile = canonEosProfileForCameraSource(expectedSource),
            ready = { size ->
                if (screenState != ScreenState.CAMERA || cameraSource != expectedSource) return@start
                AppDebugLog.log("CANON_PTP", "Live preview ready at ${size.width}x${size.height}")
                previewView.postDelayed({
                    if (screenState == ScreenState.CAMERA && cameraSource == expectedSource) {
                        startCameraCountdown(countdownView, ::captureCanonEosPhoto)
                    }
                }, CAMERA_PREVIEW_WARMUP_MS)
            },
            error = { message ->
                if (screenState != ScreenState.CAMERA || cameraSource != expectedSource) return@start
                AppDebugLog.log("CANON_PTP ERROR", message)
                closeCameraScreen()
                showStatusMessage(message, true)
            },
        )
    }

    private fun configureUsbPreviewTransform(
        previewView: TextureView,
        previewSize: UvcCameraController.PreviewSize,
    ) {
        if (previewView.width <= 0 || previewView.height <= 0) return
        val viewRatio = previewView.width.toFloat() / previewView.height
        val cameraRatio = previewSize.width.toFloat() / previewSize.height
        val scaleX = if (cameraRatio > viewRatio) cameraRatio / viewRatio else 1f
        val scaleY = if (cameraRatio < viewRatio) viewRatio / cameraRatio else 1f
        previewView.setTransform(Matrix().apply {
            setScale(scaleX, scaleY, previewView.width / 2f, previewView.height / 2f)
        })
    }

    private fun startCameraCountdown(countdownView: TextView, capture: () -> Unit) {
        if (currentSessionVoucherPaid) {
            voucherCountdownResume = { startCameraCountdown(countdownView, capture) }
            if (voucherExitWarningVisible) return
        }
        cameraCountdown?.cancel()
        countdownView.text = cameraTimerSeconds.toString()
        cameraCountdown = object : CountDownTimer(cameraTimerSeconds * 1_000L, 200L) {
            override fun onTick(millisUntilFinished: Long) {
                val seconds = ((millisUntilFinished + 999L) / 1_000L).coerceAtLeast(1L)
                countdownView.text = seconds.toString()
            }

            override fun onFinish() {
                countdownView.text = "Smile!"
                capture()
            }
        }.start()
    }

    private fun captureCameraPhoto(previewView: PreviewView) {
        val capture = imageCapture ?: return
        cameraCountdown = null
        capture.targetRotation = previewView.display.rotation
        val directory = File(cacheDir, "captures").apply { mkdirs() }
        val file = File(directory, "phototags_${System.currentTimeMillis()}.jpg")
        val output = ImageCapture.OutputFileOptions.Builder(file).build()
        capture.takePicture(output, ContextCompat.getMainExecutor(this), object : ImageCapture.OnImageSavedCallback {
            override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                if (screenState != ScreenState.CAMERA) {
                    file.delete()
                    return
                }
                finishCameraCapture(file, "Camera photo")
            }

            override fun onError(exception: ImageCaptureException) {
                file.delete()
                closeCameraScreen()
                showStatusMessage(exception.message ?: "The photo could not be captured", true)
            }
        })
    }

    private fun captureUsbCameraPhoto() {
        cameraCountdown = null
        val directory = File(cacheDir, "captures").apply { mkdirs() }
        val file = File(directory, "phototags_usb_${System.currentTimeMillis()}.jpg")
        AppDebugLog.log("UVC", "Requesting still photo: ${file.name}")
        usbCameraController.captureJpeg(file) { result ->
            result.onSuccess {
                AppDebugLog.log("UVC", "Still photo saved: ${file.name} (${file.length()} bytes)")
                if (screenState != ScreenState.CAMERA) {
                    file.delete()
                    return@onSuccess
                }
                finishCameraCapture(file, "USB webcam photo")
            }.onFailure { error ->
                AppDebugLog.log("UVC ERROR", "Still photo failed", error)
                file.delete()
                closeCameraScreen()
                showStatusMessage(error.message ?: "The USB webcam photo could not be captured", true)
            }
        }
    }

    private fun captureCanonEosPhoto() {
        cameraCountdown = null
        val directory = File(cacheDir, "captures").apply { mkdirs() }
        val file = File(directory, "phototags_canon_${System.currentTimeMillis()}.jpg")
        AppDebugLog.log("CANON_PTP", "Saving Canon EOS live-view photo: ${file.name}")
        canonEosCameraController.captureJpeg(file) { result ->
            result.onSuccess {
                AppDebugLog.log("CANON_PTP", "Canon EOS photo saved: ${file.name} (${file.length()} bytes)")
                if (screenState != ScreenState.CAMERA) {
                    file.delete()
                    return@onSuccess
                }
                finishCameraCapture(file, "Canon EOS photo")
            }.onFailure { error ->
                AppDebugLog.log("CANON_PTP ERROR", "Canon EOS photo failed", error)
                file.delete()
                closeCameraScreen()
                showStatusMessage(error.message ?: "The Canon EOS photo could not be captured", true)
            }
        }
    }

    private fun finishCameraCapture(file: File, name: String) {
        stopCameraSession()
        screenState = ScreenState.KIOSK
        headerTitleText.text = "PHOTO CAPTURED"
        headerModeText.text = "Getting it ready"
        stepLabel.text = "PHOTO CAPTURED"
        stepTitle.text = "Getting it ready"
        stepContainer.removeAllViews()
        stepContainer.addView(ProgressBar(this).apply {
            indeterminateTintList = ColorStateList.valueOf(COLOR_ACCENT)
        }, FrameLayout.LayoutParams(dp(64), dp(64), Gravity.CENTER))
        val uri = FileProvider.getUriForFile(this, "$packageName.fileprovider", file)
        val mirrorCapture = when (kioskMode) {
            KioskMode.RECEIPTBOOTH -> receiptCameraMirrorMode
            KioskMode.PHOTOBOOTH -> boothMirrorMode
            else -> false
        }
        if (mirrorCapture) {
            Thread {
                val result = runCatching { mirrorCapturedPhoto(file, uri) }
                runOnUiThread {
                    result.onSuccess { receiveCapturedPhoto(uri, name) }.onFailure { error ->
                        file.delete()
                        showStep(if (kioskMode == KioskMode.RECEIPTBOOTH) receiptboothReturnStep() else LANDING_STEP)
                        showStatusMessage(error.message ?: "The photo could not be mirrored", true)
                    }
                }
            }.start()
        } else {
            receiveCapturedPhoto(uri, name)
        }
    }

    private fun mirrorCapturedPhoto(file: File, uri: Uri) {
        val source = if (Build.VERSION.SDK_INT >= 28) {
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(contentResolver, uri)) { decoder, _, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }
        } else {
            val bitmap = BitmapFactory.decodeFile(file.absolutePath) ?: error("The photo could not be opened")
            val exif = android.media.ExifInterface(file.absolutePath)
            val orientation = exif.getAttributeInt(android.media.ExifInterface.TAG_ORIENTATION, android.media.ExifInterface.ORIENTATION_NORMAL)
            val matrix = Matrix().apply {
                when (orientation) {
                    android.media.ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> setScale(-1f, 1f)
                    android.media.ExifInterface.ORIENTATION_ROTATE_180 -> setRotate(180f)
                    android.media.ExifInterface.ORIENTATION_FLIP_VERTICAL -> setScale(1f, -1f)
                    android.media.ExifInterface.ORIENTATION_TRANSPOSE -> { setRotate(90f); postScale(-1f, 1f) }
                    android.media.ExifInterface.ORIENTATION_ROTATE_90 -> setRotate(90f)
                    android.media.ExifInterface.ORIENTATION_TRANSVERSE -> { setRotate(270f); postScale(-1f, 1f) }
                    android.media.ExifInterface.ORIENTATION_ROTATE_270 -> setRotate(270f)
                }
            }
            Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true).also {
                if (it !== bitmap) bitmap.recycle()
            }
        }
        val mirrored = Bitmap.createBitmap(source, 0, 0, source.width, source.height, Matrix().apply { setScale(-1f, 1f) }, true)
        try {
            file.outputStream().use { check(mirrored.compress(Bitmap.CompressFormat.JPEG, 95, it)) }
        } finally {
            if (mirrored !== source) mirrored.recycle()
            source.recycle()
        }
    }

    private fun closeCameraScreen(skipPaidCoinWarning: Boolean = false) {
        if (!skipPaidCoinWarning && shouldWarnBeforeLeavingPaidCoinSession()) {
            showPaidCoinSessionExitWarning {
                closeCameraScreen(skipPaidCoinWarning = true)
            }
            return
        }
        stopCameraSession()
        screenState = ScreenState.KIOSK
        showStep(when {
            kioskMode == KioskMode.RECEIPTBOOTH -> receiptboothReturnStep()
            kioskMode == KioskMode.PHOTOBOOTH -> LANDING_STEP
            else -> PHOTO_STEP
        })
    }

    private fun stopCameraSession() {
        voucherCountdownResume = null
        AppDebugLog.log("CAMERA", "Stopping camera session")
        cameraCountdown?.cancel()
        cameraCountdown = null
        imageCapture = null
        cameraProvider?.unbindAll()
        cameraProvider = null
        usbCameraController.stop()
        canonEosCameraController.stop()
    }

    private fun receiveCapturedPhoto(uri: Uri, name: String) {
        when (kioskMode) {
            KioskMode.NEWSPAPER -> addNewspaperPhoto(uri)
            KioskMode.PHOTOBOOTH -> addPhotoboothPhoto(uri)
            KioskMode.RECEIPTBOOTH -> addReceiptboothPhoto(uri)
            KioskMode.ID_PHOTO -> selectPhoto(uri, name)
            KioskMode.LIVE_CAMERA -> Unit
        }
    }

    private fun addPhotoboothPhoto(uri: Uri) {
        if (boothImageUris.size >= PHOTOBOOTH_PHOTO_COUNT) return
        setBusy(true, "Loading")
        Thread {
            val result = runCatching { decodeBitmap(uri, PREVIEW_MAX_WIDTH, PREVIEW_MAX_HEIGHT) }
            runOnUiThread {
                result.onSuccess { bitmap ->
                    if (bitmap == null) {
                        showStatusMessage("This photo could not be opened", true)
                        showStep(PHOTO_STEP)
                    } else {
                        boothImageUris += uri
                        boothPreviewBitmaps += bitmap
                        setBusy(false)
                        if (boothImageUris.size == PHOTOBOOTH_PHOTO_COUNT) {
                            if (boothDecorPageEnabled) {
                                showStep(REVIEW_STEP)
                            } else {
                                printSelectedPhoto()
                            }
                        } else {
                            showPhotoboothIntermission()
                        }
                    }
                }.onFailure { error ->
                    showStatusMessage(error.message ?: "This photo could not be opened", true)
                    showStep(PHOTO_STEP)
                }
            }
        }.start()
    }

    private fun addReceiptboothPhoto(uri: Uri) {
        val targetPhotoCount = receiptboothActiveFrameCount()
        if (boothImageUris.size >= targetPhotoCount) return
        setBusy(true, "Loading")
        Thread {
            val result = runCatching { decodeBitmap(uri, PREVIEW_MAX_WIDTH, PREVIEW_MAX_HEIGHT) }
            runOnUiThread {
                result.onSuccess { bitmap ->
                    if (bitmap == null) {
                        showStatusMessage("This photo could not be opened", true)
                        showStep(receiptboothReturnStep())
                    } else {
                        boothImageUris += uri
                        boothPreviewBitmaps += bitmap
                        selectedImageUri = uri
                        selectedImageName = "Receiptbooth photo ${boothImageUris.size}"
                        setBusy(false)
                        if (boothImageUris.size == targetPhotoCount) {
                            if (boothDecorPageEnabled) {
                                showStep(RECEIPT_DECOR_STEP)
                            } else {
                                printSelectedPhoto()
                            }
                        } else {
                            showPhotoboothIntermission()
                        }
                    }
                }.onFailure { error ->
                    showStatusMessage(error.message ?: "This photo could not be opened", true)
                    showStep(receiptboothReturnStep())
                }
            }
        }.start()
    }

    private fun showPhotoboothIntermission() {
        val targetPhotoCount = boothCaptureTargetCount()
        stopSpecialScreenEffects()
        screenState = ScreenState.KIOSK
        isBusy = false
        hideHeaderActionButtons()
        stepBarView.visibility = View.GONE
        updateStepProgress(PHOTO_STEP)
        footerView.visibility = View.GONE
        headerTitleText.text = "PHOTO ${boothImageUris.size} OF $targetPhotoCount"
        headerModeText.text = "Great shot"
        stepLabel.text = headerTitleText.text
        stepTitle.text = headerModeText.text
        stepContainer.removeAllViews()
        stepContainer.addView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(28), dp(28), dp(28), dp(28))
            addView(TextView(this@MainActivity).apply {
                text = boothImageUris.size.toString()
                textSize = 56f
                setTextColor(Color.WHITE)
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                background = circleDrawable(COLOR_PRINT)
            }, LinearLayout.LayoutParams(dp(118), dp(118)))
            addView(TextView(this@MainActivity).apply {
                text = "Next photo starting automatically"
                textSize = 18f
                setTextColor(COLOR_TEXT)
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                setPadding(dp(12), dp(24), dp(12), 0)
            })
        }, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT,
        ))

        photoboothSequenceTimer = object : CountDownTimer(PHOTOBOOTH_INTERMISSION_MS, PHOTOBOOTH_INTERMISSION_MS) {
            override fun onTick(millisUntilFinished: Long) = Unit
            override fun onFinish() {
                photoboothSequenceTimer = null
                val shouldContinue = when (kioskMode) {
                    KioskMode.NEWSPAPER -> boothImageUris.size < newspaperFrameCount
                    KioskMode.PHOTOBOOTH -> boothImageUris.size < PHOTOBOOTH_PHOTO_COUNT
                    KioskMode.RECEIPTBOOTH -> boothImageUris.size < receiptboothActiveFrameCount()
                    KioskMode.ID_PHOTO -> false
                    KioskMode.LIVE_CAMERA -> false
                }
                if (shouldContinue) {
                    showCameraScreen()
                }
            }
        }.start()
    }

    private fun selectPhoto(uri: Uri, name: String) {
        layoutPreviewBitmap?.recycle()
        layoutPreviewBitmap = null
        idBackgroundPreviewBitmap?.recycle()
        idBackgroundPreviewBitmap = null
        idBackground = IdBackgroundProcessor.Background.ORIGINAL
        idPhotoPlacement = PhotoLayoutComposer.ImagePlacement.default()
        selectedImageUri = uri
        selectedImageName = name
        setBusy(true, "Loading")
        Thread {
            val result = runCatching { decodeBitmap(uri, PREVIEW_MAX_WIDTH, PREVIEW_MAX_HEIGHT) }
            runOnUiThread {
                result.onSuccess { bitmap ->
                    if (bitmap == null) {
                        selectedImageUri = null
                        showStatusMessage("This image could not be opened", true)
                        showStep(PHOTO_STEP)
                    } else {
                        previewBitmap?.recycle()
                        previewBitmap = bitmap
                        setBusy(false)
                        showStep(REVIEW_STEP)
                    }
                }.onFailure { error ->
                    selectedImageUri = null
                    showStatusMessage(error.message ?: "This image could not be opened", true)
                    showStep(PHOTO_STEP)
                }
            }
        }.start()
    }

    private fun selectReceiptboothPhoto(uri: Uri, name: String) {
        layoutPreviewBitmap?.recycle()
        layoutPreviewBitmap = null
        selectedImageUri = uri
        selectedImageName = name
        setBusy(true, "Loading")
        Thread {
            val result = runCatching { decodeBitmap(uri, PREVIEW_MAX_WIDTH, PREVIEW_MAX_HEIGHT) }
            runOnUiThread {
                result.onSuccess { bitmap ->
                    if (bitmap == null) {
                        selectedImageUri = null
                        showStatusMessage("This photo could not be opened", true)
                        showStep(RECEIPT_PHOTO_STEP)
                    } else {
                        previewBitmap?.recycle()
                        previewBitmap = bitmap
                        setBusy(false)
                        if (boothDecorPageEnabled) {
                            showStep(RECEIPT_DECOR_STEP)
                        } else {
                            printSelectedPhoto()
                        }
                    }
                }.onFailure { error ->
                    selectedImageUri = null
                    showStatusMessage(error.message ?: "This photo could not be opened", true)
                    showStep(RECEIPT_PHOTO_STEP)
                }
            }
        }.start()
    }

    private fun selectIdBackground(background: IdBackgroundProcessor.Background) {
        if (background == idBackground &&
            (background == IdBackgroundProcessor.Background.ORIGINAL || idBackgroundPreviewBitmap != null)
        ) return

        idBackground = background
        idBackgroundPreviewBitmap?.recycle()
        idBackgroundPreviewBitmap = null
        layoutPreviewBitmap?.recycle()
        layoutPreviewBitmap = null
        showStep(REVIEW_STEP)
        if (background == IdBackgroundProcessor.Background.ORIGINAL) return

        val source = previewBitmap ?: return
        setBusy(true, "Removing background")
        showStatusMessage("Preparing ${background.displayName.lowercase()} ID background", false)
        printPreparationExecutor.execute {
            val result = runCatching { IdBackgroundProcessor.replaceBackground(source, background) }
            runOnUiThread {
                setBusy(false)
                result.onSuccess { processed ->
                    if (idBackground == background) {
                        idBackgroundPreviewBitmap = processed
                        showStatusMessage("${background.displayName} background ready", false)
                    } else {
                        processed.recycle()
                    }
                }.onFailure { error ->
                    idBackground = IdBackgroundProcessor.Background.ORIGINAL
                    showStatusMessage(error.message ?: "Could not remove the photo background", true)
                }
                showStep(REVIEW_STEP)
            }
        }
    }

    private fun printSelectedPhoto() {
        if (!sessionReadyForReview()) return
        if (!ensureLicensedOrTrialAccess("print photos")) return
        if (kioskMode == KioskMode.NEWSPAPER && activePrinter.isThermal()) {
            showStatusMessage("Choose an A4 printer in Admin > Print for Newspaper Booth", true)
            return
        }
        if (kioskMode == KioskMode.NEWSPAPER) applyPrinterDefaults()
        photoboothAutoPrintTimer?.cancel()
        photoboothAutoPrintTimer = null
        val effectivePaperSize = effectivePhotoPaperSize()
        val request = SessionPrintRequest(
            kioskMode = kioskMode,
            thermalBluetoothEnabled = thermalBluetoothEnabled,
            bluetoothPrinterAddress = bluetoothPrinterAddress,
            bluetoothPrintQuality = bluetoothPrintQuality,
            boothImageUris = boothImageUris.toList(),
            selectedImageUri = selectedImageUri,
            boothTemplate = if (kioskMode == KioskMode.PHOTOBOOTH && photoboothLockAdminTemplate) {
                PhotoLayoutComposer.BoothTemplate.CUSTOM
            } else {
                boothTemplate
            },
            customBoothTemplateBackgroundUri = customTemplateBackgroundUri,
            customBoothTemplateBackgroundTemplate = customTemplateBackgroundTemplate,
            customBoothTemplateFrames = customTemplateFrames,
            customBoothTemplateBackgroundPlacement = customTemplateBackgroundPlacement,
            customBoothTemplateBackgroundInFront = customTemplateBackgroundInFront,
            customBoothTemplateStickers = customTemplateStickers.toList(),
            idLayout = idLayout,
            idBackground = idBackground,
            idPhotoPlacement = idPhotoPlacement,
            imageMode = if (kioskMode == KioskMode.NEWSPAPER) newspaperPhotoImageMode() else imageMode,
            paperSize = effectivePaperSize,
            printOrientation = printOrientation,
            mediaType = mediaType,
            photoPrintSpeed = photoPrintSpeed,
            epsonHorizontalOffsetHundredths = epsonHorizontalOffsetHundredths,
            epsonVerticalOffsetHundredths = epsonVerticalOffsetHundredths,
            epsonBorderlessEnabled = epsonBorderlessEnabled,
            photoboothSignatureStrokes = photoboothSignatureStrokes.toList(),
            photoboothStickers = photoboothStickers.toList(),
            receiptboothTemplate = receiptboothTemplate,
            receiptboothPrintCopies = effectiveReceiptboothPrintCopies(),
            receiptboothPhotoPlacements = receiptboothPhotoPlacements.toList(),
            receiptboothUseAdminTemplate = receiptboothUsesCustomTemplate(),
            receiptboothCustomBackgroundUri = receiptboothCustomBackgroundUri,
            receiptboothCustomBackgroundDesign = receiptboothCustomBackgroundDesign,
            receiptboothCustomFrames = receiptboothCustomFrames.toList(),
            receiptboothCustomBackgroundPlacement = receiptboothCustomBackgroundPlacement,
            receiptboothCustomBackgroundInFront = receiptboothCustomBackgroundInFront,
            receiptboothCustomStickers = receiptboothCustomStickers.toList(),
            receiptboothDesignTemplate = receiptboothDesignTemplate,
            receiptboothTemplateTextOverrides = receiptboothTemplateTextOverrides.toMap(),
            receiptboothBrandName = receiptboothBrandName(),
            receiptboothFilter = receiptboothFilter,
            receiptPrintBrightness = receiptPrintBrightness,
            receiptPrintDarkness = receiptPrintDarkness,
            colorBrightness = colorBrightness,
            colorVibrance = colorVibrance,
            colorContrast = colorContrast,
            activePrinter = activePrinter,
            newspaperFrameCount = newspaperFrameCount,
            newspaperTemplate = newspaperTemplate,
            newspaperZodiac = newspaperZodiac,
            newspaperBrandName = newspaperBrandName(),
            newspaperCustomLayout = newspaperSelectedLayout,
        )
        awaitingPhotoPrint = true
        printJobSubmitted = false
        sessionPrintFailed = false
        resetPhotoDownloadState()
        val shouldUploadDownloadQr = downloadQrEnabledForCurrentMode()
        // Snapshot ownership before background work begins.
        val galleryIdentity = if (businessPairingState.status == "paired" && qrToken.exists()) {
            GalleryUploadIdentity(businessPairingState.businessId, licenseDeviceId())
        } else null
        val shouldSaveLocalPhoto = request.kioskMode == KioskMode.PHOTOBOOTH ||
            request.kioskMode == KioskMode.ID_PHOTO ||
            request.kioskMode == KioskMode.RECEIPTBOOTH || request.kioskMode == KioskMode.NEWSPAPER
        val downloadGeneration = if (shouldUploadDownloadQr) {
            markPhotoDownloadUploading()
        } else {
            photoDownloadGeneration
        }
        val gifSourceUris = if (
            shouldUploadDownloadQr &&
            request.kioskMode != KioskMode.ID_PHOTO && request.kioskMode != KioskMode.NEWSPAPER &&
            request.boothImageUris.size >= 2
        ) {
            request.boothImageUris.take(MAX_ANIMATED_GIF_FRAMES)
        } else {
            emptyList()
        }
        val preparedGif = if (gifSourceUris.size >= 2) {
            gifPreparationExecutor.submit<ByteArray> {
                val startedAt = System.currentTimeMillis()
                AppDebugLog.log(
                    "DOWNLOAD",
                    "Parallel GIF preparation started; mode=${request.kioskMode.displayName}, frames=${gifSourceUris.size}",
                )
                val bytes = if (request.kioskMode == KioskMode.RECEIPTBOOTH) {
                    exportReceiptboothAnimatedGifBytes(request, gifSourceUris)
                } else {
                    exportAnimatedGifBytes(gifSourceUris)
                }
                AppDebugLog.log(
                    "DOWNLOAD",
                    "Parallel GIF preparation finished; bytes=${bytes.size}, elapsedMs=${System.currentTimeMillis() - startedAt}",
                )
                bytes
            }
        } else {
            null
        }
        showPrintingScreen()
        setBusy(true, "Preparing")
        val receiptCopyText = if (request.receiptboothPrintCopies == 1) "1 receipt" else "${request.receiptboothPrintCopies} receipts"
        showStatusMessage(
            if (kioskMode == KioskMode.RECEIPTBOOTH) "Preparing $receiptCopyText" else "Preparing ${request.paperSize.displayName} ${request.imageMode.displayName} print",
            false,
        )
        AppDebugLog.log("PRINT", "Preparing ${request.kioskMode.displayName}; printer=${request.activePrinter.displayName}, paper=${request.paperSize.displayName}, media=${request.mediaType.displayName}, speed=${request.photoPrintSpeed.displayName}")
        printPreparationExecutor.execute {
            var bitmap: Bitmap? = null
            var downloadBitmap: Bitmap? = null
            try {
                val sessionBitmaps = createSessionBitmaps(request)
                val printBitmap = sessionBitmaps.printBitmap
                bitmap = printBitmap
                downloadBitmap = sessionBitmaps.downloadBitmap
                if (shouldUploadDownloadQr || shouldSaveLocalPhoto) {
                    // Transfer ownership of the separate display bitmap to the
                    // download worker. JPEG export, storage and QR work must not
                    // hold up raster preparation or printer submission.
                    val copyResult = runCatching {
                        downloadBitmap ?: requireNotNull(printBitmap.copy(Bitmap.Config.ARGB_8888, false))
                    }
                    copyResult.onSuccess { copyBitmap ->
                        downloadBitmap = null
                        queueSessionDigitalCopy(copyBitmap, shouldSaveLocalPhoto, shouldUploadDownloadQr,
                            gifSourceUris, preparedGif, downloadGeneration, galleryIdentity)
                    }.onFailure { error ->
                        reportDigitalCopyFailure(error, shouldUploadDownloadQr, downloadGeneration)
                    }
                }
                if (request.kioskMode == KioskMode.NEWSPAPER) {
                    printNewspaperPage(printBitmap, request.activePrinter, request.imageMode,
                        request.colorBrightness, request.colorVibrance, request.colorContrast)
                    return@execute
                }
                if (request.activePrinter.isEpson()) {
                    val epsonPlacement = EpsonEscp2TestJob.Placement(
                        xOffsetInches = request.epsonHorizontalOffsetHundredths / 100f,
                        yOffsetInches = request.epsonVerticalOffsetHundredths / 100f,
                    )
                    val epsonLayoutLabel = if (request.epsonBorderlessEnabled) "borderless" else "non-borderless"
                    val epsonJob = when (request.activePrinter) {
                        ActivePrinter.EPSON_L18050 -> EpsonEscp2TestJob.createMonochromeImageJob(
                            printBitmap,
                            photoPrintSpeed = request.photoPrintSpeed,
                            placement = epsonPlacement,
                            borderless = request.epsonBorderlessEnabled,
                        )
                        ActivePrinter.EPSON_L3210 -> EpsonEscp2TestJob.createL3210ImageJob(
                            printBitmap,
                            photoPrintSpeed = request.photoPrintSpeed,
                            placement = epsonPlacement,
                            borderless = request.epsonBorderlessEnabled,
                        )
                        ActivePrinter.EPSON_L121 -> EpsonEscp2TestJob.createEscp2BitImageJob(
                            bitmap = printBitmap,
                            mode = request.imageMode,
                            paperSize = request.paperSize,
                            mediaType = request.mediaType,
                            photoPrintSpeed = request.photoPrintSpeed,
                            colorBrightness = request.colorBrightness,
                            colorVibrance = request.colorVibrance,
                            colorContrast = request.colorContrast,
                            placement = epsonPlacement,
                        )
                        ActivePrinter.CANON_G1010, ActivePrinter.DELI_ES423, ActivePrinter.ESC_POS_80MM -> ByteArray(0)
                    }
                    runOnUiThread {
                        markSessionPrintSubmitted()
                        val modeLabel = when (request.kioskMode) {
                            KioskMode.NEWSPAPER -> "Newspaper Booth"
                            KioskMode.PHOTOBOOTH -> "Photobooth"
                            KioskMode.ID_PHOTO -> "ID Photo"
                            KioskMode.RECEIPTBOOTH -> "Receiptbooth"
                            KioskMode.LIVE_CAMERA -> "Live Camera"
                        }
                        when (request.activePrinter) {
                            ActivePrinter.EPSON_L18050 -> {
                                val detail = "$modeLabel ${request.paperSize.displayName} $epsonLayoutLabel auto-fit Epson L18050 ESC/P-R JPEG image"
                                printerManager.connectAndPrintEpsonL18050ImageJob(epsonJob, detail)
                            }
                            ActivePrinter.EPSON_L3210 -> {
                                val detail = "$modeLabel ${request.paperSize.displayName} $epsonLayoutLabel auto-fit Epson L3210 standard ESC/P-R RGB image"
                                printerManager.connectAndPrintEpsonL3210ImageJob(epsonJob, detail)
                            }
                            ActivePrinter.EPSON_L121 -> {
                                val detail = "${request.paperSize.displayName}, ${request.mediaType.displayName}, " +
                                    "${request.imageMode.displayName}, ${request.photoPrintSpeed.displayName}; " +
                                    "brightness ${request.colorBrightness}, vibrance ${request.colorVibrance}, " +
                                    "contrast ${request.colorContrast}; Epson L120 four-level banded raster image"
                                printerManager.connectAndPrintEpsonL121ImageJob(epsonJob, detail)
                            }
                            ActivePrinter.CANON_G1010, ActivePrinter.DELI_ES423, ActivePrinter.ESC_POS_80MM -> Unit
                        }
                    }
                    return@execute
                }
                if (request.activePrinter.isThermal()) {
                    val thermalPaperLabel = request.activePrinter.thermalPaperLabel()
                    val singleThermalJob = createThermalImageJob(
                        printBitmap,
                        request.activePrinter.thermalPrintWidthDots(),
                        request.thermalBluetoothEnabled,
                        request.bluetoothPrinterAddress,
                        threshold = receiptThermalThreshold(request.receiptPrintDarkness),
                    )
                    val thermalJob = if (request.kioskMode == KioskMode.RECEIPTBOOTH) {
                        repeatThermalJob(singleThermalJob, request.receiptboothPrintCopies)
                    } else {
                        singleThermalJob
                    }
                    runOnUiThread {
                        markSessionPrintSubmitted()
                        printThermalJob(
                            thermalJob,
                            if (request.kioskMode == KioskMode.RECEIPTBOOTH) {
                                "$thermalPaperLabel ESC/POS Receiptbooth thermal layout x${request.receiptboothPrintCopies}"
                            } else {
                                "$thermalPaperLabel ESC/POS thermal raster image from ${request.paperSize.displayName} layout"
                            },
                            useBluetooth = request.thermalBluetoothEnabled,
                            bluetoothAddress = request.bluetoothPrinterAddress,
                            bluetoothQuality = request.bluetoothPrintQuality,
                        )
                    }
                    return@execute
                }
                val imageJob = CanonBjRaster3TestJob.createImageJob(
                    printBitmap,
                    request.imageMode,
                    request.paperSize,
                    request.mediaType,
                    request.colorBrightness,
                    request.colorVibrance,
                    request.colorContrast,
                    request.photoPrintSpeed,
                )
                val validation = CanonBjRaster3TestJob.validateImageJob(imageJob)
                if (!validation.valid) throw IllegalStateException(validation.detail)
                AppDebugLog.log("PRINT", "Canon session raster ready: ${validation.detail}; bytes=${imageJob.bytes.size}")
                runOnUiThread {
                    markSessionPrintSubmitted()
                    printerManager.connectAndPrintImage(imageJob)
                }
            } catch (error: Throwable) {
                AppDebugLog.log("PRINT", "Session print preparation failed", error)
                runOnUiThread { showStatusMessage(error.message ?: "Could not prepare the print", true) }
            } finally {
                downloadBitmap?.recycle()
                bitmap?.recycle()
            }
        }
    }

    private fun repeatThermalJob(job: ByteArray, copies: Int): ByteArray {
        val safeCopies = copies.coerceIn(1, MAX_REPRINT_COPIES)
        if (safeCopies == 1) return job
        return ByteArrayOutputStream(job.size * safeCopies).use { output ->
            repeat(safeCopies) { output.write(job) }
            output.toByteArray()
        }
    }

    private fun queueSessionDigitalCopy(
        bitmap: Bitmap,
        saveLocalPhoto: Boolean,
        uploadDownloadQr: Boolean,
        gifSourceUris: List<Uri>,
        preparedGif: Future<ByteArray>?,
        generation: Long,
        galleryIdentity: GalleryUploadIdentity?,
    ) {
        try {
            photoDownloadExecutor.execute {
                try {
                    AppDebugLog.log("DOWNLOAD", "Preparing digital copy independently of printing")
                    val jpegBytes = exportJpegBytes(bitmap)
                    if (saveLocalPhoto) {
                        runCatching { savePhotoLocally(jpegBytes) }
                            .onFailure { AppDebugLog.log("DOWNLOAD", "Could not save local photo; printing continues", it) }
                    }
                    if (uploadDownloadQr) {
                        uploadPhotoDownload(jpegBytes, gifSourceUris, preparedGif, generation, galleryIdentity)
                    } else if (galleryIdentity != null) {
                        // Gallery work does not enable QR downloads or delay printing.
                        runCatching {
                            val info = requestPhotoDownloadUpload(false, galleryIdentity)
                            uploadBytesToSignedUrl(info.signedUploadUrl, jpegBytes, PHOTO_DOWNLOAD_CONTENT_TYPE, "Business layout")
                        }.onFailure { AppDebugLog.log("GALLERY", "Layout upload failed; local copy and printing continue", it) }
                    }
                } catch (error: Throwable) {
                    reportDigitalCopyFailure(error, uploadDownloadQr, generation)
                } finally {
                    bitmap.recycle()
                }
            }
        } catch (error: Exception) {
            bitmap.recycle()
            reportDigitalCopyFailure(error, uploadDownloadQr, generation)
        }
    }

    private fun reportDigitalCopyFailure(error: Throwable, uploadDownloadQr: Boolean, generation: Long) {
        AppDebugLog.log("DOWNLOAD", "Could not prepare digital copy; printing continues", error)
        if (uploadDownloadQr) runOnUiThread {
            if (generation == photoDownloadGeneration) {
                photoDownloadState = PhotoDownloadState(status = PhotoDownloadStatus.FAILED,
                    error = error.message ?: "Could not prepare digital copy.")
                if (screenState == ScreenState.THANK_YOU) showThankYouScreen()
            }
        }
    }

    private fun exportJpegBytes(bitmap: Bitmap): ByteArray {
        return ByteArrayOutputStream().use { output ->
            if (!bitmap.compress(Bitmap.CompressFormat.JPEG, PHOTO_DOWNLOAD_JPEG_QUALITY, output)) {
                throw IllegalStateException("Could not export photo for download.")
            }
            output.toByteArray()
        }
    }

    private fun savePhotoLocally(jpegBytes: ByteArray): Uri {
        val now = Date()
        val dateFolder = LOCAL_PHOTO_DATE_FORMAT.format(now)
        val fileName = "PhotoTags_${LOCAL_PHOTO_FILE_FORMAT.format(now)}.jpg"
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            savePhotoWithMediaStore(jpegBytes, dateFolder, fileName)
        } else {
            savePhotoLegacy(jpegBytes, dateFolder, fileName)
        }
    }

    private fun savePhotoWithMediaStore(jpegBytes: ByteArray, dateFolder: String, fileName: String): Uri {
        val values = android.content.ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
            put(MediaStore.Images.Media.MIME_TYPE, PHOTO_DOWNLOAD_CONTENT_TYPE)
            put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/PhotoTags/$dateFolder")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val resolver = contentResolver
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            ?: throw IllegalStateException("Could not create local photo file.")
        try {
            resolver.openOutputStream(uri)?.use { output ->
                output.write(jpegBytes)
            } ?: throw IllegalStateException("Could not open local photo file.")
            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            return uri
        } catch (error: Throwable) {
            resolver.delete(uri, null, null)
            throw error
        }
    }

    private fun savePhotoLegacy(jpegBytes: ByteArray, dateFolder: String, fileName: String): Uri {
        val directory = File(
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES),
            "PhotoTags/$dateFolder",
        ).apply {
            if (!exists() && !mkdirs()) throw IllegalStateException("Could not create local photo folder.")
        }
        val file = File(directory, fileName)
        FileOutputStream(file).use { output -> output.write(jpegBytes) }
        android.media.MediaScannerConnection.scanFile(this, arrayOf(file.absolutePath), arrayOf(PHOTO_DOWNLOAD_CONTENT_TYPE), null)
        return Uri.fromFile(file)
    }

    private fun resetPhotoDownloadState() {
        photoDownloadGeneration += 1
        photoDownloadQrBitmap?.recycle()
        photoDownloadQrBitmap = null
        photoDownloadState = PhotoDownloadState()
    }

    private fun markPhotoDownloadUploading(): Long {
        photoDownloadGeneration += 1
        photoDownloadQrBitmap?.recycle()
        photoDownloadQrBitmap = null
        photoDownloadState = PhotoDownloadState(status = PhotoDownloadStatus.UPLOADING)
        return photoDownloadGeneration
    }

    private fun uploadPhotoDownload(
        jpegBytes: ByteArray,
        gifSourceUris: List<Uri>,
        preparedGif: Future<ByteArray>?,
        generation: Long,
        galleryIdentity: GalleryUploadIdentity?,
    ) {
        photoDownloadExecutor.execute {
            val wantsGif = preparedGif != null && gifSourceUris.size >= 2
            AppDebugLog.log("DOWNLOAD", "Starting upload; GIF requested=$wantsGif, frames=${gifSourceUris.size}")
            fun requestSlot(includeGif: Boolean): PhotoDownloadUploadInfo {
                if (galleryIdentity != null) {
                    runCatching { requestPhotoDownloadUpload(includeGif, galleryIdentity) }
                        .onSuccess { return it }
                        .onFailure { AppDebugLog.log("GALLERY", "Business association unavailable; preserving QR download", it) }
                }
                return requestPhotoDownloadUpload(includeGif)
            }
            val primaryResult = runCatching {
                val uploadInfo = if (wantsGif) {
                    runCatching { requestSlot(includeGif = true) }
                        .onFailure { AppDebugLog.log("DOWNLOAD", "GIF upload slot request failed; continuing with JPEG", it) }
                        .getOrElse { requestSlot(includeGif = false) }
                } else {
                    requestSlot(includeGif = false)
                }
                uploadBytesToSignedUrl(
                    signedUploadUrl = uploadInfo.signedUploadUrl,
                    bytes = jpegBytes,
                    contentType = PHOTO_DOWNLOAD_CONTENT_TYPE,
                    label = "Photo",
                )
                AppDebugLog.log(
                    "DOWNLOAD",
                    "JPEG uploaded; code=${uploadInfo.code}, GIF slot=${uploadInfo.signedGifUploadUrl.isNotBlank()}",
                )
                uploadInfo to createQrCodeBitmap(uploadInfo.qrUrl, dp(190))
            }
            runOnUiThread {
                if (generation != photoDownloadGeneration) return@runOnUiThread
                primaryResult.onSuccess { (uploadInfo, qrBitmap) ->
                    photoDownloadQrBitmap?.recycle()
                    photoDownloadQrBitmap = qrBitmap
                    photoDownloadState = PhotoDownloadState(
                        status = PhotoDownloadStatus.READY,
                        code = uploadInfo.code,
                        qrUrl = uploadInfo.qrUrl,
                        expiresAt = uploadInfo.expiresAt,
                        gifAvailable = false,
                    )
                    updatePrinterStatus("Download QR ready", STATUS_READY)
                }.onFailure { error ->
                    photoDownloadQrBitmap?.recycle()
                    photoDownloadQrBitmap = null
                    photoDownloadState = PhotoDownloadState(
                        status = PhotoDownloadStatus.FAILED,
                        error = error.message ?: "Could not upload photo for download.",
                    )
                    updatePrinterStatus("Download upload failed", STATUS_ERROR)
                }
                if (screenState == ScreenState.THANK_YOU) showThankYouScreen()
            }

            val uploadInfo = primaryResult.getOrNull()?.first ?: return@execute
            if (!wantsGif || uploadInfo.signedGifUploadUrl.isBlank()) return@execute
            val gifResult = runCatching {
                val startedAt = System.currentTimeMillis()
                val gifBytes = checkNotNull(preparedGif).get()
                AppDebugLog.log(
                    "DOWNLOAD",
                    "Prepared GIF collected; bytes=${gifBytes.size}, waitMs=${System.currentTimeMillis() - startedAt}",
                )
                uploadBytesToSignedUrl(
                    signedUploadUrl = uploadInfo.signedGifUploadUrl,
                    bytes = gifBytes,
                    contentType = PHOTO_DOWNLOAD_GIF_CONTENT_TYPE,
                    label = "Animated GIF",
                )
            }
            gifResult.onFailure { AppDebugLog.log("DOWNLOAD", "GIF generation or upload failed", it) }
            if (gifResult.isFailure) return@execute
            AppDebugLog.log("DOWNLOAD", "GIF uploaded; code=${uploadInfo.code}")
            runOnUiThread {
                if (generation != photoDownloadGeneration || photoDownloadState.status != PhotoDownloadStatus.READY) {
                    return@runOnUiThread
                }
                photoDownloadState = photoDownloadState.copy(gifAvailable = true)
                updatePrinterStatus("Download QR and GIF ready", STATUS_READY)
                if (screenState == ScreenState.THANK_YOU) showThankYouScreen()
            }
        }
    }

    private data class PhotoDownloadUploadInfo(
        val code: String,
        val qrUrl: String,
        val signedUploadUrl: String,
        val signedGifUploadUrl: String,
        val expiresAt: String,
    )

    private data class GalleryUploadIdentity(val businessId: String, val deviceId: String)

    private fun requestPhotoDownloadUpload(includeGif: Boolean, galleryIdentity: GalleryUploadIdentity? = null): PhotoDownloadUploadInfo {
        val galleryToken = galleryIdentity?.let { qrToken.load(it.businessId, it.deviceId) }
        val connection = (URL(PHOTO_DOWNLOAD_UPLOAD_ENDPOINT).openConnection() as HttpURLConnection).apply {
            instanceFollowRedirects = false
            requestMethod = "POST"
            connectTimeout = PHOTO_DOWNLOAD_CONNECT_TIMEOUT_MS
            readTimeout = PHOTO_DOWNLOAD_READ_TIMEOUT_MS
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Accept", "application/json")
        }
        if (galleryToken != null) connection.setRequestProperty("Authorization", "Bearer $galleryToken")
        val requestBody = JSONObject()
            .put("contentType", PHOTO_DOWNLOAD_CONTENT_TYPE)
            .put("includeGif", includeGif)
            .apply { if (galleryIdentity != null) put("deviceId", galleryIdentity.deviceId) }
            .toString()
            .toByteArray(Charsets.UTF_8)
        try {
            connection.outputStream.use { it.write(requestBody) }
            val responseCode = connection.responseCode
            val responseBody = readHttpResponse(connection)
            if (responseCode !in 200..299) {
                throw IllegalStateException("Upload request failed ($responseCode).")
            }
            val json = JSONObject(responseBody)
            if (!json.optBoolean("ok", false)) {
                throw IllegalStateException(json.optString("error", "Upload request was not accepted."))
            }
            val qrUrl = json.optString("qrUrl")
            val signedUploadUrl = json.optString("signedUploadUrl")
            if (qrUrl.isBlank() || signedUploadUrl.isBlank()) {
                throw IllegalStateException("Upload response did not include download URLs.")
            }
            return PhotoDownloadUploadInfo(
                code = json.optString("code"),
                qrUrl = qrUrl,
                signedUploadUrl = signedUploadUrl,
                signedGifUploadUrl = json.optString("signedGifUploadUrl"),
                expiresAt = json.optString("expiresAt"),
            )
        } finally {
            connection.disconnect()
        }
    }

    private fun uploadBytesToSignedUrl(
        signedUploadUrl: String,
        bytes: ByteArray,
        contentType: String,
        label: String,
    ) {
        val connection = (URL(signedUploadUrl).openConnection() as HttpURLConnection).apply {
            requestMethod = "PUT"
            connectTimeout = PHOTO_DOWNLOAD_CONNECT_TIMEOUT_MS
            readTimeout = PHOTO_DOWNLOAD_READ_TIMEOUT_MS
            doOutput = true
            setFixedLengthStreamingMode(bytes.size)
            setRequestProperty("Content-Type", contentType)
        }
        try {
            connection.outputStream.use { it.write(bytes) }
            val responseCode = connection.responseCode
            if (responseCode !in 200..299) {
                readHttpResponse(connection)
                throw IllegalStateException("$label upload failed ($responseCode).")
            }
        } finally {
            connection.disconnect()
        }
    }

    private fun exportAnimatedGifBytes(sourceUris: List<Uri>): ByteArray {
        val frames = mutableListOf<Bitmap>()
        try {
            sourceUris.take(MAX_ANIMATED_GIF_FRAMES).forEach { uri ->
                frames += decodeBitmap(uri, ANIMATED_GIF_MAX_EDGE, ANIMATED_GIF_MAX_EDGE)
                    ?: throw IllegalArgumentException("A GIF frame could not be opened.")
            }
            return AnimatedGifExporter.encode(
                sourceFrames = frames,
                maxEdge = ANIMATED_GIF_MAX_EDGE,
                frameDelayMs = ANIMATED_GIF_FRAME_DELAY_MS,
            )
        } finally {
            frames.forEach(Bitmap::recycle)
        }
    }

    private fun exportReceiptboothAnimatedGifBytes(
        request: SessionPrintRequest,
        sourceUris: List<Uri>,
    ): ByteArray {
        val frames = mutableListOf<Bitmap>()
        try {
            sourceUris.take(MAX_ANIMATED_GIF_FRAMES).forEachIndexed { photoIndex, uri ->
                val source = decodeBitmap(
                    uri,
                    ANIMATED_GIF_SOURCE_MAX_EDGE,
                    ANIMATED_GIF_SOURCE_MAX_EDGE,
                ) ?: throw IllegalArgumentException("A receipt GIF photo could not be opened.")
                try {
                    frames += if (request.receiptboothUseAdminTemplate) {
                        composeCustomReceiptboothBitmap(
                            photos = listOf(source),
                            photoPlacements = listOf(request.receiptboothPhotoPlacements.getOrElse(photoIndex) { ReceiptPhotoPlacement() }),
                            backgroundUri = request.receiptboothCustomBackgroundUri,
                            backgroundDesign = request.receiptboothCustomBackgroundDesign,
                            frames = listOf(combinedReceiptGifFrame(request.receiptboothCustomFrames)),
                            backgroundPlacement = request.receiptboothCustomBackgroundPlacement,
                            backgroundInFront = request.receiptboothCustomBackgroundInFront,
                            adminStickers = request.receiptboothCustomStickers,
                            templateTextOverrides = request.receiptboothTemplateTextOverrides,
                            brandingName = request.receiptboothBrandName,
                            filter = request.receiptboothFilter,
                            printBrightness = request.receiptPrintBrightness,
                            printDarkness = request.receiptPrintDarkness,
                            includeDecorations = true,
                            printWidthDots = ANIMATED_GIF_RECEIPT_COMPOSE_WIDTH,
                            strokes = request.photoboothSignatureStrokes,
                            stickers = request.photoboothStickers,
                        )
                    } else {
                        composeReceiptboothBitmap(
                            photos = listOf(source),
                            photoPlacements = listOf(request.receiptboothPhotoPlacements.getOrElse(photoIndex) { ReceiptPhotoPlacement() }),
                            template = ReceiptboothTemplate.ONE_SHOT,
                            design = request.receiptboothDesignTemplate,
                            brandingName = request.receiptboothBrandName,
                            filter = request.receiptboothFilter,
                            printBrightness = request.receiptPrintBrightness,
                            printDarkness = request.receiptPrintDarkness,
                            includeDecorations = true,
                            printWidthDots = ANIMATED_GIF_RECEIPT_COMPOSE_WIDTH,
                            strokes = request.photoboothSignatureStrokes,
                            stickers = request.photoboothStickers,
                        )
                    }
                } finally {
                    source.recycle()
                }
            }
            return AnimatedGifExporter.encode(
                sourceFrames = frames,
                maxEdge = ANIMATED_GIF_RECEIPT_MAX_EDGE,
                frameDelayMs = ANIMATED_GIF_FRAME_DELAY_MS,
            )
        } finally {
            frames.forEach(Bitmap::recycle)
        }
    }

    private fun combinedReceiptGifFrame(
        sourceFrames: List<PhotoLayoutComposer.PhotoFrame>,
    ): PhotoLayoutComposer.PhotoFrame {
        if (sourceFrames.isEmpty()) {
            return PhotoLayoutComposer.PhotoFrame(left = 0.08f, top = 0.20f, width = 0.84f, height = 0.58f)
        }
        val left = sourceFrames.minOf { it.left }
        val top = sourceFrames.minOf { it.top }
        val right = sourceFrames.maxOf { it.left + it.width }
        val bottom = sourceFrames.maxOf { it.top + it.height }
        return PhotoLayoutComposer.PhotoFrame(
            left = left,
            top = top,
            width = (right - left).coerceAtLeast(0.05f),
            height = (bottom - top).coerceAtLeast(0.05f),
        )
    }

    private fun executeQrWork(action: () -> Unit) {
        if (!qrExecutor.isShutdown) qrExecutor.execute(action)
    }

    private fun qrCanOffer(test: Boolean = false): Boolean {
        val settings = qrSettings ?: return false
        return qrJournalReady && licenseState.licensed && businessPairingState.status == "paired" && qrToken.exists() &&
            (test || qrLocalEnabled) && qrSettingsError.isBlank() &&
            System.currentTimeMillis() - settings.refreshedAt in 0..60_000 &&
            settings.allows(businessPairingState.businessId, test)
    }

    private fun refreshQrPaymentSetup(force: Boolean, after: ((Boolean) -> Unit)? = null) {
        if (!licenseState.licensed || businessPairingState.status != "paired" || !qrToken.exists()) {
            qrSettings = null
            qrSettingsError = "Pair this licensed device with a fresh code to enable QR Ph payments."
            after?.invoke(false)
            return
        }
        if (qrSetupBusy) { after?.let(qrSetupCallbacks::add); return }
        if (!force && System.currentTimeMillis() - qrRefreshAttempt < 30_000) return
        after?.let(qrSetupCallbacks::add)
        qrSetupBusy = true
        qrRefreshAttempt = System.currentTimeMillis()
        val generation = qrAccountGeneration
        val business = businessPairingState.businessId
        val device = licenseDeviceId()
        executeQrWork {
            val result = runCatching {
                QrPaymentApi(LICENSE_BASE_URL) { qrToken.load(business, device) }.settings(device).also {
                    require(it.businessId == business && it.status == "paired") { "Business is unavailable" }
                }
            }
            runOnUiThread {
                if (isDestroyed) return@runOnUiThread
                qrSetupBusy = false
                if (generation == qrAccountGeneration) {
                    result.onSuccess {
                        qrSettings = it; qrLastRefreshSuccess = it.refreshedAt; qrSettingsError = ""
                    }.onFailure {
                        qrSettings = null
                        qrSettingsError = "Offline or unavailable: ${it.message ?: "Refresh failed"}"
                    }
                }
                val callbacks = qrSetupCallbacks.toList(); qrSetupCallbacks.clear()
                callbacks.forEach { it(result.isSuccess && generation == qrAccountGeneration) }
                if (isAdmin && adminTab == AdminTab.PAYMENTS) refreshAdminScreen()
                else if (screenState == ScreenState.PAYMENT_METHOD) {
                    stepContainer.removeAllViews(); stepContainer.addView(buildPaymentMethodScreen())
                }
            }
        }
    }

    private fun buildQrPaymentAdminSection(): View = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        addView(sectionHint("ONLINE PAYMENTS (QR Ph)"))
        addView(switchRow("Enable QR Ph payments on this device",
            "Allow live QR Ph payments when this licensed device is paired and the server enables them", qrLocalEnabled) { enabled ->
            qrLocalEnabled = enabled
            getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().putBoolean("qrph_device_enabled", enabled).apply()
            refreshQrPaymentSetup(force = true)
            refreshAdminScreen()
        })
        val settings = qrSettings
        addView(optionDescription(buildString {
            appendLine("Business: ${businessPairingState.businessName.ifBlank { "Not paired" }}")
            appendLine("Pairing: ${businessPairingState.status.replace('_', ' ')}")
            appendLine("Device QR Ph: ${if (qrLocalEnabled) "On" else "Off"}")
            appendLine("PayMongo keys: ${if (settings == null) "Unavailable" else if (settings.paymongoConfigured) "Saved" else "Not configured"}")
            appendLine("Server QR Ph: ${if (settings == null) "Unavailable" else if (settings.qrphEnabled) "Enabled" else "Disabled"}")
            appendLine("Mode: ${settings?.keyMode?.replaceFirstChar { it.uppercase() } ?: "Unavailable"}")
            appendLine("Webhook: ${if (settings == null) "Unavailable" else if (settings.webhookConfigured) "Configured" else "Not configured — Using payment status checks"}")
            if (qrLastRefreshSuccess > 0) appendLine("Last successful refresh: ${formatTransactionTime(qrLastRefreshSuccess)}")
            if (qrSetupBusy) appendLine("Refreshing payment setup…")
            if (qrSettingsError.isNotBlank()) appendLine(qrSettingsError)
            append("Saved settings do not verify PayMongo connectivity. A QR request checks the merchant configuration.")
        }))
        addView(optionDescription("In your PhotoTags business dashboard, save your PayMongo keys and enable QR Ph. Pair this device, then tap Refresh payment setup."))
        addView(optionDescription("For webhooks, use the business-specific URL shown on the website. Select payment.paid, payment.failed, and qrph.expired, then save the signing secret on the website. Android does not collect API keys or webhook secrets."))
        fun action(label: String, enabled: Boolean = true, click: () -> Unit) {
            addView(Button(this@MainActivity).apply {
                text = label; styleSecondaryButton(this, COLOR_ACCENT); isEnabled = enabled
                setOnClickListener { click() }
            }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        }
        action("Refresh payment setup", !qrSetupBusy) { refreshQrPaymentSetup(force = true) }
    }

    private fun qrJobSnapshot(): String = "Mode=$kioskMode;copies=$receiptboothPrintCopies;printer=$activePrinter;" +
        capturePrintSettings().toString() + if (kioskMode == KioskMode.NEWSPAPER) {
            ";newspaperTemplate=$newspaperTemplate;frames=$newspaperFrameCount;price=$newspaperPrintPriceCentavos"
        } else ""

    private fun startQrPayment(test: Boolean = false) {
        if (qrCreating || qrActiveId != null) return
        qrCurrentJob = null
        qrTesting = test
        val target = if (test) CoinPaymentTarget.START_PHOTOBOOTH else coinPaymentTarget ?: return
        val amount = if (test) 100 else coinPaymentRequiredCentavos
        val snapshot = qrJobSnapshot()
        val copies = if (target == CoinPaymentTarget.START_RECEIPTBOOTH) receiptboothPrintCopies else 1
        val device = licenseDeviceId()
        val mode = when (target) {
            CoinPaymentTarget.START_PHOTOBOOTH -> "photobooth"
            CoinPaymentTarget.START_ID_PHOTO -> "photo_id"
            CoinPaymentTarget.START_RECEIPTBOOTH -> "receiptbooth"
            CoinPaymentTarget.START_NEWSPAPER -> "newspaper"
        }
        refundPendingCoinPaymentToCredit()
        qrCreating = true
        qrMessage = "Checking online payment setup…"
        renderQrPaymentScreen()
        refreshQrPaymentSetup(force = true) { refreshed ->
            if (!qrCreating) return@refreshQrPaymentSetup
            if (!refreshed || !qrCanOffer(test)) {
                qrCreating = false
                qrMessage = qrSettingsError.ifBlank { "QR Ph is unavailable. Live merchant settings are required for customer payments." }
                renderQrPaymentScreen()
                return@refreshQrPaymentSetup
            }
            val settings = checkNotNull(qrSettings)
            executeQrWork {
                val created = runCatching { qrCore.begin(device, settings, amount, mode, target.name, snapshot, copies, test, System.currentTimeMillis()) }
                runOnUiThread {
                    if (isDestroyed || !qrCreating) {
                        created.getOrNull()?.let { job -> executeQrWork { qrCore.abandon(job.requestId) } }
                        return@runOnUiThread
                    }
                    qrCreating = false
                    created.onSuccess { job ->
                        qrActiveId = job.requestId; qrCurrentJob = job; qrMessage = "Creating QR…"; qrFailureCount = 0
                        pollQrPayment()
                    }.onFailure { qrMessage = it.message ?: "Could not save payment job" }
                    renderQrPaymentScreen()
                }
            }
        }
    }

    private fun renderQrPaymentScreen() {
        isAdmin = false
        screenState = ScreenState.QR_PAYMENT
        headerTitleText.text = if (qrTesting) "TEST QR Ph" else "QR Ph Payment"
        headerModeText.text = businessPairingState.businessName
        hideHeaderActionButtons()
        stepBarView.visibility = View.GONE
        stepContainer.removeAllViews()
        val job = qrCurrentJob
        stepContainer.addView(screenScroll(screenColumn().apply {
            gravity = Gravity.CENTER_HORIZONTAL
            addView(paymentTitleView(if (qrTesting) "TEST — no session or print" else "Pay with QR Ph"))
            addView(optionDescription(businessPairingState.businessName))
            addView(paymentAmountCard(formatPhpCentavos(job?.amount ?: if (qrTesting) 100 else coinPaymentRequiredCentavos)))
            qrImageBitmap?.takeUnless { it.isRecycled }?.let { bitmap ->
                addView(ImageView(this@MainActivity).apply {
                    setBackgroundColor(Color.WHITE); setPadding(dp(16), dp(16), dp(16), dp(16))
                    scaleType = ImageView.ScaleType.FIT_CENTER; adjustViewBounds = true; setImageBitmap(bitmap)
                    contentDescription = "QR Ph payment code"
                }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, if (isLandscapeUi()) dp(270) else dp(340)))
            }
            addView(optionDescription("Scan with GCash, Maya, or your bank app"))
            addView(optionDescription(qrMessage.ifBlank { "Waiting for payment" }))
            job?.expiresAt?.let { expiry ->
                val seconds = runCatching { ((Instant.parse(expiry).toEpochMilli() - System.currentTimeMillis()) / 1000).coerceAtLeast(0) }.getOrNull()
                if (seconds != null) addView(optionDescription(if (seconds > 0) "QR time remaining: ${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}" else "QR display time elapsed. Checking final payment status…"))
            }
            if (qrActiveId != null && !qrRequestBusy && job?.terminal != true && job?.phase != "review") {
                addView(Button(this@MainActivity).apply {
                    text = "Check payment / retry"; styleSecondaryButton(this, COLOR_ACCENT)
                    setOnClickListener { qrHandler.removeCallbacks(qrPollRunnable); pollQrPayment() }
                })
            }
            addView(Button(this@MainActivity).apply {
                text = "Leave payment screen"; styleSecondaryButton(this, COLOR_CAMERA)
                setOnClickListener { cancelQrPayment() }
            })
            addView(optionDescription("Leaving does not cancel or refund a payment. Late payments stay attached to this job for Admin review."))
        }))
        updateFooter()
    }

    private fun pollQrPayment() {
        val id = qrActiveId ?: return
        if (!qrForeground || qrRequestBusy || isDestroyed) return
        qrRequestBusy = true
        executeQrWork {
            val result = runCatching { qrCore.reconcile(id) }
            val current = runCatching { qrCore.store.get(id) }.getOrNull()
            val image = result.getOrNull()?.takeIf { it.remoteStatus == "pending" && it.qrImage.isNotBlank() }
                ?.let { runCatching { QrPaymentApi.loadQrImage(it.qrImage) }.getOrNull() }
            runOnUiThread {
                qrRequestBusy = false
                if (isDestroyed || qrActiveId != id) { image?.recycle(); return@runOnUiThread }
                qrCurrentJob = current
                // Detach the old ImageView before releasing its bitmap, including
                // when a paid result arrives while the activity is backgrounded.
                stepContainer.removeAllViews()
                qrImageBitmap?.recycle(); qrImageBitmap = image
                result.onSuccess { job ->
                    qrFailureCount = 0
                    qrMessage = when {
                        job.phase == "test_complete" -> "TEST payment received. No session or print will start."
                        job.phase == "review" -> "Payment needs Admin review. No session will start automatically."
                        job.remoteStatus in setOf("failed", "expired", "cancelled") -> "Payment ${job.remoteStatus}."
                        job.remoteStatus == "paid" -> "Payment received."
                        image == null -> "Waiting for payment. QR image unavailable; retry to display it."
                        else -> "Waiting for payment"
                    }
                }.onFailure {
                    qrFailureCount++
                    qrMessage = "Unable to confirm payment: ${it.message ?: "Connection unavailable"}. Keep this job and retry."
                    if (it is QrApiException && it.code in setOf(401, 403, 409)) {
                        qrSettings = null; qrSettingsError = it.message ?: "Refresh setup / pair again"
                    }
                }
                if (current?.phase == "ready" && qrForeground && licenseState.licensed) {
                    renderQrPaymentScreen()
                    claimQrPayment(current)
                } else if (qrForeground) {
                    renderQrPaymentScreen()
                    if (current?.terminal != true && current?.phase != "review") {
                        qrHandler.postDelayed(qrPollRunnable, if (qrFailureCount == 0) 5_000 else if (qrFailureCount == 1) 15_000 else 30_000)
                    }
                }
            }
        }
    }

    private fun claimQrPayment(job: QrJob) {
        val snapshot = qrJobSnapshot()
        qrRequestBusy = true
        executeQrWork {
            val claimed = runCatching { qrCore.claim(job.requestId, visible = true, snapshot = snapshot) }.getOrNull()
            runOnUiThread {
                qrRequestBusy = false
                if (claimed == null || isDestroyed || !qrForeground || qrActiveId != job.requestId ||
                    !licenseState.licensed || qrJobSnapshot() != job.snapshot) {
                    executeQrWork { qrCore.abandon(job.requestId) }
                    qrMessage = "Paid — review interrupted session in Admin Payments."
                    if (!isDestroyed && qrForeground && qrActiveId == job.requestId) renderQrPaymentScreen()
                    return@runOnUiThread
                }
                // The durable claim already exists. A crash from here requires review,
                // never another automatic camera start or print.
                val outcome = runCatching {
                    val target = CoinPaymentTarget.valueOf(job.target)
                    transactionDatabase.insert(TransactionRecord(transactionId = "qrph-${job.sessionId}",
                        timestampMillis = System.currentTimeMillis(), mode = transactionModeLabel(target),
                        paymentMethod = "qrph", status = TRANSACTION_STATUS_COMPLETED,
                        amountCentavos = job.amount, voucherCode = null, printsUsed = job.copies,
                        note = "paymentSessionId=${job.sessionId}; requestId=${job.requestId}; businessId=${job.businessId}"), requireSuccess = true)
                    qrFulfillmentId = job.requestId
                    qrActiveId = null; qrCurrentJob = null; qrImageBitmap?.recycle(); qrImageBitmap = null
                    coinPaymentTarget = null; coinPaymentRequiredCentavos = 0; coinPaymentPaidCentavos = 0
                    currentSessionCoinPaymentCentavos = 0
                    currentSessionVoucherPaid = false
                    voucherCountdownResume = null
                    screenState = ScreenState.KIOSK
                    when (target) {
                        CoinPaymentTarget.START_PHOTOBOOTH -> startPhotoboothCameraSequence()
                        CoinPaymentTarget.START_ID_PHOTO -> showStep(PHOTO_STEP)
                        CoinPaymentTarget.START_RECEIPTBOOTH -> startReceiptboothCameraSequence()
                        CoinPaymentTarget.START_NEWSPAPER -> startPhotoboothCameraSequence()
                    }
                    syncPendingTransactions()
                }
                executeQrWork {
                    if (outcome.isFailure) qrCore.abandon(job.requestId)
                    val jobs = qrCore.store.all(); runOnUiThread { qrReviewJobs = jobs }
                }
                outcome.onFailure { showStatusMessage("Paid — review interrupted session in Admin Payments", true) }
            }
        }
    }

    private fun cancelQrPayment() {
        AlertDialog.Builder(this).setTitle("Leave QR Ph payment?")
            .setMessage("This does not cancel or refund the provider payment. Any late payment will require Admin review and cannot pay for another customer. Coin credit remains available separately.")
            .setNegativeButton("Stay", null).setPositiveButton("Leave and keep for review") { _, _ ->
                val id = qrActiveId
                val test = qrTesting
                qrActiveId = null; qrCreating = false; qrCurrentJob = null
                qrHandler.removeCallbacks(qrPollRunnable)
                qrImageBitmap?.recycle(); qrImageBitmap = null
                if (id != null) executeQrWork {
                    qrCore.abandon(id)
                    val jobs = qrCore.store.all(); runOnUiThread { qrReviewJobs = jobs }
                }
                if (test) { screenState = ScreenState.KIOSK; adminTab = AdminTab.PAYMENTS; showAdminScreen(preserveSnapshot = true); selectAdminTab(AdminTab.PAYMENTS) }
                else cancelCoinPayment()
            }.show()
    }

    private fun reconcileQrReviewJobs() {
        if (qrActiveId != null || !licenseState.licensed || !qrToken.exists()) return
        val business = businessPairingState.businessId
        executeQrWork {
            val result = runCatching {
                qrCore.store.all().filter { !it.terminal && it.abandoned && it.businessId == business && it.phase != "review" }
                    .forEach { runCatching { qrCore.reconcile(it.requestId) } }
                qrCore.store.all()
            }
            runOnUiThread {
                if (isDestroyed) return@runOnUiThread
                result.onSuccess { qrReviewJobs = it }
                if (isAdmin && adminTab == AdminTab.PAYMENTS) refreshAdminScreen()
            }
        }
    }

    private fun finishQrFulfillment(success: Boolean) {
        val id = qrFulfillmentId ?: return
        qrFulfillmentId = null
        executeQrWork {
            runCatching { if (success) qrCore.finish(id) else qrCore.abandon(id) }
            val jobs = qrCore.store.all()
            runOnUiThread { qrReviewJobs = jobs }
        }
    }

    private fun pairBusinessDevice(input: String, acknowledgedPending: Boolean = false) {
        if (!acknowledgedPending && qrReviewJobs.any { !it.terminal }) {
            AlertDialog.Builder(this).setTitle("Payments need review")
                .setMessage("Pending and interrupted payments will be kept. Changing businesses can require reviewing old payments in the original merchant dashboard.")
                .setNegativeButton("Stay", null).setPositiveButton("Re-pair") { _, _ -> pairBusinessDevice(input, true) }.show()
            return
        }
        if (!licenseState.licensed) {
            showStatusMessage("Activate this device license before pairing a business account", true)
            return
        }
        val pairingCode = input.trim()
        if (pairingCode.length !in 4..12 || pairingCode.any { !it.isDigit() }) {
            showStatusMessage("Enter the pairing code from the business dashboard", true)
            return
        }
        if (businessPairingBusy) return
        businessPairingBusy = true
        businessPairingState = businessPairingState.copy(message = "Pairing device...")
        if (isAdmin) refreshAdminScreen()
        licenseExecutor.execute {
            val result = runCatching { requestBusinessPairing(pairingCode) }
            runOnUiThread {
                businessPairingBusy = false
                result.onSuccess { state ->
                    businessPairingState = state
                    qrAccountGeneration++
                    qrSettings = null
                    refreshQrPaymentSetup(force = true)
                    saveBusinessPaymentSettings()
                    showStatusMessage("Device paired to ${state.businessName.ifBlank { "business" }}", false)
                    syncPendingTransactions(force = true)
                }.onFailure { error ->
                    businessPairingState = businessPairingState.copy(message = error.message ?: "Device pairing failed.")
                    showStatusMessage(error.message ?: "Device pairing failed", true)
                }
                if (isAdmin) refreshAdminScreen()
            }
        }
    }

    private fun clearBusinessPairing(acknowledgedPending: Boolean = false) {
        if (!acknowledgedPending && qrReviewJobs.any { !it.terminal }) {
            AlertDialog.Builder(this).setTitle("Keep payments for review")
                .setMessage("Unpairing does not cancel or refund payments. Old payments may require review in the original business dashboard.")
                .setNegativeButton("Stay", null).setPositiveButton("Unpair") { _, _ -> clearBusinessPairing(true) }.show()
            return
        }
        qrAccountGeneration++
        qrSettings = null
        qrSettingsError = "Pair with a fresh code to enable online payments"
        executeQrWork { qrToken.clear() }
        businessPairingState = BusinessPairingState()
        saveBusinessPaymentSettings()
        refreshAdminScreen()
        showStatusMessage("Business pairing cleared", false)
    }

    private fun requestBusinessPairing(pairingCode: String): BusinessPairingState {
        val body = JSONObject()
            .put("deviceId", licenseDeviceId())
            .put("pairingCode", pairingCode)
            .put("appVersion", installedVersionName())
            .put("platform", "android")
        val connection = (URL(BUSINESS_PAIR_ENDPOINT).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = LICENSE_CONNECT_TIMEOUT_MS
            readTimeout = LICENSE_READ_TIMEOUT_MS
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Accept", "application/json")
            useCaches = false
        }
        try {
            val requestBytes = body.toString().toByteArray(Charsets.UTF_8)
            connection.outputStream.use { it.write(requestBytes) }
            val responseCode = connection.responseCode
            val responseBody = readHttpResponse(connection)
            val json = JSONObject(responseBody)
            val status = json.optString("status", "device_pair_failed")
            if (responseCode !in 200..299 || !json.optBoolean("ok", false)) {
                throw IllegalStateException(businessPairingStatusMessage(status))
            }
            val paymentToken = if (json.isNull("paymentToken")) "" else json.optString("paymentToken")
            if (paymentToken.isBlank()) {
                qrToken.clear()
                throw IllegalStateException("Pair again with a fresh code; this server did not return a payment token.")
            }
            qrToken.save(paymentToken, json.getString("businessId"), licenseDeviceId())
            return BusinessPairingState(
                status = status,
                businessId = json.optString("businessId"),
                businessName = json.optString("businessName"),
                paymentEnabled = json.optBoolean("paymentEnabled", false),
                qrphEnabled = json.optBoolean("qrphEnabled", false),
                pairedAt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date()),
                message = businessPairingStatusMessage(status),
            )
        } finally {
            connection.disconnect()
        }
    }

    private fun businessPairingSummaryText(): String {
        val parts = mutableListOf<String>()
        if (businessPairingBusy) {
            parts += "Pairing device..."
        } else if (businessPairingState.status == "paired") {
            parts += "Paired to ${businessPairingState.businessName.ifBlank { "business account" }}"
            parts += if (qrToken.exists()) "Secure payment token stored" else "Pair again with a fresh code for QR Ph payments"
            if (businessPairingState.pairedAt.isNotBlank()) parts += "Paired: ${businessPairingState.pairedAt}"
        } else {
            parts += "Not paired"
            parts += "Generate a code from https://www.phototags.app/business"
        }
        parts += "Device: ${licenseDeviceId()}"
        if (businessPairingState.message.isNotBlank()) parts += businessPairingState.message
        return parts.joinToString("\n")
    }

    private fun businessPairingStatusMessage(status: String): String = when (status) {
        "paired" -> "Paired"
        "invalid_pairing_request" -> "Invalid pairing request"
        "invalid_or_expired_code" -> "Invalid or expired pairing code"
        "device_pair_failed" -> "Device pairing failed"
        "rate_limited" -> "Too many attempts. Try again later"
        "server_not_configured" -> "Payment server is not configured"
        else -> status.replace('_', ' ').ifBlank { "Unknown pairing status" }
    }

    private fun receiptTextColorLabel(color: Int): String = when (color) {
        Color.BLACK -> "Black"
        Color.WHITE -> "White"
        COLOR_PRINT -> "Green"
        COLOR_CAMERA -> "Pink"
        COLOR_ACCENT -> "Blue"
        else -> "Color"
    }

    private fun effectiveReceiptboothPrintCopies(): Int =
        receiptboothPrintCopies.coerceIn(1, receiptboothMaxPrintCopies)

    private fun receiptboothSessionPriceCentavos(): Int =
        (receiptboothPricePerPrintCentavos.toLong() * effectiveReceiptboothPrintCopies())
            .coerceAtMost(MAX_PAYMENT_CENTAVOS.toLong())
            .toInt()

    private fun formatPhpCentavos(value: Int): String =
        "PHP ${value / 100}.${(value % 100).toString().padStart(2, '0')}"

    private fun updateCoinCreditBalanceUi() {
        if (!::coinCreditBalanceText.isInitialized) return
        val visible = licenseState.licensed && coinReaderPaymentEnabled && coinCreditBalanceCentavos > 0
        coinCreditBalanceText.visibility = if (visible) View.VISIBLE else View.GONE
        if (visible) {
            coinCreditBalanceText.text = "Credit ${formatPhpCentavos(coinCreditBalanceCentavos)}"
        }
    }

    private fun addCoinCredit(valueCentavos: Int, reason: String) {
        if (valueCentavos <= 0) return
        coinCreditBalanceCentavos = (coinCreditBalanceCentavos.toLong() + valueCentavos)
            .coerceAtMost(MAX_PAYMENT_CENTAVOS.toLong())
            .toInt()
        addCoinLog("$reason: credit balance ${formatPhpCentavos(coinCreditBalanceCentavos)}")
        saveBusinessPaymentSettings()
        updateCoinCreditBalanceUi()
    }

    private fun spendCoinCreditForPayment() {
        val remaining = (coinPaymentRequiredCentavos - coinPaymentPaidCentavos).coerceAtLeast(0)
        if (remaining <= 0 || coinCreditBalanceCentavos <= 0) return
        val spend = minOf(remaining, coinCreditBalanceCentavos)
        coinCreditBalanceCentavos -= spend
        coinPaymentPaidCentavos += spend
        addCoinLog("Credit applied: ${formatPhpCentavos(spend)}; balance ${formatPhpCentavos(coinCreditBalanceCentavos)}")
        saveBusinessPaymentSettings()
        updateCoinCreditBalanceUi()
    }

    private fun refundPendingCoinPaymentToCredit() {
        if (coinPaymentPaidCentavos <= 0) return
        addCoinCredit(coinPaymentPaidCentavos, "Payment canceled, credit kept")
        coinPaymentPaidCentavos = 0
    }

    private fun refreshLicenseFromServer(forceCheck: Boolean = false) {
        if (licenseBusy) return
        lastLicenseRefreshMs = System.currentTimeMillis()
        AppDebugLog.log(
            "LICENSE",
            "Refreshing license; stableDeviceId=${licenseDeviceId()}; endpoint=$LICENSE_CHECK_ENDPOINT; forceCheck=$forceCheck; cachedStatus=${licenseState.status}; cachedLicensed=${licenseState.licensed}",
        )
        licenseBusy = true
        licenseState = licenseState.copy(message = "Checking license...")
        if (isAdmin) refreshAdminScreen()
        licenseExecutor.execute {
            val result = runCatching {
                requestLicenseCheck()
            }
            runOnUiThread {
                licenseBusy = false
                result.onSuccess { state ->
                    licenseState = state
                    saveLicenseState(state)
                    refreshMainPageControlsForLicense()
                    if (state.licensed) stopPaidLicenseActivationPolling()
                    val label = when {
                        state.licensed -> "License active"
                        state.status == "trial" -> "Trial active"
                        state.status == "trial_expired" -> "Trial expired"
                        state.status == "blocked" -> "Device blocked"
                        else -> "License status updated"
                    }
                    updatePrinterStatus(label, if (state.status == "blocked") STATUS_ERROR else STATUS_READY)
                }.onFailure { error ->
                    licenseState = licenseState.copy(
                        message = error.message ?: "Could not check license.",
                    )
                    updatePrinterStatus("License check unavailable", STATUS_WAITING)
                }
                updateHeaderVisibility()
                if (isAdmin) refreshAdminScreen()
            }
        }
    }

    private fun refreshUnlicensedDeviceOnResume() {
        if (licenseBusy || licenseState.licensed || !hasAcceptedPolicies()) return
        val now = System.currentTimeMillis()
        if (now - lastLicenseRefreshMs < LICENSE_RESUME_REFRESH_INTERVAL_MS) return
        refreshLicenseFromServer(forceCheck = true)
    }

    private fun licenseTimeMillis(value: String?): Long? =
        value?.takeIf { it.isNotBlank() }?.let {
            runCatching { Instant.parse(it).toEpochMilli() }.getOrNull()
        }

    private fun isTrialExpired(trialEndsAt: String?, serverTime: String? = null): Boolean {
        val trialEndMs = licenseTimeMillis(trialEndsAt) ?: return false
        val referenceMs = licenseTimeMillis(serverTime) ?: System.currentTimeMillis()
        return trialEndMs <= referenceMs
    }

    private fun normalizeLicenseState(state: LicenseState): LicenseState {
        if (state.status == "trial" && isTrialExpired(state.trialEndsAt, state.serverTime)) {
            return state.copy(status = "trial_expired", licensed = false, message = "Trial expired")
        }
        return state
    }

    private fun hasActiveTrialAccess(): Boolean =
        licenseState.status == "trial" && !isTrialExpired(licenseState.trialEndsAt, licenseState.serverTime)

    private fun hasLicensedOrTrialAccess(): Boolean =
        licenseState.licensed || hasActiveTrialAccess()

    private fun ensureLicensedOrTrialAccess(action: String): Boolean {
        if (hasLicensedOrTrialAccess()) return true
        AppDebugLog.log(
            "LICENSE",
            "Paywall blocked action=$action; stableDeviceId=${licenseDeviceId()}; status=${licenseState.status}; licensed=${licenseState.licensed}",
        )
        if (!licenseBusy) refreshLicenseFromServer(forceCheck = true)
        showLicensePaywall()
        return false
    }

    private fun showLicensePaywall() {
        if (isFinishing || isDestroyed || licensePaywallDialog?.isShowing == true) return
        val statusText = licenseStatusMessage(licenseState.status)
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(22), dp(8), dp(22), 0)
            addView(TextView(this@MainActivity).apply {
                text = when (licenseState.status) {
                    "trial_expired" -> "Your free trial has ended."
                    "license_expired" -> "Your license has expired."
                    "blocked" -> "This device is blocked."
                    "license_revoked", "license_refunded" -> "This license is no longer active."
                    else -> "Activate PhotoTags to continue."
                }
                textSize = 18f
                setTextColor(COLOR_TEXT)
                typeface = Typeface.DEFAULT_BOLD
                includeFontPadding = false
            })
            addView(TextView(this@MainActivity).apply {
                text = buildString {
                    append("Device: ${licenseDeviceId()}")
                    append("\nStatus: $statusText")
                    licenseState.trialEndsAt?.let { append("\nTrial ends: $it") }
                    licenseState.expiresAt?.let { append("\nExpires: $it") }
                    append("\n\nChoose a plan on the PhotoTags website, then return here. The app will check payment automatically.")
                }
                textSize = 14f
                setTextColor(COLOR_MUTED)
                setPadding(0, dp(10), 0, 0)
            })
        }
        licensePaywallDialog = AlertDialog.Builder(this)
            .setTitle("PhotoTags License")
            .setView(content)
            .setPositiveButton("Activate License", null)
            .setNeutralButton("Check License", null)
            .setNegativeButton("Close", null)
            .create()
        licensePaywallDialog?.setOnShowListener { dialogInterface ->
            val dialog = dialogInterface as AlertDialog
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                dialog.dismiss()
                licensePaywallDialog = null
                openPaidLicenseActivation()
            }
            dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener {
                dialog.dismiss()
                licensePaywallDialog = null
                refreshLicenseFromServer(forceCheck = true)
            }
            dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setOnClickListener {
                dialog.dismiss()
                licensePaywallDialog = null
            }
        }
        licensePaywallDialog?.setOnDismissListener { licensePaywallDialog = null }
        licensePaywallDialog?.show()
    }

    private fun handleActivationDeepLink(incomingIntent: Intent?) {
        val data = incomingIntent?.data ?: return
        if (data.scheme != "phototags" || data.host != "license" || data.path != "/activated") return
        incomingIntent.data = null

        val appDeviceId = licenseDeviceId()
        val linkedDeviceId = data.getQueryParameter("device_id")?.let(::normalizeLicenseDeviceId).orEmpty()
        val paymentId = data.getQueryParameter("payment_id").orEmpty()
        AppDebugLog.log(
            "LICENSE",
            "Activation deep link received; appDevice=$appDeviceId; linkedDevice=${linkedDeviceId.ifBlank { "missing" }}; payment=${paymentId.ifBlank { "missing" }}",
        )
        if (linkedDeviceId.isNotBlank() && linkedDeviceId != appDeviceId) {
            val message = "Activation link device differs. Checking this device instead."
            AppDebugLog.log("LICENSE", "$message link=$linkedDeviceId app=$appDeviceId")
            showStatusMessage(message, true)
        } else {
            showStatusMessage("Checking payment...", false)
        }
        startPaidLicenseActivationPolling(message = "Checking payment...")
    }

    private fun openPaidLicenseActivation() {
        val stableDeviceId = licenseDeviceId()
        val activationUri = Uri.parse(LICENSE_ACTIVATION_URL).buildUpon()
            .appendQueryParameter("device_id", stableDeviceId)
            .build()
        AppDebugLog.log(
            "LICENSE",
            "Opening activation URL; stableDeviceId=$stableDeviceId; activationUrlDeviceId=$stableDeviceId; url=$activationUri",
        )
        val intent = Intent(Intent.ACTION_VIEW, activationUri)
        val opened = runCatching { startActivity(intent) }.isSuccess
        if (!opened) {
            showStatusMessage("Could not open activation page", true)
            return
        }
        licenseActivationOpenedBrowser = true
        startPaidLicenseActivationPolling()
    }

    private fun startPaidLicenseActivationPolling(message: String = "Waiting for payment confirmation...") {
        licenseActivationPolling = true
        licenseActivationPollDeadlineMs = System.currentTimeMillis() + LICENSE_ACTIVATION_POLL_TIMEOUT_MS
        AppDebugLog.log(
            "LICENSE",
            "Starting activation polling; stableDeviceId=${licenseDeviceId()}; intervalMs=$LICENSE_ACTIVATION_POLL_INTERVAL_MS; timeoutMs=$LICENSE_ACTIVATION_POLL_TIMEOUT_MS",
        )
        licenseState = licenseState.copy(status = "pending", message = message)
        if (message == "Checking payment...") {
            updatePrinterStatus("Checking payment...", STATUS_WAITING)
        } else {
            showStatusMessage("Complete payment in the browser, then return here", false)
        }
        if (isAdmin) refreshAdminScreen()
        pollPaidLicenseActivation()
    }

    private fun pollPaidLicenseActivation() {
        if (!licenseActivationPolling) return
        if (licenseBusy) {
            schedulePaidLicenseActivationPoll()
            return
        }
        lastLicenseRefreshMs = System.currentTimeMillis()
        if (System.currentTimeMillis() > licenseActivationPollDeadlineMs) {
            AppDebugLog.log("LICENSE", "Activation polling timed out; stableDeviceId=${licenseDeviceId()}")
            stopPaidLicenseActivationPolling()
            licenseState = licenseState.copy(status = "pending", message = "Payment is still being confirmed. Tap Check License again.")
            showStatusMessage("Payment is still being confirmed. Tap Check License again.", true)
            if (isAdmin) refreshAdminScreen()
            return
        }
        licenseBusy = true
        AppDebugLog.log("LICENSE", "Polling paid activation; stableDeviceId=${licenseDeviceId()}; endpoint=$LICENSE_CHECK_ENDPOINT")
        licenseState = licenseState.copy(message = "Checking payment activation...")
        if (isAdmin) refreshAdminScreen()
        licenseExecutor.execute {
            val result = runCatching { requestLicenseCheck() }
            runOnUiThread {
                licenseBusy = false
                result.onSuccess { state ->
                    licenseState = state
                    saveLicenseState(state)
                    refreshMainPageControlsForLicense()
                    if (state.licensed) {
                        stopPaidLicenseActivationPolling()
                        showStatusMessage("License activated", false)
                    } else {
                        schedulePaidLicenseActivationPoll()
                    }
                }.onFailure { error ->
                    licenseState = licenseState.copy(message = error.message ?: "Could not check license.")
                    schedulePaidLicenseActivationPoll()
                }
                if (isAdmin) refreshAdminScreen()
            }
        }
    }

    private fun schedulePaidLicenseActivationPoll() {
        licensePollHandler.removeCallbacks(licensePollRunnable)
        licensePollHandler.postDelayed(licensePollRunnable, LICENSE_ACTIVATION_POLL_INTERVAL_MS)
    }

    private fun stopPaidLicenseActivationPolling() {
        licenseActivationPolling = false
        licenseActivationOpenedBrowser = false
        licensePollHandler.removeCallbacks(licensePollRunnable)
    }

    private fun activateLicenseKey(input: String) {
        val normalizedKey = input.trim().uppercase(Locale.US)
        if (normalizedKey.isBlank()) {
            showStatusMessage("Enter a license key", true)
            return
        }
        if (licenseBusy) return
        AppDebugLog.log("LICENSE", "Manual license activation requested; stableDeviceId=${licenseDeviceId()}; endpoint=$LICENSE_ACTIVATE_ENDPOINT")
        licenseBusy = true
        licenseState = licenseState.copy(message = "Activating license...")
        if (isAdmin) refreshAdminScreen()
        licenseExecutor.execute {
            val result = runCatching { requestLicenseActivate(normalizedKey) }
            runOnUiThread {
                licenseBusy = false
                result.onSuccess { state ->
                    licenseState = state
                    saveLicenseState(state)
                    refreshMainPageControlsForLicense()
                    if (state.licensed) {
                        saveLicenseKey(normalizedKey)
                        showStatusMessage("License activated", false)
                    } else {
                        showStatusMessage(licenseStatusMessage(state.status), true)
                    }
                }.onFailure { error ->
                    licenseState = licenseState.copy(message = error.message ?: "License activation failed.")
                    showStatusMessage(error.message ?: "License activation failed", true)
                }
                if (isAdmin) refreshAdminScreen()
            }
        }
    }

    private fun requestDeviceRegister(): LicenseState =
        postLicensingRequest(
            endpoint = LICENSE_REGISTER_ENDPOINT,
            body = baseLicenseRequestBody(),
        )

    private fun requestLicenseActivate(inputLicenseKey: String): LicenseState =
        postLicensingRequest(
            endpoint = LICENSE_ACTIVATE_ENDPOINT,
            body = baseLicenseRequestBody().put("licenseKey", inputLicenseKey),
        )

    private fun requestLicenseCheck(): LicenseState {
        val body = baseLicenseRequestBody()
        AppDebugLog.log("LICENSE", "License check body=${licenseDebugBody(body)}")
        return postLicensingRequest(LICENSE_CHECK_ENDPOINT, body)
    }

    private fun postLicensingRequest(endpoint: String, body: JSONObject): LicenseState {
        AppDebugLog.log(
            "LICENSE",
            "POST license endpoint=$endpoint; stableDeviceId=${licenseDeviceId()}; body=${licenseDebugBody(body)}",
        )
        val connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = LICENSE_CONNECT_TIMEOUT_MS
            readTimeout = LICENSE_READ_TIMEOUT_MS
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Accept", "application/json")
            useCaches = false
        }
        try {
            val requestBytes = body.toString().toByteArray(Charsets.UTF_8)
            connection.outputStream.use { it.write(requestBytes) }
            val responseCode = connection.responseCode
            val responseBody = readHttpResponse(connection)
            val json = JSONObject(responseBody)
            val state = parseLicenseState(json)
            AppDebugLog.log(
                "LICENSE",
                "License response endpoint=$endpoint; http=$responseCode; ok=${json.optBoolean("ok", false)}; status=${state.status}; licensed=${state.licensed}; plan=${state.plan.orEmpty()}; expiresAt=${state.expiresAt.orEmpty()}; serverTime=${state.serverTime.orEmpty()}; body=${licenseDebugResponse(json)}",
            )
            if (responseCode !in 200..299 || !json.optBoolean("ok", false)) {
                throw IllegalStateException(licenseStatusMessage(state.status))
            }
            return state
        } finally {
            connection.disconnect()
        }
    }

    private fun baseLicenseRequestBody(): JSONObject =
        JSONObject()
            .put("deviceId", licenseDeviceId())
            .put("appVersion", installedVersionName())
            .put("platform", "android")

    private fun licenseDebugBody(body: JSONObject): String {
        val copy = JSONObject(body.toString())
        if (copy.has("licenseKey")) copy.put("licenseKey", "***")
        return copy.toString()
    }

    private fun licenseDebugResponse(json: JSONObject): String =
        JSONObject()
            .put("ok", json.optBoolean("ok", false))
            .put("status", json.optString("status"))
            .put("licensed", json.optBoolean("licensed", false))
            .put("plan", json.optNullableString("plan"))
            .put("expiresAt", json.optNullableString("expiresAt"))
            .put("serverTime", json.optNullableString("serverTime"))
            .put("message", json.optNullableString("message"))
            .toString()

    private fun parseLicenseState(json: JSONObject): LicenseState {
        val status = json.optString("status", if (json.optBoolean("licensed", false)) "licensed" else "unknown")
        return normalizeLicenseState(LicenseState(
            status = status,
            licensed = json.optBoolean("licensed", status == "licensed" || status == "activated"),
            licenseId = json.optNullableString("licenseId"),
            plan = json.optNullableString("plan"),
            expiresAt = json.optNullableString("expiresAt"),
            trialStartedAt = json.optNullableString("trialStartedAt"),
            trialEndsAt = json.optNullableString("trialEndsAt"),
            serverTime = json.optNullableString("serverTime"),
            message = json.optNullableString("message") ?: licenseStatusMessage(status),
        ))
    }

    private fun JSONObject.optNullableString(name: String): String? =
        if (isNull(name)) null else optString(name).takeIf { it.isNotBlank() }

    private fun licenseDeviceId(): String {
        val preferences = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        preferences.getString(PREF_LICENSE_DEVICE_ID, null)?.let { stored ->
            val normalized = normalizeLicenseDeviceId(stored)
            if (normalized.isNotBlank()) {
                if (normalized != stored) {
                    preferences.edit().putString(PREF_LICENSE_DEVICE_ID, normalized).apply()
                    AppDebugLog.log("LICENSE", "Migrated stored device ID; old=$stored; stableDeviceId=$normalized")
                } else {
                    AppDebugLog.log("LICENSE", "Using stored stable device ID; stableDeviceId=$normalized")
                }
                return normalized
            }
        }
        val androidId = Settings.Secure.getString(contentResolver, Settings.Secure.ANDROID_ID)
        val seed = if (!androidId.isNullOrBlank() && androidId != "9774d56d682e549c") {
            "$packageName:$androidId"
        } else {
            "$packageName:${UUID.randomUUID()}"
        }
        val deviceId = sha256(seed).take(32).takeLast(LICENSE_DEVICE_ID_LENGTH)
        preferences.edit().putString(PREF_LICENSE_DEVICE_ID, deviceId).apply()
        AppDebugLog.log("LICENSE", "Generated stable device ID; stableDeviceId=$deviceId")
        return deviceId
    }

    private fun normalizeLicenseDeviceId(value: String): String {
        val cleaned = value.trim().lowercase(Locale.US)
        if (cleaned.isBlank()) return ""
        return cleaned.takeLast(LICENSE_DEVICE_ID_LENGTH)
    }

    private fun sha256(value: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    private fun licenseStatusMessage(status: String): String = when (status) {
        "trial" -> "Trial active"
        "trial_expired" -> "Trial expired"
        "licensed", "activated" -> "Licensed"
        "blocked" -> "Device blocked"
        "license_not_found" -> "License key not found"
        "license_revoked" -> "License revoked"
        "license_refunded" -> "License refunded"
        "license_expired" -> "License expired"
        "device_limit_reached" -> "License already used on another device"
        "invalid_license_key" -> "Invalid license key"
        "invalid_device_id" -> "Invalid device"
        else -> status.replace('_', ' ').ifBlank { "Unknown license status" }
    }

    private fun refreshMainPageControlsForLicense() {
        if (!licenseState.licensed) {
            kioskHeaderRevealed = false
            adminButtonRevealed = false
        }
        updateHeaderVisibility()
        updateAdminButtonVisibility()
    }

    private fun checkForAppUpdate() {
        if (appUpdateDialogShown) return
        appUpdateExecutor.execute {
            val result = runCatching { requestAppUpdateInfo() }
            runOnUiThread {
                if (isFinishing || isDestroyed || appUpdateDialogShown) return@runOnUiThread
                result.getOrNull()
                    ?.takeIf { it.versionCode > installedVersionCode() && it.apkUrl.isNotBlank() }
                    ?.let(::showAppUpdateDialog)
            }
        }
    }

    private fun requestAppUpdateInfo(): AppUpdateInfo {
        val connection = (URL(APP_UPDATE_INFO_URL).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = APP_UPDATE_CONNECT_TIMEOUT_MS
            readTimeout = APP_UPDATE_READ_TIMEOUT_MS
            setRequestProperty("Accept", "application/json")
            useCaches = false
        }
        try {
            val responseCode = connection.responseCode
            val responseBody = readHttpResponse(connection)
            if (responseCode !in 200..299) {
                throw IllegalStateException("Update check failed ($responseCode).")
            }
            val json = JSONObject(responseBody)
            val versionCode = json.optLong("versionCode", json.optLong("latestVersionCode", 0L))
            val versionName = json.optString("versionName", json.optString("latestVersionName", "new version"))
            val apkUrl = AppUpdateDownloadUrl.resolve(json.optString("apkUrl", APP_UPDATE_APK_URL))
            val message = json.optString("message", "A newer PhotoTags version is available.")
            return AppUpdateInfo(versionCode, versionName, apkUrl, message)
        } finally {
            connection.disconnect()
        }
    }

    private fun installedVersionCode(): Long {
        val info = packageManager.getPackageInfo(packageName, 0)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            info.versionCode.toLong()
        }
    }

    private fun installedVersionName(): String =
        runCatching { packageManager.getPackageInfo(packageName, 0).versionName ?: "" }.getOrDefault("")

    private fun showAppUpdateDialog(updateInfo: AppUpdateInfo) {
        appUpdateDialogShown = true
        AlertDialog.Builder(this)
            .setTitle("PhotoTags update available")
            .setMessage(
                "${updateInfo.message}\n\n" +
                    "Installed: ${installedVersionName()}\n" +
                    "Available: ${updateInfo.versionName}",
            )
            .setPositiveButton("Download Update") { _, _ ->
                openAppUpdateDownload(updateInfo.apkUrl)
            }
            .setNegativeButton("Later", null)
            .show()
    }

    private fun openAppUpdateDownload(apkUrl: String) {
        runCatching {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(AppUpdateDownloadUrl.resolve(apkUrl))))
        }.onFailure {
            showStatusMessage("Could not open update download", true)
        }
    }

    private fun readHttpResponse(connection: HttpURLConnection): String {
        val stream = if (connection.responseCode in 200..299) {
            connection.inputStream
        } else {
            connection.errorStream ?: connection.inputStream
        }
        return stream.bufferedReader(Charsets.UTF_8).use { it.readText() }
    }

    private fun createQrCodeBitmap(value: String, sizePx: Int): Bitmap {
        val hints = mapOf(
            EncodeHintType.CHARACTER_SET to "UTF-8",
            EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
            EncodeHintType.MARGIN to 1,
        )
        val matrix = MultiFormatWriter().encode(value, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
        return Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888).apply {
            for (y in 0 until sizePx) {
                for (x in 0 until sizePx) {
                    setPixel(x, y, if (matrix[x, y]) Color.BLACK else Color.WHITE)
                }
            }
        }
    }

    private fun downloadQrEnabledForCurrentMode(): Boolean = kioskMode == KioskMode.NEWSPAPER || photoboothDownloadQrEnabled

    private fun buildPhotoDownloadPanel(): View? {
        if (!downloadQrEnabledForCurrentMode() || photoDownloadState.status == PhotoDownloadStatus.IDLE) return null
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            background = roundedDrawable(Color.WHITE, 8, COLOR_BORDER)
            setPadding(dp(14), dp(12), dp(14), dp(12))
            when (photoDownloadState.status) {
                PhotoDownloadStatus.UPLOADING -> {
                    addView(ProgressBar(this@MainActivity).apply {
                        isIndeterminate = true
                        indeterminateTintList = ColorStateList.valueOf(COLOR_ACCENT)
                    }, LinearLayout.LayoutParams(dp(52), dp(52)))
                    addView(photoDownloadText("Preparing download QR...", COLOR_TEXT, 17f, bold = true))
                    addView(photoDownloadText("Keep this screen open while the photo uploads.", COLOR_MUTED, 13f))
                }

                PhotoDownloadStatus.READY -> {
                    photoDownloadQrBitmap?.let { qrBitmap ->
                        addView(ImageView(this@MainActivity).apply {
                            setImageBitmap(qrBitmap)
                            contentDescription = "Photo download QR code"
                            background = roundedDrawable(Color.WHITE, 6, COLOR_BORDER)
                            setPadding(dp(8), dp(8), dp(8), dp(8))
                        }, LinearLayout.LayoutParams(dp(206), dp(206)))
                    }
                    addView(photoDownloadText("Scan to download", COLOR_TEXT, 17f, bold = true))
                    if (photoDownloadState.code.isNotBlank()) {
                        addView(photoDownloadText(photoDownloadState.code, COLOR_CAMERA, 20f, bold = true))
                    }
                    if (photoDownloadState.gifAvailable) {
                        addView(photoDownloadText("Photo and animated GIF available.", COLOR_ACCENT, 13f, bold = true))
                    }
                    addView(photoDownloadText("Link expires in about 30 minutes.", COLOR_MUTED, 13f))
                }

                PhotoDownloadStatus.FAILED -> {
                    addView(photoDownloadText("Download QR unavailable", STATUS_ERROR, 17f, bold = true))
                    addView(photoDownloadText(photoDownloadState.error.ifBlank { "Could not upload photo." }, COLOR_MUTED, 13f))
                }

                PhotoDownloadStatus.IDLE -> Unit
            }
        }
    }

    private fun photoDownloadText(textValue: String, color: Int, sizeSp: Float, bold: Boolean = false): TextView =
        TextView(this).apply {
            text = textValue
            textSize = sizeSp
            setTextColor(color)
            gravity = Gravity.CENTER
            includeFontPadding = false
            if (bold) typeface = Typeface.DEFAULT_BOLD
            setPadding(dp(8), dp(6), dp(8), 0)
        }

    private fun createSessionBitmaps(request: SessionPrintRequest): SessionBitmaps = when (request.kioskMode) {
        KioskMode.PHOTOBOOTH -> {
            val sources = mutableListOf<Bitmap>()
            try {
                request.boothImageUris.forEach { uri ->
                    sources += decodeBitmap(uri, COMPOSITION_SOURCE_MAX_SIZE, COMPOSITION_SOURCE_MAX_SIZE)
                        ?: throw IllegalArgumentException("A photobooth image could not be decoded.")
                }
                val customTemplate = buildCustomBoothTemplate(
                    PRINT_LAYOUT_DPI,
                    request.customBoothTemplateBackgroundUri,
                    request.customBoothTemplateBackgroundTemplate,
                    request.customBoothTemplateFrames,
                    request.customBoothTemplateBackgroundPlacement,
                    request.customBoothTemplateBackgroundInFront,
                    request.customBoothTemplateStickers,
                    request.boothTemplate,
                    request.printOrientation,
                )
                try {
                    val effectivePrintOrientation = PhotoLayoutComposer.effectivePhotoboothOrientation(
                        request.boothTemplate,
                        request.printOrientation,
                    )
                    val decoratedPage = PhotoLayoutComposer.composePhotobooth(
                        sources,
                        request.paperSize,
                        request.boothTemplate,
                        PRINT_LAYOUT_DPI,
                        customTemplate,
                        request.printOrientation,
                        prepareForPrinter = false,
                    )
                    drawPhotoboothDecorations(decoratedPage, request.photoboothSignatureStrokes, request.photoboothStickers)
                    val downloadBitmap = decoratedPage.copy(Bitmap.Config.ARGB_8888, false)
                    val printBitmap = prepareDecoratedPageForPrinter(decoratedPage, request.paperSize, PRINT_LAYOUT_DPI, effectivePrintOrientation)
                    SessionBitmaps(printBitmap, downloadBitmap)
                } finally {
                    customTemplate?.background?.recycle()
                }
            } finally {
                sources.forEach(Bitmap::recycle)
            }
        }

        KioskMode.ID_PHOTO -> {
            val uri = request.selectedImageUri ?: throw IllegalStateException("No ID portrait is selected.")
            val source = decodeBitmap(uri, COMPOSITION_SOURCE_MAX_SIZE, COMPOSITION_SOURCE_MAX_SIZE)
                ?: throw IllegalArgumentException("The selected portrait could not be decoded.")
            var prepared: Bitmap = source
            try {
                prepared = if (request.idBackground == IdBackgroundProcessor.Background.ORIGINAL) {
                    source
                } else {
                    IdBackgroundProcessor.replaceBackground(source, request.idBackground)
                }
                val displaySheet = PhotoLayoutComposer.composeIdSheet(
                    image = prepared,
                    paperSize = request.paperSize,
                    layout = request.idLayout,
                    dpi = PRINT_LAYOUT_DPI,
                    imagePlacement = request.idPhotoPlacement,
                    orientation = request.printOrientation,
                    prepareForPrinter = false,
                )
                val downloadBitmap = displaySheet.copy(Bitmap.Config.ARGB_8888, false)
                val printBitmap = prepareDecoratedPageForPrinter(displaySheet, request.paperSize, PRINT_LAYOUT_DPI, request.printOrientation)
                SessionBitmaps(printBitmap, downloadBitmap)
            } finally {
                if (prepared !== source) prepared.recycle()
                source.recycle()
            }
        }

        KioskMode.RECEIPTBOOTH -> {
            val sources = mutableListOf<Bitmap>()
            val requiredPhotoCount = if (request.receiptboothUseAdminTemplate) {
                request.receiptboothCustomFrames.size.coerceIn(1, MAX_RECEIPTBOOTH_CUSTOM_FRAMES)
            } else {
                request.receiptboothTemplate.photoCount
            }
            try {
                request.boothImageUris.take(requiredPhotoCount).forEach { uri ->
                    sources += decodeBitmap(uri, COMPOSITION_SOURCE_MAX_SIZE, COMPOSITION_SOURCE_MAX_SIZE)
                        ?: throw IllegalArgumentException("A receipt photo could not be decoded.")
                }
                if (sources.size < requiredPhotoCount) {
                    throw IllegalStateException("Receiptbooth needs $requiredPhotoCount photo(s).")
                }
                val receipt = if (request.receiptboothUseAdminTemplate) {
                    composeCustomReceiptboothBitmap(
                        photos = sources,
                        photoPlacements = request.receiptboothPhotoPlacements,
                        backgroundUri = request.receiptboothCustomBackgroundUri,
                        backgroundDesign = request.receiptboothCustomBackgroundDesign,
                        frames = request.receiptboothCustomFrames,
                        backgroundPlacement = request.receiptboothCustomBackgroundPlacement,
                        backgroundInFront = request.receiptboothCustomBackgroundInFront,
                        adminStickers = request.receiptboothCustomStickers,
                        templateTextOverrides = request.receiptboothTemplateTextOverrides,
                        brandingName = request.receiptboothBrandName,
                        filter = request.receiptboothFilter,
                        printBrightness = request.receiptPrintBrightness,
                        printDarkness = request.receiptPrintDarkness,
                        includeDecorations = true,
                        printWidthDots = request.activePrinter.thermalPrintWidthDots(),
                        strokes = request.photoboothSignatureStrokes,
                        stickers = request.photoboothStickers,
                    )
                } else {
                    composeReceiptboothBitmap(
                        photos = sources,
                        photoPlacements = request.receiptboothPhotoPlacements,
                        template = request.receiptboothTemplate,
                        design = request.receiptboothDesignTemplate,
                        brandingName = request.receiptboothBrandName,
                        filter = request.receiptboothFilter,
                        printBrightness = request.receiptPrintBrightness,
                        printDarkness = request.receiptPrintDarkness,
                        includeDecorations = true,
                        printWidthDots = request.activePrinter.thermalPrintWidthDots(),
                        strokes = request.photoboothSignatureStrokes,
                        stickers = request.photoboothStickers,
                    )
                }
                val downloadBitmap = receipt.copy(Bitmap.Config.ARGB_8888, false)
                SessionBitmaps(receipt, downloadBitmap)
            } finally {
                sources.forEach(Bitmap::recycle)
            }
        }

        KioskMode.NEWSPAPER -> {
            val sources = mutableListOf<Bitmap>()
            try {
                require(request.boothImageUris.size == request.newspaperFrameCount)
                request.boothImageUris.forEach { uri ->
                    sources += decodeBitmap(uri, 1400, 1400) ?: error("A newspaper photo could not be opened")
                }
                val page = NewspaperComposer.compose(resources, sources, request.newspaperFrameCount, request.receiptboothPhotoPlacements,
                    template = request.newspaperTemplate, zodiac = request.newspaperZodiac, brandingName = request.newspaperBrandName,
                    customLayout = request.newspaperCustomLayout)
                try {
                    drawPhotoboothDecorations(page, request.photoboothSignatureStrokes, request.photoboothStickers)
                    if (request.imageMode == CanonBjRaster3TestJob.ImageMode.BLACK_AND_WHITE) NewspaperMonochrome.applyTo(page)
                    val printPage = NewspaperComposer.fit(page, CanonBjRaster3TestJob.PaperSize.A4.rasterWidthDots(PRINT_LAYOUT_DPI),
                        CanonBjRaster3TestJob.PaperSize.A4.rasterHeightDots(PRINT_LAYOUT_DPI))
                    SessionBitmaps(printPage, page)
                } catch (error: Throwable) { page.recycle(); throw error }
            } finally { sources.forEach(Bitmap::recycle) }
        }

        KioskMode.LIVE_CAMERA -> {
            throw IllegalStateException("Live Camera photos are saved only and are not sent to print.")
        }
    }

    private fun showPrintingScreen() {
        stopSpecialScreenEffects()
        screenState = ScreenState.PRINTING
        isAdmin = false
        hideHeaderActionButtons()
        stepBarView.visibility = View.GONE
        updateStepProgress(lastStepForMode())
        if (kioskMode == KioskMode.PHOTOBOOTH) {
            setPhotoboothVisibleStepHeader(PHOTOBOOTH_PRINT_VISIBLE_STEP, "Printing")
        } else {
            headerTitleText.text = "PRINTING"
            headerModeText.text = "Making your photo"
            stepLabel.text = headerTitleText.text
            stepTitle.text = headerModeText.text
        }

        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(24), dp(24), dp(24), dp(24))
            addView(brandedPrintLoadingCard(), LinearLayout.LayoutParams(dp(210), dp(210)))
            addView(TextView(this@MainActivity).apply {
                text = "Preparing your print"
                textSize = 18f
                setTextColor(COLOR_TEXT)
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
            }, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply { topMargin = dp(20) })
            addView(TextView(this@MainActivity).apply {
                text = "Your print will continue safely in the background"
                textSize = 14f
                setTextColor(COLOR_MUTED)
                gravity = Gravity.CENTER
                setPadding(dp(24), dp(10), dp(24), 0)
            })
        }
        stepContainer.removeAllViews()
        stepContainer.addView(content, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT,
        ))
        updateFooter()
        // Keep the animation visible while preparing the raster. Its display
        // timer begins when the printer job is submitted, independently of QR.
    }

    private fun markSessionPrintSubmitted() {
        printJobSubmitted = true
        nextButton.text = "Printing"
        if (screenState != ScreenState.PRINTING) return
        AppDebugLog.log("PRINT", "Printer job submitted while printing animation is visible")
        printingDisplayTimer?.cancel()
        printingDisplayTimer = object : CountDownTimer(PRINTING_SCREEN_DURATION_MS, PRINTING_SCREEN_DURATION_MS) {
            override fun onTick(millisUntilFinished: Long) = Unit
            override fun onFinish() {
                printingDisplayTimer = null
                if (screenState == ScreenState.PRINTING) {
                    showThankYouScreen()
                }
            }
        }.start()
    }

    private fun showThankYouScreen() {
        stopSpecialScreenEffects()
        screenState = ScreenState.THANK_YOU
        isAdmin = false
        isBusy = false
        awaitingPhotoPrint = false
        printJobSubmitted = false
        hideHeaderActionButtons()
        stepBarView.visibility = View.GONE
        updateStepProgress(lastStepForMode())
        if (kioskMode == KioskMode.PHOTOBOOTH && photoboothDownloadQrEnabled) {
            setPhotoboothVisibleStepHeader(PHOTOBOOTH_QR_VISIBLE_STEP, "Download QR")
        } else {
            headerTitleText.text = "ALL DONE"
            headerModeText.text = if (sessionPrintFailed) "Your digital copy" else "Your print is underway"
            stepLabel.text = headerTitleText.text
            stepTitle.text = headerModeText.text
        }

        val countdownText = TextView(this).apply {
            text = "New session in 3 seconds"
            textSize = 14f
            setTextColor(COLOR_MUTED)
            gravity = Gravity.CENTER
            setPadding(0, dp(14), 0, 0)
        }
        val startButton = Button(this).apply {
            text = "Start New Session"
            styleActionButton(this, COLOR_ACCENT)
            setOnClickListener { startNewSession() }
        }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(22), dp(18), dp(22), dp(18))
            addView(TextView(this@MainActivity).apply {
                text = "THANK YOU!"
                textSize = 34f
                setTextColor(COLOR_CAMERA)
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
            })
            addView(TextView(this@MainActivity).apply {
                text = if (sessionPrintFailed) {
                    if (downloadQrEnabledForCurrentMode()) "Print unavailable. You can still get your digital copy below."
                    else "Print unavailable. Please contact booth staff."
                } else "The printer is finishing your photo in the background."
                textSize = 16f
                setTextColor(COLOR_TEXT)
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                setPadding(dp(12), dp(10), dp(12), dp(16))
            })
            buildPhotoDownloadPanel()?.let { panel ->
                addView(panel, LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                ).apply { bottomMargin = dp(14) })
            }
            addView(startButton, LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(56),
            ))
            addView(countdownText)
        }
        stepContainer.removeAllViews()
        stepContainer.addView(ScrollView(this).apply {
            isFillViewport = true
            addView(content, FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
            ))
        }, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT,
        ))
        updateFooter()

        val thankYouTimeout = if (photoDownloadState.status == PhotoDownloadStatus.IDLE) {
            THANK_YOU_TIMEOUT_MS
        } else {
            THANK_YOU_DOWNLOAD_TIMEOUT_MS
        }
        thankYouCountdown = object : CountDownTimer(thankYouTimeout, 200L) {
            override fun onTick(millisUntilFinished: Long) {
                val seconds = ((millisUntilFinished + 999L) / 1_000L).coerceAtLeast(1L)
                countdownText.text = "New session in $seconds second${if (seconds == 1L) "" else "s"}"
            }

            override fun onFinish() = startNewSession()
        }.start()
    }

    private fun handlePhotoPrintSuccess() {
        if (activeReprintBatchId != null) return
        if (awaitingPhotoPrint || printJobSubmitted || screenState == ScreenState.THANK_YOU) finishQrFulfillment(success = true)
        if (screenState == ScreenState.PRINTING && (awaitingPhotoPrint || printJobSubmitted)) {
            showThankYouScreen()
        }
    }

    private fun startNewSession() {
        restoreCustomerThemes()
        finishQrFulfillment(success = false)
        stopSpecialScreenEffects()
        awaitingPhotoPrint = false
        printJobSubmitted = false
        currentSessionCoinPaymentCentavos = 0
        currentSessionVoucherPaid = false
        voucherCountdownResume = null
        sessionRetakeRetriesUsed = 0
        isBusy = false
        progress.visibility = View.GONE
        clearSessionPhotos()
        screenState = ScreenState.KIOSK
        showStep(LANDING_STEP)
    }

    private fun showModeSelectionScreen() {
        if (isBusy || isAdmin) return
        stopSpecialScreenEffects()
        screenState = ScreenState.MODE_SELECTION
        currentStep = LANDING_STEP
        headerTitleText.text = "PhotoTags"
        headerModeText.text = "Choose your experience"
        stepBarView.visibility = View.GONE
        hideHeaderActionButtons()
        stepContainer.removeAllViews()
        val choices = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(24), dp(28), dp(24), dp(28))
            addView(TextView(this@MainActivity).apply {
                text = "Choose your experience"
                textSize = 28f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(Color.WHITE)
                gravity = Gravity.CENTER
            })
            addView(TextView(this@MainActivity).apply {
                text = "Pick a mode to get started"
                textSize = 16f
                setTextColor(COLOR_HEADER_TEXT)
                gravity = Gravity.CENTER
                setPadding(0, dp(8), 0, dp(22))
            })
            KioskModeMenu.options(visibleCustomerModes).forEach { mode ->
                val color = when (mode) {
                    KioskMode.PHOTOBOOTH -> COLOR_CAMERA
                    KioskMode.RECEIPTBOOTH -> COLOR_PRINT
                    else -> COLOR_ACCENT_LIGHT
                }
                addView(LinearLayout(this@MainActivity).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    minimumHeight = dp(104)
                    setPadding(dp(18), dp(18), dp(18), dp(18))
                    background = premiumButtonBackground(COLOR_HEADER_PANEL, color, COLOR_RIPPLE_LIGHT)
                    isClickable = true
                    isFocusable = true
                    contentDescription = "${mode.displayName}. ${mode.description}"
                    setOnClickListener { startCustomerMode(mode) }
                    addView(ImageView(this@MainActivity).apply {
                        setImageResource(when (mode) {
                            KioskMode.PHOTOBOOTH -> android.R.drawable.ic_menu_camera
                            KioskMode.RECEIPTBOOTH -> android.R.drawable.ic_menu_agenda
                            else -> android.R.drawable.ic_menu_myplaces
                        })
                        setColorFilter(color)
                        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                    }, LinearLayout.LayoutParams(dp(36), dp(36)).apply { marginEnd = dp(18) })
                    addView(LinearLayout(this@MainActivity).apply {
                        orientation = LinearLayout.VERTICAL
                        addView(TextView(this@MainActivity).apply {
                            text = mode.displayName
                            textSize = 21f
                            typeface = Typeface.DEFAULT_BOLD
                            setTextColor(Color.WHITE)
                        })
                        addView(TextView(this@MainActivity).apply {
                            text = mode.description
                            textSize = 14f
                            setTextColor(COLOR_HEADER_TEXT)
                            setPadding(0, dp(5), 0, 0)
                        })
                    }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                    addView(TextView(this@MainActivity).apply {
                        text = ">"
                        textSize = 30f
                        setTextColor(color)
                        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                    }, LinearLayout.LayoutParams(dp(24), LinearLayout.LayoutParams.WRAP_CONTENT))
                }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = dp(14)
                })
            }
            addView(Button(this@MainActivity).apply {
                text = "Back"
                styleSecondaryButton(this, COLOR_HEADER_TEXT)
                setOnClickListener { showStep(LANDING_STEP) }
            }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(54)))
        }
        stepContainer.addView(screenScroll(choices).apply { setBackgroundColor(COLOR_HEADER) }, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT,
        ))
        updateFooter()
    }

    private fun beginNewSession() {
        if (!ensureLicensedOrTrialAccess("start a session")) return
        if (kioskMode == KioskMode.LIVE_CAMERA) {
            beginSelectedModeSession()
            return
        }
        val modes = KioskModeMenu.options(visibleCustomerModes)
        if (modes.size == 1) startCustomerMode(modes.single())
        else showModeSelectionScreen()
    }

    private fun startCustomerMode(mode: KioskMode) {
        if (isBusy || isAdmin || mode !in KioskModeMenu.options(visibleCustomerModes)) return
        if (screenState != ScreenState.MODE_SELECTION &&
            !(screenState == ScreenState.KIOSK && currentStep == LANDING_STEP)) return
        switchConfiguredMode(mode)
        updatePrinterStatus("Printer: ${activePrinter.displayName}", STATUS_WAITING)
        beginSelectedModeSession()
    }

    private fun beginSelectedModeSession() {
        restoreCustomerThemes()
        if (!ensureLicensedOrTrialAccess("start a session")) return
        sessionRetakeRetriesUsed = 0
        clearSessionPhotos()
        when (kioskMode) {
            KioskMode.NEWSPAPER -> {
                newspaperTemplate = newspaperDefaultTemplate
                newspaperFrameCount = newspaperTemplate.defaultFrameCount
                showStep(PHOTO_STEP)
            }
            KioskMode.PHOTOBOOTH -> {
                if (shouldUsePaymentGate()) {
                    showPaymentGateScreen(CoinPaymentTarget.START_PHOTOBOOTH, currentCoinPaymentPriceCentavos())
                } else {
                    showStep(PHOTO_STEP)
                }
            }
            KioskMode.ID_PHOTO -> {
                if (shouldUsePaymentGate()) {
                    showPaymentGateScreen(CoinPaymentTarget.START_ID_PHOTO, currentCoinPaymentPriceCentavos())
                } else {
                    showStep(PHOTO_STEP)
                }
            }
            KioskMode.RECEIPTBOOTH -> {
                if (receiptboothLockAdminTemplate) startReceiptboothSession()
                else showStep(RECEIPT_TEMPLATE_STEP)
            }
            KioskMode.LIVE_CAMERA -> {
                showStep(PHOTO_STEP)
            }
        }
    }

    private fun shouldUseCoinPayment(): Boolean =
        kioskMode != KioskMode.LIVE_CAMERA &&
            licenseState.licensed &&
            coinReaderPaymentEnabled &&
            currentCoinPaymentPriceCentavos() > 0

    private fun shouldUsePaymentGate(): Boolean =
        kioskMode != KioskMode.LIVE_CAMERA &&
            licenseState.licensed &&
            (coinReaderPaymentEnabled || voucherPaymentEnabled || qrLocalEnabled) &&
            currentCoinPaymentPriceCentavos() > 0

    private fun currentCoinPaymentPriceCentavos(): Int {
        if (kioskMode == KioskMode.LIVE_CAMERA) return 0
        return when (kioskMode) {
        KioskMode.PHOTOBOOTH -> photoboothPrintPriceCentavos
        KioskMode.ID_PHOTO -> idPhotoPrintPriceCentavos
        KioskMode.RECEIPTBOOTH -> receiptboothSessionPriceCentavos()
        KioskMode.NEWSPAPER -> newspaperPrintPriceCentavos
        KioskMode.LIVE_CAMERA -> 0
        }.coerceIn(MIN_PAYMENT_CENTAVOS, MAX_PAYMENT_CENTAVOS)
    }

    private fun showPaymentGateScreen(
        target: CoinPaymentTarget,
        requiredCentavos: Int,
        resetPayment: Boolean = true,
    ) {
        when {
            requiredCentavos <= 0 -> completeCoinPayment(target)
            qrLocalEnabled && !coinReaderPaymentEnabled && !voucherPaymentEnabled -> {
                // Go straight to QR creation; startQrPayment performs the one
                // required settings refresh before requesting this job's QR.
                preparePaymentScreen(target, requiredCentavos, resetPayment)
                startQrPayment()
            }
            qrLocalEnabled -> {
                showPaymentMethodScreen(target, requiredCentavos, resetPayment)
                refreshQrPaymentSetup(force = true)
            }
            coinReaderPaymentEnabled && voucherPaymentEnabled ->
                showPaymentMethodScreen(target, requiredCentavos, resetPayment)
            coinReaderPaymentEnabled ->
                showCoinPaymentScreen(target, requiredCentavos, resetPayment)
            voucherPaymentEnabled ->
                showVoucherPaymentScreen(target, requiredCentavos, resetPayment)
            else -> completeCoinPayment(target)
        }
    }

    private fun preparePaymentScreen(
        target: CoinPaymentTarget,
        requiredCentavos: Int,
        resetPayment: Boolean,
    ) {
        stopSpecialScreenEffects()
        isAdmin = false
        isBusy = false
        hideHeaderActionButtons()
        stepBarView.visibility = View.GONE
        coinPaymentTarget = target
        coinPaymentRequiredCentavos = requiredCentavos
        if (resetPayment) {
            coinPaymentPaidCentavos = 0
            coinPaymentCompleting = false
            addCoinLog("Payment started: ${formatPhpCentavos(requiredCentavos)}")
        }
        headerTitleText.text = "Payment"
        headerModeText.text = kioskMode.displayName
    }

    private fun showPaymentMethodScreen(
        target: CoinPaymentTarget,
        requiredCentavos: Int,
        resetPayment: Boolean = true,
    ) {
        if (requiredCentavos <= 0) {
            completeCoinPayment(target)
            return
        }
        preparePaymentScreen(target, requiredCentavos, resetPayment)
        if (coinReaderPaymentEnabled) spendCoinCreditForPayment()
        if (coinPaymentPaidCentavos >= coinPaymentRequiredCentavos) {
            completeCoinPayment(target)
            return
        }
        screenState = ScreenState.PAYMENT_METHOD
        stepContainer.removeAllViews()
        stepContainer.addView(buildPaymentMethodScreen(), FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT,
        ))
        updateFooter()
    }

    private fun buildPaymentMethodScreen(): View =
        screenScroll(screenColumn().apply {
            gravity = Gravity.CENTER_HORIZONTAL
            addView(paymentTitleView("Payment"))
            addView(paymentSubtitleView(coinPaymentSubtitle()))
            val remaining = (coinPaymentRequiredCentavos - coinPaymentPaidCentavos).coerceAtLeast(0)
            addView(paymentAmountCard(
                formatPhpCentavos(remaining),
                if (coinPaymentPaidCentavos > 0) "Credit applied" else null,
                if (coinPaymentPaidCentavos > 0) formatPhpCentavos(coinPaymentPaidCentavos) else null,
            ), LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            ).apply {
                bottomMargin = dp(16)
            })
            if (coinReaderPaymentEnabled) addView(paymentMethodButton("Coin Slot", R.drawable.ic_payment_coin, COLOR_PRINT) {
                val target = coinPaymentTarget ?: return@paymentMethodButton
                showCoinPaymentScreen(target, coinPaymentRequiredCentavos, resetPayment = false)
            }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(10)
            })
            if (voucherPaymentEnabled) addView(paymentMethodButton("Voucher", R.drawable.ic_payment_voucher, COLOR_ACCENT) {
                val target = coinPaymentTarget ?: return@paymentMethodButton
                refundPendingCoinPaymentToCredit()
                showVoucherPaymentScreen(target, coinPaymentRequiredCentavos, resetPayment = false)
            }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(10)
            })
            if (qrCanOffer()) {
                addView(paymentMethodButton("Pay with QR Ph", R.drawable.ic_payment_connect, COLOR_CAMERA) {
                    startQrPayment()
                }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = dp(10)
                })
            } else if (qrLocalEnabled) {
                addView(optionDescription(if (qrSetupBusy) "Checking online payments…" else "QR Ph unavailable. ${qrSettingsError.ifBlank { "Live merchant setup is required." }}"))
                addView(Button(this@MainActivity).apply {
                    text = "Refresh QR Ph availability"; styleSecondaryButton(this, COLOR_ACCENT)
                    setOnClickListener { refreshQrPaymentSetup(force = true) }
                })
            }
            addView(paymentCancelButton(), LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(54)).apply {
                topMargin = dp(4)
            })
        })

    private fun paymentAmountCard(amount: String, secondLabel: String? = null, secondValue: String? = null): View =
        LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(22), dp(20), dp(22), dp(20))
            background = roundedDrawable(COLOR_SURFACE, 8, COLOR_BORDER)
            addView(TextView(this@MainActivity).apply {
                text = amount
                textSize = 38f
                setTextColor(COLOR_TEXT)
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                includeFontPadding = false
            })
            if (!secondLabel.isNullOrBlank() && !secondValue.isNullOrBlank()) {
                addView(TextView(this@MainActivity).apply {
                    text = "$secondLabel $secondValue"
                    textSize = 16f
                    setTextColor(COLOR_MUTED)
                    gravity = Gravity.CENTER
                    includeFontPadding = false
                    setPadding(0, dp(8), 0, 0)
                })
            }
        }

    private fun paymentStatusCard(vararg rows: Triple<String, String, Int>): View =
        LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(22), dp(18), dp(22), dp(18))
            background = roundedDrawable(COLOR_SURFACE, 8, COLOR_BORDER)
            rows.forEach { (label, value, color) ->
                addView(coinPaymentAmountRow(label, value, color))
            }
        }

    private fun paymentHintCard(iconRes: Int, title: String, value: String, color: Int): View =
        LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(18), dp(16), dp(18), dp(16))
            background = roundedDrawable(COLOR_SELECTED_SURFACE, 8, color)
            addView(ImageView(this@MainActivity).apply {
                setImageResource(iconRes)
                imageTintList = ColorStateList.valueOf(color)
            }, LinearLayout.LayoutParams(dp(34), dp(34)).apply {
                marginEnd = dp(14)
            })
            addView(LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.VERTICAL
                addView(TextView(this@MainActivity).apply {
                    text = title
                    textSize = 20f
                    setTextColor(COLOR_TEXT)
                    typeface = Typeface.DEFAULT_BOLD
                    includeFontPadding = false
                })
                addView(TextView(this@MainActivity).apply {
                    text = value
                    textSize = 15f
                    setTextColor(COLOR_MUTED)
                    includeFontPadding = false
                    setPadding(0, dp(5), 0, 0)
                })
            }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        }

    private fun paymentSwitchButton(label: String, iconRes: Int, color: Int, action: () -> Unit): Button =
        Button(this).apply {
            text = label
            styleSecondaryButton(this, color)
            textSize = 17f
            applyButtonIcon(this, iconRes, color)
            setOnClickListener { action() }
        }

    private fun applyButtonIcon(button: Button, iconRes: Int, tint: Int) {
        val icon = ContextCompat.getDrawable(this, iconRes)?.mutate()
        icon?.setTint(tint)
        button.compoundDrawableTintList = ColorStateList.valueOf(tint)
        button.setCompoundDrawablesWithIntrinsicBounds(icon, null, null, null)
        button.compoundDrawablePadding = dp(10)
        button.gravity = Gravity.CENTER
    }

    private fun showCoinPaymentScreen(
        target: CoinPaymentTarget,
        requiredCentavos: Int,
        resetPayment: Boolean = true,
    ) {
        if (requiredCentavos <= 0) {
            completeCoinPayment(target)
            return
        }
        preparePaymentScreen(target, requiredCentavos, resetPayment)
        spendCoinCreditForPayment()
        if (coinPaymentPaidCentavos >= coinPaymentRequiredCentavos) {
            completeCoinPayment(target)
            return
        }
        screenState = ScreenState.COIN_PAYMENT
        updateCoinBaseState()
        selectSingleCoinReaderIfAvailable()
        if (coinAutoConnectEnabled) runCoinAutoConnect(requestPermissionIfNeeded = true)
        stepContainer.removeAllViews()
        stepContainer.addView(buildCoinPaymentScreen(), FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT,
        ))
        updateFooter()
    }

    private fun buildCoinPaymentScreen(): View {
        val required = coinPaymentRequiredCentavos
        val paid = coinPaymentPaidCentavos.coerceAtMost(required)
        val remaining = (required - paid).coerceAtLeast(0)
        return screenScroll(screenColumn().apply {
            gravity = Gravity.CENTER_HORIZONTAL
            addView(paymentTitleView("Coin Slot"))
            addView(paymentSubtitleView(coinPaymentSubtitle()))
            addView(paymentStatusCard(
                Triple("Due", formatPhpCentavos(required), COLOR_TEXT),
                Triple("Paid", formatPhpCentavos(coinPaymentPaidCentavos), STATUS_READY),
                Triple("Left", formatPhpCentavos(remaining), if (remaining == 0) STATUS_READY else STATUS_WAITING),
                Triple("Balance", formatPhpCentavos(coinCreditBalanceCentavos), if (coinCreditBalanceCentavos > 0) COLOR_PRINT else COLOR_MUTED),
                Triple("Reader", coinConnectionState.label, coinConnectionColor()),
            ), LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(12)
            })
            if (coinReaderPaymentEnabled) {
                addView(paymentHintCard(
                    R.drawable.ic_payment_coin,
                    "Insert coins",
                    "PHP 1  5  10  20",
                    COLOR_PRINT,
                ), LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = dp(12)
                })
                addView(Button(this@MainActivity).apply {
                    text = if (!coinReader.hasConnectPermission() && requiredBluetoothPermissions().isNotEmpty()) {
                        "Enable Bluetooth"
                    } else {
                        "Connect"
                    }
                    styleActionButton(this, COLOR_PRINT)
                    textSize = 18f
                    applyButtonIcon(this, R.drawable.ic_payment_connect, Color.WHITE)
                    isEnabled = coinCanConnect() || (!coinReader.hasConnectPermission() && requiredBluetoothPermissions().isNotEmpty())
                    alpha = if (isEnabled) 1f else 0.45f
                    setOnClickListener {
                        if (!coinReader.hasConnectPermission() && requiredBluetoothPermissions().isNotEmpty()) {
                            explainAndRequestBluetoothPermission(connectAfterGrant = true)
                        } else {
                            connectCoinReader()
                        }
                    }
                }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(56)))
            }
            if (coinReaderPaymentEnabled && voucherPaymentEnabled) {
                addView(paymentSwitchButton("Voucher", R.drawable.ic_payment_voucher, COLOR_ACCENT) {
                    val target = coinPaymentTarget ?: return@paymentSwitchButton
                    refundPendingCoinPaymentToCredit()
                    showVoucherPaymentScreen(target, coinPaymentRequiredCentavos, resetPayment = false)
                }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(54)).apply {
                    topMargin = dp(2)
                })
            }
            addView(paymentCancelButton(), LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(54)).apply {
                topMargin = dp(12)
            })
        })
    }

    private fun showVoucherPaymentScreen(
        target: CoinPaymentTarget,
        requiredCentavos: Int,
        resetPayment: Boolean = true,
    ) {
        if (requiredCentavos <= 0) {
            completeCoinPayment(target)
            return
        }
        if (resetPayment || screenState != ScreenState.VOUCHER_PAYMENT) {
            voucherManualEntry = false
            voucherCodeDraft = ""
            voucherPermissionRequested = false
        }
        preparePaymentScreen(target, requiredCentavos, resetPayment)
        screenState = ScreenState.VOUCHER_PAYMENT
        voucherScannerView = null
        stepContainer.removeAllViews()
        stepContainer.addView(buildVoucherPaymentScreen(), FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT,
        ))
        updateFooter()
        if (!voucherManualEntry && !voucherPermissionRequested &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            voucherPermissionRequested = true
            voucherCameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    private fun switchVoucherEntry(manual: Boolean) {
        val target = coinPaymentTarget ?: return
        voucherManualEntry = manual
        if (!manual) {
            (getSystemService(Context.INPUT_METHOD_SERVICE) as android.view.inputmethod.InputMethodManager)
                .hideSoftInputFromWindow(window.decorView.windowToken, 0)
        }
        showVoucherPaymentScreen(target, coinPaymentRequiredCentavos, resetPayment = false)
    }

    private fun buildVoucherPaymentScreen(): View =
        screenScroll(screenColumn().apply {
            gravity = Gravity.CENTER_HORIZONTAL
            addView(paymentTitleView("Voucher").apply {
                if (!voucherManualEntry) { textSize = 26f; setPadding(dp(8), dp(12), dp(8), dp(8)) }
            })
            addView(paymentSubtitleView(coinPaymentSubtitle()).apply {
                if (!voucherManualEntry) { textSize = 16f; setPadding(dp(8), 0, dp(8), dp(8)) }
            })
            if (voucherPaymentAmountLabelVisible) {
                val prints = voucherPrintCostForTarget(coinPaymentTarget ?: CoinPaymentTarget.START_PHOTOBOOTH)
                val amountView = if (voucherManualEntry) paymentAmountCard(
                    formatPhpCentavos(coinPaymentRequiredCentavos), "Prints", prints.toString(),
                ) else paymentSubtitleView("${formatPhpCentavos(coinPaymentRequiredCentavos)} / $prints print${if (prints == 1) "" else "s"}").apply {
                    textSize = 20f
                    setTextColor(COLOR_TEXT)
                    typeface = Typeface.DEFAULT_BOLD
                    setPadding(dp(8), 0, dp(8), 0)
                }
                addView(amountView, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = dp(12)
                })
            }
            addView(LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                listOf(false to "Scan QR", true to "Type code").forEachIndexed { index, option ->
                    addView(Button(this@MainActivity).apply {
                        text = option.second
                        if (voucherManualEntry == option.first) styleActionButton(this, COLOR_ACCENT)
                        else styleSecondaryButton(this, COLOR_ACCENT)
                        isSelected = voucherManualEntry == option.first
                        setOnClickListener { switchVoucherEntry(option.first) }
                    }, LinearLayout.LayoutParams(0, dp(52), 1f).apply { if (index > 0) marginStart = dp(8) })
                }
            }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(12)
            })
            if (voucherManualEntry) {
                val input = EditText(this@MainActivity).apply {
                    hint = "Voucher code"
                    isSingleLine = true
                    inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
                    filters = arrayOf(InputFilter.LengthFilter(64))
                    textSize = 22f
                    gravity = Gravity.CENTER
                    letterSpacing = 0.08f
                    setTextColor(COLOR_TEXT)
                    setHintTextColor(COLOR_MUTED)
                    background = roundedDrawable(COLOR_PANEL, 8, COLOR_BORDER)
                    setPadding(dp(14), 0, dp(14), 0)
                    setText(voucherCodeDraft)
                    addTextChangedListener(object : TextWatcher {
                        override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
                        override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                            voucherCodeDraft = s?.toString().orEmpty()
                        }
                        override fun afterTextChanged(s: Editable?) = Unit
                    })
                }
                addView(LinearLayout(this@MainActivity).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(22), dp(20), dp(22), dp(20))
                    background = roundedDrawable(COLOR_SURFACE, 8, COLOR_ACCENT)
                    addView(input, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(62)))
                    addView(Button(this@MainActivity).apply {
                        text = "Apply"
                        styleActionButton(this, COLOR_ACCENT)
                        textSize = 18f
                        applyButtonIcon(this, R.drawable.ic_payment_voucher, Color.WHITE)
                        setOnClickListener {
                            applyVoucherCode(input.text?.toString().orEmpty()) { error -> input.error = error }
                        }
                    }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(58)).apply { topMargin = dp(12) })
                }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = dp(12)
                })
            } else {
                val scanner = VoucherScannerView(this@MainActivity, this@MainActivity,
                    requestPermission = { voucherCameraPermissionLauncher.launch(Manifest.permission.CAMERA) },
                    onVoucher = { code ->
                        if (screenState != ScreenState.VOUCHER_PAYMENT || voucherManualEntry) {
                            "No active voucher scan"
                        } else {
                            var error: String? = null
                            applyVoucherCode(code) { error = it }
                            error
                        }
                    },
                )
                voucherScannerView = scanner
                addView(scanner, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(if (isLandscapeUi()) 260 else 320)).apply {
                    bottomMargin = dp(8)
                })
                addView(optionDescription("Hold the voucher QR in front of the device camera. You can also choose Type code."))
            }
            if (coinReaderPaymentEnabled && voucherPaymentEnabled) {
                addView(paymentSwitchButton("Coin Slot", R.drawable.ic_payment_coin, COLOR_PRINT) {
                    val target = coinPaymentTarget ?: return@paymentSwitchButton
                    showCoinPaymentScreen(target, coinPaymentRequiredCentavos, resetPayment = false)
                }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(54)).apply {
                    bottomMargin = dp(12)
                })
            }
            addView(paymentCancelButton(), LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(54)))
        })

    private fun paymentTitleView(value: String): TextView =
        TextView(this).apply {
            text = value
            textSize = 34f
            setTextColor(COLOR_TEXT)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            includeFontPadding = false
            setPadding(dp(8), dp(30), dp(8), dp(8))
        }

    private fun paymentSubtitleView(value: String): TextView =
        TextView(this).apply {
            text = value
            textSize = 18f
            setTextColor(COLOR_MUTED)
            gravity = Gravity.CENTER
            includeFontPadding = false
            setPadding(dp(8), 0, dp(8), dp(20))
        }

    private fun paymentMethodButton(label: String, iconRes: Int, color: Int, action: () -> Unit): Button =
        Button(this).apply {
            text = label
            styleActionButton(this, color)
            textSize = 20f
            minHeight = dp(70)
            applyButtonIcon(this, iconRes, Color.WHITE)
            setOnClickListener { action() }
        }

    private fun paymentCancelButton(): Button =
        Button(this).apply {
            text = "Cancel"
            styleSecondaryButton(this, COLOR_TEXT)
            textSize = 17f
            applyButtonIcon(this, R.drawable.ic_payment_close, COLOR_TEXT)
            setOnClickListener { requestCancelCoinPayment() }
        }

    private fun coinPaymentAmountRow(label: String, value: String, valueColor: Int): View =
        LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(9), 0, dp(9))
            addView(TextView(this@MainActivity).apply {
                text = label
                textSize = 18f
                setTextColor(COLOR_MUTED)
                includeFontPadding = false
            }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
            addView(TextView(this@MainActivity).apply {
                text = value
                textSize = 24f
                setTextColor(valueColor)
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                gravity = Gravity.END
                includeFontPadding = false
            })
        }

    private fun applyVoucherCode(rawCode: String, onError: (String) -> Unit) {
        if (screenState != ScreenState.VOUCHER_PAYMENT || coinPaymentCompleting) return onError("No active voucher payment")
        val target = coinPaymentTarget ?: return onError("No active payment")
        val code = normalizeVoucherCode(rawCode)
        if (code.isBlank()) {
            onError("Enter voucher code")
            recordVoucherPaymentFailure(target, "", "Blank voucher code")
            return
        }
        val index = voucherCodes.indexOfFirst { it.code == code }
        if (index < 0) {
            onError("Invalid voucher")
            recordVoucherPaymentFailure(target, code, "Invalid voucher")
            return
        }
        val neededPrints = voucherPrintCostForTarget(target)
        val voucher = voucherCodes[index]
        val expired = isVoucherExpired(voucher)
        val redemption = voucher.redeem(voucherModeForTarget(target), neededPrints, expired)
        if (redemption is VoucherRedemption.Rejected) {
            onError(redemption.message)
            recordVoucherPaymentFailure(target, code, redemption.message)
            return
        }
        val updatedVoucher = (redemption as VoucherRedemption.Accepted).voucher
        val remaining = updatedVoucher.remainingPrints
        if (remaining > 0) {
            voucherCodes[index] = updatedVoucher
        } else {
            voucherCodes.removeAt(index)
        }
        saveBusinessPaymentSettings()
        coinPaymentPaidCentavos = coinPaymentRequiredCentavos
        addCoinLog("Voucher $code accepted; prints used=$neededPrints; remaining=$remaining")
        showStatusMessage("Voucher accepted", false)
        completeCoinPayment(
            target = target,
            paymentMethod = TRANSACTION_METHOD_VOUCHER,
            voucherCode = code,
            printsUsed = neededPrints,
            note = "Voucher accepted; voucherMode=${voucher.mode?.name}; remaining=$remaining",
        )
    }

    private fun voucherModeForTarget(target: CoinPaymentTarget): KioskMode = when (target) {
        CoinPaymentTarget.START_PHOTOBOOTH -> KioskMode.PHOTOBOOTH
        CoinPaymentTarget.START_ID_PHOTO -> KioskMode.ID_PHOTO
        CoinPaymentTarget.START_RECEIPTBOOTH -> KioskMode.RECEIPTBOOTH
        CoinPaymentTarget.START_NEWSPAPER -> KioskMode.NEWSPAPER
    }

    private fun voucherPrintCostForTarget(target: CoinPaymentTarget): Int =
        when (target) {
            CoinPaymentTarget.START_RECEIPTBOOTH -> receiptboothPrintCopies.coerceAtLeast(1)
            CoinPaymentTarget.START_PHOTOBOOTH,
            CoinPaymentTarget.START_ID_PHOTO,
            CoinPaymentTarget.START_NEWSPAPER -> 1
        }

    private fun normalizeVoucherCode(value: String): String =
        VoucherCodes.normalize(value)

    private fun isVoucherExpired(voucher: VoucherCode): Boolean {
        val expiresAt = parseVoucherExpirationMillis(voucher.expiresAt) ?: return false
        return System.currentTimeMillis() > expiresAt
    }

    private fun parseVoucherExpirationMillis(value: String): Long? {
        val trimmed = value.trim()
        if (trimmed.isBlank()) return null
        val formats = listOf("yyyy-MM-dd HH:mm", "yyyy-MM-dd")
        formats.forEach { pattern ->
            val parsed = runCatching {
                SimpleDateFormat(pattern, Locale.US).apply {
                    isLenient = false
                }.parse(trimmed)
            }.getOrNull()
            if (parsed != null) {
                return if (pattern == "yyyy-MM-dd") {
                    parsed.time + 24L * 60L * 60L * 1000L - 1L
                } else {
                    parsed.time
                }
            }
        }
        return null
    }

    private fun recordCompletedTransaction(
        target: CoinPaymentTarget,
        paymentMethod: String,
        voucherCode: String?,
        printsUsed: Int,
        note: String,
    ) {
        if (!licenseState.licensed) return
        if (coinPaymentRequiredCentavos <= 0 && coinPaymentPaidCentavos <= 0) return
        val effectivePrints = when {
            printsUsed > 0 -> printsUsed
            target == CoinPaymentTarget.START_RECEIPTBOOTH -> receiptboothPrintCopies.coerceAtLeast(1)
            else -> 1
        }
        transactionDatabase.insert(
            TransactionRecord(
                transactionId = UUID.randomUUID().toString(),
                timestampMillis = System.currentTimeMillis(),
                mode = transactionModeLabel(target),
                paymentMethod = paymentMethod,
                status = TRANSACTION_STATUS_COMPLETED,
                amountCentavos = coinPaymentPaidCentavos.coerceAtLeast(coinPaymentRequiredCentavos),
                voucherCode = voucherCode,
                printsUsed = effectivePrints,
                note = note,
            ),
        )
        syncPendingTransactions()
    }

    private fun recordVoucherPaymentFailure(target: CoinPaymentTarget, voucherCode: String, note: String) {
        if (!licenseState.licensed) return
        transactionDatabase.insert(
            TransactionRecord(
                transactionId = UUID.randomUUID().toString(),
                timestampMillis = System.currentTimeMillis(),
                mode = transactionModeLabel(target),
                paymentMethod = TRANSACTION_METHOD_VOUCHER,
                status = TRANSACTION_STATUS_FAILED,
                amountCentavos = coinPaymentRequiredCentavos.coerceAtLeast(0),
                voucherCode = voucherCode.ifBlank { null },
                printsUsed = voucherPrintCostForTarget(target),
                note = note,
            ),
        )
        syncPendingTransactions()
    }

    private fun syncPendingTransactions(force: Boolean = false) {
        if (isDestroyed || isFinishing) return
        if (!licenseState.licensed || businessPairingState.status != "paired") return
        if (businessPairingState.businessId.isBlank()) return
        if (transactionSyncBusy) return
        val now = System.currentTimeMillis()
        if (!force && now - transactionSyncLastAttemptMs < TRANSACTION_SYNC_MIN_INTERVAL_MS) return
        val syncBusinessId = businessPairingState.businessId
        val syncDeviceId = licenseDeviceId()
        val pending = transactionDatabase.pendingSync(TRANSACTION_SYNC_BATCH_LIMIT, syncBusinessId, syncDeviceId)
        if (pending.isEmpty()) {
            transactionSyncLastMessage = if (transactionDatabase.pendingSyncCount() == 0) "All local transactions are synced"
                else "Other records stay local to their original business pairing"
            if (isAdmin && adminTab == AdminTab.DASHBOARD) refreshAdminScreen()
            return
        }
        transactionSyncBusy = true
        transactionSyncLastAttemptMs = now
        transactionSyncLastMessage = "Syncing ${pending.size} transaction${if (pending.size == 1) "" else "s"}..."
        if (isAdmin && adminTab == AdminTab.DASHBOARD) refreshAdminScreen()
        licenseExecutor.execute {
            val result = runCatching { requestTransactionSync(pending, syncBusinessId, syncDeviceId) }
            runOnUiThread {
                transactionSyncBusy = false
                result.onSuccess { syncedIds ->
                    transactionSyncLastMessage = if (syncedIds.isEmpty()) {
                        "Portal did not accept any pending transactions"
                    } else {
                        "Synced ${syncedIds.size} transaction${if (syncedIds.size == 1) "" else "s"}"
                    }
                }.onFailure { error ->
                    val message = error.message ?: "Could not sync transactions"
                    transactionDatabase.markSyncFailed(pending.map { it.transactionId }, message)
                    transactionSyncLastMessage = message
                }
                transactionSyncHandler.removeCallbacks(transactionSyncRetry)
                if (!isDestroyed && businessPairingState.status == "paired" &&
                    transactionDatabase.pendingSync(1, businessPairingState.businessId, licenseDeviceId()).isNotEmpty()) {
                    val delay = if (result.getOrNull()?.isNotEmpty() == true) 0L else TRANSACTION_SYNC_MIN_INTERVAL_MS
                    transactionSyncHandler.postDelayed(transactionSyncRetry, delay)
                }
                if (isAdmin && adminTab == AdminTab.DASHBOARD) refreshAdminScreen()
            }
        }
    }

    private fun requestTransactionSync(records: List<TransactionRecord>, businessId: String, deviceId: String): Set<String> {
        require(records.all { it.mode != "Reprint" || (it.businessId == businessId && it.deviceId == deviceId) }) {
            "Reprint records belong to another business/device pairing"
        }
        val body = JSONObject()
            .put("deviceId", deviceId)
            .put("businessId", businessId)
            .put("appVersion", installedVersionName())
            .put("platform", "android")
            .put("transactions", JSONArray().apply {
                records.forEach { record ->
                    put(JSONObject().apply {
                        put("transactionId", record.transactionId)
                        put("occurredAt", Instant.ofEpochMilli(record.timestampMillis).toString())
                        put("mode", record.mode)
                        put("paymentMethod", record.paymentMethod)
                        put("status", record.status)
                        put("amountCentavos", record.amountCentavos)
                        put("voucherCode", record.voucherCode)
                        put("printsUsed", record.printsUsed)
                        put("note", record.note)
                        if (record.mode == "Reprint") {
                            put("copiesRequested", record.copiesRequested)
                            put("printStatus", record.printStatus)
                            put("originalTransactionId", JSONObject.NULL)
                            put("sourceMode", JSONObject.NULL)
                        }
                    })
                }
            })
        val connection = (URL(TRANSACTION_SYNC_ENDPOINT).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = LICENSE_CONNECT_TIMEOUT_MS
            readTimeout = LICENSE_READ_TIMEOUT_MS
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Accept", "application/json")
            useCaches = false
        }
        try {
            connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val responseCode = connection.responseCode
            val responseBody = readHttpResponse(connection)
            val json = JSONObject(responseBody)
            if (responseCode !in 200..299 || !json.optBoolean("ok", false)) {
                throw IllegalStateException(json.optString("message", "Transaction sync failed"))
            }
            val accepted = json.optJSONArray("accepted").toStringSet()
            val duplicates = json.optJSONArray("duplicates").toStringSet()
            val syncedIds = (accepted + duplicates).intersect(records.map { it.transactionId }.toSet())
            val failed = json.optJSONArray("failed")
            if (failed != null) {
                for (index in 0 until failed.length()) {
                    val item = failed.optJSONObject(index) ?: continue
                    val transactionId = item.optString("transactionId")
                    if (records.any { it.transactionId == transactionId }) {
                        transactionDatabase.markSyncFailed(
                            listOf(transactionId),
                            item.optString("reason", "Portal rejected transaction"),
                        )
                    }
                }
            }
            transactionDatabase.markSynced(syncedIds, System.currentTimeMillis())
            return syncedIds
        } finally {
            connection.disconnect()
        }
    }

    private fun JSONArray?.toStringSet(): Set<String> {
        if (this == null) return emptySet()
        return buildSet {
            for (index in 0 until length()) {
                optString(index).takeIf { it.isNotBlank() }?.let(::add)
            }
        }
    }

    private fun transactionSyncStatusText(): String =
        when {
            businessPairingState.status != "paired" -> "Pair this device to a business to upload portal transactions"
            transactionSyncBusy -> "Uploading local transactions to portal"
            transactionSyncLastMessage.isNotBlank() -> transactionSyncLastMessage
            else -> "Local data stays available offline and uploads when online"
        }

    private fun transactionModeLabel(target: CoinPaymentTarget): String =
        when (target) {
            CoinPaymentTarget.START_PHOTOBOOTH -> KioskMode.PHOTOBOOTH.displayName
            CoinPaymentTarget.START_ID_PHOTO -> KioskMode.ID_PHOTO.displayName
            CoinPaymentTarget.START_RECEIPTBOOTH -> KioskMode.RECEIPTBOOTH.displayName
            CoinPaymentTarget.START_NEWSPAPER -> KioskMode.NEWSPAPER.displayName
        }

    private fun startOfTodayMillis(): Long =
        Calendar.getInstance(java.util.TimeZone.getTimeZone("Asia/Manila")).apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

    private fun formatTransactionTime(timestampMillis: Long): String =
        SimpleDateFormat("MMM d, h:mm a", Locale.US).apply { timeZone = java.util.TimeZone.getTimeZone("Asia/Manila") }.format(Date(timestampMillis))

    private fun coinPaymentSubtitle(): String = when (coinPaymentTarget) {
        CoinPaymentTarget.START_PHOTOBOOTH -> "Photobooth session"
        CoinPaymentTarget.START_ID_PHOTO -> "ID Photo session"
        CoinPaymentTarget.START_RECEIPTBOOTH -> "Receiptbooth - ${receiptboothTemplate.displayName}"
        CoinPaymentTarget.START_NEWSPAPER -> "Newspaper Booth - ${newspaperTemplate.displayName}, $newspaperFrameCount shots, 1 A4 print"
        null -> kioskMode.displayName
    }

    private fun requestCancelCoinPayment() {
        cancelCoinPayment()
    }

    private fun shouldWarnBeforeLeavingPaidCoinSession(): Boolean {
        if (!currentSessionVoucherPaid && (!coinReaderPaymentEnabled || currentSessionCoinPaymentCentavos <= 0)) return false
        return when (kioskMode) {
            KioskMode.PHOTOBOOTH ->
                screenState == ScreenState.CAMERA ||
                    (screenState == ScreenState.KIOSK && (currentStep == REVIEW_STEP || currentStep == PHOTOBOOTH_SIGN_STEP))
            KioskMode.ID_PHOTO ->
                screenState == ScreenState.CAMERA ||
                    (screenState == ScreenState.KIOSK && currentStep == PHOTO_STEP)
            KioskMode.RECEIPTBOOTH ->
                screenState == ScreenState.CAMERA ||
                    (screenState == ScreenState.KIOSK && currentStep == RECEIPT_DECOR_STEP)
            KioskMode.NEWSPAPER ->
                screenState == ScreenState.CAMERA ||
                    (screenState == ScreenState.KIOSK && currentStep == REVIEW_STEP)
            KioskMode.LIVE_CAMERA -> false
        }
    }

    private fun handlePaidCoinSessionBackOrRun(action: () -> Unit) {
        if (shouldWarnBeforeLeavingPaidCoinSession()) {
            showPaidCoinSessionExitWarning(action)
        } else {
            action()
        }
    }

    private fun showPaidCoinSessionExitWarning(onContinue: () -> Unit) {
        if (currentSessionVoucherPaid) {
            if (voucherExitWarningVisible) return
            voucherExitWarningVisible = true
            if (screenState == ScreenState.CAMERA) {
                cameraCountdown?.cancel()
                cameraCountdown = null
            }
            showCoinLossWarningDialog(
                title = "Cancel voucher session?",
                message = "Cancelling will void the voucher credit used for this session. It cannot be refunded or used again.",
                onDismiss = { leaving ->
                    voucherExitWarningVisible = false
                    if (!leaving && screenState == ScreenState.CAMERA && !isFinishing && !isDestroyed) {
                        voucherCountdownResume?.invoke()
                    }
                },
            ) {
                currentSessionVoucherPaid = false
                currentSessionCoinPaymentCentavos = 0
                voucherCountdownResume = null
                onContinue()
            }
            return
        }
        showCoinLossWarningDialog(
            title = "Leave session?",
            message = "Inserted coins cannot be returned/refunded if you cancel or go back now.",
        ) {
            currentSessionCoinPaymentCentavos = 0
            currentSessionVoucherPaid = false
            voucherCountdownResume = null
            onContinue()
        }
    }

    private fun showCoinLossWarningDialog(
        title: String,
        message: String,
        onDismiss: ((Boolean) -> Unit)? = null,
        onLeave: () -> Unit,
    ) {
        val dialogContent = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(28), dp(28), dp(28), dp(24))
            background = roundedDrawable(Color.argb(232, 0, 0, 0), 8, Color.argb(140, 255, 255, 255))
            addView(TextView(this@MainActivity).apply {
                text = "!"
                textSize = 42f
                setTextColor(Color.WHITE)
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                includeFontPadding = false
                background = circleDrawable(STATUS_ERROR)
            }, LinearLayout.LayoutParams(dp(84), dp(84)).apply {
                bottomMargin = dp(20)
            })
            addView(TextView(this@MainActivity).apply {
                text = title
                textSize = 28f
                setTextColor(Color.WHITE)
                typeface = Typeface.DEFAULT_BOLD
                gravity = Gravity.CENTER
                includeFontPadding = false
            })
            addView(TextView(this@MainActivity).apply {
                text = message
                textSize = 18f
                setTextColor(COLOR_HEADER_TEXT)
                gravity = Gravity.CENTER
                includeFontPadding = false
                setPadding(dp(6), dp(16), dp(6), dp(22))
            })
            addView(LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.HORIZONTAL
                addView(Button(this@MainActivity).apply {
                    text = "Stay"
                    styleReceiptFooterActionButton(this)
                    textSize = 17f
                }, LinearLayout.LayoutParams(0, dp(54), 1f).apply {
                    marginEnd = dp(8)
                })
                addView(Button(this@MainActivity).apply {
                    text = "Leave Anyway"
                    styleReceiptFooterActionButton(this)
                    textSize = 17f
                }, LinearLayout.LayoutParams(0, dp(54), 1f).apply {
                    marginStart = dp(8)
                })
            })
        }
        val dialog = AlertDialog.Builder(this)
            .setView(dialogContent)
            .create()
        var leaving = false
        dialog.setOnDismissListener { onDismiss?.invoke(leaving) }
        dialog.setOnShowListener {
            dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)
            val buttons = findButtons(dialogContent)
            buttons.getOrNull(0)?.setOnClickListener { dialog.dismiss() }
            buttons.getOrNull(1)?.setOnClickListener {
                leaving = true
                dialog.dismiss()
                onLeave()
            }
        }
        dialog.show()
    }

    private fun findButtons(view: View): List<Button> {
        if (view is Button) return listOf(view)
        if (view !is LinearLayout) return emptyList()
        return (0 until view.childCount).flatMap { index -> findButtons(view.getChildAt(index)) }
    }

    private fun cancelCoinPayment() {
        addCoinLog("Coin payment canceled")
        refundPendingCoinPaymentToCredit()
        coinPaymentTarget = null
        coinPaymentRequiredCentavos = 0
        coinPaymentCompleting = false
        currentSessionCoinPaymentCentavos = 0
        currentSessionVoucherPaid = false
        voucherCountdownResume = null
        screenState = ScreenState.KIOSK
        if (kioskMode == KioskMode.RECEIPTBOOTH && currentStep == RECEIPT_TEMPLATE_STEP) {
            showStep(receiptboothReturnStep())
        } else if (kioskMode == KioskMode.NEWSPAPER) {
            showStep(PHOTO_STEP)
        } else {
            showStep(LANDING_STEP)
        }
    }

    private fun completeCoinPayment(
        target: CoinPaymentTarget,
        paymentMethod: String = TRANSACTION_METHOD_COIN,
        voucherCode: String? = null,
        printsUsed: Int = 0,
        note: String = "",
    ) {
        if (coinPaymentCompleting) return
        coinPaymentCompleting = true
        addCoinLog("Coin payment complete: ${formatPhpCentavos(coinPaymentPaidCentavos)}")
        recordCompletedTransaction(target, paymentMethod, voucherCode, printsUsed, note)
        currentSessionCoinPaymentCentavos = coinPaymentPaidCentavos
        currentSessionVoucherPaid = paymentMethod == TRANSACTION_METHOD_VOUCHER
        coinPaymentTarget = null
        coinPaymentRequiredCentavos = 0
        coinPaymentPaidCentavos = 0
        screenState = ScreenState.KIOSK
        when (target) {
            CoinPaymentTarget.START_PHOTOBOOTH -> startPhotoboothCameraSequence()
            CoinPaymentTarget.START_ID_PHOTO -> showStep(PHOTO_STEP)
            CoinPaymentTarget.START_RECEIPTBOOTH -> startReceiptboothCameraSequence()
            CoinPaymentTarget.START_NEWSPAPER -> startPhotoboothCameraSequence()
        }
        coinPaymentCompleting = false
    }

    private fun clearBoothDecorations() {
        photoboothSignatureStrokes.clear()
        photoboothSignatureRedoStrokes.clear()
        photoboothStickers.clear()
        photoboothPenColor = if (kioskMode == KioskMode.RECEIPTBOOTH || kioskMode == KioskMode.NEWSPAPER) Color.BLACK else Color.WHITE
        photoboothEraserEnabled = false
        photoboothDecorMode = PhotoboothDecorMode.STICKERS
        photoboothDecorScrollY = 0
        photoboothStickerCarouselX = 0
        receiptboothStickerCarouselX = 0
        receiptboothDesignSelectorScrollY = 0
        selectedPhotoboothStickerIndex = -1
    }

    private fun clearBoothPhotos() {
        receiptboothPhotoPlacements.clear()
        boothImageUris.clear()
        boothPreviewBitmaps.forEach(Bitmap::recycle)
        boothPreviewBitmaps.clear()
        layoutPreviewBitmap?.recycle()
        layoutPreviewBitmap = null
        clearBoothDecorations()
        photoboothTemplateCarouselX = 0
        photoboothPortraitCuteIconsExpanded = false
        photoboothPortraitTemplatesExpanded = false
        receiptboothTemplateScrollY = 0
        receiptboothPortraitTemplatesExpanded = false
    }

    private fun clearSessionPhotos() {
        newspaperSessionImageMode = null
        newspaperStickerGroup = null
        newspaperBirthDateDialog?.dismiss()
        newspaperZodiac = null
        resetPhotoDownloadState()
        selectedImageUri = null
        selectedImageName = ""
        idBackground = IdBackgroundProcessor.Background.ORIGINAL
        idPhotoPlacement = PhotoLayoutComposer.ImagePlacement.default()
        idBackgroundPreviewBitmap?.recycle()
        idBackgroundPreviewBitmap = null
        previewBitmap?.recycle()
        previewBitmap = null
        clearBoothPhotos()
        receiptboothPrintCopies = 1
    }

    private fun deleteExpiredCaptureFiles() {
        val cutoff = System.currentTimeMillis() - CAPTURE_FILE_RETENTION_MS
        File(cacheDir, "captures").listFiles()?.forEach { file ->
            if (file.lastModified() < cutoff) file.delete()
        }
    }

    private fun stopSpecialScreenEffects() {
        stopCameraSession()
        photoboothSequenceTimer?.cancel()
        photoboothSequenceTimer = null
        thankYouCountdown?.cancel()
        thankYouCountdown = null
        printingDisplayTimer?.cancel()
        printingDisplayTimer = null
        photoboothAutoPrintTimer?.cancel()
        photoboothAutoPrintTimer = null
    }

    private fun decodeBitmap(uri: Uri, maxWidth: Int, maxHeight: Int): Bitmap? {
        return if (Build.VERSION.SDK_INT >= 28) {
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(contentResolver, uri)) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val scale = minOf(1.0, maxWidth.toDouble() / info.size.width, maxHeight.toDouble() / info.size.height)
                if (scale < 1.0) decoder.setTargetSize(
                    (info.size.width * scale).roundToInt().coerceAtLeast(1),
                    (info.size.height * scale).roundToInt().coerceAtLeast(1),
                )
            }
        } else {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            openUri(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
            var sample = 1
            while (bounds.outWidth / (sample * 2) > maxWidth || bounds.outHeight / (sample * 2) > maxHeight) sample *= 2
            val options = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            openUri(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
        }
    }

    private fun ImageView.setAnimatedImageResource(resourceId: Int) {
        clearColorFilter()
        setBackgroundColor(Color.TRANSPARENT)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val drawable = ImageDecoder.decodeDrawable(ImageDecoder.createSource(resources, resourceId))
            setImageDrawable(drawable)
            (drawable as? AnimatedImageDrawable)?.start()
        } else {
            setImageResource(resourceId)
        }
    }

    private fun ImageView.setImageUriSafely(uriValue: String?, animate: Boolean = false): Boolean {
        val uri = uriValue?.let(Uri::parse) ?: return false
        return runCatching {
            clearColorFilter()
            setBackgroundColor(Color.TRANSPARENT)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val drawable = ImageDecoder.decodeDrawable(
                    ImageDecoder.createSource(contentResolver, uri),
                ) { decoder, _, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                }
                setImageDrawable(drawable)
                if (animate) (drawable as? AnimatedImageDrawable)?.start()
            } else {
                setImageURI(uri)
            }
        }.isSuccess
    }

    private fun openUri(uri: Uri) = contentResolver.openInputStream(uri)

    private fun displayName(uri: Uri): String = runCatching {
        contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    }.getOrNull() ?: uri.lastPathSegment ?: "Selected photo"

    private fun buildCustomBoothTemplate(
        dpi: Int,
        backgroundUri: String? = customTemplateBackgroundUri,
        backgroundTemplate: PhotoLayoutComposer.BoothTemplate? = customTemplateBackgroundTemplate,
        frames: List<PhotoLayoutComposer.PhotoFrame> = customTemplateFrames,
        backgroundPlacement: PhotoLayoutComposer.BackgroundPlacement = customTemplateBackgroundPlacement,
        backgroundInFront: Boolean = customTemplateBackgroundInFront,
        stickers: List<PhotoboothSticker> = customTemplateStickers,
        template: PhotoLayoutComposer.BoothTemplate = boothTemplate,
        orientation: PhotoLayoutComposer.PrintOrientation = printOrientation,
    ): PhotoLayoutComposer.CustomBoothTemplate? {
        PhotoLayoutComposer.imageTemplateFrames(template)?.let { imageTemplateFrames ->
            return PhotoLayoutComposer.CustomBoothTemplate(
                background = decodeBundledBoothTemplate(template, dpi),
                frames = imageTemplateFrames,
            )
        }
        if (template != PhotoLayoutComposer.BoothTemplate.CUSTOM) return null
        return PhotoLayoutComposer.CustomBoothTemplate(
            background = composeCustomTemplateBackground(dpi, backgroundUri, backgroundTemplate, backgroundPlacement, backgroundInFront, stickers, orientation),
            frames = frames,
            backgroundPlacement = PhotoLayoutComposer.BackgroundPlacement.default(),
            backgroundInFront = backgroundInFront,
        )
    }

    private fun composeCustomTemplateBackground(
        dpi: Int,
        uriValue: String? = customTemplateBackgroundUri,
        template: PhotoLayoutComposer.BoothTemplate? = customTemplateBackgroundTemplate,
        placement: PhotoLayoutComposer.BackgroundPlacement = customTemplateBackgroundPlacement,
        inFront: Boolean = customTemplateBackgroundInFront,
        stickers: List<PhotoboothSticker> = customTemplateStickers,
        orientation: PhotoLayoutComposer.PrintOrientation = printOrientation,
    ): Bitmap? {
        val source = decodeCustomTemplateBackground(dpi, uriValue, template, orientation)
        if (source == null && stickers.isEmpty()) return null
        val (width, height) = photoboothPageSize(dpi, orientation)
        val page = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(page)
        if (source == null) {
            canvas.drawColor(if (inFront) Color.TRANSPARENT else Color.rgb(248, 252, 255))
        } else {
            drawPlacedTemplateBackground(canvas, source, placement)
        }
        drawPhotoboothStickers(canvas, RectF(0f, 0f, width.toFloat(), height.toFloat()), stickers, selectedIndex = -1)
        source?.recycle()
        return page
    }

    private fun photoboothPageSize(
        dpi: Int,
        orientation: PhotoLayoutComposer.PrintOrientation,
    ): Pair<Int, Int> {
        val portraitWidth = paperSize.rasterWidthDots(dpi)
        val portraitHeight = paperSize.rasterHeightDots(dpi)
        return if (orientation == PhotoLayoutComposer.PrintOrientation.LANDSCAPE) {
            portraitHeight to portraitWidth
        } else {
            portraitWidth to portraitHeight
        }
    }

    private fun drawPlacedTemplateBackground(
        canvas: Canvas,
        image: Bitmap,
        placement: PhotoLayoutComposer.BackgroundPlacement,
    ) {
        val pageRect = RectF(0f, 0f, canvas.width.toFloat(), canvas.height.toFloat())
        val pageRatio = pageRect.width() / pageRect.height()
        val imageRatio = image.width.toFloat() / image.height
        val baseWidth: Float
        val baseHeight: Float
        if (imageRatio > pageRatio) {
            baseHeight = pageRect.height()
            baseWidth = baseHeight * imageRatio
        } else {
            baseWidth = pageRect.width()
            baseHeight = baseWidth / imageRatio
        }
        val scale = placement.scale.coerceIn(0.25f, 3f)
        val drawWidth = baseWidth * scale
        val drawHeight = baseHeight * scale
        val cx = pageRect.left + placement.centerX * pageRect.width()
        val cy = pageRect.top + placement.centerY * pageRect.height()
        canvas.drawBitmap(image, null, RectF(cx - drawWidth / 2f, cy - drawHeight / 2f, cx + drawWidth / 2f, cy + drawHeight / 2f), Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
    }

    private fun bundledBoothTemplateResourceId(template: PhotoLayoutComposer.BoothTemplate): Int? =
        when (template) {
            PhotoLayoutComposer.BoothTemplate.FLORAL_GARDEN_4R -> R.drawable.template_4r_floral_garden
            PhotoLayoutComposer.BoothTemplate.BIRTHDAY_PARTY_4R -> R.drawable.template_4r_birthday_party
            PhotoLayoutComposer.BoothTemplate.STARRY_NIGHT_4R -> R.drawable.template_4r_starry_night
            PhotoLayoutComposer.BoothTemplate.TROPICAL_SUMMER_4R -> R.drawable.template_4r_tropical_summer
            PhotoLayoutComposer.BoothTemplate.DISCO_PARTY_4R -> R.drawable.template_4r_disco_party
            PhotoLayoutComposer.BoothTemplate.SWEET_LOVE_4R -> R.drawable.template_4r_sweet_love
            PhotoLayoutComposer.BoothTemplate.RETRO_POP_4R -> R.drawable.template_4r_retro_pop
            PhotoLayoutComposer.BoothTemplate.SEA_GLASS_4R -> R.drawable.template_4r_sea_glass
            PhotoLayoutComposer.BoothTemplate.LUXE_BLACK_4R -> R.drawable.template_4r_luxe_black
            PhotoLayoutComposer.BoothTemplate.POP_BLOCKS_4R -> R.drawable.template_4r_pop_blocks
            PhotoLayoutComposer.BoothTemplate.ZEN_MOUNTAINS_4R -> R.drawable.template_4r_zen_mountains
            PhotoLayoutComposer.BoothTemplate.SCRAPBOOK_4R -> R.drawable.template_4r_scrapbook
            PhotoLayoutComposer.BoothTemplate.CHROME_BUBBLES_4R -> R.drawable.template_4r_chrome_bubbles
            PhotoLayoutComposer.BoothTemplate.MODERN_BOTANICAL_4R -> R.drawable.template_4r_modern_botanical
            PhotoLayoutComposer.BoothTemplate.CHRISTMAS_RUSTIC_4R -> R.drawable.template_4r_christmas_rustic
            PhotoLayoutComposer.BoothTemplate.MYSTIC_MOON_4R -> R.drawable.template_4r_mystic_moon
            PhotoLayoutComposer.BoothTemplate.RETRO_CHRISTMAS_FILM_4R -> R.drawable.template_4r_retro_christmas_film
            PhotoLayoutComposer.BoothTemplate.WINTER_VILLAGE_4R -> R.drawable.template_4r_winter_village
            PhotoLayoutComposer.BoothTemplate.CUTE_HALLOWEEN_4R -> R.drawable.template_4r_cute_halloween
            PhotoLayoutComposer.BoothTemplate.GOTHIC_MOON_4R -> R.drawable.template_4r_gothic_moon
            PhotoLayoutComposer.BoothTemplate.NEON_HALLOWEEN_4R -> R.drawable.template_4r_neon_halloween
            PhotoLayoutComposer.BoothTemplate.AUTUMN_PUMPKIN_4R -> R.drawable.template_4r_autumn_pumpkin
            PhotoLayoutComposer.BoothTemplate.CANDY_CHRISTMAS_4R -> R.drawable.template_4r_candy_christmas
            PhotoLayoutComposer.BoothTemplate.ELEGANT_HOLIDAY_4R -> R.drawable.template_4r_elegant_holiday
            else -> null
        }

    private fun templatePreviewBitmap(template: PhotoLayoutComposer.BoothTemplate): Bitmap {
        val cacheKey = "${template.name}:${paperSize.name}:${printOrientation.name}"
        if (template != PhotoLayoutComposer.BoothTemplate.CUSTOM) {
            templatePreviewCache[cacheKey]?.let { return it }
        }
        val previewDpi = 36
        val placeholderImages = List(PHOTOBOOTH_PHOTO_COUNT) { index ->
            Bitmap.createBitmap(120, 160, Bitmap.Config.ARGB_8888).apply {
                val canvas = Canvas(this)
                val paint = Paint(Paint.ANTI_ALIAS_FLAG)
                val colors = intArrayOf(0xFFDB4D6D.toInt(), 0xFF2F80ED.toInt(), 0xFFF2C94C.toInt(), 0xFF27AE60.toInt())
                canvas.drawColor(colors[index % colors.size])
                paint.color = Color.argb(72, 255, 255, 255)
                paint.strokeWidth = 10f
                canvas.drawLine(0f, height.toFloat(), width.toFloat(), 0f, paint)
            }
        }
        val customTemplate = buildCustomBoothTemplate(previewDpi, template = template)
        val preview = try {
            PhotoLayoutComposer.composePhotobooth(
                placeholderImages,
                paperSize,
                template,
                previewDpi,
                customTemplate,
                printOrientation,
                prepareForPrinter = false,
            )
        } finally {
            placeholderImages.forEach { it.recycle() }
            customTemplate?.background?.recycle()
        }
        if (template != PhotoLayoutComposer.BoothTemplate.CUSTOM) {
            templatePreviewCache[cacheKey] = preview
        }
        return preview
    }

    private fun decodeBundledBoothTemplate(template: PhotoLayoutComposer.BoothTemplate, dpi: Int): Bitmap? {
        val resourceId = bundledBoothTemplateResourceId(template) ?: return null
        val targetWidth = paperSize.rasterHeightDots(dpi)
        val targetHeight = paperSize.rasterWidthDots(dpi)
        return BitmapFactory.decodeResource(resources, resourceId)?.let { source ->
            if (source.width == targetWidth && source.height == targetHeight) {
                source
            } else {
                Bitmap.createScaledBitmap(source, targetWidth, targetHeight, true).also {
                    if (it !== source) source.recycle()
                }
            }
        }
    }

    private fun decodeCustomTemplateBackground(
        dpi: Int,
        uriValue: String? = customTemplateBackgroundUri,
        template: PhotoLayoutComposer.BoothTemplate? = customTemplateBackgroundTemplate,
        orientation: PhotoLayoutComposer.PrintOrientation = printOrientation,
    ): Bitmap? {
        val uri = uriValue?.let(Uri::parse)
        if (uri == null) {
            return template?.let { decodeBundledBoothTemplate(it, dpi) }
        }
        val (width, height) = photoboothPageSize(dpi, orientation)
        return runCatching {
            decodeBitmap(uri, width, height)
        }.getOrNull()
    }

    private fun updateSelectedCustomFrame(
        left: Float? = null,
        top: Float? = null,
        width: Float? = null,
        height: Float? = null,
    ) {
        boothTemplate = PhotoLayoutComposer.BoothTemplate.CUSTOM
        val index = selectedCustomTemplateFrame.coerceIn(0, customTemplateFrames.lastIndex)
        val current = customTemplateFrames[index]
        val nextWidth = (width ?: current.width).coerceIn(0.10f, 0.95f)
        val nextHeight = (height ?: current.height).coerceIn(0.10f, 0.95f)
        val nextLeft = (left ?: current.left).coerceIn(0f, 1f - nextWidth)
        val nextTop = (top ?: current.top).coerceIn(0f, 1f - nextHeight)
        customTemplateFrames = customTemplateFrames.toMutableList().also { frames ->
            frames[index] = PhotoLayoutComposer.PhotoFrame(nextLeft, nextTop, nextWidth, nextHeight)
        }
    }

    private fun updateCustomBackgroundPlacement(
        centerX: Float? = null,
        centerY: Float? = null,
        scale: Float? = null,
    ) {
        boothTemplate = PhotoLayoutComposer.BoothTemplate.CUSTOM
        customTemplateBackgroundPlacement = PhotoLayoutComposer.BackgroundPlacement(
            centerX = (centerX ?: customTemplateBackgroundPlacement.centerX).coerceIn(-0.5f, 1.5f),
            centerY = (centerY ?: customTemplateBackgroundPlacement.centerY).coerceIn(-0.5f, 1.5f),
            scale = (scale ?: customTemplateBackgroundPlacement.scale).coerceIn(0.25f, 3f),
        )
    }

    private fun createTemplateSampleBitmaps(): List<Bitmap> {
        val colors = intArrayOf(
            Color.rgb(240, 68, 120),
            Color.rgb(53, 104, 255),
            Color.rgb(16, 167, 121),
            Color.rgb(255, 184, 54),
        )
        return colors.mapIndexed { index, color ->
            Bitmap.createBitmap(420, 560, Bitmap.Config.ARGB_8888).apply {
                val canvas = Canvas(this)
                canvas.drawColor(color)
                canvas.drawCircle(210f, 205f, 92f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    this.color = Color.argb(92, 255, 255, 255)
                    style = Paint.Style.FILL
                })
                canvas.drawText(
                    "${index + 1}",
                    210f,
                    342f,
                    Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        this.color = Color.WHITE
                        textAlign = Paint.Align.CENTER
                        textSize = 130f
                        typeface = Typeface.DEFAULT_BOLD
                    },
                )
            }
        }
    }

    private fun encodeCustomTemplateFrames(frames: List<PhotoLayoutComposer.PhotoFrame>): String =
        frames.joinToString("|") { frame ->
            listOf(frame.left, frame.top, frame.width, frame.height, frame.rotationDegrees)
                .joinToString(",") { "%.4f".format(java.util.Locale.US, it) }
        }

    private fun encodeVisibleBoothTemplates(templates: Set<PhotoLayoutComposer.BoothTemplate>): String =
        PhotoLayoutComposer.BoothTemplate.entries
            .filter { it in templates }
            .joinToString(",") { it.name }

    private fun loadVisibleBoothTemplates(encoded: String?): Set<PhotoLayoutComposer.BoothTemplate> {
        val parsed = encoded
            ?.split(",")
            ?.mapNotNull { name -> PhotoLayoutComposer.BoothTemplate.entries.firstOrNull { it.name == name } }
            ?.toSet()
            ?.takeIf { it.isNotEmpty() }
        return parsed ?: PhotoLayoutComposer.BoothTemplate.entries.toSet()
    }

    private fun encodeVisiblePhotoboothStickerGroups(groups: Set<PhotoboothStickerGroup>): String =
        PhotoboothStickerGroup.entries
            .filter { it in groups }
            .joinToString(",") { it.name }

    private fun loadVisiblePhotoboothStickerGroups(encoded: String?): Set<PhotoboothStickerGroup> {
        val parsed = encoded
            ?.split(",")
            ?.mapNotNull { name -> PhotoboothStickerGroup.entries.firstOrNull { it.name == name } }
            ?.toSet()
            ?.takeIf { it.isNotEmpty() }
        return parsed ?: PhotoboothStickerGroup.entries.toSet()
    }

    private fun encodeBackgroundPlacement(placement: PhotoLayoutComposer.BackgroundPlacement): String =
        listOf(placement.centerX, placement.centerY, placement.scale).joinToString(",") {
            "%.4f".format(java.util.Locale.US, it)
        }

    private fun encodePhotoboothStickers(stickers: List<PhotoboothSticker>): String =
        JSONArray().apply {
            stickers.forEach { sticker ->
                put(JSONObject().apply {
                    put("text", sticker.text)
                    put("color", sticker.color)
                    sticker.drawableResId?.let { put("drawableResId", it) }
                    put("centerX", sticker.centerX)
                    put("centerY", sticker.centerY)
                    put("sizeFraction", sticker.sizeFraction)
                    put("rotationDegrees", sticker.rotationDegrees)
                })
            }
        }.toString()

    private fun loadPhotoboothStickers(encoded: String?): List<PhotoboothSticker> {
        if (encoded.isNullOrBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(encoded)
            List(array.length()) { index ->
                val item = array.getJSONObject(index)
                PhotoboothSticker(
                    text = item.optString("text", ""),
                    color = item.optInt("color", COLOR_ACCENT),
                    drawableResId = item.optInt("drawableResId").takeIf { item.has("drawableResId") && it != 0 },
                    centerX = item.optDouble("centerX", 0.5).toFloat().coerceIn(0f, 1f),
                    centerY = item.optDouble("centerY", 0.5).toFloat().coerceIn(0f, 1f),
                    sizeFraction = item.optDouble("sizeFraction", 0.16).toFloat().coerceIn(0.05f, MAX_CUTE_ICON_SIZE_FRACTION),
                    rotationDegrees = item.optDouble("rotationDegrees", 0.0).toFloat(),
                )
            }
        }.getOrElse { emptyList() }
    }

    private fun encodeReceiptTemplateTextOverrides(values: Map<String, String>): String =
        JSONObject().apply {
            values.forEach { (key, value) -> put(key, value) }
        }.toString()

    private fun loadReceiptTemplateTextOverrides(encoded: String?): Map<String, String> {
        if (encoded.isNullOrBlank()) return emptyMap()
        return runCatching {
            val json = JSONObject(encoded)
            buildMap {
                val keys = json.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    put(key, json.optString(key, ""))
                }
            }
        }.getOrElse { emptyMap() }
    }

    private fun loadBackgroundPlacement(encoded: String?): PhotoLayoutComposer.BackgroundPlacement {
        val parts = encoded?.split(",")?.mapNotNull { it.toFloatOrNull() }
        return if (parts?.size == 3) {
            PhotoLayoutComposer.BackgroundPlacement(
                centerX = parts[0].coerceIn(-0.5f, 1.5f),
                centerY = parts[1].coerceIn(-0.5f, 1.5f),
                scale = parts[2].coerceIn(0.25f, 3f),
            )
        } else {
            PhotoLayoutComposer.BackgroundPlacement.default()
        }
    }

    private fun loadCustomTemplateFrames(encoded: String?): List<PhotoLayoutComposer.PhotoFrame> {
        val parsed = encoded
            ?.split("|")
            ?.mapNotNull { value ->
                val parts = value.split(",").mapNotNull { it.toFloatOrNull() }
                if (parts.size in 4..5) {
                    PhotoLayoutComposer.PhotoFrame(parts[0], parts[1], parts[2], parts[3], parts.getOrElse(4) { 0f })
                } else {
                    null
                }
            }
            ?.takeIf { it.size == PHOTOBOOTH_PHOTO_COUNT }
            ?: return PhotoLayoutComposer.CustomBoothTemplate.defaultFrames()
        return parsed.map { frame ->
            val width = frame.width.coerceIn(0.10f, 0.95f)
            val height = frame.height.coerceIn(0.10f, 0.95f)
            PhotoLayoutComposer.PhotoFrame(
                frame.left.coerceIn(0f, 1f - width),
                frame.top.coerceIn(0f, 1f - height),
                width,
                height,
                normalizedFrameRotation(frame.rotationDegrees),
            )
        }
    }

    private fun loadReceiptboothCustomFrames(encoded: String?): List<PhotoLayoutComposer.PhotoFrame> {
        val parsed = encoded
            ?.split("|")
            ?.mapNotNull { value ->
                val parts = value.split(",").mapNotNull { it.toFloatOrNull() }
                if (parts.size in 4..5) {
                    PhotoLayoutComposer.PhotoFrame(parts[0], parts[1], parts[2], parts[3], parts.getOrElse(4) { 0f })
                } else {
                    null
                }
            }
            ?.takeIf { it.isNotEmpty() }
            ?.take(MAX_RECEIPTBOOTH_CUSTOM_FRAMES)
            ?: return defaultReceiptboothCustomFrames(1)
        return parsed.map { frame ->
            val width = frame.width.coerceIn(0.08f, 0.95f)
            val height = frame.height.coerceIn(0.08f, 0.95f)
            PhotoLayoutComposer.PhotoFrame(
                frame.left.coerceIn(0f, 1f - width),
                frame.top.coerceIn(0f, 1f - height),
                width,
                height,
                normalizedFrameRotation(frame.rotationDegrees),
            )
        }
    }

    private fun normalizedFrameRotation(value: Float): Float {
        val wrapped = ((value + 180f) % 360f + 360f) % 360f - 180f
        return if (wrapped == -180f) 180f else wrapped
    }

    private fun templatePageAspectRatio(): Float {
        val portraitWidth = paperSize.rasterWidthDots(PREVIEW_LAYOUT_DPI).toFloat()
        val portraitHeight = paperSize.rasterHeightDots(PREVIEW_LAYOUT_DPI).toFloat()
        return if (printOrientation == PhotoLayoutComposer.PrintOrientation.LANDSCAPE) {
            portraitHeight / portraitWidth
        } else {
            portraitWidth / portraitHeight
        }
    }

    private inner class PhotoboothSignatureView(
        context: Context,
        private var baseBitmap: Bitmap?,
        private val fitBitmapHeight: Boolean = false,
        monochromePreview: Boolean = false,
    ) : View(context) {
        private val monochromePreviewPaint = if (monochromePreview) Paint(Paint.ANTI_ALIAS_FLAG).apply {
            colorFilter = NewspaperMonochrome.previewFilter()
        } else null

        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            val bitmap = baseBitmap
            if (!fitBitmapHeight || bitmap == null || MeasureSpec.getMode(widthMeasureSpec) == MeasureSpec.UNSPECIFIED) {
                super.onMeasure(widthMeasureSpec, heightMeasureSpec)
                return
            }
            val measuredWidth = MeasureSpec.getSize(widthMeasureSpec)
            val contentWidth = (measuredWidth - paddingLeft - paddingRight).coerceAtLeast(0)
            val desiredHeight = NewspaperEditorSizing.heightForWidth(contentWidth, bitmap.width, bitmap.height) + paddingTop + paddingBottom
            setMeasuredDimension(resolveSize(measuredWidth, widthMeasureSpec), resolveSize(desiredHeight, heightMeasureSpec))
        }

        private var strokes: MutableList<PhotoboothSignatureStroke> = mutableListOf()
        private var stickers: MutableList<PhotoboothSticker> = mutableListOf()
        private var penColor = Color.WHITE
        private var eraserEnabled = false
        private var decorMode = PhotoboothDecorMode.SIGNATURE
        private var selectedStickerIndex = -1
        private var onStrokeAdded: (PhotoboothSignatureStroke) -> Unit = {}
        private var onStickersChanged: (List<PhotoboothSticker>, Int) -> Unit = { _, _ -> }
        var receiptPhotoFrames: List<RectF> = emptyList()
        var renderReceiptPhotos: ((List<ReceiptPhotoPlacement>) -> Bitmap)? = null
        var releaseReceiptPhotos: (() -> Unit)? = null
        private var activePhotoIndex = -1
        private var photoPinchDistance = 0f
        private var photoPreviewDirty = false
        private var lastPhotoRender = 0L

        override fun onDetachedFromWindow() {
            renderReceiptPhotos = null
            releaseReceiptPhotos?.invoke()
            releaseReceiptPhotos = null
            super.onDetachedFromWindow()
        }

        private fun photoFrameOnScreen(index: Int): RectF {
            val bitmap = requireNotNull(baseBitmap)
            val frame = receiptPhotoFrames[index]
            return RectF(imageRect.left + frame.left / bitmap.width * imageRect.width(),
                imageRect.top + frame.top / bitmap.height * imageRect.height(),
                imageRect.left + frame.right / bitmap.width * imageRect.width(),
                imageRect.top + frame.bottom / bitmap.height * imageRect.height())
        }

        private fun handlePhotoTouch(event: MotionEvent): Boolean {
            if (event.actionMasked == MotionEvent.ACTION_DOWN) {
                activePhotoIndex = receiptPhotoFrames.indices.reversed().firstOrNull {
                    photoFrameOnScreen(it).contains(event.x, event.y)
                } ?: -1
                if (activePhotoIndex < 0) return false
                lastTouchX = event.x
                lastTouchY = event.y
                photoPinchDistance = 0f
                parent.requestDisallowInterceptTouchEvent(true)
            }
            val index = activePhotoIndex
            if (index < 0) return false
            when (event.actionMasked) {
                MotionEvent.ACTION_POINTER_DOWN -> photoPinchDistance = pointerDistance(event)
                MotionEvent.ACTION_MOVE -> {
                    val frame = photoFrameOnScreen(index)
                    val current = receiptboothPhotoPlacements.getOrElse(index) { ReceiptPhotoPlacement() }
                    val next = if (event.pointerCount >= 2) {
                        val distance = pointerDistance(event)
                        val zoom = if (photoPinchDistance > 0f) current.zoom * distance / photoPinchDistance else current.zoom
                        photoPinchDistance = distance
                        current.copy(zoom = zoom)
                    } else {
                        current.copy(offsetX = current.offsetX + (event.x - lastTouchX) / frame.width(),
                            offsetY = current.offsetY + (event.y - lastTouchY) / frame.height())
                    }
                    val photo = boothPreviewBitmaps[index]
                    while (receiptboothPhotoPlacements.size <= index) receiptboothPhotoPlacements += ReceiptPhotoPlacement()
                    val originalFrame = receiptPhotoFrames[index]
                    receiptboothPhotoPlacements[index] = ReceiptPhotoGeometry.constrain(photo.width, photo.height,
                        originalFrame.width(), originalFrame.height(), next)
                    lastTouchX = event.x
                    lastTouchY = event.y
                    photoPreviewDirty = true
                }
                MotionEvent.ACTION_POINTER_UP -> {
                    photoPinchDistance = 0f
                    val remaining = if (event.actionIndex == 0) 1 else 0
                    lastTouchX = event.getX(remaining)
                    lastTouchY = event.getY(remaining)
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    activePhotoIndex = -1
                    photoPinchDistance = 0f
                    parent.requestDisallowInterceptTouchEvent(false)
                }
            }
            invalidate()
            return true
        }

        private var activePoints = mutableListOf<Pair<Float, Float>>()
        private var activeStickerIndex = -1
        private var lastTouchX = 0f
        private var lastTouchY = 0f
        private var pinchStartDistance = 0f
        private var pinchStartAngle = 0f
        private var pinchStartSize = 0f
        private var pinchStartRotation = 0f
        private val imageRect = RectF()
        private val imagePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }

        fun setEditorState(
            strokes: List<PhotoboothSignatureStroke>,
            stickers: List<PhotoboothSticker>,
            penColor: Int,
            eraserEnabled: Boolean,
            decorMode: PhotoboothDecorMode,
            selectedStickerIndex: Int,
            onStrokeAdded: (PhotoboothSignatureStroke) -> Unit,
            onStickersChanged: (List<PhotoboothSticker>, Int) -> Unit,
        ) {
            this.strokes = strokes.toMutableList()
            this.stickers = stickers.toMutableList()
            this.penColor = penColor
            this.eraserEnabled = eraserEnabled
            this.decorMode = decorMode
            this.selectedStickerIndex = selectedStickerIndex
            this.onStrokeAdded = onStrokeAdded
            this.onStickersChanged = onStickersChanged
            contentDescription = "Photobooth signing canvas"
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            fillPaint.color = if (isLandscapeUi()) COLOR_HEADER_PANEL else COLOR_PREVIEW
            updateImageRect()
            if (isLandscapeUi() || imageRect.isEmpty) {
                canvas.drawRoundRect(0f, 0f, width.toFloat(), height.toFloat(), dp(8).toFloat(), dp(8).toFloat(), fillPaint)
            } else {
                canvas.drawRoundRect(imageRect, dp(8).toFloat(), dp(8).toFloat(), fillPaint)
            }
            if (photoPreviewDirty) {
                val now = android.os.SystemClock.uptimeMillis()
                if (activePhotoIndex < 0 || now - lastPhotoRender >= 70L) {
                    renderReceiptPhotos?.let { render ->
                        baseBitmap = render(receiptboothPhotoPlacements.toList())
                        layoutPreviewBitmap = baseBitmap
                    }
                    photoPreviewDirty = false
                    lastPhotoRender = now
                } else postInvalidateDelayed(70L)
            }
            val bitmap = baseBitmap
            if (bitmap == null || imageRect.isEmpty) return
            val monochromeLayer = monochromePreviewPaint?.let { canvas.saveLayer(imageRect, it) }
            canvas.drawBitmap(bitmap, null, imageRect, imagePaint)
            val saved = canvas.save()
            canvas.clipRect(imageRect)
            drawPhotoboothStickers(canvas, imageRect, stickers, if (decorMode == PhotoboothDecorMode.STICKERS) selectedStickerIndex else -1)
            val signatureLayer = canvas.saveLayer(imageRect, null)
            strokes.forEach { drawSignatureStroke(canvas, it) }
            if (activePoints.size > 1) {
                drawSignatureStroke(canvas, PhotoboothSignatureStroke(
                    color = if (eraserEnabled) Color.TRANSPARENT else penColor,
                    widthFraction = if (eraserEnabled) SIGNATURE_ERASER_WIDTH_FRACTION else SIGNATURE_STROKE_WIDTH_FRACTION,
                    points = activePoints,
                    isEraser = eraserEnabled,
                ))
            }
            canvas.restoreToCount(signatureLayer)
            canvas.restoreToCount(saved)
            if (monochromeLayer != null) canvas.restoreToCount(monochromeLayer)
        }

        override fun onTouchEvent(event: MotionEvent): Boolean {
            updateImageRect()
            if (imageRect.isEmpty) return true
            // Existing stickers win hit testing. Otherwise photos can be moved immediately.
            // Signature mode keeps one-finger drawing available across the receipt.
            if (renderReceiptPhotos != null && (activePhotoIndex >= 0 ||
                    (decorMode == PhotoboothDecorMode.STICKERS && event.actionMasked == MotionEvent.ACTION_DOWN &&
                        hitTestSticker(event.x, event.y) < 0 && hitTestStickerDeleteButton(event.x, event.y) < 0))) {
                if (handlePhotoTouch(event)) return true
            }
            if (decorMode == PhotoboothDecorMode.STICKERS) {
                return handleStickerTouch(event)
            }
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    parent.requestDisallowInterceptTouchEvent(true)
                    activePoints = mutableListOf(normalizedPoint(event.x, event.y))
                    invalidate()
                    return true
                }

                MotionEvent.ACTION_MOVE -> {
                    activePoints += normalizedPoint(event.x, event.y)
                    invalidate()
                    return true
                }

                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    parent.requestDisallowInterceptTouchEvent(false)
                    if (activePoints.size > 1) {
                        val stroke = PhotoboothSignatureStroke(
                            color = if (eraserEnabled) Color.TRANSPARENT else penColor,
                            widthFraction = if (eraserEnabled) SIGNATURE_ERASER_WIDTH_FRACTION else SIGNATURE_STROKE_WIDTH_FRACTION,
                            points = activePoints.toList(),
                            isEraser = eraserEnabled,
                        )
                        strokes += stroke
                        onStrokeAdded(stroke)
                    }
                    activePoints = mutableListOf()
                    invalidate()
                    return true
                }
            }
            return true
        }

        private fun handleStickerTouch(event: MotionEvent): Boolean {
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    parent.requestDisallowInterceptTouchEvent(true)
                    val deleteIndex = hitTestStickerDeleteButton(event.x, event.y)
                    if (deleteIndex in stickers.indices) {
                        stickers.removeAt(deleteIndex)
                        selectedStickerIndex = -1
                        activeStickerIndex = -1
                        pinchStartDistance = 0f
                        notifyStickerChange()
                        invalidate()
                        return true
                    }
                    activeStickerIndex = hitTestSticker(event.x, event.y)
                    selectedStickerIndex = activeStickerIndex
                    lastTouchX = event.x
                    lastTouchY = event.y
                    notifyStickerChange()
                    invalidate()
                    return true
                }

                MotionEvent.ACTION_POINTER_DOWN -> {
                    parent.requestDisallowInterceptTouchEvent(true)
                    if (event.pointerCount >= 2) {
                        if (activeStickerIndex !in stickers.indices) {
                            activeStickerIndex = hitTestSticker(midPointX(event), midPointY(event))
                            selectedStickerIndex = activeStickerIndex
                        }
                        if (activeStickerIndex in stickers.indices) {
                            pinchStartDistance = pointerDistance(event).coerceAtLeast(1f)
                            pinchStartAngle = pointerAngle(event)
                            pinchStartSize = stickers[activeStickerIndex].sizeFraction
                            pinchStartRotation = stickers[activeStickerIndex].rotationDegrees
                        }
                    }
                    return true
                }

                MotionEvent.ACTION_MOVE -> {
                    val index = activeStickerIndex
                    if (index !in stickers.indices) return true
                    if (event.pointerCount >= 2 && pinchStartDistance > 0f) {
                        val scale = pointerDistance(event) / pinchStartDistance
                        val angleDelta = pointerAngle(event) - pinchStartAngle
                        val point = normalizedPoint(midPointX(event), midPointY(event))
                        stickers[index] = stickers[index].copy(
                            centerX = point.first,
                            centerY = point.second,
                            sizeFraction = (pinchStartSize * scale).coerceIn(0.05f, MAX_CUTE_ICON_SIZE_FRACTION),
                            rotationDegrees = pinchStartRotation + angleDelta,
                        )
                    } else {
                        val dx = (event.x - lastTouchX) / imageRect.width()
                        val dy = (event.y - lastTouchY) / imageRect.height()
                        val sticker = stickers[index]
                        stickers[index] = sticker.copy(
                            centerX = (sticker.centerX + dx).coerceIn(0f, 1f),
                            centerY = (sticker.centerY + dy).coerceIn(0f, 1f),
                        )
                        lastTouchX = event.x
                        lastTouchY = event.y
                    }
                    notifyStickerChange()
                    invalidate()
                    return true
                }

                MotionEvent.ACTION_POINTER_UP -> {
                    pinchStartDistance = 0f
                    if (event.pointerCount > 1) {
                        val remainIndex = if (event.actionIndex == 0) 1 else 0
                        lastTouchX = event.getX(remainIndex)
                        lastTouchY = event.getY(remainIndex)
                    }
                    return true
                }

                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    parent.requestDisallowInterceptTouchEvent(false)
                    activeStickerIndex = -1
                    pinchStartDistance = 0f
                    notifyStickerChange()
                    invalidate()
                    return true
                }
            }
            return true
        }

        private fun updateImageRect() {
            val bitmap = baseBitmap
            if (bitmap == null || width <= 0 || height <= 0) {
                imageRect.setEmpty()
                return
            }
            val availableWidth = width - paddingLeft - paddingRight
            val availableHeight = height - paddingTop - paddingBottom
            val bitmapRatio = bitmap.width.toFloat() / bitmap.height
            val availableRatio = availableWidth.toFloat() / availableHeight.coerceAtLeast(1)
            val drawWidth: Float
            val drawHeight: Float
            if (availableRatio > bitmapRatio) {
                drawHeight = availableHeight.toFloat()
                drawWidth = drawHeight * bitmapRatio
            } else {
                drawWidth = availableWidth.toFloat()
                drawHeight = drawWidth / bitmapRatio
            }
            val left = paddingLeft + (availableWidth - drawWidth) / 2f
            val top = paddingTop + (availableHeight - drawHeight) / 2f
            imageRect.set(left, top, left + drawWidth, top + drawHeight)
        }

        private fun normalizedPoint(x: Float, y: Float): Pair<Float, Float> = Pair(
            ((x - imageRect.left) / imageRect.width()).coerceIn(0f, 1f),
            ((y - imageRect.top) / imageRect.height()).coerceIn(0f, 1f),
        )

        private fun hitTestSticker(x: Float, y: Float): Int {
            for (index in stickers.indices.reversed()) {
                val sticker = stickers[index]
                val centerX = imageRect.left + sticker.centerX * imageRect.width()
                val centerY = imageRect.top + sticker.centerY * imageRect.height()
                val touchRadius = (sticker.sizeFraction * minOf(imageRect.width(), imageRect.height()) * 0.85f)
                    .coerceAtLeast(dp(36).toFloat())
                val dx = x - centerX
                val dy = y - centerY
                if (dx * dx + dy * dy <= touchRadius * touchRadius) return index
            }
            return -1
        }

        private fun hitTestStickerDeleteButton(x: Float, y: Float): Int {
            val index = selectedStickerIndex
            if (index !in stickers.indices) return -1
            val sticker = stickers[index]
            val centerX = imageRect.left + sticker.centerX * imageRect.width()
            val centerY = imageRect.top + sticker.centerY * imageRect.height()
            val size = (sticker.sizeFraction * minOf(imageRect.width(), imageRect.height())).coerceAtLeast(dp(18).toFloat())
            val stickerBounds = sticker.drawableResId?.let { resourceId ->
                stickerBitmap(resourceId)?.let { bitmap ->
                    val aspect = bitmap.width.toFloat() / bitmap.height.toFloat()
                    val drawWidth: Float
                    val drawHeight: Float
                    if (aspect >= 1f) {
                        drawWidth = size
                        drawHeight = size / aspect
                    } else {
                        drawWidth = size * aspect
                        drawHeight = size
                    }
                    RectF(
                        centerX - drawWidth / 2f,
                        centerY - drawHeight / 2f,
                        centerX + drawWidth / 2f,
                        centerY + drawHeight / 2f,
                    )
                }
            } ?: run {
                val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    textSize = size
                    typeface = Typeface.DEFAULT_BOLD
                }
                val bounds = Rect()
                textPaint.getTextBounds(sticker.text, 0, sticker.text.length, bounds)
                RectF(
                    centerX - bounds.width() / 2f,
                    centerY - size / 2f,
                    centerX + bounds.width() / 2f,
                    centerY + size / 2f,
                )
            }
            val padding = size * 0.22f
            val buttonPoint = rotatedPoint(
                stickerBounds.right + padding,
                stickerBounds.top - padding,
                centerX,
                centerY,
                sticker.rotationDegrees,
            )
            val touchRadius = dp(24).toFloat()
            val dx = x - buttonPoint.first
            val dy = y - buttonPoint.second
            return if (dx * dx + dy * dy <= touchRadius * touchRadius) index else -1
        }

        private fun rotatedPoint(
            x: Float,
            y: Float,
            centerX: Float,
            centerY: Float,
            rotationDegrees: Float,
        ): Pair<Float, Float> {
            val radians = Math.toRadians(rotationDegrees.toDouble())
            val translatedX = x - centerX
            val translatedY = y - centerY
            val rotatedX = translatedX * cos(radians).toFloat() - translatedY * sin(radians).toFloat()
            val rotatedY = translatedX * sin(radians).toFloat() + translatedY * cos(radians).toFloat()
            return Pair(centerX + rotatedX, centerY + rotatedY)
        }

        private fun notifyStickerChange() {
            onStickersChanged(stickers.toList(), selectedStickerIndex)
        }

        private fun pointerDistance(event: MotionEvent): Float {
            if (event.pointerCount < 2) return 0f
            val dx = event.getX(1) - event.getX(0)
            val dy = event.getY(1) - event.getY(0)
            return kotlin.math.sqrt(dx * dx + dy * dy)
        }

        private fun pointerAngle(event: MotionEvent): Float {
            if (event.pointerCount < 2) return 0f
            val dx = event.getX(1) - event.getX(0)
            val dy = event.getY(1) - event.getY(0)
            return Math.toDegrees(kotlin.math.atan2(dy, dx).toDouble()).toFloat()
        }

        private fun midPointX(event: MotionEvent): Float = if (event.pointerCount >= 2) {
            (event.getX(0) + event.getX(1)) / 2f
        } else {
            event.x
        }

        private fun midPointY(event: MotionEvent): Float = if (event.pointerCount >= 2) {
            (event.getY(0) + event.getY(1)) / 2f
        } else {
            event.y
        }

        private fun drawSignatureStroke(canvas: Canvas, stroke: PhotoboothSignatureStroke) {
            if (stroke.points.size < 2) return
            strokePaint.color = stroke.color
            strokePaint.xfermode = if (stroke.isEraser) PorterDuffXfermode(PorterDuff.Mode.CLEAR) else null
            strokePaint.strokeWidth = (stroke.widthFraction * minOf(imageRect.width(), imageRect.height())).coerceAtLeast(dp(3).toFloat())
            val path = Path()
            stroke.points.forEachIndexed { index, point ->
                val x = imageRect.left + point.first * imageRect.width()
                val y = imageRect.top + point.second * imageRect.height()
                if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            canvas.drawPath(path, strokePaint)
            strokePaint.xfermode = null
        }
    }

    private inner class CustomTemplateEditorView(
        context: Context,
        private val backgroundBitmap: Bitmap?,
        private val sampleBitmaps: List<Bitmap>,
        private val pageAspectRatio: Float,
        private val receiptGuideTopOffset: Float = 0f,
        private val showReceiptPrintGuide: Boolean = false,
        private val frameRotationEnabled: Boolean = false,
    ) : View(context) {
        private var frames = PhotoLayoutComposer.CustomBoothTemplate.defaultFrames()
        private var selectedFrame = 0
        private var backgroundPlacement = PhotoLayoutComposer.BackgroundPlacement.default()
        private var backgroundInFront = false
        private var stickers: MutableList<PhotoboothSticker> = mutableListOf()
        private var selectedStickerIndex = -1
        private var editTarget = TemplateEditTarget.FRAMES
        private var onFrameSelected: (Int) -> Unit = {}
        private var onFramesChanged: (List<PhotoLayoutComposer.PhotoFrame>) -> Unit = {}
        private var onBackgroundChanged: (PhotoLayoutComposer.BackgroundPlacement) -> Unit = {}
        private var onStickersChanged: (List<PhotoboothSticker>, Int) -> Unit = { _, _ -> }
        private var activeDrag = DragMode.NONE
        private var lastX = 0f
        private var lastY = 0f
        private var lastPinchDistance = 0f
        private var pinchStartAngle = 0f
        private var pinchStartSize = 0f
        private var pinchStartRotation = 0f
        private val pageRect = RectF()
        private val imagePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = dp(2).toFloat()
        }
        private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textAlign = Paint.Align.CENTER
            textSize = dp(18).toFloat()
            typeface = Typeface.DEFAULT_BOLD
        }

        fun setEditorState(
            frames: List<PhotoLayoutComposer.PhotoFrame>,
            selectedFrame: Int,
            backgroundPlacement: PhotoLayoutComposer.BackgroundPlacement,
            backgroundInFront: Boolean,
            stickers: List<PhotoboothSticker>,
            selectedStickerIndex: Int,
            editTarget: TemplateEditTarget,
            printOrientation: PhotoLayoutComposer.PrintOrientation,
            onFrameSelected: (Int) -> Unit,
            onFramesChanged: (List<PhotoLayoutComposer.PhotoFrame>) -> Unit,
            onBackgroundChanged: (PhotoLayoutComposer.BackgroundPlacement) -> Unit,
            onStickersChanged: (List<PhotoboothSticker>, Int) -> Unit,
        ) {
            this.frames = frames
            this.selectedFrame = selectedFrame.coerceIn(0, frames.lastIndex)
            this.backgroundPlacement = backgroundPlacement
            this.backgroundInFront = backgroundInFront
            this.stickers = stickers.toMutableList()
            this.selectedStickerIndex = selectedStickerIndex.coerceIn(-1, stickers.lastIndex)
            this.editTarget = editTarget
            this.onFrameSelected = onFrameSelected
            this.onFramesChanged = onFramesChanged
            this.onBackgroundChanged = onBackgroundChanged
            this.onStickersChanged = onStickersChanged
            contentDescription = "${printOrientation.displayName} custom template editor"
            setBackgroundColor(COLOR_PREVIEW)
        }

        fun updateFrames(frames: List<PhotoLayoutComposer.PhotoFrame>, selectedFrame: Int = this.selectedFrame) {
            this.frames = frames
            this.selectedFrame = selectedFrame.coerceIn(0, frames.lastIndex)
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            updatePageRect()
            if (pageRect.width() <= 0f || pageRect.height() <= 0f) return
            fillPaint.color = Color.rgb(248, 252, 255)
            canvas.drawRoundRect(pageRect, dp(8).toFloat(), dp(8).toFloat(), fillPaint)
            if (showReceiptPrintGuide) drawReceiptPrintGuides(canvas)
            if (!backgroundInFront) {
                drawEditorBackground(canvas)
                drawPhotoboothStickers(canvas, pageRect, stickers, if (editTarget == TemplateEditTarget.BACKGROUND) selectedStickerIndex else -1)
            }
            frames.forEachIndexed { index, frame ->
                val rect = frameToRect(frame)
                withFrameRotation(canvas, frame, rect) {
                    sampleBitmaps.getOrNull(index)?.let { canvas.drawBitmap(it, null, rect, imagePaint) }
                    fillPaint.color = Color.argb(if (index == selectedFrame) 34 else 18, 255, 255, 255)
                    canvas.drawRect(rect, fillPaint)
                }
            }
            if (backgroundInFront) {
                drawEditorBackground(canvas)
                drawPhotoboothStickers(canvas, pageRect, stickers, if (editTarget == TemplateEditTarget.BACKGROUND) selectedStickerIndex else -1)
            }
            frames.forEachIndexed { index, frame ->
                val rect = frameToRect(frame)
                withFrameRotation(canvas, frame, rect) {
                    strokePaint.color = if (index == selectedFrame) COLOR_CAMERA else Color.WHITE
                    strokePaint.strokeWidth = if (index == selectedFrame) dp(3).toFloat() else dp(1).toFloat()
                    canvas.drawRect(rect, strokePaint)
                    fillPaint.color = if (index == selectedFrame) COLOR_CAMERA else Color.argb(190, 0, 0, 0)
                    canvas.drawCircle(rect.left + dp(18), rect.top + dp(18), dp(15).toFloat(), fillPaint)
                    canvas.drawText("${index + 1}", rect.left + dp(18), rect.top + dp(24), textPaint)
                    if (index == selectedFrame) {
                        fillPaint.color = COLOR_ACCENT
                        canvas.drawRoundRect(handleRect(rect), dp(4).toFloat(), dp(4).toFloat(), fillPaint)
                    }
                }
            }
        }

        private fun drawReceiptPrintGuides(canvas: Canvas) {
            val oldPathEffect = strokePaint.pathEffect
            strokePaint.pathEffect = android.graphics.DashPathEffect(floatArrayOf(dp(8).toFloat(), dp(5).toFloat()), 0f)
            strokePaint.color = Color.argb(210, 0, 0, 0)
            strokePaint.strokeWidth = dp(2).toFloat()
            canvas.drawRect(pageRect, strokePaint)
            strokePaint.color = Color.argb(190, 255, 193, 7)
            listOf(
                (155f + receiptGuideTopOffset) / RECEIPTBOOTH_CANVAS_HEIGHT,
                959f / RECEIPTBOOTH_CANVAS_HEIGHT,
            ).forEach { yFraction ->
                val y = pageRect.top + pageRect.height() * yFraction
                canvas.drawLine(pageRect.left, y, pageRect.right, y, strokePaint)
            }
            strokePaint.pathEffect = oldPathEffect
        }

        override fun onTouchEvent(event: MotionEvent): Boolean {
            updatePageRect()
            if (pageRect.width() <= 0f || pageRect.height() <= 0f) return true
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    parent.requestDisallowInterceptTouchEvent(true)
                    lastX = event.x
                    lastY = event.y
                    activeDrag = if (editTarget == TemplateEditTarget.BACKGROUND) {
                        val deleteIndex = hitStickerDelete(event.x, event.y)
                        if (deleteIndex in stickers.indices) {
                            stickers.removeAt(deleteIndex)
                            selectedStickerIndex = -1
                            notifyStickersChanged()
                            DragMode.NONE
                        } else {
                            val hitSticker = hitSticker(event.x, event.y)
                            if (hitSticker >= 0) {
                                selectedStickerIndex = hitSticker
                                notifyStickersChanged()
                                DragMode.STICKER_MOVE
                            } else {
                                selectedStickerIndex = -1
                                notifyStickersChanged()
                                DragMode.BACKGROUND_MOVE
                            }
                        }
                    } else {
                        val hitIndex = hitFrame(event.x, event.y)
                        if (hitIndex >= 0) {
                            selectedFrame = hitIndex
                            onFrameSelected(hitIndex)
                            if (frameResizeHandleContains(frames[hitIndex], event.x, event.y)) DragMode.FRAME_RESIZE else DragMode.FRAME_MOVE
                        } else {
                            DragMode.NONE
                        }
                    }
                    invalidate()
                    return true
                }

                MotionEvent.ACTION_POINTER_DOWN -> {
                    if (event.pointerCount >= 2) {
                        parent.requestDisallowInterceptTouchEvent(true)
                        lastPinchDistance = pointerDistance(event)
                        activeDrag = if (editTarget == TemplateEditTarget.BACKGROUND && selectedStickerIndex in stickers.indices) {
                            pinchStartAngle = pointerAngle(event)
                            pinchStartSize = stickers[selectedStickerIndex].sizeFraction
                            pinchStartRotation = stickers[selectedStickerIndex].rotationDegrees
                            DragMode.STICKER_SCALE
                        } else if (editTarget == TemplateEditTarget.BACKGROUND) {
                            DragMode.BACKGROUND_SCALE
                        } else {
                            pinchStartAngle = pointerAngle(event)
                            DragMode.FRAME_SCALE
                        }
                    }
                    return true
                }

                MotionEvent.ACTION_MOVE -> {
                    if (activeDrag == DragMode.NONE) return true
                    if (event.pointerCount >= 2 && (activeDrag == DragMode.BACKGROUND_SCALE || activeDrag == DragMode.FRAME_SCALE || activeDrag == DragMode.STICKER_SCALE)) {
                        val distance = pointerDistance(event)
                        if (lastPinchDistance > 0f && distance > 0f) {
                            val factor = distance / lastPinchDistance
                            when (activeDrag) {
                                DragMode.BACKGROUND_SCALE -> scaleBackground(factor)
                                DragMode.FRAME_SCALE -> {
                                    val angle = pointerAngle(event)
                                    scaleSelectedFrame(factor, if (frameRotationEnabled) angle - pinchStartAngle else 0f)
                                    pinchStartAngle = angle
                                }
                                DragMode.STICKER_SCALE -> scaleSelectedSticker(event, distance / lastPinchDistance)
                                else -> Unit
                            }
                        }
                        lastPinchDistance = distance
                    } else {
                        val dxPixels = event.x - lastX
                        val dyPixels = event.y - lastY
                        val dx = dxPixels / pageRect.width()
                        val dy = dyPixels / pageRect.height()
                        when (activeDrag) {
                            DragMode.FRAME_MOVE -> moveSelectedFrame(dx, dy)
                            DragMode.FRAME_RESIZE -> resizeSelectedFrame(dxPixels, dyPixels)
                            DragMode.BACKGROUND_MOVE -> moveBackground(dx, dy)
                            DragMode.STICKER_MOVE -> moveSelectedSticker(dx, dy)
                            else -> Unit
                        }
                        lastX = event.x
                        lastY = event.y
                    }
                    invalidate()
                    return true
                }

                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    parent.requestDisallowInterceptTouchEvent(false)
                    activeDrag = DragMode.NONE
                    lastPinchDistance = 0f
                    return true
                }
            }
            return true
        }

        override fun onDetachedFromWindow() {
            super.onDetachedFromWindow()
            backgroundBitmap?.recycle()
            sampleBitmaps.forEach { bitmap ->
                if (!bitmap.isRecycled) bitmap.recycle()
            }
        }

        private fun updatePageRect() {
            val availableWidth = width - paddingLeft - paddingRight
            val availableHeight = height - paddingTop - paddingBottom
            if (availableWidth <= 0 || availableHeight <= 0) {
                pageRect.setEmpty()
                return
            }
            val rectWidth: Float
            val rectHeight: Float
            if (availableWidth / availableHeight.toFloat() > pageAspectRatio) {
                rectHeight = availableHeight.toFloat()
                rectWidth = rectHeight * pageAspectRatio
            } else {
                rectWidth = availableWidth.toFloat()
                rectHeight = rectWidth / pageAspectRatio
            }
            val left = paddingLeft + (availableWidth - rectWidth) / 2f
            val top = paddingTop + (availableHeight - rectHeight) / 2f
            pageRect.set(left, top, left + rectWidth, top + rectHeight)
        }

        private fun drawEditorBackground(canvas: Canvas) {
            val image = backgroundBitmap ?: return
            val pageRatio = pageRect.width() / pageRect.height()
            val imageRatio = image.width.toFloat() / image.height
            val baseWidth: Float
            val baseHeight: Float
            if (imageRatio > pageRatio) {
                baseHeight = pageRect.height()
                baseWidth = baseHeight * imageRatio
            } else {
                baseWidth = pageRect.width()
                baseHeight = baseWidth / imageRatio
            }
            val scale = backgroundPlacement.scale.coerceIn(0.25f, 3f)
            val drawWidth = baseWidth * scale
            val drawHeight = baseHeight * scale
            val cx = pageRect.left + backgroundPlacement.centerX * pageRect.width()
            val cy = pageRect.top + backgroundPlacement.centerY * pageRect.height()
            canvas.drawBitmap(image, null, RectF(cx - drawWidth / 2f, cy - drawHeight / 2f, cx + drawWidth / 2f, cy + drawHeight / 2f), imagePaint)
        }

        private fun frameToRect(frame: PhotoLayoutComposer.PhotoFrame): RectF = RectF(
            pageRect.left + frame.left * pageRect.width(),
            pageRect.top + frame.top * pageRect.height(),
            pageRect.left + (frame.left + frame.width) * pageRect.width(),
            pageRect.top + (frame.top + frame.height) * pageRect.height(),
        )

        private inline fun withFrameRotation(
            canvas: Canvas,
            frame: PhotoLayoutComposer.PhotoFrame,
            rect: RectF,
            draw: () -> Unit,
        ) {
            val saved = canvas.save()
            if (frameRotationEnabled && frame.rotationDegrees != 0f) {
                canvas.rotate(frame.rotationDegrees, rect.centerX(), rect.centerY())
            }
            draw()
            canvas.restoreToCount(saved)
        }

        private fun handleRect(rect: RectF): RectF {
            val size = dp(28).toFloat()
            return RectF(rect.right - size, rect.bottom - size, rect.right + dp(4), rect.bottom + dp(4))
        }

        private fun hitFrame(x: Float, y: Float): Int {
            for (index in frames.indices.reversed()) {
                val frame = frames[index]
                val rect = frameToRect(frame)
                val localPoint = pointInFrameSpace(frame, rect, x, y)
                if (rect.contains(localPoint.first, localPoint.second)) return index
            }
            return -1
        }

        private fun frameResizeHandleContains(frame: PhotoLayoutComposer.PhotoFrame, x: Float, y: Float): Boolean {
            val rect = frameToRect(frame)
            val localPoint = pointInFrameSpace(frame, rect, x, y)
            return handleRect(rect).contains(localPoint.first, localPoint.second)
        }

        private fun pointInFrameSpace(
            frame: PhotoLayoutComposer.PhotoFrame,
            rect: RectF,
            x: Float,
            y: Float,
        ): Pair<Float, Float> {
            if (!frameRotationEnabled || frame.rotationDegrees == 0f) return x to y
            val radians = Math.toRadians((-frame.rotationDegrees).toDouble())
            val translatedX = x - rect.centerX()
            val translatedY = y - rect.centerY()
            val localX = translatedX * kotlin.math.cos(radians) - translatedY * kotlin.math.sin(radians) + rect.centerX()
            val localY = translatedX * kotlin.math.sin(radians) + translatedY * kotlin.math.cos(radians) + rect.centerY()
            return localX.toFloat() to localY.toFloat()
        }

        private fun moveSelectedFrame(dx: Float, dy: Float) {
            val current = frames[selectedFrame]
            updateFrame(current.copy(
                left = (current.left + dx).coerceIn(0f, 1f - current.width),
                top = (current.top + dy).coerceIn(0f, 1f - current.height),
            ))
        }

        private fun resizeSelectedFrame(dxPixels: Float, dyPixels: Float) {
            val current = frames[selectedFrame]
            val rotation = if (frameRotationEnabled) current.rotationDegrees else 0f
            val radians = Math.toRadians((-rotation).toDouble())
            val localDx = dxPixels * kotlin.math.cos(radians) - dyPixels * kotlin.math.sin(radians)
            val localDy = dxPixels * kotlin.math.sin(radians) + dyPixels * kotlin.math.cos(radians)
            val width = (current.width + localDx.toFloat() / pageRect.width()).coerceIn(0.08f, 1f - current.left)
            val height = (current.height + localDy.toFloat() / pageRect.height()).coerceIn(0.08f, 1f - current.top)
            updateFrame(current.copy(width = width, height = height))
        }

        private fun scaleSelectedFrame(factor: Float, rotationDelta: Float = 0f) {
            val current = frames[selectedFrame]
            val centerX = current.left + current.width / 2f
            val centerY = current.top + current.height / 2f
            val width = (current.width * factor).coerceIn(0.08f, 0.95f)
            val height = (current.height * factor).coerceIn(0.08f, 0.95f)
            updateFrame(current.copy(
                left = (centerX - width / 2f).coerceIn(0f, 1f - width),
                top = (centerY - height / 2f).coerceIn(0f, 1f - height),
                width = width,
                height = height,
                rotationDegrees = normalizedFrameRotation(current.rotationDegrees + rotationDelta),
            ))
        }

        private fun updateFrame(frame: PhotoLayoutComposer.PhotoFrame) {
            frames = frames.toMutableList().also { it[selectedFrame] = frame }
            onFramesChanged(frames)
        }

        private fun moveBackground(dx: Float, dy: Float) {
            backgroundPlacement = PhotoLayoutComposer.BackgroundPlacement(
                centerX = (backgroundPlacement.centerX + dx).coerceIn(-0.5f, 1.5f),
                centerY = (backgroundPlacement.centerY + dy).coerceIn(-0.5f, 1.5f),
                scale = backgroundPlacement.scale,
            )
            onBackgroundChanged(backgroundPlacement)
        }

        private fun scaleBackground(factor: Float) {
            backgroundPlacement = backgroundPlacement.copy(scale = (backgroundPlacement.scale * factor).coerceIn(0.25f, 3f))
            onBackgroundChanged(backgroundPlacement)
        }

        private fun moveSelectedSticker(dx: Float, dy: Float) {
            val index = selectedStickerIndex
            if (index !in stickers.indices) return
            val sticker = stickers[index]
            stickers[index] = sticker.copy(
                centerX = (sticker.centerX + dx).coerceIn(0f, 1f),
                centerY = (sticker.centerY + dy).coerceIn(0f, 1f),
            )
            notifyStickersChanged()
        }

        private fun scaleSelectedSticker(event: MotionEvent, factor: Float) {
            val index = selectedStickerIndex
            if (index !in stickers.indices) return
            val angle = pointerAngle(event)
            val sticker = stickers[index]
            stickers[index] = sticker.copy(
                sizeFraction = (sticker.sizeFraction * factor).coerceIn(0.05f, MAX_CUTE_ICON_SIZE_FRACTION),
                rotationDegrees = sticker.rotationDegrees + (angle - pinchStartAngle),
            )
            pinchStartAngle = angle
            notifyStickersChanged()
        }

        private fun notifyStickersChanged() {
            onStickersChanged(stickers.toList(), selectedStickerIndex)
        }

        private fun hitSticker(x: Float, y: Float): Int {
            for (index in stickers.indices.reversed()) {
                val sticker = stickers[index]
                val centerX = pageRect.left + sticker.centerX * pageRect.width()
                val centerY = pageRect.top + sticker.centerY * pageRect.height()
                val touchRadius = (sticker.sizeFraction * minOf(pageRect.width(), pageRect.height()) * 0.85f).coerceAtLeast(dp(24).toFloat())
                if ((x - centerX) * (x - centerX) + (y - centerY) * (y - centerY) <= touchRadius * touchRadius) {
                    return index
                }
            }
            return -1
        }

        private fun hitStickerDelete(x: Float, y: Float): Int {
            val index = selectedStickerIndex
            if (index !in stickers.indices) return -1
            return if (stickerDeleteRect(stickers[index]).contains(x, y)) index else -1
        }

        private fun stickerDeleteRect(sticker: PhotoboothSticker): RectF {
            val centerX = pageRect.left + sticker.centerX * pageRect.width()
            val centerY = pageRect.top + sticker.centerY * pageRect.height()
            val size = (sticker.sizeFraction * minOf(pageRect.width(), pageRect.height())).coerceAtLeast(dp(18).toFloat())
            val halfWidth = size / 2f
            val halfHeight = size / 2f
            val buttonSize = dp(22).toFloat()
            return RectF(centerX + halfWidth - buttonSize / 2f, centerY - halfHeight - buttonSize / 2f, centerX + halfWidth + buttonSize / 2f, centerY - halfHeight + buttonSize / 2f)
        }

        private fun pointerDistance(event: MotionEvent): Float {
            val dx = event.getX(0) - event.getX(1)
            val dy = event.getY(0) - event.getY(1)
            return kotlin.math.sqrt(dx * dx + dy * dy)
        }

        private fun pointerAngle(event: MotionEvent): Float =
            Math.toDegrees(kotlin.math.atan2((event.getY(1) - event.getY(0)).toDouble(), (event.getX(1) - event.getX(0)).toDouble())).toFloat()
    }

    private enum class DragMode {
        NONE,
        FRAME_MOVE,
        FRAME_RESIZE,
        FRAME_SCALE,
        BACKGROUND_MOVE,
        BACKGROUND_SCALE,
        STICKER_MOVE,
        STICKER_SCALE,
    }

    private inner class IdPhotoAdjustmentView(
        context: Context,
        private val sourceBitmap: Bitmap,
    ) : View(context) {
        private var placement = PhotoLayoutComposer.ImagePlacement.default()
        private var onPlacementChanged: (PhotoLayoutComposer.ImagePlacement) -> Unit = {}
        private var onPlacementFinished: () -> Unit = {}
        private var lastX = 0f
        private var lastY = 0f
        private var lastPinchDistance = 0f
        private val photoRect = RectF()
        private val imagePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = dp(2).toFloat()
        }
        private val guidePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            color = Color.argb(180, 255, 255, 255)
            strokeWidth = dp(2).toFloat()
        }

        fun setEditorState(
            placement: PhotoLayoutComposer.ImagePlacement,
            onPlacementChanged: (PhotoLayoutComposer.ImagePlacement) -> Unit,
            onPlacementFinished: () -> Unit,
        ) {
            this.placement = placement
            this.onPlacementChanged = onPlacementChanged
            this.onPlacementFinished = onPlacementFinished
            contentDescription = "Adjust ID photo face position"
            setBackgroundColor(COLOR_PREVIEW)
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            updatePhotoRect()
            fillPaint.color = COLOR_PREVIEW
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), fillPaint)
            if (photoRect.width() <= 0f || photoRect.height() <= 0f) return

            val clip = canvas.save()
            canvas.clipRect(photoRect)
            canvas.drawBitmap(sourceBitmap, sourceCropRect(), photoRect, imagePaint)
            canvas.restoreToCount(clip)

            strokePaint.color = COLOR_ACCENT
            strokePaint.strokeWidth = dp(3).toFloat()
            canvas.drawRoundRect(photoRect, dp(8).toFloat(), dp(8).toFloat(), strokePaint)
            drawFaceGuide(canvas)
        }

        override fun onTouchEvent(event: MotionEvent): Boolean {
            updatePhotoRect()
            if (photoRect.width() <= 0f || photoRect.height() <= 0f) return true
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    parent.requestDisallowInterceptTouchEvent(true)
                    lastX = event.x
                    lastY = event.y
                    return true
                }

                MotionEvent.ACTION_POINTER_DOWN -> {
                    if (event.pointerCount >= 2) {
                        parent.requestDisallowInterceptTouchEvent(true)
                        lastPinchDistance = pointerDistance(event)
                    }
                    return true
                }

                MotionEvent.ACTION_MOVE -> {
                    if (event.pointerCount >= 2) {
                        val distance = pointerDistance(event)
                        if (lastPinchDistance > 0f && distance > 0f) {
                            updatePlacement(placement.copy(
                                scale = (placement.scale * (distance / lastPinchDistance)).coerceIn(1f, 3f),
                            ))
                        }
                        lastPinchDistance = distance
                    } else {
                        val dx = (event.x - lastX) / photoRect.width()
                        val dy = (event.y - lastY) / photoRect.height()
                        val dragDamping = placement.scale.coerceAtLeast(1f)
                        updatePlacement(placement.copy(
                            centerX = (placement.centerX - dx / dragDamping).coerceIn(0f, 1f),
                            centerY = (placement.centerY - dy / dragDamping).coerceIn(0f, 1f),
                        ))
                        lastX = event.x
                        lastY = event.y
                    }
                    return true
                }

                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    parent.requestDisallowInterceptTouchEvent(false)
                    lastPinchDistance = 0f
                    onPlacementFinished()
                    return true
                }
            }
            return true
        }

        private fun updatePlacement(next: PhotoLayoutComposer.ImagePlacement) {
            placement = next
            onPlacementChanged(placement)
            invalidate()
        }

        private fun updatePhotoRect() {
            val availableWidth = width - paddingLeft - paddingRight
            val availableHeight = height - paddingTop - paddingBottom
            if (availableWidth <= 0 || availableHeight <= 0) {
                photoRect.setEmpty()
                return
            }
            val size = minOf(availableWidth, availableHeight).toFloat()
            val left = paddingLeft + (availableWidth - size) / 2f
            val top = paddingTop + (availableHeight - size) / 2f
            photoRect.set(left, top, left + size, top + size)
        }

        private fun sourceCropRect(): Rect {
            val destinationRatio = photoRect.width() / photoRect.height()
            val sourceRatio = sourceBitmap.width.toFloat() / sourceBitmap.height
            val baseWidth: Float
            val baseHeight: Float
            if (sourceRatio > destinationRatio) {
                baseWidth = sourceBitmap.height * destinationRatio
                baseHeight = sourceBitmap.height.toFloat()
            } else {
                baseWidth = sourceBitmap.width.toFloat()
                baseHeight = sourceBitmap.width / destinationRatio
            }
            val zoom = placement.scale.coerceIn(1f, 3f)
            val sourceWidth = (baseWidth / zoom).roundToInt().coerceIn(1, sourceBitmap.width)
            val sourceHeight = (baseHeight / zoom).roundToInt().coerceIn(1, sourceBitmap.height)
            val centerX = placement.centerX.coerceIn(0f, 1f) * sourceBitmap.width
            val centerY = placement.centerY.coerceIn(0f, 1f) * sourceBitmap.height
            val left = (centerX - sourceWidth / 2f).roundToInt().coerceIn(0, sourceBitmap.width - sourceWidth)
            val top = (centerY - sourceHeight / 2f).roundToInt().coerceIn(0, sourceBitmap.height - sourceHeight)
            return Rect(left, top, left + sourceWidth, top + sourceHeight)
        }

        private fun drawFaceGuide(canvas: Canvas) {
            val centerX = photoRect.centerX()
            val headTop = photoRect.top + photoRect.height() * 0.16f
            val headBottom = photoRect.top + photoRect.height() * 0.60f
            val headWidth = photoRect.width() * 0.44f
            canvas.drawOval(
                RectF(centerX - headWidth / 2f, headTop, centerX + headWidth / 2f, headBottom),
                guidePaint,
            )
            val shoulder = RectF(
                photoRect.left + photoRect.width() * 0.18f,
                photoRect.top + photoRect.height() * 0.62f,
                photoRect.right - photoRect.width() * 0.18f,
                photoRect.top + photoRect.height() * 0.86f,
            )
            canvas.drawArc(shoulder, 202f, 136f, false, guidePaint)
            canvas.drawLine(centerX, photoRect.top + dp(10), centerX, photoRect.bottom - dp(10), guidePaint)
        }

        private fun pointerDistance(event: MotionEvent): Float {
            val dx = event.getX(0) - event.getX(1)
            val dy = event.getY(0) - event.getY(1)
            return kotlin.math.sqrt(dx * dx + dy * dy)
        }
    }

    private inner class IdPhotoSilhouetteGuideView(context: Context) : View(context) {
        private val maskPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(72, 0, 0, 0)
            style = Paint.Style.FILL
        }
        private val guidePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(225, 255, 255, 255)
            style = Paint.Style.STROKE
            strokeWidth = dp(3).toFloat()
        }
        private val softPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(128, 255, 255, 255)
            style = Paint.Style.STROKE
            strokeWidth = dp(2).toFloat()
        }
        private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(235, 255, 255, 255)
            textAlign = Paint.Align.CENTER
            textSize = dp(12).toFloat()
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setShadowLayer(dp(4).toFloat(), 0f, dp(1).toFloat(), Color.BLACK)
        }
        private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textAlign = Paint.Align.CENTER
            textSize = dp(14).toFloat()
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setShadowLayer(dp(4).toFloat(), 0f, dp(1).toFloat(), Color.BLACK)
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            if (width <= 0 || height <= 0) return
            val centerX = width / 2f
            val captureLeft = width * 0.12f
            val captureTop = height * 0.07f
            val captureRight = width * 0.88f
            val captureBottom = height * 0.86f
            val capture = RectF(captureLeft, captureTop, captureRight, captureBottom)
            val clearPath = Path().apply {
                fillType = Path.FillType.EVEN_ODD
                addRect(0f, 0f, width.toFloat(), height.toFloat(), Path.Direction.CW)
                addRoundRect(capture, dp(18).toFloat(), dp(18).toFloat(), Path.Direction.CCW)
            }
            canvas.drawPath(clearPath, maskPaint)
            canvas.drawRoundRect(capture, dp(18).toFloat(), dp(18).toFloat(), softPaint)

            val crownY = height * 0.15f
            val chinY = height * 0.58f
            val eyeY = height * 0.36f
            val faceHeight = chinY - crownY
            val faceWidth = minOf(width * 0.46f, faceHeight * 0.78f)
            val head = RectF(
                centerX - faceWidth / 2f,
                crownY,
                centerX + faceWidth / 2f,
                chinY,
            )
            canvas.drawOval(head, guidePaint)

            val shoulderTop = chinY + height * 0.055f
            val shoulder = RectF(
                width * 0.15f,
                shoulderTop,
                width * 0.85f,
                shoulderTop + height * 0.25f,
            )
            canvas.drawArc(shoulder, 202f, 136f, false, guidePaint)
            canvas.drawLine(centerX, captureTop + dp(12), centerX, captureBottom - dp(12), softPaint)
            canvas.drawLine(centerX - faceWidth * 0.62f, eyeY, centerX + faceWidth * 0.62f, eyeY, softPaint)
            drawGuideTick(canvas, crownY, "Top of head")
            drawGuideTick(canvas, chinY, "Chin")
            canvas.drawText("Face forward. Keep shoulders inside the guide.", centerX, height * 0.90f, textPaint)
        }

        private fun drawGuideTick(canvas: Canvas, y: Float, label: String) {
            val left = width * 0.18f
            val right = width * 0.82f
            canvas.drawLine(left, y, right, y, softPaint)
            canvas.drawText(label, right + dp(4), y + dp(4), labelPaint.apply { textAlign = Paint.Align.LEFT })
            labelPaint.textAlign = Paint.Align.CENTER
        }
    }

    private fun setBusy(busy: Boolean, label: String = "") {
        isBusy = busy
        progress.visibility = if (busy) View.VISIBLE else View.GONE
        nextButton.text = if (busy) label else if (currentStep == lastStepForMode()) "Print Photo" else "Continue"
        updateFooter()
    }

    private fun handlePrinterMessage(message: String) {
        synchronized(logBuffer) { logBuffer.append(message).append('\n') }
        runOnUiThread {
            when {
                message.startsWith("Opened Canon PIXMA G1010") || message.contains("Supported by Canon PIXMA G1010 probe: true") ->
                    updatePrinterStatus("Canon G1010 ready", STATUS_READY)
                message.startsWith("Opened Epson L18050") ->
                    updatePrinterStatus("Epson L18050 detected", STATUS_READY)
                message.startsWith("Opened Epson L3210") ->
                    updatePrinterStatus("Epson L3210 detected", STATUS_READY)
                message.startsWith("Opened Epson L121") ->
                    updatePrinterStatus("Epson L121 detected", STATUS_READY)
                message.startsWith("Opened Deli ES423") ->
                    updatePrinterStatus("${activePrinter.displayName} detected", STATUS_READY)
                message.startsWith("Epson text test send complete") ||
                    message.startsWith("Epson picture test send complete") ||
                    message.startsWith("Epson photo image test send complete") ->
                    updatePrinterStatus("Epson print sent", STATUS_READY)
                message.startsWith("Deli ES423 thermal print send complete") ||
                    message.startsWith("Bluetooth thermal print send complete") -> {
                    updatePrinterStatus("Thermal print sent", STATUS_READY)
                    handlePhotoPrintSuccess()
                }
                message.startsWith("Bluetooth thermal connecting:") ->
                    updatePrinterStatus("Connecting to Bluetooth printer", STATUS_WAITING)
                message.startsWith("Bluetooth thermal print busy:") ->
                    Toast.makeText(this, message.substringAfter(": "), Toast.LENGTH_LONG).show()
                message.startsWith("Bluetooth thermal print failed:") || message.startsWith("Canon print failed:") -> {
                    val sessionPrint = awaitingPhotoPrint || printJobSubmitted ||
                        screenState == ScreenState.PRINTING || screenState == ScreenState.THANK_YOU
                    updatePrinterStatus(message.substringAfter(": "), STATUS_ERROR)
                    handlePhotoPrintFailure()
                    if (!sessionPrint && !isDestroyed) {
                        AlertDialog.Builder(this).setTitle("Printer needs attention")
                            .setMessage(message.substringAfter(": ")).setPositiveButton("OK", null).show()
                    }
                }
                message.startsWith("No Epson L18050") || message.startsWith("No Epson L3210") ||
                    message.startsWith("No Epson L121") ||
                    message.startsWith("No Deli ES423") ||
                    message.contains("Epson probe failed", true) -> {
                    updatePrinterStatus("Connect ${activePrinter.displayName}", STATUS_ERROR)
                    if (awaitingPhotoPrint || screenState == ScreenState.PRINTING) handlePhotoPrintFailure()
                }
                message.startsWith("No USB devices") || message.startsWith("No supported Canon") -> {
                    updatePrinterStatus("Connect Canon G1010", STATUS_ERROR)
                    if (isBusy) handlePhotoPrintFailure()
                }
                message.startsWith("Print send complete") -> {
                    updatePrinterStatus("Photo sent to printer", STATUS_READY)
                    handlePhotoPrintSuccess()
                }
                message.startsWith("Image job queued") || (message.startsWith("Epson ") && message.contains(" queued", true)) -> {
                    updatePrinterStatus("Print queued", STATUS_WAITING)
                }
                message.startsWith("Starting next queued") -> {
                    updatePrinterStatus("Printing queued photo", STATUS_WAITING)
                }
                message.startsWith("Print job complete") -> {
                    updatePrinterStatus("Print complete", STATUS_READY)
                    handlePhotoPrintSuccess()
                }
                message.contains("cancelled", true) || message.contains("permission denied", true) || message.contains("send stopped", true) -> {
                    updatePrinterStatus("Printer needs attention", STATUS_ERROR)
                    handlePhotoPrintFailure()
                }
            }
        }
    }

    private fun updatePrinterStatus(text: String, color: Int) {
        printerStatusText.text = text
        printerStatusDot.background = circleDrawable(color)
    }

    private fun showStatusMessage(text: String, isError: Boolean) {
        updatePrinterStatus(text, if (isError) STATUS_ERROR else STATUS_WAITING)
        if (isError) handlePhotoPrintFailure()
    }

    private fun handlePhotoPrintFailure() {
        if (activeReprintBatchId != null) return
        finishQrFulfillment(success = false)
        val destination = PrintFailureRecovery.destination(
            receiptbooth = kioskMode == KioskMode.RECEIPTBOOTH || kioskMode == KioskMode.NEWSPAPER,
            printing = screenState == ScreenState.PRINTING,
            awaiting = awaitingPhotoPrint,
            submitted = printJobSubmitted,
        )
        if (destination != PrintFailureRecovery.Destination.NONE) sessionPrintFailed = true
        if (destination == PrintFailureRecovery.Destination.DOWNLOAD) {
            showThankYouScreen()
            return
        }
        awaitingPhotoPrint = false
        printJobSubmitted = false
        setBusy(false)
        if (destination == PrintFailureRecovery.Destination.REVIEW) {
            screenState = ScreenState.KIOSK
            showStep(lastStepForMode())
        }
    }

    private fun createThermalImageJob(
        bitmap: Bitmap,
        width: Int,
        useBluetooth: Boolean,
        bluetoothAddress: String?,
        threshold: Double = ThermalEscPosJob.DEFAULT_IMAGE_THRESHOLD,
    ): ByteArray = if (useBluetooth) {
        bluetoothPrinterManager.createImageJob(bluetoothAddress, bitmap, width, threshold)
    } else {
        printerManager.createThermalPhotoImageJob(bitmap, width, threshold, bluetoothPrinterManager.g80PhotoTone)
    }

    private fun printThermalJob(
        job: ByteArray,
        detail: String,
        useBluetooth: Boolean = thermalBluetoothEnabled,
        bluetoothAddress: String? = bluetoothPrinterAddress,
        bluetoothQuality: BluetoothPrintQuality = bluetoothPrintQuality,
        observer: PrintJobObserver? = null,
    ) {
        if (useBluetooth) {
            bluetoothPrinterManager.print(bluetoothAddress, job, detail, bluetoothQuality, observer)
        } else {
            printerManager.connectAndPrintDeliEs423ImageJob(job, detail, observer)
        }
    }

    private fun buildThermalConnectionPanel(onChanged: () -> Unit): View = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        addView(sectionHint("THERMAL CONNECTION"))
        addView(selectionRow("USB cable", "Print through USB OTG", !thermalBluetoothEnabled) {
            thermalBluetoothEnabled = false
            onChanged()
        })
        addView(selectionRow("Bluetooth", "Pair VOZY G80 in Android Bluetooth settings first", thermalBluetoothEnabled) {
            thermalBluetoothEnabled = true
            onChanged()
        })
        if (!thermalBluetoothEnabled && activePrinter == ActivePrinter.ESC_POS_80MM && printerManager.thermalPhotoIdentity() != null) {
            addView(switchRow("Use VOZY G80 photo settings",
                "Match the Bluetooth G80 photo output for this USB printer model. Enable this for a G80 that appears under a generic POS name.",
                printerManager.g80UsbPhotoEnabled()) { enabled ->
                printerManager.setG80UsbPhotoEnabled(enabled)
                onChanged()
            })
        }
        if (thermalBluetoothEnabled) {
            addView(sectionHint("BLUETOOTH PRINT QUALITY"))
            BluetoothPrintQuality.entries.forEach { quality ->
                addView(selectionRow(quality.displayName, quality.description, bluetoothPrintQuality == quality) {
                    bluetoothPrintQuality = quality
                    onChanged()
                })
            }
            val selected = bluetoothPrinterManager.pairedDevices().firstOrNull { it.address == bluetoothPrinterAddress }
            if (activePrinter != ActivePrinter.ESC_POS_80MM && bluetoothPrinterManager.isG80(bluetoothPrinterAddress)) {
                addView(buildG80PhotoToneControls(onChanged))
            }
            addView(actionRow("Select Bluetooth printer", selected?.label ?: bluetoothPrinterAddress ?: "No printer selected") {
                if (!bluetoothPrinterManager.hasPermission() && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    printerSettingsChanged = onChanged
                    printerBluetoothPermissionLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT)
                } else {
                    showBluetoothPrinterPicker(onChanged)
                }
            })
            addView(actionRow("Android Bluetooth settings", "Pair the printer here, then return and select it above") {
                startActivity(Intent(android.provider.Settings.ACTION_BLUETOOTH_SETTINGS))
            })
            addView(actionRow("Print Bluetooth test", "Send a picture and text test at the selected paper width") {
                printBluetoothThermalTest()
                showPrinterTools()
            })
        }
        // Keep the saved G80 tone selectable before USB detection or Bluetooth pairing.
        if (activePrinter == ActivePrinter.ESC_POS_80MM) {
            addView(buildG80PhotoToneControls(onChanged))
        }
    }

    private fun buildG80PhotoToneControls(onChanged: () -> Unit): View = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        addView(sectionHint("G80 PHOTO LIGHTNESS"))
        addView(optionDescription("Choose now or before connecting. Applies to recognized Bluetooth G80 printers and USB printers with G80 photo settings enabled. Saved photos stay unchanged."))
        com.phototags.print.G80PhotoTone.entries.forEach { tone ->
            addView(selectionRow(tone.displayName,
                when (tone) {
                    com.phototags.print.G80PhotoTone.NATURAL -> "Original midtones"
                    com.phototags.print.G80PhotoTone.LIGHT -> "Lift shadows and midtones"
                    com.phototags.print.G80PhotoTone.LIGHTER -> "Stronger lightening for very dark output"
                }, bluetoothPrinterManager.g80PhotoTone == tone) {
                bluetoothPrinterManager.g80PhotoTone = tone
                onChanged()
            })
        }
    }

    private fun showBluetoothPrinterPicker(onChanged: () -> Unit = { refreshAdminScreen() }) {
        val error = bluetoothPrinterManager.availabilityError()
        val devices = bluetoothPrinterManager.pairedDevices()
        if (error != null || devices.isEmpty()) {
            AlertDialog.Builder(this).setTitle("Bluetooth printer")
                .setMessage(error ?: "No paired Bluetooth Classic devices found. Pair the VOZY G80 in Android Bluetooth settings, then return and select it here.")
                .setPositiveButton("Bluetooth settings") { _, _ -> startActivity(Intent(android.provider.Settings.ACTION_BLUETOOTH_SETTINGS)) }
                .setNegativeButton("Close", null).show()
            return
        }
        AlertDialog.Builder(this).setTitle("Select your thermal printer")
            .setSingleChoiceItems(devices.map { it.label }.toTypedArray(), devices.indexOfFirst { it.address == bluetoothPrinterAddress }) { dialog, which ->
                bluetoothPrinterAddress = devices[which].address
                thermalBluetoothEnabled = true
                dialog.dismiss()
                onChanged()
            }.setNegativeButton("Cancel", null).show()
    }

    private fun printBluetoothThermalTest() {
        val bitmap = Bitmap.createBitmap(activePrinter.thermalPrintWidthDots(), 560, Bitmap.Config.ARGB_8888)
        try {
            Canvas(bitmap).apply {
                drawColor(Color.WHITE)
                val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.BLACK
                    textAlign = Paint.Align.CENTER
                    typeface = Typeface.DEFAULT_BOLD
                    textSize = 28f
                }
                drawText("PHOTOTAGS", bitmap.width / 2f, 50f, paint)
                paint.textSize = 22f
                drawText("Bluetooth print test", bitmap.width / 2f, 90f, paint)
                drawText("${activePrinter.thermalPaperLabel()} ESC/POS", bitmap.width / 2f, 130f, paint)
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 4f
                drawRect(12f, 155f, bitmap.width - 12f, 270f, paint)
                drawCircle(bitmap.width / 2f, 212f, 40f, paint)
                paint.style = Paint.Style.FILL
                paint.textSize = 20f
                drawText(bluetoothPrintQuality.displayName, bitmap.width / 2f, 310f, paint)
                drawText("Shades and fine lines", bitmap.width / 2f, 345f, paint)
                val cellWidth = (bitmap.width - 24f) / 8f
                repeat(8) { index ->
                    val gray = index * 32
                    paint.color = Color.rgb(gray, gray, gray)
                    drawRect(12f + index * cellWidth, 365f, 12f + (index + 1) * cellWidth, 430f, paint)
                }
                paint.color = Color.BLACK
                var x = 12f
                var stripe = 0
                while (x < bitmap.width - 12f) {
                    val lineWidth = (stripe % 3 + 1).toFloat()
                    drawRect(x, 455f, x + lineWidth, 520f, paint)
                    x += lineWidth + 3f
                    stripe++
                }
            }
            bluetoothPrinterManager.print(bluetoothPrinterAddress,
                bluetoothPrinterManager.createImageJob(bluetoothPrinterAddress, bitmap, activePrinter.thermalPrintWidthDots()), "Bluetooth picture and text test", bluetoothPrintQuality)
        } finally {
            bitmap.recycle()
        }
    }

    private fun showPrinterTools() {
        fun latestPrinterLog(): String = synchronized(logBuffer) {
            logBuffer.toString().ifBlank { "No printer activity yet." }
        }

        val logView = TextView(this).apply {
            text = latestPrinterLog()
            textSize = 12f
            setTextColor(COLOR_TEXT)
            setTextIsSelectable(true)
            setPadding(dp(16), dp(12), dp(16), dp(12))
        }
        val logScroll = ScrollView(this).apply { addView(logView) }
        val handler = Handler(Looper.getMainLooper())
        var dialog: AlertDialog? = null
        val refreshLog = object : Runnable {
            override fun run() {
                if (dialog?.isShowing != true) return
                val latest = latestPrinterLog()
                if (logView.text.toString() != latest) {
                    logView.text = latest
                    logScroll.post { logScroll.fullScroll(View.FOCUS_DOWN) }
                }
                handler.postDelayed(this, PRINTER_LOG_REFRESH_MS)
            }
        }
        dialog = AlertDialog.Builder(this)
            .setTitle("Printer Tools")
            .setView(logScroll)
            .setPositiveButton("Epson Status") { _, _ -> probeActiveEpsonPrinter() }
            .setNeutralButton("Copy Log") { _, _ ->
                val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                clipboard.setPrimaryClip(ClipData.newPlainText("PhotoTags USB log", latestPrinterLog()))
            }
            .setNegativeButton("Close", null)
            .create()
        dialog.setOnShowListener {
            handler.post(refreshLog)
        }
        dialog.setOnDismissListener {
            handler.removeCallbacks(refreshLog)
        }
        dialog.show()
    }

    private fun showUsbCameraProbeDialog() {
        val details = usbCameraController.describeAttachedCameras()
        val cameraFound = usbCameraController.hasAttachedCamera()
        val detailsView = TextView(this).apply {
            text = details
            textSize = 13f
            setTextColor(COLOR_TEXT)
            setTextIsSelectable(true)
            setPadding(dp(20), dp(12), dp(20), dp(12))
        }
        AlertDialog.Builder(this)
            .setTitle("USB Webcam Probe")
            .setView(ScrollView(this).apply { addView(detailsView) })
            .setPositiveButton(if (cameraFound) "Use Webcam" else "Close") { _, _ ->
                if (cameraFound) {
                    cameraSource = CameraSource.USB_WEBCAM
                    refreshAdminScreen()
                    showStatusMessage("USB webcam selected. Save Admin settings to use it for photos.", false)
                }
            }
            .setNeutralButton("Copy") { _, _ ->
                val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                clipboard.setPrimaryClip(ClipData.newPlainText("PhotoTags USB webcam probe", details))
            }
            .setNegativeButton(if (cameraFound) "Cancel" else null, null)
            .show()
    }

    private fun showBluetoothCoinReaderTest() {
        updateCoinBaseState()
        coinDialogBody = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(12), dp(18), dp(18))
        }
        coinDialog = AlertDialog.Builder(this)
            .setTitle("Bluetooth Coin Reader Test")
            .setView(ScrollView(this).apply { addView(coinDialogBody) })
            .setNegativeButton("Close", null)
            .create()
        coinDialog?.setOnDismissListener {
            coinDialog = null
            coinDialogBody = null
        }
        coinDialog?.show()
        refreshCoinReaderDialog()
    }

    private fun refreshCoinReaderDialog() {
        val body = coinDialogBody ?: return
        if (coinDialog?.isShowing != true) return
        body.removeAllViews()
        populateCoinReaderContent(body, includeSettings = true)
    }

    private fun refreshCoinReaderUi() {
        refreshCoinReaderDialog()
        if (isAdmin && adminTab == AdminTab.COIN_READER) {
            refreshAdminScreen()
        } else if (screenState == ScreenState.COIN_PAYMENT && coinPaymentTarget != null) {
            stepContainer.removeAllViews()
            stepContainer.addView(buildCoinPaymentScreen(), FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT,
            ))
            updateFooter()
        }
    }

    private fun populateCoinReaderContent(body: LinearLayout, includeSettings: Boolean) {
        if (includeSettings) {
            body.addView(sectionHint("SETTINGS"))
            body.addView(switchRow(
                "Auto request permission and connect",
                "When this Admin screen opens, request Bluetooth permission if needed and connect to PhotoTags-Coin",
                coinAutoConnectEnabled,
            ) { enabled ->
                coinAutoConnectEnabled = enabled
                savePrintSettings()
                if (enabled) {
                    runCoinAutoConnect(requestPermissionIfNeeded = true)
                } else {
                    addCoinLog("Auto connect disabled")
                    refreshCoinReaderUi()
                }
            })
        }
        body.addView(coinStatusPanel())
        body.addView(sectionHint("PAIRED DEVICES"))
        val pairedDevices = coinReader.pairedDevices()
        val coinDevices = pairedDevices.filter { it.isPhotoTagsCoin }
        if (coinSelectedDeviceAddress == null && coinDevices.size == 1) {
            coinSelectedDeviceAddress = coinDevices.first().address
            updateCoinBaseState()
        }
        if (pairedDevices.isEmpty()) {
            body.addView(optionDescription("No paired Bluetooth devices are available. Pair PhotoTags-Coin in Android Bluetooth settings first."))
        } else {
            pairedDevices.forEach { device ->
                body.addView(coinDeviceRow(device))
            }
        }
        if (coinDevices.isEmpty()) {
            body.addView(optionDescription("PhotoTags-Coin is not paired. Open Android Bluetooth settings, pair the ESP32 named PhotoTags-Coin, then return here."))
        }
        body.addView(coinActionButtons())
        body.addView(sectionHint("DIAGNOSTICS"))
        body.addView(coinDiagnosticsPanel())
    }

    private fun coinStatusPanel(): View = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(16), dp(14), dp(16), dp(14))
        background = roundedDrawable(COLOR_SURFACE, 8, COLOR_BORDER)
        addView(coinInfoText("Bluetooth support", if (coinReader.isBluetoothSupported()) "Supported" else "Bluetooth unavailable", if (coinReader.isBluetoothSupported()) COLOR_TEXT else STATUS_ERROR))
        addView(coinInfoText("Required permission", if (coinReader.hasConnectPermission()) "Granted" else "Permission required", if (coinReader.hasConnectPermission()) STATUS_READY else STATUS_WAITING))
        addView(coinInfoText("Bluetooth adapter", if (coinReader.isBluetoothEnabled()) "Enabled" else "Disabled", if (coinReader.isBluetoothEnabled()) STATUS_READY else STATUS_WAITING))
        addView(coinInfoText("Connection status", coinConnectionState.label, coinConnectionColor()))
    }.also { view ->
        view.layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = dp(10)
        }
    }

    private fun coinDiagnosticsPanel(): View = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(16), dp(14), dp(16), dp(14))
        background = roundedDrawable(COLOR_SURFACE, 8, COLOR_BORDER)
        addView(coinInfoText("Last raw message", coinLastRawMessage, COLOR_TEXT))
        addView(coinInfoText("Parsed coin value", coinParsedValue?.let { "PHP $it" } ?: "None", COLOR_TEXT))
        addView(coinInfoText("ESP32 reported total", coinEsp32Total?.let { "PHP $it" } ?: "Unknown", COLOR_TEXT))
        addView(coinInfoText("Stored credit balance", formatPhpCentavos(coinCreditBalanceCentavos), if (coinCreditBalanceCentavos > 0) COLOR_PRINT else COLOR_MUTED))
        addView(coinInfoText("Local test total", "PHP $coinLocalTestTotal", COLOR_TEXT))
        val difference = coinEsp32Total?.let { coinLocalTestTotal - it }
        addView(coinInfoText("Local vs ESP32 difference", difference?.let { "PHP $it" } ?: "Unknown", if (difference == null || difference == 0) COLOR_MUTED else STATUS_WAITING))
        addView(coinInfoText("Valid coin events", coinValidEventCount.toString(), COLOR_TEXT))
        addView(coinInfoText("Error or malformed message", coinDiagnosticError, if (coinDiagnosticError == "None") COLOR_MUTED else STATUS_ERROR))
        addView(TextView(this@MainActivity).apply {
            text = coinDiagnosticLog.joinToString("\n").ifBlank { "No Bluetooth coin-reader activity yet." }
            textSize = 12f
            setTextColor(COLOR_TEXT)
            setTextIsSelectable(true)
            setPadding(0, dp(12), 0, 0)
        })
    }.also { view ->
        view.layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = dp(10)
        }
    }

    private fun coinDeviceRow(device: PairedCoinDevice): View {
        val selected = coinSelectedDeviceAddress == device.address
        val subtitle = if (device.isPhotoTagsCoin) {
            "ESP32 coin reader paired device"
        } else {
            "Other paired Bluetooth device; this test only connects to PhotoTags-Coin"
        }
        return selectionRow(device.label, subtitle, selected) {
            coinSelectedDeviceAddress = device.address
            updateCoinBaseState()
            refreshCoinReaderUi()
        }.apply {
            alpha = if (device.isPhotoTagsCoin) 1f else 0.55f
            isEnabled = device.isPhotoTagsCoin
        }
    }

    private fun coinActionButtons(): View = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(0, dp(2), 0, dp(4))
        if (!coinReader.hasConnectPermission() && requiredBluetoothPermissions().isNotEmpty()) {
            addView(Button(this@MainActivity).apply {
                text = "Request Bluetooth Permission"
                styleActionButton(this, COLOR_CAMERA)
                setOnClickListener { explainAndRequestBluetoothPermission() }
            }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(48)).apply {
                bottomMargin = dp(8)
            })
        }
        addView(LinearLayout(this@MainActivity).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(Button(this@MainActivity).apply {
                text = "Manual Connect"
                styleActionButton(this, COLOR_PRINT)
                isEnabled = coinCanConnect()
                alpha = if (isEnabled) 1f else 0.45f
                setOnClickListener { connectCoinReader() }
            }, LinearLayout.LayoutParams(0, dp(48), 1f).apply { marginEnd = dp(6) })
            addView(Button(this@MainActivity).apply {
                text = "Manual Disconnect"
                styleSecondaryButton(this, COLOR_MUTED)
                isEnabled = coinConnectionState == CoinConnectionState.CONNECTED || coinConnectionState == CoinConnectionState.CONNECTING
                alpha = if (isEnabled) 1f else 0.45f
                setOnClickListener {
                    coinReader.disconnect()
                    coinConnectionState = CoinConnectionState.DISCONNECTED
                    addCoinLog("Disconnected")
                    refreshCoinReaderUi()
                }
            }, LinearLayout.LayoutParams(0, dp(48), 1f).apply { marginStart = dp(6) })
        })
        addView(LinearLayout(this@MainActivity).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(Button(this@MainActivity).apply {
                text = "Request Status"
                styleSecondaryButton(this, COLOR_ACCENT)
                isEnabled = coinConnectionState == CoinConnectionState.CONNECTED
                alpha = if (isEnabled) 1f else 0.45f
                setOnClickListener { coinReader.sendCommand(BluetoothCoinReader.STATUS_COMMAND) }
            }, LinearLayout.LayoutParams(0, dp(48), 1f).apply { marginEnd = dp(6) })
            addView(Button(this@MainActivity).apply {
                text = "Reset Total"
                styleSecondaryButton(this, COLOR_ACCENT)
                isEnabled = coinConnectionState == CoinConnectionState.CONNECTED
                alpha = if (isEnabled) 1f else 0.45f
                setOnClickListener {
                    coinLocalTestTotal = 0
                    coinValidEventCount = 0
                    coinParsedValue = null
                    addCoinLog("Local test total reset before RESET command")
                    coinReader.sendCommand(BluetoothCoinReader.RESET_COMMAND)
                    refreshCoinReaderUi()
                }
            }, LinearLayout.LayoutParams(0, dp(48), 1f).apply { marginStart = dp(6) })
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(8)
        })
        addView(LinearLayout(this@MainActivity).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(Button(this@MainActivity).apply {
                text = "Bluetooth Settings"
                styleSecondaryButton(this, COLOR_CAMERA)
                setOnClickListener { startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) }
            }, LinearLayout.LayoutParams(0, dp(48), 1f).apply { marginEnd = dp(6) })
            addView(Button(this@MainActivity).apply {
                text = "Clear Logs"
                styleSecondaryButton(this, COLOR_MUTED)
                setOnClickListener {
                    coinDiagnosticLog.clear()
                    coinDiagnosticError = "None"
                    coinLastRawMessage = "None"
                    coinParsedValue = null
                    addCoinLog("Local test log cleared")
                    refreshCoinReaderUi()
                }
            }, LinearLayout.LayoutParams(0, dp(48), 1f).apply { marginStart = dp(6) })
        }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(8)
            bottomMargin = dp(10)
        })
    }

    private fun coinInfoText(label: String, value: String, valueColor: Int): View =
        TextView(this).apply {
            text = "$label: $value"
            textSize = 13f
            setTextColor(valueColor)
            includeFontPadding = false
            setPadding(0, dp(4), 0, dp(4))
        }

    private fun coinConnectionColor(): Int = when (coinConnectionState) {
        CoinConnectionState.CONNECTED -> STATUS_READY
        CoinConnectionState.CONNECTING -> STATUS_WAITING
        CoinConnectionState.DISCONNECTED -> COLOR_MUTED
        else -> STATUS_ERROR
    }

    private fun requiredBluetoothPermissions(): Array<String> =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) arrayOf(Manifest.permission.BLUETOOTH_CONNECT) else emptyArray()

    private fun explainAndRequestBluetoothPermission(connectAfterGrant: Boolean = false) {
        coinPermissionRequestConnectAfterGrant = connectAfterGrant
        coinPermissionRequestShownThisSession = true
        AlertDialog.Builder(this)
            .setTitle("Bluetooth permission")
            .setMessage("PhotoTags needs Bluetooth permission to read paired devices and connect to the PhotoTags-Coin ESP32 for this Admin Tools diagnostic test.")
            .setPositiveButton("Request") { _, _ -> bluetoothPermissionLauncher.launch(requiredBluetoothPermissions()) }
            .setNegativeButton("Cancel") { _, _ -> coinPermissionRequestConnectAfterGrant = false }
            .show()
    }

    private fun coinCanConnect(): Boolean =
        coinReader.isBluetoothSupported() &&
            coinReader.hasConnectPermission() &&
            coinReader.isBluetoothEnabled() &&
            coinSelectedDeviceAddress != null &&
            coinConnectionState != CoinConnectionState.CONNECTED &&
            coinConnectionState != CoinConnectionState.CONNECTING

    private fun runCoinAutoConnect(requestPermissionIfNeeded: Boolean) {
        if (!coinAutoConnectEnabled) return
        updateCoinBaseState()
        when {
            !coinReader.isBluetoothSupported() -> {
                addCoinLog("Auto connect skipped: Bluetooth unavailable")
                refreshCoinReaderUi()
                return
            }
            !coinReader.hasConnectPermission() -> {
                if (requestPermissionIfNeeded && !coinPermissionRequestShownThisSession && requiredBluetoothPermissions().isNotEmpty()) {
                    addCoinLog("Bluetooth permission required for auto connect")
                    explainAndRequestBluetoothPermission(connectAfterGrant = true)
                } else {
                    refreshCoinReaderUi()
                }
                return
            }
            !coinReader.isBluetoothEnabled() -> {
                addCoinLog("Auto connect skipped: Bluetooth disabled")
                refreshCoinReaderUi()
                return
            }
        }

        val coinDevices = coinReader.pairedDevices().filter { it.isPhotoTagsCoin }
        if (coinDevices.isEmpty()) {
            coinConnectionState = CoinConnectionState.NOT_PAIRED
            addCoinLog("Auto connect skipped: PhotoTags-Coin is not paired")
            refreshCoinReaderUi()
            return
        }
        if (coinSelectedDeviceAddress == null) {
            if (coinDevices.size == 1) {
                coinSelectedDeviceAddress = coinDevices.first().address
            } else {
                addCoinLog("Auto connect paused: select one PhotoTags-Coin device")
                refreshCoinReaderUi()
                return
            }
        }
        if (coinCanConnect()) {
            addCoinLog("Auto connect starting")
            connectCoinReader()
        } else {
            refreshCoinReaderUi()
        }
    }

    private fun selectSingleCoinReaderIfAvailable() {
        if (coinSelectedDeviceAddress != null || !coinReader.hasConnectPermission() || !coinReader.isBluetoothEnabled()) return
        val coinDevices = coinReader.pairedDevices().filter { it.isPhotoTagsCoin }
        if (coinDevices.size == 1) {
            coinSelectedDeviceAddress = coinDevices.first().address
            updateCoinBaseState()
        }
    }

    private fun connectCoinReader() {
        val address = coinSelectedDeviceAddress
        if (address == null) {
            coinConnectionState = CoinConnectionState.NOT_PAIRED
            addCoinLog("Select a paired PhotoTags-Coin device first")
            refreshCoinReaderUi()
            return
        }
        val selected = coinReader.pairedDevices().firstOrNull { it.address == address }
        if (selected?.isPhotoTagsCoin != true) {
            coinConnectionState = CoinConnectionState.NOT_PAIRED
            addCoinLog("Refused to connect: selected device is not exactly PhotoTags-Coin")
            refreshCoinReaderUi()
            return
        }
        addCoinLog("Connecting to PhotoTags-Coin")
        coinReader.connect(address)
        refreshCoinReaderUi()
    }

    private fun updateCoinBaseState() {
        if (!::coinReader.isInitialized) return
        if (coinConnectionState == CoinConnectionState.CONNECTED || coinConnectionState == CoinConnectionState.CONNECTING) return
        coinConnectionState = coinReader.statusFor(coinSelectedDeviceAddress)
    }

    private fun handleCoinReaderEvent(event: BluetoothCoinEvent) {
        when (event) {
            is BluetoothCoinEvent.StateChanged -> {
                coinConnectionState = event.state
                val detail = event.detail?.let { ": $it" }.orEmpty()
                addCoinLog("${event.state.label}$detail")
                if (event.state == CoinConnectionState.CONNECTION_FAILED || event.state == CoinConnectionState.CONNECTION_LOST) {
                    coinDiagnosticError = event.detail ?: event.state.label
                } else if (event.state == CoinConnectionState.CONNECTED) {
                    coinReader.sendCommand(BluetoothCoinReader.STATUS_COMMAND)
                }
            }
            is BluetoothCoinEvent.CommandSent -> addCoinLog("${event.command} command sent")
            is BluetoothCoinEvent.ReceivedLine -> handleCoinMessage(event.raw, event.parsed)
        }
        refreshCoinReaderUi()
    }

    private fun handleCoinMessage(raw: String, parsed: CoinReaderMessage) {
        coinLastRawMessage = raw.ifBlank { "(blank line)" }
        if (raw.isNotBlank()) addCoinLog("RX: $raw")
        when (parsed) {
            CoinReaderMessage.Blank -> addCoinLog("Blank line ignored")
            is CoinReaderMessage.Coin -> {
                coinParsedValue = parsed.value
                coinEsp32Total = parsed.total
                coinDiagnosticError = "None"
                addCoinLog("Parsed coin: PHP ${parsed.value}")
                if (licenseState.licensed && coinReaderPaymentEnabled) {
                    addCoinCredit(parsed.value * 100, "Coin inserted")
                    applyCoinCreditToActivePayment()
                } else {
                    addCoinLog("Coin ignored: coin payment is not enabled")
                }
                if (isCoinDiagnosticVisible()) {
                    coinLocalTestTotal += parsed.value
                    coinValidEventCount += 1
                    addCoinLog("Local test total: PHP $coinLocalTestTotal")
                    if (coinLocalTestTotal != parsed.total) {
                        addCoinLog("Total mismatch: local PHP $coinLocalTestTotal, ESP32 PHP ${parsed.total}")
                    }
                }
            }
            is CoinReaderMessage.Status -> {
                coinEsp32Total = parsed.total
                coinDiagnosticError = "None"
                addCoinLog("ESP32 status total: PHP ${parsed.total}")
            }
            is CoinReaderMessage.Reset -> {
                coinEsp32Total = parsed.total
                coinLocalTestTotal = 0
                coinValidEventCount = 0
                coinParsedValue = null
                coinDiagnosticError = "None"
                addCoinLog("ESP32 reset total: PHP ${parsed.total}")
            }
            is CoinReaderMessage.DeviceError -> {
                coinDiagnosticError = buildString {
                    append(parsed.message)
                    parsed.pulses?.let { append(" pulses=$it") }
                }
                addCoinLog("ESP32 error: $coinDiagnosticError")
            }
            is CoinReaderMessage.Invalid -> {
                coinDiagnosticError = parsed.reason
                addCoinLog(parsed.reason)
            }
            is CoinReaderMessage.Unsupported -> {
                coinDiagnosticError = "Unsupported message type: ${parsed.type}"
                addCoinLog(coinDiagnosticError)
            }
        }
    }

    private fun isCoinDiagnosticVisible(): Boolean =
        coinDialog?.isShowing == true || (isAdmin && adminTab == AdminTab.COIN_READER)

    private fun applyCoinCreditToActivePayment() {
        val target = coinPaymentTarget ?: return
        if (screenState != ScreenState.COIN_PAYMENT && screenState != ScreenState.PAYMENT_METHOD) return
        if (coinPaymentCompleting) return
        spendCoinCreditForPayment()
        val remaining = (coinPaymentRequiredCentavos - coinPaymentPaidCentavos).coerceAtLeast(0)
        addCoinLog("Coin payment paid: ${formatPhpCentavos(coinPaymentPaidCentavos)}; remaining ${formatPhpCentavos(remaining)}")
        if (coinPaymentPaidCentavos >= coinPaymentRequiredCentavos) {
            completeCoinPayment(target)
        } else {
            refreshCoinReaderUi()
        }
    }

    private fun addCoinLog(message: String) {
        val stamp = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())
        coinDiagnosticLog.addLast("[$stamp] $message")
        while (coinDiagnosticLog.size > COIN_LOG_LIMIT) {
            coinDiagnosticLog.removeFirst()
        }
    }

    private fun showAppDebugLogs() {
        val details = AppDebugLog.read()
        val detailsView = TextView(this).apply {
            text = details
            textSize = 12f
            setTextColor(COLOR_TEXT)
            setTextIsSelectable(true)
            setPadding(dp(20), dp(12), dp(20), dp(12))
        }
        AlertDialog.Builder(this)
            .setTitle("App Debug Logs")
            .setView(ScrollView(this).apply { addView(detailsView) })
            .setPositiveButton("Copy") { _, _ ->
                val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                clipboard.setPrimaryClip(ClipData.newPlainText("PhotoTags app debug log", details))
                showStatusMessage("App debug logs copied", false)
            }
            .setNeutralButton("Clear") { _, _ ->
                AppDebugLog.clear()
                showStatusMessage("App debug logs cleared", false)
            }
            .setNegativeButton("Close", null)
            .show()
    }

    private fun hasAcceptedPolicies(): Boolean =
        getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(PREF_ACCEPTED_POLICY_VERSION, null) == POLICY_VERSION

    private fun savePolicyAcceptance() {
        getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putString(PREF_ACCEPTED_POLICY_VERSION, POLICY_VERSION)
            .apply()
    }

    private fun showPolicyConsentDialog() {
        val agreeCheck = CheckBox(this).apply {
            text = "I have read and agree to the Privacy Policy and Use Policy"
            textSize = 14f
            setTextColor(COLOR_TEXT)
            buttonTintList = ColorStateList(
                arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
                intArrayOf(COLOR_ACCENT, COLOR_MUTED),
            )
            setPadding(0, dp(10), 0, 0)
        }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(10), dp(18), 0)
            addView(policyTextView("PhotoTags Privacy Policy\n\n$PRIVACY_POLICY_TEXT\n\nPhotoTags Use Policy\n\n$USE_POLICY_TEXT"))
            addView(agreeCheck)
        }
        val dialog = AlertDialog.Builder(this)
            .setTitle("PhotoTags policies")
            .setView(ScrollView(this).apply { addView(content) })
            .setPositiveButton("Proceed", null)
            .create()
        dialog.setCancelable(false)
        dialog.setOnShowListener {
            dialog.setCanceledOnTouchOutside(false)
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).apply {
                isEnabled = false
                setOnClickListener {
                    savePolicyAcceptance()
                    dialog.dismiss()
                    startKioskAfterPolicyGate()
                }
            }
            agreeCheck.setOnCheckedChangeListener { _, isChecked ->
                dialog.getButton(AlertDialog.BUTTON_POSITIVE).isEnabled = isChecked
            }
        }
        dialog.show()
    }

    private fun showPolicyDialog(title: String, policyText: String) {
        AlertDialog.Builder(this)
            .setTitle(title)
            .setView(ScrollView(this).apply {
                setPadding(dp(8), 0, dp(8), 0)
                addView(policyTextView(policyText))
            })
            .setPositiveButton("Close", null)
            .show()
    }

    private fun policyTextView(policyText: String): TextView =
        TextView(this).apply {
            text = policyText
            textSize = 14f
            setTextColor(COLOR_TEXT)
            setLineSpacing(dp(2).toFloat(), 1f)
            setPadding(dp(18), dp(14), dp(18), dp(14))
        }

    private fun enterImmersiveMode() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }

    private fun signedValue(value: Int): String = if (value > 0) "+$value" else value.toString()

    private fun signedInches(valueHundredths: Int): String {
        val sign = if (valueHundredths > 0) "+" else ""
        return String.format(Locale.US, "%s%.2f in", sign, valueHundredths / 100f)
    }

    private fun styleActionButton(button: Button, color: Int) {
        button.isAllCaps = false
        button.textSize = 16f
        button.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        button.includeFontPadding = false
        button.letterSpacing = 0f
        button.minWidth = 0
        button.minHeight = 0
        button.setPadding(dp(18), 0, dp(18), 0)
        button.setTextColor(Color.WHITE)
        button.background = premiumButtonBackground(color)
        button.elevation = dp(4).toFloat()
    }

    private fun styleSecondaryButton(button: Button, color: Int) {
        button.isAllCaps = false
        button.textSize = 15f
        button.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        button.includeFontPadding = false
        button.letterSpacing = 0f
        button.minWidth = 0
        button.minHeight = 0
        button.setPadding(dp(14), 0, dp(14), 0)
        button.setTextColor(color)
        button.background = premiumButtonBackground(COLOR_SURFACE, color, COLOR_RIPPLE_DARK)
        button.elevation = 0f
        button.compoundDrawableTintList = null
        button.setCompoundDrawablesWithIntrinsicBounds(0, 0, 0, 0)
    }

    private fun styleCameraCancelButton(button: Button) {
        button.isAllCaps = false
        button.textSize = 13f
        button.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        button.includeFontPadding = false
        button.letterSpacing = 0f
        button.minWidth = 0
        button.minHeight = 0
        button.setPadding(dp(12), 0, dp(12), 0)
        button.setTextColor(Color.WHITE)
        button.background = premiumButtonBackground(
            fillColor = Color.argb(178, 0, 0, 0),
            strokeColor = Color.argb(110, 255, 255, 255),
            rippleColor = COLOR_RIPPLE_LIGHT,
        )
        button.elevation = 0f
        button.compoundDrawableTintList = ColorStateList.valueOf(Color.WHITE)
        button.setCompoundDrawablesWithIntrinsicBounds(android.R.drawable.ic_menu_close_clear_cancel, 0, 0, 0)
        button.compoundDrawablePadding = dp(6)
    }

    private fun styleLandingStartButton(button: Button) {
        button.isAllCaps = false
        button.textSize = 20f
        button.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        button.includeFontPadding = false
        button.letterSpacing = 0f
        button.minWidth = 0
        button.minHeight = 0
        button.setPadding(dp(22), 0, dp(22), 0)
        button.setTextColor(Color.WHITE)
        button.background = premiumButtonBackground(
            fillColor = Color.argb(178, 0, 0, 0),
            strokeColor = Color.argb(135, 255, 255, 255),
            rippleColor = COLOR_RIPPLE_LIGHT,
        )
        button.elevation = dp(2).toFloat()
        button.compoundDrawableTintList = ColorStateList.valueOf(Color.WHITE)
        button.setCompoundDrawablesWithIntrinsicBounds(0, 0, android.R.drawable.ic_media_play, 0)
        button.compoundDrawablePadding = dp(12)
    }

    private fun styleLandingStartText(textView: TextView) {
        if (textView is Button) {
            textView.isAllCaps = false
            textView.minWidth = 0
            textView.minHeight = 0
        }
        textView.textSize = 31f
        textView.typeface = Typeface.create("sans-serif-black", Typeface.BOLD)
        textView.includeFontPadding = false
        textView.letterSpacing = 0f
        textView.gravity = Gravity.CENTER
        textView.setTextColor(Color.WHITE)
        textView.setShadowLayer(dp(3).toFloat(), 0f, dp(1).toFloat(), Color.BLACK)
        textView.setPadding(dp(14), 0, dp(14), 0)
        textView.background = premiumButtonBackground(
            fillColor = Color.TRANSPARENT,
            strokeColor = Color.WHITE,
            rippleColor = COLOR_RIPPLE_LIGHT,
        )
        textView.elevation = dp(2).toFloat()
        textView.isClickable = true
        textView.isFocusable = true
    }

    private fun styleReceiptFooterActionButton(button: Button) {
        button.isAllCaps = false
        button.textSize = 13f
        button.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        button.includeFontPadding = false
        button.letterSpacing = 0f
        button.minWidth = 0
        button.minHeight = 0
        button.setPadding(dp(12), 0, dp(12), 0)
        button.setTextColor(Color.WHITE)
        button.background = premiumButtonBackground(
            fillColor = Color.argb(178, 0, 0, 0),
            strokeColor = Color.argb(110, 255, 255, 255),
            rippleColor = COLOR_RIPPLE_LIGHT,
        )
        button.elevation = 0f
        button.compoundDrawableTintList = null
        button.setCompoundDrawablesWithIntrinsicBounds(0, 0, 0, 0)
    }

    private fun styleGalleryGlassButton(button: Button) {
        button.isAllCaps = false
        button.textSize = 13f
        button.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        button.includeFontPadding = false
        button.letterSpacing = 0f
        button.minWidth = 0
        button.minHeight = 0
        button.setPadding(dp(10), 0, dp(10), 0)
        button.setTextColor(Color.WHITE)
        button.background = premiumButtonBackground(
            fillColor = Color.argb(150, 0, 0, 0),
            strokeColor = Color.argb(118, 255, 255, 255),
            rippleColor = COLOR_RIPPLE_LIGHT,
        )
        button.elevation = 0f
        button.compoundDrawableTintList = null
        button.setCompoundDrawablesWithIntrinsicBounds(0, 0, 0, 0)
    }

    private fun styleDefaultFooter() {
        footerView.setBackgroundColor(Color.TRANSPARENT)
        footerView.elevation = 0f
        styleSecondaryButton(backButton, COLOR_MUTED)
    }

    private fun stylePhotoboothFooter() {
        footerView.setBackgroundColor(Color.TRANSPARENT)
        footerView.elevation = 0f
        styleCameraCancelButton(backButton)
    }

    private fun styleSignatureToolButton(button: Button, selected: Boolean, color: Int) {
        button.isAllCaps = false
        button.textSize = 14f
        button.typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        button.includeFontPadding = false
        button.letterSpacing = 0f
        button.minWidth = 0
        button.minHeight = 0
        button.setPadding(dp(10), 0, dp(10), 0)
        button.setTextColor(if (selected) Color.WHITE else color)
        button.background = premiumButtonBackground(
            fillColor = if (selected) COLOR_ACCENT else COLOR_SURFACE,
            strokeColor = if (selected) COLOR_ACCENT else COLOR_BORDER,
            rippleColor = if (selected) COLOR_RIPPLE_LIGHT else COLOR_RIPPLE_DARK,
        )
        button.elevation = if (selected) dp(3).toFloat() else 0f
    }

    private fun styleStickerButton(button: Button, color: Int) {
        button.isAllCaps = false
        button.textSize = 24f
        button.typeface = Typeface.DEFAULT_BOLD
        button.includeFontPadding = false
        button.letterSpacing = 0f
        button.minWidth = 0
        button.minHeight = 0
        button.setPadding(0, 0, 0, 0)
        button.setTextColor(color)
        button.background = premiumButtonBackground(
            fillColor = COLOR_SURFACE,
            strokeColor = Color.argb(170, Color.red(color), Color.green(color), Color.blue(color)),
            rippleColor = COLOR_RIPPLE_DARK,
        )
        button.elevation = dp(1).toFloat()
    }

    private fun primaryButtonBackground(): RippleDrawable = premiumButtonBackground(COLOR_PRINT)

    private fun premiumButtonBackground(
        fillColor: Int,
        strokeColor: Int? = null,
        rippleColor: Int = COLOR_RIPPLE_LIGHT,
    ): RippleDrawable {
        val content = StateListDrawable().apply {
            addState(
                intArrayOf(-android.R.attr.state_enabled),
                roundedDrawable(COLOR_DISABLED, 8, strokeColor),
            )
            addState(intArrayOf(), roundedDrawable(fillColor, 8, strokeColor))
        }
        return RippleDrawable(
            ColorStateList.valueOf(rippleColor),
            content,
            roundedDrawable(Color.WHITE, 8),
        )
    }

    private fun interactiveSurfaceBackground(fillColor: Int, strokeColor: Int): RippleDrawable =
        RippleDrawable(
            ColorStateList.valueOf(COLOR_RIPPLE_DARK),
            roundedDrawable(fillColor, 8, strokeColor),
            roundedDrawable(Color.WHITE, 8),
        )

    private fun roundedDrawable(color: Int, radiusDp: Int, strokeColor: Int? = null): GradientDrawable = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        setColor(color)
        cornerRadius = dp(radiusDp).toFloat()
        strokeColor?.let { setStroke(dp(1), it) }
    }

    private fun circleDrawable(color: Int): GradientDrawable = GradientDrawable().apply {
        shape = GradientDrawable.OVAL
        setColor(color)
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).roundToInt()

    private companion object {
        const val ADMIN_SCROLL_TAG = "admin_scroll"
        const val PHOTOBOOTH_DECOR_SCROLL_TAG = "photobooth_decor_scroll"
        const val LANDING_STEP = 0
        const val PHOTO_STEP = 1
        const val REVIEW_STEP = 2
        const val PHOTOBOOTH_SIGN_STEP = 3
        const val ID_FACE_STEP = 3
        const val RECEIPT_TEMPLATE_STEP = 1
        const val RECEIPT_PHOTO_STEP = -1
        const val RECEIPT_DECOR_STEP = 2
        const val PHOTOBOOTH_CAPTURE_VISIBLE_STEP = 1
        const val PHOTOBOOTH_EDIT_VISIBLE_STEP = 2
        const val PHOTOBOOTH_PRINT_VISIBLE_STEP = 3
        const val PHOTOBOOTH_QR_VISIBLE_STEP = 4
        const val PHOTOBOOTH_PHOTO_COUNT = 4
        const val MAX_RECEIPTBOOTH_CUSTOM_FRAMES = 4
        const val RECEIPTBOOTH_CANVAS_HEIGHT = 1052
        const val DEFAULT_RECEIPT_PRINT_BRIGHTNESS = 18
        const val MIN_RECEIPT_PRINT_BRIGHTNESS = -40
        const val MAX_RECEIPT_PRINT_BRIGHTNESS = 80
        const val DEFAULT_RECEIPT_PRINT_DARKNESS = 0
        const val MIN_RECEIPT_PRINT_DARKNESS = -60
        const val MAX_RECEIPT_PRINT_DARKNESS = 60
        const val DEFAULT_EPSON_HORIZONTAL_OFFSET_HUNDREDTHS = 0
        const val DEFAULT_EPSON_VERTICAL_OFFSET_HUNDREDTHS = 0
        const val DEFAULT_EPSON_BORDERLESS_ENABLED = true
        const val MIN_EPSON_OFFSET_HUNDREDTHS = -50
        const val MAX_EPSON_OFFSET_HUNDREDTHS = 50
        const val RECEIPT_DITHER_THRESHOLD = 138f
        const val RECEIPTBOOTH_UNDO_LIMIT = 30
        const val PORTRAIT_TEMPLATE_COLLAPSED_COUNT = 2
        const val PORTRAIT_CUTE_ICON_COLLAPSED_COUNT = 10
        const val PHOTOBOOTH_INTERMISSION_MS = 900L
        const val PHOTOBOOTH_AUTO_PRINT_DELAY_MS = 5_000L
        const val PRINTING_SCREEN_DURATION_MS = 7_000L
        const val CAPTURE_FILE_RETENTION_MS = 24L * 60L * 60L * 1_000L
        const val PREVIEW_LAYOUT_DPI = 72
        const val PRINT_LAYOUT_DPI = 300
        const val COMPOSITION_SOURCE_MAX_SIZE = 1600
        const val PREVIEW_MAX_WIDTH = 1000
        const val PREVIEW_MAX_HEIGHT = 1000
        const val DEFAULT_LANDING_BACKGROUND_OVERLAY_PERCENT = 54
        const val MIN_LANDING_BACKGROUND_OVERLAY_PERCENT = 0
        const val MAX_LANDING_BACKGROUND_OVERLAY_PERCENT = 90
        const val DEFAULT_CAMERA_TIMER_SECONDS = 3
        const val DEFAULT_SESSION_RETAKE_RETRY_LIMIT = 1
        const val MAX_SESSION_RETAKE_RETRIES = 5
        const val QUICK_SETUP_STEP_COUNT = 4
        const val DEFAULT_ADMIN_PIN = "123456"
        const val ADMIN_PIN_LENGTH = 6
        const val ADMIN_SECURITY_SALT = "phototags_admin_security_v1"
        const val CAMERA_PREVIEW_WARMUP_MS = 700L
        const val THANK_YOU_TIMEOUT_MS = 3_000L
        const val THANK_YOU_DOWNLOAD_TIMEOUT_MS = 30_000L
        const val MAX_REPRINT_COPIES = 10
        const val MAX_VOUCHER_PRINTS = 999
        const val MAX_VOUCHER_BATCH_SIZE = 300
        const val RECEIPT_DESIGN_WIDTH = 809
        const val RECEIPT_DESIGN_HEIGHT = 1942
        const val REPRINT_INITIALIZING_ANIMATION_MS = 3_000L
        const val ADMIN_REVEAL_PRESS_MS = 5_000L
        const val HEADER_VISIBILITY_PRESS_MS = 5_000L
        const val TOOLS_TAB_UNLOCK_TAPS = 15
        const val WEBSITE_BASE_URL = "https://www.phototags.app"
        const val PHOTO_DOWNLOAD_UPLOAD_ENDPOINT = "$WEBSITE_BASE_URL/api/upload"
        const val PHOTO_DOWNLOAD_CONTENT_TYPE = "image/jpeg"
        const val PHOTO_DOWNLOAD_GIF_CONTENT_TYPE = "image/gif"
        const val PHOTO_DOWNLOAD_JPEG_QUALITY = 92
        const val ANIMATED_GIF_MAX_EDGE = 320
        const val ANIMATED_GIF_SOURCE_MAX_EDGE = 640
        const val ANIMATED_GIF_RECEIPT_COMPOSE_WIDTH = 320
        const val ANIMATED_GIF_RECEIPT_MAX_EDGE = 480
        const val ANIMATED_GIF_FRAME_DELAY_MS = 850L
        const val MAX_ANIMATED_GIF_FRAMES = 4
        const val PHOTO_DOWNLOAD_CONNECT_TIMEOUT_MS = 15_000
        const val PHOTO_DOWNLOAD_READ_TIMEOUT_MS = 30_000
        const val LICENSE_BASE_URL = WEBSITE_BASE_URL
        const val LICENSE_ACTIVATION_URL = "$LICENSE_BASE_URL/activate"
        const val LICENSE_REGISTER_ENDPOINT = "$LICENSE_BASE_URL/api/device/register"
        const val LICENSE_ACTIVATE_ENDPOINT = "$LICENSE_BASE_URL/api/license/activate"
        const val LICENSE_CHECK_ENDPOINT = "$LICENSE_BASE_URL/api/license/check"
        const val BUSINESS_PAIR_ENDPOINT = "$LICENSE_BASE_URL/api/device/pair"
        const val TRANSACTION_SYNC_ENDPOINT = "$LICENSE_BASE_URL/api/devices/transactions/sync"
        const val LICENSE_CONNECT_TIMEOUT_MS = 12_000
        const val LICENSE_READ_TIMEOUT_MS = 18_000
        const val LICENSE_ACTIVATION_POLL_INTERVAL_MS = 4_000L
        const val LICENSE_ACTIVATION_POLL_TIMEOUT_MS = 90_000L
        const val LICENSE_RESUME_REFRESH_INTERVAL_MS = 10_000L
        const val LICENSE_DEVICE_ID_LENGTH = 10
        const val DEFAULT_PHOTOBOOTH_PRICE_CENTAVOS = 15_000
        const val DEFAULT_ID_PHOTO_PRICE_CENTAVOS = 15_000
        const val DEFAULT_REPRINT_PRICE_CENTAVOS = 5_000
        const val DEFAULT_RECEIPTBOOTH_PRICE_CENTAVOS = 5_000
        const val DEFAULT_NEWSPAPER_PRICE_CENTAVOS = 15_000
        const val MIN_PAYMENT_CENTAVOS = 0
        const val MAX_PAYMENT_CENTAVOS = 999_900
        const val APP_UPDATE_INFO_URL = "$WEBSITE_BASE_URL/version.json"
        const val APP_UPDATE_APK_URL = "$WEBSITE_BASE_URL/PhotoTags.apk"
        const val APP_UPDATE_CONNECT_TIMEOUT_MS = 5_000
        const val APP_UPDATE_READ_TIMEOUT_MS = 8_000
        const val PRINTER_LOG_REFRESH_MS = 500L
        const val COIN_LOG_LIMIT = 120
        val LOCAL_PHOTO_DATE_FORMAT = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val LOCAL_PHOTO_FILE_FORMAT = SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.US)

        const val POLICY_VERSION = "2026-09-07"
        const val PREFS_NAME = "phototags_print_settings"
        const val PREF_ACCEPTED_POLICY_VERSION = "accepted_policy_version"
        const val PREF_KIOSK_MODE = "kiosk_mode"
        const val PREF_VISIBLE_CUSTOMER_MODES = "visible_customer_modes"
        const val PREF_MODE_PRINTER_PROFILES = "mode_printer_profiles_v1"
        const val PREF_NEWSPAPER_DEFAULT_TEMPLATE = "newspaper_default_template_v1"
        const val PREF_ACTIVE_PRINTER = "active_printer"
        const val PREF_IMAGE_MODE = "image_mode"
        const val PREF_PAPER_SIZE = "paper_size"
        const val PREF_SESSION_ORIENTATION = "session_orientation"
        const val PREF_PRINT_ORIENTATION = "print_orientation"
        const val PREF_MEDIA_TYPE = "media_type"
        const val PREF_PHOTO_PRINT_SPEED = "photo_print_speed"
        const val PREF_EPSON_HORIZONTAL_OFFSET_HUNDREDTHS = "epson_horizontal_offset_hundredths"
        const val PREF_EPSON_VERTICAL_OFFSET_HUNDREDTHS = "epson_vertical_offset_hundredths"
        const val PREF_EPSON_BORDERLESS_ENABLED = "epson_borderless_enabled"
        const val PREF_BRIGHTNESS = "color_brightness"
        const val PREF_VIBRANCE = "color_vibrance"
        const val PREF_CONTRAST = "color_contrast"
        const val PREF_CAMERA_SOURCE = "camera_source"
        const val PREF_BOOTH_MIRROR_MODE = "booth_mirror_mode"
        const val PREF_CAMERA_TIMER = "camera_timer_seconds"
        const val PREF_SESSION_RETAKE_RETRY_LIMIT = "session_retake_retry_limit"
        const val PREF_BOOTH_DECOR_PAGE_ENABLED = "booth_decor_page_enabled"
        const val PREF_SHOW_MAIN_REPRINT_BUTTON = "show_main_reprint_button"
        const val PREF_SHOW_ADMIN_BUTTON_ON_MAIN_PAGE = "show_admin_button_on_main_page"
        const val PREF_SHOW_HEADER_ON_MAIN_PAGE = "show_header_on_main_page"
        const val PREF_REQUIRE_ADMIN_PIN = "require_admin_pin"
        const val PREF_ID_PHOTO_SHOW_GALLERY_SELECT = "id_photo_show_gallery_select"
        const val PREF_ADMIN_PIN_HASH = "admin_pin_hash"
        const val PREF_ADMIN_RECOVERY_HASH = "admin_recovery_hash"
        const val PREF_ADMIN_RECOVERY_PENDING_CODE = "admin_recovery_pending_code"
        const val PREF_LANDING_BUSINESS_NAME = "landing_business_name"
        const val PREF_RECEIPTBOOTH_USE_BRANDING_NAME = "receiptbooth_use_branding_name"
        const val PREF_NEWSPAPER_USE_BRANDING_NAME = "newspaper_use_branding_name"
        const val PREF_LANDING_TAGLINE = "landing_tagline"
        const val PREF_LANDING_BUSINESS_NAME_COLOR = "landing_business_name_color"
        const val PREF_LANDING_TAGLINE_COLOR = "landing_tagline_color"
        const val PREF_LANDING_BACKGROUND = "landing_background"
        const val PREF_LANDING_BACKGROUND_OVERLAY_PERCENT = "landing_background_overlay_percent"
        const val PREF_LANDING_LOGO = "landing_logo"
        const val PREF_PHOTOBOOTH_AUTO_PRINT = "photobooth_auto_print"
        const val PREF_PHOTOBOOTH_LOCK_ADMIN_TEMPLATE = "photobooth_lock_admin_template"
        const val PREF_PHOTOBOOTH_SIGNING_ENABLED = "photobooth_signing_enabled"
        const val PREF_PHOTOBOOTH_DOWNLOAD_QR_ENABLED = "photobooth_download_qr_enabled"
        const val PREF_VISIBLE_BOOTH_TEMPLATES = "visible_booth_templates"
        const val PREF_VISIBLE_PHOTOBOOTH_STICKER_GROUPS = "visible_photobooth_sticker_groups"
        const val PREF_CUTE_EYE_STICKERS_INTRODUCED = "cute_eye_stickers_introduced"
        const val PREF_HALLOWEEN_STICKERS_INTRODUCED = "halloween_stickers_introduced"
        const val PREF_BOOTH_TEMPLATE = "booth_template"
        const val PREF_CUSTOM_TEMPLATE_BACKGROUND = "custom_template_background"
        const val PREF_CUSTOM_TEMPLATE_BACKGROUND_TEMPLATE = "custom_template_background_template"
        const val PREF_CUSTOM_TEMPLATE_FRAMES = "custom_template_frames"
        const val PREF_CUSTOM_TEMPLATE_BACKGROUND_PLACEMENT = "custom_template_background_placement"
        const val PREF_CUSTOM_TEMPLATE_BACKGROUND_IN_FRONT = "custom_template_background_in_front"
        const val PREF_CUSTOM_TEMPLATE_STICKERS = "custom_template_stickers"
        const val PREF_RECEIPTBOOTH_TEMPLATE = "receiptbooth_template"
        const val PREF_RECEIPTBOOTH_LOCK_ADMIN_TEMPLATE = "receiptbooth_lock_admin_template"
        const val PREF_RECEIPTBOOTH_CUSTOM_BACKGROUND = "receiptbooth_custom_background"
        const val PREF_RECEIPTBOOTH_CUSTOM_BACKGROUND_DESIGN = "receiptbooth_custom_background_design"
        const val PREF_RECEIPTBOOTH_CUSTOM_FRAMES = "receiptbooth_custom_frames"
        const val PREF_RECEIPTBOOTH_CUSTOM_BACKGROUND_PLACEMENT = "receiptbooth_custom_background_placement"
        const val PREF_RECEIPTBOOTH_CUSTOM_BACKGROUND_IN_FRONT = "receiptbooth_custom_background_in_front"
        const val PREF_RECEIPTBOOTH_CUSTOM_STICKERS = "receiptbooth_custom_stickers"
        const val PREF_RECEIPTBOOTH_CUSTOM_TEXT_COLOR = "receiptbooth_custom_text_color"
        const val PREF_RECEIPTBOOTH_TEMPLATE_TEXT_OVERRIDES = "receiptbooth_template_text_overrides"
        const val PREF_RECEIPTBOOTH_MAX_PRINT_COPIES = "receiptbooth_max_print_copies"
        const val PREF_RECEIPT_PRINT_BRIGHTNESS = "receipt_print_brightness"
        const val PREF_RECEIPT_PRINT_DARKNESS = "receipt_print_darkness"
        const val PREF_COIN_AUTO_CONNECT = "coin_auto_connect"
        const val PREF_LICENSE_DEVICE_ID = "license_device_id"
        const val PREF_LICENSE_KEY = "license_key"
        const val PREF_LICENSE_STATUS = "license_status"
        const val PREF_LICENSED = "licensed"
        const val PREF_LICENSE_ID = "license_id"
        const val PREF_LICENSE_PLAN = "license_plan"
        const val PREF_LICENSE_EXPIRES_AT = "license_expires_at"
        const val PREF_LICENSE_TRIAL_STARTED_AT = "license_trial_started_at"
        const val PREF_LICENSE_TRIAL_ENDS_AT = "license_trial_ends_at"
        const val PREF_LICENSE_SERVER_TIME = "license_server_time"
        const val PREF_BUSINESS_PAIR_STATUS = "business_pair_status"
        const val PREF_BUSINESS_ID = "business_id"
        const val PREF_BUSINESS_NAME = "business_name"
        const val PREF_BUSINESS_PAYMENT_ENABLED = "business_payment_enabled"
        const val PREF_BUSINESS_QRPH_ENABLED = "business_qrph_enabled"
        const val PREF_BUSINESS_PAIRED_AT = "business_paired_at"
        const val PREF_PHOTOBOOTH_PRINT_PRICE_CENTAVOS = "photobooth_print_price_centavos"
        const val PREF_ID_PHOTO_PRINT_PRICE_CENTAVOS = "id_photo_print_price_centavos"
        const val PREF_REPRINT_PRICE_CENTAVOS = "reprint_price_centavos"
        const val PREF_RECEIPTBOOTH_PRINT_PRICE_CENTAVOS = "receiptbooth_print_price_centavos"
        const val PREF_NEWSPAPER_PRINT_PRICE_CENTAVOS = "newspaper_print_price_centavos"
        const val PREF_RECEIPTBOOTH_TEMPLATE_PRICE_PREFIX = "receiptbooth_template_price_centavos_"
        const val PREF_ALLOW_FREE_PRINTING_WHEN_UNPAIRED = "allow_free_printing_when_unpaired"
        const val PREF_COIN_READER_PAYMENT_ENABLED = "coin_reader_payment_enabled"
        const val PREF_COIN_CREDIT_BALANCE_CENTAVOS = "coin_credit_balance_centavos"
        const val PREF_VOUCHER_PAYMENT_ENABLED = "voucher_payment_enabled"
        const val PREF_VOUCHER_PAYMENT_AMOUNT_LABEL_VISIBLE = "voucher_payment_amount_label_visible"
        const val PREF_VOUCHER_CODES = "voucher_codes"
        const val TRANSACTION_DB_NAME = "phototags_transactions.db"
        const val TRANSACTION_DB_VERSION = 3
        const val TRANSACTION_STATUS_COMPLETED = "completed"
        const val TRANSACTION_STATUS_FAILED = "failed"
        const val TRANSACTION_METHOD_COIN = "coin"
        const val TRANSACTION_METHOD_VOUCHER = "voucher"
        const val TRANSACTION_SYNC_PENDING = "pending"
        const val TRANSACTION_SYNC_SYNCED = "synced"
        const val TRANSACTION_SYNC_FAILED = "failed"
        const val TRANSACTION_SYNC_BATCH_LIMIT = 50
        const val TRANSACTION_SYNC_MIN_INTERVAL_MS = 60_000L
        val CAMERA_TIMER_OPTIONS = intArrayOf(3, 5, 10)
        val SESSION_RETAKE_RETRY_OPTIONS = intArrayOf(0, 1, 2, 3, 4, 5)
        val QUICK_SETUP_MODES = setOf(KioskMode.PHOTOBOOTH, KioskMode.ID_PHOTO, KioskMode.RECEIPTBOOTH, KioskMode.NEWSPAPER)
        val SIGNATURE_COLORS = intArrayOf(Color.WHITE, Color.BLACK, Color.rgb(255, 67, 135))
        val SIGNATURE_COLOR_LABELS = arrayOf("White", "Black", "Pink")
        val RECEIPT_TEXT_COLORS = intArrayOf(
            Color.BLACK,
            Color.WHITE,
            Color.rgb(16, 167, 121),
            Color.rgb(240, 68, 120),
            Color.rgb(53, 104, 255),
        )
        val SIGNATURE_STICKER_COLORS = intArrayOf(
            Color.rgb(255, 68, 120),
            Color.rgb(255, 159, 28),
            Color.rgb(30, 205, 151),
            Color.rgb(45, 125, 255),
            Color.rgb(166, 92, 255),
            Color.rgb(255, 214, 10),
            Color.rgb(0, 194, 255),
            Color.rgb(255, 86, 220),
        )
        val CUTE_STICKER_OPTIONS = listOf(
            PhotoboothImageStickerOption("Christmas Ornament", R.drawable.sticker_cute_christmas_ornament),
            PhotoboothImageStickerOption("Christmas Stocking", R.drawable.sticker_cute_christmas_stocking),
            PhotoboothImageStickerOption("Penguin", R.drawable.sticker_cute_penguin),
            PhotoboothImageStickerOption("Hot Cocoa", R.drawable.sticker_cute_cocoa),
            PhotoboothImageStickerOption("Gift Box", R.drawable.sticker_cute_gift),
            PhotoboothImageStickerOption("Christmas Tree", R.drawable.sticker_cute_christmas_tree),
            PhotoboothImageStickerOption("Gingerbread", R.drawable.sticker_cute_gingerbread),
            PhotoboothImageStickerOption("Santa", R.drawable.sticker_cute_santa),
            PhotoboothImageStickerOption("Reindeer", R.drawable.sticker_cute_reindeer),
            PhotoboothImageStickerOption("Snowman", R.drawable.sticker_cute_snowman),
            PhotoboothImageStickerOption("Sugar Skull", R.drawable.sticker_cute_sugar_skull),
            PhotoboothImageStickerOption("Spider", R.drawable.sticker_cute_spider),
            PhotoboothImageStickerOption("Candy Corn", R.drawable.sticker_cute_candy_corn),
            PhotoboothImageStickerOption("Haunted House", R.drawable.sticker_cute_haunted_house),
            PhotoboothImageStickerOption("Witch Hat", R.drawable.sticker_cute_witch_hat),
            PhotoboothImageStickerOption("Ghost", R.drawable.sticker_cute_ghost),
            PhotoboothImageStickerOption("Bat", R.drawable.sticker_cute_bat),
            PhotoboothImageStickerOption("Cauldron", R.drawable.sticker_cute_cauldron),
            PhotoboothImageStickerOption("Pumpkin", R.drawable.sticker_cute_pumpkin),
            PhotoboothImageStickerOption("Black Cat", R.drawable.sticker_cute_black_cat),
            PhotoboothImageStickerOption("Red Ankylosaurus", R.drawable.sticker_cute_red_ankylosaurus),
            PhotoboothImageStickerOption("Hatching Dino", R.drawable.sticker_cute_hatching_dino),
            PhotoboothImageStickerOption("Orange Stegosaurus", R.drawable.sticker_cute_orange_stegosaurus),
            PhotoboothImageStickerOption("Paw Stack", R.drawable.sticker_cute_paw_stack),
            PhotoboothImageStickerOption("Pterodactyl", R.drawable.sticker_cute_pterodactyl),
            PhotoboothImageStickerOption("Blue Brontosaurus", R.drawable.sticker_cute_blue_brontosaurus),
            PhotoboothImageStickerOption("Ice Cream Cone", R.drawable.sticker_cute_ice_cream_cone),
            PhotoboothImageStickerOption("Mint Triceratops", R.drawable.sticker_cute_mint_triceratops),
            PhotoboothImageStickerOption("Green T-Rex", R.drawable.sticker_cute_green_trex),
            PhotoboothImageStickerOption("Puzzle Pair", R.drawable.sticker_cute_puzzle_pair),
            PhotoboothImageStickerOption("Star Pair", R.drawable.sticker_cute_star_pair),
            PhotoboothImageStickerOption("Coffee Pair", R.drawable.sticker_cute_coffee_pair),
            PhotoboothImageStickerOption("Party Popper", R.drawable.sticker_cute_party_popper),
            PhotoboothImageStickerOption("Avocado Pair", R.drawable.sticker_cute_avocado_pair),
            PhotoboothImageStickerOption("Friendship Bracelets", R.drawable.sticker_cute_friendship_bracelets),
            PhotoboothImageStickerOption("Party Hat", R.drawable.sticker_cute_party_hat),
            PhotoboothImageStickerOption("Rocket", R.drawable.sticker_cute_rocket),
            PhotoboothImageStickerOption("Masquerade Mask", R.drawable.sticker_cute_masquerade_mask),
            PhotoboothImageStickerOption("Champagne Glasses", R.drawable.sticker_cute_champagne_glasses),
            PhotoboothImageStickerOption("Disco Ball", R.drawable.sticker_cute_disco_ball),
            PhotoboothImageStickerOption("Midnight Clock", R.drawable.sticker_cute_midnight_clock),
            PhotoboothImageStickerOption("Champagne Bottle", R.drawable.sticker_cute_champagne_bottle),
            PhotoboothImageStickerOption("Chocolate Strawberry", R.drawable.sticker_cute_chocolate_strawberry),
            PhotoboothImageStickerOption("Heart Bouquet", R.drawable.sticker_cute_heart_bouquet),
            PhotoboothImageStickerOption("Love Bear", R.drawable.sticker_cute_love_bear),
            PhotoboothImageStickerOption("Heart Locks", R.drawable.sticker_cute_heart_locks),
            PhotoboothImageStickerOption("Love Letter", R.drawable.sticker_cute_love_letter),
            PhotoboothImageStickerOption("Lovebirds", R.drawable.sticker_cute_lovebirds),
            PhotoboothImageStickerOption("Arrow Heart", R.drawable.sticker_cute_arrow_heart),
            PhotoboothImageStickerOption("Hugging Hearts", R.drawable.sticker_cute_hugging_hearts),
        )
        val HAT_STICKER_OPTIONS = listOf(
            PhotoboothImageStickerOption("Rainbow Party Hat", R.drawable.sticker_hat_01_rainbow_party),
            PhotoboothImageStickerOption("Royal Crown", R.drawable.sticker_hat_02_royal_crown),
            PhotoboothImageStickerOption("Circus Top Hat", R.drawable.sticker_hat_03_circus_top_hat),
            PhotoboothImageStickerOption("Pink Cowboy Hat", R.drawable.sticker_hat_04_pink_cowboy),
            PhotoboothImageStickerOption("Moon Wizard Hat", R.drawable.sticker_hat_05_moon_wizard),
            PhotoboothImageStickerOption("Pirate Tricorne", R.drawable.sticker_hat_06_pirate_tricorne),
            PhotoboothImageStickerOption("Smiley Bucket Hat", R.drawable.sticker_hat_07_smiley_bucket),
            PhotoboothImageStickerOption("Disco Bow", R.drawable.sticker_hat_08_disco_bow),
            PhotoboothImageStickerOption("Graduation Cap", R.drawable.sticker_hat_09_graduation_cap),
            PhotoboothImageStickerOption("Hibiscus Crown", R.drawable.sticker_hat_10_hibiscus_crown),
        )
        val WIG_STICKER_OPTIONS = listOf(
            PhotoboothImageStickerOption("Pink Curls", R.drawable.sticker_wig_01_pink_curls),
            PhotoboothImageStickerOption("Lavender Space Buns", R.drawable.sticker_wig_02_lavender_space_buns),
            PhotoboothImageStickerOption("Blue Anime Wig", R.drawable.sticker_wig_03_blue_anime),
            PhotoboothImageStickerOption("Rainbow Afro", R.drawable.sticker_wig_04_rainbow_afro),
            PhotoboothImageStickerOption("Teal Bob", R.drawable.sticker_wig_05_teal_bob),
            PhotoboothImageStickerOption("Violet Retro Wig", R.drawable.sticker_wig_06_violet_retro),
            PhotoboothImageStickerOption("Copper Waves", R.drawable.sticker_wig_07_copper_waves),
            PhotoboothImageStickerOption("Mint Pigtails", R.drawable.sticker_wig_08_mint_pigtails),
            PhotoboothImageStickerOption("Silver Pixie", R.drawable.sticker_wig_09_silver_pixie),
            PhotoboothImageStickerOption("Pink Mohawk", R.drawable.sticker_wig_10_pink_mohawk),
        )
        val CUTE_GREETING_STICKER_OPTIONS = listOf(
            PhotoboothImageStickerOption("Friends Photo 01", R.drawable.sticker_greeting_friends_photo_01),
            PhotoboothImageStickerOption("Friends Photo 02", R.drawable.sticker_greeting_friends_photo_02),
            PhotoboothImageStickerOption("Friends Photo 03", R.drawable.sticker_greeting_friends_photo_03),
            PhotoboothImageStickerOption("Friends Photo 04", R.drawable.sticker_greeting_friends_photo_04),
            PhotoboothImageStickerOption("Friends Photo 05", R.drawable.sticker_greeting_friends_photo_05),
            PhotoboothImageStickerOption("Friends Photo 06", R.drawable.sticker_greeting_friends_photo_06),
            PhotoboothImageStickerOption("Friends Photo 07", R.drawable.sticker_greeting_friends_photo_07),
            PhotoboothImageStickerOption("Friends Photo 08", R.drawable.sticker_greeting_friends_photo_08),
            PhotoboothImageStickerOption("Halloween 01", R.drawable.sticker_greeting_halloween_01),
            PhotoboothImageStickerOption("Halloween 02", R.drawable.sticker_greeting_halloween_02),
            PhotoboothImageStickerOption("Halloween 03", R.drawable.sticker_greeting_halloween_03),
            PhotoboothImageStickerOption("Halloween 04", R.drawable.sticker_greeting_halloween_04),
            PhotoboothImageStickerOption("Halloween 05", R.drawable.sticker_greeting_halloween_05),
            PhotoboothImageStickerOption("Halloween 06", R.drawable.sticker_greeting_halloween_06),
            PhotoboothImageStickerOption("Halloween 07", R.drawable.sticker_greeting_halloween_07),
            PhotoboothImageStickerOption("Halloween 08", R.drawable.sticker_greeting_halloween_08),
            PhotoboothImageStickerOption("Love 01", R.drawable.sticker_greeting_love_01),
            PhotoboothImageStickerOption("Love 02", R.drawable.sticker_greeting_love_02),
            PhotoboothImageStickerOption("Love 03", R.drawable.sticker_greeting_love_03),
            PhotoboothImageStickerOption("Love 04", R.drawable.sticker_greeting_love_04),
            PhotoboothImageStickerOption("Love 05", R.drawable.sticker_greeting_love_05),
            PhotoboothImageStickerOption("Love 06", R.drawable.sticker_greeting_love_06),
            PhotoboothImageStickerOption("Love 07", R.drawable.sticker_greeting_love_07),
            PhotoboothImageStickerOption("Love 08", R.drawable.sticker_greeting_love_08),
            PhotoboothImageStickerOption("New Year 01", R.drawable.sticker_greeting_new_year_01),
            PhotoboothImageStickerOption("New Year 02", R.drawable.sticker_greeting_new_year_02),
            PhotoboothImageStickerOption("New Year 03", R.drawable.sticker_greeting_new_year_03),
            PhotoboothImageStickerOption("New Year 04", R.drawable.sticker_greeting_new_year_04),
            PhotoboothImageStickerOption("New Year 05", R.drawable.sticker_greeting_new_year_05),
            PhotoboothImageStickerOption("New Year 06", R.drawable.sticker_greeting_new_year_06),
            PhotoboothImageStickerOption("New Year 07", R.drawable.sticker_greeting_new_year_07),
            PhotoboothImageStickerOption("New Year 08", R.drawable.sticker_greeting_new_year_08),
        )
        val MENTAL_HEALTH_STICKER_OPTIONS = listOf(
            PhotoboothImageStickerOption("Ask For Help", R.drawable.sticker_mental_ask_for_help),
            PhotoboothImageStickerOption("Be Kind To Your Mind", R.drawable.sticker_mental_be_kind_to_your_mind),
            PhotoboothImageStickerOption("Better Days Ahead", R.drawable.sticker_mental_better_days_ahead),
            PhotoboothImageStickerOption("Breathe", R.drawable.sticker_mental_breathe),
            PhotoboothImageStickerOption("Choose Yourself", R.drawable.sticker_mental_choose_yourself),
            PhotoboothImageStickerOption("End The Stigma", R.drawable.sticker_mental_end_the_stigma),
            PhotoboothImageStickerOption("Feel Your Feelings", R.drawable.sticker_mental_feel_your_feelings),
            PhotoboothImageStickerOption("Grow Through It", R.drawable.sticker_mental_grow_through_it),
            PhotoboothImageStickerOption("Healing Takes Time", R.drawable.sticker_mental_healing_takes_time),
            PhotoboothImageStickerOption("Its Okay To Rest", R.drawable.sticker_mental_its_okay_to_rest),
            PhotoboothImageStickerOption("Keep Going", R.drawable.sticker_mental_keep_going),
            PhotoboothImageStickerOption("Mental Health Matters", R.drawable.sticker_mental_mental_health_matters),
            PhotoboothImageStickerOption("Not Alone", R.drawable.sticker_mental_not_alone),
            PhotoboothImageStickerOption("One Day At A Time", R.drawable.sticker_mental_one_day_at_a_time),
            PhotoboothImageStickerOption("Pause And Reset", R.drawable.sticker_mental_pause_and_reset),
            PhotoboothImageStickerOption("Progress Not Perfection", R.drawable.sticker_mental_progress_not_perfection),
            PhotoboothImageStickerOption("Protect Your Peace", R.drawable.sticker_mental_protect_your_peace),
            PhotoboothImageStickerOption("Rest Is Productive", R.drawable.sticker_mental_rest_is_productive),
            PhotoboothImageStickerOption("Self Care Club", R.drawable.sticker_mental_self_care_club),
            PhotoboothImageStickerOption("Small Steps", R.drawable.sticker_mental_small_steps),
            PhotoboothImageStickerOption("Therapy Is Cool", R.drawable.sticker_mental_therapy_is_cool),
            PhotoboothImageStickerOption("You Are Enough", R.drawable.sticker_mental_you_are_enough),
            PhotoboothImageStickerOption("You Matter", R.drawable.sticker_mental_you_matter),
            PhotoboothImageStickerOption("Your Feelings Are Valid", R.drawable.sticker_mental_your_feelings_are_valid),
        )
        val CUTE_EYE_STICKER_OPTIONS = listOf(
            PhotoboothImageStickerOption("Cute Eyewear 01", R.drawable.sticker_cute_eye_01_eyewear),
            PhotoboothImageStickerOption("Cute Eyewear 02", R.drawable.sticker_cute_eye_02_eyewear),
            PhotoboothImageStickerOption("Cute Eyewear 03", R.drawable.sticker_cute_eye_03_eyewear),
            PhotoboothImageStickerOption("Cute Eyewear 04", R.drawable.sticker_cute_eye_04_eyewear),
            PhotoboothImageStickerOption("Cute Eyewear 05", R.drawable.sticker_cute_eye_05_eyewear),
            PhotoboothImageStickerOption("Cute Eyewear 06", R.drawable.sticker_cute_eye_06_eyewear),
            PhotoboothImageStickerOption("Cute Eyewear 07", R.drawable.sticker_cute_eye_07_eyewear),
            PhotoboothImageStickerOption("Cute Eyewear 08", R.drawable.sticker_cute_eye_08_eyewear),
            PhotoboothImageStickerOption("Cute Eyewear 09", R.drawable.sticker_cute_eye_09_eyewear),
            PhotoboothImageStickerOption("Cute Eyewear 10", R.drawable.sticker_cute_eye_10_eyewear),
            PhotoboothImageStickerOption("Cute Eyewear 11", R.drawable.sticker_cute_eye_11_eyewear),
            PhotoboothImageStickerOption("Cute Eyewear 12", R.drawable.sticker_cute_eye_12_eyewear),
            PhotoboothImageStickerOption("Cute Eyewear 13", R.drawable.sticker_cute_eye_13_eyewear),
            PhotoboothImageStickerOption("Cute Eyewear 14", R.drawable.sticker_cute_eye_14_eyewear),
            PhotoboothImageStickerOption("Cute Eyewear 15", R.drawable.sticker_cute_eye_15_eyewear),
            PhotoboothImageStickerOption("Cute Eyes 16", R.drawable.sticker_cute_eye_16_eyes),
            PhotoboothImageStickerOption("Cute Eyes 17", R.drawable.sticker_cute_eye_17_eyes),
            PhotoboothImageStickerOption("Cute Eyes 18", R.drawable.sticker_cute_eye_18_eyes),
            PhotoboothImageStickerOption("Cute Eyes 19", R.drawable.sticker_cute_eye_19_eyes),
            PhotoboothImageStickerOption("Cute Eyes 20", R.drawable.sticker_cute_eye_20_eyes),
            PhotoboothImageStickerOption("Cute Eyes 21", R.drawable.sticker_cute_eye_21_eyes),
            PhotoboothImageStickerOption("Cute Eyes 22", R.drawable.sticker_cute_eye_22_eyes),
            PhotoboothImageStickerOption("Cute Eyes 23", R.drawable.sticker_cute_eye_23_eyes),
            PhotoboothImageStickerOption("Cute Eyes 24", R.drawable.sticker_cute_eye_24_eyes),
            PhotoboothImageStickerOption("Cute Eyes 25", R.drawable.sticker_cute_eye_25_eyes),
            PhotoboothImageStickerOption("Cute Eyes 26", R.drawable.sticker_cute_eye_26_eyes),
            PhotoboothImageStickerOption("Cute Eyes 27", R.drawable.sticker_cute_eye_27_eyes),
            PhotoboothImageStickerOption("Cute Eyes 28", R.drawable.sticker_cute_eye_28_eyes),
            PhotoboothImageStickerOption("Cute Eyes 29", R.drawable.sticker_cute_eye_29_eyes),
            PhotoboothImageStickerOption("Cute Eyes 30", R.drawable.sticker_cute_eye_30_eyes),
        )
        val HALLOWEEN_STICKER_OPTIONS = listOf(
            PhotoboothImageStickerOption("Witchy Black Cat", R.drawable.sticker_halloween_01_witchy_black_cat),
            PhotoboothImageStickerOption("Candy Bat", R.drawable.sticker_halloween_02_candy_bat),
            PhotoboothImageStickerOption("Waving Mummy", R.drawable.sticker_halloween_03_waving_mummy),
            PhotoboothImageStickerOption("Skeleton Pumpkin Hoodie", R.drawable.sticker_halloween_04_skeleton_pumpkin_hoodie),
            PhotoboothImageStickerOption("Pumpkin Scarecrow", R.drawable.sticker_halloween_05_pumpkin_scarecrow),
            PhotoboothImageStickerOption("Baby Frankenstein", R.drawable.sticker_halloween_06_baby_frankenstein),
            PhotoboothImageStickerOption("Ghost Lantern", R.drawable.sticker_halloween_07_ghost_lantern),
            PhotoboothImageStickerOption("Bow Spider", R.drawable.sticker_halloween_08_bow_spider),
            PhotoboothImageStickerOption("Cauldron Cat", R.drawable.sticker_halloween_09_cauldron_cat),
            PhotoboothImageStickerOption("Werewolf Pup", R.drawable.sticker_halloween_10_werewolf_pup),
            PhotoboothImageStickerOption("Ghost Tombstone", R.drawable.sticker_halloween_11_ghost_tombstone),
            PhotoboothImageStickerOption("Candy Apple Ghost", R.drawable.sticker_halloween_12_candy_apple_ghost),
            PhotoboothImageStickerOption("Witch Owl Moon", R.drawable.sticker_halloween_13_witch_owl_moon),
            PhotoboothImageStickerOption("Smiling Potion Bottle", R.drawable.sticker_halloween_14_smiling_potion_bottle),
            PhotoboothImageStickerOption("Skeleton Rose", R.drawable.sticker_halloween_15_skeleton_rose),
            PhotoboothImageStickerOption("Haunted Mansion Cat", R.drawable.sticker_halloween_16_haunted_mansion_cat),
            PhotoboothImageStickerOption("Broom Riding Cat", R.drawable.sticker_halloween_17_broom_riding_cat),
            PhotoboothImageStickerOption("Pumpkin Ghost", R.drawable.sticker_halloween_18_pumpkin_ghost),
            PhotoboothImageStickerOption("Wizard Crow", R.drawable.sticker_halloween_19_wizard_crow),
            PhotoboothImageStickerOption("Candy Eyeball Monster", R.drawable.sticker_halloween_20_candy_eyeball_monster),
        )
        val SIGNATURE_STICKER_GROUPS = listOf(
            PhotoboothStickerGroup.FUNNY_FACES to listOf("☺", "☻", "^_^", ":D", "XD", "LOL", "HAHA", "SILLY", "WACKY", "OOPS", "OMG", "WOW"),
            PhotoboothStickerGroup.HEARTS to listOf("♥", "♡", "<3", "LOVE", "XOXO", "KISS", "BFF", "BEST", "SWEET", "CRUSH", "HUGS", "MWAH"),
            PhotoboothStickerGroup.FLOWERS to listOf("✿", "❀", "✽", "✾", "✤", "✦", "BLOOM", "SUNNY", "CUTE", "PRETTY", "FRESH", "GLAM"),
            PhotoboothStickerGroup.PARTY to listOf("★", "☆", "YAY", "FUN", "BOOM", "POP", "PARTY", "CHEERS", "HYPE", "VIBE", "SHINE", "SPARK"),
            PhotoboothStickerGroup.KIOSK_WOW to listOf("WOW!", "SLAY", "ICON", "FAB", "COOL", "LEGIT", "SNAP!", "POSE", "FIERCE", "MAGIC", "DREAM", "GLOW"),
            PhotoboothStickerGroup.WACKY_WORDS to listOf("ZAP!", "BAM!", "POW!", "TADA!", "WHOOP", "YIPEE", "NOICE", "MOOD", "CHAOS", "VIBES", "SASSY", "GOOFY"),
        )
        // Icons can fill the shorter side of either booth layout.
        const val MAX_CUTE_ICON_SIZE_FRACTION = 1f
        const val SIGNATURE_STROKE_WIDTH_FRACTION = 0.0075f
        const val SIGNATURE_ERASER_WIDTH_FRACTION = 0.026f

        val COLOR_BACKGROUND = Color.rgb(244, 246, 250)
        val COLOR_SURFACE = Color.rgb(255, 255, 255)
        val COLOR_PANEL = Color.rgb(237, 240, 246)
        val COLOR_SELECTED_SURFACE = Color.rgb(241, 246, 255)
        val COLOR_PREVIEW = Color.rgb(15, 17, 22)
        val COLOR_TEXT = Color.rgb(18, 20, 26)
        val COLOR_MUTED = Color.rgb(101, 107, 122)
        val COLOR_BORDER = Color.rgb(218, 223, 233)
        val COLOR_ACCENT = Color.rgb(53, 104, 255)
        val COLOR_ACCENT_LIGHT = Color.rgb(125, 158, 255)
        val COLOR_CAMERA = Color.rgb(240, 68, 120)
        val COLOR_PRINT = Color.rgb(16, 167, 121)
        val COLOR_HEADER = Color.rgb(16, 18, 22)
        val COLOR_HEADER_PANEL = Color.rgb(36, 40, 50)
        val COLOR_HEADER_BORDER = Color.rgb(64, 70, 84)
        val COLOR_HEADER_TEXT = Color.rgb(201, 207, 221)
        val DEFAULT_LANDING_BUSINESS_NAME_COLOR = Color.WHITE
        val DEFAULT_LANDING_TAGLINE_COLOR = COLOR_HEADER_TEXT
        val LANDING_TEXT_COLORS = intArrayOf(
            Color.WHITE,
            DEFAULT_LANDING_TAGLINE_COLOR,
            Color.BLACK,
            COLOR_ACCENT_LIGHT,
            COLOR_CAMERA,
            COLOR_PRINT,
            COLOR_ACCENT,
        )
        val COLOR_DISABLED = Color.rgb(178, 184, 196)
        val COLOR_RIPPLE_LIGHT = Color.argb(48, 255, 255, 255)
        val COLOR_RIPPLE_DARK = Color.argb(28, 53, 104, 255)
        val STATUS_READY = Color.rgb(20, 181, 128)
        val STATUS_WAITING = Color.rgb(231, 160, 45)
        val STATUS_ERROR = Color.rgb(220, 68, 82)

        val PRIVACY_POLICY_TEXT = """
Last updated: September 7, 2026

PhotoTags is built for quick photobooth sessions, APK downloads, customer reviews, and temporary QR photo downloads.

Information We Collect
The website may collect basic analytics such as page visits, APK downloads, approximate location from Vercel request headers, browser user agent, referrer, customer review name, rating, and review text. QR photo downloads store temporary photo file paths, short codes, expiry times, and download counts.

Temporary Photo Downloads
Finished layouts uploaded for QR download use private storage and QR links expire after 30 minutes. Securely paired business devices also upload finished layouts to their private business gallery, including when QR downloads are disabled. Business layouts are retained for 7 days from upload; other QR uploads are retained for 24 hours. Individual camera captures are not included in the business gallery. Uploads require internet; failed uploads remain available only in local device storage and are not automatically retried. Download pages use short-lived signed URLs and reject expired codes.

How We Use Information
We use this information to provide downloads, show approved customer reviews, understand general usage, troubleshoot the service, and improve PhotoTags.

What We Share
We do not sell customer information. Website hosting, database, storage, and analytics operations may be processed through service providers such as Vercel and Supabase.

Reviews
Submitted reviews are not shown publicly until approved in the admin page. Approved reviews may display the submitted name, rating, comment, and date.

Contact
For privacy questions or removal requests, contact the PhotoTags administrator or event operator that provided the app or website link.
""".trimIndent()

        val USE_POLICY_TEXT = """
Last updated: September 7, 2026

This policy explains acceptable use of the PhotoTags website, APK download, QR photo download flow, and review/comment features.

Acceptable Use
Use PhotoTags only for lawful photobooth, event, ID photo, and personal download purposes. Do not upload, share, or request content that is illegal, abusive, exploitative, hateful, or violates another person's rights.

Photo Uploads
Only upload photos you are authorized to handle. Event operators are responsible for getting any required consent from guests before capture, upload, printing, or sharing.

QR Links
QR photo links are temporary and should be shared only with the intended customer. Do not attempt to guess, scrape, automate, or abuse download codes.

Reviews and Comments
Reviews should be honest, relevant, and respectful. Spam, offensive content, private information, and misleading submissions may be rejected or removed.

Security
Do not attempt to bypass access controls, interfere with the website, attack Supabase or Vercel services, or reverse engineer private API behavior for abuse.

Changes
PhotoTags may update this policy as the app and website change. Continued use of the service means you accept the current policy.
""".trimIndent()
    }
}
