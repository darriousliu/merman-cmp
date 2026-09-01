package io.merman

/** Reusable engine with immutable constructor-owned services. */
expect class MermanEngine(
    optionsJson: String? = null,
    services: MermanEngineServices? = null,
) : AutoCloseable {
    fun execute(
        operationId: String,
        source: String,
        optionsJson: String? = null,
        uri: String? = null,
    ): MermanOperationResult

    fun execute(
        operationId: String,
        source: String,
        control: MermanOperationControl,
        optionsJson: String? = null,
        uri: String? = null,
    ): MermanOperationResult

    fun renderSvg(source: String, optionsJson: String? = null): String
    fun renderSceneJson(source: String, optionsJson: String? = null): String
    fun renderAscii(source: String, optionsJson: String? = null): String
    fun renderPng(source: String, optionsJson: String? = null): ByteArray
    fun renderPngResult(source: String, optionsJson: String? = null): MermanOperationResult
    fun renderJpeg(source: String, optionsJson: String? = null): ByteArray
    fun renderJpegResult(source: String, optionsJson: String? = null): MermanOperationResult
    fun renderPdf(source: String, optionsJson: String? = null): ByteArray
    fun renderPdfResult(source: String, optionsJson: String? = null): MermanOperationResult
    fun parseJson(source: String, optionsJson: String? = null): String
    fun layoutJson(source: String, optionsJson: String? = null): String
    fun analyzeJson(source: String, optionsJson: String? = null): String
    fun analysisFactsJson(source: String, optionsJson: String? = null): String
    fun analyzeDocumentJson(
        source: String,
        uri: String,
        optionsJson: String? = null,
    ): String
    fun analyzeDocumentFactsJson(
        source: String,
        uri: String,
        optionsJson: String? = null,
    ): String
    fun validateJson(source: String, optionsJson: String? = null): String
    fun svgPlanJson(source: String, optionsJson: String? = null): String

    override fun close()
}
