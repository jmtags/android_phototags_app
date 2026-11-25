package com.phototags

import org.junit.Assert.*
import org.junit.Test
import kotlin.math.abs

class NewspaperEditorSizingTest {
    @Test fun phoneAndTabletWidthsReserveTheFullA4HeightWithoutAFixed660DpBox() {
        val expected = mapOf(240 to 339, 280 to 396, 320 to 453, 360 to 509, 390 to 552, 412 to 583, 600 to 849)
        for ((width, height) in expected) {
            assertEquals(height, NewspaperEditorSizing.heightForWidth(width, 2480, 3508))
        }
    }

    @Test fun actualPreviewRoundingLeavesLessThanOnePixelOfLetterboxAcrossPhoneDensities() {
        for (width in listOf(280, 320, 360, 412, 840, 960, 1080, 1236)) {
            val height = NewspaperEditorSizing.heightForWidth(width, 800, 1132)
            val drawnHeight = width * 1132.0 / 800
            assertTrue(abs(height - drawnHeight) <= 0.5)
        }
    }
}
