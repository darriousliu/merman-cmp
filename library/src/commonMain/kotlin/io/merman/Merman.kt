package io.merman

/** Stateless entry point for discovery and one-shot Merman operations. */
expect object Merman {
    /** Transport-specific API version (Android 2, native C 3, Web 5). */
    val TRANSPORT_API_VERSION: Int

    /** Kotlin-style alias for [TRANSPORT_API_VERSION]. */
    val transportApiVersion: Int

    /** Initializes the selected transport. Native/JVM actuals are idempotent no-ops. */
    suspend fun initialize()

    val packageVersion: String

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
    fun supportedDiagramsJson(): String
    fun runtimeCatalogJson(): String
    fun metadataJson(id: String): String
    fun asciiCapabilitiesJson(): String
    fun diagramFamilyCapabilitiesJson(): String
    fun lintRuleCatalogJson(): String
    fun supportedThemesJson(): String
    fun presentationCatalogJson(): String
}
