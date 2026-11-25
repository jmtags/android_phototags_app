package com.phototags

import com.phototags.print.PrintJobObserver
import com.phototags.print.PrintSendResult
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import org.junit.Assert.*
import org.junit.Test

class ReprintTrackingTest {
    @Test fun twoCopiesAreCountedAsTwoOutputsInOneBatch() {
        assertEquals(ReprintTracking.Summary(2, 2, "submitted"), ReprintTracking.summary(listOf("sent", "sent")))
    }
    @Test fun queuedAndSendingJobsAreNotFinalizedOrUploaded() {
        assertNull(ReprintTracking.summary(listOf("sent", "sending")))
        assertNull(ReprintTracking.summary(listOf("queued", "queued")))
    }
    @Test fun aDefiniteFailurePreservesPreviouslySentCopies() {
        assertEquals(ReprintTracking.Summary(3, 1, "partial"), ReprintTracking.summary(listOf("sent", "failed", "failed")))
    }
    @Test fun restartRecoveryDoesNotInventCopies() {
        val summary = requireNotNull(ReprintTracking.summary(listOf("sent", "unknown", "unknown")))
        assertEquals(1, summary.copiesSent)
        assertEquals("unknown", summary.printStatus)
        assertEquals("completed", summary.transactionStatus)
    }
    @Test fun failedFreeBatchAddsNoCompletedActivity() {
        assertEquals("failed", ReprintTracking.summary(listOf("failed", "failed"))?.transactionStatus)
        assertEquals(0, ReprintTracking.summary(listOf("unknown"))?.copiesSent)
    }
    @Test(expected = IllegalArgumentException::class) fun rejectsMissingJobs() { ReprintTracking.summary(emptyList()) }
    @Test(expected = IllegalArgumentException::class) fun rejectsMoreThanTenCopies() { ReprintTracking.summary(List(11) { "sent" }) }
    @Test(expected = IllegalArgumentException::class) fun rejectsInvalidState() { ReprintTracking.summary(listOf("printed")) }

    @Test fun concurrentDuplicateResultsCountOneJobOnly() {
        val calls = AtomicInteger()
        val release = CountDownLatch(1)
        val completed = CountDownLatch(12)
        val workers = Executors.newFixedThreadPool(12)
        val observer = PrintJobObserver({}, { calls.incrementAndGet() })
        try {
            repeat(12) { workers.execute { release.await(); observer.complete(PrintSendResult.SENT); completed.countDown() } }
            release.countDown()
            assertTrue(completed.await(5, TimeUnit.SECONDS))
            observer.complete(PrintSendResult.UNKNOWN)
            assertEquals(1, calls.get())
        } finally { workers.shutdownNow() }
    }
    @Test fun unrelatedJobsHaveSeparateResults() {
        val results = mutableMapOf<String, PrintSendResult>()
        val first = PrintJobObserver({}, { results["batch-1:0"] = it })
        val other = PrintJobObserver({}, { results["other-batch:0"] = it })
        other.complete(PrintSendResult.FAILED)
        assertFalse(results.containsKey("batch-1:0"))
        first.complete(PrintSendResult.SENT)
        assertEquals(PrintSendResult.SENT, results["batch-1:0"])
    }
    @Test fun failedDurableStartPreventsSending() {
        var wroteData = false
        val observer = PrintJobObserver({ error("Journal write failed") }, {})
        try { observer.started(); wroteData = true } catch (_: IllegalStateException) { }
        assertFalse(wroteData)
    }
    @Test(expected = IllegalStateException::class) fun completedJobCannotStartAgain() {
        val observer = PrintJobObserver({}, {})
        observer.complete(PrintSendResult.FAILED)
        observer.started()
    }
    @Test fun exportAllFinalizedOutcomeCombinationsForServerContractCheck() {
        val cases = mutableListOf<String>()
        fun visit(states: List<String>, count: Int) {
            if (states.size == count) {
                val summary = requireNotNull(ReprintTracking.summary(states))
                cases += """{"status":"${summary.transactionStatus}","copiesRequested":${summary.copiesRequested},"printsUsed":${summary.copiesSent},"printStatus":"${summary.printStatus}"}"""
            } else listOf("sent", "failed", "unknown").forEach { visit(states + it, count) }
        }
        (1..4).forEach { visit(emptyList(), it) }
        assertEquals(120, cases.size)
        File("build/reprint-contract-cases.jsonl").apply { parentFile?.mkdirs(); writeText(cases.joinToString("\n")) }
    }
}
