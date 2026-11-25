package com.phototags.print

import android.hardware.usb.UsbDevice

class CanonG1010Driver : PrinterDriver {
    override val displayName: String = "Canon PIXMA G1010"

    override fun supports(device: UsbDevice): Boolean {
        return device.vendorId == CANON_VENDOR_ID && device.productId == G1010_PRODUCT_ID
    }

    companion object {
        const val CANON_VENDOR_ID = 0x04A9
        const val G1010_PRODUCT_ID = 0x183C
    }
}
