package com.phototags.print

import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbDeviceConnection
import android.hardware.usb.UsbEndpoint
import android.hardware.usb.UsbInterface

class UsbPrinterConnection(
    val device: UsbDevice,
    val connection: UsbDeviceConnection,
    val usbInterface: UsbInterface,
    val outEndpoint: UsbEndpoint,
    val inEndpoint: UsbEndpoint?,
) {
    fun close() {
        connection.releaseInterface(usbInterface)
        connection.close()
    }
}
