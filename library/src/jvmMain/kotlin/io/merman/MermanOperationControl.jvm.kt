package io.merman

import io.merman.internal.bridge.MermanNativeRuntime
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/** Cooperative cancellation/deadline token shared safely across JVM threads. */
actual class MermanOperationControl actual constructor(
    timeoutMs: Long?,
) : AutoCloseable {
    private val token = AtomicLong(MermanNativeRuntime.createOperationControl(timeoutMs))
    private val cancelled = AtomicBoolean(false)

    actual fun cancel() {
        val current = token.get()
        MermanNativeRuntime.cancelOperationControl(current)
        cancelled.set(true)
    }

    actual fun isCancelled(): Boolean = cancelled.get()

    actual fun release() {
        val current = token.getAndSet(0)
        if (current != 0L) {
            try {
                MermanNativeRuntime.releaseOperationControl(current)
            } catch (failure: Throwable) {
                token.compareAndSet(0, current)
                throw failure
            }
        }
    }

    actual override fun close() = release()

    internal fun tokenForExecution(): Long = token.get().takeIf { it != 0L }
        ?: throw MermanException("Merman operation control is released")
}
