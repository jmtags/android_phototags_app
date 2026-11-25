package com.phototags.voucher

import org.junit.Assert.*
import org.junit.Test

class VoucherScanGateTest {
    @Test fun voucherHeldInViewSubmitsOnlyOnce() {
        val gate = VoucherScanGate()
        assertTrue(gate.observe("ABCD2345", 0))
        for (time in 200L..10000L step 200) assertFalse(gate.observe("ABCD2345", time))
    }

    @Test fun briefBlurDoesNotResubmitButRemovalAllowsRetry() {
        val gate = VoucherScanGate()
        assertTrue(gate.observe("ABCD2345", 0))
        assertFalse(gate.observe(null, 500))
        assertFalse(gate.observe("ABCD2345", 600))
        assertFalse(gate.observe(null, 1800))
        assertTrue(gate.observe("ABCD2345", 2000))
    }

    @Test fun differentVoucherCanBePresentedAfterAnInvalidOne() {
        val gate = VoucherScanGate()
        assertTrue(gate.observe("INVALID", 0))
        assertTrue(gate.observe("ABCD2345", 200))
    }
}
