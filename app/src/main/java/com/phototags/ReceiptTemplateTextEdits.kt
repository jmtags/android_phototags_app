package com.phototags

/** Text fields edit the same Admin draft that Save snapshots and persists. */
internal class ReceiptTemplateTextEdits(
    private val overrides: MutableMap<String, String>,
    private val beforeFirstChange: () -> Unit,
) {
    private var undoRecorded = false

    fun update(key: String, defaultText: String, text: CharSequence?): Boolean {
        val value = text?.toString()?.trim().orEmpty()
        if ((overrides[key] ?: defaultText) == value) return false
        if (!undoRecorded) {
            beforeFirstChange()
            undoRecorded = true
        }
        overrides[key] = value
        return true
    }
}
