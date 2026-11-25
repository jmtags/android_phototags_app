package com.phototags

internal enum class KioskMode(val displayName: String, val description: String) {
    PHOTOBOOTH("Photobooth", "Capture four photos and choose a creative template"),
    ID_PHOTO("ID Photo", "Create 2 x 2, 1 x 1, or mixed ID sheets"),
    RECEIPTBOOTH("Receiptbooth", "Create a one-photo keepsake for thermal receipt paper"),
    NEWSPAPER("Newspaper Booth", "Choose a full A4 newspaper or cover design with 1 to 4 photos"),
    LIVE_CAMERA("Live Camera", "Show Canon EOS live view and save photos to the app"),
}

/** Customer options exclude the existing Admin-only Live Camera workflow. */
internal object KioskModeMenu {
    val modes: List<KioskMode> = listOf(KioskMode.PHOTOBOOTH, KioskMode.RECEIPTBOOTH, KioskMode.ID_PHOTO, KioskMode.NEWSPAPER)

    fun restore(savedNames: Set<String>?, fallback: KioskMode): Set<KioskMode> {
        if (savedNames == null) return modes.toSet()
        val restored = modes.filter { it.name in savedNames }.toSet()
        return restored.ifEmpty { setOf(fallback.takeIf { it in modes } ?: KioskMode.RECEIPTBOOTH) }
    }

    fun options(enabled: Set<KioskMode>): List<KioskMode> = modes.filter { it in enabled }

    /** Keep at least one customer mode available. Null means the change is rejected. */
    fun toggle(enabled: Set<KioskMode>, mode: KioskMode, visible: Boolean): Set<KioskMode>? {
        if (mode !in modes) return null
        val updated = (if (visible) enabled + mode else enabled - mode).intersect(modes.toSet())
        return updated.takeIf { it.isNotEmpty() }
    }
}
