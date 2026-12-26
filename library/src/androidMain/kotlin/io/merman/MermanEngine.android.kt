package io.merman

import io.merman.internal.MermanBindingOperationId
import java.util.concurrent.atomic.AtomicLong

/**
 * Reusable Android engine with immutable constructor-owned services.
 *
 * Calls may run concurrently when [services] has no host callback. A callback-backed engine
 * serializes operation admission and rejects competing or re-entrant calls with typed failures.
 * [close] is idempotent; a busy or re-entrant failure leaves the complete engine intact for retry.
 */
actual class MermanEngine actual constructor(
    optionsJson: String?,
    services: MermanEngineServices?,
) : AutoCloseable {
    private val handle = AtomicLong()
    private var textMeasurer = services?.textMeasurer

    init {
        val iconPackSet = services?.iconPackSet
        handle.set(
            if (iconPackSet == null) {
                nativeNew(optionsJson, emptyArray(), emptyArray(), textMeasurer)
            } else {
                iconPackSet.withBorrowedPacks { packJson, registrationNames ->
                    nativeNew(optionsJson, packJson, registrationNames, textMeasurer)
                }
            },
        )
    }

    /** Executes any operation ID advertised by [Merman.runtimeCatalogJson]. */
    actual fun execute(
        operationId: String,
        source: String,
        optionsJson: String?,
        uri: String?,
    ): MermanOperationResult = withLiveHandle {
        nativeExecute(it, operationId, source, optionsJson, uri)
    }

    /** Executes an operation with caller-owned cooperative cancellation or a relative deadline. */
    actual fun execute(
        operationId: String,
        source: String,
        control: MermanOperationControl,
        optionsJson: String?,
        uri: String?,
    ): MermanOperationResult = withLiveHandle { current ->
        control.withToken { token ->
            nativeExecuteControlled(current, operationId, source, optionsJson, uri, token)
        }
    }

    actual fun drawListJson(source: String, optionsJson: String?): String =
        executeText(MermanBindingOperationId.DRAW_LIST_JSON, source, optionsJson)

    actual fun drawListBinary(source: String, optionsJson: String?): ByteArray =
        execute(MermanBindingOperationId.DRAW_LIST_BIN, source, optionsJson).data

    actual fun renderSvg(source: String, optionsJson: String?): String =
        executeText(MermanBindingOperationId.SVG, source, optionsJson)

    actual fun parseJson(source: String, optionsJson: String?): String =
        executeText(MermanBindingOperationId.SEMANTIC_JSON, source, optionsJson)

    actual fun layoutJson(source: String, optionsJson: String?): String =
        executeText(MermanBindingOperationId.LAYOUT_JSON, source, optionsJson)

    actual fun edgeGeometryJson(source: String, optionsJson: String?): String =
        executeText(MermanBindingOperationId.EDGE_GEOMETRY_JSON, source, optionsJson)

    actual fun svgPlanJson(source: String, optionsJson: String?): String =
        executeText(MermanBindingOperationId.SVG_PLAN_JSON, source, optionsJson)

    actual fun exportThemePresetJson(presetId: String): String =
        executeText(MermanBindingOperationId.EXPORT_THEME_PRESET, presetId)

    actual fun resolveThemeJson(requestJson: String): String =
        executeText(MermanBindingOperationId.RESOLVE_THEME, requestJson)

    actual override fun close() {
        val current = handle.get()
        if (current != 0L && nativeTryClose(current) && handle.compareAndSet(current, 0L)) {
            textMeasurer = null
        }
    }

    @Suppress("unused")
    protected fun finalize() {
        synchronized(this) {
            val current = handle.getAndSet(0L)
            if (current != 0L) {
                nativeTryClose(current)
            }
        }
    }

    private fun executeText(
        operationId: String,
        source: String,
        optionsJson: String? = null,
        uri: String? = null,
    ): String = execute(operationId, source, optionsJson, uri).utf8Text

    /** The finalizer's monitor keeps this engine and its callback reachable through JNI calls on API 23+. */
    private inline fun <T> withLiveHandle(call: (Long) -> T): T {
        val current = handle.get()
        if (current == 0L) {
            throw MermanException("Merman engine is closed")
        }
        try {
            return call(current)
        } finally {
            synchronized(this) {}
        }
    }

    private companion object {
        init {
            Merman.ensureNativeReady()
        }

        @JvmStatic
        private external fun nativeNew(
            optionsJson: String?,
            iconPackJson: Array<String>,
            iconPackRegistrationNames: Array<String?>,
            textMeasurer: MermanTextMeasurer?,
        ): Long

        @JvmStatic
        private external fun nativeTryClose(handle: Long): Boolean

        @JvmStatic
        private external fun nativeExecute(
            handle: Long,
            operationId: String,
            source: String,
            optionsJson: String?,
            uri: String?,
        ): MermanOperationResult

        @JvmStatic
        private external fun nativeExecuteControlled(
            handle: Long,
            operationId: String,
            source: String,
            optionsJson: String?,
            uri: String?,
            controlToken: Long,
        ): MermanOperationResult
    }
}
