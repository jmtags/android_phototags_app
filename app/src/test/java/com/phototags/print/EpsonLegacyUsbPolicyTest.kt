package com.phototags.print

import org.junit.Assert.*
import org.junit.Test

class EpsonLegacyUsbPolicyTest {
    private fun matches(model: String, pid: Int, name: String = "", vendor: Int = 0x04B8): Boolean =
        EpsonLegacyUsbPolicy.matches(model, vendor, pid, name, "EPSON", "")

    @Test fun onlyL3210AndL121PrintJobsDeferDiagnosticsAndRequirePrinterClass() {
        for (model in listOf("L3210", "L121")) {
            assertTrue(EpsonLegacyUsbPolicy.isTargetPrint(model, true))
            assertFalse(EpsonLegacyUsbPolicy.isTargetPrint(model, false))
        }
        for (model in listOf("L18050", "CANON_G1010", "DELI_ES423", "ESC_POS_80MM")) {
            assertFalse(EpsonLegacyUsbPolicy.isTargetPrint(model, true))
        }
    }

    @Test fun verifiedProductIdsWorkBeforeUsbPermissionExposesNames() {
        assertTrue(matches("L3210", 0x1188))
        assertTrue(matches("L121", 0x005E))
        assertFalse(matches("L3210", 0x1188, vendor = 0x04A9))
        assertFalse(matches("L121", 0x005E, vendor = 0x04A9))
    }

    @Test fun exactModelNamesAllowDescriptorIdentifiedVariants() {
        for (name in listOf("EPSON L3210 Series", "l3210", "USB L3210-Printer")) {
            assertTrue(matches("L3210", 0xFFFF, name))
        }
        for (name in listOf("EPSON L120 Series", "L121", "epson l121 series")) {
            assertTrue(matches("L121", 0xFFFF, name))
        }
    }

    @Test fun otherEpsonModelsCannotBeTakenByTheTargetMatcher() {
        for (name in listOf("L18050 Series", "L1210 Series", "L32100", "XP-L1210", "EPSON Printer", "")) {
            assertFalse(matches("L3210", 0x132F, name))
            assertFalse(matches("L121", 0x132F, name))
        }
        assertFalse(matches("L121", 0x1188, "L3210 Series"))
        assertFalse(matches("L3210", 0x005E, "L120 Series"))
        assertFalse(matches("L18050", 0x132F, "L18050 Series"))
    }

    @Test fun l121RecoveryUsesEscp2RemoteJobEndWithoutEscprPageCommands() {
        val bytes = EpsonLegacyUsbPolicy.createL121RecoveryCommand()
        val ascii = bytes.toString(Charsets.US_ASCII)
        assertArrayEquals(byteArrayOf(0x1B, 0x40), bytes.take(2).toByteArray())
        assertArrayEquals(byteArrayOf(0x1B, 0x40), bytes.takeLast(2).toByteArray())
        assertTrue(ascii.contains("REMOTE1JE\u0001\u0000\u0000"))
        for (escprCommand in listOf("ESCPR", "endp", "endj", "sttp", "jsnd")) {
            assertFalse(ascii.contains(escprCommand))
        }
        bytes[0] = 0
        assertEquals(0x1B.toByte(), EpsonLegacyUsbPolicy.createL121RecoveryCommand()[0])
    }
}
