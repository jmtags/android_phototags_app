package com.phototags

import org.junit.Assert.*
import org.junit.Test

class NewspaperLayoutTest {
    @Test fun eachCountHasExactlyThatManyDistinctFramesWithinThePage() {
        for (count in 1..4) {
            val frames = NewspaperLayout.frames(count)
            assertEquals(count, frames.size)
            assertEquals(count, frames.distinct().size)
            frames.forEach { frame ->
                assertTrue(frame.left > 0 && frame.top > 0)
                assertTrue(frame.width > 0 && frame.height > 0)
                assertTrue(frame.right < NewspaperLayout.WIDTH && frame.bottom < NewspaperLayout.HEIGHT)
            }
            for (i in frames.indices) for (j in 0 until i) {
                val a = frames[i]; val b = frames[j]
                assertTrue(a.right <= b.left || b.right <= a.left || a.bottom <= b.top || b.bottom <= a.top)
            }
        }
    }

    @Test fun everyThemeUsesTheFullA4PageAndUsefulContentWidth() {
        for (template in NewspaperTemplate.entries) {
            val page = NewspaperLayout.artworkBounds(template)
            assertEquals(0f, page.left, 0f)
            assertEquals(0f, page.top, 0f)
            assertEquals(2480f, page.right, 0f)
            assertEquals(3508f, page.bottom, 0f)
            val area = NewspaperLayout.photoArea(template)
            assertTrue(area.width > NewspaperLayout.WIDTH * 0.89f)
            for (count in 1..4) {
                for (frame in NewspaperLayout.frames(count, template)) {
                    assertTrue(frame.left >= area.left && frame.right <= area.right)
                    assertTrue(frame.top >= area.top)
                    assertTrue(frame.bottom + NewspaperLayout.CAPTION_HEIGHT <= area.bottom)
                }
            }
        }
    }

    @Test fun onePhotoLeavesAnEditorialRailRatherThanEmptyPaper() {
        for (template in NewspaperTemplate.entries) {
            val frame = NewspaperLayout.frames(1, template).single()
            val rail = NewspaperLayout.editorialRail(template)
            assertTrue(frame.right < rail.left)
            val paragraphs = NewspaperPageDesign.elements(template, 1, "NOVEMBER 25, 2026")
                .filterIsInstance<NewspaperPageDesign.Paragraph>()
            assertEquals(3, paragraphs.count { it.box.left == rail.left && it.box.right == rail.right })
        }
    }

    @Test fun invalidFrameCountsCannotProduceACaptureLayout() {
        for (count in listOf(-1, 0, 5, Int.MAX_VALUE)) {
            assertThrows(IllegalArgumentException::class.java) { NewspaperLayout.frames(count) }
        }
    }

    @Test fun existingSavedMenusKeepTheirVisibilityUntilNewspaperIsEnabled() {
        val old = setOf("PHOTOBOOTH", "RECEIPTBOOTH", "ID_PHOTO")
        val restored = KioskModeMenu.restore(old, KioskMode.RECEIPTBOOTH)
        assertFalse(KioskMode.NEWSPAPER in restored)
        val enabled = KioskModeMenu.toggle(restored, KioskMode.NEWSPAPER, true)!!
        assertEquals(old + "NEWSPAPER", enabled.map { it.name }.toSet())
        assertEquals(listOf(KioskMode.NEWSPAPER), KioskModeMenu.options(setOf(KioskMode.NEWSPAPER)))
    }
}
