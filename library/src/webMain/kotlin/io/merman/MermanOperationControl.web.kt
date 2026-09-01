package io.merman

import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TimeMark
import kotlin.time.TimeSource

actual class MermanOperationControl actual constructor(
    timeoutMs: Long?,
) : AutoCloseable {
    private var cancelled = false
    private var released = false
    private val deadline: TimeMark? = timeoutMs?.let {
        require(it >= 0L) { "timeoutMs must be non-negative" }
        TimeSource.Monotonic.markNow() + it.milliseconds
    }

    actual fun cancel() {
        if (!released) cancelled = true
    }

    actual fun isCancelled(): Boolean =
        !released && (cancelled || deadline?.hasPassedNow() == true)

    actual fun release() {
        released = true
        cancelled = false
    }

    actual override fun close() = release()

    internal fun throwIfCancelled() {
        if (isCancelled()) {
            throw MermanException.unsupportedOperation(
                "The Merman Web operation was cancelled before synchronous execution.",
            )
        }
    }
}
