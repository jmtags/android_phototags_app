package com.phototags

import java.io.StringReader
import java.io.StringWriter
import java.util.Properties

/** Per-mode output and flow settings. Camera selection and screen orientation stay shared. */
internal data class ModePrinterSettings(
    val activePrinter: String,
    val thermalBluetoothEnabled: Boolean,
    val bluetoothPrinterAddress: String?,
    val bluetoothPrintQuality: String,
    val imageMode: String,
    val paperSize: String,
    val mediaType: String,
    val photoPrintSpeed: String,
    val epsonHorizontalOffsetHundredths: Int,
    val epsonVerticalOffsetHundredths: Int,
    val epsonBorderlessEnabled: Boolean,
    val colorBrightness: Int,
    val colorVibrance: Int,
    val colorContrast: Int,
    val printOrientation: String,
    val boothDecorPageEnabled: Boolean,
    val sessionRetakeRetryLimit: Int,
) {
    fun encode(): String = StringWriter().also { writer ->
        Properties().apply {
            setProperty("format", "1")
            setProperty("activePrinter", activePrinter)
            setProperty("thermalBluetoothEnabled", thermalBluetoothEnabled.toString())
            bluetoothPrinterAddress?.let { setProperty("bluetoothPrinterAddress", it) }
            setProperty("bluetoothPrintQuality", bluetoothPrintQuality)
            setProperty("imageMode", imageMode)
            setProperty("paperSize", paperSize)
            setProperty("mediaType", mediaType)
            setProperty("photoPrintSpeed", photoPrintSpeed)
            setProperty("epsonHorizontalOffsetHundredths", epsonHorizontalOffsetHundredths.toString())
            setProperty("epsonVerticalOffsetHundredths", epsonVerticalOffsetHundredths.toString())
            setProperty("epsonBorderlessEnabled", epsonBorderlessEnabled.toString())
            setProperty("colorBrightness", colorBrightness.toString())
            setProperty("colorVibrance", colorVibrance.toString())
            setProperty("colorContrast", colorContrast.toString())
            setProperty("printOrientation", printOrientation)
            setProperty("boothDecorPageEnabled", boothDecorPageEnabled.toString())
            setProperty("sessionRetakeRetryLimit", sessionRetakeRetryLimit.toString())
        }.store(writer, null)
    }.toString()

    companion object {
        fun decode(encoded: String, fallback: ModePrinterSettings): ModePrinterSettings {
            val values = try { Properties().apply { load(StringReader(encoded)) } }
                catch (_: IllegalArgumentException) { return fallback }
            if (values.getProperty("format") != "1") return fallback
            return ModePrinterSettings(
                activePrinter = values.getProperty("activePrinter") ?: fallback.activePrinter,
                thermalBluetoothEnabled = values.getProperty("thermalBluetoothEnabled")?.toBooleanStrictOrNull() ?: fallback.thermalBluetoothEnabled,
                bluetoothPrinterAddress = values.getProperty("bluetoothPrinterAddress"),
                bluetoothPrintQuality = values.getProperty("bluetoothPrintQuality") ?: fallback.bluetoothPrintQuality,
                imageMode = values.getProperty("imageMode") ?: fallback.imageMode,
                paperSize = values.getProperty("paperSize") ?: fallback.paperSize,
                mediaType = values.getProperty("mediaType") ?: fallback.mediaType,
                photoPrintSpeed = values.getProperty("photoPrintSpeed") ?: fallback.photoPrintSpeed,
                epsonHorizontalOffsetHundredths = values.getProperty("epsonHorizontalOffsetHundredths")?.toIntOrNull() ?: fallback.epsonHorizontalOffsetHundredths,
                epsonVerticalOffsetHundredths = values.getProperty("epsonVerticalOffsetHundredths")?.toIntOrNull() ?: fallback.epsonVerticalOffsetHundredths,
                epsonBorderlessEnabled = values.getProperty("epsonBorderlessEnabled")?.toBooleanStrictOrNull() ?: fallback.epsonBorderlessEnabled,
                colorBrightness = values.getProperty("colorBrightness")?.toIntOrNull() ?: fallback.colorBrightness,
                colorVibrance = values.getProperty("colorVibrance")?.toIntOrNull() ?: fallback.colorVibrance,
                colorContrast = values.getProperty("colorContrast")?.toIntOrNull() ?: fallback.colorContrast,
                printOrientation = values.getProperty("printOrientation") ?: fallback.printOrientation,
                boothDecorPageEnabled = values.getProperty("boothDecorPageEnabled")?.toBooleanStrictOrNull() ?: fallback.boothDecorPageEnabled,
                sessionRetakeRetryLimit = values.getProperty("sessionRetakeRetryLimit")?.toIntOrNull() ?: fallback.sessionRetakeRetryLimit,
            )
        }
    }
}
