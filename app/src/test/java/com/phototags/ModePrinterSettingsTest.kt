package com.phototags

import org.junit.Assert.*
import org.junit.Test

class ModePrinterSettingsTest {
    private val photo = ModePrinterSettings(
        activePrinter = "EPSON_L3210",
        thermalBluetoothEnabled = false,
        bluetoothPrinterAddress = null,
        bluetoothPrintQuality = "QUALITY",
        imageMode = "COLOR",
        paperSize = "PHOTO_4R",
        mediaType = "GLOSSY_PHOTO",
        photoPrintSpeed = "BEST",
        epsonHorizontalOffsetHundredths = -12,
        epsonVerticalOffsetHundredths = 7,
        epsonBorderlessEnabled = true,
        colorBrightness = 8,
        colorVibrance = -4,
        colorContrast = 2,
        printOrientation = "LANDSCAPE",
        boothDecorPageEnabled = true,
        sessionRetakeRetryLimit = 2,
    )

    @Test fun allPhotoOutputAndFlowSettingsSurviveStorage() {
        assertEquals(photo, ModePrinterSettings.decode(photo.encode(), photo.copy(activePrinter = "CANON_G1010")))
    }

    @Test fun thermalTransportAndAddressRemainSpecificToTheirProfile() {
        val receipt = photo.copy(activePrinter = "ESC_POS_80MM", thermalBluetoothEnabled = true,
            bluetoothPrinterAddress = "AA:BB:CC:DD:EE:FF", imageMode = "BLACK_AND_WHITE",
            photoPrintSpeed = "BALANCED", printOrientation = "PORTRAIT", boothDecorPageEnabled = false)
        assertEquals(receipt, ModePrinterSettings.decode(receipt.encode(), photo))
        assertEquals(photo, ModePrinterSettings.decode(photo.encode(), receipt))
        assertNull(ModePrinterSettings.decode(photo.encode(), receipt).bluetoothPrinterAddress)
    }

    @Test fun profilesRoundTripIndependentlyWhenMovingBetweenAllThreeModes() {
        val profiles = mapOf(
            KioskMode.PHOTOBOOTH to photo,
            KioskMode.RECEIPTBOOTH to photo.copy(activePrinter = "ESC_POS_80MM", thermalBluetoothEnabled = true),
            KioskMode.ID_PHOTO to photo.copy(activePrinter = "CANON_G1010", paperSize = "A4", epsonBorderlessEnabled = false),
        )
        val stored = profiles.mapValues { it.value.encode() }
        for (mode in listOf(KioskMode.RECEIPTBOOTH, KioskMode.PHOTOBOOTH, KioskMode.ID_PHOTO, KioskMode.RECEIPTBOOTH)) {
            assertEquals(profiles[mode], ModePrinterSettings.decode(stored.getValue(mode), photo))
        }
    }

    @Test fun missingCorruptOrFutureStorageRetainsTheExistingDeviceSettings() {
        for (stored in listOf("", "not a profile", "format=2\nactivePrinter=ESC_POS_80MM", "format=1\ninvalid=\\uZZZZ")) {
            assertSame(photo, ModePrinterSettings.decode(stored, photo))
        }
    }

    @Test fun invalidIndividualNumbersAndBooleansFallBackWithoutLosingOtherSettings() {
        val restored = ModePrinterSettings.decode("format=1\nactivePrinter=EPSON_L121\n" +
            "epsonHorizontalOffsetHundredths=oops\nepsonBorderlessEnabled=oops\n" +
            "thermalBluetoothEnabled=oops\nsessionRetakeRetryLimit=99999999999999999999999", photo)
        assertEquals("EPSON_L121", restored.activePrinter)
        assertEquals(photo.epsonHorizontalOffsetHundredths, restored.epsonHorizontalOffsetHundredths)
        assertEquals(photo.epsonBorderlessEnabled, restored.epsonBorderlessEnabled)
        assertEquals(photo.thermalBluetoothEnabled, restored.thermalBluetoothEnabled)
        assertEquals(photo.sessionRetakeRetryLimit, restored.sessionRetakeRetryLimit)
    }
}
