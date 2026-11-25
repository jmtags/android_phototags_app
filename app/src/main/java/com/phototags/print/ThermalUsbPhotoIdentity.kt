package com.phototags.print

import java.security.MessageDigest
import java.util.Locale

/** Per-model opt-in for USB printers whose descriptors do not identify their model. */
data class ThermalUsbPhotoIdentity(
    val vendorId: Int,
    val productId: Int,
    val manufacturer: String,
    val product: String,
) {
    val isG80: Boolean
        get() = VozyG80BluetoothTransfer.matches("$manufacturer $product")

    val preferenceKey: String
        get() {
            val descriptor = "$vendorId\u0000$productId\u0000${manufacturer.trim().lowercase(Locale.ROOT)}\u0000${product.trim().lowercase(Locale.ROOT)}"
            return MessageDigest.getInstance("SHA-256").digest(descriptor.toByteArray(Charsets.UTF_8))
                .joinToString("") { "%02x".format(it.toInt() and 255) }
        }

    fun usesG80Photo(width: Int, override: Boolean?): Boolean =
        width == ThermalEscPosJob.ESC_POS_80MM_PRINT_WIDTH_DOTS && (override ?: isG80)
}
