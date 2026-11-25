package com.phototags.voucher

import com.phototags.KioskMode
import com.phototags.KioskModeMenu
import org.junit.Assert.*
import org.junit.Test

class VoucherCodeTest {
    private fun voucher(mode: KioskMode? = KioskMode.PHOTOBOOTH, credits: Int = 5) =
        VoucherCode("ABCD2345", credits, "Birthday", "2026-12-25", mode)

    @Test fun everyBoothVoucherOnlyWorksForItsOwnModeAndRejectedAttemptsKeepCredits() {
        for (issuedMode in KioskModeMenu.modes) {
            for (requestedMode in KioskModeMenu.modes) {
                val original = voucher(issuedMode)
                val result = original.redeem(requestedMode, 1, expired = false)
                if (issuedMode == requestedMode) {
                    val accepted = (result as VoucherRedemption.Accepted).voucher
                    assertEquals(4, accepted.remainingPrints)
                    assertEquals(issuedMode, accepted.mode)
                    assertEquals(original.copy(remainingPrints = 4), accepted)
                } else {
                    assertEquals("Voucher is for ${issuedMode.displayName} only", (result as VoucherRedemption.Rejected).message)
                }
                assertEquals(5, original.remainingPrints)
            }
        }
    }

    @Test fun legacyVouchersRequireAssignmentForEveryModeAndAssignmentPreservesDetails() {
        val original = voucher(mode = null)
        assertEquals("Mode not assigned", original.modeLabel)
        for (mode in KioskModeMenu.modes) {
            val rejected = original.redeem(mode, 1, expired = false) as VoucherRedemption.Rejected
            assertTrue(rejected.message.contains("Ask Admin"))
            val assigned = original.copy(mode = mode)
            assertEquals(original, assigned.copy(mode = null))
            assertEquals(mode.displayName, assigned.modeLabel)
            val accepted = assigned.redeem(mode, 1, expired = false) as VoucherRedemption.Accepted
            assertEquals(4, accepted.voucher.remainingPrints)
        }
        assertEquals(5, original.remainingPrints)
        assertNull(original.mode)
    }

    @Test fun storedModeRestoresAllCustomerModesAndUnknownOrMissingValuesRequireAssignment() {
        for (mode in KioskModeMenu.modes) assertEquals(mode, VoucherCode.restoreMode(mode.name))
        for (saved in listOf(null, "", "null", "ALL", "PHOTOBOOTH_WRONG", "LIVE_CAMERA", "photobooth")) {
            assertNull(VoucherCode.restoreMode(saved))
        }
    }

    @Test fun receiptVoucherDebitsPhysicalCopiesAndKeepsModeAcrossRepeatedRedemptions() {
        val original = voucher(KioskMode.RECEIPTBOOTH, credits = 5)
        val first = original.redeem(KioskMode.RECEIPTBOOTH, 3, expired = false) as VoucherRedemption.Accepted
        assertEquals(2, first.voucher.remainingPrints)
        val rejected = first.voucher.redeem(KioskMode.RECEIPTBOOTH, 3, expired = false) as VoucherRedemption.Rejected
        assertEquals("Not enough prints left", rejected.message)
        assertEquals(2, first.voucher.remainingPrints)
        val last = first.voucher.redeem(KioskMode.RECEIPTBOOTH, 2, expired = false) as VoucherRedemption.Accepted
        assertEquals(0, last.voucher.remainingPrints)
        assertEquals(original.copy(remainingPrints = 0), last.voucher)
        assertTrue(last.voucher.redeem(KioskMode.RECEIPTBOOTH, 1, expired = false) is VoucherRedemption.Rejected)
    }

    @Test fun newspaperVoucherUsesOneCreditPerA4Page() {
        val original = voucher(KioskMode.NEWSPAPER, credits = 4)
        val redeemed = original.redeem(KioskMode.NEWSPAPER, 1, expired = false) as VoucherRedemption.Accepted
        assertEquals(3, redeemed.voucher.remainingPrints)
        assertTrue(original.redeem(KioskMode.RECEIPTBOOTH, 1, expired = false) is VoucherRedemption.Rejected)
    }

    @Test fun expiredAndInsufficientVouchersNeverProduceUpdatedBalances() {
        for (mode in KioskModeMenu.modes) {
            val original = voucher(mode, credits = 1)
            assertEquals("Voucher expired", (original.redeem(mode, 1, expired = true) as VoucherRedemption.Rejected).message)
            assertEquals("Not enough prints left", (original.redeem(mode, 2, expired = false) as VoucherRedemption.Rejected).message)
            assertEquals(1, original.remainingPrints)
        }
    }

    @Test(expected = IllegalArgumentException::class) fun liveCameraCannotIssueVouchers() {
        voucher(KioskMode.LIVE_CAMERA)
    }

    @Test(expected = IllegalArgumentException::class) fun zeroPrintRedemptionsAreRejected() {
        voucher().redeem(KioskMode.PHOTOBOOTH, 0, expired = false)
    }
}
