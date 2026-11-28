package com.phototags

import java.util.Base64
import org.junit.Assert.*
import org.junit.Test

class SavedBoothThemesTest {
    private fun theme(id: String, mode: SavedBoothTheme.Mode = SavedBoothTheme.Mode.PHOTOBOOTH) =
        SavedBoothTheme(id, "Party $id", "Birthday", mode, layout = mapOf(
            "background" to "file:///data/user/0/com.phototags/files/saved-theme-artwork/$id.image",
            "frames" to "0.1,0.1,0.4,0.4,15|0.5,0.5,0.4,0.4,-15",
            "text" to "Unicode \u00e9 \u4f60\u597d \ud83c\udf89\n\"quoted\" | commas, and slashes /",
            "front" to "true",
        ))

    @Test fun layoutsRoundTripWithMetadataUnicodeAndHiddenThemes() {
        val themes = listOf(theme("photo"), theme("receipt", SavedBoothTheme.Mode.RECEIPTBOOTH).copy(visible = false))
        assertEquals(themes, SavedBoothThemes.decode(SavedBoothThemes.encode(themes)))
        assertEquals(emptyList<SavedBoothTheme>(), SavedBoothThemes.decode(null))
    }

    @Test fun customerChoicesStayWithinModeAndRespectVisibility() {
        val photo = theme("photo")
        val hidden = theme("hidden").copy(visible = false)
        val receipt = theme("receipt", SavedBoothTheme.Mode.RECEIPTBOOTH)
        val themes = listOf(photo, hidden, receipt)
        assertEquals(listOf(photo), SavedBoothThemes.choices(themes, SavedBoothTheme.Mode.PHOTOBOOTH))
        assertEquals(listOf(receipt), SavedBoothThemes.choices(themes, SavedBoothTheme.Mode.RECEIPTBOOTH))
    }

    @Test fun updatesReplaceOnlyTheChosenTemplateAndLeaveAdminSnapshotUnchanged() {
        val original = listOf(theme("first"), theme("second", SavedBoothTheme.Mode.RECEIPTBOOTH))
        val snapshot = SavedBoothThemes.encode(original)
        val changed = original[0].copy(name = "Updated", event = "Wedding", layout = mapOf("frames" to "different"))
        val updated = SavedBoothThemes.upsert(original, changed)
        assertEquals(2, updated.size)
        assertEquals(original[1], updated.first { it.id == "second" })
        assertEquals(changed, updated.first { it.id == "first" })
        assertEquals(original, SavedBoothThemes.decode(snapshot))
        assertEquals("Wedding • Updated", changed.label)
    }

    @Test fun longDecorationAndTextDataIsNotLimitedByModifiedUtfLength() {
        val longText = "\u00e9\ud83c\udf89".repeat(30000)
        val theme = theme("long").copy(layout = mapOf("text" to longText))
        assertEquals(listOf(theme), SavedBoothThemes.decode(SavedBoothThemes.encode(listOf(theme))))
    }

    @Test fun truncatedOrUnknownLibraryDataFailsInsteadOfLoadingPartialLayouts() {
        val valid = SavedBoothThemes.encode(listOf(theme("one"), theme("two")))
        val bytes = Base64.getDecoder().decode(valid)
        val truncated = Base64.getEncoder().encodeToString(bytes.copyOf(bytes.size - 3))
        assertTrue(runCatching { SavedBoothThemes.decode(truncated) }.isFailure)
        bytes[3] = 99
        assertTrue(runCatching { SavedBoothThemes.decode(Base64.getEncoder().encodeToString(bytes)) }.isFailure)
        assertTrue(runCatching { SavedBoothThemes.decode("not base64!") }.isFailure)
    }

    @Test fun idsCannotMoveBetweenModesAndBlankNamesCannotBeSaved() {
        val photo = theme("same")
        assertTrue(runCatching { SavedBoothThemes.upsert(listOf(photo), photo.copy(mode = SavedBoothTheme.Mode.RECEIPTBOOTH)) }.isFailure)
        assertTrue(runCatching { SavedBoothThemes.upsert(emptyList(), photo.copy(name = " ")) }.isFailure)
        assertTrue(runCatching { SavedBoothThemes.encode(listOf(photo, photo)) }.isFailure)
    }
}
