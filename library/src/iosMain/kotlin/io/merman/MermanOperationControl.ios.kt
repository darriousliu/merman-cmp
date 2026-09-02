package io.merman

import io.merman.internal.bridge.MermanNativeBridge
import kotlin.concurrent.atomics.AtomicBoolean
import kotlin.concurrent.atomics.AtomicLong
import kotlin.concurrent.atomics.ExperimentalAtomicApi

/** Cooperative cancellation/deadline token backed by the native C ABI v3 registry. */
@OptIn(ExperimentalAtomicApi::class)
actual class MermanOperationControl actual constructor(
    timeoutMs: Long?,
) : AutoCloseable {
    private val token: AtomicLong
    private val cancelled = AtomicBoolean(false)

    init {
        require(timeoutMs == null || timeoutMs >= 0L) {
            "timeoutMs must be non-negative"
        }
        Merman.ensureNativeReady()
        token = AtomicLong(MermanNativeBridge.createOperationControl(timeoutMs).toLong())
    }

    actual fun cancel() {
        val current = liveToken()
        val status = MermanNativeBridge.cancelOperationControl(current)
        if (status != MermanNativeBridge.STATUS_OK) {
            throw MermanNativeBridge.statusException("native operation-control cancellation", status)
        }
        cancelled.store(true)
    }

    actual fun isCancelled(): Boolean {
        liveToken()
        return cancelled.load()
    }

    actual fun release() {
        val current = token.exchange(CLOSED_TOKEN)
        if (current == CLOSED_TOKEN) return
        val status = MermanNativeBridge.releaseOperationControl(current.toULong())
        if (status != MermanNativeBridge.STATUS_OK) {
            throw MermanNativeBridge.statusException("native operation-control release", status)
        }
    }

    actual override fun close() = release()

    internal fun tokenForExecution(): ULong = liveToken()

    private fun liveToken(): ULong = token.load().takeIf { it != CLOSED_TOKEN }?.toULong()
        ?: throw MermanException("Merman operation control is released")

    private companion object {
        const val CLOSED_TOKEN = 0L
    }
}
