package com.phototags

import org.junit.Assert.*
import org.junit.Test

class KioskModeMenuTest {
    @Test fun newMenuIncludesNewspaperAfterExistingCustomerModes() {
        assertEquals(listOf(KioskMode.PHOTOBOOTH, KioskMode.RECEIPTBOOTH, KioskMode.ID_PHOTO, KioskMode.NEWSPAPER),
            KioskModeMenu.options(KioskModeMenu.restore(null, KioskMode.RECEIPTBOOTH)))
    }

    @Test fun savedVisibilityRestoresOnlyEnabledModesAndPreservesStoredNames() {
        val enabled = KioskModeMenu.restore(setOf("ID_PHOTO", "PHOTOBOOTH"), KioskMode.RECEIPTBOOTH)
        assertEquals(listOf(KioskMode.PHOTOBOOTH, KioskMode.ID_PHOTO), KioskModeMenu.options(enabled))
        assertFalse(KioskMode.RECEIPTBOOTH in enabled)
        assertEquals(enabled, KioskModeMenu.restore(enabled.map { it.name }.toSet(), KioskMode.RECEIPTBOOTH))
    }

    @Test fun liveCameraAndUnknownValuesCannotBecomeCustomerChoices() {
        val enabled = KioskModeMenu.restore(setOf("LIVE_CAMERA", "UNKNOWN", "ID_PHOTO"), KioskMode.RECEIPTBOOTH)
        assertEquals(setOf(KioskMode.ID_PHOTO), enabled)
        assertNull(KioskModeMenu.toggle(enabled, KioskMode.LIVE_CAMERA, true))
    }

    @Test fun lastVisibleModeCannotBeDisabled() {
        for (mode in KioskModeMenu.modes) {
            assertNull(KioskModeMenu.toggle(setOf(mode), mode, false))
        }
    }

    @Test fun hidingAndRestoringModesDoesNotChangeTheRemainingChoices() {
        val all = KioskModeMenu.modes.toSet()
        val reduced = KioskModeMenu.toggle(all, KioskMode.RECEIPTBOOTH, false)!!
        assertEquals(setOf(KioskMode.PHOTOBOOTH, KioskMode.ID_PHOTO, KioskMode.NEWSPAPER), reduced)
        assertEquals(all, KioskModeMenu.toggle(reduced, KioskMode.RECEIPTBOOTH, true))
        assertEquals(4, all.size) // Caller snapshots are not mutated.
    }

    @Test fun anEmptyOrInvalidSavedMenuRecoversTheExistingMode() {
        for (mode in KioskModeMenu.modes) {
            assertEquals(setOf(mode), KioskModeMenu.restore(emptySet(), mode))
            assertEquals(setOf(mode), KioskModeMenu.restore(setOf("UNKNOWN"), mode))
        }
        assertEquals(setOf(KioskMode.RECEIPTBOOTH), KioskModeMenu.restore(emptySet(), KioskMode.LIVE_CAMERA))
    }

    @Test fun eachModeCanBeTheOnlyOptionForDirectStart() {
        for (mode in KioskModeMenu.modes) {
            assertEquals(mode, KioskModeMenu.options(setOf(mode)).single())
        }
    }
}
