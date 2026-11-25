package com.phototags

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReceiptCarouselMotionTest {
    @Test fun slowReleaseUsesNearestCard() {
        assertEquals(0, ReceiptCarouselMotion.target(120, 264, 4))
        assertEquals(1, ReceiptCarouselMotion.target(150, 264, 4))
        assertEquals(3, ReceiptCarouselMotion.target(792, 264, 4))
    }

    @Test fun quickSwipeHonorsDirectionWithoutSkippingToEnd() {
        assertEquals(1, ReceiptCarouselMotion.target(40, 264, 4, 9000))
        assertEquals(1, ReceiptCarouselMotion.target(480, 264, 4, -9000))
        assertEquals(2, ReceiptCarouselMotion.target(480, 264, 4, 9000))
    }

    @Test fun reversingSwipeUsesCurrentPositionRatherThanPreviousSelection() {
        assertEquals(1, ReceiptCarouselMotion.target(410, 264, 4, -1200))
        assertEquals(2, ReceiptCarouselMotion.target(410, 264, 4, 1200))
    }

    @Test fun edgesAndSingleCardStayWithinBounds() {
        assertEquals(0, ReceiptCarouselMotion.target(0, 264, 4, -5000))
        assertEquals(3, ReceiptCarouselMotion.target(792, 264, 4, 5000))
        assertEquals(0, ReceiptCarouselMotion.target(100, 264, 1, 5000))
        assertEquals(0, ReceiptCarouselMotion.target(100, 0, 0))
    }

    @Test fun responsiveGuttersCenterBothEndsAndPreserveNeighborPeek() {
        for (viewport in listOf(180, 240, 360, 640, 1000)) {
            val card = ReceiptCarouselMotion.cardWidth(viewport, 250)
            val left = (viewport - card) / 2
            val right = viewport - card - left
            val stride = card + 14
            val contentWidth = left + 4 * card + 3 * 14 + right
            assertTrue(card < viewport)
            assertTrue(kotlin.math.abs(left - right) <= 1)
            assertEquals(3 * stride, contentWidth - viewport)
            assertEquals(0, ReceiptCarouselMotion.target(0, stride, 4))
            assertEquals(3, ReceiptCarouselMotion.target(contentWidth - viewport, stride, 4))
        }
    }
}
