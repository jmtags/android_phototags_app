package com.phototags.print

import org.junit.Assert.assertEquals
import org.junit.Test
import com.phototags.print.PrintFailureRecovery.Destination.*

class PrintFailureRecoveryTest {
    @Test fun disconnectedBluetoothReceiptContinuesEvenWhenSubmittedFlagWasCleared() {
        assertEquals(DOWNLOAD, PrintFailureRecovery.destination(true, true, true, false))
    }
    @Test fun missingUsbReceiptContinuesToDownload() {
        assertEquals(DOWNLOAD, PrintFailureRecovery.destination(true, true, true, true))
    }
    @Test fun receiptPreparationFailureCannotReenterCaptureOrAutoPrint() {
        assertEquals(DOWNLOAD, PrintFailureRecovery.destination(true, true, false, false))
    }
    @Test fun unrelatedPrinterDiagnosticsDoNotNavigateAway() {
        assertEquals(NONE, PrintFailureRecovery.destination(true, false, false, false))
    }
    @Test fun otherBoothPreparationRecoveryIsPreserved() {
        assertEquals(REVIEW, PrintFailureRecovery.destination(false, true, true, false))
        assertEquals(DOWNLOAD, PrintFailureRecovery.destination(false, true, true, true))
    }
}
