package com.phototags

import java.io.File
import org.junit.Assert.*
import org.junit.Test

class NewspaperTemplateTest {
    @Test fun reusedMastheadsStayWithinTheOriginalSourceAssetsWithoutStretching() {
        val type = Class.forName("java.awt.image.BufferedImage")
        val read = Class.forName("javax.imageio.ImageIO").getMethod("read", File::class.java)
        for (template in NewspaperTemplate.entries) {
            val image = read.invoke(null, File("src/main/res/drawable-nodpi/${template.assetName}"))
            assertEquals(template.sourceWidth, type.getMethod("getWidth").invoke(image))
            assertEquals(template.sourceHeight, type.getMethod("getHeight").invoke(image))
            for (crop in NewspaperPageDesign.elements(template, 4, "NOVEMBER 25, 2026").filterIsInstance<NewspaperPageDesign.Masthead>()) {
                assertTrue(crop.crop.left >= 0 && crop.crop.top >= 0)
                assertTrue(crop.crop.right <= template.sourceWidth && crop.crop.bottom <= template.sourceHeight)
                assertEquals(crop.crop.width / crop.crop.height, crop.box.width / crop.box.height, 0.0001f)
                assertEquals(2224f, crop.box.width, 0.01f)
            }
        }
    }

    @Test fun everyTemplateCanCaptureOneTwoThreeOrFourShots() {
        for (template in NewspaperTemplate.entries) {
            assertEquals(listOf(1, 2, 3, 4), template.frameCounts)
            assertEquals(4, template.defaultFrameCount)
            for (count in 1..4) {
                assertEquals(count, NewspaperLayout.frames(count, template).size)
                val photos = NewspaperPageDesign.elements(template, count, "NOVEMBER 25, 2026")
                    .filterIsInstance<NewspaperPageDesign.Photo>()
                assertEquals((0 until count).toList(), photos.map { it.index })
                assertEquals(NewspaperLayout.frames(count, template), photos.map { it.box })
            }
            for (invalid in listOf(0, 5)) assertThrows(IllegalArgumentException::class.java) { NewspaperLayout.frames(invalid, template) }
        }
    }

    @Test fun allSixteenLayoutsHaveCaptionsCopyAndNoTextBlocksOverPhotos() {
        fun intersects(a: NewspaperLayout.Frame, b: NewspaperLayout.Frame) =
            a.left < b.right && b.left < a.right && a.top < b.bottom && b.top < a.bottom
        for (template in NewspaperTemplate.entries) for (count in 1..4) {
            val design = NewspaperPageDesign.elements(template, count, "NOVEMBER 25, 2026")
            val photos = design.filterIsInstance<NewspaperPageDesign.Photo>()
            val paragraphs = design.filterIsInstance<NewspaperPageDesign.Paragraph>()
            assertTrue(paragraphs.isNotEmpty())
            for ((i, photo) in photos.withIndex()) {
                assertTrue(photo.caption.isNotBlank())
                for (other in photos.take(i)) assertFalse(intersects(photo.box, other.box))
                for (paragraph in paragraphs) assertFalse("Text covers photo in $template/$count", intersects(photo.box, paragraph.box))
            }
            assertTrue(design.filterIsInstance<NewspaperPageDesign.Text>().any { "SIGNED WITH A SMILE" in it.value })
        }
        NewspaperDesignPreview.export()
    }

    @Test fun paragraphWrappingPreservesAllWordsAndFitsItsColumnWidth() {
        val source = "Good people make ordinary days into stories worth keeping."
        val lines = NewspaperTypesetting.wrap(source, 80f) { it.length * 5f }
        assertEquals(source, lines.joinToString(" "))
        assertTrue(lines.all { it.length * 5f <= 80f })
    }

    @Test fun savedDefaultNamesRemainCompatibleWithExistingInstallations() {
        assertEquals(4, NewspaperTemplate.entries.size)
        assertEquals(NewspaperTemplate.DAILY_MOMENT, NewspaperTemplate.restore(null))
        assertEquals(NewspaperTemplate.DAILY_MOMENT, NewspaperTemplate.restore("UNKNOWN"))
        for (template in NewspaperTemplate.entries) assertEquals(template, NewspaperTemplate.restore(template.name))
    }
}
