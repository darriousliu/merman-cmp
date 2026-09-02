package io.merman

import io.merman.internal.MermanBindingOperationId
import io.merman.internal.bridge.MermanNativeRuntime

/** Reusable JVM engine backed by one native ABI-v3 engine token. */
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

    actual fun renderSvg(source: String, optionsJson: String?): String =
        executeText(MermanBindingOperationId.SVG, source, optionsJson)

    actual fun renderSceneJson(source: String, optionsJson: String?): String =
        executeText(MermanBindingOperationId.SCENE_JSON, source, optionsJson)

    actual fun renderAscii(source: String, optionsJson: String?): String =
        executeText(MermanBindingOperationId.ASCII, source, optionsJson)

    actual fun renderPng(source: String, optionsJson: String?): ByteArray =
        renderPngResult(source, optionsJson).data

    actual fun renderPngResult(
        source: String,
        optionsJson: String?,
    ): MermanOperationResult = execute(MermanBindingOperationId.PNG, source, optionsJson)

    actual fun renderJpeg(source: String, optionsJson: String?): ByteArray =
        renderJpegResult(source, optionsJson).data

    actual fun renderJpegResult(
        source: String,
        optionsJson: String?,
    ): MermanOperationResult = execute(MermanBindingOperationId.JPEG, source, optionsJson)

    actual fun renderPdf(source: String, optionsJson: String?): ByteArray =
        renderPdfResult(source, optionsJson).data

    actual fun renderPdfResult(
        source: String,
        optionsJson: String?,
    ): MermanOperationResult = execute(MermanBindingOperationId.PDF, source, optionsJson)

    actual fun parseJson(source: String, optionsJson: String?): String =
        executeText(MermanBindingOperationId.SEMANTIC_JSON, source, optionsJson)

    actual fun layoutJson(source: String, optionsJson: String?): String =
        executeText(MermanBindingOperationId.LAYOUT_JSON, source, optionsJson)

    actual fun analyzeJson(source: String, optionsJson: String?): String =
        executeText(MermanBindingOperationId.ANALYSIS_JSON, source, optionsJson)

    actual fun analysisFactsJson(source: String, optionsJson: String?): String =
        executeText(MermanBindingOperationId.ANALYSIS_FACTS_JSON, source, optionsJson)

    actual fun analyzeDocumentJson(
        source: String,
        uri: String,
        optionsJson: String?,
    ): String = executeText(
        MermanBindingOperationId.DOCUMENT_ANALYSIS_JSON,
        source,
        optionsJson,
        uri,
    )

    actual fun analyzeDocumentFactsJson(
        source: String,
        uri: String,
        optionsJson: String?,
    ): String = executeText(
        MermanBindingOperationId.DOCUMENT_ANALYSIS_FACTS_JSON,
        source,
        optionsJson,
        uri,
    )

    actual fun validateJson(source: String, optionsJson: String?): String =
        executeText(MermanBindingOperationId.VALIDATION_JSON, source, optionsJson)

    actual fun svgPlanJson(source: String, optionsJson: String?): String =
        executeText(MermanBindingOperationId.SVG_PLAN_JSON, source, optionsJson)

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
        optionsJson: String?,
        uri: String? = null,
    ): String = execute(operationId, source, optionsJson, uri).utf8Text

    private fun liveToken(): Long = synchronized(lifecycleLock) {
        token.takeIf { it != 0L } ?: throw MermanException("Merman engine is closed")
    }
}
