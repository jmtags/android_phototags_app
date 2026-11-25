package com.phototags.print

/** Prevent missing-printer recovery from reopening a booth's capture/print step. */
object PrintFailureRecovery {
    enum class Destination { DOWNLOAD, REVIEW, NONE }

    fun destination(receiptbooth: Boolean, printing: Boolean, awaiting: Boolean, submitted: Boolean): Destination = when {
        receiptbooth && (printing || awaiting) -> Destination.DOWNLOAD
        printing && submitted -> Destination.DOWNLOAD
        printing || awaiting -> Destination.REVIEW
        else -> Destination.NONE
    }
}
