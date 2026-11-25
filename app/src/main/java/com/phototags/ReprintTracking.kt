package com.phototags

/** Counts full transport sends, not physical paper output or portraits on a sheet. */
object ReprintTracking {
    data class Summary(val copiesRequested: Int, val copiesSent: Int, val printStatus: String) {
        val transactionStatus get() = if (copiesSent > 0) "completed" else "failed"
    }
    fun summary(states: List<String>): Summary? {
        require(states.size in 1..10)
        require(states.all { it in setOf("queued", "sending", "sent", "failed", "unknown") })
        if (states.any { it == "queued" || it == "sending" }) return null
        val sent = states.count { it == "sent" }
        val status = when {
            states.any { it == "unknown" } -> "unknown"
            sent == states.size -> "submitted"
            sent > 0 -> "partial"
            else -> "failed"
        }
        return Summary(states.size, sent, status)
    }
}
