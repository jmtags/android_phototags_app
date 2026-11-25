package com.phototags.print

import android.hardware.usb.UsbDevice

interface PrinterDriver {
    val displayName: String

    fun supports(device: UsbDevice): Boolean
}
