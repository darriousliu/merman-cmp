package io.merman

actual class MermanEngine actual constructor(
    private val optionsJson: String?,
    services: MermanEngineServices?,
) : AutoCloseable {
    private var closed = false

    /**
     * Installed for the duration of each scene render rather than for the engine's lifetime: the
     * Web transport has no persistent native engine to own the callback.
     */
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
        return Merman.execute(operationId, source, effective(optionsJson), uri)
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
        return Merman.execute(operationId, source, control, effective(optionsJson), uri)
    }

    actual fun renderSvg(source: String, optionsJson: String?): String {
        ensureOpen()
        return Merman.renderSvg(source, effective(optionsJson))
    }

    actual fun renderSceneJson(source: String, optionsJson: String?): String {
        ensureOpen()
        val measurer = textMeasurer ?: return Merman.renderSceneJson(source, effective(optionsJson))
        return Merman.renderSceneJson(source, effective(optionsJson), measurer)
    }

    actual fun renderAscii(source: String, optionsJson: String?): String {
        ensureOpen()
        return Merman.renderAscii(source, effective(optionsJson))
    }

    actual fun renderPng(source: String, optionsJson: String?): ByteArray {
        ensureOpen()
        return Merman.renderPng(source, effective(optionsJson))
    }

    actual fun renderPngResult(
        source: String,
        optionsJson: String?,
    ): MermanOperationResult {
        ensureOpen()
        return Merman.renderPngResult(source, effective(optionsJson))
    }

    actual fun renderJpeg(source: String, optionsJson: String?): ByteArray {
        ensureOpen()
        return Merman.renderJpeg(source, effective(optionsJson))
    }

    actual fun renderJpegResult(
        source: String,
        optionsJson: String?,
    ): MermanOperationResult {
        ensureOpen()
        return Merman.renderJpegResult(source, effective(optionsJson))
    }

    actual fun renderPdf(source: String, optionsJson: String?): ByteArray {
        ensureOpen()
        return Merman.renderPdf(source, effective(optionsJson))
    }

    actual fun renderPdfResult(
        source: String,
        optionsJson: String?,
    ): MermanOperationResult {
        ensureOpen()
        return Merman.renderPdfResult(source, effective(optionsJson))
    }

    actual fun parseJson(source: String, optionsJson: String?): String {
        ensureOpen()
        return Merman.parseJson(source, effective(optionsJson))
    }

    actual fun layoutJson(source: String, optionsJson: String?): String {
        ensureOpen()
        return Merman.layoutJson(source, effective(optionsJson))
    }

    actual fun analyzeJson(source: String, optionsJson: String?): String {
        ensureOpen()
        return Merman.analyzeJson(source, effective(optionsJson))
    }

    actual fun analysisFactsJson(source: String, optionsJson: String?): String {
        ensureOpen()
        return Merman.analysisFactsJson(source, effective(optionsJson))
    }

    actual fun analyzeDocumentJson(
        source: String,
        uri: String,
        optionsJson: String?,
    ): String {
        ensureOpen()
        return Merman.analyzeDocumentJson(source, uri, effective(optionsJson))
    }

    actual fun analyzeDocumentFactsJson(
        source: String,
        uri: String,
        optionsJson: String?,
    ): String {
        ensureOpen()
        return Merman.analyzeDocumentFactsJson(source, uri, effective(optionsJson))
    }

    actual fun validateJson(source: String, optionsJson: String?): String {
        ensureOpen()
        return Merman.validateJson(source, effective(optionsJson))
    }

    actual fun svgPlanJson(source: String, optionsJson: String?): String {
        ensureOpen()
        return Merman.svgPlanJson(source, effective(optionsJson))
    }

    actual override fun close() {
        closed = true
    }

    private fun effective(operationOptionsJson: String?): String? =
        operationOptionsJson ?: optionsJson

    private fun ensureOpen() {
        if (closed) throw MermanException("Merman engine is closed")
    }
}
