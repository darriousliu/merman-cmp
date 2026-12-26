package io.merman

/** Stateless entry point for discovery and one-shot Merman rendering operations. */
expect object Merman {
    /** Transport-specific API version (Android 2, native C 4, Web 12). */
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

    fun drawListJson(source: String, optionsJson: String? = null): String
    fun drawListBinary(source: String, optionsJson: String? = null): ByteArray
    fun renderSvg(source: String, optionsJson: String? = null): String
    fun parseJson(source: String, optionsJson: String? = null): String
    fun layoutJson(source: String, optionsJson: String? = null): String
    fun edgeGeometryJson(source: String, optionsJson: String? = null): String
    fun svgPlanJson(source: String, optionsJson: String? = null): String
    fun exportThemePresetJson(presetId: String): String
    fun resolveThemeJson(requestJson: String): String

    fun supportedDiagramsJson(): String
    fun runtimeCatalogJson(): String
    fun metadataJson(id: String): String
    fun diagramFamilyCapabilitiesJson(): String
    fun supportedThemesJson(): String
    fun themeCatalogJson(): String
}
