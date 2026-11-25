package com.phototags.voucher

import com.phototags.KioskMode
import com.phototags.KioskModeMenu

/** The mode is kept in the local voucher record, never trusted from a scanned QR. */
internal data class VoucherCode(
    val code: String,
    val remainingPrints: Int,
    val eventName: String = "",
    val expiresAt: String = "",
    val mode: KioskMode? = null,
) {
    init { require(mode == null || mode in KioskModeMenu.modes) }

    val modeLabel: String get() = mode?.displayName ?: "Mode not assigned"

    fun redeem(requestedMode: KioskMode, prints: Int, expired: Boolean): VoucherRedemption {
        require(prints > 0)
        val error = when {
            mode == null -> "Voucher mode not assigned. Ask Admin to assign a booth mode."
            mode != requestedMode -> "Voucher is for ${mode.displayName} only"
            expired -> "Voucher expired"
            remainingPrints < prints -> "Not enough prints left"
            else -> null
        }
        return if (error != null) VoucherRedemption.Rejected(error)
        else VoucherRedemption.Accepted(copy(remainingPrints = remainingPrints - prints))
    }

    companion object {
        /** Missing, unknown and non-customer mode values require Admin assignment. */
        fun restoreMode(savedName: String?): KioskMode? = KioskModeMenu.modes.firstOrNull { it.name == savedName }
    }
}

internal sealed class VoucherRedemption {
    data class Accepted(val voucher: VoucherCode) : VoucherRedemption()
    data class Rejected(val message: String) : VoucherRedemption()
}
