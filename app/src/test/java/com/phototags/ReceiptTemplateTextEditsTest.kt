package com.phototags

import org.junit.Assert.*
import org.junit.Test

class ReceiptTemplateTextEditsTest {
    @Test fun saveImmediatelyAfterTypingIncludesTheNewWordingWithoutApply() {
        val draft = mutableMapOf<String, String>()
        val fields = ReceiptTemplateTextEdits(draft) {}
        fields.update("COMIC:feature", "THE RISE OF A NEW ICON", "OUR SCHOOL MEMORIES")
        fields.update("COMIC:inside", "INSIDE: ONE UNFORGETTABLE MOMENT", "CLASS OF 2026")
        val savedSettings = draft.toMap()
        val reopenedDraft = savedSettings.toMutableMap()
        assertEquals("OUR SCHOOL MEMORIES", reopenedDraft["COMIC:feature"])
        assertEquals("CLASS OF 2026", reopenedDraft["COMIC:inside"])
    }

    @Test fun clearingAFieldRemainsAnExplicitBlankRatherThanRestoringDefault() {
        val draft = mutableMapOf("COMIC:starring" to "STARRING: OUR TEAM")
        ReceiptTemplateTextEdits(draft) {}.update("COMIC:starring", "STARRING: YOU", "  ")
        assertTrue(draft.containsKey("COMIC:starring"))
        assertEquals("", draft.toMap()["COMIC:starring"] ?: "STARRING: YOU")
    }

    @Test fun editsToOneDesignDoNotReplaceAnotherDesignsSavedText() {
        val draft = mutableMapOf("NEWSPAPER:headline" to "OUR BIG DAY", "COMIC:feature" to "OLD HEADLINE")
        ReceiptTemplateTextEdits(draft) {}.update("COMIC:feature", "DEFAULT", "NEW HEADLINE")
        assertEquals("OUR BIG DAY", draft["NEWSPAPER:headline"])
        assertEquals("NEW HEADLINE", draft["COMIC:feature"])
    }

    @Test fun undoCapturesTheOriginalDraftOnceBeforeTheFirstKeystroke() {
        val draft = mutableMapOf("COMIC:feature" to "ORIGINAL")
        val history = mutableListOf<Map<String, String>>()
        val fields = ReceiptTemplateTextEdits(draft) { history += draft.toMap() }
        fields.update("COMIC:feature", "DEFAULT", "N")
        fields.update("COMIC:feature", "DEFAULT", "NE")
        fields.update("COMIC:feature", "DEFAULT", "NEW")
        fields.update("COMIC:inside", "CAPTION", "OUR CAPTION")
        assertEquals(listOf(mapOf("COMIC:feature" to "ORIGINAL")), history)
        draft.clear(); draft.putAll(history.single())
        assertEquals(mapOf("COMIC:feature" to "ORIGINAL"), draft)
    }

    @Test fun uneditedDefaultsDoNotCreateUndoEntriesOrUnnecessaryOverrides() {
        val draft = mutableMapOf<String, String>()
        var snapshots = 0
        val fields = ReceiptTemplateTextEdits(draft) { snapshots++ }
        assertFalse(fields.update("COMIC:feature", "DEFAULT", "DEFAULT"))
        assertEquals(0, snapshots)
        assertTrue(draft.isEmpty())
    }

    @Test fun saveSnapshotsDoNotChangeWhenFurtherUnsavedTextIsTyped() {
        val draft = mutableMapOf<String, String>()
        val fields = ReceiptTemplateTextEdits(draft) {}
        fields.update("POSTER:title", "WANTED", "OUR HERO")
        val saved = draft.toMap()
        fields.update("POSTER:title", "WANTED", "UNSAVED EDIT")
        assertEquals("OUR HERO", saved["POSTER:title"])
        assertEquals("UNSAVED EDIT", draft["POSTER:title"])
    }

    @Test fun multilineTextAndPunctuationSurviveDraftCapture() {
        val draft = mutableMapOf<String, String>()
        ReceiptTemplateTextEdits(draft) {}.update("NEWSPAPER:headline", "DEFAULT", "  John's day\n\"Our story\"  ")
        assertEquals("John's day\n\"Our story\"", draft["NEWSPAPER:headline"])
    }
}
