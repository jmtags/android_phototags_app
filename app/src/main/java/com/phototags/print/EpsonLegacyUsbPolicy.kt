package com.phototags.print

/** Transport rules limited to the L3210 and the L121 (USB name L120 Series). */
internal object EpsonLegacyUsbPolicy {
    fun isTargetModel(modelName: String): Boolean = modelName == "L3210" || modelName == "L121"

    fun isTargetPrint(modelName: String, hasPrintJob: Boolean): Boolean = hasPrintJob && isTargetModel(modelName)

    fun matches(
        modelName: String,
        vendorId: Int,
        productId: Int,
        productName: String,
        manufacturerName: String,
        serialNumber: String,
    ): Boolean {
        if (vendorId != 0x04B8) return false
        val expectedProductId = when (modelName) {
            "L3210" -> 0x1188
            "L121" -> 0x005E
            else -> return false
        }
        if (productId == expectedProductId) return true

        // A model token must end here: L1210 and L32100 are different printers.
        val modelPattern = when (modelName) {
            "L121" -> "l12[01]"
            else -> "l3210"
        }
        val name = Regex("(?<![a-z0-9])(?:$modelPattern)(?![a-z0-9])", RegexOption.IGNORE_CASE)
        return listOf(productName, manufacturerName, serialNumber).any(name::containsMatchIn)
    }

    /** ESC/P2 initialize, remote job end, and initialize; no ESC/P-R commands. */
    fun createL121RecoveryCommand(): ByteArray = byteArrayOf(
        0x1B, 0x40,
        0x1B, 0x28, 0x52, 0x08, 0x00, 0x00,
        'R'.code.toByte(), 'E'.code.toByte(), 'M'.code.toByte(), 'O'.code.toByte(),
        'T'.code.toByte(), 'E'.code.toByte(), '1'.code.toByte(),
        'J'.code.toByte(), 'E'.code.toByte(), 0x01, 0x00, 0x00,
        0x1B, 0x00, 0x00, 0x00,
        0x1B, 0x40,
    )
}
