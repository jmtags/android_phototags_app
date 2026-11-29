package com.phototags

import org.junit.Assert.*
import org.junit.Test

class NewspaperAdminLayoutTest {
    @Test fun untouchedLayoutsMatchEveryExistingDesignAndReading() {
        for (template in NewspaperTemplate.entries) for (count in 1..4)
            for (sign in listOf<NewspaperZodiac?>(null) + NewspaperZodiac.entries) {
                val layout = NewspaperAdminLayout.create(template, count)
                assertTrue(layout.validFrames(layout.frames))
                for (brand in listOf(null, "Acme Studio")) assertEquals(
                    NewspaperPageDesign.elements(template, count, "TEST DATE", sign, brand),
                    layout.elements("TEST DATE", sign, brand))
            }
    }

    @Test fun editedFramesAndUnicodeWordingSurviveTheSameLocalLibraryCodec() {
        var layout = NewspaperAdminLayout.create(NewspaperTemplate.FRONT_PAGE, 4)
        layout = layout.withText(layout.fields().first().key, "Our celebration \u00e9 \u4f60\u597d")
            .adjustFrame(0, -100f, -100f, resize = true)
        val theme = SavedBoothTheme("newspaper", "Wedding", "November", SavedBoothTheme.Mode.NEWSPAPER,
            layout = layout.toFields())
        val photo = SavedBoothTheme("photo", "Photo", "", SavedBoothTheme.Mode.PHOTOBOOTH, layout = mapOf("frames" to "legacy"))
        val stored = SavedBoothThemes.decode(SavedBoothThemes.encode(listOf(photo, theme)))
        assertEquals(photo, stored[0])
        assertEquals(layout, NewspaperAdminLayout.fromFields(stored[1].layout))
        assertEquals(listOf(theme), SavedBoothThemes.choices(stored, SavedBoothTheme.Mode.NEWSPAPER))
        assertEquals(listOf(photo), SavedBoothThemes.choices(stored, SavedBoothTheme.Mode.PHOTOBOOTH))
    }

    @Test fun resizingThenMovingStaysOutsideTheReadingHeaderAndStoryColumns() {
        for (template in NewspaperTemplate.entries) for (count in 1..4) {
            val original = NewspaperAdminLayout.create(template, count)
            var edited = original.adjustFrame(0, -150f, -150f, resize = true)
            assertNotEquals(original.frames, edited.frames)
            for ((dx, dy) in listOf(-99999f to -99999f, 99999f to 99999f, 20f to 20f)) {
                edited = edited.adjustFrame(0, dx, dy, resize = false)
                assertTrue(edited.validFrames(edited.frames))
                val bounds = edited.photoBounds()
                edited.frames.forEach { f ->
                    assertTrue(f.left >= bounds.left && f.top >= bounds.top)
                    assertTrue(f.right <= bounds.right && f.bottom + NewspaperLayout.CAPTION_HEIGHT <= bounds.bottom)
                }
            }
            assertEquals(original, NewspaperAdminLayout.create(template, count))
        }
    }

    @Test fun collisionsAndNonFiniteOrOutOfBoundsFramesAreRejected() {
        val layout = NewspaperAdminLayout.create(count = 4)
        val collision = layout.frames.toMutableList().apply { set(1, get(0)) }
        assertFalse(layout.validFrames(collision))
        val outside = layout.frames.toMutableList().apply { set(0, get(0).copy(top = 0f)) }
        assertFalse(layout.validFrames(outside))
        assertEquals(layout, layout.adjustFrame(0, Float.NaN, 1f, false))
        assertEquals(layout, layout.adjustFrame(0, Float.POSITIVE_INFINITY, 1f, false))
        assertEquals(layout, layout.adjustFrame(99, 1f, 1f, false))
        assertTrue(runCatching { NewspaperAdminLayout.fromFields(layout.copy(frames = collision).toFields()) }.isFailure)
    }

    @Test fun wordingEditsCannotChangeDatesZodiacContentOrSignatureElements() {
        for (template in NewspaperTemplate.entries) for (count in 1..4) {
            var layout = NewspaperAdminLayout.create(template, count)
            layout.fields().forEach { layout = layout.withText(it.key, "CUSTOM WORDING") }
            val top = NewspaperLayout.photoArea(template).bottom + 40f
            for (sign in listOf<NewspaperZodiac?>(null) + NewspaperZodiac.entries) {
                fun protected(elements: List<NewspaperPageDesign.Element>) = elements.filter { e ->
                    when (e) {
                        is NewspaperPageDesign.Text -> e.value.contains("TEST DATE") ||
                            (e.baseline >= top && e.baseline != 3145f)
                        is NewspaperPageDesign.Paragraph -> e.box.top >= top
                        is NewspaperPageDesign.ZodiacIcon -> true
                        else -> false
                    }
                }
                assertEquals(protected(NewspaperPageDesign.elements(template, count, "TEST DATE", sign)),
                    protected(layout.elements("TEST DATE", sign)))
            }
            assertEquals(layout, layout.withText("text:128:9999", "not an editable field"))
        }
    }

    @Test fun customMastheadsStillUseBrandingWithAndWithoutTheRasterTitle() {
        for (template in listOf(NewspaperTemplate.FRONT_PAGE, NewspaperTemplate.EVERYDAY_ICON, NewspaperTemplate.WANTED)) {
            var layout = NewspaperAdminLayout.create(template, 2)
            val title = layout.fields().first { it.key.startsWith("masthead:") }
            layout = layout.withText(title.key, "PHOTOTAGS CELEBRATES")
            val branded = layout.elements("DATE", brandingName = "Acme Studio")
            assertTrue(branded.filterIsInstance<NewspaperPageDesign.Text>().any { it.value == "ACME STUDIO CELEBRATES" })
            assertFalse(branded.filterIsInstance<NewspaperPageDesign.Masthead>().any { it.template == template })
        }
    }

    @Test fun changingShotCountPreservesApplicableWordingAndResetsTheFrameArrangement() {
        var layout = NewspaperAdminLayout.create(count = 4)
        val title = layout.fields().first().key
        layout = layout.withText(title, "An event to remember").withText("caption:3", "Last photo")
        val one = layout.withCount(1)
        assertEquals("An event to remember", one.wording[title])
        assertFalse(one.wording.containsKey("caption:3"))
        assertEquals(NewspaperLayout.frames(1), one.frames)
        assertTrue(one.validFrames(one.frames))
    }

    @Test fun blankWordingIsRetainedAndInputIsBoundedWithoutChangingTheOriginalSnapshot() {
        val original = NewspaperAdminLayout.create()
        val title = original.fields().first()
        val blank = original.withText(title.key, "")
        assertEquals("", blank.wording[title.key])
        assertEquals(blank, NewspaperAdminLayout.fromFields(blank.toFields()))
        assertTrue(original.wording.isEmpty())
        assertEquals(title.maxLength, original.withText(title.key, "x".repeat(1000)).wording.getValue(title.key).length)
    }

    @Test fun exportCustomA4LayoutsForVisualReview() {
        fun edit(layout: NewspaperAdminLayout): NewspaperAdminLayout =
            layout.withText(layout.fields().first().key, "THE CELEBRATION EDITION")
                .withText("caption:0", "A MOMENT MADE FOR YOU")
                .adjustFrame(0, -100f, -80f, resize = true)
        NewspaperDesignPreview.export(customize = ::edit)
        NewspaperDesignPreview.export(NewspaperZodiac.GOAT, "Acme Studio", ::edit)
    }

    @Test fun longCustomStoryWordsWrapWithoutLosingUnicodeCharacters() {
        val word = "https://example.test/" + "\ud83c\udf89celebration".repeat(20)
        fun measure(value: String) = value.codePointCount(0, value.length) * 10f
        val lines = NewspaperTypesetting.wrap(word, 200f, ::measure)
        assertEquals(word, lines.joinToString(""))
        assertTrue(lines.all { measure(it) <= 200f })
        assertTrue(lines.none { Character.isLowSurrogate(it.first()) || Character.isHighSurrogate(it.last()) })
    }

    @Test fun shortStoryWordWrappingKeepsItsExistingBehavior() {
        assertEquals(listOf("Good people.", "Great times."),
            NewspaperTypesetting.wrap("Good people. Great times.", 125f) { it.length * 10f })
    }
}
