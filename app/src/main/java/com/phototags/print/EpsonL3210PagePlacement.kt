package com.phototags.print

/** Places the existing 268 x 408 point composition on L3210 paper without page-cover enlargement. */
internal object EpsonL3210PagePlacement {
    data class Margins(
        val left: Double = 0.0,
        val top: Double = 0.0,
        val right: Double = 0.0,
        val bottom: Double = 0.0,
    )

    data class Placement(val left: Double, val top: Double, val width: Double, val height: Double) {
        val right: Double get() = left + width
        val bottom: Double get() = top + height
    }

    /**
     * Dimensions and margins are raster dots in paper coordinates. Source pixels
     * describe aspect only, so decoding a saved photo at a smaller size does not
     * change its physical footprint. Calibration offsets intentionally allow crop.
     */
    fun place(
        sourceWidth: Int,
        sourceHeight: Int,
        pageWidthDots: Int,
        pageHeightDots: Int,
        dpi: Int,
        margins: Margins = Margins(),
        xOffsetInches: Double = 0.0,
        yOffsetInches: Double = 0.0,
    ): Placement {
        require(sourceWidth > 0 && sourceHeight > 0)
        require(pageWidthDots > 0 && pageHeightDots > 0 && dpi > 0)
        require(listOf(margins.left, margins.top, margins.right, margins.bottom).all { it.isFinite() && it >= 0.0 })
        require(xOffsetInches.isFinite() && yOffsetInches.isFinite())
        val viewportWidth = pageWidthDots - margins.left - margins.right
        val viewportHeight = pageHeightDots - margins.top - margins.bottom
        require(viewportWidth > 0.0 && viewportHeight > 0.0)

        val intendedWidth = 268.0 * dpi / 72.0
        val intendedHeight = 408.0 * dpi / 72.0
        val scale = minOf(
            intendedWidth / sourceWidth,
            intendedHeight / sourceHeight,
            viewportWidth / sourceWidth,
            viewportHeight / sourceHeight,
        )
        val width = sourceWidth * scale
        val height = sourceHeight * scale
        return Placement(
            left = margins.left + (viewportWidth - width) / 2.0 + xOffsetInches * dpi,
            top = margins.top + (viewportHeight - height) / 2.0 + yOffsetInches * dpi,
            width = width,
            height = height,
        )
    }
}
