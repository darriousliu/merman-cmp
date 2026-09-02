package io.merman

import io.merman.internal.MermanBindingMetadataId
import io.merman.internal.MermanBindingOperationId
import io.merman.internal.bridge.MermanNativeRuntime

/** Stateless JVM entry point backed by the desktop native-C ABI. */
actual object Merman {
    actual val TRANSPORT_API_VERSION: Int = 3

    actual val transportApiVersion: Int
        get() = TRANSPORT_API_VERSION

    private val runtimeCatalogCache: String by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        MermanNativeRuntime.runtimeCatalogJson()
    }

    private val supportedDiagramsCache: String by lazy(LazyThreadSafetyMode.PUBLICATION) {
        metadataJson(MermanBindingMetadataId.SUPPORTED_DIAGRAMS)
    }

    private val asciiCapabilitiesCache: String by lazy(LazyThreadSafetyMode.PUBLICATION) {
        metadataJson(MermanBindingMetadataId.ASCII_CAPABILITIES)
    }

    private val diagramFamilyCapabilitiesCache: String by lazy(LazyThreadSafetyMode.PUBLICATION) {
        metadataJson(MermanBindingMetadataId.DIAGRAM_FAMILY_CAPABILITIES)
    }

    private val lintRuleCatalogCache: String by lazy(LazyThreadSafetyMode.PUBLICATION) {
        metadataJson(MermanBindingMetadataId.LINT_RULE_CATALOG)
    }

    private val supportedThemesCache: String by lazy(LazyThreadSafetyMode.PUBLICATION) {
        metadataJson(MermanBindingMetadataId.SUPPORTED_THEMES)
    }

    private val presentationCatalogCache: String by lazy(LazyThreadSafetyMode.PUBLICATION) {
        metadataJson(MermanBindingMetadataId.PRESENTATION_CATALOG)
    }

    actual suspend fun initialize() {
        MermanNativeRuntime.ensureLoaded()
    }

    actual val packageVersion: String
        get() = MermanNativeRuntime.packageVersion

    actual fun execute(
        operationId: String,
        source: String,
        optionsJson: String?,
        uri: String?,
    ): MermanOperationResult = MermanEngine(null, null).use { engine ->
        engine.execute(operationId, source, optionsJson, uri)
    }

    actual fun execute(
        operationId: String,
        source: String,
        control: MermanOperationControl,
        optionsJson: String?,
        uri: String?,
    ): MermanOperationResult = MermanEngine(null, null).use { engine ->
        engine.execute(operationId, source, control, optionsJson, uri)
    }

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

    actual fun supportedDiagramsJson(): String = supportedDiagramsCache

    actual fun runtimeCatalogJson(): String = runtimeCatalogCache

    actual fun metadataJson(id: String): String = MermanNativeRuntime.metadataJson(id)

    actual fun asciiCapabilitiesJson(): String = asciiCapabilitiesCache

    actual fun diagramFamilyCapabilitiesJson(): String = diagramFamilyCapabilitiesCache

    actual fun lintRuleCatalogJson(): String = lintRuleCatalogCache

    actual fun supportedThemesJson(): String = supportedThemesCache

    actual fun presentationCatalogJson(): String = presentationCatalogCache

    private fun executeText(
        operationId: String,
        source: String,
        optionsJson: String?,
        uri: String? = null,
    ): String = execute(operationId, source, optionsJson, uri).utf8Text
}
