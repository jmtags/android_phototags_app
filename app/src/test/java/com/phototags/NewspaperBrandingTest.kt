package com.phototags

import java.util.Locale
import org.junit.Assert.*
import org.junit.Test

class NewspaperBrandingTest {
    private val date = "NOVEMBER 28, 2026"

    @Test fun disabledOrBlankBrandingPreservesOriginalElementsExactly() {
        for (template in NewspaperTemplate.entries) for (count in 1..4) {
            val original = NewspaperPageDesign.elements(template, count, date, NewspaperZodiac.GOAT)
            for (name in listOf(null, "", "   ", TemplateBrandingText.companyName(false, "Acme"))) {
                assertEquals(original, NewspaperPageDesign.elements(template, count, date, NewspaperZodiac.GOAT, name))
            }
        }
    }

    @Test fun everyTemplateAndShotCountUsesCompanyBrandingWithOrWithoutAnyZodiacReading() {
        for (sign in listOf<NewspaperZodiac?>(null) + NewspaperZodiac.entries)
            for (template in NewspaperTemplate.entries) for (count in 1..4) {
                val elements = NewspaperPageDesign.elements(template, count, date, sign, "Acme Studio")
                val labels = elements.filterIsInstance<NewspaperPageDesign.Text>()
                assertFalse("$template/$count/$sign", labels.any { it.value.contains("phototags", ignoreCase = true) })
                assertTrue(labels.any { it.value.contains("ACME STUDIO") })
                when (template) {
                    NewspaperTemplate.FRONT_PAGE -> assertTrue(labels.any { it.value == "The Acme Studio Times" })
                    NewspaperTemplate.EVERYDAY_ICON -> assertTrue(labels.any { it.value == "ACME STUDIO" })
                    NewspaperTemplate.WANTED -> assertTrue(labels.any { it.value == "ACME STUDIO SHERIFF'S OFFICE" })
                    NewspaperTemplate.DAILY_MOMENT -> assertTrue(labels.any { it.value == "THE DAILY MOMENT" })
                }
                // The Wanted image is the unbranded word WANTED and stays as artwork.
                assertTrue(elements.filterIsInstance<NewspaperPageDesign.Masthead>().all { it.template == NewspaperTemplate.WANTED })
            }
    }

    @Test fun brandingPreservesPhotosFramesCaptionsZodiacCopySignaturesAndLayoutGeometry() {
        for (template in NewspaperTemplate.entries) for (count in 1..4) {
            val original = NewspaperPageDesign.elements(template, count, date, NewspaperZodiac.RAT)
            val branded = NewspaperPageDesign.elements(template, count, date, NewspaperZodiac.RAT, "Acme Studio")
            assertEquals(original.size, branded.size)
            for ((before, after) in original.zip(branded)) {
                when (before) {
                    is NewspaperPageDesign.Text -> {
                        assertTrue(after is NewspaperPageDesign.Text)
                        after as NewspaperPageDesign.Text
                        assertEquals(before, after.copy(value = before.value))
                        assertEquals(TemplateBrandingText.replace(before.value, "Acme Studio"), after.value)
                    }
                    is NewspaperPageDesign.Masthead -> {
                        if (before.template == NewspaperTemplate.WANTED) assertEquals(before, after)
                        else {
                            after as NewspaperPageDesign.Text
                            assertEquals(before.box.left, after.x, 0f)
                            assertEquals(before.box.width, after.width, 0f)
                            assertTrue(after.baseline > before.box.top && after.baseline < before.box.bottom)
                            assertTrue(after.baseline - after.size >= before.box.top)
                            assertEquals(NewspaperPageDesign.Font.BOLD, after.font)
                            assertTrue(after.centered)
                        }
                    }
                    else -> assertEquals(before, after)
                }
            }
        }
    }

    @Test fun longNamesAndPunctuationRemainLiteralAndAreNotTruncated() {
        val name = "Caf\u00e9 \$mile \\ Photo Studio & Friends - Celebration Memories International"
        for (template in NewspaperTemplate.entries) {
            val labels = NewspaperPageDesign.elements(template, 4, date, brandingName = name)
                .filterIsInstance<NewspaperPageDesign.Text>()
            assertTrue(labels.any { name.uppercase(Locale.ROOT) in it.value })
            if (template == NewspaperTemplate.FRONT_PAGE) assertTrue(labels.any { it.value == "The $name Times" })
        }
    }

    @Test fun brandedDesignReviewExportsBothGeneralAndPersonalReadings() {
        NewspaperDesignPreview.export(brandingName = "Acme Studio")
        NewspaperDesignPreview.export(NewspaperZodiac.GOAT, brandingName = "Acme Studio")
        val general = java.io.File("build/reports/newspaper/a4-layouts-branded.html").readText()
        val personal = java.io.File("build/reports/newspaper/zodiac-goat-branded.html").readText()
        assertTrue(general.contains("The Acme Studio Times"))
        assertTrue(general.contains("A FRESH CHAPTER"))
        assertTrue(personal.contains("The Acme Studio Times"))
        assertTrue(personal.contains("2027 CHINESE ZODIAC OUTLOOK"))
    }
}
