package com.phototags.payments

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Neither the encrypted token nor the payment journal participates in Android backup. */
class DevicePaymentToken(context: Context) {
    private val file = AtomicFile(File(context.noBackupFilesDir, "device-payment-token"))
    fun exists() = file.baseFile.exists()
    @Synchronized fun clear() = file.delete()
    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey("phototags-device-payments", null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
            init(KeyGenParameterSpec.Builder("phototags-device-payments", KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
        }.generateKey()
    }
    @Synchronized fun save(token: String, businessId: String, deviceId: String) {
        require(token.isNotBlank() && '\n' !in token && '\r' !in token)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key()) }
        val bytes = cipher.doFinal(JSONObject().put("token", token).put("businessId", businessId)
            .put("deviceId", deviceId).toString().toByteArray(Charsets.UTF_8))
        val output = file.startWrite()
        try {
            output.write(cipher.iv.size); output.write(cipher.iv); output.write(bytes)
            file.finishWrite(output)
        } catch (error: Throwable) { file.failWrite(output); throw error }
    }
    @Synchronized fun load(businessId: String, deviceId: String): String {
        try {
            val bytes = file.openRead().use { it.readBytes() }
            val ivSize = bytes[0].toInt()
            require(ivSize == 12 && bytes.size > 1 + ivSize)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply {
                init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, bytes.copyOfRange(1, 1 + ivSize)))
            }
            val json = JSONObject(String(cipher.doFinal(bytes.copyOfRange(1 + ivSize, bytes.size)), Charsets.UTF_8))
            require(json.getString("businessId") == businessId && json.getString("deviceId") == deviceId)
            return json.getString("token").also { require(it.isNotBlank() && '\n' !in it && '\r' !in it) }
        } catch (_: Exception) { throw IllegalStateException("Pair with a fresh code to securely enable payments.") }
    }
}

class QrPaymentApi(private val origin: String, private val token: () -> String) : QrApi {
    init { require(URL(origin).protocol == "https") }
    private fun post(path: String, body: JSONObject): JSONObject {
        val bearer = QrPaymentCore.requireBearer(token())
        val connection = (URL(origin.trimEnd('/') + path).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"; connectTimeout = 12_000; readTimeout = 18_000
            instanceFollowRedirects = false; doOutput = true; useCaches = false
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Accept", "application/json")
            setRequestProperty("Authorization", "Bearer $bearer")
        }
        try {
            connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val json = stream?.use { JSONObject(String(readLimited(it, 8_000_000), Charsets.UTF_8)) }
                ?: throw QrApiException(code, "payment_status_unavailable")
            if (code !in 200..299 || !json.optBoolean("ok")) {
                throw QrApiException(code, json.optString("status", "payment_status_unavailable"), json.stringOrEmpty("paymentSessionId"))
            }
            return json
        } finally { connection.disconnect() }
    }
    override fun settings(deviceId: String): QrSettings {
        val json = post("/api/device/payment-settings", JSONObject().put("deviceId", deviceId))
        return QrSettings(json.stringOrEmpty("businessId"), json.stringOrEmpty("businessName"), json.stringOrEmpty("status"),
            json.optBoolean("paymentEnabled"), json.optBoolean("paymongoConfigured"), json.optBoolean("qrphEnabled"),
            json.optBoolean("webhookConfigured"), json.stringOrEmpty("keyMode"), System.currentTimeMillis())
    }
    override fun create(job: QrJob) = parse(post("/api/payments/create", JSONObject()
        .put("deviceId", job.deviceId).put("requestId", job.requestId).put("mode", job.mode)
        .put("amount", job.amount).put("currency", job.currency)))
    override fun status(job: QrJob) = parse(post("/api/payments/status", JSONObject()
        .put("deviceId", job.deviceId).put("paymentSessionId", job.sessionId)))
    private fun parse(json: JSONObject) = QrReply(json.stringOrEmpty("paymentSessionId"), json.stringOrEmpty("requestId"),
        json.optInt("amount", -1), json.stringOrEmpty("currency"), json.stringOrEmpty("mode"), json.stringOrEmpty("paymentFlow"),
        json.stringOrEmpty("keyMode"), json.stringOrEmpty("status"), json.stringOrEmpty("qrImageUrl"), json.stringOrEmpty("expiresAt"))

    companion object {
        private fun JSONObject.stringOrEmpty(name: String) = if (isNull(name)) "" else optString(name, "")
        private fun readLimited(input: java.io.InputStream, max: Int): ByteArray {
            val output = ByteArrayOutputStream()
            val buffer = ByteArray(8192)
            while (true) {
                val size = input.read(buffer)
                if (size < 0) break
                require(output.size() + size <= max) { "Payment response is too large" }
                output.write(buffer, 0, size)
            }
            return output.toByteArray()
        }
        fun loadQrImage(value: String): Bitmap {
            val bytes = if (value.startsWith("data:")) QrPaymentCore.decodeDataImage(value) else {
                val url = URL(value)
                require(url.protocol == "https" && url.userInfo == null) { "Unsupported payment QR image" }
                val connection = (url.openConnection() as HttpURLConnection).apply {
                    connectTimeout = 12_000; readTimeout = 18_000; instanceFollowRedirects = false
                }
                try {
                    require(connection.responseCode in 200..299) { "QR image unavailable" }
                    connection.inputStream.use { readLimited(it, 5_000_000) }
                } finally { connection.disconnect() }
            }
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            require(bounds.outWidth in 1..4096 && bounds.outHeight in 1..4096) { "Invalid payment QR dimensions" }
            return requireNotNull(BitmapFactory.decodeByteArray(bytes, 0, bytes.size)) { "Invalid payment QR image" }
        }
    }
}
