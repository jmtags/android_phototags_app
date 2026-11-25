package com.phototags.payments

import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.util.Base64

class QrPaymentCoreTest {
    private class FakeApi : QrApi {
        var live = QrSettings("business", "Booth", "paired", true, true, true, false, "live", 1000)
        var failure: Exception? = null
        var status = "pending"
        var amountOverride: Int? = null
        var modeOverride: String? = null
        var currencyOverride: String? = null
        var flowOverride: String? = null
        var keyOverride: String? = null
        var requestOverride: String? = null
        var lastJob: QrJob? = null
        val creates = mutableListOf<QrJob>()
        var polls = 0
        override fun settings(deviceId: String): QrSettings { failure?.let { throw it }; return live }
        override fun create(job: QrJob): QrReply { creates += job; lastJob = job; return reply(job) }
        override fun status(job: QrJob): QrReply { polls++; lastJob = job; return reply(job) }
        private fun reply(job: QrJob): QrReply {
            failure?.let { throw it }
            return QrReply("session", requestOverride ?: job.requestId, amountOverride ?: job.amount,
                currencyOverride ?: job.currency, modeOverride ?: job.mode, flowOverride ?: "qrph",
                keyOverride ?: if (job.test) "test" else "live", status,
                "data:image/png;base64,AQID", "2026-10-18T00:30:00Z")
        }
    }
    private class Fixture {
        val file = File(Files.createTempDirectory("qrph-test").toFile(), "journal")
        val api = FakeApi()
        val store = QrJobStore(file)
        val core = QrPaymentCore(store, api)
        fun begin(test: Boolean = false) = core.begin("device", api.live.copy(keyMode = if (test) "test" else "live"),
            15000, "receiptbooth", "START_RECEIPTBOOTH", "copies=2;printer=vozy", 2, test, 1000)
    }
    private fun rejects(action: () -> Unit) {
        try { action(); fail("Expected rejection") } catch (_: IllegalArgumentException) {} catch (_: IllegalStateException) {}
    }
    @Test fun jobIsDurableBeforeAnyCreateRequest() {
        val f = Fixture(); val job = f.begin()
        assertEquals(job, QrJobStore(f.file).get(job.requestId))
        assertTrue(f.api.creates.isEmpty())
        assertEquals(2, job.copies)
        assertEquals("receiptbooth", job.mode)
    }
    private fun newspaperJob(f: Fixture, frames: Int = 4) = f.core.begin(
        "device", f.api.live, 15000, "newspaper", "START_NEWSPAPER",
        "template=DAILY_MOMENT;frames=$frames;paper=A4", 1, false, 1000,
    )
    @Test fun newspaperOneToFourShotsRequireConfirmedPaymentAndFulfillOnlyOnce() {
        for (frames in 1..4) {
            val f = Fixture(); val job = newspaperJob(f, frames)
            assertEquals(job, QrJobStore(f.file).get(job.requestId))
            assertEquals("pending", f.core.reconcile(job.requestId).remoteStatus)
            assertNull(f.core.claim(job.requestId, true, job.snapshot))
            f.api.status = "paid"
            assertEquals("ready", f.core.reconcile(job.requestId).phase)
            val claimed = f.core.claim(job.requestId, true, job.snapshot)
            assertEquals("START_NEWSPAPER", claimed?.target)
            assertEquals(1, claimed?.copies)
            assertEquals(15000, claimed?.amount)
            f.core.finish(job.requestId)
            assertNull(f.core.claim(job.requestId, true, job.snapshot))
            assertEquals(1, f.api.creates.size)
        }
    }
    @Test fun newspaperChangedTemplateOrFramesCannotUseAnExistingPaidQr() {
        for (snapshot in listOf("template=WANTED;frames=4;paper=A4", "template=DAILY_MOMENT;frames=1;paper=A4")) {
            val f = Fixture(); val job = newspaperJob(f)
            f.api.status = "paid"; f.core.reconcile(job.requestId)
            assertNull(f.core.claim(job.requestId, true, snapshot))
            assertEquals("review", f.store.get(job.requestId).phase)
        }
    }
    @Test fun newspaperCancellationNeverStartsSessionOnLatePayment() {
        val f = Fixture(); val job = newspaperJob(f)
        f.core.reconcile(job.requestId); f.core.abandon(job.requestId)
        f.api.status = "paid"
        assertEquals("review", f.core.reconcile(job.requestId).phase)
        assertNull(f.core.claim(job.requestId, true, job.snapshot))
    }
    @Test fun missingAndInvalidTokensAreRejectedBeforeNetwork() {
        rejects { QrPaymentCore.requireBearer("") }
        rejects { QrPaymentCore.requireBearer(" ") }
        rejects { QrPaymentCore.requireBearer("token\r\nInjected: header") }
        assertEquals("device-token", QrPaymentCore.requireBearer("device-token"))
    }
    @Test fun settingsFlagsAndModeMustPermitPayments() {
        val f = Fixture()
        assertTrue(f.api.live.allows("business", false))
        assertFalse(f.api.live.allows("other-business", false))
        assertFalse(f.api.live.copy(status = "business_inactive").allows("business", false))
        assertFalse(f.api.live.copy(qrphEnabled = false).allows("business", false))
        assertFalse(f.api.live.copy(paymentEnabled = false).allows("business", false))
        assertFalse(f.api.live.copy(paymongoConfigured = false).allows("business", false))
        assertFalse(f.api.live.copy(keyMode = "test").allows("business", false))
        assertFalse(f.api.live.copy(keyMode = "live").allows("business", true))
    }
    @Test fun staleOrUnavailableSettingsCannotStartJob() {
        val f = Fixture()
        rejects { f.core.begin("device", f.api.live, 100, "photobooth", "target", "snapshot", 1, false, 62_000) }
        f.api.failure = IOException("offline")
        try { f.api.settings("device"); fail() } catch (_: IOException) {}
        assertTrue(f.store.all().isEmpty())
    }
    @Test fun base64ImagePrefixIsRemovedAndBytesAreNotReencodedAsQr() {
        val bytes = byteArrayOf(0x89.toByte(), 0x50, 0x4e, 0x47, 1, 2, 3)
        val encoded = Base64.getEncoder().encodeToString(bytes)
        assertArrayEquals(bytes, QrPaymentCore.decodeDataImage("data:image/png;base64,$encoded\n"))
        rejects { QrPaymentCore.decodeDataImage("https://merchant/qr") }
        rejects { QrPaymentCore.decodeDataImage("data:image/png;base64,!!!") }
    }
    @Test fun networkLossDuringCreateRetriesIdenticalJobAndRequestId() {
        val f = Fixture(); val job = f.begin(); f.api.failure = IOException("response lost")
        try { f.core.reconcile(job.requestId); fail() } catch (_: IOException) {}
        val restart = QrPaymentCore(QrJobStore(f.file), f.api)
        f.api.failure = null; restart.reconcile(job.requestId)
        assertEquals(2, f.api.creates.size)
        assertEquals(f.api.creates[0], f.api.creates[1])
    }
    @Test fun uncertainCreatePersistsSessionEvenInErrorAndPollsOriginal() {
        val f = Fixture(); val job = f.begin()
        f.api.failure = QrApiException(503, "payment_creation_uncertain", "session")
        try { f.core.reconcile(job.requestId); fail() } catch (_: QrApiException) {}
        assertEquals("session", QrJobStore(f.file).get(job.requestId).sessionId)
        f.api.failure = null; f.core.reconcile(job.requestId)
        assertEquals(1, f.api.creates.size); assertEquals(1, f.api.polls)
    }
    @Test fun offlinePollDoesNotLosePendingPayment() {
        val f = Fixture(); val job = f.begin(); f.core.reconcile(job.requestId)
        f.api.failure = IOException("offline")
        try { f.core.reconcile(job.requestId); fail() } catch (_: IOException) {}
        assertEquals("pending", f.store.get(job.requestId).remoteStatus)
        assertEquals("session", f.store.get(job.requestId).sessionId)
        assertNull(f.core.claim(job.requestId, true, job.snapshot))
    }
    @Test fun amountModeCurrencyFlowKeyAndRequestMismatchesNeverFulfill() {
        for (field in 0..5) {
            val f = Fixture(); val job = f.begin(); f.api.status = "paid"
            when (field) {
                0 -> f.api.amountOverride = 1
                1 -> f.api.modeOverride = "reprint"
                2 -> f.api.currencyOverride = "USD"
                3 -> f.api.flowOverride = "checkout"
                4 -> f.api.keyOverride = "test"
                5 -> f.api.requestOverride = "other-request"
            }
            rejects { f.core.reconcile(job.requestId) }
            assertEquals("review", f.store.get(job.requestId).phase)
            assertNull(f.core.claim(job.requestId, true, job.snapshot))
        }
    }
    @Test fun localExpiredCountdownCannotProveFailure() {
        val f = Fixture(); val job = f.begin()
        val pending = f.core.reconcile(job.requestId)
        assertEquals("pending", pending.remoteStatus)
        assertFalse(pending.terminal)
        f.api.status = "paid"
        assertEquals("ready", f.core.reconcile(job.requestId).phase)
    }
    @Test fun testPaymentNeverClaimsCustomerSession() {
        val f = Fixture(); val job = f.begin(test = true); f.api.status = "paid"
        assertEquals("test_complete", f.core.reconcile(job.requestId).phase)
        assertNull(f.core.claim(job.requestId, true, job.snapshot))
    }
    @Test fun latePaidAfterLeavingGoesToReview() {
        val f = Fixture(); val job = f.begin(); f.core.reconcile(job.requestId)
        f.core.abandon(job.requestId); f.api.status = "paid"
        assertEquals("review", f.core.reconcile(job.requestId).phase)
        assertNull(f.core.claim(job.requestId, true, job.snapshot))
    }
    @Test fun restartDoesNotAutoDispenseRecoveredPaidJob() {
        val f = Fixture(); val job = f.begin(); f.api.status = "paid"; f.core.reconcile(job.requestId)
        val recovered = QrPaymentCore(QrJobStore(f.file), f.api)
        recovered.recover()
        assertEquals("review", recovered.store.get(job.requestId).phase)
        assertNull(recovered.claim(job.requestId, true, job.snapshot))
    }
    @Test fun duplicatePaidResponsesAndRestartCannotClaimTwice() {
        val f = Fixture(); val job = f.begin(); f.api.status = "paid"; f.core.reconcile(job.requestId)
        assertNotNull(f.core.claim(job.requestId, true, job.snapshot))
        f.core.reconcile(job.requestId)
        assertNull(f.core.claim(job.requestId, true, job.snapshot))
        val restart = QrPaymentCore(QrJobStore(f.file), f.api); restart.recover()
        assertEquals("review", restart.store.get(job.requestId).phase)
        assertNull(restart.claim(job.requestId, true, job.snapshot))
    }
    @Test fun changedSnapshotOrHiddenScreenCannotFulfill() {
        for (visible in listOf(true, false)) {
            val f = Fixture(); val job = f.begin(); f.api.status = "paid"; f.core.reconcile(job.requestId)
            assertNull(f.core.claim(job.requestId, visible, if (visible) "changed-printer" else job.snapshot))
            assertEquals("review", f.store.get(job.requestId).phase)
        }
    }
    @Test fun finishedJournalIsNotFulfilledAgain() {
        val f = Fixture(); val job = f.begin(); f.api.status = "paid"; f.core.reconcile(job.requestId)
        f.core.claim(job.requestId, true, job.snapshot); f.core.finish(job.requestId)
        val restart = QrPaymentCore(QrJobStore(f.file), f.api); restart.recover()
        assertEquals("fulfilled", restart.store.get(job.requestId).phase)
        assertNull(restart.claim(job.requestId, true, job.snapshot))
    }
    @Test fun authAndRateLimitErrorsCannotConsumePayment() {
        for ((code, status) in listOf(401 to "device_auth_required", 429 to "rate_limited", 503 to "payment_status_unavailable")) {
            val f = Fixture(); val job = f.begin(); f.api.failure = QrApiException(code, status)
            try { f.core.reconcile(job.requestId); fail() } catch (_: QrApiException) {}
            assertNull(f.core.claim(job.requestId, true, job.snapshot))
            assertEquals(job.requestId, f.store.get(job.requestId).requestId)
        }
    }
}
