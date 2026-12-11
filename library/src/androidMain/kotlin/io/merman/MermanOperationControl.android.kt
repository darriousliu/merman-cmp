package io.merman

import java.util.concurrent.atomic.AtomicLong

/**
 * Shared cooperative cancellation and relative-deadline control for one or more operations.
 */
actual class MermanOperationControl actual constructor(
    timeoutMs: Long?,
) : AutoCloseable {
    private val token = AtomicLong(
        nativeNew(timeoutMs ?: 0L, timeoutMs != null),
    )

    /** Requests cooperative cancellation and is safe to call from another thread. */
    actual fun cancel() = withToken(::nativeCancel)

    /** Reports whether explicit cancellation was requested on this shared control. */
    actual fun isCancelled(): Boolean = withToken(::nativeIsCancelled)

    /** Releases the native registry token. Repeated calls are no-ops. */
    actual fun release() {
        val current = token.getAndSet(0L)
        if (current != 0L) {
            nativeRelease(current)
        }
    }

    actual override fun close() = release()

    @Suppress("unused")
    protected fun finalize() {
        synchronized(this) { release() }
    }

    /** The finalizer's monitor keeps the control alive until JNI has returned. */
    internal inline fun <T> withToken(call: (Long) -> T): T = try {
        call(token.get())
    } finally {
        synchronized(this) {}
    }

    private companion object {
        init {
            Merman.ensureNativeReady()
        }

        @JvmStatic
        private external fun nativeNew(timeoutMs: Long, hasTimeoutMs: Boolean): Long

        @JvmStatic
        private external fun nativeCancel(token: Long)

        @JvmStatic
        private external fun nativeIsCancelled(token: Long): Boolean

        @JvmStatic
        private external fun nativeRelease(token: Long)
    }
}
