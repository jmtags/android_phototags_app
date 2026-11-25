package com.phototags.print

import org.junit.Assert.*
import org.junit.Test

class ThermalUsbPhotoIdentityTest {
    private fun printer(product: String, manufacturer: String = "Generic", vid: Int = 0x1234, pid: Int = 0x5678) =
        ThermalUsbPhotoIdentity(vid, pid, manufacturer, product)

    @Test fun identifiedG80UsesTheG80ProfileAutomatically() {
        for (product in listOf("VOZY G80", "G80", "USB G80 Printer", "g80-bt")) {
            assertTrue(printer(product).usesG80Photo(576, null))
        }
    }

    @Test fun genericPosNeedsExplicitModelOptIn() {
        val generic = printer("POS-80")
        assertFalse(generic.usesG80Photo(576, null))
        assertTrue(generic.usesG80Photo(576, true))
        assertFalse(generic.usesG80Photo(576, false))
    }

    @Test fun otherPrinterNamesAndSimilarModelNumbersRemainGeneric() {
        for (product in listOf("DELI ES423", "Epson L3210", "Canon G1010", "VOZY G800", "G80S", "Receipt Printer")) {
            assertFalse(printer(product).usesG80Photo(576, null))
        }
    }

    @Test fun fortyEightMillimeterJobsNeverInheritTheEightyMillimeterOverride() {
        assertFalse(printer("VOZY G80").usesG80Photo(384, null))
        assertFalse(printer("POS-80").usesG80Photo(384, true))
    }

    @Test fun explicitOptOutPreservesTheGenericConverter() {
        assertFalse(printer("VOZY G80").usesG80Photo(576, false))
    }

    @Test fun optInIsBoundToIdsAndDescriptorsRatherThanAllUsbPrinters() {
        val source = printer("POS-80")
        val enabled = mapOf(source.preferenceKey to true)
        for (other in listOf(printer("POS-80", vid = 0x1235), printer("POS-80", pid = 0x5679),
            printer("ES423"), printer("POS-80", manufacturer = "Other"))) {
            assertNotEquals(source.preferenceKey, other.preferenceKey)
            assertFalse(other.usesG80Photo(576, enabled[other.preferenceKey]))
        }
        assertTrue(source.usesG80Photo(576, enabled[source.preferenceKey]))
    }

    @Test fun descriptorCapitalizationAndSurroundingWhitespaceDoNotLoseTheSavedProfile() {
        assertEquals(printer("POS-80", "GENERIC").preferenceKey, printer(" pos-80 ", " generic ").preferenceKey)
        assertEquals(64, printer("POS-80").preferenceKey.length)
    }

    @Test fun brandNameAloneDoesNotAssumeAG80Model() {
        assertFalse(printer("Receipt Printer", manufacturer = "VOZY").usesG80Photo(576, null))
        assertTrue(printer("G80", manufacturer = "VOZY").usesG80Photo(576, null))
    }
}
