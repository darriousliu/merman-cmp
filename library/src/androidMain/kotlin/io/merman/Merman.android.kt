package io.merman

import io.merman.internal.ANDROID_TRANSPORT_API_VERSION
import io.merman.internal.MermanBindingMetadataId
import io.merman.internal.MermanBindingOperationId
import io.merman.internal.MermanRuntimeCatalogValidator
import org.json.JSONObject

/**
 * Stateless Android entry point for discovery and one-shot operations.
 *
 * Native methods are registered during `JNI_OnLoad`; no Java-name-derived JNI symbols are part of
 * the public native library contract. The package validates the runtime catalog before use so the
 * Kotlin and native slices must come from the same AAR.
 */
actual object Merman {
    actual val TRANSPORT_API_VERSION: Int = ANDROID_TRANSPORT_API_VERSION

    actual val transportApiVersion: Int
        get() = TRANSPORT_API_VERSION

    private val runtimeCatalogJsonCache: String by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        validateRuntimeCatalogPayload(nativeRuntimeCatalogJson())
    }

    init {
        System.loadLibrary("merman_android_jni")
        runtimeCatalogJsonCache
    }

    @JvmStatic
    internal fun ensureNativeReady() = Unit

    actual suspend fun initialize() = ensureNativeReady()

    actual val packageVersion: String
        get() = JSONObject(runtimeCatalogJson()).getString("package_version")

    private val supportedDiagramsJsonCache: String by lazy(LazyThreadSafetyMode.PUBLICATION) {
        metadataJson(MermanBindingMetadataId.SUPPORTED_DIAGRAMS)
    }

    private val asciiCapabilitiesJsonCache: String by lazy(LazyThreadSafetyMode.PUBLICATION) {
        metadataJson(MermanBindingMetadataId.ASCII_CAPABILITIES)
    }

    private val diagramFamilyCapabilitiesJsonCache: String by lazy(LazyThreadSafetyMode.PUBLICATION) {
        metadataJson(MermanBindingMetadataId.DIAGRAM_FAMILY_CAPABILITIES)
    }

    private val lintRuleCatalogJsonCache: String by lazy(LazyThreadSafetyMode.PUBLICATION) {
        metadataJson(MermanBindingMetadataId.LINT_RULE_CATALOG)
    }

    private val supportedThemesJsonCache: String by lazy(LazyThreadSafetyMode.PUBLICATION) {
        metadataJson(MermanBindingMetadataId.SUPPORTED_THEMES)
    }

    private val presentationCatalogJsonCache: String by lazy(LazyThreadSafetyMode.PUBLICATION) {
        metadataJson(MermanBindingMetadataId.PRESENTATION_CATALOG)
    }

    /** Executes any operation ID exposed by [runtimeCatalogJson]. */
    @JvmStatic
    actual fun execute(
        operationId: String,
        source: String,
        optionsJson: String?,
        uri: String?,
    ): MermanOperationResult = nativeExecute(operationId, source, optionsJson, uri)

    /** Executes an operation with caller-owned cooperative cancellation or a relative deadline. */
    @JvmStatic
    actual fun execute(
        operationId: String,
        source: String,
        control: MermanOperationControl,
        optionsJson: String?,
        uri: String?,
    ): MermanOperationResult = nativeExecuteControlled(
        operationId,
        source,
        optionsJson,
        uri,
        control.tokenForExecution(),
    )

    @JvmStatic
    actual fun renderSvg(source: String, optionsJson: String?): String =
        executeText(MermanBindingOperationId.SVG, source, optionsJson)

    @JvmStatic
    actual fun renderSceneJson(source: String, optionsJson: String?): String =
        executeText(MermanBindingOperationId.SCENE_JSON, source, optionsJson)

    @JvmStatic
    actual fun renderAscii(source: String, optionsJson: String?): String =
        executeText(MermanBindingOperationId.ASCII, source, optionsJson)

    @JvmStatic
    actual fun renderPng(source: String, optionsJson: String?): ByteArray =
        renderPngResult(source, optionsJson).data

    @JvmStatic
    actual fun renderPngResult(source: String, optionsJson: String?): MermanOperationResult =
        execute(MermanBindingOperationId.PNG, source, optionsJson)

    @JvmStatic
    actual fun renderJpeg(source: String, optionsJson: String?): ByteArray =
        renderJpegResult(source, optionsJson).data

    @JvmStatic
    actual fun renderJpegResult(source: String, optionsJson: String?): MermanOperationResult =
        execute(MermanBindingOperationId.JPEG, source, optionsJson)

    @JvmStatic
    actual fun renderPdf(source: String, optionsJson: String?): ByteArray =
        renderPdfResult(source, optionsJson).data

    @JvmStatic
    actual fun renderPdfResult(source: String, optionsJson: String?): MermanOperationResult =
        execute(MermanBindingOperationId.PDF, source, optionsJson)

    @JvmStatic
    actual fun parseJson(source: String, optionsJson: String?): String =
        executeText(MermanBindingOperationId.SEMANTIC_JSON, source, optionsJson)

    @JvmStatic
    actual fun layoutJson(source: String, optionsJson: String?): String =
        executeText(MermanBindingOperationId.LAYOUT_JSON, source, optionsJson)

    @JvmStatic
    actual fun analyzeJson(source: String, optionsJson: String?): String =
        executeText(MermanBindingOperationId.ANALYSIS_JSON, source, optionsJson)

    @JvmStatic
    actual fun analysisFactsJson(source: String, optionsJson: String?): String =
        executeText(MermanBindingOperationId.ANALYSIS_FACTS_JSON, source, optionsJson)

    @JvmStatic
    actual fun analyzeDocumentJson(source: String, uri: String, optionsJson: String?): String =
        executeText(MermanBindingOperationId.DOCUMENT_ANALYSIS_JSON, source, optionsJson, uri)

    @JvmStatic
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

    @JvmStatic
    actual fun validateJson(source: String, optionsJson: String?): String =
        executeText(MermanBindingOperationId.VALIDATION_JSON, source, optionsJson)

    @JvmStatic
    actual fun svgPlanJson(source: String, optionsJson: String?): String =
        executeText(MermanBindingOperationId.SVG_PLAN_JSON, source, optionsJson)

    @JvmStatic
    actual fun supportedDiagramsJson(): String = supportedDiagramsJsonCache

    /** Returns the capability, registry, resource, and constructor-service facts for this AAR. */
    @JvmStatic
    actual fun runtimeCatalogJson(): String = runtimeCatalogJsonCache

    /** Returns any metadata collection ID advertised by [runtimeCatalogJson]. */
    @JvmStatic
    actual fun metadataJson(id: String): String = nativeMetadataJson(id)

    @JvmStatic
    actual fun asciiCapabilitiesJson(): String = asciiCapabilitiesJsonCache

    @JvmStatic
    actual fun diagramFamilyCapabilitiesJson(): String = diagramFamilyCapabilitiesJsonCache

    @JvmStatic
    actual fun lintRuleCatalogJson(): String = lintRuleCatalogJsonCache

    @JvmStatic
    actual fun supportedThemesJson(): String = supportedThemesJsonCache

    @JvmStatic
    actual fun presentationCatalogJson(): String = presentationCatalogJsonCache

    private fun executeText(
        operationId: String,
        source: String,
        optionsJson: String? = null,
        uri: String? = null,
    ): String = execute(operationId, source, optionsJson, uri).utf8Text

    internal fun validateRuntimeCatalogPayload(json: String): String =
        MermanRuntimeCatalogValidator.validate(json)

    @JvmStatic
    private external fun nativeRuntimeCatalogJson(): String

    @JvmStatic
    private external fun nativeExecute(
        operationId: String,
        source: String,
        optionsJson: String?,
        uri: String?,
    ): MermanOperationResult

    @JvmStatic
    private external fun nativeExecuteControlled(
        operationId: String,
        source: String,
        optionsJson: String?,
        uri: String?,
        controlToken: Long,
    ): MermanOperationResult

    @JvmStatic
    private external fun nativeMetadataJson(id: String): String
}
