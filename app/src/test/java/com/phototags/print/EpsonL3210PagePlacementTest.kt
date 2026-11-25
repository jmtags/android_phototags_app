package com.phototags.print

import org.junit.Assert.*
import org.junit.Test

class EpsonL3210PagePlacementTest {
    private fun place(
        width: Int = 1116,
        height: Int = 1696,
        dpi: Int = 360,
        margins: EpsonL3210PagePlacement.Margins = EpsonL3210PagePlacement.Margins(),
        x: Double = 0.0,
        y: Double = 0.0,
    ) = EpsonL3210PagePlacement.place(width, height, dpi * 4, dpi * 6, dpi, margins, x, y)

    @Test fun existingPrintableCompositionRetainsItsPhysicalSizeAndCenteredMargins() {
        val result = place()
        assertEquals(1340.0, result.width, 0.000001)
        assertEquals(2036.415770609319, result.height, 0.000001)
        assertEquals(50.0, result.left, 0.000001)
        assertEquals(result.left, 1440.0 - result.right, 0.000001)
        assertEquals(result.top, 2160.0 - result.bottom, 0.000001)
        assertEquals(1116.0 / 1696.0, result.width / result.height, 0.000000001)
        assertTrue(result.top > 60.0)
    }

    @Test fun resizedSavedPhotoKeepsTheSamePaperFootprint() {
        val original = place()
        val decoded = place(width = 558, height = 848)
        assertEquals(original, decoded)
        val higherResolution = place(width = 2232, height = 3392)
        assertEquals(original, higherResolution)
    }

    @Test fun twoInchIdPortraitStaysWithinOneRasterDotOfItsNominalSize() {
        for (dpi in listOf(360, 720)) {
            val result = place(dpi = dpi)
            val portraitWidth = 600.0 / 1116.0 * result.width
            assertEquals(dpi * 2.0, portraitWidth, 1.0)
            val resizedPortraitWidth = 300.0 / 558.0 * place(width = 558, height = 848, dpi = dpi).width
            assertEquals(portraitWidth, resizedPortraitWidth, 0.000001)
        }
    }

    @Test fun highResolutionDoublesGeometryWithoutChangingItsPhysicalSize() {
        val normal = place(dpi = 360)
        val high = place(dpi = 720)
        assertEquals(normal.left * 2, high.left, 0.000001)
        assertEquals(normal.top * 2, high.top, 0.000001)
        assertEquals(normal.width * 2, high.width, 0.000001)
        assertEquals(normal.height * 2, high.height, 0.000001)
    }

    @Test fun threeMillimeterMarginsDoNotCropTheAlreadySmallerComposition() {
        val margin = 3.0 * 360.0 / 25.4
        val result = place(margins = EpsonL3210PagePlacement.Margins(margin, margin, margin, margin))
        val normal = place()
        assertEquals(normal.left, result.left, 0.000001)
        assertEquals(normal.top, result.top, 0.000001)
        assertEquals(normal.width, result.width, 0.000001)
        assertEquals(normal.height, result.height, 0.000001)
        assertTrue(result.left >= margin)
        assertTrue(result.top >= margin)
        assertTrue(result.right <= 1440 - margin)
        assertTrue(result.bottom <= 2160 - margin)
    }

    @Test fun smallerAsymmetricViewportContainsTheCompleteImageAndCentersWithinItsOrigin() {
        val margins = EpsonL3210PagePlacement.Margins(left = 100.0, top = 200.0, right = 200.0, bottom = 300.0)
        val result = place(margins = margins)
        assertTrue(result.left >= margins.left - 0.000001)
        assertTrue(result.top >= margins.top - 0.000001)
        assertTrue(result.right <= 1440 - margins.right + 0.000001)
        assertTrue(result.bottom <= 2160 - margins.bottom + 0.000001)
        assertEquals(result.left - margins.left, 1440 - margins.right - result.right, 0.000001)
        assertEquals(result.top - margins.top, 2160 - margins.bottom - result.bottom, 0.000001)
        assertEquals(1116.0 / 1696.0, result.width / result.height, 0.000000001)
        assertTrue(result.width < place().width)
    }

    @Test fun explicitCalibrationOffsetsTranslateWithoutRescalingOrSilentlyClamping() {
        val centered = place()
        val shifted = place(x = -0.5, y = 0.25)
        assertEquals(centered.left - 180.0, shifted.left, 0.000001)
        assertEquals(centered.top + 90.0, shifted.top, 0.000001)
        assertEquals(centered.width, shifted.width, 0.000001)
        assertEquals(centered.height, shifted.height, 0.000001)
        assertTrue(shifted.left < 0.0)
        assertTrue(shifted.bottom > 2160.0)
    }

    @Test fun alternateSourceAspectUsesContainWithinTheIntendedPhysicalArea() {
        val landscape = place(width = 1696, height = 1116)
        assertEquals(1340.0, landscape.width, 0.000001)
        assertTrue(landscape.height < 2040.0)
        assertEquals(1696.0 / 1116.0, landscape.width / landscape.height, 0.000000001)
        assertEquals(landscape.top, 2160.0 - landscape.bottom, 0.000001)
    }

    @Test fun invalidSourceViewportAndCalibrationValuesAreRejected() {
        assertThrows(IllegalArgumentException::class.java) { place(width = 0) }
        assertThrows(IllegalArgumentException::class.java) { place(height = -1) }
        assertThrows(IllegalArgumentException::class.java) { place(dpi = 0) }
        assertThrows(IllegalArgumentException::class.java) { place(x = Double.NaN) }
        assertThrows(IllegalArgumentException::class.java) { place(y = Double.POSITIVE_INFINITY) }
        assertThrows(IllegalArgumentException::class.java) { place(margins = EpsonL3210PagePlacement.Margins(left = -1.0)) }
        assertThrows(IllegalArgumentException::class.java) { place(margins = EpsonL3210PagePlacement.Margins(top = Double.NaN)) }
        assertThrows(IllegalArgumentException::class.java) { place(margins = EpsonL3210PagePlacement.Margins(left = 1440.0)) }
    }
}
