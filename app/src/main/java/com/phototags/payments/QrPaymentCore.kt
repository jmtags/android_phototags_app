package com.phototags.payments

import java.io.File
import java.io.FileOutputStream
import java.io.ObjectInputStream
import java.io.ObjectOutputStream
import java.io.Serializable
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.Base64
import java.util.UUID

data class QrSettings(
    val businessId: String, val businessName: String, val status: String,
    val paymentEnabled: Boolean, val paymongoConfigured: Boolean, val qrphEnabled: Boolean,
    val webhookConfigured: Boolean, val keyMode: String, val refreshedAt: Long,
) {
    fun allows(business: String, test: Boolean) = status == "paired" && businessId == business &&
        paymentEnabled && paymongoConfigured && qrphEnabled && keyMode == if (test) "test" else "live"
}

data class QrJob(
    val requestId: String, val deviceId: String, val businessId: String, val mode: String,
    val amount: Int, val currency: String = "PHP", val target: String, val snapshot: String,
    val copies: Int, val test: Boolean, val createdAt: Long,
    val sessionId: String = "", val remoteStatus: String = "", val phase: String = "created",
    val abandoned: Boolean = false, val expiresAt: String = "", val qrImage: String = "",
) : Serializable {
    companion object { private const val serialVersionUID = 1L }
    val terminal get() = phase in setOf("fulfilled", "test_complete") || remoteStatus in setOf("failed", "expired", "cancelled")
}

data class QrReply(
    val sessionId: String, val requestId: String, val amount: Int, val currency: String,
    val mode: String, val flow: String, val keyMode: String, val status: String,
    val qrImage: String = "", val expiresAt: String = "",
)

class QrApiException(val code: Int, val status: String, val sessionId: String = "") :
    Exception(status.replace('_', ' '))

interface QrApi {
    fun settings(deviceId: String): QrSettings
    fun create(job: QrJob): QrReply
    fun status(job: QrJob): QrReply
}

/** Private, non-backed-up local journal. Every mutation is fsynced before it is visible. */
class QrJobStore(private val file: File) {
    private var jobs: List<QrJob> = if (file.exists()) {
        ObjectInputStream(file.inputStream().buffered()).use { input ->
            @Suppress("UNCHECKED_CAST")
            (input.readObject() as List<QrJob>).toList()
        }
    } else emptyList()

    @Synchronized fun all(): List<QrJob> = jobs.toList()
    @Synchronized fun get(id: String): QrJob = jobs.first { it.requestId == id }
    @Synchronized fun put(job: QrJob): QrJob {
        val next = jobs.filterNot { it.requestId == job.requestId } + job
        file.parentFile?.mkdirs()
        val temp = File(file.parentFile, file.name + ".tmp")
        FileOutputStream(temp).use { output ->
            val objects = ObjectOutputStream(output)
            objects.writeObject(ArrayList(next))
            objects.flush()
            output.fd.sync()
        }
        Files.move(temp.toPath(), file.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        jobs = next
        return job
    }
}

class QrPaymentCore(val store: QrJobStore, private val api: QrApi) {
    fun begin(deviceId: String, settings: QrSettings, amount: Int, mode: String,
              target: String, snapshot: String, copies: Int, test: Boolean, now: Long): QrJob {
        require(deviceId.isNotBlank() && settings.businessId.isNotBlank())
        require(settings.allows(settings.businessId, test)) { "QR Ph setup is unavailable" }
        require(now >= settings.refreshedAt && now - settings.refreshedAt <= 60_000) { "Refresh payment setup first" }
        require(amount in 100..10_000_000 && copies > 0)
        require(mode in setOf("photobooth", "photo_id", "receiptbooth", "newspaper", "reprint"))
        return store.put(QrJob(UUID.randomUUID().toString(), deviceId, settings.businessId, mode,
            amount, target = target, snapshot = snapshot, copies = copies, test = test, createdAt = now))
    }

    fun reconcile(id: String): QrJob {
        val original = store.get(id)
        if (original.terminal || original.phase == "review") return original
        val reply = try {
            if (original.sessionId.isBlank()) api.create(original) else api.status(original)
        } catch (error: QrApiException) {
            synchronized(store) {
                val current = store.get(id)
                if (error.sessionId.isNotBlank() && current.sessionId.isBlank()) {
                    store.put(current.copy(sessionId = error.sessionId))
                }
                if (error.status in setOf("request_id_conflict", "payment_session_not_found")) {
                    store.put(store.get(id).copy(phase = "review", abandoned = true))
                }
            }
            throw error
        }
        synchronized(store) {
            var job = store.get(id)
            // Save an ID even on an invalid response, so an uncertain intent is reviewable.
            if (job.sessionId.isBlank() && reply.sessionId.isNotBlank()) job = store.put(job.copy(sessionId = reply.sessionId))
            if (!matches(job, reply)) {
                store.put(job.copy(phase = "review", abandoned = true))
                error("Payment details do not match the saved job. Admin review required.")
            }
            val phase = when {
                job.phase in setOf("claimed", "fulfilled", "review") -> job.phase
                reply.status == "paid" && job.test -> "test_complete"
                reply.status == "paid" && job.abandoned -> "review"
                reply.status == "paid" -> "ready"
                else -> job.phase
            }
            return store.put(job.copy(remoteStatus = reply.status, phase = phase,
                qrImage = if (reply.status == "pending" && !job.abandoned) reply.qrImage else "",
                expiresAt = reply.expiresAt))
        }
    }

    fun claim(id: String, visible: Boolean, snapshot: String): QrJob? = synchronized(store) {
        val job = store.get(id)
        if (job.phase != "ready" || job.remoteStatus != "paid" || job.test || job.abandoned) return null
        if (!visible || job.snapshot != snapshot) {
            store.put(job.copy(phase = "review", abandoned = true)); return null
        }
        if (store.all().any { it.requestId != id && it.sessionId == job.sessionId && it.phase in setOf("claimed", "fulfilled", "review") }) {
            store.put(job.copy(phase = "review", abandoned = true)); return null
        }
        store.put(job.copy(phase = "claimed", qrImage = ""))
    }

    fun finish(id: String) = synchronized(store) {
        val job = store.get(id)
        check(job.phase == "claimed")
        store.put(job.copy(phase = "fulfilled"))
    }

    fun abandon(id: String) = synchronized(store) {
        val job = store.get(id)
        store.put(job.copy(abandoned = true, qrImage = "",
            phase = if (job.phase in setOf("ready", "claimed")) "review" else job.phase))
    }

    fun recover(): List<QrJob> = synchronized(store) {
        store.all().filterNot { it.terminal }.forEach { abandon(it.requestId) }
        store.all()
    }

    companion object {
        fun requireBearer(value: String): String {
            require(value.isNotBlank() && '\n' !in value && '\r' !in value) { "Pair with a fresh payment code" }
            return value
        }

        fun matches(job: QrJob, reply: QrReply) = reply.sessionId.isNotBlank() &&
            reply.sessionId == job.sessionId && reply.requestId == job.requestId && reply.amount == job.amount &&
            reply.currency == job.currency && reply.mode == job.mode && reply.flow == "qrph" &&
            reply.keyMode == (if (job.test) "test" else "live") &&
            reply.status in setOf("pending", "paid", "failed", "expired", "cancelled")

        fun decodeDataImage(value: String): ByteArray {
            require(value.length <= 8_000_000 && value.startsWith("data:image/"))
            val comma = value.indexOf(',')
            require(comma > 0 && value.substring(0, comma).endsWith(";base64"))
            val body = value.substring(comma + 1).filterNot(Char::isWhitespace)
            return Base64.getDecoder().decode(body).also { require(it.isNotEmpty() && it.size <= 5_000_000) }
        }
    }
}
