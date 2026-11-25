package com.phototags.print

import java.util.concurrent.atomic.AtomicBoolean

enum class PrintSendResult { SENT, FAILED, UNKNOWN }

/** One observer belongs to one output job, never to a global printer message. */
class PrintJobObserver(
    private val onStarted: () -> Unit,
    private val onResult: (PrintSendResult) -> Unit,
) {
    private val finished = AtomicBoolean(false)
    fun started() {
        check(!finished.get()) { "Print job already finished" }
        onStarted()
    }
    fun complete(result: PrintSendResult) {
        if (finished.compareAndSet(false, true)) onResult(result)
    }
}
