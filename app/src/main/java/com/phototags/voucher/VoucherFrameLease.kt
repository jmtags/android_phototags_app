package com.phototags.voucher

import java.util.concurrent.atomic.AtomicBoolean

/** Exactly one release across asynchronous success, failure, cancellation and teardown. */
internal class VoucherFrameLease(private val release: () -> Unit) : AutoCloseable {
    private val released = AtomicBoolean(false)
    override fun close() {
        if (released.compareAndSet(false, true)) release()
    }
}
