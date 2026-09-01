package io.merman

/** Shared cooperative cancellation and relative-deadline control. */
expect class MermanOperationControl(
    timeoutMs: Long? = null,
) : AutoCloseable {
    fun cancel()
    fun isCancelled(): Boolean
    fun release()
    override fun close()
}
