package com.phototags

import java.io.File
import org.junit.Assert.*
import org.junit.Test

class ReceiptTemplateBrandingTest {
    @Test fun toggleOffAndBlankNamesPreserveOriginalArtworkText() {
        assertNull(ReceiptTemplateBranding.companyName(false, "Acme Studio"))
        assertNull(ReceiptTemplateBranding.companyName(true, " \n\t "))
        assertEquals("PHOTOTAGS", ReceiptTemplateBranding.text("PHOTOTAGS", null))
        assertEquals("Acme Studio", ReceiptTemplateBranding.companyName(true, "  Acme\n Studio  "))
    }

    @Test fun replacesNamesInsideCreditsWithoutChangingSurroundingWording() {
        assertEquals("The Acme Studio Times", ReceiptTemplateBranding.text("The PhotoTags Times", "Acme Studio"))
        assertEquals("ACME STUDIO PIRATE CREW", ReceiptTemplateBranding.text("PHOTOTAGS PIRATE CREW", "Acme Studio"))
        assertEquals("CAPTURED & PRINTED WITH ACME STUDIO", ReceiptTemplateBranding.text("CAPTURED & PRINTED WITH PHOTOTAGS", "Acme Studio"))
    }

    @Test fun customWordingAndExplicitBlankOverridesRemainIntact() {
        assertEquals("OUR SCHOOL", ReceiptTemplateBranding.text("OUR SCHOOL", "Acme"))
        assertEquals("", ReceiptTemplateBranding.text("", "Acme"))
        assertEquals("PhotoTagsville", ReceiptTemplateBranding.text("PhotoTagsville", "Acme"))
    }

    @Test fun punctuationAndLongUnicodeNamesAreLiteralAndNotTruncated() {
        val name = "Caf\u00e9 \$mile \\ Photo Studio & Friends - Celebration Memories International"
        assertEquals(name.uppercase(java.util.Locale.ROOT), ReceiptTemplateBranding.text("PHOTOTAGS", name))
    }

    @Test fun everyBuiltInDesignHasBrandRegionsOutsideItsPhotoArea() {
        val source = File("src/main/java/com/phototags/MainActivity.kt").readText()
        val start = source.indexOf("    private enum class ReceiptboothDesignTemplate(")
        val end = source.indexOf("    private enum class ReceiptTemplateTextStyle", start)
        val designs = Regex("(?m)^        ([A-Z_]+)\\(.*?, (0\\.[0-9]+)f, (0\\.[0-9]+)f, (0\\.[0-9]+)f, (0\\.[0-9]+)f\\)")
            .findAll(source.substring(start, end)).associate { match ->
                match.groupValues[1] to match.groupValues.drop(2).map(String::toFloat)
            }
        assertEquals(12, designs.size)
        assertEquals(designs.keys, ReceiptTemplateBranding.regions.keys)
        for ((design, photo) in designs) {
            val regions = ReceiptTemplateBranding.regions.getValue(design)
            assertEquals(regions.size, regions.map { it.fieldId }.distinct().size)
            for (r in regions) {
                assertTrue("$design: $r", r.left >= 0 && r.top >= 0 && r.right <= 1 && r.bottom <= 1)
                assertTrue(r.left < r.right && r.top < r.bottom)
                assertFalse("$design brand overlaps photo", r.left < photo[2] && r.right > photo[0] && r.top < photo[3] && r.bottom > photo[1])
                assertFalse(ReceiptTemplateBranding.text(r.original, "Acme Studio").contains("phototags", ignoreCase = true))
            }
        }
    }
}
