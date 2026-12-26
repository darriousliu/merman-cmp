package io.merman

import io.merman.internal.MermanBindingOperationId
import io.merman.internal.bridge.MermanNativeBridge
import io.merman.internal.bridge.MermanNativeTextMeasureBridge
import kotlin.concurrent.atomics.AtomicLong
import kotlin.concurrent.atomics.ExperimentalAtomicApi

/** Reusable iOS engine backed by an opaque native C ABI v4 engine token. */
@OptIn(ExperimentalAtomicApi::class)
actual class MermanEngine actual constructor(
    optionsJson: String?,
    services: MermanEngineServices?,
) : AutoCloseable {
    private val token: AtomicLong

    /** Borrowed by the native engine through `text_measure_user_data`; released by [close]. */
    private val textMeasure: MermanNativeTextMeasureBridge?

    init {
        if (services?.iconPackSet != null) {
            throw MermanException.unsupportedOperation(
                "iOS native icon registries are not yet supported",
            )
        }
        Merman.ensureNativeReady()
        textMeasure = services?.textMeasurer?.let(::MermanNativeTextMeasureBridge)
        token = try {
            AtomicLong(MermanNativeBridge.createEngine(optionsJson, textMeasure).toLong())
        } catch (failure: Throwable) {
            textMeasure?.dispose()
            throw failure
        }
    }

    actual fun execute(
        operationId: String,
        source: String,
        optionsJson: String?,
        uri: String?,
    ): MermanOperationResult = withLiveToken { current ->
        MermanNativeBridge.execute(
            engine = current,
            operationId = operationId,
            source = source,
            optionsJson = optionsJson,
            uri = uri,
            control = null,
        )
    }

    actual fun execute(
        operationId: String,
        source: String,
        control: MermanOperationControl,
        optionsJson: String?,
        uri: String?,
    ): MermanOperationResult = withLiveToken { current ->
        MermanNativeBridge.execute(
            engine = current,
            operationId = operationId,
            source = source,
            optionsJson = optionsJson,
            uri = uri,
            control = control.tokenForExecution(),
        )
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
        while (true) {
            val current = token.load()
            if (current == CLOSED_TOKEN) return
            if (current == CLOSING_TOKEN) continue
            if (!token.compareAndSet(current, CLOSING_TOKEN)) continue

            val status = MermanNativeBridge.tryCloseEngine(current.toULong())
            if (status == MermanNativeBridge.STATUS_OK) {
                token.store(CLOSED_TOKEN)
                textMeasure?.dispose()
                return
            }

            token.store(current)
            throw MermanNativeBridge.statusException("native engine close", status)
        }
    }

    private fun executeText(
        operationId: String,
        source: String,
        optionsJson: String? = null,
        uri: String? = null,
    ): String = execute(operationId, source, optionsJson, uri).utf8Text

    private inline fun <T> withLiveToken(block: (ULong) -> T): T {
        while (true) {
            val current = token.load()
            when (current) {
                CLOSED_TOKEN -> throw MermanException("Merman engine is closed")
                CLOSING_TOKEN -> continue
                else -> return block(current.toULong())
            }
        }
    }

    private companion object {
        const val CLOSED_TOKEN = 0L
        const val CLOSING_TOKEN = -1L
    }
}
