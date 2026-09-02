package io.merman

import io.merman.internal.MermanBindingOperationId
import io.merman.internal.bridge.MermanNativeBridge
import io.merman.internal.bridge.MermanNativeTextMeasureBridge
import kotlin.concurrent.atomics.AtomicLong
import kotlin.concurrent.atomics.ExperimentalAtomicApi

/** Reusable iOS engine backed by an opaque native C ABI v3 engine token. */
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

    actual fun renderSvg(source: String, optionsJson: String?): String =
        executeText(MermanBindingOperationId.SVG, source, optionsJson)

    actual fun renderSceneJson(source: String, optionsJson: String?): String =
        executeText(MermanBindingOperationId.SCENE_JSON, source, optionsJson)

    actual fun renderAscii(source: String, optionsJson: String?): String =
        executeText(MermanBindingOperationId.ASCII, source, optionsJson)

    actual fun renderPng(source: String, optionsJson: String?): ByteArray =
        renderPngResult(source, optionsJson).data

    actual fun renderPngResult(source: String, optionsJson: String?): MermanOperationResult =
        execute(MermanBindingOperationId.PNG, source, optionsJson)

    actual fun renderJpeg(source: String, optionsJson: String?): ByteArray =
        renderJpegResult(source, optionsJson).data

    actual fun renderJpegResult(source: String, optionsJson: String?): MermanOperationResult =
        execute(MermanBindingOperationId.JPEG, source, optionsJson)

    actual fun renderPdf(source: String, optionsJson: String?): ByteArray =
        renderPdfResult(source, optionsJson).data

    actual fun renderPdfResult(source: String, optionsJson: String?): MermanOperationResult =
        execute(MermanBindingOperationId.PDF, source, optionsJson)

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
        while (true) {
            val current = token.load()
            if (current == CLOSED_TOKEN) return
            if (current == CLOSING_TOKEN) continue
            if (!token.compareAndSet(current, CLOSING_TOKEN)) continue

            val status = MermanNativeBridge.tryCloseEngine(current.toULong())
            if (status == MermanNativeBridge.STATUS_OK) {
                token.store(CLOSED_TOKEN)
                // Only safe once the engine that borrowed the callback is gone.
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
        optionsJson: String?,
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
