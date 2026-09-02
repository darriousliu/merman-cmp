package io.merman

import io.merman.internal.MermanBindingMetadataId
import io.merman.internal.MermanBindingOperationId
import io.merman.internal.bridge.MermanNativeBridge

/** Stateless iOS entry point backed by Merman's native C ABI v3 table. */
actual object Merman {
    actual val TRANSPORT_API_VERSION: Int = 3

    actual val transportApiVersion: Int
        get() = TRANSPORT_API_VERSION

    private val runtimeCatalogJsonCache: String by lazy {
        MermanNativeBridge.runtimeCatalogJson()
    }

    actual suspend fun initialize() = ensureNativeReady()

    actual val packageVersion: String
        get() = MermanNativeBridge.packageVersion

    actual fun execute(
        operationId: String,
        source: String,
        optionsJson: String?,
        uri: String?,
    ): MermanOperationResult = withOneShotEngine { engine ->
        engine.execute(operationId, source, optionsJson, uri)
    }

    actual fun execute(
        operationId: String,
        source: String,
        control: MermanOperationControl,
        optionsJson: String?,
        uri: String?,
    ): MermanOperationResult = withOneShotEngine { engine ->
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

    actual fun supportedDiagramsJson(): String =
        metadataJson(MermanBindingMetadataId.SUPPORTED_DIAGRAMS)

    actual fun runtimeCatalogJson(): String = runtimeCatalogJsonCache

    actual fun metadataJson(id: String): String = MermanNativeBridge.metadataJson(id)

    actual fun asciiCapabilitiesJson(): String =
        metadataJson(MermanBindingMetadataId.ASCII_CAPABILITIES)

    actual fun diagramFamilyCapabilitiesJson(): String =
        metadataJson(MermanBindingMetadataId.DIAGRAM_FAMILY_CAPABILITIES)

    actual fun lintRuleCatalogJson(): String =
        metadataJson(MermanBindingMetadataId.LINT_RULE_CATALOG)

    actual fun supportedThemesJson(): String =
        metadataJson(MermanBindingMetadataId.SUPPORTED_THEMES)

    actual fun presentationCatalogJson(): String =
        metadataJson(MermanBindingMetadataId.PRESENTATION_CATALOG)

    internal fun ensureNativeReady() {
        runtimeCatalogJsonCache
    }

    private fun executeText(
        operationId: String,
        source: String,
        optionsJson: String?,
        uri: String? = null,
    ): String = execute(operationId, source, optionsJson, uri).utf8Text

    private inline fun <T> withOneShotEngine(block: (MermanEngine) -> T): T {
        val engine = MermanEngine(optionsJson = null, services = null)
        return try {
            block(engine)
        } finally {
            engine.close()
        }
    }
}
