package com.phototags

import org.junit.Assert.*
import org.junit.Test

class ReceiptTemplateSizeTest {
    @Test fun supportsBothReceiptWidthsAndRejectsMismatch() {
        assertTrue(ReceiptTemplateSize(58, 100).matchesPrinter(384))
        assertFalse(ReceiptTemplateSize(58, 100).matchesPrinter(576))
        assertTrue(ReceiptTemplateSize(80, 100).matchesPrinter(576))
        assertFalse(ReceiptTemplateSize(80, 100).matchesPrinter(384))
        assertTrue(ReceiptTemplateSize().matchesPrinter(384))
    }

    @Test fun previewAndPrintHaveMatchingPhysicalProportions() {
        val size = ReceiptTemplateSize(80, 100)
        assertEquals(800, size.imageHeightDots(576, 576))
        assertEquals(400, size.imageHeightDots(288, 576))
        assertEquals(800, ReceiptTemplateSize(58, 100).imageHeightDots(384, 384))
        assertNull(ReceiptTemplateSize().imageHeightDots(384, 384))
        assertEquals(ReceiptTemplateSize(), ReceiptTemplateSize(42, 999).sanitized())
    }
}
