package com.phototags

import java.io.File
import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class NewspaperZodiacTest {
    @Test fun januaryAndFebruaryBirthdaysUseTheChineseNewYearBoundary() {
        val cases = mapOf(
            "1901-01-01" to NewspaperZodiac.RAT,
            "1901-02-18" to NewspaperZodiac.RAT,
            "1901-02-19" to NewspaperZodiac.OX,
            "1984-02-01" to NewspaperZodiac.PIG,
            "1984-02-02" to NewspaperZodiac.RAT,
            "1990-01-26" to NewspaperZodiac.SNAKE,
            "1990-01-27" to NewspaperZodiac.HORSE,
            "2000-02-04" to NewspaperZodiac.RABBIT,
            "2000-02-05" to NewspaperZodiac.DRAGON,
            "2000-02-29" to NewspaperZodiac.DRAGON,
            "2012-01-22" to NewspaperZodiac.RABBIT,
            "2012-01-23" to NewspaperZodiac.DRAGON,
            // Li Chun is February 4 in 2027, but this feature uses Chinese New Year.
            "2027-02-04" to NewspaperZodiac.HORSE,
            "2027-02-05" to NewspaperZodiac.HORSE,
            "2027-02-06" to NewspaperZodiac.GOAT,
            "2027-12-31" to NewspaperZodiac.GOAT,
            "2100-12-31" to NewspaperZodiac.MONKEY,
        )
        for ((date, expected) in cases) assertEquals(date, expected, NewspaperOutlook.animalForBirthDate(LocalDate.parse(date)))
    }

    @Test fun allTwoHundredBundledBoundariesMatchThePublishedCalendarFacts() {
        val rows = File("../docs/newspaper-zodiac/chinese-new-year.csv").readLines().drop(1).filter { it.isNotBlank() }
        assertEquals(200, rows.size)
        for (row in rows) {
            val (yearText, dateText) = row.split(',')
            val year = yearText.toInt()
            val date = LocalDate.parse(dateText)
            assertEquals(date, NewspaperZodiacCalendar.newYear(year))
            assertTrue(date >= LocalDate.of(year, 1, 21) && date <= LocalDate.of(year, 2, 20))
            val before = requireNotNull(NewspaperOutlook.animalForBirthDate(date.minusDays(1)))
            val after = requireNotNull(NewspaperOutlook.animalForBirthDate(date))
            assertEquals(NewspaperZodiac.entries[(before.ordinal + 1) % 12], after)
            assertEquals(after, NewspaperOutlook.animalForBirthDate(date.plusDays(1)))
            assertEquals(after, NewspaperOutlook.animalForBirthDate(LocalDate.of(year, 12, 31)))
        }
    }

    @Test fun unsupportedDatesReturnNoSignSoTheUiCanOfferManualSelectionOrGeneralText() {
        for (date in listOf("1800-03-01", "1900-12-31", "2101-01-01", "2200-01-01")) {
            assertNull(NewspaperOutlook.animalForBirthDate(LocalDate.parse(date)))
        }
        assertNotNull(NewspaperOutlook.animalForBirthDate(LocalDate.parse("1901-01-01")))
        assertNotNull(NewspaperOutlook.animalForBirthDate(LocalDate.parse("2100-12-31")))
    }

    @Test fun allTwelveReadingsAreShortDistinctAndHaveArtworkThemeAndLuckyColor() {
        assertEquals(listOf("Rat", "Ox", "Tiger", "Rabbit", "Dragon", "Snake", "Horse", "Goat", "Monkey", "Rooster", "Dog", "Pig"), NewspaperZodiac.entries.map { it.displayName })
        assertEquals(12, NewspaperZodiac.entries.map { it.outlook }.distinct().size)
        assertEquals(12, NewspaperZodiac.entries.map { NewspaperZodiacArtwork.path(it) }.distinct().size)
        for (animal in NewspaperZodiac.entries) {
            assertTrue(animal.outlook.length in 80..195)
            assertTrue("Fire Goat year" in animal.outlook)
            assertTrue(animal.theme.isNotBlank() && animal.luckyColor.isNotBlank())
            assertTrue(NewspaperZodiacArtwork.path(animal).startsWith("M"))
        }
        assertTrue("February 6, 2027" in NewspaperOutlook.YEAR_NOTE)
        assertTrue("entertainment" in NewspaperOutlook.ENTERTAINMENT)
    }

    @Test fun personalAndGeneralReadingsFitAllSixteenLayoutsWithoutCoveringPhotosOrSignatures() {
        val readings = listOf<NewspaperZodiac?>(null) + NewspaperZodiac.entries
        // Android's Kotlin compile classpath excludes java.desktop; access host font metrics
        // reflectively, as the existing masthead tests do for ImageIO.
        val fontType = Class.forName("java.awt.Font")
        val contextType = Class.forName("java.awt.font.FontRenderContext")
        val transformType = Class.forName("java.awt.geom.AffineTransform")
        val context = contextType.getConstructor(transformType, Boolean::class.javaPrimitiveType, Boolean::class.javaPrimitiveType)
            .newInstance(null, true, true)
        val baseFont = fontType.getConstructor(String::class.java, Int::class.javaPrimitiveType, Int::class.javaPrimitiveType)
            .newInstance("Serif", 0, 1)
        val deriveFont = fontType.getMethod("deriveFont", Float::class.javaPrimitiveType)
        val stringBounds = fontType.getMethod("getStringBounds", String::class.java, contextType)
        val getWidth = Class.forName("java.awt.geom.Rectangle2D").getMethod("getWidth")
        fun intersects(a: NewspaperLayout.Frame, b: NewspaperLayout.Frame) =
            a.left < b.right && b.left < a.right && a.top < b.bottom && b.top < a.bottom
        for (animal in readings) for (template in NewspaperTemplate.entries) for (count in 1..4) {
            val elements = NewspaperPageDesign.elements(template, count, "NOVEMBER 25, 2026", animal)
            val photos = elements.filterIsInstance<NewspaperPageDesign.Photo>().map {
                it.box.copy(bottom = it.box.bottom + NewspaperLayout.CAPTION_HEIGHT)
            }
            val body = elements.filterIsInstance<NewspaperPageDesign.Paragraph>().single {
                it.value == (animal?.outlook ?: NewspaperOutlook.GENERAL)
            }
            for (photo in photos) assertFalse("Reading overlaps $template/$count", intersects(body.box, photo))
            assertTrue(body.box.bottom < 3100f)
            var size = body.size
            var lines: List<String>
            while (true) {
                val font = deriveFont.invoke(baseFont, size)
                lines = NewspaperTypesetting.wrap(body.value, body.box.width) {
                    (getWidth.invoke(stringBounds.invoke(font, it, context)) as Double).toFloat()
                }
                if (lines.size * size * 1.32f <= body.box.height || size <= 30f) break
                size--
            }
            assertEquals(body.value, lines.joinToString(" "))
            assertTrue("Reading clipped: $template/$count/$animal", lines.size * size * 1.32f <= body.box.height)
            val icons = elements.filterIsInstance<NewspaperPageDesign.ZodiacIcon>()
            assertEquals(if (animal == null) 0 else 1, icons.size)
            for (icon in icons) {
                assertEquals(animal, icon.animal)
                assertFalse(intersects(body.box, icon.box))
                for (photo in photos) assertFalse(intersects(photo, icon.box))
            }
            if (animal != null) {
                val copy = elements.filterIsInstance<NewspaperPageDesign.Text>().map { it.value }
                assertTrue(copy.any { animal.theme in it })
                assertTrue(copy.any { animal.luckyColor in it })
                assertTrue(NewspaperOutlook.ENTERTAINMENT in copy)
            }
        }
    }

    @Test fun skippingUsesTheExactRequestedGeneralCopyAndNoPersonalSign() {
        val expected = "A fresh year brings new moments to enjoy, people to appreciate, and memories worth keeping. Make room for a little adventure and let the good times unfold."
        assertEquals(expected, NewspaperOutlook.GENERAL)
        for (template in NewspaperTemplate.entries) {
            val elements = NewspaperPageDesign.elements(template, 4, "NOVEMBER 25, 2026")
            assertEquals(1, elements.filterIsInstance<NewspaperPageDesign.Paragraph>().count { it.value == expected })
            assertTrue(elements.none { it is NewspaperPageDesign.ZodiacIcon })
        }
    }

    @Test fun exportPersonalReadingAndIllustrationsForVisualReview() {
        NewspaperDesignPreview.export(NewspaperZodiac.GOAT)
        val cards = NewspaperZodiac.entries.joinToString("\n") { animal ->
            "<div><svg viewBox='0 0 100 100'><path d='${NewspaperZodiacArtwork.path(animal)}'/></svg><p>${animal.displayName}</p></div>"
        }
        File("build/reports/newspaper/zodiac-illustrations.html").apply { parentFile.mkdirs() }.writeText(
            "<!doctype html><meta charset='utf-8'><title>PhotoTags zodiac illustrations</title>" +
                "<style>body{display:grid;grid-template-columns:repeat(4,160px);gap:20px;font:20px Georgia;background:#eee}div{text-align:center;background:white;padding:10px}svg{width:130px;height:130px}path{fill:none;stroke:#111;stroke-width:3;stroke-linecap:round;stroke-linejoin:round}</style>$cards"
        )
    }
}
