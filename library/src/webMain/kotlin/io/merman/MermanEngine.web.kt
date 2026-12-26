package io.merman

import io.merman.internal.MermanBindingOperationId
import io.merman.internal.mergeMermanOptionsJson

actual class MermanEngine actual constructor(
    private val optionsJson: String?,
    services: MermanEngineServices?,
) : AutoCloseable {
    private var closed = false
    private val textMeasurer: MermanTextMeasurer? = services?.textMeasurer

    init {
        if (services?.iconPackSet != null) {
            throw MermanException.unsupportedOperation(
                "The Web transport does not expose constructor-owned icon registries.",
            )
        }
    }

    actual fun execute(
        operationId: String,
        source: String,
        optionsJson: String?,
        uri: String?,
    ): MermanOperationResult {
        ensureOpen()
        val (mediaType, data) = when (operationId) {
            MermanBindingOperationId.DRAW_LIST_BIN ->
                "application/vnd.merman.draw-list+bin" to drawListBinary(source, optionsJson)
            MermanBindingOperationId.DRAW_LIST_JSON ->
                "application/json" to drawListJson(source, optionsJson).encodeToByteArray()
            MermanBindingOperationId.SVG ->
                "image/svg+xml" to renderSvg(source, optionsJson).encodeToByteArray()
            MermanBindingOperationId.SEMANTIC_JSON ->
                "application/json" to parseJson(source, optionsJson).encodeToByteArray()
            MermanBindingOperationId.LAYOUT_JSON ->
                "application/json" to layoutJson(source, optionsJson).encodeToByteArray()
            MermanBindingOperationId.EDGE_GEOMETRY_JSON ->
                "application/json" to edgeGeometryJson(source, optionsJson).encodeToByteArray()
            MermanBindingOperationId.SVG_PLAN_JSON ->
                "application/json" to svgPlanJson(source, optionsJson).encodeToByteArray()
            MermanBindingOperationId.EXPORT_THEME_PRESET ->
                "application/json" to exportThemePresetJson(source).encodeToByteArray()
            MermanBindingOperationId.RESOLVE_THEME ->
                "application/json" to resolveThemeJson(source).encodeToByteArray()
            else -> return Merman.execute(operationId, source, effective(optionsJson), uri)
        }
        val metadataJson = "{\"version\":1,\"operation_id\":\"$operationId\"," +
            "\"media_type\":\"$mediaType\",\"runtime_policy\":\"deterministic\"," +
            "\"byte_length\":${data.size},\"output_plan\":null}"
        return MermanOperationResult(
            operationId = operationId,
            mediaType = mediaType,
            data = data,
            metadataJson = metadataJson,
        )
    }

    actual fun execute(
        operationId: String,
        source: String,
        control: MermanOperationControl,
        optionsJson: String?,
        uri: String?,
    ): MermanOperationResult {
        ensureOpen()
        control.throwIfCancelled()
        return execute(operationId, source, optionsJson, uri)
    }

    actual fun drawListJson(source: String, optionsJson: String?): String {
        ensureOpen()
        val merged = effective(optionsJson)
        val measurer = textMeasurer ?: return Merman.drawListJson(source, merged)
        return Merman.drawListJson(source, merged, measurer)
    }

    actual fun drawListBinary(source: String, optionsJson: String?): ByteArray {
        ensureOpen()
        val merged = effective(optionsJson)
        val measurer = textMeasurer ?: return Merman.drawListBinary(source, merged)
        return Merman.drawListBinary(source, merged, measurer)
    }

    actual fun renderSvg(source: String, optionsJson: String?): String {
        ensureOpen()
        val merged = effective(optionsJson)
        val measurer = textMeasurer ?: return Merman.renderSvg(source, merged)
        return Merman.renderSvg(source, merged, measurer)
    }

    actual fun parseJson(source: String, optionsJson: String?): String {
        ensureOpen()
        return Merman.parseJson(source, effective(optionsJson))
    }

    actual fun layoutJson(source: String, optionsJson: String?): String {
        ensureOpen()
        val merged = effective(optionsJson)
        val measurer = textMeasurer ?: return Merman.layoutJson(source, merged)
        return Merman.layoutJson(source, merged, measurer)
    }

    actual fun edgeGeometryJson(source: String, optionsJson: String?): String {
        ensureOpen()
        val merged = effective(optionsJson)
        val measurer = textMeasurer ?: return Merman.edgeGeometryJson(source, merged)
        return Merman.edgeGeometryJson(source, merged, measurer)
    }

    actual fun svgPlanJson(source: String, optionsJson: String?): String {
        ensureOpen()
        return Merman.svgPlanJson(source, effective(optionsJson))
    }

    actual fun exportThemePresetJson(presetId: String): String {
        ensureOpen()
        return Merman.exportThemePresetJson(presetId)
    }

    actual fun resolveThemeJson(requestJson: String): String {
        ensureOpen()
        return Merman.resolveThemeJson(requestJson)
    }

    actual override fun close() {
        closed = true
    }

    private fun effective(operationOptionsJson: String?): String? =
        mergeMermanOptionsJson(optionsJson, operationOptionsJson)

    private fun ensureOpen() {
        if (closed) throw MermanException("Merman engine is closed")
    }
}
