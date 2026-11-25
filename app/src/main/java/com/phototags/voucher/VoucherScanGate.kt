package com.phototags.voucher

/** One attempt per presentation; a voucher held in view cannot repeatedly redeem. */
class VoucherScanGate {
    private var lastCode: String? = null
    private var lastSeen = 0L

    fun observe(code: String?, nowMillis: Long): Boolean {
        if (code == null) {
            if (nowMillis - lastSeen >= 1200L) lastCode = null
            return false
        }
        val changed = code != lastCode
        lastCode = code
        lastSeen = nowMillis
        return changed
    }
}
