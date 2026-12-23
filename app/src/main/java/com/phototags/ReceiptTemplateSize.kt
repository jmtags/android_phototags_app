package com.phototags

import kotlin.math.roundToInt

/** Receipt paper roll width and optional raster image height for a saved template. */
data class ReceiptTemplateSize(val paperWidthMm: Int = 0, val imageHeightMm: Int = 0) {
    fun sanitized() = ReceiptTemplateSize(
        paperWidthMm.takeIf { it == 58 || it == 80 } ?: 0,
        imageHeightMm.takeIf { it in 40..300 } ?: 0,
    )

    fun matchesPrinter(printWidthDots: Int): Boolean = when (sanitized().paperWidthMm) {
        58 -> printWidthDots == 384
        80 -> printWidthDots == 576
        else -> true
    }

    fun templateWidthDots(printerWidthDots: Int): Int = when (sanitized().paperWidthMm) {
        58 -> 384
        80 -> 576
        else -> printerWidthDots
    }

    /** 203 dpi receipt printers use approximately eight dots per millimeter. */
    fun imageHeightDots(renderWidthDots: Int, printerWidthDots: Int): Int? {
        val size = sanitized()
        if (size.imageHeightMm == 0) return null
        return (size.imageHeightMm * 8f * renderWidthDots / size.templateWidthDots(printerWidthDots)).roundToInt().coerceAtLeast(1)
    }
}
