package io.merman

import io.merman.internal.MermanBindingOperationId
import io.merman.internal.bridge.MermanNativeRuntime

/** Reusable JVM engine backed by one native ABI-v4 engine token. */
actual class MermanEngine actual constructor(
    optionsJson: String?,
    services: MermanEngineServices?,
) : AutoCloseable {
    private val lifecycleLock = Any()

    /** Retains the host callback trampolines the native engine borrows for its whole lifetime. */
    private val nativeEngine = MermanNativeRuntime.createEngine(optionsJson, services)

    @Volatile
    private var token: Long = nativeEngine.value

    actual fun execute(
        operationId: String,
        source: String,
        optionsJson: String?,
        uri: String?,
    ): MermanOperationResult = MermanNativeRuntime.execute(
        engine = liveToken(),
        operationId = operationId,
        source = source,
        optionsJson = optionsJson,
        uri = uri,
        control = null,
    )

    actual fun execute(
        operationId: String,
        source: String,
        control: MermanOperationControl,
        optionsJson: String?,
        uri: String?,
    ): MermanOperationResult = MermanNativeRuntime.execute(
        engine = liveToken(),
        operationId = operationId,
        source = source,
        optionsJson = optionsJson,
        uri = uri,
        control = control.tokenForExecution(),
    )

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
        synchronized(lifecycleLock) {
            val current = token.takeIf { it != 0L } ?: return
            MermanNativeRuntime.tryCloseEngine(current)
            token = 0
        }
    }

    private fun executeText(
        operationId: String,
        source: String,
        optionsJson: String? = null,
        uri: String? = null,
    ): String = execute(operationId, source, optionsJson, uri).utf8Text

    private fun liveToken(): Long = synchronized(lifecycleLock) {
        token.takeIf { it != 0L } ?: throw MermanException("Merman engine is closed")
    }
}
