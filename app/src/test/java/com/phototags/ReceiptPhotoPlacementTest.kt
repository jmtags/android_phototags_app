package com.phototags

import org.junit.Assert.*
import org.junit.Test

class ReceiptPhotoPlacementTest {
    @Test fun defaultMatchesCenteredFillCrop() {
        val b = ReceiptPhotoGeometry.bounds(600, 900, 400f, 200f, ReceiptPhotoPlacement())
        assertEquals(400f, b.width, 0.001f)
        assertEquals(600f, b.height, 0.001f)
        assertEquals(0f, b.left, 0.001f)
        assertEquals(-200f, b.top, 0.001f)
    }
    @Test fun dragCanRevealTopOfPortraitInTwoShotFrame() {
        val p = ReceiptPhotoGeometry.constrain(600, 900, 400f, 200f, ReceiptPhotoPlacement(0f, 10f))
        val b = ReceiptPhotoGeometry.bounds(600, 900, 400f, 200f, p)
        assertEquals(0f, b.top, 0.001f)
        assertEquals(1f, p.offsetY, 0.001f)
    }
    @Test fun zoomOutShowsMoreOfTheImageWithoutResizingFrame() {
        val b = ReceiptPhotoGeometry.bounds(400, 400, 400f, 400f, ReceiptPhotoPlacement(zoom = 0.5f))
        assertEquals(200f, b.width, 0.001f)
        assertEquals(100f, b.left, 0.001f)
    }
    @Test fun normalizedPositionMatchesAcrossPreviewAndPrintSizes() {
        val p = ReceiptPhotoPlacement(0.1f, 0.4f, 1.7f)
        val small = ReceiptPhotoGeometry.bounds(600, 900, 200f, 100f, p)
        val large = ReceiptPhotoGeometry.bounds(1200, 1800, 600f, 300f, p)
        assertEquals(small.left * 3, large.left, 0.001f)
        assertEquals(small.top * 3, large.top, 0.001f)
        assertEquals(small.width * 3, large.width, 0.001f)
    }
    @Test fun invalidOrExtremeInputsAreConstrained() {
        val p = ReceiptPhotoGeometry.constrain(400, 400, 400f, 400f, ReceiptPhotoPlacement(Float.NaN, 99f, 99f))
        assertEquals(4f, p.zoom, 0.001f)
        assertEquals(0f, p.offsetX, 0.001f)
        assertEquals(1.5f, p.offsetY, 0.001f)
    }
}
